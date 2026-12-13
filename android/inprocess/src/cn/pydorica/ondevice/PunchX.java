package cn.pydorica.ondevice;

import java.io.File;
import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;



















public final class PunchX {

    
    static final String GET = "/p/sign_in_card/get", PUNCH = "/p/sign_in_card/punch";
    static final long DAY = 86400L;
    static final int RESET_HOUR_CST = 5, CST_OFFSET = 8;
    static final List<String> SENT = Arrays.asList("coin", "freeGem", "medal", "paidGem", "ring", "soul");
    static final Map<Integer, String> PAY_CURRENCY = new LinkedHashMap<Integer, String>();
    static final Map<String, Integer> UPDATE_TYPE = new LinkedHashMap<String, Integer>();
    static final int UPDATE_ITEM = 12, DERIVE_DIRECT = 0, DERIVE_TICKET = 2;
    static final String SOURCE = "sign_in";

    

    static Map<String, Object> iapSample;

    
    static void setIapSample(byte[] plain) {
        iapSample = plain == null ? new LinkedHashMap<String, Object>()
                : St.obj(St.obj(Json.parse(new String(plain, Charset.forName("UTF-8")))).get("data"));
    }

    static {
        Integer[] pay = {0, 1, 2, 3, 4, 7, 8};
        String[] cell = {"coin", "ring", "soul", "freeGem", "medal", "paidGem", "freeGem"};
        for (int i = 0; i < pay.length; i++) PAY_CURRENCY.put(pay[i], cell[i]);
        UPDATE_TYPE.put("coin", Integer.valueOf(0));
        UPDATE_TYPE.put("ring", Integer.valueOf(1));
        UPDATE_TYPE.put("freeGem", Integer.valueOf(5));
    }

    public static void main(String[] args) throws IOException {
        if (args.length != 5) {
            System.err.println("用法: java PunchX <p_login.json> <rows目录> <get样本.plain> "
                    + "<向量.jsonl> <期望状态目录>");
            System.exit(2);
        }
        
        
        Game.load(null, args[1]);
        setIapSample(java.nio.file.Files.readAllBytes(Paths.get(args[2])));
        Map<String, Object> loginDoc = St.obj(Json.parse(read(args[0])));

        int pass = 0, fail = 0;
        for (String line : read(args[3]).split("\n")) {
            if (line.trim().isEmpty()) continue;
            Map<String, Object> v = St.obj(Json.parse(line));
            String wantState = St.s(v.get("want_state"));
            StateFile sf = null;
            if (!wantState.isEmpty()) {
                sf = new StateFile(new File(args[4], "jv/" + wantState));
                sf.save(St.obj(St.copy(v.get("state"))));     
            }
            St st = new St(loginDoc, St.obj(St.copy(v.get("state"))), sf);
            double now = ((Number) v.get("now")).doubleValue();
            String got = handle(st, St.s(v.get("path")), St.obj(v.get("req")), now);
            if (sf != null) st.flush();
            String want = v.get("resp") == null ? null : St.s(v.get("resp"));
            boolean ok = got == null ? want == null : got.equals(want);
            
            String stateDiff = ok && !wantState.isEmpty()
                    ? StateFile.diff(new File(args[4], wantState), sf.path()) : null;
            if (ok && stateDiff == null) { pass++; continue; }
            fail++;
            System.out.println("FAIL " + St.s(v.get("id")) + (stateDiff == null ? "（响应）" : "（状态文件）"));
            if (stateDiff != null) { System.out.println("  " + stateDiff); continue; }
            if (want == null || got == null) {
                System.out.println("  一边成交一边不成交：期望 " + (want == null ? "null" : "有")
                        + " 实得 " + (got == null ? "null" : "有"));
            } else {
                int i = 0;
                while (i < want.length() && i < got.length() && want.charAt(i) == got.charAt(i)) i++;
                int lo = Math.max(0, i - 90);
                System.out.println("  长度 期望 " + want.length() + " 实得 " + got.length()
                        + "，第一个不同在第 " + i + " 字符");
                System.out.println("    期望 …" + want.substring(lo, Math.min(want.length(), i + 70)));
                System.out.println("    实得 …" + got.substring(lo, Math.min(got.length(), i + 70)));
            }
        }
        System.out.println("向量 " + (pass + fail) + " 条：响应与落盘全等 " + pass
                + " 条、不同 " + fail + " 条；表 " + Game.loaded());
        if (fail > 0) System.exit(1);
    }

