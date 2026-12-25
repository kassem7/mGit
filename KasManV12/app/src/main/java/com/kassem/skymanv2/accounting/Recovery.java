package com.kassem.skymanv2.accounting;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.widget.EditText;
import android.widget.LinearLayout;

import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.FirebaseNetworkException;
import com.google.firebase.FirebaseTooManyRequestsException;
import com.google.firebase.auth.EmailAuthProvider;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException;
import com.google.firebase.auth.FirebaseAuthInvalidUserException;
import com.google.firebase.auth.FirebaseAuthUserCollisionException;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.Source;
import com.google.firebase.firestore.WriteBatch;

/**
 * استرجاع كلمة مرور المدير بالبريد.
 * البريد دخول ثانٍ لنفس الحساب، ولا يُربط إلا بعد فتح رابط التأكيد حتى لا يفتح خطأ في الكتابة الحساب لغيره.
 * اسم المستخدم يبقى كما هو، ولا يُكتب البريد في السجل العام names.
 */
final class Recovery {
    private Recovery() {}

    static boolean valid(String mail) { return android.util.Patterns.EMAIL_ADDRESS.matcher(mail).matches() && !mail.endsWith(Fire.MAIL); }

    private static FirebaseAuth auth(FirebaseAuth a) { a.setLanguageCode("ar"); return a; }

    private static String why(Exception e) {
        if (e instanceof FirebaseNetworkException) return "تأكد من الإنترنت وأعد المحاولة.";
        if (e instanceof FirebaseTooManyRequestsException) return "محاولات كثيرة. انتظر قليلاً ثم أعد المحاولة.";
        return "لم يكتمل الأمر: " + (e == null ? "" : e.getMessage());
    }

    private static void say(Activity a, String m) {
        if (a.isFinishing() || a.isDestroyed()) Ui.toast(a.getApplicationContext(), m);
        else new AlertDialog.Builder(a).setMessage(m).setPositiveButton("حسناً", null).show();
    }

    // ---------------- نسيت كلمة المرور ----------------

    static void forgot(Activity a) {
        LinearLayout c = Ui.column(a);
        c.addView(Ui.text(a, "اكتب البريد الذي ربطته بحسابك من شاشة المحاسبة.", 14, Ui.GREY, false));
        EditText mail = Ui.field(c, "البريد الإلكتروني", "", Ui.TEXT);
        Ui.form(a, "نسيت كلمة المرور", c, "إرسال", () -> {
            String m = Ui.val(mail);
            if (!valid(m)) { Ui.toast(a, "اكتب بريداً صحيحاً"); return false; }
            auth(Fire.auth()).sendPasswordResetEmail(m).addOnCompleteListener(t -> {
                // لا نكشف هل البريد مسجل أم لا
                if (t.isSuccessful() || t.getException() instanceof FirebaseAuthInvalidUserException)
                    say(a, "إن كان البريد مربوطاً بحساب فستصلك رسالة خلال دقائق. ابحث عنها في الرسائل غير المرغوبة أيضاً.\n\nافتح الرابط وعيّن كلمة مرور جديدة (8 أحرف على الأقل)، ثم ادخل هنا ببريدك وكلمة المرور الجديدة.");
                else say(a, why(t.getException()));
            });
            return true;
        });
    }

    /**
     * بعد الدخول بالبريد: يجعل كلمة المرور الجديدة صالحة لاسم المستخدم أيضاً.
     * دخول الاسم لا يمكن تغيير كلمة مروره وهي منسية، فننشئ له دخولاً جديداً ونلغي القديم.
     */
    static void sync(Context c, String pass) {
        if (!Session.isManager() || !Fire.validUsername(Session.me.username) || pass.length() < 8) return;
        Acc me = Session.me;
        String now = Fire.auth().getCurrentUser().getUid();
        FirebaseAuth other = Fire.creator(c);
        Fire.name(me.username).get(Source.SERVER).addOnSuccessListener(n -> {
            String mail = n.getString("mail");
            other.signInWithEmailAndPassword(mail == null ? Fire.mail(me.username) : mail, pass).addOnCompleteListener(t -> {
                if (t.isSuccessful()) { other.signOut(); return; }
                if (!(t.getException() instanceof FirebaseAuthInvalidCredentialsException || t.getException() instanceof FirebaseAuthInvalidUserException)) return;
                String fresh = Fire.freshMail(me.username);
                other.createUserWithEmailAndPassword(fresh, pass).addOnSuccessListener(r -> {
                    String uid = r.getUser().getUid();
                    other.signOut();
                    Fire.logins(me.id).get(Source.SERVER).addOnSuccessListener(q -> {
                        WriteBatch b = Fire.db().batch();
                        b.set(Fire.db().document("logins/" + uid), Fire.link("account", me.id));
                        b.set(Fire.name(me.username), Fire.link("mail", fresh));
                        for (DocumentSnapshot d : q.getDocuments()) if (!d.getId().equals(now)) b.delete(d.getReference());
                        b.commit().addOnSuccessListener(x -> Ui.toast(c, "كلمة المرور الجديدة تعمل الآن مع اسم المستخدم " + me.username + " أيضاً"));
                    });
                });
            });
        });
    }

