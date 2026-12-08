const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_123";
const BOB_UID = "bob_456";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

function validProfilePayload(uid, now) {
  return {
    userId: uid,
    displayName: "Maya",
    companionName: "NOVA",
    dailyTargetMinutes: 120,
    weeklyTargetHours: 14,
    nightlyCheckInHour: 20,
    nightlyCheckInMinute: 30,
    focusReminderEnabled: true,
    appBlockHookEnabled: false,
    activityMonitorHookEnabled: false,
    personalityIntensity: "PLAYFUL",
    notificationIntensity: "BALANCED",
    morningReminderHour: 8,
    quietHoursStartHour: 22,
    quietHoursEndHour: 7,
    weeklyReportEnabled: true,
    distractionAlertsEnabled: true,
    reducedMotionEnabled: false,
    aiDailyCallLimit: 20,
    createdAt: now,
    updatedAt: now,
  };
}

function validLegacyProfilePayload(uid, now) {
  return {
    userId: uid,
    displayName: "Maya",
    companionName: "Sprout",
    dailyTargetMinutes: 120,
    weeklyTargetHours: 14,
    nightlyCheckInHour: 20,
    nightlyCheckInMinute: 0,
    focusReminderEnabled: true,
    appBlockHookEnabled: false,
    activityMonitorHookEnabled: false,
    createdAt: now,
    updatedAt: now,
  };
}

test("Unauthenticated users are denied across all collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 1000);

  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).set(validProfilePayload(ALICE_UID, now)));
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("subjects").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("activityEvents").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("appRules").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("activeSessions").get());
});

test("User profile: legacy doc compatibility, NOVA migration, and cross-user isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 5000);

  // Legacy profile without new fields still succeeds and can migrate companionName -> NOVA
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set(validLegacyProfilePayload(ALICE_UID, now))
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      companionName: "NOVA",
      personalityIntensity: "STRICT",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject invalid personalityIntensity or ghost fields
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      personalityIntensity: "ABUSIVE",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Cross-user isolation
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
});

