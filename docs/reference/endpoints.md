# 端点表

本页由 `tools/gen_endpoint_reference.py` 从 `api._TABLE` 生成；条数以代码为准。
主机名用占位符：`<CDN>`、`<BUCKET>`、`<API>`、`<ACCOUNT>`、`<AUTH>`、`<NEWS>`、`<ALIAS>`。

## 种类

| 种类 | 含义 |
|---|---|
| `ack204` | 204 空体 |
| `buy` | 商店购买 |
| `donate` | 公会捐献 |
| `envelope` | 信封响应回放（归档明文重签） |
| `guild` | 公会建筑读 |
| `hero` | 见代码 |
| `info` | 玩家信息更新 |
| `mission` | 任务领奖 |
| `plain` | 原字节回放（账号/认证/资讯层） |
| `punch` | 签到卡 |
| `quest` | 出击一族现算（读写状态） |
| `salvage` | 卖/换素材 |
| `self` | 登录文档 + 状态覆盖层现拼 |
| `state` | 见代码 |
| `sweep` | 扫荡 |
| `tutorial` | 教程标记 |

## 表

| 主机 | 路径 | 种类 |
|---|---|---|
| `<ACCOUNT>` | `/Oauth/Pack/detail` | `plain` |
| `<ACCOUNT>` | `/Oauth/User/detail` | `plain` |
| `<ACCOUNT>` | `/dict/client` | `plain` |
| `<ACCOUNT>` | `/keys/v3` | `plain` |
| `<ACCOUNT>` | `/nppa/authentication/query` | `plain` |
| `<ACCOUNT>` | `/server/ts` | `plain` |
| `<ACCOUNT>` | `/v2/oauth/session` | `plain` |
| `<ACCOUNT>` | `/v2/oauth/token` | `plain` |
| `<API>` | `/avg/request` | `envelope` |
| `<API>` | `/comment/count` | `envelope` |
| `<API>` | `/comment/hot` | `envelope` |
| `<API>` | `/comment/list` | `envelope` |
| `<API>` | `/comment/player` | `envelope` |
| `<API>` | `/guild/applicants/list` | `envelope` |
| `<API>` | `/guild/assistants` | `envelope` |
| `<API>` | `/guild/building/reward` | `guild` |
| `<API>` | `/guild/building_messages` | `envelope` |
| `<API>` | `/guild/building_reward/list` | `guild` |
| `<API>` | `/guild/buildings` | `envelope` |
| `<API>` | `/guild/buildings/cost` | `envelope` |
| `<API>` | `/guild/check` | `envelope` |
| `<API>` | `/guild/donate` | `donate` |
| `<API>` | `/guild/info` | `envelope` |
| `<API>` | `/guild/member` | `envelope` |
| `<API>` | `/guild/member/update` | `ack204` |
| `<API>` | `/guild/members` | `envelope` |
| `<API>` | `/guild/status` | `envelope` |
| `<API>` | `/hero_bonus_point/list` | `envelope` |
| `<API>` | `/homeland/enter` | `envelope` |
| `<API>` | `/iap/list` | `envelope` |
| `<API>` | `/invite_code/get` | `envelope` |
| `<API>` | `/p/adv/achievements` | `envelope` |
| `<API>` | `/p/adv/info` | `envelope` |
| `<API>` | `/p/adv/leaderboard/guild` | `envelope` |
| `<API>` | `/p/adv/leaderboard/world` | `envelope` |
| `<API>` | `/p/adv/rank/week` | `envelope` |
| `<API>` | `/p/adv/reward` | `envelope` |
| `<API>` | `/p/auto_battle_settings/get` | `state` |
| `<API>` | `/p/auto_battle_settings/save` | `state` |
| `<API>` | `/p/banners` | `envelope` |
| `<API>` | `/p/chapter` | `envelope` |
| `<API>` | `/p/config` | `envelope` |
| `<API>` | `/p/events` | `envelope` |
| `<API>` | `/p/exchange_hero_event` | `envelope` |
| `<API>` | `/p/explore/chapter` | `envelope` |
| `<API>` | `/p/gashapons/detail` | `envelope` |
| `<API>` | `/p/hero/levelup` | `hero` |
| `<API>` | `/p/hero/rankup` | `hero` |
| `<API>` | `/p/hero/summon` | `hero` |
| `<API>` | `/p/info` | `info` |
| `<API>` | `/p/item/exchange` | `salvage` |
| `<API>` | `/p/item/sell` | `salvage` |
| `<API>` | `/p/items` | `envelope` |
| `<API>` | `/p/login` | `self` |
| `<API>` | `/p/lore/reward` | `envelope` |
| `<API>` | `/p/ly/button_state` | `envelope` |
| `<API>` | `/p/ly/logout_check` | `plain` |
| `<API>` | `/p/mails` | `envelope` |
| `<API>` | `/p/mission/reward` | `mission` |
| `<API>` | `/p/missions` | `mission` |
| `<API>` | `/p/notification/get` | `envelope` |
| `<API>` | `/p/notification/remove` | `ack204` |
| `<API>` | `/p/notifications` | `envelope` |
| `<API>` | `/p/parties` | `quest` |
| `<API>` | `/p/party_for_locked_character` | `quest` |
| `<API>` | `/p/player_server_list` | `envelope` |
| `<API>` | `/p/point_events` | `envelope` |
| `<API>` | `/p/profile` | `envelope` |
| `<API>` | `/p/quest/enter` | `quest` |
| `<API>` | `/p/quest/leave` | `quest` |
| `<API>` | `/p/quest/options` | `quest` |
| `<API>` | `/p/quest/options/choice` | `quest` |
| `<API>` | `/p/quest/scene` | `quest` |
| `<API>` | `/p/quest/sweep` | `sweep` |
| `<API>` | `/p/raid/reward` | `envelope` |
| `<API>` | `/p/refundable/skillIds` | `envelope` |
| `<API>` | `/p/reportLog` | `plain` |
| `<API>` | `/p/server_list` | `plain` |
| `<API>` | `/p/sign_in/special` | `envelope` |
| `<API>` | `/p/sign_in_card/get` | `punch` |
| `<API>` | `/p/sign_in_card/punch` | `punch` |
| `<API>` | `/p/sign_in_piggy_bank` | `envelope` |
| `<API>` | `/p/skill_level/upgrade` | `hero` |
| `<API>` | `/p/store` | `envelope` |
| `<API>` | `/p/store/buy` | `buy` |
| `<API>` | `/p/store/gashapons` | `envelope` |
| `<API>` | `/p/sublimation` | `hero` |
| `<API>` | `/p/triggers` | `envelope` |
| `<API>` | `/p/tutorial` | `tutorial` |
| `<API>` | `/redeem_code/get_setting` | `envelope` |
| `<API>` | `/redeem_code/show_entry` | `envelope` |
| `<API>` | `/v2/p/chapters` | `envelope` |
| `<AUTH>` | `/check_version` | `plain` |
| `<AUTH>` | `/client/customService` | `plain` |
| `<AUTH>` | `/client/login` | `plain` |
| `<AUTH>` | `/client/queryOrder` | `plain` |
| `<AUTH>` | `/client/setZone` | `plain` |
| `<AUTH>` | `/im/tls_signature` | `plain` |
| `<AUTH>` | `/product/packages` | `plain` |
| `<AUTH>` | `/sdk/login` | `plain` |
| `<NEWS>` | `/v1/<app>-game/news` | `plain` |

## 表外路径

未登记的路径返回 404，并在 `state/gap_404.json` 记一行；只记不转。
