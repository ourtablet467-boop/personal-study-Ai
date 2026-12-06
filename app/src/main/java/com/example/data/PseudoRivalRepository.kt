package com.example.data

import android.util.Log
import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.example.model.DayOfWeekKey
import com.example.model.PseudoRivalPreset
import com.example.model.PseudoRivalProfile
import com.example.model.RivalAvatarStyle
import com.example.model.RivalDifficulty
import com.example.model.RivalStudyWindow
import com.example.rivals.PseudoRivalSimulationEngine
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class PseudoRivalRepository(
    private val db: FirebaseFirestore,
    private val localCache: LocalPseudoRivalCache? = null,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private companion object {
        const val TAG = "PseudoRivalRepo"
    }

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("Google Sign-In required before managing pseudo rivals.")
    }

    private fun <T> unwrapAndLogError(
        uid: String,
        path: String,
        operationType: OperationType,
        error: Throwable
    ): Nothing {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, operationType, path)
        }
        throw error
    }

    fun observePseudoRivals(userId: String): Flow<List<PseudoRivalProfile>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val path = "users/$userId/pseudoRivals"
        emitAll(
            db.collection("users").document(userId).collection("pseudoRivals")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .limit(60)
                .snapshots()
                .map { snapshot ->
                    val items = snapshot.toObjects(
                        PseudoRivalProfile::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                    localCache?.saveRivals(userId, items)
                    items
                }
                .catch { error ->
                    Log.w(TAG, "PseudoRivals stream fallback after error: ${error.message}")
                    if (localCache != null) {
                        emitAll(localCache.observeRivals(userId))
                    } else {
                        unwrapAndLogError<List<PseudoRivalProfile>>(userId, path, OperationType.LIST, error)
                    }
                }
        )
    }

    suspend fun upsertRival(
        profile: PseudoRivalProfile,
        existingList: List<PseudoRivalProfile> = emptyList()
    ): Result<String> {
        val cleanName = profile.displayName.trim().take(60)
        if (cleanName.isBlank()) {
            return Result.failure(IllegalArgumentException("Competitor name is required."))
        }

        val activeUid = auth.currentUser?.uid ?: profile.userId
        val sanitized = sanitize(profile, activeUid)
        val col = db.collection("users").document(activeUid.ifBlank { "offline" }).collection("pseudoRivals")
        val docRef = if (sanitized.id.isNotBlank()) {
            col.document(sanitized.id.take(120))
        } else {
            col.document()
        }
        val docId = docRef.id
        val localSaved = sanitized.copy(id = docId, userId = activeUid)

        if (activeUid.isNotBlank() && localCache != null) {
            val nextList = (listOf(localSaved) + existingList.filterNot { it.id == docId })
            localCache.saveRivals(activeUid, nextList)
        }

        val path = "users/${activeUid.ifBlank { "unauthenticated" }}/pseudoRivals/$docId"
        return try {
            val signedInUid = requireUserId()
            val signedRef = db.collection("users").document(signedInUid)
                .collection("pseudoRivals").document(docId)
            val snap = signedRef.get().await()
            val payload = toFirestoreMap(localSaved.copy(userId = signedInUid), isCreate = !snap.exists())
            if (snap.exists()) {
                signedRef.update(payload).await()
            } else {
                signedRef.set(payload).await()
            }
            Result.success(docId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun setPaused(
        rival: PseudoRivalProfile,
        paused: Boolean,
        existingList: List<PseudoRivalProfile> = emptyList()
    ): Result<Unit> {
        val activeUid = auth.currentUser?.uid ?: rival.userId
        if (activeUid.isNotBlank() && localCache != null) {
            localCache.saveRivals(
                activeUid,
                existingList.map { if (it.id == rival.id) it.copy(paused = paused) else it }
            )
        }
        val path = "users/$activeUid/pseudoRivals/${rival.id}"
        return try {
            val signedInUid = requireUserId()
            db.collection("users").document(signedInUid)
                .collection("pseudoRivals").document(rival.id)
                .update(
                    mapOf(
                        "paused" to paused,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun setArchived(
        rival: PseudoRivalProfile,
        archived: Boolean,
        existingList: List<PseudoRivalProfile> = emptyList()
    ): Result<Unit> {
        val activeUid = auth.currentUser?.uid ?: rival.userId
        if (activeUid.isNotBlank() && localCache != null) {
            localCache.saveRivals(
                activeUid,
                existingList.map { if (it.id == rival.id) it.copy(archived = archived) else it }
            )
        }
        val path = "users/$activeUid/pseudoRivals/${rival.id}"
        return try {
            val signedInUid = requireUserId()
            db.collection("users").document(signedInUid)
                .collection("pseudoRivals").document(rival.id)
                .update(
                    mapOf(
                        "archived" to archived,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun resetHistory(
        rival: PseudoRivalProfile,
        existingList: List<PseudoRivalProfile> = emptyList()
    ): Result<Unit> {
        val nowMs = System.currentTimeMillis()
        val activeUid = auth.currentUser?.uid ?: rival.userId
        if (activeUid.isNotBlank() && localCache != null) {
            localCache.saveRivals(
                activeUid,
                existingList.map { if (it.id == rival.id) it.copy(historyResetEpochMs = nowMs) else it }
            )
        }
        val path = "users/$activeUid/pseudoRivals/${rival.id}"
        return try {
            val signedInUid = requireUserId()
            db.collection("users").document(signedInUid)
                .collection("pseudoRivals").document(rival.id)
                .update(
                    mapOf(
                        "historyResetEpochMs" to nowMs,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteRival(
        rivalId: String,
        existingList: List<PseudoRivalProfile> = emptyList()
    ): Result<Unit> {
        val cleanId = rivalId.trim().take(120)
        if (cleanId.isBlank()) return Result.success(Unit)
        val activeUid = auth.currentUser?.uid.orEmpty()
        if (activeUid.isNotBlank() && localCache != null) {
            localCache.saveRivals(activeUid, existingList.filterNot { it.id == cleanId })
        }
        val path = "users/${activeUid.ifBlank { "unauthenticated" }}/pseudoRivals/$cleanId"
        return try {
            val signedInUid = requireUserId()
            db.collection("users").document(signedInUid)
                .collection("pseudoRivals").document(cleanId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun addStarterRivals(existingList: List<PseudoRivalProfile>): Result<Int> {
        val activeUid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Sign in required."))
        val existingIds = existingList.map { it.id }.toSet()
        val starters = PseudoRivalSimulationEngine.starterSampleRivals(activeUid)
            .filter { it.id !in existingIds }
        var added = 0
        for (starter in starters) {
            val res = upsertRival(starter, existingList)
            if (res.isSuccess) added++
        }
        return Result.success(added)
    }

    private fun sanitize(raw: PseudoRivalProfile, uid: String): PseudoRivalProfile {
        val minDaily = raw.dailyTargetMinMin.coerceIn(30L, 420L)
        val maxDaily = raw.dailyTargetMaxMin.coerceIn(minDaily, PseudoRivalSimulationEngine.MAX_HEALTHY_DAILY_MINUTES.toLong())
        val sessMin = raw.sessionMinMinutes.coerceIn(20L, 90L)
        val sessMax = raw.sessionMaxMinutes.coerceIn(sessMin, 95L)
        val sessCountMin = raw.dailySessionsMin.coerceIn(1L, 8L)
        val sessCountMax = raw.dailySessionsMax.coerceIn(sessCountMin, 10L)
        val restDay = DayOfWeekKey.entries.firstOrNull { it.name == raw.restDayKey }?.name ?: DayOfWeekKey.FRI.name

        return raw.copy(
            userId = uid,
            displayName = raw.displayName.trim().take(60),
            nickname = raw.nickname.trim().take(30),
            avatarStyle = RivalAvatarStyle.fromWire(raw.avatarStyle).name,
            colorThemeIndex = raw.colorThemeIndex.coerceIn(0L, 5L),
            bio = raw.bio.trim().take(240),
            academicLevel = raw.academicLevel.trim().ifBlank { "HSC" }.take(40),
            examYear = raw.examYear.coerceIn(2024L, 2040L),
            academicGroup = raw.academicGroup.trim().ifBlank { "Science" }.take(40),
            subjectsCsv = raw.subjectsCsv.trim().ifBlank { "Physics, Chemistry, Higher Math" }.take(240),
            strongSubjectsCsv = raw.strongSubjectsCsv.trim().take(160),
            weakSubjectsCsv = raw.weakSubjectsCsv.trim().take(160),
            goalNote = raw.goalNote.trim().take(140),
            preset = PseudoRivalPreset.fromWire(raw.preset).name,
            difficulty = RivalDifficulty.fromWire(raw.difficulty).name,
            dailyTargetMinMin = minDaily,
            dailyTargetMaxMin = maxDaily,
            weeklyTargetHours = raw.weeklyTargetHours.coerceIn(1L, 56L),
            preferredStudyWindow = RivalStudyWindow.fromWire(raw.preferredStudyWindow).name,
            sessionMinMinutes = sessMin,
            sessionMaxMinutes = sessMax,
            breakMinutes = raw.breakMinutes.coerceIn(5L, 20L),
            dailySessionsMin = sessCountMin,
            dailySessionsMax = sessCountMax,
            restDayKey = restDay,
            consistencyPercent = raw.consistencyPercent.coerceIn(20L, 96L),
            variabilityPercent = raw.variabilityPercent.coerceIn(0L, 45L),
            historyResetEpochMs = raw.historyResetEpochMs.coerceAtLeast(0L)
        )
    }

    private fun toFirestoreMap(item: PseudoRivalProfile, isCreate: Boolean): Map<String, Any> {
        val map = mutableMapOf<String, Any>(
            "displayName" to item.displayName,
            "nickname" to item.nickname,
            "avatarStyle" to item.avatarStyle,
            "colorThemeIndex" to item.colorThemeIndex,
            "bio" to item.bio,
            "academicLevel" to item.academicLevel,
            "examYear" to item.examYear,
            "academicGroup" to item.academicGroup,
            "subjectsCsv" to item.subjectsCsv,
            "strongSubjectsCsv" to item.strongSubjectsCsv,
            "weakSubjectsCsv" to item.weakSubjectsCsv,
            "goalNote" to item.goalNote,
            "preset" to item.preset,
            "difficulty" to item.difficulty,
            "dailyTargetMinMin" to item.dailyTargetMinMin,
            "dailyTargetMaxMin" to item.dailyTargetMaxMin,
            "weeklyTargetHours" to item.weeklyTargetHours,
            "preferredStudyWindow" to item.preferredStudyWindow,
            "sessionMinMinutes" to item.sessionMinMinutes,
            "sessionMaxMinutes" to item.sessionMaxMinutes,
            "breakMinutes" to item.breakMinutes,
            "dailySessionsMin" to item.dailySessionsMin,
            "dailySessionsMax" to item.dailySessionsMax,
            "restDayKey" to item.restDayKey,
            "consistencyPercent" to item.consistencyPercent,
            "variabilityPercent" to item.variabilityPercent,
            "paused" to item.paused,
            "archived" to item.archived,
            "historyResetEpochMs" to item.historyResetEpochMs,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (isCreate) {
            map["userId"] = item.userId
            map["createdAt"] = FieldValue.serverTimestamp()
        }
        return map
    }
}
