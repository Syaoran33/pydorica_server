"""`/p/info`（`UpdatePlayerInfo`）：修改昵称与头像，写入状态。"""

from __future__ import annotations

import json

from . import state

PATHS = ("/p/info",)


def handle(dto: dict) -> bytes | None:
    name, avatar = dto.get("name"), dto.get("avatarId")
    name = str(name).strip() if name is not None else ""
    avatar = str(avatar) if avatar is not None else ""
    if not name and not avatar:
        return None
    if avatar:
        ids = [str(x) for x in (state.table_or("avatarIds") or [])]
        if not ids or avatar not in ids:
            return None
    writes = {}
    if name:
        writes["name"] = name
    if avatar:
        writes["avatarId"] = avatar
    state.put_login_many(writes)
    return json.dumps({"data": {"Name": writes.get("name", state.table_or("name")),
                                "AvatarId": writes.get("avatarId", state.table_or("avatarId"))}},
                      separators=(",", ":"), ensure_ascii=False).encode()
