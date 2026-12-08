"""Pure-Python stdlib EC P-256 (secp256r1) identity, ECDSA signing, ECDH, and HKDF-SHA256.

Zero external pip dependencies! Produces standard ASN.1 X.509 SubjectPublicKeyInfo (DER)
keys and ASN.1 DER ECDSA signatures directly interoperable with Android Keystore / JCA
`SHA256withECDSA` and `ECDH`.
"""

from __future__ import annotations

import base64
from dataclasses import dataclass
import hashlib
import hmac
import json
from pathlib import Path
import secrets
from typing import Optional, Tuple

from dpapi_store import DpapiSecretStore

# NIST P-256 domain parameters
_P = 0xFFFFFFFF00000001000000000000000000000000FFFFFFFFFFFFFFFFFFFFFFFF
_A = -3 % _P
_B = 0x5AC635D8AA3A93E7B3EBBD55769886BC651D06B0CC53B0F63BCE3C3E27D2604B
_N = 0xFFFFFFFF00000000FFFFFFFFFFFFFFFFBCE6FAADA7179E84F3B9CAC2FC632551
_GX = 0x6B17D1F2E12C4247F8BCE6E563A440F277037D812DEB33A0F4A13945D898C296
_GY = 0x4FE342E2FE1A7F9B8EE7EB4A7C0F9E162BCE33576B315ECECBB6406837BF51F5
_G = (_GX, _GY)

# X.509 SubjectPublicKeyInfo prefix for uncompressed secp256r1 point (65 bytes: 0x04 + X + Y)
_P256_SPKI_PREFIX = bytes.fromhex(
    "3059301306072a8648ce3d020106082a8648ce3d030107034200"
)


def _point_add(p1: Optional[Tuple[int, int]], p2: Optional[Tuple[int, int]]) -> Optional[Tuple[int, int]]:
    if p1 is None:
        return p2
    if p2 is None:
        return p1
    x1, y1 = p1
    x2, y2 = p2
    if x1 == x2:
        if (y1 + y2) % _P == 0:
            return None
        lam = ((3 * x1 * x1 + _A) * pow((2 * y1) % _P, -1, _P)) % _P
    else:
        lam = ((y2 - y1) * pow((x2 - x1) % _P, -1, _P)) % _P
    x3 = (lam * lam - x1 - x2) % _P
    y3 = (lam * (x1 - x3) - y1) % _P
    return (x3, y3)


def _scalar_mul(k: int, point: Tuple[int, int] = _G) -> Tuple[int, int]:
    res: Optional[Tuple[int, int]] = None
    addend: Optional[Tuple[int, int]] = point
    scalar = k % _N
    while scalar > 0:
        if scalar & 1:
            res = _point_add(res, addend)
        addend = _point_add(addend, addend)
        scalar >>= 1
    assert res is not None
    return res


