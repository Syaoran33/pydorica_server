package cn.pydorica.ondevice;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.ServerSocket;
import java.security.Principal;
import java.security.KeyStore;
import java.security.SecureRandom;
import java.util.HashMap;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLServerSocket;
import javax.net.ssl.SSLSocket;
import java.net.Socket;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Collections;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;


















public final class Wire {

    static final String AES_HEADER = "Aes";
    static Map<String, Map<String, String>> table = new LinkedHashMap<String, Map<String, String>>();
    static Map<String, Map<String, String>> headers = new LinkedHashMap<String, Map<String, String>>();
    
    static Map<String, String> pathHost = new LinkedHashMap<String, String>();
    
    static String literal = "";
    




    static String litMark = "";

    
    static String stripMark(String path) {
        if (litMark.isEmpty()) {
            return path;
        }
        String head = "/" + litMark;
        if (path.equals(head)) {
            return "/";
        }
        return path.startsWith(head + "/") ? path.substring(head.length()) : path;
    }
    static File relayDir;             
    static Blobs blobs;
    static StateFile stateFile;       
    static List<Replay.Entry> index;
    static Map<String, Object> loginDoc;
    static Map<String, Object> stateJson;
    static long NOW = -1L;          
    static byte[] key;                
    static String docPath;            
    
    static boolean haveItems, haveSweep, haveHero;
    static String missionsSample;     
    static long served;

    public static void main(String[] args) throws Exception {
        if (args.length < 8) {
            System.err.println("用法: java Wire <端口> <relay目录> <p_login.json> <state.json|-> "
                    + "<endpoints.tsv> <headers.tsv> <probe.py> <shared.tsv> [固定时刻] "
                    + "[rows目录] [状态文件|=-] [record 常量]（后三格不给 = 表用包里的 `rows/`、"
                    + "一格都不往盘上写、那把 id 现生成）");
            System.exit(2);
        }
        port = Integer.parseInt(args[0]);
        load(args);          
        servePlain(port);
    }

    


