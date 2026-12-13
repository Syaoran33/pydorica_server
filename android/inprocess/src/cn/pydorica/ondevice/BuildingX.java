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





















public final class BuildingX {

    static final String READ = "/guild/building_reward/list";
    static final String CELL = "guildBuildingRewards";
    static final String DOT = "haveGuildBuildingReward";
    static final String BLOCK = "guildprod", ROWS = "rewards";
    static final int TREASURE = 9;              
    static final List<String> SENT = Arrays.asList("coin", "freeGem", "medal", "paidGem", "ring", "soul");
    static final Map<Integer, String> PAY_CURRENCY = new LinkedHashMap<Integer, String>();

    static {
        Integer[] pay = {0, 1, 2, 3, 4, 7, 8};
        String[] cell = {"coin", "ring", "soul", "freeGem", "medal", "paidGem", "freeGem"};
        for (int i = 0; i < pay.length; i++) PAY_CURRENCY.put(pay[i], cell[i]);
    }

    static Map<String, Object> itemsTable;
    static List<Object> sampleRows = new ArrayList<Object>();

    





    static void setListSample(byte[] listPlain) {
        if (listPlain == null) return;
        Object data = St.obj(Json.parse(new String(listPlain, Charset.forName("UTF-8")))).get("data");
        Object rows = St.obj(data).get(CELL);
        if (rows instanceof List) sampleRows = St.arr(rows);
    }

