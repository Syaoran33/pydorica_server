





















package cn.pydorica.ondevice;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.SecureRandom;
import java.security.Signature;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Base64;
import java.util.Date;
import java.util.List;
import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLServerSocket;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.TrustManagerFactory;

public final class OnDeviceCa {

    

    private static final int SEQ = 0x30, SET = 0x31, INT = 0x02, NUL = 0x05, OCT = 0x04,
            BIT = 0x03, UTF8 = 0x0C, UTC = 0x17, GEN_DNS = 0x82, GEN_IP = 0x87,
            EXPL0 = 0xA0, EXPL3 = 0xA3, IMPL0 = 0x80, OID_T = 0x06, BOOL_T = 0x01;

    private static final String OID_CN = "2.5.4.3", OID_ORG = "2.5.4.10",
            OID_SHA256RSA = "1.2.840.113549.1.1.11",
            OID_BASIC = "2.5.29.19", OID_KEYUSAGE = "2.5.29.15", OID_SKI = "2.5.29.14",
            OID_AKI = "2.5.29.35", OID_SAN = "2.5.29.17", OID_EKU = "2.5.29.37",
            OID_SERVER = "1.3.6.1.5.5.7.3.1";

    private static byte[] tlv(int tag, byte[] body) {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        o.write(tag);
        if (body.length < 128) {
            o.write(body.length);
        } else {
            byte[] l = trim(BigInteger.valueOf(body.length));
            o.write(0x80 | l.length);
            o.write(l, 0, l.length);
        }
        o.write(body, 0, body.length);
        return o.toByteArray();
    }

    
    private static byte[] derInt(BigInteger v) {
        return tlv(INT, v.toByteArray());
    }

    private static byte[] trim(BigInteger v) {
        byte[] b = v.toByteArray(), out = b;
        int i = 0;
        while (i < b.length - 1 && b[i] == 0) {
            i++;
        }
        if (i > 0) {
            out = new byte[b.length - i];
            System.arraycopy(b, i, out, 0, out.length);
        }
        return out;
    }

    private static byte[] join(List<byte[]> xs) {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        for (byte[] x : xs) {
            o.write(x, 0, x.length);
        }
        return o.toByteArray();
    }

    private static byte[] cat(byte[] a, byte[] b) {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        o.write(a, 0, a.length);
        o.write(b, 0, b.length);
        return o.toByteArray();
    }

    private static byte[] seq(byte[]... xs) {
        return tlv(SEQ, join(Arrays.asList(xs)));
    }

    private static byte[] set(byte[]... xs) {
        return tlv(SET, join(Arrays.asList(xs)));
    }

    private static byte[] oid(String dotted) {
        String[] p = dotted.split("\\.");
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        o.write(40 * Integer.parseInt(p[0]) + Integer.parseInt(p[1]));
        for (int i = 2; i < p.length; i++) {
            long v = Long.parseLong(p[i]);
            int n = 1;
            while ((1L << (7 * n)) <= v) {
                n++;
            }
            for (int j = n - 1; j >= 0; j--) {
                int b = (int) ((v >> (7 * j)) & 0x7F);
                o.write(j == 0 ? b : b | 0x80);
            }
        }
        return tlv(OID_T, o.toByteArray());
    }

    private static byte[] utf8(String s) {
        return tlv(UTF8, s.getBytes(StandardCharsets.UTF_8));
    }

    
    private static byte[] utc(Date d) {
        String s = DateTimeFormatter.ofPattern("yyMMddHHmmss'Z'")
                .withZone(ZoneOffset.UTC).format(d.toInstant());
        return tlv(UTC, s.getBytes(StandardCharsets.US_ASCII));
    }

    private static byte[] boolTrue() {
        return tlv(BOOL_T, new byte[]{(byte) 0xFF});
    }

    
    private static byte[] bitstr(int unusedBits, byte value) {
        return tlv(BIT, new byte[]{(byte) unusedBits, value});
    }

    






    private static byte[] name(String cn, String org) {
        return seq(set(tlv(SEQ, join(Arrays.asList(oid(OID_CN), utf8(cn))))));
    }

    private static byte[] ext(String o, boolean critical, byte[] value) {
        List<byte[]> parts = new ArrayList<>();
        parts.add(oid(o));
        if (critical) {
            parts.add(boolTrue());
        }
        parts.add(tlv(OCT, value));
        return tlv(SEQ, join(parts));
    }

    private static byte[] sha1(byte[] b) throws Exception {
        return MessageDigest.getInstance("SHA-1").digest(b);
    }

    

    