    static void load(String[] args) throws Exception {
        if (args.length == 10) {
            
            
            throw new IOException("装载参数是 10 格，位次对不上：8=固定时刻、9=rows、10=状态文件。"
                    + "少给一格就等于全部串位，别猜，把调用那儿的参数补齐。");
        }
        NOW = args.length > 8 && !"-".equals(args[8]) ? Long.parseLong(args[8]) : -1L;
        
        
        
        
        QuestX.setNode(args.length > 11 && !"-".equals(args[11]) ? args[11] : null);
        blobs = Blobs.open(args[1]);
        relayDir = blobs.relayDir();
        key = EnvelopeX.keyAuto(blobs, args[6]);
        index = Replay.scan(blobs);
        
        GashaX.load(blobs, index, key);
        docPath = args[2];
        loginDoc = St.obj(Json.parse(blobs.textOf(args[2])));
        
        
        stateJson = "-".equals(args[3]) || !blobs.has(args[3])
                ? null : St.obj(Json.parse(blobs.textOf(args[3])));
        for (String line : Rows.rows(blobs, args[4])) {
            String[] f = line.split("\t", 3);
            Map<String, String> one = table.get(f[0]);
            if (one == null) { one = new LinkedHashMap<String, String>(); table.put(f[0], one); }
            one.put(f[1], f[2]);
        }
        for (String line : Rows.rows(blobs, args[5])) {
            String[] f = line.split("\t", 3);
            Map<String, String> one = headers.get(f[0]);
            if (one == null) { one = new LinkedHashMap<String, String>(); headers.put(f[0], one); }
            one.put(f[1], f[2].trim());     
        }
        Merge.loadShared(blobs, args[7]);
        Cdn.load(blobs);          
        AssetUrl.load(blobs);     
        GashaPool.load(blobs);    
        
        literal = "";
        litMark = "";
        if (blobs.has("host-literal.txt")) {
            String[] lit = blobs.textOf("host-literal.txt").split("\n");
            if (lit.length > 0) {
                literal = lit[0].trim();
            }
            if (lit.length > 1) {
                litMark = lit[1].trim();      
            }
        }
        
        
        pathHost.clear();
        for (Map.Entry<String, Map<String, String>> e : table.entrySet()) {
            for (String p : e.getValue().keySet()) {
                String had = pathHost.put(p, e.getKey());
                if (had != null && !had.equals(e.getKey())) {
                    throw new IllegalStateException("path " + p + " 同时挂在 " + had + " 与 "
                            + e.getKey() + " 名下，环回档按 path 找主家这条就不成立了");
                }
            }
        }
        
        
        
        String infoHad = pathHost.put("/info", API);
        if (infoHad != null && !infoHad.equals(API)) {
            throw new IllegalStateException("path /info 已被 " + infoHad + " 占着，分派那一串要改顺序");
        }
        
        
        
        String rows = args.length > 9 && !"-".equals(args[9]) ? args[9]
                : blobs.isZip() ? "rows"
                : new File(blobs.relayDir().getParentFile(), "rows").getAbsolutePath();
        Game.load(blobs, rows);
        
        
        
        
        
        
        
        
        try {
            Map<String, Object> items = Game.rows("Items");
            SalvageX.itemsTable = items;
            BuildingX.itemsTable = items;
            QuestX.setItems(items);       
            QuestX.setItemsReady(true);
        } catch (RuntimeException | IOException miss) {
            say("Items 没读进来，卖换与公会领取留未接：" + miss);
        }
        haveItems = SalvageX.itemsTable != null && BuildingX.itemsTable != null;
        
        
        
        
        
        try {
            HeroopsX.inject(Game.list("LevelUps"), Game.list("RankUpItems"),
                    Game.list("RankUpItemRefs"), Game.list("SkillLevel"),
                    Game.list("HeroSkills"), Game.list("sublimation"),
                    Game.list("Heroes"), Game.list("Items"));
        } catch (RuntimeException | IOException miss) {
            say("英雄那一族的表没读全，这一族留未接：" + miss);
        }
        
        try {
            SweepX.inject(Game.list("Quests"), Game.list("QuestExtraSettings"), Game.list("Items"),
                    Game.list("Constants"), Game.list("Heroes"), Game.list("DropItems"));
        } catch (RuntimeException | IOException miss) {
            say("扫荡那六张表没读全，这一族留未接：" + miss);
        }
        haveSweep = SweepX.ready();      
        haveHero = HeroopsX.ready();     
        
        
        try {
            ServerListX.inject(Game.list("ServerList"));
        } catch (RuntimeException | IOException miss) {
            say("ServerList 那张表没读进来，服务器面板继续复读：" + miss);
        }
        
        
        
        try {
            ChaptersX.inject(Game.rows("Chapters"), Game.list("Quests"), Game.rows("ChapterCount"));
        } catch (RuntimeException | IOException miss) {
            say("Chapters/Quests/ChapterCount 那三张表没读进来，章节列表继续复读：" + miss);
        }
        
        
        
        try {
            PointEventsX.inject(Game.list("RewardGroups"));
            say("RewardGroups 注进来 " + PointEventsX.groupCount() + " 个组");
        } catch (RuntimeException | IOException miss) {
            say("RewardGroups 那张表没读进来，积分活动那一发继续复读：" + miss);
        }
        
        
        
        if (args.length > 10 && !"-".equals(args[10])) {
            stateFile = new StateFile(new File(args[10]));
            if (stateFile.exists()) stateJson = stateFile.load();
        }
        List<Replay.Entry> storeHits = Replay.find(index, Replay.base(API, "/p/store")) == null
                ? new ArrayList<Replay.Entry>() : Replay.plains(index, Replay.base(API, "/p/store"));
        List<String> storeLines = new ArrayList<String>();
        for (Replay.Entry e : storeHits) {
            String stem = e.name.substring(0, e.name.length() - ".resp".length());
            byte[] b = blobs.relayBytes(stem + ".plain");
            if (b != null) storeLines.add(new String(b, Charset.forName("UTF-8")));
        }
        BuyX.setPlains(storeLines.toArray(new String[0]));
        
        
        
        
        List<String[]> eventRows = new ArrayList<String[]>();
        for (Replay.Entry e : Replay.plains(index, Replay.base(API, EventsX.PATH))) {
            String stem2 = e.name.substring(0, e.name.length() - ".resp".length());
            byte[] pb = blobs.relayBytes(stem2 + ".plain");
            if (pb == null) continue;                       
            String head = stem2.substring(0, stem2.length() - ("~" + e.status).length());
            byte[] rb = blobs.relayBytes(head + "~req.plain");
            eventRows.add(new String[]{stem2, new String(pb, Charset.forName("UTF-8")),
                                       rb == null ? null : new String(rb, Charset.forName("UTF-8"))});
        }
        EventsX.inject(eventRows);
        
        
        List<String> ngetPlains = new ArrayList<String>();
        List<String> ngetStems = new ArrayList<String>();
        for (Replay.Entry e : Replay.plains(index, Replay.base(API, NotificationGetX.PATH))) {
            String stemN = e.name.substring(0, e.name.length() - ".resp".length());
            byte[] pb = blobs.relayBytes(stemN + ".plain");
            if (pb == null) continue;
            ngetPlains.add(new String(pb, Charset.forName("UTF-8")));
            ngetStems.add(stemN);
        }
        NotificationGetX.inject(ngetPlains, ngetStems);
        say("红点展开那一族扫了 " + ngetPlains.size() + " 份归档、归得出 "
                + NotificationGetX.poolSize() + " 族");
        
        
        
        say("events 那一族扫了 " + eventRows.size() + " 份归档、归得出 "
                + EventsX.poolSize() + " 个 category");
        
        
        
        
        List<String> donateLines = new ArrayList<String>();
        for (Replay.Entry e : Replay.plains(index, Replay.base(API, "/guild/donate"))) {
            String stem = e.name.substring(0, e.name.length() - ".resp".length());
            byte[] b = blobs.relayBytes(stem + ".plain");
            if (b != null) donateLines.add(new String(b, Charset.forName("UTF-8")));
        }
        DonateX.plains = donateLines;
        Replay.Entry settingHit = Replay.find(index, Replay.base(API, "/p/auto_battle_settings/get"));
        if (settingHit != null) {
            String stem = settingHit.name.substring(0, settingHit.name.length() - ".resp".length());
            byte[] b = blobs.relayBytes(stem + ".plain");
            if (b != null) {
                MiscX.settingsSample = St.obj(St.obj(Json.parse(new String(b,
                        Charset.forName("UTF-8")))).get("data"));
            }
        }
        Replay.Entry listHit = Replay.find(index, Replay.base(API, "/guild/building_reward/list"));
        if (listHit != null) {
            String stem = listHit.name.substring(0, listHit.name.length() - ".resp".length());
            BuildingX.setListSample(blobs.relayBytes(stem + ".plain"));
        }
        
        
        
        Replay.Entry missHit = Replay.find(index, Replay.base(API, MissionsX.READ));
        if (missHit != null) {
            String stem = missHit.name.substring(0, missHit.name.length() - ".resp".length());
            byte[] plain = blobs.relayBytes(stem + ".plain");
            
            
            
            
            if (plain != null) missionsSample = new String(plain, Charset.forName("UTF-8"));
        }
        
        
        
        
        Replay.Entry punchHit = Replay.find(index, Replay.base(API, PunchX.GET));
        if (punchHit != null) {
            String stem = punchHit.name.substring(0, punchHit.name.length() - ".resp".length());
            PunchX.setIapSample(blobs.relayBytes(stem + ".plain"));
        }
        
        
        
        
        
        
        Map<String, List<Map<String, Object>>> questTpl =
                new LinkedHashMap<String, List<Map<String, Object>>>();
        String[] questPaths = {QuestX.PARTY, QuestX.ENTER, QuestX.SCENE, QuestX.LEAVE};
        for (String qp : questPaths) {
            List<Replay.Entry> hits = new ArrayList<Replay.Entry>();
            for (Replay.Entry e : index) {
                if (Replay.base(API, qp).equals(e.key) && e.status >= 200 && e.status < 300) hits.add(e);
            }
            Collections.sort(hits, new Comparator<Replay.Entry>() {
                public int compare(Replay.Entry a, Replay.Entry b) {
                    return Double.compare(b.mtime, a.mtime);
                }
            });
            List<Map<String, Object>> qdocs = new ArrayList<Map<String, Object>>();
            for (Replay.Entry e : hits) {
                String stem = e.name.substring(0, e.name.length() - ".resp".length());
                byte[] plain = blobs.relayBytes(stem + ".plain");
                if (plain == null) continue;
                Object parsed = Json.parse(new String(plain, Charset.forName("UTF-8")));
                if (parsed instanceof Map) qdocs.add(St.obj(parsed));
            }
            questTpl.put(qp, qdocs);
        }
        QuestX.addExtras(questTpl, new File(args[1]));
        QuestX.setTemplates(questTpl);
        
        
        
        
        
        boolean haveQuests = false;
        try {
            QuestX.setQuestRows(Game.rows("Quests"));
            haveQuests = true;
        } catch (RuntimeException miss) {
            QuestX.setQuestRows(new LinkedHashMap<String, Object>());
        }
        QuestX.setTablesReady(haveQuests);
        
        
        
        say("同源白名单 " + Merge.shared.size() + " 条；Wire 装载完成（真绑的端口看下一行 `PORT `）  表 "
                + size() + " 条、归档索引 " + index.size() + " 份、覆盖层 "
                + (overlay() == null ? "空（逐字节等于文档）" : overlay().size() + " 键")
                + "、任务底本 " + (missionsSample == null ? "无" : missionsSample.length() + " 字符")
                + "、状态" + (stateFile == null ? "不落盘" : "写 " + stateFile.path())
                + "、出击模板 enter=" + QuestX.docs(QuestX.ENTER).size()
                + "/scene=" + QuestX.docs(QuestX.SCENE).size()
                + "/leave=" + QuestX.docs(QuestX.LEAVE).size()
                + "、Quests 表 " + (QuestX.tablesReady ? "在" : "不在包里（那三条掉回未接）")
                + "、reward 要的 Items " + (QuestX.itemsReady ? "已注入" : "不在包里（`leave` 掉回未接）")
                
                
                
                + "、写侧 Items " + (haveItems ? "已注入(卖换/公会领取)" : "不在包里(那两族掉回未接)")
                + "、英雄那一族 " + (haveHero ? "表齐" : "没带 LevelUps/RankUpItems 那六张(未接)")
                + "、扫荡 " + (haveSweep ? "表齐" : "没带 DropItems/Quests 那六张(未接)")
                
                
                + "、record 常量 " + (QuestX.node == null ? "没注入(现生成)" : QuestX.node)
                
                
                
                
                
                + "、堆已用 " + ((Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory())
                                  / (1024L * 1024L)) + " MB");
    }

    






