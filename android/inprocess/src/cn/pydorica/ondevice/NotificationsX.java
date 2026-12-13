package cn.pydorica.ondevice;

import java.util.List;
import java.util.Map;
import java.util.TreeSet;























public final class NotificationsX {

    static final String PATH = "/p/notifications";
    static final String REQUEST_KEY = "topics";
    private static final String CELL = "notifications";

    private NotificationsX() { }

    
    static final class Out {
        final String body;
        final String why;
        final boolean refuse;

        Out(String body, String why, boolean refuse) {
            this.body = body; this.why = why; this.refuse = refuse;
        }
    }

    
    static Out derive(byte[] body) {
        if (body == null || body.length == 0) return new Out(null, "无体", false);
        Object dto;
        try {
            dto = Json.parse(new String(EnvelopeX.unseal(Wire.key, body),
                    java.nio.charset.Charset.forName("UTF-8")));
        } catch (Exception e) {
            return new Out(null, "无体", false);        
        }
        if (!(dto instanceof Map) || !St.obj(dto).containsKey(REQUEST_KEY)) {
            return new Out(null, "那一格整个没有", true);
        }
        Object raw = St.obj(dto).get(REQUEST_KEY);
        if (!(raw instanceof List)) return new Out(null, "那一格不是列表", true);
        List<Object> topics = St.arr(raw);
        if (topics.isEmpty()) return new Out(null, "空列表没量过", true);
        TreeSet<String> sorted = new TreeSet<String>();     
        for (Object t : topics) {                            
            if (!(t instanceof String)) return new Out(null, "列表里有非字符串", true);
            sorted.add((String) t);                          
        }
        Map<String, Object> cells = new java.util.LinkedHashMap<String, Object>();
        for (String t : sorted) cells.put(t, Long.valueOf(0L));   
        Map<String, Object> data = new java.util.LinkedHashMap<String, Object>();
        data.put(CELL, cells);
        Map<String, Object> doc = new java.util.LinkedHashMap<String, Object>();
        doc.put("data", data);
        return new Out(Json.dump(doc), null, false);
    }
}
