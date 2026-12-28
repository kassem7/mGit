package com.kassem.skymanv2.accounting;

import static com.kassem.skymanv2.accounting.Tr.t;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONObject;

import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import com.kassem.skymanv2.RouterSockets;

import me.legrange.mikrotik.ApiConnection;

/** تعبئة كرت على الميكروتك. يستعملها المدير والموزع ومنفذ طلبات العملاء. */
public final class RouterOps {
    private RouterOps() {}

    /** الكرت غير موجود: لم يتغير شيء على الراوتر، فيمكن رد المبلغ بأمان. */
    public static class NoCard extends Exception { NoCard(String c) { super(t("الكرت غير موجود على الراوتر: {0}", c)); } }
    /** لم نصل إلى الراوتر أصلاً: نعيد المحاولة لاحقاً. */
    public static class Unreachable extends Exception { Unreachable(Throwable t) { super(t("تعذر الاتصال بالراوتر: {0}", t.getMessage()), t); } }

    /** هل رفض الراوتر الأمر نفسه؟ المكتبة تغلّف الرفض داخل خطأ عام. */
    public static boolean rejected(Throwable t) {
        for (; t != null; t = t.getCause()) if (t instanceof me.legrange.mikrotik.impl.ApiCommandException) return true;
        return false;
    }

    public static ApiConnection connect(String ip, String port, String user, String pass) throws Unreachable {
        ApiConnection c = null;
        try {
            int p = port == null || port.isEmpty() ? 8728 : Integer.parseInt(port);
            c = RouterSockets.connect(ip, p);
            c.login(user, pass);
            return c;
        } catch (Exception e) {
            if (c != null) try { c.close(); } catch (Exception ignored) {}
            throw new Unreachable(e);
        }
    }

    static JSONObject network(Context c, String name) {
        try {
            String s = com.kassem.licence.Vault.prefs(c, "MikrotikNetworks").getString(name, null);
            return s == null ? null : new JSONObject(s);
        } catch (Exception e) { return null; }
    }

    /** اسم الشبكة المحفوظ لهذا العنوان، أو العنوان نفسه. */
    public static String networkName(Context c, String ip, String port) {
        SharedPreferences p = com.kassem.licence.Vault.prefs(c, "MikrotikNetworks");
        String want = port == null || port.isEmpty() ? "8728" : port;
        for (Map.Entry<String, ?> e : p.getAll().entrySet()) {
            try {
                JSONObject o = new JSONObject(String.valueOf(e.getValue()));
                if (o.getString("ip").equals(ip) && o.optString("port", "8728").equals(want)) return e.getKey();
            } catch (Exception ignored) {}
        }
        return ip;
    }

    static Map<String, String> find(ApiConnection c, String path, String key, String card) throws Exception {
        for (Map<String, String> m : c.execute(path + "/print where " + key + "=\"" + card + "\"")) {
            if (card.equals(m.get(key))) return m;
        }
        throw new NoCard(card);
    }

    static long num(String s) { try { return Long.parseLong(s); } catch (Exception e) { return 0; } }

    /** المتبقي من الكرت + حجم الباقة. */
    static long newLimit(long limit, long used, long bytes) { return Math.max(0, limit - used) + bytes; }

