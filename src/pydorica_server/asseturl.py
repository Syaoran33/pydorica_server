"""把响应明文里指向活动图 OSS 直链的 URL 换成本机答得到的别名 URL。"""

from __future__ import annotations

from . import config


def enabled() -> bool:
    return bool(config.ASSET_URL_TO)


def rewrite(plain: bytes) -> tuple[bytes, int]:
    if not config.ASSET_URL_TO:
        return plain, 0
    n = plain.count(config.ASSET_URL_FROM)
    if not n:
        return plain, 0
    return plain.replace(config.ASSET_URL_FROM, config.ASSET_URL_TO), n
