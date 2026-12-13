package cn.pydorica.ondevice;

import java.io.File;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.KeyStore;
import java.security.cert.Certificate;
import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;












public final class Keys {

    static final String CA_CN = "pydorica Private Server CA";
    static final String ALIAS = "leaf";

    









    static KeyStore issue(Blobs blobs, File pemDir) throws Exception {
        
        if (blobs != null && blobs.isZip() && blobs.has("ca.pem") && blobs.has("ca.key.pem")
                && blobs.has("leaf.pem") && blobs.has("leaf.key.pem")) {
            return fromBytes(blobs.bytesOf("ca.pem"), blobs.bytesOf("ca.key.pem"),
                    blobs.bytesOf("leaf.pem"), blobs.bytesOf("leaf.key.pem"));
        }
        
        
        
        
        
        List<String> all = new ArrayList<String>(Wire.table.keySet());
        all.addAll(Cdn.hosts);
        if (!Wire.literal.isEmpty()) {
            all.add(Wire.literal);
        }
        return issue(all, pemDir);
    }

    
    private static KeyStore fromBytes(byte[] caPem, byte[] caKey, byte[] leafPem,
                                      byte[] leafKey) throws Exception {
        X509Certificate caX = OnDeviceCa.parse(OnDeviceCa.derOf(caPem));
        X509Certificate leafX = OnDeviceCa.parse(OnDeviceCa.derOf(leafPem));
        java.security.PrivateKey k = java.security.KeyFactory.getInstance("RSA")
                .generatePrivate(new java.security.spec.PKCS8EncodedKeySpec(
                        OnDeviceCa.derOf(leafKey)));
        KeyStore ks = KeyStore.getInstance("PKCS12");
        ks.load(null, null);
        ks.setKeyEntry(ALIAS, k, "pw".toCharArray(),
                new Certificate[]{leafX, caX});
        return ks;
    }

    static byte[] derOf(byte[] pem) { return OnDeviceCa.derOf(pem); }

    
    static KeyStore issue(List<String> wanted, File pemDir) throws Exception {
        File caPem = new File(pemDir, "ca.pem");
        KeyPairGenerator kpg = KeyPairGenerator.getInstance("RSA");
        kpg.initialize(2048);
        KeyPair ca;
        byte[] caDer;
        if (caPem.isFile()) {
            
            ca = null;
            caDer = OnDeviceCa.derOf(caPem);
        } else {
            ca = kpg.generateKeyPair();
            caDer = OnDeviceCa.issue(CA_CN, Collections.<String>emptyList(),
                    Collections.<String>emptyList(), true,
                    ca.getPublic(), ca.getPrivate(), CA_CN, ca.getPublic());
            OnDeviceCa.pem(pemDir, "ca.pem", "CERTIFICATE", caDer);
            OnDeviceCa.pem(pemDir, "ca.key.pem", "PRIVATE KEY", ca.getPrivate().getEncoded());
        }
        PrivateKeyHolder pk = new PrivateKeyHolder(pemDir);
        X509Certificate caX = OnDeviceCa.parse(caDer);

        
        
        List<String> dns = new ArrayList<String>(), ips = new ArrayList<String>();
        for (String h : wanted) {
            (isIp(h) ? ips : dns).add(h.trim());
        }
        Collections.sort(dns);
        Collections.sort(ips);
        if (dns.isEmpty()) {
            
            
            throw new IllegalArgumentException("名单里一条 dNSName 都没有（只有 " + ips
                    + "），CN 没处取");
        }
        
        
        
        
        
        
        if (!ips.isEmpty()) {
            dns.addAll(ips);
            Collections.sort(dns);
        }
        List<String> hosts = tagged(dns, ips);        
        
        
        
        
        
        
        
        
        String cn = ips.isEmpty() ? dns.get(0) : ips.get(0);
        File leafPem = new File(pemDir, "leaf.pem");
        File keyPem = new File(pemDir, "leaf.key.pem");
        
        
        
        boolean reusable = leafPem.isFile() && keyPem.isFile()
                && sans(OnDeviceCa.parse(OnDeviceCa.derOf(leafPem))).equals(hosts)
                && cnOf(OnDeviceCa.parse(OnDeviceCa.derOf(leafPem))).equals(cn);
        byte[] der = reusable ? OnDeviceCa.derOf(leafPem) : null;
        if (!reusable) {
            KeyPair leaf = kpg.generateKeyPair();
            der = OnDeviceCa.issue(cn, dns, ips, false,
                    leaf.getPublic(), pk.key(), CA_CN, caX.getPublicKey());
            OnDeviceCa.pem(pemDir, "leaf.pem", "CERTIFICATE", der);
            OnDeviceCa.pem(pemDir, "leaf.key.pem", "PRIVATE KEY", leaf.getPrivate().getEncoded());
        }
        KeyStore ks = KeyStore.getInstance("PKCS12");
        ks.load(null, null);
        ks.setKeyEntry(ALIAS, java.security.KeyFactory.getInstance("RSA").generatePrivate(
                        new java.security.spec.PKCS8EncodedKeySpec(OnDeviceCa.derOf(keyPem))),
                "pw".toCharArray(), new Certificate[]{OnDeviceCa.parse(der), caX});
        return ks;
    }

    






