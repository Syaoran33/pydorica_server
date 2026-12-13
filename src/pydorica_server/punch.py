"""`/p/sign_in_card/get` 与 `/p/sign_in_card/punch` —— 签到月卡（含"补签"）。"""

from __future__ import annotations

import json
import time

from . import buy, config, reward, snapshots, state

PATHS = ("/p/sign_in_card/get", "/p/sign_in_card/punch")

DAY = 86400
RESET_HOUR_CST = 5
CST_OFFSET = 8
CACHE: dict[str, object] = {}
_KNOWN_TYPES = ("daily", "makeUp")
SOURCE = "sign_in"


def _rows(name: str) -> list[dict]:
    rows = CACHE.get(name)
    if rows is None:
        rows = json.loads((config.OUT / "imperium" / "json" / "gamedata.json")
                          .read_text(encoding="utf-8"))[name]
        CACHE[name] = rows
    return rows


def _money_of(link_id: str) -> str | None:
    row = next((r for r in _rows("Items") if str(r["id"]) == str(link_id)), None)
    if row is None or not reward.is_money_ticket(row):
        return None
    return buy.PAY_CURRENCY.get(int(row.get("sellCurrency") or 0))


def _makeup_prices() -> list[tuple[int, int, int]]:
    out = CACHE.get("makeup")
    if out is None:
        rows = [r for r in _rows("ExtraProducts") if r.get("category") == "signChance"]
        out = sorted((int(r["param1"]), int(r["payType"]), int(r["amount"])) for r in rows)
        CACHE["makeup"] = out
    return out


def _day_marks(status: dict) -> set[int]:
    return {int(k) for k, v in (status.get("marks") or {}).items() if v}


def _rewarded(status: dict) -> set[str]:
    return {str(k) for k, v in (status.get("rewardeds") or {}).items() if v}


