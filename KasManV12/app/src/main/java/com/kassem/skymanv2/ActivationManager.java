package com.kassem.skymanv2;

import static com.kassem.skymanv2.accounting.Tr.t;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.widget.TextView;

import com.kassem.licence.LicenceCode;
import com.kassem.licence.Vault;
import com.kassem.skymanv2.accounting.ActivationActivity;
import com.kassem.skymanv2.accounting.Fire;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;

/**
 * حالة تفعيل هذا الجهاز.
 * التفعيل كود موقّع من المالك ويُتحقق من توقيعه في كل مرة، فلا يفيد تعديل الملفات المحفوظة.
 * والإنترنت يضيف: تفعيل تلقائي دون كتابة كود، وإيقاف جهاز، وتجربة لا تتجدد بإعادة التثبيت، ووقتاً لا يتأثر بساعة الهاتف.
 */
public final class ActivationManager {
    private ActivationManager() {}

    public enum State { FOREVER, STORE, ACTIVE, TRIAL, NEED_ONLINE, TRIAL_OVER, EXPIRED, REVOKED, FAKE }

    public static final class Status {
        public final State state;
        public final int days;    // المتبقي
        public final long until;
        Status(State s, int days, long until) { state = s; this.days = days; this.until = until; }
        public boolean allowed() { return state == State.FOREVER || state == State.STORE || state == State.ACTIVE || state == State.TRIAL; }
        /** لا يحتاج تنبيهاً: دائم، أو يتجدد من المتجر، أو باقٍ منه أكثر من days. */
        public boolean calm(int days) { return state == State.FOREVER || state == State.STORE || state == State.ACTIVE && this.days > days; }
    }

    static final long DAY = 86_400_000L;
    static final int TRIAL_DAYS = 7;
    /** تجربة لم يؤكدها الخادم بعد. */
    static final int OFFLINE_DAYS = 1;
    /** اشتراك المتجر يبقى يعمل هذه المدة دون أن نستطيع سؤال Google Play. */
    static final int STORE_OFFLINE_DAYS = 14;
    private static final long SYNC_EVERY = 3_600_000L;
    static String base = "https://firestore.googleapis.com/v1/";

    private static Boolean genuine;
    private static final List<Runnable> watchers = new ArrayList<>();

    private static SharedPreferences prefs(Context c) { return Vault.prefs(c, "Licence"); }

    public static String device(Context c) {
        return LicenceCode.device(Settings.Secure.getString(c.getContentResolver(), Settings.Secure.ANDROID_ID));
    }

    /** إرجاع ساعة الهاتف لا يعيد الأيام: لا نرجع قبل آخر وقت رأيناه. */
    private static long now(SharedPreferences p) {
        long t = System.currentTimeMillis(), seen = p.getLong("seen", 0);
        if (t < seen - 3_600_000L) return seen;
        if (t > seen + 600_000L) p.edit().putLong("seen", t).apply();
        return Math.max(t, seen);
    }

    public static Status status(Context c) {
        if (!genuine(c)) return new Status(State.FAKE, 0, 0);
        SharedPreferences p = prefs(c);
        long now = now(p);
        long store = p.getLong("store", 0);
        if (store > now) return p.getBoolean("storeRenews", false) ? new Status(State.STORE, 0, store) : new Status(State.ACTIVE, days(store - now), store);
        if (p.getBoolean("revoked", false)) return new Status(State.REVOKED, 0, 0);
        LicenceCode l = LicenceCode.find(p.getString("code", null), device(c));
        if (l != null) {
            if (l.forever()) return new Status(State.FOREVER, 0, 0);
            long left = l.expiresAt() - now;
            return new Status(left > 0 ? State.ACTIVE : State.EXPIRED, days(left), l.expiresAt());
        }
        long start = p.getLong("trial", 0);
        if (start == 0) p.edit().putLong("trial", start = now).apply();
        boolean sure = p.getBoolean("trialSure", false) || !Fire.configured();
        long end = start + TRIAL_DAYS * DAY;
        if (now >= end) return new Status(State.TRIAL_OVER, 0, end);
        if (!sure && now >= start + OFFLINE_DAYS * DAY) return new Status(State.NEED_ONLINE, 0, end);
        return new Status(State.TRIAL, days(end - now), end);
    }

