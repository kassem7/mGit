package com.kassem.skymanv2.accounting;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import me.legrange.mikrotik.ApiConnection;

/**
 * التعبئة التراكمية وحساب الرصيد في اليوزر منجر 7.
 *
 * اليوزر منجر يستهلك باقات الكرت بالترتيب: إن أضفنا باقة وتركنا التي لم تنته، أكمل الباقي ثم انتقل للجديدة.
 * عداد الكرت لا يُصفّر، ولا يذكر الراوتر متى بدأ الرصيد الحالي، فنكتب ذلك آخر الملاحظة بساعة الراوتر:
 * "3000 [2026-12-24 05:31:25 +1258MB +2d3h @4000000000/300000000/1w2d]"
 * أي وقت التعبئة، وما بقي قبلها من حجم ووقت، وقراءة العداد لحظتها (تنزيل/رفع/وقت).
 * الرصيد = الباقي + الباقة الأخيرة، والاستهلاك = العداد الآن - قراءته عند التعبئة. سجل الجلسات للكروت بلا قراءة فقط. RouterScript يطبق القواعد نفسها.
 */
public final class Um7 {
    private Um7() {}

    private static final long MB = 1024 * 1024;
    private static final Pattern MARK = Pattern.compile("\\s*\\[(\\d{4}-\\d\\d-\\d\\d \\d\\d:\\d\\d:\\d\\d)(?: \\+(\\d+)MB)?(?: \\+([0-9wdhms:]+))?(?: @(\\d+)/(\\d+)/([0-9wdhms:]+))?\\]$");

    /** ما كُتب آخر الملاحظة. at=0 إن لم يوجد. */
    static final class Mark {
        long at, bytes, seconds;
        /** {تنزيل، رفع، ثوانٍ} أو null. */
        long[] meter;

        static Mark read(String comment) {
            Mark k = new Mark();
            Matcher m = MARK.matcher(comment == null ? "" : comment);
            if (!m.find()) return k;
            k.at = RouterOps.epoch(m.group(1));
            k.bytes = CardInfo.num(m.group(2)) * MB;
            k.seconds = CardInfo.seconds(m.group(3));
            if (m.group(4) != null) k.meter = new long[]{CardInfo.num(m.group(4)), CardInfo.num(m.group(5)), CardInfo.seconds(m.group(6))};
            return k;
        }

        static String write(String comment, long at, long bytes, long seconds, long[] meter) {
            String s = MARK.matcher(comment == null ? "" : comment).replaceFirst("");
            if (at == 0) return s;
            return (s + " [" + RouterOps.format().format(new Date(at)) + (bytes >= MB ? " +" + bytes / MB + "MB" : "")
                    + (seconds > 0 ? " +" + CardInfo.time(seconds) : "")
                    + (meter == null ? "" : " @" + meter[0] + "/" + meter[1] + "/" + CardInfo.time(meter[2])) + "]").trim();
        }
    }

    /** الرصيد الحالي لكرت. */
    public static final class Pack {
        public String profile = "";
        /** بداية الرصيد بساعة الراوتر، 0 إن لم تُعرف. */
        public long since;
        /** باقي ما قبل التعبئة، يضاف إلى حدود الباقة. */
        public long bytes, seconds;
        /** قراءة العداد عند بدء الرصيد {تنزيل، رفع، ثوانٍ}، أو null إن لم تُسجل. */
        public long[] meter;
        /** اليوزر منجر يقبل الكرت الآن. */
        public boolean live;
    }

    /** attached: صفوف user-profile للكرت. validity: مدة كل بروفايل. */
    public static Pack pack(List<Map<String, String>> attached, Map<String, String> validity, String comment) {
        Pack p = new Pack();
        if (attached == null || attached.isEmpty()) return p;
        List<Map<String, String>> l = sorted(attached);
        int now = current(l);
        p.live = now >= 0;
        Mark k = Mark.read(comment);
        // باقتان أو أكثر مع وقت تعبئة: تراكم، والباقة هي الأخيرة
        boolean stacked = l.size() > 1 && k.at > 0;
        Map<String, String> a = l.get(stacked || now < 0 ? l.size() - 1 : now);
        p.profile = a.get("profile") == null ? "" : a.get("profile");
        p.since = RouterOps.started(a.get("end-time"), validity.get(p.profile));
        if (k.at > 0 && (stacked || k.at >= p.since - 5000)) { p.since = k.at; p.bytes = k.bytes; p.seconds = k.seconds; p.meter = k.meter; }
        return p;
    }

