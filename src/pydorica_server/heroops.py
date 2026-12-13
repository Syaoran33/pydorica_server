"""英雄成长写侧：升级、升阶、技能升级、召唤（合成）。"""


from __future__ import annotations

import json

from . import config, reward, state

PATHS = ("/p/hero/levelup", "/p/hero/rankup", "/p/skill_level/upgrade", "/p/sublimation",
         "/p/hero/summon")

MAX_RANK = 5
MAX_SUBRANK = 20

_cache: dict[str, object] = {}


def _table(name: str) -> list[dict]:
    rows = _cache.get(name)
    if rows is None:
        rows = json.loads((config.OUT / "imperium" / "json" / "gamedata.json")
                          .read_text(encoding="utf-8"))[name]
        _cache[name] = rows
    return rows


def _curve() -> list[tuple[int, int]]:
    rows = _cache.get("curve")
    if rows is None:
        rows = sorted((int(r["heroexp"]), int(r["level"])) for r in _table("LevelUps"))
        _cache["curve"] = rows
    return rows


def _ceiling() -> int:
    return _curve()[-1][0]


def _rankup_row(rank: int, subrank: int) -> dict | None:
    if rank < MAX_RANK:
        want, target = 0, rank + 1
    elif subrank < MAX_SUBRANK:
        want, target = 1, subrank + 1
    else:
        return None
    return next((r for r in _table("RankUpItems")
                 if int(r["category"]) == want and int(r["rank"]) == target), None)


def _ref_item(ref_id: str, hero_id: str) -> str | None:
    rows = _table("RankUpItemRefs")
    for row in rows:
        if row["refId"] == ref_id and str(row.get("param1") or "") == str(hero_id):
            return str(row["payLinkId"])
    for row in rows:
        if row["refId"] == ref_id and not str(row.get("param1") or ""):
            return str(row["payLinkId"])
    return None


def _skill_row(hero_id: str, level: int) -> dict | None:
    sets = {str(r["heroId"]): str(r["skillSet"]) for r in _table("HeroSkills")}
    want = f"{sets.get(str(hero_id))}_r{level}"
    return next((r for r in _table("SkillLevel")
                 if str(r["targetSkillSet"]) == want), None)


class _Ledger(reward.Ledger):

    def save(self, heroes: dict) -> None:
        state.put_login_many({"items": self.items, "itemTotals": self.totals,
                              "currencies": self.cur, "heroes": heroes})


def _hero(hero_id: str) -> tuple[dict, dict] | None:
    heroes = state.table_or("heroes")
    if not isinstance(heroes, dict):
        return None
    row = heroes.get(str(hero_id))
    if not isinstance(row, dict):
        return None
    return dict(row), {k: dict(v) for k, v in heroes.items()}


def _levelup(dto: dict) -> bytes | None:
    row, all_heroes = _hero(str(dto.get("heroId") or "")) or (None, None)
    inject = int(dto.get("exp") or 0)
    if row is None or inject <= 0:
        return None
    was = int(row.get("exp", 0))
    now = min(was + inject, _ceiling())
    used = now - was
    led = _Ledger()
    if used <= 0 or not led.spend_money("soul", used):
        return None
    row["exp"] = now
    row["level"] = max(lv for gate, lv in _curve() if gate <= now)
    all_heroes[str(row["id"])] = row
    led.save(all_heroes)
    return json.dumps({"data": {"soul": led.cur["soul"]["current"],
                                "hero": row, "usedSoul": used}},
                      separators=(",", ":"), ensure_ascii=False).encode()


def _rankup(dto: dict) -> bytes | None:
    if str(dto.get("tab") or "") != "normal":
        return None
    row, all_heroes = _hero(str(dto.get("heroId") or "")) or (None, None)
    if row is None:
        return None
    cost = _rankup_row(int(row["rank"]), int(row.get("subrank", 0)))
    if cost is None:
        return None
    led = _Ledger()
    if not led.spend_money("coin", int(cost.get("coin") or 0)):
        return None
    spent: list[str] = []
    for n in (1, 2, 3, 4, 5):
        ref, amount = str(cost.get(f"item{n}Ref") or ""), int(cost.get(f"item{n}Count") or 0)
        if ref in ("", "-1") or amount <= 0:
            continue
        item_id = _ref_item(ref, str(row["id"]))
        if item_id is None or not led.spend_item(item_id, amount):
            return None
        spent.append(item_id)
    if int(row["rank"]) < MAX_RANK:
        row["rank"] = int(row["rank"]) + 1
    else:
        row["subrank"] = int(row.get("subrank", 0)) + 1
    all_heroes[str(row["id"])] = row
    led.save(all_heroes)
    return json.dumps({"data": {
        "avatarIds": state.table_or("avatarIds", []),
        "coin": led.cur["coin"]["current"],
        "hero": row,
        "items": [led.items[i] for i in spent],
        "parties": state.table_or("parties", []),
        "partyWithLockedCharacter": state.table_or("partyWithLockedCharacter",
                                                   {"questId": "", "party": []}),
    }}, separators=(",", ":"), ensure_ascii=False).encode()


