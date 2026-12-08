"""Authenticated localhost HTTP bridge + DPAPI 10-slot AI provider vault for HP EliteBook G6.

Serves NOVA Desk (http://localhost:*) and Chrome Extension over `127.0.0.1` so:
1. All local clients on HP EliteBook G6 (Windows Companion, Chrome Extension, NOVA Desk)
   resolve to ONE unified physical Windows `deviceId` & cryptographic identity.
2. Up to 10 AI API key slots are stored strictly inside DPAPI (NEVER browser localStorage
   or Firestore), with model routing & automatic quota/error failover executed locally.
"""

from __future__ import annotations

from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
import json
import socket
import threading
import time
from typing import Any, Dict, List, Optional
from urllib.error import HTTPError, URLError
from urllib.request import Request, urlopen

from config_schema import AGENT_VERSION
from crypto_identity import WindowsIdentityManager
from queue_store import QueueStore

MAX_AI_SLOTS = 10


def _best_lan_ipv4() -> str:
    try:
        s = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
        s.connect(("8.8.8.8", 80))
        ip = s.getsockname()[0]
        s.close()
        return ip
    except Exception:
        return "127.0.0.1"


def _mask_key(raw: str) -> str:
    clean = (raw or "").strip()
    if len(clean) <= 8:
        return "••••"
    return f"{clean[:4]}••••{clean[-4:]}"


