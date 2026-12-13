"""`/p/mails`（邮件那一屏）—— 复读族第三条：**整发体都是状态的两格**。"""

from __future__ import annotations

import json

from . import state

PATH = "/p/mails"
KEYS = ("newMails", "readMails")

_ESCAPE = ((b"<", b"\\u003c"), (b">", b"\\u003e"), (b"&", b"\\u0026"))


def escape(body: bytes) -> bytes:
    for ch, repl in _ESCAPE:
        body = body.replace(ch, repl)
    return body


_MISSING = object()


def render() -> bytes | None:
    cells = {}
    for name in KEYS:
        got = state.table_or(name, _MISSING)
        if got is _MISSING:
            return None
        cells[name] = got
    return escape(json.dumps({"data": cells}, separators=(",", ":"),
                             ensure_ascii=False).encode("utf-8"))
