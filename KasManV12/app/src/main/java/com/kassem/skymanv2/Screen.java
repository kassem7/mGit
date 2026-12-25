package com.kassem.skymanv2;

import androidx.appcompat.app.AppCompatActivity;

/** أساس شاشات الراوتر: العمل في الخلفية قد ينتهي بعد إغلاق الشاشة، وفتح نافذة حينها يوقف التطبيق. */
public abstract class Screen extends AppCompatActivity {
    public boolean alive() { return !isFinishing() && !isDestroyed(); }

    /** يحدّث الشاشة إن كانت ما زالت مفتوحة. */
    protected void onScreen(Runnable r) { runOnUiThread(() -> { if (alive()) r.run(); }); }

    /** رقم صحيح من 1 إلى max، أو 0 إن كان الإدخال غير صالح. */
    protected static int count(String s, int max) {
        try {
            int n = Integer.parseInt(s.trim());
            return n >= 1 && n <= max ? n : 0;
        } catch (NumberFormatException e) { return 0; }
    }
}
