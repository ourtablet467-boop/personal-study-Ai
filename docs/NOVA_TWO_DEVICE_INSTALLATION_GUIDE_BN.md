# NOVA — দুই ডিভাইস ইনস্টলেশন ও সেটআপ গাইড (বাংলা ম্যানুয়াল)

**অ্যাপের নাম:** NOVA — Personal AI Study Companion  
**আপনার ১ নম্বর ডিভাইস:** Walpad 8G ট্যাবলেট (Android 11) — প্রধান অ্যালার্ম, ২৫ মিনিটের আলো-ভিত্তিক ওয়েক-রুটিন ও মোবাইল পড়াশোনার ডিভাইস  
**আপনার ২ নম্বর ডিভাইস:** HP EliteBook G6 ল্যাপটপ (Windows) — NOVA Desk PWA, Chrome Extension ও Windows Companion  
**ব্যক্তিগত Firebase প্রজেক্ট:** `gen-lang-client-0652941312`  
**Firestore ডাটাবেস আইডি:** `ai-studio-android-personal-85f6b1cb-a57e-4f2d-8df0-0b33709c3b31`  
**Android Application ID:** `com.aistudio.sproutstudy.qvmkrt`

এই গাইডটি ধাপে ধাপে এমনভাবে সাজানো হয়েছে যাতে কোনো টেকনিক্যাল অভিজ্ঞতা ছাড়াই আপনি নিজের **Walpad 8G** এবং **HP EliteBook G6** নিরাপদে যুক্ত করে চালাতে পারেন।

---

## অংশ ১ — Walpad 8G ট্যাবলেটে (Android 11) ইনস্টল ও সেটআপ

### ধাপ ১.১: APK ইনস্টল করা
1. বিল্ড করা APK ফাইল (`app/build/outputs/apk/debug/app-debug.apk`) USB কেবল বা Google Drive দিয়ে Walpad 8G ট্যাবলেটে কপি করুন।
2. ফাইলে ট্যাপ করুন। **"Install unknown apps"** অনুমতি চাইলে আপনার ফাইল ম্যানেজার বা Chrome-এর জন্য **Allow from this source** চালু করে **Install** চাপুন।
3. অ্যাপ ওপেন করে আপনার **Google অ্যাকাউন্ট** দিয়ে সাইন-ইন করুন।

### ধাপ ১.২: Walpad 8G-তে অ্যালার্ম ও অ্যাপ ঠিকমতো চলার জন্য জরুরি অনুমতিসমূহ
Android 11-এ বিশেষ করে ট্যাবলেটের ব্যাটারি অপ্টিমাইজেশন চালু থাকলে সকালের অ্যালার্ম বা ব্যাকগ্রাউন্ড রুটিন থেমে যেতে পারে। তাই নিচের কাজগুলো অবশ্যই করুন:

1. **Notifications অনুমতি (`POST_NOTIFICATIONS` / Notification Channel):**
   - **Settings → Apps → NOVA → Notifications** চালু রাখুন।
2. **Exact Alarm & Schedule:**
   - **NOVA অ্যাপের ভেতর Settings / Profile → Wake Alarms** কার্ডের **"Device Readiness / Diagnostics"** অংশে দেখুন সবুজ টিক চিহ্ন আছে কিনা। লাল/হলুদ বাটন দেখলে সেখানে ট্যাপ করে অনুমতি দিন।
3. **Battery Optimization → Unrestricted / Don't Optimize (সবচেয়ে জরুরি):**
   - **Settings → Apps → NOVA → Battery → Battery Optimization** (বা অ্যাপের ভেতরের **Fix Battery Optimization** বাটন) → **Don't optimize / Unrestricted** সিলেক্ট করুন।
   - Walpad 8G বা MediaTek চিপসেট ট্যাবলেটে **DuraSpeed** বা ব্যাকগ্রাউন্ড ক্লিনার থাকলে NOVA-কে বাদ দিন।
4. **Usage Access (অ্যাপ ব্যবহার ট্র্যাকিং):**
   - চাইলে Settings থেকে **Grant Usage Access** চালু করতে পারেন (এতে কোন অ্যাপে কতক্ষণ ছিলেন তা হিসাব হবে)। না দিলে শুধু টাইমার, প্ল্যানার ও অ্যালার্ম চলবে।
5. **Focus Shield (Accessibility Service):**
   - ফোকাস টাইমার চলার সময় বিরক্তিকর অ্যাপ আটকাতে চাইলে **Grant Accessibility** চালু করুন। *(নিরাপত্তা নোট: এটি কখনোই আপনার স্ক্রিনের লেখা বা পাসওয়ার্ড পড়ে না।)*

---

## অংশ ২ — HP EliteBook G6 ল্যাপটপে (Windows) সেটআপ

