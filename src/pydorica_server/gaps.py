"""404 缺口台账：客户端问过、`api._TABLE` 里没有的路径，逐条攒成一张清单。"""

from __future__ import annotations

import json
import threading
import time

from . import config

_lock = threading.Lock()


def _load() -> dict:
    try:
        doc = json.loads(config.GAPS.read_text(encoding="utf-8"))
    except (FileNotFoundError, ValueError):
        return {}
    return doc if isinstance(doc, dict) else {}


def _save(doc: dict) -> None:
    config.GAPS.parent.mkdir(parents=True, exist_ok=True)
    tmp = config.GAPS.with_name(config.GAPS.name + ".tmp")
    tmp.write_text(json.dumps(doc, ensure_ascii=False, indent=1, sort_keys=True),
                   encoding="utf-8")
    tmp.replace(config.GAPS)


def record(host: str, method: str, path: str, keys) -> None:
    if host not in config.HOSTS or host in config.CDN_HOSTS:
        return
    now = time.strftime("%H:%M:%S")
    with _lock:
        doc = _load()
        row = doc.get(path) or {"host": host, "method": method, "n": 0, "keys": [],
                                "first": now}
        row["n"] += 1
        row["last"] = now
        row["keys"] = sorted(set(row["keys"]) | set(keys or ()))[:12]
        doc[path] = row
        _save(doc)


def rows() -> list[tuple[str, dict]]:
    return sorted(_load().items(), key=lambda kv: (-kv[1].get("n", 0), kv[0]))
