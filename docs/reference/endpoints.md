# 端点表

本页由 `tools/gen_endpoint_reference.py` 从 `api._TABLE` 生成；条数以代码为准。
主机名用占位符：`<CDN>`、`<BUCKET>`、`<API>`、`<ACCOUNT>`、`<AUTH>`、`<NEWS>`、`<ALIAS>`。

档位定义见 [`../strategy.md`](../strategy.md)：A=可复算、B=可推导结构、C=不透明需回放、D=服务端语义。

## 种类

| 种类 | 处理路径 | 档位 |
|---|---|---|
| `ack204` | 204 空体 | A |
| `buy` | 商店购买 | D |
| `donate` | 公会捐献 | D |
| `envelope` | 归档明文重签 | B |
| `guild` | 公会建筑读 | B |
| `hero` | 英雄信息更新 | D |
| `info` | 玩家信息更新 | D |
| `mission` | 任务领奖 | D |
| `plain` | 账号/认证/资讯层，原字节回放 | C |
| `punch` | 签到卡 | D |
| `quest` | 出击一族现算（读写状态） | D |
| `salvage` | 卖/换素材 | D |
| `self` | 登录文档 + 状态覆盖层现拼 | A |
| `state` | 自动战斗偏好：读状态、写覆盖层 | A |
| `sweep` | 扫荡 | D |
| `tutorial` | 教程标记 | D |

## 表

