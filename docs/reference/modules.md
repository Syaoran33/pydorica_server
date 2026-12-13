# 模块

## 入口与基础设施

| 模块 | 职责 |
|---|---|
| `__main__.py` | CLI、起机横幅、Uvicorn 启动 |
| `app.py` | ASGI：Host 分派、CDN 与 `/info` 分支、业务转交、请求日志 |
| `config.py` | 路径、主机名、端口、密钥来源；数据根解析 |
| `tls.py` | 多主机自签证书与 SNI 切换 |

## CDN

| 模块 | 职责 |
|---|---|
| `imperium.py` | 三条 URL 形状、gzip 保真、等长别名替换、`/info` |
| `asseturl.py` | 响应明文里的对象存储直链替换（可选） |

## 业务公共件

| 模块 | 职责 |
|---|---|
| `api.py` | `_TABLE` 分派、响应装配 |
| `envelope.py` | 信封加解密、DTO 键名与白名单标量提取 |
| `snapshots.py` | 归档索引与选取（`find`/`plains`/`pairs`） |
| `gaps.py` | 404 缺口台账 |

## 业务实现

| 模块 | 端点族 |
|---|---|
| `quest.py` | 出击、场景、结算、遭遇事件 |
| `buy.py` | 商店购买 |
| `donate.py` | 公会捐献 |
| `heroops.py` | 英雄升级/升阶/技能/升华/召唤 |
| `missions.py` | 任务列表与领奖 |
| `building.py` | 公会建筑待领与领取 |
| `sweep.py` | 扫荡 |
| `punch.py` | 签到卡 |
| `salvage.py` | 卖/换素材 |
| `tutorial.py` | 教程标记 |
| `playerinfo.py` | 玩家信息更新 |
| `reward.py` | 奖励账本公共件 |
| `notifications.py` / `notificationget.py` | 通知投影 / 按父级挑族 |
| `pointevents.py` / `events.py` | 积分活动 / 活动族 |
| `mail.py` / `guildcheck.py` | 邮件 / 公会归属 |
| `serverlist.py` / `chapters.py` | 服务器面板 / 章节列表 |
| `gashadetail.py` / `gashapool.py` | 卡池详情 / 卡池货架 |
| `state.py` | 基线 + 覆盖层、同源名单、原子落盘 |

## 工具（`tools/`）

| 脚本 | 职责 |
|---|---|
| `paths.py` | 工具链路径与环境解析 |
| `doctor.py` | 工具链体检 |
| `export_endpoints.py` | 导端点/头/同源名单 TSV |
| `export_rows.py` | 从 gamedata 切配置表 |
| `build_inprocess_dex.py` | 编进程内 dex 并校验类都在 |
| `build_helper_apk.py` | 编辅助应用 APK |
| `release_check.py` | 仓库卫生与文档完整性 |

## Android

| 目录 | 说明 |
|---|---|
| `android/inprocess/` | 进程内服务端 Java 实现（详见其 README） |
| `android/helper/` | VpnService 辅助应用（详见其 README） |
