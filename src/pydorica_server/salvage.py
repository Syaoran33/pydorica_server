"""`/p/item/sell` 与 `/p/item/exchange`：卖素材、换素材，两条共用一份响应形状。"""

from __future__ import annotations

import json

from . import buy, config, reward

PATHS = ("/p/item/sell", "/p/item/exchange")

_items: dict[str, dict] | None = None


def item_row(item_id: str) -> dict | None:
    global _items
    if _items is None:
        rows = json.loads((config.OUT / "imperium" / "json" / "gamedata.json")
                          .read_text(encoding="utf-8"))["Items"]
        _items = {str(r["id"]): r for r in rows}
    return _items.get(str(item_id))


def handle(dto: dict) -> bytes | None:
    want = dto.get("items")
    if not isinstance(want, dict) or not want:
        return None
    led = reward.Ledger()
    earned: dict[str, int] = {}
    gains: list[tuple[str, str, int]] = []

    for item_id, count in want.items():
        row = item_row(item_id)
        count = int(count or 0)
        if row is None or count <= 0:
            return None
        kind, amount = int(row["sellType"]), int(row["sellAmount"])
        if kind == 0:
            money = buy.PAY_CURRENCY.get(int(row["sellCurrency"]))
            if not money or amount <= 0:
                return None
            earned[money] = earned.get(money, 0) + amount * count
            gains.append(("sell", "money", money, amount * count))
        elif kind == 9:
            link = str(row["sellLinkId"] or "")
            if not link or amount <= 0 or item_row(link) is None:
                return None
            led.gain_item(link, amount * count)
            gains.append(("exchange", "item", link, amount * count))
        else:
            return None
        if not led.spend_item(str(item_id), count):
            return None

    for money, gain in earned.items():
        if not led.gain_money(money, gain):
            return None
    led.save()
    data = {"data": reward.result(led)}
    records = reward.grant_records(gains)
    if records is not None:
        data["meta"] = {"updateMeta": records}
    return json.dumps(data, separators=(",", ":"), ensure_ascii=False).encode()
