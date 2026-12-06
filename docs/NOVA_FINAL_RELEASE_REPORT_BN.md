# NOVA — ফাইনাল মাস্টার রিলিজ রিপোর্ট (Part 4.3 Release Candidate)

**অ্যাপের নাম:** NOVA — Personal AI Study Companion  
**মালিকের টার্গেট হার্ডওয়্যার:** Walpad 8G ট্যাবলেট (Android 11) + HP EliteBook G6 ল্যাপটপ (Windows + Chrome)  
**ক্যানোনিক্যাল Firebase প্রজেক্ট:** `gen-lang-client-0652941312`  
**ক্যানোনিক্যাল Firestore ডাটাবেস:** `ai-studio-android-personal-85f6b1cb-a57e-4f2d-8df0-0b33709c3b31`  
**Android Application ID:** `com.aistudio.sproutstudy.qvmkrt` (`versionCode = 43`, `versionName = "4.3.0"`)  
**সামগ্রিক অবস্থান:** **RELEASE CANDIDATE READY** (সফটওয়্যার, অটোমেটেড টেস্ট ও ডিবাগ বিল্ড সম্পন্ন; রিলিজ কী-স্টোর সাইনিং, Windows `.exe` কম্পাইল, লাইভ Firebase Rules ডিপ্লয়মেন্ট এবং বাস্তব হার্ডওয়্যার পরীক্ষা এখনো বাকি)

---

## ১. পরিবেশগত সীমাবদ্ধতা ও সততার ঘোষণা (Honest Disclosure)

1. **কোনো `.git` মেটাডাটা নেই:** এই ক্লাউড কন্টেইনারে `.git` ফোল্ডার না থাকায় কোনো স্থানীয় গিট কমিট হ্যাশ বা `git log` বানিয়ে লেখা হয়নি।
2. **লাইভ Firebase পরিবর্তন করা হয়নি:** `deploy_firebase` চালানো হয়নি এবং লাইভ প্রোডাকশন ডাটাবেসে কোনো ডাটা লেখা হয়নি। Firestore রুলস শুধুমাত্র স্থানীয় এমুলেটরে (`demo-no-project`) পরীক্ষা করা হয়েছে।
3. **কোনো বাস্তব Walpad 8G বা HP EliteBook G6 যুক্ত ছিল না:** ক্লাউড Linux পরিবেশে ADB ডিভাইস, বাস্তব লাইট সেন্সর/স্পিকার, Windows Registry, Chrome Native Host রানটাইম বা `pyinstaller` নেই। তাই বাস্তব হার্ডওয়্যার এবং `.exe` তৈরি হওয়া পর্যন্ত সেগুলোকে কখনোই `HARDWARE VERIFIED` বা `PRODUCTION CONFIGURED` দাবি করা হয়নি।
4. **রিলিজ সাইনিং কী-স্টোর অনুপস্থিত:** আপনার ব্যক্তিগত `my-upload-key.jks` এবং পাসওয়ার্ড (`KEYSTORE_PATH`, `STORE_PASSWORD`, `KEY_PASSWORD`) প্রজেক্টের নিরাপত্তার স্বার্থে এখানে সংযুক্ত নেই। `signingConfigs` অপরিবর্তিত রাখা হয়েছে এবং `keystore.properties.example` যুক্ত করা হয়েছে।

---

## ২. Part 4.3-এ সম্পন্ন প্রধান উন্নয়নসমূহ

### ২.১ অ্যান্ড্রয়েড মাল্টি-অ্যালার্ম ও ২৫ মিনিটের ওয়েক-রুটিন শক্তিশালীকরণ
- **ডিফল্ট স্নুজ নিষ্ক্রিয় (`maxSnoozes = 0`):** ভোরের অ্যালার্ম এড়িয়ে ঘুমানো বন্ধ করতে নতুন অ্যালার্মে ডিফল্ট স্নুজ `0` করা হয়েছে (প্রয়োজনে এডিটরে `0..5` সেট করা যাবে)।
- **একই সময়ে দুটি অ্যালার্ম সংঘর্ষ নিরসন (`WakeOccurrenceQueueStore`):** একটি অ্যালার্মের ২৫ মিনিটের রুটিন চালু থাকা অবস্থায় দ্বিতীয় কোনো অ্যালার্ম বাজলে চলমান অডিও ও প্রোগ্রেস নষ্ট না করে সেটিকে কিউ-তে রাখা হয় এবং ভিন্ন নোটিফিকেশন আইডিতে (`notificationIdForAlarm`) জানানো হয়।
- **OS রিস্টার্ট সুরক্ষা (`resolveCommandParameters`):** সিস্টেম মেমোরি বাঁচাতে `WakeRoutineForegroundService` বন্ধ করে পুনরায় `intent == null` দিয়ে চালু করলে আর অজান্তেই ভুল `"primary"` অ্যালার্ম বাজবে না—সংরক্ষিত `alarmId` ও ধাপ দেখে সঠিক রুটিন ফিরিয়ে আনবে অথবা সম্পূর্ণ রুটিন হলে নিরাপদে বন্ধ হবে।
- **FGS ত্রুটি ও কিউ ডায়াগনস্টিকস:** সার্ভিস চালু হতে বাধাপ্রাপ্ত হলে বা কিউ জমা থাকলে `WakeAlarmActivity` ও Settings-এর Diagnostics অংশে তা পরিষ্কার ব্যানারে দেখা যায় এবং ক্লিয়ার করা যায়।