def _encode_der_int(val: int) -> bytes:
    b = val.to_bytes((val.bit_length() + 7) // 8 or 1, "big")
    if b[0] & 0x80:
        b = b"\x00" + b
    return b"\x02" + bytes([len(b)]) + b


def _encode_der_sig(r: int, s: int) -> bytes:
    body = _encode_der_int(r) + _encode_der_int(s)
    return b"\x30" + bytes([len(body)]) + body


def _decode_der_sig(der: bytes) -> Tuple[int, int]:
    if len(der) < 8 or der[0] != 0x30:
        raise ValueError("Invalid DER ECDSA signature")
    idx = 2
    if der[idx] != 0x02:
        raise ValueError("Missing r integer")
    r_len = der[idx + 1]
    r = int.from_bytes(der[idx + 2 : idx + 2 + r_len], "big")
    idx += 2 + r_len
    if der[idx] != 0x02:
        raise ValueError("Missing s integer")
    s_len = der[idx + 1]
    s = int.from_bytes(der[idx + 2 : idx + 2 + s_len], "big")
    return r, s


def generate_p256_keypair() -> Tuple[int, bytes]:
    d = 1 + secrets.randbelow(_N - 1)
    x, y = _scalar_mul(d)
    spki = _P256_SPKI_PREFIX + b"\x04" + x.to_bytes(32, "big") + y.to_bytes(32, "big")
    return d, spki


def spki_to_point(spki_bytes: bytes) -> Tuple[int, int]:
    if not spki_bytes.startswith(_P256_SPKI_PREFIX) or len(spki_bytes) != len(_P256_SPKI_PREFIX) + 65:
        raise ValueError("Unsupported EC public key format; expected P-256 SPKI")
    uncompressed = spki_bytes[len(_P256_SPKI_PREFIX) :]
    if uncompressed[0] != 0x04:
        raise ValueError("Expected uncompressed EC point")
    x = int.from_bytes(uncompressed[1:33], "big")
    y = int.from_bytes(uncompressed[33:65], "big")
    return x, y


def sign_p256_sha256(private_scalar: int, data: bytes) -> bytes:
    z = int.from_bytes(hashlib.sha256(data).digest(), "big")
    while True:
        k = 1 + secrets.randbelow(_N - 1)
        x, _ = _scalar_mul(k)
        r = x % _N
        if r == 0:
            continue
        s = (pow(k, -1, _N) * (z + r * private_scalar)) % _N
        if s == 0:
            continue
        if s > _N // 2:
            s = _N - s
        return _encode_der_sig(r, s)


def verify_p256_sha256(spki_bytes: bytes, data: bytes, der_sig: bytes) -> bool:
    try:
        pub_point = spki_to_point(spki_bytes)
        r, s = _decode_der_sig(der_sig)
        if not (1 <= r < _N and 1 <= s < _N):
            return False
        z = int.from_bytes(hashlib.sha256(data).digest(), "big")
        w = pow(s, -1, _N)
        u1 = (z * w) % _N
        u2 = (r * w) % _N
        p1 = _scalar_mul(u1, _G)
        p2 = _scalar_mul(u2, pub_point)
        pt = _point_add(p1, p2)
        if pt is None:
            return False
        return (pt[0] % _N) == r
    except Exception:
        return False


def ecdh_p256_shared_secret(private_scalar: int, peer_spki_bytes: bytes) -> bytes:
    peer_point = spki_to_point(peer_spki_bytes)
    shared_x, _ = _scalar_mul(private_scalar, peer_point)
    return shared_x.to_bytes(32, "big")


def hkdf_sha256(ikm: bytes, salt: bytes, info: bytes = b"nova-lan-session-v1", length: int = 32) -> bytes:
    eff_salt = salt if salt else b"\x00" * 32
    prk = hmac.new(eff_salt, ikm, hashlib.sha256).digest()
    okm = bytearray()
    t = b""
    counter = 1
    while len(okm) < length:
        t = hmac.new(prk, t + info + bytes([counter]), hashlib.sha256).digest()
        okm.extend(t)
        counter += 1
    return bytes(okm[:length])


def compute_fingerprint(spki_bytes: bytes) -> str:
    digest = hashlib.sha256(spki_bytes).digest()[:6]
    return ":".join(f"{b:02X}" for b in digest)


@dataclass(frozen=True)
class WindowsDeviceIdentity:
    device_id: str
    device_name: str
    public_key_b64: str
    fingerprint: str
    storage_backend: str


class WindowsIdentityManager:
    """Single immutable physical Windows identity shared across Companion, Chrome Extension, and NOVA Desk."""

    SECRET_PRIV_KEY = "win_p256_private_hex"
    SECRET_PUB_KEY = "win_p256_public_spki_b64"
    SECRET_DEVICE_ID = "win_physical_device_id"
    SECRET_BRIDGE_TOKEN = "win_local_bridge_bearer"

    def __init__(self, data_dir: Path, device_name: str = "HP EliteBook G6"):
        self.data_dir = Path(data_dir)
        self.device_name = device_name
        self.dpapi = DpapiSecretStore(self.data_dir)
        self.public_meta_file = self.data_dir / "vault" / "device_identity_pub.json"

    def get_or_create_identity(self, preferred_device_id: str = "") -> WindowsDeviceIdentity:
        existing_id = self.dpapi.get_secret(self.SECRET_DEVICE_ID)
        priv_hex = self.dpapi.get_secret(self.SECRET_PRIV_KEY)
        pub_b64 = self.dpapi.get_secret(self.SECRET_PUB_KEY)

        if not existing_id:
            clean_pref = (preferred_device_id or "").strip()
            if clean_pref and clean_pref != "windows_pc_01":
                existing_id = clean_pref
            else:
                existing_id = "nova_win_" + secrets.token_hex(8)
            self.dpapi.set_secret(self.SECRET_DEVICE_ID, existing_id)

        if not priv_hex or not pub_b64:
            priv_scalar, spki = generate_p256_keypair()
            priv_hex = f"{priv_scalar:064x}"
            pub_b64 = base64.b64encode(spki).decode("ascii")
            self.dpapi.set_secret(self.SECRET_PRIV_KEY, priv_hex)
            self.dpapi.set_secret(self.SECRET_PUB_KEY, pub_b64)

        spki_bytes = base64.b64decode(pub_b64.encode("ascii"))
        fp = compute_fingerprint(spki_bytes)

        self.public_meta_file.parent.mkdir(parents=True, exist_ok=True)
        self.public_meta_file.write_text(
            json.dumps(
                {
                    "deviceId": existing_id,
                    "deviceName": self.device_name,
                    "publicKeyBase64": pub_b64,
                    "fingerprint": fp,
                    "storageBackend": self.dpapi.backend_label,
                },
                indent=2,
            ),
            encoding="utf-8",
        )
        return WindowsDeviceIdentity(
            device_id=existing_id,
            device_name=self.device_name,
            public_key_b64=pub_b64,
            fingerprint=fp,
            storage_backend=self.dpapi.backend_label,
        )

    def sign_data_b64(self, data: bytes) -> str:
        self.get_or_create_identity()
        priv_hex = self.dpapi.get_secret(self.SECRET_PRIV_KEY) or ""
        priv_scalar = int(priv_hex, 16)
        sig_der = sign_p256_sha256(priv_scalar, data)
        return base64.b64encode(sig_der).decode("ascii")

    def get_or_create_bridge_token(self) -> str:
        tok = self.dpapi.get_secret(self.SECRET_BRIDGE_TOKEN)
        if not tok:
            tok = secrets.token_urlsafe(32)
            self.dpapi.set_secret(self.SECRET_BRIDGE_TOKEN, tok)
        return tok
