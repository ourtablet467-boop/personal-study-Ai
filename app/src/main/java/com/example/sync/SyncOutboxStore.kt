package com.example.sync

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first
import org.json.JSONArray
import org.json.JSONObject

private val Context.syncOutboxDataStore by preferencesDataStore(name = "nova_sync_outbox_wal")

data class OutboxSyncEvent(
    val eventId: String,
    val entityType: String,
    val entityId: String,
    val payloadJson: String,
    val updatedAtMs: Long,
    val retryCount: Int = 0
)

/**
 * Durable offline-first DataStore WAL queue implementing ACK-before-delete semantics
 * for all cross-device mutations (Focus logs, To-dos, Calendar events, D-Day, Books, Challenges).
 */
class SyncOutboxStore(private val context: Context) {

    private val keyEvents = stringPreferencesKey("pending_outbox_json_v1")

    suspend fun enqueue(event: OutboxSyncEvent) {
        context.syncOutboxDataStore.edit { prefs ->
            val current = parseArray(prefs[keyEvents])
                .filterNot { it.eventId == event.eventId }
                .toMutableList()
            current.add(event)
            prefs[keyEvents] = serializeArray(current)
        }
    }

    suspend fun listPending(): List<OutboxSyncEvent> {
        val raw = context.syncOutboxDataStore.data.first()[keyEvents]
        return parseArray(raw).sortedBy { it.updatedAtMs }
    }

    suspend fun ackAndDelete(eventIds: Set<String>) {
        if (eventIds.isEmpty()) return
        context.syncOutboxDataStore.edit { prefs ->
            val remaining = parseArray(prefs[keyEvents])
                .filterNot { it.eventId in eventIds }
            prefs[keyEvents] = serializeArray(remaining)
        }
    }

    suspend fun markFailed(eventId: String) {
        context.syncOutboxDataStore.edit { prefs ->
            val updated = parseArray(prefs[keyEvents]).map { ev ->
                if (ev.eventId == eventId) ev.copy(retryCount = ev.retryCount + 1) else ev
            }
            prefs[keyEvents] = serializeArray(updated)
        }
    }

    private fun parseArray(raw: String?): List<OutboxSyncEvent> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { idx ->
                val obj = arr.optJSONObject(idx) ?: return@mapNotNull null
                OutboxSyncEvent(
                    eventId = obj.getString("eventId"),
                    entityType = obj.getString("entityType"),
                    entityId = obj.getString("entityId"),
                    payloadJson = obj.getString("payloadJson"),
                    updatedAtMs = obj.getLong("updatedAtMs"),
                    retryCount = obj.optInt("retryCount", 0)
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun serializeArray(events: List<OutboxSyncEvent>): String {
        val arr = JSONArray()
        events.forEach { ev ->
            arr.put(
                JSONObject()
                    .put("eventId", ev.eventId)
                    .put("entityType", ev.entityType)
                    .put("entityId", ev.entityId)
                    .put("payloadJson", ev.payloadJson)
                    .put("updatedAtMs", ev.updatedAtMs)
                    .put("retryCount", ev.retryCount)
            )
        }
        return arr.toString()
    }
}
