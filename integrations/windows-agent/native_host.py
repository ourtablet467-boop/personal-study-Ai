"""Chrome Native Messaging stdio host (com.nova.local_bridge) for NOVA Windows Companion."""

from __future__ import annotations

import json
import struct
import sys
import time
from typing import Any, BinaryIO, Callable, Dict, Optional

from pathlib import Path

from config_schema import AGENT_VERSION, default_data_dir
from crypto_identity import WindowsIdentityManager
from queue_store import QueueStore

MAX_NATIVE_MESSAGE_BYTES = 1024 * 1024  # 1 MiB safety limit

ALLOWED_COMMANDS = {
    "PING",
    "GET_DEVICE_IDENTITY",
    "SIGN_CHALLENGE",
    "SET_ACTIVE_USER",
    "FETCH_PENDING",
    "ACK_EVENTS",
    "PUSH_POLICY",
    "PAUSE_RESUME",
}


def encode_native_message(payload: Dict[str, Any]) -> bytes:
    raw = json.dumps(payload, separators=(",", ":")).encode("utf-8")
    if len(raw) > MAX_NATIVE_MESSAGE_BYTES:
        raise ValueError("Outbound native message exceeds 1 MiB Chrome limit")
    return struct.pack("<I", len(raw)) + raw


def read_native_message(stream: BinaryIO) -> Optional[Dict[str, Any]]:
    header = stream.read(4)
    if not header:
        return None
    if len(header) < 4:
        raise ValueError("Truncated native message header")
    (length,) = struct.unpack("<I", header)
    if length == 0 or length > MAX_NATIVE_MESSAGE_BYTES:
        raise ValueError(f"Invalid native message length: {length}")
    body = stream.read(length)
    if len(body) < length:
        raise ValueError("Truncated native message payload")
    parsed = json.loads(body.decode("utf-8"))
    if not isinstance(parsed, dict):
        raise ValueError("Native message root must be JSON object")
    return parsed


def write_native_message(stream: BinaryIO, payload: Dict[str, Any]) -> None:
    stream.write(encode_native_message(payload))
    stream.flush()


