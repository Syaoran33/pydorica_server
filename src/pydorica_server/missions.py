"""/p/missions（读）与 /p/mission/reward（领一次任务奖励）—— 每日/限时那一屏的两条出口。"""

from __future__ import annotations

import json

from . import buy, config, reward, salvage, snapshots, state

READ = "/p/missions"
CLAIM = "/p/mission/reward"
PATHS = (READ, CLAIM)

_GIVE_MONEY = {0: "coin", 1: "ring", 8: "freeGem"}
_LIMITFIN = 14
_TREASURE = 9
SOURCE = "mission"
_missions: dict[str, dict] | None = None


def _mission_row(mission_id: str) -> dict | None:
    global _missions
    if _missions is None:
        rows = json.loads((config.OUT / "imperium" / "json" / "gamedata.json")
                          .read_text(encoding="utf-8"))["Missions"]
        _missions = {str(r["id"]): r for r in rows}
    return _missions.get(str(mission_id))


def current() -> dict:
    stored = state.overlay("missions")
    if stored is not None:
        return stored
    return json.loads(snapshots.find(config.API_HOST, READ).plain)["data"]["missions"]


def handle(path: str, dto: dict) -> bytes | None:
    if path == READ:
        table = current()
        if dto.get("tabs") == "default":
            table = {k: v for k, v in table.items() if not str(k).startswith("tutorial")}
        return json.dumps({"data": {"missions": table}},
                          separators=(",", ":"), ensure_ascii=False).encode()
    return _claim(dto)


def _locate(table: dict, mission_id: str) -> tuple[str | None, dict | None]:
    for name, rows in table.items():
        for row in rows:
            if str(row["id"]) == mission_id:
                return name, row
    return None, None


def _grant(row: dict) -> dict | None:
    give, link = int(row["giveType"]), str(row["giveLinkId"] or "")
    amount = int(row["giveAmount"] or 0)
    if amount <= 0:
        return None
    if give in _GIVE_MONEY:
        return {"kind": "money", "cell": _GIVE_MONEY[give], "amount": amount}
    if give != 9:
        return None
    item = salvage.item_row(link)
    if item is None:
        return None
    if int(item.get("category") or 0) == _TREASURE:
        return None
    if reward.is_money_ticket(item):
        cell = buy.PAY_CURRENCY.get(int(item.get("sellCurrency") or 0))
        if cell not in reward.UPDATE_TYPE:
            return None
        return {"kind": "ticket", "item": link, "cell": cell, "amount": amount}
    return {"kind": "item", "item": link, "amount": amount}


def _after(table: dict, bucket: str, mission_id: str) -> dict:
    out: dict[str, list[dict]] = {}
    for name, rows in table.items():
        kept = [r for r in rows if str(r["id"]) != mission_id]
        if name == bucket:
            kept = [{**r, "current": int(r["current"]) + 1}
                    if int(r["type"]) == _LIMITFIN else r for r in kept]
        out[name] = kept
    return out


def _record(grant: dict) -> dict | None:
    if grant["kind"] == "money":
        return reward.record(SOURCE, reward.UPDATE_TYPE[grant["cell"]], "", grant["amount"])
    if grant["kind"] == "ticket":
        return reward.fold_record(SOURCE, grant["item"], grant["cell"], grant["amount"])
    return reward.record(SOURCE, reward.UPDATE_ITEM, grant["item"], grant["amount"])


def _meta(grant: dict, record: dict) -> dict:
    cur = {} if grant["kind"] == "item" else {grant["cell"]: grant["amount"]}
    items = {} if grant["kind"] == "money" else reward.delta_items({grant["item"]: grant["amount"]})
    return {**reward.delta_block(reward.delta_currencies(cur), items), "updateMeta": [record]}


def _claim(dto: dict) -> bytes | None:
    mission_id = str(dto.get("missionId") or "")
    table = current()
    bucket, row = _locate(table, mission_id)
    if row is None or str(dto.get("tab") or "") != bucket:
        return None
    if bucket != "limit":
        return None
    if int(row["current"]) < int(row["target"]):
        return None
    mrow = _mission_row(mission_id)
    if mrow is None or str(mrow["tab"]) != bucket:
        return None
    grant = _grant(mrow)
    if grant is None:
        return None

    led = reward.Ledger()
    if grant["kind"] in ("money", "ticket"):
        if not led.gain_money(grant["cell"], grant["amount"]):
            return None
    else:
        led.gain_item(grant["item"], grant["amount"])
    after = _after(table, bucket, mission_id)
    led.save(missions=after)
    return json.dumps({"data": {"missions": after, **reward.result(led)},
                       "meta": _meta(grant, _record(grant))},
                      separators=(",", ":"), ensure_ascii=False).encode()
