# Sprout NOVA Windows Companion Agent

Desktop companion script for Windows PCs that logs active foreground process category durations (`STUDY`, `PRODUCTIVE`, `NEUTRAL`, `DISTRACTION`, `BLOCKED`) to `users/{userId}/activityEvents`.

## Privacy Boundaries
- Reads **only** foreground executable name via Win32 `GetForegroundWindow` + `GetWindowThreadProcessId`.
- Never records keystrokes, clipboard, passwords, or screenshots.
- Never embeds Gemini API keys.

## Setup
1. Install Python 3.10+ on Windows.
2. `pip install -r requirements.txt`
3. Copy `config.example.json` to `config.json` (git-ignored) and fill in your Firebase IDs and Auth token.
4. Run `python nova_windows_agent.py config.json`.
