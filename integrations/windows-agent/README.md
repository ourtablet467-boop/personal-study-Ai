# NOVA Windows Companion (`com.nova.local_bridge`)

Private, privacy-first Windows companion for **HP EliteBook G6** synced via the NOVA Chrome Extension MV3 Native Messaging bridge.

## Privacy & Security Guarantees
- Captures **ONLY** the foreground process executable basename (e.g., `code.exe`, `obsidian.exe`, `steam.exe`).
- **NEVER** reads window titles, document names, URLs, keystrokes, clipboard, passwords, or screenshots.
- **ZERO** embedded Firebase tokens, API keys, or secrets in `config.json`. Cloud auth & Firestore uploads happen inside the authenticated NOVA Chrome Extension via `com.nova.local_bridge`.
- **Reversible Focus Shield**: Displays a gentle non-blocking banner with a 2-minute emergency bypass and never kills Windows processes (`taskkill` / `TerminateProcess` are never used).

## Installation on Windows (HP EliteBook G6)
1. Install Python 3.10+ and run:
   ```powershell
   pip install -r requirements.txt
   ```
2. Load `integrations/chrome-extension/` unpacked in `chrome://extensions`, open Extension Options, and copy your Extension ID.
3. Run the per-user PowerShell installer (no Administrator rights needed):
   ```powershell
   powershell -ExecutionPolicy Bypass -File .\install_nova_companion.ps1 -ExtensionId "<YOUR_CHROME_EXTENSION_ID>"
   ```
   (Optional: pass `-EnableAutoStart` if you explicitly want Windows startup autostart in `HKCU\Software\Microsoft\Windows\CurrentVersion\Run`.)
4. Open Extension Options and click **Sync & Test Windows Bridge** to confirm the handshake.

## Automated Tests (Local / CI)
```bash
python3 -m unittest discover -s integrations/windows-agent/tests -p "test_*.py" -v
```
