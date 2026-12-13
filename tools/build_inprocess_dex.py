"""把 ``android/inprocess/src`` 编成 ``classes.dex``，并核对入口类确实进了 dex。"""

from __future__ import annotations

import argparse
import shutil
import subprocess
import sys

from paths import REPO_ROOT, android_jar, build_dir, common_args, java_tool, r8_jar

SRC = REPO_ROOT / "android" / "inprocess" / "src" / "cn" / "pydorica" / "ondevice"
PACKAGE = "cn/pydorica/ondevice"


def run(cmd: list[str]) -> str:
    result = subprocess.run(cmd, capture_output=True, text=True, encoding="utf-8",
                            errors="replace")
    if result.returncode:
        raise SystemExit("命令失败: " + " ".join(cmd[:6]) + "\n"
                         + (result.stderr or result.stdout)[:1500])
    return (result.stdout or "") + (result.stderr or "")


def main() -> int:
    ap = argparse.ArgumentParser()
    common_args(ap)
    ap.add_argument("--min-api", type=int, default=21)
    args = ap.parse_args()
    out = build_dir() / "inprocess"
    classes = out / "classes"
    dex_dir = out / "dex"
    for path in (classes, dex_dir):
        if path.exists():
            shutil.rmtree(path)
        path.mkdir(parents=True)
    sources = sorted(SRC.glob("*.java"))
    if not sources:
        raise SystemExit(f"没有找到 Java 源文件：{SRC}")
    names = [p.stem for p in sources]

    run([java_tool("javac"), "-nowarn", "--release", "8", "-encoding", "UTF-8",
         "-classpath", str(android_jar()), "-d", str(classes)]
        + [str(p) for p in sources])
    print(f"javac {len(sources)} 个源文件 → {len(list(classes.rglob('*.class')))} 个 class")

    class_files = sorted(str(p) for p in classes.rglob("*.class"))
    run([java_tool("java"), "-cp", str(r8_jar()), "com.android.tools.r8.D8",
         "--min-api", str(args.min_api), "--lib", str(android_jar()),
         "--output", str(dex_dir)] + class_files)
    dex = dex_dir / "classes.dex"
    raw = dex.read_bytes()
    print(f"classes.dex {dex.stat().st_size:,} 字节 → {dex}")

    missing = [n for n in names if f"L{PACKAGE}/{n};".encode() not in raw]
    if missing:
        print(f"dex 里找不到这些类：{missing}")
        return 1
    print(f"入口类都在 dex 里（{len(names)} 个类名一并核对）")
    return 0


if __name__ == "__main__":
    sys.exit(main())
