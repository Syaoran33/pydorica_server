package cn.pydorica.ondevice;

import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;






























public final class Merge {

    static Map<String, List<String>> shared = new LinkedHashMap<String, List<String>>();

    
    static final class Patched {
        final String body;
        final boolean changed;

        Patched(String body, boolean changed) {
            this.body = body;
            this.changed = changed;
        }
    }

    static void loadShared(String tsvPath) throws IOException {
        shared.clear();
        for (String line : Rows.rows(tsvPath)) share(line);
    }

    
    static void loadShared(Blobs blobs, String name) throws IOException {
        shared.clear();
        for (String line : Rows.rows(blobs, name)) share(line);
    }

    private static void share(String line) {
        String[] f = line.split("\t", 2);
        List<String> names = new ArrayList<String>();
        for (String n : f[1].split(",")) {
            if (!n.isEmpty()) names.add(n);
        }
        shared.put(f[0], names);
    }

    static Patched merge(String path, String plain, Map<String, Object> overlay) {
        List<String> names = shared.get(path);
        if (names == null || names.isEmpty() || overlay == null || overlay.isEmpty()) {
            return new Patched(plain, false);
        }
        Map<String, Object> obj = St.obj(Json.parse(plain));
        Object dataRaw = obj.get("data");
        if (!(dataRaw instanceof Map)) return new Patched(plain, false);
        Map<String, Object> data = St.obj(dataRaw);

        List<String> hit = new ArrayList<String>();
        List<Object> val = new ArrayList<Object>();
        for (String n : names) {
            int dot = n.indexOf('.');
            String key = dot < 0 ? n : n.substring(dot + 1);
            Object src = overlay.get(dot < 0 ? n : n.substring(0, dot));
            if (dot >= 0) {                       
                if (!(src instanceof Map)) continue;
                Map<String, Object> outer = St.obj(src);
                if (!outer.containsKey(key)) continue;   
                src = outer.get(key);
            }
            if (!data.containsKey(key) || !sameType(data.get(key), src)) continue;
            hit.add(key);                          
            val.add(src);
        }
        if (hit.isEmpty()) return new Patched(plain, false);

        for (int i = 0; i < hit.size(); i++) {
            String key = hit.get(i);
            Object cur = data.get(key), next = val.get(i);
            if (cur instanceof Map && !St.obj(cur).isEmpty() && isProperSubset(St.obj(cur), St.obj(next))) {
                Map<String, Object> projected = new LinkedHashMap<String, Object>();
                for (Object k : St.obj(cur).keySet()) projected.put(St.s(k), St.obj(next).get(St.s(k)));
                data.put(key, projected);
            } else {
                data.put(key, next);
            }
        }
        return new Patched(Json.dump(obj), true);
    }

    
    static boolean isProperSubset(Map<String, Object> cur, Map<String, Object> next) {
        if (cur.size() >= next.size()) return false;
        for (Object k : cur.keySet()) {
            if (!next.containsKey(St.s(k))) return false;
        }
        return true;
    }

    
    static boolean sameType(Object a, Object b) {
        return kind(a) == kind(b);
    }

    static int kind(Object v) {
        if (v == null) return 0;
        if (v instanceof Boolean) return 1;
        if (v instanceof Double) return 2;
        if (v instanceof Number) return 3;
        if (v instanceof String) return 4;
        if (v instanceof Map) return 5;
        if (v instanceof List) return 6;
        return 7;
    }

    private Merge() { }
}