def _today(status: dict, now: float) -> int:
    return int((now - int(status.get("resetAt") or 0)) // DAY) + 1


def _next_reset(status: dict) -> int:
    step = ((RESET_HOUR_CST - CST_OFFSET) % 24) * 3600
    grid = int(status.get("resetAt") or 0) + 27 * DAY
    return ((grid - step + DAY - 1) // DAY) * DAY + step


def _iap() -> dict:
    keys = ("iapLevel", "iapIconKey", "iapRewards", "isIAPAvailable")
    hit = snapshots.find(config.API_HOST, "/p/sign_in_card/get")
    if hit is None:
        return {"iapLevel": "MAX", "iapIconKey": "signbox01_5", "iapRewards": [],
                "isIAPAvailable": True}
    data = json.loads(hit.plain.decode("utf-8")).get("data", {})
    return {k: data.get(k) for k in keys}


def group_rows(status: dict) -> list[dict]:
    group = str(status.get("groupId") or "")
    return [r for r in _rows("SignInReward") if str(r.get("groupId")) == group]


def card(status: dict, now: float) -> dict:
    today = _today(status, now)
    marks, rewarded = _day_marks(status), _rewarded(status)
    slots: dict[str, list[dict]] = {"day": [], "week": [], "month": []}
    for row in group_rows(status):
        cat = str(row.get("category"))
        first, last = int(row["param1"]), int(row["param2"] or row["param1"])
        if cat == "day":
            progress, span = (1 if first in marks else 0), 1
        else:
            progress = sum(1 for d in marks if first <= d <= last)
            span = last - first + 1
        slots.setdefault(cat, []).append({
            "id": str(row["id"]),
            "index": str(len(slots[cat]) + 1),
            "status": 0 if str(row["id"]) in rewarded else (1 if last < today else 2),
            "reward": {"giveType": int(row["giveType"]), "linkId": str(row["giveLinkId"]),
                       "amount": int(row["giveAmount"])},
            "currentProgress": progress,
            "maxProgress": span,
        })
    prices = _makeup_prices()
    remaining = int(status.get("makeUpCounts") or 0)
    ordinal = len(prices) - remaining + 1
    price = next(((0, p[1], p[2]) for p in prices if p[0] == ordinal),
                 (0, prices[-1][1], prices[-1][2]) if prices else (0, 0, 0))
    reset = _next_reset(status)
    out = {"dailySlots": slots["day"], "weeklySlots": slots["week"],
           "monthlySlots": slots["month"],
           "todayId": next((r["id"] for r in group_rows(status)
                            if str(r.get("category")) == "day" and int(r["param1"]) == today), ""),
           "makeUpCounts": remaining,
           "makeUpPrice": {"payType": price[1], "linkId": "", "amount": price[2]},
           "nextResetAt": reset, "untilReset": float(max(0.0, reset - now))}
    out.update(_iap())
    return out


def _grant(row: dict, led: reward.Ledger) -> tuple | None:
    link, amount = str(row.get("giveLinkId") or ""), int(row.get("giveAmount") or 0)
    if not link or amount <= 0:
        return None
    money = _money_of(link)
    if money and money in led.cur:
        led.gain_money(money, amount)
        return ("ticket", link, money, amount)
    led.gain_item(link, amount)
    return ("item", link, "", amount)


def _settle(status: dict, marks: set[int], rewarded: set[str],
            led: reward.Ledger) -> list[tuple]:
    out: list[tuple] = []
    for row in group_rows(status):
        cat = str(row.get("category"))
        if cat == "day" or str(row["id"]) in rewarded:
            continue
        first, last = int(row["param1"]), int(row["param2"] or row["param1"])
        if sum(1 for d in marks if first <= d <= last) == last - first + 1:
            rewarded.add(str(row["id"]))
            got = _grant(row, led)
            if got:
                out.append(got)
    return out


def _covering(rows: list[dict], cat: str, day: int) -> str | None:
    for row in rows:
        if str(row.get("category")) != cat:
            continue
        first, last = int(row["param1"]), int(row["param2"] or row["param1"])
        if first <= day <= last:
            return str(row["id"])
    return None


def _charged() -> bool:
    return bool(_iap().get("iapLevel"))


def _meta(rows: list[dict], day: int, slot_id: str, gains: list[tuple],
          spent: dict[str, int]) -> dict | None:
    records, item_gains, money_gains = [], {}, {}
    for kind, item, cell, amount in gains:
        if kind == "ticket":
            one = reward.fold_record(SOURCE, item, cell, amount)
            if one is None:
                return None
            money_gains[cell] = money_gains.get(cell, 0) + amount
        else:
            one = reward.record(SOURCE, reward.UPDATE_ITEM, item, amount)
        item_gains[item] = item_gains.get(item, 0) + amount
        records.append(one)
    weekly, monthly = _covering(rows, "week", day), _covering(rows, "month", day)
    if weekly is None or monthly is None:
        return None
    return {"updatedDailyId": slot_id, "updatedWeeklyId": weekly, "updatedMonthlyId": monthly,
            "reward": reward.delta_block(reward.delta_currencies(money_gains, spent),
                                         reward.delta_items(item_gains)),
            "isIAPCharged": _charged(), "updateMeta": records}


def handle(path: str, dto: dict, now: float | None = None) -> bytes | None:
    status = state.table_or("signInStatus")
    if not isinstance(status, dict) or not status.get("resetAt"):
        return None
    now = time.time() if now is None else now
    if path == "/p/sign_in_card/get":
        return json.dumps({"data": card(status, now)},
                          separators=(",", ":"), ensure_ascii=False).encode()
    return _punch(status, dto, now)


def _punch(status: dict, dto: dict, now: float) -> bytes | None:
    slot_id, kind = str(dto.get("id") or ""), str(dto.get("type") or "")
    if kind not in _KNOWN_TYPES:
        return None
    row = next((r for r in group_rows(status) if str(r["id"]) == slot_id
                and str(r.get("category")) == "day"), None)
    if row is None:
        return None
    today, marks, rewarded = _today(status, now), _day_marks(status), _rewarded(status)
    day = int(row["param1"])
    if slot_id in rewarded:
        return None
    led = reward.Ledger()
    spent: dict[str, int] = {}
    if kind == "daily":
        if day != today:
            return None
    else:
        if day >= today:
            return None
        prices, remaining = _makeup_prices(), int(status.get("makeUpCounts") or 0)
        if remaining <= 0 or not prices:
            return None
        ordinal = len(prices) - remaining + 1
        _, pay_type, amount = next((p for p in prices if p[0] == ordinal), prices[-1])
        money = buy.PAY_CURRENCY.get(pay_type)
        if not money or not led.spend_money(money, amount):
            return None
        spent[money] = spent.get(money, 0) + amount
        status = {**status, "makeUpCounts": remaining - 1}
    rewarded.add(slot_id)
    marks.add(day)
    gains = [g for g in (_grant(row, led),) if g]
    gains += _settle(status, marks, rewarded, led)
    saved = {**status, "marks": {str(d): True for d in sorted(marks)},
             "rewardeds": {str(i): True for i in sorted(rewarded)}, "updatedAt": int(now)}
    led.save(signInStatus=saved)
    out = {"data": {"newSignInCard": card(saved, now),
                    "reward": reward.result(led, flags=False)}}
    meta = _meta(group_rows(status), day, slot_id, gains, spent)
    if meta is not None:
        out["meta"] = meta
    return json.dumps(out, separators=(",", ":"), ensure_ascii=False).encode()
