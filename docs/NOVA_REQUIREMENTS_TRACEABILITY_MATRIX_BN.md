# NOVA — রিকোয়ারমেন্টস ট্রেসেবিলিটি ম্যাট্রিক্স (বাংলা ও প্রযুক্তিগত তালিকা)

**প্রোডাক্ট:** NOVA — Personal AI Study Companion (Part 4.3 Release Candidate)  
**টার্গেট ডিভাইস:** Walpad 8G (Android 11) + HP EliteBook G6 (Windows + Chrome)  
**ক্যানোনিক্যাল Firebase প্রজেক্ট:** `gen-lang-client-0652941312`  
**ক্যানোনিক্যাল Firestore ডাটাবেস:** `ai-studio-android-personal-85f6b1cb-a57e-4f2d-8df0-0b33709c3b31`  
**Android Application ID:** `com.aistudio.sproutstudy.qvmkrt` (`namespace = "com.example"`)

> **সততা নীতি (Status Classifications):**
> - `COMPLETE — VERIFIED BY AUTOMATED TEST`: কোড সম্পন্ন এবং স্বয়ংক্রিয় টেস্ট/বিল্ডে যাচাইকৃত।
> - `IMPLEMENTED — HARDWARE VERIFICATION REQUIRED`: কোড সম্পন্ন ও ইউনিট/কম্পাইল যাচাইকৃত; তবে বাস্তব ট্যাবলেট/উইন্ডোজ হার্ডওয়্যারে পরীক্ষা বাকি।
> - `PARTIALLY IMPLEMENTED`: আংশিক সম্পন্ন।
> - `NOT IMPLEMENTED`: ইচ্ছাকৃতভাবে বা পরিবেশগত সীমায় অসম্পন্ন রাখা হয়েছে।
> - `BLOCKED BY ENVIRONMENT`: ক্লাউড Linux কন্টেইনারে Windows OS / PyInstaller / ADB / কী-স্টোর অনুপস্থিত থাকায় ব্লকড।
> - `NOT APPLICABLE`: একক-মালিকের প্রাইভেট অ্যাপ হওয়ায় প্রযোজ্য নয়।

---

## ১. কোর অ্যান্ড্রয়েড ও ইকোসিস্টেম ট্রেসেবিলিটি টেবিল

