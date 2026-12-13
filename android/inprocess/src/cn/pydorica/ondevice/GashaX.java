package cn.pydorica.ondevice;

import java.nio.charset.Charset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;












final class GashaX {

    static final String PATH = "/p/gashapons/detail";
    





    private static final String SUFFIX = "~p~gashapons~detail~200.resp";
    private static final Charset UTF8 = Charset.forName("UTF-8");

    
    static final Map<String, String> table = new LinkedHashMap<String, String>();

    

    private static byte[] key;

    static void load(Blobs blobs, List<Replay.Entry> index, byte[] k) throws Exception {
        table.clear();
        key = k;
        for (Replay.Entry e : index) {
            if (!e.name.endsWith(SUFFIX)) continue;
            String stem = e.name.substring(0, e.name.length() - ".resp".length());
            
            byte[] raw = blobs.relayBytes(stem.substring(0, stem.lastIndexOf('~')) + "~req");
            if (raw == null) continue;
            String pid = packId(raw, key);
            if (pid == null || table.containsKey(pid)) continue;
            table.put(pid, stem);
        }
    }

    
    static String packId(byte[] raw, byte[] key) {
        if (raw == null || raw.length == 0) return null;
        try {
            byte[] plain = EnvelopeX.unseal(key, raw);
            if (plain == null) return null;
            Object doc = Json.parse(new String(plain, UTF8));
            if (!(doc instanceof Map)) return null;
            Object v = ((Map<?, ?>) doc).get("packId");
            return v == null ? null : String.valueOf(v);
        } catch (Exception e) {
            return null;                 
        }
    }

    






    static String[] pickFor(byte[] body) {
        String pid = packId(body, key);
        if (pid == null) return null;
        String stem = table.get(pid);
        if (stem != null) return new String[]{stem, pid};
        String src = GashaPool.alias(pid);
        if (src == null) return null;
        stem = table.get(src);
        return stem == null ? null : new String[]{stem, pid + "→" + src};
    }
}
