# android/

| 目录 | 是什么 | 运行位置 |
|---|---|---|
| `inprocess/` | 进程内服务端（Java）：随游戏进程启动，监听环回高位端口 | 游戏进程内 |
| `helper/` | 辅助应用（VpnService）：只接管 DNS，把名单内主机名解析到环回 | 独立应用 |

两块配合即"进程内服务端 + 只答 DNS 的辅助应用"；也可用独立 Python 服务端
（`src/`）配辅助应用中继，见 [`../docs/client.md`](../docs/client.md)。

## 构建

纯 `javac` + D8 + aapt2，不需要 Gradle：

```bash
uv run python tools/doctor.py
uv run python tools/build_inprocess_dex.py
uv run python tools/build_helper_apk.py --ca <data-root>/state/certs/pydorica-ca.crt
```

Android SDK 组件路径全部由环境变量指定，仓库不附带专有二进制。

## 边界

仓库只提供源码与构建脚本；把 dex 与服务端资源包注入客户端属于使用者自备产物，
本仓库不提供客户端修改工具，也不分发安装包。签名材料必须本机生成并保持在
`.gitignore` 覆盖的构建目录内。