    /** الباقة التي يستهلكها الكرت الآن أو ينتظر أول دخول لها، أو -1 إن انتهت كلها. ما قبلها منتهٍ وما بعدها في الانتظار. */
    private static int current(List<Map<String, String>> l) {
        for (int i = 0; i < l.size(); i++) if ("running-active".equals(l.get(i).get("state")) || "waiting".equals(l.get(i).get("state"))) return i;
        return -1;
    }

    private static List<Map<String, String>> sorted(List<Map<String, String>> l) {
        List<Map<String, String>> s = new ArrayList<>(l);
        s.sort((x, y) -> Long.compare(id(x), id(y)));
        return s;
    }

    private static long id(Map<String, String> m) {
        try { return Long.parseLong(m.get(".id").substring(1), 16); } catch (Exception e) { return 0; }
    }

    private static List<Map<String, String>> attached(ApiConnection c, String card) throws Exception {
        return sorted(c.execute("/user-manager/user-profile/print where user=\"" + card + "\""));
    }

    /** حدود البروفايل {بايت، ثوانٍ}، والصفر بلا حد. */
    private static long[] limits(ApiConnection c, String profile) throws Exception {
        long[] r = new long[2];
        for (Map<String, String> l : c.execute("/user-manager/profile-limitation/print")) {
            if (profile.isEmpty() || !profile.equals(l.get("profile"))) continue;
            for (Map<String, String> k : c.execute("/user-manager/limitation/print")) if (k.get("name").equals(l.get("limitation"))) {
                r[0] = CardInfo.num(k.get("transfer-limit"));
                r[1] = CardInfo.seconds(k.get("uptime-limit"));
            }
        }
        return r;
    }

    /** log: أوقات التعبئة من سجل المحاسبة، تُطلب فقط عندما لا يعرف الراوتر متى بدأ الرصيد. قد يكون null. */
    static CardInfo info(ApiConnection c, Map<String, String> u, Supplier<Map<String, Long>> log) throws Exception {
        return info(c, u, attached(c, u.get("name")), total(c, u.get(".id")), log);
    }

    private static CardInfo info(ApiConnection c, Map<String, String> u, List<Map<String, String>> attached, long[] t, Supplier<Map<String, Long>> log) throws Exception {
        String card = u.get("name");
        Map<String, String> validity = new HashMap<>();
        for (Map<String, String> p : c.execute("/user-manager/profile/print")) validity.put(p.get("name"), p.get("validity"));
        Pack p = pack(attached, validity, u.get("comment"));
        long[] max = limits(c, p.profile);
        CardInfo i = new CardInfo();
        i.svc = "um"; i.card = card; i.profile = p.profile; i.disabled = "true".equals(u.get("disabled"));
        i.limit = max[0] > 0 ? max[0] + p.bytes : 0;
        i.maxSeconds = max[1] > 0 ? max[1] + p.seconds : 0;
        if (t != null && over(t, p.meter)) {
            i.download = t[0] - p.meter[0]; i.upload = t[1] - p.meter[1]; i.seconds = t[2] - p.meter[2];
            return i;
        }
        if (t != null) { i.download = t[0]; i.upload = t[1]; i.seconds = t[2]; }
        if (p.since == 0 && p.live && log != null && i.used() > 0 && (i.limit > 0 || i.maxSeconds > 0)) p.since = log.get().getOrDefault(card, 0L);
        i.all = p.since == 0 && !p.profile.isEmpty();
        if (t == null || (p.since > 0 && t[0] + t[1] + t[2] > 0)) {
            long[] s = SessionTail.used(c, card, p.since);
            i.download = s[0]; i.upload = s[1]; i.seconds = s[2];
        }
        return i;
    }

    /** هل القراءة صالحة لهذا العداد؟ لا، إن أُعيد إنشاء الكرت بعدها. */
    public static boolean over(long[] total, long[] meter) {
        return meter != null && total[0] >= meter[0] && total[1] >= meter[1] && total[2] >= meter[2];
    }

