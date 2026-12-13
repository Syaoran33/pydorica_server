package cn.pydorica.route;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.net.VpnService;
import android.os.Bundle;
import android.text.InputType;
import android.util.Log;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;








public class MainActivity extends Activity {
    static final String TAG = "PydoricaRoute";
    static final String PREFS = "route";
    static final String KEY_SERVER = "server";
    static final String KEY_PORT = "port";
    
    static final String DEFAULT_SERVER = "";
    static final String DEFAULT_PORT = "443";

    private EditText serverBox;
    private EditText portBox;
    private TextView status;
    private SharedPreferences prefs;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = getSharedPreferences(PREFS, MODE_PRIVATE);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(48, 48, 48, 48);

        TextView title = new TextView(this);
        title.setText("pydorica 私服助手\n"
                + "① 装一次根证书  ② 填私服地址和端口  ③ 点“启动”并允许 VPN\n"
                + "然后打开游戏即可（客户端只会连本机环回，由这个 App 转发到你填的地址）。");
        col.addView(title);

        serverBox = new EditText(this);
        serverBox.setInputType(InputType.TYPE_CLASS_TEXT);
        serverBox.setText(prefs.getString(KEY_SERVER, DEFAULT_SERVER));
        serverBox.setHint("私服 IP 或域名，例如 192.168.31.94");
        col.addView(serverBox);

        portBox = new EditText(this);
        portBox.setInputType(InputType.TYPE_CLASS_NUMBER);
        portBox.setText(String.valueOf(prefs.getInt(KEY_PORT, Relay.DEFAULT_TARGET_PORT)));
        portBox.setHint("私服监听端口，默认 443");
        col.addView(portBox);

        Button start = new Button(this);
        start.setText("启动");
        start.setOnClickListener(v -> prepareThenStart());
        col.addView(start);

        Button stop = new Button(this);
        stop.setText("停止");
        stop.setOnClickListener(v -> {
            stopService(new Intent(this, RouteService.class));
            show("已停止。隧道一停，客户端就拿不到任何地址（名单外一律解析不出来）。");
        });
        col.addView(stop);

        Button check = new Button(this);
        check.setText("一键自检");
        check.setOnClickListener(v -> selfCheck());
        col.addView(check);

        Button cert = new Button(this);
        cert.setText("安装根证书");
        cert.setOnClickListener(v -> installCert());
        col.addView(cert);

        status = new TextView(this);
        col.addView(status);

