# 架构

## 四层

| 层 | 模块 | 回答方式 |
|---|---|---|
| 离线 CDN | `imperium.py` | 三条 URL 形状 → 数据根字节；gzip 保真；数据体 URL 等长替换 |
| 账号/认证回放 | `api.py`（`plain` 种类） | 原字节回放归档 |
| 业务 API | `api.py` + 业务模块 | 回放、现算、状态记账；表外 404 + 台账 |
| 状态 | `state.py` | 基线文档 + 覆盖层 + 独立块；原子落盘 |

入口：`app.py` 按 TLS SNI / Host 分派；`tls.py` 每主机一张自签叶子（CN=主机名 + SAN）。

## 请求流

```text
TLS(SNI) → app.serve
  ├─ Host ∈ CDN 族 → imperium.cdn_file（latest / gamedata / assets）
  ├─ Host=API 且 path=/info → imperium.info_hit
  └─ 其余 → api.serve(host, path, body)
        ├─ _TABLE 未登记 → None → 404 + gaps.record
        ├─ 能读归档前算出的种类 → 直接算（self / ack204 / 各业务族）
        └─ 回放种类 → snapshots.find → state.merge → envelope.seal
```

日志：`state/requests.jsonl`，每请求一行；头默认只记名字，请求体只记 DTO 键名。

## 不变量

1. **零外发**：服务端不向外部主机发请求。
2. **单源**：同一数值多处出现时只从状态取（`state.SHARED` + `merge()`）。
3. **fail-closed**：形状不符直接抛；未证形状返回 404，不猜。
4. **原子落盘**：临时文件 + `os.replace`；一笔账一次写。
5. **日志不落值**：凭据、token、账号值不入日志；白名单标量除外。
6. **字节保真**：回放端点发给客户端的明文字节与归档一致（覆盖层为空时逐字节相等）。
7. **两档状态独立**：独立服务端与进程内服务端各写自己的状态文件。

## 非目标

- 联机、匹配、公会战；充值/内购/运营排期；服务端计算战斗；资源或客户端分发。

## 扩展点

- 新端点：在 `api._TABLE` 登记 `(host, path) -> kind`，实现对应 `handle()`/`render()`；
- 新写侧：只改状态里实际动过的键，并在 `state.SHARED` 同步该值在复读响应里的出口；
- 新回放族：归档命名与选取规则见 [`protocol.md`](protocol.md#回放与样本选择)。
