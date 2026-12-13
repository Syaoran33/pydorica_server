package cn.pydorica.ondevice;

import java.io.File;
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
import java.util.Objects;





















public final class QuestX {

    static final String PARTY = "/p/party_for_locked_character";
    static final String SAVE_PARTIES = "/p/parties";
    static final String ENTER = "/p/quest/enter";
    static final String SCENE = "/p/quest/scene";
    static final String LEAVE = "/p/quest/leave";
    static final String OPTIONS = "/p/quest/options";
    static final String CHOICE = "/p/quest/options/choice";

    
    static final Object[] KICKED = {"reward", null, "heroes", new ArrayList<Object>(),
            "myHeroFlags", new ArrayList<Object>(), "items", null, "itemTotals", null,
            "updatedQuests", null, "weekPrestige", Long.valueOf(0), "warehouse", null};
    
    static final String[] KICKED_META = {"currencies", "deltaItems", "alreadyHadItems",
            "oldHeroes", "commonUpdates"};

    static Map<String, List<Map<String, Object>>> templates =
            new LinkedHashMap<String, List<Map<String, Object>>>();
    static Map<String, Object> questRows = new LinkedHashMap<String, Object>();
    
    static Map<String, Object> itemsTable = new LinkedHashMap<String, Object>();

    static void setTemplates(Map<String, List<Map<String, Object>>> t) { templates = t; }
    static void setQuestRows(Map<String, Object> q) { questRows = q; }
    static void setItems(Map<String, Object> i) { itemsTable = i; }

    



    static List<Map<String, Object>> dropGroup(String gid) {
        List<Object> rows = St.arr(SweepX.drop == null ? null : SweepX.drop.get(gid));
        List<Map<String, Object>> out = new ArrayList<Map<String, Object>>();
        if (rows == null) return out;
        for (Object o : rows) {
            Map<String, Object> r = St.obj(o);
            if (r != null) out.add(r);
        }
        java.util.Collections.sort(out, new java.util.Comparator<Map<String, Object>>() {
            public int compare(Map<String, Object> a, Map<String, Object> b) {
                return Long.compare(z(a.get("subgroupId")), z(b.get("subgroupId")));
            }
        });
        return out;
    }

    
    static boolean tablesReady;
    
    static boolean itemsReady;

    static void setTablesReady(boolean ready) { tablesReady = ready; }
    static void setItemsReady(boolean ready) { itemsReady = ready; }

    static boolean wired(String path) {
        if (PARTY.equals(path) || SAVE_PARTIES.equals(path)) return true;
        
        
        if (OPTIONS.equals(path) || CHOICE.equals(path)) return tablesReady;
        boolean trio = ENTER.equals(path) || SCENE.equals(path) || LEAVE.equals(path);
        if (!trio) return false;
        return LEAVE.equals(path) ? (tablesReady && itemsReady) : tablesReady;
    }

    

    public static void main(String[] args) throws IOException {
        if (args.length != 4) {
            System.err.println("用法: java QuestX <p_login.json> <向量.jsonl> <relay目录> "
                    + "<gamedata.json 或 rows 目录>");
            System.exit(2);
        }
        File fourth = new File(args[3]);
        if (fourth.isDirectory()) {
            
            
            
            setQuestRows(SalvageX.index(rowText(fourth, "Quests")));
            setItems(SalvageX.index(rowText(fourth, "Items")));
            setItemsReady(true);
            SweepX.inject(readRow(fourth, "Quests"), readRow(fourth, "QuestExtraSettings"),
                    readRow(fourth, "Items"), readRow(fourth, "Constants"),
                    readRow(fourth, "Heroes"), readRow(fourth, "DropItems"));
        } else {
            setQuestRows(SalvageX.index(SalvageX.subArray(read(args[3]), "Quests")));
            
            
            setItems(SalvageX.index(SalvageX.subArray(read(args[3]), "Items")));
            setItemsReady(true);
            
            
            SweepX.loadTables(read(args[3]));
        }
        setTemplates(loadTemplates(new File(args[2])));
        System.out.println("模板 enter=" + docs(ENTER).size() + " scene=" + docs(SCENE).size()
                + " leave=" + docs(LEAVE).size() + " party=" + docs(PARTY).size());

        int pass = 0, fail = 0;
        for (String line : read(args[1]).split("\n")) {
            if (line.trim().isEmpty()) continue;
            Map<String, Object> v = St.obj(Json.parse(line));
            St st = new St(args[0], St.obj(St.copy(v.get("state"))));
            String rec = v.get("record") == null ? null : St.s(v.get("record"));
            String want = v.get("resp") == null ? null : St.s(v.get("resp"));
            String got;
            if (v.containsKey("reward")) {
                
                
                Map<String, Object> r = St.obj(v.get("reward"));
                Map<String, Object> earned = reward(st, St.s(r.get("quest")),
                        Boolean.TRUE.equals(r.get("first")));
                got = earned == null ? null : Json.dump(earned);
            } else {
                got = handle(st, St.s(v.get("path")), St.obj(v.get("req")), rec);
            }
            if (!Objects.equals(got, want)) {
                System.out.println("FAIL " + St.s(v.get("id")) + diff(got, want));
                fail++;
                continue;
            }
            String bad = Vec.checkFile(st, St.s(v.get("after_file")));
            if (bad != null) {
                System.out.println("FAIL(写侧) " + St.s(v.get("id")) + "\n  " + bad);
                fail++;
                continue;
            }
            pass++;
        }
        System.out.println("向量 " + (pass + fail) + " 条：响应与写侧全等 " + pass
                + " 条、不同 " + fail + " 条");
        if (fail > 0) System.exit(1);
    }

    
    static Map<String, List<Map<String, Object>>> loadTemplates(File relay) throws IOException {
        Map<String, List<Map<String, Object>>> out =
                new LinkedHashMap<String, List<Map<String, Object>>>();
        File[] kids = relay.listFiles();
        for (String path : new String[] {PARTY, ENTER, SCENE, LEAVE}) {
            String needle = path.replace('/', '~') + "~200.plain";
            List<File> hits = new ArrayList<File>();
            if (kids != null) {
                for (File f : kids) {
                    if (f.isFile() && f.getName().endsWith(needle)) hits.add(f);
                }
            }
            Collections.sort(hits, new Comparator<File>() {
                public int compare(File a, File b) {
                    return Long.compare(b.lastModified(), a.lastModified());
                }
            });
            List<Map<String, Object>> docs = new ArrayList<Map<String, Object>>();
            for (File f : hits) {
                Object parsed = Json.parse(new String(Files.readAllBytes(f.toPath()),
                        Charset.forName("UTF-8")));
                if (parsed instanceof Map) docs.add(St.obj(parsed));
            }
            out.put(path, docs);
        }
        
        
        
        
        
        addExtras(out, relay);
        return out;
    }

    


