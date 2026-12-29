package com.kassem.skymanv2.accounting;

import static com.kassem.skymanv2.accounting.Tr.t;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.kassem.licence.LicenceCode;
import com.kassem.skymanv2.ActivationManager;
import com.kassem.skymanv2.ActivationManager.State;
import com.kassem.skymanv2.ActivationManager.Status;

/** حالة الاشتراك وتفعيله: تلقائياً من الإنترنت، أو من رسالة منسوخة، أو بلصق الكود. */
public class ActivationActivity extends Activity {
    private static final String OWNER = "967738732700";
    private static final boolean PLAY = com.kassem.skymanv2.BuildConfig.PLAY;
    private LinearLayout head;
    private String tried = "";
    private final Runnable refresh = this::render;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout body = Ui.screen(this, t("تفعيل التطبيق"));
        body.addView(head = Ui.column(this));

        String device = LicenceCode.pretty(ActivationManager.device(this));
        LinearLayout c = Ui.card(this);
        c.addView(Ui.text(this, PLAY ? t("كود جهازك") : t("1. أرسل كود جهازك"), 16, Ui.INK, true));
        TextView id = Ui.text(this, device, 22, Ui.BLUE, true);
        id.setTextDirection(View.TEXT_DIRECTION_LTR);
        id.setGravity(Gravity.CENTER);
        id.setTypeface(android.graphics.Typeface.MONOSPACE, android.graphics.Typeface.BOLD);
        id.setPadding(0, Ui.dp(this, 14), 0, Ui.dp(this, 14));
        id.setContentDescription(t("كود الجهاز، اضغط للنسخ"));
        id.setOnClickListener(v -> copy(device));
        c.addView(id);
        if (PLAY) c.addView(Ui.soft(this, t("نسخ الكود"), v -> copy(device)));
        else c.addView(Ui.row(this,
                Ui.button(this, t("إرسال بالواتساب"), Ui.GREEN, v -> whatsapp("أريد تفعيل تطبيق KasMan\nكود الجهاز: " + device)),
                Ui.soft(this, t("نسخ الكود"), v -> copy(device))));
        body.addView(c);

        LinearLayout e = Ui.card(this);
        e.addView(Ui.text(this, PLAY ? t("لديك كود تفعيل؟") : t("2. فعّل"), 16, Ui.INK, true));
        e.addView(Ui.text(this, PLAY ? t("إذا كان جهازك مفعّلاً فاضغط الزر، أو الصق كودك.") : t("بعد أن يفعّلك المالك اضغط الزر، ولا حاجة إلى كتابة كود."), 14, Ui.GREY, false));
        e.addView(Ui.button(this, t("تفعيل تلقائي من الإنترنت"), Ui.BLUE, v -> {
            v.setEnabled(false);
            ActivationManager.sync(this, true, ok -> {
                v.setEnabled(true);
                State s = ActivationManager.status(this).state;
                Ui.toast(this, !ok ? t("تعذر الاتصال. تأكد من الإنترنت.") : s == State.ACTIVE || s == State.FOREVER ? t("تطبيقك مفعّل") : t("لم يصدر تفعيل لهذا الجهاز بعد"));
            });
        }));
        EditText code = Ui.field(e, t("أو الصق رسالة التفعيل هنا"), "", Ui.TEXT);
        code.setTextDirection(View.TEXT_DIRECTION_LTR);
        e.addView(Ui.soft(this, t("تفعيل بالكود"), v -> {
            String err = ActivationManager.activate(this, Ui.val(code));
            Ui.toast(this, err == null ? t("تم التفعيل") : err);
            if (err == null) code.setText("");
        }));
        body.addView(e);
        ActivationManager.watch(refresh);
        render();
        ActivationManager.sync(this, false, null);
    }

    private void render() {
        Status s = ActivationManager.status(this);
        head.removeAllViews();
        LinearLayout c = Ui.card(this);
        c.addView(Ui.text(this, ActivationManager.getShortStatus(this), 20, s.allowed() ? Ui.GREEN : Ui.RED, true));
        String more;
        switch (s.state) {
            case FOREVER: more = t("اشتراكك مدى الحياة. شكراً لثقتك."); break;
            case ACTIVE: more = t("صالح حتى {0}", Ui.date(s.until - 1).substring(0, 10)); break;
            case TRIAL: more = t("كل المزايا متاحة في فترة التجربة."); break;
            case NEED_ONLINE: more = t("اتصل بالإنترنت مرة واحدة لإكمال أيام التجربة."); break;
            case REVOKED: more = PLAY ? t("تفعيل هذا الجهاز موقوف.") : t("أوقف المالك تفعيل هذا الجهاز. تواصل معه."); break;
            case FAKE: more = PLAY ? t("هذه النسخة عُدّلت بعد إصدارها. ثبّت النسخة الأصلية من Google Play.") : t("هذه النسخة عُدّلت بعد إصدارها. ثبّت النسخة الأصلية من المالك."); break;
            default: more = t("إنشاء الكروت وطباعتها متوقف حتى التفعيل. بقية الشاشات تعمل.");
        }
        c.addView(Ui.text(this, more, 14, Ui.GREY, false));
        head.addView(c);
    }

    /** نسخ رسالة المالك من الواتساب ثم فتح التطبيق يكفي للتفعيل. */
    @Override public void onWindowFocusChanged(boolean focus) {
        super.onWindowFocusChanged(focus);
        if (!focus) return;
        ClipData d = getSystemService(ClipboardManager.class).getPrimaryClip();
        CharSequence t = d == null || d.getItemCount() == 0 ? null : d.getItemAt(0).getText();
        if (t == null || t.toString().equals(tried) || LicenceCode.find(t.toString(), ActivationManager.device(this)) == null) return;
        tried = t.toString();
        if (ActivationManager.activate(this, tried) == null) Ui.toast(this, t("وجدنا كود التفعيل في الحافظة وتم التفعيل"));
    }

    private void copy(String s) {
        getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("KasMan", s));
        Ui.toast(this, t("تم النسخ"));
    }

    private void whatsapp(String text) {
        try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/" + OWNER + "?text=" + Uri.encode(text)))); }
        catch (android.content.ActivityNotFoundException e) { Ui.share(this, text); }
    }

    @Override protected void onDestroy() { super.onDestroy(); ActivationManager.unwatch(refresh); }
}
