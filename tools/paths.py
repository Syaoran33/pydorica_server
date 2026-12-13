"""工具链共用的路径与环境解析。"""

from __future__ import annotations

import os
import shutil
from pathlib import Path

REPO_ROOT = Path(__file__).resolve().parents[1]


def _env(name: str, default: str | None = None) -> str:
    return os.environ.get(name, default or "").strip()


def data_root(cli: str | None = None) -> Path:
    raw = cli or _env("PYDORICA_DATA_ROOT")
    return Path(raw).expanduser() if raw else REPO_ROOT / "data"


def build_dir() -> Path:
    path = REPO_ROOT / "build"
    path.mkdir(parents=True, exist_ok=True)
    return path


def dist_dir() -> Path:
    path = REPO_ROOT / "dist"
    path.mkdir(parents=True, exist_ok=True)
    return path


def _required(env_name: str, what: str, hint: str) -> Path:
    raw = _env(env_name)
    if not raw:
        raise SystemExit(f"缺少 {env_name}（{what}）。{hint}")
    path = Path(raw).expanduser()
    if not path.exists():
        raise SystemExit(f"{env_name} 指向的路径不存在：{path}")
    return path


def java_tool(name: str) -> str:
    java_home = _env("JAVA_HOME")
    if java_home:
        for cand in (Path(java_home) / "bin" / name,
                     Path(java_home) / "bin" / f"{name}.exe"):
            if cand.is_file():
                return str(cand)
    found = shutil.which(name)
    if not found:
        raise SystemExit(
            f"找不到 {name}：请设置 JAVA_HOME 指向 JDK（需要 javac/java/jarsigner/keytool）")
    return found


def r8_jar() -> Path:
    return _required("R8_JAR", "D8/R8 的 jar",
                     "从 Android SDK build-tools 或 r8 发行包取得，设 R8_JAR 指过去")


def android_jar() -> Path:
    return _required("ANDROID_JAR", "platform android.jar",
                     "由 Android SDK 的 platforms/android-XX/android.jar 提供，设 ANDROID_JAR 指过去")


def aapt2() -> Path:
    return _required("AAPT2", "aapt2 可执行文件",
                     "由 Android SDK build-tools 提供，设 AAPT2 指过去")


def framework_res() -> Path:
    return _required("FRAMEWORK_RES", "framework-res.apk",
                     "从目标设备的 /system/framework 或 Android SDK 平台数据取得，设 FRAMEWORK_RES 指过去")


def keystore() -> tuple[Path, str]:
    path = _required("KEYSTORE", "签名库（keystore）",
                     "首次可先用 keytool -genkeypair 生成一个自用的 debug 库，设 KEYSTORE 指过去")
    alias = _env("KEY_ALIAS", "pydorica")
    pass_file = _env("KEYSTORE_PASS_FILE")
    if not pass_file or not Path(pass_file).is_file():
        raise SystemExit("缺少 KEYSTORE_PASS_FILE（签名库口令文件，口令不要写进命令行）")
    return path, alias, Path(pass_file).read_text(encoding="utf-8").strip()


def common_args(parser) -> None:
    parser.add_argument("--data-root", default=None,
                        help="运行数据根（默认取 PYDORICA_DATA_ROOT 或 ./data）")
    parser.add_argument("--out", default=None, help="输出目录（默认 ./build）")