    static void addExtras(Map<String, List<Map<String, Object>>> out, File dir) {
        File intake = dir == null || dir.getParentFile() == null
                ? null : new File(dir.getParentFile(), "intake");
        if (intake == null || !intake.isDirectory()) return;
        String[][] extra = {
            {ENTER, "230221_exp460-sdorica.dragonest.com~p~quest~enter~200.plain"},
            {LEAVE, "230339_exp460-sdorica.dragonest.com~p~quest~leave~200.plain"},
            {ENTER, "233832_exp460-sdorica.dragonest.com~p~quest~enter~200.plain"},
            {SCENE, "233843_exp460-sdorica.dragonest.com~p~quest~scene~200.plain"},
            {LEAVE, "233936_exp460-sdorica.dragonest.com~p~quest~leave~200.plain"},
            {ENTER, "233957_exp460-sdorica.dragonest.com~p~quest~enter~200.plain"},
            {LEAVE, "234008_exp460-sdorica.dragonest.com~p~quest~leave~200.plain"},
            {ENTER, "234034_exp460-sdorica.dragonest.com~p~quest~enter~200.plain"},
            {LEAVE, "234238_exp460-sdorica.dragonest.com~p~quest~leave~200.plain"},
        };
        for (String[] pair : extra) {
            File f = new File(intake, pair[1]);
            if (!f.isFile()) continue;
            try {
                Object parsed = Json.parse(new String(Files.readAllBytes(f.toPath()),
                        Charset.forName("UTF-8")));
                if (parsed instanceof Map) out.get(pair[0]).add(St.obj(parsed));
            } catch (IOException bad) {
                
                
                continue;
            }
        }
    }

