# 文档索引

面向 AI agent 与维护者。按"契约 / 数据 / 接客户端 / 操作 / 查表"分五块，单页即可读完，
不写实验过程与推导历史。

| 文档 | 内容 |
|---|---|
| [`strategy.md`](strategy.md) | 工作方向：静态推导优先、响应分档、差分收敛 |
| [`architecture.md`](architecture.md) | 四层分工、请求流、设计不变量、非目标 |
| [`protocol.md`](protocol.md) | 信封、CDN、账号链、业务 API、状态、回放选择 |
| [`data-layout.md`](data-layout.md) | 数据根逐目录/文件规格，来源、命名、缺失表现 |
| [`client.md`](client.md) | 两种接入形态、证书与端口、构建、打包常量、安全边界 |
| [`operations.md`](operations.md) | 启动/停止、日志、状态、排错表、发版检查 |
| [`reference/endpoints.md`](reference/endpoints.md) | 端点表（主机用占位名，路径与种类） |
| [`reference/env-vars.md`](reference/env-vars.md) | 环境变量与优先级 |
| [`reference/modules.md`](reference/modules.md) | 源码模块职责 |
| [`reference/legal.md`](reference/legal.md) | 许可、素材边界、使用范围 |

## 约定

- **数字不抄死**：端点条数、样本数一律以代码或命令输出为准。
- **主机名占位**：文档用 `<CDN>`、`<API>`、`<ACCOUNT>`、`<AUTH>`、`<NEWS>`、`<BUCKET>`
  指代协议主机；具体值只存在于代码的 `config.py`。
- **示例为合成值**：不含真实凭据、账号、设备或密钥。
- **路径只写数据根内逻辑路径**：不写宿主机绝对路径。
