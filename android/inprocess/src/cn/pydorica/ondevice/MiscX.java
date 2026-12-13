package cn.pydorica.ondevice;

import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;


















public final class MiscX {

    static final String KEY = "auto_battle_settings";
    static Map<String, Object> settingsSample;

    public static void main(String[] args) throws IOException {
        if (args.length != 3) {
            System.err.println("用法: java MiscX <p_login.json> <settings样本.plain> <向量.jsonl>");
            System.exit(2);
        }
        settingsSample = St.obj(St.obj(Json.parse(read(args[1]))).get("data"));

        int pass = 0, fail = 0;
        for (String line : read(args[2]).split("\n")) {
            if (line.trim().isEmpty()) continue;
            Map<String, Object> v = St.obj(Json.parse(line));
            St st = new St(args[0], St.obj(St.copy(v.get("state"))));
            Map<String, Object> dto = St.obj(v.get("req"));
            String mode = St.s(v.get("mode"));
            String got = "tutorial".equals(mode) ? tutorial(st, dto)
                    : "playerinfo".equals(mode) ? playerinfo(st, dto)
                    : settings(st, dto);
            String want = v.get("resp") == null ? null : St.s(v.get("resp"));
            boolean ok = got == null ? want == null : got.equals(want);
            if (ok) { pass++; continue; }
            fail++;
            System.out.println("FAIL " + St.s(v.get("id")));
            if (want == null || got == null) {
                System.out.println("  一边有输出一边没有：期望 " + (want == null ? "null" : "有")
                        + " 实得 " + (got == null ? "null" : "有"));
            } else {
                int i = 0;
                while (i < want.length() && i < got.length() && want.charAt(i) == got.charAt(i)) i++;
                int lo = Math.max(0, i - 90);
                System.out.println("  长度 期望 " + want.length() + " 实得 " + got.length()
                        + "，第一个不同在第 " + i + " 字符");
                System.out.println("    期望 …" + want.substring(lo, Math.min(want.length(), i + 70)));
                System.out.println("    实得 …" + got.substring(lo, Math.min(got.length(), i + 70)));
            }
        }
        System.out.println("向量 " + (pass + fail) + " 条：逐字符相同 " + pass + " 条、不同 " + fail + " 条");
        if (fail > 0) System.exit(1);
    }

    

    static String tutorial(St st, Map<String, Object> dto) {
        String flag = strOrEmpty(dto.get("flag"));
        if (flag.isEmpty()) return null;
        boolean on = pyBool(dto.get("isOn"));
        Object raw = st.table("tutorialFlags");
        List<Object> flags = new ArrayList<Object>();
        if (raw instanceof List) flags.addAll(St.arr(raw));
        if (on) {
            if (!flags.contains(flag)) flags.add(flag);
        } else {
            flags.remove(flag);                      
        }
        st.put("tutorialFlags", flags);
        Map<String, Object> data = new LinkedHashMap<String, Object>();
        data.put("TutorialFlags", flags);            
        Map<String, Object> root = new LinkedHashMap<String, Object>();
        root.put("data", data);
        return Json.dump(root);
    }

    

    static String playerinfo(St st, Map<String, Object> dto) {
        Object nameObj = dto.get("name"), avatarObj = dto.get("avatarId");
        String name = nameObj == null ? "" : trim(St.s(nameObj));
        String avatar = avatarObj == null ? "" : St.s(avatarObj);
        if (name.isEmpty() && avatar.isEmpty()) return null;
        Map<String, Object> writes = new LinkedHashMap<String, Object>();
        if (!avatar.isEmpty()) {
            List<Object> ids = new ArrayList<Object>();
            Object raw = st.table("avatarIds");
            if (raw instanceof List) for (Object o : St.arr(raw)) ids.add(St.s(o));
            
            if (ids.isEmpty() || !ids.contains(avatar)) return null;
            writes.put("avatarId", avatar);
        }
        if (!name.isEmpty()) writes.put("name", name);
        for (Map.Entry<String, Object> e : writes.entrySet()) st.put(e.getKey(), e.getValue());

        Map<String, Object> data = new LinkedHashMap<String, Object>();
        data.put("Name", writes.containsKey("name") ? writes.get("name") : st.table("name"));
        data.put("AvatarId", writes.containsKey("avatarId") ? writes.get("avatarId")
                : st.table("avatarId"));
        Map<String, Object> root = new LinkedHashMap<String, Object>();
        root.put("data", data);
        return Json.dump(root);
    }

    

    static String settings(St st, Map<String, Object> dto) {
        Object teamId = St.s(dto.get("teamId"));
        Object stored = st.block(KEY);
        Object value = null;
        if (stored instanceof Map) value = St.obj(stored).get(St.s(teamId));
        if (value == null) value = settingsSample.get("setting");   
        Map<String, Object> data = new LinkedHashMap<String, Object>();
        data.put("setting", value);
        Map<String, Object> root = new LinkedHashMap<String, Object>();
        root.put("data", data);
        return Json.dump(root);
    }

    

    
    static boolean pyBool(Object v) {
        if (v == null) return false;
        if (v instanceof Boolean) return ((Boolean) v).booleanValue();
        if (v instanceof Number) return ((Number) v).doubleValue() != 0.0;
        if (v instanceof String) return !((String) v).isEmpty();
        if (v instanceof Map) return !St.obj(v).isEmpty();
        if (v instanceof List) return !St.arr(v).isEmpty();
        return true;
    }

    static String trim(String s) {                       
        int a = 0, b = s.length();
        while (a < b && s.charAt(a) <= ' ') a++;
        while (b > a && s.charAt(b - 1) <= ' ') b--;
        return s.substring(a, b);
    }

    static boolean truthy(Object v) {
        if (v == null) return false;
        if (v instanceof Boolean) return ((Boolean) v).booleanValue();
        return !"".equals(St.s(v)) && !"0".equals(St.s(v));
    }

    static String strOrEmpty(Object v) { return truthy(v) ? St.s(v) : ""; }

    static String read(String p) throws IOException {
        return new String(Files.readAllBytes(Paths.get(p)), Charset.forName("UTF-8"));
    }
}
