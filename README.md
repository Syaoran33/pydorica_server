# pydorica_server

针对一款已停更的消消乐手游（代号 **pydorica**）的**单人存档私服**参考实现：离线 CDN、
账号层回放、有状态业务 API、状态持久化，以及两种客户端接入形态。

> 面向 AI agent 与维护者：文档只写契约、路径与操作，不写实验过程。
> 仓库不含任何游戏资源、客户端包、抓包归档、账号数据、密钥或证书。

## 能力

| 层 | 实现 | 输入 |
|---|---|---|
| 离线 CDN | `src/pydorica_server/imperium.py`：三条路径模板、gzip 保真、多主机 SNI | 数据根 `imperium/`、`assets/` |
| 账号/认证回放 | `api.py` 的 `plain` 端点：原字节回放 | 数据根 `replay/` |
| 业务 API | `api.py` + 各业务模块：回放 / 现算 / 状态记账 | `replay/`、`login/`、`output/`、`state/` |
| 状态 | `state.py`：基线文档 + 覆盖层，原子落盘 | `login/p_login.json`、`state/state.json` |
| 客户端接入 | `android/inprocess`（进程内 Java 服务端）、`android/helper`（DNS 辅助应用） | 使用者自备资源包 |

## 目录

```text
src/pydorica_server/   服务端 Python 实现（入口、CDN、业务、状态）
android/inprocess/     进程内服务端（Java，纯 javac 可编译）
android/helper/        辅助应用（VpnService 只答 DNS）
tools/                 构建、导出与自检脚本
docs/                  契约与操作文档
examples/              合成示例（无真实数据）
```

## 快速开始

```bash
uv sync
uv run pydorica-server --data-root data        # 默认监听 127.0.0.1:14443
```

数据根结构与各文件来源见 [`docs/data-layout.md`](docs/data-layout.md)。缺只读数据不会崩：
对应端点回 404 并记进 `state/gap_404.json`。

## 密钥与本地文件

以下内容**只放本地数据根**，已在 `.gitignore` 内，永不入库：

- 信封密钥：`<data-root>/envelope.key`（16 字节），或环境变量 `PYDORICA_AES_KEY`；
- 证书与私钥：`<data-root>/state/certs/`（首次启动自动生成）；
- 玩家状态、请求日志、缺口台账：`<data-root>/state/`；
- 所有数据根内容：`data/`、`*.jsonl`、`*.log`、`*.key`、`*.pem`、`certs/`。

## 自检

```bash
uv run python tools/release_check.py   # 源码语法 / 禁写形态 / gitignore / 文档完整性 / 端点表
uv run ruff check src tools
uv run python -m compileall -q src tools
```

## 文档

| 想了解 | 文档 |
|---|---|
| 分层、请求流、设计不变量 | [`docs/architecture.md`](docs/architecture.md) |
| 信封、CDN、账号链、业务 API、状态、回放 | [`docs/protocol.md`](docs/protocol.md) |
| 数据根逐文件规格 | [`docs/data-layout.md`](docs/data-layout.md) |
| 两种接入形态、证书、构建、打包约束 | [`docs/client.md`](docs/client.md) |
| 启动、日志、排错、发版 | [`docs/operations.md`](docs/operations.md) |
| 端点表 / 环境变量 / 模块 / 合规 | [`docs/reference/`](docs/reference/) |

## 边界

- **不是联机服**：无多人同步、匹配、公会战；**不提供充值、运营或账号交易**。
- **服务端不算战斗**：客户端上报结果，服务端下发剧本、收结论、结账。
- **默认零外发**：服务端不向任何外部主机发请求。
- **不承诺生产级安全**：进程内形态需要随客户端包分发 CA 私钥，只适合本机与可信网络。

代码按 [MIT](LICENSE) 发布；游戏名称、商标、素材权利归其所有者，本仓库不分发任何素材。
完整声明见 [NOTICE](NOTICE) 与 [`docs/reference/legal.md`](docs/reference/legal.md)。
