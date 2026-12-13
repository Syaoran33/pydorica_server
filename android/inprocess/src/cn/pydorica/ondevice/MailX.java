package cn.pydorica.ondevice;

import java.util.LinkedHashMap;
import java.util.Map;






















public final class MailX {

    static final String PATH = "/p/mails";
    private static final String[] KEYS = {"newMails", "readMails"};
    private static final String[] CHARS = {"<", ">", "&"};
    private static final String[] REPL = {"\\u003c", "\\u003e", "\\u0026"};

    private MailX() { }

    


    static String render(St st) {
        Map<String, Object> cells = new LinkedHashMap<String, Object>();
        for (String key : KEYS) {
            Object v = st.table(key);
            if (v == null) return null;
            cells.put(key, v);
        }
        Map<String, Object> doc = new LinkedHashMap<String, Object>();
        doc.put("data", cells);
        String body = Json.dump(doc);
        for (int i = 0; i < CHARS.length; i++) body = body.replace(CHARS[i], REPL[i]);
        return body;
    }
}
