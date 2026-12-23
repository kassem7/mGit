package com.kassem.skymanv2.accounting;

import java.io.IOException;
import java.util.List;
import java.util.Map;

/** يحفظ سكربت التعبئة في System > Scripts على الراوتر، ويجدوله، ويشغله فوراً. */
final class RouterSetup {
    private RouterSetup() {}

    static final String NAME = "kasman-refill", EVERY = "30s";
    private static final String POLICY = "=policy=ftp,read,write,policy,test";

    static boolean v7(RawApi r) throws IOException {
        List<Map<String, String>> l = r.call("/system/resource/print", "=.proplist=version");
        return l.isEmpty() || !l.get(0).getOrDefault("version", "7").startsWith("6.");
    }

    /** يعيد آخر حالة كتبها السكربت بعد تشغيله على الراوتر. */
    static String install(RawApi r, String source) throws IOException {
        put(r, "/system/script", "=source=" + source, POLICY);
        // نمسح الحالة القديمة حتى لا نقرأ نتيجة نسخة سابقة
        for (Map<String, String> m : status(r)) r.call("/system/script/environment/remove", "=.id=" + m.get(".id"));
        // المجدول يشغله خلال ثوانٍ، ثم نعيده إلى الفترة المعتادة بعد أول نتيجة
        schedule(r, "3s");
        try {
            for (long end = System.currentTimeMillis() + 45_000; System.currentTimeMillis() < end; ) {
                Thread.sleep(1500);
                for (Map<String, String> m : status(r)) if (!m.getOrDefault("value", "").isEmpty()) return m.get("value");
            }
            return "";
        } catch (InterruptedException e) { throw new IOException(e); }
        finally { schedule(r, EVERY); }
    }

    private static void schedule(RawApi r, String interval) throws IOException {
        put(r, "/system/scheduler", "=interval=" + interval, "=on-event=/system script run " + NAME, "=disabled=no", POLICY);
    }

    static void remove(RawApi r) throws IOException {
        for (String path : new String[]{"/system/scheduler", "/system/script"})
            for (Map<String, String> m : r.call(path + "/print", "=.proplist=.id", "?name=" + NAME)) r.call(path + "/remove", "=.id=" + m.get(".id"));
    }

    private static List<Map<String, String>> status(RawApi r) throws IOException {
        return r.call("/system/script/environment/print", "=.proplist=.id,value", "?name=" + RouterScript.STATUS);
    }

    private static void put(RawApi r, String path, String... fields) throws IOException {
        List<Map<String, String>> old = r.call(path + "/print", "=.proplist=.id", "?name=" + NAME);
        String[] w = new String[fields.length + 2];
        w[0] = path + (old.isEmpty() ? "/add" : "/set");
        w[1] = old.isEmpty() ? "=name=" + NAME : "=.id=" + old.get(0).get(".id");
        System.arraycopy(fields, 0, w, 2, fields.length);
        r.call(w);
    }
}
