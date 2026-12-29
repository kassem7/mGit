package com.kassem.skymanv2;

import android.content.Context;

import java.util.List;
import java.util.function.Consumer;

/** النسخ خارج المتجر: لا شراء عبر Google Play. */
public final class Store {
    public static final boolean ON = false;
    private Store() {}
    public static void listen(Consumer<Integer> said) {}
    public static void refresh(Context c, Consumer<Boolean> done) { if (done != null) done.accept(false); }
    public static void offers(Context c, Consumer<List<Offer>> done) { done.accept(null); }
}
