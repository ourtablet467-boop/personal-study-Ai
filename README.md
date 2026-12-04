# Sprout — Personal AI Study Companion (NOVA)

Sprout is an Android tablet personal academic accountability companion built with **Kotlin**, **Jetpack Compose**, **Material 3**, **Firebase Auth & Cloud Firestore**, and **Gemini via Firebase AI Logic** (`gemini-4-hydrogen` + `gemini-3.5-flash-lite`), featuring **NOVA** as its original animated mascot.

> **Product Principle:** Sprout is strictly an academic accountability companion—never an examination or quiz generator.

## Architecture & Modules
- **Android App (`/app/src/main/java/com/example/`)**
  - `model/StudyModels.kt`: Backward-compatible Firestore data models (`UserProfile`, `StudySubject`, `StudyTopic`, `StudyLog`, `CompanionMessage`, `DeviceRegistration`, `ActivityEvent`, `AppClassificationRule`, `ActiveFocusSessionRecord`, `DailySummaryRecord`).
  - `core/FocusTimerPersistence.kt`: Monotonic `SystemClock.elapsedRealtime()` + DataStore persistent focus timer (`ACTIVE`, `PAUSED`, `COMPLETED`, `INTERRUPTED`, `CANCELLED`, sub-minute accuracy, wall-clock reboot fallback).
  - `core/ProgressAnalyticsEngine.kt`: 7-day and 30-day metrics, discipline trajectory (`Improving` / `Steady` / `Needs Attention`), setback recovery detection, lagging subject alerts, and verified-vs-manual activity timeline.
  - `ai/SproutAiService.kt` & `ai/AiUsageGuard.kt`: Firebase AI Logic (`Firebase.ai.generativeModel()` with App Check), `GENTLE`/`PLAYFUL`/`STRICT` personality tones, morning/intervention/check-in/motivation/weekly analysis prompts, exponential backoff, daily limits, caching, and deduplication.
  - `ui/components/MascotCharacter.kt`: Original Canvas **NOVA** character with 9 animated expressions (`IDLE`, `HAPPY`, `THINKING`, `FOCUSED`, `DISAPPOINTED`, `SLEEPING`, `CELEBRATING`, `WORRIED`, `MOTIVATING`), natural blinking loop, and reduced-motion accessibility support.
  - `notifications/`: Real `WorkManager` + `NotificationManager` accountability alerts (6 channels/types, quiet hours, cooldowns, `BootReceiver`, Android 13+ runtime permission).
  - `monitoring/`: Privacy-first `UsageStatsManager` foreground duration summaries + custom rules + Firestore sync (`ActivityMonitorWorker`).
  - `shield/`: Session-scoped `FocusShieldAccessibilityService` (`canRetrieveWindowContent="false"`) + `FocusShieldActivity` overlay with essential app safelists, 2-minute emergency bypass, and honest Soft Block fallback when Accessibility permission is off.
- **Chrome Extension (`/integrations/chrome-extension/`)**: Manifest V3 companion tracking domain-level study/distraction duration and Focus Shield redirects without page scraping or embedded AI keys.
- **Windows Agent (`/integrations/windows-agent/`)**: Python Win32 foreground process duration tracker syncing `ActivityEvent` summaries to the shared Firestore schema.

## Verification
- Firestore Security Rules tests: `FIRESTORE_EMULATOR_HOST="127.0.0.1:8085" node --test firestore.test.js`
- Android Unit & Robolectric tests: `gradle :app:testDebugUnitTest`
- Android Build: `compile_applet` / `gradle :app:compileDebugKotlin`
