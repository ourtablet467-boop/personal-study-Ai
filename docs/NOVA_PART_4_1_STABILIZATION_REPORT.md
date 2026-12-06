# NOVA Part 4.1 — Technical Stabilization & Verification Report

**Product:** NOVA — Personal AI Study Companion  
**Canonical Firebase Project:** `gen-lang-client-0652941312`  
**Canonical Firestore Database:** `ai-studio-android-personal-85f6b1cb-a57e-4f2d-8df0-0b33709c3b31`  
**Android Application ID:** `com.aistudio.sproutstudy.qvmkrt` (`namespace = "com.example"`, `minSdk = 24`, `targetSdk = 36`)

---

## 1. Baseline Repository & Environment Note

- **No `.git` metadata in `/app/applet`:** The cloud workspace snapshot does not include a `.git` directory, so local commit hashes, branch refs, and `git diff` cannot be queried or fabricated. All verification was performed against the live file tree on disk.
- **No production cloud writes:** `firestore.rules` and app code were never deployed to production; all security rule tests executed locally via Firebase Firestore Emulator (`--project demo-no-project`).
- **Baseline audit reference:** All inspected defects (`EXT-1..4`, `DESK-1..3`, `RULES-1..2`, `ANA-1`, `ALM-1..3`, `PLN-1`, `WIN-1`, `DOC-1`) were catalogued in `docs/NOVA_PART_4_1_BASELINE_AUDIT.md` prior to applying fixes.

---

## 2. Chrome Extension Fixes (`integrations/chrome-extension/`)

1. **`EXT-1` Epoch-Zero & Invalid Timestamp Fix (`core_logic.js`)**:
   - Replaced truthy `if (!startedAtMs)` check with `Number.isFinite(...)` and `< 0` validation in `capSegmentElapsedSeconds()`. Epoch `0` intervals now compute accurately while `NaN`, `Infinity`, negative values, and `now < start` safely return `0`.
2. **`EXT-2` Multi-Account Bucket Isolation & Sign-Out Safety (`background.js`, `popup.js`)**:
   - Scoped `dailyBuckets` per user (`dailyBucketsByUser[uid]`) and tagged `activeTracking` with `userId`.
   - On `SIGN_OUT`, flushes active tracking segment into the outgoing user's bucket, clears auth tokens/lease/session keys, and rejects token refresh responses whose `user_id` mismatches `cfg.userId`.
   - `popup.js` renders buckets strictly scoped to the active `userId`.
3. **`EXT-3` Focus Shield vs Remote Lease Decoupling (`core_logic.js`, `background.js`, `popup.js`)**:
   - Added pure `shouldEnforceFocusShield({ focusShieldActive, monitoringPaused, bypassUntilMs, nowMs })`.
   - `remoteLeaseActive` surfaces purely as a status indicator; blocking occurs **only** when the user enables `focusShieldActive` (and not paused/bypassed). Preserved `youtube.com` `NEUTRAL` + unblocked default.
4. **`EXT-4` Bridge Status Honesty (`options.html`, `README.md`)**:
   - Removed instructions referencing nonexistent `install_nova_companion.ps1`; replaced with honest Part 4.2 status note for `com.nova.local_bridge`.

---

## 3. NOVA Desk Fixes (`integrations/nova-desk/`)

1. **`DESK-1` Same-Device Multi-Tab Conflict Detection (`src/lib/focusLease.ts`, `FocusPage.tsx`)**:
   - Added `isLeaseConflict(lease, localDeviceId, candidateSessionId, nowMs)` detecting conflicts across both different devices AND different `sessionId`s on the same `localDeviceId` (same-browser multi-tab guard), while permitting safe resume of the matching `sessionId`.
   - Heartbeat transaction (`executeHeartbeatDeskFocusLeaseTx`) checks `!isLeaseTerminal` and `!isLeaseExpired` to block heartbeats against expired leases.
2. **`DESK-2` Strict Read-Before-Write Completion Transaction (`src/lib/repository.ts`)**:
   - Extracted `executeCompleteOrReleaseLeaseTx`, `executeAcquireDeskFocusLeaseTx`, `executeTransferFocusLeaseTx`, and `executeHeartbeatDeskFocusLeaseTx`.
   - Completion/release executes **all `tx.get()` reads (`leaseRef`, `logRef`) before any write**, creates `studyLogs/{sessionId}` and awards `xpPoints` idempotently at most once.
3. **`DESK-3` UID-Bound Offline Queue & Sign-Out Preservation (`models.ts`, `focusLease.ts`, `firebase.ts`, `App.tsx`, `SettingsPage.tsx`)**:
   - Added `userId` to `OfflinePendingFocusRecord`, validated `head.userId === user.uid` before reconciliation, cleared React state immediately on sign-out, added `preserveOfflineQueueForUid` option to `purgeDeskLocalStorageOnSignOut`, and added an explicit confirmation dialog in `SettingsPage.tsx` when `offlineQueueCount > 0`.
