package com.example.data

import android.content.Context
import com.example.R
import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.example.model.ActiveFocusSessionRecord
import com.example.model.ActivityCategory
import com.example.model.ActivityEvent
import com.example.model.ActivityEventSource
import com.example.model.AppClassificationRule
import com.example.model.CompanionMessage
import com.example.model.CompanionMood
import com.example.model.DailySummaryRecord
import com.example.model.DayOfWeekKey
import com.example.model.DevicePermissionStatus
import com.example.model.DevicePlatform
import com.example.model.DeviceRegistration
import com.example.model.FocusLeaseOutcome
import com.example.model.FocusOutcome
import com.example.model.FocusSessionLease
import com.example.model.FocusSessionStatus
import com.example.model.MessageSender
import com.example.model.MessageType
import com.example.model.NotificationIntensity
import com.example.model.PersonalityIntensity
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

    companion object {
        const val DEFAULT_COMPANION_NAME = "NOVA"
        const val LEGACY_COMPANION_NAME = "Sprout"
        const val FOCUS_LEASE_DOC_ID = "active"
        const val FOCUS_LEASE_TTL_MS = 90_000L
        const val DEVICE_SCHEMA_VERSION = 2L
        const val ANDROID_APP_VERSION = "1.0.0"
        const val MAX_CHAPTER_LENGTH = 300
        const val MAX_TOPIC_LENGTH = 500
    }

    private suspend fun ensureActiveDeviceRegistered(
        uid: String,
        deviceId: String,
        deviceName: String = "Android Device"
    ): Result<Unit> {
        val safeId = deviceId.trim().ifBlank { "android_device" }.take(120)
        val docRef = db.collection("users").document(uid).collection("devices").document(safeId)
        val snap = docRef.get().await()
        if (snap.exists()) {
            val revokedAt = snap.getLong("revokedAt") ?: 0L
            if (revokedAt > 0L) {
                return Result.failure(IllegalStateException("This device was revoked and cannot sync."))
            }
            return Result.success(Unit)
        }
        return upsertDeviceRegistration(
            deviceId = safeId,
            deviceName = deviceName,
            monitoringEnabled = false,
            shieldEnabled = false,
            monitoringPaused = false,
            permissionStatus = DevicePermissionStatus.UNAVAILABLE
        )
    }

    private fun isOfflineNetworkError(error: Throwable): Boolean {
        val fsErr = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        return when (fsErr?.code) {
            FirebaseFirestoreException.Code.UNAVAILABLE,
            FirebaseFirestoreException.Code.DEADLINE_EXCEEDED,
            FirebaseFirestoreException.Code.ABORTED -> true
            else -> error is java.io.IOException
        }
    }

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
                .limit(50)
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
                .limit(250)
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
                .limit(250)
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
                .limit(100)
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

    fun observeActivityEvents(userId: String): Flow<List<ActivityEvent>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val path = "users/$userId/activityEvents"
        emitAll(
            db.collection("users").document(userId).collection("activityEvents")
                .orderBy("startedAt", Query.Direction.DESCENDING)
                .limit(250)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ActivityEvent::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    unwrapAndLogError<List<ActivityEvent>>(userId, path, OperationType.LIST, error)
                }
        )
    }

    fun observeAppRules(userId: String): Flow<List<AppClassificationRule>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val path = "users/$userId/appRules"
        emitAll(
            db.collection("users").document(userId).collection("appRules")
                .orderBy("displayLabel", Query.Direction.ASCENDING)
                .limit(100)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        AppClassificationRule::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    unwrapAndLogError<List<AppClassificationRule>>(userId, path, OperationType.LIST, error)
                }
        )
    }

    fun observeDevices(userId: String): Flow<List<DeviceRegistration>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val path = "users/$userId/devices"
        emitAll(
            db.collection("users").document(userId).collection("devices")
                .limit(50)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        DeviceRegistration::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedWith(
                        compareBy<DeviceRegistration> { it.isRevoked() }
                            .thenByDescending { it.lastSeenAt }
                            .thenBy { it.deviceName }
                    )
                }
                .catch { error ->
                    unwrapAndLogError<List<DeviceRegistration>>(userId, path, OperationType.LIST, error)
                }
        )
    }

    fun observeActiveFocusLease(userId: String): Flow<FocusSessionLease?> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val path = "users/$userId/focusLeases/$FOCUS_LEASE_DOC_ID"
        emitAll(
            db.collection("users").document(userId)
                .collection("focusLeases").document(FOCUS_LEASE_DOC_ID)
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            FocusSessionLease::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    } else {
                        null
                    }
                }
                .catch { error ->
                    unwrapAndLogError<FocusSessionLease?>(userId, path, OperationType.GET, error)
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
                    "companionName" to DEFAULT_COMPANION_NAME,
                    "dailyTargetMinutes" to 120L,
                    "weeklyTargetHours" to 14L,
                    "nightlyCheckInHour" to 20L,
                    "nightlyCheckInMinute" to 0L,
                    "focusReminderEnabled" to true,
                    "appBlockHookEnabled" to false,
                    "activityMonitorHookEnabled" to false,
                    "personalityIntensity" to PersonalityIntensity.PLAYFUL.name,
                    "notificationIntensity" to NotificationIntensity.BALANCED.name,
                    "morningReminderHour" to 8L,
                    "quietHoursStartHour" to 22L,
                    "quietHoursEndHour" to 7L,
                    "weeklyReportEnabled" to true,
                    "distractionAlertsEnabled" to true,
                    "reducedMotionEnabled" to false,
                    "aiDailyCallLimit" to 20L,
                    "country" to "Bangladesh",
                    "educationBoard" to "Dhaka",
                    "collegeName" to "",
                    "academicLevel" to "HSC",
                    "academicGroup" to "Science",
                    "examYear" to 2027L,
                    "mainAcademicTarget" to "",
                    "admissionGoal" to "",
                    "collegeScheduleSummary" to "",
                    "preferredLanguage" to "EN",
                    "accountabilityMode" to "STRICT",
                    "onboardingCompleted" to false,
                    "novaSoundEnabled" to true,
                    "xpPoints" to 0L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            } else {
                // Automatic migration: preserve custom companion names, upgrade uncustomized "Sprout" -> "NOVA"
                val existingCompanion = snapshot.getString("companionName").orEmpty().trim()
                if (existingCompanion.isBlank() || existingCompanion.equals(LEGACY_COMPANION_NAME, ignoreCase = true)) {
                    docRef.update(
                        mapOf(
                            "companionName" to DEFAULT_COMPANION_NAME,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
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
        activityMonitorHookEnabled: Boolean,
        personalityIntensity: PersonalityIntensity = PersonalityIntensity.PLAYFUL,
        notificationIntensity: NotificationIntensity = NotificationIntensity.BALANCED,
        morningReminderHour: Int = 8,
        quietHoursStartHour: Int = 22,
        quietHoursEndHour: Int = 7,
        weeklyReportEnabled: Boolean = true,
        distractionAlertsEnabled: Boolean = true,
        reducedMotionEnabled: Boolean = false,
        aiDailyCallLimit: Int = 20
    ): Result<Unit> {
        val uid = auth.currentUser?.uid
        val path = "users/${uid ?: "unauthenticated"}"
        return try {
            val activeUid = requireUserId()
            val cleanDisplay = displayName.trim().ifBlank { "Learner" }.take(60)
            val cleanCompanion = companionName.trim().ifBlank { DEFAULT_COMPANION_NAME }.take(30)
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
                    "personalityIntensity" to personalityIntensity.name,
                    "notificationIntensity" to notificationIntensity.name,
                    "morningReminderHour" to morningReminderHour.coerceIn(4, 12).toLong(),
                    "quietHoursStartHour" to quietHoursStartHour.coerceIn(0, 23).toLong(),
                    "quietHoursEndHour" to quietHoursEndHour.coerceIn(0, 23).toLong(),
                    "weeklyReportEnabled" to weeklyReportEnabled,
                    "distractionAlertsEnabled" to distractionAlertsEnabled,
                    "reducedMotionEnabled" to reducedMotionEnabled,
                    "aiDailyCallLimit" to aiDailyCallLimit.coerceIn(1, 100).toLong(),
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
            val cleanTopic = topicTitle.trim()
            require(cleanTopic.isNotEmpty()) { "Topic title cannot be blank" }
            require(cleanTopic.length <= MAX_TOPIC_LENGTH) { "Topic title must be $MAX_TOPIC_LENGTH characters or fewer" }
            val cleanChapter = chapterTitle.trim()
            require(cleanChapter.length <= MAX_CHAPTER_LENGTH) { "Chapter title must be $MAX_CHAPTER_LENGTH characters or fewer" }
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
        reflectionNote: String,
        durationSeconds: Long = studiedMinutes.coerceAtLeast(0) * 60L,
        source: ActivityEventSource = ActivityEventSource.FOCUS_TIMER,
        status: FocusSessionStatus = FocusSessionStatus.COMPLETED,
        sessionId: String = "",
        deviceId: String = ""
    ): Result<Unit> {
        if (status == FocusSessionStatus.CANCELLED) {
            return Result.success(Unit)
        }
        val uid = auth.currentUser?.uid
        var path = "users/${uid ?: "unauthenticated"}/studyLogs"
        return try {
            val activeUid = requireUserId()
            require(subjectId.isNotBlank()) { "Subject ID is required" }
            val cleanSubjectName = subjectName.trim().ifBlank { "Study Session" }.take(80)
            val logsCol = db.collection("users").document(activeUid).collection("studyLogs")
            val docRef = if (sessionId.isNotBlank()) {
                logsCol.document(sessionId.take(120))
            } else {
                logsCol.document()
            }
            path = docRef.path
            if (sessionId.isNotBlank()) {
                val existingSnap = docRef.get().await()
                if (existingSnap.exists()) {
                    return Result.success(Unit)
                }
            }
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
                "durationSeconds" to durationSeconds.coerceIn(0L, 43200L),
                "source" to source.name,
                "status" to status.name,
                "sessionId" to sessionId.take(120),
                "deviceId" to deviceId.take(120),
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

    suspend fun upsertDeviceRegistration(
        deviceId: String,
        deviceName: String,
        monitoringEnabled: Boolean,
        shieldEnabled: Boolean,
        monitoringPaused: Boolean = false,
        permissionStatus: DevicePermissionStatus = DevicePermissionStatus.GRANTED,
        appVersion: String = ANDROID_APP_VERSION,
        lastSeenAt: Long = System.currentTimeMillis()
    ): Result<Unit> {
        val uid = auth.currentUser?.uid
        val safeId = deviceId.trim().take(120)
        val path = "users/${uid ?: "unauthenticated"}/devices/$safeId"
        return try {
            val activeUid = requireUserId()
            require(safeId.isNotBlank()) { "Device ID required" }
            val docRef = db.collection("users").document(activeUid).collection("devices").document(safeId)
            val snap = docRef.get().await()
            if (snap.exists()) {
                val revokedAt = snap.getLong("revokedAt") ?: 0L
                if (revokedAt > 0L) {
                    return Result.failure(IllegalStateException("This device was revoked and cannot sync."))
                }
                val existingCustomName = snap.getString("deviceName").orEmpty().trim()
                val resolvedName = existingCustomName.ifBlank {
                    deviceName.trim().ifBlank { "Android Device" }
                }.take(80)
                docRef.update(
                    mapOf(
                        "deviceName" to resolvedName,
                        "monitoringEnabled" to monitoringEnabled,
                        "shieldEnabled" to shieldEnabled,
                        "monitoringPaused" to monitoringPaused,
                        "permissionStatus" to permissionStatus.name,
                        "appVersion" to appVersion.trim().ifBlank { ANDROID_APP_VERSION }.take(32),
                        "deviceSchemaVersion" to DEVICE_SCHEMA_VERSION,
                        "lastSeenAt" to lastSeenAt.coerceAtLeast(0L),
                        "lastSyncAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to activeUid,
                        "deviceId" to safeId,
                        "platform" to DevicePlatform.ANDROID.name,
                        "deviceName" to deviceName.trim().ifBlank { "Android Device" }.take(80),
                        "monitoringEnabled" to monitoringEnabled,
                        "shieldEnabled" to shieldEnabled,
                        "monitoringPaused" to monitoringPaused,
                        "permissionStatus" to permissionStatus.name,
                        "appVersion" to appVersion.trim().ifBlank { ANDROID_APP_VERSION }.take(32),
                        "deviceSchemaVersion" to DEVICE_SCHEMA_VERSION,
                        "lastSeenAt" to lastSeenAt.coerceAtLeast(0L),
                        "revokedAt" to 0L,
                        "lastSyncAt" to FieldValue.serverTimestamp(),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun renameDevice(deviceId: String, newName: String): Result<Unit> {
        val uid = auth.currentUser?.uid
        val safeId = deviceId.trim().take(120)
        val cleanName = newName.trim().take(80)
        val path = "users/${uid ?: "unauthenticated"}/devices/$safeId"
        return try {
            val activeUid = requireUserId()
            require(safeId.isNotBlank()) { "Device ID required" }
            require(cleanName.isNotEmpty()) { "Device name cannot be blank" }
            db.collection("users").document(activeUid)
                .collection("devices").document(safeId)
                .update(
                    mapOf(
                        "deviceName" to cleanName,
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

    suspend fun revokeDevice(deviceId: String): Result<Unit> {
        val uid = auth.currentUser?.uid
        val safeId = deviceId.trim().take(120)
        val path = "users/${uid ?: "unauthenticated"}/devices/$safeId"
        return try {
            val activeUid = requireUserId()
            require(safeId.isNotBlank()) { "Device ID required" }
            val nowMs = System.currentTimeMillis()
            db.collection("users").document(activeUid)
                .collection("devices").document(safeId)
                .update(
                    mapOf(
                        "revokedAt" to nowMs,
                        "monitoringEnabled" to false,
                        "shieldEnabled" to false,
                        "monitoringPaused" to true,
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

    suspend fun removeDevice(deviceId: String): Result<Unit> {
        val uid = auth.currentUser?.uid
        val safeId = deviceId.trim().take(120)
        val path = "users/${uid ?: "unauthenticated"}/devices/$safeId"
        return try {
            val activeUid = requireUserId()
            require(safeId.isNotBlank()) { "Device ID required" }
            db.collection("users").document(activeUid)
                .collection("devices").document(safeId)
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

    suspend fun acquireFocusLease(
        sessionId: String,
        subjectId: String,
        subjectName: String,
        topicTitle: String,
        targetMinutes: Int,
        localDeviceId: String,
        localDeviceName: String,
        startedEpochMs: Long = System.currentTimeMillis()
    ): FocusLeaseOutcome {
        val uid = auth.currentUser?.uid ?: return FocusLeaseOutcome.OfflineLocalOnly("Not signed in.")
        val safeDeviceId = localDeviceId.trim().ifBlank { "android_device" }.take(120)
        val safeSessionId = sessionId.trim().take(120)
        val leaseRef = db.collection("users").document(uid)
            .collection("focusLeases").document(FOCUS_LEASE_DOC_ID)
        val path = leaseRef.path

        return try {
            val devRegCheck = ensureActiveDeviceRegistered(
                uid = uid,
                deviceId = safeDeviceId,
                deviceName = localDeviceName.trim().ifBlank { "Android Device" }
            )
            if (devRegCheck.isFailure) {
                return FocusLeaseOutcome.Error(
                    devRegCheck.exceptionOrNull()?.localizedMessage ?: "Device is not authorized to hold a focus lease."
                )
            }
            db.runTransaction { tx ->
                val snap = tx.get(leaseRef)
                val nowMs = System.currentTimeMillis()
                val existing = if (snap.exists()) {
                    snap.toObject(FocusSessionLease::class.java)
                } else {
                    null
                }
                if (existing != null && existing.isHeldByOtherDevice(safeDeviceId, nowMs)) {
                    return@runTransaction FocusLeaseOutcome.Conflict(existing)
                }
                val nextVersion = if (existing != null && snap.exists()) {
                    (existing.transferVersion.coerceAtLeast(1L)) + 1L
                } else {
                    1L
                }
                val expiresAt = nowMs + FOCUS_LEASE_TTL_MS
                val cleanSubName = subjectName.trim().ifBlank { "Focused Study" }.take(80)
                val cleanTopic = topicTitle.trim().take(120)
                val cleanDevName = localDeviceName.trim().ifBlank { "Android Device" }.take(80)
                val cleanSubId = subjectId.trim().ifBlank { "general_focus" }.take(120)
                val clampedTarget = targetMinutes.toLong().coerceIn(1L, 360L)

                val payload = mutableMapOf<String, Any>(
                    "userId" to uid,
                    "sessionId" to safeSessionId,
                    "subjectId" to cleanSubId,
                    "subjectName" to cleanSubName,
                    "topicTitle" to cleanTopic,
                    "targetMinutes" to clampedTarget,
                    "status" to FocusSessionStatus.ACTIVE.name,
                    "source" to ActivityEventSource.FOCUS_TIMER.name,
                    "accumulatedSeconds" to 0L,
                    "distractionMinutes" to 0L,
                    "startedEpochMs" to startedEpochMs.coerceAtLeast(0L),
                    "ownerDeviceId" to safeDeviceId,
                    "ownerPlatform" to DevicePlatform.ANDROID.name,
                    "ownerDeviceName" to cleanDevName,
                    "lastHeartbeatAt" to nowMs,
                    "leaseExpiresAt" to expiresAt,
                    "transferVersion" to nextVersion,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (!snap.exists()) {
                    payload["createdAt"] = FieldValue.serverTimestamp()
                }
                tx.set(leaseRef, payload)

                FocusLeaseOutcome.Acquired(
                    FocusSessionLease(
                        id = FOCUS_LEASE_DOC_ID,
                        userId = uid,
                        sessionId = safeSessionId,
                        subjectId = cleanSubId,
                        subjectName = cleanSubName,
                        topicTitle = cleanTopic,
                        targetMinutes = clampedTarget,
                        status = FocusSessionStatus.ACTIVE.name,
                        source = ActivityEventSource.FOCUS_TIMER.name,
                        accumulatedSeconds = 0L,
                        distractionMinutes = 0L,
                        startedEpochMs = startedEpochMs.coerceAtLeast(0L),
                        ownerDeviceId = safeDeviceId,
                        ownerPlatform = DevicePlatform.ANDROID.name,
                        ownerDeviceName = cleanDevName,
                        lastHeartbeatAt = nowMs,
                        leaseExpiresAt = expiresAt,
                        transferVersion = nextVersion
                    )
                )
            }.await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (isOfflineNetworkError(e)) {
                FocusLeaseOutcome.OfflineLocalOnly(e.localizedMessage ?: "Network unavailable")
            } else {
                handleFirestoreError(e, OperationType.WRITE, path)
                FocusLeaseOutcome.Error(e.localizedMessage ?: "Failed to acquire focus lease.")
            }
        }
    }

    suspend fun transferFocusLeaseToDevice(
        expectedSessionId: String,
        expectedVersion: Long,
        localDeviceId: String,
        localDeviceName: String
    ): FocusLeaseOutcome {
        val uid = auth.currentUser?.uid ?: return FocusLeaseOutcome.Error("Sign in required to transfer focus session.")
        val safeDeviceId = localDeviceId.trim().ifBlank { "android_device" }.take(120)
        val cleanDevName = localDeviceName.trim().ifBlank { "Android Device" }.take(80)
        val leaseRef = db.collection("users").document(uid)
            .collection("focusLeases").document(FOCUS_LEASE_DOC_ID)
        val path = leaseRef.path

        return try {
            db.runTransaction { tx ->
                val snap = tx.get(leaseRef)
                if (!snap.exists()) {
                    return@runTransaction FocusLeaseOutcome.Error("No active focus session found to transfer.")
                }
                val existing = snap.toObject(FocusSessionLease::class.java)
                    ?: return@runTransaction FocusLeaseOutcome.Error("Invalid active focus lease.")
                if (existing.sessionId != expectedSessionId || existing.isTerminal()) {
                    return@runTransaction FocusLeaseOutcome.Error("The focus session already ended.")
                }
                if (existing.transferVersion != expectedVersion) {
                    return@runTransaction FocusLeaseOutcome.Conflict(existing)
                }

                val nowMs = System.currentTimeMillis()
                val liveAccumulated = existing.computeLiveElapsedSeconds(nowMs)
                val nextVersion = existing.transferVersion + 1L
                val expiresAt = nowMs + FOCUS_LEASE_TTL_MS

                tx.update(
                    leaseRef,
                    mapOf(
                        "ownerDeviceId" to safeDeviceId,
                        "ownerPlatform" to DevicePlatform.ANDROID.name,
                        "ownerDeviceName" to cleanDevName,
                        "accumulatedSeconds" to liveAccumulated,
                        "lastHeartbeatAt" to nowMs,
                        "leaseExpiresAt" to expiresAt,
                        "transferVersion" to nextVersion,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                FocusLeaseOutcome.Acquired(
                    existing.copy(
                        ownerDeviceId = safeDeviceId,
                        ownerPlatform = DevicePlatform.ANDROID.name,
                        ownerDeviceName = cleanDevName,
                        accumulatedSeconds = liveAccumulated,
                        lastHeartbeatAt = nowMs,
                        leaseExpiresAt = expiresAt,
                        transferVersion = nextVersion
                    )
                )
            }.await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (isOfflineNetworkError(e)) {
                FocusLeaseOutcome.OfflineLocalOnly(e.localizedMessage ?: "Offline — transfer requires network")
            } else {
                handleFirestoreError(e, OperationType.UPDATE, path)
                FocusLeaseOutcome.Error(e.localizedMessage ?: "Failed to transfer focus session.")
            }
        }
    }

    suspend fun heartbeatFocusLease(
        sessionId: String,
        status: FocusSessionStatus,
        accumulatedSeconds: Long,
        distractionMinutes: Int,
        localDeviceId: String
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.success(Unit)
        val leaseRef = db.collection("users").document(uid)
            .collection("focusLeases").document(FOCUS_LEASE_DOC_ID)
        return try {
            db.runTransaction { tx ->
                val snap = tx.get(leaseRef)
                if (!snap.exists()) return@runTransaction
                val existing = snap.toObject(FocusSessionLease::class.java) ?: return@runTransaction
                if (existing.sessionId != sessionId || existing.ownerDeviceId != localDeviceId || existing.isTerminal()) {
                    return@runTransaction
                }
                val nowMs = System.currentTimeMillis()
                tx.update(
                    leaseRef,
                    mapOf(
                        "status" to status.name,
                        "accumulatedSeconds" to accumulatedSeconds.coerceIn(0L, 43200L),
                        "distractionMinutes" to distractionMinutes.toLong().coerceIn(0L, 360L),
                        "lastHeartbeatAt" to nowMs,
                        "leaseExpiresAt" to (nowMs + FOCUS_LEASE_TTL_MS),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun releaseFocusLease(
        sessionId: String,
        finalStatus: FocusSessionStatus,
        accumulatedSeconds: Long,
        distractionMinutes: Int,
        localDeviceId: String
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.success(Unit)
        val leaseRef = db.collection("users").document(uid)
            .collection("focusLeases").document(FOCUS_LEASE_DOC_ID)
        return try {
            db.runTransaction { tx ->
                val snap = tx.get(leaseRef)
                if (!snap.exists()) return@runTransaction
                val existing = snap.toObject(FocusSessionLease::class.java) ?: return@runTransaction
                if (existing.sessionId != sessionId || existing.ownerDeviceId != localDeviceId) {
                    return@runTransaction
                }
                val nowMs = System.currentTimeMillis()
                tx.update(
                    leaseRef,
                    mapOf(
                        "status" to finalStatus.name,
                        "accumulatedSeconds" to accumulatedSeconds.coerceIn(0L, 43200L),
                        "distractionMinutes" to distractionMinutes.toLong().coerceIn(0L, 360L),
                        "lastHeartbeatAt" to nowMs,
                        "leaseExpiresAt" to nowMs,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun upsertActiveFocusSession(record: ActiveFocusSessionRecord): Result<Unit> {
        val uid = auth.currentUser?.uid
        val safeSessionId = record.sessionId.trim().take(120)
        val path = "users/${uid ?: "unauthenticated"}/activeSessions/$safeSessionId"
        return try {
            val activeUid = requireUserId()
            require(safeSessionId.isNotBlank()) { "Session ID required" }
            val devCheck = ensureActiveDeviceRegistered(activeUid, record.deviceId, "Android Device")
            if (devCheck.isFailure) return devCheck
            val docRef = db.collection("users").document(activeUid)
                .collection("activeSessions").document(safeSessionId)
            val snap = docRef.get().await()
            if (snap.exists()) {
                docRef.update(
                    mapOf(
                        "status" to record.status,
                        "accumulatedSeconds" to record.accumulatedSeconds.coerceIn(0L, 43200L),
                        "distractionMinutes" to record.distractionMinutes.coerceIn(0L, 360L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to activeUid,
                        "sessionId" to safeSessionId,
                        "subjectId" to record.subjectId.ifBlank { "general_focus" },
                        "subjectName" to record.subjectName.ifBlank { "Focused Study" }.take(80),
                        "topicTitle" to record.topicTitle.take(120),
                        "targetMinutes" to record.targetMinutes.coerceIn(1L, 360L),
                        "status" to record.status,
                        "source" to record.source,
                        "accumulatedSeconds" to record.accumulatedSeconds.coerceIn(0L, 43200L),
                        "distractionMinutes" to record.distractionMinutes.coerceIn(0L, 360L),
                        "startedEpochMs" to record.startedEpochMs.coerceAtLeast(0L),
                        "deviceId" to record.deviceId.take(120),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteActiveFocusSession(sessionId: String): Result<Unit> {
        val uid = auth.currentUser?.uid
        val safeId = sessionId.trim().take(120)
        if (safeId.isBlank()) return Result.success(Unit)
        val path = "users/${uid ?: "unauthenticated"}/activeSessions/$safeId"
        return try {
            val activeUid = requireUserId()
            db.collection("users").document(activeUid)
                .collection("activeSessions").document(safeId)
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

    suspend fun saveActivityEventsBatch(events: List<ActivityEvent>): Result<Int> {
        if (events.isEmpty()) return Result.success(0)
        val uid = auth.currentUser?.uid
        val path = "users/${uid ?: "unauthenticated"}/activityEvents"
        return try {
            val activeUid = requireUserId()
            for (distinctDeviceId in events.map { it.deviceId.ifBlank { "android_device" } }.distinct()) {
                val devCheck = ensureActiveDeviceRegistered(activeUid, distinctDeviceId, "Android Device")
                if (devCheck.isFailure) return Result.failure(devCheck.exceptionOrNull()!!)
            }
            val col = db.collection("users").document(activeUid).collection("activityEvents")
            var written = 0
            events.chunked(20).forEach { chunk ->
                val batch = db.batch()
                var opsInBatch = 0
                chunk.forEach { ev ->
                    val safeApp = ev.applicationIdentifier.replace(Regex("[^a-zA-Z0-9_\\-.]"), "_").take(64)
                    val safeDev = ev.deviceId.replace(Regex("[^a-zA-Z0-9_\\-.]"), "_").take(32)
                    val docId = ev.id.ifBlank { "${safeDev}_${ev.dateKey}_${ev.startedAt}_${safeApp}" }.take(120)
                    val ref = col.document(docId)
                    val existingSnap = ref.get().await()
                    val clampedDur = ev.durationSeconds.coerceIn(1L, 86400L)
                    val clampedStart = ev.startedAt.coerceAtLeast(0L)
                    val clampedEnd = ev.endedAt.coerceAtLeast(clampedStart)
                    if (existingSnap.exists()) {
                        val prevEnded = existingSnap.getLong("endedAt") ?: clampedStart
                        val prevDur = existingSnap.getLong("durationSeconds") ?: 1L
                        val nextEnded = maxOf(prevEnded, clampedEnd)
                        val nextDur = maxOf(prevDur, clampedDur).coerceIn(1L, 86400L)
                        batch.update(
                            ref,
                            mapOf(
                                "activityCategory" to ev.activityCategory,
                                "endedAt" to nextEnded,
                                "durationSeconds" to nextDur,
                                "syncTimestamp" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    } else {
                        batch.set(
                            ref,
                            mapOf(
                                "userId" to activeUid,
                                "deviceId" to ev.deviceId.take(120),
                                "platform" to ev.platform,
                                "applicationIdentifier" to ev.applicationIdentifier.take(160),
                                "domain" to ev.domain.take(160),
                                "activityCategory" to ev.activityCategory,
                                "dateKey" to ev.dateKey,
                                "startedAt" to clampedStart,
                                "endedAt" to clampedEnd,
                                "durationSeconds" to clampedDur,
                                "eventSource" to ev.eventSource,
                                "sessionId" to ev.sessionId.take(120),
                                "syncTimestamp" to FieldValue.serverTimestamp(),
                                "createdAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                    opsInBatch++
                    written++
                }
                if (opsInBatch > 0) {
                    batch.commit().await()
                }
            }
            Result.success(written)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun upsertAppRule(
        packageOrDomain: String,
        displayLabel: String,
        platform: DevicePlatform,
        category: ActivityCategory,
        shieldBlocked: Boolean
    ): Result<Unit> {
        val uid = auth.currentUser?.uid
        val cleanPkg = packageOrDomain.trim().lowercase().take(160)
        val ruleId = "${platform.name.lowercase()}_${cleanPkg.replace(Regex("[^a-zA-Z0-9_\\-.]"), "_")}".take(120)
        val path = "users/${uid ?: "unauthenticated"}/appRules/$ruleId"
        return try {
            val activeUid = requireUserId()
            require(cleanPkg.isNotBlank()) { "Package or domain cannot be blank" }
            val docRef = db.collection("users").document(activeUid).collection("appRules").document(ruleId)
            val snap = docRef.get().await()
            val cleanLabel = displayLabel.trim().ifBlank { cleanPkg }.take(80)
            if (snap.exists()) {
                docRef.update(
                    mapOf(
                        "displayLabel" to cleanLabel,
                        "category" to category.name,
                        "shieldBlocked" to shieldBlocked,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to activeUid,
                        "packageOrDomain" to cleanPkg,
                        "displayLabel" to cleanLabel,
                        "platform" to platform.name,
                        "category" to category.name,
                        "shieldBlocked" to shieldBlocked,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteAppRule(ruleId: String): Result<Unit> {
        val uid = auth.currentUser?.uid
        val path = "users/${uid ?: "unauthenticated"}/appRules/$ruleId"
        return try {
            val activeUid = requireUserId()
            require(ruleId.isNotBlank()) { "Rule ID required" }
            db.collection("users").document(activeUid)
                .collection("appRules").document(ruleId)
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

    suspend fun upsertDailySummary(summary: DailySummaryRecord): Result<Unit> {
        val uid = auth.currentUser?.uid
        val path = "users/${uid ?: "unauthenticated"}/dailySummaries/${summary.dateKey}"
        return try {
            val activeUid = requireUserId()
            val docRef = db.collection("users").document(activeUid)
                .collection("dailySummaries").document(summary.dateKey)
            val snap = docRef.get().await()
            if (snap.exists()) {
                docRef.update(
                    mapOf(
                        "verifiedFocusSeconds" to summary.verifiedFocusSeconds.coerceIn(0L, 86400L),
                        "manualStudySeconds" to summary.manualStudySeconds.coerceIn(0L, 86400L),
                        "deviceActivityStudySeconds" to summary.deviceActivityStudySeconds.coerceIn(0L, 86400L),
                        "distractionSeconds" to summary.distractionSeconds.coerceIn(0L, 86400L),
                        "completedTopics" to summary.completedTopics.coerceIn(0L, 500L),
                        "targetMinutes" to summary.targetMinutes.coerceIn(15L, 720L),
                        "targetMet" to summary.targetMet,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to activeUid,
                        "dateKey" to summary.dateKey,
                        "verifiedFocusSeconds" to summary.verifiedFocusSeconds.coerceIn(0L, 86400L),
                        "manualStudySeconds" to summary.manualStudySeconds.coerceIn(0L, 86400L),
                        "deviceActivityStudySeconds" to summary.deviceActivityStudySeconds.coerceIn(0L, 86400L),
                        "distractionSeconds" to summary.distractionSeconds.coerceIn(0L, 86400L),
                        "completedTopics" to summary.completedTopics.coerceIn(0L, 500L),
                        "targetMinutes" to summary.targetMinutes.coerceIn(15L, 720L),
                        "targetMet" to summary.targetMet,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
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
            val col = db.collection("users").document(activeUid).collection("companionMessages")
            messageIds.filter { it.isNotBlank() }.chunked(200).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { id -> batch.delete(col.document(id)) }
                batch.commit().await()
            }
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
