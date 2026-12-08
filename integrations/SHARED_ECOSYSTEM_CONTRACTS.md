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
| `/users/{userId}/todos/{todoId}` | Study tasks, due dates, priority, and completion status | Android, NOVA Desk |
| `/users/{userId}/calendarEvents/{eventId}` | Timed schedule blocks and exam events | Android, NOVA Desk |
| `/users/{userId}/ddays/{ddayId}` | Countdown targets (e.g. HSC 2027, BUET Admission) | Android, NOVA Desk |
| `/users/{userId}/books/{bookId}` | Subject textbooks, total pages, and progress page count | Android, NOVA Desk |
| `/users/{userId}/challenges/{challengeId}` | Joined & custom study challenges synchronized across clients | Android, NOVA Desk |
| `/ownerVaults/{vaultId}` | Owner Vault root linking trusted devices under one owner (`vault_<uid>`) | Authenticated owner & paired member devices |
| `/ownerVaults/{vaultId}/trustedDevices/{deviceId}` | Cryptographically verified devices (`publicKeyBase64`, `fingerprint`, `revokedAt`) | Paired owner / trusted devices |
| `/ownerVaults/{vaultId}/pairingInvites/{inviteCode}` | Short-lived 8-char & QR challenge invites (`PENDING` -> `CLAIMED` -> `APPROVED`) | Owner creates/approves; joining device claims |
| `/ownerVaults/{vaultId}/auditLogs/{logId}` | Append-only security & device lifecycle audit trail (`allow update, delete: if false`) | Owner / active paired devices (create-only) |
| `/pairingLookup/{inviteCode}` | Exact-get non-listable lookup pointer (`allow list: if false`) | Owner writes/deletes; signed-in claimant gets exact code |

---

## 3. DeviceRegistration Schema & States

Collection: `/users/{userId}/devices/{deviceId}`

```json
{
  "userId": "<uid>",
  "deviceId": "nova_and_...|nova_win_...|desk_...|browser_...",
  "platform": "ANDROID | WEB_DESK | BROWSER | WINDOWS",
  "deviceName": "Walpad 8G | HP EliteBook G6",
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

### Unified Physical Windows Identity (HP EliteBook G6)
- Windows Companion generates **one** immutable `physicalDeviceKey` (`nova_win_<hex>`) and P-256 EC keypair protected by **Win32 DPAPI** (`CryptProtectData`).
- Both **Chrome Extension** (`com.nova.local_bridge`) and **NOVA Desk** (`http://127.0.0.1:47831/v1/identity`) adopt that single `deviceId` when the Companion is running on the laptop so all Windows activity, AI routing, and LAN pairing resolve cleanly under one physical laptop identity.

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
  "ownerDeviceId": "nova_and_abc123",
  "ownerPlatform": "ANDROID | WEB_DESK",
  "ownerDeviceName": "Walpad 8G",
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
4. **Offline Fallback & Durable WAL Outbox**:
   - If the client is offline when starting a focus session, it NEVER fabricates a cloud lease.
   - All offline mutations are appended to `SyncOutboxStore` (Android DataStore WAL) or `QueueStore` (Windows SQLite WAL) with **ACK-before-delete** semantics.
   - Upon reconnect, before creating a `StudyLog`, it checks `studyLogs` and `focusLeases/active` for overlapping intervals with another device; if an overlap exists, the user is prompted to resolve (Keep Local Log, Discard Duplicate, or Merge Non-Overlapping).
5. **Completion Idempotency**: Saving the completed `StudyLog` uses deterministic doc ID `sessionId` and releases `focusLeases/active` transactionally so transferred sessions only ever create **one** `StudyLog` and **one** XP award.

---

## 5. Hybrid Direct-to-Device LAN Sync & Cloud Relay Protocol