    static String handle(St st, String path, Map<String, Object> dto, double now) throws IOException {
        Object raw = st.table("signInStatus");
        if (!(raw instanceof Map)) return null;
        Map<String, Object> status = St.obj(raw);
        if (truthy(status.get("resetAt")) == false) return null;
        if (GET.equals(path)) {
            Map<String, Object> root = new LinkedHashMap<String, Object>();
            root.put("data", card(status, now));
            return Json.dump(root);
        }
        return punch(st, status, dto, now);
    }

    

    static Map<String, Object> card(Map<String, Object> status, double now) throws IOException {
        long today = today(status, now);
        Set<Long> marks = marks(status);
        Set<String> rewarded = rewarded(status);
        List<Object> day = new ArrayList<Object>(), week = new ArrayList<Object>(),
                month = new ArrayList<Object>(), ignore = new ArrayList<Object>();
        for (Object o : groupRows(status)) {
            Map<String, Object> row = St.obj(o);
            String cat = St.s(row.get("category"));
            long first = z(row.get("param1"));
            long last = z(row.get("param2"));
            if (last == 0) last = first;
            long progress; long span;
            if ("day".equals(cat)) { progress = marks.contains(Long.valueOf(first)) ? 1 : 0; span = 1; }
            else {
                progress = 0;
                for (Long d : marks) if (d.longValue() >= first && d.longValue() <= last) progress++;
                span = last - first + 1;
            }
            Map<String, Object> slot = new LinkedHashMap<String, Object>();
            slot.put("id", St.s(row.get("id")));
            List<Object> bucket = "day".equals(cat) ? day : ("week".equals(cat) ? week
                    : ("month".equals(cat) ? month : ignore));   
            slot.put("index", String.valueOf(bucket.size() + 1));      
            long statusCode = rewarded.contains(St.s(row.get("id"))) ? 0 : (last < today ? 1 : 2);
            slot.put("status", Long.valueOf(statusCode));
            Map<String, Object> r = new LinkedHashMap<String, Object>();
            r.put("giveType", z(row.get("giveType")));
            r.put("linkId", St.s(row.get("giveLinkId")));
            r.put("amount", z(row.get("giveAmount")));
            slot.put("reward", r);
            slot.put("currentProgress", Long.valueOf(progress));
            slot.put("maxProgress", Long.valueOf(span));
            bucket.add(slot);
        }
        List<long[]> prices = makeupPrices();
        long remaining = z(status.get("makeUpCounts"));
        long ordinal = prices.size() - remaining + 1;
        long payType = 0, amount = 0;
        boolean found = false;
        for (long[] p : prices) if (p[0] == ordinal) { payType = p[1]; amount = p[2]; found = true; break; }
        if (!found && !prices.isEmpty()) { payType = prices.get(prices.size() - 1)[1]; amount = prices.get(prices.size() - 1)[2]; }

        String todayId = "";
        for (Object o : groupRows(status)) {
            Map<String, Object> row = St.obj(o);
            if ("day".equals(St.s(row.get("category"))) && z(row.get("param1")) == today) {
                todayId = St.s(row.get("id")); break;
            }
        }
        long reset = nextReset(status);
        Map<String, Object> price = new LinkedHashMap<String, Object>();
        price.put("payType", Long.valueOf(payType));
        price.put("linkId", "");
        price.put("amount", Long.valueOf(amount));

        Map<String, Object> out = new LinkedHashMap<String, Object>();
        out.put("dailySlots", day);
        out.put("weeklySlots", week);
        out.put("monthlySlots", month);
        out.put("todayId", todayId);
        out.put("makeUpCounts", Long.valueOf(remaining));
        out.put("makeUpPrice", price);
        out.put("nextResetAt", Long.valueOf(reset));
        out.put("untilReset", Double.valueOf(Math.max(0.0, reset - now)));
        out.put("iapLevel", iapSample.get("iapLevel"));
        out.put("iapIconKey", iapSample.get("iapIconKey"));
        out.put("iapRewards", iapSample.get("iapRewards"));
        out.put("isIAPAvailable", iapSample.get("isIAPAvailable"));
        return out;
    }

    

