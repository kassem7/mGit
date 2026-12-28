package com.kassem.skymanv2.accounting;

import static com.kassem.skymanv2.accounting.Tr.t;

import android.content.Context;

import com.kassem.skymanv2.ArchiveRouter;
import com.kassem.skymanv2.CardModel;
import com.kassem.skymanv2.RouterSockets;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.IntConsumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import me.legrange.mikrotik.ApiConnection;

/**
 * سحب كروت اليوزر منجر إلى الأرشيف وإعادتها إليه، للإصدارين 6 و7.
 *
 * حد الكرت في اليوزر منجر يأتي من باقته لا من الكرت. فالكرت الذي بقي له جزء من باقته يعود على باقة "متبقٍ"
 * منسوخة منها: "500~800MB~20h". ما استُهلك جزء منه يُقرب باقيه للأعلى حتى تشترك كروت كثيرة في باقة واحدة.
 * والكرت المنتهي يعود بلا باقة، فيرفض الراوتر دخوله حتى يُعبأ.
 */
public final class UmArchive {
    private UmArchive() {}

    private static final long MB = 1L << 20;
    private static final Pattern LEFT = Pattern.compile("^(.+)~(\\d+)MB~(\\d+)h$");

    /** هل هي باقة "متبقٍ" أنشأها الأرشيف؟ لا تظهر في قوائم اختيار الباقات. */
    public static boolean isLeftover(String profile) { return profile != null && LEFT.matcher(profile).matches(); }

    /** الباقة الأصلية لباقة "متبقٍ"، أو الاسم نفسه. */
    public static String base(String profile) {
        Matcher m = LEFT.matcher(profile);
        return m.matches() ? m.group(1) : profile;
    }

    /** اسم الباقة التي يعود عليها الكرت، أو null إن كان منتهياً. size = {بايت، ثوانٍ} للباقة الأصلية. */
    public static String target(CardModel k, long[] size) {
        if (k.state() == CardModel.State.DONE) return null;
        long bytes = k.limit <= 0 ? 0 : k.used <= 0 ? k.limit : up(k.left(), Math.max(MB, size[0] / 20));
        long seconds = k.maxSeconds <= 0 ? 0 : k.seconds <= 0 ? k.maxSeconds : up(k.maxSeconds - k.seconds, Math.max(3600, size[1] / 10));
        if (bytes == size[0] && seconds == size[1]) return k.profile;
        return k.profile + "~" + up(bytes, MB) / MB + "MB~" + up(seconds, 3600) / 3600 + "h";
    }

    private static long up(long v, long step) { return (v + step - 1) / step * step; }

    /** باقات الراوتر وحدودها. */
    private static final class Packs {
        final boolean v7;
        final String profile, limitation, link;
        final Map<String, Map<String, String>> profiles = new LinkedHashMap<>(), limitations = new HashMap<>(), links = new HashMap<>();

        Packs(ApiConnection c, boolean v7) throws Exception {
            this.v7 = v7;
            profile = v7 ? "/user-manager/profile" : "/tool/user-manager/profile";
            limitation = v7 ? "/user-manager/limitation" : profile + "/limitation";
            link = v7 ? "/user-manager/profile-limitation" : profile + "/profile-limitation";
            load(c);
        }

        void load(ApiConnection c) throws Exception {
            profiles.clear(); limitations.clear(); links.clear();
            for (Map<String, String> m : RouterSockets.print(c, profile + "/print", ".id,name,validity")) profiles.put(m.get("name"), m);
            for (Map<String, String> m : RouterSockets.print(c, limitation + "/print", ".id,name,transfer-limit,uptime-limit")) limitations.put(m.get("name"), m);
            for (Map<String, String> m : RouterSockets.print(c, link + "/print", ".id,profile,limitation")) links.put(m.get("profile"), m);
        }

        long[] size(String name) {
            Map<String, String> l = links.get(name), k = l == null ? null : limitations.get(l.get("limitation"));
            return k == null ? new long[2] : new long[]{CardInfo.num(k.get("transfer-limit")), CardInfo.seconds(k.get("uptime-limit"))};
        }

