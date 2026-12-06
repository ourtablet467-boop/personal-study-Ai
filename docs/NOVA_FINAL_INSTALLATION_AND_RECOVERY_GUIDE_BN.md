# NOVA — ফাইনাল ইনস্টলেশন, বিল্ড, ডিপ্লয়মেন্ট ও রিকভারি গাইড (বাংলা)

এই গাইডটি অনুসরণ করে আপনি শূন্য থেকে **Walpad 8G** ট্যাবলেট, **HP EliteBook G6** ল্যাপটপ এবং আপনার নিজস্ব Firebase ব্যাকএন্ড সম্পূর্ণ নিরাপদে প্রস্তুত ও পুনরুদ্ধার করতে পারবেন।

---

## অংশ ১ — প্রজেক্ট আইডি ও মৌলিক সতর্কতা
- **Firebase Project ID:** `gen-lang-client-0652941312`
- **Firestore Database ID:** `ai-studio-android-personal-85f6b1cb-a57e-4f2d-8df0-0b33709c3b31`
- **Android Application ID:** `com.aistudio.sproutstudy.qvmkrt`
- **নিয়ম:** সব ক্লায়েন্টে (Android, NOVA Desk, Chrome Extension) **হুবহু একই Google অ্যাকাউন্ট** ব্যবহার করবেন এবং কখনোই `(default)` ডাটাবেস ব্যবহার করবেন না।

---

## অংশ ২ — Firebase Security Rules লাইভ ডিপ্লয়মেন্ট (একবারই প্রয়োজন)

স্বয়ংক্রিয় নিরাপত্তা ও ডেটা যাচাইয়ের জন্য আপনার `firestore.rules` ফাইলটি লাইভ প্রজেক্টে আপলোড করতে হবে:
1. আপনার কম্পিউটারে টার্মিনাল বা PowerShell খুলুন ও প্রজেক্ট রুটে যান।
2. Firebase CLI লগইন করুন (যদি আগে করা না থাকে):
   ```bash
   firebase login
   ```
3. প্রথমে স্থানীয় এমুলেটরে টেস্ট নিশ্চিত করুন (ঐচ্ছিক, কিন্তু নিরাপদ):
   ```bash
   firebase emulators:exec --only firestore --project demo-no-project "node --test firestore.test.js"
   ```
4. আপনার ব্যক্তিগত ডাটাবেস টার্গেটে রুলস ডিপ্লয় করুন:
   ```bash
   firebase deploy --only firestore:rules --project gen-lang-client-0652941312
   ```
   *(নোট: রুট ফোল্ডারের `firebase.json` ফাইলটি ইতিমধ্যেই সঠিক ডাটাবেস `ai-studio-android-personal-85f6b1cb-a57e-4f2d-8df0-0b33709c3b31`-এ পয়েন্ট করা আছে।)*

---

## অংশ ৩ — Walpad 8G ট্যাবলেট (Android 11) ইনস্টল ও প্রস্তুতি

### ৩.১ APK ইনস্টল করা (Debug বা Signed Release)
- **Debug APK (সরাসরি পরীক্ষার জন্য প্রস্তুত):**
  - ফাইল: `app/build/outputs/apk/debug/app-debug.apk`
  - ইনস্টল করার পদ্ধতি (দুটির যেকোনো একটি):
    1. **ফাইল কপি করে:** USB কেবল বা Google Drive দিয়ে ট্যাবলেটে নিয়ে ট্যাপ করুন → *"Allow from this source"* অনুমতি দিয়ে **Install** করুন।
    2. **ADB দিয়ে (ল্যাপটপে ট্যাবলেট USB Debugging অন করে):**
       ```bash
       adb install -r app/build/outputs/apk/debug/app-debug.apk
       ```
