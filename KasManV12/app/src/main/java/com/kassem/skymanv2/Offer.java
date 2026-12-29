package com.kassem.skymanv2;

import android.app.Activity;

/** عرض شراء من المتجر. period مدة بصيغة ISO مثل P1M. ‏PASS شراء لمرة واحدة لا يتجدد. */
public final class Offer {
    public static final int DONE = 0, PENDING = 1, FAILED = 2;
    public static final String PASS = "P2W";
    public final String period, price;
    public final java.util.function.Consumer<Activity> buy;
    public Offer(String period, String price, java.util.function.Consumer<Activity> buy) { this.period = period; this.price = price; this.buy = buy; }
}
