package com.kassem.owner;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.kassem.licence.LicenceCode;
import com.kassem.skymanv2.accounting.Ui;

/** إصدار تفعيل لجهاز جديد أو تجديد جهاز موجود. */
public class IssueActivity extends Activity {
    private static final int[] DAYS = {30, 90, 180, 365, 0, -1};
    private static final String[] PLANS = {"شهر", "3 أشهر", "6 أشهر", "سنة", "دائم", "أيام أحددها"};
    private EditText message, name, phone, custom;
    private LinearLayout body, plans, customBox;
    private TextView found, summary;
    private Button go;
    private String device;
    private int plan = 3;
    private boolean asked;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        device = getIntent().getStringExtra("device");
        Device old = device == null ? null : Store.all.get(device);
        body = Ui.screen(this, old == null ? "تفعيل جهاز" : "تجديد " + old.name);

        LinearLayout c = Ui.card(this);
        message = Ui.field(c, "كود الجهاز، أو رسالة العميل كاملة", device == null ? "" : LicenceCode.pretty(device), Ui.TEXT);
        message.setTextDirection(View.TEXT_DIRECTION_LTR);
        message.setEnabled(old == null);
        c.addView(found = Ui.text(this, "", 14, Ui.GREY, true));
        name = Ui.field(c, "اسم العميل", old == null ? "" : old.name, android.text.InputType.TYPE_CLASS_TEXT);
        phone = Ui.field(c, "رقم الواتساب (اختياري)", old == null ? "" : old.phone, android.text.InputType.TYPE_CLASS_PHONE);
        body.addView(c);

        LinearLayout p = Ui.card(this);
        p.addView(Ui.text(this, "المدة", 16, Ui.INK, true));
        p.addView(plans = Ui.column(this));
        p.addView(customBox = Ui.column(this));
        custom = Ui.field(customBox, "عدد الأيام", "", Ui.NUMBER);
        p.addView(summary = Ui.text(this, "", 14, Ui.GREEN, true));
        body.addView(p);
        body.addView(go = Ui.button(this, "إصدار التفعيل", Ui.BLUE, v -> issue()));

