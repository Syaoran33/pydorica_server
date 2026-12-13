"""`GetRewardResult` 一族响应的公共件：顶栏 12 格 + "一笔账"的账本。"""

from __future__ import annotations

from . import state

SENT = ("coin", "freeGem", "medal", "paidGem", "ring", "soul")


def is_money_ticket(item: dict) -> bool:
    return (not item.get("viewable") and int(item.get("sellAmount") or 0) == 1
            and int(item.get("sellType") or 0) != 9)


def top_bar() -> dict:
    guild = state.table("guild")
    donated = state.load().get("donate", {}).get("weekPrestige")
    return {"level": state.table("level"), "exp": state.table("exp"),
            "prestige": state.table("prestige"),
            "weekPrestige": donated if donated is not None else state.table_or("weekPrestige", 0),
            "donateCoin": guild["donateCoin"], "weekDonateCoin": guild["weekDonateCoin"],
            "donateRing": guild["donateRing"], "weekDonateRing": guild["weekDonateRing"],
            "avatarIds": state.table("avatarIds"), "purchaseStats": state.table("purchaseStats"),
            "warehouse": state.table("warehouse"), "expItems": state.table("expItems")}


class Ledger:

    def __init__(self) -> None:
        self.items = {str(k): dict(v) for k, v in state.table("items").items()}
        self.totals = {str(k): v for k, v in state.table("itemTotals").items()}
        self.cur = {k: dict(v) for k, v in state.table("currencies").items()}
        self.touched: dict[str, dict] = {}

    def spend_item(self, item_id: str, amount: int) -> bool:
        row = self.items.get(str(item_id))
        if row is None or amount <= 0 or int(row["count"]) < amount:
            return False
        row["count"] = int(row["count"]) - amount
        self.touched[str(item_id)] = row
        return True

    def spend_money(self, name: str, amount: int) -> bool:
        cell = self.cur.get(name)
        if cell is None or amount < 0 or int(cell["current"]) < amount:
            return False
        cell["current"] = int(cell["current"]) - amount
        return True

    def gain_item(self, item_id: str, amount: int) -> dict:
        have = self.items.get(str(item_id)) or {"id": str(item_id), "count": 0,
                                                "total": int(self.totals.get(str(item_id), 0))}
        self.items[str(item_id)] = {**have, "count": int(have["count"]) + amount,
                                    "total": int(have.get("total", 0)) + amount}
        self.totals[str(item_id)] = int(self.totals.get(str(item_id), 0)) + amount
        self.touched[str(item_id)] = self.items[str(item_id)]
        return self.items[str(item_id)]

    def gain_money(self, name: str, amount: int) -> bool:
        cell = self.cur.get(name)
        if cell is None or amount <= 0:
            return False
        self.cur[name] = {**cell, "current": int(cell["current"]) + amount,
                          "total": int(cell["total"]) + amount}
        return True

    def save(self, blocks: dict[str, dict] | None = None, **extra: object) -> None:
        state.put_login_many({"items": self.items, "itemTotals": self.totals,
                              "currencies": self.cur, **extra}, blocks)


def currencies(led: Ledger) -> dict:
    return {k: led.cur[k] for k in SENT if k in led.cur}


UPDATE_TYPE = {"coin": 0, "ring": 1, "freeGem": 5}
UPDATE_ITEM = 12
DERIVE_DIRECT = 0
DERIVE_BOX = 1
DERIVE_TICKET = 2
DERIVE_OVERFLOW = 4


def record(source: str, update_type: int, link_id: str, amount: int,
           derive: int = DERIVE_DIRECT, derivation: list[dict] | None = None) -> dict:
    return {"source": source, "updateType": update_type, "linkId": link_id, "amount": amount,
            "delta": amount, "deriveType": derive, "derivation": list(derivation or [])}


def grant_records(gains: list[tuple[str, str, str, int]]) -> list[dict] | None:
    out: list[dict] = []
    for source, kind, key, amount in gains:
        if kind == "money":
            if key not in UPDATE_TYPE:
                return None
            out.append(record(source, UPDATE_TYPE[key], "", amount))
        else:
            out.append(record(source, UPDATE_ITEM, key, amount))
    return out


def fold_record(source: str, item_id: str, cell: str, amount: int) -> dict | None:
    if cell not in UPDATE_TYPE:
        return None
    return record(source, UPDATE_ITEM, item_id, amount, DERIVE_TICKET,
                  [record(source, UPDATE_TYPE[cell], "", amount)])


def delta_currencies(gains: dict[str, int], spends: dict[str, int] | None = None) -> dict:
    out = {}
    spent = spends or {}
    for cell in SENT:
        out[cell] = {"current": gains.get(cell, 0) - spent.get(cell, 0),
                     "total": gains.get(cell, 0)}
    return out


def delta_items(gains: dict[str, int]) -> dict:
    return {item: {"id": item, "count": amount, "total": amount}
            for item, amount in gains.items()}


def delta_block(cur: dict, items: dict | None = None) -> dict:
    return {"currencies": cur, "exp": 0, "prestige": 0, "weekPrestige": 0,
            "deltaItems": items or {}, "deltaExpItems": {}, "alreadyHadItems": {},
            "isTreasure": False, "donateCoin": 0, "weekDonateCoin": 0,
            "donateRing": 0, "weekDonateRing": 0, "overflowExpToCoin": 0}


def result(led: Ledger, touched: dict[str, dict] | None = None,
           flags: bool = True) -> dict:
    moved = led.touched if touched is None else touched
    out = {"currencies": currencies(led), "heroes": {},
           "items": moved, "itemTotals": {k: led.totals.get(k, 0) for k in moved},
           **top_bar()}
    if flags:
        out["flags"] = {}
    return out
