package cn.pydorica.ondevice;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.List;
import java.util.Map;

























public final class ChaptersX {

    static final String PATH = "/v2/p/chapters";

    private static Map<String, Object> byId;      
    private static Map<String, Object> totals;    
    private static Map<String, Object> counts;    
    private static Map<String, Object> enabled;   

    
    private static final String[] FROM_ROW = {"itemIcon", "max", "name", "regainType", "regainValue"};
    





    private static final String[] ZERO_EVENT = {"extraCount", "currencyTotalExtraCount", "itemTotalExtraCount"};
    

    private static Map<String, Object> noCountInfo() {
        Map<String, Object> m = new LinkedHashMap<String, Object>();
        m.put("current", Long.valueOf(0));
        m.put("max", Long.valueOf(0));
        m.put("itemIcon", Boolean.FALSE);
        m.put("name", "");
        m.put("regainType", Long.valueOf(0));
        m.put("regainValue", Long.valueOf(0));
        m.put("price", zeroPrice());
        m.put("price2", zeroPrice());
        return m;
    }

    private static Map<String, Object> zeroPrice() {
        Map<String, Object> p = new LinkedHashMap<String, Object>();
        p.put("amount", Long.valueOf(0));
        p.put("linkId", "");
        p.put("payType", Long.valueOf(0));
        return p;
    }

    private ChaptersX() { }

    




    static void inject(Map<String, Object> rows, List<Object> quests, Map<String, Object> countRows) {
        Map<String, Object> byChapter = new LinkedHashMap<String, Object>();
        Map<String, Object> idsByChapter = new LinkedHashMap<String, Object>();
        for (Object o : quests) {
            Map<String, Object> q = St.obj(o);
            if (!Boolean.TRUE.equals(q.get("enable"))) continue;
            String chapter = St.s(q.get("chapter"));
            Object had = byChapter.get(chapter);
            byChapter.put(chapter, Long.valueOf(had == null ? 1L : ((Long) had).longValue() + 1L));
            List<Object> ids = St.arr(idsByChapter.get(chapter));
            if (ids == null) { ids = new ArrayList<Object>(); idsByChapter.put(chapter, ids); }
            ids.add(St.s(q.get("id")));          
        }
        byId = rows;
        totals = byChapter;        
        enabled = idsByChapter;    
        counts = countRows;
    }

    static boolean ready() { return byId != null && totals != null && counts != null && enabled != null; }

    
    static final class Out {
        final String body;
        final String why;

        Out(String body, String why) {
            this.body = body;
            this.why = why;
        }
    }

    



