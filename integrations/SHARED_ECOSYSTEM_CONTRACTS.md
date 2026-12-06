# NOVA Universal Ecosystem — Shared Cross-Platform Contracts

Canonical specification shared by **NOVA Mobile (Android)**, **NOVA Desk (Web PWA)**, **NOVA Browser (Chrome MV3)**, and **NOVA Windows Companion (Python Win32)**.

---

## 1. Shared Firebase Identity (Non-Negotiable)

All 4 clients authenticate as the **same Firebase Auth user (`uid`)** and read/write the **same named Firestore database**:

- **Firebase Project ID**: `gen-lang-client-0652941312`
- **Firebase Project Number**: `857057040908`
- **Firestore Database ID**: `ai-studio-android-personal-85f6b1cb-a57e-4f2d-8df0-0b33709c3b31`

> Never target `(default)` Firestore database. All clients must explicitly bind `ai-studio-android-personal-85f6b1cb-a57e-4f2d-8df0-0b33709c3b31`.

---

## 2. Canonical Firestore Collections under `/users/{userId}`

| Collection | Purpose | Owner & Writers |
|---|---|---|
| `/users/{userId}` | Profile, targets, language, mode, XP, preferences | Android, NOVA Desk |
| `/users/{userId}/subjects/{subjectId}` | Weekly subjects & planned days | Android, NOVA Desk |
| `/users/{userId}/topics/{topicId}` | Chapters, topics, completion state | Android, NOVA Desk |
| `/users/{userId}/studyLogs/{logId}` | Focus Timer (`FOCUS_TIMER`) & Manual (`MANUAL`) study logs | Android, NOVA Desk |
| `/users/{userId}/companionMessages/{messageId}` | NOVA conversation history | Android, NOVA Desk |
| `/users/{userId}/memories/{memoryId}` | User-confirmed Know Me memories | Android, NOVA Desk |
| `/users/{userId}/academicRecords/{recordId}` | Exam scores & grades | Android, NOVA Desk |
| `/users/{userId}/pseudoRivals/{rivalId}` | Private simulated AI competitors | Android, NOVA Desk |
| `/users/{userId}/wakeAlarms/{alarmId}` | Morning wake alarm config (primary Android device owns scheduling) | Android (R/W), NOVA Desk (read-only view) |
| `/users/{userId}/devices/{deviceId}` | Registered devices (`ANDROID`, `WEB_DESK`, `BROWSER`, `WINDOWS`) | Each active client for its `deviceId`; user can rename/revoke any |
| `/users/{userId}/focusLeases/active` | **Single active authoritative focus session lease** | Active focus client via Firestore transaction |
| `/users/{userId}/activeSessions/{sessionId}` | Session mirror/history record (backward compatible) | Active focus client |
| `/users/{userId}/activityEvents/{eventId}` | Aggregated foreground app/domain duration summaries | Android Usage, Chrome Extension, Chrome Relay (Windows events) |
| `/users/{userId}/appRules/{ruleId}` | App & domain classification / Focus Shield block rules | Android, NOVA Desk, Chrome Extension |
| `/users/{userId}/dailySummaries/{dateKey}` | Daily totals keeping verified Focus Timer, Manual, and Observed separate | Android, NOVA Desk |

---

## 3. DeviceRegistration Schema & States

Collection: `/users/{userId}/devices/{deviceId}`

```json
{
  "userId": "<uid>",
  "deviceId": "android_...|desk_...|browser_...|windows_...",
  "platform": "ANDROID | WEB_DESK | BROWSER | WINDOWS",
  "deviceName": "Pixel Tablet",
  "monitoringEnabled": true,
  "shieldEnabled": false,
  "monitoringPaused": false,
  "permissionStatus": "GRANTED | UNAVAILABLE | DENIED",
  "appVersion": "1.0.0",
  "deviceSchemaVersion": 2,
  "lastSeenAt": 1764900000000,
  "revokedAt": 0,
  "lastSyncAt": "<Firestore Timestamp>",
  "createdAt": "<Firestore Timestamp>",
  "updatedAt": "<Firestore Timestamp>"
}
```

