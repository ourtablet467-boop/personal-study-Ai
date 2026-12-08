"""Authenticated Direct LAN WebSocket server for NOVA Windows Companion.

Speaks the exact same protocol as Android `LanSyncTransport.kt`:
- Raw RFC 6455 WebSocket handshake on `/ws`
- Mutual P-256 ECDH + ECDSA HELLO / HELLO_ACK authentication
- HKDF-SHA256 session HMAC-SHA256 frame authentication
- Anti-replay monotonic sequence numbers & seen nonce cache
- Local event queue forwarding (`HEARTBEAT`, `FOCUS_EVENT`, `SYNC_PATCH`)
"""

from __future__ import annotations

import base64
import hashlib
import hmac
import json
import secrets
import socket
import struct
import threading
import time
from typing import Any, Callable, Dict, Optional

from crypto_identity import (
    WindowsIdentityManager,
    ecdh_p256_shared_secret,
    generate_p256_keypair,
    hkdf_sha256,
    sign_p256_sha256,
    verify_p256_sha256,
)


def _ws_accept_key(sec_ws_key: str) -> str:
    magic = "258EAFA5-E914-47DA-95CA-C5AB0DC85B11"
    digest = hashlib.sha1((sec_ws_key.strip() + magic).encode("ascii")).digest()
    return base64.b64encode(digest).decode("ascii")


def _encode_ws_text_frame(text: str) -> bytes:
    payload = text.encode("utf-8")
    n = len(payload)
    header = bytearray([0x81])
    if n < 126:
        header.append(n)
    elif n < 65536:
        header.append(126)
        header.extend(struct.pack("!H", n))
    else:
        header.append(127)
        header.extend(struct.pack("!Q", n))
    return bytes(header) + payload


def _read_exact(sock: socket.socket, count: int) -> Optional[bytes]:
    buf = bytearray()
    while len(buf) < count:
        chunk = sock.recv(count - len(buf))
        if not chunk:
            return None
        buf.extend(chunk)
    return bytes(buf)


def _read_ws_frame(sock: socket.socket) -> Optional[Tuple[int, bytes]]:
    hdr = _read_exact(sock, 2)
    if not hdr:
        return None
    opcode = hdr[0] & 0x0F
    masked = (hdr[1] & 0x80) != 0
    length = hdr[1] & 0x7F
    if length == 126:
        ext = _read_exact(sock, 2)
        if not ext:
            return None
        length = struct.unpack("!H", ext)[0]
    elif length == 127:
        ext = _read_exact(sock, 8)
        if not ext:
            return None
        length = struct.unpack("!Q", ext)[0]
    if length > 2 * 1024 * 1024:
        return None
    mask_key = _read_exact(sock, 4) if masked else b"\x00\x00\x00\x00"
    if not mask_key:
        return None
    payload = _read_exact(sock, length) if length > 0 else b""
    if payload is None:
        return None
    if masked:
        unmasked = bytes(payload[i] ^ mask_key[i % 4] for i in range(len(payload)))
        return opcode, unmasked
    return opcode, payload