    static List<Map<String, Object>> docs(String path) {
        List<Map<String, Object>> d = templates.get(path);
        return d == null ? new ArrayList<Map<String, Object>>() : d;
    }

    

    
    static String handle(St st, String path, Map<String, Object> dto, String record) {
        if (PARTY.equals(path)) {
            Map<String, Object> saved = new LinkedHashMap<String, Object>();
            saved.put("questId", dto.get("questId"));
            saved.put("party", cells(St.arr(dto.get("party"))));
            st.put("partyWithLockedCharacter", saved);
            Map<String, Object> data = new LinkedHashMap<String, Object>();
            data.put("parties", st.table("parties"));
            data.put("partyWithLockedCharacter", saved);
            return wrap(data);
        }
        if (SAVE_PARTIES.equals(path)) {
            List<Object> rows = new ArrayList<Object>(St.arr(st.table("parties")));
            for (Map.Entry<String, Object> e : St.obj(dto.get("parties")).entrySet()) {
                List<Object> next = new ArrayList<Object>();
                for (Object c : St.arr(e.getValue())) {
                    Map<String, Object> in = St.obj(c);
                    Map<String, Object> one = new LinkedHashMap<String, Object>();
                    one.put("heroId", in.get("heroId"));
                    one.put("heroType", in.get("heroType"));
                    one.put("skillId", in.get("skillId"));
                    next.add(one);
                }
                rows.set(Integer.parseInt(St.s(e.getKey())), next);   
            }
            st.put("parties", rows);
            Map<String, Object> pwy = St.obj(st.table("partyWithLockedCharacter"));
            Map<String, Object> ordered = new LinkedHashMap<String, Object>();
            ordered.put("questId", pwy.get("questId"));               
            ordered.put("party", pwy.get("party"));
            Map<String, Object> data = new LinkedHashMap<String, Object>();
            data.put("parties", rows);
            data.put("partyWithLockedCharacter", ordered);
            return wrap(data);
        }
        if (ENTER.equals(path)) {
            Map<String, Object> tpl = tpl(ENTER, dto.get("questId"));
            if (tpl == null) return null;                  
            Map<String, Object> row = questRow(st, St.s(dto.get("questId")));
            row.put("enter", Long.valueOf(z(row.get("enter")) + 1));
            String id = record != null ? record : recordId();
            
            
            putQuestRow(st, row);
            Map<String, Object> one = new LinkedHashMap<String, Object>();
            one.put(id, dto.get("questId"));
            st.putBlock("battles", one);
            Map<String, Object> data = new LinkedHashMap<String, Object>(St.obj(tpl.get("data")));
            data.put("questId", dto.get("questId"));
            data.put("battleRecordId", id);
            data.put("quest", row);
            return wrap(data);
        }
        if (SCENE.equals(path)) {
            Object rec = dto.get("battleRecordId");
            Map<String, Object> battles = St.obj(st.block("battles"));
            Object questId = battles == null ? null : battles.get(St.s(rec));
            if (questId == null) return null;              
            Map<String, Object> scene = sceneTpl(St.s(questId));
            if (scene == null) return null;
            Map<String, Object> data = new LinkedHashMap<String, Object>(scene);
            data.put("battleRecordId", rec);
            data.put("battleTeam", dto.get("battleTeam"));  
            return wrap(data);
        }
        if (LEAVE.equals(path)) return leave(st, dto);
        if (OPTIONS.equals(path)) return options(st, dto);
        if (CHOICE.equals(path)) return choice(st, dto);
        return null;
    }

    
    static String leave(St st, Map<String, Object> dto) {
        Map<String, Object> tpl = tpl(LEAVE, dto.get("questId"));
        if (tpl == null) return null;
        Map<String, Object> data = new LinkedHashMap<String, Object>(St.obj(tpl.get("data")));
        Map<String, Object> meta = new LinkedHashMap<String, Object>(St.obj(tpl.get("meta")));
        meta.put("result", dto.get("result"));
        Map<String, Object> row = questRow(st, St.s(dto.get("questId")));

        
        
        if (!Long.valueOf(0).equals(dto.get("result"))) {
            data.put("questId", dto.get("questId"));
            for (int i = 0; i < KICKED.length; i += 2) data.put(St.s(KICKED[i]), KICKED[i + 1]);
            for (String k : KICKED_META) meta.put(k, null);
            return both(data, meta);
        }
        List<Object> ids = new ArrayList<Object>();
        List<Object> before = new ArrayList<Object>();
        Map<String, Object> heroes = St.obj(st.table("heroes"));
        for (Object o : St.arr(data.get("currentTeam"))) {
            Map<String, Object> hero = St.obj(St.obj(o).get("hero"));
            Object id = hero.get("id");
            ids.add(id);
            
            
            
            
            Object mine = truthyId(id) ? heroes.get(St.s(id)) : null;
            before.add(mine == null ? hero : mine);
        }
        boolean first = z(row.get("win")) == 0;
        
        
        
        Map<String, Object> earned = reward(st, St.s(dto.get("questId")), first);
        if (earned == null) return null;
        
        
        Object[] clear = first ? null : drop(st, St.s(dto.get("questId")), false);
        if (!first && clear == null) return null;
        List<Object[]> resolved = null;                 
        long overflow = 0L;
        if (clear != null) {
            overflow = ((Long) clear[0]).longValue();
            
            
            
            List<Object> party = new ArrayList<Object>();
            for (Object o : ids) {
                if (St.s(o).isEmpty()) continue;
                Map<String, Object> e = new LinkedHashMap<String, Object>();
                e.put("heroId", St.s(o));
                party.add(e);
            }
            resolved = new ArrayList<Object[]>();
            java.util.Set<String> seen = new java.util.LinkedHashSet<String>();
            for (Object o : St.arr(clear[1])) {
                Map<String, Object> g = St.obj(o);
                String raw = St.s(g.get("link"));
                
                
                
                if (Boolean.TRUE.equals(g.get("wildcard")) && !SweepX.ready()) return null;
                String link = Boolean.TRUE.equals(g.get("wildcard")) ? SweepX.resolve(raw, party) : raw;
                if (link == null || link.isEmpty()) return null;   
                if (!seen.add(link)) return null;                   
                resolved.add(new Object[] {link, Long.valueOf(z(g.get("amount"))),
                        Boolean.valueOf(Boolean.TRUE.equals(g.get("wildcard")))});
            }
        }
        Map<String, Object> its = null, totals = null, cur = null, touched = null;
        if (resolved != null) {
            its = new LinkedHashMap<String, Object>(St.obj(st.table("items")));
            totals = new LinkedHashMap<String, Object>(St.obj(st.table("itemTotals")));
            cur = new LinkedHashMap<String, Object>(St.obj(st.table("currencies")));
            touched = new LinkedHashMap<String, Object>();
            if (overflow != 0L && !SweepX.gainMoney("coin", overflow, cur)) return null;
            for (Object[] r : resolved) {
                SweepX.gainItem((String) r[0], ((Long) r[1]).longValue(), its, totals, touched);
            }
        }
        row.put("win", Long.valueOf(z(row.get("win")) + 1));
        if (resolved == null) {
            putQuestRow(st, row);
        } else {
            
            
            
            Map<String, Object> quests = new LinkedHashMap<String, Object>(St.obj(st.table("quests")));
            quests.put(St.s(row.get("id")), row);
            st.put("items", its);
            st.put("itemTotals", totals);
            st.put("currencies", cur);
            st.put("quests", quests);
        }
        data.put("questId", dto.get("questId"));
        data.put("updatedQuests", listOf(row));
        data.put("reward", earned);
        data.put("heroes", before);
        data.put("warehouse", st.table("warehouse"));
        if (resolved != null) {
            
            
            
            
            Map<String, Object> abs = new LinkedHashMap<String, Object>();
            for (String cell : SalvageX.SENT) {
                if (cur.containsKey(cell)) abs.put(cell, cur.get(cell));
            }
            data.put("currencies", abs);
            data.put("items", touched);
            Map<String, Object> itTotals = new LinkedHashMap<String, Object>();
            for (String k : touched.keySet()) itTotals.put(k, totals.get(k));
            data.put("itemTotals", itTotals);
            data.put("exp", st.table("exp"));
            data.put("level", st.table("level"));
            Map<String, Object> deltaCur = new LinkedHashMap<String, Object>();
            for (String cell : SalvageX.SENT) {
                Map<String, Object> one = new LinkedHashMap<String, Object>();
                long gain = "coin".equals(cell) ? overflow : 0L;
                one.put("current", Long.valueOf(gain));
                one.put("total", Long.valueOf(gain));
                deltaCur.put(cell, one);
            }
            Map<String, Object> delta = new LinkedHashMap<String, Object>();
            List<Object> upd = new ArrayList<Object>();
            List<Object> common = new ArrayList<Object>();
            int n = 0;
            for (Object[] r : resolved) {
                String link = (String) r[0];
                long amount = ((Long) r[1]).longValue();
                Map<String, Object> one = new LinkedHashMap<String, Object>();
                one.put("id", link);
                one.put("count", Long.valueOf(amount));
                one.put("total", Long.valueOf(amount));
                delta.put(link, one);
                
                upd.add(SweepX.record(Boolean.TRUE.equals(r[2]) ? "quest;wildcardItem" : "quest",
                        12, link, amount, 0, null));
                Map<String, Object> c = new LinkedHashMap<String, Object>();
                c.put("index", Long.valueOf(n++));
                c.put("updateMemo", Long.valueOf(0));
                c.put("updateField", link);
                c.put("updateDelta", Long.valueOf(amount));
                c.put("updateValue", Long.valueOf(0));
                c.put("reference", Long.valueOf(-1));
                common.add(c);
            }
            meta.put("currencies", deltaCur);
            meta.put("exp", Long.valueOf(0));
            meta.put("overflowExpToCoin", Long.valueOf(overflow));
            meta.put("deltaItems", delta);
            meta.put("updateMeta", upd);
            meta.put("commonUpdates", common);
            meta.put("alreadyHadItems", new LinkedHashMap<String, Object>());
            meta.put("prestige", Long.valueOf(0));
            meta.put("weekPrestige", Long.valueOf(0));
            meta.put("donateCoin", Long.valueOf(0));
            meta.put("weekDonateCoin", Long.valueOf(0));
            meta.put("donateRing", Long.valueOf(0));
            meta.put("weekDonateRing", Long.valueOf(0));
            meta.put("deltaStars", Long.valueOf(0));
            meta.put("achievedStars", Long.valueOf(0));
            meta.put("isTreasure", Boolean.FALSE);
        }
        Map<String, Object> old = new LinkedHashMap<String, Object>();
        for (int i = 0; i < ids.size(); i++) old.put(St.s(ids.get(i)), before.get(i));
        List<String> keys = new ArrayList<String>(old.keySet());
        Collections.sort(keys);                 
        Map<String, Object> sortedOld = new LinkedHashMap<String, Object>();
        for (String k : keys) sortedOld.put(k, old.get(k));
        meta.put("oldHeroes", sortedOld);
        return both(data, meta);
    }

    