    static byte[] issue(String cn, List<String> dns, List<String> ips, boolean isCa,
                                PublicKey subjPub, PrivateKey signKey,
                                String issuerCn, PublicKey issuerPub) throws Exception {
        byte[] spki = subjPub.getEncoded();          
        BigInteger serial = new BigInteger(120, new SecureRandom()).setBit(119);
        Instant now = Instant.now();
        byte[] sigAlg = tlv(SEQ, join(Arrays.asList(oid(OID_SHA256RSA), tlv(NUL, new byte[0]))));

        List<byte[]> exts = new ArrayList<>();
        if (isCa) {
            exts.add(ext(OID_BASIC, true, seq(boolTrue())));
            
            exts.add(ext(OID_KEYUSAGE, true, bitstr(1, (byte) 0x86)));
        } else {
            exts.add(ext(OID_BASIC, true, tlv(SEQ, new byte[0])));
            exts.add(ext(OID_KEYUSAGE, true, bitstr(0, (byte) 0xA0)));
            exts.add(ext(OID_EKU, false, seq(oid(OID_SERVER))));
            List<byte[]> gns = new ArrayList<>();
            for (String d : dns) {
                gns.add(tlv(GEN_DNS, d.getBytes(StandardCharsets.US_ASCII)));
            }
            for (String s : ips) {
                gns.add(tlv(GEN_IP, ipBytes(s)));
            }
            exts.add(ext(OID_SAN, false, tlv(SEQ, join(gns))));
        }
        exts.add(ext(OID_SKI, false, tlv(OCT, sha1(spki))));
        exts.add(ext(OID_AKI, false, seq(tlv(IMPL0, sha1(issuerPub.getEncoded())))));

        byte[] tbs = tlv(SEQ, join(Arrays.asList(
                tlv(EXPL0, derInt(BigInteger.valueOf(2))),
                derInt(serial),
                sigAlg,
                name(issuerCn, "pydorica Private"),
                tlv(SEQ, join(Arrays.asList(utc(Date.from(now.minusSeconds(86400))),
                        utc(Date.from(now.plusSeconds(3600L * 24 * 365 * 10)))))),
                name(cn, "pydorica Private"),
                spki,
                tlv(EXPL3, tlv(SEQ, join(exts))))));

        Signature sig = Signature.getInstance("SHA256withRSA");
        sig.initSign(signKey);
        sig.update(tbs);
        return tlv(SEQ, join(Arrays.asList(tbs, sigAlg, bitstr0(sig.sign()))));
    }

    







    static byte[] ipBytes(String dotted) {
        String[] p = dotted.trim().split("\\.", -1);
        if (p.length != 4) {
            throw new IllegalArgumentException("iPAddress 要的是点分四段 IPv4，收到「" + dotted + "」"
                    + "（IPv6 字面量这一档不支持，别塞进来）");
        }
        byte[] out = new byte[4];
        for (int i = 0; i < 4; i++) {
            int v;
            try {
                v = Integer.parseInt(p[i]);
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("「" + dotted + "」第 " + (i + 1)
                        + " 段不是十进制数：" + p[i]);
            }
            if (v < 0 || v > 255 || (p[i].length() > 1 && p[i].charAt(0) == '0')) {
                throw new IllegalArgumentException("「" + dotted + "」第 " + (i + 1)
                        + " 段不合法（要 0–255，而且不许写前导零——那在某些语言里是八进制）");
            }
            out[i] = (byte) v;
        }
        return out;
    }

    static byte[] bitstr0(byte[] b) {
        return tlv(BIT, cat(new byte[]{0}, b));
    }

    static void pem(File dir, String file, String label, byte[] der) throws Exception {
        String s = Base64.getEncoder().encodeToString(der);
        StringBuilder sb = new StringBuilder("-----BEGIN " + label + "-----\n");
        for (int i = 0; i < s.length(); i += 64) {
            sb.append(s, i, Math.min(i + 64, s.length())).append('\n');
        }
        sb.append("-----END ").append(label).append("-----\n");
        Files.write(new File(dir, file).toPath(), sb.toString().getBytes(StandardCharsets.US_ASCII));
    }

    static X509Certificate parse(byte[] der) throws Exception {
        return (X509Certificate) CertificateFactory.getInstance("X.509")
                .generateCertificate(new java.io.ByteArrayInputStream(der));
    }

