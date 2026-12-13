"""`/p/point_events`（积分活动界面）—— 响应整发由代码派生，不读参考响应。"""

from __future__ import annotations

import json
from typing import NamedTuple

from . import config, envelope, state

PATH = "/p/point_events"
REQUEST_KEY = "rewardGroupId"
CELL = "events"
PROGRESS_CELL = "events"

KEYS = ("id", "targetType", "targetLinkId", "current", "target", "rewarded", "targetItemId")


class Derived(NamedTuple):
    body: bytes | None
    why: str | None
    refuse: bool = False


_groups: dict[str, list[dict]] | None = None
_MISS = object()


def _by_group() -> dict[str, list[dict]]:
    global _groups
    if _groups is None:
        rows = json.loads((config.OUT / "imperium" / "json" / "gamedata.json")
                          .read_text(encoding="utf-8"))["RewardGroups"]
        out: dict[str, list[dict]] = {}
        for r in rows:
            out.setdefault(str(r[REQUEST_KEY]), []).append(r)
        _groups = out
    return _groups


def request_group(body: bytes) -> str | None:
    if not body:
        return None
    try:
        dto = json.loads(envelope.unseal(body))
    except Exception:
        return None
    if not isinstance(dto, dict):
        return None
    got = dto.get(REQUEST_KEY)
    return got if isinstance(got, str) else None


def render(group: str) -> Derived:
    rows = _by_group().get(group)
    if rows is None:
        return Derived(None, "表里没有这一组", True)
    if any(r.get("targetType") != -1 or (r.get("targetLinkId") or "") != "" for r in rows):
        return Derived(None, "这一组有没量过那两格的行", True)
    progress = state.table_or(PROGRESS_CELL, _MISS)
    if progress is _MISS:
        return Derived(None, "缺料", False)
    if not isinstance(progress, dict):
        return Derived(None, "那一格不是表", False)
    mine = progress.get(group)
    done = {str(r["id"]): r for r in mine if isinstance(r, dict)} if isinstance(mine, list) else {}
    events = []
    for r in rows:
        rid = str(r["id"])
        had = done.get(rid)
        events.append({
            "id": rid,
            "targetType": 0,
            "targetLinkId": str(r["targetItemId"]),
            "current": had.get("current", 0) if had else 0,
            "target": r["targetCount"],
            "rewarded": had.get("rewarded", False) if had else False,
            "targetItemId": str(r["targetItemId"]),
        })
    body = json.dumps({"data": {CELL: events}}, separators=(",", ":"),
                      ensure_ascii=False).encode("utf-8")
    return Derived(body, None, False)
