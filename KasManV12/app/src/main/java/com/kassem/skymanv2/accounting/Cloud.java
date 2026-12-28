package com.kassem.skymanv2.accounting;

import static com.kassem.skymanv2.accounting.Tr.t;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.function.IntConsumer;

/**
 * ينشئ قاعدة المدير داخل حساب جوجله: مشروع Firebase مجاني، ودخول باسم وكلمة مرور، وFirestore، وقواعد الحماية.
 * كل خطوة تتأكد أولاً هل تمت، فالإعادة بعد انقطاع الإنترنت تكمل من حيث توقفت ولا تنشئ مشروعاً ثانياً.
 * الإذن يبقى في الذاكرة أثناء الربط فقط، ولا يُحفظ ولا يُرسل إلا إلى جوجل.
 */
final class Cloud {
    static final String[] STEPS = {Tr.key("إنشاء مشروع في حسابك"), Tr.key("تشغيل Firebase"), Tr.key("تسجيل التطبيق"), Tr.key("تفعيل الدخول"), Tr.key("إنشاء قاعدة البيانات"), Tr.key("نشر قواعد الحماية"), Tr.key("انتظار بدء الحماية")};
    static final String TERMS = "https://console.firebase.google.com/?forceCheckTos=true", CLOUD_TERMS = "https://console.cloud.google.com/";
    static String prefix = "kasman-net-";
    static String store = "https://firestore.googleapis.com/v1/";
    static long pause = 3000;
    private static String made;

    /** خطأ من جوجل برقمه. */
    static class Http extends IOException {
        final int code;
        Http(int code, String m) { super(m); this.code = code; }
    }
    /** يحتاج المدير أن يوافق على الشروط في هذه الصفحة. */
    static class Terms extends IOException {
        final String url;
        Terms(String url) { super("terms"); this.url = url; }
    }
    static class Ready { String project, key, app, code = ""; }

    private final String token, rules;
    private final IntConsumer progress;

    Cloud(String token, String rules, IntConsumer progress) { this.token = token; this.rules = rules; this.progress = progress; }

    // ---------------- الخطوات ----------------

    Ready run() throws Exception {
        Ready r = new Ready();
        progress.accept(0);
        r.project = project();
        String p = "projects/" + r.project;

        progress.accept(1);
        if (find(FIREBASE + p) == null) {
            // المشروع الجديد قد يُرفض لثوانٍ. الرفض المستمر معناه أن الشروط لم تُقبل
            for (int i = 0; ; i++) {
                try { done(FIREBASE, call("POST", FIREBASE + p + ":addFirebase", new JSONObject())); break; }
                catch (Http e) { if (e.code == 409) break; if (e.code != 403) throw e; if (i >= 3) throw new Terms(TERMS); }
                Thread.sleep(pause);
            }
        }

        progress.accept(2);
        String app = firstApp(p);
        if (app == null) {
            done(FIREBASE, call("POST", FIREBASE + p + "/androidApps", new JSONObject().put("packageName", "com.kassem.kasmanpro").put("displayName", "KasMan Pro")));
            app = firstApp(p);
        }
        if (app == null) throw new IOException(t("لم يُسجل التطبيق"));
        r.app = app;

        progress.accept(3);
        done(FIREBASE, call("POST", "https://firebase.googleapis.com/v1alpha/firebase:provisionFirebaseApp", new JSONObject().put("appNamespace", app).put("parent", p)
                .put("firebaseAuthInput", new JSONObject().put("emailAuthProviderMode", "PROVIDER_ENABLED")).put("androidInput", new JSONObject())));

        progress.accept(4);
        String usage = "https://serviceusage.googleapis.com/v1/";
        done(usage, call("POST", usage + p + "/services:batchEnable", new JSONObject().put("serviceIds", new JSONArray().put("firestore.googleapis.com").put("firebaserules.googleapis.com"))));
        // الخدمة المفعلة للتو قد ترفض أول طلب
        patient(() -> {
            if (find(store + p + "/databases/(default)") == null)
                try { done(store, call("POST", store + p + "/databases?databaseId=(default)", new JSONObject().put("type", "FIRESTORE_NATIVE").put("locationId", "eur3"))); }
                catch (Http e) { if (e.code != 409) throw e; }
            return null;
        });

        progress.accept(5);
        String api = "https://firebaserules.googleapis.com/v1/", release = p + "/releases/cloud.firestore";
        patient(() -> {
            String set = call("POST", api + p + "/rulesets", new JSONObject().put("source", new JSONObject().put("files", new JSONArray()
                    .put(new JSONObject().put("name", "firestore.rules").put("content", rules))))).getString("name");
            JSONObject v = new JSONObject().put("name", release).put("rulesetName", set);
            try { call("POST", api + p + "/releases", v); }
            catch (Http e) { if (e.code != 409) throw e; call("PATCH", api + release, new JSONObject().put("release", v)); }
            return null;
        });
        JSONObject c = new JSONObject(new String(Base64.getDecoder().decode(call("GET", FIREBASE + p + "/androidApps/" + app + "/config", null).getString("configFileContents")), StandardCharsets.UTF_8));
        r.key = c.getJSONArray("client").getJSONObject(0).getJSONArray("api_key").getJSONObject(0).getString("current_key");

        progress.accept(6);
        live(r);
        // شبكة سبق إنشاؤها: نستعيد رمزها
        JSONObject cfg = find(store + p + "/databases/(default)/documents/config/main");
        if (cfg != null) r.code = cfg.getJSONObject("fields").getJSONObject("code").getString("stringValue");
        return r;
    }

