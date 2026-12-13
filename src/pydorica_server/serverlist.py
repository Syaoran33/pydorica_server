"""`/p/player_server_list`（服务器选择面板）—— 复读族里由代码派生的第一条。"""

from __future__ import annotations

import json

from . import config, state

PATH = "/p/player_server_list"
REGION = "china"

_server_rows: list[dict] | None = None


def _server_rows_of_table() -> list[dict]:
    global _server_rows
    if _server_rows is None:
        rows = json.loads((config.OUT / "imperium" / "json" / "gamedata.json")
                          .read_text(encoding="utf-8"))["ServerList"]
        _server_rows = [r for r in rows if r.get("region") == REGION]
    return _server_rows


def _empty_profile() -> dict:
    return {"name": "", "level": 0, "avatarId": "", "updatedAt": 0, "createdAt": 0}


_MISSING = object()
NEED = ("oid", "zone", "avatarId", "level", "createdAt")


def _state_cells() -> tuple[dict, str | None]:
    got = {k: state.table_or(k, _MISSING) for k in NEED}
    missing = [k for k, v in got.items() if v is _MISSING]
    if missing:
        return {}, "状态里缺那一格 " + "/".join(missing)
    return got, None


def derive(plain: bytes) -> tuple[bytes, str | None]:
    rows = _server_rows_of_table()
    if not rows:
        return plain, f"gamedata 的 ServerList 里没有 region={REGION} 的行"
    cells, why = _state_cells()
    if why:
        return plain, why
    obj = json.loads(plain)
    data = obj.get("data")
    if not isinstance(data, dict) or not isinstance(data.get("serverList"), dict):
        return plain, "底本不是 {data:{oid,recommendServerId,serverList}} 那一族"
    if "recommendServerId" not in data:
        return plain, "底本没有 recommendServerId 那一格（它没有本地出处，不能凭空发）"
    archived = data["serverList"]
    arch_rows = [archived[k] for k in sorted(archived, key=int)]
    want = [r["id"] for r in rows]
    got = [v.get("id") for v in arch_rows]
    if want != got:
        return plain, f"id 序列对不上（表里 {len(want)} 行，底本 {len(got)} 行）"

    zone = cells["zone"]
    own = {k: cells[k] for k in ("avatarId", "level", "createdAt")}
    built: dict[str, dict] = {}
    for index, row in enumerate(rows):
        base = arch_rows[index]
        profile = base["playerProfile"]
        derived_row = {"id": row["id"], "order": row["order"],
                       "localizationKeyName": row["localizationKeyName"]}
        if row["id"] == zone and profile.get("name"):
            merged = dict(profile)
            merged.update(own)
            derived_row["playerProfile"] = {k: merged[k] for k in profile}
        elif profile.get("name"):
            derived_row["playerProfile"] = profile
        else:
            derived_row["playerProfile"] = _empty_profile()
        built[str(index)] = derived_row

    out = {k: built[k] for k in sorted(built)}

    body = {"data": {"oid": cells["oid"],
                     "recommendServerId": data["recommendServerId"],
                     "serverList": out}}
    return json.dumps(body, separators=(",", ":"), ensure_ascii=False).encode("utf-8"), None
