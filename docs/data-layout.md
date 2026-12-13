# 数据根

服务端不附带数据：运行时读取一个由使用者准备的**数据根**，可写状态也落在其中。
优先级：`--data-root` > `PYDORICA_DATA_ROOT` > 仓库内 `data/`。解析见 `config.py`；
首次启动自动创建可写目录与只读目录空壳，缺只读输入不影响进程启动（对应端点 404）。

## 目录

```text
data/
├── imperium/
│   ├── latest/                      # 七个数据集的 /latest 指针文档（解压后字节）
│   └── raw/                         # 上游原始 gzip（可选）
├── raw/imperium/<dataset>/<uuid>    # 各数据集 gamedata msgpack 本体
├── output/imperium/json/gamedata.json  # 转换后的配置表（现算模块用）
├── replay/                          # 响应归档（命名见 docs/protocol.md）
├── intake/                          # 单独审阅过的模板归档（可选）
├── login/p_login.json               # 登录基线文档（PYDORICA_LOGIN 可换名）
├── assets/                          # client_assets 资源树
│   └── raw/
├── dialog/ eventdata/ charAssets/ video/   # 附加资源落点（可选）
├── envelope.key                     # 16 字节信封密钥（PYDORICA_AES_KEY 优先）
└── state/                           # 可写目录
    ├── state.json                   # 覆盖层 + 独立块
    ├── requests.jsonl               # 请求日志
    ├── gap_404.json                 # 缺口台账
    └── certs/                       # 自签 CA 与叶子（含私钥）
```

## 指针文档（`imperium/latest/`）

- 文件名必须含 `_client_latest_`；前缀翻译成数据集名：

| 前缀 | 数据集 |
|---|---|
| `settings` | settings |
| `gamedata` | gamedata |
| `localization` | localization |
| `char_ssets` | charAssets |
| `dialog` | dialog |
| `android` | android |
| `android_xp` | androidExp |

- 内容为 msgpack，四键 `CT/I/PT/R`；uuid 不参与查找。

## 数据集本体

- `raw/imperium/<dataset>/<uuid>`：URL 里 `client_gamedata/<uuid>/default/gamedata` 的 uuid；
- `imperium/raw/` 里的 gzip 只用于"客户端要 gzip"时保真发送；
- `output/imperium/json/gamedata.json`：顶层键为表名、值为行数组；现算模块按表名读取。

## 资源树（`assets/` 等）

- `client_assets` 按**文件名**索引，先见先得；目录顺序见 `config.ASSET_DIRS`；
- 同名文件不会报错，先命中的生效。

## 登录基线（`login/p_login.json`）

- 一份完整账号文档；出击一族要求顶层 `data` 含 `parties`、`heroes`、`warehouse`、`quests`；
- 覆盖层为空时 `/p/login` 输出与这份文档逐字节相等；
- 换账号/换数据版本时替换此文件，并清空 `state/state.json` 的 `login` 覆盖层。

## 状态（`state/`）

- `state.json`：顶层块 `auto_battle_settings`、`login`、`battles`、`store`、`donate`、`guildprod` 等；
- `requests.jsonl`：一行一发；`gap_404.json`：表外路径计数与请求键名；
- `certs/`：首次启动生成；私钥只在本目录，已在 `.gitignore`。

## 密钥

- 信封 key：`<data-root>/envelope.key`（16 字节）或 `PYDORICA_AES_KEY`；
- 缺失不拦启动，第一发业务读才报错；
- 两种运行形态共用同一数据根时必须用同一把 key。

## 最小可用子集

跑"只读面板"至少需要：`login/p_login.json`、对应端点的 `replay/` 归档、`envelope.key`。
跑 CDN 需要 `imperium/latest` 与 `assets/`。写侧与出击一族还需要
`output/imperium/json/gamedata.json` 与对应关卡模板。