    static Map<String, Object> reward(St st, String questId, boolean first) {
        Map<String, Object> row = St.obj(questRows.get(questId));
        if (row == null) return null;           
        if (first) {
            
            
            
            
            Object[] gotFirst = drop(st, questId, true);
            if (gotFirst == null) return null;         
            long overflowFirst = ((Long) gotFirst[0]).longValue();
            
            
            
            
            List<Map<String, Object>> groupFirst = dropGroup(St.s(row.get("dropGroupIdFirst")));
            if (groupFirst.isEmpty()) return null;     
            List<Object> gainedFirst = new ArrayList<Object>();
            for (Map<String, Object> g : groupFirst) {
                Map<String, Object> one = new LinkedHashMap<String, Object>();
                long amt = z(g.get("giveAmount"));
                one.put("giveType", Long.valueOf(SweepX.GIVE_ITEM));
                one.put("linkId", St.s(g.get("itemId")));
                one.put("amount", Long.valueOf(amt == 0L ? 1L : amt));
                gainedFirst.add(one);
            }
            Map<String, Object> out = new LinkedHashMap<String, Object>();
            out.put("expPlayer", Long.valueOf(overflowFirst));
            out.put("expHero", row.get("expHeroFirst"));
            out.put("soul", Long.valueOf(z(row.get("expTimePieceFirst"))));
            out.put("coin", Long.valueOf(z(row.get("coinFirst"))));
            out.put("ring", row.get("ringFirst"));
            out.put("isFirst", Boolean.TRUE);
            out.put("hasPenalty", Boolean.FALSE);
            out.put("rewardRatio", Long.valueOf(0));
            out.put("rareOnClear", null);
            out.put("items", gainedFirst);
            return out;
        }
        Object[] got = drop(st, questId, false);
        if (got == null) return null;
        long overflow = ((Long) got[0]).longValue();
        List<Object> gained = new ArrayList<Object>();
        for (Object o : St.arr(got[1])) {
            Map<String, Object> g = St.obj(o);
            Map<String, Object> one = new LinkedHashMap<String, Object>();
            one.put("giveType", Long.valueOf(SweepX.GIVE_ITEM));
            one.put("linkId", g.get("link"));                   
            one.put("amount", g.get("amount"));
            gained.add(one);
        }
        Map<String, Object> out = new LinkedHashMap<String, Object>();
        out.put("expPlayer", Long.valueOf(0));                   
        out.put("expHero", row.get("expHero"));
        out.put("soul", Long.valueOf(0));                        
        out.put("coin", Long.valueOf(z(row.get("coin")) + overflow));
        out.put("ring", row.get("ring"));
        out.put("isFirst", Boolean.FALSE);
        out.put("hasPenalty", Boolean.FALSE);
        out.put("rewardRatio", Long.valueOf(0));
        out.put("rareOnClear", null);
        out.put("items", gained);
        return out;
    }

    









