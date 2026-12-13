package cn.pydorica.ondevice;

import java.io.File;
import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;













final class Game {

    private static final Charset UTF8 = Charset.forName("UTF-8");
    private static final Map<String, List<Object>> LISTS = new LinkedHashMap<String, List<Object>>();
    private static final Map<String, Map<String, Object>> CACHE =
            new LinkedHashMap<String, Map<String, Object>>();

    private static Blobs blobs;
    private static String rowsWhere;      

    private Game() { }

    
    static void load(Blobs source, String rowsWhere) {
        blobs = source;
        Game.rowsWhere = rowsWhere;
        CACHE.clear();          
        LISTS.clear();
    }

    
    static List<Object> list(String table) throws IOException {
        List<Object> hit = LISTS.get(table);
        if (hit != null) return hit;
        hit = St.arr(Json.parse(text(table)));
        LISTS.put(table, hit);
        return hit;
    }

    
    static Map<String, Object> rows(String table) throws IOException {
        Map<String, Object> hit = CACHE.get(table);
        if (hit != null) return hit;
        hit = index(list(table));
        CACHE.put(table, hit);
        return hit;
    }

    


    private static String text(String table) throws IOException {
        String rel = rowsWhere + "/" + table + ".json";
        String arg = blobs == null || !blobs.isZip() ? new File(rowsWhere, table + ".json").getAbsolutePath()
                : rel;
        if (blobs != null && !blobs.has(arg)) {
            throw new IllegalStateException("读不到表 " + table + "（找的是 " + arg
                    + "）：先跑 export_rows.py，接进包还要 pack_assets.py 把 rows/ 带上");
        }
        if (blobs != null) return blobs.textOf(arg);
        File f = new File(rowsWhere, table + ".json");
        if (!f.isFile()) throw new IllegalStateException("读不到表 " + table + "：" + f);
        return new String(Files.readAllBytes(f.toPath()), UTF8);
    }

    static Map<String, Object> index(List<Object> rows) {
        Map<String, Object> out = new LinkedHashMap<String, Object>();
        for (Object o : rows) {
            Map<String, Object> row = St.obj(o);
            out.put(St.s(row.get("id")), row);
        }
        return out;
    }

    
    static String loaded() {
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, List<Object>> e : LISTS.entrySet()) {
            if (sb.length() > 0) sb.append('+');
            sb.append(e.getKey()).append('(').append(e.getValue().size()).append(')');
        }
        for (Map.Entry<String, Map<String, Object>> e : CACHE.entrySet()) {
            if (sb.length() > 0) sb.append('+');
            sb.append(e.getKey()).append('(').append(e.getValue().size()).append(')');
        }
        return sb.length() == 0 ? "未取" : sb.toString();
    }
}