1. **Transport Modes (Always Reported Honestly)**:
   - `DIRECT_LAN`: Peer-to-peer authenticated WebSocket (`/ws` on port `47832`, discovered via mDNS `_nova-sync._tcp` or QR LAN hint `host:port`) directly between **Walpad 8G** and **HP EliteBook G6**.
   - `CLOUD_RELAY`: Encrypted Cloud Firestore snapshot listener fallback when devices are on separate networks.
   - `OFFLINE_QUEUE`: Durable local WAL buffering pending ACK.
2. **Cryptographic Mutual Handshake (`/ws`)**:
   - Client sends `HELLO`: `{ type: "HELLO", deviceId, identityPub (X.509 SPKI B64), ephPub (P-256 SPKI B64), nonce, sig (ECDSA-SHA256 over "deviceId|nonce|ephPub") }`.
   - Server verifies client ECDSA signature, generates ephemeral P-256 keypair, responds `HELLO_ACK` signed with server private key, and both sides derive a 32-byte session HMAC key via **ECDH + HKDF-SHA256** (`salt = clientNonce|serverNonce`, `info = "nova-lan-session-v1"`).
3. **Authenticated Frames & Anti-Replay**:
   - Every data/heartbeat frame (`{ type, seq, nonce, payloadJson, hmac }`) carries a strictly increasing `seq` and unique `nonce` authenticated via `HMAC-SHA256(sessionKey, "seq|nonce|payloadJson")`. Replayed `seq <= lastInSeq` or duplicate `nonce` frames are dropped.

---

## 6. Windows Companion Localhost Bridge (`127.0.0.1:47831`) & 10-Slot AI Vault

- **Localhost Origin & Bearer Auth**: `LocalBridgeServer` binds strictly to `127.0.0.1:47831` and allows only `localhost`, `127.0.0.1`, `chrome-extension://`, and hosted HTTPS NOVA Desk origins.
- `GET /v1/health`: Unauthenticated reachability probe returning `{ ok, agentVersion, deviceId, deviceName, lanHost, lanPort }`.
- Protected endpoints (`/v1/identity`, `GET/POST /v1/ai/slots`, `DELETE /v1/ai/slots/{id}`, `POST /v1/ai/route`, `POST /v1/policy`) require `Authorization: Bearer <bridgeToken>` (stored in Windows DPAPI and browser `sessionStorage` only—NEVER `localStorage`).
- **10-Slot Multi-Key AI Provider Vault & Auto-Router**:
  - Up to **10** API slots (`GEMINI`, `OPENAI_COMPATIBLE`, `GROQ_COMPATIBLE`, `OPENROUTER`) encrypted via **Android Keystore AES-256-GCM** (Android) or **Win32 DPAPI** (Windows Companion).
  - Plaintext API keys are NEVER written to Firestore, `localStorage`, `config.json`, or logs.
  - Per-task filtering (`chat`, `nudge`, `weekly_analysis`, `wake_msg`), priority routing, optional manual slot override, and automatic failover with cooldown on HTTP `429` / quota exhaustion or `5xx`.

---

## 7. Owner Vault QR Pairing & Custom-Token Cloud Prerequisite

- **Two pairing modes**:
  - *Same-Account QR / 8-Char Invite*: Authenticated devices join `ownerVaults/vault_<uid>` using challenge-response ECDSA signature verification and exact-code lookup (`pairingLookup/{inviteCode}`).
  - *Accountless QR Auto-Sign-In (Prerequisite)*: True zero-login minting of a Firebase Custom Token for a freshly wiped secondary device requires deploying a server-side Cloud Function (`firebase-admin`) under Firebase **Blaze** plan (`NOT IMPLEMENTED / BLOCKED` without server deployment).

---

## 8. Double-Counting Prevention & Activity Aggregation Policy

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

## 9. Wake-Up Alarm Device Isolation Policy

- Wake-up alarms + 25-minute morning ambient light confirmation (`wakeAlarms/*`) belong exclusively to the designated Android `primaryDeviceId` (**Walpad 8G**).
- `NOVA Desk`, `Chrome Extension`, and `Windows Companion` **never** schedule or fire wake-up alarms. `NOVA Desk` displays the configured wake-up schedule as **read-only status** indicating it runs on the paired Android device.

