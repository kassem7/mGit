package com.kassem.skymanv2.accounting;

import android.os.Handler;
import android.os.Looper;

import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.EventListener;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.Query;
import com.google.firebase.firestore.QuerySnapshot;

/**
 * متابعة حية لا تموت. Firestore يلغي المتابعة نهائياً عند أول رفض من الخادم ولو كان عابراً،
 * فتبقى الشاشة على بيانات قديمة دون أي رسالة. هنا نعيد فتحها حتى يوقفها صاحبها.
 */
public final class Live implements ListenerRegistration {
    private interface Source { ListenerRegistration open(); }

    private static final long FIRST_MS = 2000, MAX_MS = 60000;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Runnable reopen = this::open;
    private Source source;
    private ListenerRegistration reg;
    private long wait = FIRST_MS;
    private boolean closed;

    private Live() {}

    public static ListenerRegistration on(Query q, EventListener<QuerySnapshot> l) {
        Live v = new Live();
        v.source = () -> q.addSnapshotListener((x, e) -> { if (v.closed) return; v.seen(e, x != null && !x.getMetadata().isFromCache()); l.onEvent(x, e); });
        v.open();
        return v;
    }

    public static ListenerRegistration on(DocumentReference d, EventListener<DocumentSnapshot> l) {
        Live v = new Live();
        v.source = () -> d.addSnapshotListener((x, e) -> { if (v.closed) return; v.seen(e, x != null && !x.getMetadata().isFromCache()); l.onEvent(x, e); });
        v.open();
        return v;
    }

    private void open() { if (!closed) reg = source.open(); }

    private void seen(Exception e, boolean fromServer) {
        if (e != null) {
            main.removeCallbacks(reopen);
            main.postDelayed(reopen, wait);
            wait = Math.min(wait * 2, MAX_MS);
        } else if (fromServer) wait = FIRST_MS;
    }

    @Override public void remove() {
        closed = true;
        main.removeCallbacks(reopen);
        if (reg != null) reg.remove();
    }
}
