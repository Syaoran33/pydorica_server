package cn.pydorica.ondevice;

import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;



























public final class HeroopsX {

    static final int MAX_RANK = 5, MAX_SUBRANK = 20;
    static final List<String> SENT = Arrays.asList("coin", "freeGem", "medal", "paidGem", "ring", "soul");
    static final int UPDATE_ITEM = 12, DERIVE_DIRECT = 0;

    static List<long[]> curve;                 
    static long ceiling;
    static List<Object> rankUpItems, rankUpRefs, skillLevel, heroSkills, sublimation;
    
    static List<Object> heroTable, itemTable;

    








    static void inject(List<Object> levelUps, List<Object> rankItems, List<Object> refs,
                       List<Object> skillRows, List<Object> heroSkillRows, List<Object> sublime,
                       List<Object> heroes, List<Object> items) {
        if (levelUps.isEmpty()) throw new IllegalStateException("LevelUps 是空的：等级曲线无从起算");
        List<long[]> gates = new ArrayList<long[]>();
        for (Object o : levelUps) {
            Map<String, Object> r = St.obj(o);
            gates.add(new long[]{z(r.get("heroexp")), z(r.get("level"))});
        }
        Collections.sort(gates, new Comparator<long[]>() {
            public int compare(long[] a, long[] b) { return Long.compare(a[0], b[0]); }
        });
        curve = gates;
        ceiling = gates.get(gates.size() - 1)[0];
        rankUpItems = rankItems;
        rankUpRefs = refs;
        skillLevel = skillRows;
        heroSkills = heroSkillRows;
        sublimation = sublime;
        heroTable = heroes;
        itemTable = items;
    }

    
    static boolean ready() {
        return curve != null && rankUpItems != null && rankUpRefs != null
                && skillLevel != null && heroSkills != null && sublimation != null
                && heroTable != null && itemTable != null;
    }