| 主机 | 路径 | 种类 | 档位 |
|---|---|---|---|
| `<ACCOUNT>` | `/Oauth/Pack/detail` | `plain` | C |
| `<ACCOUNT>` | `/Oauth/User/detail` | `plain` | C |
| `<ACCOUNT>` | `/dict/client` | `plain` | C |
| `<ACCOUNT>` | `/keys/v3` | `plain` | C |
| `<ACCOUNT>` | `/nppa/authentication/query` | `plain` | C |
| `<ACCOUNT>` | `/server/ts` | `plain` | C |
| `<ACCOUNT>` | `/v2/oauth/session` | `plain` | C |
| `<ACCOUNT>` | `/v2/oauth/token` | `plain` | C |
| `<API>` | `/avg/request` | `envelope` | B |
| `<API>` | `/comment/count` | `envelope` | B |
| `<API>` | `/comment/hot` | `envelope` | B |
| `<API>` | `/comment/list` | `envelope` | B |
| `<API>` | `/comment/player` | `envelope` | B |
| `<API>` | `/guild/applicants/list` | `envelope` | B |
| `<API>` | `/guild/assistants` | `envelope` | B |
| `<API>` | `/guild/building/reward` | `guild` | B |
| `<API>` | `/guild/building_messages` | `envelope` | B |
| `<API>` | `/guild/building_reward/list` | `guild` | B |
| `<API>` | `/guild/buildings` | `envelope` | B |
| `<API>` | `/guild/buildings/cost` | `envelope` | B |
| `<API>` | `/guild/check` | `envelope` | B |
| `<API>` | `/guild/donate` | `donate` | D |
| `<API>` | `/guild/info` | `envelope` | B |
| `<API>` | `/guild/member` | `envelope` | B |
| `<API>` | `/guild/member/update` | `ack204` | A |
| `<API>` | `/guild/members` | `envelope` | B |
| `<API>` | `/guild/status` | `envelope` | B |
| `<API>` | `/hero_bonus_point/list` | `envelope` | B |
| `<API>` | `/homeland/enter` | `envelope` | B |
| `<API>` | `/iap/list` | `envelope` | B |
| `<API>` | `/invite_code/get` | `envelope` | B |
| `<API>` | `/p/adv/achievements` | `envelope` | B |
| `<API>` | `/p/adv/info` | `envelope` | B |
| `<API>` | `/p/adv/leaderboard/guild` | `envelope` | B |
| `<API>` | `/p/adv/leaderboard/world` | `envelope` | B |
| `<API>` | `/p/adv/rank/week` | `envelope` | B |
| `<API>` | `/p/adv/reward` | `envelope` | B |
| `<API>` | `/p/auto_battle_settings/get` | `state` | A |
| `<API>` | `/p/auto_battle_settings/save` | `state` | A |
| `<API>` | `/p/banners` | `envelope` | B |
| `<API>` | `/p/chapter` | `envelope` | B |
| `<API>` | `/p/config` | `envelope` | B |
| `<API>` | `/p/events` | `envelope` | B |
| `<API>` | `/p/exchange_hero_event` | `envelope` | B |
| `<API>` | `/p/explore/chapter` | `envelope` | B |
| `<API>` | `/p/gashapons/detail` | `envelope` | B |
| `<API>` | `/p/hero/levelup` | `hero` | D |
| `<API>` | `/p/hero/rankup` | `hero` | D |
| `<API>` | `/p/hero/summon` | `hero` | D |
| `<API>` | `/p/info` | `info` | D |
| `<API>` | `/p/item/exchange` | `salvage` | D |
| `<API>` | `/p/item/sell` | `salvage` | D |
| `<API>` | `/p/items` | `envelope` | B |
| `<API>` | `/p/login` | `self` | A |
| `<API>` | `/p/lore/reward` | `envelope` | B |
| `<API>` | `/p/ly/button_state` | `envelope` | B |
| `<API>` | `/p/ly/logout_check` | `plain` | C |
| `<API>` | `/p/mails` | `envelope` | B |
| `<API>` | `/p/mission/reward` | `mission` | D |
| `<API>` | `/p/missions` | `mission` | D |
| `<API>` | `/p/notification/get` | `envelope` | B |
| `<API>` | `/p/notification/remove` | `ack204` | A |
| `<API>` | `/p/notifications` | `envelope` | B |
| `<API>` | `/p/parties` | `quest` | D |
| `<API>` | `/p/party_for_locked_character` | `quest` | D |
| `<API>` | `/p/player_server_list` | `envelope` | B |
| `<API>` | `/p/point_events` | `envelope` | B |
| `<API>` | `/p/profile` | `envelope` | B |
| `<API>` | `/p/quest/enter` | `quest` | D |
| `<API>` | `/p/quest/leave` | `quest` | D |
| `<API>` | `/p/quest/options` | `quest` | D |
| `<API>` | `/p/quest/options/choice` | `quest` | D |
| `<API>` | `/p/quest/scene` | `quest` | D |
| `<API>` | `/p/quest/sweep` | `sweep` | D |
| `<API>` | `/p/raid/reward` | `envelope` | B |
| `<API>` | `/p/refundable/skillIds` | `envelope` | B |
| `<API>` | `/p/reportLog` | `plain` | C |
| `<API>` | `/p/server_list` | `plain` | C |
| `<API>` | `/p/sign_in/special` | `envelope` | B |
| `<API>` | `/p/sign_in_card/get` | `punch` | D |
| `<API>` | `/p/sign_in_card/punch` | `punch` | D |
| `<API>` | `/p/sign_in_piggy_bank` | `envelope` | B |
| `<API>` | `/p/skill_level/upgrade` | `hero` | D |
| `<API>` | `/p/store` | `envelope` | B |
| `<API>` | `/p/store/buy` | `buy` | D |
| `<API>` | `/p/store/gashapons` | `envelope` | B |
| `<API>` | `/p/sublimation` | `hero` | D |
| `<API>` | `/p/triggers` | `envelope` | B |
| `<API>` | `/p/tutorial` | `tutorial` | D |
| `<API>` | `/redeem_code/get_setting` | `envelope` | B |
| `<API>` | `/redeem_code/show_entry` | `envelope` | B |
| `<API>` | `/v2/p/chapters` | `envelope` | B |
| `<AUTH>` | `/check_version` | `plain` | C |
| `<AUTH>` | `/client/customService` | `plain` | C |
| `<AUTH>` | `/client/login` | `plain` | C |
| `<AUTH>` | `/client/queryOrder` | `plain` | C |
| `<AUTH>` | `/client/setZone` | `plain` | C |
| `<AUTH>` | `/im/tls_signature` | `plain` | C |
| `<AUTH>` | `/product/packages` | `plain` | C |
| `<AUTH>` | `/sdk/login` | `plain` | C |
| `<NEWS>` | `/v1/<app>-game/news` | `plain` | C |

## 表外路径

读端点默认尝试合成 B 档响应；写端点与安全敏感路径返回 404，并在 `state/gap_404.json` 记一行；只记不转。
