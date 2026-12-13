"""运行配置：所有外部数据都从 ``PYDORICA_DATA_ROOT`` 指向的目录读取。"""

from __future__ import annotations

import os
from pathlib import Path


def _env(name: str, default: str = "") -> str:
    return os.environ.get(name, default).strip()


ROOT = Path(__file__).resolve().parents[2]
DATA_ROOT = Path(_env("PYDORICA_DATA_ROOT", str(ROOT / "data"))).expanduser()

RAW = DATA_ROOT / "raw"
OUT = DATA_ROOT / "output"

LATEST_DIR = DATA_ROOT / "imperium" / "latest"
LATEST_RAW = DATA_ROOT / "imperium" / "raw"

REPLAY = DATA_ROOT / "replay"
INTAKE = DATA_ROOT / "intake"
LOGIN_DOC = DATA_ROOT / "login" / _env("PYDORICA_LOGIN", "p_login.json")

STATE = Path(_env("PYDORICA_STATE", str(DATA_ROOT / "state"))).expanduser()
CERTS = STATE / "certs"
REQ_LOG = STATE / "requests.jsonl"
GAPS = STATE / "gap_404.json"

ASSET_DIRS = [
    DATA_ROOT / "assets",
    DATA_ROOT / "assets" / "raw",
    DATA_ROOT / "dialog",
    DATA_ROOT / "eventdata",
    DATA_ROOT / "charAssets",
    DATA_ROOT / "video",
]

AES_KEY_FILE = DATA_ROOT / "envelope.key"


def aes_key() -> bytes:
    raw = _env("PYDORICA_AES_KEY")
    key = raw.encode("utf-8") if raw else (
        AES_KEY_FILE.read_bytes().strip() if AES_KEY_FILE.exists() else b"")
    if len(key) != 16:
        raise RuntimeError(
            "缺少 16 字节的信封密钥：请设置 PYDORICA_AES_KEY，"
            "或把密钥写入数据根目录下的 envelope.key（见 docs/guides/data-layout.md）")
    return key


CDN_HOST = "exp-dl.sdorica.dragonest.com"
CDN_BUCKET = "rayark-imperium-exp-published.oss-cn-shanghai.aliyuncs.com"
API_HOST = "exp460-sdorica.dragonest.com"
SERMO_HOST = "exp-sermo-sdorica.dragonest.com"
AUTH_HOST = "auth.thirdptf.dragonest.com"
ACCOUNT_HOST = "account.dragonest.com"

CDN_ALIAS = _env("PYDORICA_CDN_ALIAS")
CDN_DATA_ALIAS = _env("PYDORICA_CDN_DATA_ALIAS")
URL_PORT = _env("PYDORICA_URL_PORT")
PHONE_RELAY_PORT = 18443

CDN_HOSTS = tuple(h for h in (CDN_HOST, CDN_BUCKET, CDN_ALIAS, CDN_DATA_ALIAS) if h)
HOSTS = CDN_HOSTS + (API_HOST, SERMO_HOST, AUTH_HOST, ACCOUNT_HOST)

HOST_LITERAL = _env("PYDORICA_HOST_LITERAL")

ASSET_URL_FROM = f"http://{CDN_BUCKET}".encode()
ASSET_URL_TO = (f"https://{CDN_DATA_ALIAS}:{URL_PORT}".encode()
                if CDN_DATA_ALIAS and URL_PORT else b"")

PORT = int(_env("PYDORICA_PORT", "14443"))


def ensure_dirs() -> None:
    for path in (DATA_ROOT, STATE, CERTS, LATEST_DIR, LATEST_RAW, REPLAY):
        path.mkdir(parents=True, exist_ok=True)


def describe() -> list[str]:
    lines = [f"数据根  {DATA_ROOT}"]
    lines.append(f"回放归档  {REPLAY}")
    lines.append(f"登录底本  {LOGIN_DOC}")
    lines.append(f"可写目录  {STATE}")
    lines.append(f"主机  {', '.join(HOSTS)}")
    if URL_PORT:
        lines.append(f"URL 端口  :{URL_PORT}（辅助应用环回端口 {PHONE_RELAY_PORT}）")
    return lines