class LanSyncServer:
    def __init__(
        self,
        identity_manager: WindowsIdentityManager,
        host: str = "0.0.0.0",
        port: int = 47832,
        on_sync_event: Optional[Callable[[Dict[str, Any]], None]] = None,
    ):
        self.identity_manager = identity_manager
        self.host = host
        self.port = port
        self.on_sync_event = on_sync_event
        self._server_sock: Optional[socket.socket] = None
        self._stop = threading.Event()
        self._thread: Optional[threading.Thread] = None
        self._clients_lock = threading.Lock()
        self._active_sessions: list[Dict[str, Any]] = []
        self.bound_port: int = 0
        self.last_heartbeat_ms: int = 0

    def start(self) -> int:
        if self._thread and self._thread.is_alive():
            return self.bound_port
        sock = socket.socket(socket.AF_INET, socket.SOCK_STREAM)
        sock.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
        try:
            sock.bind((self.host, self.port))
        except OSError:
            sock.bind((self.host, 0))
        sock.listen(8)
        sock.settimeout(1.0)
        self._server_sock = sock
        self.bound_port = sock.getsockname()[1]
        self._stop.clear()
        self._thread = threading.Thread(target=self._accept_loop, daemon=True)
        self._thread.start()
        return self.bound_port

    def stop(self) -> None:
        self._stop.set()
        if self._server_sock:
            try:
                self._server_sock.close()
            except OSError:
                pass
            self._server_sock = None
        with self._clients_lock:
            for s in self._active_sessions:
                try:
                    s["sock"].close()
                except OSError:
                    pass
            self._active_sessions.clear()

    def connected_peer_count(self) -> int:
        with self._clients_lock:
            return len(self._active_sessions)

    def broadcast_event(self, event_type: str, payload: Dict[str, Any]) -> int:
        sent = 0
        with self._clients_lock:
            for session in list(self._active_sessions):
                try:
                    seq = session["out_seq"]
                    session["out_seq"] += 1
                    nonce = secrets.token_urlsafe(12)
                    payload_json = json.dumps(payload, separators=(",", ":"))
                    mac_input = f"{seq}|{nonce}|{payload_json}".encode("utf-8")
                    mac_b64 = base64.b64encode(
                        hmac.new(session["hmac_key"], mac_input, hashlib.sha256).digest()
                    ).decode("ascii")
                    env = json.dumps(
                        {
                            "type": event_type,
                            "seq": seq,
                            "nonce": nonce,
                            "payloadJson": payload_json,
                            "hmac": mac_b64,
                        }
                    )
                    session["sock"].sendall(_encode_ws_text_frame(env))
                    sent += 1
                except Exception:
                    pass
        return sent

    def _accept_loop(self) -> None:
        assert self._server_sock is not None
        while not self._stop.is_set():
            try:
                client_sock, _addr = self._server_sock.accept()
            except socket.timeout:
                continue
            except OSError:
                break
            t = threading.Thread(target=self._handle_client, args=(client_sock,), daemon=True)
            t.start()

    def _handle_client(self, sock: socket.socket) -> None:
        session: Optional[Dict[str, Any]] = None
        try:
            sock.settimeout(15.0)
            req_raw = b""
            while b"\r\n\r\n" not in req_raw and len(req_raw) < 16384:
                chunk = sock.recv(4096)
                if not chunk:
                    return
                req_raw += chunk
            lines = req_raw.decode("utf-8", errors="ignore").split("\r\n")
            headers: Dict[str, str] = {}
            for line in lines[1:]:
                if ":" in line:
                    k, v = line.split(":", 1)
                    headers[k.strip().lower()] = v.strip()
            ws_key = headers.get("sec-websocket-key", "")
            if not ws_key:
                sock.sendall(b"HTTP/1.1 400 Bad Request\r\n\r\n")
                return
            accept_val = _ws_accept_key(ws_key)
            resp = (
                "HTTP/1.1 101 Switching Protocols\r\n"
                "Upgrade: websocket\r\n"
                "Connection: Upgrade\r\n"
                f"Sec-WebSocket-Accept: {accept_val}\r\n\r\n"
            )
            sock.sendall(resp.encode("ascii"))

            # First frame must be HELLO
            frame = _read_ws_frame(sock)
            if not frame or frame[0] != 0x1:
                return
            hello = json.loads(frame[1].decode("utf-8"))
            if hello.get("type") != "HELLO":
                return
            peer_id = str(hello.get("deviceId") or "")
            peer_pub_b64 = str(hello.get("identityPub") or "")
            peer_eph_b64 = str(hello.get("ephPub") or "")
            peer_nonce = str(hello.get("nonce") or "")
            peer_sig_b64 = str(hello.get("sig") or "")

            peer_pub_bytes = base64.b64decode(peer_pub_b64.encode("ascii"))
            peer_sig_bytes = base64.b64decode(peer_sig_b64.encode("ascii"))
            hello_signed = f"{peer_id}|{peer_nonce}|{peer_eph_b64}".encode("utf-8")
            if not verify_p256_sha256(peer_pub_bytes, hello_signed, peer_sig_bytes):
                return

            identity = self.identity_manager.get_or_create_identity()
            eph_priv, eph_spki = generate_p256_keypair()
            eph_pub_b64 = base64.b64encode(eph_spki).decode("ascii")
            server_nonce = secrets.token_urlsafe(16)
            ack_signed = f"{server_nonce}|{peer_nonce}|{eph_pub_b64}".encode("utf-8")
            ack_sig_b64 = self.identity_manager.sign_data_b64(ack_signed)

            shared = ecdh_p256_shared_secret(eph_priv, base64.b64decode(peer_eph_b64.encode("ascii")))
            hmac_key = hkdf_sha256(shared, f"{peer_nonce}|{server_nonce}".encode("utf-8"))

            ack = {
                "type": "HELLO_ACK",
                "deviceId": identity.device_id,
                "identityPub": identity.public_key_b64,
                "ephPub": eph_pub_b64,
                "nonce": server_nonce,
                "sig": ack_sig_b64,
            }
            sock.sendall(_encode_ws_text_frame(json.dumps(ack)))
            sock.settimeout(45.0)

            session = {
                "sock": sock,
                "peer_id": peer_id,
                "hmac_key": hmac_key,
                "out_seq": 1,
                "last_in_seq": 0,
                "seen_nonces": set(),
            }
            with self._clients_lock:
                self._active_sessions.append(session)

            while not self._stop.is_set():
                nxt = _read_ws_frame(sock)
                if not nxt:
                    break
                opcode, payload = nxt
                if opcode == 0x8:  # Close
                    break
                if opcode == 0x9:  # Ping
                    sock.sendall(bytes([0x8A, 0]))
                    continue
                if opcode != 0x1:
                    continue
                msg = json.loads(payload.decode("utf-8"))
                seq = int(msg.get("seq", -1))
                nonce = str(msg.get("nonce") or "")
                pjson = str(msg.get("payloadJson") or "")
                hmac_b64 = str(msg.get("hmac") or "")
                if seq <= session["last_in_seq"] or not nonce or nonce in session["seen_nonces"]:
                    continue
                expected = hmac.new(hmac_key, f"{seq}|{nonce}|{pjson}".encode("utf-8"), hashlib.sha256).digest()
                try:
                    actual = base64.b64decode(hmac_b64.encode("ascii"))
                except Exception:
                    continue
                if not hmac.compare_digest(expected, actual):
                    continue
                session["last_in_seq"] = seq
                session["seen_nonces"].add(nonce)
                if len(session["seen_nonces"]) > 512:
                    session["seen_nonces"].clear()

                self.last_heartbeat_ms = int(time.time() * 1000)
                if msg.get("type") == "HEARTBEAT":
                    self.broadcast_event("PONG", {"ts": self.last_heartbeat_ms})
                elif self.on_sync_event is not None:
                    self.on_sync_event({"type": msg.get("type"), "payload": json.loads(pjson)})
        except Exception:
            pass
        finally:
            if session is not None:
                with self._clients_lock:
                    if session in self._active_sessions:
                        self._active_sessions.remove(session)
            try:
                sock.close()
            except OSError:
                pass
