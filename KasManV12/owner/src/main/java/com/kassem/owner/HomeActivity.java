package com.kassem.owner;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;

import com.kassem.licence.LicenceCode;
import com.kassem.skymanv2.accounting.Fire;
import com.kassem.skymanv2.accounting.LockActivity;
import com.kassem.skymanv2.accounting.Ui;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** الأجهزة المفعّلة وحالتها. */
public class HomeActivity extends Activity {
    private LinearLayout body, stats, list, sync;
    private EditText search;
    private int filter;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (OwnerKey.ready(this)) home(); else unlock();
        if (b == null) shared(getIntent());
    }

    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); shared(i); }
    @Override protected void onResume() { super.onResume(); if (list != null) render(); }

    /** رسالة عميل شُوركت من الواتساب إلى التطبيق. */
    private void shared(Intent i) {
        String t = i.getStringExtra(Intent.EXTRA_TEXT);
        if (!Intent.ACTION_SEND.equals(i.getAction()) || t == null) return;
        i.removeExtra(Intent.EXTRA_TEXT);
        if (!OwnerKey.ready(this)) return;
        String d = LicenceCode.findDevice(t);
        if (d == null) Ui.toast(this, "لا يوجد كود جهاز صحيح في الرسالة");
        else startActivity(new Intent(this, IssueActivity.class).putExtra("device", d));
    }

    private void unlock() {
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        LinearLayout b = Ui.screen(this, "KasMan المالك"), c = Ui.card(this);
        c.addView(Ui.text(this, "أدخل رمز المالك", 18, Ui.INK, true));
        c.addView(Ui.text(this, "يُطلب مرة واحدة على هذا الهاتف، وبدونه لا يستطيع أحد إصدار الأكواد.", 14, Ui.GREY, false));
        EditText pass = Ui.field(c, "الرمز", "", Ui.TEXT | android.text.InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);
        pass.setTextDirection(android.view.View.TEXT_DIRECTION_LTR);
        Button go = Ui.button(this, "فتح", Ui.BLUE, null);
        go.setOnClickListener(v -> {
            go.setEnabled(false);
            go.setText("جاري التحقق");
            String s = Ui.val(pass);
            new Thread(() -> {
                boolean ok;
                try { OwnerKey.unlock(getApplicationContext(), s); ok = true; } catch (Exception e) { ok = false; }
                boolean done = ok;
                runOnUiThread(() -> {
                    go.setEnabled(true);
                    go.setText("فتح");
                    if (!done) { pass.setError("الرمز غير صحيح"); return; }
                    LockActivity.set(this, true); // قفل الهاتف يحمي التطبيق من الآن
                    getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
                    home();
                    if (!LockActivity.available(this)) Ui.toast(this, "هاتفك بلا قفل شاشة. فعّله ليحمي هذا التطبيق.");
                });
            }).start();
        });
        c.addView(go);
        b.addView(c);
    }

    private void home() {
        body = Ui.screen(this, "KasMan المالك");
        body.addView(Ui.button(this, "تفعيل جهاز جديد", Ui.BLUE, v -> startActivity(new Intent(this, IssueActivity.class))));
        body.addView(stats = Ui.column(this));
        LinearLayout s = Ui.card(this);
        search = Ui.field(s, "بحث بالاسم أو الرقم أو كود الجهاز", "", Ui.TEXT);
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence c, int x, int y, int z) {}
            @Override public void onTextChanged(CharSequence c, int x, int y, int z) {}
            @Override public void afterTextChanged(Editable e) { rows(); }
        });
        body.addView(s);
        body.addView(list = Ui.column(this));
        body.addView(sync = Ui.column(this));
        Store.watch(() -> { if (!isDestroyed()) render(); });
        render();
    }

    private void render() { stats(); rows(); online(); }

    private void stats() {
        int[] n = new int[5];
        for (Device d : Store.all.values()) { n[0]++; n[d.state()]++; }
        n[Device.ACTIVE] += n[Device.SOON]; // الذي ينتهي قريباً ما زال نشطاً
        stats.removeAllViews();
        stats.addView(Ui.row(this, stat("الكل", n[0], 0, Ui.INK), stat("نشط", n[1], 1, Ui.GREEN), stat("ينتهي قريباً", n[2], 2, Ui.ORANGE)));
        stats.addView(Ui.row(this, stat("منتهٍ", n[3], 3, Ui.RED), stat("موقوف", n[4], 4, Ui.GREY)));
    }

    private LinearLayout stat(String label, int n, int f, int color) {
        LinearLayout l = Ui.stat(this, label, String.valueOf(n), color);
        if (filter == f) ((android.graphics.drawable.GradientDrawable) l.getBackground()).setStroke(Ui.dp(this, 2), Ui.BLUE);
        l.setOnClickListener(v -> { filter = f; stats(); rows(); });
        return l;
    }

    private void rows() {
        list.removeAllViews();
        String q = Ui.val(search).toLowerCase(Locale.ROOT).replace("-", "");
        List<Device> l = new ArrayList<>();
        for (Device d : Store.all.values()) {
            int s = d.state();
            if (filter != 0 && s != filter && !(filter == Device.ACTIVE && s == Device.SOON)) continue;
            if ((d.name + " " + d.phone + " " + d.id).toLowerCase(Locale.ROOT).contains(q)) l.add(d);
        }
        // الأقرب انتهاءً أولاً، والدائم آخراً
        l.sort((a, b) -> Integer.compare(a.expiry == 0 ? Integer.MAX_VALUE : a.expiry, b.expiry == 0 ? Integer.MAX_VALUE : b.expiry));
        if (l.isEmpty()) list.addView(Ui.text(this, Store.all.isEmpty() ? "لا توجد أجهزة بعد. شارك رسالة العميل من الواتساب إلى هذا التطبيق، أو اضغط تفعيل جهاز جديد." : "لا يوجد جهاز بهذا الوصف.", 15, Ui.GREY, false));
        for (Device d : l) {
            LinearLayout c = Ui.card(this);
            int s = d.state();
            c.addView(Ui.text(this, d.name.isEmpty() ? "بدون اسم" : d.name, 17, Ui.INK, true));
            c.addView(Ui.text(this, s == Device.REVOKED ? "موقوف" : s == Device.EXPIRED ? "انتهى في " + Device.date(d.expiry)
                    : d.expiry == 0 ? "تفعيل دائم" : "باقي " + d.left() + " يوماً، " + d.until(), 14,
                    s == Device.ACTIVE ? Ui.GREEN : s == Device.SOON ? Ui.ORANGE : s == Device.EXPIRED ? Ui.RED : Ui.GREY, true));
            c.addView(Ui.text(this, "\u2066" + LicenceCode.pretty(d.id) + "\u2069" + (d.phone.isEmpty() ? "" : "   \u2066" + d.phone + "\u2069"), 13, Ui.GREY, false));
            c.setOnClickListener(v -> menu(d));
            list.addView(c);
        }
    }

    private void menu(Device d) {
        List<String> n = new ArrayList<>();
        List<Runnable> r = new ArrayList<>();
        n.add("تجديد أو تغيير المدة"); r.add(() -> startActivity(new Intent(this, IssueActivity.class).putExtra("device", d.id)));
        if (!d.revoked) { n.add("إرسال الكود مرة أخرى"); r.add(() -> send(this, d, message(d))); }
        if (d.state() == Device.SOON || d.state() == Device.EXPIRED) {
            n.add("تذكير بالتجديد");
            r.add(() -> send(this, d, (d.state() == Device.EXPIRED ? "انتهى اشتراكك في تطبيق KasMan في " : "ينتهي اشتراكك في تطبيق KasMan في ") + Device.date(d.expiry) + ". للتجديد تواصل معنا."));
        }
        n.add(d.revoked ? "إعادة التفعيل" : "إيقاف الجهاز"); r.add(() -> revoke(d));
        n.add("حذف من السجل"); r.add(() -> Ui.confirm(this, "حذف " + d.name, "يُحذف من سجلك فقط. الكود الذي أُرسل يبقى صالحاً حتى تاريخه، ولإيقافه استعمل إيقاف الجهاز.", "حذف", () -> Store.delete(d)));
        new AlertDialog.Builder(this).setTitle(d.name.isEmpty() ? LicenceCode.pretty(d.id) : d.name).setItems(n.toArray(new String[0]), (x, i) -> r.get(i).run()).show();
    }

    private void revoke(Device d) {
        if (!Store.online()) { Ui.toast(this, "الإيقاف عن بعد يحتاج الربط أونلاين من أسفل الشاشة"); return; }
        if (d.revoked) { d.revoked = false; Store.save(d); return; }
        Ui.confirm(this, "إيقاف " + d.name, "يتوقف التفعيل عند أول اتصال للجهاز بالإنترنت. الجهاز الذي لا يتصل أبداً لا يصله الإيقاف.", "إيقاف", () -> { d.revoked = true; Store.save(d); });
    }

    private void online() {
        sync.removeAllViews();
        LinearLayout c = Ui.card(this);
        boolean on = Store.online();
        c.addView(Ui.text(this, on ? "مرتبط أونلاين" : "غير مرتبط أونلاين", 16, on ? Ui.GREEN : Ui.ORANGE, true));
        c.addView(Ui.text(this, on ? "التفعيل يصل إلى جهاز العميل تلقائياً، وسجلك محفوظ أونلاين." : "الأكواد تعمل، لكن التفعيل التلقائي والإيقاف عن بعد وحفظ السجل تحتاج الربط بحساب المدير.", 14, Ui.GREY, false));
        if (!Store.error.isEmpty()) c.addView(Ui.text(this, Store.error, 13, Ui.RED, true));
        if (Fire.configured()) c.addView(on ? Ui.soft(this, "إلغاء الربط", v -> Ui.confirm(this, "إلغاء الربط", "يبقى السجل في هذا الهاتف.", "إلغاء الربط", Store::logout)) : Ui.button(this, "ربط أونلاين", Ui.GREEN, v -> login()));
        if (!Store.all.isEmpty()) c.addView(Ui.soft(this, "مشاركة السجل كنص", v -> {
            StringBuilder s = new StringBuilder("الاسم,الرقم,كود الجهاز,الانتهاء,موقوف\n");
            for (Device d : Store.all.values()) s.append(d.name.replace(',', ' ')).append(',').append(d.phone).append(',').append(LicenceCode.pretty(d.id)).append(',').append(d.expiry == 0 ? "دائم" : Device.date(d.expiry)).append(',').append(d.revoked ? "نعم" : "لا").append('\n');
            Ui.share(this, s.toString());
        }));
        sync.addView(c);
    }

    private void login() {
        LinearLayout c = Ui.column(this);
        c.addView(Ui.text(this, "ادخل بحساب المدير نفسه في المحاسبة.", 14, Ui.GREY, false));
        EditText u = Ui.field(c, "اسم المستخدم أو البريد", "", Ui.TEXT), p = Ui.field(c, "كلمة المرور", "", Ui.PASSWORD);
        Ui.form(this, "ربط أونلاين", c, "ربط", () -> {
            if (Ui.val(u).isEmpty() || p.length() == 0) return false;
            Store.login(Ui.val(u), p.getText().toString(), err -> { Ui.toast(this, err == null ? "تم الربط" : err); if (!isDestroyed()) render(); });
            return true;
        });
    }

    static String message(Device d) {
        return "تم تفعيل تطبيق KasMan، " + d.until() + ".\nانسخ هذه الرسالة كاملة ثم افتح شاشة التفعيل في التطبيق:\n\n" + d.code;
    }

    /** واتساب العميل مباشرة إن كان رقمه مسجلاً. */
    static void send(Activity a, Device d, String text) {
        String n = d.phone.replaceAll("[^0-9]", "");
        if (n.startsWith("00")) n = n.substring(2);
        if (n.length() == 9 && n.startsWith("7")) n = "967" + n;
        if (n.length() >= 10) try {
            a.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/" + n + "?text=" + Uri.encode(text))));
            return;
        } catch (android.content.ActivityNotFoundException ignored) {}
        Ui.share(a, text);
    }

    @Override protected void onDestroy() { super.onDestroy(); if (isFinishing()) Store.watch(null); }
}
