package cn.pydorica.ondevice;

import java.nio.file.Files;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.util.LinkedHashMap;
import java.util.Map;















public final class LoginSlice {

    private LoginSlice() { }

    @SuppressWarnings("unchecked")
    public static void main(String[] args) throws Exception {
        if (args.length != 3) {
            System.err.println("用法: java LoginSlice <p_login.json> <state.json|-> <out.bin>");
            System.exit(2);
        }
        Map<String, Object> doc = (Map<String, Object>) Json.parse(read(args[0]));
        Map<String, Object> state = "-".equals(args[1])
                ? null : (Map<String, Object>) Json.parse(read(args[1]));
        byte[] out = loginBytes(doc, state);
        Files.write(Paths.get(args[2]), out);
        System.out.println("OK " + out.length + " " + sha256(out));
    }

    



    @SuppressWarnings("unchecked")
    public static byte[] loginBytes(Map<String, Object> doc, Map<String, Object> state)
            throws java.io.IOException {
        Map<String, Object> copy = (Map<String, Object>) St.copy(doc);
        Map<String, Object> data = (Map<String, Object>) copy.get("data");
        if (state != null) {
            Object overlay = state.get("login");
            if (overlay instanceof Map) {
                data.putAll((Map<String, Object>) overlay);   
            }
        }
        return Json.dump(copy).getBytes("UTF-8");
    }

    private static String read(String path) throws java.io.IOException {
        return new String(Files.readAllBytes(Paths.get(path)), "UTF-8");
    }

    private static String sha256(byte[] data) throws Exception {
        byte[] d = MessageDigest.getInstance("SHA-256").digest(data);
        StringBuilder sb = new StringBuilder();
        for (byte b : d) {
            sb.append(Character.forDigit((b >> 4) & 0xF, 16)).append(Character.forDigit(b & 0xF, 16));
        }
        return sb.toString();
    }
}
