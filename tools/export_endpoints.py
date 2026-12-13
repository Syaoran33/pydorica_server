"""把服务端的端点表、响应头表、同源名单导出成 TSV，供进程内实现读取。"""

from __future__ import annotations

import argparse
import sys
from pathlib import Path

from paths import REPO_ROOT, build_dir

sys.path.insert(0, str(REPO_ROOT / "src"))


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--out", default=None, help="输出目录（默认 build/bundle）")
    args = ap.parse_args()
    out = Path(args.out) if args.out else build_dir() / "bundle"
    out.mkdir(parents=True, exist_ok=True)

    from pydorica_server import api, state

    rows = [(host, path, kind) for host, table in api._TABLE.items()
            for path, kind in table.items()]
    (out / "endpoints.tsv").write_text(
        "\n".join("\t".join(r) for r in rows) + "\n", encoding="utf-8")
    heads = [(host, k, v) for host, hdrs in api._HEADERS.items() for k, v in hdrs.items()]
    (out / "headers.tsv").write_text(
        "\n".join("\t".join(h) for h in heads) + "\n", encoding="utf-8")
    shared = [(path, ",".join(names)) for path, names in sorted(state.SHARED.items())]
    (out / "shared.tsv").write_text(
        "\n".join("\t".join(r) for r in shared) + "\n", encoding="utf-8")
    print(f"导出 {len(rows)} 条端点、{len(heads)} 行头、{len(shared)} 条同源名单 → {out}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
