package cn.pydorica.ondevice;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

























public final class Json {

    private Json() { }

    








    public static void main(String[] args) throws Exception {
        String all = new String(java.nio.file.Files.readAllBytes(
                java.nio.file.Paths.get(args[0])), java.nio.charset.Charset.forName("UTF-8"));
        for (String line : all.split("\n")) {
            if (line.trim().isEmpty()) continue;
            double d = Double.parseDouble(line.trim());
            System.out.println(pyRepr(d) + "\t" + dump(Double.valueOf(d)));
        }
    }

    

    public static Object parse(String text) {
        int[] at = {0};
        skipWs(text, at);
        Object v = value(text, at);
        skipWs(text, at);
        if (at[0] != text.length()) {
            throw new IllegalArgumentException("JSON 后面还有东西（位置 " + at[0] + "）");
        }
        return v;
    }

    private static Object value(String s, int[] at) {
        char c = s.charAt(at[0]);
        switch (c) {
            case '{': return object(s, at);
            case '[': return array(s, at);
            case '"': return string(s, at);
            case 't': expect(s, at, "true"); return Boolean.TRUE;
            case 'f': expect(s, at, "false"); return Boolean.FALSE;
            case 'n': expect(s, at, "null"); return null;
            default: return number(s, at);
        }
    }

    private static Map<String, Object> object(String s, int[] at) {
        Map<String, Object> out = new LinkedHashMap<String, Object>();
        at[0]++;                                     
        skipWs(s, at);
        if (s.charAt(at[0]) == '}') { at[0]++; return out; }
        while (true) {
            skipWs(s, at);
            String key = string(s, at);
            skipWs(s, at);
            if (s.charAt(at[0]) != ':') throw err(s, at, "要冒号");
            at[0]++;
            skipWs(s, at);
            out.put(key, value(s, at));              
            skipWs(s, at);
            char c = s.charAt(at[0]++);
            if (c == '}') return out;
            if (c != ',') throw err(s, at, "要逗号或右括号");
        }
    }

    private static List<Object> array(String s, int[] at) {
        List<Object> out = new ArrayList<Object>();
        at[0]++;
        skipWs(s, at);
        if (s.charAt(at[0]) == ']') { at[0]++; return out; }
        while (true) {
            skipWs(s, at);
            out.add(value(s, at));
            skipWs(s, at);
            char c = s.charAt(at[0]++);
            if (c == ']') return out;
            if (c != ',') throw err(s, at, "要逗号或右方括号");
        }
    }

    private static String string(String s, int[] at) {
        if (s.charAt(at[0]) != '"') throw err(s, at, "要左引号");
        at[0]++;
        StringBuilder sb = new StringBuilder();
        while (true) {
            char c = s.charAt(at[0]++);
            if (c == '"') return sb.toString();
            if (c != '\\') { sb.append(c); continue; }
            char e = s.charAt(at[0]++);
            if (e == 'u') {
                sb.append((char) Integer.parseInt(s.substring(at[0], at[0] + 4), 16));
                at[0] += 4;
            } else if (e == 'n') sb.append('\n');
            else if (e == 't') sb.append('\t');
            else if (e == 'r') sb.append('\r');
            else if (e == 'b') sb.append('\b');
            else if (e == 'f') sb.append('\f');
            else if (e == '/') sb.append('/');
            else if (e == '"') sb.append('"');
            else if (e == '\\') sb.append('\\');
            else throw err(s, at, "不认识的转义 \\" + e);
        }
    }

    private static Object number(String s, int[] at) {
        int start = at[0];
        while (at[0] < s.length() && "+-.eE0123456789".indexOf(s.charAt(at[0])) >= 0) at[0]++;
        String tok = s.substring(start, at[0]);
        boolean real = tok.indexOf('.') >= 0 || tok.indexOf('e') >= 0 || tok.indexOf('E') >= 0;
        if (!real) {
            long v = Long.parseLong(tok);
            if (String.valueOf(v).equals(tok)) return Long.valueOf(v);
            throw new IllegalArgumentException("这个整数超出 long，得换 BigInteger 而不是掉精度：" + tok);
        }
        return Double.valueOf(Double.parseDouble(tok));
    }

    

    
    public static String dump(Object v) {
        StringBuilder sb = new StringBuilder();
        write(v, sb, false);
        return sb.toString();
    }

    







    





    public static String dumpFile(Object v) {
        StringBuilder sb = new StringBuilder();
        write(v, sb, false, false);
        return sb.toString();
    }

    public static String dumpAscii(Object v) {
        StringBuilder sb = new StringBuilder();
        write(v, sb, true);
        return sb.toString();
    }

    @SuppressWarnings("unchecked")
    private static void write(Object v, StringBuilder sb, boolean ascii) {
        write(v, sb, ascii, true);
    }

    @SuppressWarnings("unchecked")
    private static void write(Object v, StringBuilder sb, boolean ascii, boolean compact) {
        if (v == null) { sb.append("null"); return; }
        if (v instanceof Map) {
            sb.append('{');
            boolean first = true;
            for (Map.Entry<String, Object> e : ((Map<String, Object>) v).entrySet()) {
                
                
                
                if (!first) { sb.append(','); if (!compact) sb.append(' '); }
                first = false;
                quote(e.getKey(), sb, ascii);
                sb.append(':');
                if (!compact) sb.append(' ');
                write(e.getValue(), sb, ascii, compact);
            }
            sb.append('}');
            return;
        }
        if (v instanceof List) {
            sb.append('[');
            boolean first = true;
            for (Object x : (List<Object>) v) {
                if (!first) { sb.append(','); if (!compact) sb.append(' '); }
                first = false;
                write(x, sb, ascii, compact);
            }
            sb.append(']');
            return;
        }
        if (v instanceof String) { quote((String) v, sb, ascii); return; }
        if (v instanceof Boolean) { sb.append(((Boolean) v) ? "true" : "false"); return; }
        if (v instanceof Long || v instanceof Integer) { sb.append(v.toString()); return; }
        if (v instanceof Double) { sb.append(pyRepr(((Double) v).doubleValue())); return; }
        throw new IllegalArgumentException("不认识的值类型：" + v.getClass().getName());
    }

