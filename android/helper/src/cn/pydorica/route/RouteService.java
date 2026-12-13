package cn.pydorica.route;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.VpnService;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.os.Process;
import android.util.Log;
import android.widget.Toast;

import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.util.Arrays;
















public class RouteService extends VpnService {
    static final String TAG = "PydoricaRoute";
    static final String GAME = "com.ilongyuan.sdorica.longyuan";

    




    static final String[] NAMES = {
            "exp-dl.sdorica.dragonest.com", "exp460-sdorica.dragonest.com",
            "exp-sermo-sdorica.dragonest.com", "account.dragonest.com",
            "auth.thirdptf.dragonest.com", "exp-dl.sdorica.cn",
            "exp-dl.sdorica.private",
    };

    
    static volatile String serverIp = "";

    
    public static final String EXTRA_SERVER = "server";

    
    public static final String EXTRA_PORT = "port";

    




    static final String LOCAL = "127.0.0.1";

    




    static final boolean FORWARD_UNKNOWN = false;

    
    static final String UPSTREAM = "119.29.29.29";

    





    static final int RELAY_PORT = 18443;

    
    static final String DNS = "8.8.8.8";

    
    static volatile boolean tunnelUp;

    
    private static boolean hasExclusionRoute() {
        try {
            Builder.class.getMethod("addExclusionRoute", InetAddress.class);
            return true;
        } catch (NoSuchMethodException e) {
            return false;
        }
    }

    












    static final boolean FULL_CAPTURE = false;

    





















    static final int RELAY_GEN = 4;

    
    




    static boolean isLoopback(String host) {
        if (host == null) {
            return false;
        }
        String s = host.trim();
        return s.isEmpty() || "localhost".equalsIgnoreCase(s) || s.startsWith("127.");
    }

    private static int readPort(String extra, int pref) {
        if (extra != null && !extra.trim().isEmpty()) {
            try {
                int v = Integer.parseInt(extra.trim());
                if (v > 0 && v < 65536) {
                    return v;
                }
            } catch (NumberFormatException ignored) {
            }
        }
        return pref > 0 && pref < 65536 ? pref : Relay.DEFAULT_TARGET_PORT;
    }

    private ParcelFileDescriptor tun;
    private Thread reader;
    private volatile boolean running;
    private static volatile boolean relayStarted;
    
    private int tunUid = -1;

    
    private int gameUid() {
        try {
            return getPackageManager().getApplicationInfo(GAME, 0).uid;
        } catch (Exception e) {
            return -1;
        }
    }

    private final Handler ui = new Handler(Looper.getMainLooper());

    








    private final Runnable recheck = new Runnable() {
        @Override
        public void run() {
            int uid = gameUid();
            if (tun != null && uid != -1 && uid != tunUid) {
                Log.i(TAG, "游戏 uid " + tunUid + " → " + uid + "（重装会换 uid），重起隧道");
                running = false;
                closeQuietly(tun);
                tun = null;
                tunUid = -1;
                startService(new Intent(RouteService.this, RouteService.class));
            }
            ui.postDelayed(this, 20_000);
        }
    };

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        SharedPreferences sp = getSharedPreferences(MainActivity.PREFS, MODE_PRIVATE);
        String s = intent == null ? null : intent.getStringExtra(EXTRA_SERVER);
        if (s == null || s.trim().isEmpty()) {
            s = sp.getString(MainActivity.KEY_SERVER, null);
        }
        if (s != null && !s.trim().isEmpty()) {
            serverIp = s.trim();
            Relay.targetHost = serverIp;      
            Log.i(TAG, "改道目标 → " + serverIp);
        }
        int p = readPort(intent == null ? null : intent.getStringExtra(EXTRA_PORT),
                sp.getInt(MainActivity.KEY_PORT, Relay.DEFAULT_TARGET_PORT));
        Relay.targetPort = p;
        Log.i(TAG, "私服端口 → " + p);
        
