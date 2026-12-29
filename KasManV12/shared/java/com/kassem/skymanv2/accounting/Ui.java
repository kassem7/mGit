package com.kassem.skymanv2.accounting;

import static com.kassem.skymanv2.accounting.Tr.t;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** عناصر واجهة مشتركة لشاشات المحاسبة. */
public final class Ui {
    private Ui() {}

    public static final int BLUE = 0xFF157EED, GREEN = 0xFF1B8A3E, RED = 0xFFC62828, GREY = 0xFF5F6B7A, ORANGE = 0xFFB65C00, BG = 0xFFF2F5F9, INK = 0xFF17324D, TINT = 0xFFE3F0FE, LINK = 0xFF0B5FB8;

    public static int dp(Context c, int v) { return Math.round(v * c.getResources().getDisplayMetrics().density); }

    /** شاشة بعنوان أزرق ومحتوى قابل للتمرير. */
    public static LinearLayout screen(Activity a, String title) {
        LinearLayout root = column(a);
        root.setBackgroundColor(BG);
        root.setLayoutDirection(Tr.direction());
        TextView h = text(a, title, 20, Color.WHITE, true);
        h.setGravity(Gravity.CENTER);
        h.setBackgroundColor(BLUE);
        h.setPadding(dp(a, 16), dp(a, 16), dp(a, 16), dp(a, 16));
        root.addView(h);
        LinearLayout body = column(a);
        body.setPadding(dp(a, 12), dp(a, 12), dp(a, 12), dp(a, 24));
        ScrollView s = new ScrollView(a);
        s.addView(body);
        root.addView(s, new LinearLayout.LayoutParams(-1, 0, 1));
        a.getWindow().setStatusBarColor(BLUE);
        a.setContentView(root);
        return body;
    }

    public static LinearLayout column(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    public static LinearLayout row(Context c, View... views) {
        LinearLayout l = new LinearLayout(c);
        for (View v : views) {
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, 1);
            p.setMargins(dp(c, 3), dp(c, 3), dp(c, 3), dp(c, 3));
            l.addView(v, p);
        }
        return l;
    }

