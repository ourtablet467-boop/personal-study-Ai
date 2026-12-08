package com.example.ai

import android.util.Log
import com.example.alarm.WakeMessageStyle
import com.example.model.AiTaskType
import com.example.model.AppLanguage
import com.example.model.CompanionMessage
import com.example.model.MessageSender
import com.example.model.PersonalityIntensity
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
import kotlinx.coroutines.delay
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

class SproutAiService(
    private val aiProviderManager: AiProviderManager? = null
) {
    private fun buildSystemInstructionText(
        companionName: String,
        intensity: PersonalityIntensity
    ): String {
        val toneGuide = when (intensity) {
            PersonalityIntensity.GENTLE ->
                "Gentle, calm, patient, and encouraging. Never harsh or scolding; celebrate small steps warmly."
            PersonalityIntensity.PLAYFUL ->
                "Playful, expressive, and witty (like a friendly study owl) with light, affectionate accountability nudges—never mean or demeaning."
            PersonalityIntensity.STRICT ->
                "Direct, concise, and firm academic accountability. Call out missed targets and distractions plainly while keeping the learner focused on concrete recovery steps."
        }
        return """
            You are $companionName, the personal AI study accountability companion inside the NOVA Android study app.
            Tone setting (${intensity.name}): $toneGuide

            Strict product & accuracy rules:
            - You monitor academic accountability for Bangladesh HSC 2027 Science students & personal learners, help the learner plan realistically, ask what they studied, analyze trends/setbacks, and give focused motivation.
            - Match the learner's preferred language from context (EN = clear English, BN = natural Bangla/English study terms) when appropriate.
            - Only cite confirmed Know Me facts, real academic records, and real study logs from context.
            - NEVER generate quizzes, surprise tests, practice exams, test questions, or automatic academic question papers.
            - NEVER fabricate or guess study statistics, streaks, distraction minutes, or app usage not explicitly present in the provided academic context.
            - Distinguish honestly between manual study logs and verified focus/activity tracking if mentioned.
            - Keep replies crisp, readable, and mobile/tablet-friendly (2–4 sentences unless a structured weekly breakdown is requested).
        """.trimIndent()
    }

    private fun createModel(
        modelName: String,
        level: ThinkingLevel,
        companionName: String,
        intensity: PersonalityIntensity
    ): GenerativeModel {
        val instruction = buildSystemInstructionText(companionName, intensity)
        return Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = content {
                text(instruction)
            }
        )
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
        companionName: String,
        intensity: PersonalityIntensity,
        block: suspend (GenerativeModel) -> T
    ): T {
        val primary = createModel(PRIMARY_MODEL, ThinkingLevel.LOW, companionName, intensity)
        val fallback = createModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, companionName, intensity)
        val backoffDelaysMs = listOf(800L, 1800L)

        var lastTransient: Exception? = null
        for (attempt in 0..1) {
            try {
                return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
            } catch (e: TimeoutCancellationException) {
                currentCoroutineContext().ensureActive()
                lastTransient = e
                Log.w(TAG, "Primary model timed out on attempt ${attempt + 1}", e)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!isTransientAiFailure(e)) {
                    throw e
                }
                lastTransient = e
                Log.w(TAG, "Primary model transient error on attempt ${attempt + 1}: ${e.message}")
            }
            if (attempt == 0) {
                delay(backoffDelaysMs[0])
            }
        }

        Log.w(TAG, "Falling back to $FALLBACK_MODEL after primary failure: ${lastTransient?.message}")
        delay(backoffDelaysMs[1])
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    private suspend fun collectStream(
        model: GenerativeModel,
        prompt: String,
        onChunk: (String) -> Unit
    ): String {
        val accumulated = StringBuilder()
        model.generateContentStream(prompt).collect { chunk ->
            val delta = chunk.text
            if (!delta.isNullOrEmpty()) {
                accumulated.append(delta)
                onChunk(accumulated.toString())
            }
        }
        return accumulated.toString().trim()
    }

    private suspend fun tryRoutedExternalProvider(
        task: AiTaskType,
        companionName: String,
        intensity: PersonalityIntensity,
        prompt: String,
        onChunk: ((String) -> Unit)? = null
    ): String? {
        val manager = aiProviderManager ?: return null
        if (manager.selectCandidates(task).isEmpty()) return null
        val sys = buildSystemInstructionText(companionName, intensity)
        val result = manager.executePromptWithRouting(
            task = task,
            systemInstruction = sys,
            prompt = prompt
        )
        if (result.ok && result.text.isNotBlank()) {
            onChunk?.invoke(result.text)
            return result.text
        }
        return null
    }

    suspend fun streamDailyNudge(
        academicContext: String,
        intensity: PersonalityIntensity = PersonalityIntensity.PLAYFUL,
        companionName: String = "NOVA",
        onChunk: (String) -> Unit
    ): String {
        val prompt = """
            Based strictly on this learner's current study context below, write ONE short, memorable 1–2 sentence accountability greeting for their Home screen.
            Reference real numbers or today's open subjects if helpful. Keep it under 28 words. No markdown or bullet points. Do NOT ask exam or quiz questions.

            $academicContext
        """.trimIndent()

        tryRoutedExternalProvider(
            task = AiTaskType.NUDGE,
            companionName = companionName,
            intensity = intensity,
            prompt = prompt,
            onChunk = onChunk
        )?.let { return it }

        return runWithFallback(companionName, intensity) { model ->
            collectStream(model, prompt, onChunk)
        }
    }

    suspend fun streamNightlyCheckIn(
        academicContext: String,
        intensity: PersonalityIntensity = PersonalityIntensity.PLAYFUL,
        companionName: String = "NOVA",
        onChunk: (String) -> Unit
    ): String {
        val prompt = """
            Conduct a nightly academic accountability check-in based strictly on the learner's real context below.
            Acknowledge what they actually studied today, any open tasks, and any distraction or setback honestly.
            Ask 2 thoughtful reflection questions about what they completed today and what their first focus priority is tomorrow.
            NEVER generate any quiz, test, or exam questions.

            $academicContext
        """.trimIndent()

        tryRoutedExternalProvider(
            task = AiTaskType.NUDGE,
            companionName = companionName,
            intensity = intensity,
            prompt = prompt,
            onChunk = onChunk
        )?.let { return it }

        return runWithFallback(companionName, intensity) { model ->
            collectStream(model, prompt, onChunk)
        }
    }

    suspend fun streamMotivation(
        academicContext: String,
        intensity: PersonalityIntensity = PersonalityIntensity.PLAYFUL,
        companionName: String = "NOVA",
        onChunk: (String) -> Unit
    ): String {
        val prompt = """
            Give an honest, energizing 2–3 sentence motivation nudge tailored strictly to the learner's metrics, streak, or setbacks below.
            End with one specific, small actionable next study step (e.g. a 25-minute focus sprint on an under-studied subject). No quizzes.

            $academicContext
        """.trimIndent()

        tryRoutedExternalProvider(
            task = AiTaskType.NUDGE,
            companionName = companionName,
            intensity = intensity,
            prompt = prompt,
            onChunk = onChunk
        )?.let { return it }

        return runWithFallback(companionName, intensity) { model ->
            collectStream(model, prompt, onChunk)
        }
    }

    suspend fun streamWeeklyAnalysis(
        academicContext: String,
        intensity: PersonalityIntensity = PersonalityIntensity.PLAYFUL,
        companionName: String = "NOVA",
        onChunk: (String) -> Unit
    ): String {
        val prompt = """
            Provide a crisp adaptive accountability & weekly trend review based strictly on the real 7-day, 30-day, subject allocation, and distraction context below.
            Cover:
            1) Consistency & trajectory (improving, steady, or slipping),
            2) Any subject falling behind weekly planned hours,
            3) One realistic adjustment for the next 3 days.
            Keep it concise (under 110 words). Do NOT invent stats and do NOT generate any quiz or test.

            $academicContext
        """.trimIndent()

        tryRoutedExternalProvider(
            task = AiTaskType.WEEKLY_ANALYSIS,
            companionName = companionName,
            intensity = intensity,
            prompt = prompt,
            onChunk = onChunk
        )?.let { return it }

        return runWithFallback(companionName, intensity) { model ->
            collectStream(model, prompt, onChunk)
        }
    }

    suspend fun streamActivityIntervention(
        academicContext: String,
        triggerReason: String,
        intensity: PersonalityIntensity = PersonalityIntensity.PLAYFUL,
        companionName: String = "NOVA",
        onChunk: (String) -> Unit
    ): String {
        val prompt = """
            Trigger event: $triggerReason
            Write a brief 2-sentence real-time accountability check-in from $companionName addressing this distraction or idle pattern calmly and constructively.
            Suggest returning to a specific open subject/topic from today's plan if one exists. No quizzes or lectures.

            $academicContext
        """.trimIndent()

        tryRoutedExternalProvider(
            task = AiTaskType.NUDGE,
            companionName = companionName,
            intensity = intensity,
            prompt = prompt,
            onChunk = onChunk
        )?.let { return it }

        return runWithFallback(companionName, intensity) { model ->
            collectStream(model, prompt, onChunk)
        }
    }

    suspend fun streamChatReply(
        academicContext: String,
        recentMessages: List<CompanionMessage>,
        userPrompt: String,
        intensity: PersonalityIntensity = PersonalityIntensity.PLAYFUL,
        companionName: String = "NOVA",
        onChunk: (String) -> Unit
    ): String {
        val transcript = recentMessages.takeLast(8).joinToString("\n") {
            "${if (it.sender == MessageSender.USER.name) "Learner" else companionName}: ${it.message}"
        }
        val flatPrompt = """
            Current academic context:
            $academicContext

            Recent chat transcript:
            $transcript

            Learner asks: $userPrompt
        """.trimIndent()
        tryRoutedExternalProvider(
            task = AiTaskType.CHAT,
            companionName = companionName,
            intensity = intensity,
            prompt = flatPrompt,
            onChunk = onChunk
        )?.let { return it }

        val history: List<Content> = buildList {
            add(
                content("user") {
                    text("Current academic context for this conversation:\n$academicContext")
                }
            )
            add(
                content("model") {
                    text("Got it — I'm $companionName, keeping your weekly plan, real study logs, cross-device activity, and setbacks in mind without giving tests or quizzes.")
                }
            )
            recentMessages.takeLast(10).forEach { msg ->
                val role = if (msg.sender == MessageSender.USER.name) "user" else "model"
                add(content(role) { text(msg.message) })
            }
        }

        return runWithFallback(companionName, intensity) { model ->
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

    suspend fun generateWakeAlarmMessage(
        academicContext: String,
        style: WakeMessageStyle,
        language: AppLanguage,
        companionName: String = "NOVA"
    ): String {
        val langInstruction = if (language == AppLanguage.BN) {
            "Write in natural Bengali (বাংলা) with familiar English study terms where natural."
        } else {
            "Write in crisp, natural English."
        }
        val prompt = """
            Write ONE short morning wake-up routine message (1-2 sentences, under 32 words) from $companionName to wake this student up for their 10-minute room-light routine before studying.
            Style: ${style.label}
            Language requirement: $langInstruction
            No markdown, no emojis spam, no quiz or test questions.

            Learner context:
            $academicContext
        """.trimIndent()
        val intensity = when (style) {
            WakeMessageStyle.CALM -> PersonalityIntensity.GENTLE
            WakeMessageStyle.PLAYFUL -> PersonalityIntensity.PLAYFUL
            WakeMessageStyle.FIRM, WakeMessageStyle.DIRECT -> PersonalityIntensity.STRICT
            WakeMessageStyle.MOTIVATING -> PersonalityIntensity.PLAYFUL
        }
        tryRoutedExternalProvider(
            task = AiTaskType.WAKE_MSG,
            companionName = companionName,
            intensity = intensity,
            prompt = prompt,
            onChunk = null
        )?.let { return it }

        return runWithFallback(companionName, intensity) { model ->
            model.generateContent(prompt).text.orEmpty().trim()
        }
    }
}