    static Object[] drop(St st, String questId, boolean first) {
        Map<String, Object> row = St.obj(questRows.get(questId));
        if (row == null) return null;
        
        String col = first ? "displayDropItemFirst" : "displayDropItem";
        String anchor = first ? "expPlayerFirst" : "expPlayer";
        String coinCol = first ? "coinFirst" : "coin";
        List<Object[]> entries = dropEntries(St.s(row.get(col)));
        if (entries == null) return null;
        java.util.Set<String> uniq = new java.util.LinkedHashSet<String>();
        for (Object[] cell : entries) uniq.add((String) cell[0]);
        if (uniq.size() != entries.size()) return null;                     
        long overflow = 0L;
        List<Object> grants = new ArrayList<Object>();
        for (Object[] cell : entries) {
            String link = (String) cell[0];
            long amount = ((Long) cell[1]).longValue();
            Map<String, Object> item = St.obj(itemsTable.get(link));
            if (item == null) return null;                       
            long cat = z(item.get("category"));
            if (cat == SweepX.PLAYER_EXP_CAT) {
                overflow += amount;                              
            } else if (cat == 0L || cat == 1L || cat == SweepX.WILDCARD_CAT || cat == 10L) {
                
                
                Map<String, Object> g = new LinkedHashMap<String, Object>();
                g.put("link", link);
                g.put("amount", Long.valueOf(amount));
                g.put("wildcard", Boolean.valueOf(cat == SweepX.WILDCARD_CAT));
                grants.add(g);
            } else {
                return null;                                     
            }
        }
        if (overflow != z(row.get(anchor))) return null;     
        
        if (!first && overflow != 0L && z(row.get(coinCol)) != 0L) return null;   
        if (!first && overflow != 0L && !capped(st)) return null;          
        return new Object[] {Long.valueOf(overflow), grants};
    }

    
    static List<Object[]> dropEntries(String raw) {
        List<Object[]> out = new ArrayList<Object[]>();
        for (String cell : raw.split(";")) {
            String t = cell.trim();
            if (t.isEmpty()) continue;
            String[] parts = t.split(":", -1);                   
            if (parts.length > 2) return null;
            long amount;
            try {
                amount = parts.length == 1 ? 1L : Long.parseLong(parts[1]);
            } catch (NumberFormatException bad) {
                return null;
            }
            if (amount <= 0L) return null;
            out.add(new Object[] {parts[0], Long.valueOf(amount)});
        }
        return out;
    }

    
    static boolean capped(St st) {
        return z(st.table("level")) >= SweepX.LEVEL_CAP && z(st.table("exp")) == SweepX.EXP_CAP;
    }

    
    static List<Object> cells(List<Object> in) {
        List<Object> out = new ArrayList<Object>();
        for (Object o : in) {
            Map<String, Object> c = St.obj(o);
            Map<String, Object> one = new LinkedHashMap<String, Object>();
            one.put("heroId", c.get("heroId"));
            one.put("heroType", c.get("heroType"));
            one.put("skillId", c.get("skillId"));
            out.add(one);
        }
        return out;
    }