        keepAlive();
        ui.removeCallbacks(recheck);
        ui.postDelayed(recheck, 20_000);
        
        
        
        
        
        
        
        
        if (!relayStarted && !isLoopback(serverIp)) {
            relayStarted = true;
            Relay.start(RELAY_PORT);
        } else if (isLoopback(serverIp)) {
            Log.i(TAG, "目标是环回 → 不起中继（口让给手机里那台服），只答 DNS");
        }
        int uid = gameUid();
        if (tun != null && uid != -1 && uid != tunUid) {
            
            
            
            Log.i(TAG, "游戏 uid " + tunUid + " → " + uid + "（卸载重装会换 uid），重起隧道让 uidrange 跟上");
            running = false;
            closeQuietly(tun);
            tun = null;
            tunUid = -1;
        }
        if (tun != null) {
            return START_STICKY;
        }
        if (serverIp.isEmpty()) {
            
            
            Log.e(TAG, "没填私服地址，只起了中继、不起隧道");
            toast("先填私服地址");
            return START_NOT_STICKY;
        }
        try {
            Builder b = new Builder()
                    .setSession("pydorica-route")
                    .addAddress("10.66.66.1", 32)
                    .addDnsServer(DNS);
            
            
            b.addAllowedApplication(GAME);
            
            
            
            
            
            
            
            
            
            if (FULL_CAPTURE && hasExclusionRoute()) {
                b.addRoute("0.0.0.0", 0).setBlocking(true);
                InetAddress srv = InetAddress.getByName(serverIp);
                Builder.class.getMethod("addExclusionRoute", InetAddress.class).invoke(b, srv);
                Log.i(TAG, "全捕获 + 排除 " + serverIp + "（它的 TCP 走 wlan0 直连）");
            } else {
                b.addRoute(DNS, 32).setBlocking(false);
                Log.i(TAG, "只捕获 DNS(" + DNS + ")，TCP 全部直连"
                        + (hasExclusionRoute() ? "（这台机有 addExclusionRoute，但 FULL_CAPTURE 默认关）"
                                               : "（这台机没有 addExclusionRoute）"));
            }
            ParcelFileDescriptor d = b.establish();
            if (d == null) {
                Log.e(TAG, "establish() 返回 null：没给 VPN 授权（测试可用 appops set TEST_MODE allow 跳过弹窗）");
                return START_NOT_STICKY;
            }
            tun = d;
            tunUid = uid;
            tunnelUp = true;
            running = true;
            reader = new Thread(this::loop, "tun-read");
            reader.setDaemon(true);
            reader.start();
            Log.i(TAG, "隧道已起：只包 " + GAME + "（uid " + tunUid + "），目标 " + serverIp);
            toast("route up");
        } catch (Exception e) {
            Log.e(TAG, "起隧道失败", e);
        }
        return START_STICKY;
    }

    



    private void keepAlive() {
        final String id = "route";
        Notification.Builder nb = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(this, id)
                : new Notification.Builder(this);
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            nm.createNotificationChannel(new NotificationChannel(id, "私服转发", NotificationManager.IMPORTANCE_LOW));
        }
        startForeground(1, nb.setSmallIcon(android.R.drawable.sym_def_app_icon)
                
                .setContentTitle(isLoopback(serverIp)
                        ? "pydorica 私服改道中（只答 DNS）" : "pydorica 私服转发中")
                .setContentText("目标 " + serverIp + ":" + Relay.targetPort
                        + "；停掉这个通知，游戏就连不上任何服务器")
                .setOngoing(true)
                .build());
    }

    @Override
    public void onDestroy() {
        running = false;
        tunnelUp = false;
        ui.removeCallbacks(recheck);
        closeQuietly(tun);
        tun = null;
        tunUid = -1;
    }

    private void loop() {
        byte[] buf = new byte[32767];
        try (FileInputStream in = new FileInputStream(tun.getFileDescriptor());
             FileOutputStream out = new FileOutputStream(tun.getFileDescriptor())) {
            while (running) {
                int n = in.read(buf);
                if (n <= 0) {
                    continue;
                }
                byte[] reply = handle(Arrays.copyOf(buf, n));
                if (reply != null) {
                    out.write(reply);
                    
                    
                    Log.i(TAG, "已写回 " + reply.length + " B（进来的包 " + n + " B）");
                }
            }
        } catch (IOException e) {
            Log.e(TAG, "隧道读结束（多半是 VPN 被关）", e);
        }
    }

    
    private byte[] handle(byte[] p) {
        if (p.length < 20 || (p[0] >> 4) != 4) {
            return null;
        }
        int ihl = (p[0] & 0x0f) * 4;
        int proto = p[9] & 0xff;
        byte[] src = Arrays.copyOfRange(p, 12, 16);
        byte[] dst = Arrays.copyOfRange(p, 16, 20);
        if (proto == 17 && p.length >= ihl + 16) {                       
            int sport = be16(p, ihl), dport = be16(p, ihl + 2);
            if (dport != 53) {
                return null;
            }
            int pay = ihl + 8;
            String name = dnsName(p, pay + 12);
            if (name == null) {
                return null;
            }
            
            
            
            int qend = dnsNameEnd(p, pay + 12);
            if (qend < 0 || qend + 4 > p.length) {
                return null;
            }
            int qtype = be16(p, qend);
            int qstart = pay + 12;
            int qlen = qend + 4 - qstart;                    
            int addLen = p.length - (qstart + qlen);         
            String hit = match(name);
            if (hit == null) {
                if (FORWARD_UNKNOWN) {
                    
                    
                    byte[] up = upstream(Arrays.copyOfRange(p, pay, p.length));
                    Log.i(TAG, "DNS 查询 " + name + "  → 转上游 " + UPSTREAM
                            + (up == null ? " 无应答" : " 应答 " + up.length + "B"));
                    return up == null ? null : wrapDns(src, dst, sport, up);
                }
                
                Log.i(TAG, "DNS 查询 " + name + "  → NXDOMAIN（名单外）");
                return buildReply(p, src, dst, sport, pay, qlen, addLen, 3);
            }
            boolean give = qtype == 1;
            Log.i(TAG, "DNS 查询 " + name + (qtype == 1 ? "" : "(qtype " + qtype + ")")
                    + " qd=" + be16(p, pay + 4) + " ar=" + be16(p, pay + 10) + " 共 " + (p.length - pay) + "B"
                    + (give ? "  → " + LOCAL + "（环回中继）" : "  → NXDOMAIN"));
            return buildReply(p, src, dst, sport, pay, qlen, addLen, give ? 0 : 3);
        }
        if (proto == 6 && p.length >= ihl + 20) {                        
            int dport = be16(p, ihl + 2);
            int flags = p[ihl + 13] & 0xff;
            if ((flags & 0x02) != 0) {
                Log.i(TAG, "TCP SYN " + dotted(dst) + ":" + dport + "  （还没做中继，丢弃）");
            }
        }
        return null;
    }

    private static String match(String q) {
        for (String n : NAMES) {
            if (q.equalsIgnoreCase(n)) {
                return n;
            }
        }
        return null;
    }

    
    private static int dnsNameEnd(byte[] p, int off) {
        while (off < p.length) {
            int len = p[off] & 0xff;
            if (len == 0) {
                return off + 1;
            }
            if ((len & 0xc0) == 0xc0) {
                return -1;
            }
            off += 1 + len;
        }
        return -1;
    }

    
    private static String dnsName(byte[] p, int off) {
        StringBuilder sb = new StringBuilder();
        while (off < p.length) {
            int len = p[off] & 0xff;
            if (len == 0) {
                return sb.length() == 0 ? null : sb.toString();
            }
            if ((len & 0xc0) == 0xc0) {                                   
                return sb.length() == 0 ? null : sb.toString();
            }
            off += 1;
            if (off + len > p.length) {
                return null;
            }
            if (sb.length() > 0) {
                sb.append('.');
            }
            sb.append(new String(p, off, len));
            off += len;
        }
        return null;
    }

    
    private static byte[] upstream(byte[] query) {
        try (DatagramSocket s = new DatagramSocket()) {
            s.setSoTimeout(1500);
            s.send(new DatagramPacket(query, query.length, InetAddress.getByName(UPSTREAM), 53));
            byte[] buf = new byte[2048];
            DatagramPacket r = new DatagramPacket(buf, buf.length);
            s.receive(r);
            return Arrays.copyOf(buf, r.getLength());
        } catch (IOException e) {
            return null;
        }
    }

    



    private byte[] buildReply(byte[] q, byte[] src, byte[] dst, int sport, int pay,
                              int qlen, int addLen, int rcode) {
        int qstart = pay + 12;
        int nameLen = qlen - 4;                          
        
        
        
        
        int ansLen = rcode == 0 ? nameLen + 14 : 0;      
        byte[] dns = new byte[12 + qlen + ansLen + addLen];
        dns[0] = q[pay];
        dns[1] = q[pay + 1];                             
        dns[2] = (byte) 0x81;                            
        dns[3] = (byte) (0x80 | rcode);                  
        dns[5] = 1;                                      
        dns[7] = (byte) (ansLen == 0 ? 0 : 1);           
        System.arraycopy(q, qstart, dns, 12, qlen);      
        if (ansLen != 0) {
            int a = 12 + qlen;
            System.arraycopy(q, qstart, dns, a, nameLen);   
            
            
            
            int r = a + nameLen;
            dns[r + 1] = 1;                            
            dns[r + 3] = 1;                            
            dns[r + 7] = 60;                           
            dns[r + 9] = 4;                            
            String[] oct = LOCAL.split("\\.");
            for (int i = 0; i < 4; i++) {
                dns[r + 10 + i] = (byte) Integer.parseInt(oct[i]);
            }
        }
        
        
        
        int arcount = addLen == 0 ? 0 : be16(q, pay + 10);
        dns[10] = (byte) (arcount >> 8);
        dns[11] = (byte) arcount;
        if (addLen > 0) {
            System.arraycopy(q, qstart + qlen, dns, 12 + qlen + ansLen, addLen);
        }
        return wrapDns(src, dst, sport, dns);
    }

    
    private static byte[] wrapDns(byte[] src, byte[] dst, int sport, byte[] dns) {
        int total = 20 + 8 + dns.length;
        byte[] ip4 = new byte[20];
        ip4[0] = 0x45;
        ip4[2] = (byte) (total >> 8);
        ip4[3] = (byte) total;
        
        
        
        
        
        ip4[8] = 64;                                     
        ip4[9] = 17;                                     
        
        System.arraycopy(dst, 0, ip4, 12, 4);
        System.arraycopy(src, 0, ip4, 16, 4);
        int cs = ~csum(ip4, 0, 20) & 0xffff;             
        ip4[10] = (byte) (cs >> 8);
        ip4[11] = (byte) cs;

        byte[] udp = new byte[8];
        udp[0] = 0;
        udp[1] = 53;                                     
        udp[2] = (byte) (sport >> 8);
        udp[3] = (byte) sport;
        udp[4] = (byte) ((8 + dns.length) >> 8);
        udp[5] = (byte) (8 + dns.length);
        

        byte[] out = new byte[total];
        System.arraycopy(ip4, 0, out, 0, 20);
        System.arraycopy(udp, 0, out, 20, 8);
        System.arraycopy(dns, 0, out, 28, dns.length);
        return out;
    }

    private static int be16(byte[] b, int o) {
        return ((b[o] & 0xff) << 8) | (b[o + 1] & 0xff);
    }

    private static int csum(byte[] b, int off, int len) {
        int s = 0;
        for (int i = off; i + 1 < off + len; i += 2) {
            s += be16(b, i);
        }
        while ((s >> 16) != 0) {
            s = (s & 0xffff) + (s >> 16);
        }
        return s;
    }

    private static String dotted(byte[] a) {
        return (a[0] & 255) + "." + (a[1] & 255) + "." + (a[2] & 255) + "." + (a[3] & 255);
    }

    private static void closeQuietly(ParcelFileDescriptor d) {
        try {
            if (d != null) {
                d.close();
            }
        } catch (IOException ignored) {
        }
    }

    private void toast(String s) {
        new Handler(Looper.getMainLooper()).post(() ->
                Toast.makeText(getApplicationContext(), s, Toast.LENGTH_SHORT).show());
    }
}