    static void serveTls(int port, KeyStore leaf) throws Exception {
        SSLContext ctx = SSLContext.getInstance("TLS");
        ctx.init(new javax.net.ssl.KeyManager[]{new OnlyLeaf(leaf)}, null, new SecureRandom());
        accept(ctx.getServerSocketFactory(), port, null, Keys.sansOf(leaf));
    }

    





    










    public interface Sink { void say(String line); }

    public static volatile Sink sink;

    
    static void say(String line) {
        System.out.println(line);
        Sink s = sink;
        if (s != null) s.say(line);
    }

    static void serveLoopback(int port, KeyStore leaf) throws Exception {
        SSLContext ctx = SSLContext.getInstance("TLS");
        ctx.init(new javax.net.ssl.KeyManager[]{new OnlyLeaf(leaf)}, null, new SecureRandom());
        accept(ctx.getServerSocketFactory(), port, java.net.InetAddress.getByName("127.0.0.1"),
                Keys.sansOf(leaf));
    }

    private static void accept(javax.net.ssl.SSLServerSocketFactory fact, int port,
                               java.net.InetAddress bind, List<String> leafSans) throws Exception {
        SSLServerSocket ss = (SSLServerSocket) fact.createServerSocket();
        if (bind == null) {
            ss.bind(new java.net.InetSocketAddress(port));
        } else {
            ss.bind(new java.net.InetSocketAddress(bind, port));
        }
        say("PORT " + ss.getLocalPort() + " 绑 " + ss.getInetAddress());
        
        
        
        
        
        
        int want_sans = Wire.table.keySet().size() + Cdn.hosts.size()
                + (literal.isEmpty() ? 0 : 2);
        say("一张叶子：SAN 实得 " + leafSans.size() + " 个名字（表里 " + Wire.table.keySet().size()
                + " 家 + CDN 名单 " + Cdn.hosts.size() + " 家"
                + (literal.isEmpty() ? "" : " + 环回字面量 1 条")
                + "；ART 上拿不到 SNI，就不挑了）"
                + (leafSans.size() == want_sans ? "" : "  **两数不等，有名字重了或少了** " + leafSans));
        while (true) {
            final SSLSocket s = (SSLSocket) ss.accept();
            Thread t = new Thread(new Runnable() {
                public void run() {
                    try {
                        
                        
                        s.startHandshake();
                        conversation(s);
                    } catch (Exception e) {
                        if (!(e instanceof java.net.SocketException)) {
                            System.out.println("握手/会话异常：" + e + "  "
                                    + (e.getStackTrace().length > 0 ? e.getStackTrace()[0] : ""));
                            for (StackTraceElement f : e.getStackTrace()) {
                                System.out.println("    " + f);
                            }
                        }
                    } finally {
                        try { s.close(); } catch (Exception ignored) { }
                    }
                }
            });
            t.setDaemon(true);
            t.start();
        }
    }

    
    static void servePlain(int port) throws IOException {
        ServerSocket ss = new ServerSocket(port);
        while (true) {
            final Socket s = ss.accept();
            Thread t = new Thread(new Runnable() {
                public void run() {
                    try {
                        conversation(s);
                    } catch (Exception e) {
                        
                        
                        if (!(e instanceof IOException)) {
                            System.out.println("线程异常：" + e + "  "
                                    + (e.getStackTrace().length > 0 ? e.getStackTrace()[0] : ""));
                        }
                    } finally {
                        try { s.close(); } catch (IOException ignored) { }
                    }
                }
            });
            t.setDaemon(true);
            t.start();
        }
    }

    

















