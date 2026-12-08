package com.example.data

import android.content.Context
import com.example.R
import com.example.model.CalendarStudyEvent
import com.example.model.DDayCountdown
import com.example.model.DevicePlatform
import com.example.model.OwnerVault
import com.example.model.PairingInvite
import com.example.model.PairingStatus
import com.example.model.SecurityAuditEvent
import com.example.model.StudyBookRecord
import com.example.model.StudyChallengeItem
import com.example.model.TodoItem
import com.example.model.TrustedDevice
import com.example.security.DeviceCryptoManager
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import org.json.JSONObject

data class QrPairingPayload(
    val version: Int = 1,
    val vaultId: String,
    val inviteCode: String,
    val creatorDeviceId: String,
    val creatorPublicKeyBase64: String,
    val challengeNonce: String,
    val lanHost: String = "",
    val lanPort: Int = 0,
    val expiresAtMs: Long
) {
    fun toCompactJson(): String = JSONObject()
        .put("v", version)
        .put("vid", vaultId)
        .put("code", inviteCode)
        .put("did", creatorDeviceId)
        .put("pk", creatorPublicKeyBase64)
        .put("nonce", challengeNonce)
        .put("host", lanHost)
        .put("port", lanPort)
        .put("exp", expiresAtMs)
        .toString()

    companion object {
        fun parse(raw: String): QrPairingPayload? = runCatching {
            val trimmed = raw.trim()
            val obj = JSONObject(trimmed)
            QrPairingPayload(
                version = obj.optInt("v", 1),
                vaultId = obj.getString("vid"),
                inviteCode = obj.getString("code"),
                creatorDeviceId = obj.getString("did"),
                creatorPublicKeyBase64 = obj.optString("pk", ""),
                challengeNonce = obj.optString("nonce", ""),
                lanHost = obj.optString("host", ""),
                lanPort = obj.optInt("port", 0),
                expiresAtMs = obj.optLong("exp", 0L)
            )
        }.getOrNull()
    }
}

/**
 * Manages NOVA's device-centric Owner Vault, Trusted Device Registry, one-time QR/code pairing,
 * device revocation, security audit trail, backward-compatible migration from legacy users/{uid},
 * and bidirectional ecosystem records (todos, calendar events, d-days, books, challenges).
 */
