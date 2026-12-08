package com.example.ai

import android.content.Context
import android.util.Log
import com.example.model.AiProviderKind
import com.example.model.AiProviderSlotMeta
import com.example.model.AiTaskType
import com.example.security.DeviceCryptoManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class AiRoutingExecutionResult(
    val ok: Boolean,
    val text: String = "",
    val usedSlotId: String = "",
    val usedModel: String = "",
    val usedProviderKind: String = "",
    val errorSummary: String = ""
)

/**
 * Manages up to 10 user-supplied AI provider API keys locally on Android.
 *
 * Security invariants:
 * - Raw API keys are encrypted via [DeviceCryptoManager] (Android Keystore AES-256-GCM)
 *   and are NEVER written to Firestore, SharedPreferences plaintext, DataStore, or logs.
 * - Only sanitized slot metadata (labels, provider type, model name, masked preview, cooldowns)
 *   is held in local preferences / reactive StateFlow.
 * - Supports automatic model & slot routing per [AiTaskType] with quota (429) / 5xx failover
 *   and explicit cooldown tracking.
 */
class AiProviderManager(
    context: Context,
    private val cryptoManager: DeviceCryptoManager
) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .build()

    private val _slots = MutableStateFlow(loadAllSlots())
    val slots: StateFlow<List<AiProviderSlotMeta>> = _slots.asStateFlow()

    private val _manualOverrideSlotId = MutableStateFlow(prefs.getString(KEY_MANUAL_OVERRIDE, "") ?: "")
    val manualOverrideSlotId: StateFlow<String> = _manualOverrideSlotId.asStateFlow()

    fun setManualOverrideSlot(slotId: String) {
        val clean = slotId.trim()
        prefs.edit().putString(KEY_MANUAL_OVERRIDE, clean).apply()
        _manualOverrideSlotId.value = clean
    }

    @Synchronized
    fun upsertSlot(
        slotId: String,
        label: String,
        providerKind: AiProviderKind,
        modelName: String,
        baseUrl: String,
        apiKeyPlaintext: String?,
        enabled: Boolean,
        priorityOrder: Int,
        assignedTasks: Set<AiTaskType>,
        projectGroupTag: String = ""
    ): Result<AiProviderSlotMeta> {
        val existingList = _slots.value.toMutableList()
        val existingIdx = existingList.indexOfFirst { it.slotId == slotId }
        if (existingIdx < 0 && existingList.size >= MAX_SLOTS) {
            return Result.failure(IllegalStateException("Maximum $MAX_SLOTS AI API slots allowed."))
        }

        val secretAlias = "$KEYSTORE_ALIAS_PREFIX$slotId"
        val cleanKey = apiKeyPlaintext?.trim()
        val maskedPreview: String
        val hasKey: Boolean
        if (!cleanKey.isNullOrBlank()) {
            cryptoManager.saveEncryptedSecret(secretAlias, cleanKey)
            maskedPreview = DeviceCryptoManager.maskApiKey(cleanKey)
            hasKey = true
        } else {
            val prev = existingList.getOrNull(existingIdx)
            hasKey = cryptoManager.hasEncryptedSecret(secretAlias)
            maskedPreview = prev?.maskedKeyPreview ?: if (hasKey) "••••" else ""
        }

        val prev = existingList.getOrNull(existingIdx)
        val item = AiProviderSlotMeta(
            slotId = slotId,
            slotIndex = prev?.slotIndex ?: existingList.size,
            label = label.trim().ifBlank { "${providerKind.label} #${existingList.size + 1}" }.take(60),
            providerKind = providerKind,
            modelName = modelName.trim().ifBlank { providerKind.defaultModel }.take(100),
            baseUrl = baseUrl.trim().ifBlank { providerKind.defaultEndpoint }.take(200),
            enabled = enabled,
            priorityOrder = priorityOrder.coerceIn(0, MAX_SLOTS),
            assignedTasks = if (assignedTasks.isEmpty()) AiTaskType.entries.toSet() else assignedTasks,
            hasStoredKey = hasKey,
            maskedKeyPreview = maskedPreview,
            projectGroupTag = projectGroupTag.trim().take(40),
            cooldownUntilMs = if (!cleanKey.isNullOrBlank()) 0L else (prev?.cooldownUntilMs ?: 0L),
            lastError = if (!cleanKey.isNullOrBlank()) "" else (prev?.lastError ?: ""),
            successCount = prev?.successCount ?: 0L,
            failureCount = prev?.failureCount ?: 0L
        )

        if (existingIdx >= 0) {
            existingList[existingIdx] = item
        } else {
            existingList.add(item)
        }
        val sorted = existingList.sortedWith(compareBy({ it.priorityOrder }, { it.slotIndex }))
        saveMetadata(sorted)
        _slots.value = sorted
        return Result.success(item)
    }

    @Synchronized
    fun deleteSlot(slotId: String) {
        cryptoManager.deleteEncryptedSecret("$KEYSTORE_ALIAS_PREFIX$slotId")
        val remaining = _slots.value.filterNot { it.slotId == slotId }
            .mapIndexed { idx, s -> s.copy(slotIndex = idx) }
        saveMetadata(remaining)
        _slots.value = remaining
        if (_manualOverrideSlotId.value == slotId) {
            setManualOverrideSlot("")
        }
    }

    fun clearCooldown(slotId: String) {
        updateSlotMetrics(slotId) { it.copy(cooldownUntilMs = 0L, lastError = "") }
    }

    fun selectCandidates(
        task: AiTaskType,
        nowMs: Long = System.currentTimeMillis()
    ): List<AiProviderSlotMeta> {
        val current = _slots.value.filter {
            it.enabled &&
                it.hasStoredKey &&
                task in it.assignedTasks &&
                !it.isInCooldown(nowMs)
        }.sortedWith(compareBy({ it.priorityOrder }, { it.slotIndex }))

        val overrideId = _manualOverrideSlotId.value
        if (overrideId.isBlank()) return current
        val preferred = current.filter { it.slotId == overrideId }
        val rest = current.filterNot { it.slotId == overrideId }
        return preferred + rest
    }

    /**
     * Routes [prompt] across eligible configured API slots for [task], automatically failing
     * over on HTTP 429 quota limits, timeouts, or 5xx errors and placing failed slots into
     * temporary cooldown without ever logging the API key.
     */
    suspend fun executePromptWithRouting(
        task: AiTaskType,
        systemInstruction: String,
        prompt: String,
        mockTransport: (suspend (slot: AiProviderSlotMeta, apiKey: String) -> String)? = null
    ): AiRoutingExecutionResult = withContext(Dispatchers.IO) {
        val candidates = selectCandidates(task)
        if (candidates.isEmpty()) {
            return@withContext AiRoutingExecutionResult(
                ok = false,
                errorSummary = "No active external AI slots configured or all in cooldown."
            )
        }

        val errors = mutableListOf<String>()
        for (slot in candidates) {
            val apiKey = cryptoManager.readEncryptedSecret("$KEYSTORE_ALIAS_PREFIX${slot.slotId}")
            if (apiKey.isNullOrBlank()) continue

            val attemptResult = runCatching {
                if (mockTransport != null) {
                    mockTransport(slot, apiKey)
                } else {
                    performHttpCall(slot, apiKey, systemInstruction, prompt)
                }
            }

            if (attemptResult.isSuccess) {
                val text = attemptResult.getOrNull().orEmpty().trim()
                if (text.isNotBlank()) {
                    updateSlotMetrics(slot.slotId) {
                        it.copy(
                            successCount = it.successCount + 1L,
                            lastError = "",
                            cooldownUntilMs = 0L
                        )
                    }
                    return@withContext AiRoutingExecutionResult(
                        ok = true,
                        text = text,
                        usedSlotId = slot.slotId,
                        usedModel = slot.modelName,
                        usedProviderKind = slot.providerKind.name
                    )
                }
            } else {
                val errMsg = attemptResult.exceptionOrNull()?.message.orEmpty().take(160)
                val isQuota = errMsg.contains("429") ||
                    errMsg.contains("quota", ignoreCase = true) ||
                    errMsg.contains("resource_exhausted", ignoreCase = true) ||
                    errMsg.contains("rate", ignoreCase = true)
                val cooldownDurationMs = if (isQuota) 120_000L else 25_000L
                val until = System.currentTimeMillis() + cooldownDurationMs
                Log.w(TAG, "Slot ${slot.label} (${slot.modelName}) failed: $errMsg")
                updateSlotMetrics(slot.slotId) {
                    it.copy(
                        failureCount = it.failureCount + 1L,
                        lastError = errMsg.ifBlank { "Request failed" },
                        cooldownUntilMs = until
                    )
                }
                errors.add("${slot.label}: $errMsg")
            }
        }

        AiRoutingExecutionResult(
            ok = false,
            errorSummary = errors.joinToString(" | ").ifBlank { "All configured AI slots failed." }
        )
    }

    private fun performHttpCall(
        slot: AiProviderSlotMeta,
        apiKey: String,
        systemInstruction: String,
        prompt: String
    ): String {
        val mediaType = "application/json; charset=utf-8".toMediaType()
        val base = slot.baseUrl.trimEnd('/')
        if (slot.providerKind == AiProviderKind.GEMINI) {
            val url = "$base/models/${slot.modelName}:generateContent"
            val bodyJson = JSONObject().apply {
                if (systemInstruction.isNotBlank()) {
                    put(
                        "systemInstruction",
                        JSONObject().put(
                            "parts",
                            JSONArray().put(JSONObject().put("text", systemInstruction))
                        )
                    )
                }
                put(
                    "contents",
                    JSONArray().put(
                        JSONObject().put(
                            "parts",
                            JSONArray().put(JSONObject().put("text", prompt))
                        )
                    )
                )
            }.toString()

            val request = Request.Builder()
                .url(url)
                .header("x-goog-api-key", apiKey)
                .post(bodyJson.toRequestBody(mediaType))
                .build()

            httpClient.newCall(request).execute().use { resp ->
                val rawBody = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw IllegalStateException("HTTP ${resp.code}: ${rawBody.take(120)}")
                }
                val parsed = JSONObject(rawBody)
                return parsed.getJSONArray("candidates")
                    .getJSONObject(0)
                    .getJSONObject("content")
                    .getJSONArray("parts")
                    .getJSONObject(0)
                    .getString("text")
            }
        } else {
            val url = "$base/chat/completions"
            val messages = JSONArray().apply {
                if (systemInstruction.isNotBlank()) {
                    put(JSONObject().put("role", "system").put("content", systemInstruction))
                }
                put(JSONObject().put("role", "user").put("content", prompt))
            }
            val bodyJson = JSONObject()
                .put("model", slot.modelName)
                .put("messages", messages)
                .toString()

            val request = Request.Builder()
                .url(url)
                .header("Authorization", "Bearer $apiKey")
                .post(bodyJson.toRequestBody(mediaType))
                .build()

            httpClient.newCall(request).execute().use { resp ->
                val rawBody = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw IllegalStateException("HTTP ${resp.code}: ${rawBody.take(120)}")
                }
                val parsed = JSONObject(rawBody)
                return parsed.getJSONArray("choices")
                    .getJSONObject(0)
                    .getJSONObject("message")
                    .getString("content")
            }
        }
    }

    @Synchronized
    private fun updateSlotMetrics(slotId: String, transform: (AiProviderSlotMeta) -> AiProviderSlotMeta) {
        val next = _slots.value.map { if (it.slotId == slotId) transform(it) else it }
        saveMetadata(next)
        _slots.value = next
    }

    private fun loadAllSlots(): List<AiProviderSlotMeta> {
        val raw = prefs.getString(KEY_SLOTS_JSON, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { idx ->
                val o = arr.optJSONObject(idx) ?: return@mapNotNull null
                val sid = o.getString("slotId")
                val tasksArr = o.optJSONArray("assignedTasks")
                val tasks = buildSet {
                    if (tasksArr != null) {
                        for (i in 0 until tasksArr.length()) {
                            add(AiTaskType.fromWire(tasksArr.optString(i)))
                        }
                    }
                }.ifEmpty { AiTaskType.entries.toSet() }
                AiProviderSlotMeta(
                    slotId = sid,
                    slotIndex = o.optInt("slotIndex", idx),
                    label = o.optString("label", "Slot ${idx + 1}"),
                    providerKind = AiProviderKind.fromWire(o.optString("providerKind")),
                    modelName = o.optString("modelName", AiProviderKind.GEMINI.defaultModel),
                    baseUrl = o.optString("baseUrl", AiProviderKind.GEMINI.defaultEndpoint),
                    enabled = o.optBoolean("enabled", true),
                    priorityOrder = o.optInt("priorityOrder", idx),
                    assignedTasks = tasks,
                    hasStoredKey = cryptoManager.hasEncryptedSecret("$KEYSTORE_ALIAS_PREFIX$sid"),
                    maskedKeyPreview = o.optString("maskedKeyPreview", ""),
                    projectGroupTag = o.optString("projectGroupTag", ""),
                    cooldownUntilMs = o.optLong("cooldownUntilMs", 0L),
                    lastError = o.optString("lastError", ""),
                    successCount = o.optLong("successCount", 0L),
                    failureCount = o.optLong("failureCount", 0L)
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun saveMetadata(list: List<AiProviderSlotMeta>) {
        val arr = JSONArray()
        list.take(MAX_SLOTS).forEach { slot ->
            val tasksArr = JSONArray().apply {
                slot.assignedTasks.forEach { put(it.wireName) }
            }
            arr.put(
                JSONObject()
                    .put("slotId", slot.slotId)
                    .put("slotIndex", slot.slotIndex)
                    .put("label", slot.label)
                    .put("providerKind", slot.providerKind.name)
                    .put("modelName", slot.modelName)
                    .put("baseUrl", slot.baseUrl)
                    .put("enabled", slot.enabled)
                    .put("priorityOrder", slot.priorityOrder)
                    .put("assignedTasks", tasksArr)
                    .put("maskedKeyPreview", slot.maskedKeyPreview)
                    .put("projectGroupTag", slot.projectGroupTag)
                    .put("cooldownUntilMs", slot.cooldownUntilMs)
                    .put("lastError", slot.lastError)
                    .put("successCount", slot.successCount)
                    .put("failureCount", slot.failureCount)
            )
        }
        prefs.edit().putString(KEY_SLOTS_JSON, arr.toString()).apply()
    }

    companion object {
        private const val TAG = "AiProviderManager"
        private const val PREFS_NAME = "nova_ai_provider_meta_v1"
        private const val KEY_SLOTS_JSON = "slots_meta_json"
        private const val KEY_MANUAL_OVERRIDE = "manual_override_slot"
        private const val KEYSTORE_ALIAS_PREFIX = "ai_slot_key_"
        const val MAX_SLOTS = 10
    }
}