        /** ينشئ باقة المتبقي نسخة من الأصلية، فتبقى لها سرعتها وبقية إعداداتها. */
        void ensure(ApiConnection c, String name) throws Exception {
            if (profiles.containsKey(name) && (!isLeftover(name) || links.containsKey(name))) return;
            Matcher m = LEFT.matcher(name);
            if (!m.matches()) throw new IllegalArgumentException(t("الباقة {0} غير موجودة على الراوتر", name));
            String from = m.group(1), q = ArchiveRouter.quote(name);
            Map<String, String> p = profiles.get(from), l = links.get(from), k = l == null ? null : limitations.get(l.get("limitation"));
            if (p == null) throw new IllegalArgumentException(t("الباقة {0} غير موجودة على الراوتر", from));
            String owner = v7 ? "" : " owner=" + ArchiveRouter.quote(owner(c));
            if (!limitations.containsKey(name))
                c.execute(limitation + "/add name=" + q + (k == null ? owner : " copy-from=" + k.get(".id"))
                        + " transfer-limit=" + CardInfo.num(m.group(2)) * MB + " uptime-limit=" + CardInfo.time(CardInfo.num(m.group(3)) * 3600));
            // الإصدار 7 يطلب المدة صراحة حتى مع النسخ
            if (!profiles.containsKey(name))
                c.execute(profile + "/add name=" + q + " name-for-users=" + q + " copy-from=" + p.get(".id") + (v7 ? " validity=" + p.get("validity") : ""));
            c.execute(link + "/add" + (l == null ? "" : " copy-from=" + l.get(".id")) + " profile=" + q + " limitation=" + q);
            load(c);
        }

        private String owner(ApiConnection c) throws Exception {
            for (Map<String, String> m : c.execute(profile + "/print")) if (m.get("owner") != null) return m.get("owner");
            return "admin";
        }
    }

    private static String users(boolean v7) { return (v7 ? "/user-manager" : "/tool/user-manager") + "/user"; }

    /** باقات الراوتر للاختيار: الاسم ← {بايت، ثوانٍ}، والصفر بلا حد. */
    public static Map<String, long[]> packages(ApiConnection c) throws Exception {
        Packs p = new Packs(c, RouterOps.isV7(c));
        Map<String, long[]> out = new LinkedHashMap<>();
        for (String n : p.profiles.keySet()) if (!isLeftover(n)) out.put(n, p.size(n));
        return out;
    }

    public static Map<String, String> existing(ApiConnection c) throws Exception {
        boolean v7 = RouterOps.isV7(c);
        String key = v7 ? "name" : "username";
        Map<String, String> out = new HashMap<>();
        for (Map<String, String> u : RouterSockets.print(c, users(v7) + "/print", ".id," + key)) out.put(u.get(key), u.get(".id"));
        return out;
    }

    // ---------------- السحب ----------------

    public static List<CardModel> pull(Context ctx, ApiConnection c, String ip, String port) throws Exception {
        boolean v7 = RouterOps.isV7(c);
        Packs packs = new Packs(c, v7);
        return v7 ? pull7(ctx, c, ip, port, packs) : pull6(c, packs);
    }

    private static List<CardModel> pull6(ApiConnection c, Packs packs) throws Exception {
        List<CardModel> out = new ArrayList<>();
        for (Map<String, String> u : RouterSockets.print(c, "/tool/user-manager/user/print",
                "username,password,comment,disabled,customer,shared-users,actual-profile,download-used,upload-used,uptime-used")) {
            CardModel k = card(u, "username", u.get("actual-profile"), u.get("customer"));
            long[] size = packs.size(text(u.get("actual-profile")));
            k.limit = size[0]; k.maxSeconds = size[1];
            k.used = CardInfo.num(u.get("download-used")) + CardInfo.num(u.get("upload-used"));
            k.seconds = CardInfo.seconds(u.get("uptime-used"));
            if (k.profile.isEmpty()) end(k);
            out.add(k);
        }
        return out;
    }

