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

















public final class BuyX {

    static final Map<Integer, String> PAY_CURRENCY = new LinkedHashMap<Integer, String>();
    static final int PAY_ITEM = 9, GIVE_ITEM = 9, GIVE_EXPLORE = 10;
    static final String BLOCK = "store";
    static final Map<String, String> TITLE = new LinkedHashMap<String, String>();

    static List<String> plainLines = new ArrayList<String>();

    

    static void setPlains(String[] lines) {
        plainLines = new ArrayList<String>();
        for (String l : lines) if (l.trim().length() > 0) plainLines.add(l);
    }

    
    static String rawLine(Object storeType) {
        if (!(storeType instanceof String)) return null;
        String want = TITLE.get((String) storeType);
        if (want == null) return null;
        for (String line : plainLines) {
            Map<String, Object> d = St.obj(Json.parse(line));
            Object store = St.obj(d.get("data")).get("store");
            Object title = store instanceof Map ? St.obj(store).get("title") : null;
            if (want.equals(truthy(title) ? St.s(title) : "")) return line;
        }
        return null;
    }            
                                               
                                               
    static {
        Integer[] pay = {0, 1, 2, 3, 4, 7, 8};
        String[] cell = {"coin", "ring", "soul", "freeGem", "medal", "paidGem", "freeGem"};
        for (int i = 0; i < pay.length; i++) PAY_CURRENCY.put(pay[i], cell[i]);
        TITLE.put("building", "");
        TITLE.put("soul", "store_soulStore");
    }