    /** log انظر Um7.info. يعيد نتيجة تعبئة اليوزر منجر 7، أو null لغيره. */
    public static Um7.Refilled refill(ApiConnection c, String svc, String card, long bytes, long days, String umProfile, Supplier<Map<String, Long>> log) throws Exception {
        if ("um".equals(svc)) return refillUm(c, card, umProfile, log);
        refillHotspot(c, card, bytes, days);
        return null;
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
    static String info(ApiConnection c, String svc, String card, Supplier<Map<String, Long>> log) throws Exception {
        try {
            if (!"um".equals(svc)) {
                Map<String, String> u = find(c, "/ip/hotspot/user", "name", card);
                return CardInfo.join(svc, card, u.get("disabled"), num(u.get("limit-bytes-total")), num(u.get("bytes-out")), num(u.get("bytes-in")),
                        CardInfo.seconds(u.get("uptime")), CardInfo.seconds(u.get("limit-uptime")), false, clean(u.get("profile")));
            }
            if (isV7(c)) {
                CardInfo i = Um7.info(c, find(c, "/user-manager/user", "name", card), log);
                return CardInfo.join(svc, card, String.valueOf(i.disabled), i.limit, i.download, i.upload, i.seconds, i.maxSeconds, i.all, i.profile);
            }
            Map<String, String> u = find(c, "/tool/user-manager/user", "username", card);
            String profile = clean(u.get("actual-profile"));
            long limit = 0, max = 0;
            String base = "/tool/user-manager/profile";
            for (Map<String, String> l : c.execute(base + "/profile-limitation/print")) {
                if (profile.isEmpty() || !profile.equals(l.get("profile"))) continue;
                for (Map<String, String> k : c.execute(base + "/limitation/print")) if (k.get("name").equals(l.get("limitation"))) {
                    limit = num(k.get("transfer-limit")); max = CardInfo.seconds(k.get("uptime-limit"));
                }
            }
            return CardInfo.join(svc, card, u.get("disabled"), limit, num(u.get("download-used")), num(u.get("upload-used")), CardInfo.seconds(u.get("uptime-used")), max, false, profile);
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

    static java.text.SimpleDateFormat format() {
        java.text.SimpleDateFormat f = new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.US);
        f.setTimeZone(java.util.TimeZone.getTimeZone("UTC"));
        return f;
    }

    /** متى بدأت الباقة الحالية في الإصدار 7: نهايتها ناقص مدتها. 0 إن كانت بلا مدة. */
    public static long started(String end, String validity) {
        long e = epoch(end), v = CardInfo.seconds(validity) * 1000;
        return e == 0 || v == 0 ? 0 : e - v;
    }

    /** ساعة الراوتر المحلية بنفس مقياس epoch، أو 0 إن كانت صيغتها قديمة. */
    static long clock(ApiConnection c) {
        try {
            Map<String, String> m = c.execute("/system/clock/print").get(0);
            return epoch(m.get("date") + " " + m.get("time"));
        } catch (Exception e) { return 0; }
    }

    private static Um7.Refilled refillUm(ApiConnection c, String card, String profile, Supplier<Map<String, Long>> log) throws Exception {
        if (isV7(c)) return Um7.refill(c, card, profile, profile, log);
        assignUm(c, false, find(c, "/tool/user-manager/user", "username", card).get(".id"), card, profile);
        return null;
    }

    /** يبدل باقة كرت اليوزر منجر دون تراكم. للتعبئة انظر refill. */
    public static void assignUm(ApiConnection c, boolean v7, String id, String card, String profile) throws Exception {
        if (v7) {
            List<Map<String, String>> old = c.execute("/user-manager/user-profile/print where user=\"" + card + "\"");
            long at = clock(c);
            long[] meter = null;
            if (id != null || !old.isEmpty()) try {
                String uid = find(c, "/user-manager/user", "name", card).get(".id");
                Map<String, long[]> t = totals(c, java.util.Collections.singletonList(uid));
                meter = t == null ? null : t.get(uid);
            } catch (Exception e) { if (!c.isConnected()) throw e; }
            // نضيف الجديد قبل حذف القديم حتى لا يبقى الكرت بلا باقة إن فشلت الإضافة
            c.execute("/user-manager/user-profile/add user=\"" + card + "\" profile=\"" + profile + "\"");
            for (Map<String, String> o : old) {
                try { c.execute("/user-manager/user-profile/remove .id=" + o.get(".id")); } catch (Exception ignored) {}
            }
            if (id == null && old.isEmpty()) return; // كرت جديد: لا استهلاك قبله
            try {
                Map<String, String> u = find(c, "/user-manager/user", "name", card);
                c.execute("/user-manager/user/set .id=" + u.get(".id") + " comment=\"" + Um7.Mark.write(id != null ? profile : u.get("comment"), at, 0, 0, meter) + "\"");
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

    private static final Map<ApiConnection, String> CUSTOMERS = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

    /** صاحب الكروت في اليوزر منجر 6. ليس اسم دخول الراوتر، وقد لا يكون admin. */
    private static String customer(ApiConnection c) throws Exception {
        String name = CUSTOMERS.get(c);
        if (name != null) return name;
        for (Map<String, String> m : c.execute("/tool/user-manager/customer/print")) {
            String login = m.get("login");
            if (login != null && (name == null || login.equals("admin"))) name = login;
        }
        if (name == null) name = "admin";
        CUSTOMERS.put(c, name);
        return name;
    }

    /** ينشئ كرت يوزر منجر مع باقته. إن رُفضت الباقة يُحذف الكرت حتى لا يبقى كرت بلا حد. */
    public static void addUm(ApiConnection c, boolean v7, String name, String pass, String comment, String profile) throws Exception {
        String user = (v7 ? "/user-manager" : "/tool/user-manager") + "/user", key = v7 ? "name" : "username";
        c.execute(user + "/add " + key + "=" + com.kassem.skymanv2.ArchiveRouter.quote(name) + " password=" + com.kassem.skymanv2.ArchiveRouter.quote(pass) + (v7 ? "" : " customer=" + com.kassem.skymanv2.ArchiveRouter.quote(customer(c)))
                + (comment == null || comment.isEmpty() ? "" : " comment=" + com.kassem.skymanv2.ArchiveRouter.quote(comment)));
        if (profile == null || profile.isEmpty()) return;
        try {
            assignUm(c, v7, null, name, profile);
        } catch (Exception e) {
            if (rejected(e)) try { c.execute(user + "/remove .id=" + find(c, user, key, name).get(".id")); } catch (Exception ignored) {}
            throw e;
        }
    }
}