    static Map<String, Object> tpl(String path, Object questId) {
        for (Map<String, Object> doc : docs(path)) {
            Map<String, Object> d = St.obj(doc.get("data"));
            if (d == null || !Objects.equals(d.get("questId"), questId)) continue;
            if (LEAVE.equals(path) && d.get("reward") == null) continue;   
            return doc;
        }
        
        
        
        
        
        
        if (questId != null && questRows.get(St.s(questId)) != null) {
            for (String donor : donors(St.s(questId))) {
                for (Map<String, Object> doc : docs(path)) {
                    Map<String, Object> d = St.obj(doc.get("data"));
                    if (d == null || !Objects.equals(d.get("questId"), donor)) continue;
                    if (LEAVE.equals(path) && d.get("reward") == null) continue;
                    return doc;
                }
            }
        }
        return null;
    }

    





    static List<String> walkable() {
        java.util.Set<String> enters = new java.util.HashSet<String>();
        for (Map<String, Object> doc : docs(ENTER)) {
            Object q = dig(doc, "data", "questId");
            if (q != null) enters.add(St.s(q));
        }
        java.util.Set<String> both = new java.util.TreeSet<String>();
        for (Map<String, Object> doc : docs(LEAVE)) {
            Map<String, Object> d = St.obj(doc.get("data"));
            if (d == null || d.get("reward") == null || d.get("questId") == null) continue;
            if (enters.contains(St.s(d.get("questId")))) both.add(St.s(d.get("questId")));
        }
        return new ArrayList<String>(both);
    }

    
    static String namePrefix(String lid) {
        int i = 0;
        while (i < lid.length() && Character.isLetter(lid.charAt(i))) i++;
        return lid.substring(0, i);
    }

    
    static String levelIdOf(String questId) {
        Map<String, Object> row = St.obj(questRows.get(St.s(questId)));
        if (row == null) return "";
        Object v = row.get("levelId");
        return v == null ? "" : St.s(v);
    }

    




    static List<String> preferFamily(String want, List<String> pool) {
        List<String> same = new ArrayList<String>();
        for (String d : pool) {
            if (namePrefix(levelIdOf(d)).equals(want)) same.add(d);
        }
        return same.isEmpty() ? pool : same;
    }

    
    static String enterLevel(String questId) {
        for (Map<String, Object> doc : docs(ENTER)) {
            Object q = dig(doc, "data", "questId");
            if (q != null && St.s(q).equals(questId)) {
                Object n = dig(doc, "data", "levelInfo", "name");
                return n == null ? null : St.s(n);
            }
        }
        return null;
    }

    




    static boolean sceneReachable(String donor) {
        String want = enterLevel(donor);
        if (want == null) return false;
        for (Map<String, Object> doc : docs(SCENE)) {
            Object name = dig(doc, "data", "levelInfo", "name");
            if (name != null && St.s(name).startsWith(want)) return true;
        }
        return false;
    }

    









    static List<String> donors(String questId) {
        List<String> pool = new ArrayList<String>();
        for (String d : walkable()) {
            if (sceneReachable(d)) pool.add(d);
        }
        return preferFamily(namePrefix(levelIdOf(questId)), pool);
    }

    
    static Map<String, Object> sceneTpl(String questId) {
        Map<String, Object> enter = tpl(ENTER, questId);
        if (enter == null) return null;
        Object level = dig(enter, "data", "levelInfo", "name");
        if (level == null) return null;
        String want = St.s(level);
        for (Map<String, Object> doc : docs(SCENE)) {
            Object name = dig(doc, "data", "levelInfo", "name");
            if (name != null && St.s(name).startsWith(want)) return St.obj(doc.get("data"));
        }
        return null;
    }

    static Map<String, Object> questRow(St st, String questId) {
        Map<String, Object> table = St.obj(st.table("quests"));
        Map<String, Object> have = table == null ? null : St.obj(table.get(questId));
        if (have != null) return new LinkedHashMap<String, Object>(have);
        Map<String, Object> row = new LinkedHashMap<String, Object>();
        row.put("id", questId);
        row.put("enter", Long.valueOf(0));
        row.put("win", Long.valueOf(0));
        row.put("sweep", Long.valueOf(0));
        row.put("lastReward", Long.valueOf(0));
        row.put("stars", Long.valueOf(0));
        return row;
    }

    
    static void putQuestRow(St st, Map<String, Object> row) {
        Map<String, Object> table = St.obj(st.table("quests"));
        Map<String, Object> rows = table == null
                ? new LinkedHashMap<String, Object>() : new LinkedHashMap<String, Object>(table);
        rows.put(St.s(row.get("id")), row);
        st.put("quests", rows);
    }

    






