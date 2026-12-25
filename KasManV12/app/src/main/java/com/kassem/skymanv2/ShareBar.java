package com.kassem.skymanv2;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.util.AttributeSet;
import android.view.View;

/** شريط يقسم الكروت حسب حالتها، من اليمين. */
public class ShareBar extends View {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path clip = new Path();
    private int[] counts = {}, colors = {};

    public ShareBar(Context c, AttributeSet a) { super(c, a); }

    public void show(int[] counts, int[] colors) { this.counts = counts; this.colors = colors; invalidate(); }

    @Override protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight(), x = w;
        clip.reset();
        clip.addRoundRect(0, 0, w, h, h / 2, h / 2, Path.Direction.CW);
        c.clipPath(clip);
        c.drawColor(0xFFE6ECF3);
        long all = 0;
        for (int n : counts) all += n;
        for (int i = 0; i < counts.length && all > 0; i++) {
            float s = w * counts[i] / all;
            p.setColor(colors[i]);
            c.drawRect(x - s, 0, x, h, p);
            x -= s;
        }
    }
}
