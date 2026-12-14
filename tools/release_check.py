"""发布前自检：仓库卫生、源码语法、文档完整性与端点表一致性。

不需要任何游戏数据，每次提交前都能跑。任何一条红就不要发布。
"""

from __future__ import annotations

import argparse
import re
import sys

from paths import REPO_ROOT

sys.path.insert(0, str(REPO_ROOT / "src"))

FORBIDDEN = [
    (re.compile(r"[A-Za-z]:\\"), "盘符绝对路径"),
    (re.compile(r"/sdcard|/data/data|Android/data"), "设备/系统绝对路径"),
    (re.compile(r"2026-\d\d-\d\d|20\d\d-\d\d-\d\d"), "日期化实验记录"),
    (re.compile(r"实测|真机|模拟器|回归读数|通过率"), "测试过程叙述"),
    (re.compile(r"\b(?:re|pydorica)/(?:dev|docs|tools)/"), "私有仓库内部路径"),
    (re.compile(r"BEGIN (?:RSA |EC )?PRIVATE KEY"), "私钥"),
    (re.compile(r"ghp_[A-Za-z0-9]{20,}|AKIA[0-9A-Z]{16}"), "访问令牌"),
]
BRAND = re.compile(r"Sdorica|sdorica|万象物语|龙渊|Rayark|Dragonest|dragonest|ilongyuan"
                    r"|阿里云|Aliyun|aliyun|腾讯|Tencent|Google|Firebase|Phoebe|Tengine"
                    r"|Unity|OkHttp")
PROSE_SUFFIX = {".md", ".txt", ".toml", ".yml", ".yaml", ".example"}
SKIP_DIRS = {"build", "dist", ".git", "_recon", ".venv", "data", "android"}
SKIP_FILES = {"release_check.py", "uv.lock"}
SKIP_SUFFIX = {".png", ".jpg", ".jpeg", ".webp", ".gif", ".ico", ".apk", ".aab",
               ".dex", ".jar", ".zip", ".so", ".mp4", ".wav", ".ttf", ".otf", ".class"}

REQUIRED_DOCS = [
    "README.md", "LICENSE", "NOTICE", "CONTRIBUTING.md", "SECURITY.md",
    "docs/README.md", "docs/strategy.md", "docs/architecture.md", "docs/protocol.md",
    "docs/data-layout.md", "docs/client.md", "docs/operations.md",
    "docs/reference/endpoints.md", "docs/reference/env-vars.md",
    "docs/reference/modules.md", "docs/reference/legal.md",
]

REQUIRED_GITIGNORE = ["data/", "certs/", "envelope.key", "*.pem", "*.key",
                      "*.jsonl", "*.log", "state.json", "_recon/", "build/", "dist/"]


def _iter_files(prose_only: bool = False):
    for path in REPO_ROOT.rglob("*"):
        if not path.is_file() or path.suffix in SKIP_SUFFIX or path.name in SKIP_FILES:
            continue
        if any(part in SKIP_DIRS for part in path.relative_to(REPO_ROOT).parts):
            continue
        if prose_only and path.suffix not in PROSE_SUFFIX:
            continue
        yield path


def check_syntax() -> list[str]:
    import py_compile
    bad = []
    for path in sorted(list((REPO_ROOT / "src").rglob("*.py")) + list((REPO_ROOT / "tools").glob("*.py"))):
        try:
            py_compile.compile(str(path), doraise=True)
        except py_compile.PyCompileError as exc:
            bad.append(f"语法错误 {path.relative_to(REPO_ROOT)}: {exc}")
    return bad


def check_patterns() -> list[str]:
    bad = []
    for path in _iter_files():
        try:
            text = path.read_text(encoding="utf-8")
        except (UnicodeDecodeError, OSError):
            continue
        for pattern, label in FORBIDDEN:
            match = pattern.search(text)
            if match:
                line = text.count("\n", 0, match.start()) + 1
                bad.append(f"{path.relative_to(REPO_ROOT)}:{line} 命中「{label}」")
    return bad


def check_brand() -> list[str]:
    bad = []
    for path in _iter_files(prose_only=True):
        try:
            text = path.read_text(encoding="utf-8")
        except (UnicodeDecodeError, OSError):
            continue
        match = BRAND.search(text)
        if match:
            line = text.count("\n", 0, match.start()) + 1
            bad.append(f"{path.relative_to(REPO_ROOT)}:{line} 命中品牌名")
    return bad


def check_gitignore() -> list[str]:
    path = REPO_ROOT / ".gitignore"
    if not path.is_file():
        return ["缺少 .gitignore"]
    text = path.read_text(encoding="utf-8")
    return [f".gitignore 未覆盖 {item}" for item in REQUIRED_GITIGNORE if item not in text]


def check_docs() -> list[str]:
    return [f"缺少文档 {name}" for name in REQUIRED_DOCS
            if not (REPO_ROOT / name).is_file()]


def check_endpoints() -> list[str]:
    from pydorica_server import api
    seen: dict[str, str] = {}
    bad = []
    for host, table in api._TABLE.items():
        for path, kind in table.items():
            if path in seen:
                bad.append(f"端点 {path} 同时登记在 {seen[path]} 与 {host}")
            seen[path] = host
            if not isinstance(kind, str) or not kind:
                bad.append(f"端点 {path} 没有种类")
    if not seen:
        bad.append("端点表为空")
    return bad


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--quiet", action="store_true")
    args = ap.parse_args()
    failures: list[str] = []
    for name, fn in (("源码语法", check_syntax), ("禁写形态", check_patterns),
                     ("品牌名", check_brand), ("gitignore", check_gitignore),
                     ("文档完整性", check_docs), ("端点表", check_endpoints)):
        got = fn()
        if args.quiet and not got:
            continue
        print(f"[{'OK' if not got else 'FAIL'}] {name}" + (f" ({len(got)} 项)" if got else ""))
        failures.extend(got)
    for item in failures:
        print("  -", item)
    print(f"\n{'通过' if not failures else f'失败 {len(failures)} 项'}")
    return 0 if not failures else 1


if __name__ == "__main__":
    raise SystemExit(main())
