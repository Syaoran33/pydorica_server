"""工具链体检：把这台机器上缺什么、怎么补，一次列清楚。"""

from __future__ import annotations

import platform
import sys

from paths import (
    REPO_ROOT,
    android_jar,
    aapt2,
    data_root,
    framework_res,
    java_tool,
    keystore,
    r8_jar,
)


def _check(label: str, fn) -> bool:
    try:
        value = fn()
    except SystemExit as exc:
        print(f"[缺] {label}: {exc}")
        return False
    print(f"[OK] {label}: {value}")
    return True


def main() -> int:
    print(f"仓库  {REPO_ROOT}")
    print(f"Python {sys.version.split()[0]}  {platform.platform()}")
    ok = True
    ok &= _check("数据根", lambda: data_root())
    ok &= _check("javac", lambda: java_tool("javac"))
    ok &= _check("java", lambda: java_tool("java"))
    ok &= _check("jarsigner", lambda: java_tool("jarsigner"))
    ok &= _check("D8/R8", r8_jar)
    ok &= _check("android.jar", android_jar)
    ok &= _check("aapt2", aapt2)
    ok &= _check("framework-res.apk", framework_res)
    ok &= _check("签名库", keystore)
    print("\n说明：只有构建 Android 产物才需要后七项；只跑 Python 服务端时缺它们不影响。")
    return 0 if ok else 1


if __name__ == "__main__":
    raise SystemExit(main())
