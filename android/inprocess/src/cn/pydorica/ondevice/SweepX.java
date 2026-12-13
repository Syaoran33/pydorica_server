package cn.pydorica.ondevice;

import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;






















public final class SweepX {

    static final String SOURCE = "quest", WILDCARD_SOURCE = "quest;wildcardItem";
    static final long CHANCE = 1L, MUST_DROP = 10000L;
    static final long WILDCARD_CAT = 6L, MINERAL = 1L, PLAYER_EXP_CAT = 4L;
    static final long GIVE_ITEM = 9L, GIVE_PLAYER_EXP = 14L;
    static final int UT_COIN = 0, UT_EXP = 9, UPDATE_ITEM = 12;
    static final int DERIVE_TICKET = 2, DERIVE_OVERFLOW = 4;
    static final long LEVEL_CAP = 80L, EXP_CAP = 2_000_000L;
    static final List<String> SENT = SalvageX.SENT;
    
    static final Map<String, String> COLORS = new LinkedHashMap<String, String>();
    static {
        COLORS.put("605", "gold");
        COLORS.put("606", "black");
        COLORS.put("607", "white");
    }

    

    static boolean ready() {
        return quests != null && extra != null && items != null && constants != null
                && heroes != null && drop != null && crystal != null;
    }

    static Map<String, Object> quests, extra, items, constants, heroes, drop, crystal;