    public static TextView text(Context c, String s, int sp, int color, boolean bold) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setTextDirection(Tr.textDirection());
        if (bold) t.setTypeface(null, Typeface.BOLD);
        return t;
    }

    public static LinearLayout card(Context c) {
        LinearLayout l = column(c);
        GradientDrawable g = new GradientDrawable();
        g.setColor(Color.WHITE);
        g.setCornerRadius(dp(c, 16));
        l.setBackground(g);
        l.setPadding(dp(c, 14), dp(c, 12), dp(c, 14), dp(c, 12));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.setMargins(0, dp(c, 4), 0, dp(c, 4));
        l.setLayoutParams(p);
        return l;
    }

    public static LinearLayout stat(Context c, String label, String value, int color) {
        LinearLayout l = card(c);
        l.addView(text(c, label, 13, GREY, false));
        l.addView(text(c, value, 18, color, true));
        return l;
    }

    public static Button button(Context c, String s, int color, View.OnClickListener l) {
        Button b = new Button(c);
        b.setText(s);
        b.setTextColor(Color.WHITE);
        b.setAllCaps(false);
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(c, 12));
        b.setBackground(g);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.setMargins(0, dp(c, 4), 0, dp(c, 4));
        b.setLayoutParams(p);
        b.setMinHeight(dp(c, 48));
        b.setStateListAnimator(null);
        b.setOnClickListener(l);
        return b;
    }

    /** زر ثانوي هادئ. */
    public static Button soft(Context c, String s, View.OnClickListener l) {
        Button b = button(c, s, TINT, l);
        b.setTextColor(LINK);
        return b;
    }

    public static EditText field(ViewGroup parent, String label, String value, int type) {
        Context c = parent.getContext();
        TextView t = text(c, label, 13, GREY, false);
        t.setPadding(0, dp(c, 8), 0, 0);
        parent.addView(t);
        EditText e = new EditText(c);
        e.setInputType(type);
        e.setText(value);
        e.setContentDescription(label);
        GradientDrawable g = new GradientDrawable();
        g.setColor(BG);
        g.setStroke(dp(c, 1), 0xFFD5DEE8);
        g.setCornerRadius(dp(c, 12));
        e.setBackground(g);
        e.setPadding(dp(c, 14), dp(c, 12), dp(c, 14), dp(c, 12));
        parent.addView(e, new LinearLayout.LayoutParams(-1, -2));
        return e;
    }

    public static final int TEXT = InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS;
    public static final int NUMBER = InputType.TYPE_CLASS_NUMBER;
    public static final int PASSWORD = InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD;

    public static String val(EditText e) { return e.getText().toString().trim(); }

    /** رقم موجب من الحقل، أو -1 إن كان فارغاً أو غير صالح. */
    public static long num(EditText e) { try { return Long.parseLong(val(e)); } catch (Exception x) { return -1; } }

    public interface Save { boolean run(); }

    /** نافذة نموذج لا تُغلق إلا إذا كانت البيانات صحيحة. */
    public static AlertDialog form(Activity a, String title, LinearLayout content, String ok, Save save) {
        content.setPadding(dp(a, 20), dp(a, 8), dp(a, 20), dp(a, 8));
        content.setLayoutDirection(Tr.direction());
        ScrollView s = new ScrollView(a);
        s.addView(Press.watch(content));
        AlertDialog d = new AlertDialog.Builder(a).setTitle(title).setView(s)
                .setPositiveButton(ok, null).setNegativeButton(t("إلغاء"), null).create();
        d.setOnShowListener(x -> d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> { if (save.run()) d.dismiss(); }));
        if (!closed(a)) d.show();
        return d;
    }

    /** نافذة تُفتح بعد رد متأخر على شاشة أُغلقت توقف التطبيق. */
    private static boolean closed(Activity a) { return a.isFinishing() || a.isDestroyed(); }

    public static void confirm(Activity a, String title, String msg, String ok, Runnable r) {
        if (closed(a)) return;
        new AlertDialog.Builder(a).setTitle(title).setMessage(msg)
                .setPositiveButton(ok, (d, w) -> r.run()).setNegativeButton(t("إلغاء"), null).show();
    }

    private static final String SITE = "https://kasman-st7-accounting.web.app/";

    /** سياسة الخصوصية وطريقة حذف الحساب، داخل التطبيق كما تشترط المتاجر. */
    public static LinearLayout legal(Activity a) {
        return row(a, soft(a, t("سياسة الخصوصية"), v -> browse(a, SITE + "privacy.html")), soft(a, t("حذف الحساب"), v -> browse(a, SITE + "delete.html")));
    }

    /** المطور وحقوقه ورقمه. الضغط يفتح الاتصال به. */
    public static TextView about(Activity a) {
        TextView v = text(a, t("تصميم وتطوير المهندس قاسم صالح مثنى المطّار\n© 2026 جميع الحقوق محفوظة\n{0}", "\u2066+967 738 732 700\u2069"), 13, GREY, false);
        v.setGravity(android.view.Gravity.CENTER);
        v.setPadding(dp(a, 8), dp(a, 12), dp(a, 8), dp(a, 12));
        v.setOnClickListener(x -> {
            try { a.startActivity(new android.content.Intent(android.content.Intent.ACTION_DIAL, android.net.Uri.parse("tel:+967738732700"))); }
            catch (android.content.ActivityNotFoundException e) { toast(a, "+967738732700"); }
        });
        return v;
    }

    private static void browse(Activity a, String url) {
        try { a.startActivity(new android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url))); }
        catch (android.content.ActivityNotFoundException e) { toast(a, url); }
    }

    public static void toast(Context c, String s) { Toast.makeText(c, s, Toast.LENGTH_LONG).show(); }

    public static String date(long at) { return new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(new Date(at)); }

    public static int balanceColor(long b) { return b < 0 ? RED : b > 0 ? GREEN : GREY; }

    public static void share(Activity a, String text) {
        a.startActivity(android.content.Intent.createChooser(new android.content.Intent(android.content.Intent.ACTION_SEND)
                .setType("text/plain").putExtra(android.content.Intent.EXTRA_TEXT, text), t("مشاركة")));
    }
}
