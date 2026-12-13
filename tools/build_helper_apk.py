"""构建辅助应用 APK：javac → D8 → aapt2 link → 装入 dex → v1 签名。"""

from __future__ import annotations

import argparse
import glob
import os
import secrets
import shutil
import subprocess
import sys
import zipfile
from pathlib import Path

from paths import (
    REPO_ROOT,
    aapt2,
    android_jar,
    build_dir,
    framework_res,
    java_tool,
    r8_jar,
)

HELPER = REPO_ROOT / "android" / "helper"
MANIFEST = HELPER / "AndroidManifest.xml"


def run(cmd: list[str], env=None) -> str:
    result = subprocess.run(cmd, capture_output=True, text=True, errors="replace", env=env)
    if result.returncode != 0:
        raise SystemExit(f"命令失败 rc={result.returncode}: {cmd[0]}\n"
                         f"{result.stdout[-2000:]}\n{result.stderr[-2000:]}")
    return result.stdout


def _local_keystore(out: Path) -> tuple[Path, str, Path]:
    ks = build_dir() / "debug.keystore"
    alias = "pydorica"
    pass_file = build_dir() / "debug.keystore.pass"
    if not ks.is_file() or not pass_file.is_file():
        password = secrets.token_hex(16)
        pass_file.write_text(password, encoding="utf-8")
        run([java_tool("keytool"), "-genkeypair", "-keystore", str(ks),
             "-storetype", "PKCS12", "-alias", alias, "-keyalg", "RSA",
             "-keysize", "2048", "-validity", "3650",
             "-storepass", password, "-keypass", password,
             "-dname", "CN=pydorica helper debug"])
    return ks, alias, pass_file


def _signing() -> tuple[Path, str, Path]:
    ks_env = os.environ.get("KEYSTORE", "").strip()
    if not ks_env:
        return _local_keystore(build_dir())
    pass_file = os.environ.get("KEYSTORE_PASS_FILE", "").strip()
    if not pass_file or not Path(pass_file).is_file():
        raise SystemExit("设置了 KEYSTORE 就必须同时设置 KEYSTORE_PASS_FILE（口令文件）")
    return Path(ks_env), os.environ.get("KEY_ALIAS", "pydorica"), Path(pass_file)


def compile_dex() -> Path:
    out = build_dir() / "helper"
    classes, dex_dir = out / "classes", out / "dex"
    for path in (classes, dex_dir):
        if path.exists():
            shutil.rmtree(path)
        path.mkdir(parents=True)
    sources = sorted(str(p) for p in (HELPER / "src").rglob("*.java"))
    run([java_tool("javac"), "-nowarn", "--release", "8", "-encoding", "UTF-8",
         "-classpath", str(android_jar()), "-d", str(classes)] + sources)
    class_files = sorted(glob.glob(str(classes / "**" / "*.class"), recursive=True))
    run([java_tool("java"), "-cp", str(r8_jar()), "com.android.tools.r8.D8",
         "--min-api", "21", "--lib", str(android_jar()), "--output", str(dex_dir)]
        + class_files)
    return dex_dir / "classes.dex"


def assemble(dex: Path, ca: Path) -> Path:
    out = build_dir() / "helper"
    linked = out / "linked.apk"
    assets = out / "assets"
    assets.mkdir(parents=True, exist_ok=True)
    shutil.copyfile(ca, assets / "pydorica-ca.crt")
    run([str(aapt2()), "link", "-I", str(framework_res()),
         "--manifest", str(MANIFEST),
         "--min-sdk-version", "21", "--target-sdk-version", "28",
         "-A", str(assets), "-o", str(linked)])
    final = out / "helper.apk"
    with zipfile.ZipFile(linked) as zin, zipfile.ZipFile(final, "w") as zout:
        for item in zin.infolist():
            zout.writestr(item, zin.read(item.filename))
        zout.writestr("classes.dex", dex.read_bytes(), compress_type=zipfile.ZIP_STORED)
    return final


def sign(apk: Path) -> Path:
    ks, alias, pass_file = _signing()
    password = pass_file.read_text(encoding="utf-8").strip()
    run([java_tool("jarsigner"), "-keystore", str(ks), "-storepass", password,
         "-sigfile", "ROUTE", "-digestalg", "SHA-256", "-sigalg", "SHA256withRSA",
         str(apk), alias])
    print(run([java_tool("jarsigner"), "-verify", str(apk)]).strip())
    return apk


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--ca", required=True, help="根证书公钥（certs/pydorica-ca.crt）")
    ap.add_argument("--install", action="store_true", help="装到 ANDROID_SERIAL 指定的设备")
    args = ap.parse_args()
    ca = Path(args.ca)
    if not ca.is_file():
        raise SystemExit(f"根证书公钥不存在：{ca}")
    dex = compile_dex()
    print(f"classes.dex {dex.stat().st_size:,} 字节")
    apk = assemble(dex, ca)
    print(f"组包 {apk} {apk.stat().st_size:,} 字节")
    sign(apk)
    print(f"签名完成 {apk}")
    if args.install:
        serial = os.environ.get("ANDROID_SERIAL", "").strip()
        if not serial:
            raise SystemExit("--install 需要设置 ANDROID_SERIAL（避免装错设备）")
        env = dict(os.environ, ANDROID_SERIAL=serial)
        print(run(["adb", "install", "-r", "-d", str(apk)], env=env).strip())
    return 0


if __name__ == "__main__":
    sys.exit(main())
