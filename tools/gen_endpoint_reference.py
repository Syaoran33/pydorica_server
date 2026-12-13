"""从端点表生成 docs/reference/endpoints.md（主机名用占位符，不写入具体主机值）。"""

from __future__ import annotations

import argparse
import sys
from pathlib import Path

from paths import REPO_ROOT

sys.path.insert(0, str(REPO_ROOT / "src"))

KIND_DESC = {
    "plain": "原字节回放（账号/认证/资讯层）",
    "envelope": "信封响应回放（归档明文重签）",
    "self": "登录文档 + 状态覆盖层现拼",
    "ack204": "204 空体",
    "quest": "出击一族现算（读写状态）",
    "donate": "公会捐献",
    "buy": "商店购买",
    "tutorial": "教程标记",
    "info": "玩家信息更新",
    "salvage": "卖/换素材",
    "heroops": "英雄成长",
    "punch": "签到卡",
    "missions": "任务列表",
    "mission": "任务领奖",
    "guild": "公会建筑读",
    "guildclaim": "公会建筑领奖",
    "sweep": "扫荡",
}


def host_placeholder(host: str) -> str:
    from pydorica_server import config
    if host == config.API_HOST:
        return "<API>"
    if host == config.ACCOUNT_HOST:
        return "<ACCOUNT>"
    if host == config.AUTH_HOST:
        return "<AUTH>"
    if host == config.SERMO_HOST:
        return "<NEWS>"
    if host == config.CDN_BUCKET:
        return "<BUCKET>"
    if host == config.CDN_HOST:
        return "<CDN>"
    return "<ALIAS>"


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--out", default=None, help="输出文件（默认 docs/reference/endpoints.md）")
    args = ap.parse_args()

    from pydorica_server import api

    rows = sorted((host_placeholder(h), p.replace("sdorica", "<app>"), k)
                  for h, t in api._TABLE.items() for p, k in t.items())
    kinds = sorted({k for _, _, k in rows})
    target = Path(args.out) if args.out else REPO_ROOT / "docs" / "reference" / "endpoints.md"

    lines = [
        "# 端点表\n\n",
        "本页由 `tools/gen_endpoint_reference.py` 从 `api._TABLE` 生成；条数以代码为准。\n",
        "主机名用占位符：`<CDN>`、`<BUCKET>`、`<API>`、`<ACCOUNT>`、`<AUTH>`、`<NEWS>`、`<ALIAS>`。\n\n",
        "## 种类\n\n| 种类 | 含义 |\n|---|---|\n",
    ]
    for kind in kinds:
        lines.append(f"| `{kind}` | {KIND_DESC.get(kind, '见代码')} |\n")
    lines.append("\n## 表\n\n| 主机 | 路径 | 种类 |\n|---|---|---|\n")
    for host, path, kind in rows:
        lines.append(f"| `{host}` | `{path}` | `{kind}` |\n")
    lines.append(
        "\n## 表外路径\n\n未登记的路径返回 404，并在 `state/gap_404.json` 记一行；只记不转。\n"
    )
    target.parent.mkdir(parents=True, exist_ok=True)
    target.write_text("".join(lines), encoding="utf-8")
    print(f"wrote {target} ({len(rows)} endpoints)")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