class AiVaultRouter:
    """Manages up to 10 DPAPI-encrypted AI API keys with task-based routing & automatic failover."""

    SLOTS_STATE_KEY = "ai_provider_slots_meta_json"

    def __init__(self, identity_manager: WindowsIdentityManager, store: QueueStore):
        self.identity = identity_manager
        self.store = store

    def list_slots(self) -> List[Dict[str, Any]]:
        raw = self.store.get_state(self.SLOTS_STATE_KEY, "[]")
        try:
            items = json.loads(raw)
            if not isinstance(items, list):
                items = []
        except Exception:
            items = []
        sanitized: List[Dict[str, Any]] = []
        for slot in items[:MAX_AI_SLOTS]:
            if not isinstance(slot, dict):
                continue
            sid = str(slot.get("slotId") or "")
            if not sid:
                continue
            has_key = self.identity.dpapi.has_secret(f"ai_key_{sid}")
            sanitized.append(
                {
                    "slotId": sid,
                    "slotIndex": int(slot.get("slotIndex", 0)),
                    "label": str(slot.get("label") or f"Slot {int(slot.get('slotIndex', 0)) + 1}"),
                    "providerKind": str(slot.get("providerKind") or "GEMINI"),
                    "modelName": str(slot.get("modelName") or "gemini-2.5-flash"),
                    "baseUrl": str(slot.get("baseUrl") or "https://generativelanguage.googleapis.com/v1beta"),
                    "enabled": bool(slot.get("enabled", True)),
                    "priorityOrder": int(slot.get("priorityOrder", 0)),
                    "assignedTasks": slot.get("assignedTasks") or ["chat", "nudge", "weekly_analysis", "wake_msg"],
                    "hasStoredKey": has_key,
                    "maskedKeyPreview": str(slot.get("maskedKeyPreview") or ("••••••••" if has_key else "")),
                    "projectGroupTag": str(slot.get("projectGroupTag") or ""),
                    "cooldownUntilMs": int(slot.get("cooldownUntilMs", 0)),
                    "lastError": str(slot.get("lastError") or ""),
                    "successCount": int(slot.get("successCount", 0)),
                    "failureCount": int(slot.get("failureCount", 0)),
                }
            )
        return sorted(sanitized, key=lambda s: (s["priorityOrder"], s["slotIndex"]))

    def _save_slots(self, slots: List[Dict[str, Any]]) -> None:
        clean = []
        for s in slots[:MAX_AI_SLOTS]:
            copy = dict(s)
            copy.pop("apiKey", None)  # NEVER store plaintext key inside SQLite JSON
            clean.append(copy)
        self.store.set_state(self.SLOTS_STATE_KEY, json.dumps(clean))

    def upsert_slot(self, payload: Dict[str, Any]) -> Dict[str, Any]:
        slots = self.list_slots()
        slot_id = str(payload.get("slotId") or f"slot_{len(slots) + 1}").strip()[:48]
        raw_key = str(payload.get("apiKey") or "").strip()
        existing = next((s for s in slots if s["slotId"] == slot_id), None)
        if existing is None and len(slots) >= MAX_AI_SLOTS:
            raise ValueError(f"Maximum {MAX_AI_SLOTS} AI provider slots reached")

        if raw_key:
            self.identity.dpapi.set_secret(f"ai_key_{slot_id}", raw_key)
            masked = _mask_key(raw_key)
        else:
            masked = existing["maskedKeyPreview"] if existing else ""

        entry = {
            "slotId": slot_id,
            "slotIndex": int(payload.get("slotIndex", existing["slotIndex"] if existing else len(slots))),
            "label": str(payload.get("label") or (existing["label"] if existing else f"Key {len(slots) + 1}"))[:60],
            "providerKind": str(payload.get("providerKind") or (existing["providerKind"] if existing else "GEMINI")),
            "modelName": str(payload.get("modelName") or (existing["modelName"] if existing else "gemini-2.5-flash"))[:100],
            "baseUrl": str(payload.get("baseUrl") or (existing["baseUrl"] if existing else "https://generativelanguage.googleapis.com/v1beta"))[:200],
            "enabled": bool(payload.get("enabled", True)),
            "priorityOrder": int(payload.get("priorityOrder", existing["priorityOrder"] if existing else len(slots))),
            "assignedTasks": payload.get("assignedTasks") or ["chat", "nudge", "weekly_analysis", "wake_msg"],
            "maskedKeyPreview": masked,
            "projectGroupTag": str(payload.get("projectGroupTag") or "")[:40],
            "cooldownUntilMs": 0 if raw_key else int(existing.get("cooldownUntilMs", 0) if existing else 0),
            "lastError": "" if raw_key else str(existing.get("lastError", "") if existing else ""),
            "successCount": int(existing.get("successCount", 0) if existing else 0),
            "failureCount": int(existing.get("failureCount", 0) if existing else 0),
        }
        updated = [s for s in slots if s["slotId"] != slot_id] + [entry]
        self._save_slots(updated)
        return next(s for s in self.list_slots() if s["slotId"] == slot_id)

    def delete_slot(self, slot_id: str) -> None:
        self.identity.dpapi.delete_secret(f"ai_key_{slot_id}")
        remaining = [s for s in self.list_slots() if s["slotId"] != slot_id]
        self._save_map_reindexed(remaining)

    def _save_map_reindexed(self, slots: List[Dict[str, Any]]) -> None:
        self._save_slots(slots)

    def select_candidates(
        self,
        task: str,
        preferred_slot_id: Optional[str] = None,
        now_ms: Optional[int] = None,
    ) -> List[Dict[str, Any]]:
        now = now_ms if now_ms is not None else int(time.time() * 1000)
        slots = self.list_slots()
        eligible = [
            s
            for s in slots
            if s["enabled"]
            and s["hasStoredKey"]
            and (not s["assignedTasks"] or task in s["assignedTasks"])
            and int(s["cooldownUntilMs"]) <= now
        ]
        if preferred_slot_id:
            preferred = [s for s in eligible if s["slotId"] == preferred_slot_id]
            others = [s for s in eligible if s["slotId"] != preferred_slot_id]
            return preferred + others
        return eligible

    def execute_chat(
        self,
        *,
        prompt: str,
        task: str = "chat",
        preferred_slot_id: Optional[str] = None,
        transport_override: Optional[Any] = None,
    ) -> Dict[str, Any]:
        candidates = self.select_candidates(task, preferred_slot_id)
        if not candidates:
            return {"ok": False, "error": "no_eligible_ai_slots", "attempts": []}

        attempts = []
        slots = self.list_slots()
        for slot in candidates:
            sid = slot["slotId"]
            key = self.identity.dpapi.get_secret(f"ai_key_{sid}")
            if not key:
                continue
            try:
                if transport_override is not None:
                    text = transport_override(slot, key, prompt)
                else:
                    text = self._call_provider_http(slot, key, prompt)
                for s in slots:
                    if s["slotId"] == sid:
                        s["successCount"] += 1
                        s["lastError"] = ""
                        s["cooldownUntilMs"] = 0
                self._save_slots(slots)
                return {
                    "ok": True,
                    "text": text,
                    "usedSlotId": sid,
                    "usedModel": slot["modelName"],
                    "providerKind": slot["providerKind"],
                    "attempts": attempts,
                }
            except Exception as err:
                err_msg = str(err)
                is_quota = "429" in err_msg or "quota" in err_msg.lower() or "rate" in err_msg.lower()
                cooldown_ms = int(time.time() * 1000) + (120_000 if is_quota else 20_000)
                for s in slots:
                    if s["slotId"] == sid:
                        s["failureCount"] += 1
                        s["lastError"] = err_msg[:180]
                        s["cooldownUntilMs"] = cooldown_ms
                self._save_slots(slots)
                attempts.append({"slotId": sid, "error": err_msg[:180], "quota": is_quota})
        return {"ok": False, "error": "all_slots_failed", "attempts": attempts}

    @staticmethod
    def _call_provider_http(slot: Dict[str, Any], api_key: str, prompt: str) -> str:
        kind = slot["providerKind"]
        model = slot["modelName"]
        base = slot["baseUrl"].rstrip("/")
        if kind == "GEMINI":
            url = f"{base}/models/{model}:generateContent"
            body = json.dumps({"contents": [{"parts": [{"text": prompt}]}]}).encode("utf-8")
            req = Request(
                url,
                data=body,
                headers={"Content-Type": "application/json", "x-goog-api-key": api_key},
                method="POST",
            )
            with urlopen(req, timeout=20) as resp:
                parsed = json.loads(resp.read().decode("utf-8"))
                return parsed["candidates"][0]["content"]["parts"][0]["text"]
        else:
            url = f"{base}/chat/completions"
            body = json.dumps(
                {
                    "model": model,
                    "messages": [{"role": "user", "content": prompt}],
                }
            ).encode("utf-8")
            req = Request(
                url,
                data=body,
                headers={"Content-Type": "application/json", "Authorization": f"Bearer {api_key}"},
                method="POST",
            )
            with urlopen(req, timeout=20) as resp:
                parsed = json.loads(resp.read().decode("utf-8"))
                return parsed["choices"][0]["message"]["content"]