4. **`PLN-1` Desk Planner Parity (`repository.ts`, `PlannerPage.tsx`)**:
   - Widened `addStudyTopic` limits to `chapterTitle <= 300`, `topicTitle 1..500`, and switched `PlannerPage.tsx` topic input to multiline `<textarea>` with live character counters and validation.

---

## 4. Firestore Security Rules & Contracts (`firestore.rules`, `firestore.test.js`, `SHARED_ECOSYSTEM_CONTRACTS.md`)

1. **`RULES-1` Active Registered Device Enforcement**:
   - Replaced `isDeviceRevoked` (which allowed unregistered/forged device IDs!) with `isActiveRegisteredDevice(userId, devId)` verifying `exists(/databases/.../devices/$(devId))`, matching `userId`, valid `platform`, and `revokedAt == 0`.
   - Enforced on `activityEvents`, `activeSessions` (`create`/`update`), and `focusLeases` (`create`/`update`).
2. **`RULES-2` Revoked Device Delete Block & Topic Schema Widening**:
   - Denied `delete` on `devices/{deviceId}` whenever `revokedAt > 0`, closing the delete-and-reregister revocation bypass; kept `userId`/`platform` immutable on `update`.
   - Widened `isValidStudyTopic` in `firestore.rules` to `chapterTitle <= 300`, `topicTitle 1..500` (while keeping `studyLogs`/`focusLeases`/`activeSessions` `topicTitle <= 120`).
3. **Android Repository Parity (`StudyRepository.kt`, `ActivityMonitorWorker.kt`, `StudyViewModel.kt`)**:
   - Added `ensureActiveDeviceRegistered` pre-check in `StudyRepository` before `acquireFocusLease`, `upsertActiveFocusSession`, and `saveActivityEventsBatch`.
   - Updated `ActivityMonitorWorker` and `StudyViewModel.syncDeviceUsageNow` to register/verify the active device **before** writing `activityEvents`.
   - Fixed `saveActivityEventsBatch` and `recordStudyLog` idempotency/update rules parity (`createdAt` immutability & monotonic `endedAt`/`durationSeconds` updates on existing daily docs).

---

## 5. Cross-Platform Interval Analytics (`ProgressAnalyticsEngine.kt` & `analytics.ts`)

- **`ANA-1` Exact `[startedAt, endedAt]` Interval Subtraction**:
  - Replaced coarse full-day `browserDates` exclusion in both Kotlin (`ProgressAnalyticsEngine.kt`) and TypeScript (`analytics.ts`) with symmetric `mergeClosedIntervals` + `subtractIntervals` logic.
  - Windows browser executable intervals (`chrome.exe`, `msedge.exe`, etc.) on the same `dateKey` now subtract **only** the overlapping `[startedAt, endedAt]` sub-intervals covered by Chrome `BROWSER_EXTENSION` domain events, preserving uncovered portions and other non-overlapping browsers accurately.
  - Added 8 parity test cases to both `ecosystemParity.test.ts` and `ProgressAnalyticsTest.kt`.

---

## 6. Android Wake-Up Alarm & Weekly Planner Fixes

1. **`ALM-1` Android 14+ Full-Screen Intent Support (`WakeAlarmScheduler.kt`, `WakeAlarmSettingsCard.kt`)**:
   - Added `canUseFullScreenIntent(context)` (`NotificationManager.canUseFullScreenIntent()` on API 34+) and `createFullScreenIntentSettingsIntent(context)` (`ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT`).
   - Added actionable status banner & `"Grant Full-Screen Alarm"` Settings button in `WakeAlarmSettingsCard.kt` plus explicit Android-only local scope copy in `WakeAlarmSettingsCard.kt` and `DevicesAndSyncScreen.kt`.
2. **`ALM-2` Audio Phase State Machine (`WakeMusicSynthesizer.kt`, `WakeAlarmReceiver.kt`, `WakeAlarmActivity.kt`)**:
   - Implemented `WakeAlarmAudioStateMachine` with `WakeAudioPhase` (`IDLE`, `RINGING`, `LIGHT_ROUTINE_AMBIENCE`, `DARKNESS_REMINDER`, `COMPLETED`).
   - Ensures idempotent re-entry on same `triggerEpochMs` across Activity rotation/recreation (`rememberSaveable` + controller state sync), phase-accurate unmute restoration (alert vs gentle ambience), non-looping darkness reminder transitions, complete silence on completion, and isolated preview audio controller.
3. **`PLN-1` Android Weekly Planner Multiline Input (`WeeklyPlanScreen.kt`, `WeeklyPlanDraftParser.kt`, `WritePasteWeeklyPlanDialog.kt`, `StudyRepository.kt`)**:
   - Removed silent `100`/`120` clipping in `AddTopicDialog`, `WeeklyPlanDraftParser` (including chapter headers ending with `:` up to 300 chars), `WritePasteWeeklyPlanDialog`, and `StudyRepository.addTopic`.
   - Upgraded `AddTopicDialog` with bounded `DialogProperties(usePlatformDefaultWidth = false)`, multiline inputs (`minLines = 2`, `maxLines = 4`), live `300`/`500` character counters, and inline error validation (`topic_validation_error`).

