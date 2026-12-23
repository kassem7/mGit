package com.kassem.skymanv2.accounting;

import android.content.Context;

import com.google.android.gms.tasks.Tasks;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.Query;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import me.legrange.mikrotik.ApiConnection;

/** أوقات تعبئة الكروت من سجل المحاسبة. */
public final class RefillLog {
    private RefillLog() {}

    /** آخر تعبئة لكل كرت يوزر منجر من سجل المحاسبة، بساعة الراوتر. للكروت التي عُبئت قبل كتابة الوقت في الملاحظة. */
    public static Map<String, Long> times(Context ctx, ApiConnection c, String ip, String port) {
        Map<String, Long> out = new HashMap<>();
        try {
            long now = RouterOps.clock(c), shift = now - System.currentTimeMillis();
            if (now == 0 || Session.me == null) return out;
            Query q = Fire.db().collection("ops");
            q = Session.isManager() ? q.whereEqualTo("svc", "um") : q.whereEqualTo("account", Session.me.id);
            String net = RouterOps.networkName(ctx, ip, port);
            for (DocumentSnapshot d : Tasks.await(q.get(), 20, TimeUnit.SECONDS).getDocuments()) {
                Op o = Op.from(d.getId(), d.getData());
                if (o.svc.equals("um") && o.kind.equals(Ledger.REFILL) && o.status.equals(Ledger.DONE) && o.network.equals(net)) out.merge(o.card, o.at + shift, Math::max);
            }
        } catch (Exception ignored) {} // بلا إنترنت: نعرض المجموع مع التنبيه
        return out;
    }
}
