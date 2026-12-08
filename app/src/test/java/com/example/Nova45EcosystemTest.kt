package com.example

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.example.ai.AiProviderManager
import com.example.model.AiProviderKind
import com.example.model.AiTaskType
import com.example.security.DeviceCryptoManager
import com.example.security.QrCodeEncoder
import com.example.shield.FocusShieldPolicy
import com.example.sync.OutboxSyncEvent
import com.example.sync.SyncOutboxStore
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Nova45EcosystemTest {

    private fun appContext(): Application = ApplicationProvider.getApplicationContext()

    @Test
    fun `ai provider manager enforces 10-slot cap encrypts keys and auto-fails over on 429`() = runBlocking {
        val ctx = appContext()
        val crypto = DeviceCryptoManager(ctx)
        val manager = AiProviderManager(ctx, crypto)

        // Ensure clean slate for test
        manager.slots.value.map { it.slotId }.forEach { manager.deleteSlot(it) }

        for (i in 1..10) {
            val res = manager.upsertSlot(
                slotId = "slot_$i",
                label = "Gemini Key #$i",
                providerKind = AiProviderKind.GEMINI,
                modelName = "gemini-2.5-flash",
                baseUrl = AiProviderKind.GEMINI.defaultEndpoint,
                apiKeyPlaintext = "AIzaSyTestSecretKey000$i",
                enabled = true,
                priorityOrder = i,
                assignedTasks = setOf(AiTaskType.CHAT, AiTaskType.NUDGE)
            )
            assertTrue("Expected slot $i to succeed", res.isSuccess)
            val meta = res.getOrThrow()
            assertTrue(meta.hasStoredKey)
            assertFalse(meta.maskedKeyPreview.contains("TestSecretKey"))
        }

        // 11th slot MUST be rejected
        val overflow = manager.upsertSlot(
            slotId = "slot_11",
            label = "Overflow Slot",
            providerKind = AiProviderKind.GEMINI,
            modelName = "gemini-2.5-flash",
            baseUrl = AiProviderKind.GEMINI.defaultEndpoint,
            apiKeyPlaintext = "AIzaSyOverflow9999",
            enabled = true,
            priorityOrder = 11,
            assignedTasks = setOf(AiTaskType.CHAT)
        )
        assertTrue(overflow.isFailure)

        // Test 429 quota failover from slot_1 -> slot_2 and cooldown isolation
        val attempted = mutableListOf<String>()
        val result = manager.executePromptWithRouting(
            task = AiTaskType.CHAT,
            systemInstruction = "Be concise.",
            prompt = "Check my physics readiness"
        ) { slot, apiKey ->
            attempted.add(slot.slotId)
            assertTrue(apiKey.startsWith("AIzaSyTestSecretKey000"))
            if (slot.slotId == "slot_1") {
                throw IllegalStateException("HTTP 429: RESOURCE_EXHAUSTED quota exceeded")
            }
            "Routed answer from ${slot.slotId}"
        }

        assertTrue(result.ok)
        assertEquals("slot_2", result.usedSlotId)
        assertEquals(listOf("slot_1", "slot_2"), attempted)

        // slot_1 must now be in cooldown and skipped by selectCandidates
        val nextCandidates = manager.selectCandidates(AiTaskType.CHAT)
        assertFalse(nextCandidates.any { it.slotId == "slot_1" })
        assertEquals("slot_2", nextCandidates.first().slotId)

        // Clean up
        manager.slots.value.map { it.slotId }.forEach { manager.deleteSlot(it) }
    }

    @Test
    fun `focus shield strict whitelist blocks unapproved apps while preserving safelist and self`() {
        val allowed = setOf("org.notewise.app", "com.anki.app")
        val selfPkg = "com.aistudio.sproutstudy.qvmkrt"

        assertFalse(
            FocusShieldPolicy.shouldInterceptPackage(
                packageName = selfPkg,
                masterEnabled = true,
                sessionArmed = true,
                blockedPackages = emptySet(),
                bypassUntilEpochMs = 0L,
                strictWhitelistMode = true,
                allowedPackages = allowed,
                selfPackageName = selfPkg
            )
        )
        assertFalse(
            FocusShieldPolicy.shouldInterceptPackage(
                packageName = "com.android.settings",
                masterEnabled = true,
                sessionArmed = true,
                blockedPackages = emptySet(),
                bypassUntilEpochMs = 0L,
                strictWhitelistMode = true,
                allowedPackages = allowed,
                selfPackageName = selfPkg
            )
        )
        assertFalse(
            FocusShieldPolicy.shouldInterceptPackage(
                packageName = "org.notewise.app",
                masterEnabled = true,
                sessionArmed = true,
                blockedPackages = emptySet(),
                bypassUntilEpochMs = 0L,
                strictWhitelistMode = true,
                allowedPackages = allowed,
                selfPackageName = selfPkg
            )
        )
        assertTrue(
            FocusShieldPolicy.shouldInterceptPackage(
                packageName = "com.instagram.android",
                masterEnabled = true,
                sessionArmed = true,
                blockedPackages = emptySet(),
                bypassUntilEpochMs = 0L,
                strictWhitelistMode = true,
                allowedPackages = allowed,
                selfPackageName = selfPkg
            )
        )
        // Even unknown games blocked under strict whitelist
        assertTrue(
            FocusShieldPolicy.shouldInterceptPackage(
                packageName = "com.random.arcade",
                masterEnabled = true,
                sessionArmed = true,
                blockedPackages = emptySet(),
                bypassUntilEpochMs = 0L,
                strictWhitelistMode = true,
                allowedPackages = allowed,
                selfPackageName = selfPkg
            )
        )
    }

    @Test
    fun `sync outbox WAL queues mutations survives retry failure and removes only acked events`() = runBlocking {
        val store = SyncOutboxStore(appContext())
        val existingIds = store.listPending().map { it.eventId }.toSet()
        store.ackAndDelete(existingIds)

        store.enqueue(
            OutboxSyncEvent(
                eventId = "ev_todo_1",
                entityType = "TODO",
                entityId = "todo_1",
                payloadJson = "{\"title\":\"Vectors\"}",
                updatedAtMs = 1000L
            )
        )
        store.enqueue(
            OutboxSyncEvent(
                eventId = "ev_book_1",
                entityType = "BOOK",
                entityId = "book_1",
                payloadJson = "{\"title\":\"Physics 1st Paper\"}",
                updatedAtMs = 2000L
            )
        )

        var pending = store.listPending()
        assertEquals(listOf("ev_todo_1", "ev_book_1"), pending.map { it.eventId })

        store.markFailed("ev_todo_1")
        pending = store.listPending()
        assertEquals(1, pending.first { it.eventId == "ev_todo_1" }.retryCount)

        store.ackAndDelete(setOf("ev_todo_1"))
        pending = store.listPending()
        assertEquals(listOf("ev_book_1"), pending.map { it.eventId })

        store.ackAndDelete(setOf("ev_book_1"))
        assertTrue(store.listPending().isEmpty())
    }

    @Test
    fun `device crypto manager provides P-256 signatures HKDF-SHA256 session keys and AES-GCM secrets`() {
        val crypto = DeviceCryptoManager(appContext())
        val ident = crypto.getOrCreateDeviceIdentity()
        assertTrue(ident.deviceId.startsWith("nova_and_"))
        assertTrue(ident.publicKeyBase64.isNotBlank())
        assertTrue(ident.fingerprint.contains(":"))

        val payload = "vault_u1|PAIR1234|nonce_99|${ident.deviceId}".toByteArray()
        val sig = crypto.signDataBase64(payload)
        assertTrue(crypto.verifySignature(ident.publicKeyBase64, payload, sig))
        assertFalse(crypto.verifySignature(ident.publicKeyBase64, "tampered".toByteArray(), sig))

        // ECDH + HKDF-SHA256 symmetry between two ephemeral P-256 peers
        val ephA = crypto.generateEphemeralEcdhKeyPair()
        val ephB = crypto.generateEphemeralEcdhKeyPair()
        val salt = "nonceA|nonceB".toByteArray()
        val keyA = crypto.deriveSessionKey32Bytes(ephA.private, DeviceCryptoManager.encodeB64(ephB.public.encoded), salt)
        val keyB = crypto.deriveSessionKey32Bytes(ephB.private, DeviceCryptoManager.encodeB64(ephA.public.encoded), salt)
        assertEquals(DeviceCryptoManager.encodeB64(keyA), DeviceCryptoManager.encodeB64(keyB))

        val mac = crypto.computeHmacSha256Base64(keyA, "1|n1|{}".toByteArray())
        assertTrue(crypto.verifyHmacSha256Base64(keyB, "1|n1|{}".toByteArray(), mac))

        crypto.saveEncryptedSecret("test_vault_secret", "super-secret-value-123")
        assertEquals("super-secret-value-123", crypto.readEncryptedSecret("test_vault_secret"))
        crypto.deleteEncryptedSecret("test_vault_secret")
        assertNull(crypto.readEncryptedSecret("test_vault_secret"))
    }

    @Test
    fun `qr code encoder builds valid ISO square matrix with finder patterns`() {
        val payload = "{\"v\":1,\"vaultId\":\"vault_alice\",\"code\":\"PAIR7788\",\"host\":\"192.168.0.10\",\"port\":47832}"
        val matrix = QrCodeEncoder.encodeText(payload)
        assertNotNull(matrix)
        assertTrue(matrix.size >= 21)
        assertTrue(matrix.all { it.size == matrix.size })
        // Top-left 7x7 finder outer corners & center must be dark
        assertTrue(matrix[0][0])
        assertTrue(matrix[0][6])
        assertTrue(matrix[6][0])
        assertTrue(matrix[3][3])
    }
}
