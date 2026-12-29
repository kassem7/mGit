package com.kassem.skymanv2;

import android.app.Activity;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.Base64;
import android.util.Log;

import com.android.billingclient.api.AcknowledgePurchaseParams;
import com.android.billingclient.api.BillingClient;
import com.android.billingclient.api.BillingClient.BillingResponseCode;
import com.android.billingclient.api.BillingClient.ProductType;
import com.android.billingclient.api.BillingClientStateListener;
import com.android.billingclient.api.BillingFlowParams;
import com.android.billingclient.api.BillingResult;
import com.android.billingclient.api.ConsumeParams;
import com.android.billingclient.api.PendingPurchasesParams;
import com.android.billingclient.api.ProductDetails;
import com.android.billingclient.api.Purchase;
import com.android.billingclient.api.QueryProductDetailsParams;
import com.android.billingclient.api.QueryPurchasesParams;

import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.Signature;
import java.security.spec.X509EncodedKeySpec;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;

/** الشراء عبر Google Play. الأسعار والمدد من Play Console، والمشتريات من حساب جوجل فتعود بعد إعادة التثبيت. */
public final class Store {
    public static final boolean ON = true;
    /** معرّفا المنتجين في Play Console. */
    static final String SUBS = "pro", PASS = "pro_2weeks";
    static final int PASS_DAYS = 14;
    /** شراء أسبوعين انتهت مدته ولم يُنهَ بعد عند جوجل. */
    private static Purchase over;

    private static final Handler main = new Handler(Looper.getMainLooper());
    private static Consumer<Integer> said;
    private static BillingClient client;
    private Store() {}

    /** يستلم نتيجة الشراء على الشاشة الظاهرة. null عند إغلاقها. */
    public static void listen(Consumer<Integer> c) { said = c; }
    private static void say(int code) { main.post(() -> { if (said != null) said.accept(code); }); }

    private static void ready(Context context, Consumer<Boolean> then) {
        Context c = context.getApplicationContext();
        if (client == null) client = BillingClient.newBuilder(c)
                .setListener((r, list) -> bought(c, r, list))
                .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
                .enableAutoServiceReconnection().build();
        if (client.isReady()) { then.accept(true); return; }
        client.startConnection(new BillingClientStateListener() {
            private boolean told;
            private void tell(boolean ok) { main.post(() -> { if (!told) { told = true; then.accept(ok); } }); }
            @Override public void onBillingSetupFinished(BillingResult r) { tell(ok(r)); }
            @Override public void onBillingServiceDisconnected() { tell(false); }
        });
    }

    private static boolean ok(BillingResult r) {
        if (r.getResponseCode() == BillingResponseCode.OK) return true;
        Log.w("KasMan", "Play: " + r.getResponseCode() + " " + r.getDebugMessage());
        return false;
    }

    private static void bought(Context c, BillingResult r, List<Purchase> list) {
        int code = r.getResponseCode();
        if (code == BillingResponseCode.USER_CANCELED) return;
        if (code == BillingResponseCode.ITEM_ALREADY_OWNED) { refresh(c, x -> say(x ? Offer.DONE : Offer.FAILED)); return; }
        if (!ok(r) || list == null) { say(Offer.FAILED); return; }
        Found f = read(list, System.currentTimeMillis());
        if (f.until > 0) { ActivationManager.store(c, f.until, f.renews); say(Offer.DONE); }
        else say(list.stream().anyMatch(p -> p.getPurchaseState() == Purchase.PurchaseState.PENDING) ? Offer.PENDING : Offer.FAILED);
    }

    /** ما وجدناه في المشتريات. */
    static final class Found { long until; boolean renews; Purchase over; }

    /** يحفظ الساري ويؤكد استلامه، فجوجل تعيد المال بعد 3 أيام لما لم يُؤكد. */
    static Found read(List<Purchase> list, long now) {
        Found f = new Found();
        for (Purchase p : list) {
            if (p.getPurchaseState() != Purchase.PurchaseState.PURCHASED || !signed(p)) continue;
            boolean sub = p.getProducts().contains(SUBS);
            if (!sub && !p.getProducts().contains(PASS)) continue;
            if (!p.isAcknowledged() && client != null)
                client.acknowledgePurchase(AcknowledgePurchaseParams.newBuilder().setPurchaseToken(p.getPurchaseToken()).build(), Store::ok);
            // الاشتراك يختفي من القائمة عند انتهائه، والأسبوعان نحسب نهايتهما من وقت الشراء
            long end = sub ? now + ActivationManager.STORE_OFFLINE_DAYS * ActivationManager.DAY : p.getPurchaseTime() + PASS_DAYS * ActivationManager.DAY;
            if (end <= now) { f.over = p; continue; }
            if (sub && !f.renews || sub == f.renews && end > f.until) { f.until = end; f.renews = sub; }
        }
        over = f.over;
        return f;
    }

