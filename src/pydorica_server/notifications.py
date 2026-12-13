"""`/p/notifications`（各面板红点）—— 响应体完全由请求体派生，不读参考响应。"""

from __future__ import annotations

import json
from typing import NamedTuple

from . import envelope

PATH = "/p/notifications"
REQUEST_KEY = "topics"
CELL = "notifications"


class Derived(NamedTuple):
    body: bytes | None
    why: str | None
    refuse: bool = False


def derive(body: bytes) -> Derived:
    if not body:
        return Derived(None, "无体", False)
    try:
        dto = json.loads(envelope.unseal(body))
    except Exception:
        return Derived(None, "无体", False)
    if not isinstance(dto, dict) or REQUEST_KEY not in dto:
        return Derived(None, "那一格整个没有", True)
    return render(dto.get(REQUEST_KEY))


def render(topics: object) -> Derived:
    if not isinstance(topics, list):
        return Derived(None, "那一格不是列表", True)
    if not topics:
        return Derived(None, "空列表没量过", True)
    if any(not isinstance(t, str) for t in topics):
        return Derived(None, "列表里有非字符串", True)
    cells = {t: 0 for t in sorted(set(topics))}
    body = json.dumps({"data": {CELL: cells}}, separators=(",", ":"),
                      ensure_ascii=False).encode("utf-8")
    return Derived(body, None, False)
