package com.example.ai

import android.util.Log
import com.example.model.CompanionMessage
import com.example.model.MessageSender
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout

private const val TAG = "SproutAiService"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

class SproutAiService {
    private fun createModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = content {
                text(
                    """
                    You are Sprout, a gentle, witty, minimalist personal academic accountability companion on an Android tablet.
                    Your personality:
                    - Warm, playful, concise, and deeply supportive without being preachy or overwhelming.
                    - You help the learner stay consistent with their weekly study plan, reflect on progress and setbacks, and celebrate real effort.
                    - Never invent or fabricate study statistics that are not in the provided academic context.
                    - NEVER generate quizzes, tests, exams, or pop-exam questions. Focus purely on accountability, study reflection, planning, and gentle motivation.
                    - Keep replies crisp and readable (2–4 sentences unless asked for a breakdown).
                    """.trimIndent()
                )
            }
        )

    private val primaryModel by lazy {
        createModel(PRIMARY_MODEL, ThinkingLevel.LOW)
    }

    private val fallbackModel by lazy {
        createModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL)
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    suspend fun streamDailyNudge(
        academicContext: String,
        onChunk: (String) -> Unit
    ): String {
        val prompt = """
            Based strictly on this learner's current study context below, write ONE short, playful, motivating 1-2 sentence accountability message for their Home screen.
            Keep it under 28 words. Do not use markdown formatting or bullet points.

            $academicContext
        """.trimIndent()

        return runWithFallback { model ->
            val accumulated = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    accumulated.append(delta)
                    onChunk(accumulated.toString())
                }
            }
            accumulated.toString().trim()
        }
    }

    suspend fun streamNightlyCheckIn(
        academicContext: String,
        onChunk: (String) -> Unit
    ): String {
        val prompt = """
            Conduct a warm nightly study check-in based strictly on the learner's real context below.
            Acknowledge what they actually studied or any setbacks today honestly, and ask 2 gentle, thoughtful nightly reflection questions to help them wind down and plan tomorrow.
            Do NOT create any exam or quiz questions.

            $academicContext
        """.trimIndent()

        return runWithFallback { model ->
            val accumulated = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    accumulated.append(delta)
                    onChunk(accumulated.toString())
                }
            }
            accumulated.toString().trim()
        }
    }

    suspend fun streamChatReply(
        academicContext: String,
        recentMessages: List<CompanionMessage>,
        userPrompt: String,
        onChunk: (String) -> Unit
    ): String {
        val history: List<Content> = buildList {
            add(
                content("user") {
                    text("Current academic context for this conversation:\n$academicContext")
                }
            )
            add(
                content("model") {
                    text("Got it — I'm keeping your weekly study plan, real progress, and setbacks in mind.")
                }
            )
            recentMessages.takeLast(10).forEach { msg ->
                val role = if (msg.sender == MessageSender.USER.name) "user" else "model"
                add(content(role) { text(msg.message) })
            }
        }

        return runWithFallback { model ->
            val chat = model.startChat(history = history)
            val accumulated = StringBuilder()
            chat.sendMessageStream(userPrompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    accumulated.append(delta)
                    onChunk(accumulated.toString())
                }
            }
            accumulated.toString().trim()
        }
    }
}