    public static void main(String[] args) throws IOException {
        if (args.length != 3) {
            System.err.println("用法: java BuyX <p_login.json> <store.plains.jsonl> <向量.jsonl>");
            System.exit(2);
        }
        plainLines = new ArrayList<String>();
        for (String line : read(args[1]).split("\n")) {
            if (!line.trim().isEmpty()) plainLines.add(line);   
        }

        int pass = 0, fail = 0;
        for (String line : read(args[2]).split("\n")) {
            if (line.trim().isEmpty()) continue;
            Map<String, Object> v = St.obj(Json.parse(line));
            St st = new St(args[0], St.obj(St.copy(v.get("state"))));
            String mode = St.s(v.get("mode"));
            String got = "stock".equals(mode)
                    ? applyStock(st, St.s(v.get("in")))
                    : handle(st, St.obj(v.get("req")));
            String want = v.get("resp") == null ? null : St.s(v.get("resp"));
            if (got == null ? want == null : got.equals(want)) {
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

    

    
    static Map<String, Object> storeData(Object storeType) {
        String want = TITLE.get(St.s(storeType));
        if (storeType == null || !(storeType instanceof String) || want == null) return null;
        for (String plain : plainLines) {
            Map<String, Object> d = St.obj(Json.parse(plain));      
            Map<String, Object> data = St.obj(d.get("data"));
            Object store = data == null ? null : data.get("store");
            
            
            Object inner = store instanceof Map ? St.obj(store).get("title") : null;
            String title = truthy(inner) ? St.s(inner) : "";
            if (want.equals(title)) return data;
        }
        return null;
    }

    static Map<String, Object> find(Map<String, Object> d, Object shelfNo) {
        Object store = d.get("store");
        if (!(store instanceof Map)) return null;
        Object items = St.obj(store).get("items");
        if (!(items instanceof List)) return null;
        for (Object o : St.arr(items)) {
            Map<String, Object> it = St.obj(o);
            if (same(it.get("shelfNo"), shelfNo)) return it;             
        }
        return null;
    }

    
    static boolean same(Object a, Object b) {
        if (a == null || b == null) return a == b;
        if (a instanceof Number && b instanceof Number) return z(a) == z(b);
        if (a instanceof String && b instanceof String) return a.equals(b);
        return false;
    }

    
    static Map<String, Object> bought(St st) {
        Object b = st.block(BLOCK);
        return b instanceof Map ? St.obj(b) : new LinkedHashMap<String, Object>();
    }

    static long left(St st, String storeType, Object shelfNo, long base) {
        Object per = bought(st).get(storeType);
        long n = per instanceof Map ? z(St.obj(per).get(St.s(shelfNo))) : 0L;
        return Math.max(0L, base - n);
    }

    

    static String handle(St st, Map<String, Object> dto) {
        Object storeTypeRaw = dto.get("storeType");
        Map<String, Object> d = storeData(storeTypeRaw);
        if (d == null) return null;
        Object shelfNo = dto.get("shelfNo");
        Map<String, Object> it = find(d, shelfNo);
        if (it == null) return null;

        String coin = payCell(it.get("payType"));
        String payItem = null;
        Object gainRaw = it.get("unitGain");
        Map<String, Object> gain = gainRaw instanceof Map ? St.obj(gainRaw) : new LinkedHashMap<String, Object>();
        String itemId = strOrEmpty(gain.get("linkId"));
        long give = z(gain.get("giveType"));
        if (give != GIVE_ITEM && give != GIVE_EXPLORE) return null;
        if (itemId.isEmpty()) return null;
        if (same(it.get("payType"), Long.valueOf(PAY_ITEM))) {
            String link = strOrEmpty(it.get("linkId"));
            payItem = link.isEmpty() ? null : link;                      
        }
        if (coin == null && payItem == null) return null;

        long n = pickCount(dto.get("count"), gain.get("amount"));
        long cost = z(it.get("amount")) * n;
        if (cost <= 0 || n <= 0 || left(st, St.s(storeTypeRaw), shelfNo, z(it.get("itemCount"))) < n) return null;

        Map<String, Object> currencies = St.obj(St.copy(st.map("currencies")));
        Map<String, Object> items = St.obj(St.copy(st.map("items")));
        Map<String, Object> totals = St.obj(St.copy(st.map("itemTotals")));
        Map<String, Object> exps = give == GIVE_EXPLORE
                ? St.obj(St.copy(st.map("expItems"))) : null;
        Object row = exps != null ? expSlot(St.obj(exps), itemId) : items.get(itemId);
        Map<String, Object> wallet = coin == null ? null : St.obj(currencies.get(coin));
        Map<String, Object> payer = payItem == null ? null : St.obj(items.get(payItem));
        if (payItem != null) {
            if (payer == null || z(payer.get("count")) < cost) return null;
        } else if (wallet == null || z(wallet.get("current")) < cost) {
            return null;
        }
        if (row == null) {                                  
            row = new LinkedHashMap<String, Object>();
            Map<String, Object> fresh = new LinkedHashMap<String, Object>();
            fresh.put("id", itemId); fresh.put("count", Long.valueOf(0)); fresh.put("total", Long.valueOf(0));
            items.put(itemId, fresh);
            row = fresh;
        }
        if (!(row instanceof Map)) return null;
        Map<String, Object> target = St.obj(row);

        Map<String, Object> newBought = St.obj(St.copy(bought(st)));
        Object per = newBought.get(St.s(storeTypeRaw));
        Map<String, Object> block = per instanceof Map ? St.obj(per) : new LinkedHashMap<String, Object>();
        newBought.put(St.s(storeTypeRaw), block);
        String key = St.s(shelfNo);
        long total = z(block.get(key)) + n;
        block.put(key, Long.valueOf(total));

        if (wallet != null) wallet.put("current", Long.valueOf(z(wallet.get("current")) - cost));
        if (payer != null) payer.put("count", Long.valueOf(z(payer.get("count")) - cost));
        target.put("count", Long.valueOf(z(target.get("count")) + n));
        if (exps == null) {                                 
            target.put("total", Long.valueOf(z(target.get("total")) + n));
            totals.put(itemId, Long.valueOf(z(totals.get(itemId)) + n));
        }

        it.put("itemCount", Long.valueOf(Math.max(0L, z(it.get("itemCount")) - total)));
        long stock = z(it.get("itemCount"));
        it.put("inStock", Boolean.valueOf(stock > 0));
        it.put("isAvailable", Boolean.valueOf(stock > 0));

        Map<String, Object> data = new LinkedHashMap<String, Object>();
        data.put("store", d.get("store"));
        Object banners = d.get("banners");
        data.put("banners", truthy(banners) ? banners : new ArrayList<Object>());
        data.put("heroes", new LinkedHashMap<String, Object>());
        data.put("currencies", currencies);
        data.put("items", items);
        data.put("itemTotals", totals);
        data.put("expItems", exps != null ? exps : st.table("expItems"));
        data.put("warehouse", st.table("warehouse"));
        data.put("flags", st.table("flags"));
        data.put("avatarIds", st.table("avatarIds"));
        data.put("exp", st.table("exp"));
        data.put("level", st.table("level"));
        data.put("prestige", st.table("prestige"));
        Map<String, Object> root = new LinkedHashMap<String, Object>();
        root.put("data", data);
        String body = Json.dump(root);
        
        
        
        st.put("currencies", currencies);
        if (exps == null) {
            st.put("items", items);
            st.put("itemTotals", totals);
        } else {
            st.put("expItems", exps);
        }
        st.putBlock(BLOCK, newBought);          
        return body;
    }

    
    static long pickCount(Object count, Object amount) {
        if (truthy(count)) return z(count);
        if (truthy(amount)) return z(amount);
        return 1L;
    }

    
    static String payCell(Object payType) {
        if (!(payType instanceof Number)) return null;
        return PAY_CURRENCY.get(Integer.valueOf((int) z(payType)));
    }

    



    static Object expSlot(Map<String, Object> pack, String itemId) {
        for (Object o : pack.values()) {
            if (o instanceof Map && St.s(St.obj(o).get("id")).equals(itemId)) return o;
        }
        long i = 0;
        while (pack.containsKey(String.valueOf(i))) i++;
        Map<String, Object> row = new LinkedHashMap<String, Object>();
        row.put("id", itemId); row.put("count", Long.valueOf(0));
        pack.put(String.valueOf(i), row);
        return row;
    }

    

    
    static String applyStock(St st, String plain) {
        Map<String, Object> bought = bought(st);
        if (bought.isEmpty()) return plain;
        Map<String, Object> obj = St.obj(Json.parse(plain));
        Map<String, Object> data = St.obj(obj.get("data"));
        Object storeRaw = data == null ? null : data.get("store");
        if (!(storeRaw instanceof Map)) return plain;
        Map<String, Object> store = St.obj(storeRaw);
        String title = St.s(store.get("title"));
        String storeType = null;
        for (Map.Entry<String, String> e : TITLE.entrySet()) {
            if (e.getValue().equals(title) && truthy(bought.get(e.getKey()))) { storeType = e.getKey(); break; }
        }
        if (storeType == null) return plain;
        Map<String, Object> per = St.obj(bought.get(storeType));
        Object items = store.get("items");
        boolean changed = false;
        if (items instanceof List) {
            for (Object o : St.arr(items)) {
                Map<String, Object> it = St.obj(o);
                long n = z(per.get(St.s(it.get("shelfNo"))));
                if (n == 0) continue;
                long base = z(it.get("itemCount"));
                long left = Math.max(0L, base - n);
                boolean inStock = truthy(it.get("inStock"));
                if (left != base || !inStock) {
                    it.put("itemCount", Long.valueOf(left));
                    it.put("inStock", Boolean.valueOf(left > 0));
                    it.put("isAvailable", Boolean.valueOf(left > 0));
                    changed = true;
                }
            }
        }
        return changed ? Json.dump(obj) : plain;
    }

    

    static long z(Object v) {
        if (v == null) return 0L;
        if (v instanceof String) {
            String s = ((String) v).trim();
            return s.isEmpty() ? 0L : Long.parseLong(s);
        }
        if (v instanceof Boolean) return ((Boolean) v).booleanValue() ? 1L : 0L;
        if (v instanceof Double) return ((Double) v).longValue();
        return St.l(v);
    }

    static boolean truthy(Object v) {
        if (v == null) return false;
        if (v instanceof Boolean) return ((Boolean) v).booleanValue();
        if (v instanceof Map) return !St.obj(v).isEmpty();
        if (v instanceof List) return !St.arr(v).isEmpty();
        if (v instanceof Number) return ((Number) v).doubleValue() != 0.0;
        String s = St.s(v);
        return !s.isEmpty();
    }

    static String strOrEmpty(Object v) { return truthy(v) ? St.s(v) : ""; }

    static String read(String p) throws IOException {
        return new String(Files.readAllBytes(Paths.get(p)), Charset.forName("UTF-8"));
    }
}
