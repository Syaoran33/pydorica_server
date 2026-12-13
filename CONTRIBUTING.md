# 贡献指南

本项目是已停更手游的**单人存档私服**参考实现。欢迎协议修正、服务端实现、工具链与
客户端接入的改进；不接受任何游戏资源、客户端包、抓包归档、账号数据、密钥或证书。

## 可以贡献

- 协议与文档修正；端点实现补齐；状态记账修复；构建与自检脚本；接入层工程化。

## 不接受

- 游戏资源、客户端安装包、抓包/存档、私钥与证书；
- 真实账号、Token、设备标识或线上凭据；
- 针对官方服务器的扫描、压测、探测；
- 商业发行、代练、账号交易相关功能。

## 开发环境

Python 3.12+ 与 [uv](https://docs.astral.sh/uv/)：

```bash
uv sync --all-groups
uv run ruff check src tools
uv run python tools/release_check.py
```

仓库不含数据；运行前按 [`docs/data-layout.md`](docs/data-layout.md) 准备数据根：

```bash
uv run pydorica-server --data-root data
```

Android 侧构建需要本机 Android SDK，见 [`docs/client.md`](docs/client.md)。

## 约定

- Python 3.12+，行宽 120，`ruff check` 必须通过；
- Java 纯 `javac` 可编译，不引入 Gradle/AndroidX/第三方库；
- 注释与文档保持最小化，只写契约与不变量；
- 日志只记键名、长度、类型，不记值；
- 不引入兜底式防御：形状不符直接抛，异常即证据。

## 提交信息

Conventional Commits：

```text
feat(server): 新增 /p/xxx 现算实现
fix(state): 修复并发写入丢更新
docs(protocol): 补充信封头说明
```

提交前确认：`git status` 无 `data/`、`certs/`、`*.jsonl`、`*.log`、`*.key`、`*.pem`；
`release_check` 与 `ruff` 通过；文档无本地路径、真实凭据、测试流水账。

## 许可

提交的代码默认按本仓库的 [MIT 许可](LICENSE) 授权。
