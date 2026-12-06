# NOVA — ব্যবহারকারী ও স্ব-পরীক্ষা নির্দেশিকা (বাংলা ম্যানুয়াল)

**অ্যাপের নাম:** NOVA — Personal AI Study Companion  
**শেয়ার্ড Firebase প্রজেক্ট:** `gen-lang-client-0652941312`  
**শেয়ার্ড Firestore ডাটাবেস:** `ai-studio-android-personal-85f6b1cb-a57e-4f2d-8df0-0b33709c3b31`  
**Android প্যাকেজ (Application ID):** `com.aistudio.sproutstudy.qvmkrt`

এই নির্দেশিকাটি এমনভাবে লেখা হয়েছে যাতে কোনো পূর্বের সফটওয়্যার ইঞ্জিনিয়ারিং অভিজ্ঞতা ছাড়াই আপনি নিজেই পুরো **NOVA Ecosystem** বুঝে চালাতে, পরীক্ষা (test) করতে এবং নিরাপদ রাখতে পারেন।

---

## অধ্যায় A — সহজ ভাষায় পুরো NOVA সিস্টেম

NOVA হলো একটি **৪টি প্ল্যাটফর্মের পড়াশোনার সহায়ক সিস্টেম**, যেখানে সব ডিভাইস একটি নিরাপদ মেঘ-ডাটাবেস (**Cloud Firestore**)-এর সাথে যুক্ত:

1. **NOVA Android (`app/`)** — আপনার অ্যান্ড্রয়েড ফোন বা ট্যাবলেটের মূল অ্যাপ। এতে আছে ড্যাশবোর্ড, সাপ্তাহিক পড়াশোনার পরিকল্পনা (Weekly Plan), ফোকাস টাইমার, Focus Shield (বিরক্তিকর অ্যাপ আটকানো), Pseudo-Rival প্রতিযোগিতা, মর্নিং ওয়েক-আপ অ্যালার্ম (সকালের অ্যালার্ম + আলোর রুটিন), AI সহায়ক NOVA এবং অ্যানালিটিক্স।
2. **NOVA Desk (`integrations/nova-desk/`)** — ব্রাউজারে চলা ওয়েব অ্যাপ (React + Vite PWA)। ল্যাপটপ বা ডেস্কটপে বসে পড়াশোনা করার সময় একই গুগল অ্যাকাউন্ট দিয়ে ফোকাস সেশন চালানো, Weekly Plan দেখা/যোগ করা, ডিভাইস ম্যানেজ করা এবং অ্যানালিটিক্স দেখা যায়।
3. **NOVA Chrome Extension (`integrations/chrome-extension/`)** — Chrome/Edge ব্রাউজারের এক্সটেনশন। এটি শুধু আপনি কোন ওয়েবসাইটে (ডোমেইন, যেমন `khanacademy.org` বা `reddit.com`) কতক্ষণ সক্রিয় ছিলেন তা হিসাব রাখে এবং Focus Shield চালু থাকলে বিরক্তিকর সাইট ব্লক করে। **এটি কখনোই পেজের ভেতরের লেখা, পাসওয়ার্ড বা মেসেজ পড়ে না।**
4. **NOVA Windows Companion (`integrations/windows-agent/`)** — **গুরুত্বপূর্ণ সৎ তথ্য (Part 4.2 বাকি আছে):** বর্তমানে এখানে শুধু প্রাথমিক পর্যায়ের একটি Python স্ক্রিপ্ট (`nova_windows_agent.py`) আছে যা Windows-এ সামনে কোন `.exe` প্রোগ্রাম খোলা আছে তা পড়ে। SQLite অফলাইন কিউ, Chrome Native Bridge (`com.nova.local_bridge`), ট্রে আইকন/ওভারলে, `install_nova_companion.ps1`, `.exe` প্যাকেজিং এবং Windows-এর অটোমেটেড টেস্ট **এখনো তৈরি হয়নি (Part 4.2-এর জন্য রাখা)**।