    private static Map<String, Object> countInfo(Map<String, Object> info, Map<String, Object> ccRow) {
        Map<String, Object> out = new LinkedHashMap<String, Object>();
        Map<String, Object> constant = ccRow == null ? noCountInfo() : null;
        for (Map.Entry<String, Object> e : info.entrySet()) {
            String key = e.getKey();
            Object base = e.getValue();
            if (ccRow == null) {
                if (("price".equals(key) || "price2".equals(key)) && base instanceof Map) {
                    Map<String, Object> constPrice = St.obj(constant.get(key));
                    Map<String, Object> sub = new LinkedHashMap<String, Object>();
                    for (String k : St.obj(base).keySet()) sub.put(k, constPrice.get(k));
                    out.put(key, sub);
                } else {
                    out.put(key, constant.containsKey(key) ? constant.get(key) : base);
                }
                continue;
            }
            boolean fromRow = false;
            for (String k : FROM_ROW) fromRow |= k.equals(key);
            if (fromRow && ccRow.containsKey(key)) {
                out.put(key, ccRow.get(key));
            } else if (("price".equals(key) || "price2".equals(key)) && base instanceof Map) {
                Map<String, Object> sub = new LinkedHashMap<String, Object>();
                for (Map.Entry<String, Object> s : St.obj(base).entrySet()) {
                    String col = "price".equals(key) ? s.getKey() : s.getKey() + "2";
                    sub.put(s.getKey(), ccRow.containsKey(col) ? ccRow.get(col) : s.getValue());
                }
                out.put(key, sub);
            } else {
                out.put(key, base);                     
            }
        }
        return out;
    }

    
    static Out derive(St st, String plain) {
        if (byId == null || totals == null || counts == null || enabled == null) {
            return new Out(plain, "Chapters/Quests/ChapterCount 那三张表没注进来");
        }
        Object progressObj = st.table("quests");
        Map<String, Object> obj;
        Object dataObj;
        try {
            obj = St.obj(Json.parse(plain));
            dataObj = obj.get("data");
        } catch (RuntimeException bad) {
            return new Out(plain, "底本开不出 JSON");
        }
        if (!(dataObj instanceof Map)) return new Out(plain, "底本没有 data 那一格");
        Map<String, Object> data = St.obj(dataObj);
        Object listObj = data.get("chapterInfo");
        if (!(listObj instanceof List)) return new Out(plain, "底本不是 {data:{volumeStates,chapterInfo:[…]}} 那一族");
        List<Object> info = St.arr(listObj);
        
        
        
        boolean needProgress = false;
        for (Object o : info) {
            if (o instanceof Map && St.obj(o).containsKey("completedQuestCount")) { needProgress = true; break; }
        }
        if (needProgress && !(progressObj instanceof Map)) {
            return new Out(plain, "状态里没有 quests 那张表（completedQuestCount 没有出处）");
        }
        Map<String, Object> progress = needProgress
                ? St.obj(progressObj) : new LinkedHashMap<String, Object>();

        for (int i = 0; i < info.size(); i++) {
            Object o = info.get(i);
            if (!(o instanceof Map)) return new Out(plain, "第 " + i + " 个元素不是对象");
            Map<String, Object> element = St.obj(o);
            Object chapterObj = element.get("chapter");
            if (!(chapterObj instanceof Map)) return new Out(plain, "第 " + i + " 个元素没有 chapter 那一格");
            Map<String, Object> chapter = St.obj(chapterObj);
            Object rowObj = byId.get(St.s(chapter.get("id")));
            if (!(rowObj instanceof Map)) {
                return new Out(plain, "第 " + i + " 个元素的 chapter.id 在 Chapters 表里没有");
            }
            Map<String, Object> row = St.obj(rowObj);
            StringBuilder absent = new StringBuilder();
            for (String key : chapter.keySet()) {
                if (!row.containsKey(key)) {
                    if (absent.length() > 0) absent.append('/');
                    absent.append(key);
                }
            }
            if (absent.length() > 0) {
                return new Out(plain, "第 " + i + " 个元素有表里没有的列 " + absent);
            }
            
            Map<String, Object> projected = new LinkedHashMap<String, Object>();
            for (String key : chapter.keySet()) projected.put(key, row.get(key));
            element.put("chapter", projected);
            if (element.containsKey("totalQuestCount")) {
                
                
                Object had = totals.get(St.s(row.get("id")));
                element.put("totalQuestCount", had == null ? Long.valueOf(0) : had);
            }
            if (element.containsKey("completedQuestCount")) {
                
                
                
                Object idsObj = enabled.get(St.s(row.get("id")));
                long done = 0;
                if (idsObj instanceof List) {
                    for (Object id : St.arr(idsObj)) {
                        Object r = progress.get(St.s(id));
                        if (r instanceof Map && St.obj(r).get("win") instanceof Long
                                && ((Long) St.obj(r).get("win")).longValue() >= 1L) done++;
                    }
                }
                element.put("completedQuestCount", Long.valueOf(done));
            }
            if (element.get("chapterCountInfo") instanceof Map) {
                String cid = St.s(chapter.get("chapterCountId"));
                Map<String, Object> ccRow;
                if (cid.isEmpty()) {
                    ccRow = null;                       
                } else {
                    Object found = counts.get(cid);
                    if (!(found instanceof Map)) {
                        
                        return new Out(plain, "第 " + i + " 个元素的 chapterCountId 在 ChapterCount 表里没有");
                    }
                    ccRow = St.obj(found);
                }
                element.put("chapterCountInfo", countInfo(St.obj(element.get("chapterCountInfo")), ccRow));
            }
            Object evObj = element.get("eventData");
            if (evObj instanceof Map) {
                Map<String, Object> ev = St.obj(evObj);      
                for (String key : ZERO_EVENT) {
                    if (ev.containsKey(key)) ev.put(key, Long.valueOf(0));
                }
            }
        }
        return new Out(Json.dump(obj), null);
    }
}