    static final class OnlyLeaf implements javax.net.ssl.X509KeyManager {
        private final String alias;
        private final java.security.cert.X509Certificate[] chain;
        private final java.security.PrivateKey key;

        OnlyLeaf(KeyStore leaf) {
            try {
                java.util.Enumeration<String> as = leaf.aliases();
                if (!as.hasMoreElements()) throw new IllegalStateException("钥匙库是空的");
                alias = as.nextElement();
                java.security.cert.Certificate[] c = leaf.getCertificateChain(alias);
                chain = new java.security.cert.X509Certificate[c.length];
                for (int i = 0; i < c.length; i++) chain[i] = (java.security.cert.X509Certificate) c[i];
                key = (java.security.PrivateKey) leaf.getKey(alias, "pw".toCharArray());
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        }

        
        private String match(String keyType) {
            return alias.equals(keyType) || key.getAlgorithm().equals(keyType) ? alias : null;
        }

        @Override public String chooseServerAlias(String keyType, Principal[] issuers,
                                                  java.net.Socket socket) { return match(keyType); }

        @Override public String[] getServerAliases(String keyType, Principal[] issuers) {
            return new String[]{match(keyType)};
        }

        @Override public java.security.cert.X509Certificate[] getCertificateChain(String alias) {
            return alias.equals(this.alias) ? chain : null;
        }

        @Override public java.security.PrivateKey getPrivateKey(String alias) {
            return alias.equals(this.alias) ? key : null;
        }

        @Override public String[] getClientAliases(String keyType, Principal[] issuers) {
            return new String[0];
        }

        @Override public String chooseClientAlias(String[] keyType, Principal[] issuers,
                                                  java.net.Socket socket) { return null; }
    }

    static int size() {
        int n = 0;
        for (Map<String, String> one : table.values()) n += one.size();
        return n;
    }

    static Map<String, Object> overlay() {
        if (stateJson == null) return null;
        Object o = stateJson.get("login");
        return o instanceof Map ? St.obj(o) : null;
    }

    






    static St state() { return new St(loginDoc, stateJson, stateFile); }

    
    static void refreshState() throws IOException {
        if (stateFile != null) stateJson = stateFile.load();
    }

    

    static void conversation(Socket s) throws IOException {
        InputStream in = new BufferedInputStream(s.getInputStream());
        OutputStream raw = new BufferedOutputStream(s.getOutputStream());
        while (true) {
            String line = readLine(in);
            if (line == null) return;                       
            if (line.isEmpty()) continue;                   
            String[] parts = line.split(" ", 3);
            if (parts.length < 2) return;
            String method = parts[0], target = parts[1];
            Map<String, String> hdr = new LinkedHashMap<String, String>();
            String h;
            while ((h = readLine(in)) != null && !h.isEmpty()) {
                int c = h.indexOf(':');
                if (c > 0) hdr.put(lower(h.substring(0, c)), h.substring(c + 1).trim());
            }
            byte[] body = new byte[0];
            if (hdr.containsKey("content-length")) {
                body = readN(in, Integer.parseInt(hdr.get("content-length")));
            }
            String host = hdr.get("host") == null ? "" : hdr.get("host").split(":", 2)[0];
            String path = target.split("\\?", 2)[0];
            
            
            Response r;
            try {
                r = route(host, path, body, hdr.get("accept-encoding"));
            } catch (RuntimeException boom) {
                
                
                
                r = serverError(boom);
            }
            write(raw, method, host, target, r, "close".equalsIgnoreCase(hdr.get("connection")));
            raw.flush();
            if (r.close) return;
        }
    }

    




    static Response why(String reason) {
        Map<String, String> h = new LinkedHashMap<String, String>();
        h.put("X-Dorica-Reason", reason);
        return new Response(404, new byte[0], h, false, reason);
    }

    

