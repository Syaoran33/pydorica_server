"""商店购买：会实际扣减资源的写端点，一次扣一种、发一种，同时更新货架库存。"""

from __future__ import annotations

import json

from . import envelope, snapshots, state

PATHS = ("/p/store/buy",)
API = "exp460-sdorica.dragonest.com"
STORE_PATH = "/p/store"
BLOCK = "store"

PAY_CURRENCY = {0: "coin", 1: "ring", 2: "soul", 3: "freeGem", 4: "medal",
                7: "paidGem", 8: "freeGem"}
PAY_ITEM = 9
GIVE_ITEM = 9
GIVE_EXPLORE = 10

TITLE = {"building": "", "soul": "store_soulStore"}


def request_store(body: bytes) -> str | None:
    if not body:
        return None
    try:
        dto = json.loads(envelope.unseal(body))
    except Exception:
        return None
    st = dto.get("storeType")
    return st if isinstance(st, str) else None


def store_plain(store_type: str | None) -> bytes | None:
    if store_type not in TITLE:
        return None
    want = TITLE[store_type]
    for plain in snapshots.plains(API, STORE_PATH):
        if (json.loads(plain)["data"].get("store") or {}).get("title", "") == want:
            return plain
    return None


def _data(store_type: str | None) -> dict | None:
    plain = store_plain(store_type)
    return json.loads(plain)["data"] if plain is not None else None


def _find(d: dict, shelf_no) -> dict | None:
    for it in (d.get("store") or {}).get("items") or []:
        if it.get("shelfNo") == shelf_no:
            return it
    return None


def _exp_slot(pack: dict, item_id: str) -> dict:
    for row in pack.values():
        if isinstance(row, dict) and str(row.get("id")) == item_id:
            return row
    i = 0
    while str(i) in pack:
        i += 1
    row = {"id": item_id, "count": 0}
    pack[str(i)] = row
    return row


def _bought() -> dict:
    return state.load().get(BLOCK, {})


def _left(store_type: str, shelf_no, base: int) -> int:
    return max(0, int(base) - int(_bought().get(store_type, {}).get(str(shelf_no), 0)))


def apply_stock(plain: bytes) -> bytes:
    bought = _bought()
    if not bought:
        return plain
    obj = json.loads(plain)
    store = obj.get("data", {}).get("store")
    if not isinstance(store, dict):
        return plain
    store_type = next((k for k, v in TITLE.items()
                       if store.get("title", "") == v and bought.get(k)), None)
    if not store_type:
        return plain
    changed = False
    for it in store.get("items") or []:
        n = int(bought[store_type].get(str(it.get("shelfNo")), 0))
        if not n:
            continue
        left = max(0, int(it.get("itemCount", 0)) - n)
        if left != it.get("itemCount") or not it.get("inStock"):
            it["itemCount"] = left
            it["inStock"] = left > 0
            it["isAvailable"] = left > 0
            changed = True
    if not changed:
        return plain
    return json.dumps(obj, separators=(",", ":"), ensure_ascii=False).encode()


WEDGES_CLIENT = False


def handle(dto: dict) -> bytes | None:
    if WEDGES_CLIENT:
        return None
    store_type, shelf_no = dto.get("storeType"), dto.get("shelfNo")
    d = _data(store_type)
    if d is None:
        return None
    it = _find(d, shelf_no)
    if it is None:
        return None

    coin = PAY_CURRENCY.get(it.get("payType"))
    pay_item = None
    gain = it.get("unitGain") or {}
    item_id = str(gain.get("linkId") or "")
    give = gain.get("giveType")
    if give not in (GIVE_ITEM, GIVE_EXPLORE) or not item_id:
        return None
    if it.get("payType") == PAY_ITEM:
        pay_item = str(it.get("linkId") or "") or None
    if coin is None and pay_item is None:
        return None
    n = int(dto.get("count") or gain.get("amount") or 1)
    cost = int(it.get("amount", 0)) * n
    if cost <= 0 or n <= 0 or _left(store_type, shelf_no, it.get("itemCount", 0)) < n:
        return None

    currencies = json.loads(json.dumps(state.table("currencies")))
    items = json.loads(json.dumps(state.table("items")))
    totals = json.loads(json.dumps(state.table("itemTotals")))
    exps = (json.loads(json.dumps(state.table("expItems")))
            if give == GIVE_EXPLORE else None)
    row = _exp_slot(exps, item_id) if exps is not None else items.get(item_id)
    wallet = currencies.get(coin) if coin else None
    payer = items.get(pay_item) if pay_item else None
    if pay_item:
        if not isinstance(payer, dict) or int(payer.get("count", 0)) < cost:
            return None
    elif not isinstance(wallet, dict) or int(wallet.get("current", 0)) < cost:
        return None
    if row is None:
        row = {"id": item_id, "count": 0, "total": 0}
        items[item_id] = row
    if not isinstance(row, dict):
        return None
    bought = json.loads(json.dumps(_bought()))
    block = bought.setdefault(store_type, {})
    key = str(shelf_no)
    block[key] = int(block.get(key, 0)) + n

    if wallet is not None:
        wallet["current"] = int(wallet["current"]) - cost
    if payer is not None:
        payer["count"] = int(payer["count"]) - cost
    row["count"] = int(row.get("count", 0)) + n
    writes = {"currencies": currencies}
    if exps is None:
        row["total"] = int(row.get("total", 0)) + n
        totals[item_id] = int(totals.get(item_id, 0)) + n
        writes["items"] = items
        writes["itemTotals"] = totals
    else:
        writes["expItems"] = exps

    def commit() -> None:
        state.put_login_many(writes, {BLOCK: bought})

    it["itemCount"] = max(0, int(it.get("itemCount", 0)) - block[key])
    it["inStock"] = it["itemCount"] > 0
    it["isAvailable"] = it["itemCount"] > 0
    data = {"store": d["store"], "banners": d.get("banners") or [], "heroes": {},
            "currencies": currencies, "items": items, "itemTotals": totals,
            "expItems": exps if exps is not None else state.table("expItems"),
            "warehouse": state.table("warehouse"),
            "flags": state.table("flags"), "avatarIds": state.table("avatarIds"),
            "exp": state.table("exp"), "level": state.table("level"),
            "prestige": state.table("prestige")}
    body = json.dumps({"data": data}, separators=(",", ":"), ensure_ascii=False).encode()
    commit()
    return body
