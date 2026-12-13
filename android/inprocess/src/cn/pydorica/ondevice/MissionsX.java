package cn.pydorica.ondevice;

import java.io.File;
import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
















public final class MissionsX {

    static final String READ = "/p/missions";
    static final String CLAIM = "/p/mission/reward";
    static final List<String> SENT = Arrays.asList("coin", "freeGem", "medal", "paidGem", "ring", "soul");
    static final Map<Integer, String> PAY_CURRENCY = new LinkedHashMap<Integer, String>();
    static final Map<Integer, String> GIVE_MONEY = new LinkedHashMap<Integer, String>();
    static final Map<String, Integer> UT = new LinkedHashMap<String, Integer>();
    static final int UT_ITEM = 12, DERIVE_DIRECT = 0, DERIVE_TICKET = 2, LIMITFIN = 14, TREASURE = 9;

    static {
        PAY_CURRENCY.put(0, "coin"); PAY_CURRENCY.put(1, "ring"); PAY_CURRENCY.put(2, "soul");
        PAY_CURRENCY.put(3, "freeGem"); PAY_CURRENCY.put(4, "medal");
        PAY_CURRENCY.put(7, "paidGem"); PAY_CURRENCY.put(8, "freeGem");
        GIVE_MONEY.put(0, "coin"); GIVE_MONEY.put(1, "ring"); GIVE_MONEY.put(8, "freeGem");
        UT.put("coin", 0); UT.put("ring", 1); UT.put("freeGem", 5);
    }

