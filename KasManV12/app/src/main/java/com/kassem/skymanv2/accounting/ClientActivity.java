package com.kassem.skymanv2.accounting;

import android.content.Intent;
import android.os.Bundle;
import android.widget.EditText;
import android.widget.LinearLayout;

import androidx.appcompat.app.AppCompatActivity;

import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.ListenerRegistration;

import java.util.ArrayList;
import java.util.List;

/** شاشة العميل: يبحث عن كرته ويعبئه فقط. */
public class ClientActivity extends AppCompatActivity {
    private LinearLayout top, result, history;
    private boolean found;
    private List<Op> ops = new ArrayList<>();
    private ListenerRegistration reg;
    private final Runnable refresh = this::render;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (!Session.on()) return;
        LinearLayout body = Ui.screen(this, "تعبئة كرتي");
        top = Ui.column(this);
        body.addView(top);
        LinearLayout s = Ui.card(this);
        EditText q = Ui.field(s, "رقم الكرت", "", Ui.TEXT);
        s.addView(Ui.button(this, "بحث", Ui.BLUE, v -> {
            found = Ui.val(q).equals(Session.me.card);
            if (!found) Ui.toast(this, "هذا الكرت غير مرتبط بحسابك. تأكد من الرقم أو راجع المدير.");
            render();
        }));
        body.addView(s);
        result = Ui.column(this);
        body.addView(result);
        history = Ui.column(this);
        body.addView(history);
        body.addView(Ui.button(this, "تسجيل الخروج", Ui.GREY, v -> Ui.confirm(this, "تسجيل الخروج",
                "الدخول مرة أخرى يحتاج إنترنت.", "خروج", () -> {
                    Session.signOut(this);
                    startActivity(new Intent(this, AccountLoginActivity.class));
                    finish();
                })));
        Session.watch(refresh);
        reg = Fire.db().collection("ops").whereEqualTo("account", Session.me.id).addSnapshotListener((x, e) -> {
            if (x == null) return;
            List<Op> l = new ArrayList<>();
            for (DocumentSnapshot d : x.getDocuments()) l.add(Op.from(d.getId(), d.getData()));
            l.sort((m, n) -> Long.compare(n.at, m.at));
            ops = l;
            render();
        });
        Books.onError = m -> Ui.toast(getApplicationContext(), m);
        render();
    }

    private void render() {
        if (!Session.on()) return;
        Acc me = Session.me;
        top.removeAllViews();
        top.addView(Ui.stat(this, me.name, Ledger.balanceText(me.balance), Ui.balanceColor(me.balance)));
        long left = Math.max(0, Ledger.available(me.balance, me.creditLimit));
        top.addView(Ui.text(this, "المتاح للتعبئة: " + Ledger.money(left), 14, Ui.GREY, false));

        result.removeAllViews();
        if (found) {
            LinearLayout c = Ui.card(this);
            c.addView(Ui.text(this, "الكرت: " + me.card, 18, Ui.BLUE, true));
            boolean waiting = false;
            for (Op o : ops) waiting |= o.status.equals(Ledger.PENDING) || o.status.equals(Ledger.RUNNING);
            if (!me.active) c.addView(Ui.text(this, "حسابك موقوف. راجع المدير.", 15, Ui.RED, true));
            else if (waiting) c.addView(Ui.text(this, "لديك تعبئة قيد التنفيذ. انتظر حتى تكتمل.", 15, Ui.ORANGE, true));
            else {
                c.addView(Ui.text(this, "اختر الباقة:", 14, Ui.GREY, false));
                for (Pkg p : Session.activePackages()) {
                    if ("um".equals(me.svc) && p.umProfile.isEmpty()) continue;
                    boolean ok = p.price <= left;
                    android.widget.Button b = Ui.button(this, p.label(), ok ? Ui.GREEN : Ui.GREY, v -> buy(p));
                    b.setEnabled(ok);
                    b.setAlpha(ok ? 1f : 0.55f);
                    c.addView(b);
                }
            }
            result.addView(c);
        }

        history.removeAllViews();
        if (!ops.isEmpty()) history.addView(Ui.text(this, "آخر العمليات", 16, Ui.BLUE, true));
        for (Op o : ops.subList(0, Math.min(30, ops.size()))) {
            LinearLayout c = Ui.card(this);
            c.addView(Ui.text(this, o.title(), 15, 0xFF222222, true));
            c.addView(Ui.text(this, Ledger.money(o.amount) + "  •  " + Ui.date(o.at) + "\n" + o.statusText(), 13, Ui.GREY, false));
            history.addView(c);
        }
    }

    private void buy(Pkg p) {
        Acc me = Session.me;
        Ui.confirm(this, "تأكيد التعبئة", "الكرت: " + me.card + "\nالباقة: " + p.name + "\nيُحسب عليك: " + Ledger.money(p.price)
                + "\nتصل الباقة خلال دقائق عند توفر الإنترنت.", "تعبئة", () -> {
            Op o = new Op();
            o.account = me.id; o.accountName = me.name; o.kind = Ledger.REFILL; o.svc = me.svc; o.network = me.network; o.card = me.card;
            o.packageId = p.id; o.packageName = p.name; o.umProfile = p.umProfile; o.bytes = p.bytes; o.days = p.days;
            o.price = p.price; o.count = 1; o.amount = p.price; o.status = Ledger.PENDING;
            Books.add(o);
        });
    }

    @Override protected void onDestroy() {
        super.onDestroy();
        Session.unwatch(refresh);
        if (reg != null) reg.remove();
    }
}