def _upgrade_skill(dto: dict) -> bytes | None:
    row, all_heroes = _hero(str(dto.get("heroID") or "")) or (None, None)
    skill_id = str(dto.get("skillID") or "")
    if row is None or skill_id not in [str(s) for s in (row.get("skillIds") or [])]:
        return None
    levels = {str(k): int(v) for k, v in (row.get("skillLevels") or {}).items()}
    was = levels.get(skill_id)
    if was is None:
        return None
    cost = _skill_row(str(row["id"]), was + 1)
    if cost is None or str(cost.get("rootSkill")) != skill_id:
        return None
    if int(row.get("subrank", 0)) < int(cost.get("requiredSubrank") or 0):
        return None
    led = _Ledger()
    spent: list[str] = []
    for n in (1, 2, 3, 4):
        amount, link = int(cost.get(f"pay{n}Amount") or 0), str(cost.get(f"pay{n}LinkId") or "")
        if amount <= 0 or link in ("", "-1"):
            continue
        if int(cost.get(f"pay{n}Type") or 0) != 9:
            return None
        if not led.spend_item(link, amount):
            return None
        spent.append(link)
    levels[skill_id] = was + 1
    row["skillLevels"] = levels
    all_heroes[str(row["id"])] = row
    led.save(all_heroes)
    return json.dumps({"data": {"flags": {}, "hero": row,
                                "items": {i: led.items[i] for i in spent}}},
                      separators=(",", ":"), ensure_ascii=False).encode()


def _soul_item(hero_id: str) -> str | None:
    for row in _table("Items"):
        if int(row.get("category") or 0) == 1 and str(row.get("effectValue")) == str(hero_id):
            return str(row["id"])
    return None


def _base_skill(hero_id: str, rank: int) -> str | None:
    for row in _table("HeroSkills"):
        if str(row.get("heroId")) == str(hero_id) and int(row.get("rank") or 0) == rank:
            return str(row["id"])
    return None


def _summon(dto: dict) -> bytes | None:
    hero_id = str(dto.get("heroId") or "")
    heroes = state.table_or("heroes")
    if not isinstance(heroes, dict) or hero_id in heroes:
        return None
    base = next((r for r in _table("Heroes")
                 if str(r["id"]) == hero_id and r.get("enable")), None)
    if base is None:
        return None
    item_id = _soul_item(hero_id)
    skill_id = _base_skill(hero_id, int(base.get("initRank") or 1))
    if item_id is None or skill_id is None:
        return None
    led = _Ledger()
    if not led.spend_item(item_id, 1):
        return None
    row = {"id": hero_id, "level": 1, "exp": 0, "rank": int(base.get("initRank") or 1),
           "subrank": 0, "skillIds": [skill_id], "skillLevels": {skill_id: 0},
           "isPlaceholder": False}
    all_heroes = {k: dict(v) for k, v in heroes.items()}
    all_heroes[hero_id] = row
    led.save(all_heroes)
    cell = led.items[item_id]
    return json.dumps({"data": {
        "item": {"id": item_id, "count": cell["count"], "total": cell["total"]},
        "itemTotals": {item_id: cell["total"]},
        "hero": row,
        "avatarIds": state.table_or("avatarIds", []),
    }}, separators=(",", ":"), ensure_ascii=False).encode()


def _sublimation(dto: dict) -> bytes | None:
    row, all_heroes = _hero(str(dto.get("heroId") or "")) or (None, None)
    times = int(dto.get("count") or 0)
    if row is None or times <= 0:
        return None
    cost = next((r for r in _table("sublimation")
                 if str(r["heroId"]) == str(row["id"])), None)
    if cost is None:
        return None
    if int(row["rank"]) < int(cost.get("rank") or 0) \
            or int(row.get("subrank", 0)) < int(cost.get("subrank") or 0):
        return None
    led = _Ledger()
    spent: dict[str, dict] = {}
    if not led.spend_money("coin", int(cost.get("coin") or 0) * times):
        return None
    for n in (1, 2, 3):
        item_id, amount = str(cost.get(f"item{n}Id") or ""), int(cost.get(f"item{n}Count") or 0)
        if item_id in ("", "-1") or amount <= 0:
            continue
        if not led.spend_item(item_id, amount * times):
            return None
        spent[item_id] = led.items[item_id]
    gained, link = int(cost.get("ItemCount") or 0), str(cost.get("ItemID") or "")
    if link in ("", "-1") or gained <= 0:
        return None
    led.gain_item(link, gained * times)
    led.save(all_heroes)
    record = reward.record("sublimation", reward.UPDATE_ITEM, link, gained * times)
    return json.dumps({"data": {
        "currencies": reward.currencies(led),
        "flags": state.table_or("flags", {}),
        "items": spent,
        "updatedItems": {link: gained * times},
        }, "meta": {"updateMeta": [record]}},
        separators=(",", ":"), ensure_ascii=False).encode()


HANDLERS = {"/p/hero/levelup": _levelup, "/p/hero/rankup": _rankup,
            "/p/skill_level/upgrade": _upgrade_skill, "/p/sublimation": _sublimation,
            "/p/hero/summon": _summon}


def handle(path: str, dto: dict) -> bytes | None:
    fn = HANDLERS.get(path)
    return fn(dto) if fn else None