class LocalBridgeServer:
    def __init__(
        self,
        *,
        identity_manager: WindowsIdentityManager,
        store: QueueStore,
        lan_port_fn: Any,
        port: int = 47831,
    ):
        self.identity = identity_manager
        self.store = store
        self.lan_port_fn = lan_port_fn
        self.port = port
        self.ai_router = AiVaultRouter(identity_manager, store)
        self._httpd: Optional[ThreadingHTTPServer] = None
        self._thread: Optional[threading.Thread] = None
        self.bound_port: int = 0

    def start(self) -> int:
        bearer_token = self.identity.get_or_create_bridge_token()
        identity_mgr = self.identity
        store = self.store
        ai_router = self.ai_router
        lan_port_fn = self.lan_port_fn

        class Handler(BaseHTTPRequestHandler):
            def log_message(self, format: str, *args: Any) -> None:
                return

            def _origin_allowed(self) -> bool:
                origin = self.headers.get("Origin", "")
                if not origin:
                    return True
                return (
                    origin.startswith("http://localhost:")
                    or origin == "http://localhost"
                    or origin.startswith("http://127.0.0.1:")
                    or origin.startswith("chrome-extension://")
                    or origin.startswith("https://")
                )

            def _send_json(self, code: int, body: Dict[str, Any]) -> None:
                raw = json.dumps(body).encode("utf-8")
                self.send_response(code)
                self.send_header("Content-Type", "application/json; charset=utf-8")
                origin = self.headers.get("Origin", "*")
                self.send_header("Access-Control-Allow-Origin", origin if self._origin_allowed() else "null")
                self.send_header("Access-Control-Allow-Headers", "Authorization, Content-Type")
                self.send_header("Access-Control-Allow-Methods", "GET, POST, DELETE, OPTIONS")
                self.send_header("Content-Length", str(len(raw)))
                self.end_headers()
                self.wfile.write(raw)

            def _is_authorized(self) -> bool:
                auth = self.headers.get("Authorization", "")
                return auth == f"Bearer {bearer_token}"

            def do_OPTIONS(self) -> None:
                self._send_json(204, {})

            def do_GET(self) -> None:
                if not self._origin_allowed():
                    self._send_json(403, {"ok": False, "error": "origin_denied"})
                    return
                if self.path == "/v1/health":
                    ident = identity_mgr.get_or_create_identity()
                    self._send_json(
                        200,
                        {
                            "ok": True,
                            "agentVersion": AGENT_VERSION,
                            "deviceId": ident.device_id,
                            "deviceName": ident.device_name,
                            "lanHost": _best_lan_ipv4(),
                            "lanPort": lan_port_fn(),
                        },
                    )
                    return
                if not self._is_authorized():
                    self._send_json(401, {"ok": False, "error": "unauthorized"})
                    return
                if self.path == "/v1/identity":
                    ident = identity_mgr.get_or_create_identity()
                    self._send_json(
                        200,
                        {
                            "ok": True,
                            "deviceId": ident.device_id,
                            "physicalDeviceKey": ident.device_id,
                            "deviceName": ident.device_name,
                            "publicKeyBase64": ident.public_key_b64,
                            "fingerprint": ident.fingerprint,
                            "storageBackend": ident.storage_backend,
                            "lanHost": _best_lan_ipv4(),
                            "lanPort": lan_port_fn(),
                            "monitoringPaused": store.is_monitoring_paused(),
                            "activeUserId": store.get_active_user_id(),
                        },
                    )
                    return
                if self.path == "/v1/ai/slots":
                    self._send_json(200, {"ok": True, "slots": ai_router.list_slots(), "maxSlots": MAX_AI_SLOTS})
                    return
                self._send_json(404, {"ok": False, "error": "not_found"})

            def do_POST(self) -> None:
                if not self._origin_allowed():
                    self._send_json(403, {"ok": False, "error": "origin_denied"})
                    return
                if not self._is_authorized():
                    self._send_json(401, {"ok": False, "error": "unauthorized"})
                    return
                length = int(self.headers.get("Content-Length", "0") or 0)
                body_raw = self.rfile.read(min(length, 262144)) if length > 0 else b"{}"
                payload = json.loads(body_raw.decode("utf-8")) if body_raw else {}

                if self.path == "/v1/ai/slots":
                    try:
                        slot = ai_router.upsert_slot(payload)
                        self._send_json(200, {"ok": True, "slot": slot})
                    except Exception as err:
                        self._send_json(400, {"ok": False, "error": str(err)})
                    return
                if self.path == "/v1/ai/route":
                    res = ai_router.execute_chat(
                        prompt=str(payload.get("prompt") or ""),
                        task=str(payload.get("task") or "chat"),
                        preferred_slot_id=payload.get("preferredSlotId"),
                    )
                    self._send_json(200 if res.get("ok") else 502, res)
                    return
                if self.path == "/v1/policy":
                    store.save_policy(payload)
                    self._send_json(200, {"ok": True})
                    return
                self._send_json(404, {"ok": False, "error": "not_found"})

            def do_DELETE(self) -> None:
                if not self._origin_allowed() or not self._is_authorized():
                    self._send_json(401, {"ok": False, "error": "unauthorized"})
                    return
                if self.path.startswith("/v1/ai/slots/"):
                    sid = self.path[len("/v1/ai/slots/") :].strip()
                    ai_router.delete_slot(sid)
                    self._send_json(200, {"ok": True})
                    return
                self._send_json(404, {"ok": False, "error": "not_found"})

        try:
            self._httpd = ThreadingHTTPServer(("127.0.0.1", self.port), Handler)
        except OSError:
            self._httpd = ThreadingHTTPServer(("127.0.0.1", 0), Handler)
        self.bound_port = self._httpd.server_port
        self._thread = threading.Thread(target=self._httpd.serve_forever, daemon=True)
        self._thread.start()
        return self.bound_port

    def stop(self) -> None:
        if self._httpd:
            try:
                self._httpd.shutdown()
                self._httpd.server_close()
            except Exception:
                pass
            self._httpd = None
