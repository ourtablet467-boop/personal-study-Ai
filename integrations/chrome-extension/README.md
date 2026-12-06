# NOVA Browser Companion (Chrome / Edge Manifest V3)

Tracks active focused tab hostnames, enforces declarative main-frame Focus Shield rules, and acts as the authenticated cloud relay for the Windows Companion (`com.nova.local_bridge`).

## Privacy & Architecture Guarantees
- Inspects **only** the focused window's active tab hostname (`new URL(tab.url).hostname`) and duration.
- **No content scripts**, **no `<all_urls>` script injection**, **no DOM/text scraping**, **no keystrokes**.
- **YouTube (`youtube.com`) is NOT blocked by default** so educational lectures remain accessible; only explicitly added or configured distraction sites are shielded.
- Targets canonical project `gen-lang-client-0652941312` and database `ai-studio-android-personal-85f6b1cb-a57e-4f2d-8df0-0b33709c3b31`.
- Never asks for manual UID or short-lived ID token copy-pasting: authenticates via Google OAuth (`chrome.identity.launchWebAuthFlow`) + automatic Firebase refresh tokens.

## Load Unpacked & Setup
1. Open `chrome://extensions` (or `edge://extensions`), enable **Developer mode**, click **Load unpacked**, and select `integrations/chrome-extension/`.
2. Open **Extension Options**, copy the shown Chromium Redirect URI (`https://<extension-id>.chromiumapp.org/`) into an OAuth Web Client ID in Google Cloud Console (`gen-lang-client-0652941312`).
3. Enter your Firebase Web API Key and OAuth Client ID once under **One-Time Firebase Web Key & OAuth Client Setup**, then click **Sign In with Google**.
4. Optional Windows Companion relay: run `integrations/windows-agent/install_nova_companion.ps1` with your extension ID so `com.nova.local_bridge` syncs Windows desktop telemetry securely.

## Tests
```bash
node --test integrations/chrome-extension/tests/extension.test.mjs
```
