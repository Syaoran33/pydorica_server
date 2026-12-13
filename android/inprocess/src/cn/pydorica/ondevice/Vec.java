package cn.pydorica.ondevice;















final class Vec {

    private Vec() { }

    
    static String checkFile(St st, String want) {
        String got = Json.dump(st.full());
        if (want == null) return got == null ? null : "向量没带 after_file，这一档没比";
        if (want.equals(got)) return null;
        int i = 0;
        while (i < want.length() && i < got.length() && want.charAt(i) == got.charAt(i)) i++;
        int lo = Math.max(0, i - 70);
        return "状态文件不同（期望长度 " + want.length() + " 实得 " + got.length()
                + "，第 " + i + " 字符起）\n    期望 …"
                + want.substring(lo, Math.min(want.length(), i + 80))
                + "\n    实得 …" + got.substring(lo, Math.min(got.length(), i + 80));
    }
}