- **Signed Release APK তৈরি করতে চাইলে (ঐচ্ছিক):**
  1. প্রজেক্ট রুটের `keystore.properties.example` নির্দেশিকা দেখে `keytool` দিয়ে `my-upload-key.jks` (`alias = upload`) তৈরি করুন।
  2. টার্মিনালে এনভায়রনমেন্ট ভ্যারিয়েবল সেট করুন (`KEYSTORE_PATH`, `STORE_PASSWORD`, `KEY_PASSWORD`) এবং চালান:
     ```bash
     gradle :app:assembleRelease
     ```

### ৩.২ Walpad 8G-তে বাধ্যতামূলক অনুমতি (Android 11)
1. **Google Sign-In:** অ্যাপ খুলে আপনার Google অ্যাকাউন্ট দিন।
2. **Exact Alarm & Full-Screen Intent:** Profile / Settings → **Wake Alarms → Hardware & Permission Diagnostics**-এ যান। কোনো লাল/হলুদ সতর্কতা থাকলে সেখানে ক্লিক করে অনুমতি চালু করুন।
3. **Battery Optimization বন্ধ করা (সবচেয়ে জরুরি):**
   - **Settings → Apps → NOVA → Battery → Battery optimization → All apps → NOVA → Don't optimize** সিলেক্ট করুন।
   - Walpad 8G-তে **DuraSpeed** বা অতিরিক্ত ব্যাকগ্রাউন্ড ক্লিনার থাকলে সেখানে NOVA-কে বাদ দিন।
4. **Notifications ও Media Audio:** Notification চালু রাখুন। নিজের গানের ফাইল রিংটোন করতে কোনো স্টোরেজ পারমিশন লাগবে না—অ্যালার্ম এডিটরে **"Choose Device Audio"** চাপলেই নিরাপদ সিস্টেম পিকার খুলবে।

---

## অংশ ৪ — HP EliteBook G6 (Windows) সেটআপ

### ৪.১ Chrome Extension MV3 লোড করা ও Extension ID বের করা
1. Google Chrome-এ যান: `chrome://extensions`
2. ডান দিকে **Developer mode** চালু করুন।
3. **Load unpacked** চেপে `integrations\chrome-extension` ফোল্ডারটি সিলেক্ট করুন।
4. এক্সটেনশন কার্ডে ৩২-অক্ষরের **ID** (যেমন `abcdefghijklmnopabcdefghijklmnop`) কপি করুন।
5. **Extension Options** খুলে সেখানে দেখানো Redirect URI (`https://<extension-id>.chromiumapp.org/`) কপি করে Google Cloud Console (`gen-lang-client-0652941312`)-এর OAuth Web Client ID-তে **Authorized redirect URIs** হিসেবে যোগ করুন। এরপর Options-এ Web API Key ও OAuth Client ID সেভ করে **Sign In with Google** দিন।

### ৪.২ Windows Companion স্ট্যান্ডঅ্যালোন `.exe` বিল্ড ও ইনস্টল
*(Part 4.3-এ কোনো `.cmd` বা `.bat` র‍্যাপার নেই—সরাসরি `nova_native_host.exe` ব্যবহার হয়।)*

1. PowerShell খুলে প্রজেক্টের `integrations\windows-agent` ফোল্ডারে যান:
   ```powershell
   cd C:\NOVA\personal-study-Ai\integrations\windows-agent
   pip install pyinstaller -r requirements.txt
   ```
2. স্ট্যান্ডঅ্যালোন এক্সিকিউটেবল (`nova_windows_agent.exe` ও `nova_native_host.exe`) তৈরি করুন:
   ```powershell
   powershell -ExecutionPolicy Bypass -File .\build_windows_release.ps1
   ```
