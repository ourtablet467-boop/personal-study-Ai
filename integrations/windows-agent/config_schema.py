"""Configuration schema, canonical IDs, and path defaults for NOVA Windows Companion."""

from __future__ import annotations

import json
import os
from pathlib import Path
from typing import Any, Dict

AGENT_VERSION = "1.2.0"
NATIVE_HOST_NAME = "com.nova.local_bridge"
FIREBASE_PROJECT_ID = "gen-lang-client-0652941312"
FIRESTORE_DATABASE_ID = "ai-studio-android-personal-85f6b1cb-a57e-4f2d-8df0-0b33709c3b31"
DEFAULT_DESK_URL = "http://localhost:5173"

DEFAULT_RULES: Dict[str, str] = {
    "obsidian.exe": "STUDY",
    "anki.exe": "STUDY",
    "notion.exe": "PRODUCTIVE",
    "code.exe": "PRODUCTIVE",
    "winword.exe": "PRODUCTIVE",
    "acrobat.exe": "STUDY",
    "msedge.exe": "NEUTRAL",
    "chrome.exe": "NEUTRAL",
    "steam.exe": "BLOCKED",
    "epicgameslauncher.exe": "BLOCKED",
    "discord.exe": "DISTRACTION",
    "spotify.exe": "NEUTRAL",
}


def default_data_dir() -> Path:
    local_app_data = os.environ.get("LOCALAPPDATA", "").strip()
    if local_app_data:
        return Path(local_app_data) / "NOVA"
    return Path.home() / ".local" / "share" / "nova"


def default_config_path(data_dir: Path | None = None) -> Path:
    base = data_dir or default_data_dir()
    return base / "config.json"


def default_db_path(data_dir: Path | None = None) -> Path:
    base = data_dir or default_data_dir()
    return base / "nova_companion.db"


def sanitize_config(raw: Dict[str, Any] | None) -> Dict[str, Any]:
    src = dict(raw or {})
    data_dir = str(src.get("data_dir") or default_data_dir())
    device_id = str(src.get("device_id") or "windows_pc_01").strip()[:80] or "windows_pc_01"
    device_name = str(src.get("device_name") or "HP EliteBook G6").strip()[:80] or "HP EliteBook G6"
    desk_url = str(src.get("desk_url") or DEFAULT_DESK_URL).strip()[:256] or DEFAULT_DESK_URL

    poll_sec = int(src.get("poll_interval_seconds", 5))
    poll_sec = max(2, min(60, poll_sec))

    idle_sec = int(src.get("idle_threshold_seconds", 180))
    idle_sec = max(30, min(900, idle_sec))

    sync_sec = int(src.get("sync_interval_seconds", 180))
    sync_sec = max(30, min(1800, sync_sec))

    raw_rules = src.get("rules") if isinstance(src.get("rules"), dict) else {}
    clean_rules: Dict[str, str] = {}
    allowed_cats = {"STUDY", "PRODUCTIVE", "NEUTRAL", "DISTRACTION", "BLOCKED"}
    for exe, cat in raw_rules.items():
        exe_clean = str(exe).strip().lower()[:80]
        cat_clean = str(cat).strip().upper()
        if exe_clean and cat_clean in allowed_cats:
            clean_rules[exe_clean] = cat_clean

    # Security rule: never store raw long-lived refresh tokens or secrets in config.json
    return {
        "agent_version": AGENT_VERSION,
        "firebase_project_id": FIREBASE_PROJECT_ID,
        "firestore_database_id": FIRESTORE_DATABASE_ID,
        "device_id": device_id,
        "device_name": device_name,
        "data_dir": data_dir,
        "desk_url": desk_url,
        "monitoring_enabled": bool(src.get("monitoring_enabled", True)),
        "focus_shield_active": bool(src.get("focus_shield_active", False)),
        "poll_interval_seconds": poll_sec,
        "idle_threshold_seconds": idle_sec,
        "sync_interval_seconds": sync_sec,
        "rules": clean_rules,
    }


def load_config(path: Path | None = None) -> Dict[str, Any]:
    target = path or default_config_path()
    if not target.exists():
        return sanitize_config({})
    try:
        with target.open("r", encoding="utf-8") as fh:
            data = json.load(fh)
        if not isinstance(data, dict):
            return sanitize_config({})
        return sanitize_config(data)
    except Exception:
        return sanitize_config({})


def save_config(path: Path, cfg: Dict[str, Any]) -> Dict[str, Any]:
    clean = sanitize_config(cfg)
    path.parent.mkdir(parents=True, exist_ok=True)
    tmp = path.with_suffix(".tmp")
    with tmp.open("w", encoding="utf-8") as fh:
        json.dump(clean, fh, indent=2)
    tmp.replace(path)
    return clean
