"""`/p/gashapons/detail` 按请求体里的 `packId` 挑对应那一份样本。"""

from __future__ import annotations

import json

from . import config, envelope, gashapool

PATH = "/p/gashapons/detail"
_SUFFIX = "~p~gashapons~detail~200.plain"

_index: dict[str, tuple[bytes, str]] | None = None


def _scan() -> dict[str, tuple[bytes, str]]:
    global _index
    if _index is not None:
        return _index
    out: dict[str, tuple[bytes, str]] = {}
    for p in sorted(config.RELAY.glob("*" + _SUFFIX)):
        stem = p.name[: -len(".plain")]
        req = config.RELAY / (stem[: stem.rfind("~")] + "~req")
        if not req.is_file():
            continue
        pid = _pack_id(req.read_bytes())
        if pid is None:
            continue
        out.setdefault(pid, (p.read_bytes(), stem))
    _index = out
    return out


def _pack_id(raw: bytes) -> str | None:
    if not raw:
        return None
    plain = envelope.unseal(raw)
    if plain is None:
        return None
    try:
        doc = json.loads(plain)
    except ValueError:
        return None
    if not isinstance(doc, dict) or "packId" not in doc:
        return None
    return str(doc["packId"])


def pick(body: bytes) -> tuple[bytes, str, str] | None:
    pid = _pack_id(body)
    if pid is None:
        return None
    hit = _scan().get(pid)
    if hit is not None:
        return hit[0], hit[1], pid
    src = gashapool.alias(pid)
    if src is None:
        return None
    hit = _scan().get(src)
    if hit is None:
        return None
    return hit[0], hit[1], f"{pid}→{src}"
