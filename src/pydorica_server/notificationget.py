"""`/p/notification/get`（主城红点面板的展开请求）。"""

from __future__ import annotations

import json

from . import config, envelope, snapshots

PATH = "/p/notification/get"
REQUEST_KEY = "topics"
CELL = "notificationInfos"

_pool: dict[str, tuple[bytes, str]] | None = None


ABSENT = object()


def request_topics(body: bytes) -> object:
    if not body:
        return None
    try:
        dto = json.loads(envelope.unseal(body))
    except Exception:
        return None
    if not isinstance(dto, dict) or REQUEST_KEY not in dto:
        return ABSENT
    return dto[REQUEST_KEY]


def parent_of(cells: dict) -> str | None:
    parents = set()
    for key in cells:
        if "_" not in key:
            return None
        parents.add(key.rsplit("_", 1)[0])
    return parents.pop() if len(parents) == 1 else None


def pool() -> dict[str, tuple[bytes, str]]:
    global _pool
    if _pool is None:
        found: dict[str, tuple[bytes, str]] = {}
        for _mtime, stem, _req, plain in snapshots.pairs(config.API_HOST, PATH):
            cells = json.loads(plain).get("data", {}).get(CELL)
            if not isinstance(cells, dict) or not cells:
                continue
            parent = parent_of(cells)
            if parent is not None and parent not in found:
                found[parent] = (plain, stem)
        _pool = found
    return _pool


def pick(topic: object) -> tuple[bytes, str] | None:
    return pool().get(topic) if isinstance(topic, str) else None
