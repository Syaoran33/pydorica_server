package cn.pydorica.ondevice;

import java.io.File;
















public final class Boot {

    




    public static final int PORT = 18443;

    private static volatile boolean started;

    
    public static void start(android.content.Context ctx) {
        if (started) return;                 
        started = true;
        final String apk = ctx.getApplicationInfo().sourceDir;
        final File pem = new File(ctx.getFilesDir(), "srv-pem");
        
        final File state = new File(ctx.getFilesDir(), "srv-state/state.json");
        Thread t = new Thread("pydorica-server") {
            @Override public void run() {
                long t0 = System.currentTimeMillis();
                try {
                    android.util.Log.i("pydorica-server", "起服开始 apk=" + apk);
                    
                    
                    Wire.sink = new Wire.Sink() {
                        public void say(String line) {
                            android.util.Log.i("pydorica-server", line);
                            if (line.startsWith("PORT ")) {
                                android.util.Log.i("pydorica-server", "起服完成，用时 "
                                        + (System.currentTimeMillis() - t0) + " ms");
                            }
                        }
                    };
                    pem.mkdirs();
                    
                    Wire.load(loadVector(apk, state.getAbsolutePath()));
                    
                    int port = PORT;
                    if (Wire.blobs.has("port.txt")) {
                        port = Integer.parseInt(Wire.blobs.textOf("port.txt").trim());
                    }
                    
                    
                    
                    
                    Wire.serveLoopback(port, Keys.issue(Wire.blobs, pem));
                    android.util.Log.i("pydorica-server", "起服结束（accept 循环返回了），从起到停跑了 "
                            + (System.currentTimeMillis() - t0) + " ms");
                } catch (Throwable e) {
                    
                    
                    android.util.Log.e("pydorica-server", "起服失败", e);
                }
            }
        };
        t.setDaemon(true);
        t.start();
    }

    







    static String[] loadVector(String apk, String statePath) {
        return new String[]{String.valueOf(PORT), apk,
                "p_login.json", "state.json", "endpoints.tsv", "headers.tsv", "aes.key", "shared.tsv",
                "-",        
                "rows",     
                statePath};
    }

    private Boot() { }
}
