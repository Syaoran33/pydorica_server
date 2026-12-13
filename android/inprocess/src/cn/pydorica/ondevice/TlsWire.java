package cn.pydorica.ondevice;

import java.io.File;

























public final class TlsWire {

    public static void main(String[] args) throws Exception {
        if (args.length != 8) {
            System.err.println("用法: java TlsWire <pem目录> <relay目录> <p_login.json> <state.json> "
                    + "<endpoints.tsv> <headers.tsv> <probe.py> <shared.tsv>");
            System.exit(2);
        }
        File pemDir = new File(args[0]);
        pemDir.mkdirs();
        Wire.load(argsFrom(args));
        Wire.serveTls(0, Keys.issue(Wire.blobs, pemDir));
    }

    
    static String[] argsFrom(String[] a) {
        String[] out = new String[8];
        out[0] = "0";                            
        for (int i = 1; i <= 7; i++) out[i] = a[i];
        return out;
    }
}
