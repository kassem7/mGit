package com.kassem.skymanv2.accounting;

import static com.kassem.skymanv2.accounting.Tr.t;

import android.app.Activity;
import android.app.AlertDialog;

import java.util.ArrayList;
import java.util.List;

import me.legrange.mikrotik.ApiConnection;

/**
 * نقطة ربط شاشات الكروت بالمحاسبة: اختيار باقة، ثم حجز المبلغ، ثم التنفيذ على الراوتر، ثم تثبيت ما نجح.
 * الحجز قبل التنفيذ يمنع ضياع العملية إن انغلق التطبيق في المنتصف.
 */
public final class Billing {
    private Billing() {}

    public interface Ready { void run(Ticket t); }

    /** عملية محجوزة. يجب استدعاء done أو fail بعد التنفيذ. */
    public static final class Ticket {
        public final Pkg pkg;
        final Op op;
        Ticket(Pkg p, Op o) { pkg = p; op = o; }
        public String gb() { return pkg.gb(); }
        public long bytes() { return pkg.bytes; }
        public long days() { return pkg.days; }
        public String umProfile() { return pkg.umProfile; }
        public String hotspotProfile() { return pkg.hotspotProfile; }
        /** عدد ما نجح فعلاً؛ صفر يرد المبلغ كاملاً. */
        public void done(long succeeded, String error) { Books.settle(op, succeeded, error); }
        /** فشل كرت واحد: رفض الراوتر يرد المبلغ، وانقطاع الاتصال أثناء التنفيذ يُترك للمدير. */
        public void failed(Exception e, boolean connected) {
            if (!connected || RouterOps.rejected(e)) done(0, e.getMessage());
            else unsure(e.getMessage());
        }
        /** نتيجة غير مؤكدة: يبقى المبلغ محسوباً حتى يراجعها المدير. */
        public void unsure(String error) { if (Session.isManager()) Books.status(op, Ledger.ERROR, error); }
    }

    public static boolean validCard(Activity a, String card) {
        if (Fire.validCard(card)) return true;
        Ui.toast(a, t("اسم الكرت: أحرف إنجليزية وأرقام فقط"));
        return false;
    }

    public static void create(Activity a, String svc, String ip, String port, long count, String card, Ready ready) {
        start(a, Ledger.CREATE, svc, ip, port, count, card, null, ready);
    }

    /** تعبئة كرت موجود. manual يظهر للمدير فقط للتجديد اليدوي خارج المحاسبة. */
    public static void refill(Activity a, String svc, String ip, String port, String user, String pass, String card,
                              Runnable manual, Runnable refresh) {
        if (!Fire.validCard(card)) {
            Ui.toast(a, t("اسم الكرت يحتوي رموزاً غير مدعومة"));
            if (Session.isManager()) manual.run();
            return;
        }
        start(a, Ledger.REFILL, svc, ip, port, 1, card, manual, t -> new Thread(() -> {
            String msg;
            ApiConnection c = null;
            try {
                c = RouterOps.connect(ip, port, user, pass);
                ApiConnection on = c;
                Um7.Refilled r = RouterOps.refill(c, svc, card, t.pkg.bytes, t.pkg.days, t.pkg.umProfile, () -> RefillLog.times(a, on, ip, port));
                t.done(1, "");
                msg = t("تمت تعبئة {0} بباقة {1} ✅{2}", card, Tr.show(t.pkg.name), (r != null && r.leftBytes > 0 ? t("\nأُضيفت فوق الباقي: {0}", CardInfo.size(r.leftBytes)) : ""));
            } catch (RouterOps.NoCard | RouterOps.Unreachable e) {
                t.done(0, e.getMessage());
                msg = t("{0}\nلم يُحسب أي مبلغ.", e.getMessage());
            } catch (Exception e) {
                t.unsure(e.getMessage());
                msg = t("نتيجة التعبئة غير مؤكدة: {0}\nالمبلغ محسوب حتى يراجعها المدير.", e.getMessage());
            } finally {
                if (c != null) try { c.close(); } catch (Exception ignored) {}
            }
            String m = msg;
            a.runOnUiThread(() -> { Ui.toast(a.getApplicationContext(), m); if (!a.isFinishing() && !a.isDestroyed()) refresh.run(); });
        }).start());
    }

