package cn.pydorica.ondevice;

import java.io.File;
import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Collections;
import java.util.List;






















public final class Replay {

    private static final int LIMIT = 113;

    private Replay() { }

    static final class Entry {
        final double mtime;
        final String name;
        final String key;
        final int status;

        Entry(double mtime, String name, String key, int status) {
            this.mtime = mtime; this.name = name; this.key = key; this.status = status;
        }

        
        int compareTo(Entry o) {
            if (mtime != o.mtime) return mtime < o.mtime ? -1 : 1;
            int c = name.compareTo(o.name);
            if (c != 0) return c;
            c = key.compareTo(o.key);
            if (c != 0) return c;
            return status - o.status;
        }
    }

    public static void main(String[] args) throws IOException {
        if (args.length != 2) {
            System.err.println("用法: java Replay <relay目录> <cases文件>");
            System.exit(2);
        }
        File dir = new File(args[0]);
        List<Entry> index = scan(dir);
        for (String line : Files.readAllLines(new File(args[1]).toPath(), Charset.forName("UTF-8"))) {
            if (line.trim().isEmpty()) continue;
            String[] parts = line.split("\t", 2);
            String host = parts[0];
            String path = parts.length > 1 ? parts[1] : "";
            Entry hit = find(index, base(host, path));
            if (hit == null) {
                System.out.println(path + "\t-\t-\t-\t-\t-1\t-");
                continue;
            }
            byte[] resp = Files.readAllBytes(new File(dir, hit.name).toPath());
            String stem = hit.name.substring(0, hit.name.length() - ".resp".length());
            File plainFile = new File(dir, stem + ".plain");
            if (plainFile.isFile()) {
                byte[] plain = Files.readAllBytes(plainFile.toPath());
                System.out.println(path + "\t" + stem + "\t" + hit.status + "\t" + resp.length
                        + "\t" + sha256(resp) + "\t" + plain.length + "\t" + sha256(plain));
            } else {
                System.out.println(path + "\t" + stem + "\t" + hit.status + "\t" + resp.length
                        + "\t" + sha256(resp) + "\t-1\t-");
            }
        }
    }

    static String base(String host, String path) {
        int q = path.indexOf('?');
        String joined = host + (q < 0 ? path : path.substring(0, q));
        String key = joined.replace('/', '~');
        return key.length() > LIMIT ? key.substring(0, LIMIT) : key;
    }

    static List<Entry> scan(File dir) {
        List<Entry> out = new ArrayList<Entry>();
        File[] files = dir.listFiles();
        if (files == null) return out;
        for (int i = 0; i < files.length; i++) {
            Entry e = entryOf(files[i].getName(), files[i].lastModified() / 1000.0);
            if (e != null) out.add(e);
        }
        return out;
    }

    



    static List<Entry> scan(Blobs blobs) throws java.io.IOException {
        List<Entry> out = new ArrayList<Entry>();
        if (!blobs.isZip()) return scan(blobs.relayDir());
        if (!blobs.hasIndex()) {
            throw new java.io.IOException("zip 里没有 " + Blobs.INDEX
                    + "：`pack_assets.py --zip` 必须把它写进去，否则同秒两份的先后只能靠 2 秒粒度的 DOS 时间猜");
        }
        for (String line : blobs.indexText().split("\n")) {
            int tab = line.indexOf('\t');
            if (tab < 0) continue;
            Entry e = entryOf(line.substring(0, tab), Double.parseDouble(line.substring(tab + 1).trim()));
            if (e != null) out.add(e);
        }
        return out;
    }

    
    static Entry entryOf(String name, double mtime) {
        int tilde = name.lastIndexOf('~');
        if (tilde < 0 || !name.endsWith(".resp")) return null;
        String code = name.substring(tilde + 1, name.length() - ".resp".length());
        if (code.length() != 3 || code.charAt(0) != '2'
                || !Character.isDigit(code.charAt(1)) || !Character.isDigit(code.charAt(2))) {
            return null;
        }
        if (name.length() < 8) return null;
        return new Entry(mtime, name, name.substring(7, tilde), Integer.parseInt(code));
    }

    
    static boolean queryHit(String base, String key) {
        if (!key.startsWith(base + "_")) return false;
        return key.substring(base.length() + 1).indexOf('=') >= 0;
    }

    static Entry find(List<Entry> index, String base) {
        Entry best = null;
        for (Entry e : index) {
            if (!e.key.equals(base) && !queryHit(base, e.key)) continue;
            if (best == null || e.compareTo(best) > 0) best = e;
        }
        return best;
    }

    







    static List<Entry> plains(List<Entry> index, final String base) {
        List<Entry> hits = new ArrayList<Entry>();
        for (Entry e : index) {
            if (e.key.equals(base) || queryHit(base, e.key)) hits.add(e);
        }
        Collections.sort(hits, new Comparator<Entry>() {
            public int compare(Entry a, Entry b) {
                if (a.mtime != b.mtime) return a.mtime > b.mtime ? -1 : 1;   
                return 0;                                                    
            }
        });
        return hits;
    }

    static String sha256(byte[] data) {
        try {
            byte[] d = MessageDigest.getInstance("SHA-256").digest(data);
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < d.length; i++) {
                sb.append(Character.forDigit((d[i] >> 4) & 0xF, 16))
                  .append(Character.forDigit(d[i] & 0xF, 16));
            }
            return sb.toString();
        } catch (Exception ex) {
            throw new RuntimeException(ex);
        }
    }
}
