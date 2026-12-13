package cn.pydorica.ondevice;

import java.io.IOException;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.List;









public final class Rows {

    private Rows() { }

    static String read(String p) throws IOException {
        
        
        
        return new String(Io.readAll(p), Charset.forName("UTF-8"));
    }

    static List<String> rows(String path) throws IOException {
        return split(read(path));
    }

    
    static List<String> rows(Blobs blobs, String name) throws IOException {
        return split(blobs.textOf(name));
    }

    private static List<String> split(String text) {
        List<String> out = new ArrayList<String>();
        for (String line : text.split("\n")) {
            String s = line.endsWith("\r") ? line.substring(0, line.length() - 1) : line;
            if (!s.trim().isEmpty()) out.add(s);
        }
        return out;
    }
}
