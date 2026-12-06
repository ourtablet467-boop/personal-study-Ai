"""NOVA Windows Companion Daemon & Chrome Native Messaging Host.

Monitors ONLY the active foreground executable name (no window titles, no keystrokes,
no screenshots), aggregates daily category buckets in a crash-safe SQLite WAL queue
scoped strictly per Firebase userId, exposes Chrome Native Messaging (com.nova.local_bridge),
and optionally shows system tray controls + reversible Focus Shield warnings.
"""

from __future__ import annotations

import argparse
from pathlib import Path
import sys
import threading
import time
from typing import Dict

from config_schema import (
    AGENT_VERSION,
    default_config_path,
    default_data_dir,
    default_db_path,
    load_config,
)
from native_host import run_native_host_stdio
from queue_store import QueueStore
from shield_overlay import ShieldOverlayController
from tray_ui import TrayController
from win32_monitor import ActivityMonitor


def run_daemon(
    cfg: Dict,
    store: QueueStore,
    *,
    with_tray: bool = True,
    with_overlay: bool = True,
    once: bool = False,
) -> int:
    stop_event = threading.Event()
    overlay = ShieldOverlayController(enable_gui=with_overlay)
    tray = TrayController(
        store=store,
        desk_url=cfg.get("desk_url", "http://localhost:5173"),
        on_quit=stop_event.set,
    )
    if with_tray and not once:
        tray.start_tray_async()

    monitor = ActivityMonitor(
        store=store,
        device_id=cfg["device_id"],
        poll_interval_seconds=cfg["poll_interval_seconds"],
        idle_threshold_seconds=cfg["idle_threshold_seconds"],
        custom_rules=cfg.get("rules", {}),
    )

    poll_sec = int(cfg["poll_interval_seconds"])
    print(f"NOVA Windows Companion v{AGENT_VERSION} active (device={cfg['device_id']}).")

    try:
        while not stop_event.is_set():
            outcome = monitor.sample_once()
            policy = store.get_policy()
            overlay.evaluate(
                focus_shield_active=bool(policy.get("focusShieldActive", False)),
                monitoring_paused=store.is_monitoring_paused(),
                exe_name=outcome.exe_name,
                category=outcome.category,
            )
            if once:
                break
            stop_event.wait(timeout=poll_sec)
    except KeyboardInterrupt:
        pass
    finally:
        overlay.disarm()
        tray.quit()
        store.close()
    return 0


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description="NOVA Windows Companion")
    parser.add_argument("--config", type=Path, default=default_config_path(), help="Path to config.json")
    parser.add_argument("--data-dir", type=Path, default=None, help="Override local data directory")
    parser.add_argument(
        "--native-host",
        action="store_true",
        help="Run as Chrome Native Messaging stdio host (com.nova.local_bridge)",
    )
    parser.add_argument("--headless", action="store_true", help="Disable system tray and Tk banner")
    parser.add_argument("--once", action="store_true", help="Run a single sample cycle and exit")
    args, _unknown = parser.parse_known_args(argv)

    # Note: Chrome passes the calling chrome-extension://<id>/ origin as an extra argv item
    cfg = load_config(args.config)
    data_dir = args.data_dir or Path(cfg.get("data_dir") or default_data_dir())
    store = QueueStore(default_db_path(data_dir))

    if args.native_host:
        try:
            run_native_host_stdio(store, cfg)
        finally:
            store.close()
        return 0

    if sys.platform != "win32" and not args.once:
        print(
            "NOVA Windows Companion Win32 foreground telemetry requires Windows. "
            "Use --native-host or run tests via python3 -m unittest."
        )
        store.close()
        return 0

    return run_daemon(
        cfg,
        store,
        with_tray=not args.headless,
        with_overlay=not args.headless,
        once=args.once,
    )


if __name__ == "__main__":
    raise SystemExit(main())