    // ---------------- ربط البريد ----------------

    static void link(Activity a) {
        LinearLayout c = Ui.column(a);
        c.addView(Ui.text(a, "إذا نسيت كلمة المرور تصلك رسالة على هذا البريد لتعيين كلمة جديدة.", 14, Ui.GREY, false));
        EditText mail = Ui.field(c, "البريد الإلكتروني", Session.me.recovery, Ui.TEXT);
        EditText pass = Ui.field(c, "كلمة المرور الحالية", "", Ui.PASSWORD);
        Ui.form(a, "بريد الاسترجاع", c, "إرسال رابط التأكيد", () -> {
            String m = Ui.val(mail).toLowerCase(java.util.Locale.US), p = pass.getText().toString();
            if (!valid(m)) { Ui.toast(a, "اكتب بريداً صحيحاً"); return false; }
            if (m.equals(Session.me.recovery)) { Ui.toast(a, "هذا البريد مربوط بالفعل"); return false; }
            if (p.isEmpty()) { Ui.toast(a, "أدخل كلمة المرور الحالية"); return false; }
            FirebaseUser u = Fire.auth().getCurrentUser();
            u.reauthenticate(EmailAuthProvider.getCredential(u.getEmail(), p)).addOnCompleteListener(t -> {
                if (t.isSuccessful()) register(a, m, p);
                else say(a, t.getException() instanceof FirebaseAuthInvalidCredentialsException ? "كلمة المرور الحالية غير صحيحة." : why(t.getException()));
            });
            return true;
        });
    }

    private static void register(Activity a, String mail, String pass) {
        FirebaseAuth other = auth(Fire.creator(a));
        other.createUserWithEmailAndPassword(mail, pass).addOnCompleteListener(t -> {
            if (t.isSuccessful()) { send(a, t.getResult().getUser(), mail, pass); return; }
            if (!(t.getException() instanceof FirebaseAuthUserCollisionException)) { say(a, why(t.getException())); return; }
            // محاولة سابقة لم تكتمل
            other.signInWithEmailAndPassword(mail, pass).addOnCompleteListener(s -> {
                if (s.isSuccessful()) { if (s.getResult().getUser().isEmailVerified()) attach(a, s.getResult().getUser(), mail, pass); else send(a, s.getResult().getUser(), mail, pass); }
                else say(a, s.getException() instanceof FirebaseAuthInvalidCredentialsException
                        ? "هذا البريد مسجل بكلمة مرور أخرى. استعمل بريداً آخر، أو غيّر كلمة مروره من «نسيت كلمة المرور» لتطابق كلمتك الحالية ثم أعد الربط." : why(s.getException()));
            });
        });
    }

    private static void send(Activity a, FirebaseUser u, String mail, String pass) {
        u.sendEmailVerification().addOnCompleteListener(t -> {
            if (!t.isSuccessful()) { say(a, why(t.getException())); return; }
            if (a.isFinishing() || a.isDestroyed()) return;
            LinearLayout c = Ui.column(a);
            c.addView(Ui.text(a, "أرسلنا رابطاً إلى\n" + mail + "\n\nافتح الرسالة واضغط الرابط، ثم ارجع واضغط «فتحت الرابط». ابحث عنها في الرسائل غير المرغوبة أيضاً.", 15, Ui.INK, false));
            AlertDialog[] d = new AlertDialog[1];
            d[0] = Ui.form(a, "تأكيد البريد", c, "فتحت الرابط", () -> {
                u.reload().addOnCompleteListener(r -> {
                    if (!r.isSuccessful()) Ui.toast(a, why(r.getException()));
                    else if (!u.isEmailVerified()) Ui.toast(a, "لم يصل التأكيد بعد. افتح الرابط الذي في الرسالة أولاً.");
                    else { if (d[0].isShowing()) d[0].dismiss(); attach(a, u, mail, pass); }
                });
                return false;
            });
        });
    }

    private static void attach(Activity a, FirebaseUser u, String mail, String pass) {
        Acc me = Session.me;
        if (me == null) return;
        String old = me.recoveryUid, now = Fire.auth().getCurrentUser().getUid();
        Fire.creator(a).signOut();
        WriteBatch b = Fire.db().batch();
        b.set(Fire.db().document("logins/" + u.getUid()), Fire.link("account", me.id));
        b.update(Fire.at("accounts/" + me.id), "recovery", mail, "recoveryUid", u.getUid());
        b.commit().addOnCompleteListener(t -> {
            if (!t.isSuccessful()) { say(a, "تعذر ربط البريد. قد يكون مربوطاً بشبكة أخرى. استعمل بريداً آخر."); return; }
            say(a, "تم ربط البريد " + mail + ".\nيمكنك الدخول به أو باسم المستخدم.");
            if (old.isEmpty() || old.equals(u.getUid())) return;
            // البريد السابق لم يعد يفتح الحساب. إن كان هو الدخول الحالي ننتقل إلى الجديد أولاً
            Task<?> ready = old.equals(now) ? Fire.auth().signInWithEmailAndPassword(mail, pass) : Tasks.forResult(null);
            ready.addOnSuccessListener(x -> Fire.db().document("logins/" + old).delete());
        });
    }
}
