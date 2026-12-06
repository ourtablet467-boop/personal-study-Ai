# NOVA Windows Companion (`com.nova.local_bridge`)

Private, privacy-first Windows companion for **HP EliteBook G6** synced via the NOVA Chrome Extension MV3 Native Messaging bridge.

## Privacy & Security Guarantees
- Captures **ONLY** the foreground process executable basename (e.g., `code.exe`, `obsidian.exe`, `steam.exe`).
- **NEVER** reads window titles, document names, URLs, keystrokes, clipboard, passwords, or screenshots.
- **ZERO** embedded Firebase tokens, API keys, or secrets in `config.json`. Cloud auth & Firestore uploads happen inside the authenticated NOVA Chrome Extension via `com.nova.local_bridge`.
- **Reversible Focus Shield**: Displays a gentle non-blocking banner with a 2-minute emergency bypass and never kills Windows processes (`taskkill` / `TerminateProcess` are never used).

## Production Standalone Packaging & Installation on HP EliteBook G6
1. Install Python 3.10+ and build dependencies:
   ```powershell
   pip install pyinstaller -r requirements.txt
   ```
2. Build the two signed/hashed standalone executables (`nova_windows_agent.exe` + `nova_native_host.exe`):
   ```powershell
   powershell -ExecutionPolicy Bypass -File .\build_windows_release.ps1
   ```
   This outputs `dist\nova_windows_agent.exe`, `dist\nova_native_host.exe` (`console=True` binary stdio bridge with zero `.cmd` wrappers), and `dist\SHA256SUMS.txt`.
3. Load `integrations/chrome-extension/` unpacked in `chrome://extensions`, copy your 32-character Extension ID (`[a-p]{32}`).
4. Run the non-admin per-user installer:
   ```powershell
   powershell -ExecutionPolicy Bypass -File .\install_nova_companion.ps1 -ExtensionId "<YOUR_CHROME_EXTENSION_ID>"
   ```
   - Installs executables into `%LOCALAPPDATA%\NOVA\`
   - Preserves existing `%LOCALAPPDATA%\NOVA\nova_companion.db` and `config.json` across upgrades
   - Registers `HKCU\Software\Google\Chrome\NativeMessagingHosts\com.nova.local_bridge` and `HKCU\Software\Microsoft\Edge\NativeMessagingHosts\com.nova.local_bridge` pointing to `nova_native_host.exe`
   - Pass `-EnableAutoStart` only if you want `HKCU\Software\Microsoft\Windows\CurrentVersion\Run` autostart.
5. Uninstall cleanly anytime:
   ```powershell
   powershell -ExecutionPolicy Bypass -File .\uninstall_nova_companion.ps1
   ```
   Pass `-PurgeData` only if you also want to erase `nova_companion.db` and `config.json`.

## Automated Tests (Local / CI)
```bash
python3 -m unittest discover -s integrations/windows-agent/tests -p "test_*.py" -v
python3 -m py_compile integrations/windows-agent/*.py
```
