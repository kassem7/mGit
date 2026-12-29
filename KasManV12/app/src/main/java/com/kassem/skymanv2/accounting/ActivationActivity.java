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
import com.kassem.skymanv2.Offer;
import com.kassem.skymanv2.Store;

/** حالة الاشتراك وتفعيله: تلقائياً من الإنترنت، أو من رسالة منسوخة، أو بلصق الكود. */
public class ActivationActivity extends Activity {
    private static final String OWNER = "967738732700";
    private static final boolean PLAY = Store.ON;
    private LinearLayout head;
    private String tried = "";
    private final Runnable refresh = this::render;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout body = Ui.screen(this, PLAY ? t("الاشتراك") : t("تفعيل التطبيق"));
        body.addView(head = Ui.column(this));
        if (PLAY) { subscribe(body); return; }

        String device = LicenceCode.pretty(ActivationManager.device(this));
        LinearLayout c = Ui.card(this);
        c.addView(Ui.text(this, t("1. أرسل كود جهازك"), 16, Ui.INK, true));
        TextView id = Ui.text(this, device, 22, Ui.BLUE, true);
        id.setTextDirection(View.TEXT_DIRECTION_LTR);
        id.setGravity(Gravity.CENTER);
        id.setTypeface(android.graphics.Typeface.MONOSPACE, android.graphics.Typeface.BOLD);
        id.setPadding(0, Ui.dp(this, 14), 0, Ui.dp(this, 14));
        id.setContentDescription(t("كود الجهاز، اضغط للنسخ"));
        id.setOnClickListener(v -> copy(device));
        c.addView(id);
        c.addView(Ui.row(this,
                Ui.button(this, t("إرسال بالواتساب"), Ui.GREEN, v -> whatsapp("أريد تفعيل تطبيق KasMan\nكود الجهاز: " + device)),
                Ui.soft(this, t("نسخ الكود"), v -> copy(device))));
        body.addView(c);

        LinearLayout e = Ui.card(this);
        e.addView(Ui.text(this, t("2. فعّل"), 16, Ui.INK, true));
        e.addView(Ui.text(this, t("بعد أن يفعّلك المالك اضغط الزر، ولا حاجة إلى كتابة كود."), 14, Ui.GREY, false));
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

    // ---- الشراء عبر Google Play ----

    private LinearLayout offers;
    private boolean asking;

    private void subscribe(LinearLayout body) {
        body.addView(offers = Ui.column(this));
        body.addView(Ui.soft(this, t("استعادة مشترياتي"), v -> Store.refresh(this, ok -> Ui.toast(this, ok ? t("اشتراكك فعّال") : t("لا توجد مشتريات سارية على هذا الحساب")))));
        body.addView(Ui.about(this));
        Store.listen(code -> Ui.toast(this, code == Offer.DONE ? t("تم الاشتراك. شكراً لثقتك.")
                : code == Offer.PENDING ? t("الدفع قيد الانتظار. يبدأ اشتراكك عندما تؤكده Google.") : t("لم يكتمل الشراء.")));
        ActivationManager.watch(refresh);
        render();
    }

    /** يعيد القراءة عند كل رجوع إلى الشاشة: قد يشتري أو يلغي من تطبيق Google Play. */
    @Override protected void onResume() {
        super.onResume();
        if (PLAY) Store.refresh(this, null);
    }

    private void showOffers(Status s) {
        if (s.calm(3)) {
            offers.removeAllViews();
            if (s.state == State.STORE) offers.addView(Ui.button(this, t("إدارة الاشتراك في Google Play"), Ui.BLUE, v -> {
                try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/account/subscriptions?package=" + getPackageName()))); }
                catch (android.content.ActivityNotFoundException e) { Ui.toast(this, "Google Play"); }
            }));
            return;
        }
        if (asking || offers.getChildCount() > 0) return;
        asking = true;
        offers.addView(Ui.text(this, t("جاري جلب الأسعار..."), 14, Ui.GREY, false));
        Store.offers(this, list -> { asking = false; if (!isDestroyed()) fill(list); });
    }

    void fill(java.util.List<Offer> list) {
        Status now = ActivationManager.status(this);
        if (now.calm(3)) return;
        offers.removeAllViews();
        LinearLayout c = Ui.card(this);
        c.addView(Ui.text(this, t("اختر اشتراكك"), 16, Ui.INK, true));
        if (list == null) {
            c.addView(Ui.text(this, t("تعذر جلب الأسعار. تأكد من الإنترنت ومن دخولك في Google Play."), 14, Ui.GREY, false));
            c.addView(Ui.soft(this, t("إعادة المحاولة"), v -> { offers.removeAllViews(); showOffers(ActivationManager.status(this)); }));
        } else {
            for (Offer o : list) if (now.state != State.ACTIVE || !o.period.equals(Offer.PASS)) c.addView(Ui.button(this, name(o.period) + "\n\u2068" + o.price + "\u2069", Ui.BLUE, v -> o.buy.accept(this)));
            c.addView(Ui.text(this, t("الدفع عبر Google Play. الأسبوعان دفعة واحدة لا تتجدد. بقية المدد تتجدد تلقائياً حتى تلغيها من Google Play."), 13, Ui.GREY, false));
        }
        offers.addView(c);
    }

    private static String name(String period) {
        switch (period) {
            case Offer.PASS: return t("أسبوعان");
            case "P1M": return t("شهر");
            case "P3M": return t("3 أشهر");
            case "P1Y": return t("سنة");
            default: return period;
        }
    }

    private void render() {
        Status s = ActivationManager.status(this);
        head.removeAllViews();
        LinearLayout c = Ui.card(this);
        c.addView(Ui.text(this, ActivationManager.getShortStatus(this), 20, s.allowed() ? Ui.GREEN : Ui.RED, true));
        String more;
        switch (s.state) {
            case FOREVER: more = t("اشتراكك مدى الحياة. شكراً لثقتك."); break;
            case STORE: more = t("اشتراكك يتجدد تلقائياً عبر Google Play حتى تلغيه."); break;
            case ACTIVE: more = t("صالح حتى {0}", Ui.date(s.until - 1).substring(0, 10)); break;
            case TRIAL: more = t("كل المزايا متاحة في فترة التجربة."); break;
            case NEED_ONLINE: more = t("اتصل بالإنترنت مرة واحدة لإكمال أيام التجربة."); break;
            case REVOKED: more = PLAY ? t("تفعيل هذا الجهاز موقوف.") : t("أوقف المالك تفعيل هذا الجهاز. تواصل معه."); break;
            case FAKE: more = PLAY ? t("هذه النسخة عُدّلت بعد إصدارها. ثبّت النسخة الأصلية من Google Play.") : t("هذه النسخة عُدّلت بعد إصدارها. ثبّت النسخة الأصلية من المالك."); break;
            default: more = PLAY ? t("إنشاء الكروت وطباعتها متوقف حتى تشترك. بقية الشاشات تعمل.") : t("إنشاء الكروت وطباعتها متوقف حتى التفعيل. بقية الشاشات تعمل.");
        }
        c.addView(Ui.text(this, more, 14, Ui.GREY, false));
        head.addView(c);
        if (PLAY) showOffers(s);
    }

    /** نسخ رسالة المالك من الواتساب ثم فتح التطبيق يكفي للتفعيل. */
    @Override public void onWindowFocusChanged(boolean focus) {
        super.onWindowFocusChanged(focus);
        if (!focus || PLAY) return;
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

    @Override protected void onDestroy() { super.onDestroy(); ActivationManager.unwatch(refresh); if (PLAY) Store.listen(null); }
}
