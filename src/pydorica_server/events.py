"""`/p/events`（活动列表那一屏）—— 复读族里**第一条答复取决于请求体**的 path。"""

from __future__ import annotations

import json

from . import config, envelope, snapshots

PATH = "/p/events"
CELL = "events"

KEYS = ("category", "effectValue", "beginTime", "endTime",
        "dailyCount", "extraCount", "currencyTotalExtraCount", "itemTotalExtraCount")

ZERO_CELLS = ("dailyCount", "extraCount", "currencyTotalExtraCount", "itemTotalExtraCount")

_pool: dict[str, tuple[bytes, str]] | None = None


def request_category(body: bytes) -> str | None:
    if not body:
        return None
    try:
        dto = json.loads(envelope.unseal(body))
    except Exception:
        return None
    if not isinstance(dto, dict):
        return None
    got = dto.get("category")
    return got if isinstance(got, str) else None


def _category_of(req: bytes | None, rows: list) -> str | None:
    if rows:
        cats = {row.get("category") for row in rows if isinstance(row, dict)}
        if len(cats) != 1 or next(iter(cats), None) is None:
            return None
        got = next(iter(cats))
        return got if isinstance(got, str) else None
    if req is None:
        return None
    try:
        dto = json.loads(req)
    except Exception:
        return None
    got = dto.get("category") if isinstance(dto, dict) else None
    return got if isinstance(got, str) else None


def pool() -> dict[str, tuple[bytes, str]]:
    global _pool
    if _pool is None:
        found: dict[str, tuple[bytes, str]] = {}
        for _mtime, stem, req, plain in snapshots.pairs(config.API_HOST, PATH):
            rows = json.loads(plain).get("data", {}).get(CELL)
            if not isinstance(rows, list):
                continue
            cat = _category_of(req, rows)
            if cat is not None and cat not in found:
                found[cat] = (plain, stem)
        _pool = found
    return _pool


def pick(category: str) -> tuple[bytes, str] | None:
    return pool().get(category)


def derive(plain: bytes, category: str) -> tuple[bytes, str | None]:
    obj = json.loads(plain)
    data = obj.get("data")
    if not isinstance(data, dict) or not isinstance(data.get(CELL), list):
        return plain, "底本不是 {data:{events:[…]}} 那一族"
    rebuilt = []
    for index, row in enumerate(data[CELL]):
        if not isinstance(row, dict):
            return plain, f"第 {index} 个元素不是对象"
        if tuple(row) != KEYS:
            return plain, f"第 {index} 个元素的键名或键序不是量过的那 8 格"
        rebuilt.append({**row, "category": category, **{key: 0 for key in ZERO_CELLS}})
    data[CELL] = rebuilt
    return json.dumps(obj, separators=(",", ":"), ensure_ascii=False).encode("utf-8"), None