    static byte[] derOf(File pemFile) throws Exception {
        return derOf(Files.readAllBytes(pemFile.toPath()));
    }

    
    static byte[] derOf(byte[] pemBytes) {
        String s = new String(pemBytes, StandardCharsets.US_ASCII);
        s = s.replaceAll("-----[A-Z ]+-----", "").replaceAll("\\s", "");
        return Base64.getDecoder().decode(s);
    }

    
    private static void serve(int port, File dir) throws Exception {
        X509Certificate leafX = parse(derOf(new File(dir, "leaf.pem")));
        X509Certificate caX = parse(derOf(new File(dir, "ca.pem")));
        PrivateKey leafKey = KeyFactory.getInstance("RSA")
                .generatePrivate(new java.security.spec.PKCS8EncodedKeySpec(
                        derOf(new File(dir, "leaf.key.pem"))));
        java.security.KeyStore ks = java.security.KeyStore.getInstance("PKCS12");
        ks.load(null, null);
        ks.setKeyEntry("k", leafKey, "pw".toCharArray(),
                new java.security.cert.Certificate[]{leafX, caX});
        KeyManagerFactory kmf = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
        kmf.init(ks, "pw".toCharArray());
        SSLContext srv = SSLContext.getInstance("TLS");
        srv.init(kmf.getKeyManagers(), null, null);
        SSLServerSocket ss = (SSLServerSocket) srv.getServerSocketFactory()
                .createServerSocket(port);
        System.out.println("在 :" + port + " 上服务，出示 " + leafX.getSubjectX500Principal());
        while (true) {
            try (SSLSocket s = (SSLSocket) ss.accept()) {
                s.startHandshake();
                System.out.println("对面握手成功：" + s.getSession().getCipherSuite()
                        + "  版本 " + s.getSession().getProtocol());
                s.getOutputStream().write("trusted\n".getBytes(StandardCharsets.US_ASCII));
            } catch (Exception e) {
                System.out.println("对面握手失败：" + e.getClass().getSimpleName() + " " + e.getMessage());
            }
        }
    }

    



    private static void check(String hostPort) throws Exception {
        String[] hp = hostPort.split(":");
        TrustManagerFactory tmf = TrustManagerFactory.getInstance(
                TrustManagerFactory.getDefaultAlgorithm());
        tmf.init((java.security.KeyStore) null);          
        SSLContext cli = SSLContext.getInstance("TLS");
        cli.init(null, tmf.getTrustManagers(), new SecureRandom());
        try (SSLSocket c = (SSLSocket) cli.getSocketFactory()
                .createSocket(hp[0], Integer.parseInt(hp[1]))) {
            c.startHandshake();
            byte[] buf = new byte[16];
            int n = c.getInputStream().read(buf);
            System.out.println("CHECK-OK 系统默认信任库认了这条链："
                    + new String(buf, 0, Math.max(n, 0), StandardCharsets.US_ASCII).trim()
                    + "  对端 " + ((X509Certificate) c.getSession().getPeerCertificates()[0])
                    .getSubjectX500Principal());
        } catch (javax.net.ssl.SSLHandshakeException e) {
            System.out.println("CHECK-FAIL 系统不认（预期在未装 CA 时出现）：" + e.getMessage());
        }
    }

