"""Privacy-first Win32 foreground executable & idle/lock sampler for NOVA Windows Companion.

Privacy Guarantee:
- Reads ONLY the foreground process executable basename (e.g. 'code.exe', 'obsidian.exe').
- NEVER captures window titles, URLs, DOM content, keystrokes, clipboard, or screenshots.
"""

from __future__ import annotations

import ctypes
from dataclasses import dataclass
from datetime import datetime
import sys
import time
from typing import Callable, Dict, Optional

try:
    import psutil  # type: ignore
except ImportError:
    psutil = None  # type: ignore

from config_schema import DEFAULT_RULES
from queue_store import QueueStore

SAFE_SYSTEM_EXECUTABLES = {
    "explorer.exe",
    "shellexperiencehost.exe",
    "searchhost.exe",
    "searchapp.exe",
    "startmenuexperiencehost.exe",
    "taskmgr.exe",
    "lockapp.exe",
    "logonui.exe",
    "systemsettings.exe",
    "applicationframehost.exe",
}


class _LASTINPUTINFO(ctypes.Structure):
    _fields_ = [("cbSize", ctypes.c_uint), ("dwTime", ctypes.c_uint)]


def _process_basename_win32(pid_value: int) -> Optional[str]:
    if psutil is not None:
        return psutil.Process(pid_value).name().lower()
    # Stdlib ctypes fallback via QueryFullProcessImageNameW (PROCESS_QUERY_LIMITED_INFORMATION = 0x1000)
    kernel32 = ctypes.windll.kernel32
    handle = kernel32.OpenProcess(0x1000, False, pid_value)
    if not handle:
        return None
    try:
        buf_len = ctypes.c_uint(512)
        buf = ctypes.create_unicode_buffer(512)
        if kernel32.QueryFullProcessImageNameW(handle, 0, buf, ctypes.byref(buf_len)):
            path = buf.value.replace("/", "\\")
            return path.rsplit("\\", 1)[-1].lower()
        return None
    finally:
        kernel32.CloseHandle(handle)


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
        return _process_basename_win32(int(pid.value))
    except Exception:
        return None


def get_idle_seconds() -> float:
    if sys.platform != "win32":
        return 0.0
    try:
        user32 = ctypes.windll.user32
        kernel32 = ctypes.windll.kernel32
        lii = _LASTINPUTINFO()
        lii.cbSize = ctypes.sizeof(_LASTINPUTINFO)
        if not user32.GetLastInputInfo(ctypes.byref(lii)):
            return 0.0
        tick_ms = int(kernel32.GetTickCount64())
        # dwTime wraps 32-bit; compare masked modulo 2^32 safely
        elapsed_ms = (tick_ms & 0xFFFFFFFF) - int(lii.dwTime)
        if elapsed_ms < 0:
            elapsed_ms += 0x100000000
        return max(0.0, elapsed_ms / 1000.0)
    except Exception:
        return 0.0


def is_workstation_locked() -> bool:
    if sys.platform != "win32":
        return False
    try:
        user32 = ctypes.windll.user32
        # OpenInputDesktop returns NULL/0 when the secure desktop (Lock / UAC) is active
        h_desktop = user32.OpenInputDesktop(0, False, 0x0001)
        if not h_desktop:
            return True
        user32.CloseDesktop(h_desktop)
        exe = get_foreground_executable()
        if exe in ("lockapp.exe", "logonui.exe"):
            return True
        return False
    except Exception:
        return False


def classify_executable(exe_name: str, custom_rules: Dict[str, str] | None = None) -> str:
    lower = (exe_name or "").strip().lower()
    if custom_rules:
        if lower in custom_rules:
            return str(custom_rules[lower]).upper()
    return DEFAULT_RULES.get(lower, "NEUTRAL")


@dataclass
class SampleOutcome:
    recorded: bool
    exe_name: Optional[str] = None
    category: str = "NEUTRAL"
    blocked_detected: bool = False
    reason: str = ""


class ActivityMonitor:
    def __init__(
        self,
        store: QueueStore,
        device_id: str,
        poll_interval_seconds: int = 5,
        idle_threshold_seconds: int = 180,
        custom_rules: Optional[Dict[str, str]] = None,
        foreground_fn: Callable[[], Optional[str]] = get_foreground_executable,
        idle_fn: Callable[[], float] = get_idle_seconds,
        locked_fn: Callable[[], bool] = is_workstation_locked,
    ):
        self.store = store
        self.device_id = device_id
        self.poll_interval_seconds = max(2, int(poll_interval_seconds))
        self.idle_threshold_seconds = max(30, int(idle_threshold_seconds))
        self.custom_rules = {k.lower(): v.upper() for k, v in (custom_rules or {}).items()}
        self._foreground_fn = foreground_fn
        self._idle_fn = idle_fn
        self._locked_fn = locked_fn
        self._last_sample_ms: Optional[int] = None

    def sample_once(
        self,
        now_ms: Optional[int] = None,
        date_key: Optional[str] = None,
    ) -> SampleOutcome:
        ts = now_ms if now_ms is not None else int(time.time() * 1000)
        dkey = date_key or datetime.now().strftime("%Y-%m-%d")

        if self.store.is_monitoring_paused():
            self._last_sample_ms = ts
            return SampleOutcome(recorded=False, reason="paused")

        active_uid = self.store.get_active_user_id()
        if not active_uid:
            self._last_sample_ms = ts
            return SampleOutcome(recorded=False, reason="signed_out")

        if self._locked_fn():
            self._last_sample_ms = ts
            return SampleOutcome(recorded=False, reason="locked")

        if self._idle_fn() >= self.idle_threshold_seconds:
            self._last_sample_ms = ts
            return SampleOutcome(recorded=False, reason="idle")

        exe = self._foreground_fn()
        if not exe:
            self._last_sample_ms = ts
            return SampleOutcome(recorded=False, reason="no_foreground")

        clean_exe = exe.strip().lower()
        if clean_exe in SAFE_SYSTEM_EXECUTABLES:
            self._last_sample_ms = ts
            return SampleOutcome(recorded=False, exe_name=clean_exe, reason="system_ui")

        # Merge rules from cloud policy cache + static config
        policy = self.store.get_policy()
        merged_rules = dict(self.custom_rules)
        policy_rules = policy.get("rules")
        if isinstance(policy_rules, dict):
            for k, v in policy_rules.items():
                merged_rules[str(k).strip().lower()] = str(v).strip().upper()

        category = classify_executable(clean_exe, merged_rules)

        # Compute elapsed safely; cap delta so PC sleep gaps never inflate study/usage time
        if self._last_sample_ms is not None and ts > self._last_sample_ms:
            raw_delta = max(1, (ts - self._last_sample_ms) // 1000)
            delta_sec = min(self.poll_interval_seconds * 2, int(raw_delta))
        else:
            delta_sec = self.poll_interval_seconds
        self._last_sample_ms = ts

        started_at = max(0, ts - delta_sec * 1000)
        self.store.upsert_activity_bucket(
            user_id=active_uid,
            device_id=self.device_id,
            application_identifier=clean_exe,
            activity_category=category,
            date_key=dkey,
            started_at=started_at,
            ended_at=ts,
            delta_seconds=delta_sec,
            now_ms=ts,
        )

        shield_active = bool(policy.get("focusShieldActive", False))
        blocked_detected = shield_active and category == "BLOCKED"
        return SampleOutcome(
            recorded=True,
            exe_name=clean_exe,
            category=category,
            blocked_detected=blocked_detected,
            reason="ok",
        )
