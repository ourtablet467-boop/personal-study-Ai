# NOVA Part 4.2 — Baseline Verification & Architecture Gap Report

**Date:** 2026-12-06  
**Target Ecosystem:** Private Two-Device Productivity System  
- **Primary Device:** Walpad 8G Tablet (Android 11) — Native NOVA Android App (`com.aistudio.sproutstudy.qvmkrt`, `namespace = "com.example"`)  
- **Secondary Device:** HP EliteBook G6 (Windows) — NOVA Desk PWA + Chrome Extension MV3 + NOVA Windows Companion (`com.nova.local_bridge`)  
- **Canonical Backend:** Firebase Project `gen-lang-client-0652941312` / Firestore Named DB `ai-studio-android-personal-85f6b1cb-a57e-4f2d-8df0-0b33709c3b31`

---

## 1. Repository & Workspace State Check

- **Git Metadata Check:** `/app/applet` contains **no `.git` directory**. Baseline commit `6907849b3673ef23f28db2bc737b96d26e` cannot be checked via `git log` or `git diff` locally. All verification claims strictly reflect the files present in the workspace.
- **Part 4.1 Baseline Verification Results (Pre-Edit Run):**
  - Chrome Extension tests (`node --test integrations/chrome-extension/tests/extension.test.mjs`): **7/7 PASSED**
  - NOVA Desk unit tests & build (`npm --prefix integrations/nova-desk test && npm --prefix integrations/nova-desk run build`): **10/10 PASSED**, Vite bundle OK
  - Firestore Security Rules emulator suite (`firebase emulators:exec --only firestore --project demo-no-project "node --test firestore.test.js"`): **11/11 PASSED**
  - Android Unit & Robolectric suite (`gradle :app:testDebugUnitTest`): **BUILD SUCCESSFUL**
  - Windows agent syntax check (`python3 -m py_compile integrations/windows-agent/nova_windows_agent.py`): **Exit 0**

---

## 2. Architecture Audit & Part 4.2 Gap Matrix

