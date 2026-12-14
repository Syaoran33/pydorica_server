"""B 档响应合成：从配置表 + 状态生成结构合法的读端点响应，不读归档。

只在归档缺失时启用；有归档时仍以归档为准。写端点与账号/认证层不走这里。

合成的原则：
- 键名、类型、嵌套层级必须与线上一致（这些静态可推导）；
- 值用合法初值（0 / 空串 / 空映射），真值由状态覆盖层与后续差分填入；
- 缺配置表时返回 None，让调用方照旧 404，不制造半个响应。
"""

from __future__ import annotations

import json
import os

from . import config

_GAMEDATA: dict | None = None


def enabled() -> bool:
    return os.environ.get("PYDORICA_SYNTH", "1") != "0"


def _tables() -> dict:
    global _GAMEDATA
    if _GAMEDATA is None:
        path = config.OUT / "imperium" / "json" / "gamedata.json"
        if not path.is_file():
            return {}
        _GAMEDATA = json.loads(path.read_text(encoding="utf-8"))
    return _GAMEDATA


def _dump(obj: dict) -> bytes:
    return json.dumps(obj, separators=(",", ":"), ensure_ascii=False).encode("utf-8")


def _chapters() -> bytes | None:
    g = _tables()
    if not all(k in g for k in ("Chapters", "ChapterCount", "Quests")):
        return None
    chapters = {str(r["id"]): r for r in g["Chapters"]}
    counts = {str(r["id"]): r for r in g["ChapterCount"]}
    totals: dict[str, int] = {}
    for r in g["Quests"]:
        if r.get("enable") is True:
            key = str(r.get("chapter"))
            totals[key] = totals.get(key, 0) + 1
    rows = []
    for cid, row in chapters.items():
        if row.get("enable") is not True:
            continue
        count_id = str(row.get("chapterCountId") or "")
        cc = counts.get(count_id, {})
        rows.append({
            "chapter": {k: row.get(k, "") for k in _CHAPTER_KEYS},
            "chapterCountInfo": {k: cc.get(k, 0) for k in _COUNT_KEYS},
            "eventData": {k: 0 for k in _EVENT_KEYS},
            "state": 0,
            "chapterState": 0,
            "totalQuestCount": totals.get(cid, 0),
            "completedQuestCount": 0,
            "isRewarded": False,
            "rewards": [],
        })
    volumes = sorted({str(r["volume"]) for r in chapters.values()
                      if r.get("enable") is True and "volume" in r})
    return _dump({"data": {"volumeStates": {v: 0 for v in volumes},
                           "chapterInfo": rows}})


# 这些列名来自客户端响应形状；缺列时给空串/0，不猜语义。
_CHAPTER_KEYS = ("id", "category", "group", "name", "title", "titleIsHide",
                 "titleViewType", "timeDisplay", "countDisplay", "mainImage",
                 "enable", "isLock", "order", "dailyCount", "rewardGroupType",
                 "rewardGroupId", "visibleCondition", "param1", "unlockCondition",
                 "param2", "unlockText", "progress", "volume", "isShowCountdown",
                 "dropGroupID", "dummyQuestCount", "isDiligentEnable",
                 "chapterCountId", "battlefieldId", "mainImageType", "mainImageIcons")
_COUNT_KEYS = ("regainType", "regainValue", "untilRegain", "current", "max",
               "itemIcon", "name", "price", "price2")
_EVENT_KEYS = ("category", "effectValue", "beginTime", "endTime",
               "dailyCount", "extraCount", "currencyTotalExtraCount",
               "itemTotalExtraCount")


def _items() -> bytes | None:
    g = _tables()
    if "Items" not in g:
        return None
    ids = {str(r["id"]) for r in g["Items"] if "id" in r}
    return _dump({"data": {
        "items": {i: {"id": i, "count": 0, "total": 0} for i in ids},
        "itemTotals": {i: 0 for i in ids},
    }})


def _config() -> bytes | None:
    return _dump({"data": {"isWorldLeaderboardTeamHidden": False,
                           "isGuildLeaderboardTeamHidden": False}})


def _banners() -> bytes | None:
    return _dump({"data": {"banners": []}})


def _triggers() -> bytes | None:
    return _dump({"data": {"ids": []}})


def _achievements() -> bytes | None:
    g = _tables()
    if "AdventureAchievements" not in g:
        return None
    pack = {}
    for r in g["AdventureAchievements"]:
        pack[str(r["id"])] = {"id": str(r["id"]), "current": 0, "target": 0,
                              "status": 0, "createdAt": 0, "unlockedAt": 0, "updatedAt": 0}
    return _dump({"data": {"achievementPack": pack}})


def _refundable() -> bytes | None:
    return _dump({"data": {"refundableSkillIds": {}}})


def _ly_button() -> bytes | None:
    return _dump({"data": {"state": False, "url": "", "welfareText": ""}})


def _chapter() -> bytes | None:
    g = _tables()
    if "Quests" not in g:
        return None
    rows = []
    for r in g["Quests"]:
        if r.get("enable") is not True:
            continue
        row = {k: str(r.get(k, "")) if isinstance(r.get(k), str) else r.get(k, "")
               for k in _CHAPTER_ROW_KEYS if k != "reward"}
        row["reward"] = {k: 0 for k in ("expPlayer", "expHero", "soul", "coin", "ring")}
        rows.append(row)
    return _dump({"data": {
        "questInfos": rows,
        "forcedLeaveChapterId": "",
        "diligent": 0,
        "diligentUnlockedOrderGroups": [],
    }})


_CHAPTER_ROW_KEYS = ("id", "name", "requireQuestId", "levelId", "sceneId",
                     "heroLimitId", "questLocation", "subTitle", "chapter",
                     "displayDropItem", "displayDropText", "recommendLevel",
                     "questModeIds", "order", "achievementId", "blessGroupId",
                     "stars", "win", "reward")


HANDLERS = {
    "/v2/p/chapters": _chapters,
    "/p/items": _items,
    "/p/config": _config,
    "/p/banners": _banners,
    "/p/triggers": _triggers,
    "/p/adv/achievements": _achievements,
    "/p/refundable/skillIds": _refundable,
    "/p/ly/button_state": _ly_button,
    "/p/chapter": _chapter,
}


def render(path: str) -> bytes | None:
    """返回明文；None = 没有静态出处，调用方照旧 404。"""
    if not enabled():
        return None
    fn = HANDLERS.get(path)
    return fn() if fn else None