    static String punch(St st, Map<String, Object> status, Map<String, Object> dto, double now)
            throws IOException {
        String slotId = St.s(dto.get("id")), kind = St.s(dto.get("type"));
        if (!"daily".equals(kind) && !"makeUp".equals(kind)) return null;
        Map<String, Object> row = null;
        for (Object o : groupRows(status)) {
            Map<String, Object> r = St.obj(o);
            if (St.s(r.get("id")).equals(slotId) && "day".equals(St.s(r.get("category")))) row = r;
        }
        if (row == null) return null;
        long today = today(status, now);
        Set<Long> marks = marks(status);
        Set<String> rewarded = rewarded(status);
        long day = z(row.get("param1"));
        if (rewarded.contains(slotId)) return null;

        Map<String, Object> items = St.obj(St.copy(st.map("items")));
        Map<String, Object> totals = St.obj(St.copy(st.map("itemTotals")));
        Map<String, Object> cur = St.obj(St.copy(st.map("currencies")));
        Map<String, Object> touched = new LinkedHashMap<String, Object>();
        Map<String, Long> spent = new LinkedHashMap<String, Long>();
        Map<String, Object> statusNext = status;

        if ("daily".equals(kind)) {
            if (day != today) return null;
        } else {
            if (day >= today) return null;
            List<long[]> prices = makeupPrices();
            long remaining = z(status.get("makeUpCounts"));
            if (remaining <= 0 || prices.isEmpty()) return null;
            long ordinal = prices.size() - remaining + 1;
            long[] price = prices.get(prices.size() - 1);
            for (long[] p : prices) if (p[0] == ordinal) price = p;
            String money = PAY_CURRENCY.get(Integer.valueOf((int) price[1]));
            if (money == null) return null;
            Map<String, Object> cell = St.obj(cur.get(money));
            if (cell == null || St.l(cell.get("current")) < price[2]) return null;
            cell.put("current", St.l(cell.get("current")) - price[2]);
            statusNext = copyExcept(status, "makeUpCounts", Long.valueOf(remaining - 1));
            spent.put(money, Long.valueOf(price[2]));
        }
        rewarded.add(slotId);
        marks.add(Long.valueOf(day));

        List<Object[]> gains = new ArrayList<Object[]>();
        Object[] g0 = grant(row, items, totals, cur, touched);
        if (g0 != null) gains.add(g0);
        gains.addAll(settle(statusNext, marks, rewarded, items, totals, cur, touched));

        Map<String, Object> saved = new LinkedHashMap<String, Object>(statusNext);
        Map<String, Object> mk = new LinkedHashMap<String, Object>();
        List<Long> sortedMarks = new ArrayList<Long>(marks);
        Collections.sort(sortedMarks);                       
        for (Long d : sortedMarks) mk.put(String.valueOf(d.longValue()), Boolean.TRUE);
        Map<String, Object> rw = new LinkedHashMap<String, Object>();
        List<String> sortedRewarded = new ArrayList<String>(rewarded);
        Collections.sort(sortedRewarded);                    
        for (String s : sortedRewarded) rw.put(s, Boolean.TRUE);
        saved.put("marks", mk);
        saved.put("rewardeds", rw);
        saved.put("updatedAt", Long.valueOf((long) now));

        
        
        
        st.put("items", items); st.put("itemTotals", totals); st.put("currencies", cur);
        st.put("signInStatus", saved);

        Map<String, Object> data = new LinkedHashMap<String, Object>();
        data.put("newSignInCard", card(saved, now));
        data.put("reward", result(cur, touched, totals, st));
        Map<String, Object> root = new LinkedHashMap<String, Object>();
        root.put("data", data);
        Map<String, Object> meta = meta(groupRows(status), day, slotId, gains, spent);
        if (meta != null) root.put("meta", meta);
        return Json.dump(root);
    }

    
    static Object[] grant(Map<String, Object> row, Map<String, Object> items, Map<String, Object> totals,
                          Map<String, Object> cur, Map<String, Object> touched) throws IOException {
        String link = strOrEmpty(row.get("giveLinkId"));   
        long amount = z(row.get("giveAmount"));
        if (link.isEmpty() || amount <= 0) return null;
        Map<String, Object> item = St.obj(Game.rows("Items").get(link));
        String money = item == null ? null : moneyOf(item);
        if (money != null && cur.containsKey(money)) {
            Map<String, Object> c = St.obj(cur.get(money));
            c.put("current", St.l(c.get("current")) + amount);
            c.put("total", St.l(c.get("total")) + amount);
            return new Object[]{"ticket", link, money, Long.valueOf(amount)};
        }
        Map<String, Object> have = St.obj(items.get(link));
        if (have == null) {
            have = new LinkedHashMap<String, Object>();
            have.put("id", link); have.put("count", 0L); have.put("total", St.l(totals.get(link)));
        }
        have.put("count", St.l(have.get("count")) + amount);
        have.put("total", St.l(have.get("total")) + amount);
        items.put(link, have);
        totals.put(link, St.l(totals.get(link)) + amount);
        touched.put(link, have);
        return new Object[]{"item", link, "", Long.valueOf(amount)};
    }