    static String infoStamp(long ns) {
        SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US);
        f.setTimeZone(TimeZone.getTimeZone("UTC"));
        StringBuilder b = new StringBuilder(f.format(new Date(ns / 1000000L))).append('.');
        String frac = Long.toString(ns % 1000000000L);
        for (int i = frac.length(); i < 9; i++) {
            b.append('0');
        }
        return b.append(frac).append('Z').toString();
    }

    







    static Response info() {
        long a = NOW >= 0 ? NOW * 1000000000L : System.currentTimeMillis() * 1000000L;
        long b = NOW >= 0 ? a : System.currentTimeMillis() * 1000000L;
        Map<String, Object> imperium = new LinkedHashMap<String, Object>();
        imperium.put("avg", Long.valueOf(456L));
        imperium.put("eventdata", Long.valueOf(716L));
        imperium.put("gamedata", Long.valueOf(806L));
        imperium.put("leveldata", Long.valueOf(632L));
        imperium.put("localization", Long.valueOf(792L));
        Map<String, Object> add = new LinkedHashMap<String, Object>();
        add.put("buildDate", "");
        add.put("imperium", imperium);
        add.put("milestone", "v4.5.0 (value: 16)");
        add.put("region", "china");
        add.put("serverTime", infoStamp(a));
        add.put("systemTime", infoStamp(b));
        Map<String, Object> doc = new LinkedHashMap<String, Object>();
        doc.put("status", "ok");
        doc.put("app", "sdorica");
        doc.put("component", "api");
        doc.put("sha1", "");
        doc.put("additional", add);
        Map<String, String> h = new LinkedHashMap<String, String>();
        h.put("Content-Type", "application/json; charset=utf-8");
        h.put("Keep-Alive", "timeout=50");
        return new Response(200, Json.dumpAscii(doc).getBytes(Charset.forName("UTF-8")),
                h, false, "<generated /info>");
    }

    











