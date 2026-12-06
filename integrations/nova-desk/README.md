# NOVA Desk — Responsive Desktop & Laptop Web PWA

Installable React + TypeScript + Tailwind + Firebase Web SDK companion connecting directly to NOVA's canonical Firestore database.

## Setup

1. In [Firebase Console](https://console.firebase.google.com/) inside project `gen-lang-client-0652941312`, click **Add app → Web** (name: `NOVA Desk`).
2. Copy `.env.example` to `.env` and populate `VITE_FIREBASE_API_KEY` and `VITE_FIREBASE_APP_ID`.
   - Ensure `VITE_FIREBASE_DATABASE_ID` remains `ai-studio-android-personal-85f6b1cb-a57e-4f2d-8df0-0b33709c3b31`.
   - In Firebase Authentication → Settings → Authorized domains, add `localhost` and your hosted domain.
3. Install & run:

```bash
npm install
npm test
npm run dev
```

## Production Build

```bash
npm run build
```

## Shared-Computer Security & PWA Behavior

- By default, **Trust this device for offline data** is **OFF**, keeping Firestore in memory-only mode (`memoryLocalCache()`).
- Users on personal laptops can opt into IndexedDB caching from **Settings**.
- The Service Worker (`/sw.js`) caches static app shell assets only—it never caches auth tokens or Firestore user responses.
- Signing out terminates Firestore, clears IndexedDB, wipes `nova_desk_*` storage keys, and sends `PURGE_CACHES` to the Service Worker.
