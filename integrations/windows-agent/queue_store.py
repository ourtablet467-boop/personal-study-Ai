"""Thread-safe SQLite WAL queue & state store for NOVA Windows Companion.

Guarantees:
- PRAGMA journal_mode=WAL + synchronous=NORMAL for power-loss durability.
- Strict per-user_id isolation: Account A events are NEVER visible or ACKable by Account B.
- Monotonic per-(user_id, device_id, date_key, exe) daily rollup without negative/shrinking duration.
- ACK-only event deletion (unacknowledged events stay queued safely across crashes/reboots).
- Retry counters & bounded exponential backoff for transient upload failures.
- Backup & integrity check recovery if database file is corrupt.
"""

from __future__ import annotations

import json
from pathlib import Path
import re
import sqlite3
import threading
import time
from typing import Any, Dict, List, Optional


def _safe_slug(value: str, max_len: int = 48) -> str:
    cleaned = re.sub(r"[^A-Za-z0-9_.-]", "_", value or "")
    return (cleaned or "app")[:max_len]


class QueueStore:
    def __init__(self, db_path: Path):
        self.db_path = Path(db_path)
        self.db_path.parent.mkdir(parents=True, exist_ok=True)
        self._lock = threading.RLock()
        self._conn = self._open_and_migrate()

    def _connect(self) -> sqlite3.Connection:
        conn = sqlite3.connect(
            str(self.db_path),
            timeout=15.0,
            isolation_level=None,
            check_same_thread=False,
        )
        conn.row_factory = sqlite3.Row
        conn.execute("PRAGMA journal_mode=WAL;")
        conn.execute("PRAGMA synchronous=NORMAL;")
        conn.execute("PRAGMA foreign_keys=ON;")
        return conn

    def _open_and_migrate(self) -> sqlite3.Connection:
        with self._lock:
            try:
                conn = self._connect()
                check = conn.execute("PRAGMA quick_check;").fetchone()
                if not check or str(check[0]).lower() != "ok":
                    raise sqlite3.DatabaseError("SQLite quick_check failed")
            except sqlite3.DatabaseError:
                if self.db_path.exists():
                    corrupt_backup = self.db_path.with_suffix(f".corrupt.{int(time.time())}.bak")
                    try:
                        self.db_path.replace(corrupt_backup)
                    except OSError:
                        pass
                conn = self._connect()

            conn.execute(
                """
                CREATE TABLE IF NOT EXISTS pending_events (
                    event_id TEXT PRIMARY KEY,
                    user_id TEXT NOT NULL,
                    device_id TEXT NOT NULL,
                    platform TEXT NOT NULL DEFAULT 'WINDOWS',
                    application_identifier TEXT NOT NULL,
                    activity_category TEXT NOT NULL,
                    date_key TEXT NOT NULL,
                    started_at INTEGER NOT NULL,
                    ended_at INTEGER NOT NULL,
                    duration_seconds INTEGER NOT NULL,
                    event_source TEXT NOT NULL DEFAULT 'WINDOWS_AGENT',
                    session_id TEXT NOT NULL DEFAULT '',
                    status TEXT NOT NULL DEFAULT 'PENDING',
                    retry_count INTEGER NOT NULL DEFAULT 0,
                    next_retry_at_ms INTEGER NOT NULL DEFAULT 0,
                    created_at_ms INTEGER NOT NULL,
                    updated_at_ms INTEGER NOT NULL
                );
                """
            )
            conn.execute(
                """
                CREATE INDEX IF NOT EXISTS idx_pending_user_status
                ON pending_events (user_id, status, next_retry_at_ms, updated_at_ms);
                """
            )
            conn.execute(
                """
                CREATE TABLE IF NOT EXISTS policy_cache (
                    key TEXT PRIMARY KEY,
                    value_json TEXT NOT NULL,
                    updated_at_ms INTEGER NOT NULL
                );
                """
            )
            conn.execute(
                """
                CREATE TABLE IF NOT EXISTS agent_state (
                    key TEXT PRIMARY KEY,
                    value TEXT NOT NULL,
                    updated_at_ms INTEGER NOT NULL
                );
                """
            )
            return conn

    def close(self) -> None:
        with self._lock:
            if self._conn is not None:
                self._conn.close()
                self._conn = None  # type: ignore[assignment]

    def set_state(self, key: str, value: str, now_ms: Optional[int] = None) -> None:
        ts = now_ms if now_ms is not None else int(time.time() * 1000)
        with self._lock:
            self._conn.execute(
                """
                INSERT INTO agent_state (key, value, updated_at_ms)
                VALUES (?, ?, ?)
                ON CONFLICT(key) DO UPDATE SET value=excluded.value, updated_at_ms=excluded.updated_at_ms;
                """,
                (key, str(value), ts),
            )

    def get_state(self, key: str, default: str = "") -> str:
        with self._lock:
            row = self._conn.execute(
                "SELECT value FROM agent_state WHERE key = ?;", (key,)
            ).fetchone()
            return str(row["value"]) if row else default

    def set_active_user_id(self, user_id: str) -> None:
        self.set_state("active_user_id", (user_id or "").strip())

    def get_active_user_id(self) -> str:
        return self.get_state("active_user_id", "").strip()

    def set_monitoring_paused(self, paused: bool) -> None:
        self.set_state("monitoring_paused", "1" if paused else "0")

    def is_monitoring_paused(self) -> bool:
        return self.get_state("monitoring_paused", "0") == "1"

    def save_policy(self, policy: Dict[str, Any], now_ms: Optional[int] = None) -> None:
        ts = now_ms if now_ms is not None else int(time.time() * 1000)
        encoded = json.dumps(policy or {})
        with self._lock:
            self._conn.execute(
                """
                INSERT INTO policy_cache (key, value_json, updated_at_ms)
                VALUES ('cloud_policy', ?, ?)
                ON CONFLICT(key) DO UPDATE SET value_json=excluded.value_json, updated_at_ms=excluded.updated_at_ms;
                """,
                (encoded, ts),
            )

    def get_policy(self) -> Dict[str, Any]:
        with self._lock:
            row = self._conn.execute(
                "SELECT value_json FROM policy_cache WHERE key = 'cloud_policy';"
            ).fetchone()
            if not row:
                return {"focusShieldActive": False, "monitoringPaused": False, "rules": {}}
            try:
                parsed = json.loads(row["value_json"])
                return parsed if isinstance(parsed, dict) else {}
            except Exception:
                return {"focusShieldActive": False, "monitoringPaused": False, "rules": {}}

    def upsert_activity_bucket(
        self,
        *,
        user_id: str,
        device_id: str,
        application_identifier: str,
        activity_category: str,
        date_key: str,
        started_at: int,
        ended_at: int,
        delta_seconds: int,
        session_id: str = "",
        now_ms: Optional[int] = None,
    ) -> Optional[str]:
        uid = (user_id or "").strip()
        if not uid or delta_seconds <= 0:
            return None

        ts = now_ms if now_ms is not None else int(time.time() * 1000)
        safe_uid = _safe_slug(uid, 20)
        safe_dev = _safe_slug(device_id, 28)
        safe_app = _safe_slug(application_identifier.lower(), 40)
        event_id = f"{safe_uid}_{safe_dev}_{date_key}_{safe_app}"[:120]

        with self._lock:
            self._conn.execute("BEGIN IMMEDIATE;")
            try:
                existing = self._conn.execute(
                    "SELECT started_at, ended_at, duration_seconds FROM pending_events WHERE event_id = ?;",
                    (event_id,),
                ).fetchone()
                if existing:
                    next_start = min(int(existing["started_at"]), int(started_at))
                    next_end = max(int(existing["ended_at"]), int(ended_at))
                    # Monotonic cap at 86400s/day
                    next_dur = min(86400, int(existing["duration_seconds"]) + int(delta_seconds))
                    self._conn.execute(
                        """
                        UPDATE pending_events
                        SET activity_category = ?, started_at = ?, ended_at = ?, duration_seconds = ?,
                            status = 'PENDING', next_retry_at_ms = 0, updated_at_ms = ?
                        WHERE event_id = ? AND user_id = ?;
                        """,
                        (
                            activity_category.upper(),
                            next_start,
                            next_end,
                            next_dur,
                            ts,
                            event_id,
                            uid,
                        ),
                    )
                else:
                    self._conn.execute(
                        """
                        INSERT INTO pending_events (
                            event_id, user_id, device_id, platform, application_identifier,
                            activity_category, date_key, started_at, ended_at, duration_seconds,
                            event_source, session_id, status, retry_count, next_retry_at_ms,
                            created_at_ms, updated_at_ms
                        ) VALUES (?, ?, ?, 'WINDOWS', ?, ?, ?, ?, ?, ?, 'WINDOWS_AGENT', ?, 'PENDING', 0, 0, ?, ?);
                        """,
                        (
                            event_id,
                            uid,
                            device_id,
                            application_identifier.lower()[:160],
                            activity_category.upper(),
                            date_key,
                            int(started_at),
                            max(int(started_at), int(ended_at)),
                            min(86400, max(1, int(delta_seconds))),
                            session_id[:128],
                            ts,
                            ts,
                        ),
                    )
                self._conn.execute("COMMIT;")
            except Exception:
                self._conn.execute("ROLLBACK;")
                raise
        return event_id

    def fetch_pending(
        self,
        user_id: str,
        limit: int = 50,
        now_ms: Optional[int] = None,
    ) -> List[Dict[str, Any]]:
        uid = (user_id or "").strip()
        if not uid:
            return []
        ts = now_ms if now_ms is not None else int(time.time() * 1000)
        safe_limit = max(1, min(200, int(limit)))
        with self._lock:
            rows = self._conn.execute(
                """
                SELECT event_id, user_id, device_id, platform, application_identifier,
                       activity_category, date_key, started_at, ended_at, duration_seconds,
                       event_source, session_id, retry_count
                FROM pending_events
                WHERE user_id = ? AND status = 'PENDING' AND next_retry_at_ms <= ?
                ORDER BY updated_at_ms ASC
                LIMIT ?;
                """,
                (uid, ts, safe_limit),
            ).fetchall()
        return [
            {
                "eventId": row["event_id"],
                "userId": row["user_id"],
                "deviceId": row["device_id"],
                "platform": row["platform"],
                "applicationIdentifier": row["application_identifier"],
                "activityCategory": row["activity_category"],
                "dateKey": row["date_key"],
                "startedAt": int(row["started_at"]),
                "endedAt": int(row["ended_at"]),
                "durationSeconds": int(row["duration_seconds"]),
                "eventSource": row["event_source"],
                "sessionId": row["session_id"],
            }
            for row in rows
        ]

    def ack_events(self, user_id: str, event_ids: List[str]) -> int:
        uid = (user_id or "").strip()
        if not uid or not event_ids:
            return 0
        clean_ids = [str(eid) for eid in event_ids if str(eid).strip()]
        if not clean_ids:
            return 0
        placeholders = ",".join("?" for _ in clean_ids)
        with self._lock:
            cur = self._conn.execute(
                f"DELETE FROM pending_events WHERE user_id = ? AND event_id IN ({placeholders});",
                [uid, *clean_ids],
            )
            return cur.rowcount

    def mark_retry_failed(
        self,
        user_id: str,
        event_ids: List[str],
        now_ms: Optional[int] = None,
    ) -> int:
        uid = (user_id or "").strip()
        if not uid or not event_ids:
            return 0
        ts = now_ms if now_ms is not None else int(time.time() * 1000)
        updated = 0
        with self._lock:
            for eid in event_ids:
                row = self._conn.execute(
                    "SELECT retry_count FROM pending_events WHERE user_id = ? AND event_id = ?;",
                    (uid, eid),
                ).fetchone()
                if not row:
                    continue
                next_retry = int(row["retry_count"]) + 1
                backoff_sec = min(1800, 15 * (2 ** min(6, next_retry - 1)))
                next_at = ts + backoff_sec * 1000
                self._conn.execute(
                    """
                    UPDATE pending_events
                    SET retry_count = ?, next_retry_at_ms = ?, updated_at_ms = ?
                    WHERE user_id = ? AND event_id = ?;
                    """,
                    (next_retry, next_at, ts, uid, eid),
                )
                updated += 1
        return updated

    def count_pending(self, user_id: Optional[str] = None) -> int:
        with self._lock:
            if user_id is not None:
                uid = user_id.strip()
                if not uid:
                    return 0
                row = self._conn.execute(
                    "SELECT COUNT(*) AS cnt FROM pending_events WHERE user_id = ? AND status = 'PENDING';",
                    (uid,),
                ).fetchone()
            else:
                row = self._conn.execute(
                    "SELECT COUNT(*) AS cnt FROM pending_events WHERE status = 'PENDING';"
                ).fetchone()
            return int(row["cnt"]) if row else 0

    def backup_db(self, dest_path: Path) -> Path:
        dest = Path(dest_path)
        dest.parent.mkdir(parents=True, exist_ok=True)
        with self._lock:
            dst_conn = sqlite3.connect(str(dest))
            try:
                self._conn.backup(dst_conn)
            finally:
                dst_conn.close()
        return dest
