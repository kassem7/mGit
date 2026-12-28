package com.kassem.skymanv2.accounting;

import static com.kassem.skymanv2.accounting.Tr.t;

import com.kassem.skymanv2.ArchiveRouter;
import com.kassem.skymanv2.RouterSockets;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

import me.legrange.mikrotik.ApiConnection;

/**
 * يربط باقات المحاسبة بباقات اليوزر منجر على الراوتر، وينشئ الناقص منها مع حد البيانات والمدة.
 * إن كانت للباقة مدة فيجب أن تطابق أيضاً.
 * الربط على الحجم نفسه بالبايت: باقة مكتوب عليها "12 جيجا" وحدها 12000000000 لا تُربط لأنها تعطي 11.18.
 */
final class UmLink {
    private UmLink() {}

    static final class Result {
        final Map<String, String> profiles = new LinkedHashMap<>(); // رقم الباقة ← اسمها على الراوتر
        final List<String> linked = new ArrayList<>(), created = new ArrayList<>(), unclear = new ArrayList<>();
    }

    private static final class Prof { String name; long bytes, uptime, seconds; int limits; }

    static String autoName(Pkg p) { return p.gb() + "GB" + (p.days > 0 ? "-" + p.days + "d" : ""); }

    static Result run(ApiConnection c, List<Pkg> packages) throws Exception {
        boolean v7 = RouterOps.isV7(c);
        String profile = v7 ? "/user-manager/profile" : "/tool/user-manager/profile";
        String limitation = v7 ? "/user-manager/limitation" : profile + "/limitation", link = v7 ? "/user-manager/profile-limitation" : profile + "/profile-limitation";
        Map<String, Prof> all = new LinkedHashMap<>();
        Map<String, Map<String, String>> limits = new HashMap<>();
        String owner = "admin";
        for (Map<String, String> m : c.execute(profile + "/print")) {
            Prof p = new Prof();
            p.name = m.get("name");
            p.seconds = CardInfo.seconds(m.get("validity"));
            if (m.get("owner") != null) owner = m.get("owner");
            if (p.name != null) all.put(p.name, p);
        }
        for (Map<String, String> m : RouterSockets.print(c, limitation + "/print", ".id,name,transfer-limit,uptime-limit")) limits.put(m.get("name"), m);
        for (Map<String, String> m : RouterSockets.print(c, link + "/print", ".id,profile,limitation")) {
            Prof p = all.get(m.get("profile"));
            Map<String, String> l = limits.get(m.get("limitation"));
            if (p == null) continue;
            p.limits++;
            if (l != null) { p.bytes = CardInfo.num(l.get("transfer-limit")); p.uptime = CardInfo.seconds(l.get("uptime-limit")); }
        }

        Result r = new Result();
        for (Pkg k : packages) {
            if (!k.umProfile.isEmpty() && all.containsKey(k.umProfile)) continue; // مربوطة وموجودة
            if (k.umProfile.isEmpty()) {
                List<Prof> fit = new ArrayList<>();
                for (Prof p : all.values()) if (p.limits == 1 && p.bytes == k.bytes && (k.days == 0 || p.seconds == k.days * 86400) && !UmArchive.isLeftover(p.name) && Fire.validProfile(p.name)) fit.add(p);
                fit = narrow(fit, p -> same(p.name, k));
                if (fit.size() > 1 && !alike(fit)) {
                    List<String> names = new ArrayList<>();
                    for (Prof p : fit) names.add(p.name);
                    r.unclear.add(Tr.show(k.name) + ": " + String.join(t("، "), names));
                    continue;
                }
                if (!fit.isEmpty()) {
                    r.profiles.put(k.id, fit.get(0).name);
                    r.linked.add(Tr.show(k.name) + " ← " + fit.get(0).name);
                    continue;
                }
            }
            String want = k.umProfile.isEmpty() ? autoName(k) : k.umProfile, name = want;
            for (int i = 2; all.containsKey(name); i++) name = want + "-" + i;
            create(c, v7, owner, profile, limitation, link, name, k, limits);
            Prof p = new Prof();
            p.name = name; p.bytes = k.bytes; p.seconds = k.days * 86400; p.limits = 1;
            all.put(name, p);
            r.profiles.put(k.id, name);
            r.created.add(Tr.show(k.name) + " ← " + name);
        }
        return r;
    }

    private static List<Prof> narrow(List<Prof> l, Predicate<Prof> by) {
        if (l.size() < 2) return l;
        List<Prof> out = new ArrayList<>();
        for (Prof p : l) if (by.test(p)) out.add(p);
        return out.isEmpty() ? l : out;
    }

    private static boolean same(String name, Pkg k) {
        String n = name.toLowerCase(java.util.Locale.US).replaceAll("[\\s_-]", "");
        return name.equals(k.name) || n.equals(k.gb() + "gb") || n.equals(k.gb() + "g") || n.equals(k.gb());
    }

    private static boolean alike(List<Prof> l) {
        for (Prof p : l) if (p.seconds != l.get(0).seconds || p.uptime != l.get(0).uptime) return false;
        return true;
    }

    private static void create(ApiConnection c, boolean v7, String owner, String profile, String limitation, String link, String name, Pkg k, Map<String, Map<String, String>> limits) throws Exception {
        String q = ArchiveRouter.quote(name), own = v7 ? "" : " owner=" + ArchiveRouter.quote(owner);
        // حد بالاسم نفسه من محاولة انقطعت: يُستعمل إن كان بالحجم نفسه بلا وقت
        String limit = name;
        for (int i = 2; limits.containsKey(limit); i++) {
            Map<String, String> l = limits.get(limit);
            if (CardInfo.num(l.get("transfer-limit")) == k.bytes && CardInfo.seconds(l.get("uptime-limit")) == 0) break;
            limit = name + "-" + i;
        }
        String lq = ArchiveRouter.quote(limit);
        if (!limits.containsKey(limit)) c.execute(limitation + "/add name=" + lq + own + " transfer-limit=" + k.bytes);
        c.execute(profile + "/add name=" + q + own + " name-for-users=" + q
                + (k.days > 0 ? " validity=" + k.days + "d" : v7 ? " validity=unlimited" : "") + (v7 ? " starts-when=first-auth" : " starts-at=logon"));
        try { c.execute(link + "/add profile=" + q + " limitation=" + lq); }
        catch (Exception e) {
            // باقة بلا حد تعطي إنترنت مفتوحاً، فلا نتركها
            if (RouterOps.rejected(e)) try { c.execute(profile + "/remove .id=" + RouterOps.find(c, profile, "name", name).get(".id")); } catch (Exception ignored) {}
            throw e;
        }
    }
}
