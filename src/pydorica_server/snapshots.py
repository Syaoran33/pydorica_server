"""第 2、3 层的字节来源：数据目录 ``replay/`` 里那些线上取到过、并按规格命名的响应存档。"""

from __future__ import annotations

import os
import re
from typing import NamedTuple

from . import config

_LIMIT = 113
_STATUS = re.compile(r"~(2\d\d)\.resp$")


class Snap(NamedTuple):
    stem: str
    status: int
    body: bytes
    plain: bytes | None


class _Entry(NamedTuple):
    mtime: float
    name: str
    key: str
    status: int


_index: list[_Entry] | None = None


def _base(host: str, path: str) -> str:
    return f"{host}{path.split('?', 1)[0]}".replace("/", "~")[:_LIMIT]


def _scan(refresh: bool = False) -> list[_Entry]:
    global _index
    if _index is None or refresh:
        if not config.REPLAY.is_dir():
            return []
        out = []
        for name in os.listdir(config.REPLAY):
            m = _STATUS.search(name)
            if m:
                out.append(_Entry(os.stat(config.REPLAY / name).st_mtime, name,
                                  name[7: m.start()], int(m.group(1))))
        _index = out
    return _index


def _query(base: str, key: str) -> bool:
    return key.startswith(base + "_") and "=" in key[len(base) + 1:]


def plains(host: str, path: str) -> list[bytes]:
    base = _base(host, path)
    hits = sorted((e for e in _scan() if e.key == base or _query(base, e.key)),
                  key=lambda e: -e.mtime)
    out = []
    for e in hits:
        plain = config.REPLAY / f"{e.name[: -len('.resp')]}.plain"
        if plain.is_file():
            out.append(plain.read_bytes())
    return out


class Pair(NamedTuple):
    mtime: float
    stem: str
    req: bytes | None
    plain: bytes


def pairs(host: str, path: str) -> list[Pair]:
    base = _base(host, path)
    out = []
    for e in sorted((e for e in _scan() if e.key == base or _query(base, e.key)),
                    key=lambda e: -e.mtime):
        stem = e.name[: -len(".resp")]
        plain = config.REPLAY / f"{stem}.plain"
        if not plain.is_file():
            continue
        status = f"~{e.status}"
        req = config.REPLAY / f"{stem[: -len(status)]}~req.plain"
        out.append(Pair(e.mtime, stem, req.read_bytes() if req.is_file() else None,
                        plain.read_bytes()))
    return out


def find(host: str, path: str) -> Snap | None:
    base = _base(host, path)
    for attempt in (0, 1):
        hit = max((e for e in _scan() if e.key == base or _query(base, e.key)), default=None)
        if hit is None:
            return None
        body = config.REPLAY / hit.name
        if body.is_file():
            stem = hit.name[: -len(".resp")]
            plain = config.REPLAY / f"{stem}.plain"
            return Snap(
                stem=stem,
                status=hit.status,
                body=body.read_bytes(),
                plain=plain.read_bytes() if plain.is_file() else None,
            )
        _scan(refresh=True)
    return None