    static List<Object[]> settle(Map<String, Object> status, Set<Long> marks, Set<String> rewarded,
                                 Map<String, Object> items, Map<String, Object> totals,
                                 Map<String, Object> cur, Map<String, Object> touched) throws IOException {
        List<Object[]> out = new ArrayList<Object[]>();
        for (Object o : groupRows(status)) {
            Map<String, Object> row = St.obj(o);
            String cat = St.s(row.get("category"));
            if ("day".equals(cat) || rewarded.contains(St.s(row.get("id")))) continue;
            long first = z(row.get("param1")), last = z(row.get("param2"));
            if (last == 0) last = first;
            long have = 0;
            for (Long d : marks) if (d.longValue() >= first && d.longValue() <= last) have++;
            if (have == last - first + 1) {
                rewarded.add(St.s(row.get("id")));
                Object[] got = grant(row, items, totals, cur, touched);
                if (got != null) out.add(got);
            }
        }
        return out;
    }

    static Map<String, Object> meta(List<Object> rows, long day, String slotId,
                                    List<Object[]> gains, Map<String, Long> spent) {
        List<Object> records = new ArrayList<Object>();
        Map<String, Long> itemGains = new LinkedHashMap<String, Long>();
        Map<String, Long> moneyGains = new LinkedHashMap<String, Long>();
        for (Object[] g : gains) {
            String kind = (String) g[0], item = (String) g[1], cell = (String) g[2];
            long amount = ((Long) g[3]).longValue();
            Map<String, Object> one;
            if ("ticket".equals(kind)) {
                Integer ut = UPDATE_TYPE.get(cell);
                if (ut == null) return null;
                one = record(item, UPDATE_ITEM, amount, DERIVE_TICKET,
                        new Object[]{record("", ut.intValue(), amount, DERIVE_DIRECT, new Object[0])});
                moneyGains.put(cell, Long.valueOf(mv(moneyGains.get(cell)) + amount));
            } else {
                one = record(item, UPDATE_ITEM, amount, DERIVE_DIRECT, new Object[0]);
            }
            itemGains.put(item, Long.valueOf(mv(itemGains.get(item)) + amount));
            records.add(one);
        }
        String weekly = covering(rows, "week", day), monthly = covering(rows, "month", day);
        if (weekly == null || monthly == null) return null;
        Map<String, Object> reward = new LinkedHashMap<String, Object>();
        reward.put("updatedDailyId", slotId);
        reward.put("updatedWeeklyId", weekly);
        reward.put("updatedMonthlyId", monthly);
        Map<String, Object> deltaCur = new LinkedHashMap<String, Object>();
        for (String cell : SENT) {
            Map<String, Object> z = new LinkedHashMap<String, Object>();
            z.put("current", Long.valueOf(mv(moneyGains.get(cell)) - mv(spent.get(cell))));
            z.put("total", Long.valueOf(mv(moneyGains.get(cell))));
            deltaCur.put(cell, z);
        }
        Map<String, Object> deltaItems = new LinkedHashMap<String, Object>();
        for (Map.Entry<String, Long> e : itemGains.entrySet()) {
            Map<String, Object> row = new LinkedHashMap<String, Object>();
            row.put("id", e.getKey()); row.put("count", e.getValue()); row.put("total", e.getValue());
            deltaItems.put(e.getKey(), row);
        }
        Map<String, Object> block = new LinkedHashMap<String, Object>();
        block.put("currencies", deltaCur);
        block.put("exp", 0L); block.put("prestige", 0L); block.put("weekPrestige", 0L);
        block.put("deltaItems", deltaItems);
        block.put("deltaExpItems", new LinkedHashMap<String, Object>());
        block.put("alreadyHadItems", new LinkedHashMap<String, Object>());
        block.put("isTreasure", Boolean.FALSE);
        block.put("donateCoin", 0L); block.put("weekDonateCoin", 0L);
        block.put("donateRing", 0L); block.put("weekDonateRing", 0L);
        block.put("overflowExpToCoin", 0L);
        reward.put("reward", block);
        reward.put("isIAPCharged", Boolean.valueOf(truthy(iapSample.get("iapLevel"))));
        reward.put("updateMeta", records);
        return reward;
    }

