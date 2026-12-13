package cn.pydorica.ondevice;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;




























public final class PointEventsX {

    static final String PATH = "/p/point_events";
    static final String REQUEST_KEY = "rewardGroupId";
    private static final String CELL = "events";
    private static final String PROGRESS_CELL = "events";    

    
    private static Map<String, List<Map<String, Object>>> groups;

    private PointEventsX() { }

    
    static final class Out {
        final String body;
        final String why;
        final boolean refuse;

        Out(String body, String why, boolean refuse) {
            this.body = body; this.why = why; this.refuse = refuse;
        }
    }

    static void inject(List<Object> rows) {
        Map<String, List<Map<String, Object>>> found = new LinkedHashMap<String, List<Map<String, Object>>>();
        for (Object o : rows) {
            Map<String, Object> r = St.obj(o);
            String group = St.s(r.get(REQUEST_KEY));
            List<Map<String, Object>> bucket = found.get(group);
            if (bucket == null) {
                bucket = new ArrayList<Map<String, Object>>();
                found.put(group, bucket);
            }
            bucket.add(r);                      
        }
        groups = found;
    }

    static boolean ready() { return groups != null; }

    static int groupCount() { return groups == null ? -1 : groups.size(); }

    
    static Out render(St st, String group) {
        if (groups == null) return new Out(null, "缺表", false);
        List<Map<String, Object>> rows = groups.get(group);
        if (rows == null || rows.isEmpty()) return new Out(null, "表里没有这一组", true);
        for (Map<String, Object> r : rows) {
            Object tt = r.get("targetType");
            Object link = r.get("targetLinkId");
            if (!(tt instanceof Long) || ((Long) tt).longValue() != -1L
                    || (link != null && !"".equals(link))) {
                return new Out(null, "这一组有没量过那两格的行", true);
            }
        }
        Object progress = st.table(PROGRESS_CELL);
        if (!(progress instanceof Map)) return new Out(null, "缺料", false);
        Map<String, Object> byGroup = St.obj(progress);
        Object mine = byGroup.get(group);
        Map<String, Map<String, Object>> done = new LinkedHashMap<String, Map<String, Object>>();
        if (mine instanceof List) {
            for (Object o : St.arr(mine)) {
                if (o instanceof Map) {
                    Map<String, Object> row = St.obj(o);
                    done.put(St.s(row.get("id")), row);
                }
            }
        }
        List<Object> events = new ArrayList<Object>();
        for (Map<String, Object> r : rows) {
            String rid = St.s(r.get("id"));
            Map<String, Object> had = done.get(rid);
            
            
            
            String itemId = St.s(r.get("targetItemId"));
            Map<String, Object> e = new LinkedHashMap<String, Object>();
            
            e.put("id", rid);
            e.put("targetType", Long.valueOf(0L));
            e.put("targetLinkId", itemId);
            e.put("current", had != null && had.containsKey("current") ? had.get("current")
                                                                       : Long.valueOf(0L));
            e.put("target", r.get("targetCount"));
            e.put("rewarded", had != null && had.containsKey("rewarded") ? had.get("rewarded")
                                                                         : Boolean.FALSE);
            e.put("targetItemId", itemId);
            events.add(e);
        }
        Map<String, Object> data = new LinkedHashMap<String, Object>();
        data.put(CELL, events);
        Map<String, Object> doc = new LinkedHashMap<String, Object>();
        doc.put("data", data);
        return new Out(Json.dump(doc), null, false);
    }
}
