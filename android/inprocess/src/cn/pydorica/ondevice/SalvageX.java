package cn.pydorica.ondevice;

import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;



















public final class SalvageX {

    static final List<String> SENT = Arrays.asList("coin", "freeGem", "medal", "paidGem", "ring", "soul");
    static final Map<Integer, String> PAY_CURRENCY = new LinkedHashMap<Integer, String>();
    static final Map<String, Integer> UPDATE_TYPE = new LinkedHashMap<String, Integer>();
    static final int UPDATE_ITEM = 12, DERIVE_DIRECT = 0;

    static {
        Integer[] pay = {0, 1, 2, 3, 4, 7, 8};
        String[] cell = {"coin", "ring", "soul", "freeGem", "medal", "paidGem", "freeGem"};
        for (int i = 0; i < pay.length; i++) PAY_CURRENCY.put(pay[i], cell[i]);
        UPDATE_TYPE.put("coin", Integer.valueOf(0));
        UPDATE_TYPE.put("ring", Integer.valueOf(1));
        UPDATE_TYPE.put("freeGem", Integer.valueOf(5));
    }

    static Map<String, Object> itemsTable;

    public static void main(String[] args) throws IOException {
        if (args.length != 3) {
            System.err.println("用法: java SalvageX <p_login.json> <gamedata.json> <向量.jsonl>");
            System.exit(2);
        }
        itemsTable = index(subArray(read(args[1]), "Items"));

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

    
    static String handle(St st, Map<String, Object> dto) {
        Object raw = dto.get("items");
        if (!(raw instanceof Map) || St.obj(raw).isEmpty()) return null;
        Map<String, Object> want = St.obj(raw);

        Map<String, Object> items = St.obj(St.copy(st.map("items")));
        Map<String, Object> totals = St.obj(St.copy(st.map("itemTotals")));
        Map<String, Object> cur = St.obj(St.copy(st.map("currencies")));
        Map<String, Object> touched = new LinkedHashMap<String, Object>();
        Map<String, Long> earned = new LinkedHashMap<String, Long>();
        List<Object[]> gains = new ArrayList<Object[]>();

        for (Map.Entry<String, Object> e : want.entrySet()) {
            String itemId = e.getKey();
            Map<String, Object> row = St.obj(itemsTable.get(itemId));
            long count = z(e.getValue());
            if (row == null || count <= 0) return null;
            long kind = z(row.get("sellType")), amount = z(row.get("sellAmount"));
            if (kind == 0L) {                                  
                String money = PAY_CURRENCY.get(Integer.valueOf((int) z(row.get("sellCurrency"))));
                if (money == null || amount <= 0) return null;
                earned.put(money, Long.valueOf(mv(earned.get(money)) + amount * count));
                gains.add(new Object[]{"sell", "money", money, Long.valueOf(amount * count)});
            } else if (kind == 9L) {                           
                String link = strOrEmpty(row.get("sellLinkId"));
                if (link.isEmpty() || amount <= 0 || itemsTable.get(link) == null) return null;
                gainItem(link, amount * count, items, totals, touched);
                gains.add(new Object[]{"exchange", "item", link, Long.valueOf(amount * count)});
            } else {
                return null;                                   
            }
            if (!spendItem(itemId, count, items, touched)) return null;   
        }

        for (Map.Entry<String, Long> e : earned.entrySet()) {
            Map<String, Object> c = St.obj(cur.get(e.getKey()));
            if (c == null || e.getValue().longValue() <= 0) return null;
            Map<String, Object> nc = new LinkedHashMap<String, Object>(c);
            nc.put("current", Long.valueOf(z(c.get("current")) + e.getValue().longValue()));
            nc.put("total", Long.valueOf(z(c.get("total")) + e.getValue().longValue()));
            cur.put(e.getKey(), nc);
        }

        
        
        
        st.put("items", items);
        st.put("itemTotals", totals);
        st.put("currencies", cur);

        Map<String, Object> root = new LinkedHashMap<String, Object>();
        root.put("data", result(cur, touched, totals, st));
        List<Object> records = grantRecords(gains);
        if (records != null) {
            Map<String, Object> meta = new LinkedHashMap<String, Object>();
            meta.put("updateMeta", records);
            root.put("meta", meta);
        }
        return Json.dump(root);
    }

    
    static boolean spendItem(String id, long amount, Map<String, Object> items,
                             Map<String, Object> touched) {
        Map<String, Object> row = St.obj(items.get(id));
        if (row == null || amount <= 0 || z(row.get("count")) < amount) return false;
        row.put("count", Long.valueOf(z(row.get("count")) - amount));
        touched.put(id, row);
        return true;
    }

    static void gainItem(String id, long amount, Map<String, Object> items,
                         Map<String, Object> totals, Map<String, Object> touched) {
        Map<String, Object> have = St.obj(items.get(id));
        if (have == null) {
            have = new LinkedHashMap<String, Object>();
            have.put("id", id); have.put("count", Long.valueOf(0));
            have.put("total", Long.valueOf(z(totals.get(id))));
        }
        Map<String, Object> next = new LinkedHashMap<String, Object>(have);
        next.put("count", Long.valueOf(z(have.get("count")) + amount));
        next.put("total", Long.valueOf(z(have.get("total")) + amount));
        items.put(id, next);
        totals.put(id, Long.valueOf(z(totals.get(id)) + amount));
        touched.put(id, next);
    }

    
    static List<Object> grantRecords(List<Object[]> gains) {
        List<Object> out = new ArrayList<Object>();
        for (Object[] g : gains) {
            String source = (String) g[0], kind = (String) g[1], key = (String) g[2];
            long amount = ((Long) g[3]).longValue();
            if ("money".equals(kind)) {
                Integer ut = UPDATE_TYPE.get(key);
                if (ut == null) return null;
                out.add(record(source, ut.intValue(), "", amount));
            } else {
                out.add(record(source, UPDATE_ITEM, key, amount));
            }
        }
        return out;
    }

    static Map<String, Object> record(String source, int updateType, String linkId, long amount) {
        Map<String, Object> m = new LinkedHashMap<String, Object>();
        m.put("source", source);
        m.put("updateType", Long.valueOf(updateType));
        m.put("linkId", linkId);
        m.put("amount", Long.valueOf(amount));
        m.put("delta", Long.valueOf(amount));                 
        m.put("deriveType", Long.valueOf(DERIVE_DIRECT));
        m.put("derivation", new ArrayList<Object>());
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
        out.put("flags", new LinkedHashMap<String, Object>());
        return out;
    }

    

    static long z(Object v) {
        if (v == null) return 0L;
        if (v instanceof String) {
            String s = ((String) v).trim();
            return s.isEmpty() ? 0L : Long.parseLong(s);
        }
        if (v instanceof Double) return ((Double) v).longValue();
        return St.l(v);
    }

    static boolean truthy(Object v) {
        if (v == null) return false;
        if (v instanceof Boolean) return ((Boolean) v).booleanValue();
        return !"".equals(St.s(v)) && !"0".equals(St.s(v));
    }

    static String strOrEmpty(Object v) { return truthy(v) ? St.s(v) : ""; }
    static long mv(Long v) { return v == null ? 0 : v.longValue(); }

    static String read(String p) throws IOException {
        return new String(Files.readAllBytes(Paths.get(p)), Charset.forName("UTF-8"));
    }

    static Map<String, Object> index(String json) {
        Map<String, Object> out = new LinkedHashMap<String, Object>();
        for (Object o : St.arr(Json.parse(json))) {
            Map<String, Object> row = St.obj(o);
            out.put(St.s(row.get("id")), row);
        }
        return out;
    }

    


    static int keyAt(String all, String name) {
        String needle = "\"" + name + "\"";
        for (int k = all.indexOf(needle); k >= 0; k = all.indexOf(needle, k + 1)) {
            int b = k - 1;
            while (b >= 0 && Character.isWhitespace(all.charAt(b))) b--;
            if (b < 0 || (all.charAt(b) != '{' && all.charAt(b) != ',')) continue;
            int a = k + needle.length();
            while (a < all.length() && Character.isWhitespace(all.charAt(a))) a++;
            if (a < all.length() && all.charAt(a) == ':') return k;
        }
        return -1;
    }

    static String subArray(String all, String name) {
        int k = keyAt(all, name);
        if (k < 0) throw new IllegalArgumentException("gamedata 里没有表 " + name);
        int start = all.indexOf('[', all.indexOf(':', k + 1) + 1);
        int depth = 0;
        boolean inString = false;
        for (int p = start; p < all.length(); p++) {
            char c = all.charAt(p);
            if (inString) { if (c == '\\') p++; else if (c == '"') inString = false; continue; }
            if (c == '"') inString = true;
            else if (c == '[' || c == '{') depth++;
            else if (c == ']' || c == '}') { depth--; if (depth == 0) return all.substring(start, p + 1); }
        }
        throw new IllegalArgumentException("表 " + name + " 没找到右括号");
    }
}