        TextWatcher w = new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int x, int y, int z) {}
            @Override public void onTextChanged(CharSequence s, int x, int y, int z) {}
            @Override public void afterTextChanged(Editable e) { render(); }
        };
        message.addTextChangedListener(w);
        custom.addTextChangedListener(w);
        render();
    }

    /** إن كان كود الجهاز منسوخاً نضعه في الحقل. */
    @Override public void onWindowFocusChanged(boolean f) {
        super.onWindowFocusChanged(f);
        if (!f || asked || message.length() > 0) return;
        asked = true;
        ClipData d = getSystemService(ClipboardManager.class).getPrimaryClip();
        CharSequence t = d == null || d.getItemCount() == 0 ? null : d.getItemAt(0).getText();
        String id = t == null ? null : LicenceCode.findDevice(t.toString());
        if (id != null) message.setText(LicenceCode.pretty(id));
    }

    private Device old() { return device == null ? null : Store.all.get(device); }

    private int days() { return DAYS[plan] >= 0 ? DAYS[plan] : (int) Math.min(20_000, Ui.num(custom)); }

    /** التجديد يضيف إلى الأيام الباقية ولا يضيعها. */
    private int expiry() {
        int today = LicenceCode.day(System.currentTimeMillis()), from = today;
        Device o = old();
        if (o != null && !o.revoked && o.expiry > today) from = o.expiry;
        return DAYS[plan] == 0 ? 0 : from + days();
    }

    private void render() {
        String text = Ui.val(message);
        device = LicenceCode.findDevice(text);
        Device o = old();
        found.setText(device != null ? o == null ? "كود صحيح: \u2066" + LicenceCode.pretty(device) + "\u2069" : "جهاز مسجل باسم " + o.name + "، " + (o.revoked ? "موقوف" : o.until())
                : text.isEmpty() ? "" : "لا يوجد كود جهاز صحيح. اطلب من العميل نسخه لا كتابته.");
        found.setTextColor(device != null ? Ui.GREEN : Ui.RED);
        plans.removeAllViews();
        for (int r = 0; r < 2; r++) {
            Button[] b = new Button[3];
            for (int i = 0; i < 3; i++) {
                int at = r * 3 + i;
                b[i] = at == plan ? Ui.button(this, PLANS[at], Ui.BLUE, null) : Ui.soft(this, PLANS[at], null);
                b[i].setTextSize(13);
                b[i].setPadding(0, 0, 0, 0);
                b[i].setOnClickListener(v -> { plan = at; render(); });
            }
            plans.addView(Ui.row(this, b));
        }
        customBox.setVisibility(DAYS[plan] < 0 ? View.VISIBLE : View.GONE);
        boolean ok = DAYS[plan] >= 0 || days() > 0;
        summary.setText(!ok ? "أدخل عدد الأيام" : expiry() == 0 ? "تفعيل بلا تاريخ انتهاء" : "صالح حتى " + Device.date(expiry()));
        go.setEnabled(ok && device != null);
        go.setAlpha(go.isEnabled() ? 1 : .45f);
    }

    private void issue() {
        if (Ui.val(name).isEmpty()) { name.setError("اكتب اسماً لتعرفه لاحقاً"); name.requestFocus(); return; }
        Device o = old(), d = new Device();
        d.id = device;
        d.name = Ui.val(name); d.phone = Ui.val(phone);
        d.issued = LicenceCode.day(System.currentTimeMillis());
        d.expiry = expiry();
        try { d.code = LicenceCode.issue(OwnerKey.get(this), device, d.issued, d.expiry); }
        catch (java.security.GeneralSecurityException e) { Ui.toast(this, "تعذر إصدار الكود: " + e.getMessage()); return; }
        // تحقق مما سيصل إلى العميل بالطريقة نفسها التي يتحقق بها تطبيقه
        if (LicenceCode.find(d.code, device) == null) { Ui.toast(this, "المفتاح لا يطابق التطبيقات. لا ترسل هذا الكود."); return; }
        Store.save(d);
        done(d, o != null);
    }

    private void done(Device d, boolean renewed) {
        body = Ui.screen(this, renewed ? "تم التجديد" : "تم إصدار التفعيل");
        LinearLayout c = Ui.card(this);
        c.addView(Ui.text(this, d.name, 20, Ui.INK, true));
        c.addView(Ui.text(this, d.until(), 16, Ui.GREEN, true));
        c.addView(Ui.text(this, Store.online() ? "يكفي أن يفتح العميل شاشة التفعيل ويضغط «تفعيل تلقائي من الإنترنت». والكود احتياط إن لم يكن لديه إنترنت."
                : "أرسل الكود للعميل. ينسخ الرسالة ويفتح شاشة التفعيل فيتفعل تطبيقه.", 14, Ui.GREY, false));
        TextView code = Ui.text(this, d.code, 13, Ui.INK, false);
        code.setTextDirection(View.TEXT_DIRECTION_LTR);
        code.setTypeface(android.graphics.Typeface.MONOSPACE);
        code.setTextIsSelectable(true);
        code.setPadding(0, Ui.dp(this, 12), 0, Ui.dp(this, 12));
        c.addView(code);
        c.addView(Ui.button(this, "إرسال بالواتساب", Ui.GREEN, v -> HomeActivity.send(this, d, HomeActivity.message(d))));
        c.addView(Ui.soft(this, "نسخ الرسالة", v -> {
            getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("KasMan", HomeActivity.message(d)));
            Ui.toast(this, "تم النسخ");
        }));
        c.addView(Ui.soft(this, "رجوع إلى القائمة", v -> finish()));
        body.addView(c);
    }
}