    private static List<CardModel> pull7(Context ctx, ApiConnection c, String ip, String port, Packs packs) throws Exception {
        List<Map<String, String>> rows = RouterSockets.print(c, "/user-manager/user/print", ".id,name,password,comment,disabled,group,shared-users");
        Map<String, List<Map<String, String>>> attached = attached(c);
        Map<String, String> validity = new HashMap<>();
        for (Map<String, String> p : packs.profiles.values()) validity.put(p.get("name"), p.get("validity"));
        List<String> ids = new ArrayList<>();
        for (Map<String, String> u : rows) ids.add(u.get(".id"));
        Map<String, long[]> totals = ids.isEmpty() ? null : RouterOps.totals(c, ids);

        List<CardModel> out = new ArrayList<>();
        Map<CardModel, Um7.Pack> of = new LinkedHashMap<>();
        Map<String, Long> since = new HashMap<>(); // كروت لا يكفي العداد لمعرفة استهلاك باقتها الحالية
        Map<String, Long> refills = null;
        for (Map<String, String> u : rows) {
            Um7.Pack p = Um7.pack(attached.get(u.get("name")), validity, u.get("comment"));
            CardModel k = card(u, "name", p.profile, u.get("group"));
            k.comment = Um7.Mark.write(k.comment, 0, 0, 0, null); // العداد يبدأ من جديد عند الاستعادة
            long[] size = packs.size(p.profile), t = totals == null ? null : totals.get(u.get(".id"));
            k.limit = size[0] > 0 ? size[0] + p.bytes : 0;
            k.maxSeconds = size[1] > 0 ? size[1] + p.seconds : 0;
            out.add(k);
            of.put(k, p);
            if (t != null && Um7.over(t, p.meter)) {
                k.used = t[0] + t[1] - p.meter[0] - p.meter[1];
                k.seconds = t[2] - p.meter[2];
                continue;
            }
            if (t != null) { k.used = t[0] + t[1]; k.seconds = t[2]; }
            if (t != null && k.used + k.seconds == 0) continue;
            long from = p.since;
            if (from == 0 && p.live && (k.limit > 0 || k.maxSeconds > 0)) {
                if (refills == null) refills = RefillLog.times(ctx, c, ip, port);
                from = refills.getOrDefault(k.name, 0L);
            }
            if (from > 0 || t == null) since.put(k.name, from);
        }
        if (!since.isEmpty()) {
            Map<String, long[]> sum = new HashMap<>();
            for (Map<String, String> s : RouterSockets.print(c, "/user-manager/session/print", "user,download,upload,uptime,started")) {
                Long from = since.get(s.get("user"));
                if (from == null || (from > 0 && RouterOps.epoch(s.get("started")) < from)) continue;
                long[] a = sum.computeIfAbsent(s.get("user"), x -> new long[2]);
                a[0] += CardInfo.num(s.get("download")) + CardInfo.num(s.get("upload"));
                a[1] += CardInfo.seconds(s.get("uptime"));
            }
            for (CardModel k : out) if (since.containsKey(k.name)) {
                long[] a = sum.getOrDefault(k.name, new long[2]);
                k.used = a[0]; k.seconds = a[1];
            }
        }
        for (Map.Entry<CardModel, Um7.Pack> e : of.entrySet()) {
            CardModel k = e.getKey();
            // الراوتر أدرى بمن انتهى: إن خالفه حسابنا فلا نحفظ رقماً خاطئاً
            if (!e.getValue().live) end(k);
            else if (k.state() == CardModel.State.DONE) k.used = CardModel.UNKNOWN;
        }
        return out;
    }

    private static CardModel card(Map<String, String> u, String key, String profile, String owner) {
        CardModel k = new CardModel();
        k.name = text(u.get(key));
        k.password = text(u.get("password"));
        k.comment = text(u.get("comment"));
        k.profile = base(text(profile));
        k.disabled = "true".equals(u.get("disabled"));
        k.server = text(owner) + "/" + text(u.get("shared-users")); // ما يلزم لإعادة إنشاء الكرت كما كان
        return k;
    }

    /** يجعل الكرت منتهياً في الأرشيف مهما كان حسابنا له. */
    private static void end(CardModel k) {
        if (k.state() == CardModel.State.DONE) return;
        if (k.limit > 0) k.used = k.limit;
        else if (k.maxSeconds > 0) k.seconds = k.maxSeconds;
        else k.limit = k.used = 1;
    }