### সব ডিভাইস কীভাবে যুক্ত থাকে?
- আপনার একই **Google অ্যাকাউন্ট** দিয়ে প্রতিটি ডিভাইসে সাইন-ইন করতে হয়।
- প্রতিটি ডিভাইস প্রথমে `users/{uid}/devices/{deviceId}` নথিতে নিবন্ধিত (registered) হয়। কোনো ডিভাইস **Revoke (বাতিল)** করলে ঐ ডিভাইস আর ডাটাবেসে নতুন কিছু লিখতে পারে না।
- কোনো এক সময়ে একটিমাত্র **Shared Focus Session Lease** (`focusLeases/active`) সক্রিয় থাকে, যেন একই সাথে দুই ডিভাইসে দুটো টাইমার চলে ভুল করে দ্বিগুণ সময় গণনা না হয়।
- কোনো সময় Android আর ব্রাউজারে/Windows-এ একই সময়ে ব্যবহারের তথ্য এলে **interval-based deduplication** ঠিক সেই ওভারল্যাপ হওয়া মিনিটটুকু বাদ দিয়ে আসল পড়ার সময় দেখায়—পুরো দিনের ডাটা মুছে ফেলে না।

---

## অধ্যায় B — Android অ্যাপ ব্যবহার ও সেটআপ গাইড

1. **Google Sign-In:**
   - প্রথমবার অ্যাপ খুললে আপনার Google অ্যাকাউন্ট দিয়ে সাইন-ইন করুন। (অ্যানোনিমাস বা পাসওয়ার্ডহীন ভুয়া লগইন এখানে নিষিদ্ধ ও নিষ্ক্রিয়।)
   - সাইন-ইন করার পর আপনার ডিভাইসটি স্বয়ংক্রিয়ভাবে `Devices & Ecosystem Sync` তালিকায় যুক্ত হয়।
2. **প্রয়োজনীয় অনুমতি (Permissions) ও এগুলো না দিলে কী হয়:**
   - **Usage Access (`PACKAGE_USAGE_STATS`):** কোন অ্যাপ কতক্ষণ ব্যবহার করেছেন তা জানতে এটি দরকার। অনুমতি না দিলে Android-এ foreground app মনিটরিং বন্ধ থাকবে, তবে ম্যানুয়াল ফোকাস টাইমার ও প্ল্যানার কাজ করবে।
   - **Accessibility Service (Focus Shield):** ফোকাস সেশনের সময় Instagram/YouTube/গেমের মতো ডিস্ট্রাকশন অ্যাপ আটকাতে এটি ব্যবহৃত হয় (`canRetrieveWindowContent="false"`—স্ক্রিনের কোনো লেখা পড়ে না)। অনুমতি না থাকলে অ্যাপ শুধু সফট রিমাইন্ডার দেখাবে, জোরপূর্বক ব্লক করবে না।
   - **Notifications (`POST_NOTIFICATIONS`):** সেশন শেষ হওয়া, চেক-ইন এবং অ্যালার্ম নোটিফিকেশনের জন্য।
   - **Exact Alarm (`SCHEDULE_EXACT_ALARM`) ও Full-Screen Alarm (`USE_FULL_SCREEN_INTENT`, Android 14+):** সকালের অ্যালার্ম ঠিক সময়ে বাজার জন্য এবং লক-স্ক্রিনের ওপর অ্যালার্ম স্ক্রিন ভেসে ওঠার জন্য। Settings কার্ডে অনুমতি কম থাকলে **"Grant Exact Alarm Access"** এবং **"Grant Full-Screen Alarm"** বাটন দেখতে পাবেন।
3. **Device Revoke (ডিভাইস বাতিল করা):**
   - **Devices & Sync** স্ক্রিনে গিয়ে কোনো পুরোনো বা হারানো ডিভাইসের পাশে লাল **Revoke** বাটন চাপলে ঐ ডিভাইসের টেলিমেট্রি ও ফোকাস লিজ স্থায়ীভাবে বন্ধ হয়ে যায়। নিরাপত্তার জন্য Revoke করা ডিভাইস মুছে (Delete) ফেলা Firestore Rules দিয়ে আটকানো থাকে, যাতে কেউ মুছে আবার নতুন করে রেজিস্টার করতে না পারে।

---

## অধ্যায় C — NOVA Desk (Web PWA) ব্যবহার ও চালানোর নিয়ম