    private static final String FIREBASE = "https://firebase.googleapis.com/v1beta1/", MANAGER = "https://cloudresourcemanager.googleapis.com/v1/";

    private String project() throws Exception {
        JSONArray l = call("GET", MANAGER + "projects?filter=" + java.net.URLEncoder.encode("id:" + prefix + "* lifecycleState:ACTIVE", "UTF-8"), null).optJSONArray("projects");
        String oldest = null, at = null;
        for (int i = 0; l != null && i < l.length(); i++) {
            JSONObject o = l.getJSONObject(i);
            if (!o.getString("projectId").startsWith(prefix) || !"ACTIVE".equals(o.optString("lifecycleState"))) continue;
            if (at == null || o.optString("createTime").compareTo(at) < 0) { at = o.optString("createTime"); oldest = o.getString("projectId"); }
        }
        if (oldest != null) return oldest;
        // القائمة قد تتأخر في إظهار مشروع أُنشئ قبل لحظات
        if (made != null && find(MANAGER + "projects/" + made) != null) return made;
        StringBuilder id = new StringBuilder(prefix);
        SecureRandom r = new SecureRandom();
        for (int i = 0; i < 8; i++) id.append("abcdefghijkmnpqrstuvwxyz23456789".charAt(r.nextInt(32)));
        try { done(MANAGER, call("POST", MANAGER + "projects", new JSONObject().put("projectId", id.toString()).put("name", "KasMan Network"))); }
        catch (IOException e) {
            String m = String.valueOf(e.getMessage());
            if (m.contains("Terms of Service")) throw new Terms(CLOUD_TERMS);
            if (m.toLowerCase(java.util.Locale.US).contains("quota")) throw new IOException(t("وصل حسابك إلى الحد المسموح من مشاريع جوجل. احذف مشروعاً قديماً أو استعمل حساب جوجل آخر."));
            throw e;
        }
        return made = id.toString();
    }

    private String firstApp(String p) throws Exception {
        JSONArray l = call("GET", FIREBASE + p + "/androidApps", null).optJSONArray("apps");
        return l == null || l.length() == 0 ? null : l.getJSONObject(0).getString("appId");
    }

    /** القواعد تحتاج دقيقة أو أكثر لتصل إلى كل الخوادم. قراءة اسم غير موجود مسموحة للجميع بعد وصولها فقط. */
    private void live(Ready r) throws Exception {
        int good = 0;
        for (long end = System.currentTimeMillis() + 6 * 60_000; good < 4; ) {
            int code;
            try { http("GET", store + "projects/" + r.project + "/databases/(default)/documents/names/ready-check?key=" + r.key, null, null); code = 200; }
            catch (Http e) { code = e.code; }
            catch (IOException e) { code = 0; }
            good = code == 404 ? good + 1 : 0;
            if (good < 4) {
                if (System.currentTimeMillis() > end) throw new IOException(t("تأخر بدء قواعد الحماية. أعد المحاولة بعد دقائق، وسيكمل التطبيق من هنا."));
                Thread.sleep(pause);
            }
        }
    }