    static Map<String, Object> record(String linkId, int updateType, long amount, int derive, Object[] kids) {
        Map<String, Object> m = new LinkedHashMap<String, Object>();
        m.put("source", SOURCE);
        m.put("updateType", Long.valueOf(updateType));
        m.put("linkId", linkId);
        m.put("amount", Long.valueOf(amount));
        m.put("delta", Long.valueOf(amount));
        m.put("deriveType", Long.valueOf(derive));
        List<Object> derivation = new ArrayList<Object>();
        for (Object k : kids) derivation.add(k);
        m.put("derivation", derivation);
        return m;
    }

    static Map<String, Object> result(Map<String, Object> cur, Map<String, Object> touched,
                                      Map<String, Object> totals, St st) {
        Map<String, Object> out = new LinkedHashMap<String, Object>();
        Map<String, Object> currencies = new LinkedHashMap<String, Object>();
        for (String k : SENT) if (cur.containsKey(k)) currencies.put(k, cur.get(k));
        out.put("currencies", currencies);
        out.put("heroes", new LinkedHashMap<String, Object>());
        out.put("items", touched);
        Map<String, Object> itemTotals = new LinkedHashMap<String, Object>();
        for (Object k : touched.keySet()) {                     
            Object t = totals.get(St.s(k));
            itemTotals.put(St.s(k), t == null ? Long.valueOf(0) : t);
        }
        out.put("itemTotals", itemTotals);
        Map<String, Object> guild = st.map("guild");
        Map<String, Object> donate = St.obj(st.loadDonate());
        out.put("level", st.table("level"));
        out.put("exp", st.table("exp"));
        out.put("prestige", st.table("prestige"));
        Object wp = donate.get("weekPrestige");
        Object docWp = st.table("weekPrestige");
        out.put("weekPrestige", wp != null ? wp : (docWp != null ? docWp : Long.valueOf(0)));
        out.put("donateCoin", guild.get("donateCoin"));
        out.put("weekDonateCoin", guild.get("weekDonateCoin"));
        out.put("donateRing", guild.get("donateRing"));
        out.put("weekDonateRing", guild.get("weekDonateRing"));
        out.put("avatarIds", st.table("avatarIds"));
        out.put("purchaseStats", st.table("purchaseStats"));
        out.put("warehouse", st.table("warehouse"));
        out.put("expItems", st.table("expItems"));
        return out;                                                 
    }

    

