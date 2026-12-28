package com.kassem.skymanv2;

import static com.kassem.skymanv2.accounting.Tr.t;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;

import com.kassem.licence.Vault;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.function.Consumer;

import me.legrange.mikrotik.ApiConnection;

/** الراوترات المحفوظة: اختيارها وقراءة حالتها. */
public final class Routers {
    private Routers() {}

    static SharedPreferences prefs(Context c) { return Vault.prefs(c, "MikrotikNetworks"); }
    static String[] names(Context c) { return new TreeSet<>(prefs(c).getAll().keySet()).toArray(new String[0]); }

    static JSONObject get(Context c, String name) {
        try { return new JSONObject(prefs(c).getString(name, "")); } catch (JSONException e) { return null; }
    }

    static Intent open(Context c, String name, Class<?> screen) {
        JSONObject j = get(c, name);
        if (j == null) j = new JSONObject();
        c.getSharedPreferences("Routers", Context.MODE_PRIVATE).edit().putString("last", name).apply();
        return new Intent(c, screen).putExtra("name", name).putExtra("ip", j.optString("ip")).putExtra("username", j.optString("username"))
                .putExtra("password", j.optString("password")).putExtra("port", j.optString("port"));
    }

    /** آخر راوتر فُتح، أو الأول، أو null. */
    static String last(Context c) {
        String n = c.getSharedPreferences("Routers", Context.MODE_PRIVATE).getString("last", null);
        String[] all = names(c);
        return n != null && java.util.Arrays.asList(all).contains(n) ? n : all.length == 0 ? null : all[0];
    }

    /** شبكة واحدة تُفتح مباشرة، وعند عدم وجود شبكة نفتح إضافتها. */
    static void pick(Activity a, Class<?> screen) {
        String[] n = names(a);
        if (n.length == 0) a.startActivity(new Intent(a, MikrotikLoginActivity.class));
        else if (n.length == 1) a.startActivity(open(a, n[0], screen));
        else new AlertDialog.Builder(a).setTitle(t("اختر الشبكة")).setItems(n, (d, i) -> a.startActivity(open(a, n[i], screen))).show();
    }

    static ApiConnection connect(String ip, String port, String user, String pass) throws Exception {
        ApiConnection c = RouterSockets.connect(ip, port == null || port.isEmpty() ? 8728 : Integer.parseInt(port));
        try { c.login(user, pass); } catch (Exception e) { try { c.close(); } catch (Exception ignored) {} throw e; }
        return c;
    }

    static final class Pulse {
        String error, version, uptime, board;
        int cpu, online, freeMemory;
        String line() { return t("المعالج {0}٪   الذاكرة الحرة {1}٪   يعمل منذ {2}", cpu, freeMemory, uptime); }
    }

    /** حالة الراوتر الآن. تعود النتيجة على خيط الواجهة. */
    static void pulse(Activity a, String ip, String port, String user, String pass, Consumer<Pulse> done) {
        new Thread(() -> {
            Pulse p = new Pulse();
            ApiConnection c = null;
            try {
                c = connect(ip, port, user, pass);
                Map<String, String> r = c.execute("/system/resource/print").get(0);
                p.version = text(r, "version");
                p.board = text(r, "board-name");
                p.uptime = uptime(text(r, "uptime"));
                p.cpu = (int) num(r, "cpu-load");
                p.freeMemory = (int) (100 * num(r, "free-memory") / Math.max(1, num(r, "total-memory")));
                p.online = RouterSockets.print(c, "/ip/hotspot/active/print", ".id").size();
            } catch (Exception e) {
                p.error = why(e);
            } finally { if (c != null) try { c.close(); } catch (Exception ignored) {} }
            new Handler(Looper.getMainLooper()).post(() -> { if (!a.isDestroyed()) done.accept(p); });
        }).start();
    }

    public static String why(Exception e) {
        String m = String.valueOf(e.getMessage()).toLowerCase(java.util.Locale.ROOT);
        if (m.contains("invalid user") || m.contains("cannot log in")) return t("اسم المستخدم أو كلمة المرور غير صحيحة");
        if (m.contains("refused")) return t("الراوتر يرفض الاتصال. فعّل خدمة api فيه وتأكد من المنفذ.");
        if (m.contains("timed out") || m.contains("timeout") || m.contains("unreachable") || m.contains("failed to connect")) return t("لا يمكن الوصول إلى الراوتر. تأكد أنك على شبكته.");
        if (m.contains("resolve") || m.contains("unknown host")) return t("عنوان الراوتر غير صحيح");
        return t("تعذر الاتصال: {0}", e.getMessage());
    }

    private static String text(Map<String, String> r, String k) { String v = r.get(k); return v == null ? "" : v; }
    private static long num(Map<String, String> r, String k) { try { return Long.parseLong(text(r, k)); } catch (NumberFormatException e) { return 0; } }

    /** 1w2d3h4m5s ← أكبر وحدتين بالعربية. */
    static String uptime(String s) {
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("(\\d+)([wdhms])").matcher(s);
        StringBuilder b = new StringBuilder();
        for (int n = 0; n < 2 && m.find(); n++) {
            String u = m.group(2);
            b.append(n == 0 ? "" : t(" و")).append(m.group(1)).append(u.equals("w") ? t(" أسبوع") : u.equals("d") ? t(" يوم") : u.equals("h") ? t(" ساعة") : u.equals("m") ? t(" دقيقة") : t(" ثانية"));
        }
        return b.toString();
    }
}