def handle_request(
    request: Dict[str, Any],
    store: QueueStore,
    cfg: Dict[str, Any],
    on_policy_update: Optional[Callable[[Dict[str, Any]], None]] = None,
) -> Dict[str, Any]:
    req_type = str(request.get("type") or "").strip().upper()
    request_id = str(request.get("requestId") or "")

    if req_type not in ALLOWED_COMMANDS:
        return {
            "ok": False,
            "error": "unknown_command",
            "requestId": request_id,
        }

    data_dir = Path(cfg.get("data_dir") or default_data_dir())
    device_name = str(cfg.get("device_name") or "HP EliteBook G6")
    ident_mgr = WindowsIdentityManager(data_dir, device_name=device_name)
    ident = ident_mgr.get_or_create_identity(str(cfg.get("device_id") or ""))
    device_id = ident.device_id
    active_uid = store.get_active_user_id()

    if req_type == "PING":
        policy = store.get_policy()
        return {
            "ok": True,
            "type": "PONG",
            "requestId": request_id,
            "agentVersion": AGENT_VERSION,
            "deviceId": device_id,
            "physicalDeviceKey": device_id,
            "deviceName": device_name,
            "publicKeyBase64": ident.public_key_b64,
            "fingerprint": ident.fingerprint,
            "activeUserId": active_uid,
            "monitoringPaused": store.is_monitoring_paused(),
            "focusShieldActive": bool(policy.get("focusShieldActive", False)),
            "queueDepth": store.count_pending(active_uid) if active_uid else 0,
        }

    if req_type == "GET_DEVICE_IDENTITY":
        return {
            "ok": True,
            "type": "DEVICE_IDENTITY",
            "requestId": request_id,
            "deviceId": device_id,
            "physicalDeviceKey": device_id,
            "deviceName": device_name,
            "publicKeyBase64": ident.public_key_b64,
            "fingerprint": ident.fingerprint,
            "storageBackend": ident.storage_backend,
            "bridgePort": int(cfg.get("bridge_port") or 47831),
            "bridgeToken": ident_mgr.get_or_create_bridge_token(),
            "lanPort": int(cfg.get("lan_port") or 47832),
        }

    if req_type == "SIGN_CHALLENGE":
        challenge_text = str(request.get("challenge") or "")
        if not challenge_text:
            return {"ok": False, "error": "missing_challenge", "requestId": request_id}
        sig_b64 = ident_mgr.sign_data_b64(challenge_text.encode("utf-8"))
        return {
            "ok": True,
            "type": "CHALLENGE_SIGNED",
            "requestId": request_id,
            "deviceId": device_id,
            "publicKeyBase64": ident.public_key_b64,
            "signatureBase64": sig_b64,
        }

    if req_type == "SET_ACTIVE_USER":
        uid_raw = request.get("userId")
        if uid_raw is None:
            uid_clean = ""
        elif not isinstance(uid_raw, str):
            return {"ok": False, "error": "invalid_user_id", "requestId": request_id}
        else:
            uid_clean = uid_raw.strip()[:128]
        store.set_active_user_id(uid_clean)
        return {
            "ok": True,
            "type": "ACTIVE_USER_SET",
            "requestId": request_id,
            "activeUserId": uid_clean,
        }

    if req_type == "FETCH_PENDING":
        req_uid = request.get("userId")
        target_uid = req_uid.strip() if isinstance(req_uid, str) and req_uid.strip() else active_uid
        if not target_uid:
            return {
                "ok": True,
                "type": "PENDING_BATCH",
                "requestId": request_id,
                "events": [],
                "device": None,
            }
        # Reject fetching another user's events if explicit userId doesn't match active user when signed in
        if active_uid and req_uid and req_uid.strip() != active_uid:
            return {
                "ok": False,
                "error": "user_id_mismatch",
                "requestId": request_id,
                "events": [],
            }
        limit = request.get("limit", 50)
        try:
            safe_limit = max(1, min(200, int(limit)))
        except (TypeError, ValueError):
            safe_limit = 50
        events = store.fetch_pending(target_uid, limit=safe_limit)
        return {
            "ok": True,
            "type": "PENDING_BATCH",
            "requestId": request_id,
            "device": {
                "deviceId": device_id,
                "deviceName": device_name,
                "platform": "WINDOWS",
                "monitoringPaused": store.is_monitoring_paused(),
                "permissionStatus": "GRANTED",
                "appVersion": AGENT_VERSION,
                "lastSeenAt": int(time.time() * 1000),
            },
            "events": events,
        }

    if req_type == "ACK_EVENTS":
        req_uid = request.get("userId")
        target_uid = req_uid.strip() if isinstance(req_uid, str) and req_uid.strip() else active_uid
        event_ids = request.get("eventIds")
        if not isinstance(event_ids, list):
            return {"ok": False, "error": "invalid_event_ids", "requestId": request_id}
        if not target_uid:
            return {"ok": False, "error": "missing_user_id", "requestId": request_id}
        if active_uid and req_uid and req_uid.strip() != active_uid:
            return {"ok": False, "error": "user_id_mismatch", "requestId": request_id}
        acked = store.ack_events(target_uid, [str(e) for e in event_ids])
        store.set_state("last_sync_at_ms", str(int(time.time() * 1000)))
        return {
            "ok": True,
            "type": "ACKED",
            "requestId": request_id,
            "ackedCount": acked,
        }

    if req_type == "PUSH_POLICY":
        focus_shield = bool(request.get("focusShieldActive", False))
        paused = bool(request.get("monitoringPaused", False))
        raw_rules = request.get("rules") if isinstance(request.get("rules"), dict) else {}
        clean_rules = {
            str(k).strip().lower()[:80]: str(v).strip().upper()
            for k, v in raw_rules.items()
            if str(k).strip() and str(v).strip().upper() in {"STUDY", "PRODUCTIVE", "NEUTRAL", "DISTRACTION", "BLOCKED"}
        }
        policy = {
            "focusShieldActive": focus_shield,
            "monitoringPaused": paused,
            "rules": clean_rules,
        }
        store.save_policy(policy)
        store.set_monitoring_paused(paused)
        if on_policy_update:
            on_policy_update(policy)
        return {
            "ok": True,
            "type": "POLICY_APPLIED",
            "requestId": request_id,
            "policy": policy,
        }

    if req_type == "PAUSE_RESUME":
        paused = bool(request.get("paused", False))
        store.set_monitoring_paused(paused)
        return {
            "ok": True,
            "type": "PAUSE_UPDATED",
            "requestId": request_id,
            "monitoringPaused": paused,
        }

    return {"ok": False, "error": "unhandled", "requestId": request_id}


def run_native_host_stdio(
    store: QueueStore,
    cfg: Dict[str, Any],
    stdin: Optional[BinaryIO] = None,
    stdout: Optional[BinaryIO] = None,
) -> None:
    in_stream = stdin or sys.stdin.buffer
    out_stream = stdout or sys.stdout.buffer
    while True:
        try:
            req = read_native_message(in_stream)
        except Exception as err:
            write_native_message(
                out_stream,
                {"ok": False, "error": f"malformed_request: {err}"},
            )
            break
        if req is None:
            break
        resp = handle_request(req, store, cfg)
        write_native_message(out_stream, resp)
