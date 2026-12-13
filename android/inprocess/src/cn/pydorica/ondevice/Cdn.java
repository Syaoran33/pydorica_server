package cn.pydorica.ondevice;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
















final class Cdn {

    static final Set<String> hosts = new LinkedHashSet<String>();
    
    static final Map<String, Entry> table = new LinkedHashMap<String, Entry>();
    






    static String assetDir = "";

    static final class Entry {
        final String file;
        final Map<String, String> headers;

        Entry(String file, Map<String, String> headers) {
            this.file = file; this.headers = headers;
        }
    }

    
    static void load(Blobs blobs) throws IOException {
        hosts.clear();
        table.clear();
        assetDir = "";
        if (blobs.has("asset-dir.txt")) {
            String d = trim(blobs.textOf("asset-dir.txt"));
            if (!d.isEmpty()) assetDir = d;      
        }
        if (!blobs.has("cdn-hosts.txt") || !blobs.has("cdn.tsv")) return;
        for (String line : blobs.textOf("cdn-hosts.txt").split("\n")) {
            String s = trim(line);
            if (!s.isEmpty()) hosts.add(s);
        }
        for (String line : Rows.rows(blobs, "cdn.tsv")) {
            String[] f = line.split("\t", 5);
            Map<String, String> h = new LinkedHashMap<String, String>();
            for (String kv : f[4].split(";")) {
                int c = kv.indexOf('=');
                if (c > 0) h.put(kv.substring(0, c), kv.substring(c + 1));
            }
            table.put(f[0] + "|" + f[1] + "|" + f[2], new Entry(f[3], h));
        }
    }

    static boolean isCdn(String host) { return hosts.contains(host); }

    
    static String[] shapeOf(String path) {
        List<String> parts = new ArrayList<String>();
        for (String p : path.split("/")) {
            if (!p.isEmpty()) parts.add(p);
        }
        if (parts.isEmpty()) return null;
        int n = parts.size();
        String ds = parts.get(0);
        if (n == 4 && "client_latest".equals(parts.get(1)) && "latest".equals(parts.get(3))) {
            return new String[]{"latest", ds};
        }
        if (n == 5 && "client_gamedata".equals(parts.get(1)) && "gamedata".equals(parts.get(4))) {
            return new String[]{"gamedata", ds};
        }
        
        if (n >= 4 && "client_assets".equals(parts.get(1))) {
            return new String[]{"asset", parts.get(n - 1)};
        }
        return null;
    }

    
    static Wire.Response serve(String path, String acceptEncoding) throws IOException {
        String[] sh = shapeOf(path);
        if (sh == null) return null;
        String enc = acceptEncoding != null && acceptEncoding.indexOf("gzip") >= 0 ? "gzip" : "identity";
        
        
        String key = "asset".equals(sh[0])
                ? "asset|" + sh[1] + "|identity"                  
                : sh[1] + "|" + sh[0] + "|" + enc;
        Entry e = table.get(key);
        if (e == null && "gzip".equals(enc) && !"asset".equals(sh[0])) {
            
            
            
            
            
            
            
            e = table.get(sh[1] + "|" + sh[0] + "|identity");
            if (e != null) {
                enc = "identity";
            }
        }
        if (e == null && "asset".equals(sh[0]) && !assetDir.isEmpty()) {
            
            
            String name = sh[1];
            if (name.indexOf('/') < 0 && name.indexOf('\\') < 0 && !name.contains("..")) {
                byte[] ext = readFile(new java.io.File(assetDir, name));
                if (ext != null) {
                    Map<String, String> h = new LinkedHashMap<String, String>();
                    h.put("Content-Type", "application/octet-stream");
                    return new Wire.Response(200, ext, h, false, "<cdn 外部 " + name + ">");
                }
            }
        }
        if (e == null) {
            
            return null;
        }
        byte[] body = Wire.blobs.bytesOf("cdn/" + e.file);
        if (body == null) return null;
        return new Wire.Response(200, body, new LinkedHashMap<String, String>(e.headers), false,
                "<cdn " + sh[1] + "/" + sh[0] + "/" + enc + " " + e.file + ">");
    }

    







    private static byte[] readFile(java.io.File f) {
        long len = f.length();
        if (!f.isFile() || len <= 0 || len > Integer.MAX_VALUE - 8) return null;
        java.io.InputStream in = null;
        try {
            in = new java.io.FileInputStream(f);
            byte[] buf = new byte[(int) len];
            int off = 0;
            while (off < buf.length) {
                int n = in.read(buf, off, buf.length - off);
                if (n <= 0) return null;
                off += n;
            }
            return buf;
        } catch (IOException e) {
            return null;
        } catch (OutOfMemoryError e) {
            return null;                 
        } finally {
            if (in != null) try { in.close(); } catch (IOException ignored) { }
        }
    }

    private static String trim(String s) {        int a = 0, b = s.length();
        while (a < b && Character.isWhitespace(s.charAt(a))) a++;
        while (b > a && Character.isWhitespace(s.charAt(b - 1))) b--;
        return s.substring(a, b);
    }

    private Cdn() { }
}