| Domain | Part 4.1 Baseline State | Part 4.2 Required Behavior | Gap Classification |
| :--- | :--- | :--- | :--- |
| **Android Multi-Alarm Storage** | `WakeAlarmConfigStore` uses `SharedPreferences("nova_wake_alarm_prefs")` storing a single `KEY_CONFIG_JSON` object (`alarmId = "primary"`). | Unlimited multi-alarm CRUD persisted in Jetpack `DataStore` Preferences (`nova_wake_alarms_ds`), lossless one-time migration from legacy SharedPreferences, per-alarm enable/disable/edit/delete, next-alarm banner. | `PARTIALLY IMPLEMENTED` |
| **Android Alarm Scheduling** | `WakeAlarmScheduler` hardcodes `REQ_PRIMARY_ALARM = 7401` and `REQ_SNOOZE_ALARM = 7402` with identical intent data, so multiple alarms would overwrite one another. | Deterministic per-`alarmId` `PendingIntent` request codes + unique `Intent.data` URIs (`nova://alarm/<id>`, `nova://snooze/<id>`), independent alarm & snooze cancellation, Boot/Timezone/TimeChanged re-arming across all enabled alarms. | `PARTIALLY IMPLEMENTED` |
| **Device Audio & SAF Pickers** | `WakeAlarmModels` / `WakeMusicSynthesizer` only support 4 fixed synthesized presets (`SOFT_PIANO`, `WARM_PAD`, `DAWN_CHIMES`, `SILENT`) on a shared `musicVolumePercent`. | Zero-permission SAF `ActivityResultContracts.OpenDocument` (`arrayOf("audio/*")`) + `takePersistableUriPermission` + display name resolution for **separate Alarm Sound and Study Music**, `MediaPlayer` playback with automatic synthesized fallback if URI is revoked/unreadable, independent preview & stop, audio focus & noisy-receiver cleanup. | `NOT IMPLEMENTED` |
| **Foreground Wake Service & Manifest** | `WakeAlarmPlaybackController` holds an in-memory object without a foreground service; `AndroidManifest.xml` lacks `FOREGROUND_SERVICE` / `FOREGROUND_SERVICE_MEDIA_PLAYBACK`. | Dedicated `WakeRoutineForegroundService` (`foregroundServiceType="mediaPlayback"`) managing continuous 25-minute countdown, sensor monitoring, and audio/vibration reliably while backgrounded or screen-locked. | `NOT IMPLEMENTED` |
| **25-Min Wake Protocol & Emergency Override** | `LightConfirmationTracker` defaults to 10 min and **resets `confirmedElapsedMs = 0L`** after 8s darkness; `WakeAlarmActivity` and notification allow 1-tap `Dismiss`. | Default 25-min routine; darkness past grace **pauses** study music, stops progress accumulation, enters `DARKNESS_REMINDER`, re-triggers alarm chime/vibration with `"Room light is too low"`, and **preserves `confirmedElapsedMs`** so light recovery resumes remaining time. Replace 1-tap Dismiss with `"Emergency Override"` + explicit confirmation dialog. | `PARTIALLY IMPLEMENTED` |
| **Hardware & Permission Diagnostics** | `WakeAlarmSettingsCard` only surfaces Exact Alarm + Full-Screen intents inline when failing. | Full Clock-style Multi-Alarm list + Diagnostic panel showing live `Sensor.TYPE_LIGHT` lux reading, availability note, `POST_NOTIFICATIONS`, `SCHEDULE_EXACT_ALARM`, `USE_FULL_SCREEN_INTENT`, and `PowerManager.isIgnoringBatteryOptimizations` with direct settings shortcuts. | `PARTIALLY IMPLEMENTED` |
| **Windows Companion (`integrations/windows-agent/`)** | Single 206-line `nova_windows_agent.py` script with in-memory buckets, raw JSON token config, no SQLite, no Native Messaging host, no Tray, no Shield overlay, no installers, no tests. | Modular privacy-first Windows agent: `config_schema.py`, WAL SQLite `queue_store.py` (`user_id`-isolated, ACK-only delete, backup/recovery), Win32 `win32_monitor.py` (`.exe` + idle/lock only), `native_host.py` (length-prefixed Chrome bridge), `tray_ui.py`, `shield_overlay.py` (reversible warning + 2-min bypass, never kills processes), PowerShell installers, PyInstaller spec, and unit tests. | `PARTIALLY IMPLEMENTED` |
| **Chrome Extension Native Bridge** | `core_logic.js` `syncWindowsNativeBridge` lacks explicit `currentUserId` / per-event UID filtering and `options.html` still labels Windows bridge as "reserved for Part 4.2". | Strict UID scoping (`SET_ACTIVE_USER`, reject/skip mismatched `ev.userId`), ACK only verified uploaded events, remove placeholder copy, display live Windows bridge diagnostics + setup instructions, add bridge unit tests. | `PARTIALLY IMPLEMENTED` |
| **Firestore Rules & NOVA Desk Multi-Alarm Sync** | `firestore.rules` `wakeAlarms` allowlist omits audio URI/name/volume fields; NOVA Desk `repository.ts` only subscribes to `wakeAlarms/primary`. | Extend `wakeAlarms` schema cleanly with optional audio metadata (`alarmSoundUri`, `alarmSoundName`, `alarmVolumePercent`, `studyMusicUri`, `studyMusicName`); update NOVA Desk to subscribe to full `users/{uid}/wakeAlarms` collection read-only on `DevicesPage.tsx`. Keep production rules untouched locally (`deploy_firebase` NOT run). | `PARTIALLY IMPLEMENTED` |

---

## 3. Verification Boundaries Declared Upfront

- **Hardware-Dependent Items:** Actual overnight Walpad 8G Android 11 Doze alarm triggering, physical `Sensor.TYPE_LIGHT` lux hardware calibration, and HP EliteBook G6 Win32 GUI/tray/Native-Host execution cannot be executed in this Linux cloud container and will be labeled `IMPLEMENTED BUT NOT HARDWARE VERIFIED` with an explicit step-by-step physical verification checklist.
- **Automated Verification Scope:** All logic, Robolectric UI/Alarm/Service flows, DataStore migration, SQLite WAL queue & Native Messaging framing, Chrome Extension bridge logic, NOVA Desk multi-alarm repository/UI build, and Firestore Rules emulator tests will be automated and executed locally.
