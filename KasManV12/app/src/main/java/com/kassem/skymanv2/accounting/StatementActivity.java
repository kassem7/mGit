package com.kassem.skymanv2.accounting;

import static com.kassem.skymanv2.accounting.Tr.t;

import android.app.AlertDialog;
import android.os.Bundle;
import android.widget.EditText;
import android.widget.LinearLayout;

import androidx.appcompat.app.AppCompatActivity;

import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.ListenerRegistration;

import java.util.ArrayList;
import java.util.List;

/** كشف حساب. المدير يستلم المبالغ ويعدل ويحذف؛ الموزع يشاهد حسابه فقط. */
public class StatementActivity extends AppCompatActivity {
    private String id;
    private LinearLayout body;
    private List<Op> ops = new ArrayList<>();
    private ListenerRegistration reg;
    private final Runnable refresh = this::render;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (!Session.on()) return;
        id = Session.isManager() && getIntent().hasExtra("account") ? getIntent().getStringExtra("account") : Session.me.id;
        body = Ui.screen(this, t("كشف حساب"));
        Session.watch(refresh);
        reg = Live.on(Fire.col("ops").whereEqualTo("account", id), (x, e) -> {
            if (x == null) return;
            List<Op> l = new ArrayList<>();
            for (DocumentSnapshot d : x.getDocuments()) l.add(Op.from(d.getId(), d.getData()));
            l.sort((m, n) -> Long.compare(n.at, m.at));
            ops = l;
            render();
        });
        render();
    }

    private Acc acc() { return Session.isManager() ? Session.accounts.get(id) : Session.me; }

    private void render() {
        if (!Session.on()) return;
        Acc a = acc();
        if (a == null) return;
        body.removeAllViews();
        body.addView(Ui.stat(this, a.name + " — " + a.roleText(), Ledger.balanceText(a.balance), Ui.balanceColor(a.balance)));
        body.addView(Ui.text(this, t("سقف الدين: {0}   المتاح: {1}", Ledger.money(a.creditLimit), Ledger.money(Math.max(0, Ledger.available(a.balance, a.creditLimit)))), 13, Ui.GREY, false));
        if (Session.isManager()) {
            body.addView(Ui.row(this, Ui.button(this, t("استلام مبلغ"), Ui.GREEN, v -> entry(a, Ledger.PAYMENT)),
                    Ui.button(this, t("إضافة دين سابق"), Ui.ORANGE, v -> entry(a, Ledger.ADJUST))));
        }
        body.addView(Ui.button(this, t("مشاركة كشف الحساب"), Ui.BLUE, v -> Ui.share(this, statement(a))));
        for (Op o : ops) body.addView(row(this, o));
        if (ops.isEmpty()) body.addView(Ui.text(this, t("لا توجد حركات بعد"), 14, Ui.GREY, false));
    }

    private void entry(Acc a, String kind) {
        boolean pay = kind.equals(Ledger.PAYMENT);
        LinearLayout c = Ui.column(this);
        c.addView(Ui.text(this, Ledger.balanceText(a.balance), 15, Ui.balanceColor(a.balance), true));
        EditText amount = Ui.field(c, t("المبلغ (ريال)"), pay && a.balance < 0 ? String.valueOf(-a.balance) : "", Ui.NUMBER);
        EditText note = Ui.field(c, t("ملاحظة (اختياري)"), "", Ui.TEXT);
        Ui.form(this, pay ? t("استلام مبلغ من {0}", a.name) : t("إضافة دين على {0}", a.name), c, t("حفظ"), () -> {
            long v = Ui.num(amount);
            if (v <= 0) { Ui.toast(this, t("أدخل مبلغاً صحيحاً")); return false; }
            Op o = new Op();
            o.account = a.id; o.accountName = a.name; o.kind = kind; o.amount = v; o.note = Ui.val(note); o.status = Ledger.DONE;
            Books.add(o);
            return true;
        });
    }

    private String statement(Acc a) {
        StringBuilder s = new StringBuilder(t("كشف حساب: {0}\n{1}\n{2}\n\n", a.name, Ledger.balanceText(a.balance), Ui.date(System.currentTimeMillis())));
        for (Op o : ops) s.append(Ui.date(o.at)).append(" | ").append(o.title()).append(" | ")
                .append(o.delta > 0 ? "+" : "").append(Ledger.money(o.delta)).append('\n');
        return s.toString();
    }

    /** سطر عملية؛ الضغط عليه يفتح خيارات المدير. */
    static LinearLayout row(AppCompatActivity x, Op o) {
        LinearLayout c = Ui.card(x);
        c.addView(Ui.text(x, o.title() + (o.cash ? t(" (نقدي)") : ""), 15, 0xFF222222, true));
        int color = o.status.equals(Ledger.FAILED) ? Ui.GREY : o.kind.equals(Ledger.PAYMENT) ? Ui.GREEN : Ui.RED;
        c.addView(Ui.text(x, Ledger.money(o.amount), 16, color, true));
        String d = t("{0}  •  {1}\n{2}  •  سجلها {3}", o.accountName, Ui.date(o.at), o.statusText(), Tr.show(o.byName));
        if (!o.note.isEmpty()) d += "\n" + Tr.show(o.note);
        if (!o.error.isEmpty()) d += "\n" + Tr.show(o.error);
        c.addView(Ui.text(x, d, 12, Ui.GREY, false));
        if (Session.isManager()) c.setOnClickListener(v -> menu(x, o));
        return c;
    }

    private static void menu(AppCompatActivity x, Op o) {
        List<String> t = new ArrayList<>();
        List<Runnable> r = new ArrayList<>();
        boolean open = Ledger.isSale(o.kind) && !o.status.equals(Ledger.DONE) && !o.status.equals(Ledger.FAILED);
        if (open) {
            t.add(t("تأكيد أنها تمت")); r.add(() -> Books.settle(o, o.count, ""));
            t.add(t("لم تتم: رد المبلغ")); r.add(() -> Books.settle(o, 0, t("ردها المدير")));
            if (o.byRole.equals(Ledger.CLIENT) && !o.status.equals(Ledger.PENDING)) {
                t.add(t("إعادة التنفيذ على الراوتر")); r.add(() -> Books.status(o, Ledger.PENDING, ""));
            }
        }
        if (!o.status.equals(Ledger.FAILED)) { t.add(t("تعديل المبلغ")); r.add(() -> edit(x, o)); }
        t.add(t("حذف العملية"));
        r.add(() -> Ui.confirm(x, t("حذف العملية"), t("{0}\n{1}\nسيُصحح رصيد الحساب. الحذف لا يغير الكرت على الراوتر.", o.title(), Ledger.money(o.amount)), t("حذف"), () -> Books.delete(o)));
        new AlertDialog.Builder(x).setTitle(o.title()).setItems(t.toArray(new String[0]), (d, w) -> r.get(w).run()).show();
    }

    private static void edit(AppCompatActivity x, Op o) {
        LinearLayout c = Ui.column(x);
        EditText amount = Ui.field(c, t("المبلغ (ريال)"), String.valueOf(o.amount), Ui.NUMBER);
        EditText note = Ui.field(c, t("ملاحظة"), o.note, Ui.TEXT);
        Ui.form(x, t("تعديل العملية"), c, t("حفظ"), () -> {
            long v = Ui.num(amount);
            if (v < 0) { Ui.toast(x, t("أدخل مبلغاً صحيحاً")); return false; }
            Books.edit(o, v, Ui.val(note));
            return true;
        });
    }

    @Override protected void onDestroy() {
        super.onDestroy();
        Session.unwatch(refresh);
        if (reg != null) reg.remove();
    }
}
