package cn.pydorica.ondevice;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

















final class Blobs {

    
    static final String PREFIX = "assets/srv/";
    private static final Charset UTF8 = Charset.forName("UTF-8");

    private final File relayDir;        
    private final ZipFile zip;          

    static Blobs open(String bundleArg) throws IOException {
        File f = new File(bundleArg);
        if (f.isDirectory()) return new Blobs(f, null);
        if (f.isFile()) return new Blobs(null, new ZipFile(f));
        throw new IOException("数据那一头既不是目录也不是 zip：" + bundleArg);
    }

    private Blobs(File relayDir, ZipFile zip) {
        this.relayDir = relayDir;
        this.zip = zip;
    }

    boolean isZip() { return zip != null; }

    
    File relayDir() { return relayDir; }

    

    
    byte[] relayBytes(String name) throws IOException {
        if (zip != null) return entry(PREFIX + "relay/" + name);
        File f = new File(relayDir, name);
        if (!f.isFile()) return null;
        return slice(f);
    }

    
    boolean hasIndex() throws IOException { return zip != null && entry(PREFIX + INDEX) != null; }

    static final String INDEX = "relay-index.tsv";

    String indexText() throws IOException {
        byte[] b = entry(PREFIX + INDEX);
        if (b == null) throw new IOException("zip 里没有 " + PREFIX + INDEX
                + "（`pack_assets.py --zip` 才写这一份）");
        return new String(b, UTF8);
    }

    

    



    byte[] bytesOf(String arg) throws IOException {
        if (zip != null) return entry(PREFIX + arg);
        File f = new File(arg);
        if (f.isFile()) return slice(f);
        
        
        
        if (relayDir != null) {
            File up = new File(relayDir.getParentFile(), arg);
            if (up.isFile()) return slice(up);
        }
        return null;
    }

    String textOf(String arg) throws IOException {
        byte[] b = bytesOf(arg);
        if (b == null) throw new IOException("读不到：" + arg);
        return new String(b, UTF8);
    }

    boolean has(String arg) {
        try {
            return bytesOf(arg) != null;
        } catch (IOException e) {
            return false;
        }
    }

    

    private byte[] entry(String name) throws IOException {
        ZipEntry e = zip.getEntry(name);
        if (e == null) return null;
        InputStream in = zip.getInputStream(e);
        try {
            return drain(in);
        } finally {
            in.close();
        }
    }

    private static byte[] slice(File f) throws IOException {
        InputStream in = new java.io.FileInputStream(f);
        try {
            return drain(in);
        } finally {
            in.close();
        }
    }

    private static byte[] drain(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream(1 << 16);
        byte[] buf = new byte[1 << 16];
        for (int n; (n = in.read(buf)) > 0; ) out.write(buf, 0, n);
        return out.toByteArray();
    }

    
    List<String> relayNames() throws IOException {
        List<String> out = new ArrayList<String>();
        if (zip != null) {
            for (Enumeration<? extends ZipEntry> e = zip.entries(); e.hasMoreElements(); ) {
                String n = e.nextElement().getName();
                if (n.startsWith(PREFIX + "relay/") && n.endsWith(".resp")) {
                    out.add(n.substring((PREFIX + "relay/").length()));
                }
            }
            return out;
        }
        File[] files = relayDir.listFiles();
        if (files != null) {
            for (int i = 0; i < files.length; i++) out.add(files[i].getName());
        }
        return out;
    }
}
