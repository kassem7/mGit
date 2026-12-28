package com.kassem.skymanv2.accounting;

import static com.kassem.skymanv2.accounting.Tr.t;

import android.app.Activity;
import android.app.KeyguardManager;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.SystemClock;
import android.widget.LinearLayout;

/** قفل اختياري ببصمة الهاتف أو رمزه، يفعّله المستخدم من الإعدادات. */
public class LockActivity extends Activity {
    private static final long GRACE_MS = 60_000;
    private static boolean open;
    private static long leftAt;
    private static int started;

    public static boolean available(Context c) { return c.getSystemService(KeyguardManager.class).isDeviceSecure(); }
    public static boolean on(Context c) { return c.getSharedPreferences("Lock", MODE_PRIVATE).getBoolean("on", false); }
    public static void set(Context c, boolean on) { open = true; c.getSharedPreferences("Lock", MODE_PRIVATE).edit().putBoolean("on", on).apply(); }

    public static void started(Activity a) {
        if (started++ == 0 && open && SystemClock.elapsedRealtime() - leftAt > GRACE_MS) open = false;
        // إزالة قفل الهاتف نفسه تعني أنه لا يوجد ما نسأل عنه
        if (!open && !(a instanceof LockActivity) && on(a) && available(a)) a.startActivity(new Intent(a, LockActivity.class));
    }
    public static void stopped() { if (--started == 0) leftAt = SystemClock.elapsedRealtime(); }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout body = Ui.screen(this, "KasMan");
        LinearLayout c = Ui.card(this);
        c.addView(Ui.text(this, t("التطبيق مقفل"), 18, Ui.INK, true));
        c.addView(Ui.button(this, t("فتح القفل"), Ui.BLUE, v -> ask()));
        body.addView(c);
        if (b == null) ask();
    }

    @SuppressWarnings("deprecation")
    private void ask() {
        Intent i = getSystemService(KeyguardManager.class).createConfirmDeviceCredentialIntent("KasMan", t("أكد هويتك لفتح التطبيق"));
        if (i == null) { open = true; finish(); } else startActivityForResult(i, 1);
    }

    @Override protected void onActivityResult(int q, int r, Intent d) { if (r == RESULT_OK) { open = true; finish(); } }
    @Override public void onBackPressed() { finishAffinity(); }
}