    static String hostFor(String host, String path) {
        if (literal.isEmpty() || !literal.equals(host)) {
            return host;
        }
        if (Cdn.shapeOf(path) != null) {
            return Cdn.hosts.isEmpty() ? host : Cdn.hosts.iterator().next();
        }
        String owner = pathHost.get(path);
        return owner == null ? host : owner;
    }

    
    static Response route(String host, String path, byte[] body, String acceptEncoding)
            throws java.io.IOException {
        
        
        
        if (!literal.isEmpty() && literal.equals(host)) {
            path = stripMark(path);
        }
        host = hostFor(host, path);
        Map<String, String> one = table.get(host);
        String kind = one == null ? null : one.get(path);
        served++;
        
        
        refreshState();
        if (kind == null) {
            
            if (Cdn.isCdn(host)) {
                Response cdn = Cdn.serve(path, acceptEncoding);
                if (cdn != null) return cdn;
                return why("CDN 缺档 " + host + " " + path);
            }
            
            
            if (API.equals(host) && "/info".equals(path)) return info();
            return why("表外 " + host);
        }
        Map<String, String> base = headers.get(host);
        if ("self".equals(kind)) {
            try {
                byte[] plain = LoginSlice.loginBytes(loginDoc, stateJson);
                return sealed(plain, base, host, "<self-signed " + path + ">");
            } catch (IOException e) {
                throw new IllegalStateException(e);
            }
        }
        if ("ack204".equals(kind)) {
            
            return new Response(204, new byte[0], base, false, "<ack 204>");
        }
        if ("mission".equals(kind)) {
            
            
            
            if (missionsSample == null) return why("缺归档");
            St state = state();
            String data = MissionsX.handle(state, path, dtoOf(body), missionsSample);
            if (data == null) {
                
                
                
                return why("拒绝 " + kind);
            }
            
            state.flush();
            return sealed(data.getBytes(Charset.forName("UTF-8")), base, host, "<mission " + path + ">");
        }
        if ("punch".equals(kind)) {
            
            
            
            
            St state = state();
            double now = NOW >= 0 ? (double) NOW : System.currentTimeMillis() / 1000.0;
            String data = PunchX.handle(state, path, dtoOf(body), now);
            if (data == null) {
                
                
                return why("拒绝 " + kind);
            }
            state.flush();
            return sealed(data.getBytes(Charset.forName("UTF-8")), base, host, "<punch " + path + ">");
        }
        if ("quest".equals(kind) && QuestX.wired(path)) {
            
            
            
            
            
            
            St state = state();
            Map<String, Object> qdto = dtoOf(body);
            String data = QuestX.handle(state, path, qdto, null);
            if (data == null) return why("拒绝 " + kind);
            state.flush();
            
            
            
            
            
            return sealed(data.getBytes(Charset.forName("UTF-8")), base, host,
                    "<quest " + path + " questId=" + (qdto == null ? null : qdto.get("questId")) + ">");
        }
        if ("sweep".equals(kind)) {
            
            
            if (!haveSweep) return why("未接 sweep（没带 DropItems/Quests 那几张表）");
            
            
            
            
            St state = state();
            String data = SweepX.handle(state, dtoOf(body));
            if (data == null) return why("拒绝 " + kind);
            
            
            state.flush();
            return sealed(data.getBytes(Charset.forName("UTF-8")), base, host, "<sweep " + path + ">");
        }
        
        
        
        
        
        
        
        
        if ("donate".equals(kind)) {
            
            if (DonateX.plains == null || DonateX.plains.isEmpty()) {
                return why("未接 donate（包里没有 /guild/donate 的样本）");
            }
            St state = state();
            Map<String, Object> dto = body.length == 0
                    ? new LinkedHashMap<String, Object>() : dtoOf(body);
            String data = DonateX.handle(state, dto);        
            state.flush();
            return sealed(data.getBytes(Charset.forName("UTF-8")), base, host,
                    "<donate " + path + ">");
        }
        if ("guild".equals(kind)) {
            if (!haveItems) return why("未接 guild（没带 Items 那张表）");
            St state = state();
            String data = BuildingX.handle(state, path);
            if (data == null) return why("拒绝 " + kind);    
            state.flush();
            return sealed(data.getBytes(Charset.forName("UTF-8")), base, host,
                    "<guild " + path + ">");
        }
        if ("state".equals(kind)) {
            St state = state();
            Map<String, Object> dto = dtoOf(body);
            if (path.endsWith("/save")) {
                
                
                
                if (!dto.containsKey("teamIds") || !dto.containsKey("setting")) {
                    throw new IllegalStateException("save 缺键：teamIds/setting 得像 Python 那样在场");
                }
                Object ids = dto.get("teamIds"), setting = dto.get("setting");
                if (!(ids instanceof List)) {
                    throw new IllegalStateException("save 的 teamIds 不是列表：" + ids);
                }
                Map<String, Object> per = new LinkedHashMap<String, Object>();
                for (Object o : St.arr(ids)) per.put(St.s(o), setting);   
                state.putBlock(MiscX.KEY, per);
                state.flush();
                return new Response(204, new byte[0], base, false, "<state 204>");
            }
            if (!dto.containsKey("teamId")) {          
                throw new IllegalStateException("get 缺键：teamId");
            }
            if (MiscX.settingsSample == null) {        
                return why("未接 state（包里没有 auto_battle_settings/get 的样本）");
            }
            String data = MiscX.settings(state, dto);       
            return sealed(data.getBytes(Charset.forName("UTF-8")), base, host, "<state " + path + ">");
        }
        if ("buy".equals(kind) || "salvage".equals(kind) || "hero".equals(kind)
                || "tutorial".equals(kind) || "info".equals(kind)) {
            if (body.length == 0) return why("拒绝 " + kind + "（没有请求体）");
            if ("hero".equals(kind) && !haveHero) return why("未接 hero（没带 LevelUps/RankUpItems 那几张表）");
            if ("salvage".equals(kind) && !haveItems) return why("未接 salvage（没带 Items 那张表）");
            St state = state();
            Map<String, Object> dto = dtoOf(body);
            String data = "buy".equals(kind) ? BuyX.handle(state, dto)
                    : "salvage".equals(kind) ? SalvageX.handle(state, dto)
                    : "hero".equals(kind) ? HeroopsX.handle(state, path, dto)
                    : "tutorial".equals(kind) ? MiscX.tutorial(state, dto)
                    : MiscX.playerinfo(state, dto);
            if (data == null) return why("拒绝 " + kind);
            state.flush();
            return sealed(data.getBytes(Charset.forName("UTF-8")), base, host,
                    "<" + kind + " " + path + ">");
        }
        if (!"plain".equals(kind) && !"envelope".equals(kind)) {
            
            
            
            
            
            
            return why("未接 " + kind);
        }
        if ("envelope".equals(kind) && MailX.PATH.equals(path)) {
            
            
            String rendered = MailX.render(state());
            if (rendered != null) {
                return sealed(rendered.getBytes(Charset.forName("UTF-8")), base, host,
                        "<sealed mail " + path + ">");
            }
        }
        String pointTag = "";
        String notifTag = "";
        String gcheckTag = "";
        if ("envelope".equals(kind) && PointEventsX.PATH.equals(path)) {
            
            
            String group = requestGroup(body);
            if (group == null) {
                pointTag = " point?无体";
            } else {
                PointEventsX.Out got = PointEventsX.render(state(), group);
                if (got.body != null) {
                    return sealed(got.body.getBytes(Charset.forName("UTF-8")), base, host,
                            "<sealed point=" + group + " " + path + ">");
                }
                if (got.refuse) return why("那一组没量过 " + group);   
                pointTag = " point?" + got.why;                        
            }
        }
        if ("envelope".equals(kind) && NotificationsX.PATH.equals(path)) {
            
            
            NotificationsX.Out got = NotificationsX.derive(body);
            if (got.body != null) {
                return sealed(got.body.getBytes(Charset.forName("UTF-8")), base, host,
                        "<sealed notif " + path + ">");
            }
            if (got.refuse) return why("那一格的形状没量过 " + got.why);
            notifTag = " notif?" + got.why;                            
        }
        if ("envelope".equals(kind) && GuildCheckX.PATH.equals(path)) {
            
            
            
            String rendered = GuildCheckX.render(state());
            if (rendered != null) {
                return sealed(rendered.getBytes(Charset.forName("UTF-8")), base, host,
                        "<sealed gcheck " + path + ">");
            }
            gcheckTag = " gcheck?缺料";
        }
        Replay.Entry hit = Replay.find(index, Replay.base(host, path));
        if (hit == null) return why("缺归档");
        String stem = hit.name.substring(0, hit.name.length() - ".resp".length());
        if ("plain".equals(kind)) {
            byte[] sent = blobs.relayBytes(hit.name);
            return new Response(hit.status, sent, base, false, "<replayed " + stem + ">");
        }
        if ("envelope".equals(kind)) {
            
            
            
            String detailTag = "";
            if (GashaX.PATH.equals(path)) {
                String[] got = GashaX.pickFor(body);
                if (got != null) { stem = got[0]; detailTag = " detail=" + got[1]; }
            }
            byte[] plainBytes = blobs.relayBytes(stem + ".plain");
            if (plainBytes == null) {
                
                byte[] sent = blobs.relayBytes(hit.name);
                return new Response(hit.status, sent, base, false, "<replayed 无信封 " + stem + ">");
            }
            String plain = new String(plainBytes, Charset.forName("UTF-8"));
            String storeTag = "";
            String srvTag = "";
            String chaptersTag = "";
            String eventsTag = "";
            String notifgetTag = "";
            String eventsCat = null;
            if ("/p/store".equals(path)) {
                String st = requestStore(body);
                String picked = BuyX.rawLine(st);
                if (picked != null) { plain = picked; storeTag = " store=" + st; }
                else if (st != null) { storeTag = " store?" + st; }
            }
            if (EventsX.PATH.equals(path)) {
                
                
                eventsCat = requestCategory(body);
                if (eventsCat == null) {
                    eventsTag = " events?无体";             
                } else {
                    String[] got = EventsX.pick(eventsCat);
                    if (got == null) return why("没归档这一族 " + eventsCat);
                    plain = got[0];
                    stem = got[1];                          
                }
            }
            if (NotificationGetX.PATH.equals(path)) {
                
                
                Object topics = NotificationGetX.requestTopics(body);
                if (topics == null) {
                    notifgetTag = " notifget?无体";
                } else if (topics == NotificationGetX.ABSENT || !(topics instanceof List)
                        || ((List<?>) topics).size() != 1
                        || !(((List<?>) topics).get(0) instanceof String)) {
                    return why("那一格的形状没量过");        
                } else {
                    String topic = (String) ((List<?>) topics).get(0);
                    String[] got = NotificationGetX.pick(topic);
                    if (got == null) return why("没归档那一族 " + topic);
                    plain = got[0];
                    stem = got[1];
                    notifgetTag = " notifget=" + topic;
                }
            }
            Merge.Patched mp = Merge.merge(path, plain, overlay());
            String tag = mp.changed ? "sealed+state" : "sealed";
            if ("/p/store".equals(path)) {
                String shifted = retime(mp.body);
                if (!shifted.equals(mp.body)) { mp = new Merge.Patched(shifted, mp.changed); tag += "+retime"; }
                String stocked = BuyX.applyStock(state(), mp.body);
                if (!stocked.equals(mp.body)) { mp = new Merge.Patched(stocked, mp.changed); tag += "+stock"; }
            }
            if ("/guild/status".equals(path)) {
                String dotted = BuildingX.dot(state(), mp.body);
                if (!dotted.equals(mp.body)) {
                    tag += "+dot";
                    return sealedOf(dotted, base, tag, stem);
                }
            }
            if (ServerListX.PATH.equals(path)) {
                
                
                
                ServerListX.Out derived = ServerListX.derive(state(), mp.body);
                mp = new Merge.Patched(derived.body, mp.changed);
                srvTag = derived.why == null ? " srvlist" : " srvlist?" + derived.why;
            }
            if (ChaptersX.PATH.equals(path)) {
                
                
                ChaptersX.Out derived = ChaptersX.derive(state(), mp.body);
                mp = new Merge.Patched(derived.body, mp.changed);
                chaptersTag = derived.why == null ? " chapters" : " chapters?" + derived.why;
            }
            if (EventsX.PATH.equals(path) && eventsCat != null) {
                
                
                EventsX.Out derived = EventsX.derive(mp.body, eventsCat);
                mp = new Merge.Patched(derived.body, mp.changed);
                eventsTag = derived.why == null ? " events=" + eventsCat : " events?" + derived.why;
            }
            
            
            
            
            
            String pooled = GashaPool.append(mp.body);
            if (pooled != mp.body) {
                mp = new Merge.Patched(pooled, mp.changed);
                tag += "+pool×" + GashaPool.last;
            }
            
            
            
            
            int urlN = AssetUrl.hits(mp.body);
            if (urlN > 0) {
                mp = new Merge.Patched(AssetUrl.rewrite(mp.body), mp.changed);
                tag += "+url×" + urlN;
            }
            return sealed(mp.body.getBytes(Charset.forName("UTF-8")), base, host,
                    "<" + tag + storeTag + srvTag + chaptersTag + eventsTag + notifgetTag
                    + pointTag + notifTag + gcheckTag + detailTag + " " + stem + ">");
        }
        return why("未接 " + kind);
    }

    