        ScrollView sc = new ScrollView(this);
        sc.addView(col);
        setContentView(sc);
    }

    







    @Override
    protected void onResume() {
        super.onResume();
        String saved = prefs.getString(KEY_SERVER, "");
        if (!saved.isEmpty() && VpnService.prepare(this) == null) {
            Intent heal = new Intent(this, RouteService.class);
            heal.putExtra(RouteService.EXTRA_SERVER, saved);
            startService(heal);
        }
    }

    private String server() {
        return serverBox.getText().toString().trim();
    }

    
    private int port() {
        String s = portBox.getText().toString().trim();
        if (s.isEmpty()) {
            return Relay.DEFAULT_TARGET_PORT;
        }
        try {
            int v = Integer.parseInt(s);
            return v > 0 && v < 65536 ? v : -1;
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private void prepareThenStart() {
        String s = server();
        int p = port();
        if (s.isEmpty()) {
            show("先填私服地址。留空启动只会把游戏连到一个不存在的地方。");
            return;
        }
        if (p < 0) {
            show("端口要 1..65535 之间的数。");
            return;
        }
        serverBox.setText(s);
        portBox.setText(String.valueOf(p));
        prefs.edit().putString(KEY_SERVER, s).putInt(KEY_PORT, p).apply();
        Intent pre = VpnService.prepare(this);
        if (pre != null) {
            show("先允许 VPN，然后隧道自动起。");
            startActivityForResult(pre, 1);
        } else {
            start();
        }
    }

    @Override
    protected void onActivityResult(int rq, int res, Intent d) {
        if (res == RESULT_OK) {
            start();
        } else {
            show("没拿到 VPN 授权，隧道起不来。");
        }
    }

    private void start() {
        Intent i = new Intent(this, RouteService.class);
        i.putExtra(RouteService.EXTRA_SERVER, server());
        i.putExtra(RouteService.EXTRA_PORT, String.valueOf(port()));
        startService(i);
        
        
        show("正在起隧道 → " + server() + ":" + port()
                + (RouteService.isLoopback(server())
                    ? "（这一档只做 DNS：那几个名字答成 127.0.0.1，游戏直连它自己进程里那台服 :"
                      + RouteService.RELAY_PORT + "，中继不起）"
                    : "（游戏连 127.0.0.1:" + RouteService.RELAY_PORT + "，由这里搬过去）")
                + "\n中继 v" + RouteService.RELAY_GEN + " —— 找人帮忙时报这一格，别报安装包的文件大小");
    }

    












    private void selfCheck() {
        final String host = server();
        final int port = port();
        if (host.isEmpty() || port < 0) {
            show("先把地址和端口填对，再自检。");
            return;
        }
        show("正在自检…");
        new Thread(() -> {
            String verdict = "不通";
            try (java.net.Socket s = new java.net.Socket()) {
                s.connect(new java.net.InetSocketAddress(host, port), 3000);
                verdict = "通";
            } catch (Exception e) {
                verdict = "不通（" + e.getClass().getSimpleName() + "）";
            }
            final String r = verdict;
            runOnUiThread(() -> show("隧道 " + (RouteService.tunnelUp ? "在" : "不在（点【启动】）")
                    + "  到 " + host + ":" + port + " " + r
                    + "  中继至今搬过 " + Relay.connCount() + " 条  中继 v" + RouteService.RELAY_GEN + "\n"
                    + "不通多半是三种之一：私服没起、地址填错、私服起成了 --host 127.0.0.1。"
                    + "通了而游戏还是连不上，就去设置里看用户证书装没装。"
                    + "找人帮忙时把上面那行原样报过来，尤其那个 v。"));
        }, "selfcheck").start();
    }

    








    private void installCert() {
        final String where = saveCertToDownloads();
        new android.app.AlertDialog.Builder(this)
                .setTitle("装根证书")
                .setMessage(where == null
                        ? "证书没能写到 Download（这台机的存储不让这个 App 写）。\n\n"
                          + "那就试下面那条【旧系统：直接装】；它在这台机上要是也只弹一句"
                          + "\"请在设置中安装\"，就得手动把 pydorica-ca.crt 放进 Download 再走设置。"
                        : "证书已放到 " + where + "。\n\n"
                          + "去：设置 → 安全 → 更多安全设置 → 加密和凭据 → 安装证书 → CA 证书，"
                          + "选这个文件。系统会要你的锁屏密码。\n\n"
                          + "装好之后在 设置 → 查看证书 → 【用户】那一栏里应该能看到 "
                          + "\"pydorica Private Server CA\"。")
                .setPositiveButton("去设置", (d, w) -> openSecuritySettings())
                .setNegativeButton("旧系统：直接装", (d, w) -> openLegacyInstaller())
                .show();
    }

    
    private void openSecuritySettings() {
        try {
            startActivity(new Intent(android.provider.Settings.ACTION_SECURITY_SETTINGS));
        } catch (Exception e) {
            Toast.makeText(this, "这台机的设置页打不开：" + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    
    private void openLegacyInstaller() {
        Intent i = new Intent(Intent.ACTION_VIEW);
        i.setDataAndType(Uri.parse("content://" + CertProvider.AUTHORITY + "/" + CertProvider.ASSET),
                "application/x-x509-ca-cert");
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            startActivity(Intent.createChooser(i, "安装根证书"));
        } catch (Exception e) {
            Log.e(TAG, "打不开证书安装器", e);
            Toast.makeText(this, "这台机打不开证书安装器：" + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    




    private String saveCertToDownloads() {
        byte[] buf;
        try (java.io.InputStream in = getAssets().open(CertProvider.ASSET)) {
            java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
            byte[] tmp = new byte[4096];
            int n;
            while ((n = in.read(tmp)) > 0) {
                bo.write(tmp, 0, n);
            }
            buf = bo.toByteArray();
        } catch (Exception e) {
            Log.e(TAG, "读不出随包证书", e);
            return null;
        }
        String name = CertProvider.ASSET;
        if (android.os.Build.VERSION.SDK_INT >= 29) {
            android.content.ContentValues v = new android.content.ContentValues();
            v.put(android.provider.MediaStore.Downloads.DISPLAY_NAME, name);
            v.put(android.provider.MediaStore.Downloads.MIME_TYPE, "application/x-x509-ca-cert");
            getContentResolver().delete(
                    android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                    android.provider.MediaStore.MediaColumns.DISPLAY_NAME + "=?",
                    new String[]{name});
            android.net.Uri uri = getContentResolver().insert(
                    android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, v);
            try (java.io.OutputStream os = uri == null ? null : getContentResolver().openOutputStream(uri)) {
                if (os == null) {
                    return null;
                }
                os.write(buf);
                return "下载/" + name;
            } catch (Exception e) {
                Log.e(TAG, "MediaStore 写 Download 失败", e);
                return null;
            }
        }
        java.io.File f = new java.io.File(android.os.Environment.getExternalStoragePublicDirectory(
                android.os.Environment.DIRECTORY_DOWNLOADS), name);
        try (java.io.FileOutputStream fo = new java.io.FileOutputStream(f)) {
            fo.write(buf);
            return f.getAbsolutePath();
        } catch (Exception e) {
            Log.e(TAG, "写 Download 文件失败", e);
            return null;
        }
    }

    private void show(String s) {
        status.setText(s);
        Log.i(TAG, "UI: " + s);
    }
}