---

## 10. YPT-Inspired 5-Tab Architecture & Focus Privacy Guarantees

- Both Android and NOVA Desk expose **5 primary destinations**: `Home`, `To-Do`, `Calendar`, `Statistics`, `Battle` (**Statistics** and **Battle** are strictly separate screens).
- **Allowed Apps Whitelist**: Android uses manifest `<queries>` (`CATEGORY_LAUNCHER`, zero `QUERY_ALL_PACKAGES`) so only whitelisted study apps remain accessible during strict Focus Mode.
- **Opt-In Local-Only Focus Camera Preview**: Requests `CAMERA` runtime permission ONLY when explicitly toggled on inside Fullscreen Focus Mode, displays `"CAM ON • Local Preview Only"`, and **never** captures, records, stores, analyzes, or uploads frames.

---

## 11. Native Messaging Protocol (`com.nova.local_bridge`)

Chrome Native Messaging uses 4-byte little-endian unsigned integer length prefix + UTF-8 JSON payload over `stdin`/`stdout`.

### Request / Response Schema
- `{ "type": "PING", "requestId": "..." }` -> `{ "ok": true, "type": "PONG", "protocolVersion": 1, "deviceId": "...", "agentVersion": "1.0.0", "queueDepth": 3, "monitoringPaused": false, "shieldActive": false }`
- `{ "type": "FETCH_PENDING", "requestId": "...", "limit": 50 }` -> `{ "ok": true, "type": "PENDING_BATCH", "device": { ... }, "events": [ { "eventId": "...", "deviceId": "...", "platform": "WINDOWS", "applicationIdentifier": "obsidian.exe", "domain": "", "activityCategory": "STUDY", "dateKey": "2026-12-05", "startedAt": 1764900000000, "endedAt": 1764900120000, "durationSeconds": 120, "eventSource": "WINDOWS_AGENT", "sessionId": "" } ] }`
- `{ "type": "ACK_EVENTS", "requestId": "...", "eventIds": ["..."] }` -> `{ "ok": true, "type": "ACK_CONFIRMED", "ackedCount": 1, "remainingQueueDepth": 2 }` *(Chrome extension sends `ACK_EVENTS` ONLY after Firestore returns HTTP 2xx commit confirmation)*
- `{ "type": "PUSH_POLICY", "requestId": "...", "focusShieldActive": true, "sessionId": "...", "monitoringPaused": false, "rules": { "steam.exe": "BLOCKED" } }` -> `{ "ok": true, "type": "POLICY_APPLIED" }`
- Invalid JSON, unknown `type`, missing `requestId`, or out-of-range fields are rejected with `{ "ok": false, "error": "..." }` and logged safely without stack traces or shell execution.

---

## 12. Privacy Guarantees Across All 4 Clients

- **Android**: Package names & duration summaries (`canRetrieveWindowContent="false"`, zero keystrokes/screenshots), hardware Keystore EC P-256 / AES-256-GCM keys, local-only optional CameraX preview.
- **NOVA Desk**: Firestore data + explicit opt-in offline caching (`Trust this device`), cleared on sign-out, localhost bridge bearer token in `sessionStorage` only (zero API keys in `localStorage`).
- **Chrome Extension**: Active focused window hostname (`new URL(tab.url).hostname`) + duration only; zero content scripts, zero page DOM/text capture, zero `<all_urls>` script injection, `declarativeNetRequest` main-frame rules only, YouTube NOT blocked by default, zero manual tokens.
- **Windows Companion**: Foreground `.exe` process name only (`GetForegroundWindow` + `GetWindowThreadProcessId`), idle & lock-screen aware; zero window titles, keystrokes, clipboard, passwords, or screenshots; zero Firebase tokens or AI keys in `config.json`; Win32 DPAPI encrypted private keys and 10-slot AI API keys; reversible soft-block overlay only (no process termination).

