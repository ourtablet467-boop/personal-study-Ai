"""System tray controller & opt-in HKCU Windows autostart helper for NOVA Windows Companion."""

from __future__ import annotations

from dataclasses import dataclass
import sys
import threading
import time
from typing import Callable, Optional
import webbrowser

from config_schema import DEFAULT_DESK_URL
from queue_store import QueueStore


@dataclass
class TraySnapshot:
    monitoring_paused: bool
    focus_shield_active: bool
    queue_depth: int
    active_user_id: str
    last_sync_at_ms: int
    desk_url: str


def set_windows_autostart(enabled: bool, command: str) -> tuple[bool, str]:
    """Configures opt-in Windows HKCU Run registry entry ONLY when explicitly requested."""
    if sys.platform != "win32":
        return False, "Autostart registry key is only applicable on Windows."
    try:
        import winreg  # type: ignore

        key_path = r"Software\Microsoft\Windows\CurrentVersion\Run"
        value_name = "NOVACompanion"
        with winreg.OpenKey(winreg.HKEY_CURRENT_USER, key_path, 0, winreg.KEY_SET_VALUE) as key:
            if enabled:
                winreg.SetValueEx(key, value_name, 0, winreg.REG_SZ, command)
                return True, "Enabled HKCU Run autostart."
            else:
                try:
                    winreg.DeleteValue(key, value_name)
                except FileNotFoundError:
                    pass
                return True, "Removed HKCU Run autostart."
    except Exception as err:
        return False, f"Failed updating autostart: {err}"


class TrayController:
    def __init__(
        self,
        store: QueueStore,
        desk_url: str = DEFAULT_DESK_URL,
        on_quit: Optional[Callable[[], None]] = None,
    ):
        self.store = store
        self.desk_url = desk_url
        self._on_quit = on_quit
        self._icon = None
        self._thread: Optional[threading.Thread] = None

    def get_snapshot(self) -> TraySnapshot:
        uid = self.store.get_active_user_id()
        policy = self.store.get_policy()
        last_sync_raw = self.store.get_state("last_sync_at_ms", "0")
        try:
            last_sync = int(last_sync_raw)
        except ValueError:
            last_sync = 0
        return TraySnapshot(
            monitoring_paused=self.store.is_monitoring_paused(),
            focus_shield_active=bool(policy.get("focusShieldActive", False)),
            queue_depth=self.store.count_pending(uid) if uid else 0,
            active_user_id=uid,
            last_sync_at_ms=last_sync,
            desk_url=self.desk_url,
        )

    def toggle_pause(self) -> bool:
        next_paused = not self.store.is_monitoring_paused()
        self.store.set_monitoring_paused(next_paused)
        return next_paused

    def open_nova_desk(self) -> bool:
        return bool(webbrowser.open(self.desk_url))

    def quit(self) -> None:
        if self._icon is not None:
            try:
                self._icon.stop()
            except Exception:
                pass
        if self._on_quit:
            self._on_quit()

    def start_tray_async(self) -> bool:
        if sys.platform != "win32":
            return False
        try:
            import pystray
            from PIL import Image, ImageDraw
        except ImportError:
            return False

        def _make_icon() -> "Image.Image":
            img = Image.new("RGBA", (64, 64), (16, 185, 129, 255))
            draw = ImageDraw.Draw(img)
            draw.ellipse((10, 10, 54, 54), fill=(15, 23, 42, 255))
            draw.text((22, 22), "N", fill=(110, 231, 183, 255))
            return img

        def _status_text(_item) -> str:
            snap = self.get_snapshot()
            state = "Paused" if snap.monitoring_paused else "Monitoring"
            shield = "Shield ON" if snap.focus_shield_active else "Shield OFF"
            return f"NOVA: {state} | {shield} | Queue: {snap.queue_depth}"

        def _pause_label(_item) -> str:
            return "Resume Monitoring" if self.store.is_monitoring_paused() else "Pause Monitoring"

        menu = pystray.Menu(
            pystray.MenuItem(_status_text, lambda: None, enabled=False),
            pystray.MenuItem(_pause_label, lambda: self.toggle_pause()),
            pystray.MenuItem("Open NOVA Desk", lambda: self.open_nova_desk()),
            pystray.MenuItem("Quit Companion", lambda: self.quit()),
        )
        icon = pystray.Icon("nova_companion", _make_icon(), "NOVA Windows Companion", menu)
        self._icon = icon
        self._thread = threading.Thread(target=icon.run, daemon=True)
        self._thread.start()
        return True