    static long today(Map<String, Object> status, double now) {
        return (long) Math.floor((now - z(status.get("resetAt"))) / DAY) + 1;
    }

    static long nextReset(Map<String, Object> status) {
        long step = ((RESET_HOUR_CST - CST_OFFSET) % 24 + 24) % 24 * 3600L;
        long grid = z(status.get("resetAt")) + 27 * DAY;
        long k = Math.floorDiv(grid - step + DAY - 1, DAY);
        return k * DAY + step;
    }

    static List<Object> groupRows(Map<String, Object> status) throws IOException {
        String group = St.s(status.get("groupId"));
        List<Object> out = new ArrayList<Object>();
        for (Object o : Game.list("SignInReward")) {
            Map<String, Object> r = St.obj(o);
            if (St.s(r.get("groupId")).equals(group)) out.add(r);
        }
        return out;
    }

    static List<long[]> makeupPrices() throws IOException {
        List<long[]> out = new ArrayList<long[]>();
        for (Object o : Game.list("ExtraProducts")) {
            Map<String, Object> r = St.obj(o);
            if (!"signChance".equals(St.s(r.get("category")))) continue;
            out.add(new long[]{z(r.get("param1")), z(r.get("payType")), z(r.get("amount"))});
        }
        Collections.sort(out, new java.util.Comparator<long[]>() {
            public int compare(long[] a, long[] b) { return Long.compare(a[0], b[0]); }
        });
        return out;
    }

    static Set<Long> marks(Map<String, Object> status) {
        Set<Long> out = new LinkedHashSet<Long>();
        Object m = status.get("marks");
        if (m instanceof Map) for (Map.Entry<String, Object> e : St.obj(m).entrySet())
            if (truthy(e.getValue())) out.add(Long.valueOf(St.s(e.getKey())));   
        return out;
    }

    static Set<String> rewarded(Map<String, Object> status) {
        Set<String> out = new LinkedHashSet<String>();
        Object m = status.get("rewardeds");
        if (m instanceof Map) for (Map.Entry<String, Object> e : St.obj(m).entrySet())
            if (truthy(e.getValue())) out.add(St.s(e.getKey()));
        return out;
    }

    static String moneyOf(Map<String, Object> item) {
        if (truthy(item.get("viewable")) || z(item.get("sellAmount")) != 1
                || z(item.get("sellType")) == 9) return null;      
        return PAY_CURRENCY.get(Integer.valueOf((int) z(item.get("sellCurrency"))));
    }

    static String covering(List<Object> rows, String cat, long day) {
        for (Object o : rows) {
            Map<String, Object> r = St.obj(o);
            if (!cat.equals(St.s(r.get("category")))) continue;
            long first = z(r.get("param1")), last = z(r.get("param2"));
            if (last == 0) last = first;
            if (first <= day && day <= last) return St.s(r.get("id"));
        }
        return null;
    }

    static Map<String, Object> copyExcept(Map<String, Object> m, String key, Object value) {
        Map<String, Object> out = new LinkedHashMap<String, Object>(m);
        out.put(key, value);
        return out;
    }

    static boolean truthy(Object v) {
        if (v == null) return false;
        if (v instanceof Boolean) return ((Boolean) v).booleanValue();      
        return !"".equals(St.s(v)) && !"0".equals(St.s(v));
    }
    static long z(Object v) {
        if (v == null) return 0L;
        
        
        if (v instanceof String) {
            String s = ((String) v).trim();
            return s.isEmpty() ? 0L : Long.parseLong(s);
        }
        return St.l(v);
    }
    static String strOrEmpty(Object v) { return truthy(v) ? St.s(v) : ""; }
    static long mv(Long v) { return v == null ? 0 : v.longValue(); }
    static String read(String p) throws IOException {
        return new String(Files.readAllBytes(Paths.get(p)), Charset.forName("UTF-8"));
    }
}
