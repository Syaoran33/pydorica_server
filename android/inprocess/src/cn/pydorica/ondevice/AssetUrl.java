package cn.pydorica.ondevice;

import java.io.IOException;
















final class AssetUrl {

    static String from = "";
    static String to = "";

    
    static void load(Blobs blobs) throws IOException {
        from = "";
        to = "";
        if (!blobs.has("asset-url.txt")) return;
        String[] lines = blobs.textOf("asset-url.txt").split("\n");
        if (lines.length >= 2) {
            from = lines[0].trim();
            to = lines[1].trim();
        }
    }

    static boolean on() {
        return !from.isEmpty() && !to.isEmpty();
    }

    
    static int hits(String s) {
        if (!on() || s == null) return 0;
        int n = 0;
        int i = s.indexOf(from);
        while (i >= 0) {
            n++;
            i = s.indexOf(from, i + from.length());
        }
        return n;
    }

    
    static String rewrite(String s) {
        if (!on() || s == null || s.indexOf(from) < 0) return s;
        return s.replace(from, to);
    }
}
