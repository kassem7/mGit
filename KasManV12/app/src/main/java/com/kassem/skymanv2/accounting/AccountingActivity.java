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
        com.google.firebase.firestore.Query from = Fire.col("ops").whereGreaterThanOrEqualTo("at", r[0]);
        if (r[1] != Long.MAX_VALUE) from = from.whereLessThan("at", r[1]);
        reg = Live.on(from, (q, e) -> {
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
        offerUpdate();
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
        x.addView(Ui.button(this, "سكربت التعبئة على الراوتر", Ui.BLUE, v -> routerScript()));
        body.addView(x);

        LinearLayout n = Ui.card(this);
        n.addView(Ui.text(this, "قاعدة شبكتك", 16, Ui.BLUE, true));
        if (Fire.linked()) {
            String code = Net.label(this);
            n.addView(Ui.text(this, "بياناتك على حساب جوجلك وحدك.", 13, Ui.GREY, false));
            n.addView(Ui.text(this, "رمز الشبكة: " + code, 20, Ui.INK, true));
            n.addView(Ui.text(this, "يكتبه الموزع أو العميل مرة واحدة عند أول دخول.", 13, Ui.GREY, false));
            n.addView(Ui.soft(this, "مشاركة الرمز", v -> Ui.share(this, "رمز الشبكة: " + code)));
        } else n.addView(Ui.text(this, "بياناتك ما زالت على الخادم السابق. سجّل خروجاً ثم اختر «إنشاء شبكة أو استعادتها بحساب جوجل».", 13, Ui.RED, false));
        body.addView(n);

        boolean safe = !Session.me.recovery.isEmpty();
        LinearLayout p = Ui.card(this);
        p.addView(Ui.text(this, "بريد استرجاع كلمة المرور", 16, Ui.BLUE, true));
        p.addView(Ui.text(this, safe ? Session.me.recovery : "لم تربط بريداً. إذا نسيت كلمة المرور فلن تستطيع الدخول إلى حساباتك.", 13, safe ? Ui.GREY : Ui.RED, false));
        p.addView(Ui.soft(this, safe ? "تغيير البريد" : "ربط بريد", v -> Recovery.link(this)));
        body.addView(p);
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
        String[] nets = com.kassem.licence.Vault.prefs(this, "MikrotikNetworks").getAll().keySet().toArray(new String[0]);
        if (nets.length == 0) { Ui.toast(this, "أضف شبكة الراوتر أولاً من إدارة الميكروتك"); return; }
        java.util.Arrays.sort(nets);
        new AlertDialog.Builder(this).setTitle("على أي راوتر؟").setItems(nets, (d, w) -> new AlertDialog.Builder(this).setTitle(nets[w])
                .setItems(new String[]{"تثبيت السكربت وتشغيله الآن", "إيقاف السكربت وحذفه من الراوتر"}, (d2, x) -> {
                    if (x == 0) Ui.confirm(this, "تثبيت السكربت", "يُحفظ في الراوتر باسم " + RouterSetup.NAME + " داخل System > Scripts، ويعمل تلقائياً كل "
                            + "15 ثانية لينفذ طلبات تعبئة العملاء ويرد على استعلاماتهم حتى لو كان هاتفك مغلقاً.", "تثبيت", () -> router(nets[w], r -> installScript(nets[w], r)));
                    else Ui.confirm(this, "حذف السكربت", "لن ينفذ الراوتر طلبات العملاء بعد ذلك.", "حذف", () -> router(nets[w], r -> {
                        RouterSetup.remove(r);
                        r.close();
                        progress(null);
                        result("حُذف السكربت من الراوتر.");
                    }));
                }).show()).show();
    }

    private boolean offered;

    /** سكربت أقدم من التطبيق لا يعرف الطلبات الجديدة: نعرض تحديثه مرة عند فتح الشاشة. */
    private void offerUpdate() {
        if (offered || isFinishing()) return;
        for (Acc a : Session.accounts.values()) {
            if (!a.role.equals(Ledger.ROUTER) || !a.active || a.script >= RouterScript.VERSION || RouterOps.network(this, a.network) == null) continue;
            offered = true;
            Ui.confirm(this, "تحديث سكربت الراوتر", "السكربت المثبت على «" + a.network + "» أقدم من التطبيق. التحديث يجعل استعلام العملاء عن كروتهم يعمل ويعرض رصيداً صحيحاً بعد التعبئة.\nحدّثه الآن وأنت متصل بالراوتر.",
                    "تحديث الآن", () -> router(a.network, r -> installScript(a.network, r)));
            return;
        }
    }

    private interface OnRouter { void run(RawApi r) throws Exception; }
    private AlertDialog wait;

    private void progress(String s) {
        runOnUiThread(() -> {
            if (wait != null) wait.dismiss();
            wait = s == null || isFinishing() ? null : new AlertDialog.Builder(this).setMessage(s).setCancelable(false).show();
        });
    }

    private void result(String s) {
        runOnUiThread(() -> { if (!isFinishing()) new AlertDialog.Builder(this).setMessage(s).setPositiveButton("حسناً", null).show(); });
    }

    private void fail(Exception e) {
        progress(null);
        String m = String.valueOf(e.getMessage());
        if (m.contains("device-mode")) m += "\n\nالراوتر يمنع السكربتات المجدولة. نفّذ في Terminal:\n/system device-mode update scheduler=yes fetch=yes\nثم أكّد بزر الراوتر أو فصل الكهرباء خلال 5 دقائق، وأعد التثبيت.";
        else if (m.contains("not enough permissions")) m += "\n\nمستخدم الراوتر المحفوظ في التطبيق يحتاج صلاحيات كاملة (full).";
        result("لم يكتمل الأمر: " + m);
    }

    /** يتصل بالراوتر في الخلفية. من يستلم الاتصال يغلقه عند النجاح. */
    private void router(String net, OnRouter job) {
        progress("جاري الاتصال بالراوتر...");
        new Thread(() -> {
            RawApi r = null;
            try {
                org.json.JSONObject n = RouterOps.network(this, net);
                String port = n.optString("port");
                r = new RawApi(n.getString("ip").trim(), port.isEmpty() ? 8728 : Integer.parseInt(port), n.getString("username"), n.getString("password"));
                job.run(r);
            } catch (Exception e) {
                if (r != null) r.close();
                fail(e);
            }
        }).start();
    }

    /** ينشئ دخولاً خاصاً بالراوتر بكلمة مرور عشوائية، ثم يثبت السكربت ويقرأ نتيجة أول تشغيل. */
    private void installScript(String net, RawApi r) throws Exception {
        boolean v7 = RouterSetup.v7(r);
        String user = "router-" + random(8), pass = random(24);
        Acc old = null;
        for (Acc a : Session.accounts.values()) if (a.role.equals(Ledger.ROUTER) && a.network.equals(net)) old = a;
        Acc known = old;
        runOnUiThread(() -> {
            progress("جاري تثبيت السكربت وتشغيله...");
            Fire.creator(this).createUserWithEmailAndPassword(Fire.mail(user), pass).addOnCompleteListener(t -> {
                if (!t.isSuccessful()) { r.close(); fail(t.getException()); return; }
                String uid = t.getResult().getUser().getUid();
                Fire.creator(this).signOut();
                Fire.logins(known == null ? uid : known.id).get(com.google.firebase.firestore.Source.SERVER).addOnCompleteListener(q -> {
                    if (!q.isSuccessful()) { r.close(); fail(q.getException()); return; }
                    WriteBatch b = Fire.db().batch();
                    for (DocumentSnapshot d : q.getResult().getDocuments()) b.delete(d.getReference());
                    if (known == null) {
                        Acc a = new Acc();
                        a.role = Ledger.ROUTER; a.name = "راوتر " + net; a.username = user; a.network = net;
                        Map<String, Object> m = a.profile();
                        m.put("balance", 0L);
                        m.put("lastOp", "");
                        b.set(Fire.at("accounts/" + uid), m);
                    } else b.update(Fire.at("accounts/" + known.id), "username", user, "active", true);
                    b.set(Fire.db().document("logins/" + uid), Fire.link("account", known == null ? uid : known.id));
                    b.commit().addOnCompleteListener(c -> {
                        if (!c.isSuccessful()) { r.close(); fail(c.getException()); return; }
                        new Thread(() -> {
                            try {
                                String s = RouterSetup.install(r, RouterScript.build(Fire.projectId(), Fire.base(), Fire.apiKey(), Fire.mail(user), pass, net, v7));
                                progress(null);
                                if (s.startsWith("ok")) Fire.at("accounts/" + (known == null ? uid : known.id)).update("script", RouterScript.VERSION);
                                result(s.startsWith("ok") ? "✅ السكربت يعمل على الراوتر ووصل إلى قاعدة البيانات.\nطلبات منفذة الآن: " + s.substring(2).trim()
                                        : "ثُبّت السكربت لكنه لم يصل إلى قاعدة البيانات (" + s + ").\nتأكد أن الراوتر متصل بالإنترنت وأن DNS والوقت فيه صحيحان. سيعيد المحاولة تلقائياً.");
                            } catch (Exception e) { fail(e); } finally { r.close(); }
                        }).start();
                    });
                });
            });
        });
    }

    private static String random(int n) {
        java.security.SecureRandom r = new java.security.SecureRandom();
        StringBuilder b = new StringBuilder();
        while (b.length() < n) b.append("abcdefghijkmnpqrstuvwxyz23456789".charAt(r.nextInt(32)));
        return b.toString();
    }

    // ---------------- الحسابات ----------------

    private Acc byUsername(String u) {
        for (Acc a : Session.accounts.values()) if (a.username.equalsIgnoreCase(u)) return a;
        return null;
    }

    private void accounts() {
        body.addView(Ui.button(this, "+ حساب جديد", Ui.GREEN, v -> new AlertDialog.Builder(this).setTitle("نوع الحساب")
                .setItems(new String[]{"عميل", "موزع"}, (d, w) -> {
                    Acc a = new Acc();
                    a.role = w == 0 ? Ledger.CLIENT : Ledger.DISTRIBUTOR;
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
        if (!a.role.equals(Ledger.ROUTER)) { // دخول الراوتر يديره زر تثبيت السكربت
            t.add("تعديل البيانات"); r.add(() -> accountForm(a));
            t.add("كشف كلمة المرور"); r.add(() -> reveal(a));
            t.add("تغيير كلمة المرور"); r.add(() -> newLogin(a));
        }
        t.add(a.active ? "إيقاف الحساب" : "تفعيل الحساب");
        r.add(() -> Fire.at("accounts/" + a.id).update("active", !a.active));
        t.add("حذف الحساب");
        r.add(() -> Ui.confirm(this, "حذف " + a.name + " نهائياً", (a.balance == 0 ? "" : "تنبيه: " + Ledger.balanceText(a.balance) + "، وسيُحذف هذا المبلغ من حساباتك.\n\n")
                + (a.role.equals(Ledger.ROUTER) ? "يتوقف سكربت التعبئة على هذا الراوتر حتى تثبته من جديد." : "يُحذف الحساب ودخوله وكل عملياته من التطبيق ومن الإنترنت، وتخرج مبالغها من التقارير. لا يمكن التراجع.\nيمكنك بعدها إضافة نفس الاسم من جديد."), "حذف", () -> {
            Ui.toast(this, "جاري الحذف...");
            Books.deleteAccount(a).addOnSuccessListener(x -> passwords().edit().remove(a.id).apply()).addOnCompleteListener(x -> Ui.toast(getApplicationContext(), x.isSuccessful() ? "تم حذف " + a.name + " نهائياً"
                    : "لم يكتمل الحذف. تأكد من الإنترنت وأعد الحذف."));
        }));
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
        List<String> nets = new ArrayList<>(com.kassem.licence.Vault.prefs(this, "MikrotikNetworks").getAll().keySet());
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
                Fire.at("accounts/" + a.id).update(m).addOnFailureListener(e -> Ui.toast(this, "تعذر الحفظ: " + e.getMessage()));
                return true;
            }
            a.username = Ui.val(user);
            return login(a.username, pass.getText().toString(), null, (uid, mail) -> {
                Map<String, Object> m = a.profile();
                m.put("balance", 0L);
                m.put("lastOp", "");
                WriteBatch b = Fire.db().batch();
                b.set(Fire.at("accounts/" + uid), m);
                b.set(Fire.db().document("logins/" + uid), Fire.link("account", uid));
                b.set(Fire.name(a.username), Fire.link("mail", mail));
                finishBatch(b, "تم إنشاء حساب " + a.name, uid, uid, pass.getText().toString());
            });
        });
    }

    private interface Uid { void run(String uid, String mail); }

    private boolean login(String user, String pass, Acc self, Uid ok) {
        if (!Fire.validUsername(user) || pass.length() < 8) { Ui.toast(this, "تحقق من اسم المستخدم وكلمة المرور"); return false; }
        Acc same = byUsername(user);
        if (same != null && same != self) { Ui.toast(this, "اسم المستخدم مستعمل"); return false; }
        // الأسماء مشتركة بين كل الشبكات، لأن الدخول باسم المستخدم وحده
        Fire.name(user).get(com.google.firebase.firestore.Source.SERVER).addOnCompleteListener(n -> {
            if (!n.isSuccessful()) Ui.toast(this, "إنشاء الدخول يحتاج إنترنت");
            else if (n.getResult().exists() && same == null) Ui.toast(this, "اسم المستخدم مستعمل. اختر اسماً آخر.");
            else create(user, Fire.mail(user), pass, ok);
        });
        return true;
    }

    private void create(String user, String mail, String pass, Uid ok) {
        Fire.creator(this).createUserWithEmailAndPassword(mail, pass).addOnCompleteListener(t -> {
            if (t.isSuccessful()) {
                String uid = t.getResult().getUser().getUid();
                Fire.creator(this).signOut();
                ok.run(uid, mail);
            } else if (t.getException() instanceof com.google.firebase.FirebaseNetworkException) Ui.toast(this, "إنشاء الدخول يحتاج إنترنت");
            else if (t.getException() instanceof com.google.firebase.auth.FirebaseAuthUserCollisionException && mail.equals(Fire.mail(user))) create(user, Fire.freshMail(user), pass, ok); // اسم حُذف سابقاً
            else Ui.toast(this, "تعذر الإنشاء: " + t.getException().getMessage());
        });
    }

    /**
     * Firebase لا يعيد كلمة المرور لأحد، فنحفظ ما يضعه المدير مشفراً على جهازه وحده، ولا نرفعه.
     * المفتاح رقم الحساب، وهو فريد بين كل الشبكات.
     */
    private android.content.SharedPreferences passwords() { return com.kassem.licence.Vault.prefs(this, "AccountPasswords"); }

    private void reveal(Acc a) {
        String pass = passwords().getString(a.id, null);
        if (pass == null) {
            Ui.confirm(this, "كلمة مرور " + a.name, "كلمة المرور غير محفوظة على هذا الجهاز. تُحفظ فقط عندما تنشئ الحساب أو تغيّر كلمة مروره من هذا الجهاز.\n\n"
                    + "ضع كلمة مرور جديدة، وبعدها تستطيع كشفها في أي وقت.", "تغيير كلمة المرور", () -> newLogin(a));
            return;
        }
        Ui.toast(this, "جاري التحقق...");
        // قد يكون صاحب الحساب غيّرها من تطبيقه، فنجربها قبل عرضها
        Fire.name(a.username).get(com.google.firebase.firestore.Source.SERVER).addOnCompleteListener(n -> {
            String mail = n.isSuccessful() ? n.getResult().getString("mail") : null;
            if (mail == null) { showPassword(a, pass, null); return; }
            Fire.creator(this).signInWithEmailAndPassword(mail, pass).addOnCompleteListener(t -> {
                if (t.isSuccessful()) Fire.creator(this).signOut();
                boolean wrong = t.getException() instanceof com.google.firebase.auth.FirebaseAuthInvalidCredentialsException;
                showPassword(a, pass, t.isSuccessful() ? Boolean.TRUE : wrong ? Boolean.FALSE : null);
            });
        });
    }

    /** valid: صحيحة، أو غيّرها صاحبها، أو null إن تعذر التحقق. */
    private void showPassword(Acc a, String pass, Boolean valid) {
        if (isFinishing() || isDestroyed()) return;
        if (Boolean.FALSE.equals(valid)) {
            Ui.confirm(this, "كلمة مرور " + a.name, "غيّر صاحب الحساب كلمة مروره من تطبيقه، فالمحفوظة هنا لم تعد صحيحة ولا يمكن معرفة الجديدة.\n\nتستطيع وضع كلمة مرور أخرى.",
                    "تغيير كلمة المرور", () -> newLogin(a));
            return;
        }
        String text = (Fire.linked() ? "رمز الشبكة: " + Net.label(this) + "\n" : "") + "اسم المستخدم: " + a.username + "\nكلمة المرور: " + pass;
        new AlertDialog.Builder(this).setTitle("كلمة مرور " + a.name)
                .setMessage(text + (valid == null ? "\n\nتعذر التحقق منها الآن. قد يكون صاحب الحساب غيّرها." : ""))
                .setPositiveButton("مشاركة", (d, w) -> Ui.share(this, text)).setNegativeButton("إغلاق", null).show();
    }

    private void newLogin(Acc a) {
        LinearLayout c = Ui.column(this);
        c.addView(Ui.text(this, "تتوقف كلمة المرور القديمة، ويدخل صاحب الحساب من جديد بالكلمة الجديدة. الرصيد والعمليات تبقى كما هي.", 13, Ui.GREY, false));
        EditText pass = Ui.field(c, "كلمة المرور الجديدة (8 أحرف على الأقل)", "", Ui.TEXT);
        EditText user = Ui.field(c, "اسم المستخدم", a.username, Ui.TEXT);
        Ui.form(this, "تغيير كلمة مرور " + a.name, c, "حفظ", () -> {
            String p = pass.getText().toString();
            return login(Ui.val(user), p, a, (uid, mail) -> Fire.logins(a.id).get(com.google.firebase.firestore.Source.SERVER).addOnCompleteListener(t -> {
                if (!t.isSuccessful()) { Ui.toast(this, "تحتاج هذه العملية إنترنت"); return; }
                WriteBatch b = Fire.db().batch();
                for (DocumentSnapshot d : t.getResult().getDocuments()) b.delete(d.getReference());
                if (Fire.validUsername(a.username) && !a.username.equalsIgnoreCase(Ui.val(user))) b.delete(Fire.name(a.username));
                b.set(Fire.name(Ui.val(user)), Fire.link("mail", mail));
                b.set(Fire.db().document("logins/" + uid), Fire.link("account", a.id));
                b.update(Fire.at("accounts/" + a.id), "username", Ui.val(user));
                finishBatch(b, "تم تغيير كلمة مرور " + a.name, a.id, uid, p);
            }));
        });
    }

    /**
     * إذا انقطع الاتصال بعد التنفيذ وقبل وصول الرد، تعيد المكتبة الإرسال فيُرفض لأن الدخول القديم حُذف.
     * لذلك لا نعلن الفشل قبل أن نسأل الخادم: هل الدخول الجديد موجود؟
     */
    private void finishBatch(WriteBatch b, String ok, String account, String uid, String pass) {
        b.commit().addOnCompleteListener(t -> {
            if (t.isSuccessful()) { saved(ok, account, pass); return; }
            Fire.db().document("logins/" + uid).get(com.google.firebase.firestore.Source.SERVER).addOnCompleteListener(d -> {
                if (d.isSuccessful() && d.getResult().exists()) saved(ok, account, pass);
                else Ui.toast(getApplicationContext(), "تعذر الحفظ: " + t.getException().getMessage());
            });
        });
    }

    private void saved(String ok, String account, String pass) {
        passwords().edit().putString(account, pass).apply();
        Ui.toast(getApplicationContext(), ok);
    }

    // ---------------- الباقات ----------------

    // ربط الباقات باليوزر منجر يبدأ وحده عند فتح الشاشة إذا وُجدت باقة غير مربوطة
    private boolean linking;
    private String tried = "", linkText = "";

    private void linkCard() {
        StringBuilder key = new StringBuilder();
        for (Pkg p : Session.packages) if (p.active && p.umProfile.isEmpty()) key.append(p.id).append(',').append(p.bytes).append(',').append(p.days).append(';');
        List<String> nets = new ArrayList<>(com.kassem.licence.Vault.prefs(this, "MikrotikNetworks").getAll().keySet());
        java.util.Collections.sort(nets);
        if (key.length() > 0 && !linking && !tried.contentEquals(key) && nets.size() == 1) {
            tried = key.toString();
            link(nets.get(0));
        }
        LinearLayout c = Ui.card(this);
        c.addView(Ui.text(this, "الربط باليوزر منجر", 16, Ui.BLUE, true));
        c.addView(Ui.text(this, linking ? "جاري ربط الباقات بالراوتر..." : !linkText.isEmpty() ? linkText
                : nets.isEmpty() ? "أضف الراوتر في التطبيق أولاً حتى تُربط الباقات به."
                : key.length() > 0 ? "اختر الراوتر، ويربط التطبيق الباقات به وينشئ الناقص عليه." : "كل الباقات مربوطة. لتجهيز راوتر آخر بالباقات نفسها اضغط الزر.", 13, Ui.GREY, false));
        if (!linking && !nets.isEmpty()) c.addView(Ui.soft(this, "ربط الباقات بالراوتر", v -> {
            if (nets.size() == 1) { link(nets.get(0)); render(); }
            else new AlertDialog.Builder(this).setTitle("اختر الراوتر").setItems(nets.toArray(new String[0]), (d, w) -> { link(nets.get(w)); render(); }).show();
        }));
        body.addView(c);
    }

    private void link(String net) {
        if (linking) return;
        linking = true;
        List<Pkg> l = new ArrayList<>();
        for (Pkg p : Session.packages) if (p.active) l.add(p);
        Net.background(() -> {
            org.json.JSONObject n = RouterOps.network(this, net);
            me.legrange.mikrotik.ApiConnection c = RouterOps.connect(n.getString("ip").trim(), n.optString("port"), n.getString("username"), n.getString("password"));
            try { return UmLink.run(c, l); } finally { c.close(); }
        }, (v, e) -> {
            linking = false;
            if (e != null) {
                String m = String.valueOf(e.getMessage());
                linkText = "⚠️ لم يكتمل الربط مع «" + net + "»: " + (m.contains("no such command") ? "اليوزر منجر غير مثبت على هذا الراوتر."
                        : m.contains("not enough permissions") ? "مستخدم الراوتر المحفوظ في التطبيق يحتاج صلاحيات كاملة (full)." : m);
            } else {
                UmLink.Result r = (UmLink.Result) v;
                WriteBatch b = Fire.db().batch();
                for (Pkg p : l) if (r.profiles.containsKey(p.id) && !r.profiles.get(p.id).equals(p.umProfile)) b.update(Fire.at("packages/" + p.id), "umProfile", r.profiles.get(p.id));
                b.commit().addOnFailureListener(x -> Ui.toast(getApplicationContext(), "تعذر الحفظ: " + x.getMessage()));
                linkText = (r.linked.isEmpty() ? "" : "✅ رُبطت بباقات موجودة:\n" + String.join("\n", r.linked) + "\n")
                        + (r.created.isEmpty() ? "" : "✅ أُنشئت على «" + net + "»:\n" + String.join("\n", r.created) + "\n")
                        + (r.unclear.isEmpty() ? "" : "⚠️ لها أكثر من باقة بالحجم نفسه ومدد مختلفة. افتح الباقة واكتب الاسم المطلوب:\n" + String.join("\n", r.unclear));
                linkText = linkText.isEmpty() ? "✅ كل الباقات مربوطة وموجودة على «" + net + "»." : linkText.trim();
            }
            if (!isDestroyed() && tab == 2) render();
        });
    }

    private void packages() {
        linkCard();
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
        EditText days = Ui.field(c, "المدة بالأيام (0 = بلا مدة)", String.valueOf(old.days), Ui.NUMBER);
        EditText um = Ui.field(c, "بروفايل يوزر منجر (اتركه فارغاً ليُربط تلقائياً)", old.umProfile, Ui.TEXT);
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
            // باقة أنشأها التطبيق لحجم أو مدة تغيرا: تُربط من جديد بما يطابقها
            if ((p.bytes != old.bytes || p.days != old.days) && p.umProfile.equals(old.umProfile) && p.umProfile.equals(UmLink.autoName(old))) p.umProfile = "";
            p.prevPrice = old.price == 0 ? p.price : old.price != p.price ? old.price : old.prevPrice;
            String id = old.id.isEmpty() ? Fire.col("packages").document().getId() : old.id;
            Fire.at("packages/" + id).set(p.map()).addOnFailureListener(e -> Ui.toast(getApplicationContext(), "تعذر الحفظ: " + e.getMessage()));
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
