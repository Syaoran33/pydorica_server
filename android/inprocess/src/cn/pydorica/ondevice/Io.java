package cn.pydorica.ondevice;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;












public final class Io {

    private Io() { }

    
    public static byte[] readAll(File f) throws IOException {
        InputStream in = new FileInputStream(f);
        try {
            ByteArrayOutputStream buf = new ByteArrayOutputStream((int) Math.max(f.length(), 1 << 12));
            byte[] chunk = new byte[1 << 16];
            int n;
            while ((n = in.read(chunk)) != -1) {
                buf.write(chunk, 0, n);
            }
            return buf.toByteArray();
        } finally {
            in.close();
        }
    }

    public static byte[] readAll(String path) throws IOException {
        return readAll(new File(path));
    }

    
    public static void writeAll(File f, byte[] data) throws IOException {
        FileOutputStream out = new FileOutputStream(f);
        try {
            out.write(data);
            out.flush();
        } finally {
            out.close();
        }
    }

    












    public static void moveOver(File from, File to) throws IOException {
        if (to.exists() && !to.delete()) {
            throw new IOException("换名之前删不掉旧的那份（这台机不该由我们来写状态）：" + to);
        }
        if (!from.renameTo(to)) {
            throw new IOException("换名失败（同目录 rename 应当既原子又覆盖）：" + from + " → " + to);
        }
    }
}
