"""出击一族：``/p/quest/enter``、``/p/quest/scene``、``/p/quest/leave``。"""


from __future__ import annotations

import itertools
import json
import os
import re
import time
from functools import cache

from . import config, reward, snapshots, state, sweep

PARTY = "/p/party_for_locked_character"
SAVE_PARTIES = "/p/parties"
ENTER = "/p/quest/enter"
SCENE = "/p/quest/scene"
LEAVE = "/p/quest/leave"
OPTIONS = "/p/quest/options"
CHOICE = "/p/quest/options/choice"
PATHS = (PARTY, SAVE_PARTIES, ENTER, SCENE, LEAVE, OPTIONS, CHOICE)
TEMPLATE_PATHS = (PARTY, ENTER, SCENE, LEAVE)

_KICKED = {"reward": None, "heroes": [], "myHeroFlags": [], "items": None, "itemTotals": None,
           "updatedQuests": None, "weekPrestige": 0, "warehouse": None}
_KICKED_META = ("currencies", "deltaItems", "alreadyHadItems", "oldHeroes", "commonUpdates")

_ITEM_CATS = (0, 1, sweep.WILDCARD_CAT, 10)

_NODE = os.urandom(4).hex()
_counter = itertools.count(int.from_bytes(os.urandom(3), "big"))

_SETTLED: dict[str, bytes] = {}
_SETTLED_CAP = 4


def _record_id(now: float | None = None) -> str:
    return f"{int(now if now is not None else time.time()):08x}{_NODE}{next(_counter):08x}"


@cache
def _quests() -> dict[str, dict]:
    rows = json.loads((config.OUT / "imperium" / "json" / "gamedata.json")
                      .read_text(encoding="utf-8"))["Quests"]
    return {str(r["id"]): r for r in rows}


def _docs(path: str) -> list[dict]:
    return [json.loads(b) for b in snapshots.plains(config.API_HOST, path)]


_EXTRA = {
    "1008": {
        ENTER: "230221_exp460-sdorica.dragonest.com~p~quest~enter~200.plain",
        LEAVE: "230339_exp460-sdorica.dragonest.com~p~quest~leave~200.plain",
    },
    "1012": {
        ENTER: "233832_exp460-sdorica.dragonest.com~p~quest~enter~200.plain",
        SCENE: "233843_exp460-sdorica.dragonest.com~p~quest~scene~200.plain",
        LEAVE: "233936_exp460-sdorica.dragonest.com~p~quest~leave~200.plain",
    },
    "1013": {
        ENTER: "233957_exp460-sdorica.dragonest.com~p~quest~enter~200.plain",
        LEAVE: "234008_exp460-sdorica.dragonest.com~p~quest~leave~200.plain",
    },
    "1014": {
        ENTER: "234034_exp460-sdorica.dragonest.com~p~quest~enter~200.plain",
        LEAVE: "234238_exp460-sdorica.dragonest.com~p~quest~leave~200.plain",
    },
}


@cache
def _extra(path: str) -> tuple[dict, ...]:
    out: list[dict] = []
    for files in _EXTRA.values():
        name = files.get(path)
        if not name:
            continue
        p = config.RELAY.parent / "intake" / name
        if p.is_file():
            out.append(json.loads(p.read_text(encoding="utf-8")))
    return tuple(out)


def _tpl(path: str, quest_id: str) -> dict | None:
    for doc in _docs(path) + list(_extra(path)):
        data = doc["data"]
        if data["questId"] == quest_id and (path != LEAVE or data["reward"] is not None):
            return doc
    if quest_id in _quests():
        for donor in donors(quest_id):
            for doc in _docs(path):
                data = doc["data"]
                if data["questId"] == donor and (path != LEAVE or data["reward"] is not None):
                    return doc
    return None


def _name_prefix(lid: str) -> str:
    i = 0
    while i < len(lid) and lid[i].isalpha():
        i += 1
    return lid[:i]


def _level_id(quest_id: str) -> str:
    v = _quests().get(quest_id, {}).get("levelId")
    return str(v or "")


def _prefer_family(want: str, pool: list[str]) -> list[str]:
    same = [d for d in pool if _name_prefix(_level_id(d)) == want]
    return same or pool


def _enter_level(quest_id: str) -> str | None:
    for doc in _docs(ENTER):
        data = doc["data"]
        if data["questId"] == quest_id:
            return data["levelInfo"]["name"]
    return None


def _scene_reachable(donor: str) -> bool:
    level = _enter_level(donor)
    return level is not None and any(
        d["data"]["levelInfo"]["name"].startswith(level) for d in _docs(SCENE))


def donors(quest_id: str) -> list[str]:
    pool = [d for d in walkable() if _scene_reachable(d)]
    return _prefer_family(_name_prefix(_level_id(quest_id)), pool)


