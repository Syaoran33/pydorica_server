"""/p/quest/sweep —— 扫荡。只实现已证实的支路，其余一律不成交（返回 None，调用方 404）。"""

from __future__ import annotations

import json

from . import config, reward, state

PATH = "/p/quest/sweep"
SOURCE = "quest"
WILDCARD_SOURCE = "quest;wildcardItem"
CHANCE, MUST_DROP = 1, 10000
WILDCARD_CAT, MINERAL, PLAYER_EXP_CAT = 6, 1, 4
GIVE_ITEM, GIVE_PLAYER_EXP = 9, 14
UT_COIN, UT_EXP = 0, 9
LEVEL_CAP, EXP_CAP = 80, 2_000_000
_COLORS = {"605": "gold", "606": "black", "607": "white"}
_cache: dict[str, object] = {}


def _tables() -> dict:
    if not _cache:
        g = json.loads((config.OUT / "imperium" / "json" / "gamedata.json")
                       .read_text(encoding="utf-8"))
        drop: dict[str, list[dict]] = {}
        for row in g["DropItems"]:
            drop.setdefault(str(row["groupId"]), []).append(row)
        crystal: dict[str, list[str]] = {}
        for row in g["Items"]:
            eff = str(row.get("effectValue") or "")
            if int(row.get("category") or 0) == MINERAL and eff not in ("", "-1"):
                crystal.setdefault(eff, []).append(str(row["id"]))
        _cache.update({
            "quests": {str(r["id"]): r for r in g["Quests"]},
            "extra": {str(r["id"]): r for r in g["QuestExtraSettings"]},
            "items": {str(r["id"]): r for r in g["Items"]},
            "constants": {str(r["id"]): r for r in g["Constants"]},
            "heroes": {str(r["id"]): r for r in g["Heroes"]},
            "drop": drop, "crystal": crystal})
    return _cache


def _rows(group: str) -> list[dict]:
    rows = _tables()["drop"].get(group, [])
    return sorted(rows, key=lambda r: int(r["subgroupId"]))


def _resolve(link: str, party: object) -> str | None:
    column = _COLORS.get(link)
    if column is None or not isinstance(party, list):
        return None
    heroes = _tables()["heroes"]
    crystals = _tables()["crystal"]
    for entry in party:
        hero = heroes.get(str(entry.get("heroId")))
        if hero is not None and hero.get(column):
            got = crystals.get(str(entry["heroId"])) or []
            return got[0] if len(got) == 1 else None
    return None


def _grants(group: str, party: object) -> list[dict] | None:
    items = _tables()["items"]
    rows = _rows(group)
    if len({str(r["subgroupId"]) for r in rows}) != len(rows):
        return None
    out: list[dict] = []
    for row in rows:
        if int(row["category"]) != CHANCE or int(row["value"]) != MUST_DROP:
            return None
        give = int(row["giveType"])
        link, amount = str(row["giveLinkId"] or ""), int(row["giveAmount"])
        if give == GIVE_PLAYER_EXP:
            out.append({"giveType": give, "linkId": "", "amount": amount, "exp": amount})
            continue
        if give != GIVE_ITEM:
            return None
        row_item = items.get(link)
        if row_item is None:
            return None
        wildcard = int(row_item["category"]) == WILDCARD_CAT
        if wildcard:
            link = _resolve(link, party) or ""
            if not link:
                return None
            row_item = items[link]
        carrier = int(row_item["category"]) == PLAYER_EXP_CAT
        out.append({"giveType": give, "linkId": link, "amount": amount,
                    "exp": amount if carrier else 0, "carrier": carrier,
                    "wildcard": wildcard})
    return out


def _capped() -> bool:
    return int(state.table("level")) >= LEVEL_CAP and int(state.table("exp")) == EXP_CAP


def _record(grant: dict) -> dict:
    def coin(amount: int) -> dict:
        return reward.record(SOURCE, UT_COIN, "", amount)

    def exp_layer(amount: int) -> dict:
        return {"source": SOURCE, "updateType": UT_EXP, "linkId": "", "amount": amount,
                "delta": amount, "deriveType": reward.DERIVE_OVERFLOW, "derivation": [coin(amount)]}

    amount = grant["amount"]
    if grant["giveType"] == GIVE_PLAYER_EXP:
        return exp_layer(amount)
    if grant["carrier"]:
        return reward.record(SOURCE, reward.UPDATE_ITEM, grant["linkId"], amount,
                             reward.DERIVE_TICKET, [exp_layer(amount)])
    source = WILDCARD_SOURCE if grant["wildcard"] else SOURCE
    return reward.record(source, reward.UPDATE_ITEM, grant["linkId"], amount)


def handle(dto: dict) -> bytes | None:
    if int(dto.get("sweepCount") or 0) != 1:
        return None
    tables = _tables()
    quest = tables["quests"].get(str(dto.get("questId") or ""))
    extra = tables["extra"].get(str((quest or {}).get("extraSettingId") or ""))
    group = str((extra or {}).get("sweepDropGroupId") or "")
    if extra is None or group in ("", "0", "-1"):
        return None
    grants = _grants(group, dto.get("party"))
    if grants is None:
        return None
    exp = sum(int(g["exp"]) for g in grants)
    if exp and not _capped():
        return None
    ticket = str(tables["constants"].get("sweepItemId", {}).get("value") or "")
    led = reward.Ledger()
    if ticket not in led.items or not led.spend_item(ticket, 1):
        return None
    for grant in grants:
        if not grant.get("carrier") and grant["giveType"] == GIVE_ITEM:
            led.gain_item(grant["linkId"], grant["amount"])
    if exp and not led.gain_money("coin", exp):
        return None
    led.save()
    moved = reward.delta_items({g["linkId"]: g["amount"] for g in grants if g["linkId"]})
    top = {"currencies": reward.currencies(led), "exp": state.table("exp"),
           "level": state.table("level"), "avatarIds": state.table("avatarIds"),
           "items": led.touched,
           "itemTotals": {k: led.totals.get(k, 0) for k in led.touched},
           "prestige": state.table("prestige"), "flags": state.table("flags"),
           "expItems": state.table("expItems"), "warehouse": state.table("warehouse")}
    meta = _meta(led, moved, exp, grants)
    return json.dumps({"data": top, "meta": meta},
                      separators=(",", ":"), ensure_ascii=False).encode()


def _meta(led: reward.Ledger, moved: dict, exp: int, grants: list[dict]) -> dict:
    block = reward.delta_block(reward.delta_currencies({"coin": exp} if exp else {}), moved)
    keys = ("currencies", "exp", "prestige", "weekPrestige", "deltaItems", "deltaExpItems",
            "alreadyHadItems", "isTreasure", "donateCoin", "donateRing", "overflowExpToCoin")
    meta = {k: block[k] for k in keys}
    meta["deltaExpItems"] = moved
    meta["overflowExpToCoin"] = exp
    rows = [{"giveType": g["giveType"], "linkId": g["linkId"], "amount": g["amount"]}
            for g in grants]
    meta.update({"updateMeta": [_record(g) for g in grants],
                 "sweepRewards": [rows], "totalSweepReward": rows})
    return meta