3. Chrome ও Edge-এ Native Messaging ব্রিজ ইনস্টল করুন (`<EXT_ID>` হলো ধাপ ৪.১-এর ৩২ অক্ষরের আইডি):
   ```powershell
   powershell -ExecutionPolicy Bypass -File .\install_nova_companion.ps1 -ExtensionId "<EXT_ID>"
   ```
   - চাইলে Windows চালুর সময় স্বয়ংক্রিয়ভাবে রান করাতে শেষে `-EnableAutoStart` যোগ করুন (ডিফল্টভাবে এটি বন্ধ থাকে)।
   - এই স্ক্রিপ্ট `%LOCALAPPDATA%\NOVA\`-এ ফাইল কপি করে, বিদ্যমান `nova_companion.db` অক্ষত রাখে এবং Chrome ও Edge উভয়ের HKCU রেজিস্ট্রি সেট করে।
4. এখন ট্রে কম্প্যানিয়ন চালু করুন:
   ```powershell
   & "$env:LOCALAPPDATA\NOVA\nova_windows_agent.exe"
   ```
5. Chrome Extension-এর Options পেজে গিয়ে **Sync & Test Windows Bridge** চাপলে সবুজ **Connected** স্ট্যাটাস দেখাবে।

### ৪.৩ NOVA Desk (PWA) চালু করা
1. `integrations\nova-desk\.env.example` কপি করে `.env` তৈরি করুন এবং Firebase Web App কীগুলো বসান (`VITE_FIREBASE_DATABASE_ID` অবশ্যই `ai-studio-android-personal-85f6b1cb-a57e-4f2d-8df0-0b33709c3b31` রাখবেন)।
2. PowerShell-এ চালান:
   ```powershell
   npm --prefix C:\NOVA\personal-study-Ai\integrations\nova-desk install
   npm --prefix C:\NOVA\personal-study-Ai\integrations\nova-desk run dev
   ```
   *(বা `npm run build` করে প্রোডাকশন `dist/` চালান)* এবং একই Google অ্যাকাউন্টে লগইন করুন।

---

## অংশ ৫ — রিকভারি, আপগ্রেড ও সম্পূর্ণ আনইনস্টল (Recovery & Uninstall)

### ৫.১ ডাটাবেস ক্ষতিগ্রস্ত হলে বা আপগ্রেড করার নিয়ম
- **আপগ্রেড:** নতুন ভার্সনে আপগ্রেড করতে শুধু `.\build_windows_release.ps1` ও `.\install_nova_companion.ps1 -ExtensionId "<EXT_ID>"` পুনরায় চালালেই `%LOCALAPPDATA%\NOVA\nova_companion.db` ও আপনার নিয়মকানুন (`config.json`) অক্ষত থাকবে।
- **স্বয়ংক্রিয় দুর্নীতি রিকভারি:** কখনো হঠাৎ বিদ্যুৎ চলে গিয়ে SQLite ডাটাবেস নষ্ট হলে `QueueStore` স্বয়ংক্রিয়ভাবে সেটিকে `.corrupt.<timestamp>.bak` হিসেবে সরিয়ে রেখে নতুন পরিষ্কার ডাটাবেস চালু করে।
- **অ্যালার্ম কিউ বা ব্রিজ আটকে গেলে:** Android-এ **Wake Alarms → Diagnostics → Clear Queued** ব্যবহার করুন। Windows-এ টাস্কবার ট্রে আইকন থেকে **Diagnostics / Troubleshooting** খুলে `%LOCALAPPDATA%\NOVA\logs\companion.log` ও `native_host.log` দেখুন।

### ৫.২ নিরাপদ আনইনস্টল
- **শুধু অ্যাপ ও রেজিস্ট্রি সরাতে চাইলে (অফলাইন ইতিহাস ও কনফিগ সংরক্ষণ করে):**
  ```powershell
  cd C:\NOVA\personal-study-Ai\integrations\windows-agent
  powershell -ExecutionPolicy Bypass -File .\uninstall_nova_companion.ps1
  ```
- **সব স্থানীয় SQLite ডাটা ও কনফিগসহ সম্পূর্ণ মুছে ফেলতে চাইলে:**
  ```powershell
  powershell -ExecutionPolicy Bypass -File .\uninstall_nova_companion.ps1 -PurgeData
  ```
