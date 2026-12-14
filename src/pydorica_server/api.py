"""业务层分派表与响应装配。"""


from __future__ import annotations

import json
import time

from . import (asseturl, buy, building, chapters, config, donate, envelope, events, gashadetail,
               gashapool, guildcheck, heroops, mail, missions, notificationget, notifications,
               playerinfo, pointevents, punch, quest, salvage, serverlist, snapshots, state, sweep,
               synthesize, tutorial)
from .imperium import Hit

API_H = {
    "Content-Type": "application/json",
    "Keep-Alive": "timeout=50",
    "Strict-Transport-Security": "max-age=15724800; includeSubDomains",
}
ACCOUNT_H = {
    "Server": "Tengine",
    "Content-Type": "application/json;charset=UTF-8",
}
AUTH_H = {
    "Content-Type": "text/json;charset=UTF-8",
    "Strict-Transport-Security": "max-age=15724800; includeSubDomains",
}
SERMO_H = {
    "Content-Type": "application/json",
    "Keep-Alive": "timeout=50",
    "Cache-Control": "public,s-maxage=300",
    "Strict-Transport-Security": "max-age=15724800; includeSubDomains",
}
AES = {"Aes": "true"}

ENVELOPE = (
    "/p/player_server_list",
    "/v2/p/chapters",
    "/p/mails",
    "/p/store/gashapons",
    "/p/events",
    "/p/point_events",
    "/p/notifications",
    "/p/notification/get",
    "/p/adv/reward",
    "/p/raid/reward",
    "/p/lore/reward",
    "/p/sign_in/special",
    "/p/sign_in_piggy_bank",
    "/homeland/enter",
    "/hero_bonus_point/list",
    "/invite_code/get",
    "/p/exchange_hero_event",
    "/guild/status",
    "/p/triggers",
    "/p/banners",
)
ADV_REPLAY = (
    "/p/adv/achievements",
    "/p/adv/rank/week",
    "/p/adv/leaderboard/world",
    "/p/adv/leaderboard/guild",
)
PLAIN = (
    "/p/ly/logout_check",
    "/p/reportLog",
    "/p/server_list",
)

GAINED = (
    "/avg/request",
    "/comment/count",
    "/comment/hot",
    "/comment/list",
    "/comment/player",
    "/guild/applicants/list",
    "/guild/assistants",
    "/guild/building_messages",
    "/guild/buildings",
    "/guild/buildings/cost",
    "/guild/check",
    "/guild/info",
    "/guild/member",
    "/guild/members",
    "/iap/list",
    "/p/adv/info",
    "/p/chapter",
    "/p/config",
    "/p/explore/chapter",
    "/p/gashapons/detail",
    "/p/items",
    "/p/ly/button_state",
    "/p/profile",
    "/p/refundable/skillIds",
    "/p/store",
    "/redeem_code/get_setting",
    "/redeem_code/show_entry",
)
STATE = (
    "/p/auto_battle_settings/get",
    "/p/auto_battle_settings/save",
)

SELF = ("/p/login",)

QUEST = quest.PATHS

DONATE = donate.PATHS

BUY = buy.PATHS

TUTORIAL = tutorial.PATHS

INFO = playerinfo.PATHS

SALVAGE = salvage.PATHS

HEROOPS = heroops.PATHS

PUNCH = punch.PATHS

MISSION = (missions.READ,)
MISSION_CLAIM = (missions.CLAIM,)

GUILD = (building.READ,)
GUILD_CLAIM = (building.CLAIM,)

SWEEP = (sweep.PATH,)

ACK204 = ("/guild/member/update", "/p/notification/remove")

RETIME = ("/p/store",)


def retime(plain: bytes, now: int | None = None) -> bytes:
    now = int(time.time()) if now is None else now
    d = json.loads(plain)
    st = d.get("data", {}).get("store")
    if not isinstance(st, dict) or not isinstance(st.get("expiredAt"), int):
        return plain
    span = st["expiredAt"] - st.get("updatedAt", st["expiredAt"] - st.get("untilExpired", 0))
    if span <= 0:
        span = int(st.get("untilExpired") or 7 * 86400)
    st["updatedAt"] = now
    st["expiredAt"] = now + span
    st["untilExpired"] = float(span)
    return json.dumps(d, separators=(",", ":")).encode()