---

## 7. Verification Summary (All Run After Final Edits)

| Subsystem | Command | Outcome | Scope / Notes |
|---|---|---|---|
| **Chrome Extension** | `node --test integrations/chrome-extension/tests/extension.test.mjs && node --check integrations/chrome-extension/*.js` + `manifest.json` JSON parse | **PASSED (`7/7` tests, exit 0)** | Epoch 0, multi-account isolation, Shield vs Lease, YouTube neutral default, Windows ack safety, JS syntax. |
| **NOVA Desk (Web)** | `npm --prefix integrations/nova-desk test && npm --prefix integrations/nova-desk run build` | **PASSED (`10/10` Vitest tests, Vite build clean)** | Multi-tab lease conflict, read-before-write tx, idempotent XP, UID-bound offline queue, interval analytics, TypeScript & bundle build. |
| **Firestore Security Rules** | `firebase emulators:exec --only firestore --project demo-no-project "node --test firestore.test.js"` | **PASSED (`11/11` tests, exit 0)** | Unregistered device block, revoked delete block, immutable fields, lease version check, 300/500 topic rules. |
| **Android App Tests** | `gradle :app:testDebugUnitTest` | **PASSED (`58/58` tests across 13 suites, BUILD SUCCESSFUL)** | Alarm state machine (`WakeAlarmTest` 7), multiline Weekly Plan (`WeeklyPlanPasteAndParserTest` 6), interval analytics (`ProgressAnalyticsTest` 3), UI & Robolectric suites. |
| **Android Build** | `compile_applet` | **PASSED (`Build succeeded - the applet is compiled`)** | Full Kotlin & resource compilation verified. |
| **Windows Agent** | `python3 -m py_compile integrations/windows-agent/nova_windows_agent.py` | **PASSED (syntax only, exit 0)** | Win32 runtime not executable on Linux container; **Part 4.2 incomplete** (see Section 8). |

---

## 8. Windows Part 4.2 Incomplete Status (Honest Disclosure)

The following Windows Companion capabilities belong to **Part 4.2** and **have NOT been implemented** in this repository yet:
- Local SQLite (`WAL`) offline activity/telemetry queue
- Chrome Native Messaging host (`com.nova.local_bridge`)
- Windows tray UI & Focus Shield overlay
- `install_nova_companion.ps1` PowerShell installer
- PyInstaller `.spec` / standalone `.exe` packaging
- Automated Windows runtime test suite

Only the baseline polling script `integrations/windows-agent/nova_windows_agent.py`, `requirements.txt`, and `config.example.json` exist currently.

---

## 9. Modified & Created Files Summary

- **Docs & Metadata:** `README.md`, `integrations/windows-agent/README.md`, `integrations/SHARED_ECOSYSTEM_CONTRACTS.md`, `docs/NOVA_PART_4_1_BASELINE_AUDIT.md`, `docs/NOVA_USER_AND_VERIFICATION_GUIDE_BN.md`, `docs/NOVA_PART_4_1_STABILIZATION_REPORT.md`
- **Chrome Extension:** `integrations/chrome-extension/{core_logic.js,background.js,popup.js,options.html,README.md,tests/extension.test.mjs}`
- **NOVA Desk:** `integrations/nova-desk/src/lib/{models.ts,focusLease.ts,repository.ts,firebase.ts,analytics.ts}`, `integrations/nova-desk/src/{App.tsx,pages/FocusPage.tsx,pages/PlannerPage.tsx,pages/SettingsPage.tsx}`, `integrations/nova-desk/src/lib/__tests__/{deskStabilization.test.ts,ecosystemParity.test.ts}`
- **Firebase Rules & Tests:** `firestore.rules`, `firestore.test.js`
- **Android App & Tests:** `app/src/main/java/com/example/alarm/{WakeAlarmScheduler.kt,WakeMusicSynthesizer.kt,WakeAlarmReceiver.kt,WakeAlarmActivity.kt}`, `app/src/main/java/com/example/core/ProgressAnalyticsEngine.kt`, `app/src/main/java/com/example/data/StudyRepository.kt`, `app/src/main/java/com/example/monitoring/ActivityMonitorWorker.kt`, `app/src/main/java/com/example/planner/WeeklyPlanDraftParser.kt`, `app/src/main/java/com/example/viewmodel/StudyViewModel.kt`, `app/src/main/java/com/example/ui/screens/{WakeAlarmSettingsCard.kt,DevicesAndSyncScreen.kt,WeeklyPlanScreen.kt,WritePasteWeeklyPlanDialog.kt}`, `app/src/test/java/com/example/{ProgressAnalyticsTest.kt,WakeAlarmTest.kt,WeeklyPlanPasteAndParserTest.kt}`