### Device Status Resolution & Enforcement
- **Active Registered Device Required**: `activityEvents`, `activeSessions`, and `focusLeases` require an active registered device document in `/users/{userId}/devices/{deviceId}` with matching `userId`, valid `platform`, and `revokedAt == 0`. Unregistered device IDs are denied by Firestore rules.
- **Revoked**: `revokedAt > 0` -> blocked in Firestore rules from uploading `activityEvents`, `activeSessions`, claiming `focusLeases`, un-revoking itself, or being deleted cleanly while revoked.
- **Monitoring Paused**: `monitoringPaused == true`
- **Permission Unavailable**: `permissionStatus in ["DENIED", "UNAVAILABLE"]`
- **Connected**: recent `lastSeenAt` (within 5 minutes) and active sync
- **Offline / Sync Pending**: older `lastSeenAt` or queued local events awaiting flush

---

## 4. Authoritative Cross-Device Focus Session Lease

Collection: `/users/{userId}/focusLeases/active`

```json
{
  "userId": "<uid>",
  "sessionId": "focus_<uuid>",
  "subjectId": "<subjectId>",
  "subjectName": "Physics",
  "topicTitle": "Vector Dynamics",
  "targetMinutes": 25,
  "status": "ACTIVE | PAUSED | COMPLETED | INTERRUPTED | CANCELLED",
  "source": "FOCUS_TIMER",
  "accumulatedSeconds": 0,
  "distractionMinutes": 0,
  "startedEpochMs": 1764900000000,
  "ownerDeviceId": "android_abc123",
  "ownerPlatform": "ANDROID | WEB_DESK",
  "ownerDeviceName": "Pixel Tablet",
  "lastHeartbeatAt": 1764900030000,
  "leaseExpiresAt": 1764900120000,
  "transferVersion": 1,
  "createdAt": "<Firestore Timestamp>",
  "updatedAt": "<Firestore Timestamp>"
}
```

### Lease Rules
1. **Heartbeat & Expiry**: Active lease holder refreshes `lastHeartbeatAt` & sets `leaseExpiresAt = now + 90_000` (90 seconds) every 25–30s (and immediately on pause/resume/start).
2. **Acquisition Transaction**:
   - If no active lease exists, OR `status` is terminal (`COMPLETED`/`INTERRUPTED`/`CANCELLED`), OR `leaseExpiresAt <= now`, OR (`ownerDeviceId == thisDeviceId` AND `sessionId == incomingSessionId`): acquire/resume lease atomically (`transferVersion + 1`).
   - If an un-expired `ACTIVE`/`PAUSED` lease has a different `ownerDeviceId` OR a different `sessionId` (e.g., another browser tab on the same device): **return conflict** with current owner metadata instead of silently overwriting, offering explicit **Transfer Session to This Device**.
3. **Explicit Transfer**: User taps **Transfer Session to This Device**, which runs a Firestore transaction verifying current `sessionId`/`transferVersion`, preserves elapsed `accumulatedSeconds` (plus running delta if `ACTIVE`), updates `ownerDeviceId`, `ownerPlatform`, `ownerDeviceName`, increments `transferVersion`, and resets `leaseExpiresAt`. Previous device observes ownership change and steps down cleanly without double-logging `StudyLog`.
4. **Offline Fallback (Honest)**:
   - If the client is offline when starting a focus session, it NEVER fabricates a cloud lease.
   - It records the local timer session marked `offlinePendingSync = true`.
   - Upon reconnect, before creating a `StudyLog`, it checks `studyLogs` and `focusLeases/active` for overlapping intervals with another device; if an overlap exists, the user is prompted to resolve (Keep Local Log, Discard Duplicate, or Merge Non-Overlapping).
5. **Completion Idempotency**: Saving the completed `StudyLog` uses deterministic doc ID `sessionId` and releases `focusLeases/active` transactionally so transferred sessions only ever create **one** `StudyLog` and **one** XP award.

---

## 5. Double-Counting Prevention & Activity Aggregation Policy

1. **Strict Separation of Truth Tiers**:
   - **Verified Focus Timer (`FOCUS_TIMER` in `studyLogs`)**: Authoritative source for study streaks, XP rewards, and leaderboard standing.
   - **Manual Study Entry (`MANUAL` in `studyLogs`)**: Tracked as self-logged minutes, visibly separated from verified timer minutes.
   - **Observed Activity (`ANDROID_USAGE`, `BROWSER_EXTENSION`, `WINDOWS_AGENT` in `activityEvents`)**: Diagnostic telemetry only—**never** grants XP, streak credit, or leaderboard standing, and **never** counts as proof of learning on its own.