    public static void main(String[] args) throws IOException {
        if (args.length != 3) {
            System.err.println("用法: java HeroopsX <p_login.json> <gamedata.json> <向量.jsonl>");
            System.exit(2);
        }
        String gamedata = read(args[1]);
        inject(sub(gamedata, "LevelUps"), sub(gamedata, "RankUpItems"),
                sub(gamedata, "RankUpItemRefs"), sub(gamedata, "SkillLevel"),
                sub(gamedata, "HeroSkills"), sub(gamedata, "sublimation"),
                sub(gamedata, "Heroes"), sub(gamedata, "Items"));

        int pass = 0, fail = 0;
        for (String line : read(args[2]).split("\n")) {
            if (line.trim().isEmpty()) continue;
            Map<String, Object> v = St.obj(Json.parse(line));
            St st = new St(args[0], St.obj(St.copy(v.get("state"))));
            String path = St.s(v.get("path"));
            String got = handle(st, path, St.obj(v.get("req")));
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

    

    
    static String handle(St st, String path, Map<String, Object> dto) {
        if ("/p/hero/levelup".equals(path)) return levelup(st, dto);
        if ("/p/hero/rankup".equals(path)) return rankup(st, dto);
        if ("/p/skill_level/upgrade".equals(path)) return upgradeSkill(st, dto);
        if ("/p/sublimation".equals(path)) return sublimation(st, dto);
        if ("/p/hero/summon".equals(path)) return summon(st, dto);
        return null;
    }

    static String levelup(St st, Map<String, Object> dto) {
        Object[] pair = hero(st, strOrEmpty(dto.get("heroId")));
        if (pair == null) return null;
        Map<String, Object> row = St.obj(pair[0]);
        Map<String, Object> all = St.obj(pair[1]);
        long inject = z(dto.get("exp"));
        if (inject <= 0) return null;
        long was = z(row.get("exp"));
        long now = Math.min(was + inject, ceiling);
        long used = now - was;
        Led led = new Led(st);
        if (used <= 0 || !led.spendMoney("soul", used)) return null;
        row.put("exp", Long.valueOf(now));
        row.put("level", Long.valueOf(levelAt(now)));
        all.put(St.s(row.get("id")), row);
        led.save(st, all);
        Map<String, Object> data = new LinkedHashMap<String, Object>();
        data.put("soul", St.obj(led.cur.get("soul")).get("current"));
        data.put("hero", row);
        data.put("usedSoul", Long.valueOf(used));
        Map<String, Object> root = new LinkedHashMap<String, Object>();
        root.put("data", data);
        return Json.dump(root);
    }

    
    static long levelAt(long now) {
        long best = -1;
        for (long[] g : curve) if (g[0] <= now && g[1] > best) best = g[1];
        return best;
    }

    

    static String rankup(St st, Map<String, Object> dto) {
        if (!"normal".equals(strOrEmpty(dto.get("tab")))) return null;
        Object[] pair = hero(st, strOrEmpty(dto.get("heroId")));
        if (pair == null) return null;
        Map<String, Object> row = St.obj(pair[0]);
        Map<String, Object> all = St.obj(pair[1]);
        Map<String, Object> cost = rankupRow(z(row.get("rank")), z(row.get("subrank")));
        if (cost == null) return null;
        Led led = new Led(st);
        if (!led.spendMoney("coin", z(cost.get("coin")))) return null;
        List<String> spent = new ArrayList<String>();
        for (long n = 1; n <= 5; n++) {
            String ref = strOrEmpty(cost.get("item" + n + "Ref"));
            long amount = z(cost.get("item" + n + "Count"));
            if (ref.isEmpty() || "-1".equals(ref) || amount <= 0) continue;
            String itemId = refItem(ref, St.s(row.get("id")));
            if (itemId == null || !led.spendItem(itemId, amount)) return null;
            spent.add(itemId);
        }
        if (z(row.get("rank")) < MAX_RANK) {
            row.put("rank", Long.valueOf(z(row.get("rank")) + 1));
        } else {
            row.put("subrank", Long.valueOf(z(row.get("subrank")) + 1));
        }
        all.put(St.s(row.get("id")), row);
        led.save(st, all);

        List<Object> items = new ArrayList<Object>();
        for (String id : spent) items.add(led.items.get(id));
        Map<String, Object> data = new LinkedHashMap<String, Object>();
        Object avatarIds = st.table("avatarIds");        
        data.put("avatarIds", avatarIds == null ? new ArrayList<Object>() : avatarIds);
        data.put("coin", St.obj(led.cur.get("coin")).get("current"));
        data.put("hero", row);
        data.put("items", items);
        Object parties = st.table("parties");
        data.put("parties", parties == null ? new ArrayList<Object>() : parties);
        Object pwlc = st.table("partyWithLockedCharacter");
        if (pwlc == null) {                          
            Map<String, Object> d = new LinkedHashMap<String, Object>();
            d.put("questId", "");
            List<Object> empty = new ArrayList<Object>();
            d.put("party", empty);
            pwlc = d;
        }
        data.put("partyWithLockedCharacter", pwlc);
        Map<String, Object> root = new LinkedHashMap<String, Object>();
        root.put("data", data);
        return Json.dump(root);
    }

    
    static Map<String, Object> rankupRow(long rank, long subrank) {
        long want, target;
        if (rank < MAX_RANK) { want = 0; target = rank + 1; }
        else if (subrank < MAX_SUBRANK) { want = 1; target = subrank + 1; }
        else return null;
        for (Object o : rankUpItems) {
            Map<String, Object> r = St.obj(o);
            if (z(r.get("category")) == want && z(r.get("rank")) == target) return r;
        }
        return null;
    }

    
    static String refItem(String ref, String heroId) {
        for (Object o : rankUpRefs) {
            Map<String, Object> r = St.obj(o);
            if (St.s(r.get("refId")).equals(ref) && strOrEmpty(r.get("param1")).equals(heroId)) {
                return St.s(r.get("payLinkId"));
            }
        }
        for (Object o : rankUpRefs) {
            Map<String, Object> r = St.obj(o);
            if (St.s(r.get("refId")).equals(ref) && strOrEmpty(r.get("param1")).isEmpty()) {
                return St.s(r.get("payLinkId"));
            }
        }
        return null;
    }

    

    static String upgradeSkill(St st, Map<String, Object> dto) {
        Object[] pair = hero(st, strOrEmpty(dto.get("heroID")));      
        if (pair == null) return null;
        Map<String, Object> row = St.obj(pair[0]);
        Map<String, Object> all = St.obj(pair[1]);
        String skillId = strOrEmpty(dto.get("skillID"));
        if (!hasSkill(row.get("skillIds"), skillId)) return null;
        Map<String, Object> raw = St.obj(row.get("skillLevels"));
        if (raw == null) raw = new LinkedHashMap<String, Object>();
        Map<String, Object> levels = new LinkedHashMap<String, Object>();
        for (Map.Entry<String, Object> e : raw.entrySet()) levels.put(e.getKey(), Long.valueOf(z(e.getValue())));
        Object wasObj = levels.get(skillId);
        if (wasObj == null) return null;
        long was = ((Long) wasObj).longValue();
        Map<String, Object> cost = skillRow(St.s(row.get("id")), was + 1);
        if (cost == null || !St.s(cost.get("rootSkill")).equals(skillId)) return null;
        if (z(row.get("subrank")) < z(cost.get("requiredSubrank"))) return null;
        Led led = new Led(st);
        List<String> spent = new ArrayList<String>();
        for (long n = 1; n <= 4; n++) {
            long amount = z(cost.get("pay" + n + "Amount"));
            String link = strOrEmpty(cost.get("pay" + n + "LinkId"));
            if (amount <= 0 || link.isEmpty() || "-1".equals(link)) continue;
            if (z(cost.get("pay" + n + "Type")) != 9) return null;    
            if (!led.spendItem(link, amount)) return null;
            spent.add(link);
        }
        levels.put(skillId, Long.valueOf(was + 1));
        row.put("skillLevels", levels);
        all.put(St.s(row.get("id")), row);
        led.save(st, all);
        Map<String, Object> items = new LinkedHashMap<String, Object>();
        for (String id : spent) items.put(id, led.items.get(id));
        Map<String, Object> data = new LinkedHashMap<String, Object>();
        data.put("flags", new LinkedHashMap<String, Object>());
        data.put("hero", row);
        data.put("items", items);
        Map<String, Object> root = new LinkedHashMap<String, Object>();
        root.put("data", data);
        return Json.dump(root);
    }

    

    






    static String summon(St st, Map<String, Object> dto) {
        String heroId = strOrEmpty(dto.get("heroId"));
        Object raw = st.table("heroes");
        Map<String, Object> all;
        if (raw instanceof Map) {
            all = St.obj(St.copy(raw));
            if (all.containsKey(heroId)) return null;
        } else {
            all = new LinkedHashMap<String, Object>();
        }
        Map<String, Object> base = null;
        for (Object o : heroTable) {
            Map<String, Object> r = St.obj(o);
            if (heroId.equals(St.s(r.get("id"))) && truthy(r.get("enable"))) { base = r; break; }
        }
        if (base == null) return null;
        long initRank = z(base.get("initRank"));
        String itemId = null;
        for (Object o : itemTable) {
            Map<String, Object> r = St.obj(o);
            if (z(r.get("category")) == 1L && heroId.equals(St.s(r.get("effectValue")))) {
                itemId = St.s(r.get("id"));
                break;
            }
        }
        String skillId = null;
        for (Object o : heroSkills) {
            Map<String, Object> r = St.obj(o);
            if (heroId.equals(St.s(r.get("heroId"))) && z(r.get("rank")) == initRank) {
                skillId = St.s(r.get("id"));
                break;
            }
        }
        if (itemId == null || skillId == null) return null;
        Led led = new Led(st);
        if (!led.spendItem(itemId, 1)) return null;
        Map<String, Object> row = new LinkedHashMap<String, Object>();
        row.put("id", heroId);
        row.put("level", Long.valueOf(1));
        row.put("exp", Long.valueOf(0));
        row.put("rank", Long.valueOf(initRank));
        row.put("subrank", Long.valueOf(0));
        row.put("skillIds", new ArrayList<Object>(Arrays.asList(skillId)));
        Map<String, Object> levels = new LinkedHashMap<String, Object>();
        levels.put(skillId, Long.valueOf(0));
        row.put("skillLevels", levels);
        row.put("isPlaceholder", Boolean.FALSE);
        all.put(heroId, row);
        led.save(st, all);
        Map<String, Object> cell = St.obj(led.items.get(itemId));
        Map<String, Object> item = new LinkedHashMap<String, Object>();
        item.put("id", itemId);
        item.put("count", cell.get("count"));
        item.put("total", cell.get("total"));
        Map<String, Object> totals = new LinkedHashMap<String, Object>();
        totals.put(itemId, cell.get("total"));
        Object avatars = st.table("avatarIds");
        Map<String, Object> data = new LinkedHashMap<String, Object>();
        data.put("item", item);
        data.put("itemTotals", totals);
        data.put("hero", row);
        data.put("avatarIds", avatars == null ? new ArrayList<Object>() : avatars);
        Map<String, Object> root = new LinkedHashMap<String, Object>();
        root.put("data", data);
        return Json.dump(root);
    }

    static boolean hasSkill(Object list, String id) {
        if (!(list instanceof List)) return false;
        for (Object o : St.arr(list)) if (St.s(o).equals(id)) return true;
        return false;
    }

    



    static Map<String, Object> skillRow(String heroId, long level) {
        String set = null;
        for (Object o : heroSkills) {
            Map<String, Object> r = St.obj(o);
            if (St.s(r.get("heroId")).equals(heroId)) set = St.s(r.get("skillSet"));
        }
        if (set == null) return null;
        String want = set + "_r" + level;
        for (Object o : skillLevel) {
            Map<String, Object> r = St.obj(o);
            if (St.s(r.get("targetSkillSet")).equals(want)) return r;
        }
        return null;
    }

    

    static String sublimation(St st, Map<String, Object> dto) {
        Object[] pair = hero(st, strOrEmpty(dto.get("heroId")));
        if (pair == null) return null;
        Map<String, Object> row = St.obj(pair[0]);
        Map<String, Object> all = St.obj(pair[1]);
        Map<String, Object> cost = null;
        for (Object o : sublimation) {
            Map<String, Object> r = St.obj(o);
            if (St.s(r.get("heroId")).equals(St.s(row.get("id")))) { cost = r; break; }
        }
        if (cost == null) return null;
        long times = z(dto.get("count"));
        if (times <= 0) return null;
        if (z(row.get("rank")) < z(cost.get("rank")) || z(row.get("subrank")) < z(cost.get("subrank"))) {
            return null;
        }
        Led led = new Led(st);
        Map<String, Object> spent = new LinkedHashMap<String, Object>();
        if (!led.spendMoney("coin", z(cost.get("coin")) * times)) return null;
        for (long n = 1; n <= 3; n++) {
            String itemId = strOrEmpty(cost.get("item" + n + "Id"));
            long amount = z(cost.get("item" + n + "Count"));
            if (itemId.isEmpty() || "-1".equals(itemId) || amount <= 0) continue;
            if (!led.spendItem(itemId, amount * times)) return null;
            spent.put(itemId, led.items.get(itemId));
        }
        long gained = z(cost.get("ItemCount"));
        String link = strOrEmpty(cost.get("ItemID"));
        if (link.isEmpty() || "-1".equals(link) || gained <= 0) return null;
        led.gainItem(link, gained * times);
        
        
        
        led.save(st, all);

        Map<String, Object> currencies = new LinkedHashMap<String, Object>();
        for (String k : SENT) if (led.cur.containsKey(k)) currencies.put(k, led.cur.get(k));
        Object flags = st.table("flags");
        Map<String, Object> data = new LinkedHashMap<String, Object>();
        data.put("currencies", currencies);
        data.put("flags", flags == null ? new LinkedHashMap<String, Object>() : flags);
        data.put("items", spent);
        Map<String, Object> updated = new LinkedHashMap<String, Object>();
        updated.put(link, Long.valueOf(gained * times));
        data.put("updatedItems", updated);
        Map<String, Object> root = new LinkedHashMap<String, Object>();
        root.put("data", data);
        Map<String, Object> record = new LinkedHashMap<String, Object>();   
        record.put("source", "sublimation");
        record.put("updateType", Long.valueOf(UPDATE_ITEM));
        record.put("linkId", link);
        record.put("amount", Long.valueOf(gained * times));
        record.put("delta", Long.valueOf(gained * times));
        record.put("deriveType", Long.valueOf(DERIVE_DIRECT));
        record.put("derivation", new ArrayList<Object>());
        List<Object> records = new ArrayList<Object>();
        records.add(record);
        Map<String, Object> meta = new LinkedHashMap<String, Object>();
        meta.put("updateMeta", records);
        root.put("meta", meta);
        return Json.dump(root);
    }

    

    
    static Object[] hero(St st, String heroId) {
        Object raw = st.table("heroes");
        if (!(raw instanceof Map)) return null;
        Object row = St.obj(raw).get(heroId);
        if (!(row instanceof Map)) return null;
        Map<String, Object> all = St.obj(St.copy(raw));
        return new Object[]{St.obj(St.copy(row)), all};
    }

    











    static final class Led {
        final Map<String, Object> items, totals, cur;

        Led(St st) {
            items = St.obj(St.copy(st.map("items")));
            totals = St.obj(St.copy(st.map("itemTotals")));
            cur = St.obj(St.copy(st.map("currencies")));
        }

        void save(St st, Map<String, Object> heroes) {
            st.put("items", items);
            st.put("itemTotals", totals);
            st.put("currencies", cur);
            st.put("heroes", heroes);
        }

        boolean spendMoney(String name, long amount) {
            Map<String, Object> cell = St.obj(cur.get(name));
            if (cell == null || amount < 0 || z(cell.get("current")) < amount) return false;
            cell.put("current", Long.valueOf(z(cell.get("current")) - amount));
            return true;
        }

        boolean spendItem(String id, long amount) {
            Map<String, Object> row = St.obj(items.get(id));
            if (row == null || amount <= 0 || z(row.get("count")) < amount) return false;
            row.put("count", Long.valueOf(z(row.get("count")) - amount));
            return true;
        }

        void gainItem(String id, long amount) {
            Map<String, Object> have = St.obj(items.get(id));
            if (have == null) {
                have = new LinkedHashMap<String, Object>();
                have.put("id", id); have.put("count", Long.valueOf(0));
                have.put("total", Long.valueOf(z(totals.get(id))));
            }
            have.put("count", Long.valueOf(z(have.get("count")) + amount));
            have.put("total", Long.valueOf(z(have.get("total")) + amount));
            items.put(id, have);
            totals.put(id, Long.valueOf(z(totals.get(id)) + amount));
        }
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

    static String read(String p) throws IOException {
        return new String(Files.readAllBytes(Paths.get(p)), Charset.forName("UTF-8"));
    }

    static List<Object> sub(String all, String name) {
        return St.arr(Json.parse(subArray(all, name)));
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
