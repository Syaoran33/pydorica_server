"""业务层信封：``{"sign": base64(IV ‖ AES-128-CBC(明文))}``。"""

from __future__ import annotations

import base64
import json
import os

from Crypto.Cipher import AES

from . import config

_BLOCK = 16


def key() -> bytes:
    return config.aes_key()


def seal(plain: bytes) -> bytes:
    pad = _BLOCK - len(plain) % _BLOCK
    iv = os.urandom(_BLOCK)
    ct = AES.new(key(), AES.MODE_CBC, iv).encrypt(plain + bytes([pad]) * pad)
    return json.dumps({"sign": base64.b64encode(iv + ct).decode()},
                      separators=(",", ":")).encode()


def unseal(raw: bytes) -> bytes | None:
    try:
        env = json.loads(raw)["sign"]
        packed = base64.b64decode(env)
    except Exception:
        return None
    if len(packed) < _BLOCK or len(packed) % _BLOCK:
        return None
    pt = AES.new(key(), AES.MODE_CBC, packed[:_BLOCK]).decrypt(packed[_BLOCK:])
    return pt[: -pt[-1]]


def dto_keys(raw: bytes) -> list[str] | None:
    if not raw:
        return None
    plain = unseal(raw)
    try:
        doc = json.loads(plain if plain is not None else raw)
    except Exception:
        return None
    return sorted(doc) if isinstance(doc, dict) else None


SCALAR_LOG = {
    "/p/store": ("storeType",),
    "/p/store/buy": ("storeType", "shelfNo", "unitGain", "count", "itemCount"),
    "/p/quest/enter": ("questId", "partyIndex"),
    "/p/quest/scene": ("questType", "switchSceneId"),
    "/p/quest/leave": ("questId", "result"),
}
_SUB_KEYS = ("giveType", "linkId", "amount", "count")


def _short(v) -> bool:
    return isinstance(v, (int, bool)) or (isinstance(v, str) and len(v) <= 16)


def dto_scalar(raw: bytes, keys) -> dict | None:
    if not raw or not keys:
        return None
    plain = unseal(raw)
    try:
        doc = json.loads(plain if plain is not None else raw)
    except Exception:
        return None
    if not isinstance(doc, dict):
        return None
    out = {}
    for k in keys:
        v = doc.get(k)
        if _short(v):
            out[k] = v
        elif isinstance(v, dict):
            out[k] = {s: w for s, w in v.items() if s in _SUB_KEYS and _short(w)}
    return out or None