    static String node;
    static long counter;

    




    static void setNode(String injected) {
        node = injected;
        counter = 0L;
    }

    static synchronized String recordId() {
        java.security.SecureRandom rnd = new java.security.SecureRandom();
        if (node == null) {
            byte[] b = new byte[4];
            rnd.nextBytes(b);
            node = String.format("%08x", Integer.valueOf(
                    (b[0] & 0xff) << 24 | (b[1] & 0xff) << 16 | (b[2] & 0xff) << 8 | (b[3] & 0xff)));
            byte[] c = new byte[3];
            rnd.nextBytes(c);
            counter = (c[0] & 0xffL) << 16 | (c[1] & 0xffL) << 8 | (c[2] & 0xffL);
        }
        long secs = Wire.NOW >= 0 ? Wire.NOW : System.currentTimeMillis() / 1000L;
        return String.format("%08x", Long.valueOf(secs))
                + node + String.format("%08x", Long.valueOf(counter++));
    }

    

    


    static Object unityJson(String raw) {
        try {
            return Json.parse(raw);
        } catch (RuntimeException bad) {
            return Json.parse(raw.replaceAll("(?<=[:,\\[])\\s*\\.(?=\\d)", "0."));
        }
    }

    
    static Map<String, Object> eventNode(Object node, String eventId) {
        if (node instanceof Map) {
            Map<String, Object> m = St.obj(node);
            if (m != null) {
                if (eventId.equals(St.s(m.get("_eventId")))) return m;
                for (Object v : m.values()) {
                    Map<String, Object> hit = eventNode(v, eventId);
                    if (hit != null) return hit;
                }
            }
        } else if (node instanceof List) {
            for (Object v : St.arr(node)) {
                Map<String, Object> hit = eventNode(v, eventId);
                if (hit != null) return hit;
            }
        }
        return null;
    }

    
    static String questByLevel(Object levelId) {
        String want = St.s(levelId);
        if (want.isEmpty()) return null;
        for (Map.Entry<String, Object> e : questRows.entrySet()) {
            Map<String, Object> row = St.obj(e.getValue());
            if (row != null && want.equals(St.s(row.get("levelId")))) return e.getKey();
        }
        return null;
    }

    
    static List<Map<String, Object>> encounterOptions(String questId, String eventId) {
        if (questId == null || questId.isEmpty() || eventId == null || eventId.isEmpty()) return null;
        Map<String, Object> tpl = tpl(ENTER, questId);
        if (tpl == null) return null;
        Object raw = dig(tpl, "data", "levelInfo", "event");
        if (raw == null) return null;
        Map<String, Object> node = eventNode(unityJson(St.s(raw)), eventId);
        if (node == null) return null;
        Map<String, Object> group = St.obj(node.get("_encounterGroup"));
        Map<String, Object> sets = group == null ? null : St.obj(group.get("_optionSets"));
        if (sets == null) return null;
        for (Map.Entry<String, Object> e : sets.entrySet()) {
            if (e.getKey().startsWith("$")) continue;        
            Map<String, Object> box = St.obj(e.getValue());
            Map<String, Object> list = box == null ? null : St.obj(box.get("_encounterOptionList"));
            List<Object> content = list == null ? null : St.arr(list.get("$content"));
            if (content != null && !content.isEmpty()) {
                List<Map<String, Object>> out = new ArrayList<Map<String, Object>>();
                for (Object o : content) if (o instanceof Map) out.add(St.obj(o));
                return out.isEmpty() ? null : out;
            }
        }
        return null;
    }

    
    static Map<String, Object> optionDto(Map<String, Object> option) {
        List<Object> effects = new ArrayList<Object>();
        Map<String, Object> box = St.obj(option.get("_optionEffectList"));
        List<Object> content = box == null ? null : St.arr(box.get("$content"));
        if (content != null) {
            for (Object o : content) {
                Map<String, Object> e = St.obj(o);
                if (e == null) continue;
                Map<String, Object> one = new LinkedHashMap<String, Object>();
                one.put("category", e.get("Category"));
                one.put("effectValue", e.get("EffectValue"));
                effects.add(one);
            }
        }
        Map<String, Object> out = new LinkedHashMap<String, Object>();
        out.put("id", option.get("_id"));
        out.put("localeKey", option.get("_optionLocalizationKey"));
        out.put("iconKey", option.get("_optionIconKey"));
        out.put("animKey", St.s(option.get("_animationEventKey")));
        out.put("conditionId", St.s(option.get("_conditionId")));
        out.put("conditionType", St.s(option.get("_conditionType")));
        out.put("effectList", effects);
        return out;
    }

    
    static List<Map<String, Object>> pickTwo(List<Map<String, Object>> options, String seed) {
        int n = options.size();
        if (n <= 2) return new ArrayList<Map<String, Object>>(options);
        long value = 0;
        try {
            String tail = seed.length() > 12 ? seed.substring(seed.length() - 12) : seed;
            value = Long.parseLong(tail, 16);
        } catch (NumberFormatException bad) {
            value = 0;
        }
        int i = (int) (value % n);
        int j = (int) ((value / n) % (n - 1));
        if (j >= i) j += 1;
        List<Map<String, Object>> out = new ArrayList<Map<String, Object>>();
        out.add(options.get(i));
        out.add(options.get(j));
        return out;
    }

    
    static String options(St st, Map<String, Object> dto) {
        String rec = St.s(dto.get("battleRecordId"));
        Map<String, Object> battles = St.obj(st.block("battles"));
        Object qid = battles == null ? null : battles.get(rec);
        String questId = qid == null ? questByLevel(dto.get("levelId")) : St.s(qid);
        List<Map<String, Object>> all = encounterOptions(questId, St.s(dto.get("encounterEventId")));
        if (all == null) return null;
        List<Object> picked = new ArrayList<Object>();
        for (Map<String, Object> o : pickTwo(all, rec)) picked.add(optionDto(o));
        Map<String, Object> data = new LinkedHashMap<String, Object>();
        data.put("encounterOptions", picked);
        return wrap(data);
    }

    
    static String choice(St st, Map<String, Object> dto) {
        String rec = St.s(dto.get("battleRecordId"));
        Map<String, Object> battles = St.obj(st.block("battles"));
        Object qid = battles == null ? null : battles.get(rec);
        String questId = qid == null ? questByLevel(dto.get("levelId")) : St.s(qid);
        List<Map<String, Object>> all = encounterOptions(questId, St.s(dto.get("encounterEventId")));
        if (all == null) return null;
        String want = St.s(dto.get("encounterOptionId"));
        Map<String, Object> target = null;
        for (Map<String, Object> o : all) if (want.equals(St.s(o.get("_id")))) { target = o; break; }
        if (target == null) return null;
        Map<String, Object> data = new LinkedHashMap<String, Object>();
        data.put("items", new LinkedHashMap<String, Object>());
        data.put("expItems", new LinkedHashMap<String, Object>());
        data.put("overflowExpItems", new LinkedHashMap<String, Object>());
        data.put("flags", new LinkedHashMap<String, Object>());
        data.put("effectList", optionDto(target).get("effectList"));
        data.put("isAlive", Boolean.TRUE);
        data.put("triggerable", Boolean.FALSE);
        Map<String, Object> meta = new LinkedHashMap<String, Object>();
        meta.put("deltaItems", new LinkedHashMap<String, Object>());
        meta.put("deltaExpItems", new LinkedHashMap<String, Object>());
        meta.put("deltaFlags", new LinkedHashMap<String, Object>());
        return both(data, meta);
    }

    

    