    public static void main(String[] args) throws IOException {
        if (args.length != 3) {
            System.err.println("用法: java SweepX <p_login.json> <gamedata.json> <向量.jsonl>");
            System.exit(2);
        }
        loadTables(read(args[1]));

        int pass = 0, fail = 0;
        for (String line : read(args[2]).split("\n")) {
            if (line.trim().isEmpty()) continue;
            Map<String, Object> v = St.obj(Json.parse(line));
            St st = new St(args[0], St.obj(St.copy(v.get("state"))));
            String got = handle(st, St.obj(v.get("req")));
            String want = v.get("resp") == null ? null : St.s(v.get("resp"));
            boolean ok = got == null ? want == null : got.equals(want);
            if (ok) {
                
                String bad = Vec.checkFile(st, St.s(v.get("after_file")));
                if (bad != null) {
                    System.out.println("FAIL(写侧) " + St.s(v.get("id")) + "  ::  " + bad);
                    fail++;
                    continue;
                }
                pass++;
                continue;
            }
            fail++;
            System.out.println("FAIL " + St.s(v.get("id")));
            if (want == null || got == null) {
                System.out.println("  一边有输出一边没有：期望 " + (want == null ? "null" : "有")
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
        System.out.println("向量 " + (pass + fail) + " 条：逐字符相同 " + pass + " 条、不同 " + fail + " 条");
        if (fail > 0) System.exit(1);
    }

    
    static void loadTables(String gamedata) {
        inject(list(gamedata, "Quests"), list(gamedata, "QuestExtraSettings"),
                list(gamedata, "Items"), list(gamedata, "Constants"),
                list(gamedata, "Heroes"), list(gamedata, "DropItems"));
    }

    static List<Object> list(String gamedata, String name) {
        return St.arr(Json.parse(SalvageX.subArray(gamedata, name)));
    }

    








    static void inject(List<Object> questRows, List<Object> extraRows, List<Object> itemRows,
                       List<Object> constantRows, List<Object> heroRows, List<Object> dropRows) {
        quests = Game.index(questRows);
        extra = Game.index(extraRows);
        items = Game.index(itemRows);
        constants = Game.index(constantRows);
        heroes = Game.index(heroRows);
        drop = new LinkedHashMap<String, Object>();
        for (Object o : dropRows) {
            Map<String, Object> row = St.obj(o);
            String groupId = SalvageX.strOrEmpty(row.get("groupId"));
            List<Object> bucket = St.arr(drop.get(groupId));
            if (bucket == null) { bucket = new ArrayList<Object>(); drop.put(groupId, bucket); }
            bucket.add(row);
        }
        
        crystal = new LinkedHashMap<String, Object>();
        for (Object o : itemRows) {
            Map<String, Object> row = St.obj(o);
            String eff = effValue(row.get("effectValue"));
            if (SalvageX.z(row.get("category")) != MINERAL || eff.isEmpty() || "-1".equals(eff)) continue;
            List<Object> bucket = St.arr(crystal.get(eff));
            if (bucket == null) { bucket = new ArrayList<Object>(); crystal.put(eff, bucket); }
            bucket.add(St.s(row.get("id")));
        }
    }

    
    static String effValue(Object v) {
        if (v == null) return "";
        if (v instanceof String) return (String) v;
        if (v instanceof Long) return ((Long) v).longValue() == 0L ? "" : St.s(v);
        if (v instanceof Double) return ((Double) v).doubleValue() == 0.0 ? "" : St.s(v);
        return SalvageX.truthy(v) ? St.s(v) : "";
    }

    

    static String handle(St st, Map<String, Object> dto) {
        if (num(dto.get("sweepCount")) != 1L) return null;      
        Map<String, Object> quest = St.obj(quests.get(orEmpty(dto.get("questId"))));
        Map<String, Object> x = quest == null ? null
                : St.obj(extra.get(orEmpty(quest.get("extraSettingId"))));
        if (x == null) return null;
        String group = orEmpty(x.get("sweepDropGroupId"));
        if (group.isEmpty() || "0".equals(group) || "-1".equals(group)) return null;

        List<Map<String, Object>> grants = grants(group, dto.get("party"));
        if (grants == null) return null;
        long exp = 0L;
        for (Map<String, Object> g : grants) exp += ((Long) g.get("exp")).longValue();
        if (exp != 0L && !capped(st)) return null;              

        Map<String, Object> ticketRow = St.obj(constants.get("sweepItemId"));
        String ticket = ticketRow == null ? "" : orEmpty(ticketRow.get("value"));

        Map<String, Object> its = St.obj(St.copy(st.map("items")));
        Map<String, Object> totals = St.obj(St.copy(st.map("itemTotals")));
        Map<String, Object> cur = St.obj(St.copy(st.map("currencies")));
        Map<String, Object> touched = new LinkedHashMap<String, Object>();

        if (ticket.isEmpty() || !its.containsKey(ticket)) return null;
        if (!spendItem(ticket, 1L, its, touched)) return null;  
        for (Map<String, Object> g : grants) {
            if (!((Boolean) g.get("carrier")).booleanValue()
                    && ((Long) g.get("giveType")).longValue() == GIVE_ITEM) {
                gainItem(St.s(g.get("linkId")), ((Long) g.get("amount")).longValue(),
                        its, totals, touched);
            }
        }
        if (exp != 0L && !gainMoney("coin", exp, cur)) return null;
        
        st.put("items", its);
        st.put("itemTotals", totals);
        st.put("currencies", cur);

        Map<String, Object> moved = deltaItems(grants);
        Map<String, Object> top = new LinkedHashMap<String, Object>();
        Map<String, Object> currencies = new LinkedHashMap<String, Object>();
        for (String k : SENT) if (cur.containsKey(k)) currencies.put(k, cur.get(k));
        top.put("currencies", currencies);
        top.put("exp", st.table("exp"));
        top.put("level", st.table("level"));
        top.put("avatarIds", st.table("avatarIds"));
        top.put("items", touched);
        Map<String, Object> itemTotals = new LinkedHashMap<String, Object>();
        for (Object k : touched.keySet()) {
            Object t = totals.get(St.s(k));
            itemTotals.put(St.s(k), t == null ? Long.valueOf(0) : t);
        }
        top.put("itemTotals", itemTotals);
        top.put("prestige", st.table("prestige"));
        top.put("flags", st.table("flags"));
        top.put("expItems", st.table("expItems"));
        top.put("warehouse", st.table("warehouse"));

        Map<String, Object> root = new LinkedHashMap<String, Object>();
        root.put("data", top);
        root.put("meta", meta(cur, moved, exp, grants));
        return Json.dump(root);
    }

    
    static List<Map<String, Object>> grants(String group, Object party) {
        List<Object> rows = St.arr(drop.get(group));
        if (rows == null) return null;
        List<Object> sorted = new ArrayList<Object>(rows);
        Collections.sort(sorted, new Comparator<Object>() {
            public int compare(Object a, Object b) {
                return Long.compare(SalvageX.z(St.obj(a).get("subgroupId")),
                        SalvageX.z(St.obj(b).get("subgroupId")));
            }
        });
        
        
        
        
        
        List<String> subs = new ArrayList<String>();
        for (Object o : sorted) {
            String sub = orEmpty(St.obj(o).get("subgroupId"));
            if (subs.contains(sub)) return null;
            subs.add(sub);
        }
        List<Map<String, Object>> out = new ArrayList<Map<String, Object>>();
        for (Object o : sorted) {
            Map<String, Object> row = St.obj(o);
            if (SalvageX.z(row.get("category")) != CHANCE
                    || SalvageX.z(row.get("value")) != MUST_DROP) return null;
            long give = SalvageX.z(row.get("giveType"));
            String link = orEmpty(row.get("giveLinkId"));
            long amount = SalvageX.z(row.get("giveAmount"));
            if (give == GIVE_PLAYER_EXP) {
                out.add(grant(Long.valueOf(give), "", Long.valueOf(amount), Long.valueOf(amount),
                        Boolean.FALSE, Boolean.FALSE));
                continue;
            }
            if (give != GIVE_ITEM) return null;                 
            Map<String, Object> rowItem = St.obj(items.get(link));
            if (rowItem == null) return null;
            boolean wildcard = SalvageX.z(rowItem.get("category")) == WILDCARD_CAT;
            if (wildcard) {
                String got = resolve(link, party);
                if (got == null || got.isEmpty()) return null;
                link = got;
                rowItem = St.obj(items.get(link));
            }
            boolean carrier = SalvageX.z(rowItem.get("category")) == PLAYER_EXP_CAT;
            out.add(grant(Long.valueOf(give), link, Long.valueOf(amount),
                    Long.valueOf(carrier ? amount : 0L), Boolean.valueOf(carrier),
                    Boolean.valueOf(wildcard)));
        }
        return out;
    }

    static Map<String, Object> grant(Long giveType, String linkId, Long amount, Long exp,
                                    Boolean carrier, Boolean wildcard) {
        Map<String, Object> m = new LinkedHashMap<String, Object>();
        m.put("giveType", giveType);
        m.put("linkId", linkId);
        m.put("amount", amount);
        m.put("exp", exp);
        m.put("carrier", carrier);
        m.put("wildcard", wildcard);
        return m;
    }

    
    static String resolve(String link, Object party) {
        String column = COLORS.get(link);
        if (column == null || !(party instanceof List)) return null;
        for (Object o : St.arr(party)) {
            Map<String, Object> entry = St.obj(o);
            String heroId = orEmpty(entry.get("heroId"));
            Map<String, Object> hero = St.obj(heroes.get(heroId));
            if (hero == null || !SalvageX.truthy(hero.get(column))) continue;
            List<Object> got = St.arr(crystal.get(heroId));
            if (got == null || got.size() != 1) return null;    
            return St.s(got.get(0));
        }
        return null;
    }

    
    static boolean capped(St st) {
        return SalvageX.z(st.table("level")) >= LEVEL_CAP && SalvageX.z(st.table("exp")) == EXP_CAP;
    }

    
    static Map<String, Object> meta(Map<String, Object> cur, Map<String, Object> moved,
                                    long exp, List<Map<String, Object>> grants) {
        Map<String, Object> deltaCur = new LinkedHashMap<String, Object>();
        for (String cell : SENT) {
            Map<String, Object> one = new LinkedHashMap<String, Object>();
            long gain = "coin".equals(cell) ? exp : 0L;
            one.put("current", Long.valueOf(gain));
            one.put("total", Long.valueOf(gain));
            deltaCur.put(cell, one);
        }
        String[] keys = {"currencies", "exp", "prestige", "weekPrestige", "deltaItems",
                "deltaExpItems", "alreadyHadItems", "isTreasure", "donateCoin", "donateRing",
                "overflowExpToCoin"};
        Map<String, Object> block = new LinkedHashMap<String, Object>();
        block.put("currencies", deltaCur);
        block.put("exp", Long.valueOf(0));
        block.put("prestige", Long.valueOf(0));
        block.put("weekPrestige", Long.valueOf(0));
        block.put("deltaItems", moved);
        block.put("deltaExpItems", new LinkedHashMap<String, Object>());
        block.put("alreadyHadItems", new LinkedHashMap<String, Object>());
        block.put("isTreasure", Boolean.FALSE);
        block.put("donateCoin", Long.valueOf(0));
        block.put("weekDonateCoin", Long.valueOf(0));
        block.put("donateRing", Long.valueOf(0));
        block.put("weekDonateRing", Long.valueOf(0));
        block.put("overflowExpToCoin", Long.valueOf(0));

        Map<String, Object> m = new LinkedHashMap<String, Object>();
        for (String k : keys) m.put(k, block.get(k));
        
        m.put("deltaExpItems", moved);
        m.put("overflowExpToCoin", Long.valueOf(exp));
        List<Object> rows = new ArrayList<Object>();
        List<Object> records = new ArrayList<Object>();
        for (Map<String, Object> g : grants) {
            Map<String, Object> row = new LinkedHashMap<String, Object>();
            row.put("giveType", g.get("giveType"));
            row.put("linkId", g.get("linkId"));
            row.put("amount", g.get("amount"));
            rows.add(row);
            records.add(recordFor(g));
        }
        m.put("updateMeta", records);
        List<Object> inner = new ArrayList<Object>();
        inner.add(rows);
        m.put("sweepRewards", inner);
        m.put("totalSweepReward", rows);
        return m;
    }

    
    static Map<String, Object> recordFor(Map<String, Object> g) {
        long amount = ((Long) g.get("amount")).longValue();
        if (((Long) g.get("giveType")).longValue() == GIVE_PLAYER_EXP) return expLayer(amount);
        if (((Boolean) g.get("carrier")).booleanValue()) {
            List<Object> under = new ArrayList<Object>();
            under.add(expLayer(amount));
            return record(SOURCE, UPDATE_ITEM, St.s(g.get("linkId")), amount, DERIVE_TICKET, under);
        }
        String source = ((Boolean) g.get("wildcard")).booleanValue() ? WILDCARD_SOURCE : SOURCE;
        return record(source, UPDATE_ITEM, St.s(g.get("linkId")), amount, 0, null);
    }

    static Map<String, Object> expLayer(long amount) {
        List<Object> under = new ArrayList<Object>();
        under.add(record(SOURCE, UT_COIN, "", amount, 0, null));
        return record(SOURCE, UT_EXP, "", amount, DERIVE_OVERFLOW, under);
    }

    static Map<String, Object> record(String source, int updateType, String linkId, long amount,
                                      int deriveType, List<Object> derivation) {
        Map<String, Object> m = new LinkedHashMap<String, Object>();
        m.put("source", source);
        m.put("updateType", Long.valueOf(updateType));
        m.put("linkId", linkId);
        m.put("amount", Long.valueOf(amount));
        m.put("delta", Long.valueOf(amount));
        m.put("deriveType", Long.valueOf(deriveType));
        m.put("derivation", derivation == null ? new ArrayList<Object>() : derivation);
        return m;
    }

    
    static Map<String, Object> deltaItems(List<Map<String, Object>> grants) {
        Map<String, Object> sums = new LinkedHashMap<String, Object>();
        for (Map<String, Object> g : grants) {
            String link = St.s(g.get("linkId"));
            if (link.isEmpty()) continue;
            sums.put(link, g.get("amount"));                     
        }
        Map<String, Object> out = new LinkedHashMap<String, Object>();
        for (Map.Entry<String, Object> e : sums.entrySet()) {
            Map<String, Object> one = new LinkedHashMap<String, Object>();
            one.put("id", e.getKey());
            one.put("count", e.getValue());
            one.put("total", e.getValue());
            out.put(e.getKey(), one);
        }
        return out;
    }

    

    static boolean spendItem(String id, long amount, Map<String, Object> its,
                             Map<String, Object> touched) {
        Map<String, Object> row = St.obj(its.get(id));
        if (row == null || amount <= 0 || SalvageX.z(row.get("count")) < amount) return false;
        row.put("count", Long.valueOf(SalvageX.z(row.get("count")) - amount));
        touched.put(id, row);
        return true;
    }

    static void gainItem(String id, long amount, Map<String, Object> its,
                         Map<String, Object> totals, Map<String, Object> touched) {
        Map<String, Object> have = St.obj(its.get(id));
        if (have == null) {
            have = new LinkedHashMap<String, Object>();
            have.put("id", id);
            have.put("count", Long.valueOf(0));
            have.put("total", Long.valueOf(SalvageX.z(totals.get(id))));
        }
        Map<String, Object> next = new LinkedHashMap<String, Object>(have);
        next.put("count", Long.valueOf(SalvageX.z(have.get("count")) + amount));
        next.put("total", Long.valueOf(SalvageX.z(have.get("total")) + amount));
        its.put(id, next);
        totals.put(id, Long.valueOf(SalvageX.z(totals.get(id)) + amount));
        touched.put(id, next);
    }

    static boolean gainMoney(String name, long amount, Map<String, Object> cur) {
        Map<String, Object> cell = St.obj(cur.get(name));
        if (cell == null || amount <= 0) return false;
        Map<String, Object> next = new LinkedHashMap<String, Object>(cell);
        next.put("current", Long.valueOf(SalvageX.z(cell.get("current")) + amount));
        next.put("total", Long.valueOf(SalvageX.z(cell.get("total")) + amount));
        cur.put(name, next);
        return true;
    }

    

    
    static long num(Object v) { return SalvageX.z(v); }

    
    static String orEmpty(Object v) { return SalvageX.truthy(v) ? St.s(v) : ""; }

    static String read(String p) throws IOException {
        return new String(Files.readAllBytes(Paths.get(p)), Charset.forName("UTF-8"));
    }
}
