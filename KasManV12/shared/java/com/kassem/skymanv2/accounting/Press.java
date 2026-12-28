package com.kassem.skymanv2.accounting;

import android.R.attr;
import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.StateListAnimator;
import android.animation.ValueAnimator;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.RippleDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Build;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.view.inspector.WindowInspector;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.Spinner;
import android.widget.TextView;

import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;

/** تفاعل الضغط لكل زر في التطبيق: ينكمش، وتنتشر فيه موجة لون، ويهتز الهاتف اهتزازة خفيفة. */
public final class Press {
    private Press() {}

    private static final Set<View> DONE = Collections.newSetFromMap(new WeakHashMap<>());

    /** يتابع شاشة أو محتوى نافذة، ويشمل ما يُضاف إليها لاحقاً كصفوف القوائم. */
    public static <V extends View> V watch(V root) {
        if (DONE.add(root)) {
            root.getViewTreeObserver().addOnGlobalLayoutListener(() -> walk(root.getRootView()));
            root.getViewTreeObserver().addOnWindowFocusChangeListener(focus -> { if (!focus) windows(); });
        }
        walk(root);
        return root;
    }

    /** شاشة فقدت التركيز تعني نافذة فُتحت فوقها، ومنها نوافذ النظام بزري موافق وإلغاء. */
    private static void windows() {
        if (Build.VERSION.SDK_INT >= 29) for (View w : WindowInspector.getGlobalWindowViews()) watch(w);
    }

    private static void walk(View v) {
        if (v.getWidth() > 0 && button(v) && !has(v)) add(v);
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) walk(((ViewGroup) v).getChildAt(i));
    }

    /** ما يستجيب للضغط فعلاً. حقول الكتابة لها مؤشرها، والعنصر الفارغ خلف النافذة ليس زراً. */
    static boolean button(View v) {
        return v.isClickable() && v.getClass() != View.class && !(v instanceof EditText) && (v.hasOnClickListeners() || v instanceof CompoundButton || v instanceof Spinner);
    }

    static boolean has(View v) { return v.getStateListAnimator() instanceof Shrink; }

    private static void add(View v) {
        v.setStateListAnimator(new Shrink(v));
        if (v instanceof CompoundButton || v.getForeground() != null) return;
        boolean dark = onDark(v);
        float r = radius(v);
        // لون ثابت ما دام الإصبع على الزر ثم يتلاشى، فالموجة وحدها خفيفة على أندرويد 12 وما بعده.
        StateListDrawable held = new StateListDrawable();
        held.addState(new int[]{attr.state_pressed}, shape(dark ? 0x38000000 : 0x2E157EED, r));
        held.addState(new int[0], shape(Color.TRANSPARENT, r));
        held.setExitFadeDuration(250);
        v.setForeground(v.getBackground() instanceof RippleDrawable ? held
                : new RippleDrawable(ColorStateList.valueOf(dark ? 0x66FFFFFF : 0x33157EED), held, shape(Color.WHITE, r)));
    }

    private static GradientDrawable shape(int color, float radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(radius);
        return g;
    }

    /** الموجة تتبع استدارة الزر نفسه. */
    private static float radius(View v) {
        Outline o = new Outline();
        Drawable d = v.getBackground();
        // النظام لا يحدد مقاس الخلفية إلا عند الرسم، ومن دونه لا تُعرف استدارتها.
        if (d != null) d.setBounds(0, 0, v.getWidth(), v.getHeight());
        while (d instanceof LayerDrawable && ((LayerDrawable) d).getNumberOfLayers() > 0) d = ((LayerDrawable) d).getDrawable(0);
        if (d != null) d.getOutline(o);
        return !o.isEmpty() && o.getRadius() >= 0 ? o.getRadius() : 10 * v.getResources().getDisplayMetrics().density;
    }

    /** نص فاتح يعني خلفية غامقة، فتكون الموجة بيضاء. */
    private static boolean onDark(View v) {
        TextView t = text(v);
        return t != null && Color.luminance(t.getCurrentTextColor()) > 0.6f;
    }

    private static TextView text(View v) {
        if (v instanceof TextView) return (TextView) v;
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) {
            TextView t = text(((ViewGroup) v).getChildAt(i));
            if (t != null) return t;
        }
        return null;
    }

    private static final class Shrink extends StateListAnimator {
        Shrink(View v) {
            addState(new int[]{attr.state_pressed, attr.state_enabled}, scale(v, true));
            addState(new int[0], scale(v, false));
        }

        private static Animator scale(View v, boolean down) {
            ValueAnimator a = ValueAnimator.ofFloat(0, 1);
            a.setDuration(down ? 70 : 220);
            a.setInterpolator(down ? new DecelerateInterpolator() : new OvershootInterpolator(2.5f));
            float[] way = {1, 1};
            a.addListener(new AnimatorListenerAdapter() {
                @Override public void onAnimationStart(Animator x) {
                    way[0] = v.getScaleX();
                    // الأزرار الصغيرة تنكمش أكثر من البطاقات العريضة، فيظهر الأثر نفسه للعين.
                    float dp = v.getWidth() / v.getResources().getDisplayMetrics().density;
                    way[1] = down ? 1 - Math.max(0.03f, Math.min(0.12f, 10 / Math.max(dp, 1))) : 1;
                    if (down) v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                }
            });
            a.addUpdateListener(x -> {
                if (way[0] == way[1]) return;
                float s = way[0] + (way[1] - way[0]) * (float) x.getAnimatedValue();
                v.setScaleX(s);
                v.setScaleY(s);
            });
            return a;
        }
    }
}
