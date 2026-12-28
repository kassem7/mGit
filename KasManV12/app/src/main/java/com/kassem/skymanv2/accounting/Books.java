package com.kassem.skymanv2.accounting;

import static com.kassem.skymanv2.accounting.Tr.t;

import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.Source;
import com.google.firebase.firestore.WriteBatch;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * الكتابة في الدفتر. كل عملية وأثرها على الرصيد في دفعة واحدة: إما يُحفظان معاً أو لا يُحفظ شيء.
 * الكتابة تظهر محلياً فوراً وتُرفع تلقائياً عند عودة الإنترنت.
 */
final class Books {
    private Books() {}

    interface OnError { void run(String msg); }
    static OnError onError = m -> {};

    static DocumentReference op(String id) { return Fire.at("ops/" + id); }
    private static DocumentReference acc(String id) { return Fire.at("accounts/" + id); }

    private static void move(WriteBatch b, String account, long by, String opId) {
        if (by == 0 || account.isEmpty()) return;
        // حساب محذوف: لا رصيد له نصححه، ومحاولة ذلك تُفشل الدفعة كلها
        if (Session.isManager() && !Session.accounts.isEmpty() && !Session.accounts.containsKey(account)) return;
        Map<String, Object> m = new HashMap<>();
        m.put("balance", FieldValue.increment(by));
        m.put("lastOp", opId);
        b.update(acc(account), m);
    }

    private static void commit(WriteBatch b, String what) {
        b.commit().addOnFailureListener(e -> onError.run(t("رُفض تسجيل: {0}. أبلغ المدير. ({1})", what, e.getMessage())));
    }

    static Op add(Op o) {
        o.id = Fire.col("ops").document().getId();
        o.by = Session.me.id;
        o.byName = Session.me.name;
        o.byRole = Session.me.role;
        o.at = System.currentTimeMillis();
        o.delta = Ledger.delta(o.kind, o.amount, o.cash, o.status);
        WriteBatch b = Fire.db().batch();
        b.set(op(o.id), o.map());
        move(b, o.account, o.delta, o.id);
        commit(b, o.title());
        return o;
    }

    /** تثبيت النتيجة: يبقى محسوباً ما نجح فقط، ويُرد الباقي. */
    static void settle(Op o, long done, String error) {
        long before = o.delta;
        o.count = done;
        o.amount = o.price * done;
        o.status = done > 0 ? Ledger.DONE : Ledger.FAILED;
        o.delta = Ledger.delta(o.kind, o.amount, o.cash, o.status);
        o.error = error == null ? "" : error;
        Map<String, Object> m = new HashMap<>();
        m.put("status", o.status); m.put("count", o.count); m.put("amount", o.amount);
        m.put("delta", o.delta); m.put("error", o.error); m.put("doneAt", System.currentTimeMillis());
        WriteBatch b = Fire.db().batch();
        b.update(op(o.id), m);
        move(b, o.account, o.delta - before, o.id);
        commit(b, t("نتيجة {0}", o.title()));
    }

    static void status(Op o, String status, String error) {
        Map<String, Object> m = new HashMap<>();
        m.put("status", status);
        m.put("error", error == null ? "" : error);
        op(o.id).update(m).addOnFailureListener(e -> onError.run(t("تعذر تحديث الحالة: {0}", e.getMessage())));
    }

    // ---------------- صلاحيات المدير ----------------

    static void edit(Op o, long amount, String note) {
        Map<String, Object> before = o.map();
        long delta = Ledger.delta(o.kind, amount, o.cash, o.status);
        Map<String, Object> m = new HashMap<>();
        m.put("amount", amount); m.put("note", note); m.put("delta", delta);
        WriteBatch b = Fire.db().batch();
        b.update(op(o.id), m);
        move(b, o.account, delta - o.delta, o.id);
        audit(b, "edit", o.id, before);
        commit(b, t("تعديل {0}", o.title()));
    }

    static void delete(Op o) {
        WriteBatch b = Fire.db().batch();
        b.delete(op(o.id));
        move(b, o.account, -o.delta, o.id);
        commit(b, t("حذف {0}", o.title()));
        // وسجل تعديلاتها السابقة إن وُجد
        Fire.col("audit").whereEqualTo("op", o.id).get(Source.SERVER).addOnSuccessListener(q -> {
            for (DocumentSnapshot d : q.getDocuments()) d.getReference().delete();
        });
    }

    /**
     * يحذف الحساب وكل ما يخصه من قاعدة البيانات. يحتاج إنترنت.
     * وثيقة الحساب تُحذف أخيراً: إن انقطع الاتصال في الوسط يبقى الحساب ظاهراً (موقوفاً) ويمكن إعادة الحذف.
     */
    static Task<Void> deleteAccount(Acc a) {
        return Tasks.call(BACKGROUND, () -> {
            WriteBatch b = Fire.db().batch();
            for (DocumentSnapshot d : wait(Fire.logins(a.id).get(Source.SERVER)).getDocuments()) b.delete(d.getReference());
            if (Fire.validUsername(a.username)) b.delete(Fire.name(a.username));
            b.update(acc(a.id), "active", false);
            wait(b.commit());
            wipe("ops", "account", a.id);
            wipe("audit", "before.account", a.id);
            b = Fire.db().batch();
            b.delete(Fire.at("cards/" + a.id));
            b.delete(acc(a.id));
            wait(b.commit());
            return null;
        });
    }

    private static final java.util.concurrent.Executor BACKGROUND = r -> new Thread(r).start();
    private static <T> T wait(Task<T> t) throws Exception { return Tasks.await(t, 60, java.util.concurrent.TimeUnit.SECONDS); }
    private static List<DocumentSnapshot> find(String where, String field, String id) throws Exception {
        return wait(Fire.col(where).whereEqualTo(field, id).limit(400).get(Source.SERVER)).getDocuments();
    }
    /** الدفعة الواحدة لا تتسع لأكثر من 500 وثيقة. */
    private static void wipe(String where, String field, String id) throws Exception {
        for (List<DocumentSnapshot> l; !(l = find(where, field, id)).isEmpty(); ) {
            WriteBatch b = Fire.db().batch();
            for (DocumentSnapshot d : l) b.delete(d.getReference());
            wait(b.commit());
        }
    }

    private static void audit(WriteBatch b, String action, String opId, Map<String, Object> before) {
        Map<String, Object> m = new HashMap<>();
        m.put("action", action); m.put("op", opId); m.put("before", before);
        m.put("by", Session.me.id); m.put("at", System.currentTimeMillis());
        b.set(Fire.col("audit").document(), m);
    }
}
