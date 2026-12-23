package com.kassem.skymanv2.accounting;

import android.app.AlertDialog;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Spinner;

import androidx.appcompat.app.AppCompatActivity;

import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.WriteBatch;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Map;

/** لوحة المدير: ملخص وتقارير، حسابات، باقات، عمليات. */
public class AccountingActivity extends AppCompatActivity {
    private static final String[] TABS = {"الملخص", "الحسابات", "الباقات", "العمليات"};
    private static final String[] RANGES = {"اليوم", "آخر 7 أيام", "هذا الشهر", "الشهر الماضي"};
    private int tab, range;
    private String search = "";
    private LinearLayout tabs, body, list;
    private List<Op> ops = new ArrayList<>();
    private ListenerRegistration reg;
    private final Runnable refresh = this::render;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (!Session.isManager()) { finish(); return; }
        LinearLayout root = Ui.screen(this, "المحاسبة");
        tabs = Ui.column(this);
        body = Ui.column(this);
        root.addView(tabs);
        root.addView(body);
        Session.watch(refresh);
        Books.onError = m -> Ui.toast(getApplicationContext(), m);
        query();
        show(0);
    }

    private void show(int t) {
        tab = t;
        tabs.removeAllViews();
        View[] v = new View[TABS.length];
        for (int i = 0; i < v.length; i++) {
            int n = i;
            Button b = Ui.button(this, TABS[i], i == t ? Ui.BLUE : Ui.GREY, x -> show(n));
            b.setTextSize(12);
            b.setPadding(0, 0, 0, 0);
            v[i] = b;
        }
        tabs.addView(Ui.row(this, v));
        render();
    }

    private long[] bounds() {
        Calendar c = Calendar.getInstance();
        c.set(Calendar.HOUR_OF_DAY, 0); c.set(Calendar.MINUTE, 0); c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0);
        long end = Long.MAX_VALUE;
        if (range == 1) c.add(Calendar.DAY_OF_MONTH, -6);
        if (range >= 2) c.set(Calendar.DAY_OF_MONTH, 1);
        if (range == 3) { end = c.getTimeInMillis(); c.add(Calendar.MONTH, -1); }
        return new long[]{c.getTimeInMillis(), end};
    }

    private void query() {
        if (reg != null) reg.remove();
        long[] r = bounds();
        com.google.firebase.firestore.Query from = Fire.db().collection("ops").whereGreaterThanOrEqualTo("at", r[0]);
        if (r[1] != Long.MAX_VALUE) from = from.whereLessThan("at", r[1]);
        reg = from.addSnapshotListener((q, e) -> {
            if (q == null) return;
            List<Op> l = new ArrayList<>();
            for (DocumentSnapshot d : q.getDocuments()) l.add(Op.from(d.getId(), d.getData()));
            l.sort((m, n) -> Long.compare(n.at, m.at));
            ops = l;
            render();
        });
    }

    private void render() {
        if (!Session.isManager()) return;
        if (tab == 3 && list != null && list.isAttachedToWindow()) { fillOps(); return; } // لا نفقد مربع البحث أثناء الكتابة
        body.removeAllViews();
        list = null;
        if (tab == 0) summary(); else if (tab == 1) accounts(); else if (tab == 2) packages(); else operations();
    }

    private void rangePicker() {
        Spinner s = spinner(RANGES, range);
        s.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(android.widget.AdapterView<?> p, View v, int i, long id) {
                if (i == range) return;
                range = i;
                query();
            }
            @Override public void onNothingSelected(android.widget.AdapterView<?> p) {}
        });
        body.addView(s);
    }

    private Spinner spinner(String[] items, int selected) {
        Spinner s = new Spinner(this);
        ArrayAdapter<String> a = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, items);
        a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        s.setAdapter(a);
        s.setSelection(selected);
        return s;
    }

    // ---------------- الملخص ----------------

    private void summary() {
        long debts = 0, prepaid = 0;
        for (Acc a : Session.accounts.values()) if (a.balance < 0) debts -= a.balance; else prepaid += a.balance;
        body.addView(Ui.row(this, Ui.stat(this, "ديون لك عند الناس", Ledger.money(debts), Ui.RED),
                Ui.stat(this, "أرصدة مدفوعة مسبقاً", Ledger.money(prepaid), Ui.GREEN)));
        rangePicker();
        Ledger.Report r = Ledger.report(ops);
        body.addView(Ui.row(this, Ui.stat(this, "المبيعات", Ledger.money(r.sales), Ui.BLUE),
                Ui.stat(this, "النقد المستلم", Ledger.money(r.cashIn()), Ui.GREEN)));
        body.addView(Ui.row(this, Ui.stat(this, "المصروفات", Ledger.money(r.expenses), Ui.ORANGE),
                Ui.stat(this, "صافي النقد", Ledger.money(r.netCash()), Ui.balanceColor(r.netCash()))));
        LinearLayout c = Ui.card(this);
        c.addView(Ui.text(this, "كروت جديدة: " + r.cards + "   تعبئات: " + r.refills, 14, Ui.GREY, false));
        for (Map.Entry<String, long[]> e : r.byPackage.entrySet())
            c.addView(Ui.text(this, e.getKey() + ": " + e.getValue()[0] + " × = " + Ledger.money(e.getValue()[1]), 14, 0xFF222222, false));
        body.addView(c);
        if (!r.byAccount.isEmpty()) {
            LinearLayout d = Ui.card(this);
            d.addView(Ui.text(this, "المبيعات حسب الحساب", 14, Ui.GREY, true));
            for (Map.Entry<String, Long> e : r.byAccount.entrySet())
                d.addView(Ui.text(this, e.getKey() + ": " + Ledger.money(e.getValue()), 14, 0xFF222222, false));
            body.addView(d);
        }
        body.addView(Ui.button(this, "تسجيل مصروف", Ui.ORANGE, v -> expense()));

        LinearLayout x = Ui.card(this);
        x.addView(Ui.text(this, "تنفيذ تعبئة العملاء", 16, Ui.BLUE, true));
        boolean on = RefillService.enabled(this);
        x.addView(Ui.text(this, on ? "هذا الجهاز ينفذ طلبات العملاء للشبكات المحفوظة فيه." : "هذا الجهاز لا ينفذ طلبات العملاء.", 13, Ui.GREY, false));
        x.addView(Ui.button(this, on ? "إيقاف التنفيذ من هذا الجهاز" : "تشغيل التنفيذ من هذا الجهاز", on ? Ui.RED : Ui.GREEN, v -> {
            if (on) RefillService.stop(this);
            else {
                if (Build.VERSION.SDK_INT >= 33) requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 1);
                RefillService.start(this);
            }
            render();
        }));
        x.addView(Ui.button(this, "سكربت التنفيذ من الراوتر", Ui.BLUE, v -> routerScript()));
        body.addView(x);
    }

    private void expense() {
        LinearLayout c = Ui.column(this);
        EditText amount = Ui.field(c, "المبلغ (ريال)", "", Ui.NUMBER);
        EditText note = Ui.field(c, "البيان", "", Ui.TEXT);
        Ui.form(this, "تسجيل مصروف", c, "حفظ", () -> {
            long v = Ui.num(amount);
            if (v <= 0 || Ui.val(note).isEmpty()) { Ui.toast(this, "أدخل المبلغ والبيان"); return false; }
            Op o = new Op();
            o.kind = Ledger.EXPENSE; o.amount = v; o.note = Ui.val(note); o.status = Ledger.DONE;
            Books.add(o);
            return true;
        });
    }

    private void routerScript() {
        LinearLayout c = Ui.column(this);
        c.addView(Ui.text(this, "أنشئ أولاً حساباً من نوع «راوتر» لهذه الشبكة، ثم أدخل بياناته هنا. السكربت يحتوي كلمة مرور ذلك الحساب، فلا ترسله لأحد.", 13, Ui.GREY, false));
        EditText user = Ui.field(c, "اسم مستخدم حساب الراوتر", "", Ui.TEXT);
        EditText pass = Ui.field(c, "كلمة مروره", "", Ui.PASSWORD);
        CheckBox v7 = new CheckBox(this);
        v7.setText("RouterOS الإصدار 7");
        v7.setChecked(true);
        c.addView(v7);
        Ui.form(this, "سكربت الراوتر", c, "إنشاء ومشاركة", () -> {
            String u = Ui.val(user), p = pass.getText().toString();
            Acc a = byUsername(u);
            if (a == null || !a.role.equals(Ledger.ROUTER)) { Ui.toast(this, "لا يوجد حساب راوتر بهذا الاسم"); return false; }
            if (!p.matches("[A-Za-z0-9]{8,}")) { Ui.toast(this, "كلمة مرور الراوتر: 8 أحرف إنجليزية أو أرقام على الأقل"); return false; }
            Ui.share(this, RouterScript.build(Fire.projectId(), Fire.apiKey(), Fire.mail(u), p, a.network, v7.isChecked()));
            return true;
        });
    }

    // ---------------- الحسابات ----------------

    private Acc byUsername(String u) {
        for (Acc a : Session.accounts.values()) if (a.username.equalsIgnoreCase(u)) return a;
        return null;
    }

    private void accounts() {
        body.addView(Ui.button(this, "+ حساب جديد", Ui.GREEN, v -> new AlertDialog.Builder(this).setTitle("نوع الحساب")
                .setItems(new String[]{"عميل", "موزع", "راوتر (للتنفيذ التلقائي)"}, (d, w) -> {
                    Acc a = new Acc();
                    a.role = w == 0 ? Ledger.CLIENT : w == 1 ? Ledger.DISTRIBUTOR : Ledger.ROUTER;
                    accountForm(a);
                }).show()));
        for (Acc a : Session.accounts.values()) {
            if (a.role.equals(Ledger.MANAGER)) continue;
            LinearLayout c = Ui.card(this);
            c.addView(Ui.text(this, a.name + " — " + a.roleText() + (a.active ? "" : " (موقوف)"), 16, a.active ? 0xFF222222 : Ui.GREY, true));
            if (!a.role.equals(Ledger.ROUTER)) c.addView(Ui.text(this, Ledger.balanceText(a.balance), 15, Ui.balanceColor(a.balance), true));
            c.addView(Ui.text(this, "المستخدم: " + a.username + (a.card.isEmpty() ? "" : "  •  الكرت: " + a.card)
                    + (a.network.isEmpty() ? "" : "  •  الشبكة: " + a.network), 12, Ui.GREY, false));
            c.setOnClickListener(v -> accountMenu(a));
            body.addView(c);
        }
    }

    private void accountMenu(Acc a) {
        List<String> t = new ArrayList<>();
        List<Runnable> r = new ArrayList<>();
        if (!a.role.equals(Ledger.ROUTER)) {
            t.add("كشف الحساب واستلام المبالغ");
            r.add(() -> startActivity(new Intent(this, StatementActivity.class).putExtra("account", a.id)));
        }
        t.add("تعديل البيانات"); r.add(() -> accountForm(a));
        t.add("دخول جديد (عند نسيان كلمة المرور)"); r.add(() -> newLogin(a));
        t.add(a.active ? "إيقاف الحساب" : "تفعيل الحساب");
        r.add(() -> Fire.db().document("accounts/" + a.id).update("active", !a.active));
        if (a.balance == 0) {
            t.add("حذف الحساب");
            r.add(() -> Ui.confirm(this, "حذف " + a.name, "تبقى عملياته السابقة في التقارير، ولن يستطيع الدخول.", "حذف", () -> dropLogins(a, b ->
                    b.delete(Fire.db().document("accounts/" + a.id)))));
        }
        new AlertDialog.Builder(this).setTitle(a.name).setItems(t.toArray(new String[0]), (d, w) -> r.get(w).run()).show();
    }

    private void accountForm(Acc old) {
        boolean isNew = old.id.isEmpty(), client = old.role.equals(Ledger.CLIENT), router = old.role.equals(Ledger.ROUTER);
        LinearLayout c = Ui.column(this);
        EditText name = Ui.field(c, "الاسم", old.name, Ui.TEXT);
        EditText user = isNew ? Ui.field(c, "اسم المستخدم (أحرف إنجليزية وأرقام)", "", Ui.TEXT) : null;
        EditText pass = isNew ? Ui.field(c, "كلمة المرور (8 أحرف على الأقل)", "", Ui.PASSWORD) : null;
        EditText limit = router ? null : Ui.field(c, client ? "سقف الدين بالريال" : "سقف الدين بالريال (0 = رصيد مسبق فقط)",
                isNew ? "" : String.valueOf(old.creditLimit), Ui.NUMBER);
        EditText card = client ? Ui.field(c, "رقم الكرت على الميكروتك", old.card, Ui.TEXT) : null;
        Spinner svc = client ? spinner(new String[]{"هوتسبوت", "يوزر منجر"}, "um".equals(old.svc) ? 1 : 0) : null;
        if (svc != null) c.addView(svc);
        List<String> nets = new ArrayList<>(getSharedPreferences("MikrotikNetworks", MODE_PRIVATE).getAll().keySet());
        if (!old.network.isEmpty() && !nets.contains(old.network)) nets.add(old.network);
        Spinner net = client || router ? spinner(nets.toArray(new String[0]), Math.max(0, nets.indexOf(old.network))) : null;
        if (net != null) { c.addView(Ui.text(this, "الشبكة", 13, Ui.GREY, false)); c.addView(net); }
        Ui.form(this, (isNew ? "حساب جديد: " : "تعديل: ") + old.roleText(), c, "حفظ", () -> {
            Acc a = Acc.from(old.id, old.profile());
            a.name = Ui.val(name);
            if (a.name.isEmpty()) { Ui.toast(this, "أدخل الاسم"); return false; }
            if (limit != null) {
                a.creditLimit = Ui.num(limit);
                if (a.creditLimit < 0) { Ui.toast(this, "أدخل سقف الدين"); return false; }
            }
            if (card != null) {
                a.card = Ui.val(card);
                a.svc = svc.getSelectedItemPosition() == 1 ? "um" : "hotspot";
                if (!Fire.validCard(a.card)) { Ui.toast(this, "رقم الكرت غير صالح (أحرف إنجليزية وأرقام فقط)"); return false; }
            }
            if (net != null) {
                if (net.getSelectedItem() == null) { Ui.toast(this, "أضف الشبكة أولاً من إدارة الميكروتك"); return false; }
                a.network = net.getSelectedItem().toString();
            }
            if (!isNew) {
                Map<String, Object> m = a.profile();
                m.remove("active");
                Fire.db().document("accounts/" + a.id).update(m).addOnFailureListener(e -> Ui.toast(this, "تعذر الحفظ: " + e.getMessage()));
                return true;
            }
            a.username = Ui.val(user);
            return login(a.username, pass.getText().toString(), uid -> {
                Map<String, Object> m = a.profile();
                m.put("balance", 0L);
                m.put("lastOp", "");
                WriteBatch b = Fire.db().batch();
                b.set(Fire.db().document("accounts/" + uid), m);
                b.set(Fire.db().document("logins/" + uid), AccountLoginActivity.one("account", uid));
                finishBatch(b, "تم إنشاء حساب " + a.name);
            });
        });
    }

    private interface Uid { void run(String uid); }
    private interface Fill { void run(WriteBatch b); }

    private boolean login(String user, String pass, Uid ok) {
        if (!Fire.validUsername(user) || pass.length() < 8) { Ui.toast(this, "تحقق من اسم المستخدم وكلمة المرور"); return false; }
        if (byUsername(user) != null) { Ui.toast(this, "اسم المستخدم مستعمل"); return false; }
        Fire.creator(this).createUserWithEmailAndPassword(Fire.mail(user), pass).addOnCompleteListener(t -> {
            if (t.isSuccessful()) {
                String uid = t.getResult().getUser().getUid();
                Fire.creator(this).signOut();
                ok.run(uid);
            } else if (t.getException() instanceof com.google.firebase.FirebaseNetworkException) Ui.toast(this, "إنشاء الدخول يحتاج إنترنت");
            else if (t.getException() instanceof com.google.firebase.auth.FirebaseAuthUserCollisionException) Ui.toast(this, "اسم المستخدم استُعمل سابقاً. اختر اسماً آخر.");
            else Ui.toast(this, "تعذر الإنشاء: " + t.getException().getMessage());
        });
        return true;
    }

    private void newLogin(Acc a) {
        LinearLayout c = Ui.column(this);
        c.addView(Ui.text(this, "يتوقف الدخول القديم، ويبقى الرصيد والعمليات كما هي. اختر اسم مستخدم مختلفاً عن السابق.", 13, Ui.GREY, false));
        EditText user = Ui.field(c, "اسم المستخدم الجديد", "", Ui.TEXT);
        EditText pass = Ui.field(c, "كلمة المرور الجديدة", "", Ui.PASSWORD);
        Ui.form(this, "دخول جديد: " + a.name, c, "حفظ", () -> login(Ui.val(user), pass.getText().toString(), uid -> dropLogins(a, b -> {
            b.set(Fire.db().document("logins/" + uid), AccountLoginActivity.one("account", a.id));
            b.update(Fire.db().document("accounts/" + a.id), "username", Ui.val(user));
        })));
    }

    private void dropLogins(Acc a, Fill more) {
        Fire.db().collection("logins").whereEqualTo("account", a.id).get().addOnCompleteListener(t -> {
            if (!t.isSuccessful()) { Ui.toast(this, "تحتاج هذه العملية إنترنت"); return; }
            WriteBatch b = Fire.db().batch();
            for (DocumentSnapshot d : t.getResult().getDocuments()) b.delete(d.getReference());
            more.run(b);
            finishBatch(b, "تم");
        });
    }

    private void finishBatch(WriteBatch b, String ok) {
        b.commit().addOnCompleteListener(t -> Ui.toast(getApplicationContext(), t.isSuccessful() ? ok : "تعذر الحفظ: " + t.getException().getMessage()));
    }

    // ---------------- الباقات ----------------

    private void packages() {
        body.addView(Ui.button(this, "+ باقة جديدة", Ui.GREEN, v -> packageForm(new Pkg())));
        for (Pkg p : Session.packages) {
            LinearLayout c = Ui.card(this);
            c.addView(Ui.text(this, p.label() + (p.active ? "" : " (مخفية)"), 16, p.active ? 0xFF222222 : Ui.GREY, true));
            c.addView(Ui.text(this, "المدة: " + (p.days > 0 ? p.days + " يوم" : "بدون تغيير") + "\nبروفايل يوزر منجر: "
                    + (p.umProfile.isEmpty() ? "⚠️ غير محدد" : p.umProfile), 12, Ui.GREY, false));
            c.setOnClickListener(v -> packageForm(p));
            body.addView(c);
        }
    }

    private void packageForm(Pkg old) {
        LinearLayout c = Ui.column(this);
        EditText name = Ui.field(c, "اسم الباقة", old.name, Ui.TEXT);
        EditText gb = Ui.field(c, "الحجم (جيجا)", old.bytes == 0 ? "" : old.gb(), Ui.NUMBER | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL);
        EditText price = Ui.field(c, "السعر (ريال)", old.price == 0 ? "" : String.valueOf(old.price), Ui.NUMBER);
        EditText days = Ui.field(c, "المدة بالأيام للهوتسبوت (0 = لا تغيّر المدة)", String.valueOf(old.days), Ui.NUMBER);
        EditText um = Ui.field(c, "بروفايل يوزر منجر (كما هو على الراوتر)", old.umProfile, Ui.TEXT);
        EditText hs = Ui.field(c, "بروفايل الهوتسبوت للكروت الجديدة (اختياري)", old.hotspotProfile, Ui.TEXT);
        CheckBox on = new CheckBox(this);
        on.setText("معروضة للبيع");
        on.setChecked(old.active);
        c.addView(on);
        Ui.form(this, old.id.isEmpty() ? "باقة جديدة" : "تعديل الباقة", c, "حفظ", () -> {
            Pkg p = new Pkg();
            double g;
            try { g = Double.parseDouble(Ui.val(gb)); } catch (Exception e) { g = 0; }
            p.name = Ui.val(name); p.bytes = (long) (g * Pkg.GB); p.price = Ui.num(price); p.days = Ui.num(days);
            p.umProfile = Ui.val(um); p.hotspotProfile = Ui.val(hs); p.active = on.isChecked();
            if (p.name.isEmpty() || p.bytes <= 0 || p.price <= 0 || p.days < 0) { Ui.toast(this, "أكمل الاسم والحجم والسعر والمدة"); return false; }
            if (!Fire.validProfile(p.umProfile) || !Fire.validProfile(p.hotspotProfile)) { Ui.toast(this, "اسم البروفايل يحتوي رموزاً غير مدعومة"); return false; }
            p.prevPrice = old.price == 0 ? p.price : old.price != p.price ? old.price : old.prevPrice;
            String id = old.id.isEmpty() ? Fire.db().collection("packages").document().getId() : old.id;
            Fire.db().document("packages/" + id).set(p.map()).addOnFailureListener(e -> Ui.toast(getApplicationContext(), "تعذر الحفظ: " + e.getMessage()));
            return true;
        });
    }

    // ---------------- العمليات ----------------

    private void operations() {
        rangePicker();
        EditText q = Ui.field(body, "بحث برقم الكرت أو اسم الحساب", search, Ui.TEXT);
        q.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { search = s.toString().trim(); if (list != null) fillOps(); }
            @Override public void afterTextChanged(android.text.Editable s) {}
        });
        list = Ui.column(this);
        body.addView(list);
        fillOps();
    }

    private void fillOps() {
        list.removeAllViews();
        int n = 0;
        for (Op o : ops) {
            if (!search.isEmpty() && !(o.card + " " + o.accountName + " " + o.note + " " + o.byName).contains(search)) continue;
            if (++n > 200) { list.addView(Ui.text(this, "تظهر أول 200 عملية. استعمل البحث لتضييق النتائج.", 13, Ui.GREY, false)); break; }
            list.addView(StatementActivity.row(this, o));
        }
        if (n == 0) list.addView(Ui.text(this, "لا توجد عمليات", 14, Ui.GREY, false));
    }

    @Override protected void onDestroy() {
        super.onDestroy();
        Session.unwatch(refresh);
        if (reg != null) reg.remove();
    }
}
