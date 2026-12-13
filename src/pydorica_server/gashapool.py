"""把赋魂面板里的**一个池换成新壳**：复制一个现成的池、换个 id 重新挂上去。"""

from __future__ import annotations

import re

PATH = "/p/store/gashapons"

POOLS = [
    {"id": "9001", "from": "180"},
]

_ARRAY = re.compile(r'"gashaponPacks"\s*:\s*\[')


def alias(pid: str) -> str | None:
    for p in POOLS:
        if p["id"] == pid:
            return p["from"]
    return None


def dump() -> str:
    import json

    return json.dumps({"pools": POOLS}, ensure_ascii=False, indent=1) + "\n"


def _skip_string(s: str, i: int) -> int:
    i += 1
    n = len(s)
    while i < n:
        c = s[i]
        if c == "\\":
            i += 2
            continue
        if c == '"':
            return i + 1
        i += 1
    return n


def _object_spans(s: str, start: int) -> list[tuple[int, int]]:
    spans: list[tuple[int, int]] = []
    depth = 0
    begin = -1
    i = start
    n = len(s)
    while i < n:
        c = s[i]
        if c == '"':
            i = _skip_string(s, i)
            continue
        if c in "{[":
            if depth == 0 and c == "{":
                begin = i
            depth += 1
        elif c in "}]":
            depth -= 1
            if depth == 0 and begin >= 0:
                spans.append((begin, i + 1))
                begin = -1
            elif depth < 0:
                break
        i += 1
    return spans


def append(plain: bytes) -> tuple[bytes, int]:
    if not POOLS:
        return plain, 0
    try:
        s = plain.decode("utf-8")
    except UnicodeDecodeError:
        return plain, 0
    m = _ARRAY.search(s)
    if m is None:
        return plain, 0
    spans = _object_spans(s, m.end())
    if not spans:
        return plain, 0
    edits: list[tuple[int, int, str]] = []
    for spec in POOLS:
        src = next((sp for sp in spans if f'"id":"{spec["from"]}"' in s[sp[0]:sp[1]]), None)
        if src is None:
            continue
        obj = s[src[0]:src[1]]
        obj = obj.replace(f'"id":"{spec["from"]}"', f'"id":"{spec["id"]}"', 1)
        if "order" in spec:
            obj, k = re.subn(r'"order":\s*-?\d+', f'"order":{spec["order"]}', obj, count=1)
            if k != 1:
                continue
        edits.append((src[0], src[1], obj))
    if not edits:
        return plain, 0
    for a, b, obj in sorted(edits, reverse=True):
        s = s[:a] + obj + s[b:]
    return s.encode("utf-8"), len(edits)