আপনার Windows ল্যাপটপে ৩টি অংশ একসাথে কাজ করে:
1. **NOVA Chrome Extension** — ব্রাউজারের কোন ডোমেইনে (`khanacademy.org`, `reddit.com` ইত্যাদি) কতক্ষণ পড়ছেন তা নিরাপদে হিসাব করে ও Windows Companion-এর অফলাইন কিউ Firebase-এ সিঙ্ক করে।
2. **NOVA Windows Companion** — Windows-এ সামনে কোন `.exe` অ্যাপ (যেমন `obsidian.exe`, `code.exe`, `anki.exe`) চালু আছে তা পড়ে, SQLite-এ জমা রাখে এবং Focus Shield চালু থাকলে ব্লকড অ্যাপে নন-ব্লকিং সতর্কবার্তা দেখায়।
3. **NOVA Desk (PWA ওয়েব অ্যাপ)** — বড় স্ক্রিনে ফোকাস টাইমার, Weekly Plan, অ্যানালিটিক্স, ডিভাইস কন্ট্রোল ও Android-এর সব অ্যালার্মের Read-Only তালিকা দেখার ড্যাশবোর্ড।

---

### ধাপ ২.১: প্রজেক্টের ফোল্ডার ল্যাপটপে নেওয়া ও Python প্রস্তুত করা
1. আপনার HP EliteBook G6-এ পুরো প্রজেক্ট ফোল্ডার রাখুন (যেমন `C:\NOVA\personal-study-Ai`)।
2. ল্যাপটপে **Python 3.11+** ইনস্টল না থাকলে `python.org` থেকে ইনস্টল করুন (**"Add Python to PATH"** টিক দিন)।
3. (ঐচ্ছিক, কিন্তু ট্রে আইকন ও প্রক্রিয়ার নাম সহজে পড়ার জন্য ভালো) PowerShell বা Command Prompt খুলে ইনস্টল করুন:
   ```powershell
   pip install -r C:\NOVA\personal-study-Ai\integrations\windows-agent\requirements.txt
   ```

---

### ধাপ ২.২: Chrome Extension লোড করা ও Extension ID বের করা
1. ল্যাপটপে Google Chrome খুলুন এবং ঠিকানার ঘরে লিখুন: `chrome://extensions`
2. ওপরের ডান কোণে **Developer mode** চালু করুন।
3. **Load unpacked** বাটনে ক্লিক করে আপনার প্রজেক্টের `integrations\chrome-extension` ফোল্ডারটি সিলেক্ট করুন।
4. Extension কার্ডে **ID** দেখতে পাবেন (যেমন `abcdefghijklmnopqrstuvwxyzabcdef`)। এটি কপি করে রাখুন।
5. Extension-এর **Details → Extension options** খুলুন:
   - সেখানে দেখানো `https://<extension-id>.chromiumapp.org/` ঠিকানাটি Google Cloud Console (`gen-lang-client-0652941312`)-এর **OAuth 2.0 Web Client Authorized redirect URIs**-এ যোগ করুন (আগে যোগ করা না থাকলে)।
   - Client ID বসিয়ে **Save** চাপুন এবং Popup থেকে **Walpad 8G-এর একই Google অ্যাকাউন্ট** দিয়ে Sign-In করুন।

---

### ধাপ ২.৩: Windows Companion ও Native Messaging Bridge ইনস্টল করা
এখন Windows Companion-কে Chrome Extension-এর সাথে যুক্ত করার জন্য ইনস্টলার চালাতে হবে:

1. আপনার ল্যাপটপে **PowerShell** খুলুন।
2. নিচের কমান্ডটি চালান (`<YOUR_CHROME_EXTENSION_ID>`-এর জায়গায় ধাপ ২.২-এ কপি করা ID বসান):
   ```powershell
   cd C:\NOVA\personal-study-Ai\integrations\windows-agent
   powershell -ExecutionPolicy Bypass -File .\install_nova_companion.ps1 -ExtensionId "<YOUR_CHROME_EXTENSION_ID>"
   ```
   > **চাইলে Windows চালু হওয়ার সাথে সাথে স্বয়ংক্রিয়ভাবে চালানোর জন্য:** কমান্ডের শেষে `-EnableAutoStart` যোগ করতে পারেন (না দিলে শুধু আপনি ম্যানুয়ালি চালালেই চলবে)।