test("Subjects: plannedDays validates EVERY element (not just index 0)", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("subjects").doc("sub_1").set({
      userId: ALICE_UID,
      name: "Linear Algebra",
      colorIndex: 0,
      weeklyTargetHours: 4.5,
      plannedDays: ["MON", "WED", "FRI"],
      createdAt: now,
      updatedAt: now,
    })
  );

  // Invalid second element in plannedDays MUST fail
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("subjects").doc("sub_bad_day").set({
      userId: ALICE_UID,
      name: "Physics",
      colorIndex: 1,
      weeklyTargetHours: 3.0,
      plannedDays: ["MON", "FUNDAY"],
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("StudyLogs: backward compatibility, new source/status/durationSeconds validation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("studyLogs").doc("log_new").set({
      userId: ALICE_UID,
      subjectId: "sub_1",
      subjectName: "Linear Algebra",
      topicTitle: "Eigenvalues",
      dateKey: "2026-12-03",
      studiedMinutes: 25,
      distractionMinutes: 2,
      focusOutcome: "COMPLETED",
      reflectionNote: "Solid sprint",
      durationSeconds: 1500,
      source: "FOCUS_TIMER",
      status: "COMPLETED",
      sessionId: "sess_1",
      deviceId: "android_tab_1",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Invalid source rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("studyLogs").doc("log_bad_src").set({
      userId: ALICE_UID,
      subjectId: "sub_1",
      subjectName: "Linear Algebra",
      topicTitle: "",
      dateKey: "2026-12-03",
      studiedMinutes: 10,
      distractionMinutes: 0,
      focusOutcome: "COMPLETED",
      reflectionNote: "",
      source: "FAKE_BOT",
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("Cross-device collections: devices, activityEvents, appRules, activeSessions, dailySummaries", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("devices").doc("dev_1").set({
      userId: ALICE_UID,
      deviceId: "dev_1",
      platform: "ANDROID",
      deviceName: "Pixel Tablet",
      monitoringEnabled: true,
      shieldEnabled: false,
      lastSyncAt: now,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("activityEvents").doc("evt_1").set({
      userId: ALICE_UID,
      deviceId: "dev_1",
      platform: "BROWSER",
      applicationIdentifier: "chrome",
      domain: "scholar.google.com",
      activityCategory: "STUDY",
      dateKey: "2026-12-03",
      startedAt: 1000,
      endedAt: 2800,
      durationSeconds: 1800,
      eventSource: "BROWSER_EXTENSION",
      sessionId: "",
      syncTimestamp: now,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("appRules").doc("rule_1").set({
      userId: ALICE_UID,
      packageOrDomain: "com.zhiliaoapp.musically",
      displayLabel: "Short Video",
      platform: "ANDROID",
      category: "BLOCKED",
      shieldBlocked: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("activeSessions").doc("sess_1").set({
      userId: ALICE_UID,
      sessionId: "sess_1",
      subjectId: "sub_1",
      subjectName: "Linear Algebra",
      topicTitle: "Dot Product",
      targetMinutes: 25,
      status: "ACTIVE",
      source: "FOCUS_TIMER",
      accumulatedSeconds: 0,
      distractionMinutes: 0,
      startedEpochMs: Date.now() - 5000,
      deviceId: "dev_1",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("dailySummaries").doc("2026-12-03").set({
      userId: ALICE_UID,
      dateKey: "2026-12-03",
      verifiedFocusSeconds: 1500,
      manualStudySeconds: 0,
      deviceActivityStudySeconds: 1800,
      distractionSeconds: 120,
      completedTopics: 2,
      targetMinutes: 120,
      targetMet: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Cross-user read denial on new collections
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("activityEvents").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("appRules").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("activeSessions").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("memories").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("academicRecords").get());
});

test("HSC 2027 onboarding profile, Know Me memories, and academicRecords rules", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set(validProfilePayload(ALICE_UID, now))
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      country: "Bangladesh",
      educationBoard: "Dhaka",
      collegeName: "Notre Dame College",
      academicLevel: "HSC",
      academicGroup: "Science",
      examYear: 2027,
      mainAcademicTarget: "GPA 5.0",
      admissionGoal: "BUET CSE",
      collegeScheduleSummary: "Sun-Thu 8am-1pm",
      preferredLanguage: "BN",
      accountabilityMode: "VERY_STRICT",
      onboardingCompleted: true,
      xpPoints: 120,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject invalid language or accountability mode
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      preferredLanguage: "FR",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      accountabilityMode: "CHILL",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Memories CRUD & confirmation
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("memories").doc("goal_admission").set({
      userId: ALICE_UID,
      category: "GOAL",
      title: "Admission Goal",
      content: "BUET CSE 2027",
      source: "AI_INFERRED",
      confirmedByUser: false,
      active: true,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("memories").doc("goal_admission").update({
      confirmedByUser: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("memories").doc("goal_admission").delete()
  );

  // Academic records: valid marks succeed; marks > maxMarks fails
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("academicRecords").doc("rec_1").set({
      userId: ALICE_UID,
      examTitle: "Physics 1st Paper CT-2",
      subjectName: "Physics",
      examDateKey: "2026-12-01",
      marks: 44,
      maxMarks: 50,
      grade: "A+",
      topicNotes: "Vector & Dynamics",
      source: "USER",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("academicRecords").doc("rec_bad").set({
      userId: ALICE_UID,
      examTitle: "Invalid Score",
      subjectName: "Chemistry",
      examDateKey: "2026-12-01",
      marks: 105,
      maxMarks: 100,
      grade: "A+",
      topicNotes: "",
      source: "USER",
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("Pseudo rivals: owner CRUD, healthy 9h ceiling enforcement, partial pause/archive/reset, and isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 5000);

  const validRival = {
    userId: ALICE_UID,
    displayName: "Aarav (AI Sim)",
    nickname: "Steady",
    avatarStyle: "EMERALD_SCHOLAR",
    colorThemeIndex: 0,
    bio: "Consistent morning physics sprints.",
    academicLevel: "HSC",
    examYear: 2027,
    academicGroup: "Science",
    subjectsCsv: "Physics, Higher Math, Chemistry",
    strongSubjectsCsv: "Physics",
    weakSubjectsCsv: "Organic Chemistry",
    goalNote: "BUET CSE",
    preset: "THE_CONSISTENT_ONE",
    difficulty: "COMPETITIVE",
    dailyTargetMinMin: 210,
    dailyTargetMaxMin: 300,
    weeklyTargetHours: 26,
    preferredStudyWindow: "MORNING",
    sessionMinMinutes: 40,
    sessionMaxMinutes: 55,
    breakMinutes: 10,
    dailySessionsMin: 4,
    dailySessionsMax: 6,
    restDayKey: "FRI",
    consistencyPercent: 85,
    variabilityPercent: 15,
    paused: false,
    archived: false,
    historyResetEpochMs: 0,
    createdAt: now,
    updatedAt: now,
  };

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("pseudoRivals").doc("starter_aarav").set(validRival)
  );

  // Partial update: pause, archive, history reset
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("pseudoRivals").doc("starter_aarav").update({
      paused: true,
      archived: true,
      historyResetEpochMs: Date.now() - 1000,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Unhealthy 17-hour cap (1020 min > 540 min) MUST fail
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("pseudoRivals").doc("rival_extreme").set({
      ...validRival,
      dailyTargetMaxMin: 1020,
    })
  );

  // Cross-user & unauthenticated denial
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("pseudoRivals").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("pseudoRivals").doc("starter_aarav").delete());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("pseudoRivals").get());
});

test("Wake alarms: owner CRUD, range validation, and cross-user isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 5000);

  const validAlarm = {
    userId: ALICE_UID,
    alarmId: "primary",
    enabled: true,
    hour: 6,
    minute: 0,
    repeatDays: ["SUN", "MON", "TUE", "WED", "THU", "SAT"],
    label: "Morning Study Routine",
    style: "MOTIVATING",
    language: "EN",
    vibrationEnabled: true,
    lightRoutineEnabled: true,
    lightThresholdLux: 75.0,
    lightRoutineMinutes: 10,
    musicEnabled: true,
    musicTrack: "SOFT_PIANO",
    musicVolumePercent: 28,
    snoozeMinutes: 5,
    maxSnoozes: 3,
    primaryDeviceId: "android_pixel_1",
    customMessage: "",
    createdAt: now,
    updatedAt: now,
  };

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("wakeAlarms").doc("primary").set(validAlarm)
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("wakeAlarms").doc("primary").update({
      hour: 5,
      minute: 45,
      repeatDays: [],
      style: "FIRM",
      language: "BN",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Multi-alarm with Part 4.2 device audio metadata & 25m light routine succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("wakeAlarms").doc("alarm_afternoon").set({
      ...validAlarm,
      alarmId: "alarm_afternoon",
      hour: 15,
      minute: 30,
      label: "Afternoon Revision",
      lightRoutineMinutes: 25,
      alarmSoundUri: "content://media/external/audio/media/42",
      alarmSoundName: "gentle_bell.mp3",
      alarmVolumePercent: 60,
      studyMusicUri: "content://media/external/audio/media/99",
      studyMusicName: "rain_lofi.mp3",
    })
  );

  // Oversized alarmSoundUri (> 512 chars) and out-of-range alarmVolumePercent (> 80) rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("wakeAlarms").doc("bad_uri").set({
      ...validAlarm,
      alarmId: "bad_uri",
      alarmSoundUri: "content://bad/" + "a".repeat(520),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("wakeAlarms").doc("bad_alarm_vol").set({
      ...validAlarm,
      alarmId: "bad_alarm_vol",
      alarmVolumePercent: 95,
    })
  );

  // Out-of-bounds music volume (> 70%) and invalid repeat day rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("wakeAlarms").doc("bad_vol").set({
      ...validAlarm,
      alarmId: "bad_vol",
      musicVolumePercent: 100,
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("wakeAlarms").doc("bad_day").set({
      ...validAlarm,
      alarmId: "bad_day",
      repeatDays: ["MON", "SOMEDAY"],
    })
  );

  // Cross-user isolation & delete by owner
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("wakeAlarms").get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("wakeAlarms").doc("primary").update({
      enabled: false,
      updatedAt: new Date(Date.now() - 200),
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("wakeAlarms").doc("alarm_afternoon").delete()
  );
});

test("Universal Ecosystem: device revocation blocks telemetry, sessions, and focus leases", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 5000);
  const nowMs = Date.now() - 2000;

  // Register NOVA Desk & Windows Companion devices
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("devices").doc("desk_laptop_1").set({
      userId: ALICE_UID,
      deviceId: "desk_laptop_1",
      platform: "WEB_DESK",
      deviceName: "Workstation Browser",
      monitoringEnabled: false,
      shieldEnabled: false,
      monitoringPaused: false,
      permissionStatus: "GRANTED",
      appVersion: "1.0.0",
      deviceSchemaVersion: 2,
      lastSeenAt: nowMs,
      revokedAt: 0,
      lastSyncAt: now,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("devices").doc("win_pc_1").set({
      userId: ALICE_UID,
      deviceId: "win_pc_1",
      platform: "WINDOWS",
      deviceName: "Desktop PC",
      monitoringEnabled: true,
      shieldEnabled: true,
      monitoringPaused: false,
      permissionStatus: "GRANTED",
      appVersion: "1.0.0",
      deviceSchemaVersion: 2,
      lastSeenAt: nowMs,
      revokedAt: 0,
      lastSyncAt: now,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Revoking while leaving monitoringEnabled = true MUST fail
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("devices").doc("win_pc_1").update({
      revokedAt: Date.now() - 1000,
      monitoringEnabled: true,
      shieldEnabled: false,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Valid revocation turns off monitoring & shield
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("devices").doc("win_pc_1").update({
      revokedAt: Date.now() - 900,
      monitoringEnabled: false,
      shieldEnabled: false,
      updatedAt: new Date(Date.now() - 900),
    })
  );

  // Revoked device cannot un-revoke itself
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("devices").doc("win_pc_1").update({
      revokedAt: 0,
      monitoringEnabled: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Revoked device cannot upload activityEvents or claim focusLeases
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("activityEvents").doc("evt_revoked").set({
      userId: ALICE_UID,
      deviceId: "win_pc_1",
      platform: "WINDOWS",
      applicationIdentifier: "obsidian.exe",
      domain: "",
      activityCategory: "STUDY",
      dateKey: "2026-12-05",
      startedAt: 1000,
      endedAt: 2200,
      durationSeconds: 1200,
      eventSource: "WINDOWS_AGENT",
      sessionId: "",
      syncTimestamp: now,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("focusLeases").doc("active").set({
      userId: ALICE_UID,
      sessionId: "sess_revoked",
      subjectId: "sub_1",
      subjectName: "Physics",
      topicTitle: "",
      targetMinutes: 25,
      status: "ACTIVE",
      source: "FOCUS_TIMER",
      accumulatedSeconds: 0,
      distractionMinutes: 0,
      startedEpochMs: nowMs,
      ownerDeviceId: "win_pc_1",
      ownerPlatform: "WINDOWS",
      ownerDeviceName: "Desktop PC",
      lastHeartbeatAt: nowMs,
      leaseExpiresAt: nowMs + 90000,
      transferVersion: 1,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Cross-user device access denied
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("devices").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("devices").doc("desk_laptop_1").delete());
});

test("Universal Ecosystem: active registered device enforcement, immutability, delete-revoked guard & widened topics", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 5000);
  const nowMs = Date.now() - 2000;
  const futureMs = Date.now() + 90000;

  const baseDevice = (id, platform, name) => ({
    userId: ALICE_UID,
    deviceId: id,
    platform,
    deviceName: name,
    monitoringEnabled: true,
    shieldEnabled: false,
    monitoringPaused: false,
    permissionStatus: "GRANTED",
    appVersion: "1.0.0",
    deviceSchemaVersion: 2,
    lastSeenAt: nowMs,
    revokedAt: 0,
    lastSyncAt: now,
    createdAt: now,
    updatedAt: now,
  });

  // 1. Unregistered device cannot write activityEvents
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("activityEvents").doc("unreg_evt").set({
      userId: ALICE_UID,
      deviceId: "unregistered_dev",
      platform: "BROWSER",
      applicationIdentifier: "chrome",
      domain: "khanacademy.org",
      activityCategory: "STUDY",
      dateKey: "2026-12-06",
      startedAt: 1000,
      endedAt: 1600,
      durationSeconds: 600,
      eventSource: "BROWSER_EXTENSION",
      sessionId: "",
      syncTimestamp: now,
      createdAt: now,
      updatedAt: now,
    })
  );

  // 2. Unregistered device cannot write activeSessions
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("activeSessions").doc("sess_unreg").set({
      userId: ALICE_UID,
      sessionId: "sess_unreg",
      subjectId: "sub_1",
      subjectName: "Physics",
      topicTitle: "Optics",
      targetMinutes: 25,
      status: "ACTIVE",
      source: "FOCUS_TIMER",
      accumulatedSeconds: 0,
      distractionMinutes: 0,
      startedEpochMs: nowMs,
      deviceId: "unregistered_dev",
      createdAt: now,
      updatedAt: now,
    })
  );

  // 3. Unregistered device cannot claim focusLeases/active
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("focusLeases").doc("active").set({
      userId: ALICE_UID,
      sessionId: "sess_unreg",
      subjectId: "sub_1",
      subjectName: "Physics",
      topicTitle: "",
      targetMinutes: 25,
      status: "ACTIVE",
      source: "NOVA_DESK",
      accumulatedSeconds: 0,
      distractionMinutes: 0,
      startedEpochMs: nowMs,
      ownerDeviceId: "unregistered_dev",
      ownerPlatform: "WEB_DESK",
      ownerDeviceName: "Unknown",
      lastHeartbeatAt: nowMs,
      leaseExpiresAt: futureMs,
      transferVersion: 1,
      createdAt: now,
      updatedAt: now,
    })
  );

  // 4. Register valid active devices
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("devices").doc("desk_reg_1").set(
      baseDevice("desk_reg_1", "WEB_DESK", "NOVA Desk")
    )
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("devices").doc("android_reg_1").set(
      baseDevice("android_reg_1", "ANDROID", "Pixel Tablet")
    )
  );

  // Immutable userId & platform updates on devices must fail
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("devices").doc("desk_reg_1").update({
      platform: "ANDROID",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("devices").doc("desk_reg_1").update({
      userId: BOB_UID,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Registered active device succeeds on activeSessions and focusLeases
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("activeSessions").doc("sess_reg_1").set({
      userId: ALICE_UID,
      sessionId: "sess_reg_1",
      subjectId: "sub_1",
      subjectName: "Physics",
      topicTitle: "Optics",
      targetMinutes: 25,
      status: "ACTIVE",
      source: "NOVA_DESK",
      accumulatedSeconds: 0,
      distractionMinutes: 0,
      startedEpochMs: nowMs,
      deviceId: "desk_reg_1",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("focusLeases").doc("active").set({
      userId: ALICE_UID,
      sessionId: "sess_reg_1",
      subjectId: "sub_1",
      subjectName: "Physics",
      topicTitle: "Optics",
      targetMinutes: 25,
      status: "ACTIVE",
      source: "NOVA_DESK",
      accumulatedSeconds: 10,
      distractionMinutes: 0,
      startedEpochMs: nowMs,
      ownerDeviceId: "desk_reg_1",
      ownerPlatform: "WEB_DESK",
      ownerDeviceName: "NOVA Desk",
      lastHeartbeatAt: nowMs,
      leaseExpiresAt: futureMs,
      transferVersion: 1,
      createdAt: now,
      updatedAt: now,
    })
  );

  // 5-6. Revoke desk_reg_1 cleanly -> subsequent activeSessions update or lease renewal by desk_reg_1 fails
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("devices").doc("desk_reg_1").update({
      revokedAt: Date.now() - 800,
      monitoringEnabled: false,
      shieldEnabled: false,
      updatedAt: new Date(Date.now() - 800),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("activeSessions").doc("sess_reg_1").update({
      accumulatedSeconds: 60,
      updatedAt: new Date(Date.now() - 400),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("focusLeases").doc("active").update({
      accumulatedSeconds: 60,
      lastHeartbeatAt: Date.now() - 400,
      leaseExpiresAt: Date.now() + 90000,
      updatedAt: new Date(Date.now() - 400),
    })
  );

  // 7. Deleting a revoked device is blocked, whereas deleting an un-revoked device succeeds
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("devices").doc("desk_reg_1").delete()
  );

  // 8. Active registered android_reg_1 CAN take over lease from revoked desk_reg_1
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("focusLeases").doc("active").update({
      ownerDeviceId: "android_reg_1",
      ownerPlatform: "ANDROID",
      ownerDeviceName: "Pixel Tablet",
      accumulatedSeconds: 20,
      lastHeartbeatAt: Date.now() - 200,
      leaseExpiresAt: Date.now() + 90000,
      transferVersion: 2,
      updatedAt: new Date(Date.now() - 200),
    })
  );

  // Non-revoked temporary device can be deleted cleanly
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("devices").doc("temp_dev").set(
      baseDevice("temp_dev", "BROWSER", "Temp Chrome")
    )
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("devices").doc("temp_dev").delete()
  );

  // 9-10. Widened topic caps (chapterTitle <= 300, topicTitle <= 500; 501 rejected)
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("subjects").doc("sub_1").set({
      userId: ALICE_UID,
      name: "Physics",
      colorIndex: 0,
      weeklyTargetHours: 4,
      plannedDays: ["MON", "WED"],
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("topics").doc("topic_long_ok").set({
      userId: ALICE_UID,
      subjectId: "sub_1",
      chapterTitle: "C".repeat(300),
      topicTitle: "T".repeat(500),
      dayOfWeek: "MON",
      estimatedMinutes: 45,
      completed: false,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("topics").doc("topic_too_long").set({
      userId: ALICE_UID,
      subjectId: "sub_1",
      chapterTitle: "C".repeat(10),
      topicTitle: "T".repeat(501),
      dayOfWeek: "MON",
      estimatedMinutes: 45,
      completed: false,
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("Universal Ecosystem: activityEvents monotonic updates & focusLeases versioned transfer", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 5000);
  const futureMs = Date.now() + 90000;
  const nowMs = Date.now() - 1000;

  // Register active devices before uploading activityEvents or claiming focusLeases
  for (const [id, platform, name] of [
    ["browser_1", "BROWSER", "Chrome Extension"],
    ["desk_1", "WEB_DESK", "NOVA Desk"],
    ["android_1", "ANDROID", "Pixel Tablet"],
  ]) {
    await assertSucceeds(
      aliceDb.collection("users").doc(ALICE_UID).collection("devices").doc(id).set({
        userId: ALICE_UID,
        deviceId: id,
        platform,
        deviceName: name,
        monitoringEnabled: true,
        shieldEnabled: false,
        monitoringPaused: false,
        permissionStatus: "GRANTED",
        appVersion: "1.0.0",
        deviceSchemaVersion: 2,
        lastSeenAt: nowMs,
        revokedAt: 0,
        lastSyncAt: now,
        createdAt: now,
        updatedAt: now,
      })
    );
  }

  // Monotonic activityEvent create + idempotent replay + shrink rejection
  const evtRef = aliceDb.collection("users").doc(ALICE_UID).collection("activityEvents").doc("browser_1_2026-12-05_khan");
  await assertSucceeds(
    evtRef.set({
      userId: ALICE_UID,
      deviceId: "browser_1",
      platform: "BROWSER",
      applicationIdentifier: "chrome",
      domain: "khanacademy.org",
      activityCategory: "STUDY",
      dateKey: "2026-12-05",
      startedAt: 1000,
      endedAt: 1600,
      durationSeconds: 600,
      eventSource: "BROWSER_EXTENSION",
      sessionId: "",
      syncTimestamp: now,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Monotonic forward update succeeds
  await assertSucceeds(
    evtRef.update({
      endedAt: 2200,
      durationSeconds: 1200,
      syncTimestamp: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Attempting to decrease durationSeconds or mutate startedAt fails
  await assertFails(
    evtRef.update({
      endedAt: 1500,
      durationSeconds: 500,
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    evtRef.update({
      startedAt: 500,
      endedAt: 2200,
      durationSeconds: 1200,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Focus lease: only 'active' doc ID permitted
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("focusLeases").doc("second_lease").set({
      userId: ALICE_UID,
      sessionId: "sess_1",
      subjectId: "sub_1",
      subjectName: "Physics",
      topicTitle: "",
      targetMinutes: 25,
      status: "ACTIVE",
      source: "NOVA_DESK",
      accumulatedSeconds: 0,
      distractionMinutes: 0,
      startedEpochMs: nowMs,
      ownerDeviceId: "desk_1",
      ownerPlatform: "WEB_DESK",
      ownerDeviceName: "NOVA Desk",
      lastHeartbeatAt: nowMs,
      leaseExpiresAt: futureMs,
      transferVersion: 1,
      createdAt: now,
      updatedAt: now,
    })
  );

  const leaseRef = aliceDb.collection("users").doc(ALICE_UID).collection("focusLeases").doc("active");
  await assertSucceeds(
    leaseRef.set({
      userId: ALICE_UID,
      sessionId: "sess_1",
      subjectId: "sub_1",
      subjectName: "Physics",
      topicTitle: "Optics",
      targetMinutes: 25,
      status: "ACTIVE",
      source: "NOVA_DESK",
      accumulatedSeconds: 120,
      distractionMinutes: 0,
      startedEpochMs: nowMs,
      ownerDeviceId: "desk_1",
      ownerPlatform: "WEB_DESK",
      ownerDeviceName: "NOVA Desk",
      lastHeartbeatAt: nowMs,
      leaseExpiresAt: futureMs,
      transferVersion: 1,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Silent takeover without bumping transferVersion while un-expired MUST fail
  await assertFails(
    leaseRef.update({
      ownerDeviceId: "android_1",
      ownerPlatform: "ANDROID",
      ownerDeviceName: "Pixel Tablet",
      lastHeartbeatAt: Date.now() - 200,
      leaseExpiresAt: Date.now() + 90000,
      transferVersion: 1,
      updatedAt: new Date(Date.now() - 200),
    })
  );

  // Explicit transfer bumping transferVersion -> 2 succeeds
  await assertSucceeds(
    leaseRef.update({
      ownerDeviceId: "android_1",
      ownerPlatform: "ANDROID",
      ownerDeviceName: "Pixel Tablet",
      accumulatedSeconds: 125,
      lastHeartbeatAt: Date.now() - 100,
      leaseExpiresAt: Date.now() + 90000,
      transferVersion: 2,
      updatedAt: new Date(Date.now() - 100),
    })
  );

  // Cross-user lease isolation
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("focusLeases").doc("active").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("focusLeases").doc("active").delete());

  // ── Phase A/C Owner Vault & Zero-Trust Cross-Device Pairing Rules ──────────
  const vaultId = `vault_${ALICE_UID}`;
  const vaultRef = aliceDb.collection("ownerVaults").doc(vaultId);
  await assertSucceeds(
    vaultRef.set({
      vaultId,
      ownerUid: ALICE_UID,
      memberUids: [ALICE_UID],
      displayName: "Alice",
      schemaVersion: 3,
      updatedAt: now,
    })
  );

  // Strangers cannot read or list ownerVaults
  await assertFails(bobDb.collection("ownerVaults").doc(vaultId).get());
  await assertFails(bobDb.collection("ownerVaults").get());

  // TrustedDevice requires publicKeyBase64 and member status
  await assertSucceeds(
    vaultRef.collection("trustedDevices").doc("nova_and_1").set({
      vaultId,
      deviceId: "nova_and_1",
      platform: "ANDROID",
      deviceName: "Walpad 8G",
      publicKeyBase64: "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAE1234567890abcdef",
      updatedAt: now,
    })
  );
  await assertFails(
    bobDb.collection("ownerVaults").doc(vaultId).collection("trustedDevices").doc("rogue_dev").set({
      vaultId,
      deviceId: "rogue_dev",
      publicKeyBase64: "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAErogue",
      updatedAt: now,
    })
  );

  // Pairing invite & exact-code non-listable lookup
  await assertSucceeds(
    vaultRef.collection("pairingInvites").doc("PAIR7788").set({
      vaultId,
      inviteCode: "PAIR7788",
      challengeNonce: "nonce_abc",
      status: "PENDING",
      expiresAtMs: futureMs,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    aliceDb.collection("pairingLookup").doc("PAIR7788").set({
      vaultId,
      inviteCode: "PAIR7788",
      challengeNonce: "nonce_abc",
      expiresAtMs: futureMs,
    })
  );
  // pairingLookup MUST NOT be listable by anyone
  await assertFails(bobDb.collection("pairingLookup").get());
  await assertFails(aliceDb.collection("pairingLookup").get());
  // Exact lookup with known code succeeds for authenticated device claiming
  await assertSucceeds(bobDb.collection("pairingLookup").doc("PAIR7788").get());

  // Claiming a PENDING invite allows attaching claim signature, cannot spoof status directly to APPROVED
  await assertFails(
    bobDb.collection("ownerVaults").doc(vaultId).collection("pairingInvites").doc("PAIR7788").update({
      status: "APPROVED",
      claimedByUid: BOB_UID,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    bobDb.collection("ownerVaults").doc(vaultId).collection("pairingInvites").doc("PAIR7788").update({
      status: "CLAIMED",
      claimedByUid: BOB_UID,
      claimedByDeviceId: "nova_win_hp1",
      claimedByDeviceName: "HP EliteBook G6",
      claimedByPlatform: "WINDOWS",
      claimedPublicKeyBase64: "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEwinpub",
      claimedSignatureBase64: "MEUCIQCsig==",
      updatedAt: now,
    })
  );

  // Audit logs are append-only (no update/delete even by owner)
  const auditRef = vaultRef.collection("auditLogs").doc("aud_1");
  await assertSucceeds(
    auditRef.set({
      vaultId,
      actorDeviceId: "nova_and_1",
      eventType: "VAULT_BOOTSTRAPPED",
      summary: "OK",
      createdAt: now,
    })
  );
  await assertFails(auditRef.update({ summary: "tampered" }));
  await assertFails(auditRef.delete());

  // Ecosystem domain collections (To-do & Books) isolate strictly by owner
  const todoRef = aliceDb.collection("users").doc(ALICE_UID).collection("todos").doc("todo_1");
  await assertSucceeds(
    todoRef.set({
      userId: ALICE_UID,
      title: "Solve Physics Ch 3",
      completed: false,
      updatedAt: now,
    })
  );
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("todos").doc("todo_1").get());
});



