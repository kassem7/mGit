package com.kassem.skymanv2.accounting;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONObject;

import java.util.List;
import java.util.Map;

import javax.net.SocketFactory;

import me.legrange.mikrotik.ApiConnection;

/** تعبئة كرت على الميكروتك. يستعملها المدير والموزع ومنفذ طلبات العملاء. */
public final class RouterOps {
    private RouterOps() {}

    /** الكرت غير موجود: لم يتغير شيء على الراوتر، فيمكن رد المبلغ بأمان. */
    public static class NoCard extends Exception { NoCard(String c) { super("الكرت غير موجود على الراوتر: " + c); } }
    /** لم نصل إلى الراوتر أصلاً: نعيد المحاولة لاحقاً. */
    public static class Unreachable extends Exception { Unreachable(Throwable t) { super("تعذر الاتصال بالراوتر: " + t.getMessage(), t); } }

    /** هل رفض الراوتر الأمر نفسه؟ المكتبة تغلّف الرفض داخل خطأ عام. */
    public static boolean rejected(Throwable t) {
        for (; t != null; t = t.getCause()) if (t instanceof me.legrange.mikrotik.impl.ApiCommandException) return true;
        return false;
    }

    public static ApiConnection connect(String ip, String port, String user, String pass) throws Unreachable {
        ApiConnection c = null;
        try {
            int p = port == null || port.isEmpty() ? 8728 : Integer.parseInt(port);
            c = ApiConnection.connect(SocketFactory.getDefault(), ip, p, 10000);
            c.login(user, pass);
            return c;
        } catch (Exception e) {
            if (c != null) try { c.close(); } catch (Exception ignored) {}
            throw new Unreachable(e);
        }
    }

    static JSONObject network(Context c, String name) {
        try {
            String s = c.getSharedPreferences("MikrotikNetworks", Context.MODE_PRIVATE).getString(name, null);
            return s == null ? null : new JSONObject(s);
        } catch (Exception e) { return null; }
    }

    /** اسم الشبكة المحفوظ لهذا العنوان، أو العنوان نفسه. */
    public static String networkName(Context c, String ip, String port) {
        SharedPreferences p = c.getSharedPreferences("MikrotikNetworks", Context.MODE_PRIVATE);
        String want = port == null || port.isEmpty() ? "8728" : port;
        for (Map.Entry<String, ?> e : p.getAll().entrySet()) {
            try {
                JSONObject o = new JSONObject(String.valueOf(e.getValue()));
                if (o.getString("ip").equals(ip) && o.optString("port", "8728").equals(want)) return e.getKey();
            } catch (Exception ignored) {}
        }
        return ip;
    }

    private static Map<String, String> find(ApiConnection c, String path, String key, String card) throws Exception {
        for (Map<String, String> m : c.execute(path + "/print where " + key + "=\"" + card + "\"")) {
            if (card.equals(m.get(key))) return m;
        }
        throw new NoCard(card);
    }

    static long num(String s) { try { return Long.parseLong(s); } catch (Exception e) { return 0; } }

    /** المتبقي من الكرت + حجم الباقة. */
    static long newLimit(long limit, long used, long bytes) { return Math.max(0, limit - used) + bytes; }

    public static void refill(ApiConnection c, String svc, String card, long bytes, long days, String umProfile) throws Exception {
        if ("um".equals(svc)) refillUm(c, card, umProfile); else refillHotspot(c, card, bytes, days);
    }

    private static void refillHotspot(ApiConnection c, String card, long bytes, long days) throws Exception {
        Map<String, String> u = find(c, "/ip/hotspot/user", "name", card);
        String id = u.get(".id");
        long limit = newLimit(num(u.get("limit-bytes-total")), num(u.get("bytes-in")) + num(u.get("bytes-out")), bytes);
        c.execute("/ip/hotspot/user/set .id=" + id + " limit-bytes-total=" + limit + (days > 0 ? " limit-uptime=" + days + "d" : ""));
        c.execute("/ip/hotspot/user/reset-counters .id=" + id);
        // قطع الجلسة ليبدأ العداد من الصفر؛ فشله لا يلغي التعبئة
        try {
            for (Map<String, String> a : c.execute("/ip/hotspot/active/print where user=\"" + card + "\"")) {
                c.execute("/ip/hotspot/active/remove .id=" + a.get(".id"));
            }
        } catch (Exception ignored) {}
    }

    private static void refillUm(ApiConnection c, String card, String profile) throws Exception {
        boolean v7;
        try { c.execute("/user-manager/profile/print"); v7 = true; } catch (Exception e) { v7 = false; }
        if (v7) {
            Map<String, String> u = find(c, "/user-manager/user", "name", card);
            List<Map<String, String>> old = c.execute("/user-manager/user-profile/print where user=\"" + card + "\"");
            // نضيف الجديد قبل حذف القديم حتى لا يبقى الكرت بلا باقة إن فشلت الإضافة
            c.execute("/user-manager/user-profile/add user=\"" + card + "\" profile=\"" + profile + "\"");
            for (Map<String, String> o : old) {
                try { c.execute("/user-manager/user-profile/remove .id=" + o.get(".id")); } catch (Exception ignored) {}
            }
            try { c.execute("/user-manager/user/set .id=" + u.get(".id") + " comment=\"" + profile + "\""); } catch (Exception ignored) {}
        } else {
            Map<String, String> u = find(c, "/tool/user-manager/user", "username", card);
            String customer = u.get("customer") == null ? "admin" : u.get("customer");
            c.execute("/tool/user-manager/user/create-and-activate-profile customer=\"" + customer + "\" user=\"" + card + "\" profile=\"" + profile + "\"");
            try { c.execute("/tool/user-manager/user/reset-counters .id=" + u.get(".id")); } catch (Exception ignored) {}
        }
    }
}
