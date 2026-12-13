package cn.pydorica.route;

import android.util.Log;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;

















final class Relay {
    static final String TAG = "PydoricaRoute";
    private static final java.util.concurrent.atomic.AtomicInteger conns =
            new java.util.concurrent.atomic.AtomicInteger();

    
    static int connCount() {
        return conns.get();
    }

    
    static volatile String targetHost = "";

    




    static final int DEFAULT_TARGET_PORT = 443;
    static volatile int targetPort = DEFAULT_TARGET_PORT;

    private Relay() {
    }

    
    static void start(final int localPort) {
        Thread t = new Thread(new Runnable() {
            @Override
            public void run() {
                try (ServerSocket ss = new ServerSocket()) {
                    ss.setReuseAddress(true);
                    ss.bind(new InetSocketAddress("127.0.0.1", localPort));
                    Log.i(TAG, "中继已监听 127.0.0.1:" + localPort + " → " + targetHost + ":" + targetPort
                            + "（目标端口可以后改，每条新连接现读一次）");
                    while (true) {
                        final Socket peer = ss.accept();
                        
                        
                        Log.i(TAG, "中继接到第 " + conns.incrementAndGet() + " 条 127.0.0.1:" + localPort
                                + " ← " + peer.getInetAddress().getHostAddress());
                        Thread w = new Thread(new Runnable() {
                            @Override
                            public void run() {
                                pipe(peer, targetHost, targetPort);
                            }
                        }, "relay-" + localPort);
                        w.setDaemon(true);
                        w.start();
                    }
                } catch (IOException e) {
                    Log.e(TAG, "127.0.0.1:" + localPort + " 绑定/监听失败：" + e.getMessage(), e);
                }
            }
        }, "relay-accept-" + localPort);
        t.setDaemon(true);
        t.start();
    }

    
















    private static void pipe(final Socket from, String host, int port) {
        Socket to = null;
        try {
            to = new Socket();
            to.connect(new InetSocketAddress(host, port), 8000);
            
            to.setSoTimeout(30_000);
            final InputStream in = from.getInputStream();        
            final OutputStream fwd = to.getOutputStream();
            final InputStream back = to.getInputStream();        
            final OutputStream out = from.getOutputStream();
            final Socket target = to;
            Thread up = new Thread(new Runnable() {
                @Override
                public void run() {
                    copy(in, fwd);
                    try {
                        target.shutdownOutput();     
                    } catch (IOException ignored) {
                    }
                }
            }, "relay-up");
            up.setDaemon(true);
            up.start();
            copy(back, out);
            closeClient(from);               
            quietClose(target);
            up.join(200);
        } catch (IOException e) {
            Log.e(TAG, "中继到 " + host + ":" + port + " 断了：" + e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } finally {
            closeClient(from);
            quietClose(to);
        }
    }

    private static void copy(InputStream a, OutputStream b) {
        byte[] buf = new byte[32 * 1024];
        try {
            int n;
            while ((n = a.read(buf)) > 0) {
                b.write(buf, 0, n);
                b.flush();
            }
        } catch (IOException ignored) {
        }
    }

    private static void quietClose(Socket s) {
        try {
            s.close();
        } catch (IOException ignored) {
        }
    }

    










    private static void closeClient(Socket s) {
        try {
            InputStream in = s.getInputStream();
            byte[] tmp = new byte[4096];
            while (in.available() > 0 && in.read(tmp) <= 0) {
                break;
            }
        } catch (IOException ignored) {
        }
        quietClose(s);
    }
}