    static Map<String, Object> dtoOf(byte[] body) throws IOException {
        if (body == null || body.length == 0) return new LinkedHashMap<String, Object>();
        byte[] open;
        try {
            open = EnvelopeX.unseal(key, body);
        } catch (Exception e) {
            throw new IllegalStateException("开不出信封：" + e, e);
        }
        return St.obj(Json.parse(new String(open, Charset.forName("UTF-8"))));
    }

    

    static String requestStore(byte[] body) {
        if (body == null || body.length == 0) return null;
        try {
            Object v = St.obj(Json.parse(new String(EnvelopeX.unseal(key, body),
                    Charset.forName("UTF-8")))).get("storeType");
            return v instanceof String ? (String) v : null;
        } catch (Exception e) {
            return null;
        }
    }

    



    static String requestCategory(byte[] body) {
        if (body == null || body.length == 0) return null;
        try {
            Object parsed = Json.parse(new String(EnvelopeX.unseal(key, body),
                    Charset.forName("UTF-8")));
            if (!(parsed instanceof Map)) return null;
            Object v = St.obj(parsed).get("category");
            return v instanceof String ? (String) v : null;
        } catch (Exception e) {
            return null;
        }
    }

    


    static String requestGroup(byte[] body) {
        if (body == null || body.length == 0) return null;
        try {
            Object parsed = Json.parse(new String(EnvelopeX.unseal(key, body),
                    Charset.forName("UTF-8")));
            if (!(parsed instanceof Map)) return null;
            Object v = St.obj(parsed).get(PointEventsX.REQUEST_KEY);
            return v instanceof String ? (String) v : null;
        } catch (Exception e) {
            return null;
        }
    }

    