    private static Map<String, List<Map<String, String>>> attached(ApiConnection c) throws Exception {
        Map<String, List<Map<String, String>>> out = new HashMap<>();
        for (Map<String, String> m : RouterSockets.print(c, "/user-manager/user-profile/print", ".id,user,profile,state,end-time"))
            out.computeIfAbsent(m.get("user"), x -> new ArrayList<>()).add(m);
        return out;
    }

    private static String text(String s) { return s == null ? "" : s; }

    // ---------------- الاستعادة ----------------

    /** خطأ في كرت لا يوقف البقية، وانقطاع الاتصال يوقفها. */
    public static ArchiveRouter.Result restore(ApiConnection c, List<CardModel> cards, Map<String, String> there, boolean replace, IntConsumer progress) throws Exception {
        ArchiveRouter.Result r = new ArchiveRouter.Result();
        boolean v7 = RouterOps.isV7(c);
        Packs packs = new Packs(c, v7);
        Map<String, List<Map<String, String>>> attached = v7 ? attached(c) : Collections.emptyMap();
        Map<String, long[]> meters = new HashMap<>();
        long at = 0;
        if (replace) {
            List<String> ids = new ArrayList<>();
            Set<String> names = new HashSet<>();
            for (CardModel k : cards) if (there.containsKey(k.name)) { names.add(k.name); ids.add(there.get(k.name)); }
            // الجلسة المفتوحة تكمل على الرصيد القديم، فنقطعها قبل قراءة العداد
            if (kick(c, names)) Thread.sleep(1500);
            if (v7 && !ids.isEmpty()) {
                at = RouterOps.clock(c);
                Map<String, long[]> t = RouterOps.totals(c, ids);
                if (t != null) meters = t;
            }
        }
        for (int i = 0; i < cards.size(); i++) {
            CardModel k = cards.get(i);
            String id = there.get(k.name);
            progress.accept(i + 1);
            if (id != null && !replace) { r.skipped++; continue; }
            try {
                if (k.state() == CardModel.State.OLD) throw new IllegalArgumentException(t("رصيده غير معروف. جدده في الأرشيف أولاً"));
                if (k.profile.isEmpty() && k.state() != CardModel.State.DONE) throw new IllegalArgumentException(t("بلا باقة. اختر له باقة في الأرشيف أولاً"));
                String profile = target(k, packs.size(k.profile));
                if (profile != null) packs.ensure(c, profile);
                if (id == null) add(c, v7, k, profile);
                else if (v7) replace7(c, k, id, profile, attached.getOrDefault(k.name, Collections.emptyList()), at, meters.get(id));
                else replace6(c, k, id, profile);
                if (id == null) r.added++; else r.updated++;
            } catch (Exception e) {
                if (!(e instanceof IllegalArgumentException) && !RouterOps.rejected(e))
                    throw new Exception(t("انقطع الاتصال عند الكرت {0}. اكتمل قبله {1} كرت", k.name, (r.added + r.updated)), e);
                r.failed++;
                if (r.error.isEmpty()) r.error = k.name + ": " + e.getMessage();
            }
        }
        if (v7 && r.added + r.updated > 0) try { sweep(c, packs); } catch (Exception ignored) {} // الكروت اكتملت، والتنظيف يتكرر في المرة القادمة
        return r;
    }

    private static String fields(CardModel k, String comment, boolean set) {
        return " disabled=" + (k.disabled ? "yes" : "no")
                + (set && k.password.isEmpty() ? "" : " password=" + ArchiveRouter.quote(k.password))
                + (comment.isEmpty() && !set ? "" : " comment=" + ArchiveRouter.quote(comment));
    }

    /** المنتهي يعود بلا باقة، فنحفظ اسمها في ملاحظته إن كانت فارغة. */
    private static String comment(CardModel k, String profile) { return profile == null && k.comment.isEmpty() ? k.profile : k.comment; }

