package com.kassem.skymanv2.accounting;

import android.app.Activity;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Insets;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;

/** أندرويد 15 وما بعده يمد الشاشة تحت شريطي الحالة والتنقل. نُبقي المحتوى بينهما، والشريط العلوي بلون العنوان. */
public final class Edge {
    private Edge() {}

    public static void fit(Activity a) {
        if (Build.VERSION.SDK_INT < 35 || a.getApplicationInfo().targetSdkVersion < 35) return;
        View c = a.findViewById(android.R.id.content);
        if (c == null || c.getBackground() instanceof Bar) return;
        Bar bar = new Bar();
        c.setBackground(bar);
        c.setOnApplyWindowInsetsListener((v, w) -> {
            Insets i = w.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
            bar.top = i.top;
            v.setPadding(i.left, i.top, i.right, i.bottom);
            v.invalidate();
            return WindowInsets.CONSUMED;
        });
        c.requestApplyInsets();
        WindowInsetsController k = a.getWindow().getInsetsController();
        int nav = WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
        if (k != null) k.setSystemBarsAppearance(nav, nav | WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS);
    }

    private static final class Bar extends Drawable {
        private final Paint p = new Paint();
        int top;
        @Override public void draw(Canvas c) {
            c.drawColor(Ui.BG);
            p.setColor(Ui.BLUE);
            c.drawRect(0, 0, getBounds().width(), top, p);
        }
        @Override public void setAlpha(int a) {}
        @Override public void setColorFilter(ColorFilter f) {}
        @Override public int getOpacity() { return PixelFormat.OPAQUE; }
    }
}
