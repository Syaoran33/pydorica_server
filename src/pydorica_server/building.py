"""/guild/building_reward/list、/guild/building/reward 与 `/guild/status` 里的公会建筑红点。"""

from __future__ import annotations

import json

from . import buy, config, reward, salvage, snapshots, state

READ = "/guild/building_reward/list"
CLAIM = "/guild/building/reward"
STATUS = "/guild/status"
CELL = "guildBuildingRewards"
DOT = "haveGuildBuildingReward"
BLOCK, ROWS = "guildprod", "rewards"
_TREASURE = 9


def current() -> list[dict]:
    stored = state.load().get(BLOCK, {}).get(ROWS)
    if stored is not None:
        return stored
    return json.loads(snapshots.find(config.API_HOST, READ).plain)["data"][CELL]


def handle(path: str) -> bytes | None:
    if path == READ:
        return json.dumps({"data": {CELL: current()}},
                          separators=(",", ":"), ensure_ascii=False).encode()
    return _claim()


def _grant(row: dict) -> dict | None:
    count = int(row.get("productionCount") or 0)
    if count <= 0:
        return None
    item = salvage.item_row(str(row.get("productionItem") or ""))
    if item is None:
        return None
    if int(item.get("category") or 0) == _TREASURE:
        return None
    if reward.is_money_ticket(item):
        cell = buy.PAY_CURRENCY.get(int(item.get("sellCurrency") or 0))
        return None if cell is None else {"kind": "money", "cell": cell, "amount": count}
    return {"kind": "item", "item": str(row["productionItem"]), "amount": count}


def _claim() -> bytes | None:
    rows = current()
    if not rows:
        return None
    grants = [_grant(r) for r in rows]
    if any(g is None for g in grants):
        return None
    led = reward.Ledger()
    for grant in grants:
        if grant["kind"] == "money":
            if not led.gain_money(grant["cell"], grant["amount"]):
                return None
        else:
            led.gain_item(grant["item"], grant["amount"])
    top = reward.top_bar()
    moved = led.touched
    data = {"currencies": reward.currencies(led), "avatarIds": top["avatarIds"],
            "items": moved, "itemTotals": {k: led.totals.get(k, 0) for k in moved},
            "level": top["level"], "exp": top["exp"], "prestige": top["prestige"],
            "weekPrestige": top["weekPrestige"], "flags": {}}
    led.save({BLOCK: {ROWS: []}})
    return json.dumps({"data": data}, separators=(",", ":"), ensure_ascii=False).encode()


def dot(plain: bytes) -> bytes:
    want = bool(current())
    obj = json.loads(plain)
    if obj["data"].get(DOT) == want:
        return plain
    obj["data"][DOT] = want
    return json.dumps(obj, separators=(",", ":"), ensure_ascii=False).encode()
