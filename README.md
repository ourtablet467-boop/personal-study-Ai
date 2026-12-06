# NOVA — Personal AI Study Companion

NOVA is a private, two-device academic accountability ecosystem built around a shared Firebase backend (`gen-lang-client-0652941312` / named Firestore database `ai-studio-android-personal-85f6b1cb-a57e-4f2d-8df0-0b33709c3b31`). Some internal Kotlin symbol aliases retain `Sprout*` names strictly for backward compatibility.

> **Product Principle:** NOVA is strictly a personal academic accountability companion—never an exam, quiz, or SaaS multi-tenant platform.

## Ecosystem Clients & Release Candidate Status (Part 4.3)

1. **NOVA Android (`app/`) — Walpad 8G (Android 11 Primary Device)**
   - **Identity:** `applicationId = "com.aistudio.sproutstudy.qvmkrt"`, `namespace = "com.example"`, `minSdk = 24`, `targetSdk = 36`, `versionCode = 43`, `versionName = "4.3.0"`.
   - **Capabilities:**
     - Multi-alarm DataStore + cloud backup (`users/{uid}/wakeAlarms/{alarmId}`), default `maxSnoozes = 0` (`0..5` configurable), non-colliding simultaneous alarm queue (`WakeOccurrenceQueueStore`), `START_STICKY` persisted `alarmId` recovery, FGS error/queue diagnostics, zero-permission SAF audio pickers with fallback, and 25-minute ambient-light confirmation with pause-and-preserve darkness recovery & deliberate Emergency Override.
     - Cross-device Focus Session Leases (`focusLeases/active`) + offline queue, Focus Shield (`AccessibilityService`, `canRetrieveWindowContent="false"`), exact interval-deduplicated analytics (`ProgressAnalyticsEngine`), Weekly Planner (manual + bulk parser), Battle Arena / Pseudo-Rivals full 100%-field CRUD, and **Live Gemini AI** accountability via Firebase AI Logic + App Check.
   - **Status:** `61/61` unit/Robolectric tests passed; Debug APK (`31 MB`) built and SHA-256 verified. Signed release APK requires owner keystore env vars (`keystore.properties.example`).

2. **NOVA Desk (`integrations/nova-desk/`) — HP EliteBook G6 Web PWA**
   - **Stack:** React, TypeScript, Vite PWA, Firebase Web SDK (Google Sign-In only).
   - **Capabilities:** Shared Focus Timer + multi-tab lock + UID-scoped offline queue, Weekly Planner (`<= 300`/`500` char caps), Battle / Reading Room full CRUD + archived drawer + Geometric Rival badges + Celestial Cyber-Owl Scholar `NovaMascot` (all 14 moods), interval-deduplicated analytics matching Android, and Read-Only Multi-Alarm Mirror on Devices page.
   - **Status:** `12/12` Vitest tests passed + `tsc -b && vite build` clean.

3. **NOVA Chrome Extension (`integrations/chrome-extension/`) — HP EliteBook G6 Browser**
   - **Capabilities:** Privacy-first hostname telemetry (YouTube neutral by default), DNR Focus Shield + 2-min bypass, multi-account bucket isolation, Firebase Google OAuth session management, and Chrome Native Messaging bridge (`com.nova.local_bridge`).
   - **Status:** `7/7` tests passed + JS syntax & JSON manifest validation clean.

4. **NOVA Windows Companion (`integrations/windows-agent/`) — HP EliteBook G6 Desktop**
   - **Capabilities:** Privacy-first foreground `.exe` sampling (zero window titles, keystrokes, or URLs), WAL SQLite offline queue (`QueueStore`) with strict UID isolation & corruption recovery, standalone Chrome Native Messaging host (`native_host_main.py` / `nova_native_host.spec`, binary framing on stdout, zero `.cmd` wrappers), tray controls (Pause/Resume, Arm/Disarm Focus Shield, Diagnostics report, account & last-sync readout), reversible Focus Shield overlay, and Chrome+Edge HKCU installer/uninstaller (`install_nova_companion.ps1`, `uninstall_nova_companion.ps1 -PurgeData`).
   - **Status:** `8/8` Python tests + `py_compile` clean; `.exe` PyInstaller compilation (`build_windows_release.ps1`) requires Windows host / CI `windows-latest`.

## Key Documentation (Bengali & Architecture)
- Requirements Traceability Matrix (BN): `docs/NOVA_REQUIREMENTS_TRACEABILITY_MATRIX_BN.md`
- Final Release Report (BN): `docs/NOVA_FINAL_RELEASE_REPORT_BN.md`
- Owner Operating Manual (BN): `docs/NOVA_OWNER_OPERATING_MANUAL_BN.md`
- Final Installation, Build, Rules Deployment & Recovery Guide (BN): `docs/NOVA_FINAL_INSTALLATION_AND_RECOVERY_GUIDE_BN.md`
- Multi-Alarm & 25-Min Wake Protocol Guide (BN): `docs/NOVA_ALARM_AND_WAKE_PROTOCOL_GUIDE_BN.md`
- Shared Wire Contracts: `integrations/SHARED_ECOSYSTEM_CONTRACTS.md`

## Automated Verification Commands
- **Android Tests & Debug APK:** `gradle :app:testDebugUnitTest :app:assembleDebug`
- **NOVA Desk Test & Build:** `npm --prefix integrations/nova-desk test && npm --prefix integrations/nova-desk run build`
- **Chrome Extension Tests & Checks:** `node --test integrations/chrome-extension/tests/extension.test.mjs && node --check integrations/chrome-extension/core_logic.js && node --check integrations/chrome-extension/background.js && node --check integrations/chrome-extension/popup.js && node --check integrations/chrome-extension/options.js`
- **Firestore Security Rules (Emulator):** `firebase emulators:exec --only firestore --project demo-no-project "node --test firestore.test.js"`
- **Windows Companion Python Suite:** `python3 -m py_compile integrations/windows-agent/*.py && python3 -m unittest discover -s integrations/windows-agent/tests -p "test_*.py" -v`
