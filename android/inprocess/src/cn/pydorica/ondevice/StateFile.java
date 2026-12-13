package cn.pydorica.ondevice;

import java.io.File;
import java.io.IOException;
import java.nio.charset.Charset;
import java.util.LinkedHashMap;
import java.util.Map;



















final class StateFile {

    private static final Charset UTF8 = Charset.forName("UTF-8");

    private final File path;
    private final File tmp;

    StateFile(File path) {
        this.path = path;
        this.tmp = new File(path.getParentFile(), path.getName() + ".tmp");
    }

    File path() { return path; }

    boolean exists() { return path.isFile(); }

    
    Map<String, Object> load() throws IOException {
        if (!path.isFile()) return new LinkedHashMap<String, Object>();
        return St.obj(Json.parse(new String(Io.readAll(path), UTF8)));
    }

    
    synchronized void save(Map<String, Object> doc) throws IOException {
        File parent = path.getParentFile();
        if (parent != null && !parent.isDirectory() && !parent.mkdirs()) {
            throw new IOException("建不出状态文件那个目录：" + parent);
        }
        
        
        
        
        
        Io.writeAll(tmp, Json.dumpFile(doc).getBytes(UTF8));
        Io.moveOver(tmp, path);
    }

    

    











    synchronized void putLoginMany(Map<String, Object> values, Map<String, Object> blocks)
            throws IOException {
        Map<String, Object> doc = load();
        block(doc, "login").putAll(values);
        if (blocks != null) {
            for (Map.Entry<String, Object> e : blocks.entrySet()) {
                if (e.getValue() instanceof Map) {
                    block(doc, e.getKey()).putAll(St.obj(e.getValue()));
                } else {
                    doc.put(e.getKey(), e.getValue());
                }
            }
        }
        save(doc);
    }

    
    static String diff(File want, File got) throws IOException {
        byte[] a = Io.readAll(want);
        byte[] b = Io.readAll(got);
        if (java.util.Arrays.equals(a, b)) return null;
        int i = 0;
        while (i < a.length && i < b.length && a[i] == b[i]) i++;
        return "长度 期望 " + a.length + " 实得 " + b.length + "，第一个不同字节在第 " + i
                + "\n    期望 …" + slice(a, i) + "\n    实得 …" + slice(b, i);
    }

    private static String slice(byte[] b, int at) {
        int lo = Math.max(0, at - 60);
        return new String(b, lo, Math.min(b.length - lo, 120), UTF8);
    }

    
    @SuppressWarnings("unchecked")
    private static Map<String, Object> block(Map<String, Object> doc, String name) {
        Object have = doc.get(name);
        if (have instanceof Map) return (Map<String, Object>) have;
        Map<String, Object> fresh = new LinkedHashMap<String, Object>();
        doc.put(name, fresh);
        return fresh;
    }
}