    public static void main(String[] args) throws IOException {
        if (args.length != 5) {
            System.err.println("用法: java MissionsX <p_login.json> <rows目录> <missions样本.plain> "
                    + "<向量.jsonl> <期望状态目录>");
            System.exit(2);
        }
        
        
        
        Game.load(null, args[1]);
        
        String samplePlain = read(args[2]);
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
            String got = handle(st, St.s(v.get("path")), St.obj(v.get("req")), samplePlain);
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
                System.out.println("    期望 …" + want.substring(lo, Math.min(want.length(), i + 60)));
                System.out.println("    实得 …" + got.substring(lo, Math.min(got.length(), i + 60)));
            }
        }
        System.out.println("向量 " + (pass + fail) + " 条：响应与落盘全等 " + pass
                + " 条、不同 " + fail + " 条；表 " + Game.loaded());
        if (fail > 0) System.exit(1);
    }

    

    static String handle(St st, String path, Map<String, Object> dto, String samplePlain)
            throws IOException {
        Map<String, Object> table = current(st, samplePlain);
        if (READ.equals(path)) {
            
            
            
            
            Object tabs = dto == null ? null : dto.get("tabs");
            if ("default".equals(tabs)) {
                Map<String, Object> cut = new LinkedHashMap<String, Object>();
                for (Map.Entry<String, Object> e : table.entrySet()) {
                    if (!e.getKey().startsWith("tutorial")) cut.put(e.getKey(), e.getValue());
                }
                table = cut;
            }
            Map<String, Object> data = new LinkedHashMap<String, Object>();
            data.put("missions", table);
            Map<String, Object> root = new LinkedHashMap<String, Object>();
            root.put("data", data);
            return Json.dump(root);
        }
        return claim(st, dto, table);
    }

    


    @SuppressWarnings("unchecked")
    static Map<String, Object> current(St st, String samplePlain) {
        Object stored = st.overlay().get("missions");
        if (stored != null) return (Map<String, Object>) stored;
        Object data = St.obj(Json.parse(samplePlain)).get("data");
        return St.obj(St.obj(data).get("missions"));
    }

    static String claim(St st, Map<String, Object> dto, Map<String, Object> table)
            throws IOException {
        String missionId = St.s(dto.get("missionId"));
        String tab = St.s(dto.get("tab"));
        String bucket = null;
        Map<String, Object> row = null;
        for (Map.Entry<String, Object> e : table.entrySet()) {
            for (Object o : St.arr(e.getValue())) {
                if (St.s(St.obj(o).get("id")).equals(missionId)) { bucket = e.getKey(); row = St.obj(o); }
            }
        }
        if (row == null || !bucket.equals(tab)) return null;
        if (!"limit".equals(bucket)) return null;                    
        if (St.l(row.get("current")) < St.l(row.get("target"))) return null;
        Map<String, Object> mrow = St.obj(Game.rows("Missions").get(missionId));
        if (mrow == null || !St.s(mrow.get("tab")).equals(bucket)) return null;
        Map<String, Object> grant = grant(mrow);
        if (grant == null) return null;

        
        Map<String, Object> items = St.obj(St.copy(st.map("items")));
        Map<String, Object> totals = St.obj(St.copy(st.map("itemTotals")));
        Map<String, Object> cur = St.obj(St.copy(st.map("currencies")));
        Map<String, Object> touched = new LinkedHashMap<String, Object>();
        String kind = St.s(grant.get("kind")), cell = St.s(grant.get("cell"));
        long amount = St.l(grant.get("amount"));
        if ("money".equals(kind) || "ticket".equals(kind)) {
            Map<String, Object> c = St.obj(cur.get(cell));
            if (c == null) return null;
            c.put("current", St.l(c.get("current")) + amount);
            c.put("total", St.l(c.get("total")) + amount);
        } else {
            String item = St.s(grant.get("item"));
            Map<String, Object> have = St.obj(items.get(item));
            if (have == null) {
                have = new LinkedHashMap<String, Object>();
                have.put("id", item); have.put("count", 0L); have.put("total", St.l(totals.get(item)));
            }
            have.put("count", St.l(have.get("count")) + amount);
            have.put("total", St.l(have.get("total")) + amount);
            items.put(item, have);
            totals.put(item, St.l(totals.get(item)) + amount);
            touched.put(item, have);
        }
        Map<String, Object> after = after(table, bucket, missionId);
        
        
        
        st.put("items", items); st.put("itemTotals", totals); st.put("currencies", cur);
        st.put("missions", after);

        Map<String, Object> data = new LinkedHashMap<String, Object>();
        data.put("missions", after);
        data.putAll(result(cur, touched, st));
        Map<String, Object> root = new LinkedHashMap<String, Object>();
        root.put("data", data);
        root.put("meta", meta(grant));
        return Json.dump(root);
    }

    
    static Map<String, Object> grant(Map<String, Object> mrow) throws IOException {
        long give = St.l(mrow.get("giveType"));
        String link = St.s(mrow.get("giveLinkId"));
        long amount = St.l(mrow.get("giveAmount"));
        Map<String, Object> out = new LinkedHashMap<String, Object>();
        if (amount <= 0) return null;
        String money = GIVE_MONEY.get(Integer.valueOf((int) give));
        if (money != null) { out.put("kind", "money"); out.put("cell", money); out.put("amount", amount); return out; }
        if (give != 9) return null;
        Map<String, Object> item = St.obj(Game.rows("Items").get(link));
        if (item == null) return null;
        if (St.l(item.get("category")) == TREASURE) return null;      
        if (isMoneyTicket(item)) {
            String cell = PAY_CURRENCY.get(Integer.valueOf((int) St.l(item.get("sellCurrency"))));
            if (cell == null || !UT.containsKey(cell)) return null;
            out.put("kind", "ticket"); out.put("item", link); out.put("cell", cell); out.put("amount", amount);
            return out;
        }
        out.put("kind", "item"); out.put("item", link); out.put("amount", amount);
        return out;
    }

    static boolean isMoneyTicket(Map<String, Object> item) {
        Object viewable = item.get("viewable");
        boolean isView = viewable instanceof Boolean && ((Boolean) viewable).booleanValue();
        return !isView && St.l(item.get("sellAmount")) == 1 && St.l(item.get("sellType")) != 9;
    }

    
    static Map<String, Object> after(Map<String, Object> table, String bucket, String missionId) {
        Map<String, Object> out = new LinkedHashMap<String, Object>();
        for (Map.Entry<String, Object> e : table.entrySet()) {
            List<Object> kept = new ArrayList<Object>();
            for (Object o : St.arr(e.getValue())) {
                Map<String, Object> row = St.obj(o);
                if (St.s(row.get("id")).equals(missionId)) continue;
                if (e.getKey().equals(bucket) && St.l(row.get("type")) == LIMITFIN) {
                    Map<String, Object> bumped = new LinkedHashMap<String, Object>(row);
                    bumped.put("current", St.l(row.get("current")) + 1);
                    kept.add(bumped);
                } else kept.add(row);
            }
            out.put(e.getKey(), kept);
        }
        return out;
    }

    
    static Map<String, Object> result(Map<String, Object> cur, Map<String, Object> touched, St st) {
        Map<String, Object> out = new LinkedHashMap<String, Object>();
        Map<String, Object> currencies = new LinkedHashMap<String, Object>();
        for (String k : SENT) if (cur.containsKey(k)) currencies.put(k, cur.get(k));
        out.put("currencies", currencies);
        out.put("heroes", new LinkedHashMap<String, Object>());
        out.put("items", touched);
        Map<String, Object> itemTotals = new LinkedHashMap<String, Object>();
        for (Object k : touched.keySet()) itemTotals.put(St.s(k), st.map("itemTotals").get(St.s(k)));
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
        out.put("flags", new LinkedHashMap<String, Object>());
        return out;
    }

    
    static Map<String, Object> meta(Map<String, Object> grant) {
        String kind = St.s(grant.get("kind")), cell = St.s(grant.get("cell"));
        long amount = St.l(grant.get("amount"));
        Map<String, Object> cur = new LinkedHashMap<String, Object>();
        for (String k : SENT) {
            Map<String, Object> z = new LinkedHashMap<String, Object>();
            z.put("current", 0L); z.put("total", 0L);
            cur.put(k, z);
        }
        if ("money".equals(kind) || "ticket".equals(kind)) {
            Map<String, Object> c = new LinkedHashMap<String, Object>();
            c.put("current", amount); c.put("total", amount);
            cur.put(cell, c);
        }
        Map<String, Object> record = new LinkedHashMap<String, Object>();
        Map<String, Object> delta = new LinkedHashMap<String, Object>();
        if ("item".equals(kind) || "ticket".equals(kind)) {
            Map<String, Object> row = new LinkedHashMap<String, Object>();
            row.put("id", grant.get("item")); row.put("count", amount); row.put("total", amount);
            delta.put(St.s(grant.get("item")), row);
        }
        record.put("source", "mission");
        
        
        record.put("updateType", "money".equals(kind) ? UT.get(cell).intValue() : UT_ITEM);
        record.put("linkId", "item".equals(kind) || "ticket".equals(kind) ? grant.get("item") : "");
        record.put("amount", amount); record.put("delta", amount);
        record.put("deriveType", "ticket".equals(kind) ? DERIVE_TICKET : DERIVE_DIRECT);
        List<Object> derivation = new ArrayList<Object>();
        if ("ticket".equals(kind)) {
            Map<String, Object> child = new LinkedHashMap<String, Object>(record);
            child.put("updateType", UT.get(cell)); child.put("linkId", "");
            child.put("deriveType", DERIVE_DIRECT); child.put("derivation", new ArrayList<Object>());
            derivation.add(child);
        }
        record.put("derivation", derivation);

        Map<String, Object> m = new LinkedHashMap<String, Object>();
        m.put("currencies", cur);
        m.put("exp", 0L); m.put("prestige", 0L); m.put("weekPrestige", 0L);
        m.put("deltaItems", delta);
        m.put("deltaExpItems", new LinkedHashMap<String, Object>());
        m.put("alreadyHadItems", new LinkedHashMap<String, Object>());
        m.put("isTreasure", Boolean.FALSE);
        m.put("donateCoin", 0L); m.put("weekDonateCoin", 0L);
        m.put("donateRing", 0L); m.put("weekDonateRing", 0L);
        m.put("overflowExpToCoin", 0L);
        List<Object> um = new ArrayList<Object>(); um.add(record);
        m.put("updateMeta", um);
        return m;
    }

    

    static String read(String path) throws IOException {
        return new String(Files.readAllBytes(Paths.get(path)), Charset.forName("UTF-8"));
    }
}