### ২.২ Battle / Reading Room পূর্ণ CRUD ও NOVA Mascot সমতা
- **অ্যান্ড্রয়েড (`AddEditRivalDialog.kt`):** `examYear` (`2025..2035`), `colorThemeIndex` (`0..5` রঙের সোয়াচ), `sessionMin` (`20..90`), ও `breakMin` (`5..20`) কন্ট্রোল যোগ করায় রাইভালের ১০০% ফিল্ড এডিট করা যাচ্ছে।
- **NOVA Desk (`BattlePage.tsx`, `NovaMascot.tsx`):** জ্যামিতিক `RivalAvatarBadge` (৬টি স্টাইল ও রঙ), পড়াশোনারত রাইভালের `"STUDYING"` লাইট ইন্ডিকেটর, সম্পূর্ণ **Create / Edit / Pause / Reset / Archive / Delete** বাটন, ও Android-এর সাথে হুবহু মিল রেখে ১৪টি মুডসমৃদ্ধ **Celestial Cyber-Owl Scholar** ম্যাসকট যুক্ত করা হয়েছে।
- **AI স্বচ্ছতা (`AiCompanionScreen.kt`):** কোনো নকল/টেমপ্লেট AI নেই; ইন্টারফেসে পরিষ্কারভাবে `"Live Gemini AI"` প্রদর্শিত হয়েছে।

### ২.৩ Windows Companion স্ট্যান্ডঅ্যালোন `.exe` ব্রিজ ও প্যাকেজিং
- **কোনো `.cmd` বা `.bat` র‍্যাপার নেই:** Chrome Native Messaging হোস্টের জন্য নিবেদিত `native_host_main.py` ও `nova_native_host.spec` (`console=True`) তৈরি করা হয়েছে। এটি Windows-এ `O_BINARY` সেট করে stdout-এ কেবল `<I` দৈর্ঘ্য-নিয়ন্ত্রিত JSON ফ্রেম পাঠায় এবং সমস্ত লগ `logs\native_host.log`-এ লেখে।
- **ট্রে ডায়াগনস্টিকস ও Focus Shield টগল (`tray_ui.py`):** সাইন-ইন করা অ্যাকাউন্ট UID, শেষ সিঙ্কের সময়, **Arm/Disarm Focus Shield** টগল ও **Diagnostics / Troubleshooting** রিপোর্ট জেনারেটর যোগ করা হয়েছে।
- **উন্নত ইনস্টলার ও আনইনস্টলার:** `install_nova_companion.ps1` এক্সটেনশন আইডি (`^[a-p]{32}$`) যাচাই করে, পুরনো ডাটাবেস (`nova_companion.db`) ও `config.json` রক্ষা করে, এবং Google Chrome ও Microsoft Edge উভয়ের `HKCU` রেজিস্ট্রিতে `nova_native_host.exe` নিবন্ধন করে। `uninstall_nova_companion.ps1` কেবল `-PurgeData` দিলে ডাটাবেস মুছে দেয়।

### ২.৪ রিলিজ ইঞ্জিনিয়ারিং ও CI অটোমেশন
- `.github/workflows/nova-verify.yml` — Android, NOVA Desk, Chrome Extension, Firestore Emulator (`demo-no-project`), এবং Windows Companion-এর `windows-latest` PyInstaller `.exe` বিল্ডসহ পূর্ণাঙ্গ CI পাইপলাইন যোগ করা হয়েছে।
- `scripts/generate_checksums.sh` ও `.ps1` এবং `keystore.properties.example` তৈরি করা হয়েছে।