    static String retime(String plain) {
        long now = NOW >= 0 ? NOW : System.currentTimeMillis() / 1000L;
        Map<String, Object> d = St.obj(Json.parse(plain));
        Object data = d.get("data");
        Object store = data instanceof Map ? St.obj(data).get("store") : null;
        if (!(store instanceof Map)) return plain;
        Map<String, Object> st = St.obj(store);
        Object exp = st.get("expiredAt");
        if (!(exp instanceof Long)) return plain;
        long expired = ((Long) exp).longValue();
        Object upd = st.get("updatedAt");
        Object until = st.get("untilExpired");
        long base = upd != null ? z(upd) : expired - (until instanceof Number ? ((Number) until).longValue() : 0L);
        long span = expired - base;
        if (span <= 0) span = until instanceof Number ? ((Number) until).longValue() : 7 * 86400L;
        st.put("updatedAt", Long.valueOf(now));
        st.put("expiredAt", Long.valueOf(now + span));
        st.put("untilExpired", Double.valueOf((double) span));
        return Json.dumpAscii(d);
    }

    static long z(Object v) {
        if (v == null) return 0L;
        if (v instanceof Number) return ((Number) v).longValue();
        String s = ((String) v).trim();
        return s.isEmpty() ? 0L : Long.parseLong(s);
    }

    static Response sealedOf(String plain, Map<String, String> base, String tag, String stem) {
        return sealed(plain.getBytes(Charset.forName("UTF-8")), base, "", "<" + tag + " " + stem + ">");
    }

    





    static Response serverError(RuntimeException boom) {
        Map<String, String> h = new LinkedHashMap<String, String>();
        h.put("content-type", "text/plain; charset=utf-8");
        String note = (boom.getClass().getSimpleName() + " " + boom.getMessage())
                .replace("\r", "  ::  ").replace("\n", "  ::  ");
        return new Response(500, "Internal Server Error".getBytes(Charset.forName("UTF-8")),
                h, false, "<炸 " + note + ">");
    }

    static Response sealed(byte[] plain, Map<String, String> base, String host, String tag) {
        byte[] body;
        try {
            body = EnvelopeX.seal(key, plain);
        } catch (Exception e) {
            throw new IllegalStateException("签不出去：" + e, e);
        }
        Map<String, String> h = new LinkedHashMap<String, String>(base);
        h.put(AES_HEADER, "true");
        return new Response(200, body, h, false, tag);
    }

    

    static class Response {
        final int status;
        final byte[] body;
        final Map<String, String> headers;
        final boolean keepAlive;
        final String tag;
        boolean close;

        Response(int status, byte[] body, Map<String, String> hdrs, boolean keepAlive, String tag) {
            this.status = status;
            this.body = body;
            this.headers = hdrs == null ? new LinkedHashMap<String, String>() : hdrs;
            this.keepAlive = keepAlive;
            this.tag = tag;
        }
    }

    static void write(OutputStream out, String method, String host, String target, Response r,
                      boolean wantClose) throws IOException {
        StringBuilder sb = new StringBuilder();
        sb.append("HTTP/1.1 ").append(r.status).append(' ').append(reason(r.status)).append("\r\n");
        for (Map.Entry<String, String> e : r.headers.entrySet()) {
            sb.append(e.getKey()).append(": ").append(e.getValue()).append("\r\n");
        }
        
        
        sb.append("Date: ").append(rfc1123()).append("\r\n");
        if (r.status != 204) sb.append("Content-Length: ").append(r.body.length).append("\r\n");
        sb.append("Connection: ").append(wantClose ? "close" : "keep-alive").append("\r\n");
        sb.append("\r\n");
        out.write(sb.toString().getBytes("UTF-8"));
        if (r.status != 204) out.write(r.body);
        say(r.status + " " + method + " " + host + target + " -> " + r.tag
                + " (" + r.body.length + " B)");
        r.close = wantClose;
    }

    static String reason(int status) {
        if (status == 204) return "No Content";
        if (status == 404) return "Not Found";
        if (status == 500) return "Internal Server Error";
        return "OK";
    }

    static String rfc1123() {
        SimpleDateFormat f = new SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss 'GMT'", Locale.US);
        f.setTimeZone(TimeZone.getTimeZone("GMT"));
        return f.format(new Date());
    }

    

    static String lower(String s) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            b.append(c >= 'A' && c <= 'Z' ? (char) (c + 32) : c);
        }
        return b.toString();
    }

    static String readLine(InputStream in) throws IOException {
        ByteArrayOutputStream buf = new ByteArrayOutputStream();
        int c;
        while ((c = in.read()) != -1) {
            if (c == '\n') break;
            if (c != '\r') buf.write(c);
        }
        if (c == -1 && buf.size() == 0) return null;
        return new String(buf.toByteArray(), Charset.forName("UTF-8"));
    }

    static byte[] readN(InputStream in, int n) throws IOException {
        byte[] out = new byte[Math.max(0, n)];
        int got = 0;
        while (got < out.length) {
            int r = in.read(out, got, out.length - got);
            if (r < 0) break;
            got += r;
        }
        if (got == out.length) return out;
        byte[] short_ = new byte[got];
        System.arraycopy(out, 0, short_, 0, got);
        return short_;
    }

    static byte[] readAll(File f) {
        try {
            return Files.readAllBytes(f.toPath());
        } catch (IOException e) {
            throw new IllegalStateException("读不到 " + f + "：" + e, e);
        }
    }

    static final String API = "exp460-sdorica.dragonest.com";
    static int port;

    static String read(String p) throws IOException { return Rows.read(p); }
}
