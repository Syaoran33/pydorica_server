"""把 gamedata 里进程内实现要查的那几张表切成独立 JSON，随资源包一起分发。"""

from __future__ import annotations

import argparse
import json
import os
import sys
from pathlib import Path

from paths import data_root, build_dir

BY_ID = ("Missions", "Items", "Quests", "QuestExtraSettings", "Constants", "Heroes",
         "Chapters", "ChapterCount")
SCANNED = ("SignInReward", "ExtraProducts",
           "LevelUps", "RankUpItems", "RankUpItemRefs",
           "SkillLevel", "HeroSkills", "sublimation",
           "DropItems", "ServerList", "RewardGroups")
TABLES = BY_ID + SCANNED


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--data-root", default=None)
    ap.add_argument("--out", default=None, help="输出目录（默认 build/bundle）")
    args = ap.parse_args()
    if args.data_root:
        os.environ["PYDORICA_DATA_ROOT"] = args.data_root
    root = data_root(args.data_root)
    out = Path(args.out) if args.out else build_dir() / "bundle"
    gamedata_path = root / "output" / "imperium" / "json" / "gamedata.json"
    if not gamedata_path.is_file():
        raise SystemExit(f"缺少 {gamedata_path}；先用解包工具生成配置表，见 docs/guides/data-layout.md")
    (out / "rows").mkdir(parents=True, exist_ok=True)
    gamedata = json.loads(gamedata_path.read_text(encoding="utf-8"))
    total = 0
    for name in TABLES:
        rows = gamedata.get(name)
        if not isinstance(rows, list) or not rows:
            raise SystemExit(f"gamedata 里没有表 {name}（或它是空的）")
        if name in BY_ID:
            missing = [i for i, row in enumerate(rows) if "id" not in row]
            if missing:
                raise SystemExit(f"表 {name} 有 {len(missing)} 行没有 id（第一处在第 {missing[0]} 行）")
        body = json.dumps(rows, ensure_ascii=False, separators=(",", ":"))
        (out / "rows" / f"{name}.json").write_text(body, encoding="utf-8", newline="\n")
        total += len(body.encode("utf-8"))
        print(f"  rows/{name}.json {len(rows):,} 行 {len(body.encode('utf-8')):,} B")
    (out / "rows.txt").write_text("\n".join(TABLES) + "\n", encoding="utf-8", newline="\n")
    print(f"清单 {len(TABLES)} 张表，合计 {total:,} B → {out}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
