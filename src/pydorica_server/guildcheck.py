"""`/guild/check`（查询账号所属公会）—— 整发不读归档、只由状态拼出的端点。"""

from __future__ import annotations

import json

from . import state

PATH = "/guild/check"
CELL = "guildId"

_MISSING = object()


def render() -> bytes | None:
    value = state.table_or(CELL, _MISSING)
    if value is _MISSING or not isinstance(value, str):
        return None
    return json.dumps({"data": {CELL: value}},
                      separators=(",", ":"), ensure_ascii=False).encode("utf-8")
