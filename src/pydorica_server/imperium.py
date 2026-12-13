"""imperium 内容层：三条 URL 形状 -> 数据目录里的原样字节。"""

from __future__ import annotations

import gzip
import json
import time
from pathlib import Path
from typing import NamedTuple

from . import config


def _with_port(blob: bytes) -> bytes:
    port = f":{config.URL_PORT}".encode()
    lit = config.HOST_LITERAL.encode()
    for host in (config.API_HOST, config.SERMO_HOST, config.AUTH_HOST):
        old_host = host.encode()
        for base in (b"https://" + old_host, b"https://" + old_host + b"/"):
            tail = b"/" if base.endswith(b"/") else b""
            new_base = b"https://" + (lit or old_host) + port + tail
            hit = False
            for tag, width in ((b"\xd9", 1), (b"\xda", 2)):
                pat = tag + len(base).to_bytes(width, "big") + base
                if pat in blob:
                    blob = blob.replace(
                        pat, tag + len(new_base).to_bytes(width, "big") + new_base, 1)
                    hit = True
                    break
            if hit:
                break
        else:
            raise RuntimeError(f"settings gamedata 里找不到 {host} 的 URL，端口没加上")
    return blob


def data_url_marker() -> str:
    return _data_url_pair()[2] if _data_url_pair() else ""


def strip_data_marker(path: str) -> str:
    m = data_url_marker()
    if not m:
        return path
    head = "/" + m
    if path == head:
        return "/"
    if path.startswith(head + "/"):
        return path[len(head):]
    return path


def _data_url_pair() -> tuple[bytes, bytes, str] | None:
    if not config.URL_PORT or not config.CDN_DATA_ALIAS:
        return None
    old = f"https://{config.CDN_HOST}".encode()
    if not config.HOST_LITERAL:
        new = f"https://{config.CDN_DATA_ALIAS}:{config.URL_PORT}".encode()
        if len(new) != len(old):
            raise RuntimeError(f"数据 URL 别名必须等长：{old!r}({len(old)}) vs {new!r}({len(new)})")
        return old, new, ""
    base = f"https://{config.HOST_LITERAL}:{config.URL_PORT}/".encode()
    pad = len(old) - len(base)
    if pad < 2:
        raise RuntimeError(f"字面量 + 端口已经占掉 {len(base)} 字节，原串才 {len(old)}，"
                           f"塞不进标记段（至少要留 2 字符）：{base!r}")
    mark = (b"sdorica" + b"0123456789abcdef" * 4)[:pad]
    return old, base + mark, mark.decode()


def _data_url_rewrite() -> tuple[bytes, bytes] | None:
    p = _data_url_pair()
    return (p[0], p[1]) if p else None


def _rewrite_data(body: bytes) -> bytes:
    r = _data_url_rewrite()
    return body.replace(r[0], r[1]) if r else body


def _gamedata_body(local: Path, dataset: str, gzipped: bool) -> tuple[str, bytes]:
    raw = local.read_bytes()
    if not config.URL_PORT:
        return str(local), raw
    key = f"{local}|{config.URL_PORT}|{gzipped}|{dataset}"
    if key not in _GAMEDATA_CACHE:
        inner = gzip.decompress(raw) if gzipped else raw
        if dataset == "settings":
            inner = _with_port(inner)
        inner = _rewrite_data(inner)
        body = gzip.compress(inner, mtime=0) if gzipped else inner
        _GAMEDATA_CACHE[key] = (f"<{local.name} 业务 URL 带 :{config.URL_PORT}>", body)
    return _GAMEDATA_CACHE[key]


PREFIX_TO_DATASET = {
    "android": "android",
    "android_xp": "androidExp",
    "char_ssets": "charAssets",
    "dialog": "dialog",
    "gamedata": "gamedata",
    "localization": "localization",
    "settings": "settings",
}


def _prefix_of(name: str) -> str:
    return name.split("_client_latest_")[0]


LATEST: dict[str, Path] = {}
LATEST_GZ: dict[str, Path] = {}
_GAMEDATA_CACHE: dict[str, bytes] = {}

if config.LATEST_DIR.is_dir():
    for p in sorted(config.LATEST_DIR.iterdir()):
        if p.is_file() and "_client_latest_" in p.name:
            ds = PREFIX_TO_DATASET.get(_prefix_of(p.name))
            if ds:
                LATEST[ds] = p
