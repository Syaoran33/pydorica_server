# android/helper

辅助应用：`VpnService` **只接管 DNS**，把名单内主机名解析到环回；其余流量直连。
不代理全部流量、不终止 TLS、不做证书中间人。机制见 [`../../docs/client.md`](../../docs/client.md)。

## 文件

| 文件 | 职责 |
|---|---|
| `AndroidManifest.xml` | VpnService 声明、前台服务与通知权限 |
| `src/cn/pydorica/route/MainActivity.java` | 界面：地址/端口、启停、安装根证书 |
| `src/cn/pydorica/route/RouteService.java` | VPN 服务：建隧道、DNS 应答、名单匹配、生命周期 |
| `src/cn/pydorica/route/Relay.java` | 环回端口 TCP 字节搬运 |
| `src/cn/pydorica/route/CertProvider.java` | 通过 `content://` 把随包根证书递给系统证书安装器 |

## 常量

- `RouteService.NAMES`：会被答成环回的主机名；客户端 URL 的主机必须在此名单内。
- `RouteService.RELAY_PORT`：必须与客户端包内 URL 端口、服务端下发 URL 端口三者一致。
- 名单外一律 `NXDOMAIN`，保证不向官方主机发流量。

## 构建

```bash
uv run python tools/build_helper_apk.py --ca <data-root>/state/certs/pydorica-ca.crt
```

`--ca` 是服务端生成的根证书**公钥**，作为 `assets/pydorica-ca.crt` 打进辅助包。
需要 `JAVA_HOME`、`ANDROID_JAR`、`R8_JAR`、`AAPT2`、`FRAMEWORK_RES`；未配置
`KEYSTORE` 时脚本在 `build/` 下生成本地 debug 签名库（已被 gitignore）。

## 使用顺序

1. 服务端起好并生成根证书；
2. 安装辅助应用与用户级根 CA；
3. 填服务端地址与端口，启动；
4. 启动游戏。

关闭通知即断网；手机重启后不自启（设计如此）。