def walkable() -> list[str]:
    return sorted({d["data"]["questId"] for d in _docs(ENTER)}
                  & {d["data"]["questId"] for d in _docs(LEAVE) if d["data"]["reward"] is not None})


def handle(path: str, dto: dict, record: str | None = None,
           now: float | None = None) -> bytes | None:
    if path == PARTY:
        saved = {"questId": dto["questId"],
                 "party": [{"heroId": c["heroId"], "heroType": c["heroType"],
                            "skillId": c["skillId"]} for c in dto["party"]]}
        state.put_login("partyWithLockedCharacter", saved)
        data = {"parties": state.table("parties"), "partyWithLockedCharacter": saved}
    elif path == SAVE_PARTIES:
        rows = list(state.table("parties"))
        for slot, row in dto["parties"].items():
            rows[int(slot)] = [{"heroId": c["heroId"], "heroType": c["heroType"],
                                "skillId": c["skillId"]} for c in row]
        state.put_login("parties", rows)
        pwy = state.table("partyWithLockedCharacter")
        data = {"parties": rows,
                "partyWithLockedCharacter": {"questId": pwy["questId"], "party": pwy["party"]}}
    elif path == ENTER:
        tpl = _tpl(ENTER, dto["questId"])
        if tpl is None:
            return None
        row = state.quest_row(dto["questId"])
        row["enter"] += 1
        record = record or _record_id(now)
        state.put_quest_row(row, {"battles": {record: dto["questId"]}})
        data = {**tpl["data"], "questId": dto["questId"], "battleRecordId": record, "quest": row}
    elif path == SCENE:
        quest_id = state.battle(dto["battleRecordId"])
        if quest_id is None:
            return None
        scene = _scene_tpl(quest_id)
        if scene is None:
            return None
        data = {**scene, "battleRecordId": dto["battleRecordId"],
                "battleTeam": dto["battleTeam"]}
    elif path == LEAVE:
        return _leave(dto)
    elif path == OPTIONS:
        return _options(dto)
    elif path == CHOICE:
        return _choice(dto)
    else:
        raise AssertionError(f"出击那一族没有这一条端点：{path!r}")
    return json.dumps({"data": data}, separators=(",", ":"), ensure_ascii=False).encode("utf-8")


def _scene_tpl(quest_id: str) -> dict | None:
    level = _tpl(ENTER, quest_id)["data"]["levelInfo"]["name"]
    for doc in _docs(SCENE) + list(_extra(SCENE)):
        if doc["data"]["levelInfo"]["name"].startswith(level):
            return doc["data"]
    return None


def _unity_json(raw: str) -> object | None:
    try:
        return json.loads(raw)
    except json.JSONDecodeError:
        return json.loads(re.sub(r"(?<=[:\[,])\s*\.(?=\d)", "0.", raw))


def _event_node(node: object, event_id: str) -> dict | None:
    if isinstance(node, dict):
        if str(node.get("_eventId") or "") == event_id:
            return node
        for value in node.values():
            hit = _event_node(value, event_id)
            if hit is not None:
                return hit
    elif isinstance(node, list):
        for value in node:
            hit = _event_node(value, event_id)
            if hit is not None:
                return hit
    return None


def _quest_by_level(level_id: object) -> str | None:
    want = str(level_id or "")
    if not want:
        return None
    for quest_id, row in _quests().items():
        if str(row.get("levelId") or "") == want:
            return quest_id
    return None


def _encounter_options(quest_id: str | None, event_id: str) -> list[dict] | None:
    if not quest_id or not event_id:
        return None
    tpl = _tpl(ENTER, str(quest_id))
    if tpl is None:
        return None
    raw = (tpl["data"].get("levelInfo") or {}).get("event")
    if not raw:
        return None
    doc = _unity_json(str(raw))
    node = _event_node(doc, event_id)
    if node is None:
        return None
    sets = ((node.get("_encounterGroup") or {}).get("_optionSets") or {})
    for key, value in sets.items():
        if str(key).startswith("$"):
            continue
        content = (((value or {}).get("_encounterOptionList") or {}).get("$content") or [])
        if content:
            return [o for o in content if isinstance(o, dict)]
    return None


def _option_dto(option: dict) -> dict:
    effects = []
    for e in ((option.get("_optionEffectList") or {}).get("$content") or []):
        if isinstance(e, dict):
            effects.append({"category": e.get("Category"), "effectValue": e.get("EffectValue")})
    return {"id": option.get("_id"),
            "localeKey": option.get("_optionLocalizationKey"),
            "iconKey": option.get("_optionIconKey"),
            "animKey": option.get("_animationEventKey") or "",
            "conditionId": option.get("_conditionId") or "",
            "conditionType": option.get("_conditionType") or "",
            "effectList": effects}