if config.LATEST_RAW.is_dir():
    for p in sorted(config.LATEST_RAW.iterdir()):
        if p.suffix == ".json" or "_client_latest_" not in p.name:
            continue
        ds = PREFIX_TO_DATASET.get(_prefix_of(p.name))
        if ds:
            LATEST_GZ[ds] = p

GAMEDATA_GZ: dict[str, Path] = {}
if config.LATEST_RAW.is_dir():
    for p in sorted(config.LATEST_RAW.iterdir()):
        if p.name.startswith("settings_client_gamedata_"):
            GAMEDATA_GZ["settings"] = p
            break

_INDEX: dict[str, Path] | None = None


def index() -> dict[str, Path]:
    global _INDEX
    if _INDEX is None:
        _INDEX = {}
        for base in config.ASSET_DIRS:
            if not base.is_dir():
                continue
            for p in sorted(base.rglob("*")):
                if p.is_file():
                    _INDEX.setdefault(p.name, p)
        print(f"asset index built: {len(_INDEX)} names", flush=True)
    return _INDEX


class Hit(NamedTuple):
    local: str
    body: bytes
    headers: dict[str, str]
    status: int = 200


def shape_of(path: str) -> tuple[str, str] | None:
    parts = [p for p in path.split("/") if p]
    if not parts:
        return None
    dataset = parts[0]
    if len(parts) == 4 and parts[1] == "client_latest" and parts[3] == "latest":
        return "latest", dataset
    if len(parts) == 5 and parts[1] == "client_gamedata" and parts[4] == "gamedata":
        return "gamedata", dataset
    if len(parts) >= 4 and parts[1] == "client_assets":
        return "asset", dataset
    return None


CDN = {"Server": "Tengine", "Accept-Ranges": "bytes"}
MSGPACK = {**CDN, "Content-Type": "application/x-msgpack"}
GZ_MSGPACK = {**MSGPACK, "Content-Encoding": "gzip"}
ASSET = {**CDN, "Content-Type": "application/octet-stream"}
NO_STORE = "no-store"
GAMEDATA_CACHE = "public,max-age=300,s-maxage=600"


def cdn_file(path: str, accept_encoding: str) -> Hit | None:
    shape = shape_of(path)
    if shape is None:
        return None
    kind, dataset = shape
    wants_gz = "gzip" in accept_encoding
    parts = [p for p in path.split("/") if p]
    if kind == "latest":
        gz = LATEST_GZ.get(dataset) if wants_gz else None
        if gz:
            return Hit(str(gz), gz.read_bytes(), {**GZ_MSGPACK, "Cache-Control": NO_STORE})
        return _file(LATEST.get(dataset), {**MSGPACK, "Cache-Control": NO_STORE})
    if kind == "gamedata":
        gz = GAMEDATA_GZ.get(dataset) if wants_gz else None
        if gz:
            src, body = _gamedata_body(gz, dataset, gzipped=True)
            return Hit(src, body, {**GZ_MSGPACK, "Cache-Control": GAMEDATA_CACHE})
        cand = config.RAW / "imperium" / dataset / parts[2]
        if not cand.is_file():
            return _file(None, MSGPACK)
        src, body = _gamedata_body(cand, dataset, gzipped=False)
        return Hit(src, body, MSGPACK)
    return _file(index().get(parts[-1]), ASSET)


def _file(local: Path | None, headers: dict[str, str]) -> Hit | None:
    if local is None:
        return None
    return Hit(str(local), local.read_bytes(), headers)


def info_hit(now_ns: int | None = None) -> Hit:
    now = time.time_ns() if now_ns is None else now_ns
    stamp = time.strftime("%Y-%m-%dT%H:%M:%S", time.gmtime(now // 10**9))
    server_time = f"{stamp}.{now % 10**9:09d}Z"
    system_time = server_time if now_ns is not None else f"{stamp}.{time.time_ns() % 10**9:09d}Z"
    doc = {
        "status": "ok",
        "app": "sdorica",
        "component": "api",
        "sha1": "",
        "additional": {
            "buildDate": "",
            "imperium": {
                "avg": 456,
                "eventdata": 716,
                "gamedata": 806,
                "leveldata": 632,
                "localization": 792,
            },
            "milestone": "v4.5.0 (value: 16)",
            "region": "china",
            "serverTime": server_time,
            "systemTime": system_time,
        },
    }
    body = json.dumps(doc, separators=(",", ":")).encode()
    return Hit(
        "<generated /info>",
        body,
        {"Content-Type": "application/json; charset=utf-8", "Keep-Alive": "timeout=50"},
    )