class OwnerVaultRepository(
    private val context: Context,
    private val cryptoManager: DeviceCryptoManager,
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(
        context.applicationContext.getString(R.string.firestore_database_id)
    ),
    private val auth: FirebaseAuth = Firebase.auth
) {
    private val prefs by lazy {
        context.applicationContext.getSharedPreferences("nova_owner_vault_prefs", Context.MODE_PRIVATE)
    }

    fun getLocalVaultIdOrNull(): String? =
        prefs.getString("active_vault_id", null)?.takeIf { it.isNotBlank() }

    fun saveLocalVaultId(vaultId: String) {
        prefs.edit().putString("active_vault_id", vaultId.trim()).apply()
    }

    /**
     * Resolves canonical Owner Vault ID for the active session, migrating safely from `users/{uid}`
     * on first access without breaking existing `users/{uid}` reads/writes.
     */
    suspend fun ensureOwnerVaultBootstrapped(displayName: String = "Learner"): Result<OwnerVault> {
        val user = auth.currentUser
            ?: return Result.failure(IllegalStateException("Google Sign-In required for Cloud Vault bootstrap."))
        val uid = user.uid
        val identity = cryptoManager.getOrCreateDeviceIdentity()
        val existingLocal = getLocalVaultIdOrNull()
        val vaultId = existingLocal ?: "vault_$uid"

        return runCatching {
            val vaultRef = db.collection("ownerVaults").document(vaultId)
            val snap = vaultRef.get().await()
            val nowMs = System.currentTimeMillis()
            if (!snap.exists()) {
                val initialVault = mapOf(
                    "vaultId" to vaultId,
                    "ownerUid" to uid,
                    "memberUids" to listOf(uid),
                    "ownerEmail" to (user.email ?: ""),
                    "displayName" to displayName.ifBlank { user.displayName ?: "Learner" },
                    "wakeAlarmPrimaryDeviceId" to identity.deviceId,
                    "schemaVersion" to 3L,
                    "migratedFromUid" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                vaultRef.set(initialVault, SetOptions.merge()).await()
                appendSecurityAudit(
                    vaultId = vaultId,
                    actorDeviceId = identity.deviceId,
                    targetDeviceId = identity.deviceId,
                    eventType = "VAULT_BOOTSTRAPPED",
                    summary = "Owner Vault initialized and migrated cleanly from users/$uid"
                )
            } else {
                vaultRef.set(
                    mapOf(
                        "memberUids" to FieldValue.arrayUnion(uid),
                        "updatedAt" to FieldValue.serverTimestamp()
                    ),
                    SetOptions.merge()
                ).await()
            }

            // Register this physical device's public key in TrustedDevice registry
            val deviceName = "${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}".trim()
                .ifBlank { "Android Tablet" }
            vaultRef.collection("trustedDevices").document(identity.deviceId).set(
                mapOf(
                    "vaultId" to vaultId,
                    "deviceId" to identity.deviceId,
                    "physicalDeviceKey" to identity.deviceId,
                    "platform" to DevicePlatform.ANDROID.name,
                    "deviceName" to deviceName,
                    "publicKeyBase64" to identity.publicKeyBase64,
                    "keyFingerprint" to identity.fingerprint,
                    "pairingMethod" to "GOOGLE_BOOTSTRAP",
                    "lastSeenAt" to nowMs,
                    "transportCapableLan" to true,
                    "appVersion" to "4.5.0",
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                SetOptions.merge()
            ).await()

            saveLocalVaultId(vaultId)
            val refreshed = vaultRef.get().await().toObject(OwnerVault::class.java)
                ?: OwnerVault(id = vaultId, vaultId = vaultId, ownerUid = uid, displayName = displayName)
            refreshed
        }
    }

    fun observeTrustedDevices(vaultId: String): Flow<List<TrustedDevice>> = flow {
        if (vaultId.isBlank() || auth.currentUser == null) {
            emit(emptyList())
            return@flow
        }
        emitAll(
            db.collection("ownerVaults").document(vaultId)
                .collection("trustedDevices")
                .orderBy("lastSeenAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snap -> snap.toObjects(TrustedDevice::class.java) }
                .catch { emit(emptyList()) }
        )
    }

    fun observePendingInvites(vaultId: String): Flow<List<PairingInvite>> = flow {
        if (vaultId.isBlank() || auth.currentUser == null) {
            emit(emptyList())
            return@flow
        }
        emitAll(
            db.collection("ownerVaults").document(vaultId)
                .collection("pairingInvites")
                .orderBy("expiresAtMs", Query.Direction.DESCENDING)
                .limit(10)
                .snapshots()
                .map { snap -> snap.toObjects(PairingInvite::class.java) }
                .catch { emit(emptyList()) }
        )
    }

    fun observeSecurityAudit(vaultId: String): Flow<List<SecurityAuditEvent>> = flow {
        if (vaultId.isBlank() || auth.currentUser == null) {
            emit(emptyList())
            return@flow
        }
        emitAll(
            db.collection("ownerVaults").document(vaultId)
                .collection("auditLogs")
                .orderBy("occurredAtMs", Query.Direction.DESCENDING)
                .limit(30)
                .snapshots()
                .map { snap -> snap.toObjects(SecurityAuditEvent::class.java) }
                .catch { emit(emptyList()) }
        )
    }

    suspend fun createPairingInvite(
        vaultId: String,
        lanHost: String = "",
        lanPort: Int = 0,
        ttlMinutes: Int = 10
    ): Result<Pair<PairingInvite, QrPairingPayload>> {
        val user = auth.currentUser
            ?: return Result.failure(IllegalStateException("Sign in first to create a cloud pairing invite."))
        val identity = cryptoManager.getOrCreateDeviceIdentity()
        val inviteCode = generateReadablePairingCode()
        val nonce = cryptoManager.generateRandomToken(16)
        val expiresAtMs = System.currentTimeMillis() + ttlMinutes * 60_000L
        val deviceName = "${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}".trim()
            .ifBlank { "Walpad 8G" }

        return runCatching {
            val inviteMap = mapOf(
                "vaultId" to vaultId,
                "inviteCode" to inviteCode,
                "creatorUid" to user.uid,
                "creatorDeviceId" to identity.deviceId,
                "creatorDeviceName" to deviceName,
                "creatorPublicKeyBase64" to identity.publicKeyBase64,
                "challengeNonce" to nonce,
                "status" to PairingStatus.PENDING.name,
                "expiresAtMs" to expiresAtMs,
                "lanEndpoint" to if (lanHost.isNotBlank() && lanPort > 0) "$lanHost:$lanPort" else "",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            val inviteRef = db.collection("ownerVaults").document(vaultId)
                .collection("pairingInvites").document(inviteCode)
            inviteRef.set(inviteMap).await()

            // Mirror lookup index keyed by inviteCode for cross-account joining with exact code + nonce
            db.collection("pairingLookup").document(inviteCode).set(
                mapOf(
                    "vaultId" to vaultId,
                    "inviteCode" to inviteCode,
                    "challengeNonce" to nonce,
                    "creatorPublicKeyBase64" to identity.publicKeyBase64,
                    "creatorDeviceId" to identity.deviceId,
                    "lanEndpoint" to if (lanHost.isNotBlank() && lanPort > 0) "$lanHost:$lanPort" else "",
                    "expiresAtMs" to expiresAtMs,
                    "status" to PairingStatus.PENDING.name,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()

            appendSecurityAudit(
                vaultId = vaultId,
                actorDeviceId = identity.deviceId,
                targetDeviceId = "",
                eventType = "PAIRING_INVITE_CREATED",
                summary = "One-time pairing code $inviteCode created (expires in ${ttlMinutes}m)"
            )

            val invite = PairingInvite(
                id = inviteCode,
                vaultId = vaultId,
                inviteCode = inviteCode,
                creatorDeviceId = identity.deviceId,
                creatorDeviceName = deviceName,
                creatorPublicKeyBase64 = identity.publicKeyBase64,
                challengeNonce = nonce,
                status = PairingStatus.PENDING.name,
                expiresAtMs = expiresAtMs,
                lanEndpoint = if (lanHost.isNotBlank() && lanPort > 0) "$lanHost:$lanPort" else ""
            )
            val qrPayload = QrPairingPayload(
                vaultId = vaultId,
                inviteCode = inviteCode,
                creatorDeviceId = identity.deviceId,
                creatorPublicKeyBase64 = identity.publicKeyBase64,
                challengeNonce = nonce,
                lanHost = lanHost,
                lanPort = lanPort,
                expiresAtMs = expiresAtMs
            )
            invite to qrPayload
        }
    }

    /**
     * Claims a pairing invite by code or scanned QR JSON from a secondary device,
     * providing this device's signed proof-of-possession for the challenge nonce.
     */
    suspend fun claimPairingInvite(codeOrQr: String, deviceLabel: String): Result<String> {
        val user = auth.currentUser
            ?: return Result.failure(IllegalStateException("Sign in on this device before cloud pairing."))
        val qrParsed = QrPairingPayload.parse(codeOrQr)
        val cleanCode = (qrParsed?.inviteCode ?: codeOrQr).trim().uppercase()
        if (cleanCode.length < 6) {
            return Result.failure(IllegalArgumentException("Enter a valid pairing code or scan the QR payload."))
        }

        val identity = cryptoManager.getOrCreateDeviceIdentity()
        return runCatching {
            val lookupSnap = db.collection("pairingLookup").document(cleanCode).get().await()
            if (!lookupSnap.exists()) {
                throw IllegalStateException("Pairing code $cleanCode was not found or expired.")
            }
            val vaultId = lookupSnap.getString("vaultId").orEmpty()
            val nonce = lookupSnap.getString("challengeNonce").orEmpty()
            val expiresAt = lookupSnap.getLong("expiresAtMs") ?: 0L
            if (System.currentTimeMillis() > expiresAt) {
                throw IllegalStateException("Pairing code $cleanCode has expired.")
            }

            val proofInput = "$vaultId|$cleanCode|$nonce|${identity.deviceId}".toByteArray(Charsets.UTF_8)
            val sigB64 = cryptoManager.signDataBase64(proofInput)

            db.collection("ownerVaults").document(vaultId)
                .collection("pairingInvites").document(cleanCode)
                .set(
                    mapOf(
                        "status" to PairingStatus.CLAIMED.name,
                        "claimedByUid" to user.uid,
                        "claimedByDeviceId" to identity.deviceId,
                        "claimedByDeviceName" to deviceLabel.ifBlank { "Android Device" },
                        "claimedByPlatform" to DevicePlatform.ANDROID.name,
                        "claimedPublicKeyBase64" to identity.publicKeyBase64,
                        "claimedSignatureBase64" to sigB64,
                        "updatedAt" to FieldValue.serverTimestamp()
                    ),
                    SetOptions.merge()
                ).await()

            vaultId
        }
    }

    /**
     * Approves a claimed pairing invite after cryptographically verifying the claiming device's
     * ECDSA signature over `vaultId|inviteCode|challengeNonce|claimedDeviceId`.
     */
    suspend fun approveClaimedPairing(vaultId: String, invite: PairingInvite): Result<Unit> {
        if (auth.currentUser == null) return Result.failure(IllegalStateException("Sign-in required."))
        if (invite.claimedByDeviceId.isBlank() || invite.claimedPublicKeyBase64.isBlank()) {
            return Result.failure(IllegalStateException("Claim is incomplete."))
        }
        val proofInput = "${invite.vaultId}|${invite.inviteCode}|${invite.challengeNonce}|${invite.claimedByDeviceId}"
            .toByteArray(Charsets.UTF_8)
        val verified = cryptoManager.verifySignature(
            publicKeyBase64 = invite.claimedPublicKeyBase64,
            data = proofInput,
            signatureBase64 = invite.claimedSignatureBase64
        )
        if (!verified) {
            return Result.failure(SecurityException("Cryptographic signature verification failed for ${invite.claimedByDeviceName}."))
        }

        val actor = cryptoManager.getOrCreateDeviceIdentity()
        return runCatching {
            val nowMs = System.currentTimeMillis()
            val vaultRef = db.collection("ownerVaults").document(vaultId)
            vaultRef.collection("trustedDevices").document(invite.claimedByDeviceId).set(
                mapOf(
                    "vaultId" to vaultId,
                    "deviceId" to invite.claimedByDeviceId,
                    "physicalDeviceKey" to invite.claimedByDeviceId,
                    "platform" to invite.claimedByPlatform.ifBlank { DevicePlatform.WINDOWS.name },
                    "deviceName" to invite.claimedByDeviceName.ifBlank { "HP EliteBook G6" },
                    "publicKeyBase64" to invite.claimedPublicKeyBase64,
                    "keyFingerprint" to cryptoManager.computeFingerprint(invite.claimedPublicKeyBase64),
                    "pairingMethod" to "QR_ECDSA_CHALLENGE",
                    "lastSeenAt" to nowMs,
                    "approvedByDeviceId" to actor.deviceId,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                SetOptions.merge()
            ).await()

            vaultRef.collection("pairingInvites").document(invite.inviteCode).set(
                mapOf(
                    "status" to PairingStatus.APPROVED.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                SetOptions.merge()
            ).await()

            appendSecurityAudit(
                vaultId = vaultId,
                actorDeviceId = actor.deviceId,
                targetDeviceId = invite.claimedByDeviceId,
                eventType = "DEVICE_PAIRED_APPROVED",
                summary = "Approved cryptographic pairing for ${invite.claimedByDeviceName} (${invite.claimedByPlatform})"
            )
        }
    }

    suspend fun revokeTrustedDevice(vaultId: String, targetDeviceId: String): Result<Unit> {
        if (auth.currentUser == null) return Result.failure(IllegalStateException("Sign-in required."))
        val actor = cryptoManager.getOrCreateDeviceIdentity()
        return runCatching {
            val nowMs = System.currentTimeMillis()
            val vaultRef = db.collection("ownerVaults").document(vaultId)
            vaultRef.collection("trustedDevices").document(targetDeviceId).set(
                mapOf(
                    "revokedAt" to nowMs,
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                SetOptions.merge()
            ).await()
            appendSecurityAudit(
                vaultId = vaultId,
                actorDeviceId = actor.deviceId,
                targetDeviceId = targetDeviceId,
                eventType = "DEVICE_REVOKED",
                summary = "Device $targetDeviceId cryptographically revoked from vault"
            )
        }
    }

    private suspend fun appendSecurityAudit(
        vaultId: String,
        actorDeviceId: String,
        targetDeviceId: String,
        eventType: String,
        summary: String
    ) {
        val nowMs = System.currentTimeMillis()
        val id = "aud_${nowMs}_${cryptoManager.randomHex(3)}"
        db.collection("ownerVaults").document(vaultId)
            .collection("auditLogs").document(id)
            .set(
                mapOf(
                    "vaultId" to vaultId,
                    "actorDeviceId" to actorDeviceId,
                    "targetDeviceId" to targetDeviceId,
                    "eventType" to eventType,
                    "summary" to summary,
                    "occurredAtMs" to nowMs,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
    }

    // ---- Phase C Ecosystem Domain Collections (To-dos, Calendar, D-Day, Books, Challenges) ----

    fun observeTodos(uid: String): Flow<List<TodoItem>> = flow {
        if (uid.isBlank() || auth.currentUser == null) {
            emit(emptyList())
            return@flow
        }
        emitAll(
            db.collection("users").document(uid).collection("todos")
                .orderBy("updatedAtMs", Query.Direction.DESCENDING)
                .snapshots()
                .map { it.toObjects(TodoItem::class.java) }
                .catch { emit(emptyList()) }
        )
    }

    suspend fun upsertTodo(uid: String, item: TodoItem): Result<Unit> = runCatching {
        val docId = item.id.ifBlank { "todo_${System.currentTimeMillis()}_${cryptoManager.randomHex(3)}" }
        val nowMs = System.currentTimeMillis()
        val identity = cryptoManager.getOrCreateDeviceIdentity()
        db.collection("users").document(uid).collection("todos").document(docId).set(
            mapOf(
                "userId" to uid,
                "vaultId" to (getLocalVaultIdOrNull() ?: "vault_$uid"),
                "subjectId" to item.subjectId,
                "subjectName" to item.subjectName,
                "title" to item.title.take(240),
                "notes" to item.notes.take(800),
                "dueDateKey" to item.dueDateKey,
                "completed" to item.completed,
                "completedAtMs" to if (item.completed) (item.completedAtMs.takeIf { it > 0 } ?: nowMs) else 0L,
                "priority" to item.priority,
                "sortOrder" to item.sortOrder,
                "updatedByDeviceId" to identity.deviceId,
                "updatedAtMs" to nowMs,
                "updatedAt" to FieldValue.serverTimestamp()
            ),
            SetOptions.merge()
        ).await()
    }

    suspend fun deleteTodo(uid: String, todoId: String): Result<Unit> = runCatching {
        db.collection("users").document(uid).collection("todos").document(todoId).delete().await()
    }

    fun observeCalendarEvents(uid: String): Flow<List<CalendarStudyEvent>> = flow {
        if (uid.isBlank() || auth.currentUser == null) {
            emit(emptyList())
            return@flow
        }
        emitAll(
            db.collection("users").document(uid).collection("calendarEvents")
                .orderBy("dateKey", Query.Direction.ASCENDING)
                .snapshots()
                .map { it.toObjects(CalendarStudyEvent::class.java) }
                .catch { emit(emptyList()) }
        )
    }

    suspend fun upsertCalendarEvent(uid: String, event: CalendarStudyEvent): Result<Unit> = runCatching {
        val docId = event.id.ifBlank { "cal_${System.currentTimeMillis()}_${cryptoManager.randomHex(3)}" }
        val nowMs = System.currentTimeMillis()
        val identity = cryptoManager.getOrCreateDeviceIdentity()
        db.collection("users").document(uid).collection("calendarEvents").document(docId).set(
            mapOf(
                "userId" to uid,
                "vaultId" to (getLocalVaultIdOrNull() ?: "vault_$uid"),
                "title" to event.title.take(200),
                "subjectId" to event.subjectId,
                "dateKey" to event.dateKey,
                "startTimeMinutes" to event.startTimeMinutes,
                "durationMinutes" to event.durationMinutes,
                "eventType" to event.eventType,
                "completed" to event.completed,
                "updatedByDeviceId" to identity.deviceId,
                "updatedAtMs" to nowMs,
                "updatedAt" to FieldValue.serverTimestamp()
            ),
            SetOptions.merge()
        ).await()
    }

    suspend fun deleteCalendarEvent(uid: String, eventId: String): Result<Unit> = runCatching {
        db.collection("users").document(uid).collection("calendarEvents").document(eventId).delete().await()
    }

    fun observeDDays(uid: String): Flow<List<DDayCountdown>> = flow {
        if (uid.isBlank() || auth.currentUser == null) {
            emit(emptyList())
            return@flow
        }
        emitAll(
            db.collection("users").document(uid).collection("ddays")
                .orderBy("targetDateKey", Query.Direction.ASCENDING)
                .snapshots()
                .map { it.toObjects(DDayCountdown::class.java) }
                .catch { emit(emptyList()) }
        )
    }

    suspend fun upsertDDay(uid: String, item: DDayCountdown): Result<Unit> = runCatching {
        val docId = item.id.ifBlank { "dday_${System.currentTimeMillis()}_${cryptoManager.randomHex(3)}" }
        db.collection("users").document(uid).collection("ddays").document(docId).set(
            mapOf(
                "userId" to uid,
                "vaultId" to (getLocalVaultIdOrNull() ?: "vault_$uid"),
                "title" to item.title.take(120),
                "targetDateKey" to item.targetDateKey,
                "isPrimary" to item.isPrimary,
                "colorIndex" to item.colorIndex,
                "updatedAtMs" to System.currentTimeMillis(),
                "updatedAt" to FieldValue.serverTimestamp()
            ),
            SetOptions.merge()
        ).await()
    }

    suspend fun deleteDDay(uid: String, id: String): Result<Unit> = runCatching {
        db.collection("users").document(uid).collection("ddays").document(id).delete().await()
    }

    fun observeBooks(uid: String): Flow<List<StudyBookRecord>> = flow {
        if (uid.isBlank() || auth.currentUser == null) {
            emit(emptyList())
            return@flow
        }
        emitAll(
            db.collection("users").document(uid).collection("books")
                .orderBy("updatedAtMs", Query.Direction.DESCENDING)
                .snapshots()
                .map { it.toObjects(StudyBookRecord::class.java) }
                .catch { emit(emptyList()) }
        )
    }

    suspend fun upsertBook(uid: String, book: StudyBookRecord): Result<Unit> = runCatching {
        val docId = book.id.ifBlank { "book_${System.currentTimeMillis()}_${cryptoManager.randomHex(3)}" }
        db.collection("users").document(uid).collection("books").document(docId).set(
            mapOf(
                "userId" to uid,
                "vaultId" to (getLocalVaultIdOrNull() ?: "vault_$uid"),
                "title" to book.title.take(160),
                "subjectId" to book.subjectId,
                "subjectName" to book.subjectName,
                "totalPages" to book.totalPages.coerceAtLeast(1),
                "currentPage" to book.currentPage.coerceIn(0, book.totalPages.coerceAtLeast(1)),
                "updatedAtMs" to System.currentTimeMillis(),
                "updatedAt" to FieldValue.serverTimestamp()
            ),
            SetOptions.merge()
        ).await()
    }

    suspend fun deleteBook(uid: String, bookId: String): Result<Unit> = runCatching {
        db.collection("users").document(uid).collection("books").document(bookId).delete().await()
    }

    fun observeChallenges(uid: String): Flow<List<StudyChallengeItem>> = flow {
        if (uid.isBlank() || auth.currentUser == null) {
            emit(emptyList())
            return@flow
        }
        emitAll(
            db.collection("users").document(uid).collection("challenges")
                .orderBy("updatedAtMs", Query.Direction.DESCENDING)
                .snapshots()
                .map { it.toObjects(StudyChallengeItem::class.java) }
                .catch { emit(emptyList()) }
        )
    }

    suspend fun upsertChallenge(uid: String, challenge: StudyChallengeItem): Result<Unit> = runCatching {
        val docId = challenge.id.ifBlank { "chal_${System.currentTimeMillis()}_${cryptoManager.randomHex(3)}" }
        db.collection("users").document(uid).collection("challenges").document(docId).set(
            mapOf(
                "userId" to uid,
                "vaultId" to (getLocalVaultIdOrNull() ?: "vault_$uid"),
                "title" to challenge.title.take(160),
                "category" to challenge.category,
                "description" to challenge.description.take(400),
                "targetValue" to challenge.targetValue.coerceAtLeast(1),
                "currentProgress" to challenge.currentProgress.coerceAtLeast(0),
                "unitLabel" to challenge.unitLabel,
                "isOfficial" to challenge.isOfficial,
                "joined" to challenge.joined,
                "updatedAtMs" to System.currentTimeMillis(),
                "updatedAt" to FieldValue.serverTimestamp()
            ),
            SetOptions.merge()
        ).await()
    }

    private fun generateReadablePairingCode(): String {
        val alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        val raw = cryptoManager.randomHex(4)
        val sb = StringBuilder()
        for (i in 0 until 8) {
            val byteVal = raw.substring((i * 2) % raw.length, ((i * 2) % raw.length) + 2).toInt(16)
            sb.append(alphabet[byteVal % alphabet.length])
        }
        return sb.toString()
    }
}