    private static long[] total(ApiConnection c, String id) throws Exception {
        Map<String, long[]> m = RouterOps.totals(c, Collections.singletonList(id));
        return m == null ? null : m.get(id);
    }

    /** نتيجة التعبئة: وقتها، والباقي الذي تراكم. */
    public static final class Refilled { public long at, leftBytes, leftSeconds; }

    /** يعبئ الكرت: إن لم تنته باقته تُضاف الجديدة فوق الباقي، وإلا تحل محلها. الاستهلاك يبدأ من صفر في الحالتين. */
    static Refilled refill(ApiConnection c, String card, String profile, String note, Supplier<Map<String, Long>> log) throws Exception {
        Map<String, String> u = RouterOps.find(c, "/user-manager/user", "name", card);
        List<Map<String, String>> old = attached(c, card);
        int now = current(old);
        Refilled r = new Refilled();
        r.at = RouterOps.clock(c);
        boolean add = false;
        if (now >= 0) {
            long[] max = limits(c, String.valueOf(old.get(now).get("profile")));
            add = max[0] > 0 || max[1] > 0; // باقة مفتوحة لا تنتهي، فلن يصل الدور للجديدة
        }
        // الجلسة المفتوحة تتبع الرصيد القديم؛ نقطعها ليُحسب ما بعدها على الجديد
        if (kick(c, card)) Thread.sleep(1500);
        long[] meter = null;
        try { meter = total(c, u.get(".id")); } catch (Exception e) { if (!c.isConnected()) throw e; }
        // نضيف الجديد قبل حذف القديم حتى لا يبقى الكرت بلا باقة إن فشلت الإضافة
        c.execute("/user-manager/user-profile/add user=\"" + card + "\" profile=\"" + profile + "\"");
        // من هنا الكرت معبأ: لا يغير ذلك تعثر ما بعده، حتى لا يُعبأ مرتين
        for (int i = 0; i < (add ? now : old.size()); i++) {
            try { c.execute("/user-manager/user-profile/remove .id=" + old.get(i).get(".id")); } catch (Exception ignored) {}
        }
        note(c, u, note, r, meter);
        if (add) try {
            CardInfo i = info(c, u, old, meter, log);
            if (!i.finished()) {
                r.leftBytes = i.limit > 0 ? i.left() : 0;
                r.leftSeconds = i.maxSeconds > 0 ? i.maxSeconds - i.seconds : 0;
                note(c, u, note, r, meter);
            }
        } catch (Exception ignored) {} // الراوتر يراكم بنفسه حتى لو لم نعرف مقدار الباقي
        return r;
    }

    private static void note(ApiConnection c, Map<String, String> u, String note, Refilled r, long[] meter) {
        try {
            c.execute("/user-manager/user/set .id=" + u.get(".id") + " comment=\"" + Mark.write(note != null ? note : u.get("comment"), r.at, r.leftBytes, r.leftSeconds, meter) + "\"");
        } catch (Exception ignored) {}
    }

    /** الملاحظة للعرض: بلا أرقام العداد. */
    public static String shown(String comment) { return comment == null ? "" : comment.replaceFirst(" @\\d+/\\d+/[0-9wdhms:]+\\]$", "]"); }

    /** ملاحظة عدلها المستخدم بعد أن رآها مختصرة: نعيد أرقام العداد إلى مكانها. */
    public static String restore(String edited, String original) {
        String s = shown(original);
        if (original == null || s.equals(original)) return edited;
        int at = s.lastIndexOf(" [") < 0 ? 0 : s.lastIndexOf(" [");
        String mark = s.substring(at);
        return edited.endsWith(mark) ? edited.substring(0, edited.length() - mark.length()) + original.substring(at) : edited;
    }

    private static boolean kick(ApiConnection c, String card) {
        boolean any = false;
        try {
            for (Map<String, String> a : c.execute("/ip/hotspot/active/print where user=\"" + card + "\"")) {
                c.execute("/ip/hotspot/active/remove .id=" + a.get(".id"));
                any = true;
            }
        } catch (Exception ignored) {}
        return any;
    }
}
