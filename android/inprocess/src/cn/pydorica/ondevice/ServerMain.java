package cn.pydorica.ondevice;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.FileOutputStream;






























public final class ServerMain {

    public static void main(String[] args) throws Exception {
        if (args.length >= 3 && "--copy".equals(args[0])) {
            long n = copyTree(new File(args[1]), new File(args[2]));
            System.out.println("拷了 " + n + " 个文件到 " + args[2]);
            return;
        }
        if (args.length < 4 || !"--serve".equals(args[0])) {
            System.err.println("用法: java ServerMain --serve <端口|0> <dataDir> <pemDir> "
                    + "[固定时刻] [状态文件|=-] [record常量|=-]");
            System.exit(2);
        }
        int port = Integer.parseInt(args[1]);
        File data = new File(args[2]);
        File pem = new File(args[3]);
        pem.mkdirs();
        
        
        final boolean zip = !data.isDirectory();
        String[] load = new String[]{String.valueOf(port),
                zip ? args[2] : rel(data, "relay"),
                name(zip, data, "p_login.json"),
                name(zip, data, "state.json"),
                name(zip, data, "endpoints.tsv"), name(zip, data, "headers.tsv"),
                name(zip, data, "aes.key"), name(zip, data, "shared.tsv"),
                
                
                
                
                args.length > 4 && !"-".equals(args[4]) ? args[4] : "-",
                zip ? "rows" : rel(data, "rows"),
                args.length > 5 && !"-".equals(args[5]) ? args[5] : "-",
                
                
                
                args.length > 6 && !"-".equals(args[6]) ? args[6] : "-"};
        Wire.load(load);
        
        Wire.serveLoopback(port, Keys.issue(Wire.blobs, pem));
    }

    
    static String name(boolean zip, File data, String n) {
        return zip ? n : rel(data, n);
    }

    static String rel(File dir, String name) {
        return new File(dir, name).getAbsolutePath();
    }

    
    static long copyTree(File from, File to) throws IOException {
        long n = 0;
        File[] kids = from.listFiles();
        if (kids == null) throw new IOException("读不到 " + from);
        if (!to.isDirectory() && !to.mkdirs()) throw new IOException("建不出 " + to);
        for (File k : kids) {
            if (k.isDirectory()) {
                n += copyTree(k, new File(to, k.getName()));
                continue;
            }
            InputStream in = new java.io.FileInputStream(k);
            OutputStream out = new FileOutputStream(new File(to, k.getName()));
            try {
                byte[] buf = new byte[65536];
                int r;
                while ((r = in.read(buf)) > 0) out.write(buf, 0, r);
            } finally {
                in.close();
                out.close();
            }
            n++;
        }
        return n;
    }
}
