package com.kassem.skymanv2.accounting;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;

import com.google.android.gms.tasks.Tasks;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.ListenerRegistration;

import org.json.JSONObject;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import me.legrange.mikrotik.ApiConnection;

/** يعمل على جهاز المدير: يستلم طلبات تعبئة العملاء وينفذها على الراوتر. */
public class RefillService extends Service {
    private static final String PREF = "RefillService", CHANNEL = "refill";
    private static final long RETRY_MS = 60_000;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());
    private final java.util.Set<String> queued = java.util.concurrent.ConcurrentHashMap.newKeySet();
    private ListenerRegistration reg, asks;
    private volatile List<DocumentSnapshot> latest = new java.util.ArrayList<>(), asked = new java.util.ArrayList<>();
    private final Runnable retry = this::submit;

    static boolean enabled(Context c) { return c.getSharedPreferences(PREF, MODE_PRIVATE).getBoolean("on", false); }

    static void start(Context c) {
        c.getSharedPreferences(PREF, MODE_PRIVATE).edit().putBoolean("on", true).apply();
        c.startForegroundService(new Intent(c, RefillService.class));
    }

    static void stop(Context c) {
        c.getSharedPreferences(PREF, MODE_PRIVATE).edit().putBoolean("on", false).apply();
        c.stopService(new Intent(c, RefillService.class));
    }

    /** يعيد التشغيل بعد إقلاع الجهاز. */
    public static class Boot extends BroadcastReceiver {
        @Override public void onReceive(Context c, Intent i) {
            if (Intent.ACTION_BOOT_COMPLETED.equals(i.getAction()) && enabled(c) && Session.signedIn()) start(c);
        }
    }

    @Override public IBinder onBind(Intent i) { return null; }

    @Override public void onCreate() {
        super.onCreate();
        getSystemService(NotificationManager.class).createNotificationChannel(
                new NotificationChannel(CHANNEL, "تنفيذ تعبئة العملاء", NotificationManager.IMPORTANCE_LOW));
        startForeground(7, note("بانتظار طلبات العملاء"));
        if (!Session.signedIn()) { stopSelf(); return; }
        if (Session.on()) listen(); else Session.load(err -> { if (err == null) listen(); else notifyText(err); });
    }

    @Override public int onStartCommand(Intent i, int f, int id) { return START_STICKY; }

    private Notification note(String s) {
        PendingIntent p = PendingIntent.getActivity(this, 0, new Intent(this, com.kassem.skymanv2.LoginActivity.class), PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(this, CHANNEL).setSmallIcon(android.R.drawable.stat_notify_sync)
                .setContentTitle("تعبئة العملاء").setContentText(s).setContentIntent(p).setOngoing(true).build();
    }

    private void notifyText(String s) { getSystemService(NotificationManager.class).notify(7, note(s)); }

    private void listen() {
        if (!Session.isManager()) { stopSelf(); return; }
        if (reg != null) return;
        reg = Fire.db().collection("ops").whereEqualTo("byRole", Ledger.CLIENT).whereEqualTo("status", Ledger.PENDING)
                .addSnapshotListener((q, e) -> {
                    if (q == null) return;
                    latest = q.getDocuments();
                    submit();
                });
        asks = Fire.db().collection("cards").whereEqualTo("status", "ask").addSnapshotListener((q, e) -> {
            if (q == null) return;
            asked = q.getDocuments();
            submit();
        });
    }

    private void submit() {
        main.removeCallbacks(retry);
        for (DocumentSnapshot d : latest) if (queued.add(d.getId())) worker.execute(() -> handle(d.getId()));
        for (DocumentSnapshot d : asked) if (queued.add("ask:" + d.getId())) worker.execute(() -> answer(d));
    }

    /** يرد على استعلام عميل عن كرته. */
    private void answer(DocumentSnapshot d) {
        ApiConnection c = null;
        try {
            JSONObject n = RouterOps.network(this, d.getString("network"));
            String card = d.getString("card");
            if (n == null || card == null || !Fire.validCard(card)) return;
            c = RouterOps.connect(n.getString("ip"), n.optString("port"), n.getString("username"), n.getString("password"));
            ApiConnection on = c;
            Tasks.await(d.getReference().update("status", "ok", "data", RouterOps.info(c, d.getString("svc"), card,
                            () -> RefillLog.times(this, on, n.optString("ip"), n.optString("port"))),
                    "at", com.google.firebase.firestore.FieldValue.serverTimestamp()), 30, TimeUnit.SECONDS);
        } catch (Exception e) {
            later("إعادة المحاولة بعد دقيقة: " + e.getMessage());
        } finally {
            queued.remove("ask:" + d.getId());
            if (c != null) try { c.close(); } catch (Exception ignored) {}
        }
    }

    private void later(String why) {
        main.post(() -> { notifyText(why); main.removeCallbacks(retry); main.postDelayed(retry, RETRY_MS); });
    }

    private void handle(String id) {
        ApiConnection c = null;
        Op o = null;
        boolean claimed = false;
        try {
            DocumentSnapshot d = Tasks.await(Books.op(id).get(), 30, TimeUnit.SECONDS);
            if (!d.exists()) return;
            o = Op.from(id, d.getData());
            if (!o.status.equals(Ledger.PENDING)) return;
            JSONObject n = RouterOps.network(this, o.network);
            if (n == null) return; // شبكة يخدمها جهاز آخر أو الراوتر نفسه
            // نتصل قبل الحجز: إن كان الراوتر مفصولاً يبقى الطلب منتظراً
            c = RouterOps.connect(n.getString("ip"), n.optString("port"), n.getString("username"), n.getString("password"));
            claimed = claim(id);
            if (!claimed) return;
            ApiConnection on = c;
            Um7.remember(this, n.getString("ip"), n.optString("port"), o.card, RouterOps.refill(c, o.svc, o.card, o.bytes, o.days, o.umProfile,
                    () -> RefillLog.times(this, on, n.optString("ip"), n.optString("port"))));
            Books.settle(o, 1, "");
            notifyText("تمت تعبئة " + o.card + " — " + o.packageName);
        } catch (RouterOps.NoCard e) {
            Books.settle(o, 0, e.getMessage());
        } catch (Exception e) {
            // بعد الحجز لا نعرف هل وصلت التعبئة؛ نتركها للمدير بدل تعبئة مكررة
            if (claimed) Books.status(o, Ledger.ERROR, e.getMessage());
            else later("إعادة المحاولة بعد دقيقة: " + e.getMessage());
        } finally {
            queued.remove(id);
            if (c != null) try { c.close(); } catch (Exception ignored) {}
        }
    }

    /** يمنع جهازين، أو الجهاز والراوتر، من تنفيذ الطلب نفسه مرتين. */
    private boolean claim(String id) throws Exception {
        return Tasks.await(Fire.db().<Boolean>runTransaction(t -> {
            DocumentSnapshot s = t.get(Books.op(id));
            if (!Ledger.PENDING.equals(s.getString("status"))) return false;
            t.update(Books.op(id), "status", Ledger.RUNNING, "executor", "phone");
            return true;
        }), 30, TimeUnit.SECONDS);
    }

    @Override public void onDestroy() {
        super.onDestroy();
        main.removeCallbacksAndMessages(null);
        if (reg != null) reg.remove();
        if (asks != null) asks.remove();
        worker.shutdown();
    }
}