    private interface Try { Object run() throws Exception; }
    private void patient(Try t) throws Exception {
        for (int i = 0; ; i++) {
            try { t.run(); return; }
            catch (Http e) { if (i >= 15 || e.code != 403 && e.code != 404) throw e; }
            Thread.sleep(pause);
        }
    }

    /** ينتظر عملية جوجل الطويلة حتى تنتهي. */
    private void done(String api, JSONObject op) throws Exception {
        for (int i = 0; !op.optBoolean("done"); i++) {
            if (i > 100) throw new IOException(t("استغرقت العملية وقتاً طويلاً. أعد المحاولة، وسيكمل التطبيق من هنا."));
            Thread.sleep(pause / 2);
            op = call("GET", api + op.getString("name"), null);
        }
        if (op.has("error")) throw new IOException(op.getJSONObject("error").optString("message"));
    }

    private JSONObject find(String url) throws Exception {
        try { return call("GET", url, null); }
        // جوجل ترد 403 أيضاً على ما لا يوجد بعد في مشروع جديد
        catch (Http e) { if (e.code == 404 || e.code == 403 && (url.startsWith(FIREBASE) || url.startsWith(MANAGER))) return null; throw e; }
    }

    /** يعيد المحاولة عند انقطاع الإنترنت أو انشغال الخادم. */
    private JSONObject call(String method, String url, JSONObject body) throws Exception {
        for (int i = 0; ; i++) {
            try { return http(method, url, body, token); }
            catch (Http e) { if (i >= 4 || e.code != 429 && e.code < 500) throw e; if (e.getMessage().toLowerCase(java.util.Locale.US).contains("project quota")) throw e; }
            catch (IOException e) { if (i >= 4) throw e; }
            Thread.sleep(pause * (i + 1));
        }
    }

    // ---------------- سجل الرموز في القاعدة المركزية ----------------

    private static String docs() { return "projects/" + Fire.centralProjectId() + "/databases/(default)/documents"; }

    static JSONObject lookup(String code) throws Exception {
        try { return http("GET", store + docs() + "/networks/" + code + "?key=" + Fire.centralApiKey(), null, null).getJSONObject("fields"); }
        catch (Http e) { if (e.code == 404) return null; throw e; }
    }

    static void publish(String code, String project, String key, String app) throws Exception {
        JSONObject f = new JSONObject();
        for (String[] x : new String[][]{{"project", project}, {"key", key}, {"app", app}}) f.put(x[0], new JSONObject().put("stringValue", x[1]));
        http("POST", store + docs() + ":commit?key=" + Fire.centralApiKey(), new JSONObject().put("writes", new JSONArray().put(new JSONObject()
                .put("update", new JSONObject().put("name", docs() + "/networks/" + code).put("fields", f))
                .put("currentDocument", new JSONObject().put("exists", false))
                .put("updateTransforms", new JSONArray().put(new JSONObject().put("fieldPath", "at").put("setToServerValue", "REQUEST_TIME"))))), null);
    }

    // ---------------- الاتصال ----------------

    private static JSONObject http(String method, String url, JSONObject body, String token) throws Exception {
        HttpURLConnection h = (HttpURLConnection) new URL(url).openConnection();
        try {
            h.setConnectTimeout(20_000);
            h.setReadTimeout(60_000);
            h.setUseCaches(false);
            if (token != null) h.setRequestProperty("Authorization", "Bearer " + token);
            h.setRequestMethod(body == null ? "GET" : "POST");
            if (method.equals("PATCH")) h.setRequestProperty("X-HTTP-Method-Override", "PATCH");
            if (body != null) {
                h.setDoOutput(true);
                h.setRequestProperty("Content-Type", "application/json");
                h.getOutputStream().write(body.toString().getBytes(StandardCharsets.UTF_8));
            }
            int code = h.getResponseCode();
            String s = read(code < 400 ? h.getInputStream() : h.getErrorStream());
            if (code < 400) return s.isEmpty() ? new JSONObject() : new JSONObject(s);
            String m = "HTTP " + code;
            try { m = new JSONObject(s).getJSONObject("error").getString("message") + " (" + code + ")"; } catch (Exception ignored) {}
            throw new Http(code, m);
        } finally { h.disconnect(); }
    }

    private static String read(InputStream in) throws IOException {
        if (in == null) return "";
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] b = new byte[8192];
        for (int n; (n = in.read(b)) > 0; ) out.write(b, 0, n);
        return out.toString("UTF-8");
    }
}
