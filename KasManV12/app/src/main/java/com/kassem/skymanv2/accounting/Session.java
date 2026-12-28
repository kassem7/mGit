package com.kassem.skymanv2.accounting;

import static com.kassem.skymanv2.accounting.Tr.t;

import android.content.Context;

import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.ListenerRegistration;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** المستخدم الحالي وبياناته الحية. تُقرأ من النسخة المحلية عند انقطاع الإنترنت. */
public final class Session {
    private Session() {}

    public interface Done { void run(String error); }

    /** دور هذا التطبيق: لكل من المدير والموزع والعميل تطبيق مستقل. */
    static String appRole = com.kassem.skymanv2.BuildConfig.ROLE;

    static volatile Acc me;
    static volatile List<Pkg> packages = new ArrayList<>();
    static volatile Map<String, Acc> accounts = new LinkedHashMap<>();
    private static final List<ListenerRegistration> regs = new ArrayList<>();
    private static final List<Runnable> watchers = new ArrayList<>();

    /** true عندما تكون المحاسبة مفعلة والمستخدم داخلاً بحسابه. */
    public static boolean on() { return Fire.configured() && me != null; }
    public static boolean isManager() { return on() && me.role.equals(Ledger.MANAGER); }
    public static boolean isDistributor() { return on() && me.role.equals(Ledger.DISTRIBUTOR); }
    static boolean isClient() { return on() && me.role.equals(Ledger.CLIENT); }
    static boolean signedIn() { return Fire.configured() && Fire.auth().getCurrentUser() != null; }

    public static boolean needsLogin() { return Fire.configured() && !on() && (signedIn() || !appRole.equals(Ledger.MANAGER)); }

    /** أول شاشة لهذا المستخدم. تطبيق العميل لا يحوي شاشة المدير الرئيسية، وفتحها فيه يوقفه. */
    public static Class<?> home() {
        if (appRole.equals(Ledger.CLIENT)) return on() ? ClientActivity.class : AccountLoginActivity.class;
        return needsLogin() ? AccountLoginActivity.class : com.kassem.skymanv2.MainActivity.class;
    }

    static void load(Done done) {
        FirebaseUser u = Fire.auth().getCurrentUser();
        if (u == null) { done.run(t("سجّل الدخول أولاً")); return; }
        Fire.db().document("logins/" + u.getUid()).get().addOnCompleteListener(t -> {
            if (!t.isSuccessful()) { done.run(t("تعذر الوصول إلى الحساب. تأكد من الإنترنت عند أول دخول.")); return; }
            DocumentSnapshot d = t.getResult();
            String id = d.getString("account");
            if (!d.exists() || id == null) { done.run(t("هذا الدخول غير مرتبط بحساب. راجع المدير.")); return; }
            String tenant = d.getString("tenant");
            Fire.tenant = tenant == null ? "" : tenant;
            Fire.at("accounts/" + id).get().addOnCompleteListener(t2 -> {
                if (!t2.isSuccessful() || !t2.getResult().exists()) { done.run(t("تعذر قراءة الحساب")); return; }
                Acc a = Acc.from(id, t2.getResult().getData());
                if (!a.active) { done.run(t("هذا الحساب موقوف. راجع المدير.")); return; }
                if (a.role.equals(Ledger.ROUTER)) { done.run(t("هذا حساب مخصص للراوتر فقط")); return; }
                if (!a.role.equals(appRole)) { done.run(t("هذا حساب {0}. استعمل تطبيق ال{1}.", a.roleText(), a.roleText())); return; }
                me = a;
                listen();
                done.run(null);
            });
        });
    }

    private static void listen() {
        stopListening();
        String id = me.id;
        regs.add(Live.on(Fire.at("accounts/" + id), (d, e) -> {
            if (d == null || !d.exists() || me == null) return;
            me = Acc.from(id, d.getData());
            changed();
        }));
        regs.add(Live.on(Fire.col("packages"), (q, e) -> {
            if (q == null) return;
            List<Pkg> l = new ArrayList<>();
            for (DocumentSnapshot d : q.getDocuments()) l.add(Pkg.from(d.getId(), d.getData()));
            l.sort(Comparator.comparingLong(p -> p.bytes));
            packages = l;
            changed();
        }));
        if (isManager()) regs.add(Live.on(Fire.col("accounts"), (q, e) -> {
            if (q == null) return;
            List<Acc> l = new ArrayList<>();
            for (DocumentSnapshot d : q.getDocuments()) l.add(Acc.from(d.getId(), d.getData()));
            l.sort(Comparator.comparing(a -> a.name));
            Map<String, Acc> m = new LinkedHashMap<>();
            for (Acc a : l) m.put(a.id, a);
            accounts = m;
            if (!q.getMetadata().isFromCache()) reserveNames();
            changed();
        }));
    }

    private static boolean reserved;
    /** حسابات ما قبل 2.1 لا تظهر في سجل الأسماء المشترك. نسجلها حتى لا يأخذ مدير شبكة أخرى اسماً مستعملاً. */
    private static void reserveNames() {
        if (reserved || Fire.linked() || !Fire.tenant.isEmpty()) return;
        reserved = true;
        for (Acc a : accounts.values()) {
            if (a.role.equals(Ledger.ROUTER) || !Fire.validUsername(a.username)) continue;
            Fire.db().runTransaction(t -> {
                if (!t.get(Fire.name(a.username)).exists()) t.set(Fire.name(a.username), Fire.link("mail", Fire.mail(a.username)));
                return null;
            });
        }
    }

    static void watch(Runnable r) { watchers.add(r); }
    static void unwatch(Runnable r) { watchers.remove(r); }
    private static void changed() { for (Runnable r : new ArrayList<>(watchers)) r.run(); }
    private static void stopListening() { for (ListenerRegistration r : regs) r.remove(); regs.clear(); }

    static List<Pkg> activePackages() {
        List<Pkg> l = new ArrayList<>();
        for (Pkg p : packages) if (p.active) l.add(p);
        return l;
    }

    public static void signOut(Context c) {
        if (!Fire.configured()) return;
        RefillService.stop(c);
        stopListening();
        me = null;
        accounts = new LinkedHashMap<>();
        packages = new ArrayList<>();
        Fire.auth().signOut();
    }
}
