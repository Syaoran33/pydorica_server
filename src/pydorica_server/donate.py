"""公会捐献：会实际扣减资源的写端点，一次扣一种、涨另一种。"""

from __future__ import annotations

import json

from . import snapshots, state

PATHS = ("/guild/donate",)
_BLOCK = "donate"
API = "exp460-sdorica.dragonest.com"
SENT = ("coin", "freeGem", "medal", "paidGem", "ring", "soul")


def _latest(n_keys: int) -> dict:
    for plain in snapshots.plains(API, "/guild/donate"):
        data = json.loads(plain)["data"]
        if len(data) == n_keys:
            return data
    raise AssertionError("盘上没有 /guild/donate 的 POST 样本")


def rates() -> dict:
    return _latest(2)


def _doc() -> dict:
    return state.document()["data"]


def handle(dto: dict) -> bytes:
    if "coin" not in dto and "ring" not in dto:
        return json.dumps({"data": rates()}, separators=(",", ":"), ensure_ascii=False).encode()

    coin, ring = int(dto.get("coin") or 0), int(dto.get("ring") or 0)
    doc = _doc()
    if dto.get("guildId") != doc["guildId"]:
        raise AssertionError(f"guildId 对不上：请求 {dto.get('guildId')!r} 而账号在 {doc['guildId']!r}")
    cur = state.table("currencies")
    for name, spent in (("coin", coin), ("ring", ring)):
        if cur[name]["current"] < spent:
            raise AssertionError(f"{name} 不够捐：要 {spent}，账上 {cur[name]['current']}")
        cur[name] = {**cur[name], "current": cur[name]["current"] - spent}
    guild = dict(state.table("guild"))
    gain = round(coin * rates()["coinToPrestige"] + ring * rates()["ringToPrestige"])
    prestige = state.table("prestige") + gain
    week_prestige = state.load().get(_BLOCK, {}).get("weekPrestige", 0)
    out = {
        "prestige": prestige,
        "weekPrestige": week_prestige + gain,
        "currencies": {k: cur[k] for k in SENT},
        "donateCoin": guild["donateCoin"] + coin,
        "donateRing": guild["donateRing"] + ring,
        "weekDonateCoin": guild["weekDonateCoin"] + coin,
        "weekDonateRing": guild["weekDonateRing"] + ring,
    }
    guild.update({k: out[k] for k in ("donateCoin", "donateRing",
                                      "weekDonateCoin", "weekDonateRing")})
    state.put_login_many({"currencies": cur, "prestige": prestige, "guild": guild},
                         {_BLOCK: {"weekPrestige": out["weekPrestige"]}})
    return json.dumps({"data": out}, separators=(",", ":"), ensure_ascii=False).encode()
