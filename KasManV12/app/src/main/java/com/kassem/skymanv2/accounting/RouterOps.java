package com.kassem.skymanv2.accounting;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONObject;

import java.util.List;
import java.util.Map;

import com.kassem.skymanv2.RouterSockets;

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
            c = ApiConnection.connect(RouterSockets.get(), ip, p, 10000);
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

    public static boolean isV7(ApiConnection c) throws Exception {
        try { RouterSockets.print(c, "/user-manager/profile/print", "name"); return true; }
        catch (Exception e) { if (!rejected(e)) throw e; return false; }
    }

    /** تفاصيل الكرت بصيغة CardInfo، أو CardInfo.NONE إن لم يوجد. نفس حساب سكربت الراوتر. */
    static String info(ApiConnection c, String svc, String card) throws Exception {
        try {
            if (!"um".equals(svc)) {
                Map<String, String> u = find(c, "/ip/hotspot/user", "name", card);
                return CardInfo.join(svc, card, u.get("disabled"), num(u.get("limit-bytes-total")), num(u.get("bytes-out")), num(u.get("bytes-in")),
                        CardInfo.seconds(u.get("uptime")), CardInfo.seconds(u.get("limit-uptime")), false, clean(u.get("profile")));
            }
            boolean v7 = isV7(c);
            Map<String, String> u = v7 ? find(c, "/user-manager/user", "name", card) : find(c, "/tool/user-manager/user", "username", card);
            String profile = v7 ? "" : clean(u.get("actual-profile"));
            long down = num(u.get("download-used")), up = num(u.get("upload-used")), sec = CardInfo.seconds(u.get("uptime-used")), since = 0;
            if (v7) {
                Map<String, String> a = null;
                for (Map<String, String> m : c.execute("/user-manager/user-profile/print where user=\"" + card + "\""))
                    if (a == null || "running-active".equals(m.get("state"))) a = m;
                if (a != null) {
                    profile = clean(a.get("profile"));
                    for (Map<String, String> p : c.execute("/user-manager/profile/print"))
                        if (profile.equals(p.get("name"))) since = started(a.get("end-time"), p.get("validity"));
                }
                if (since == 0) since = marked(u.get("comment"));
                Map<String, long[]> all = totals(c, java.util.Collections.singletonList(u.get(".id")));
                long[] t = all == null ? null : all.get(u.get(".id"));
                if (t != null && (since == 0 || t[0] + t[1] + t[2] == 0)) { down = t[0]; up = t[1]; sec = t[2]; }
                else for (Map<String, String> s : c.execute("/user-manager/session/print where user=\"" + card + "\"")) {
                    if (since > 0 && epoch(s.get("started")) < since) continue;
                    down += num(s.get("download")); up += num(s.get("upload")); sec += CardInfo.seconds(s.get("uptime"));
                }
            }
            long limit = 0, max = 0;
            String base = v7 ? "/user-manager" : "/tool/user-manager/profile";
            for (Map<String, String> l : c.execute(base + "/profile-limitation/print")) {
                if (profile.isEmpty() || !profile.equals(l.get("profile"))) continue;
                for (Map<String, String> k : c.execute(base + "/limitation/print")) if (k.get("name").equals(l.get("limitation"))) {
                    limit = num(k.get("transfer-limit")); max = CardInfo.seconds(k.get("uptime-limit"));
                }
            }
            return CardInfo.join(svc, card, u.get("disabled"), limit, down, up, sec, max, v7 && since == 0 && !profile.isEmpty(), profile);
        } catch (NoCard e) { return CardInfo.NONE; }
    }

    private static String clean(String s) { return s == null ? "" : s; }

    /**
     * مجموع استهلاك كل كرت منذ إنشائه من عداد اليوزر منجر 7 نفسه: .id ← {تنزيل، رفع، ثوانٍ، جلسات متصلة}.
     * أسرع بكثير من قراءة سجل الجلسات. يعيد null إن كان الراوتر لا يعرف الأمر.
     */
    public static Map<String, long[]> totals(ApiConnection c, List<String> ids) throws Exception {
        Map<String, long[]> out = new java.util.HashMap<>();
        for (int i = 0; i < ids.size(); i += 200) if (!totals(c, ids.subList(i, Math.min(i + 200, ids.size())), out)) return null;
        return out;
    }

    private static boolean totals(ApiConnection c, List<String> ids, Map<String, long[]> out) throws Exception {
        List<Map<String, String>> rows;
        try {
            rows = c.execute("/user-manager/user/monitor numbers=" + String.join(",", ids) + " once");
        } catch (Exception e) {
            if (!rejected(e)) throw e;
            if (!String.valueOf(e.getMessage()).contains("no such item")) return false;
            if (ids.size() == 1) return true;
            // كرت حُذف أثناء التحميل: نقسم الدفعة حتى نعزله
            int half = ids.size() / 2;
            return totals(c, ids.subList(0, half), out) && totals(c, ids.subList(half, ids.size()), out);
        }
        // الردود بترتيب الأرقام المطلوبة وبلا أسماء، فلا نقبل عدداً مختلفاً
        if (rows.size() != ids.size()) return false;
        for (int i = 0; i < rows.size(); i++) {
            Map<String, String> m = rows.get(i);
            if (m.get("total-download") == null) return false;
            out.put(ids.get(i), new long[]{num(m.get("total-download")), num(m.get("total-upload")), CardInfo.seconds(m.get("total-uptime")), num(m.get("active-sessions"))});
        }
        return true;
    }

    /** تاريخ الإصدار 7 مثل 2026-12-23 19:53:10، أو 0 إن لم يكن تاريخاً. */
    public static long epoch(String s) {
        try { return format().parse(s).getTime(); } catch (Exception e) { return 0; }
    }

    private static java.text.SimpleDateFormat format() {
        java.text.SimpleDateFormat f = new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.US);
        f.setTimeZone(java.util.TimeZone.getTimeZone("UTC"));
        return f;
    }

    /** متى بدأت الباقة الحالية في الإصدار 7: نهايتها ناقص مدتها. 0 إن كانت بلا مدة. */
    public static long started(String end, String validity) {
        long e = epoch(end), v = CardInfo.seconds(validity) * 1000;
        return e == 0 || v == 0 ? 0 : e - v;
    }

    private static final java.util.regex.Pattern MARK = java.util.regex.Pattern.compile("\\s*\\[(\\d{4}-\\d\\d-\\d\\d \\d\\d:\\d\\d:\\d\\d)\\]$");

    /**
     * باقة بلا مدة لا يذكر الراوتر متى بدأت، وعداد الكرت لا يُصفّر أبداً في الإصدار 7، فيبدو الكرت المعبأ منتهياً.
     * لذلك نكتب وقت التعبئة بساعة الراوتر في آخر الملاحظة: "3000 [2026-12-24 00:38:05]". يكتبه السكربت ويقرؤه أيضاً.
     */
    static String mark(String comment, long at) {
        String s = MARK.matcher(clean(comment)).replaceFirst("");
        return at == 0 ? s : (s + " [" + format().format(new java.util.Date(at)) + "]").trim();
    }

    /** وقت آخر تعبئة من الملاحظة، أو 0. */
    public static long marked(String comment) {
        java.util.regex.Matcher m = MARK.matcher(clean(comment));
        return m.find() ? epoch(m.group(1)) : 0;
    }

    /** ساعة الراوتر المحلية بنفس مقياس epoch، أو 0 إن كانت صيغتها قديمة. */
    static long clock(ApiConnection c) {
        try {
            Map<String, String> m = c.execute("/system/clock/print").get(0);
            return epoch(m.get("date") + " " + m.get("time"));
        } catch (Exception e) { return 0; }
    }

    private static void refillUm(ApiConnection c, String card, String profile) throws Exception {
        boolean v7 = isV7(c);
        Map<String, String> u = v7 ? find(c, "/user-manager/user", "name", card) : find(c, "/tool/user-manager/user", "username", card);
        assignUm(c, v7, u.get(".id"), card, profile);
    }

    /** يعطي كرت اليوزر منجر باقة جديدة ويبدأها من الصفر. */
    public static void assignUm(ApiConnection c, boolean v7, String id, String card, String profile) throws Exception {
        if (v7) {
            List<Map<String, String>> old = c.execute("/user-manager/user-profile/print where user=\"" + card + "\"");
            long at = clock(c);
            // نضيف الجديد قبل حذف القديم حتى لا يبقى الكرت بلا باقة إن فشلت الإضافة
            c.execute("/user-manager/user-profile/add user=\"" + card + "\" profile=\"" + profile + "\"");
            for (Map<String, String> o : old) {
                try { c.execute("/user-manager/user-profile/remove .id=" + o.get(".id")); } catch (Exception ignored) {}
            }
            if (id == null && old.isEmpty()) return; // كرت جديد: لا استهلاك قبله
            try {
                Map<String, String> u = find(c, "/user-manager/user", "name", card);
                c.execute("/user-manager/user/set .id=" + u.get(".id") + " comment=\"" + mark(id != null ? profile : u.get("comment"), at) + "\"");
            } catch (Exception ignored) {}
            return;
        } else {
            Map<String, String> u = find(c, "/tool/user-manager/user", "username", card);
            String customer = u.get("customer") == null ? "admin" : u.get("customer");
            // الإصدار 6 يقبل الكرت هنا برقمه فقط
            c.execute("/tool/user-manager/user/create-and-activate-profile .id=" + u.get(".id") + " customer=\"" + customer + "\" profile=\"" + profile + "\"");
            try { c.execute("/tool/user-manager/user/reset-counters .id=" + u.get(".id")); } catch (Exception ignored) {}
        }
        if (id != null) try { c.execute("/tool/user-manager/user/set .id=" + id + " comment=\"" + profile + "\""); } catch (Exception ignored) {}
    }

    /** ينشئ كرت يوزر منجر مع باقته. إن رُفضت الباقة يُحذف الكرت حتى لا يبقى كرت بلا حد. */
    public static void addUm(ApiConnection c, boolean v7, String name, String pass, String comment, String customer, String profile) throws Exception {
        String user = (v7 ? "/user-manager" : "/tool/user-manager") + "/user", key = v7 ? "name" : "username";
        c.execute(user + "/add " + key + "=\"" + name + "\" password=\"" + pass + "\"" + (v7 ? "" : " customer=\"" + customer + "\"")
                + (comment == null || comment.isEmpty() ? "" : " comment=\"" + comment + "\""));
        if (profile == null || profile.isEmpty()) return;
        try {
            assignUm(c, v7, null, name, profile);
        } catch (Exception e) {
            if (rejected(e)) try { c.execute(user + "/remove .id=" + find(c, user, key, name).get(".id")); } catch (Exception ignored) {}
            throw e;
        }
    }
}
