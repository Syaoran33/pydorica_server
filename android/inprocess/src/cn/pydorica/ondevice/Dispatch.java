package cn.pydorica.ondevice;

import java.io.File;
import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

















public final class Dispatch {

    private Dispatch() { }

    public static void main(String[] args) throws IOException {
        if (args.length != 2) {
            System.err.println("用法: java Dispatch <relay目录> <cases文件>");
            System.exit(2);
        }
        File dir = new File(args[0]);
        List<Replay.Entry> index = Replay.scan(dir);
        for (String line : Files.readAllLines(new File(args[1]).toPath(), Charset.forName("UTF-8"))) {
            if (line.trim().isEmpty()) continue;
            String[] f = line.split("\t", 3);
            String host = f[0], path = f[1], kind = f.length > 2 ? f[2] : "envelope";
            Replay.Entry hit = Replay.find(index, Replay.base(host, path));
            if (hit == null) {
                System.out.println(path + "\t" + kind + "\t-\t-\t-\t-\t-");
                continue;
            }
            String stem = hit.name.substring(0, hit.name.length() - ".resp".length());
            if ("plain".equals(kind)) {
                byte[] body = Files.readAllBytes(new File(dir, hit.name).toPath());
                System.out.println(path + "\tplain\t" + body.length + "\t" + Replay.sha256(body)
                        + "\t" + body.length + "\t" + hit.status + "\t" + stem);
                continue;
            }
            File plainFile = new File(dir, stem + ".plain");
            if (!plainFile.isFile()) {
                System.out.println(path + "\tenvelope\t-\t-\t-\t" + hit.status + "\t" + stem);
                continue;
            }
            byte[] plain = Files.readAllBytes(plainFile.toPath());
            System.out.println(path + "\tenvelope\t" + plain.length + "\t" + Replay.sha256(plain)
                    + "\t" + sealedLength(plain.length) + "\t" + hit.status + "\t" + stem);
        }
    }

    
    static int sealedLength(int plainBytes) {
        int pad = 16 - plainBytes % 16;
        int packed = 16 + plainBytes + pad;
        int b64 = 4 * ((packed + 2) / 3);
        return 9 + b64 + 2;        
    }

    
    static List<String> kinds() {
        List<String> out = new ArrayList<String>();
        out.add("envelope");
        out.add("plain");
        return out;
    }
}