> **দ্রষ্টব্য:** আপনার নিজস্ব পিসিতে বা ব্রাউজারে NOVA Desk চালাতে হলে `integrations/nova-desk/.env.example` কপি করে `.env` বানিয়ে আপনার Firebase Web App-এর কনফিগ বসাতে হবে। (প্রজেক্ট আইডি `gen-lang-client-0652941312` এবং ডাটাবেস আইডি `ai-studio-android-personal-85f6b1cb-a57e-4f2d-8df0-0b33709c3b31` ঠিক রাখুন।)

1. **কম্পিউটারে লোকালি চালানো ও বিল্ড পরীক্ষা:**
   ```bash
   npm --prefix integrations/nova-desk install
   npm --prefix integrations/nova-desk test
   npm --prefix integrations/nova-desk run build
   ```
   লাইভ প্রিভিউ দেখতে চাইলে: `npm --prefix integrations/nova-desk run dev`।
2. **Google Sign-In:** Sign-In বাটনে ক্লিক করে Android-এর একই Google অ্যাকাউন্টে ঢুকুন।
3. **একই ব্রাউজারে একাধিক ট্যাব ও অফলাইন কিউ নিরাপত্তা:**
   - একটি ট্যাবে ফোকাস টাইমার চলার সময় দ্বিতীয় ট্যাবে নতুন ফোকাস শুরু করতে গেলে NOVA Desk আপনাকে থামাবে এবং জানাবে এই ডিভাইসেরই অন্য একটি ট্যাবে সেশন চলছে।
   - ইন্টারনেট না থাকলে সেশন শেষ হলে তা ওই অ্যাকাউন্টের (`userId` সহ) লোকাল কিউতে সংরক্ষিত থাকে।
   - সিঙ্ক না হওয়া অফলাইন লগ থাকা অবস্থায় **Settings → Sign Out** করলে একটি ডায়ালগ আসবে:
     - **Keep pending offline logs for this account** (পরের বার একই অ্যাকাউন্টে ঢুকলে নিরাপদে সিঙ্ক হবে; অন্য অ্যাকাউন্ট এগুলো দেখতে পাবে না)।
     - **Discard pending offline logs permanently** (চিরতরে মুছে ফেলবে)।

---

## অধ্যায় D — Chrome Extension সেটআপ ও পরীক্ষা

1. **Chrome-এ লোড করা (Developer Mode):**
   - Chrome-এ `chrome://extensions` খুলুন।
   - ডানপাশে **Developer mode** চালু করুন।
   - **Load unpacked** ক্লিক করে প্রজেক্টের `integrations/chrome-extension` ফোল্ডারটি সিলেক্ট করুন।
2. **OAuth কনফিগারেশন:**
   - Extension-এর **Options** পেজ খুলুন। সেখানে দেখানো `https://<extension-id>.chromiumapp.org/` Redirect URI কপি করে Google Cloud Console (`gen-lang-client-0652941312`)-এর OAuth Web Client-এ যোগ করুন এবং Client ID Options পেজে বসান।
3. **আপনি কী কী যাচাই করবেন:**
   - **YouTube নিয়ম:** সাধারণ অবস্থায় `youtube.com` **NEUTRAL** থাকে এবং ব্লক হয় না, যতক্ষণ না আপনি নিজে App Rules-এ ব্লক করেন।
   - **Focus Shield vs Remote Lease:** অন্য ডিভাইসে ফোকাস টাইমার চললে শুধু একটি স্ট্যাটাস ব্যাজ দেখাবে—কিন্তু আপনার নিজের `Focus Shield` টগল বন্ধ থাকলে এক্সটেনশন কখনো জোর করে ওয়েবসাইট ব্লক করবে না।
   - **অ্যাকাউন্ট বদল (Sign Out):** সাইন-আউট করলে আগের চলমান সেগমেন্ট ফ্লাশ হয়ে যায়, টোকেন মুছে যায় এবং অন্য অ্যাকাউন্টে ঢুকলে আগের অ্যাকাউন্টের কোনো ব্রাউজিং হিস্ট্রি মিশে যায় না।
4. **Windows ব্রিজ স্ট্যাটাস:** Options পেজে স্পষ্ট উল্লেখ আছে যে `com.nova.local_bridge` (Windows Native Bridge) **Part 4.2-এর কাজ** এবং এখনো তৈরি হয়নি।

---

## অধ্যায় E — Windows Companion-এর বর্তমান ও আসল অবস্থা (Part 4.1 বনাম Part 4.2)

