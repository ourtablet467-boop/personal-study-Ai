# NOVA Windows Companion Agent

> **Current Status (Part 4.1):** **Baseline Win32 Polling Script Only — Part 4.2 Not Yet Implemented.**
> This directory currently provides the minimal `nova_windows_agent.py` baseline script. Production desktop companion components reserved for **Part 4.2** (requiring a Windows machine for implementation and runtime validation) are **NOT** present yet:
> - Local SQLite offline event queue & retry worker
> - Chrome Native Messaging host (`com.nova.local_bridge`)
> - Windows system tray UI & Focus Shield overlay
> - `install_nova_companion.ps1` installer script
> - PyInstaller packaging spec / `.exe` build artifacts
> - Windows-specific automated runtime tests

## What Currently Exists
- `nova_windows_agent.py`: Baseline Python script that polls Windows foreground process executable names via `pywin32` (`GetForegroundWindow` + `GetWindowThreadProcessId`), classifies them (`STUDY`, `PRODUCTIVE`, `NEUTRAL`, `DISTRACTION`, `BLOCKED`), and posts `ActivityEvent` documents to Firestore.
- `requirements.txt`: Python dependencies (`pywin32`, `psutil`, `requests`).
- `config.example.json`: Template configuration file (copy to `config.json`, which is ignored by git).

## Privacy Boundaries
- Reads **only** the foreground executable `.exe` filename and idle duration.
- Never records window titles, keystrokes, clipboard contents, passwords, or screenshots.
- Never embeds Gemini API keys.
- Overlapping Chrome browser intervals (`chrome.exe`, `msedge.exe`, `brave.exe`, etc.) are automatically subtracted in analytics when the NOVA Chrome Extension reports domain activity for that time window.

## Linux Container Verification Limit
Because this development environment runs on Linux, Windows Win32 APIs (`pywin32`) cannot execute here. Only Python bytecode syntax verification runs in this environment:
```bash
python3 -m py_compile integrations/windows-agent/nova_windows_agent.py
```

## Baseline Setup (Windows 10/11)
1. Install Python 3.10+ on Windows.
2. `pip install -r requirements.txt`
3. Copy `config.example.json` to `config.json` (keep `config.json` local; never commit secrets) and fill in your Firebase IDs and user Auth token.
4. Run `python nova_windows_agent.py config.json`.
