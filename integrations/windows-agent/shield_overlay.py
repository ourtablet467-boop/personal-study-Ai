"""Reversible, non-blocking Focus Shield warning banner for NOVA Windows Companion.

Design guarantees:
- NEVER kills Windows processes (no taskkill, no TerminateProcess).
- Supports immediate disarm when Focus Shield stops or monitoring pauses.
- Supports 2-minute emergency bypass cleanly without locking the desktop.
- Degrades gracefully in headless/non-Win32 environments for automated verification.
"""

from __future__ import annotations

from dataclasses import dataclass
import sys
import threading
import time
from typing import Optional

BYPASS_DURATION_MS = 120_000


@dataclass
class ShieldBannerState:
    visible: bool = False
    blocked_exe: str = ""
    bypass_until_ms: int = 0
    reason: str = ""


class ShieldOverlayController:
    def __init__(self, enable_gui: bool = True):
        self._enable_gui = enable_gui and (sys.platform == "win32")
        self._lock = threading.RLock()
        self._state = ShieldBannerState()
        self._tk_thread: Optional[threading.Thread] = None

    @property
    def state(self) -> ShieldBannerState:
        with self._lock:
            return ShieldBannerState(
                visible=self._state.visible,
                blocked_exe=self._state.blocked_exe,
                bypass_until_ms=self._state.bypass_until_ms,
                reason=self._state.reason,
            )

    def is_bypass_active(self, now_ms: Optional[int] = None) -> bool:
        ts = now_ms if now_ms is not None else int(time.time() * 1000)
        with self._lock:
            return self._state.bypass_until_ms > ts

    def evaluate(
        self,
        *,
        focus_shield_active: bool,
        monitoring_paused: bool,
        exe_name: Optional[str],
        category: str,
        now_ms: Optional[int] = None,
    ) -> ShieldBannerState:
        ts = now_ms if now_ms is not None else int(time.time() * 1000)
        with self._lock:
            if not focus_shield_active or monitoring_paused:
                self._state.visible = False
                self._state.blocked_exe = ""
                self._state.reason = "disarmed"
                return self.state

            if self._state.bypass_until_ms > ts:
                self._state.visible = False
                self._state.reason = "bypass_active"
                return self.state

            if exe_name and category.upper() == "BLOCKED":
                already_visible = self._state.visible and self._state.blocked_exe == exe_name
                self._state.visible = True
                self._state.blocked_exe = exe_name
                self._state.reason = "blocked_exe"
                if self._enable_gui and not already_visible:
                    self._show_tk_banner(exe_name)
            else:
                self._state.visible = False
                self._state.blocked_exe = ""
                self._state.reason = "clear"

            return self.state

    def trigger_bypass_2min(self, now_ms: Optional[int] = None) -> ShieldBannerState:
        ts = now_ms if now_ms is not None else int(time.time() * 1000)
        with self._lock:
            self._state.bypass_until_ms = ts + BYPASS_DURATION_MS
            self._state.visible = False
            self._state.reason = "bypass_triggered"
            return self.state

    def disarm(self) -> ShieldBannerState:
        with self._lock:
            self._state.visible = False
            self._state.blocked_exe = ""
            self._state.bypass_until_ms = 0
            self._state.reason = "disarmed"
            return self.state

    def _show_tk_banner(self, exe_name: str) -> None:
        if self._tk_thread is not None and self._tk_thread.is_alive():
            return

        def _runner() -> None:
            try:
                import tkinter as tk

                root = tk.Tk()
                root.title("NOVA Focus Shield")
                root.attributes("-topmost", True)
                root.overrideredirect(True)
                root.configure(bg="#1E293B")

                screen_w = root.winfo_screenwidth()
                width, height = 520, 128
                x = max(20, (screen_w - width) // 2)
                root.geometry(f"{width}x{height}+{x}+28")

                lbl = tk.Label(
                    root,
                    text=f"NOVA Focus Shield: '{exe_name}' is blocked during focus.\nStay locked in or choose a reversible action below:",
                    fg="#F8FAFC",
                    bg="#1E293B",
                    font=("Segoe UI", 10, "bold"),
                    pady=8,
                )
                lbl.pack()

                btn_frame = tk.Frame(root, bg="#1E293B")
                btn_frame.pack(pady=4)

                def _close_only() -> None:
                    root.destroy()

                def _bypass() -> None:
                    self.trigger_bypass_2min()
                    root.destroy()

                tk.Button(
                    btn_frame,
                    text="Return to Study",
                    command=_close_only,
                    bg="#16A34A",
                    fg="white",
                    padx=12,
                    pady=4,
                    relief="flat",
                ).pack(side="left", padx=6)

                tk.Button(
                    btn_frame,
                    text="2-Min Emergency Bypass",
                    command=_bypass,
                    bg="#B45309",
                    fg="white",
                    padx=12,
                    pady=4,
                    relief="flat",
                ).pack(side="left", padx=6)

                root.bind("<Escape>", lambda _e: _close_only())

                def _poll_disarm() -> None:
                    if not self.state.visible:
                        root.destroy()
                        return
                    root.after(700, _poll_disarm)

                root.after(700, _poll_disarm)
                root.mainloop()
            except Exception:
                pass

        self._tk_thread = threading.Thread(target=_runner, daemon=True)
        self._tk_thread.start()
