package cn.pydorica.ondevice;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;



















final class GashaPool {

    static final String PATH = "/p/store/gashapons";

    
    static final List<String[]> pools = new ArrayList<String[]>();

    
    static int last = 0;

    static void load(Blobs blobs) throws IOException {
        pools.clear();
        if (!blobs.has("gasha-extra.json")) return;
        Object doc = Json.parse(blobs.textOf("gasha-extra.json"));
        if (!(doc instanceof Map)) return;
        Object list = ((Map<?, ?>) doc).get("pools");
        if (!(list instanceof List)) return;
        for (Object it : (List<?>) list) {
            if (!(it instanceof Map)) continue;
            Map<?, ?> m = (Map<?, ?>) it;
            Object id = m.get("id");
            Object from = m.get("from");
            Object order = m.get("order");
            if (id == null || from == null) continue;
            pools.add(new String[]{String.valueOf(id), String.valueOf(from),
                    order == null ? null : String.valueOf(order)});
        }
    }

    
    static String alias(String pid) {
        for (String[] p : pools) {
            if (p[0].equals(pid)) return p[1];
        }
        return null;
    }

    





    static String append(String s) {
        last = 0;
        if (pools.isEmpty() || s == null) return s;
        int k = s.indexOf("\"gashaponPacks\"");
        if (k < 0) return s;
        int arr = s.indexOf('[', k);
        if (arr < 0) return s;
        List<int[]> spans = objects(s, arr + 1);
        if (spans.isEmpty()) return s;                 

        List<Object[]> edits = new ArrayList<Object[]>();   
        for (String[] spec : pools) {
            int[] src = null;
            String needle = "\"id\":\"" + spec[1] + "\"";
            for (int[] sp : spans) {
                if (s.substring(sp[0], sp[1]).contains(needle)) { src = sp; break; }
            }
            if (src == null) continue;
            String obj = s.substring(src[0], src[1]).replace(needle, "\"id\":\"" + spec[0] + "\"");
            if (spec[2] != null) {                     
                String withOrder = setOrder(obj, spec[2]);
                if (withOrder == null) continue;       
                obj = withOrder;
            }
            edits.add(new Object[]{Integer.valueOf(src[0]), Integer.valueOf(src[1]), obj});
        }
        if (edits.isEmpty()) return s;
        
        for (int i = edits.size() - 1; i >= 0; i--) {
            for (int j = 0; j < i; j++) {
                if (((Integer) edits.get(j)[0]).intValue() > ((Integer) edits.get(j + 1)[0]).intValue()) {
                    Object[] t = edits.get(j);
                    edits.set(j, edits.get(j + 1));
                    edits.set(j + 1, t);
                }
            }
        }
        String out = s;
        for (int i = edits.size() - 1; i >= 0; i--) {
            Object[] e = edits.get(i);
            out = out.substring(0, ((Integer) e[0]).intValue()) + e[2]
                    + out.substring(((Integer) e[1]).intValue());
        }
        last = edits.size();
        return out;
    }

    
    private static String setOrder(String obj, String order) {
        int k = obj.indexOf("\"order\":");
        if (k < 0) return null;
        int i = k + "\"order\":".length();
        int j = i;
        if (j < obj.length() && obj.charAt(j) == '-') j++;
        int digits = j;
        while (j < obj.length() && obj.charAt(j) >= '0' && obj.charAt(j) <= '9') j++;
        if (j == digits) return null;
        return obj.substring(0, i) + order + obj.substring(j);
    }

    



    private static List<int[]> objects(String s, int start) {
        List<int[]> out = new ArrayList<int[]>();
        int depth = 0;
        int begin = -1;
        int i = start;
        while (i < s.length()) {
            char c = s.charAt(i);
            if (c == '"') {
                i = skipString(s, i);
                continue;
            }
            if (c == '{' || c == '[') {
                if (depth == 0 && c == '{') begin = i;
                depth++;
            } else if (c == '}' || c == ']') {
                depth--;
                if (depth == 0 && begin >= 0) {
                    out.add(new int[]{begin, i + 1});
                    begin = -1;
                } else if (depth < 0) {
                    break;                             
                }
            }
            i++;
        }
        return out;
    }

    
    private static int skipString(String s, int i) {
        int j = i + 1;
        while (j < s.length()) {
            char c = s.charAt(j);
            if (c == '\\') { j += 2; continue; }
            if (c == '"') return j + 1;
            j++;
        }
        return j;
    }
}
