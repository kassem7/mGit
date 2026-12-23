package com.kassem.skymanv2.accounting;

import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.WriteBatch;

import java.util.HashMap;
import java.util.Map;

/**
 * الكتابة في الدفتر. كل عملية وأثرها على الرصيد في دفعة واحدة: إما يُحفظان معاً أو لا يُحفظ شيء.
 * الكتابة تظهر محلياً فوراً وتُرفع تلقائياً عند عودة الإنترنت.
 */
final class Books {
    private Books() {}

    interface OnError { void run(String msg); }
    static OnError onError = m -> {};

    static DocumentReference op(String id) { return Fire.db().document("ops/" + id); }
    private static DocumentReference acc(String id) { return Fire.db().document("accounts/" + id); }

    private static void move(WriteBatch b, String account, long by, String opId) {
        if (by == 0 || account.isEmpty()) return;
        Map<String, Object> m = new HashMap<>();
        m.put("balance", FieldValue.increment(by));
        m.put("lastOp", opId);
        b.update(acc(account), m);
    }

    private static void commit(WriteBatch b, String what) {
        b.commit().addOnFailureListener(e -> onError.run("رُفض تسجيل: " + what + ". أبلغ المدير. (" + e.getMessage() + ")"));
    }

    static Op add(Op o) {
        o.id = Fire.db().collection("ops").document().getId();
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
        commit(b, "نتيجة " + o.title());
    }

    static void status(Op o, String status, String error) {
        Map<String, Object> m = new HashMap<>();
        m.put("status", status);
        m.put("error", error == null ? "" : error);
        op(o.id).update(m).addOnFailureListener(e -> onError.run("تعذر تحديث الحالة: " + e.getMessage()));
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
        commit(b, "تعديل " + o.title());
    }

    static void delete(Op o) {
        WriteBatch b = Fire.db().batch();
        b.delete(op(o.id));
        move(b, o.account, -o.delta, o.id);
        audit(b, "delete", o.id, o.map());
        commit(b, "حذف " + o.title());
    }

    private static void audit(WriteBatch b, String action, String opId, Map<String, Object> before) {
        Map<String, Object> m = new HashMap<>();
        m.put("action", action); m.put("op", opId); m.put("before", before);
        m.put("by", Session.me.id); m.put("at", System.currentTimeMillis());
        b.set(Fire.db().collection("audit").document(), m);
    }
}
