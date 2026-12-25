package com.kassem.skymanv2;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.view.View;

/** حلقة تبين ما بقي من الكرت. وعند تحديده تصبح علامة صح. */
public class GaugeView extends View {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private int percent = -1, color = Color.GRAY;
    private String text = "";
    private boolean selected;

    public GaugeView(Context c, AttributeSet a) { super(c, a); }

    /** percent = -1: لا نسبة له، فتكتمل الحلقة. */
    public void show(int percent, String text, int color, boolean selected) {
        this.percent = percent; this.text = text; this.color = color; this.selected = selected;
        invalidate();
    }

    @Override protected void onDraw(Canvas c) {
        float d = getResources().getDisplayMetrics().density, w = getWidth(), h = getHeight(), r = Math.min(w, h) / 2 - 3 * d, x = w / 2, y = h / 2;
        if (selected) {
            p.setStyle(Paint.Style.FILL);
            p.setColor(0xFF157EED);
            c.drawCircle(x, y, r + 2 * d, p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeWidth(3.5f * d);
            p.setColor(Color.WHITE);
            c.drawLine(x - r * .38f, y + r * .04f, x - r * .1f, y + r * .32f, p);
            c.drawLine(x - r * .1f, y + r * .32f, x + r * .42f, y - r * .28f, p);
            return;
        }
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeWidth(5 * d);
        p.setColor((color & 0xFFFFFF) | 0x26000000);
        c.drawCircle(x, y, r, p);
        p.setColor(color);
        if (percent != 0) c.drawArc(x - r, y - r, x + r, y + r, -90, percent < 0 ? 360 : -3.6f * percent, false, p);
        p.setStyle(Paint.Style.FILL);
        p.setTypeface(Typeface.DEFAULT_BOLD);
        p.setTextAlign(Paint.Align.CENTER);
        p.setTextSize((text.length() > 4 ? 11 : 13) * getResources().getDisplayMetrics().scaledDensity);
        while (p.measureText(text) > 2 * r - 8 * d) p.setTextSize(p.getTextSize() * .92f); // خط الجهاز قد يكون مكبراً
        c.drawText(text, x, y - (p.ascent() + p.descent()) / 2, p);
    }
}