ACCOUNT = (
    "/v2/oauth/session",
    "/Oauth/User/detail",
    "/nppa/authentication/query",
    "/server/ts",
    "/dict/client",
    "/keys/v3",
    "/Oauth/Pack/detail",
    "/v2/oauth/token",
)
AUTH = (
    "/client/login",
    "/sdk/login",
    "/check_version",
    "/client/customService",
    "/client/queryOrder",
    "/client/setZone",
    "/product/packages",
    "/im/tls_signature",
)
SERMO = ("/v1/sdorica-game/news",)

_TABLE = {
    config.API_HOST: {p: "envelope" for p in ENVELOPE}
    | {p: "envelope" for p in GAINED}
    | {p: "envelope" for p in ADV_REPLAY}
    | {p: "plain" for p in PLAIN}
    | {p: "self" for p in SELF}
    | {p: "state" for p in STATE}
    | {p: "quest" for p in QUEST}
    | {p: "donate" for p in DONATE}
    | {p: "ack204" for p in ACK204}
    | {p: "buy" for p in BUY}
    | {p: "tutorial" for p in TUTORIAL}
    | {p: "info" for p in INFO}
    | {p: "salvage" for p in SALVAGE}
    | {p: "hero" for p in HEROOPS}
    | {p: "punch" for p in PUNCH}
    | {p: "mission" for p in MISSION + MISSION_CLAIM}
    | {p: "guild" for p in GUILD + GUILD_CLAIM}
    | {p: "sweep" for p in SWEEP},
    config.ACCOUNT_HOST: {p: "plain" for p in ACCOUNT},
    config.AUTH_HOST: {p: "plain" for p in AUTH},
    config.SERMO_HOST: {p: "plain" for p in SERMO},
}
_HEADERS = {
    config.API_HOST: API_H,
    config.ACCOUNT_HOST: ACCOUNT_H,
    config.AUTH_HOST: AUTH_H,
    config.SERMO_HOST: SERMO_H,
}


def endpoints() -> list[tuple[str, str]]:
    return [(host, path) for host, table in _TABLE.items() for path in table]


_PATH_HOST: dict[str, str] = {}
for _host, _table in _TABLE.items():
    for _path in _table:
        if _path in _PATH_HOST:
            raise RuntimeError(
                f"path {_path} 同时挂在 {_PATH_HOST[_path]} 与 {_host} 名下："
                f"环回档按 path 找主家这一条就不成立了，得先决定回哪一家")
        _PATH_HOST[_path] = _host
if "/info" in _PATH_HOST:
    raise RuntimeError(f"path /info 已被 {_PATH_HOST['/info']} 占着，`app.serve` 那一条要改顺序")
_PATH_HOST["/info"] = config.API_HOST


def host_for(host: str, path: str) -> str:
    if not config.HOST_LITERAL or host != config.HOST_LITERAL:
        return host
    return _PATH_HOST.get(path, host)


def sample_backed() -> list[tuple[str, str]]:
    return [(host, path) for host, table in _TABLE.items() for path, kind in table.items()
            if (kind in ("envelope", "plain") or path in quest.TEMPLATE_PATHS)]


def computed() -> list[tuple[str, str]]:
    backed = set(sample_backed())
    return [(host, path) for host, path in endpoints() if (host, path) not in backed]