    /** ما تسمح به مشتريات Google Play: 0 لا شيء. renews اشتراك يتجدد، وإلا فمدة تنتهي في until. */
    static void store(Context c, long until, boolean renews) {
        prefs(c).edit().putLong("store", until).putBoolean("storeRenews", renews).apply();
        changed();
    }

    private static int days(long ms) { return ms <= 0 ? 0 : (int) ((ms + DAY - 1) / DAY); }

    public static boolean isUserAuthorized(Context c) { return status(c).allowed(); }

    /** null عند النجاح، وإلا سبب الرفض. يقبل رسالة المالك كاملة. */
    public static String activate(Context c, String message) {
        LicenceCode l = LicenceCode.find(message, device(c));
        if (l == null) return LicenceCode.looksLike(message) ? t("هذا الكود لجهاز آخر أو غير صحيح. أرسل كود جهازك للحصول على كود يخصه.") : t("لم نجد كود تفعيل في النص. انسخ الرسالة كاملة.");
        SharedPreferences p = prefs(c);
        if (l.expiresAt() <= now(p)) return t("هذا الكود انتهت مدته. اطلب كوداً جديداً.");
        LicenceCode had = LicenceCode.find(p.getString("code", null), device(c));
        if (had != null && had.expiresAt() > l.expiresAt() && had.issued >= l.issued) return t("اشتراكك الحالي أطول من هذا الكود.");
        p.edit().putString("code", l.text).apply();
        changed();
        return null;
    }

    public static String getShortStatus(Context c) {
        Status s = status(c);
        switch (s.state) {
            case FOREVER: return t("مفعّل دائماً");
            case STORE: return t("اشتراكك فعّال");
            case ACTIVE: return t("مفعّل: باقي {0}", count(s.days));
            case TRIAL: return t("تجربة: باقي {0}", count(s.days));
            case NEED_ONLINE: return t("التجربة تحتاج إنترنت");
            case TRIAL_OVER: return t("انتهت التجربة");
            case EXPIRED: return t("انتهى الاشتراك");
            case REVOKED: return t("التفعيل موقوف");
            default: return t("نسخة غير أصلية");
        }
    }

    public static String count(int d) { return d == 1 ? t("يوم واحد") : d == 2 ? t("يومان") : d <= 10 ? t("{0} أيام", d) : t("{0} يوماً", d); }

    public static void setupHeaderStatus(Activity a) {
        TextView t = a.findViewById(R.id.tvActivationStatus);
        if (t == null) return;
        Status s = status(a);
        t.setText(getShortStatus(a));
        t.setTextColor(!s.allowed() ? 0xFFFFD9D6 : !s.calm(3) && s.days <= 3 ? 0xFFFFF1B8 : 0xFFE3F0FE);
        t.setOnClickListener(v -> showActivationDialog(a));
    }

    public static void showActivationDialog(Context c) { c.startActivity(new Intent(c, ActivationActivity.class)); }

    // ---- أصالة النسخة ----

    private static boolean genuine(Context c) {
        if (BuildConfig.CERT.isEmpty()) return true;
        if (genuine == null) {
            try {
                PackageManager pm = c.getPackageManager();
                Signature[] s;
                if (Build.VERSION.SDK_INT >= 28) {
                    PackageInfo i = pm.getPackageInfo(c.getPackageName(), PackageManager.GET_SIGNING_CERTIFICATES);
                    s = i.signingInfo.getApkContentsSigners();
                } else s = pm.getPackageInfo(c.getPackageName(), PackageManager.GET_SIGNATURES).signatures;
                StringBuilder h = new StringBuilder();
                for (byte b : MessageDigest.getInstance("SHA-256").digest(s[0].toByteArray())) h.append(String.format(java.util.Locale.ROOT, "%02x", b));
                genuine = s.length == 1 && BuildConfig.CERT.contains(h);
            } catch (Exception e) { genuine = false; }
        }
        return genuine;
    }

    // ---- الخادم ----

    public static void watch(Runnable r) { watchers.add(r); }
    public static void unwatch(Runnable r) { watchers.remove(r); }
    private static void changed() { new Handler(Looper.getMainLooper()).post(() -> { for (Runnable r : new ArrayList<>(watchers)) r.run(); }); }

