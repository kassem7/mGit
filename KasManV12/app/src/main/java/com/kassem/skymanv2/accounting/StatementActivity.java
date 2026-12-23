package com.kassem.skymanv2.accounting;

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
        body = Ui.screen(this, "كشف حساب");
        Session.watch(refresh);
        reg = Fire.db().collection("ops").whereEqualTo("account", id).addSnapshotListener((x, e) -> {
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
        body.addView(Ui.text(this, "سقف الدين: " + Ledger.money(a.creditLimit) + "   المتاح: "
                + Ledger.money(Math.max(0, Ledger.available(a.balance, a.creditLimit))), 13, Ui.GREY, false));
        if (Session.isManager()) {
            body.addView(Ui.row(this, Ui.button(this, "استلام مبلغ", Ui.GREEN, v -> entry(a, Ledger.PAYMENT)),
                    Ui.button(this, "إضافة دين سابق", Ui.ORANGE, v -> entry(a, Ledger.ADJUST))));
        }
        body.addView(Ui.button(this, "مشاركة كشف الحساب", Ui.BLUE, v -> Ui.share(this, statement(a))));
        for (Op o : ops) body.addView(row(this, o));
        if (ops.isEmpty()) body.addView(Ui.text(this, "لا توجد حركات بعد", 14, Ui.GREY, false));
    }

    private void entry(Acc a, String kind) {
        boolean pay = kind.equals(Ledger.PAYMENT);
        LinearLayout c = Ui.column(this);
        c.addView(Ui.text(this, Ledger.balanceText(a.balance), 15, Ui.balanceColor(a.balance), true));
        EditText amount = Ui.field(c, "المبلغ (ريال)", pay && a.balance < 0 ? String.valueOf(-a.balance) : "", Ui.NUMBER);
        EditText note = Ui.field(c, "ملاحظة (اختياري)", "", Ui.TEXT);
        Ui.form(this, pay ? "استلام مبلغ من " + a.name : "إضافة دين على " + a.name, c, "حفظ", () -> {
            long v = Ui.num(amount);
            if (v <= 0) { Ui.toast(this, "أدخل مبلغاً صحيحاً"); return false; }
            Op o = new Op();
            o.account = a.id; o.accountName = a.name; o.kind = kind; o.amount = v; o.note = Ui.val(note); o.status = Ledger.DONE;
            Books.add(o);
            return true;
        });
    }

    private String statement(Acc a) {
        StringBuilder s = new StringBuilder("كشف حساب: " + a.name + "\n" + Ledger.balanceText(a.balance) + "\n" + Ui.date(System.currentTimeMillis()) + "\n\n");
        for (Op o : ops) s.append(Ui.date(o.at)).append(" | ").append(o.title()).append(" | ")
                .append(o.delta > 0 ? "+" : "").append(Ledger.money(o.delta)).append('\n');
        return s.toString();
    }

    /** سطر عملية؛ الضغط عليه يفتح خيارات المدير. */
    static LinearLayout row(AppCompatActivity x, Op o) {
        LinearLayout c = Ui.card(x);
        c.addView(Ui.text(x, o.title() + (o.cash ? " (نقدي)" : ""), 15, 0xFF222222, true));
        int color = o.status.equals(Ledger.FAILED) ? Ui.GREY : o.kind.equals(Ledger.PAYMENT) ? Ui.GREEN : Ui.RED;
        c.addView(Ui.text(x, Ledger.money(o.amount), 16, color, true));
        String d = o.accountName + "  •  " + Ui.date(o.at) + "\n" + o.statusText() + "  •  سجلها " + o.byName;
        if (!o.note.isEmpty()) d += "\n" + o.note;
        if (!o.error.isEmpty()) d += "\n" + o.error;
        c.addView(Ui.text(x, d, 12, Ui.GREY, false));
        if (Session.isManager()) c.setOnClickListener(v -> menu(x, o));
        return c;
    }

    private static void menu(AppCompatActivity x, Op o) {
        List<String> t = new ArrayList<>();
        List<Runnable> r = new ArrayList<>();
        boolean open = Ledger.isSale(o.kind) && !o.status.equals(Ledger.DONE) && !o.status.equals(Ledger.FAILED);
        if (open) {
            t.add("تأكيد أنها تمت"); r.add(() -> Books.settle(o, o.count, ""));
            t.add("لم تتم: رد المبلغ"); r.add(() -> Books.settle(o, 0, "ردها المدير"));
            if (o.byRole.equals(Ledger.CLIENT) && !o.status.equals(Ledger.PENDING)) {
                t.add("إعادة التنفيذ على الراوتر"); r.add(() -> Books.status(o, Ledger.PENDING, ""));
            }
        }
        if (!o.status.equals(Ledger.FAILED)) { t.add("تعديل المبلغ"); r.add(() -> edit(x, o)); }
        t.add("حذف العملية");
        r.add(() -> Ui.confirm(x, "حذف العملية", o.title() + "\n" + Ledger.money(o.amount)
                + "\nسيُصحح رصيد الحساب. الحذف لا يغير الكرت على الراوتر.", "حذف", () -> Books.delete(o)));
        new AlertDialog.Builder(x).setTitle(o.title()).setItems(t.toArray(new String[0]), (d, w) -> r.get(w).run()).show();
    }

    private static void edit(AppCompatActivity x, Op o) {
        LinearLayout c = Ui.column(x);
        EditText amount = Ui.field(c, "المبلغ (ريال)", String.valueOf(o.amount), Ui.NUMBER);
        EditText note = Ui.field(c, "ملاحظة", o.note, Ui.TEXT);
        Ui.form(x, "تعديل العملية", c, "حفظ", () -> {
            long v = Ui.num(amount);
            if (v < 0) { Ui.toast(x, "أدخل مبلغاً صحيحاً"); return false; }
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
