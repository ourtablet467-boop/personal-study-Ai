# Sprout NOVA Browser Extension (Manifest V3)

Tracks active domain focus/distraction durations locally in `chrome.storage.local` and optionally syncs daily domain summaries to the shared `users/{userId}/activityEvents` Firestore collection.

## Privacy & Security Guarantees
- Inspects **only** the active tab hostname (`new URL(tab.url).hostname`) and active focus duration.
- **No content scripts**, **no DOM/text scraping**, **no keystroke or password capture**.
- **No Gemini API key** is embedded anywhere in the extension.

## Load Unpacked in Chrome / Edge
1. Open `chrome://extensions` and enable **Developer mode**.
2. Click **Load unpacked** and select `integrations/chrome-extension/`.
3. Open **Extension Options**, enter your Firebase Project ID, Firestore Database ID, User UID, and a short-lived Auth ID Token, then click **Save Local Settings**.
4. Use the toolbar popup to arm **Focus Shield**, pause/resume tracking, or manually sync summaries.