    /** يحدّث التفعيل من الإنترنت في الخلفية. done يستلم نجاح الاتصال، وقد يكون null. */
    public static void sync(Context context, boolean force, java.util.function.Consumer<Boolean> done) {
        Context c = context.getApplicationContext();
        SharedPreferences p = prefs(c);
        long last = p.getLong("synced", 0), t = System.currentTimeMillis();
        if (!Fire.configured() || !force && t >= last && t - last < SYNC_EVERY && status(c).state != State.NEED_ONLINE) {
            if (done != null) done.accept(Fire.configured());
            return;
        }
        new Thread(() -> {
            boolean ok;
            try { pull(c); ok = true; } catch (Exception e) { ok = false; }
            boolean result = ok;
            changed();
            if (done != null) new Handler(Looper.getMainLooper()).post(() -> done.accept(result));
        }).start();
    }

    static void pull(Context c) throws Exception {
        SharedPreferences p = prefs(c);
        String device = device(c);
        long[] time = new long[1];
        JSONObject f = get("licenses/" + device, time);
        SharedPreferences.Editor e = p.edit();
        boolean licensed = LicenceCode.find(p.getString("code", null), device) != null;
        if (f != null) {
            LicenceCode now = LicenceCode.find(f.getJSONObject("code").getString("stringValue"), device), had = LicenceCode.find(p.getString("code", null), device);
            if (now != null && (had == null || now.issued >= had.issued)) e.putString("code", now.text);
            licensed |= now != null;
            e.putBoolean("revoked", f.getJSONObject("revoked").getBoolean("booleanValue"));
        } else e.remove("revoked");
        if (!licensed && !p.getBoolean("trialSure", false)) {
            JSONObject t = get("trials/" + device, time);
            long start = p.getLong("trial", time[0]);
            if (t != null) start = Math.min(start, java.time.Instant.parse(t.getJSONObject("at").getString("timestampValue")).toEpochMilli());
            else create("trials/" + device);
            e.putLong("trial", start).putBoolean("trialSure", true);
        }
        // وقت الخادم يصحح أيضاً ساعة كانت متقدمة بالخطأ
        e.putLong("seen", time[0]).putLong("synced", System.currentTimeMillis()).apply();
    }

    private static String root() { return "projects/" + Fire.centralProjectId() + "/databases/(default)/documents"; }

    private static HttpURLConnection open(String path) throws IOException {
        HttpURLConnection h = (HttpURLConnection) new URL(base + path + "?key=" + Fire.centralApiKey()).openConnection();
        h.setConnectTimeout(15_000);
        h.setReadTimeout(15_000);
        h.setUseCaches(false);
        return h;
    }

    /** حقول الوثيقة، أو null إن لم توجد. */
    private static JSONObject get(String doc, long[] time) throws Exception {
        HttpURLConnection h = open(root() + "/" + doc);
        try {
            int code = h.getResponseCode();
            time[0] = h.getDate() > 0 ? h.getDate() : System.currentTimeMillis();
            if (code == 404) return null;
            if (code != 200) throw new IOException("HTTP " + code);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            try (InputStream in = h.getInputStream()) {
                byte[] b = new byte[4096];
                for (int n; (n = in.read(b)) > 0; ) out.write(b, 0, n);
            }
            return new JSONObject(out.toString("UTF-8")).getJSONObject("fields");
        } finally { h.disconnect(); }
    }

    private static void create(String doc) throws Exception {
        String name = root() + "/" + doc;
        String body = "{\"writes\":[{\"update\":{\"name\":\"" + name + "\",\"fields\":{}},\"currentDocument\":{\"exists\":false},"
                + "\"updateTransforms\":[{\"fieldPath\":\"at\",\"setToServerValue\":\"REQUEST_TIME\"}]}]}";
        HttpURLConnection h = open(root() + ":commit");
        try {
            h.setRequestMethod("POST");
            h.setRequestProperty("Content-Type", "application/json");
            h.setDoOutput(true);
            h.getOutputStream().write(body.getBytes(StandardCharsets.UTF_8));
            int code = h.getResponseCode();
            // 409: أنشأها طلب آخر من الجهاز نفسه قبل لحظة
            if (code != 200 && code != 409) throw new IOException("HTTP " + code);
        } finally { h.disconnect(); }
    }
}