- **যা এখন আছে (`integrations/windows-agent/`):**
  - `nova_windows_agent.py`: একটি মৌলিক Python স্ক্রিপ্ট যা প্রতি কিছুক্ষণ পর Windows-এর সামনে কোন `.exe` চলছে দেখে Firestore-এ পাঠায়।
  - `requirements.txt` ও `config.example.json`।
- **যা এখনো নেই (Part 4.2-এ Windows পিসিতে তৈরি হবে):**
  - অফলাইন SQLite কিউ (`WAL` মোড)
  - Chrome Extension-এর সাথে যোগাযোগের Native Messaging host (`com.nova.local_bridge`)
  - ট্রে আইকন ও Soft-Lock ডিস্ট্রাকশন ওভারলে
  - `install_nova_companion.ps1` অটো ইনস্টলার স্ক্রিপ্ট এবং PyInstaller `.exe` বিল্ড
  - Windows-নির্দিষ্ট অটোমেটেড টেস্ট
- **সতর্কতা:** এই Linux সার্ভার পরিবেশে `pywin32` চলে না; তাই এখানে শুধু `python3 -m py_compile integrations/windows-agent/nova_windows_agent.py` দিয়ে সিনট্যাক্স ঠিক আছে কিনা যাচাই করা হয়েছে।

---

## অধ্যায় F — Firebase Emulator দিয়ে Firestore Security Rules পরীক্ষা

আপনার ডাটাবেস নিয়ম (`firestore.rules`) নিরাপদ কিনা তা লাইভ সার্ভারে না পাঠিয়েই আপনার কম্পিউটারে **Firebase Emulator** দিয়ে পরীক্ষা করা যায়:

```bash
firebase emulators:exec --only firestore --project demo-no-project "node --test firestore.test.js"
```

- **সবুজ সিগন্যাল:** আউটপুটে `pass 11, fail 0` এবং `Script exited successfully (code 0)` দেখলে বুঝবেন আপনার ১১টি নিরাপত্তার নিয়ম (যেমন: অনিবন্ধিত ডিভাইস ব্লক, Revoked ডিভাইস ডিলিট ব্লক, অন্য ইউজারের ডাটা পড়া/লেখা বন্ধ, লিজ ভার্সন চেক, টপিকের ৩০০/৫০০ অক্ষর সীমা) সম্পূর্ণ ঠিকমতো কাজ করছে।
- **সতর্কতা:** নিজে নিশ্চিত না হয়ে এবং আলাদা রিভিউ ছাড়া কখনোই লাইভ প্রোডাকশনে `firebase deploy --only firestore:rules` চালাবেন না।

---

## অধ্যায় G — Focus Shield, Focus Lease, Alarm এবং Weekly Plan পরিষ্কার ব্যাখ্যা

1. **Focus Shield বনাম Focus Lease:**
   - **Focus Lease:** হলো "এক সময়ে একটিমাত্র ডিভাইসে টাইমার চলবে"—এই নিয়মের লক। এটি সময় গণনা ঠিক রাখে।
   - **Focus Shield:** হলো ডিস্ট্রাকশন অ্যাপ বা ওয়েবসাইট ব্লক করার সুরক্ষা। কেবল লিজ থাকলেই শিল্ড স্বয়ংক্রিয়ভাবে চালু হয় না; ব্যবহারকারীর Shield সেটিং চালু থাকতে হয়।
2. **Morning Wake-Up Alarm (শুধুই আপনার Android ফোন/ট্যাবলেটে):**
   - Web Desk, Chrome Extension বা Windows কেউই সকালের অ্যালার্ম বাজায় না—এটি কেবল **আপনার Android ডিভাইসে লোকালি** চলে।
   - অ্যালার্ম বাজার সময় অডিওর ৫টি ধাপ আছে:
     - `RINGING` (মূল অ্যালার্ম) → আপনি যদি **Start Light Routine** শুরু করেন তবে `LIGHT_ROUTINE_AMBIENCE` (শান্ত ও মৃদু মিউজিক, ভাইব্রেশন বন্ধ) → ঘর অন্ধকার হয়ে গেলে `DARKNESS_REMINDER` → রুটিন শেষ হলে `COMPLETED` (সব অডিও ও ভাইব্রেশন পুরোপুরি বন্ধ)।
   - ফোন রোটেট করলে বা স্ক্রিন রিক্রিয়েট হলেও যদি আপনি **Silence (Mute)** করে থাকেন, তা আনমিউট হয়ে যায় না। আর Unmute করলে বর্তমান ধাপ অনুযায়ী অডিও চালু হয় (আলো রুটিনের ভেতর থাকলে মৃদু অ্যাম্বিয়েন্সই ফিরে আসে, তীব্র অ্যালার্ম নয়)।