    public static void main(String[] args) throws IOException {
        if (args.length != 4) {
            System.err.println("用法: java BuildingX <p_login.json> <gamedata.json> "
                    + "<清单样本.plain> <向量.jsonl>");
            System.exit(2);
        }
        itemsTable = index(subArray(read(args[1]), "Items"));
        sampleRows = St.arr(St.obj(St.obj(Json.parse(read(args[2]))).get("data")).get(CELL));

        int pass = 0, fail = 0;
        for (String line : read(args[3]).split("\n")) {
            if (line.trim().isEmpty()) continue;
            Map<String, Object> v = St.obj(Json.parse(line));
            St st = new St(args[0], St.obj(St.copy(v.get("state"))));
            String mode = St.s(v.get("mode")), path = St.s(v.get("path"));
            String got = "dot".equals(mode)
                    ? dot(st, St.s(v.get("in")))
                    : handle(st, path);
            String want = v.get("resp") == null ? null : St.s(v.get("resp"));
            boolean ok = got == null ? want == null : got.equals(want);
            if (ok) {
                String bad = Vec.checkFile(st, St.s(v.get("after_file")));   
                if (bad != null) {
                    fail++;
                    System.out.println("FAIL(写侧) " + St.s(v.get("id")) + "  ::  " + bad);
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

    static String handle(St st, String path) {
        if (READ.equals(path)) {
            Map<String, Object> cell = new LinkedHashMap<String, Object>();
            cell.put(CELL, current(st));
            Map<String, Object> root = new LinkedHashMap<String, Object>();
            root.put("data", cell);
            return Json.dump(root);
        }
        return claim(st);
    }

    
    static List<Object> current(St st) {
        Object block = st.block(BLOCK);
        if (block instanceof Map) {
            Object rows = St.obj(block).get(ROWS);
            if (rows != null) return St.arr(rows);
        }
        return sampleRows;
    }

    
    static Map<String, Object> grant(Map<String, Object> row) {
        long count = z(row.get("productionCount"));
        if (count <= 0) return null;
        String link = strOrEmpty(row.get("productionItem"));
        Map<String, Object> item = St.obj(itemsTable.get(link));
        if (item == null) return null;
        if (z(item.get("category")) == TREASURE) return null;
        if (isMoneyTicket(item)) {
            String cell = PAY_CURRENCY.get(Integer.valueOf((int) z(item.get("sellCurrency"))));
            if (cell == null) return null;
            Map<String, Object> out = new LinkedHashMap<String, Object>();
            out.put("kind", "money"); out.put("cell", cell); out.put("amount", Long.valueOf(count));
            return out;
        }
        Map<String, Object> out = new LinkedHashMap<String, Object>();
        out.put("kind", "item"); out.put("item", St.s(row.get("productionItem")));
        out.put("amount", Long.valueOf(count));
        return out;
    }

    static String claim(St st) {
        List<Object> rows = current(st);
        if (rows.isEmpty()) return null;
        List<Map<String, Object>> grants = new ArrayList<Map<String, Object>>();
        for (Object o : rows) {
            Map<String, Object> g = grant(St.obj(o));
            if (g == null) return null;                    
            grants.add(g);
        }
        Map<String, Object> items = St.obj(St.copy(st.map("items")));
        Map<String, Object> totals = St.obj(St.copy(st.map("itemTotals")));
        Map<String, Object> cur = St.obj(St.copy(st.map("currencies")));
        Map<String, Object> touched = new LinkedHashMap<String, Object>();

        for (Map<String, Object> g : grants) {
            long amount = z(g.get("amount"));
            if ("money".equals(g.get("kind"))) {
                String cell = St.s(g.get("cell"));
                Map<String, Object> c = St.obj(cur.get(cell));
                if (c == null) return null;                
                Map<String, Object> nc = new LinkedHashMap<String, Object>(c);
                nc.put("current", Long.valueOf(z(c.get("current")) + amount));
                nc.put("total", Long.valueOf(z(c.get("total")) + amount));
                cur.put(cell, nc);
            } else {
                gainItem(St.s(g.get("item")), amount, items, totals, touched);
            }
        }

        Map<String, Object> currencies = new LinkedHashMap<String, Object>();
        for (String k : SENT) if (cur.containsKey(k)) currencies.put(k, cur.get(k));
        Map<String, Object> itemTotals = new LinkedHashMap<String, Object>();
        for (Object k : touched.keySet()) {
            Object t = totals.get(St.s(k));
            itemTotals.put(St.s(k), t == null ? Long.valueOf(0) : t);
        }
        Map<String, Object> data = new LinkedHashMap<String, Object>();   
        data.put("currencies", currencies);
        data.put("avatarIds", st.table("avatarIds"));
        data.put("items", touched);
        data.put("itemTotals", itemTotals);
        data.put("level", st.table("level"));
        data.put("exp", st.table("exp"));
        data.put("prestige", st.table("prestige"));
        data.put("weekPrestige", weekPrestige(st));
        data.put("flags", new LinkedHashMap<String, Object>());
        Map<String, Object> root = new LinkedHashMap<String, Object>();
        
        
        st.put("items", items);
        st.put("itemTotals", totals);
        st.put("currencies", cur);
        Map<String, Object> cleared = new LinkedHashMap<String, Object>();
        cleared.put("rewards", new ArrayList<Object>());
        st.putBlock("guildprod", cleared);         

        root.put("data", data);
        return Json.dump(root);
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

    
    static Object weekPrestige(St st) {
        Object donate = st.block("donate");
        Object wp = donate instanceof Map ? St.obj(donate).get("weekPrestige") : null;
        if (wp != null) return wp;
        Object doc = st.table("weekPrestige");
        return doc != null ? doc : Long.valueOf(0);
    }

    static String dot(St st, String plain) {
        boolean want = !current(st).isEmpty();
        Map<String, Object> obj = St.obj(Json.parse(plain));
        Map<String, Object> data = St.obj(obj.get("data"));
        if (Boolean.valueOf(want).equals(data.get(DOT))) return plain;   
        data.put(DOT, Boolean.valueOf(want));
        return Json.dump(obj);
    }

    static boolean isMoneyTicket(Map<String, Object> item) {          
        return !truthy(item.get("viewable")) && z(item.get("sellAmount")) == 1
                && z(item.get("sellType")) != 9;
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
