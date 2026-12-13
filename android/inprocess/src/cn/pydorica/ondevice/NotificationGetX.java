package cn.pydorica.ondevice;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

























public final class NotificationGetX {

    static final String PATH = "/p/notification/get";
    static final String REQUEST_KEY = "topics";
    private static final String CELL = "notificationInfos";

    
    static final Object ABSENT = new Object();

    
    private static Map<String, String[]> pool;

    private NotificationGetX() { }

    
    static void inject(List<String> plains, List<String> stems) {
        Map<String, String[]> found = new LinkedHashMap<String, String[]>();
        for (int i = 0; i < plains.size(); i++) {
            Object parsed;
            try {
                parsed = Json.parse(plains.get(i));
            } catch (RuntimeException e) {
                continue;
            }
            if (!(parsed instanceof Map)) continue;
            Object data = St.obj(parsed).get("data");
            if (!(data instanceof Map)) continue;
            Object cells = St.obj(data).get(CELL);
            if (!(cells instanceof Map) || St.obj(cells).isEmpty()) continue;
            String parent = parentOf(St.obj(cells));
            if (parent != null && !found.containsKey(parent)) {
                found.put(parent, new String[]{plains.get(i), stems.get(i)});
            }
        }
        pool = found;
    }

    static int poolSize() { return pool == null ? 0 : pool.size(); }

    
    static String parentOf(Map<String, Object> cells) {
        String only = null;
        for (String key : cells.keySet()) {
            int cut = key.lastIndexOf('_');
            if (cut <= 0) return null;
            String parent = key.substring(0, cut);
            if (only == null) only = parent;
            else if (!only.equals(parent)) return null;        
        }
        return only;
    }

    
    static String[] pick(String topic) { return pool == null ? null : pool.get(topic); }

    
    static Object requestTopics(byte[] body) {
        if (body == null || body.length == 0) return null;
        Object parsed;
        try {
            parsed = Json.parse(new String(EnvelopeX.unseal(Wire.key, body),
                    java.nio.charset.Charset.forName("UTF-8")));
        } catch (Exception e) {
            return null;
        }
        if (!(parsed instanceof Map) || !St.obj(parsed).containsKey(REQUEST_KEY)) return ABSENT;
        return St.obj(parsed).get(REQUEST_KEY);
    }
}