    private static void add(ApiConnection c, boolean v7, CardModel k, String profile) throws Exception {
        String user = users(v7), key = v7 ? "name" : "username", name = ArchiveRouter.quote(k.name);
        int cut = k.server.lastIndexOf('/');
        String owner = cut > 0 ? k.server.substring(0, cut) : v7 ? "default" : "admin", shared = k.server.substring(cut + 1);
        c.execute(user + "/add " + key + "=" + name + fields(k, comment(k, profile), false)
                + (v7 ? owner.equals("default") ? "" : " group=" + ArchiveRouter.quote(owner) : " customer=" + ArchiveRouter.quote(owner))
                + (shared.isEmpty() ? "" : " shared-users=" + shared));
        if (profile == null) return;
        try {
            if (v7) c.execute("/user-manager/user-profile/add user=" + name + " profile=" + ArchiveRouter.quote(profile));
            else activate6(c, RouterOps.find(c, user, key, k.name).get(".id"), owner, profile);
        } catch (Exception e) {
            if (RouterOps.rejected(e)) try { c.execute(user + "/remove .id=" + RouterOps.find(c, user, key, k.name).get(".id")); } catch (Exception ignored) {}
            throw e;
        }
    }

    private static void replace7(ApiConnection c, CardModel k, String id, String profile, List<Map<String, String>> old, long at, long[] meter) throws Exception {
        // نضيف الباقة قبل حذف القديمة حتى لا يبقى الكرت بلا باقة إن رُفضت
        if (profile != null) c.execute("/user-manager/user-profile/add user=" + ArchiveRouter.quote(k.name) + " profile=" + ArchiveRouter.quote(profile));
        for (Map<String, String> o : old) c.execute("/user-manager/user-profile/remove .id=" + o.get(".id"));
        String comment = profile == null ? comment(k, null) : Um7.Mark.write(k.comment, at, 0, 0, meter);
        c.execute("/user-manager/user/set .id=" + id + fields(k, comment, true));
    }

    private static void replace6(ApiConnection c, CardModel k, String id, String profile) throws Exception {
        String user = users(false);
        c.execute(user + "/set .id=" + id + fields(k, comment(k, profile), true));
        // الباقة القديمة تبقى خلف الجديدة إن لم تُمسح، فيكمل الكرت عليها بعد انتهائه
        c.execute(user + "/clear-profiles .id=" + id);
        if (profile != null) activate6(c, id, RouterOps.find(c, user, "username", k.name).get("customer"), profile);
        c.execute(user + "/reset-counters .id=" + id);
    }

    private static void activate6(ApiConnection c, String id, String customer, String profile) throws Exception {
        c.execute("/tool/user-manager/user/create-and-activate-profile .id=" + id + " customer=" + ArchiveRouter.quote(text(customer).isEmpty() ? "admin" : customer)
                + " profile=" + ArchiveRouter.quote(profile));
    }

    private static boolean kick(ApiConnection c, Set<String> names) {
        boolean any = false;
        try {
            for (Map<String, String> a : RouterSockets.print(c, "/ip/hotspot/active/print", ".id,user")) if (names.contains(a.get("user"))) {
                c.execute("/ip/hotspot/active/remove .id=" + a.get(".id"));
                any = true;
            }
        } catch (Exception ignored) {} // لا هوتسبوت على هذا الراوتر، أو خرج المستخدم للتو
        return any;
    }

    /** يحذف باقات "متبقٍ" التي لم يعد عليها كرت، حتى لا تتراكم. لا يمس غير ما أنشأه الأرشيف. */
    private static void sweep(ApiConnection c, Packs packs) throws Exception {
        Set<String> used = new HashSet<>();
        for (List<Map<String, String>> l : attached(c).values()) for (Map<String, String> m : l) used.add(m.get("profile"));
        for (String n : new ArrayList<>(packs.profiles.keySet())) {
            Map<String, String> l = packs.links.get(n), k = packs.limitations.get(n);
            if (!isLeftover(n) || used.contains(n) || l == null || k == null || !n.equals(l.get("limitation"))) continue;
            try {
                c.execute(packs.link + "/remove .id=" + l.get(".id"));
                c.execute(packs.profile + "/remove .id=" + packs.profiles.get(n).get(".id"));
                c.execute(packs.limitation + "/remove .id=" + k.get(".id"));
            } catch (Exception e) { if (!RouterOps.rejected(e)) throw e; }
        }
    }
}
