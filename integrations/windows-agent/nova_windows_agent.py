"""Sprout NOVA Windows Companion Agent.

Monitors ONLY the active foreground executable name (no screenshots, no keylogging,
no window text capture) on Windows, aggregates daily category durations locally,
and syncs ActivityEvent documents matching the Sprout Firestore schema.
"""

from __future__ import annotations

import ctypes
from dataclasses import dataclass
from datetime import datetime, timezone
import json
import os
from pathlib import Path
import sys
import time
from typing import Dict, Optional

import psutil
import requests

SAFE_EXECUTABLES = {
    "explorer.exe",
    "shellexperiencehost.exe",
    "searchhost.exe",
    "taskmgr.exe",
    "lockapp.exe",
    "systemsettings.exe",
}

DEFAULT_CATEGORIES = {
    "obsidian.exe": "STUDY",
    "anki.exe": "STUDY",
    "notion.exe": "PRODUCTIVE",
    "code.exe": "PRODUCTIVE",
    "winword.exe": "PRODUCTIVE",
    "steam.exe": "BLOCKED",
    "discord.exe": "DISTRACTION",
    "spotify.exe": "NEUTRAL",
}


@dataclass
class AppBucket:
    app_id: str
    category: str
    duration_seconds: int = 0
    started_at_ms: int = 0
    ended_at_ms: int = 0


def get_foreground_executable() -> Optional[str]:
    if sys.platform != "win32":
        return None
    try:
        user32 = ctypes.windll.user32
        hwnd = user32.GetForegroundWindow()
        if not hwnd:
            return None
        pid = ctypes.c_ulong()
        user32.GetWindowThreadProcessId(hwnd, ctypes.byref(pid))
        if not pid.value:
            return None
        proc = psutil.Process(pid.value)
        return proc.name().lower()
    except Exception:
        return None


def classify_executable(exe_name: str, custom_rules: Dict[str, str]) -> str:
    lower = exe_name.lower()
    if lower in custom_rules:
        return custom_rules[lower].upper()
    return DEFAULT_CATEGORIES.get(lower, "NEUTRAL")


def today_date_key() -> str:
    return datetime.now().strftime("%Y-%m-%d")


def sync_buckets_to_firestore(cfg: dict, buckets: Dict[str, AppBucket]) -> int:
    project_id = cfg.get("firebase_project_id", "").strip()
    db_id = cfg.get("firestore_database_id", "").strip()
    user_id = cfg.get("user_id", "").strip()
    token = cfg.get("firebase_id_token", "").strip()
    device_id = cfg.get("device_id", "windows_pc_01").strip()

    if not all([project_id, db_id, user_id, token]) or "YOUR_" in token:
        return 0

    date_key = today_date_key()
    base = (
        f"https://firestore.googleapis.com/v1/projects/{project_id}"
        f"/databases/{db_id}/documents"
    )
    now_iso = datetime.now(timezone.utc).isoformat().replace("+00:00", "Z")
    synced = 0

    for app_id, bucket in list(buckets.items()):
        if bucket.duration_seconds < 10:
            continue
        safe_app = "".join(ch if ch.isalnum() or ch in "_.-" else "_" for ch in app_id)[:64]
        doc_id = f"{device_id}_{date_key}_{safe_app}"[:120]
        url = f"{base}/users/{user_id}/activityEvents/{doc_id}"
        payload = {
            "fields": {
                "userId": {"stringValue": user_id},
                "deviceId": {"stringValue": device_id},
                "platform": {"stringValue": "WINDOWS"},
                "applicationIdentifier": {"stringValue": app_id},
                "domain": {"stringValue": ""},
                "activityCategory": {"stringValue": bucket.category},
                "dateKey": {"stringValue": date_key},
                "startedAt": {"integerValue": str(bucket.started_at_ms)},
                "endedAt": {"integerValue": str(bucket.ended_at_ms)},
                "durationSeconds": {"integerValue": str(bucket.duration_seconds)},
                "eventSource": {"stringValue": "WINDOWS_AGENT"},
                "sessionId": {"stringValue": ""},
                "syncTimestamp": {"timestampValue": now_iso},
                "createdAt": {"timestampValue": now_iso},
                "updatedAt": {"timestampValue": now_iso},
            }
        }
        try:
            resp = requests.patch(
                url,
                headers={"Authorization": f"Bearer {token}"},
                json=payload,
                timeout=10,
            )
            if resp.ok:
                synced += 1
        except requests.RequestException:
            pass
    return synced


def run_agent(config_path: Path) -> None:
    if not config_path.exists():
        print(f"Missing {config_path}. Copy config.example.json to config.json first.")
        return

    with config_path.open("r", encoding="utf-8") as fh:
        cfg = json.load(fh)

    if sys.platform != "win32":
        print("NOVA Windows Agent requires Windows (win32) for GetForegroundWindow telemetry.")
        return

    poll_sec = max(2, int(cfg.get("poll_interval_seconds", 5)))
    sync_sec = max(30, int(cfg.get("sync_interval_seconds", 300)))
    rules = {k.lower(): v for k, v in cfg.get("rules", {}).items()}
    paused = not bool(cfg.get("monitoring_enabled", True))
    shield_active = bool(cfg.get("focus_shield_active", False))

    buckets: Dict[str, AppBucket] = {}
    current_date = today_date_key()
    last_sync_ts = time.time()
    bypass_until_ts = 0.0

    print("NOVA Windows Agent started. Commands: Ctrl+C to stop safely.")
    while True:
        try:
            now_date = today_date_key()
            if now_date != current_date:
                buckets.clear()
                current_date = now_date

            if not paused:
                exe = get_foreground_executable()
                if exe and exe not in SAFE_EXECUTABLES:
                    now_ms = int(time.time() * 1000)
                    cat = classify_executable(exe, rules)
                    bucket = buckets.get(exe)
                    if bucket is None:
                        bucket = AppBucket(
                            app_id=exe,
                            category=cat,
                            started_at_ms=now_ms,
                            ended_at_ms=now_ms,
                        )
                        buckets[exe] = bucket
                    bucket.duration_seconds += poll_sec
                    bucket.ended_at_ms = now_ms
                    bucket.category = cat

                    if shield_active and cat == "BLOCKED" and time.time() >= bypass_until_ts:
                        print(f"[NOVA Focus Shield] {exe} is blocked during active focus! Return to study.")

            if time.time() - last_sync_ts >= sync_sec:
                count = sync_buckets_to_firestore(cfg, buckets)
                print(f"[NOVA Sync] Synced {count} Windows app summaries.")
                last_sync_ts = time.time()

            time.sleep(poll_sec)
        except KeyboardInterrupt:
            print("Stopping NOVA Windows Agent cleanly and flushing final batch...")
            sync_buckets_to_firestore(cfg, buckets)
            break


if __name__ == "__main__":
    cfg_file = Path(sys.argv[1]) if len(sys.argv) > 1 else Path("config.json")
    run_agent(cfg_file)
