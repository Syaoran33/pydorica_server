package cn.pydorica.ondevice;

import java.util.LinkedHashMap;
import java.util.Map;




















public final class GuildCheckX {

    static final String PATH = "/guild/check";
    static final String CELL = "guildId";

    private GuildCheckX() { }

    


    static String render(St st) {
        Object v = st.table(CELL);
        if (!(v instanceof String)) return null;
        Map<String, Object> cells = new LinkedHashMap<String, Object>();
        cells.put(CELL, v);
        Map<String, Object> doc = new LinkedHashMap<String, Object>();
        doc.put("data", cells);
        return Json.dump(doc);
    }
}