| আইডি | রিকোয়ারমেন্ট ও বিবরণ | মূল ফাইল / প্রমাণ | স্ট্যাটাস |
|---|---|---|---|
| **REQ-01** | **প্রজেক্ট আইডেন্টিটি ও ব্র্যান্ডিং (`NOVA`)** — `applicationId`, ক্যানোনিক্যাল Firebase/Firestore ID সংরক্ষণ, ব্যবহারকারীর UI-তে পুরনো `Sprout` নাম সম্পূর্ণ অপসারণ। | `app/build.gradle.kts`, `strings.xml`, `metadata.json`, `google-services.json`, `firebase.json`, `nova_constants.js`, `firebase.ts` | `COMPLETE — VERIFIED BY AUTOMATED TEST` |
| **REQ-02** | **গুগল সাইন-ইন ও মাল্টি-ইউজার আইসোলেশন** — Credential Manager + Firebase Auth, Firestore `firestore.rules` জিরো-ট্রাস্ট অনুমোদন। | `GoogleAuthHelper.kt`, `firestore.rules`, `firestore.test.js` (`11/11`), `extension.test.mjs`, `test_companion.py` | `COMPLETE — VERIFIED BY AUTOMATED TEST` |
| **REQ-03** | **ক্রস-ডিভাইস ফোকাস সেশন লিজ ও অফলাইন কিউ** — `focusLeases/active` ট্রানজ্যাকশনাল লক, হার্টবিট, ডিভাইস ট্রান্সফার, একই ব্রাউজারে মাল্টি-ট্যাব সংঘর্ষ শনাক্তকরণ। | `StudyRepository.kt`, `repository.ts`, `FocusTimerPersistence.kt`, `EcosystemSyncAndLeaseTest.kt`, `deskStabilization.test.ts` | `COMPLETE — VERIFIED BY AUTOMATED TEST` |
| **REQ-04** | **সপ্তাহের স্টাডি প্ল্যানার ও বাল্ক পেস্ট পার্সার** — ম্যানুয়াল ও বহু-লাইন Write/Paste পার্সার (`chapter <= 300`, `topic <= 500`), রিয়েলটাইম Firestore সিঙ্ক। | `WeeklyPlanScreen.kt`, `WeeklyPlanParser.kt`, `PlannerPage.tsx`, `WeeklyPlanPasteAndParserTest.kt`, `firestore.test.js` | `COMPLETE — VERIFIED BY AUTOMATED TEST` |
| **REQ-05** | **অ্যানালিটিক্স ইন্টারভ্যাল ডিডুপ্লিকেশন প্যারিটি** — Android `ProgressAnalyticsEngine.kt` ও NOVA Desk `analytics.ts`-এর হুবহু অভিন্ন `[startedAt, endedAt]` মার্জ লজিক। | `ProgressAnalyticsEngine.kt`, `analytics.ts`, `ProgressCalculationTest.kt`, `ecosystemParity.test.ts` | `COMPLETE — VERIFIED BY AUTOMATED TEST` |
| **REQ-06** | **মাল্টি-অ্যালার্ম ও ২৪/২৫ মিনিটের ওয়েক-রুটিন** — অসীম অ্যালার্ম CRUD (`DataStore`), রিবুট পুনরুদ্ধার (`BootReceiver`), একই সাথে দুটি অ্যালার্ম বাজলে অডিও ওভাররাইট না করে `WakeOccurrenceQueueStore`-এ কিউ করা, ডিফল্ট স্নুজ বন্ধ (`maxSnoozes = 0`)। | `WakeAlarmModels.kt`, `WakeAlarmConfigStore.kt`, `WakeAlarmScheduler.kt`, `WakeAlarmReceiver.kt`, `WakeLightMonitor.kt`, `WakeAlarmTest.kt` | `COMPLETE — VERIFIED BY AUTOMATED TEST` |
| **REQ-07** | **অ্যান্ড্রয়েড FGS ক্র্যাশ/রিস্টার্ট সুরক্ষা ও ডায়াগনস্টিকস** — OS-এর `START_STICKY` null-intent রিস্টার্টে persisted `alarmId` থেকে পুনরুদ্ধার (`resolveCommandParameters`), FGS এরর ব্যানার ও কিউ তালিকা প্রদর্শন। | `WakeRoutineForegroundService.kt`, `WakeAlarmActivity.kt`, `WakeAlarmSettingsCard.kt`, `WakeAlarmTest.kt` | `COMPLETE — VERIFIED BY AUTOMATED TEST` |
| **REQ-08** | **হোয়াইটলাইট সেন্সর, জিরো-পারমিশন SAF অডিও ও এমার্জেন্সি ওভাররাইড** — ২৫ মিনিট আলো যাচাই, অন্ধকার হলে প্রোগ্রেস সংরক্ষণ করে অ্যালার্ম পুনরায় বাজানো, লাইভ মোডে ক্যাজুয়াল Dismiss না রাখা ও নিশ্চিতকরণ ডায়ালগ। | `WakeLightMonitor.kt`, `WakeMusicSynthesizer.kt`, `WakeAlarmEditorDialog.kt`, `WakeAlarmActivity.kt` | `IMPLEMENTED — HARDWARE VERIFICATION REQUIRED` |
| **REQ-09** | **Battle / Reading Room পূর্ণ CRUD ও ম্যাসকট প্যারিটি** — Android ও NOVA Desk-এ `PseudoRivalProfile`-এর ১০০% ফিল্ড এডিট (`examYear`, কালার সোয়াচ, সেশন/ব্রেক), Pause/Reset/Archive/Delete, এবং Cyber-Owl NOVA ম্যাসকট। | `AddEditRivalDialog.kt`, `MascotCharacter.kt`, `BattlePage.tsx`, `NovaMascot.tsx`, `ecosystemParity.test.ts` | `COMPLETE — VERIFIED BY AUTOMATED TEST` |
| **REQ-10** | **এআই অ্যাক্সাউন্টেবিলিটি সঙ্গী স্বচ্ছতা** — Firebase AI Logic + App Check; কোনো জাল/মক উত্তর নেই, স্পষ্ট `"Live Gemini AI"` নির্দেশক, কোনো Quiz/Exam জেনারেশন নেই। | `SproutAiService.kt`, `AiUsageGuard.kt`, `AiCompanionScreen.kt` | `IMPLEMENTED — HARDWARE VERIFICATION REQUIRED` |
| **REQ-11** | **Chrome Extension MV3 ও Privacy-First ট্র্যাকার** — ডোমেইন-স্তরের ট্র্যাকিং (YouTube শুরুতে NEUTRAL), DNR Focus Shield + ২ মিনিটের বাইপাস, মাল্টি-অ্যাকাউন্ট বাকেট আইসোলেশন। | `manifest.json`, `background.js`, `core_logic.js`, `popup.js`, `options.js`, `extension.test.mjs` (`7/7`) | `COMPLETE — VERIFIED BY AUTOMATED TEST` |
| **REQ-12** | **Windows Companion Python সার্ভিস, SQLite WAL ও ট্রে ডায়াগনস্টিকস** — `.exe` ব্যাকগ্রাউন্ড স্যাম্পলিং, idle/lock/sleep-cap সুরক্ষা, `toggle_focus_shield()`, `get_diagnostics_text()`, ক্র্যাশ-নিরাপদ WAL কিউ। | `queue_store.py`, `win32_monitor.py`, `tray_ui.py`, `shield_overlay.py`, `test_companion.py` (`8/8`) | `COMPLETE — VERIFIED BY AUTOMATED TEST` |
| **REQ-13** | **Chrome Native Messaging স্ট্যান্ডঅ্যালোন `.exe` হোস্ট ও ইনস্টলার** — `native_host_main.py` (`O_BINARY` ও stdout শুধুমাত্র বাইনারি ফ্রেমিং), `nova_native_host.spec` (`console=True`), `install_nova_companion.ps1` (`^[a-p]{32}$` যাচাই, Chrome+Edge HKCU, কোনো `.cmd` র‍্যাপার নেই), `uninstall_nova_companion.ps1` (`-PurgeData`)। | `native_host_main.py`, `nova_native_host.spec`, `com.nova.local_bridge.json`, `install_nova_companion.ps1`, `uninstall_nova_companion.ps1`, `build_windows_release.ps1` | `IMPLEMENTED — HARDWARE VERIFICATION REQUIRED` |
| **REQ-14** | **Windows Standalone `.exe` বাইনারি কম্পাইলেশন** — PyInstaller দিয়ে `nova_windows_agent.exe` ও `nova_native_host.exe` তৈরি ও পরীক্ষা। | `build_windows_release.ps1`, `.github/workflows/nova-verify.yml` | `BLOCKED BY ENVIRONMENT` |
| **REQ-15** | **রিলিজ ইঞ্জিনিয়ারিং, CI, ও চেকসাম স্ক্রিপ্ট** — GitHub Actions CI ওয়ার্কফ্লো, Debug APK বিল্ড ও SHA-256 চেকসাম (`release-checksums/`)। | `.github/workflows/nova-verify.yml`, `scripts/generate_checksums.sh`, `keystore.properties.example`, `app-debug.apk` | `COMPLETE — VERIFIED BY AUTOMATED TEST` |
| **REQ-16** | **Signed Android Release APK (`:app:assembleRelease`)** — ব্যক্তিগত আপলোড কী-স্টোর ছাড়া প্রোডাকশন রিলিজ স্বাক্ষর। | `app/build.gradle.kts`, `keystore.properties.example` | `BLOCKED BY ENVIRONMENT` |
| **REQ-17** | **লাইভ Firebase `firestore.rules` ডিপ্লয়মেন্ট ও দুই-ডিভাইস বাস্তব টেস্ট** — Walpad 8G ও HP EliteBook G6-এ সরাসরি চালানো ও লাইভ Firebase রুলস আপলোড। | `firestore.rules`, `docs/NOVA_FINAL_INSTALLATION_AND_RECOVERY_GUIDE_BN.md` | `NOT IMPLEMENTED` (মালিকের ম্যানুয়াল অনুমোদন ও হার্ডওয়্যার প্রয়োজন) |
| **REQ-18** | **SaaS বিলিং, পাবলিক সাইনআপ, অ্যাড বা থার্ড-পার্টি মাল্টি-টেন্যান্ট ফিচার** — ব্যক্তিগত প্রোডাক্টিভিটি অ্যাপের বাইরে অপ্রয়োজনীয় SaaS ফিচার বাদ রাখা। | N/A | `NOT APPLICABLE` |
