# NOVA — Personal AI Study Companion

NOVA is a unified, multi-device academic accountability ecosystem built around a shared Firebase backend (`gen-lang-client-0652941312` / named Firestore database `ai-studio-android-personal-85f6b1cb-a57e-4f2d-8df0-0b33709c3b31`). Some legacy Kotlin package/class names preserve `Sprout*` identifiers for backward compatibility.

> **Product Principle:** NOVA is strictly an academic accountability companion—never an examination or quiz generator.

## Ecosystem Clients & Current Status

1. **NOVA Android (`app/`)** — **Implemented & Stabilized (Part 4.1)**
   - **Stack:** Kotlin, Jetpack Compose, Material 3, Firebase Auth (Google Sign-In / Credential Manager), Cloud Firestore, Firebase AI Logic (`Firebase.ai` + App Check), DataStore, WorkManager, `UsageStatsManager`, `AccessibilityService`.
   - **Identity:** `applicationId = "com.aistudio.sproutstudy.qvmkrt"`, `namespace = "com.example"`, `minSdk = 24`, `targetSdk = 36`.
   - **Capabilities:** Cross-device Focus Session Leases (`focusLeases/active`) with offline queue & conflict resolution, Focus Shield (`canRetrieveWindowContent="false"`), interval-deduplicated analytics (`ProgressAnalyticsEngine`), Weekly Planner (manual + multi-line Write/Paste parser, chapter `<= 300`, topic `<= 500`), Pseudo-Rivals arena, Devices & Sync management, and local **Morning Wake-Up & Ambient Light Routine Alarm** (runs strictly on the Android phone/tablet; supports API 34+ Full-Screen Intent status and phase-aware audio controller).

2. **NOVA Desk (`integrations/nova-desk/`)** — **Implemented & Stabilized (Part 4.1)**
   - **Stack:** React, TypeScript, Vite PWA, Firebase Web SDK (Google Sign-In only).
   - **Capabilities:** Shared Focus Session Timer with transactional lease acquire/transfer/heartbeat/release + idempotent `studyLogs/{sessionId}` write, same-device multi-tab conflict detection, UID-bound offline queue with sign-out preservation/discard confirmation, Weekly Planner (`<= 300`/`500` caps), Battle & Analytics (exact `[startedAt, endedAt]` interval deduplication matching Android), and Devices screen.

3. **NOVA Chrome Extension (`integrations/chrome-extension/`)** — **Implemented & Stabilized (Part 4.1)**
   - **Stack:** Manifest V3 (`manifest.json`, `background.js`, `core_logic.js`, `popup.js`, `options.js`, `nova_constants.js`).
   - **Capabilities:** Tracks active non-idle browser domains (YouTube neutral by default), Focus Shield redirect behavior during active focus leases, Google OAuth token/credential storage in `chrome.storage.local` with clean sign-out/disconnect purge, and strict domain-level privacy (no page DOM scraping, no embedded Gemini keys).

4. **NOVA Windows Companion (`integrations/windows-agent/`)** — **Baseline Script Only (Part 4.2 Pending)**
   - **Existing:** `nova_windows_agent.py` (Win32 foreground `.exe` polling baseline), `requirements.txt`, `config.example.json`.
   - **Not Yet Implemented (Requires Part 4.2 on Windows):** Local SQLite offline queue, Chrome Native Messaging bridge (`com.nova.local_bridge`), system tray UI & soft-lock overlay, `install_nova_companion.ps1`, PyInstaller `.spec`/executable packaging, and Windows test suite.

## Documentation
- Shared wire contracts: `integrations/SHARED_ECOSYSTEM_CONTRACTS.md`
- Stabilization technical report: `docs/NOVA_PART_4_1_STABILIZATION_REPORT.md`
- Beginner user & verification manual (Bengali): `docs/NOVA_USER_AND_VERIFICATION_GUIDE_BN.md`

## Verification Commands
- **Chrome Extension tests & syntax:**
  `node --test integrations/chrome-extension/tests/extension.test.mjs && node --check integrations/chrome-extension/core_logic.js && node --check integrations/chrome-extension/background.js && node --check integrations/chrome-extension/popup.js && node --check integrations/chrome-extension/options.js`
- **NOVA Desk tests & production build:**
  `npm --prefix integrations/nova-desk test && npm --prefix integrations/nova-desk run build`
- **Firestore Security Rules tests (local emulator):**
  `firebase emulators:exec --only firestore --project demo-no-project "node --test firestore.test.js"`
- **Android JVM & Robolectric tests:**
  `gradle :app:testDebugUnitTest`
- **Windows Agent Python syntax check:**
  `python3 -m py_compile integrations/windows-agent/nova_windows_agent.py`
