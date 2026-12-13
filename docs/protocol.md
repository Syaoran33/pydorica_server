# 协议

## 主机与传输

- 一个 TLS 端口服务多个主机名；按 SNI 选证书，按 `Host` 头分派。
- 每主机一张自签叶子：`CN=<主机名>`，带 SAN；链 = 叶子 + 根。
- CDN 族：`<CDN>`、`<BUCKET>`、可选别名；业务族：`<API>`、`<ACCOUNT>`、`<AUTH>`、`<SERMO>`。
- 具体主机值只在 `src/pydorica_server/config.py`，文档不展开。

## 信封

业务层请求体与响应体同一具封装：

```text
{"sign": base64( IV(16B) ‖ AES-128-CBC( PKCS7(明文) ) )}    紧凑 JSON
```

规则：

| 项 | 值 |
|---|---|
| 密钥 | 两侧共用 16 字节静态 key，来自 `PYDORICA_AES_KEY` 或 `<data-root>/envelope.key` |
| IV | 随机 16 字节，前置在密文前 |
| 填充 | PKCS7（`pad = 16 - len % 16`） |
| 响应头 | 带 `Aes: true` 客户端才按信封解析 |
| 204 | 无 body、不带 `Aes`、不带 `Content-Length` |
| 错误 | 明文 `{"error":…,"description":…}`，不套信封 |
| 非信封 body | 账号层与第三方端点；`unseal()` 返回 `None` 是正常分支 |

## CDN

三条路径形状，均不带 query：

```text
/<dataset>/client_latest/<uuid>/latest                 指针文档（msgpack：CT,I,PT,R）
/<dataset>/client_gamedata/<uuid>/default/gamedata     数据集本体（msgpack：A,C,E）
/<dataset>/client_assets/<uuid>/<file>                 资源文件（按文件名寻址，uuid 不参与查找）
```

- 客户端接受 gzip 时优先发原始 gzip 字节（不重压缩）；
- 头口径：CDN 侧发固定 `Server` 头，`latest` 用 `no-store`，`gamedata` 用
  `public,max-age=300,s-maxage=600`；不发 ETag；
- `/info`：约 320 字节明文 JSON，含 `status/app/component/sha1/additional`，
  `additional.imperium` 给各命名空间 revision，时间戳为 9 位小数；
- 数据体里的绝对 URL 需要换主机/端口时做**等长替换**；不等长直接抛，不静默跳过；
- 对象存储的明文直链在签出的 JSON 里替换成本机答得到的别名 URL（可选，两变量齐才启用）；
- 畸形路径按原样 404，不兜底。

## 账号与认证链

启动链依次经过账号层、认证层、业务层与聊天签名端点；其中若干响应是白盒/确定性密文，
**只能在本地原样回放**，不能重造。关键契约：

- 认证层登录响应的 `data.token` 成为后续请求的 `Access-Token`；
- 启动链上部分端点必须 2xx（账号层、`/info`、玩家服务器列表、登出检查）；缺样本即卡启动；
- 带 query 的端点每次会话 query 都变：回放匹配**剥掉 query**，前缀截断点必须带 `=`；
- `/p/login` 请求体里的摘要字段由客户端计算，服务端只接收；
- 第三方（防沉迷、IM）不复刻，也不为其签证书。

## 业务 API

- 响应顶层只两种：`{"data":…}` 或 `{"data":…,"meta":…}`；
- `meta` 键：`t1`、`t2`、`deltaSeconds`、`firstLogin`、`heroVisibilities`、`isExploring`；
- 身份头：`Access-Token`、`Device-Id`、`Device-Platform`、`Game-Data-Revision`、`Request-Id`，
  另有少数写动作带签名头 `HMAC`；服务端不因缺某个头拒请求；
- 读侧响应键名大小写不敏感（客户端有回退）；请求侧键名是客户端写死的 camelCase；
- 一 URI 多动作：按请求体分派（商店按 `storeType`、卡池按 `packId`、活动按 `category`、
  通知按 `topics`、捐献按有无 `coin/ring`）；
- 请求体三档：信封、有 DTO 键、无 body；GET 只看 query；
- 战斗权威在客户端：服务端发剧本、收 `result` 与战斗哈希链、结账；
- 未登记路径：404，并写缺口台账（主机、方法、次数、请求键名），只记不转。

## 状态

- 基线：完整账号文档（只读）；覆盖层：按 `data` 顶层键整键替换；无删键语义，`null` 合法；
- 覆盖层为空时 `/p/login` 输出与基线**逐字节相等**；
- 独立块：自动战斗偏好、对局 ID→关卡、商店货架、捐献、公会建筑待领清单；
- 同源名单 `SHARED`：某个值若在多份响应里出现，只允许从状态取；`merge()` 在出口替换；
- 嵌套名（`guild.donateCoin`）表示出处是覆盖层某块的子键；子集场景走逐键投影；
- 写入：临时文件 + `os.replace`；一次账一笔写；
- 同源名单写死而非每次扫盘：归档变化会让形状悄悄变，等于悄悄改行为。

## 回放与样本选择

归档放在 `<data-root>/replay/`，命名：

```text
{HHMMSS}_{host}{path}~{status}.resp    线路原字节
{HHMMSS}_{host}{path}~{status}.plain   明文（只有套了信封的响应才有）
{HHMMSS}_{host}{path}~{status}.hdrs    响应头
{HHMMSS}_{host}{path}~req              请求原字节
{HHMMSS}_{host}{path}~req.plain        请求明文
```

- 路径里 `/`→`~`、`?`→`_`，整串截 120 字符；
- 同一 host+path 取 **mtime 最新的 2xx**；不按文件名 HHMMSS 排；
- query 两侧剥掉再配；前缀截断点必须带 `=`；
- `.plain` 是否存在本身是判据：没有信封的响应不能套信封；
- 目录在运行中被改动时 `find()` 会强制重扫再认。
