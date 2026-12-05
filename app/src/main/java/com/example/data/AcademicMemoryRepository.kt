package com.example.data

import android.util.Log
import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.example.model.AcademicRecord
import com.example.model.AcademicValidation
import com.example.model.AccountabilityMode
import com.example.model.AppLanguage
import com.example.model.MemoryCategory
import com.example.model.MemorySource
import com.example.model.OnboardingSubmission
import com.example.model.PersonalMemory
import com.example.model.SyncStatus
import com.example.model.UserProfile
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

class AcademicMemoryRepository(
    private val db: FirebaseFirestore,
    private val localCache: LocalAcademicCache? = null,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private companion object {
        const val TAG = "AcademicMemoryRepo"
    }

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("Google Sign-In required before accessing NOVA cloud memory.")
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

    fun observeMemories(userId: String): Flow<List<PersonalMemory>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val path = "users/$userId/memories"
        emitAll(
            db.collection("users").document(userId).collection("memories")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .limit(120)
                .snapshots()
                .map { snapshot ->
                    val items = snapshot.toObjects(
                        PersonalMemory::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                    localCache?.saveMemories(userId, items, SyncStatus.SYNCED)
                    items
                }
                .catch { error ->
                    val cached = localCache?.loadSnapshot(userId)?.memories
                    if (cached != null) {
                        Log.w(TAG, "Using cached memories after stream error: ${error.message}")
                        emit(cached)
                    } else {
                        unwrapAndLogError<List<PersonalMemory>>(userId, path, OperationType.LIST, error)
                    }
                }
        )
    }

    fun observeAcademicRecords(userId: String): Flow<List<AcademicRecord>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val path = "users/$userId/academicRecords"
        emitAll(
            db.collection("users").document(userId).collection("academicRecords")
                .orderBy("examDateKey", Query.Direction.DESCENDING)
                .limit(120)
                .snapshots()
                .map { snapshot ->
                    val items = snapshot.toObjects(
                        AcademicRecord::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                    localCache?.saveRecords(userId, items, SyncStatus.SYNCED)
                    items
                }
                .catch { error ->
                    val cached = localCache?.loadSnapshot(userId)?.records
                    if (cached != null) {
                        Log.w(TAG, "Using cached academic records after stream error: ${error.message}")
                        emit(cached)
                    } else {
                        unwrapAndLogError<List<AcademicRecord>>(userId, path, OperationType.LIST, error)
                    }
                }
        )
    }

    suspend fun saveOnboardingProfile(
        currentProfile: UserProfile,
        submission: OnboardingSubmission
    ): Result<Unit> {
        val activeUid = auth.currentUser?.uid ?: currentProfile.userId
        val path = "users/$activeUid"
        val cleanName = submission.displayName.trim().ifBlank { currentProfile.displayName }.take(60)
        val cleanBoard = submission.educationBoard.trim().ifBlank { "Dhaka" }.take(60)
        val cleanCollege = submission.collegeName.trim().take(120)
        val cleanTarget = submission.mainAcademicTarget.trim().take(120)
        val cleanAdmission = submission.admissionGoal.trim().take(120)
        val cleanSchedule = submission.collegeScheduleSummary.trim().take(180)
        val clampedYear = submission.examYear.coerceIn(2025, 2035).toLong()
        val clampedDaily = submission.dailyTargetMinutes.coerceIn(15, 720).toLong()
        val clampedWeekly = submission.weeklyTargetHours.coerceIn(1, 84).toLong()

        val updatedLocal = currentProfile.copy(
            displayName = cleanName,
            country = "Bangladesh",
            educationBoard = cleanBoard,
            collegeName = cleanCollege,
            academicLevel = "HSC",
            academicGroup = "Science",
            examYear = clampedYear,
            mainAcademicTarget = cleanTarget,
            admissionGoal = cleanAdmission,
            collegeScheduleSummary = cleanSchedule,
            dailyTargetMinutes = clampedDaily,
            weeklyTargetHours = clampedWeekly,
            preferredLanguage = submission.preferredLanguage.code,
            accountabilityMode = submission.accountabilityMode.name,
            onboardingCompleted = true
        )
        localCache?.saveProfile(activeUid, updatedLocal, SyncStatus.PENDING_SYNC)

        return try {
            val signedInUid = requireUserId()
            db.collection("users").document(signedInUid).update(
                mapOf(
                    "displayName" to cleanName,
                    "country" to "Bangladesh",
                    "educationBoard" to cleanBoard,
                    "collegeName" to cleanCollege,
                    "academicLevel" to "HSC",
                    "academicGroup" to "Science",
                    "examYear" to clampedYear,
                    "mainAcademicTarget" to cleanTarget,
                    "admissionGoal" to cleanAdmission,
                    "collegeScheduleSummary" to cleanSchedule,
                    "dailyTargetMinutes" to clampedDaily,
                    "weeklyTargetHours" to clampedWeekly,
                    "preferredLanguage" to submission.preferredLanguage.code,
                    "accountabilityMode" to submission.accountabilityMode.name,
                    "onboardingCompleted" to true,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            // Seed deduplicated initial confirmed USER memories from onboarding answers
            val starterMemories = buildList {
                add(
                    Triple(
                        MemoryCategory.ACADEMIC,
                        "HSC Science Board",
                        "HSC $clampedYear • Science • $cleanBoard Board" +
                            if (cleanCollege.isNotBlank()) " ($cleanCollege)" else ""
                    )
                )
                if (cleanTarget.isNotBlank()) {
                    add(Triple(MemoryCategory.GOAL, "Primary HSC Target", cleanTarget))
                }
                if (cleanAdmission.isNotBlank()) {
                    add(Triple(MemoryCategory.GOAL, "Admission Goal", cleanAdmission))
                }
                if (cleanSchedule.isNotBlank()) {
                    add(Triple(MemoryCategory.SCHEDULE, "College & Coaching Hours", cleanSchedule))
                }
                add(
                    Triple(
                        MemoryCategory.PREFERENCE,
                        "Accountability & Language",
                        "${submission.accountabilityMode.label} accountability • ${submission.preferredLanguage.displayLabel}"
                    )
                )
            }
            starterMemories.forEach { (cat, title, content) ->
                upsertMemory(
                    category = cat,
                    title = title,
                    content = content,
                    source = MemorySource.USER,
                    confirmedByUser = true
                )
            }

            localCache?.saveProfile(signedInUid, updatedLocal, SyncStatus.SYNCED)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            localCache?.updateSyncStatus(activeUid, SyncStatus.SYNC_FAILED)
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateLanguageAndMode(
        profile: UserProfile,
        language: AppLanguage,
        mode: AccountabilityMode
    ): Result<Unit> {
        val activeUid = auth.currentUser?.uid ?: profile.userId
        val next = profile.copy(
            preferredLanguage = language.code,
            accountabilityMode = mode.name
        )
        localCache?.saveProfile(activeUid, next, SyncStatus.PENDING_SYNC)
        val path = "users/$activeUid"
        return try {
            val signedInUid = requireUserId()
            db.collection("users").document(signedInUid).update(
                mapOf(
                    "preferredLanguage" to language.code,
                    "accountabilityMode" to mode.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            localCache?.saveProfile(signedInUid, next, SyncStatus.SYNCED)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            localCache?.updateSyncStatus(activeUid, SyncStatus.SYNC_FAILED)
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun upsertMemory(
        existingId: String = "",
        category: MemoryCategory,
        title: String,
        content: String,
        source: MemorySource = MemorySource.USER,
        confirmedByUser: Boolean = true,
        active: Boolean = true
    ): Result<String> {
        val cleanTitle = title.trim().take(80)
        val cleanContent = content.trim().take(400)
        if (cleanTitle.isEmpty() || cleanContent.isEmpty()) {
            return Result.failure(IllegalArgumentException("Memory title and details cannot be blank."))
        }

        val activeUid = auth.currentUser?.uid.orEmpty()
        // Deterministic ID prevents duplicate copies of the same normalized memory
        val docId = existingId.trim().takeIf { it.isNotBlank() }
            ?: AcademicValidation.normalizeMemoryKey(category.name, cleanTitle)
        val enforcedConfirmed = AcademicValidation.resolveConfirmedFlag(source, confirmedByUser)

        val localItem = PersonalMemory(
            id = docId,
            userId = activeUid,
            category = category.name,
            title = cleanTitle,
            content = cleanContent,
            source = source.name,
            confirmedByUser = enforcedConfirmed,
            active = active
        )
        if (activeUid.isNotBlank()) {
            localCache?.upsertLocalMemory(activeUid, localItem, SyncStatus.PENDING_SYNC)
        }

        val path = "users/${activeUid.ifBlank { "unauthenticated" }}/memories/$docId"
        return try {
            val signedInUid = requireUserId()
            val docRef = db.collection("users").document(signedInUid)
                .collection("memories").document(docId)
            val snap = docRef.get().await()
            if (snap.exists()) {
                docRef.update(
                    mapOf(
                        "category" to category.name,
                        "title" to cleanTitle,
                        "content" to cleanContent,
                        "confirmedByUser" to enforcedConfirmed,
                        "active" to active,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to signedInUid,
                        "category" to category.name,
                        "title" to cleanTitle,
                        "content" to cleanContent,
                        "source" to source.name,
                        "confirmedByUser" to enforcedConfirmed,
                        "active" to active,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            localCache?.updateSyncStatus(signedInUid, SyncStatus.SYNCED)
            Result.success(docId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (activeUid.isNotBlank()) {
                localCache?.updateSyncStatus(activeUid, SyncStatus.SYNC_FAILED)
            }
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun confirmMemory(memory: PersonalMemory): Result<Unit> {
        val activeUid = auth.currentUser?.uid ?: memory.userId
        val path = "users/$activeUid/memories/${memory.id}"
        localCache?.upsertLocalMemory(activeUid, memory.copy(confirmedByUser = true), SyncStatus.PENDING_SYNC)
        return try {
            val signedInUid = requireUserId()
            db.collection("users").document(signedInUid)
                .collection("memories").document(memory.id)
                .update(
                    mapOf(
                        "confirmedByUser" to true,
                        "active" to true,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            localCache?.updateSyncStatus(signedInUid, SyncStatus.SYNCED)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            localCache?.updateSyncStatus(activeUid, SyncStatus.SYNC_FAILED)
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteMemory(memoryId: String): Result<Unit> {
        val cleanId = memoryId.trim().take(120)
        if (cleanId.isBlank()) return Result.success(Unit)
        val activeUid = auth.currentUser?.uid.orEmpty()
        if (activeUid.isNotBlank()) {
            localCache?.removeLocalMemory(activeUid, cleanId, SyncStatus.PENDING_SYNC)
        }
        val path = "users/${activeUid.ifBlank { "unauthenticated" }}/memories/$cleanId"
        return try {
            val signedInUid = requireUserId()
            db.collection("users").document(signedInUid)
                .collection("memories").document(cleanId)
                .delete()
                .await()
            localCache?.updateSyncStatus(signedInUid, SyncStatus.SYNCED)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (activeUid.isNotBlank()) {
                localCache?.updateSyncStatus(activeUid, SyncStatus.SYNC_FAILED)
            }
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun upsertAcademicRecord(
        existingId: String = "",
        examTitle: String,
        subjectName: String,
        examDateKey: String,
        marks: Double,
        maxMarks: Double,
        topicNotes: String,
        source: MemorySource = MemorySource.USER
    ): Result<String> {
        val validationError = AcademicValidation.validateAcademicRecord(
            examTitle = examTitle,
            subjectName = subjectName,
            examDateKey = examDateKey,
            marks = marks,
            maxMarks = maxMarks
        )
        if (validationError != null) {
            return Result.failure(IllegalArgumentException(validationError))
        }

        val activeUid = auth.currentUser?.uid.orEmpty()
        val cleanTitle = examTitle.trim().take(100)
        val cleanSubject = subjectName.trim().take(80)
        val cleanDate = examDateKey.trim()
        val cleanNotes = topicNotes.trim().take(300)
        val grade = AcademicValidation.computeGradeLabel(marks, maxMarks)

        val recordsCol = db.collection("users").document(activeUid.ifBlank { "offline" }).collection("academicRecords")
        val docRef = if (existingId.isNotBlank()) recordsCol.document(existingId.trim().take(120)) else recordsCol.document()
        val docId = docRef.id

        val localItem = AcademicRecord(
            id = docId,
            userId = activeUid,
            examTitle = cleanTitle,
            subjectName = cleanSubject,
            examDateKey = cleanDate,
            marks = marks,
            maxMarks = maxMarks,
            grade = grade,
            topicNotes = cleanNotes,
            source = source.name
        )
        if (activeUid.isNotBlank()) {
            localCache?.upsertLocalRecord(activeUid, localItem, SyncStatus.PENDING_SYNC)
        }

        val path = "users/${activeUid.ifBlank { "unauthenticated" }}/academicRecords/$docId"
        return try {
            val signedInUid = requireUserId()
            val signedRef = db.collection("users").document(signedInUid)
                .collection("academicRecords").document(docId)
            val snap = signedRef.get().await()
            if (snap.exists()) {
                signedRef.update(
                    mapOf(
                        "examTitle" to cleanTitle,
                        "subjectName" to cleanSubject,
                        "examDateKey" to cleanDate,
                        "marks" to marks,
                        "maxMarks" to maxMarks,
                        "grade" to grade,
                        "topicNotes" to cleanNotes,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                signedRef.set(
                    mapOf(
                        "userId" to signedInUid,
                        "examTitle" to cleanTitle,
                        "subjectName" to cleanSubject,
                        "examDateKey" to cleanDate,
                        "marks" to marks,
                        "maxMarks" to maxMarks,
                        "grade" to grade,
                        "topicNotes" to cleanNotes,
                        "source" to source.name,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            localCache?.updateSyncStatus(signedInUid, SyncStatus.SYNCED)
            Result.success(docId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (activeUid.isNotBlank()) {
                localCache?.updateSyncStatus(activeUid, SyncStatus.SYNC_FAILED)
            }
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteAcademicRecord(recordId: String): Result<Unit> {
        val cleanId = recordId.trim().take(120)
        if (cleanId.isBlank()) return Result.success(Unit)
        val activeUid = auth.currentUser?.uid.orEmpty()
        if (activeUid.isNotBlank()) {
            localCache?.removeLocalRecord(activeUid, cleanId, SyncStatus.PENDING_SYNC)
        }
        val path = "users/${activeUid.ifBlank { "unauthenticated" }}/academicRecords/$cleanId"
        return try {
            val signedInUid = requireUserId()
            db.collection("users").document(signedInUid)
                .collection("academicRecords").document(cleanId)
                .delete()
                .await()
            localCache?.updateSyncStatus(signedInUid, SyncStatus.SYNCED)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (activeUid.isNotBlank()) {
                localCache?.updateSyncStatus(activeUid, SyncStatus.SYNC_FAILED)
            }
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }
}
