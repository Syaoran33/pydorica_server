"""`/v2/p/chapters`（章节列表那一屏）—— 复读族里第二条改成代码派生的端点。"""

from __future__ import annotations

import json

from . import config, state

PATH = "/v2/p/chapters"

_rows: dict[str, dict] | None = None
_totals: dict[str, int] | None = None
_counts: dict[str, dict] | None = None
_enabled: dict[str, list[str]] | None = None


def _enabled_quest_ids() -> dict[str, list[str]]:
    global _enabled
    if _enabled is None:
        rows = json.loads((config.OUT / "imperium" / "json" / "gamedata.json")
                          .read_text(encoding="utf-8"))["Quests"]
        _enabled = {}
        for r in rows:
            if r.get("enable") is not True:
                continue
            _enabled.setdefault(str(r.get("chapter")), []).append(str(r["id"]))
    return _enabled


def _chapter_counts() -> dict[str, dict]:
    global _counts
    if _counts is None:
        rows = json.loads((config.OUT / "imperium" / "json" / "gamedata.json")
                          .read_text(encoding="utf-8"))["ChapterCount"]
        _counts = {str(r["id"]): r for r in rows}
    return _counts


def _chapter_totals() -> dict[str, int]:
    global _totals
    if _totals is None:
        rows = json.loads((config.OUT / "imperium" / "json" / "gamedata.json")
                          .read_text(encoding="utf-8"))["Quests"]
        _totals = {}
        for r in rows:
            if r.get("enable") is not True:
                continue
            key = str(r.get("chapter"))
            _totals[key] = _totals.get(key, 0) + 1
    return _totals


def _chapters() -> dict[str, dict]:
    global _rows
    if _rows is None:
        rows = json.loads((config.OUT / "imperium" / "json" / "gamedata.json")
                          .read_text(encoding="utf-8"))["Chapters"]
        index = {}
        for r in rows:
            key = str(r["id"])
            if key in index:
                raise RuntimeError(f"Chapters 表里 id {key} 出现两次，按 id 建索引这条就不成立")
            index[key] = r
        _rows = index
    return _rows


CC_FROM_ROW = ("itemIcon", "max", "name", "regainType", "regainValue")

NO_COUNT: dict = {"current": 0, "max": 0, "itemIcon": False, "name": "",
                  "regainType": 0, "regainValue": 0,
                  "price": {"amount": 0, "linkId": "", "payType": 0},
                  "price2": {"amount": 0, "linkId": "", "payType": 0}}


def _count_info(info: dict, row: dict | None) -> dict:
    out: dict = {}
    for key, base_value in info.items():
        if row is None:
            if key in ("price", "price2") and isinstance(base_value, dict):
                const = NO_COUNT[key]
                out[key] = {k: const[k] for k in base_value}
            else:
                out[key] = NO_COUNT.get(key, base_value)
            continue
        if key in CC_FROM_ROW and key in row:
            out[key] = row[key]
        elif key == "price" and isinstance(base_value, dict):
            out[key] = {k: (row[k] if k in row else v) for k, v in base_value.items()}
        elif key == "price2" and isinstance(base_value, dict):
            out[key] = {k: (row[f"{k}2"] if f"{k}2" in row else v) for k, v in base_value.items()}
        else:
            out[key] = base_value
    return out


ZERO_EVENT_CELLS = ("extraCount", "currencyTotalExtraCount", "itemTotalExtraCount")


def derive(plain: bytes) -> tuple[bytes, str | None]:
    table = _chapters()
    totals = _chapter_totals()
    counts = _chapter_counts()
    enabled = _enabled_quest_ids()
    obj = json.loads(plain)
    data = obj.get("data")
    if not isinstance(data, dict) or not isinstance(data.get("chapterInfo"), list):
        return plain, "底本不是 {data:{volumeStates,chapterInfo:[…]}} 那一族"
    need_progress = any(isinstance(e, dict) and "completedQuestCount" in e for e in data["chapterInfo"])
    progress = state.table_or("quests") if need_progress else {}
    if need_progress and not isinstance(progress, dict):
        return plain, "状态里没有 quests 那张表（completedQuestCount 没有出处）"
    for index, element in enumerate(data["chapterInfo"]):
        chapter = element.get("chapter") if isinstance(element, dict) else None
        if not isinstance(chapter, dict):
            return plain, f"第 {index} 个元素没有 chapter 那一格"
        row = table.get(str(chapter.get("id")))
        if row is None:
            return plain, f"第 {index} 个元素的 chapter.id 在 Chapters 表里没有"
        absent = [k for k in chapter if k not in row]
        if absent:
            return plain, f"第 {index} 个元素有表里没有的列 " + "/".join(absent)
        element["chapter"] = {k: row[k] for k in chapter}
        if "totalQuestCount" in element:
            element["totalQuestCount"] = totals.get(str(row["id"]), 0)
        if "completedQuestCount" in element:
            element["completedQuestCount"] = sum(
                1 for quest_id in enabled.get(str(row["id"]), ())
                if isinstance(progress.get(quest_id), dict)
                and progress[quest_id].get("win", 0) >= 1)
        info = element.get("chapterCountInfo")
        if isinstance(info, dict):
            cid = str(chapter.get("chapterCountId"))
            if cid == "":
                element["chapterCountInfo"] = _count_info(info, None)
            else:
                cc_row = counts.get(cid)
                if cc_row is None:
                    return plain, f"第 {index} 个元素的 chapterCountId 在 ChapterCount 表里没有"
                element["chapterCountInfo"] = _count_info(info, cc_row)
        event = element.get("eventData")
        if isinstance(event, dict):
            for key in ZERO_EVENT_CELLS:
                if key in event:
                    event[key] = 0
    return json.dumps(obj, separators=(",", ":"), ensure_ascii=False).encode("utf-8"), None
