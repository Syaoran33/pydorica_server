"""按 Host 分派的入口层。"""

from __future__ import annotations

import json
import threading
import time

from fastapi import FastAPI, Request
from fastapi.concurrency import run_in_threadpool
from fastapi.responses import Response

from . import api, asseturl, config, envelope, gaps, imperium

_PLAIN_HEADERS = ("accept-encoding", "accept-language", "accept-ranges", "cache-control",
                  "content-type", "host", "if-match", "if-modified-since", "if-none-match",
                  "pragma", "range", "user-agent", "vary")
_lock = threading.Lock()

app = FastAPI(docs_url=None, redoc_url=None, openapi_url=None)


def log(obj: dict) -> None:
    with _lock, open(config.REQ_LOG, "a", encoding="utf-8") as f:
        f.write(json.dumps(obj, ensure_ascii=False) + "\n")


def header_shape(headers) -> dict[str, object]:
    out: dict[str, object] = {}
    for k, v in headers.items():
        out[k] = v if k.lower() in _PLAIN_HEADERS else f"<{len(v)}>"
    return out


def _say(line: str) -> None:
    try:
        print(line, flush=True)
    except OSError:
        pass


def _rewrite_asset_urls(hit: imperium.Hit) -> tuple[imperium.Hit, int]:
    if not asseturl.enabled():
        return hit, 0
    plain = envelope.unseal(hit.body) if hit.body else None
    if plain is None:
        return hit, 0
    new, n = asseturl.rewrite(plain)
    if not n:
        return hit, 0
    return imperium.Hit(f"{hit.local} +url×{n}", envelope.seal(new), hit.headers, hit.status), n


def hit_response(hit: imperium.Hit) -> Response:
    if hit.status == 204:
        return Response(status_code=204, headers=hit.headers)
    return Response(content=hit.body, status_code=hit.status, headers=hit.headers)


async def serve(request: Request, path: str, body: bytes) -> Response:
    host = request.headers.get("host", "").split(":", 1)[0]
    query = request.url.query
    target = f"{path}?{query}" if query else path
    hit: imperium.Hit | None = None
    p = imperium.strip_data_marker(path) if host == config.HOST_LITERAL else path
    owner = (config.CDN_HOST if host == config.HOST_LITERAL and imperium.shape_of(p)
             else api.host_for(host, p))
    if owner in config.CDN_HOSTS:
        hit = imperium.cdn_file(p, request.headers.get("accept-encoding", ""))
    elif owner == config.API_HOST and p == "/info":
        hit = imperium.info_hit()
    else:
        hit = await run_in_threadpool(api.serve, owner, p, body)
        if hit is None:
            gaps.record(host, request.method, path, envelope.dto_keys(body))
    if hit is not None and owner not in config.CDN_HOSTS:
        hit, n = _rewrite_asset_urls(hit)
        if n:
            _say(f"URL 改写 {n} 处（OSS 直链 → 本地别名）  {path}")
    status = hit.status if hit else 404
    log({
        "t": time.strftime("%H:%M:%S"),
        "host": host,
        "method": request.method,
        "path": target,
        "status": status,
        "local": hit.local if hit else None,
        "bytes": len(hit.body) if hit else 0,
        "req_bytes": len(body),
        "req_keys": envelope.dto_keys(body),
        "req_vals": envelope.dto_scalar(body, envelope.SCALAR_LOG.get(path)),
        "headers": header_shape(request.headers),
    })
    _say(f"{status} {request.method} {host}{target} -> "
         f"{hit.local if hit else '-'} ({len(hit.body) if hit else 0} B)")
    return hit_response(hit) if hit else Response(status_code=404)


@app.get("/{full_path:path}")
async def get(full_path: str, request: Request) -> Response:
    return await serve(request, "/" + full_path, b"")


@app.post("/{full_path:path}")
async def post(full_path: str, request: Request) -> Response:
    return await serve(request, "/" + full_path, await request.body())
