package cn.pydorica.ondevice;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.crypto.Cipher;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;





























public final class EnvelopeX {

    private static final int BLOCK = 16;
    private static final Pattern KEY_LINE = Pattern.compile("(?m)^KEY = b'(.*)'");
    
    private static final Pattern ENVELOPE = Pattern.compile("\\{\\s*\"sign\"\\s*:\\s*\"([A-Za-z0-9+/=]+)\"\\s*\\}");

    private EnvelopeX() { }

    public static void main(String[] args) throws Exception {
        if (args.length != 4 || !(args[0].equals("seal") || args[0].equals("unseal"))) {
            System.err.println("用法: java EnvelopeX seal|unseal <probe.py> <in> <out>");
            System.exit(2);
        }
        byte[] key = keyAuto(Paths.get(args[1]));
        byte[] in = Files.readAllBytes(Paths.get(args[2]));
        byte[] out = args[0].equals("unseal") ? unseal(key, in) : seal(key, in);
        Files.write(Paths.get(args[3]), out);
        byte[] plain = args[0].equals("unseal") ? out : in;
        System.out.println("OK " + plain.length + " " + sha256(plain));
    }

    
    static byte[] keyAuto(Path file) throws IOException {
        return keyAuto(new String(Files.readAllBytes(file), "UTF-8"));
    }

    
    static byte[] keyAuto(Blobs blobs, String name) throws IOException {
        return keyAuto(blobs.textOf(name));
    }

    


    private static byte[] keyAuto(String raw) throws IOException {
        if (raw.indexOf("KEY = b'") >= 0) {
            Matcher m = KEY_LINE.matcher(raw);
            if (!m.find()) throw new IllegalStateException("取证脚本里没有 KEY = b'…' 那一行，拒签");
            byte[] k = m.group(1).getBytes("UTF-8");
            if (k.length != 16) {
                throw new IllegalStateException("这把 key 不是 16 字节（AES-128），量到的长度 " + k.length);
            }
            return k;
        }
        String s = raw.trim();
        if (s.length() != 16) {
            throw new IllegalStateException("aes.key 应当是 16 个字符，读到 " + s.length());
        }
        return s.getBytes("UTF-8");
    }

    static byte[] key(Path probe) throws IOException {
        Matcher m = KEY_LINE.matcher(new String(Files.readAllBytes(probe), "UTF-8"));
        if (!m.find()) {
            throw new IllegalStateException("取证脚本里没有 KEY = b'…' 那一行，拒签");
        }
        byte[] key = m.group(1).getBytes("UTF-8");
        if (key.length != 16) {
            throw new IllegalStateException("这把 key 不是 16 字节（AES-128），量到的长度 " + key.length);
        }
        return key;
    }

    static byte[] seal(byte[] key, byte[] plain) throws Exception {
        byte[] iv = new byte[BLOCK];
        new java.security.SecureRandom().nextBytes(iv);
        Cipher c = Cipher.getInstance("AES/CBC/PKCS5Padding");
        c.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key, "AES"), new IvParameterSpec(iv));
        byte[] packed = concat(iv, c.doFinal(plain));
        
        return ("{\"sign\":\"" + java.util.Base64.getEncoder().encodeToString(packed)
                + "\"}").getBytes("UTF-8");
    }

    
    static byte[] unseal(byte[] key, byte[] raw) throws Exception {
        Matcher m = ENVELOPE.matcher(new String(raw, "UTF-8").trim());
        if (!m.matches()) {
            return null;
        }
        byte[] packed = java.util.Base64.getDecoder().decode(m.group(1));
        if (packed.length < BLOCK || packed.length % BLOCK != 0) {
            return null;
        }
        Cipher c = Cipher.getInstance("AES/CBC/PKCS5Padding");
        c.init(Cipher.DECRYPT_MODE, new SecretKeySpec(key, "AES"),
               new IvParameterSpec(Arrays.copyOfRange(packed, 0, BLOCK)));
        return c.doFinal(Arrays.copyOfRange(packed, BLOCK, packed.length));
    }

    static String sha256(byte[] data) throws Exception {
        byte[] d = MessageDigest.getInstance("SHA-256").digest(data);
        StringBuilder sb = new StringBuilder();
        for (byte b : d) {
            sb.append(Character.forDigit((b >> 4) & 0xF, 16)).append(Character.forDigit(b & 0xF, 16));
        }
        return sb.toString();
    }

    private static byte[] concat(byte[] a, byte[] b) {
        byte[] out = Arrays.copyOf(a, a.length + b.length);
        System.arraycopy(b, 0, out, a.length, b.length);
        return out;
    }
}