2. **Browser Executable vs. Extension Domain Interval Subtraction**:
   - Known browser executables (`chrome.exe`, `msedge.exe`, `brave.exe`, `firefox.exe`, `opera.exe`, `vivaldi.exe`, `arc.exe`, `chromium.exe`) detected by the Windows Companion are flagged as browser host processes.
   - When computing Windows/Desktop study & distraction totals, merged `[startedAt, endedAt]` intervals from `BROWSER_EXTENSION` (`BROWSER` platform) on the matching `dateKey` are **subtracted** from Windows browser `.exe` intervals so overlapping Chrome Extension time is never double-counted while non-overlapping browser time (e.g., `msedge.exe` or hours when Chrome extension was paused) is preserved accurately!
   - Non-browser desktop apps (`obsidian.exe`, `anki.exe`, `code.exe`, `steam.exe`, etc.) continue to aggregate normally under Windows.
3. **Interval Overlap Union / Monotonic Bucket Deduplication**:
   - Within the same `deviceId + dateKey + applicationIdentifier + domain`, deterministic doc ID `${deviceId}_${dateKey}_${safeIdentifier}` prevents duplicate inserts across retries or offline backlog replays.
   - Across overlapping timestamps (`[startedAt, endedAt]`) from the same source, overlapping intervals are merged/capped by wall-clock span (`endedAt - startedAt`) before dashboard reporting.

---

## 6. Wake-Up Alarm Device Isolation Policy

- Wake-up alarms + 10-minute ambient light confirmation (`wakeAlarms/primary`) belong exclusively to the designated Android `primaryDeviceId`.
- `NOVA Desk`, `Chrome Extension`, and `Windows Companion` **never** schedule or fire wake-up alarms. `NOVA Desk` displays the configured wake-up schedule as **read-only status** indicating it runs on the paired Android device.

---

## 7. Native Messaging Protocol (`com.nova.local_bridge`)

Chrome Native Messaging uses 4-byte little-endian unsigned integer length prefix + UTF-8 JSON payload over `stdin`/`stdout`.

### Request / Response Schema
- `{ "type": "PING", "requestId": "..." }` -> `{ "ok": true, "type": "PONG", "protocolVersion": 1, "deviceId": "...", "agentVersion": "1.0.0", "queueDepth": 3, "monitoringPaused": false, "shieldActive": false }`
- `{ "type": "FETCH_PENDING", "requestId": "...", "limit": 50 }` -> `{ "ok": true, "type": "PENDING_BATCH", "device": { ... }, "events": [ { "eventId": "...", "deviceId": "...", "platform": "WINDOWS", "applicationIdentifier": "obsidian.exe", "domain": "", "activityCategory": "STUDY", "dateKey": "2026-12-05", "startedAt": 1764900000000, "endedAt": 1764900120000, "durationSeconds": 120, "eventSource": "WINDOWS_AGENT", "sessionId": "" } ] }`
- `{ "type": "ACK_EVENTS", "requestId": "...", "eventIds": ["..."] }` -> `{ "ok": true, "type": "ACK_CONFIRMED", "ackedCount": 1, "remainingQueueDepth": 2 }` *(Chrome extension sends `ACK_EVENTS` ONLY after Firestore returns HTTP 2xx commit confirmation)*
- `{ "type": "PUSH_POLICY", "requestId": "...", "focusShieldActive": true, "sessionId": "...", "monitoringPaused": false, "rules": { "steam.exe": "BLOCKED" } }` -> `{ "ok": true, "type": "POLICY_APPLIED" }`
- Invalid JSON, unknown `type`, missing `requestId`, or out-of-range fields are rejected with `{ "ok": false, "error": "..." }` and logged safely without stack traces or shell execution.

---

## 8. Privacy Guarantees Across All 4 Clients

- **Android**: Package names & duration summaries (`canRetrieveWindowContent="false"`, zero keystrokes/screenshots).
- **NOVA Desk**: Firestore data + explicit opt-in offline caching (`Trust this device`), cleared on sign-out.
- **Chrome Extension**: Active focused window hostname (`new URL(tab.url).hostname`) + duration only; zero content scripts, zero page DOM/text capture, zero `<all_urls>` script injection, `declarativeNetRequest` main-frame rules only, YouTube NOT blocked by default, zero manual tokens.
- **Windows Companion**: Foreground `.exe` process name only (`GetForegroundWindow` + `GetWindowThreadProcessId`), idle & lock-screen aware; zero window titles, keystrokes, clipboard, passwords, or screenshots; zero Firebase tokens in `config.json`; reversible soft-block overlay only (no process termination).
