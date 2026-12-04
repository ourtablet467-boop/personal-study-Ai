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
    companionName: "Sprout",
    dailyTargetMinutes: 120,
    weeklyTargetHours: 14,
    nightlyCheckInHour: 20,
    nightlyCheckInMinute: 30,
    focusReminderEnabled: true,
    appBlockHookEnabled: false,
    activityMonitorHookEnabled: false,
    createdAt: now,
    updatedAt: now,
  };
}

function validSubjectPayload(uid, now) {
  return {
    userId: uid,
    name: "Linear Algebra",
    colorIndex: 0,
    weeklyTargetHours: 4.5,
    plannedDays: ["MON", "WED", "FRI"],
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
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("topics").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("studyLogs").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("companionMessages").get());
});

test("User profile: owner create, partial update, and cross-user denial", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set(validProfilePayload(ALICE_UID, now))
  );

  // Partial update of mutable settings
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      dailyTargetMinutes: 150,
      companionName: "Leafy",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject immutable createdAt modification and ghost fields
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: new Date(Date.now() - 500),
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
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      displayName: "Hijacked",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  // Reject listing /users root collection
  await assertFails(aliceDb.collection("users").get());
});

test("Subjects and Topics: parent existence, @DocumentId exclusion, and updates", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 5000);

  // Create subject without "id" field
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("subjects").doc("sub_1").set(
      validSubjectPayload(ALICE_UID, now)
    )
  );

  // Reject @DocumentId "id" key inside document payload
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("subjects").doc("sub_bad").set({
      id: "sub_bad",
      ...validSubjectPayload(ALICE_UID, now),
    })
  );

  // Reject topic referencing non-existent parent subject
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("topics").doc("top_orphan").set({
      userId: ALICE_UID,
      subjectId: "nonexistent_sub",
      chapterTitle: "Ch 1",
      topicTitle: "Orphan Topic",
      dayOfWeek: "MON",
      estimatedMinutes: 30,
      completed: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Valid topic referencing sub_1
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("topics").doc("top_1").set({
      userId: ALICE_UID,
      subjectId: "sub_1",
      chapterTitle: "Chapter 1: Vectors",
      topicTitle: "Dot Product",
      dayOfWeek: "MON",
      estimatedMinutes: 45,
      completed: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Toggle completed task
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("topics").doc("top_1").update({
      completed: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // List subcollections (empty & populated)
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("subjects").get());
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("topics").get());

  // Cross-user list denial
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("subjects").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("topics").get());
});

test("StudyLogs and CompanionMessages: valid writes, bounds, and future timestamp rejection", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("studyLogs").doc("log_1").set({
      userId: ALICE_UID,
      subjectId: "sub_1",
      subjectName: "Linear Algebra",
      topicTitle: "Dot Product",
      dateKey: "2026-12-03",
      studiedMinutes: 45,
      distractionMinutes: 5,
      focusOutcome: "COMPLETED",
      reflectionNote: "Good momentum",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Reject future timestamp
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("studyLogs").doc("log_future").set({
      userId: ALICE_UID,
      subjectId: "sub_1",
      subjectName: "Linear Algebra",
      topicTitle: "",
      dateKey: "2026-12-03",
      studiedMinutes: 30,
      distractionMinutes: 0,
      focusOutcome: "COMPLETED",
      reflectionNote: "",
      createdAt: new Date(Date.now() + 60000),
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Companion message create
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("companionMessages").doc("msg_1").set({
      userId: ALICE_UID,
      sender: "COMPANION",
      message: "Ready for a calm focus sprint?",
      mood: "HAPPY",
      messageType: "MOTIVATION",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Companion messages are immutable (no update allowed)
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("companionMessages").doc("msg_1").update({
      message: "Edited",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});