    private static void quote(String s, StringBuilder sb, boolean ascii) {
        sb.append('"');
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '"' || c == '\\') { sb.append('\\').append(c); continue; }
            if (c == '\b') { sb.append("\\b"); continue; }
            if (c == '\f') { sb.append("\\f"); continue; }
            if (c == '\n') { sb.append("\\n"); continue; }
            if (c == '\r') { sb.append("\\r"); continue; }
            if (c == '\t') { sb.append("\\t"); continue; }
            if (ascii && c > 0x7e) {   
                sb.append("\\u");
                String hx = Integer.toHexString(c);
                for (int q = hx.length(); q < 4; q++) sb.append('0');
                sb.append(hx);
                continue;
            }
            if (c < 0x20) {
                sb.append("\\u");
                String hex = Integer.toHexString(c);
                for (int p = hex.length(); p < 4; p++) sb.append('0');
                sb.append(hex);                       
                continue;
            }
            sb.append(c);                             
        }
        sb.append('"');
    }

    






    static String pyRepr(double d) {
        if (Double.isNaN(d) || Double.isInfinite(d)) {
            throw new IllegalArgumentException("JSON 里没有 NaN/Infinity，出现就是上游数据不对：" + d);
        }
        for (int p = 1; p <= 17; p++) {
            String s = String.format(java.util.Locale.US, "%." + p + "g", d);
            if (Double.parseDouble(s) == d) return pyFormat(s, d);
        }
        return pyFormat(String.format(java.util.Locale.US, "%.17g", d), d);
    }

    
    private static String pyFormat(String g, double d) {
        boolean neg = d < 0;
        String body = neg ? g.substring(1) : g;
        String mant;
        int exp;
        int e = body.indexOf('e');
        if (e < 0) {                                   
            int dot = body.indexOf('.');
            String digits = (dot < 0 ? body : body.substring(0, dot) + body.substring(dot + 1))
                    .replaceFirst("^0+", "");
            int lead = dot < 0 ? body.length() : dot;
            exp = body.startsWith("0.") ? -(int) Math.ceil(countZeros(body)) : lead - 1;
            mant = digits;
        } else {
            mant = body.substring(0, e);
            exp = Integer.parseInt(body.substring(e + 1));
            int dot = mant.indexOf('.');
            if (dot >= 0) {
                
                
                
                
                mant = mant.substring(0, dot) + mant.substring(dot + 1);
            }
        }
        mant = trimZeros(mant);
        String sign = neg ? "-" : "";
        double a = Math.abs(d);
        if (a != 0.0 && (a >= 1e16 || a < 1e-4)) {     
            StringBuilder sb = new StringBuilder(sign).append(head(mant)).append('e');
            sb.append(exp >= 0 ? "+" : "-");
            int e2 = Math.abs(exp);
            if (e2 < 10) sb.append('0');
            sb.append(e2);
            return sb.toString();
        }
        return fixed(sign, mant, exp);
    }

    private static double countZeros(String body) {
        int i = body.indexOf('.');
        int n = 0;
        String frac = body.substring(i + 1);
        while (n < frac.length() && frac.charAt(n) == '0') n++;
        return n + 1;
    }

    private static String fixed(String sign, String mant, int exp) {
        if (exp >= 0) {
            int keep = exp + 1;
            if (mant.length() <= keep) {
                StringBuilder sb = new StringBuilder(mant);
                for (int i = mant.length(); i < keep; i++) sb.append('0');
                return sign + sb + ".0";
            }
            return sign + mant.substring(0, keep) + "." + mant.substring(keep);
        }
        StringBuilder sb = new StringBuilder(sign).append("0.");
        for (int i = 0; i > exp + 1; i--) sb.append('0');
        return sb.append(mant).toString();
    }

    private static String head(String mant) {
        int dot = mant.indexOf('.');
        String all = dot < 0 ? mant : mant.substring(0, dot) + mant.substring(dot + 1);
        all = trimZeros(all);
        return all.length() == 1 ? all : all.substring(0, 1) + "." + all.substring(1);
    }

    private static String trimZeros(String s) {
        String out = s;
        if (out.indexOf('.') >= 0) {
            while (out.endsWith("0")) out = out.substring(0, out.length() - 1);
            if (out.endsWith(".")) out = out.substring(0, out.length() - 1);
        }
        return out;
    }

    

    private static void skipWs(String s, int[] at) {
        while (at[0] < s.length() && " \t\n\r".indexOf(s.charAt(at[0])) >= 0) at[0]++;
    }

    private static void expect(String s, int[] at, String word) {
        if (!s.startsWith(word, at[0])) throw err(s, at, "要 " + word);
        at[0] += word.length();
    }

    private static IllegalArgumentException err(String s, int[] at, String want) {
        return new IllegalArgumentException("JSON 解析在第 " + at[0] + " 个字符出问题（" + want + "）："
                + s.substring(Math.max(0, at[0] - 20), Math.min(s.length(), at[0] + 20)));
    }
}
