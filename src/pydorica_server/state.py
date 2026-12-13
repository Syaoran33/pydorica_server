"""玩家状态：基线文档 + 覆盖层，以及若干独立功能块。"""


from __future__ import annotations

import contextlib
import json
import os
import threading

from . import config, snapshots

_KEY = "auto_battle_settings"
_LOGIN = "login"
_GET = "/p/auto_battle_settings/get"
PATH = config.STATE / "state.json"
TMP = PATH.with_name("state.json.tmp")
_lock = threading.Lock()

_shadow = threading.local()


def in_shadow() -> bool:
    return getattr(_shadow, "on", False)


@contextlib.contextmanager
def shadow():
    _shadow.on = True
    _shadow.writes = []
    try:
        yield
    finally:
        _shadow.on = False


def shadow_writes() -> list[dict]:
    return getattr(_shadow, "writes", [])


def load() -> dict:
    return json.loads(PATH.read_text(encoding="utf-8")) if PATH.exists() else {}


def _save(doc: dict) -> None:
    if in_shadow():
        prev = load()
        changed = sorted(k for k in (set(prev) | set(doc)) if prev.get(k) != doc.get(k))
        _shadow.writes.append({
            "changed": changed,
            "bytes": len(json.dumps(doc, ensure_ascii=False).encode("utf-8"))})
        return
    TMP.write_text(json.dumps(doc, ensure_ascii=False), encoding="utf-8")
    os.replace(TMP, PATH)


def setting(team_id: str) -> dict:
    stored = load().get(_KEY, {}).get(team_id)
    if stored is not None:
        return stored
    return json.loads(snapshots.find(config.API_HOST, _GET).plain)["data"]["setting"]


def put(team_ids: list[str], value: dict) -> None:
    with _lock:
        doc = load()
        per_team = doc.setdefault(_KEY, {})
        for team_id in team_ids:
            per_team[team_id] = value
        _save(doc)


def document() -> dict:
    return json.loads(config.LOGIN_DOC.read_text(encoding="utf-8"))


def table(name: str) -> object:
    stored = load().get(_LOGIN, {})
    if name in stored:
        return stored[name]
    return document()["data"][name]


def table_or(name: str, default=None) -> object:
    try:
        return table(name)
    except KeyError:
        return default


def overlay(name: str) -> object | None:
    return load().get(_LOGIN, {}).get(name)


def hero(hero_id: str) -> object:
    return table("heroes")[hero_id]


def quest_row(quest_id: str) -> dict:
    row = table("quests").get(quest_id)
    if row is not None:
        return dict(row)
    return {"id": quest_id, "enter": 0, "win": 0, "sweep": 0, "lastReward": 0, "stars": 0}


def put_quest_row(row: dict, blocks: dict[str, dict] | None = None) -> None:
    rows = dict(table("quests"))
    rows[row["id"]] = row
    put_login_many({"quests": rows}, blocks)


def battle(record_id: str) -> str | None:
    return load().get("battles", {}).get(record_id)


def login() -> bytes:
    doc = document()
    doc["data"].update(load().get(_LOGIN, {}))
    return json.dumps(doc, separators=(",", ":"), ensure_ascii=False).encode("utf-8")


def put_login(name: str, value: object) -> None:
    with _lock:
        doc = load()
        doc.setdefault(_LOGIN, {})[name] = value
        _save(doc)


def put_login_many(values: dict[str, object],
                   blocks: dict[str, dict] | None = None) -> None:
    with _lock:
        doc = load()
        doc.setdefault(_LOGIN, {}).update(values)
        for name, value in (blocks or {}).items():
            doc.setdefault(name, {}).update(value)
        _save(doc)


def put_block(name: str, value: dict) -> None:
    with _lock:
        doc = load()
        doc.setdefault(name, {}).update(value)
        _save(doc)


SHARED: dict[str, tuple[str, ...]] = {
    "/avg/request": ("avatarIds", "currencies", "exp", "expItems", "level", "prestige",
                     "purchaseStats", "warehouse",
                     "guild.donateCoin", "guild.donateRing",
                     "guild.weekDonateCoin", "guild.weekDonateRing"),
    "/guild/assistants": ("guildId",),
    "/guild/info": ("guildId",),
    "/guild/member": ("avatarId", "lastWeekReset", "level", "name", "oid", "zone"),
    "/guild/status": ("guildId",),
    "/homeland/enter": ("currencies", "expItems", "itemTotals", "items", "warehouse"),
    "/iap/list": ("purchaseStats",),
    "/p/adv/reward": ("avatarIds", "currencies", "exp", "level", "prestige", "purchaseStats",
                      "guild.donateCoin", "guild.donateRing",
                      "guild.weekDonateCoin", "guild.weekDonateRing"),
    "/p/chapter": ("forcedLeaveChapterId",),
    "/p/config": ("isGuildLeaderboardTeamHidden", "isWorldLeaderboardTeamHidden"),
    "/p/explore/chapter": ("expItems", "forcedLeaveChapterId", "warehouse"),
    "/p/items": ("itemTotals", "items"),
    "/p/lore/reward": ("avatarIds", "currencies", "exp", "level", "prestige", "purchaseStats",
                       "guild.donateCoin", "guild.donateRing",
                       "guild.weekDonateCoin", "guild.weekDonateRing"),
    "/p/player_server_list": ("oid",),
    "/p/raid/reward": ("avatarIds", "currencies", "exp", "level", "prestige", "purchaseStats",
                       "guild.donateCoin", "guild.donateRing",
                       "guild.weekDonateCoin", "guild.weekDonateRing"),
    "/p/sign_in/special": ("avatarIds", "currencies", "exp", "expItems", "level", "prestige",
                           "purchaseStats", "warehouse",
                           "guild.donateCoin", "guild.donateRing",
                           "guild.weekDonateCoin", "guild.weekDonateRing"),
}


def merge(path: str, plain: bytes) -> bytes:
    stored = load().get(_LOGIN, {})
    names = SHARED.get(path)
    if not names or not stored:
        return plain
    obj = json.loads(plain)
    data = obj.get("data")
    if not isinstance(data, dict):
        return plain
    hit: list[tuple[str, object]] = []
    for name in names:
        outer, sep, inner = name.partition(".")
        if sep:
            src = stored.get(outer)
            if not isinstance(src, dict) or inner not in src:
                continue
            key, value = inner, src[inner]
        else:
            if outer not in stored:
                continue
            key, value = outer, stored[outer]
        if key in data and type(data[key]) is type(value):
            hit.append((key, value))
    if not hit:
        return plain
    for key, new in hit:
        cur = data[key]
        if isinstance(cur, dict) and cur and set(cur) < set(new):
            data[key] = {**cur, **{k: new[k] for k in cur}}
        else:
            data[key] = new
    return json.dumps(obj, separators=(",", ":"), ensure_ascii=False).encode("utf-8")
