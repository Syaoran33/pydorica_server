# 操作

## 启动与停止

```bash
uv sync
uv run pydorica-server --data-root data                  # 默认 127.0.0.1:14443
uv run pydorica-server --data-root data --host 0.0.0.0   # 手机接入
uv run python -m pydorica_server --data-root data        # 等价
```

参数：`--host`、`--port`、`--data-root`。环境变量优先级与默认值见
[`reference/env-vars.md`](reference/env-vars.md)。

启动横幅会打印：数据根、回放目录、登录底本、可写目录、主机表、数据集数量、端点条数、
缺样本数（前 10 条）、缺口台账条数、信封密钥是否就绪、外发为 0。

停止：Ctrl-C。状态文件是原子写，不需要额外清理。

## 启动成功判据

1. 横幅出现 `per-host CN certs: [...]` 且没有 `NEED-CERT`；
2. 业务主机 `/info` 返回 200，JSON 含 `"status": "ok"`；
3. 一条表外路径返回 404，且 `state/gap_404.json` 出现该行；
4. `state/requests.jsonl` 有对应请求记录。

## 日志与台账

- `state/requests.jsonl`：一行一发，含时刻、主机、方法、路径、状态、来源标记、字节数、
  请求体键名、白名单标量、头的形状（非白名单头只记长度）。
- `state/gap_404.json`：表外路径计数、首末见时刻、请求键名。
- `state/state.json`：覆盖层与独立块；可用 `PYDORICA_STATE` 指向别处。

## 排错

| 症状 | 可能原因 | 检查 |
|---|---|---|
| 客户端一条请求都不发 | 主机名/端口/证书/DNS 未对齐 | 横幅主机表；TLS 是否 `NEED-CERT`；五格常量见 `client.md` |
| 请求到达但全 404 | 路径未登记或缺归档 | `gap_404.json`；`replay/` 是否有对应归档 |
| 面板空白/缺字段 | 缺响应归档或基线键不足 | `snapshots.find` 来源标记；基线文档顶层键 |
| 响应解不开 | 两档信封密钥不一致 | `envelope.key` / `PYDORICA_AES_KEY` |
| 登录卡住 | 缺登录底本或启动链端点 2xx 门 | `login/p_login.json`；账号层归档 |
| 进度回滚 | 两档状态文件不共享 | 检查当前形态与状态路径 |
| 状态文件半截 | 未用原子写/手工改坏 | 删除 `state.json` 重建（会丢本地进度） |
| 证书链错误 | DN/issuer 不一致或旧 CA | 清空 `state/certs/` 重新生成并重装根证书 |

## 发版检查

```bash
uv run python tools/release_check.py   # 语法/禁写形态/gitignore/文档/端点表
uv run ruff check src tools
uv run python -m compileall -q src tools
```

任何一条红不发布。另有可选产物检查（有工具链时）：

```bash
uv run python tools/doctor.py
uv run python tools/build_inprocess_dex.py
uv run python tools/build_helper_apk.py --ca <data-root>/state/certs/pydorica-ca.crt
```

## 状态迁移

把旧数据根的 `state/state.json` 拷到新数据根同名位置即可；切换接入形态时同理
（两档读写的是不同路径，手动拷贝）。
