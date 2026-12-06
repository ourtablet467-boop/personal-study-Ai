"""Comprehensive unit & integration tests for NOVA Windows Companion (Part 4.2)."""

from __future__ import annotations

import io
import os
from pathlib import Path
import sqlite3
import struct
import sys
import tempfile
import unittest

AGENT_DIR = Path(__file__).resolve().parents[1]
if str(AGENT_DIR) not in sys.path:
    sys.path.insert(0, str(AGENT_DIR))

from config_schema import AGENT_VERSION, load_config, sanitize_config, save_config
from native_host import (
    MAX_NATIVE_MESSAGE_BYTES,
    encode_native_message,
    handle_request,
    read_native_message,
    run_native_host_stdio,
)
from queue_store import QueueStore
from shield_overlay import ShieldOverlayController
from tray_ui import TrayController
from win32_monitor import ActivityMonitor


class WindowsCompanionTestSuite(unittest.TestCase):
    def setUp(self) -> None:
        self.tmp_dir = tempfile.TemporaryDirectory()
        self.tmp_path = Path(self.tmp_dir.name)
        self.db_path = self.tmp_path / "nova_companion.db"
        self.store = QueueStore(self.db_path)

    def tearDown(self) -> None:
        self.store.close()
        self.tmp_dir.cleanup()

    def test_sqlite_wal_isolation_ack_and_retry_backoff(self) -> None:
        # Verify WAL mode is active
        mode = self.store._conn.execute("PRAGMA journal_mode;").fetchone()[0]
        self.assertEqual(str(mode).lower(), "wal")

        # Insert activity for Account A and Account B on same day & exe
        e_a = self.store.upsert_activity_bucket(
            user_id="uid_A",
            device_id="win_hp",
            application_identifier="obsidian.exe",
            activity_category="STUDY",
            date_key="2026-12-06",
            started_at=1000,
            ended_at=6000,
            delta_seconds=5,
            now_ms=6000,
        )
        # Monotonic increment same user/day/app merges cleanly
        e_a2 = self.store.upsert_activity_bucket(
            user_id="uid_A",
            device_id="win_hp",
            application_identifier="obsidian.exe",
            activity_category="STUDY",
            date_key="2026-12-06",
            started_at=6000,
            ended_at=11000,
            delta_seconds=5,
            now_ms=11000,
        )
        self.assertEqual(e_a, e_a2)

        e_b = self.store.upsert_activity_bucket(
            user_id="uid_B",
            device_id="win_hp",
            application_identifier="obsidian.exe",
            activity_category="STUDY",
            date_key="2026-12-06",
            started_at=20000,
            ended_at=25000,
            delta_seconds=5,
            now_ms=25000,
        )
        self.assertNotEqual(e_a, e_b)

        rows_a = self.store.fetch_pending("uid_A", now_ms=12000)
        rows_b = self.store.fetch_pending("uid_B", now_ms=26000)
        self.assertEqual(len(rows_a), 1)
        self.assertEqual(rows_a[0]["durationSeconds"], 10)
        self.assertEqual(len(rows_b), 1)
        self.assertEqual(rows_b[0]["durationSeconds"], 5)

        # Account B cannot ACK/delete Account A's event
        self.assertEqual(self.store.ack_events("uid_B", [e_a]), 0)
        self.assertEqual(self.store.count_pending("uid_A"), 1)

        # Retry failure sets exponential backoff so immediate fetch skips it until backoff passes
        self.store.mark_retry_failed("uid_A", [e_a], now_ms=30_000)
        self.assertEqual(self.store.fetch_pending("uid_A", now_ms=31_000), [])
        self.assertEqual(len(self.store.fetch_pending("uid_A", now_ms=60_000)), 1)

        # Account A ACK removes only Account A's event
        self.assertEqual(self.store.ack_events("uid_A", [e_a]), 1)
        self.assertEqual(self.store.count_pending("uid_A"), 0)
        self.assertEqual(self.store.count_pending("uid_B"), 1)

    def test_backup_and_corrupt_db_recovery(self) -> None:
        self.store.upsert_activity_bucket(
            user_id="uid_backup",
            device_id="win_hp",
            application_identifier="code.exe",
            activity_category="PRODUCTIVE",
            date_key="2026-12-06",
            started_at=1000,
            ended_at=6000,
            delta_seconds=5,
            now_ms=6000,
        )
        backup_file = self.tmp_path / "backup.db"
        self.store.backup_db(backup_file)
        self.assertTrue(backup_file.exists())

        conn = sqlite3.connect(str(backup_file))
        cnt = conn.execute("SELECT COUNT(*) FROM pending_events;").fetchone()[0]
        conn.close()
        self.assertEqual(cnt, 1)

        # Simulate corrupt primary db file -> QueueStore recovers cleanly with .corrupt.*.bak
        self.store.close()
        self.db_path.write_bytes(b"NOT_A_VALID_SQLITE_DB_HEADER_123456789")
        recovered = QueueStore(self.db_path)
        self.assertEqual(recovered.count_pending(), 0)
        corrupt_files = list(self.tmp_path.glob("*.corrupt.*.bak"))
        self.assertEqual(len(corrupt_files), 1)
        recovered.close()
        self.store = QueueStore(self.db_path)

    def test_activity_monitor_respects_pause_lock_idle_signed_out_and_sleep_cap(self) -> None:
        current_exe = ["obsidian.exe"]
        idle_val = [0.0]
        locked_val = [False]

        mon = ActivityMonitor(
            store=self.store,
            device_id="win_hp",
            poll_interval_seconds=5,
            idle_threshold_seconds=180,
            foreground_fn=lambda: current_exe[0],
            idle_fn=lambda: idle_val[0],
            locked_fn=lambda: locked_val[0],
        )

        # Signed out -> never records
        out = mon.sample_once(now_ms=10_000, date_key="2026-12-06")
        self.assertFalse(out.recorded)
        self.assertEqual(out.reason, "signed_out")

        self.store.set_active_user_id("uid_A")

        # Locked workstation -> never records
        locked_val[0] = True
        self.assertEqual(mon.sample_once(now_ms=15_000, date_key="2026-12-06").reason, "locked")
        locked_val[0] = False

        # Idle -> never records
        idle_val[0] = 200.0
        self.assertEqual(mon.sample_once(now_ms=20_000, date_key="2026-12-06").reason, "idle")
        idle_val[0] = 0.0

        # Active obsidian.exe -> records STUDY
        out_ok = mon.sample_once(now_ms=25_000, date_key="2026-12-06")
        self.assertTrue(out_ok.recorded)
        self.assertEqual(out_ok.category, "STUDY")

        # Simulate 2-hour laptop sleep gap -> capped cleanly at 2 * poll_interval (10s), never 7200s!
        out_sleep = mon.sample_once(now_ms=25_000 + 7_200_000, date_key="2026-12-06")
        self.assertTrue(out_sleep.recorded)
        rows = self.store.fetch_pending("uid_A", now_ms=99_999_999)
        self.assertEqual(rows[0]["durationSeconds"], 15)  # 5 + capped 10 = 15s

        # System shell UI ignored
        current_exe[0] = "explorer.exe"
        self.assertEqual(mon.sample_once(now_ms=25_000 + 7_205_000, date_key="2026-12-06").reason, "system_ui")

        # Paused -> ignored
        current_exe[0] = "code.exe"
        self.store.set_monitoring_paused(True)
        self.assertEqual(mon.sample_once(now_ms=25_000 + 7_210_000, date_key="2026-12-06").reason, "paused")

    def test_native_messaging_framing_commands_and_uid_protection(self) -> None:
        cfg = sanitize_config({"device_id": "win_hp", "device_name": "HP EliteBook G6"})
        self.store.upsert_activity_bucket(
            user_id="uid_A",
            device_id="win_hp",
            application_identifier="anki.exe",
            activity_category="STUDY",
            date_key="2026-12-06",
            started_at=1000,
            ended_at=6000,
            delta_seconds=5,
            now_ms=6000,
        )

        # Stdio length-prefixed roundtrip: SET_ACTIVE_USER -> PING -> FETCH_PENDING -> ACK_EVENTS -> UNKNOWN
        requests_seq = [
            {"type": "SET_ACTIVE_USER", "requestId": "r1", "userId": "uid_A"},
            {"type": "PING", "requestId": "r2"},
            {"type": "FETCH_PENDING", "requestId": "r3", "userId": "uid_A", "limit": 10},
            {"type": "PUSH_POLICY", "requestId": "r4", "focusShieldActive": True, "monitoringPaused": False, "rules": {"steam.exe": "BLOCKED"}},
            {"type": "BAD_CMD", "requestId": "r5"},
        ]
        stdin_buf = io.BytesIO(b"".join(encode_native_message(r) for r in requests_seq))
        stdout_buf = io.BytesIO()
        run_native_host_stdio(self.store, cfg, stdin=stdin_buf, stdout=stdout_buf)

        stdout_buf.seek(0)
        responses = []
        while True:
            msg = read_native_message(stdout_buf)
            if msg is None:
                break
            responses.append(msg)

        self.assertEqual(len(responses), 5)
        self.assertTrue(responses[0]["ok"])
        self.assertEqual(responses[1]["type"], "PONG")
        self.assertEqual(responses[1]["agentVersion"], AGENT_VERSION)
        self.assertEqual(responses[1]["queueDepth"], 1)
        self.assertEqual(len(responses[2]["events"]), 1)
        self.assertTrue(responses[3]["policy"]["focusShieldActive"])
        self.assertFalse(responses[4]["ok"])
        self.assertEqual(responses[4]["error"], "unknown_command")

        # Reject oversized message header (> 1 MiB)
        oversize = io.BytesIO(struct.pack("<I", MAX_NATIVE_MESSAGE_BYTES + 10))
        with self.assertRaises(ValueError):
            read_native_message(oversize)

        # Cross-UID fetch attempt while active user is uid_A must fail cleanly
        mismatch_resp = handle_request(
            {"type": "FETCH_PENDING", "requestId": "x1", "userId": "uid_B"},
            self.store,
            cfg,
        )
        self.assertFalse(mismatch_resp["ok"])
        self.assertEqual(mismatch_resp["error"], "user_id_mismatch")

    def test_shield_overlay_2min_bypass_disarm_and_tray_controller(self) -> None:
        overlay = ShieldOverlayController(enable_gui=False)

        # Blocked exe with shield off -> hidden
        s1 = overlay.evaluate(
            focus_shield_active=False,
            monitoring_paused=False,
            exe_name="steam.exe",
            category="BLOCKED",
            now_ms=10_000,
        )
        self.assertFalse(s1.visible)

        # Blocked exe with shield armed -> visible warning (non-blocking)
        s2 = overlay.evaluate(
            focus_shield_active=True,
            monitoring_paused=False,
            exe_name="steam.exe",
            category="BLOCKED",
            now_ms=11_000,
        )
        self.assertTrue(s2.visible)
        self.assertEqual(s2.blocked_exe, "steam.exe")

        # Trigger 2-min bypass -> hides cleanly during bypass
        overlay.trigger_bypass_2min(now_ms=12_000)
        s3 = overlay.evaluate(
            focus_shield_active=True,
            monitoring_paused=False,
            exe_name="steam.exe",
            category="BLOCKED",
            now_ms=20_000,
        )
        self.assertFalse(s3.visible)
        self.assertEqual(s3.reason, "bypass_active")

        # After 2 min expires -> warns again cleanly
        s4 = overlay.evaluate(
            focus_shield_active=True,
            monitoring_paused=False,
            exe_name="steam.exe",
            category="BLOCKED",
            now_ms=135_000,
        )
        self.assertTrue(s4.visible)

        # Disarm immediately hides
        overlay.disarm()
        self.assertFalse(overlay.state.visible)

        # TrayController snapshot, pause toggle, shield toggle, diagnostics report
        self.store.set_active_user_id("uid_A")
        self.store.set_state("last_sync_at_ms", "1765000000000")
        tray = TrayController(self.store, data_dir=self.tmp_path)
        snap1 = tray.get_snapshot()
        self.assertFalse(snap1.monitoring_paused)
        self.assertFalse(snap1.focus_shield_active)
        tray.toggle_pause()
        self.assertTrue(tray.get_snapshot().monitoring_paused)
        self.assertTrue(tray.toggle_focus_shield())
        self.assertTrue(tray.get_snapshot().focus_shield_active)
        diag_text = tray.get_diagnostics_text()
        self.assertIn("uid_A", diag_text)
        self.assertIn("Armed (Reversible)", diag_text)
        self.assertIn("com.nova.local_bridge", diag_text)
        self.assertNotIn("Never synced", diag_text)
        diag_file = tray.write_diagnostics_snapshot()
        self.assertTrue(diag_file.exists())

    def test_native_host_main_emits_strictly_binary_framed_json_on_stdout(self) -> None:
        import native_host_main

        cfg_path = self.tmp_path / "config.json"
        save_config(cfg_path, {"device_id": "win_hp_test", "device_name": "HP EliteBook G6"})
        req_bytes = encode_native_message({"type": "PING", "requestId": "main_ping_1"})
        stdin_buf = io.BytesIO(req_bytes)
        stdout_buf = io.BytesIO()

        exit_code = native_host_main.main(
            ["--config", str(cfg_path), "--data-dir", str(self.tmp_path), "chrome-extension://abcdefghijklmnopabcdefghijklmnop/"],
            stdin=stdin_buf,
            stdout=stdout_buf,
        )
        self.assertEqual(exit_code, 0)
        stdout_buf.seek(0)
        first_msg = read_native_message(stdout_buf)
        self.assertIsNotNone(first_msg)
        self.assertEqual(first_msg["type"], "PONG")
        self.assertEqual(first_msg["requestId"], "main_ping_1")
        # Nothing else should remain on stdout (zero banners/prints corrupting Chrome pipe)
        self.assertEqual(stdout_buf.read(), b"")

    def test_packaging_manifests_use_exe_host_with_no_cmd_wrappers(self) -> None:
        import json

        manifest = json.loads((AGENT_DIR / "com.nova.local_bridge.json").read_text(encoding="utf-8"))
        self.assertEqual(manifest["name"], "com.nova.local_bridge")
        self.assertEqual(manifest["type"], "stdio")
        self.assertTrue(manifest["path"].endswith("nova_native_host.exe"))
        self.assertNotIn(".cmd", manifest["path"].lower())
        self.assertNotIn(".bat", manifest["path"].lower())

        installer_ps1 = (AGENT_DIR / "install_nova_companion.ps1").read_text(encoding="utf-8")
        self.assertIn("^[a-p]{32}$", installer_ps1)
        self.assertIn("nova_native_host.exe", installer_ps1)
        self.assertIn(r"HKCU:\Software\Google\Chrome\NativeMessagingHosts\com.nova.local_bridge", installer_ps1)
        self.assertIn(r"HKCU:\Software\Microsoft\Edge\NativeMessagingHosts\com.nova.local_bridge", installer_ps1)
        self.assertIn("EnableAutoStart", installer_ps1)

        uninstaller_ps1 = (AGENT_DIR / "uninstall_nova_companion.ps1").read_text(encoding="utf-8")
        self.assertIn("-PurgeData", uninstaller_ps1)
        self.assertIn("Microsoft\\Edge\\NativeMessagingHosts", uninstaller_ps1)

        host_spec = (AGENT_DIR / "nova_native_host.spec").read_text(encoding="utf-8")
        self.assertIn("native_host_main.py", host_spec)
        self.assertIn("console=True", host_spec)

    def test_config_persistence_strips_secrets_and_loads_defaults(self) -> None:
        cfg_file = self.tmp_path / "config.json"
        save_config(
            cfg_file,
            {
                "device_id": "win_elitebook_g6",
                "firebase_id_token": "MUST_BE_STRIPPED",
                "poll_interval_seconds": 1,
                "rules": {"Code.EXE": "productive"},
            },
        )
        loaded = load_config(cfg_file)
        self.assertNotIn("firebase_id_token", loaded)
        self.assertEqual(loaded["poll_interval_seconds"], 2)
        self.assertEqual(loaded["rules"]["code.exe"], "PRODUCTIVE")


if __name__ == "__main__":
    unittest.main()