    static List<String> sans(X509Certificate x) throws java.security.cert.CertificateParsingException {
        List<String> out = new ArrayList<String>();
        for (List<?> e : x.getSubjectAlternativeNames()) {
            int tag = (Integer) e.get(0);
            if (tag == 2) {
                out.add("dns:" + e.get(1));
            } else if (tag == 7) {
                out.add("ip:" + e.get(1));
            }
        }
        Collections.sort(out);
        return out;
    }

    
    static String cnOf(X509Certificate x) {
        String n = x.getSubjectX500Principal().getName();
        for (String part : n.split(",")) {
            if (part.trim().toUpperCase().startsWith("CN=")) {
                return part.trim().substring(3).replace("\"", "");
            }
        }
        return "";
    }

        static boolean isIp(String s) {
        return s.trim().matches("\\d{1,3}(\\.\\d{1,3}){3}");
    }

    
    static List<String> tagged(List<String> dns, List<String> ips) {
        List<String> out = new ArrayList<String>();
        for (String d : dns) {
            out.add("dns:" + d);
        }
        for (String i : ips) {
            out.add("ip:" + i);
        }
        Collections.sort(out);
        return out;
    }

    








    static List<String> sansOf(KeyStore ks) throws Exception {
        java.security.cert.Certificate c = ks.getCertificate(ALIAS);
        if (!(c instanceof X509Certificate)) {
            throw new IllegalStateException("KeyStore 里 " + ALIAS + " 不是 X509 证书");
        }
        return sans((X509Certificate) c);
    }

    







    public static void main(String[] args) throws Exception {
        if (args.length != 3 || !"--mint".equals(args[0])) {
            System.err.println("用法: java Keys --mint <pem目录> <host1,host2,…>");
            System.exit(2);
        }
        File dir = new File(args[1]);
        dir.mkdirs();
        List<String> hosts = new ArrayList<String>();
        for (String h : args[2].split(",")) {
            if (!h.trim().isEmpty()) hosts.add(h.trim());
        }
        KeyStore ks = issue(hosts, dir);
        X509Certificate leaf = (X509Certificate) ks.getCertificate(ALIAS);
        System.out.println("mint 就绪 " + dir.getPath() + "  CA=ca.pem  叶子 SAN=" + sans(leaf));
    }

    
    static final class PrivateKeyHolder {
        private final java.security.PrivateKey k;

        PrivateKeyHolder(File pemDir) throws Exception {
            File f = new File(pemDir, "ca.key.pem");
            k = java.security.KeyFactory.getInstance("RSA").generatePrivate(
                    new java.security.spec.PKCS8EncodedKeySpec(OnDeviceCa.derOf(f)));
        }

        java.security.PrivateKey key() { return k; }
    }

    private Keys() { }
}