3. **Weekly Plan (সাপ্তাহিক পরিকল্পনা):**
   - একক টপিক যোগ (`+ Topic`) এবং Write/Paste প্ল্যানার এখন **মাল্টি-লাইন (একাধিক লাইন)** সমর্থন করে।
   - সীমা: **Chapter সর্বোচ্চ ৩০০ অক্ষর**, **Topic সর্বোচ্চ ৫০০ অক্ষর** (আর ১১০/১২০ অক্ষরে চুপচাপ লেখা কেটে যায় না!)। সীমা ছাড়িয়ে গেলে বা ফাঁকা রাখলে লাল রঙে স্পষ্ট সতর্কবার্তা ও ক্যারেক্টার কাউন্টার দেখাবে এবং Save বাটন নিষ্ক্রিয় থাকবে।
   - নোট: `StudyLog` ও `FocusLease` সারসংক্ষেপে টপিকের নাম নিরাপদ নিয়ম অনুযায়ী সর্বোচ্চ ১২০ অক্ষর পর্যন্ত সংক্ষেপে দেখানো হয়, কিন্তু আপনার মূল Weekly Plan টপিকের পুরো ৫০০ অক্ষরই অক্ষত থাকে।

---

## অধ্যায় H — আপনার নিজের জন্য সম্পূর্ণ Self-Test Checklist

কোনো পরিবর্তন বা আপডেটের পর এই ৬টি কমান্ড চালিয়ে সব কিছু যাচাই করতে পারেন:

| ধাপ | কী পরীক্ষা করবেন | কমান্ড | কী দেখলে পাস |
|---|---|---|---|
| ১ | Chrome Extension | `node --test integrations/chrome-extension/tests/extension.test.mjs` | `pass 7`, `fail 0` |
| ২ | Chrome JS ও Manifest | `node --check integrations/chrome-extension/core_logic.js && node --check integrations/chrome-extension/background.js && node --check integrations/chrome-extension/popup.js && node --check integrations/chrome-extension/options.js` | কোনো এরর ছাড়া Exit 0 |
| ৩ | NOVA Desk (Web) | `npm --prefix integrations/nova-desk test && npm --prefix integrations/nova-desk run build` | `10 passed`, `built in ...` |
| ৪ | Firestore Rules | `firebase emulators:exec --only firestore --project demo-no-project "node --test firestore.test.js"` | `pass 11`, `fail 0` |
| ৫ | Android Tests | `gradle :app:testDebugUnitTest` | `BUILD SUCCESSFUL` (৫৮টি টেস্ট পাস) |
| ৬ | Windows Script Syntax | `python3 -m py_compile integrations/windows-agent/nova_windows_agent.py` | কোনো এরর ছাড়া Exit 0 |

---

## অধ্যায় I — নিরাপত্তা, গোপনীয়তা ও রক্ষণাবেক্ষণ সতর্কতা

- **কখনো Secrets বা API Key কোডে বা GitHub-এ দেবেন না:** `config.json`, `.env` বা ব্যক্তিগত OAuth Client Secret কখনোই Git-এ কমিট করবেন না। শুধুমাত্র `.env.example` বা `config.example.json` টেমপ্লেট হিসেবে থাকবে।
- **লাইভ ডাটাবেস নিয়ম:** `firestore.rules` পরিবর্তনের আগে সব সময় `firebase emulators:exec` দিয়ে টেস্ট পাস করিয়ে নেবেন।
- **অ্যানোনিমাস বা ভুয়া লগইন নয়:** সব প্ল্যাটফর্মে Google Sign-In ব্যবহার করা বাধ্যতামূলক।
- **Android 14+ অ্যালার্ম:** নতুন ফোনে অ্যাপ ইনস্টল করার পর **Settings → Wake-Up Alarm** কার্ডে গিয়ে দেখে নিন `Exact Alarm` এবং `Full-Screen Alarm` উভয় অনুমতি চালু আছে কিনা।