    static String wrap(Map<String, Object> data) {
        Map<String, Object> root = new LinkedHashMap<String, Object>();
        root.put("data", data);
        return Json.dump(root);
    }

    static String both(Map<String, Object> data, Map<String, Object> meta) {
        Map<String, Object> root = new LinkedHashMap<String, Object>();
        root.put("data", data);
        root.put("meta", meta);
        return Json.dump(root);
    }

    static List<Object> listOf(Object one) {
        List<Object> out = new ArrayList<Object>();
        out.add(one);
        return out;
    }

    
    static boolean truthyId(Object v) {
        if (v == null) return false;
        if (v instanceof String) return !((String) v).isEmpty();
        if (v instanceof Long) return ((Long) v).longValue() != 0L;
        if (v instanceof Double) return ((Double) v).doubleValue() != 0.0;
        return true;
    }

    static long z(Object v) { return SalvageX.z(v); }

    @SuppressWarnings("unchecked")
    static Object dig(Map<String, Object> root, String... keys) {
        Object cur = root;
        for (String k : keys) {
            if (!(cur instanceof Map)) return null;
            cur = ((Map<String, Object>) cur).get(k);
        }
        return cur;
    }

    static String diff(String got, String want) {
        if (want == null || got == null) {
            return " 一边有输出一边没有（期望 " + (want == null ? "无" : "有")
                    + " 实得 " + (got == null ? "无" : "有") + "）";
        }
        int i = 0;
        while (i < want.length() && i < got.length() && want.charAt(i) == got.charAt(i)) i++;
        int lo = Math.max(0, i - 80);
        return " 长度 期望 " + want.length() + " 实得 " + got.length() + "，第 " + i + " 字符起"
                + "\n    期望 …" + want.substring(lo, Math.min(want.length(), i + 80))
                + "\n    实得 …" + got.substring(lo, Math.min(got.length(), i + 80));
    }

    static String read(String p) throws IOException {
        return new String(Files.readAllBytes(Paths.get(p)), Charset.forName("UTF-8"));
    }

    
    static String rowText(File dir, String table) throws IOException {
        return read(new File(dir, table + ".json").getPath());
    }

    static List<Object> readRow(File dir, String table) throws IOException {
        return St.arr(Json.parse(rowText(dir, table)));
    }
}
