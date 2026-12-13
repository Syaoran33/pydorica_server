package cn.pydorica.ondevice;

import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;














public final class St {

    private final Map<String, Object> doc;          
    private final Map<String, Object> full;         
    private final Map<String, Object> overlay;      
    private final StateFile file;                   
    private boolean hashed;             
    private final Map<String, Object> pending = new LinkedHashMap<String, Object>();
    private final Map<String, Object> pendingBlocks = new LinkedHashMap<String, Object>();

    public St(String loginDocPath, Map<String, Object> stateJson) throws IOException {
        this((Map<String, Object>) cast(Json.parse(
                new String(Files.readAllBytes(Paths.get(loginDocPath)), Charset.forName("UTF-8")))),
                stateJson);
    }

    
    public St(Map<String, Object> parsedDoc, Map<String, Object> stateJson) {
        this(parsedDoc, stateJson, null);
    }

    public St(Map<String, Object> parsedDoc, Map<String, Object> stateJson, StateFile file) {
        this.doc = parsedDoc;
        this.file = file;
        this.full = stateJson == null
                ? new LinkedHashMap<String, Object>()
                : stateJson;
        Object login = this.full.get("login");
        this.overlay = login instanceof Map
                ? (Map<String, Object>) cast(login)
                : new LinkedHashMap<String, Object>();
        
        
        
        
        this.hashed = login instanceof Map;
    }

    
    public Object block(String name) { return full.get(name); }

    
    public Object loadDonate() {
        Object d = full.get("donate");
        return d instanceof Map ? d : new LinkedHashMap<String, Object>();
    }

    @SuppressWarnings("unchecked")
    private static Object cast(Object o) { return o; }

    
    @SuppressWarnings("unchecked")
    public Object table(String name) {
        if (overlay.containsKey(name)) return overlay.get(name);
        Map<String, Object> data = (Map<String, Object>) doc.get("data");
        return data == null ? null : data.get(name);
    }

    @SuppressWarnings("unchecked")
    public Map<String, Object> map(String name) {
        Object v = table(name);
        return v instanceof Map ? (Map<String, Object>) v : new LinkedHashMap<String, Object>();
    }

    public long num(String name, long fallback) {
        Object v = table(name);
        return v instanceof Long ? ((Long) v).longValue()
                : (v instanceof Double ? ((Double) v).longValue() : fallback);
    }

    public void put(String name, Object value) {
        if (!hashed) { full.put("login", overlay); hashed = true; }   
        overlay.put(name, value);
        pending.put(name, value);       
    }

    
    public Map<String, Object> pendingBlocks() { return pendingBlocks; }

    







    public void putBlock(String name, Map<String, Object> values) {
        @SuppressWarnings("unchecked")
        Map<String, Object> staged = (Map<String, Object>) pendingBlocks.get(name);
        if (staged == null) {
            staged = new LinkedHashMap<String, Object>();
            pendingBlocks.put(name, staged);
        }
        staged.putAll(values);
        Object inFull = full.get(name);
        if (inFull instanceof Map) {
            @SuppressWarnings("unchecked")
            Map<String, Object> m = (Map<String, Object>) inFull;
            m.putAll(values);
        } else {
            full.put(name, new LinkedHashMap<String, Object>(values));
        }
    }

    







    public void flush() throws IOException {
        if (file == null || (pending.isEmpty() && pendingBlocks.isEmpty())) return;
        file.putLoginMany(new LinkedHashMap<String, Object>(pending),
                new LinkedHashMap<String, Object>(pendingBlocks));
        pending.clear();
        pendingBlocks.clear();
    }

    public Map<String, Object> overlay() { return overlay; }

    
    public Map<String, Object> full() { return full; }

    
    @SuppressWarnings("unchecked")
    public static Object copy(Object v) {
        if (v instanceof Map) {
            Map<String, Object> out = new LinkedHashMap<String, Object>();
            for (Map.Entry<String, Object> e : ((Map<String, Object>) v).entrySet()) {
                out.put(e.getKey(), copy(e.getValue()));
            }
            return out;
        }
        if (v instanceof List) {
            List<Object> out = new ArrayList<Object>();
            for (Object x : (List<Object>) v) out.add(copy(x));
            return out;
        }
        return v;
    }

    @SuppressWarnings("unchecked")
    public static Map<String, Object> obj(Object v) { return (Map<String, Object>) v; }

    @SuppressWarnings("unchecked")
    public static List<Object> arr(Object v) { return (List<Object>) v; }

    public static long l(Object v) {
        if (v instanceof Long) return ((Long) v).longValue();
        if (v instanceof Integer) return ((Integer) v).intValue();
        if (v instanceof Double) return ((Double) v).longValue();
        throw new IllegalArgumentException("这一格不是整数：" + v);
    }

    public static String s(Object v) { return v == null ? "" : String.valueOf(v); }
}
