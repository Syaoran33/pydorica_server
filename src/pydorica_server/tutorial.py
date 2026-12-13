"""`/p/tutorial`（`SetTutorialCompleted`）：记录"本局教程已完成"的开关状态。"""

from __future__ import annotations

import json

from . import state

PATHS = ("/p/tutorial",)


def handle(dto: dict) -> bytes | None:
    flag = str(dto.get("flag") or "")
    if not flag:
        return None
    on = bool(dto.get("isOn"))
    flags = list(state.table("tutorialFlags") or [])
    if on:
        if flag not in flags:
            flags.append(flag)
    elif flag in flags:
        flags.remove(flag)
    state.put_login("tutorialFlags", flags)
    return json.dumps({"data": {"TutorialFlags": flags}},
                      separators=(",", ":"), ensure_ascii=False).encode()
