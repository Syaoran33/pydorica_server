"""起机入口：``uv run pydorica-server``（或 ``uv run python -m pydorica_server``）。"""

from __future__ import annotations

import argparse
import io
import os
import socket
import sys


class _PipeSafe(io.TextIOBase):

    def __init__(self, inner):
        self._inner = inner

    def writable(self):
        return True

    def write(self, s):
        try:
            self._inner.write(s)
        except OSError:
            return len(s)
        except UnicodeEncodeError:
            self._inner.write(s.encode(self._inner.encoding or "ascii", "replace")
                              .decode(self._inner.encoding or "ascii", "replace"))
        return len(s)

    def flush(self):
        try:
            self._inner.flush()
        except OSError:
            pass

    def isatty(self):
        return False

    @property
    def encoding(self):
        return getattr(self._inner, "encoding", "utf-8")


def _harden_stdio() -> None:
    for name in ("stdout", "stderr"):
        st = getattr(sys, name, None)
        try:
            tty = st is not None and st.isatty()
        except Exception:
            tty = False
        if st is None or isinstance(st, _PipeSafe):
            continue
        if not tty:
            try:
                st.reconfigure(encoding="utf-8", errors="replace")
            except (OSError, ValueError):
                pass
            setattr(sys, name, _PipeSafe(st))


def _lan_ip() -> str:
    s = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
    try:
        s.connect(("10.255.255.255", 1))
        return s.getsockname()[0]
    except OSError:
        return "未知（用 ipconfig 看一张 LAN 网卡）"
    finally:
        s.close()


def main(argv: list[str] | None = None) -> None:
    ap = argparse.ArgumentParser(prog="pydorica-server")
    ap.add_argument("--host", default="127.0.0.1", help="监听地址（手机接入用 0.0.0.0）")
    ap.add_argument("--port", type=int, default=None, help="监听端口（默认 14443）")
    ap.add_argument("--data-root", default=None, help="数据根目录（默认 ./data）")
    args = ap.parse_args(argv)
    if args.data_root:
        os.environ["PYDORICA_DATA_ROOT"] = args.data_root
    _harden_stdio()

    from . import config, envelope, gaps, imperium, quest, snapshots, state
    from .api import endpoints
    from .app import app
    from .tls import server_context

    config.ensure_dirs()
    port = args.port if args.port is not None else config.PORT
    for line in config.describe():
        print(line, flush=True)
    print(f"CDN 数据集  {sorted(imperium.LATEST)}   /latest {len(imperium.LATEST)} 份", flush=True)
    backed = [row for row in endpoints() if row[0] in config.HOSTS]
    lack = [f"{host}{path}" for host, path in backed if snapshots.find(host, path) is None]
    print(f"端点  {len(endpoints())} 条；该有样本 {len(backed)} 条，缺 {len(lack)}", flush=True)
    for row in lack[:10]:
        print(f"  缺样本  {row}", flush=True)
    if len(lack) > 10:
        print(f"  …… 另有 {len(lack) - 10} 条，逐条见请求日志与缺口台账", flush=True)
    try:
        miss = [t for t in ("parties", "heroes", "warehouse", "quests")
                if t not in state.document()["data"]]
    except (FileNotFoundError, ValueError) as exc:
        print(f"登录底本读不到（{config.LOGIN_DOC}）：{exc}", flush=True)
        miss = ["<登录底本>"]
    if miss:
        print(f"出击那一族  底本缺 {miss} → 相关请求会 404", flush=True)
    else:
        print(f"出击那一族  能走 {quest.walkable()}", flush=True)
    ledger = gaps.rows()
    print(f"缺口台账  {config.GAPS}  共 {len(ledger)} 条，"
          f"最常被问到的是 {ledger[0][0] if ledger else '（空）'}", flush=True)
    try:
        envelope.key()
        print("信封密钥  OK", flush=True)
    except RuntimeError as exc:
        print(f"信封密钥  未配置：{exc}", flush=True)
    print("外发  0：服务端不向任何外部主机发请求", flush=True)
    print(f"手机侧填  地址 {_lan_ip()}   端口 {port}"
          + (f"   URL 端口 :{config.URL_PORT}" if config.URL_PORT else ""), flush=True)
    if args.host.startswith("127."):
        print(f"  注意：现在只监听 {args.host}，手机到不了本机环回。手机接入要加 --host 0.0.0.0。",
              flush=True)

    ctx = server_context(config.HOSTS, config.CERTS)
    import uvicorn
    uvicorn.Server(
        uvicorn.Config(
            app,
            host=args.host,
            port=port,
            log_level="warning",
            timeout_keep_alive=75,
            server_header=False,
            ssl_context_factory=lambda _cfg, _default: ctx,
        )
    ).run()


if __name__ == "__main__":
    main()