---

## ৩. প্রকৃত অটোমেটেড ভেরিফিকেশন ও বিল্ড ফলাফল

> নিচের সবগুলো কমান্ড চূড়ান্ত কোড পরিবর্তনের পর এই পরিবেশে চালানো হয়েছে:

| সাবসিস্টেম | প্রকৃত কমান্ড | ফলাফল ও সংখ্যা | স্ট্যাটাস লেবেল |
|---|---|---|---|
| **Android JVM & Robolectric টেস্ট** | `gradle :app:testDebugUnitTest` | **১৩টি স্যুইটে ৬১/৬১ টেস্ট পাস** (`0` ব্যর্থ, `0` স্কিপ) | `AUTOMATED TEST PASSED` |
| **Android Debug APK বিল্ড** | `gradle :app:assembleDebug` + `compile_applet` | **সফল** (`31 MB`, SHA-256: `dc00f06ab18c0ba076d385c7ed58a815cf67ee4625f186459654577f26d6568b`) | `BUILD PASSED` |
| **NOVA Desk PWA (React/TS)** | `npm --prefix integrations/nova-desk test && npm --prefix integrations/nova-desk run build` | **১২/১২ Vitest টেস্ট পাস** + `tsc -b && vite build` সফল | `AUTOMATED TEST PASSED`, `BUILD PASSED` |
| **Chrome Extension MV3** | `node --test integrations/chrome-extension/tests/extension.test.mjs` + JS/JSON চেক | **৭/৭ টেস্ট পাস**, সকল JS সিনট্যাক্স ও ম্যানিফেস্ট JSON বৈধ | `AUTOMATED TEST PASSED` |
| **Firestore Security Rules** | `firebase emulators:exec --only firestore --project demo-no-project "node --test firestore.test.js"` | **১১/১১ এমুলেটর রুলস টেস্ট পাস** | `AUTOMATED TEST PASSED` |
| **Windows Companion Python** | `python3 -m py_compile integrations/windows-agent/*.py` + `unittest` | **৮/৮ টেস্ট পাস** ও সকল ফাইলের পাইথন সিনট্যাক্স বৈধ | `AUTOMATED TEST PASSED` |
| **Windows Standalone `.exe` বিল্ড** | `.\build_windows_release.ps1` (HP EliteBook G6 / CI-তে চালানো বাকি) | Linux কন্টেইনারে `pyinstaller` ও Windows PE নেই | `SOURCE IMPLEMENTED`, `BLOCKED` |
| **Android Signed Release APK** | `gradle :app:assembleRelease` | ব্যক্তিগত `my-upload-key.jks` কী-স্টোর অনুপস্থিত | `BLOCKED` |
| **লাইভ Firebase `firestore.rules` ডিপ্লয়মেন্ট** | `firebase deploy --only firestore:rules` | মালিকের অনুমোদন ও স্থানীয় CLI কমান্ডের জন্য অপেক্ষমাণ | `NOT IMPLEMENTED` |
| **Walpad 8G + HP EliteBook G6 বাস্তব টেস্ট** | ফিজিক্যাল ডিভাইস রান | বাস্তব ট্যাবলেট ও ল্যাপটপে এখনো পরীক্ষা হয়নি | `HARDWARE VERIFICATION REQUIRED` |

---

## ৪. মালিকের পরবর্তী ধাপসমূহ (Go-Live Checklist)

1. `docs/NOVA_FINAL_INSTALLATION_AND_RECOVERY_GUIDE_BN.md` দেখে প্রথমে Firebase CLI দিয়ে `firestore.rules` লাইভ প্রজেক্টে আপলোড করুন।
2. আপনার HP EliteBook G6-এ `build_windows_release.ps1` চালিয়ে `.exe` দুটি তৈরি করুন এবং `install_nova_companion.ps1` চালান।
3. `app/build/outputs/apk/debug/app-debug.apk` ফাইলটি Walpad 8G ট্যাবলেটে ইনস্টল করুন (অথবা `keystore.properties.example` অনুসরণ করে নিজস্ব কী-স্টোর দিয়ে `assembleRelease` বিল্ড নিন)।
4. উভয় ডিভাইসে হুবহু একই Google অ্যাকাউন্ট দিয়ে সাইন-ইন করে ফোকাস সেশন ও অ্যালার্ম পরীক্ষা করুন।
