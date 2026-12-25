package com.kassem.owner;

import android.content.Context;
import android.content.SharedPreferences;

import com.google.firebase.firestore.DocumentChange;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.WriteBatch;
import com.kassem.licence.Vault;
import com.kassem.skymanv2.accounting.Fire;
import com.kassem.skymanv2.accounting.Live;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/**
 * سجل الأجهزة: نسخة مشفرة في الهاتف، ونسخة أونلاين عند الربط.
 * licenses/{جهاز} يقرؤها التطبيق المفعّل نفسه وفيها الكود فقط، وcustomers/{جهاز} فيها الاسم والرقم ولا يقرؤها إلا المالك.
 */
final class Store {
    private Store() {}

    static final Map<String, Device> all = new HashMap<>();
    private static SharedPreferences p;
    private static ListenerRegistration reg;
    private static Runnable watcher;
    static String error = "";

    static void init(Context c) {
        p = Vault.prefs(c, "Devices");
        all.clear();
        for (Map.Entry<String, ?> e : p.getAll().entrySet())
            try { all.put(e.getKey(), Device.from(e.getKey(), (String) e.getValue())); } catch (org.json.JSONException ignored) {}
        if (online()) listen();
    }

    static boolean online() { return Fire.configured() && Fire.auth().getCurrentUser() != null; }
    static void watch(Runnable r) { watcher = r; }
    private static void changed() { if (watcher != null) watcher.run(); }

    static void save(Device d) {
        d.updated = System.currentTimeMillis();
        keep(d);
        if (online()) push(d);
        changed();
    }

    static void delete(Device d) {
        all.remove(d.id);
        p.edit().remove(d.id).apply();
        if (online()) {
            WriteBatch b = Fire.db().batch();
            b.delete(Fire.db().document("licenses/" + d.id));
            b.delete(Fire.db().document("customers/" + d.id));
            b.commit().addOnFailureListener(Store::failed);
        }
        changed();
    }

    private static void keep(Device d) { all.put(d.id, d); p.edit().putString(d.id, d.json()).apply(); }

    private static void push(Device d) {
        Map<String, Object> l = new HashMap<>();
        l.put("code", d.code); l.put("revoked", d.revoked);
        WriteBatch b = Fire.db().batch();
        b.set(Fire.db().document("licenses/" + d.id), l);
        b.set(Fire.db().document("customers/" + d.id), d.map());
        b.commit().addOnSuccessListener(x -> { error = ""; changed(); }).addOnFailureListener(Store::failed);
    }

    private static void failed(Exception e) { error = "لم تُحفظ آخر عملية أونلاين: " + e.getMessage(); changed(); }

    /** null عند النجاح. الربط لصاحب النظام وحده، والقواعد في الخادم ترفض غيره أيضاً. */
    static void login(String user, String pass, Consumer<String> done) {
        if (user.contains("@")) { signIn(user, pass, done); return; }
        if (!Fire.validUsername(user)) { done.accept("اسم المستخدم أو كلمة المرور غير صحيحة"); return; }
        Fire.db().document("names/" + user.toLowerCase(java.util.Locale.US)).get().addOnCompleteListener(n -> {
            String mail = n.isSuccessful() ? n.getResult().getString("mail") : null;
            signIn(mail == null ? Fire.mail(user) : mail, pass, done);
        });
    }

    private static void signIn(String mail, String pass, Consumer<String> done) {
        Fire.auth().signInWithEmailAndPassword(mail, pass).addOnCompleteListener(t -> {
            if (!t.isSuccessful()) {
                done.accept(t.getException() instanceof com.google.firebase.FirebaseNetworkException ? "تأكد من الإنترنت" : "اسم المستخدم أو كلمة المرور غير صحيحة");
                return;
            }
            // القواعد لا تسمح بقراءة العملاء إلا للمالك، فهي الفحص نفسه
            Fire.db().collection("customers").limit(1).get(com.google.firebase.firestore.Source.SERVER).addOnCompleteListener(c -> {
                if (c.isSuccessful()) { listen(); done.accept(null); return; }
                Fire.auth().signOut();
                boolean denied = c.getException() instanceof com.google.firebase.firestore.FirebaseFirestoreException
                        && ((com.google.firebase.firestore.FirebaseFirestoreException) c.getException()).getCode() == com.google.firebase.firestore.FirebaseFirestoreException.Code.PERMISSION_DENIED;
                done.accept(denied ? "هذا ليس حساب المدير صاحب النظام" : "تعذر الاتصال بقاعدة البيانات");
            });
        });
    }

    static void logout() {
        if (reg != null) reg.remove();
        reg = null;
        Fire.auth().signOut();
        changed();
    }

    private static void listen() {
        if (reg != null) reg.remove();
        boolean[] first = {true};
        reg = Live.on(Fire.db().collection("customers"), (q, e) -> {
            if (q == null) { if (e != null) failed(e); return; }
            Set<String> there = new HashSet<>();
            for (DocumentSnapshot s : q.getDocuments()) {
                there.add(s.getId());
                Device far = Device.from(s.getId(), s.getData()), near = all.get(s.getId());
                if (near == null || far.updated > near.updated) keep(far);
                else if (near.updated > far.updated && !q.getMetadata().isFromCache()) push(near);
            }
            for (DocumentChange c : q.getDocumentChanges())
                if (c.getType() == DocumentChange.Type.REMOVED) { all.remove(c.getDocument().getId()); p.edit().remove(c.getDocument().getId()).apply(); }
            // ما صدر قبل الربط
            if (first[0] && !q.getMetadata().isFromCache()) {
                first[0] = false;
                for (Device d : new java.util.ArrayList<>(all.values())) if (!there.contains(d.id)) push(d);
            }
            changed();
        });
    }
}
