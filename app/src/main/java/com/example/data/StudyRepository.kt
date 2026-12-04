package com.example.data

import android.content.Context
import com.example.R
import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.example.model.CompanionMessage
import com.example.model.CompanionMood
import com.example.model.DayOfWeekKey
import com.example.model.FocusOutcome
import com.example.model.MessageSender
import com.example.model.MessageType
import com.example.model.StudyLog
import com.example.model.StudySubject
import com.example.model.StudyTopic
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

class StudyRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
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

    fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val path = "users/$userId"
        emitAll(
            db.collection("users").document(userId)
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            UserProfile::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    } else {
                        null
                    }
                }
                .catch { error ->
                    unwrapAndLogError<UserProfile?>(userId, path, OperationType.GET, error)
                }
        )
    }

    fun observeSubjects(userId: String): Flow<List<StudySubject>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val path = "users/$userId/subjects"
        emitAll(
            db.collection("users").document(userId).collection("subjects")
                .orderBy("createdAt", Query.Direction.ASCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        StudySubject::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    unwrapAndLogError<List<StudySubject>>(userId, path, OperationType.LIST, error)
                }
        )
    }

    fun observeTopics(userId: String): Flow<List<StudyTopic>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val path = "users/$userId/topics"
        emitAll(
            db.collection("users").document(userId).collection("topics")
                .orderBy("createdAt", Query.Direction.ASCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        StudyTopic::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    unwrapAndLogError<List<StudyTopic>>(userId, path, OperationType.LIST, error)
                }
        )
    }

    fun observeStudyLogs(userId: String): Flow<List<StudyLog>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val path = "users/$userId/studyLogs"
        emitAll(
            db.collection("users").document(userId).collection("studyLogs")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        StudyLog::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    unwrapAndLogError<List<StudyLog>>(userId, path, OperationType.LIST, error)
                }
        )
    }

    fun observeCompanionMessages(userId: String): Flow<List<CompanionMessage>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val path = "users/$userId/companionMessages"
        emitAll(
            db.collection("users").document(userId).collection("companionMessages")
                .orderBy("createdAt", Query.Direction.ASCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        CompanionMessage::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    unwrapAndLogError<List<CompanionMessage>>(userId, path, OperationType.LIST, error)
                }
        )
    }

    suspend fun ensureUserProfile(defaultDisplayName: String): Result<Unit> {
        val uid = auth.currentUser?.uid
        val path = "users/${uid ?: "unauthenticated"}"
        return try {
            val activeUid = requireUserId()
            val docRef = db.collection("users").document(activeUid)
            val snapshot = docRef.get().await()
            if (!snapshot.exists()) {
                val safeName = defaultDisplayName.trim().ifBlank { "Learner" }.take(60)
                val payload = mapOf(
                    "userId" to activeUid,
                    "displayName" to safeName,
                    "companionName" to "Sprout",
                    "dailyTargetMinutes" to 120L,
                    "weeklyTargetHours" to 14L,
                    "nightlyCheckInHour" to 20L,
                    "nightlyCheckInMinute" to 0L,
                    "focusReminderEnabled" to true,
                    "appBlockHookEnabled" to false,
                    "activityMonitorHookEnabled" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateUserProfile(
        displayName: String,
        companionName: String,
        dailyTargetMinutes: Int,
        weeklyTargetHours: Int,
        nightlyCheckInHour: Int,
        nightlyCheckInMinute: Int,
        focusReminderEnabled: Boolean,
        appBlockHookEnabled: Boolean,
        activityMonitorHookEnabled: Boolean
    ): Result<Unit> {
        val uid = auth.currentUser?.uid
        val path = "users/${uid ?: "unauthenticated"}"
        return try {
            val activeUid = requireUserId()
            val cleanDisplay = displayName.trim().ifBlank { "Learner" }.take(60)
            val cleanCompanion = companionName.trim().ifBlank { "Sprout" }.take(30)
            val clampedDaily = dailyTargetMinutes.coerceIn(15, 720).toLong()
            val clampedWeekly = weeklyTargetHours.coerceIn(1, 84).toLong()
            val clampedHour = nightlyCheckInHour.coerceIn(0, 23).toLong()
            val clampedMinute = nightlyCheckInMinute.coerceIn(0, 59).toLong()

            db.collection("users").document(activeUid).update(
                mapOf(
                    "displayName" to cleanDisplay,
                    "companionName" to cleanCompanion,
                    "dailyTargetMinutes" to clampedDaily,
                    "weeklyTargetHours" to clampedWeekly,
                    "nightlyCheckInHour" to clampedHour,
                    "nightlyCheckInMinute" to clampedMinute,
                    "focusReminderEnabled" to focusReminderEnabled,
                    "appBlockHookEnabled" to appBlockHookEnabled,
                    "activityMonitorHookEnabled" to activityMonitorHookEnabled,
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

    suspend fun addSubject(
        name: String,
        colorIndex: Int,
        weeklyTargetHours: Double,
        plannedDays: List<DayOfWeekKey>
    ): Result<String> {
        val uid = auth.currentUser?.uid
        var path = "users/${uid ?: "unauthenticated"}/subjects"
        return try {
            val activeUid = requireUserId()
            val cleanName = name.trim().take(80)
            require(cleanName.isNotEmpty()) { "Subject name cannot be blank" }
            val docRef = db.collection("users").document(activeUid).collection("subjects").document()
            path = docRef.path
            val payload = mapOf(
                "userId" to activeUid,
                "name" to cleanName,
                "colorIndex" to colorIndex.coerceIn(0, 5).toLong(),
                "weeklyTargetHours" to weeklyTargetHours.coerceIn(0.5, 60.0),
                "plannedDays" to plannedDays.distinct().take(7).map { it.name },
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteSubject(subjectId: String, childTopicIds: List<String>): Result<Unit> {
        val uid = auth.currentUser?.uid
        val path = "users/${uid ?: "unauthenticated"}/subjects/$subjectId"
        return try {
            val activeUid = requireUserId()
            require(subjectId.isNotBlank()) { "Subject ID cannot be blank" }
            val batch = db.batch()
            val userDoc = db.collection("users").document(activeUid)
            batch.delete(userDoc.collection("subjects").document(subjectId))
            childTopicIds.forEach { topicId ->
                if (topicId.isNotBlank()) {
                    batch.delete(userDoc.collection("topics").document(topicId))
                }
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun addTopic(
        subjectId: String,
        chapterTitle: String,
        topicTitle: String,
        dayOfWeek: DayOfWeekKey,
        estimatedMinutes: Int
    ): Result<Unit> {
        val uid = auth.currentUser?.uid
        var path = "users/${uid ?: "unauthenticated"}/topics"
        return try {
            val activeUid = requireUserId()
            require(subjectId.isNotBlank()) { "Select a subject first" }
            val cleanTopic = topicTitle.trim().take(120)
            require(cleanTopic.isNotEmpty()) { "Topic title cannot be blank" }
            val cleanChapter = chapterTitle.trim().take(100)
            val docRef = db.collection("users").document(activeUid).collection("topics").document()
            path = docRef.path
            val payload = mapOf(
                "userId" to activeUid,
                "subjectId" to subjectId,
                "chapterTitle" to cleanChapter,
                "topicTitle" to cleanTopic,
                "dayOfWeek" to dayOfWeek.name,
                "estimatedMinutes" to estimatedMinutes.coerceIn(5, 480).toLong(),
                "completed" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleTopicCompleted(topicId: String, completed: Boolean): Result<Unit> {
        val uid = auth.currentUser?.uid
        val path = "users/${uid ?: "unauthenticated"}/topics/$topicId"
        return try {
            val activeUid = requireUserId()
            require(topicId.isNotBlank()) { "Topic ID cannot be blank" }
            db.collection("users").document(activeUid)
                .collection("topics").document(topicId)
                .update(
                    mapOf(
                        "completed" to completed,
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

    suspend fun deleteTopic(topicId: String): Result<Unit> {
        val uid = auth.currentUser?.uid
        val path = "users/${uid ?: "unauthenticated"}/topics/$topicId"
        return try {
            val activeUid = requireUserId()
            require(topicId.isNotBlank()) { "Topic ID cannot be blank" }
            db.collection("users").document(activeUid)
                .collection("topics").document(topicId)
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

    suspend fun recordStudyLog(
        subjectId: String,
        subjectName: String,
        topicTitle: String,
        dateKey: String,
        studiedMinutes: Int,
        distractionMinutes: Int,
        focusOutcome: FocusOutcome,
        reflectionNote: String
    ): Result<Unit> {
        val uid = auth.currentUser?.uid
        var path = "users/${uid ?: "unauthenticated"}/studyLogs"
        return try {
            val activeUid = requireUserId()
            require(subjectId.isNotBlank()) { "Subject ID is required" }
            val cleanSubjectName = subjectName.trim().ifBlank { "Study Session" }.take(80)
            val docRef = db.collection("users").document(activeUid).collection("studyLogs").document()
            path = docRef.path
            val payload = mapOf(
                "userId" to activeUid,
                "subjectId" to subjectId,
                "subjectName" to cleanSubjectName,
                "topicTitle" to topicTitle.trim().take(120),
                "dateKey" to dateKey,
                "studiedMinutes" to studiedMinutes.coerceIn(0, 720).toLong(),
                "distractionMinutes" to distractionMinutes.coerceIn(0, 360).toLong(),
                "focusOutcome" to focusOutcome.name,
                "reflectionNote" to reflectionNote.trim().take(300),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun saveCompanionMessage(
        sender: MessageSender,
        message: String,
        mood: CompanionMood,
        messageType: MessageType
    ): Result<Unit> {
        val uid = auth.currentUser?.uid
        var path = "users/${uid ?: "unauthenticated"}/companionMessages"
        return try {
            val activeUid = requireUserId()
            val cleanMessage = message.trim().take(4000)
            require(cleanMessage.isNotEmpty()) { "Message cannot be blank" }
            val docRef = db.collection("users").document(activeUid)
                .collection("companionMessages").document()
            path = docRef.path
            val payload = mapOf(
                "userId" to activeUid,
                "sender" to sender.name,
                "message" to cleanMessage,
                "mood" to mood.name,
                "messageType" to messageType.name,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun clearCompanionMessages(messageIds: List<String>): Result<Unit> {
        val uid = auth.currentUser?.uid
        val path = "users/${uid ?: "unauthenticated"}/companionMessages"
        return try {
            val activeUid = requireUserId()
            if (messageIds.isEmpty()) return Result.success(Unit)
            val batch = db.batch()
            val col = db.collection("users").document(activeUid).collection("companionMessages")
            messageIds.forEach { id ->
                if (id.isNotBlank()) batch.delete(col.document(id))
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    /**
     * Explicit user-triggered starter plan template (never creates fake study logs or activity stats).
     */
    suspend fun loadStarterSamplePlan(): Result<Unit> {
        val uid = auth.currentUser?.uid
        val path = "users/${uid ?: "unauthenticated"}/subjects"
        return try {
            val activeUid = requireUserId()
            val userDoc = db.collection("users").document(activeUid)
            val today = DayOfWeekKey.today()
            val tomorrow = DayOfWeekKey.entries[(today.ordinal + 1) % DayOfWeekKey.entries.size]

            val mathRef = userDoc.collection("subjects").document()
            val bioRef = userDoc.collection("subjects").document()
            val litRef = userDoc.collection("subjects").document()

            val batch = db.batch()
            batch.set(
                mathRef,
                mapOf(
                    "userId" to activeUid,
                    "name" to "Mathematics (Sample)",
                    "colorIndex" to 0L,
                    "weeklyTargetHours" to 5.0,
                    "plannedDays" to listOf(today.name, tomorrow.name, DayOfWeekKey.FRI.name).distinct(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                bioRef,
                mapOf(
                    "userId" to activeUid,
                    "name" to "Biology (Sample)",
                    "colorIndex" to 1L,
                    "weeklyTargetHours" to 4.0,
                    "plannedDays" to listOf(today.name, DayOfWeekKey.THU.name).distinct(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                litRef,
                mapOf(
                    "userId" to activeUid,
                    "name" to "Writing & History (Sample)",
                    "colorIndex" to 2L,
                    "weeklyTargetHours" to 3.0,
                    "plannedDays" to listOf(tomorrow.name, DayOfWeekKey.SAT.name).distinct(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            val starterTopics = listOf(
                Triple(mathRef.id, "Chapter 3: Linear Systems" to "Matrix Row Reduction", today to 45L),
                Triple(bioRef.id, "Chapter 2: Cell Energy" to "ATP Synthesis Pathways", today to 35L),
                Triple(litRef.id, "Unit 4: Primary Sources" to "Outline Argument Essay", tomorrow to 40L)
            )
            starterTopics.forEach { (subId, titles, schedule) ->
                val topicRef = userDoc.collection("topics").document()
                batch.set(
                    topicRef,
                    mapOf(
                        "userId" to activeUid,
                        "subjectId" to subId,
                        "chapterTitle" to titles.first,
                        "topicTitle" to titles.second,
                        "dayOfWeek" to schedule.first.name,
                        "estimatedMinutes" to schedule.second,
                        "completed" to false,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }
}
