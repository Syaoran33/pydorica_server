# android/inprocess

与 `src/pydorica_server` 同一套协议契约的 Java 实现，运行在游戏进程内，监听
`127.0.0.1` 高位端口。`android/README.md` 说明了为什么必须在进程内。

## 类

| 类 | 职责 |
|---|---|
| `ServerMain` | 入口：参数解析、数据装载、绑环回端口 |
| `Wire` | TLS + HTTP 分派（按 Host/SNI 选证书，按路径分派 CDN 或业务） |
| `Cdn` | CDN 三条路径的字节供给 |
| `EnvelopeX` | 信封加解密 |
| `Dispatch` / `St` | 端点表装载与分派；状态基线与覆盖层 |
| `StateFile` | 状态原子落盘 |
| `Game` / `Rows` | 配置表装载与查询 |
| `Json` / `Io` / `Vec` | JSON 与字节工具 |
| `Keys` / `OnDeviceCa` / `TlsWire` | 手机内自签 CA 与叶子、KeyStore 组装 |
| `Blobs` | 资源包两种形态：目录与 APK 内 `assets/srv/` |
| `Replay` | 归档枚举与选取 |
| `Merge` / `LoginSlice` | 同源合并与登录基线切片 |
| `*X.java` | 各端点族实现 |

## 资源包

zip 形态下全部位于 `assets/srv/`：

```text
relay/                 响应归档（命名同 Python 侧 replay/）
relay-index.tsv        归档名 + 真实 mtime
p_login.json           登录基线文档
endpoints.tsv          主机 \t 路径 \t 种类
headers.tsv            主机 \t 头名 \t 头值
shared.tsv             路径 \t 逗号分隔的键
rows/                  配置表切片（tools/export_rows.py）
aes.key                信封密钥（16 字节，使用者自备）
state.json             只读初值
cdn/ + cdn.tsv + cdn-hosts.txt + asset-url.txt + asset-dir.txt + port.txt
ca/ leaf/              证书材料（私钥只在构建产物）
```

## 构建与宿主调试

```bash
uv run python tools/build_inprocess_dex.py
java -cp build/inprocess/classes cn.pydorica.ondevice.ServerMain \
     --serve 18443 <数据目录> <证书目录>
```

`ServerMain --copy <源> <目标>` 只做整树复制。