    public static void main(String[] args) throws Exception {
        
        
        
        if (args.length >= 3 && args[0].equals("--serve")) {
            File dir = new File(args.length > 3 ? args[3] : "out/pem");
            serve(Integer.parseInt(args[1]), dir);
            return;
        }
        if (args.length >= 2 && args[0].equals("--check")) {
            check(args[1]);
            return;
        }
        File dir = new File(args.length > 0 ? args[0] : "out/pem");
        dir.mkdirs();
        String[] HOSTS = {"exp460-sdorica.dragonest.com", "account.dragonest.com",
                "auth.thirdptf.dragonest.com", "exp-dl.sdorica.dragonest.com",
                "exp-sermo-sdorica.dragonest.com", "exp-dl.sdorica.cn", "exp-dl.sdorica.private"};
        String CA_CN = "pydorica Private Server CA";

        KeyPairGenerator kpg = KeyPairGenerator.getInstance("RSA");
        kpg.initialize(2048);
        KeyPair ca = kpg.generateKeyPair(), leaf = kpg.generateKeyPair();

        byte[] caDer = issue(CA_CN, Collections.<String>emptyList(), Collections.<String>emptyList(),
                true, ca.getPublic(), ca.getPrivate(), CA_CN, ca.getPublic());
        
        
        byte[] leafDer = issue(HOSTS[0], Arrays.asList(HOSTS), Arrays.asList("127.0.0.1"), false,
                leaf.getPublic(), ca.getPrivate(), CA_CN, ca.getPublic());

        pem(dir, "ca.pem", "CERTIFICATE", caDer);
        pem(dir, "leaf.pem", "CERTIFICATE", leafDer);
        pem(dir, "ca.key.pem", "PRIVATE KEY", ca.getPrivate().getEncoded());
        pem(dir, "leaf.key.pem", "PRIVATE KEY", leaf.getPrivate().getEncoded());
        System.out.println("写出 4 个文件到 " + dir.getAbsolutePath());

        
        X509Certificate caX = parse(caDer), leafX = parse(leafDer);
        System.out.println("CA   : " + caX.getSubjectX500Principal());
        System.out.println("叶子 : " + leafX.getSubjectX500Principal() + "  SAN=" + leafX.getSubjectAlternativeNames());
        
        boolean ip7 = false, dnsHasIp = false;
        for (List<?> e : leafX.getSubjectAlternativeNames()) {
            int tag = (Integer) e.get(0);
            if (tag == 7 && "127.0.0.1".equals(e.get(1))) {
                ip7 = true;
            }
            if (tag == 2 && "127.0.0.1".equals(e.get(1))) {
                dnsHasIp = true;
            }
        }
        if (!ip7 || dnsHasIp) {
            throw new AssertionError("iPAddress 没按 tag 7 写回来（ip7=" + ip7
                    + " 而当 dNSName 写了的有=" + dnsHasIp + "）—— 客户端比 IP 时那条不算数");
        }
        System.out.println("SAN 里那条 127.0.0.1 是 iPAddress(tag 7)、不是 dNSName ✓");
        if (caX.getBasicConstraints() < 0) {
            throw new AssertionError("CA 的 basicConstraints 没被认出来");
        }
        if (leafX.getBasicConstraints() != -1) {
            throw new AssertionError("叶子被认成了 CA");
        }
        caX.verify(caX.getPublicKey());
        leafX.verify(caX.getPublicKey());
        System.out.println("签名自验：CA 自签 ✓  叶子由 CA 签 ✓");

        
        java.security.KeyStore ks = java.security.KeyStore.getInstance("PKCS12");
        ks.load(null, null);
        ks.setKeyEntry("k", leaf.getPrivate(), "pw".toCharArray(),
                new java.security.cert.Certificate[]{leafX, caX});
        KeyManagerFactory kmf = KeyManagerFactory.getInstance(
                KeyManagerFactory.getDefaultAlgorithm());
        kmf.init(ks, "pw".toCharArray());
        SSLContext srv = SSLContext.getInstance("TLS");
        srv.init(kmf.getKeyManagers(), null, null);
        SSLServerSocket ss = (SSLServerSocket) srv.getServerSocketFactory().createServerSocket(0);
        int port = ss.getLocalPort();

        java.security.KeyStore ts = java.security.KeyStore.getInstance("PKCS12");
        ts.load(null, null);
        ts.setCertificateEntry("ca", caX);
        TrustManagerFactory tmf = TrustManagerFactory.getInstance(
                TrustManagerFactory.getDefaultAlgorithm());
        tmf.init(ts);
        SSLContext cli = SSLContext.getInstance("TLS");
        cli.init(null, tmf.getTrustManagers(), new SecureRandom());

        Thread t = new Thread(() -> {
            try (SSLSocket s = (SSLSocket) ss.accept()) {
                s.startHandshake();
                s.getOutputStream().write("ok\n".getBytes(StandardCharsets.US_ASCII));
            } catch (Exception e) {
                System.out.println("服务端握手异常：" + e);
            }
        });
        t.start();
        try (SSLSocket c = (SSLSocket) cli.getSocketFactory().createSocket("127.0.0.1", port)) {
            c.startHandshake();
            byte[] got = new byte[3]; int n = c.getInputStream().read(got);
            String s2 = new String(got, 0, Math.max(n, 0), StandardCharsets.US_ASCII).trim();
            System.out.println("TLS 握手成功：读到 \"" + s2 + "\"，对端 "
                    + ((X509Certificate) c.getSession().getPeerCertificates()[0])
                    .getSubjectX500Principal());
        } finally {
            ss.close();
        }
        t.join(3000);
        System.out.println("结论：只用公开 API 就能出可用的 CA + 叶子，并被真实 TLS 栈接受");
    }
}