    /** ينهي شراء الأسبوعين المنتهي حتى يمكن شراؤه مرة أخرى. */
    private static void finish(Runnable then) {
        if (over == null) { then.run(); return; }
        client.consumeAsync(ConsumeParams.newBuilder().setPurchaseToken(over.getPurchaseToken()).build(), (r, token) -> { if (ok(r)) over = null; main.post(then); });
    }

    /** يتحقق من توقيع جوجل إذا وُضع مفتاح التطبيق من Play Console في إعداد البناء. */
    private static boolean signed(Purchase p) {
        if (BuildConfig.PLAY_KEY.isEmpty()) return true;
        try {
            Signature s = Signature.getInstance("SHA1withRSA");
            s.initVerify(KeyFactory.getInstance("RSA").generatePublic(new X509EncodedKeySpec(Base64.decode(BuildConfig.PLAY_KEY, Base64.DEFAULT))));
            s.update(p.getOriginalJson().getBytes(StandardCharsets.UTF_8));
            return s.verify(Base64.decode(p.getSignature(), Base64.DEFAULT));
        } catch (Exception e) { return false; }
    }

    /** يقرأ مشتريات الحساب. done يستلم true إذا كان فيها ما هو ساري. فشل الاتصال لا يلغي اشتراكاً محفوظاً. */
    public static void refresh(Context context, Consumer<Boolean> done) {
        Context c = context.getApplicationContext();
        Consumer<Boolean> end = x -> { if (done != null) main.post(() -> done.accept(x)); };
        ready(c, up -> {
            if (!up) { end.accept(false); return; }
            client.queryPurchasesAsync(QueryPurchasesParams.newBuilder().setProductType(ProductType.INAPP).build(), (r, once) -> {
                if (!ok(r)) { end.accept(false); return; }
                client.queryPurchasesAsync(QueryPurchasesParams.newBuilder().setProductType(ProductType.SUBS).build(), (r2, subs) -> {
                    List<Purchase> all = new ArrayList<>(once);
                    all.addAll(subs);
                    Found f = read(all, System.currentTimeMillis());
                    if (f.renews || ok(r2)) ActivationManager.store(c, f.until, f.renews);
                    finish(() -> {});
                    end.accept(f.until > 0);
                });
            });
        });
    }

    /** العروض المتاحة من الأقصر إلى الأطول، أو null إذا تعذر جلبها. */
    public static void offers(Context context, Consumer<List<Offer>> done) {
        Consumer<List<Offer>> end = x -> main.post(() -> done.accept(x));
        ready(context, up -> {
            if (!up) { end.accept(null); return; }
            query(ProductType.SUBS, SUBS, subs -> query(ProductType.INAPP, PASS, once -> {
                List<Offer> all = new ArrayList<>();
                for (ProductDetails d : subs) if (d.getSubscriptionOfferDetails() != null)
                    for (ProductDetails.SubscriptionOfferDetails o : d.getSubscriptionOfferDetails()) {
                        if (o.getOfferId() != null) continue; // الخطط الأساسية فقط
                        List<ProductDetails.PricingPhase> ph = o.getPricingPhases().getPricingPhaseList();
                        ProductDetails.PricingPhase last = ph.get(ph.size() - 1);
                        all.add(new Offer(last.getBillingPeriod(), last.getFormattedPrice(), a -> buy(a, d, o.getOfferToken())));
                    }
                for (ProductDetails d : once) if (d.getOneTimePurchaseOfferDetails() != null)
                    all.add(new Offer(Offer.PASS, d.getOneTimePurchaseOfferDetails().getFormattedPrice(), a -> finish(() -> buy(a, d, d.getOneTimePurchaseOfferDetails().getOfferToken()))));
                all.sort((x, y) -> Integer.compare(days(x.period), days(y.period)));
                end.accept(all.isEmpty() ? null : all);
            }));
        });
    }

    static int days(String period) {
        int n = Integer.parseInt(period.replaceAll("\\D", ""));
        return n * (period.endsWith("Y") ? 365 : period.endsWith("M") ? 30 : period.endsWith("W") ? 7 : 1);
    }

    private static void query(String type, String id, Consumer<List<ProductDetails>> then) {
        client.queryProductDetailsAsync(QueryProductDetailsParams.newBuilder().setProductList(Collections.singletonList(
                QueryProductDetailsParams.Product.newBuilder().setProductId(id).setProductType(type).build())).build(),
                (r, x) -> then.accept(ok(r) ? x.getProductDetailsList() : Collections.emptyList()));
    }

    private static void buy(Activity a, ProductDetails d, String token) {
        BillingFlowParams.ProductDetailsParams.Builder p = BillingFlowParams.ProductDetailsParams.newBuilder().setProductDetails(d);
        if (token != null && !token.isEmpty()) p.setOfferToken(token);
        BillingResult r = client.launchBillingFlow(a, BillingFlowParams.newBuilder().setProductDetailsParamsList(Collections.singletonList(p.build())).build());
        if (!ok(r) && r.getResponseCode() != BillingResponseCode.USER_CANCELED) say(Offer.FAILED);
    }
}
