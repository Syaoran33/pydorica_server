# 客户端接入

> 仅用于个人存档研究，不提供资源或客户端分发。

## 两种形态

| | 独立服务端（调试档） | 进程内服务端（默认档） |
|---|---|---|
| 跑在哪 | 电脑/局域网机器：`pydorica-server` | 游戏进程内：`android/inprocess`（Java） |
| 监听 | `--host` 指定，默认 `127.0.0.1:14443` | `127.0.0.1` 高位端口（`port.txt` 可覆盖） |
| 辅助应用 | 答 DNS + 环回中继 | 只答 DNS |
| 状态文件 | `<data-root>/state/state.json` | 应用私有目录（与上一档不共享） |

两档账本独立；切换后看到进度差异是两份文件，不是缺陷。

## 为什么服务端要进游戏进程

Android 11+ 外部应用读不到游戏自己的数据目录，而服务端要读的资源就在那里。
因此只有两种落点：进程内，或服务端自带数据。进程内形态的约束：

- ART 上拿不到 SNI → 用一张 SAN 写全的主机叶证书；
- 直接 `ZipFile` 随机读 APK 内 `assets/srv/`，不首启解压；
- 只绑 `127.0.0.1` 高位端口。

## 零 root 传输面

- 辅助应用用 `VpnService` **只接管 DNS**：名单内主机名答 `127.0.0.1`，名单外 NXDOMAIN；
  TCP 全部直连。
- 普通应用绑不了 1024 以下端口，所以端口必须写进 URL 与包内常量。
- 环回中继只搬字节，不做 TLS 终止。
- 关闭通知即断网；手机重启后不自启（清单里没有开机自启接收器，这是设计）。
- 域名名单、环回端口见 `android/helper/src/cn/pydorica/route/RouteService.java`。

## 证书

- 自签根 CA + 每主机一张叶子；用户安装根 CA（用户级）；
- `CN=主机名` 同时带 SAN；签发方 DN 必须与叶子 issuer 逐字节一致；
- 一套网络栈只比证书 CN、不建链，另一套会正常建链；验证要同时看账号层，不能只看 CDN 是否 200；
- 用户级 CA 的安装方式随系统版本变化；CA 轮换后旧证书失效；
- 证书与私钥在 `<data-root>/state/certs/`，不进仓库。

## 构建

```bash
uv run python tools/doctor.py                       # 工具链体检
uv run python tools/build_inprocess_dex.py          # build/inprocess/dex/classes.dex
uv run python tools/build_helper_apk.py --ca <data-root>/state/certs/pydorica-ca.crt
uv run python tools/export_endpoints.py --out build/bundle
uv run python tools/export_rows.py --out build/bundle
```

环境变量：`JAVA_HOME`、`ANDROID_JAR`、`R8_JAR`、`AAPT2`、`FRAMEWORK_RES`；
签名库用 `KEYSTORE` + `KEYSTORE_PASS_FILE`，不设时辅助应用构建会生成本地 debug 库。
产物目录 `build/` 被 `.gitignore` 覆盖。

## 打包常量（必须咬合）

五处地址/端口任何两处不一致，症状都是"证书装了、VPN 开了、游戏一句请求都不发"：

1. 客户端 metadata 里的 CDN 引导字面量（主机:端口）；
2. 账号层 dex 里的账号 URL；
3. 进程内服务端监听端口；
4. 服务端下发 URL 的端口（`PYDORICA_URL_PORT`）；
5. 数据体内绝对 URL 的等长别名（`PYDORICA_CDN_DATA_ALIAS`，长度必须等于官方主机名）。

活动图是明文直链（80 端口），普通应用不可绑；服务端把签出的 JSON 里这类 URL
换成本机答得到的别名 URL（`asseturl.py`，可选）。

## 客户端重建的结构性结论

官方客户端有完整性校验，因此"保留壳、盘上打补丁"不可行；可分发的是重建客户端
（明文元数据 + 空心桩 + 官方 runner 回填 + 少量手写入口），安装前需卸载官方客户端，
外部元数据副本需随包刷新，仅 64 位。**本仓库不提供客户端修改或注入工具**，
该产物由使用者自行准备。

## 安全边界

进程内形态必须把 CA 私钥随客户端包分发（服务端要在手机内出示叶子），
拿到包的人可为名单内主机签任意证书。该形态只适用于本机与可信网络，不承诺生产级安全。
