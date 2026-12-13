package cn.pydorica.ondevice;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;























public final class EventsX {

    static final String PATH = "/p/events";
    private static final String CELL = "events";

    
    private static final String[] KEYS = {"category", "effectValue", "beginTime", "endTime",
            "dailyCount", "extraCount", "currencyTotalExtraCount", "itemTotalExtraCount"};

    
    private static final String[] ZERO = {"dailyCount", "extraCount",
            "currencyTotalExtraCount", "itemTotalExtraCount"};

    

    private static Map<String, String[]> pool;

    private EventsX() { }

    
    static final class Out {
        final String body;
        final String why;

        Out(String body, String why) {
            this.body = body;
            this.why = why;
        }
    }

    

    static void inject(List<String[]> rows) {
        Map<String, String[]> found = new LinkedHashMap<String, String[]>();
        for (String[] row : rows) {
            if (row[1] == null) continue;
            Object parsed;
            try {
                parsed = Json.parse(row[1]);
            } catch (RuntimeException e) {
                continue;
            }
            if (!(parsed instanceof Map)) continue;
            Object data = St.obj(parsed).get("data");
            if (!(data instanceof Map)) continue;
            Object list = St.obj(data).get(CELL);
            if (!(list instanceof List)) continue;
            String cat = categoryOf(St.arr(list), row[2]);
            if (cat != null && !found.containsKey(cat)) found.put(cat, new String[]{row[1], row[0]});
        }
        pool = found;
    }

    
    static String[] pick(String category) {
        return pool == null ? null : pool.get(category);
    }

    static int poolSize() { return pool == null ? 0 : pool.size(); }

    


    private static String categoryOf(List<Object> rows, String req) {
        if (!rows.isEmpty()) {
            String only = null;
            for (Object o : rows) {
                if (!(o instanceof Map)) return null;
                Object v = St.obj(o).get("category");
                if (!(v instanceof String)) return null;
                if (only == null) only = (String) v;
                else if (!only.equals(v)) return null;          
            }
            return only;
        }
        if (req == null) return null;
        try {
            Object dto = Json.parse(req);
            if (!(dto instanceof Map)) return null;
            Object v = St.obj(dto).get("category");
            return v instanceof String ? (String) v : null;
        } catch (RuntimeException e) {
            return null;
        }
    }

    
    private static boolean sameOrderKeys(Iterable<String> keys) {
        Iterator<String> it = keys.iterator();
        for (String want : KEYS) {
            if (!it.hasNext() || !want.equals(it.next())) return false;
        }
        return !it.hasNext();
    }

    
    static Out derive(String plain, String category) {
        Map<String, Object> obj;
        try {
            Object parsed = Json.parse(plain);
            if (!(parsed instanceof Map)) return new Out(plain, "底本不是对象");
            obj = St.obj(parsed);
        } catch (RuntimeException e) {
            return new Out(plain, "底本开不出 JSON");
        }
        Object dataObj = obj.get("data");
        if (!(dataObj instanceof Map)) return new Out(plain, "底本不是 {data:{events:[…]}} 那一族");
        Map<String, Object> data = St.obj(dataObj);
        Object listObj = data.get(CELL);
        if (!(listObj instanceof List)) return new Out(plain, "底本不是 {data:{events:[…]}} 那一族");
        List<Object> list = St.arr(listObj);
        for (int i = 0; i < list.size(); i++) {
            Object o = list.get(i);
            if (!(o instanceof Map)) return new Out(plain, "第 " + i + " 个元素不是对象");
            Map<String, Object> row = St.obj(o);
            if (!sameOrderKeys(row.keySet())) {
                return new Out(plain, "第 " + i + " 个元素的键名或键序不是量过的那 8 格");
            }
            
            row.put("category", category);
            for (String key : ZERO) row.put(key, Long.valueOf(0L));
        }
        return new Out(Json.dump(obj), null);
    }
}
