package com.kassem.skymanv2.accounting;

import static com.kassem.skymanv2.accounting.Tr.t;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONObject;

import java.security.SecureRandom;
import java.util.Locale;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/**
 * الشبكة التي يتصل بها هذا الهاتف: قاعدة بيانات على حساب جوجل المدير نفسه.
 * القاعدة المركزية لا تعرف عنها إلا عنوانها، ويُطلب برمز الشبكة مرة واحدة.
 */
final class Net {
    private Net() {}

    static final String LETTERS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";

    private static SharedPreferences prefs(Context c) { return com.kassem.licence.Vault.prefs(c, "Network"); }

    static void restore(Context c) {
        if (!Fire.configured()) return;
        SharedPreferences p = prefs(c);
        String project = p.getString("project", null);
        if (project != null) Fire.use(c, project, p.getString("key", ""), p.getString("app", ""));
    }

    /** code فارغ: قاعدة جديدة لم يُنشأ مديرها بعد. */
    static void set(Context c, String project, String key, String app, String code) {
        prefs(c).edit().putString("project", project).putString("key", key).putString("app", app)
                .putString("code", code).putBoolean("waiting", code.isEmpty()).commit();
        Fire.use(c, project, key, app);
    }

    static void leave(Context c) {
        Session.signOut(c);
        prefs(c).edit().clear().commit();
        Fire.useCentral();
    }

    /** القاعدة مربوطة وتنتظر إنشاء حساب المدير. */
    static boolean waiting(Context c) { return Fire.linked() && prefs(c).getBoolean("waiting", false); }
    static void founded(Context c) { prefs(c).edit().putBoolean("waiting", false).commit(); }

    /** ربط يدوي بقاعدة لها مدير من قبل: نأخذ رمزها منها بعد دخوله. */
    static void recall(Context c) {
        if (!waiting(c)) return;
        Fire.db().document("config/main").get(com.google.firebase.firestore.Source.SERVER).addOnSuccessListener(d -> {
            String code = d.getString("code");
            if (code != null) prefs(c).edit().putString("code", code).putBoolean("waiting", false).commit();
        });
    }

    static String label(Context c) {
        String s = prefs(c).getString("code", "");
        return s.length() == 8 ? s.substring(0, 4) + "-" + s.substring(4) : t("جديدة");
    }

    static String clean(String code) { return code.toUpperCase(Locale.US).replaceAll("[^A-Z0-9]", ""); }

    static void join(Context c, String typed, Consumer<String> done) {
        String code = clean(typed);
        if (!code.matches("[" + LETTERS + "]{8}")) { done.accept(t("رمز الشبكة غير صحيح. هو 8 أحرف وأرقام مثل ABCD-2345")); return; }
        background(() -> {
            JSONObject f = Cloud.lookup(code);
            if (f == null) return t("لا توجد شبكة بهذا الرمز. تأكد منه مع المدير.");
            String[] v = new String[3];
            for (int i = 0; i < 3; i++) v[i] = f.getJSONObject(new String[]{"project", "key", "app"}[i]).getString("stringValue");
            return v;
        }, (v, err) -> {
            if (err != null) { done.accept(t("تعذر الوصول إلى الشبكة. تأكد من الإنترنت.")); return; }
            if (v instanceof String) { done.accept((String) v); return; }
            String[] a = (String[]) v;
            set(c, a[0], a[1], a[2], code);
            done.accept(null);
        });
    }

    /** ينشر عنوان القاعدة برمز جديد، أو يعيد الرمز إن نُشر في محاولة سابقة. */
    static void publish(Context c, BiConsumer<String, String> done) {
        SharedPreferences p = prefs(c);
        String had = p.getString("code", "");
        if (!had.isEmpty()) { done.accept(had, null); return; }
        background(() -> {
            SecureRandom r = new SecureRandom();
            StringBuilder b = new StringBuilder();
            while (b.length() < 8) b.append(LETTERS.charAt(r.nextInt(LETTERS.length())));
            Cloud.publish(b.toString(), Fire.projectId(), Fire.apiKey(), p.getString("app", ""));
            return b.toString();
        }, (v, err) -> {
            if (err != null) { done.accept(null, t("تعذر حجز رمز الشبكة. تأكد من الإنترنت وأعد المحاولة.\n\n{0}", err.getMessage())); return; }
            p.edit().putString("code", (String) v).commit();
            done.accept((String) v, null);
        });
    }

    interface Job { Object run() throws Exception; }

    static void background(Job j, BiConsumer<Object, Exception> done) {
        Handler main = new Handler(Looper.getMainLooper());
        new Thread(() -> {
            Object v = null;
            Exception e = null;
            try { v = j.run(); } catch (Exception x) { e = x; }
            Object value = v;
            Exception error = e;
            main.post(() -> done.accept(value, error));
        }).start();
    }
}