3. এই স্ক্রিপ্ট কী করে?
   - `%LOCALAPPDATA%\NOVA\` ফোল্ডারে কনফিগ (`config.json`), স্ট্যান্ডঅ্যালোন ব্রিজ (`nova_native_host.exe`, কোনো `.cmd`/`.bat` র‍্যাপার ছাড়াই) এবং `com.nova.local_bridge.json` ইনস্টল করে।
   - Windows Registry (`HKCU:\Software\Google\Chrome\NativeMessagingHosts\com.nova.local_bridge` এবং `HKCU:\Software\Microsoft\Edge\NativeMessagingHosts\com.nova.local_bridge`) রেজিস্টার করে ও আগে থাকা `nova_companion.db` অক্ষত রাখে।

4. এখন **NOVA Windows Companion** চালু করুন (`.\build_windows_release.ps1` দিয়ে তৈরি EXE বা Python দিয়ে):
   ```powershell
   & "$env:LOCALAPPDATA\NOVA\nova_windows_agent.exe"
   ```
5. Chrome Extension-এর **Options** পেজে গিয়ে **"Refresh Bridge Status"** বাটনে ক্লিক করলে **"Windows Bridge Connected"** সবুজ ব্যাজ এবং Queue সংখ্যা দেখতে পাবেন।

---

### ধাপ ২.৪: NOVA Desk (PWA) চালু করা
1. `integrations\nova-desk\.env.example` ফাইলটি কপি করে `.env` নামে সেভ করুন এবং আপনার Firebase Web App-এর কনফিগ দিন (Project ID: `gen-lang-client-0652941312`, DB ID: `ai-studio-android-personal-85f6b1cb-a57e-4f2d-8df0-0b33709c3b31`)।
2. PowerShell-এ চালান:
   ```powershell
   npm --prefix C:\NOVA\personal-study-Ai\integrations\nova-desk install
   npm --prefix C:\NOVA\personal-study-Ai\integrations\nova-desk run dev
   ```
   *(বা হোস্ট করা URL খুলুন, অথবা `npm run build` করে `dist/` ফোল্ডার Firebase Hosting/লোকাল সার্ভারে চালান।)*
3. ব্রাউজারে **Walpad 8G-এর একই Google অ্যাকাউন্ট** দিয়ে Sign-In করুন।
4. **Devices & Sync** পেজে গেলে দেখতে পাবেন:
   - আপনার Walpad 8G ট্যাবলেট, NOVA Desk, Chrome Extension ও HP EliteBook G6 (Windows) — সব ডিভাইস তালিকাভুক্ত।
   - Android-এ তৈরি করা আপনার **সবগুলো অ্যালার্ম** এখানে **Read-Only Mirror** হিসেবে দেখা যাচ্ছে (নিরাপত্তা ও সময়সূচির জন্য অ্যালার্ম শুধু Android ট্যাবলেটেই সেট বা বদলানো যায়)।

---

## অংশ ৩ — প্রতিদিন কীভাবে দুই ডিভাইসে একসাথে ব্যবহার করবেন?
1. **ঘুম থেকে ওঠা:** Walpad 8G ট্যাবলেটে সকালের অ্যালার্ম বাজবে → ঘরের আলো জ্বালিয়ে ২৫ মিনিটের ওয়েক-রুটিন সম্পন্ন করবেন (বিস্তারিত দ্বিতীয় গাইডে দেখুন)।
2. **ল্যাপটপে পড়াশোনা:** HP EliteBook G6-এ বসে পড়াশোনা করলে NOVA Desk-এ **Start Focus** দিন (বা Android-এ টাইমার চললে **Transfer to This Device** চাপুন)।
3. **Focus Shield:** বিরক্তিকর সাইট (`instagram.com`, `reddit.com`) ও ব্লকড Windows প্রোগ্রাম (`steam.exe`) Shield চালু থাকলে সতর্কবার্তা দেবে। জরুরি কাজে ২ মিনিটের **Allow 2 min** বাইপাস ব্যবহার করা যায়। *(নোট: `youtube.com` শুরু থেকেই আনব্লক ও NEUTRAL থাকে যেন পড়ার লেকচার দেখা যায়।)*
4. **ট্রে আইকন ও বিরতি:** Windows টাস্কবারের ট্রে আইকন থেকে এক ক্লিকে **Pause/Resume Monitoring**, কিউয়ের অবস্থা বা **Open NOVA Desk** করতে পারবেন।

---

## অংশ ৪ — সাধারণ সমস্যার সমাধান (Troubleshooting)
- **Windows Bridge Connected দেখায় না কেন?**
  - নিশ্চিত হন Extension-এর প্রকৃত ID দিয়ে `install_nova_companion.ps1 -ExtensionId "..."` চালানো হয়েছে এবং `chrome://extensions`-এ ID মিলছে।
  - Extension Popup-এ Sign-In করা না থাকলে Windows Companion কোনো ইউজারের নামে ডাটা রেকর্ড করবে না (`signed_out`) — আগে Extension-এ Google Sign-In করুন।
- **একটি ডিভাইসে লগইন করার পরও অন্য ডিভাইসের ডাটা আসছে না কেন?**
  - উভয় ডিভাইসেই **হুবহু একই Google ইমেইল অ্যাকাউন্ট** ব্যবহার করেছেন কিনা যাচাই করুন এবং ল্যাপটপ/ট্যাবলেটে ইন্টারনেট সংযোগ পরীক্ষা করুন।
- **Windows Companion পুরোপুরি মুছে ফেলতে চাইলে:**
  ```powershell
  cd C:\NOVA\personal-study-Ai\integrations\windows-agent
  powershell -ExecutionPolicy Bypass -File .\uninstall_nova_companion.ps1
  ```
  *(চাইলে শেষে `-PurgeData` দিলে `%LOCALAPPDATA%\NOVA` ও SQLite ডাটাও মুছে যাবে; না দিলে আপনার ইতিহাস অক্ষত থাকবে।)*
