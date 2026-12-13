package cn.pydorica.ondevice;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;






























public final class ServerListX {

    static final String PATH = "/p/player_server_list";
    private static final String REGION = "china";

    private static List<Object> all;      

    private ServerListX() { }

    static void inject(List<Object> rows) { all = rows; }

    static boolean ready() { return all != null; }

    
    static final class Out {
        final String body;
        final String why;

        Out(String body, String why) {
            this.body = body;
            this.why = why;
        }
    }

    private static final String[] NEED = {"oid", "zone", "avatarId", "level", "createdAt"};

    

    private static Map<String, Object> cells(St st, StringBuilder missing) {
        Map<String, Object> got = new LinkedHashMap<String, Object>();
        for (String k : NEED) {
            Object v = st.table(k);
            if (v == null) {
                if (missing.length() > 0) missing.append('/');
                missing.append(k);
            } else {
                got.put(k, v);
            }
        }
        return missing.length() == 0 ? got : null;
    }

    
    static Out derive(St st, String plain) {
        if (all == null) return new Out(plain, "ServerList 那张表没注进来");
        List<Map<String, Object>> rows = new ArrayList<Map<String, Object>>();
        for (Object o : all) {
            Map<String, Object> r = St.obj(o);
            if (REGION.equals(St.s(r.get("region")))) rows.add(r);
        }
        if (rows.isEmpty()) {
            return new Out(plain, "gamedata 的 ServerList 里没有 region=" + REGION + " 的行");
        }
        StringBuilder miss = new StringBuilder();
        Map<String, Object> cells = cells(st, miss);
        if (cells == null) return new Out(plain, "状态里缺那一格 " + miss);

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
        if (!data.containsKey("recommendServerId")) {
            return new Out(plain, "底本没有 recommendServerId 那一格（它没有本地出处，不能凭空发）");
        }
        Object listObj = data.get("serverList");
        if (!(listObj instanceof Map)) {
            return new Out(plain, "底本不是 {data:{oid,recommendServerId,serverList}} 那一族");
        }
        Map<String, Object> archived = St.obj(listObj);
        List<String> byIndex = new ArrayList<String>(archived.keySet());
        Collections.sort(byIndex, new Comparator<String>() {
            public int compare(String a, String b) {
                return Long.valueOf(a).compareTo(Long.valueOf(b));
            }
        });

        List<String> want = new ArrayList<String>();
        for (Map<String, Object> r : rows) want.add(St.s(r.get("id")));
        List<String> got = new ArrayList<String>();
        for (String k : byIndex) got.add(St.s(St.obj(archived.get(k)).get("id")));
        if (!want.equals(got)) {
            return new Out(plain, "id 序列对不上（表里 " + want.size() + " 行，底本 " + got.size() + " 行）");
        }

        String zone = St.s(cells.get("zone"));
        Map<String, Object> built = new LinkedHashMap<String, Object>();
        for (int i = 0; i < rows.size(); i++) {
            Map<String, Object> r = rows.get(i);
            Map<String, Object> base = St.obj(archived.get(byIndex.get(i)));
            Map<String, Object> profile = St.obj(base.get("playerProfile"));
            boolean hasName = !St.s(profile.get("name")).isEmpty();
            Map<String, Object> row = new LinkedHashMap<String, Object>();
            row.put("id", r.get("id"));
            row.put("order", r.get("order"));
            row.put("localizationKeyName", r.get("localizationKeyName"));
            if (St.s(r.get("id")).equals(zone) && hasName) {
                
                Map<String, Object> merged = new LinkedHashMap<String, Object>(profile);
                merged.put("avatarId", cells.get("avatarId"));
                merged.put("level", cells.get("level"));
                merged.put("createdAt", cells.get("createdAt"));
                Map<String, Object> ordered = new LinkedHashMap<String, Object>();
                for (String key : profile.keySet()) ordered.put(key, merged.get(key));
                row.put("playerProfile", ordered);
            } else if (hasName) {
                row.put("playerProfile", profile);        
            } else {
                
                
                Map<String, Object> empty = new LinkedHashMap<String, Object>();
                empty.put("name", "");
                empty.put("level", Long.valueOf(0));
                empty.put("avatarId", "");
                empty.put("updatedAt", Long.valueOf(0));
                empty.put("createdAt", Long.valueOf(0));
                row.put("playerProfile", empty);
            }
            built.put(String.valueOf(i), row);
        }

        
        Map<String, Object> list = new LinkedHashMap<String, Object>();
        for (String k : new TreeSet<String>(built.keySet())) list.put(k, built.get(k));

        Map<String, Object> out = new LinkedHashMap<String, Object>();
        out.put("oid", cells.get("oid"));
        out.put("recommendServerId", data.get("recommendServerId"));
        out.put("serverList", list);
        Map<String, Object> doc = new LinkedHashMap<String, Object>();
        doc.put("data", out);
        return new Out(Json.dump(doc), null);
    }
}