def _pick_two(options: list[dict], seed: str) -> list[dict]:
    n = len(options)
    if n <= 2:
        return list(options)
    try:
        value = int(seed[-12:], 16)
    except (TypeError, ValueError):
        value = 0
    i = value % n
    j = (value // n) % (n - 1)
    if j >= i:
        j += 1
    return [options[i], options[j]]


def _options(dto: dict) -> bytes | None:
    quest_id = state.battle(str(dto.get("battleRecordId") or "")) \
        or _quest_by_level(dto.get("levelId"))
    options = _encounter_options(quest_id, str(dto.get("encounterEventId") or ""))
    if not options:
        return None
    picked = _pick_two(options, str(dto.get("battleRecordId") or ""))
    return json.dumps({"data": {"encounterOptions": [_option_dto(o) for o in picked]}},
                      separators=(",", ":"), ensure_ascii=False).encode("utf-8")


def _choice(dto: dict) -> bytes | None:
    quest_id = state.battle(str(dto.get("battleRecordId") or "")) \
        or _quest_by_level(dto.get("levelId"))
    options = _encounter_options(quest_id, str(dto.get("encounterEventId") or ""))
    if not options:
        return None
    want = str(dto.get("encounterOptionId") or "")
    target = next((o for o in options if str(o.get("_id")) == want), None)
    if target is None:
        return None
    return json.dumps({"data": {"items": {}, "expItems": {}, "overflowExpItems": {}, "flags": {},
                                "effectList": _option_dto(target)["effectList"],
                                "isAlive": True, "triggerable": False},
                       "meta": {"deltaItems": {}, "deltaExpItems": {}, "deltaFlags": {}}},
                      separators=(",", ":"), ensure_ascii=False).encode("utf-8")


def _leave(dto: dict) -> bytes | None:
    tpl = _tpl(LEAVE, dto["questId"])
    if tpl is None:
        return None
    data, meta = dict(tpl["data"]), dict(tpl["meta"])
    meta["result"] = dto["result"]
    row = state.quest_row(dto["questId"])
    if dto["result"] != 0:
        return json.dumps({"data": {**data, "questId": dto["questId"], **_KICKED},
                           "meta": {**meta, **{k: None for k in _KICKED_META}}},
                          separators=(",", ":"), ensure_ascii=False).encode("utf-8")
    rec = str(dto.get("battleRecordId") or "")
    known = bool(rec) and state.battle(rec) is not None
    if known and not state.in_shadow() and rec in _SETTLED:
        return _SETTLED[rec]

    ids = [slot["hero"]["id"] for slot in data["currentTeam"]]

    def _before(slot: dict) -> dict:
        i = str(slot["hero"].get("id") or "")
        if not i:
            return slot["hero"]
        try:
            return state.hero(i)
        except KeyError:
            return slot["hero"]

    before = [_before(slot) for slot in data["currentTeam"]]
    first = row["win"] == 0
    earned = _reward(dto["questId"], first)
    if earned is None:
        return None
    clear = None if first else _drop(dto["questId"])
    if clear is None and not first:
        return None
    led = None
    if clear is not None:
        overflow, grants = clear
        party = [{"heroId": i} for i in ids if i]
        resolved: list[tuple[str, int, bool]] = []
        for g in grants:
            link = sweep._resolve(g["link"], party) if g["wildcard"] else g["link"]
            if not link:
                return None
            resolved.append((str(link), int(g["amount"]), bool(g["wildcard"])))
        if len({i for i, _, _ in resolved}) != len(resolved):
            return None
        led = reward.Ledger()
        if overflow and not led.gain_money("coin", overflow):
            return None
        for link, amount, _ in resolved:
            led.gain_item(link, amount)
    row["win"] += 1
    if led is None:
        state.put_quest_row(row)
    else:
        rows = dict(state.table("quests"))
        rows[row["id"]] = row
        led.save(quests=rows)
    data.update({"questId": dto["questId"], "updatedQuests": [row],
                 "reward": earned,
                 "heroes": before, "warehouse": state.table("warehouse")})
    if led is not None:
        overflow, _ = clear
        data.update({"currencies": reward.currencies(led), "items": led.touched,
                     "itemTotals": {k: led.totals.get(k, 0) for k in led.touched},
                     "exp": state.table("exp"), "level": state.table("level")})
        meta.update({"currencies": reward.delta_currencies({"coin": overflow} if overflow else {}),
                     "exp": 0, "overflowExpToCoin": overflow,
                     "deltaItems": reward.delta_items({i: a for i, a, _ in resolved}),
                     "updateMeta": [reward.record("quest;wildcardItem" if w else "quest",
                                                  reward.UPDATE_ITEM, i, a)
                                    for i, a, w in resolved],
                     "commonUpdates": [{"index": n, "updateMemo": 0, "updateField": i,
                                        "updateDelta": a, "updateValue": 0, "reference": -1}
                                       for n, (i, a, _) in enumerate(resolved)],
                     "alreadyHadItems": {}, "prestige": 0, "weekPrestige": 0, "donateCoin": 0,
                     "weekDonateCoin": 0, "donateRing": 0, "weekDonateRing": 0,
                     "deltaStars": 0, "achievedStars": 0, "isTreasure": False})
    meta["oldHeroes"] = dict(sorted({i: hero for i, hero in zip(ids, before)}.items()))
    body = json.dumps({"data": data, "meta": meta},
                      separators=(",", ":"), ensure_ascii=False).encode("utf-8")
    if known and not state.in_shadow():
        _SETTLED[rec] = body
        while len(_SETTLED) > _SETTLED_CAP:
            _SETTLED.pop(next(iter(_SETTLED)))
    return body


def _reward(quest_id: str, first: bool) -> dict | None:
    row = _quests().get(quest_id)
    if row is None:
        return None
    if first:
        got = _drop(quest_id, first=True)
        if got is None:
            return None
        overflow, _grants = got
        group = _drop_group().get(str(row.get("dropGroupIdFirst") or ""))
        if not group:
            return None
        return {"expPlayer": overflow, "expHero": row["expHeroFirst"],
                "soul": int(row["expTimePieceFirst"] or 0),
                "coin": int(row["coinFirst"] or 0), "ring": row["ringFirst"],
                "isFirst": True, "hasPenalty": False, "rewardRatio": 0, "rareOnClear": None,
                "items": [{"giveType": sweep.GIVE_ITEM, "linkId": str(g["itemId"]),
                           "amount": int(g.get("giveAmount") or 1)} for g in group]}
    got = _drop(quest_id)
    if got is None:
        return None
    overflow, grants = got
    return {"expPlayer": 0, "expHero": row["expHero"], "soul": 0,
            "coin": int(row["coin"] or 0) + overflow, "ring": row["ring"], "isFirst": False,
            "hasPenalty": False, "rewardRatio": 0, "rareOnClear": None,
            "items": [{"giveType": sweep.GIVE_ITEM, "linkId": g["link"], "amount": g["amount"]}
                      for g in grants]}


def _drop(quest_id: str, first: bool = False) -> tuple[int, list[dict]] | None:
    row = _quests().get(quest_id)
    if row is None:
        return None
    col = "displayDropItemFirst" if first else "displayDropItem"
    anchor = "expPlayerFirst" if first else "expPlayer"
    coin_col = "coinFirst" if first else "coin"
    entries = _drop_entries(row.get(col))
    if entries is None:
        return None
    if len({i for i, _ in entries}) != len(entries):
        return None
    items, overflow, grants = _items(), 0, []
    for link, amount in entries:
        item = items.get(link)
        if item is None:
            return None
        cat = int(item.get("category") or 0)
        if cat == sweep.PLAYER_EXP_CAT:
            overflow += amount
        elif cat in _ITEM_CATS:
            grants.append({"link": link, "amount": amount, "wildcard": cat == sweep.WILDCARD_CAT})
        else:
            return None
    if overflow != int(row[anchor] or 0):
        return None
    if not first and overflow and int(row[coin_col] or 0):
        return None
    if not first and overflow and not _exp_capped():
        return None
    return overflow, grants


@cache
def _items() -> dict[str, dict]:
    rows = json.loads((config.OUT / "imperium" / "json" / "gamedata.json")
                      .read_text(encoding="utf-8"))["Items"]
    return {str(r["id"]): r for r in rows}


@cache
def _drop_group() -> dict[str, list[dict]]:
    rows = json.loads((config.OUT / "imperium" / "json" / "gamedata.json")
                      .read_text(encoding="utf-8"))["DropItems"]
    out: dict[str, list[dict]] = {}
    for r in rows:
        out.setdefault(str(r.get("groupId")), []).append(r)
    for v in out.values():
        v.sort(key=lambda r: int(r.get("subgroupId") or 0))
    return out


def _drop_entries(raw: object) -> list[tuple[str, int]] | None:
    out: list[tuple[str, int]] = []
    for cell in str(raw or "").split(";"):
        cell = cell.strip()
        if not cell:
            continue
        parts = cell.split(":")
        if len(parts) > 2:
            return None
        try:
            amount = 1 if len(parts) == 1 else int(parts[1])
        except ValueError:
            return None
        if amount <= 0:
            return None
        out.append((parts[0], amount))
    return out


def _exp_capped() -> bool:
    return (int(state.table_or("level", 0) or 0) >= sweep.LEVEL_CAP
            and int(state.table_or("exp", 0) or 0) == sweep.EXP_CAP)