    private static void start(Activity a, String kind, String svc, String ip, String port, long count, String card,
                              Runnable manual, Ready ready) {
        List<Pkg> l = Session.activePackages();
        if (l.isEmpty()) { Ui.toast(a, t("لا توجد باقات بعد. يضيفها المدير من شاشة المحاسبة.")); return; }
        String[] names = new String[l.size()];
        for (int i = 0; i < names.length; i++) names[i] = l.get(i).label();
        AlertDialog.Builder b = new AlertDialog.Builder(a)
                .setTitle(kind.equals(Ledger.REFILL) ? t("تعبئة {0}", card) : t("باقة الكروت ({0})", count))
                .setItems(names, (d, w) -> {
                    Pkg p = l.get(w);
                    if ("um".equals(svc) && p.umProfile.isEmpty()) {
                        Ui.toast(a, t("الباقة غير مربوطة ببروفايل يوزر منجر. يحدده المدير من: المحاسبة ← الباقات."));
                        return;
                    }
                    Op o = new Op();
                    o.kind = kind; o.svc = svc; o.network = RouterOps.networkName(a, ip, port); o.card = card;
                    o.packageId = p.id; o.packageName = p.name; o.umProfile = p.umProfile; o.bytes = p.bytes; o.days = p.days;
                    o.price = p.price; o.count = count; o.amount = p.price * count; o.status = Ledger.PENDING;
                    if (Session.isManager()) chooseAccount(a, p, o, ready);
                    else { charge(o, Session.me); confirm(a, p, o, Session.me, ready); }
                })
                .setNegativeButton(t("إلغاء"), null);
        if (manual != null && Session.isManager()) b.setNeutralButton(t("يدوي بدون محاسبة"), (d, w) -> manual.run());
        b.show();
    }

    private static void charge(Op o, Acc acc) { o.account = acc.id; o.accountName = acc.name; }

    private static void chooseAccount(Activity a, Pkg p, Op o, Ready ready) {
        List<Acc> l = new ArrayList<>();
        List<String> names = new ArrayList<>();
        names.add(t("نقدي (استلمت المبلغ)"));
        for (Acc x : Session.accounts.values()) {
            if (x.active && (x.role.equals(Ledger.CLIENT) || x.role.equals(Ledger.DISTRIBUTOR))) {
                l.add(x);
                names.add(x.name + " (" + x.roleText() + ") — " + Ledger.balanceText(x.balance));
            }
        }
        new AlertDialog.Builder(a).setTitle(t("على حساب من؟")).setItems(names.toArray(new String[0]), (d, w) -> {
            Acc acc = w == 0 ? Session.me : l.get(w - 1);
            o.cash = w == 0;
            charge(o, acc);
            confirm(a, p, o, acc, ready);
        }).setNegativeButton(t("إلغاء"), null).show();
    }

    private static void confirm(Activity a, Pkg p, Op o, Acc acc, Ready ready) {
        String msg = t("{0}\nالمبلغ: {1}", o.title(), Ledger.money(o.amount));
        if (o.cash) msg += t("\nالدفع: نقدي");
        else {
            boolean ok = Ledger.canSpend(acc.balance, acc.creditLimit, o.amount);
            if (!ok && !Session.isManager()) {
                new AlertDialog.Builder(a).setTitle(t("الرصيد لا يكفي")).setMessage(t("المطلوب {0}\nالمتاح لك {1}\nسدّد للمدير أو اطلب رفع سقف الدين.", Ledger.money(o.amount), Ledger.money(Math.max(0, Ledger.available(acc.balance, acc.creditLimit))))).setPositiveButton(t("حسناً"), null).show();
                return;
            }
            msg += t("\nالحساب: {0}\nبعد العملية: {1}", acc.name, Ledger.balanceText(acc.balance - o.amount));
            if (!ok) msg += t("\n⚠️ يتجاوز سقف الدين المحدد لهذا الحساب");
        }
        Ui.confirm(a, t("تأكيد"), msg, t("تنفيذ"), () -> ready.run(new Ticket(p, Books.add(o))));
    }
}
