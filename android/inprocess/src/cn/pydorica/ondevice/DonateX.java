package cn.pydorica.ondevice;

import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
















public final class DonateX {

    static final List<String> SENT = Arrays.asList("coin", "freeGem", "medal", "paidGem", "ring", "soul");
    static List<String> plains;

    public static void main(String[] args) throws IOException {
        if (args.length != 3) {
            System.err.println("用法: java DonateX <p_login.json> <donate.plains.jsonl> <向量.jsonl>");
            System.exit(2);
        }
        plains = new ArrayList<String>();
        for (String line : read(args[1]).split("\n")) {
            if (!line.trim().isEmpty()) plains.add(line);
        }

        int pass = 0, fail = 0;
        for (String line : read(args[2]).split("\n")) {
            if (line.trim().isEmpty()) continue;
            Map<String, Object> v = St.obj(Json.parse(line));
            St st = new St(args[0], St.obj(St.copy(v.get("state"))));
            String got;
            try {
                got = handle(st, St.obj(v.get("req")));
            } catch (IllegalStateException e) {
                
                
                fail++;
                System.out.println("FAIL " + St.s(v.get("id")) + " 抛：" + e.getMessage());
                continue;
            }
            String want = v.get("resp") == null ? null : St.s(v.get("resp"));
            if (got != null && got.equals(want)) {
                String bad = Vec.checkFile(st, St.s(v.get("after_file")));
                if (bad != null) {
                    System.out.println("FAIL(写侧) " + St.s(v.get("id")) + "  ::  " + bad);
                    fail++;
                    continue;
                }
                pass++;
                continue;
            }
            fail++;
            System.out.println("FAIL " + St.s(v.get("id")));
            int i = 0;
            if (want != null && got != null) {
                while (i < want.length() && i < got.length() && want.charAt(i) == got.charAt(i)) i++;
                int lo = Math.max(0, i - 90);
                System.out.println("  长度 期望 " + want.length() + " 实得 " + got.length()
                        + "，第一个不同在第 " + i + " 字符");
                System.out.println("    期望 …" + want.substring(lo, Math.min(want.length(), i + 70)));
                System.out.println("    实得 …" + got.substring(lo, Math.min(got.length(), i + 70)));
            } else {
                System.out.println("  一边有输出一边没有");
            }
        }
        System.out.println("向量 " + (pass + fail) + " 条：逐字符相同 " + pass + " 条、不同 " + fail + " 条");
        if (fail > 0) System.exit(1);
    }

    static String handle(St st, Map<String, Object> dto) {
        if (!dto.containsKey("coin") && !dto.containsKey("ring")) {
            Map<String, Object> data = new LinkedHashMap<String, Object>();
            data.put("data", rates());
            return Json.dump(data);
        }
        long coin = z(dto.get("coin")), ring = z(dto.get("ring"));
        Object docGuildId = st.table("guildId");
        if (!St.s(docGuildId).equals(St.s(dto.get("guildId")))) {
            throw new IllegalStateException("guildId 对不上：请求 " + St.s(dto.get("guildId")));
        }
        Map<String, Object> cur = St.obj(St.copy(st.map("currencies")));
        Map<String, Object> rates = rates();
        long[] spent = {coin, ring};
        String[] names = {"coin", "ring"};
        for (int i = 0; i < 2; i++) {
            Map<String, Object> cell = St.obj(cur.get(names[i]));
            if (cell == null || z(cell.get("current")) < spent[i]) {
                throw new IllegalStateException(names[i] + " 不够捐：要 " + spent[i]);
            }
            cell.put("current", Long.valueOf(z(cell.get("current")) - spent[i]));
        }
        Map<String, Object> guild = new LinkedHashMap<String, Object>(st.map("guild"));
        double rateCoin = ((Number) rates.get("coinToPrestige")).doubleValue();
        double rateRing = ((Number) rates.get("ringToPrestige")).doubleValue();
        long gain = (long) Math.rint(coin * rateCoin + ring * rateRing);   
        long prestige = z(st.table("prestige")) + gain;
        Object donateBlock = st.block("donate");
        long week = donateBlock instanceof Map && St.obj(donateBlock).get("weekPrestige") != null
                ? z(St.obj(donateBlock).get("weekPrestige")) : 0L;

        Map<String, Object> currencies = new LinkedHashMap<String, Object>();
        for (String k : SENT) currencies.put(k, cur.get(k));
        Map<String, Object> out = new LinkedHashMap<String, Object>();
        out.put("prestige", Long.valueOf(prestige));
        out.put("weekPrestige", Long.valueOf(week + gain));
        out.put("currencies", currencies);
        out.put("donateCoin", Long.valueOf(z(guild.get("donateCoin")) + coin));
        out.put("donateRing", Long.valueOf(z(guild.get("donateRing")) + ring));
        out.put("weekDonateCoin", Long.valueOf(z(guild.get("weekDonateCoin")) + coin));
        out.put("weekDonateRing", Long.valueOf(z(guild.get("weekDonateRing")) + ring));
        
        
        
        st.put("currencies", cur);
        st.put("prestige", Long.valueOf(prestige));
        Map<String, Object> g2 = new LinkedHashMap<String, Object>(st.map("guild"));
        g2.put("donateCoin", out.get("donateCoin"));
        g2.put("donateRing", out.get("donateRing"));
        g2.put("weekDonateCoin", out.get("weekDonateCoin"));
        g2.put("weekDonateRing", out.get("weekDonateRing"));
        st.put("guild", g2);
        Map<String, Object> block = new LinkedHashMap<String, Object>();
        block.put("weekPrestige", out.get("weekPrestige"));
        st.putBlock("donate", block);        

        Map<String, Object> root = new LinkedHashMap<String, Object>();
        root.put("data", out);
        return Json.dump(root);
    }

    
    static Map<String, Object> rates() {
        for (String plain : plains) {
            Map<String, Object> data = St.obj(St.obj(Json.parse(plain)).get("data"));
            if (data != null && data.size() == 2) return data;
        }
        throw new IllegalStateException("盘上没有 /guild/donate 的 POST 样本");
    }

    static long z(Object v) {
        if (v == null) return 0L;
        if (v instanceof String) {
            String s = ((String) v).trim();
            return s.isEmpty() ? 0L : Long.parseLong(s);
        }
        if (v instanceof Double) return ((Double) v).longValue();
        return St.l(v);
    }

    static String read(String p) throws IOException {
        return new String(Files.readAllBytes(Paths.get(p)), Charset.forName("UTF-8"));
    }
}