def serve(host: str, path: str, body: bytes = b"", now: int | None = None) -> Hit | None:
    kind = _TABLE.get(host, {}).get(path)
    if kind is None:
        return None
    headers = dict(_HEADERS[host])
    mail_fallback = ""
    point_fallback = ""
    notif_fallback = ""
    gcheck_fallback = ""
    if kind == "self":
        body = envelope.seal(state.login())
        return Hit(f"<self-signed {path}>", body, headers | AES)
    if kind == "quest":
        dto = json.loads(envelope.unseal(body))
        plain = quest.handle(path, dto, now=now)
        if plain is None:
            return None
        return Hit(f"<quest {path} questId={dto.get('questId')}>", envelope.seal(plain), headers | AES)
    if kind == "donate":
        dto = json.loads(envelope.unseal(body)) if body else {}
        return Hit(f"<donate {path}>", envelope.seal(donate.handle(dto)), headers | AES)
    if kind == "buy":
        plain = envelope.unseal(body) if body else None
        if plain is None:
            return None
        data = buy.handle(json.loads(plain))
        if data is None:
            return None
        return Hit(f"<buy {path}>", envelope.seal(data), headers | AES)
    if kind == "tutorial":
        plain = envelope.unseal(body) if body else None
        if plain is None:
            return None
        data = tutorial.handle(json.loads(plain))
        if data is None:
            return None
        return Hit(f"<tutorial {path}>", envelope.seal(data), headers | AES)
    if kind == "salvage":
        plain = envelope.unseal(body) if body else None
        if plain is None:
            return None
        data = salvage.handle(json.loads(plain))
        if data is None:
            return None
        return Hit(f"<salvage {path}>", envelope.seal(data), headers | AES)
    if kind == "punch":
        plain = envelope.unseal(body) if body else None
        data = punch.handle(path, json.loads(plain) if plain else {}, now=now)
        if data is None:
            return None
        return Hit(f"<punch {path}>", envelope.seal(data), headers | AES)
    if kind == "mission":
        dto = json.loads(envelope.unseal(body)) if body else {}
        data = missions.handle(path, dto)
        if data is None:
            return None
        return Hit(f"<mission {path}>", envelope.seal(data), headers | AES)
    if kind == "guild":
        data = building.handle(path)
        if data is None:
            return None
        return Hit(f"<guild {path}>", envelope.seal(data), headers | AES)
    if kind == "sweep":
        plain = envelope.unseal(body) if body else None
        if plain is None:
            return None
        data = sweep.handle(json.loads(plain))
        if data is None:
            return None
        return Hit(f"<sweep {path}>", envelope.seal(data), headers | AES)
    if kind == "hero":
        plain = envelope.unseal(body) if body else None
        if plain is None:
            return None
        data = heroops.handle(path, json.loads(plain))
        if data is None:
            return None
        return Hit(f"<hero {path}>", envelope.seal(data), headers | AES)
    if kind == "info":
        plain = envelope.unseal(body) if body else None
        if plain is None:
            return None
        data = playerinfo.handle(json.loads(plain))
        if data is None:
            return None
        return Hit(f"<info {path}>", envelope.seal(data), headers | AES)
    if kind == "state":
        dto = json.loads(envelope.unseal(body))
        if path.endswith("/save"):
            state.put(dto["teamIds"], dto["setting"])
            return Hit("<state 204>", b"", headers, 204)
        plain = json.dumps({"data": {"setting": state.setting(dto["teamId"])}},
                           separators=(",", ":")).encode()
        return Hit(f"<state {path}>", envelope.seal(plain), headers | AES)
    if kind == "ack204":
        return Hit("<ack 204>", b"", headers, 204)

    if kind == "envelope" and path == mail.PATH:
        rendered = mail.render()
        if rendered is not None:
            return Hit(f"<sealed mail {path}>", envelope.seal(rendered), headers | AES)
        mail_fallback = " mail?缺料"
    if kind == "envelope" and path == pointevents.PATH:
        group = pointevents.request_group(body)
        if group is None:
            point_fallback = " point?无体"
        else:
            got = pointevents.render(group)
            if got.body is not None:
                return Hit(f"<sealed point={group} {path}>", envelope.seal(got.body), headers | AES)
            if got.refuse:
                return None
            point_fallback = f" point?{got.why}"
    if kind == "envelope" and path == notifications.PATH:
        got = notifications.derive(body)
        if got.body is not None:
            return Hit(f"<sealed notif {path}>", envelope.seal(got.body), headers | AES)
        if got.refuse:
            return None
        notif_fallback = f" notif?{got.why}"
    if kind == "envelope" and path == guildcheck.PATH:
        rendered = guildcheck.render()
        if rendered is not None:
            return Hit(f"<sealed gcheck {path}>", envelope.seal(rendered), headers | AES)
        gcheck_fallback = " gcheck?缺料"
    snap = snapshots.find(host, path)
    if snap is None:
        # B 档：读端点在归档缺失时先按配置表合成结构，让客户端继续走下去。
        # 写端点与账号/认证层不在这里合成。
        if kind == "envelope":
            made = synthesize.render(path)
            if made is not None:
                made = state.merge(path, made)
                return Hit(f"<synthetic {path}>", envelope.seal(made), headers | AES)
        return None
    if kind == "envelope":
        base = snap.plain
        stem = snap.stem
        store_tag = ""
        srv_tag = ""
        chapters_tag = ""
        events_tag = ""
        events_cat: str | None = None
        notifget_tag = ""
        detail_tag = ""
        if path == buy.STORE_PATH:
            st = buy.request_store(body)
            picked = buy.store_plain(st)
            if picked is not None:
                base, store_tag = picked, f" store={st}"
            elif st:
                store_tag = f" store?{st}"
        if path == events.PATH:
            events_cat = events.request_category(body)
            if events_cat is None:
                events_tag = " events?无体"
            else:
                got = events.pick(events_cat)
                if got is None:
                    return None
                base, stem = got
        if path == gashadetail.PATH:
            got = gashadetail.pick(body)
            if got is not None:
                base, stem = got[0], got[1]
                detail_tag = f" detail={got[2]}"
        if path == notificationget.PATH:
            topics = notificationget.request_topics(body)
            if topics is None:
                notifget_tag = " notifget?无体"
            elif topics is notificationget.ABSENT or not isinstance(topics, list)                     or len(topics) != 1 or not isinstance(topics[0], str):
                return None
            else:
                got = notificationget.pick(topics[0])
                if got is None:
                    return None
                base, stem = got
                notifget_tag = f" notifget={topics[0]}"
        plain = state.merge(path, base)
        tag = "sealed+state" if plain is not base else "sealed"
        if path in RETIME:
            shifted = retime(plain, now)
            if shifted != plain:
                plain = shifted
                tag += "+retime"
        if path == buy.STORE_PATH:
            stocked = buy.apply_stock(plain)
            if stocked is not plain:
                plain = stocked
                tag += "+stock"
        if path == building.STATUS:
            dotted = building.dot(plain)
            if dotted is not plain:
                plain = dotted
                tag += "+dot"
        if path == serverlist.PATH:
            plain, why = serverlist.derive(plain)
            srv_tag = " srvlist" if why is None else f" srvlist?{why}"
        if path == chapters.PATH:
            derived, why = chapters.derive(plain)
            if why is None:
                plain = derived
                chapters_tag = " chapters"
            else:
                chapters_tag = f" chapters?{why}"
        if path == events.PATH and events_cat is not None:
            derived, why = events.derive(plain, events_cat)
            if why is None:
                plain = derived
                events_tag = f" events={events_cat}"
            else:
                events_tag = f" events?{why}"
        plain, pool_n = gashapool.append(plain)
        pool_tag = f"+pool×{pool_n}" if pool_n else ""
        plain, url_n = asseturl.rewrite(plain)
        url_tag = f"+url×{url_n}" if url_n else ""
        return Hit(f"<{tag}{store_tag}{srv_tag}{chapters_tag}{events_tag}{notifget_tag}"
                   f"{mail_fallback}{point_fallback}{notif_fallback}{gcheck_fallback}"
                   f"{detail_tag}{pool_tag}{url_tag} {stem}>",
                   envelope.seal(plain), headers | AES, snap.status)
    return Hit(f"<replayed {snap.stem}>", snap.body, headers, snap.status)
