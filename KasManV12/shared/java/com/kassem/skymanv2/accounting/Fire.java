package com.kassem.skymanv2.accounting;

import android.content.Context;

import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.FirebaseFirestore;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;

/** يهيئ Firebase من الملف assets/google-services.json. بدون الملف يعمل التطبيق كما كان، بلا محاسبة. */
public final class Fire {
    private Fire() {}

    public static final String MAIL = "@kasman.local";
    private static FirebaseOptions options;

    public static void init(Context c) {
        try (InputStream in = c.getAssets().open("google-services.json")) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] b = new byte[4096];
            for (int n; (n = in.read(b)) > 0; ) out.write(b, 0, n);
            JSONObject root = new JSONObject(out.toString("UTF-8"));
            JSONArray clients = root.getJSONArray("client");
            JSONObject client = clients.getJSONObject(0);
            for (int i = 0; i < clients.length(); i++) {
                JSONObject info = clients.getJSONObject(i).getJSONObject("client_info");
                if (c.getPackageName().equals(info.getJSONObject("android_client_info").getString("package_name"))) {
                    client = clients.getJSONObject(i);
                }
            }
            options = new FirebaseOptions.Builder()
                    .setProjectId(root.getJSONObject("project_info").getString("project_id"))
                    .setApplicationId(client.getJSONObject("client_info").getString("mobilesdk_app_id"))
                    .setApiKey(client.getJSONArray("api_key").getJSONObject(0).getString("current_key"))
                    .build();
            FirebaseApp.initializeApp(c, options);
        } catch (java.io.FileNotFoundException e) {
            options = null;
        } catch (Exception e) {
            options = null;
            android.util.Log.e("KasMan", "ملف google-services.json غير صالح", e);
        }
    }

    public static boolean configured() { return options != null; }
    public static String projectId() { return options.getProjectId(); }
    public static String apiKey() { return options.getApiKey(); }
    public static FirebaseAuth auth() { return FirebaseAuth.getInstance(); }
    public static FirebaseFirestore db() { return FirebaseFirestore.getInstance(); }

    /** نسخة ثانية ينشئ بها المدير حسابات غيره دون أن يخرج من حسابه. */
    public static FirebaseAuth creator(Context c) {
        FirebaseApp app;
        try { app = FirebaseApp.getInstance("creator"); }
        catch (IllegalStateException e) { app = FirebaseApp.initializeApp(c.getApplicationContext(), options, "creator"); }
        return FirebaseAuth.getInstance(app);
    }

    /**
     * لكل صاحب شبكة بياناته المستقلة تحت tenants/{المدير}. الفارغ هو النظام الأول الذي بياناته في الجذر.
     * logins وnames مشتركة بين الجميع، ومنها يعرف التطبيق شبكة من دخل.
     */
    static volatile String tenant = "";
    static String base() { return tenant.isEmpty() ? "" : "tenants/" + tenant + "/"; }
    static com.google.firebase.firestore.DocumentReference at(String path) { return db().document(base() + path); }
    static com.google.firebase.firestore.CollectionReference col(String name) { return db().collection(base() + name); }
    static com.google.firebase.firestore.Query logins(String account) {
        com.google.firebase.firestore.Query q = db().collection("logins").whereEqualTo("account", account);
        return tenant.isEmpty() ? q : q.whereEqualTo("tenant", tenant);
    }
    /** ربط شيء في السجل المشترك (دخول أو اسم) بالشبكة الحالية. */
    static java.util.Map<String, Object> link(String key, String value) {
        java.util.Map<String, Object> m = new java.util.HashMap<>();
        m.put(key, value); m.put("tenant", tenant);
        return m;
    }

    public static String mail(String username) { return username.trim().toLowerCase(java.util.Locale.US) + MAIL; }
    /**
     * Firebase لا يسمح لغير صاحب الدخول بحذفه، فيبقى بريد المستخدم المحذوف محجوزاً.
     * عند إعادة استعمال الاسم نعطيه بريداً داخلياً جديداً، وnames/{اسم} يدل تطبيق الدخول عليه.
     */
    static String freshMail(String username) {
        return username.trim().toLowerCase(java.util.Locale.US) + "+" + Long.toString(System.currentTimeMillis(), 36) + MAIL;
    }
    static com.google.firebase.firestore.DocumentReference name(String username) { return db().document("names/" + username.trim().toLowerCase(java.util.Locale.US)); }
    public static boolean validUsername(String u) { return u.matches("[A-Za-z0-9._-]{3,30}"); }
    /** أسماء الكروت تدخل في أوامر الراوتر، لذلك نحصرها في أحرف آمنة. */
    public static boolean validCard(String c) { return c.matches("[A-Za-z0-9._@-]{1,64}"); }
    public static boolean validProfile(String p) { return !p.matches(".*[\"\\\\$;\\[\\]{}\\r\\n].*"); }
}
