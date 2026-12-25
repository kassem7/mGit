package com.kassem.skymanv2.accounting;

import android.app.AlertDialog;
import android.content.Intent;
import android.os.Bundle;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;

import androidx.appcompat.app.AppCompatActivity;

import com.google.firebase.firestore.Source;
import com.google.firebase.firestore.WriteBatch;
import com.kassem.skymanv2.MainActivity;

import java.util.Map;

/** دخول المدير والموزع والعميل، وإنشاء حساب مدير لصاحب شبكة جديد. */
public class AccountLoginActivity extends AppCompatActivity {
    private Button login;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (Session.on()) { open(); return; }
        LinearLayout body = Ui.screen(this, Session.appRole.equals(Ledger.MANAGER) ? "دخول المحاسبة" : "دخول " + title());
        if (Session.signedIn()) {
            body.addView(Ui.text(this, "جاري الدخول...", 16, Ui.GREY, false));
            Session.load(err -> { if (err == null) open(); else form(body, err); });
        } else form(body, null);
    }

    private void form(LinearLayout body, String err) {
        body.removeAllViews();
        LinearLayout c = Ui.card(this);
        if (err != null) c.addView(Ui.text(this, err, 14, Ui.RED, true));
        boolean manager = Session.appRole.equals(Ledger.MANAGER);
        EditText user = Ui.field(c, manager ? "اسم المستخدم أو البريد" : "اسم المستخدم", "", Ui.TEXT);
        EditText pass = Ui.field(c, "كلمة المرور", "", Ui.PASSWORD);
        login = Ui.button(this, "دخول", Ui.GREEN, v -> signIn(Ui.val(user), pass.getText().toString()));
        c.addView(login);
        body.addView(c);
        if (manager) {
            body.addView(Ui.soft(this, "نسيت كلمة المرور", v -> Recovery.forgot(this)));
            // دخول ناقص يترك العمليات بلا تسجيل دون أن ينتبه المدير، فنخرجه بوضوح
            body.addView(Ui.soft(this, "متابعة بدون محاسبة", v -> { Fire.auth().signOut(); open(); }));
            body.addView(Ui.soft(this, "إنشاء حساب مدير لشبكتي", v -> setup()));
        }
    }

    private static String title() {
        Acc a = new Acc();
        a.role = Session.appRole;
        return "ال" + a.roleText();
    }

    private void signIn(String user, String pass) {
        if (user.isEmpty() || pass.isEmpty()) { Ui.toast(this, "أدخل اسم المستخدم وكلمة المرور"); return; }
        if (Session.appRole.equals(Ledger.MANAGER) && Recovery.valid(user)) { login.setEnabled(false); signInMail(user, pass, true); return; }
        if (!Fire.validUsername(user)) { Ui.toast(this, "اسم المستخدم أو كلمة المرور غير صحيحة"); return; }
        login.setEnabled(false);
        Fire.name(user).get(Source.SERVER).addOnCompleteListener(n -> {
            String mail = n.isSuccessful() ? n.getResult().getString("mail") : null;
            signInMail(mail == null ? Fire.mail(user) : mail, pass, false);
        });
    }

    private void signInMail(String mail, String pass, boolean byMail) {
        Fire.auth().signInWithEmailAndPassword(mail, pass).addOnCompleteListener(t -> {
            if (!t.isSuccessful()) {
                login.setEnabled(true);
                boolean net = t.getException() instanceof com.google.firebase.FirebaseNetworkException;
                Ui.toast(this, net ? "أول دخول يحتاج إنترنت" : "اسم المستخدم أو كلمة المرور غير صحيحة");
                return;
            }
            Session.load(err -> {
                login.setEnabled(true);
                if (err == null) { if (byMail) Recovery.sync(getApplicationContext(), pass); open(); return; }
                Fire.auth().signOut();
                Ui.toast(this, err);
            });
        });
    }

    /** لكل صاحب شبكة حساب مدير مستقل، لا يرى غيره ولا يراه غيره. */
    private void setup() {
        LinearLayout c = Ui.column(this);
        c.addView(Ui.text(this, "ينشئ محاسبة خاصة بشبكتك وحدك: موزعوك وعملاؤك وباقاتك. بعد الإنشاء اربط بريدك من شاشة المحاسبة لاسترجاع كلمة المرور إن نسيتها.", 14, Ui.GREY, false));
        EditText name = Ui.field(c, "الاسم", "", Ui.TEXT);
        EditText user = Ui.field(c, "اسم المستخدم (أحرف إنجليزية وأرقام)", "", Ui.TEXT);
        EditText pass = Ui.field(c, "كلمة المرور (8 أحرف على الأقل)", "", Ui.PASSWORD);
        Ui.form(this, "حساب مدير جديد", c, "إنشاء", () -> {
            String n = Ui.val(name), u = Ui.val(user), p = pass.getText().toString();
            if (n.isEmpty() || !Fire.validUsername(u) || p.length() < 8) { Ui.toast(this, "أكمل البيانات بشكل صحيح"); return false; }
            Ui.toast(this, "جاري إنشاء الحساب...");
            Fire.name(u).get(Source.SERVER).addOnCompleteListener(t -> {
                if (!t.isSuccessful()) fail("إنشاء الحساب يحتاج إنترنت. تأكد من الاتصال وأعد المحاولة.");
                else if (t.getResult().exists()) fail("اسم المستخدم مستعمل. اختر اسماً آخر، أو ادخل به إن كان حسابك.");
                else create(n, u, p, Fire.mail(u));
            });
            return true;
        });
    }

    private void create(String name, String user, String pass, String mail) {
        Fire.auth().createUserWithEmailAndPassword(mail, pass).addOnCompleteListener(t -> {
            if (t.isSuccessful()) bootstrap(name, user, mail);
            else if (t.getException() instanceof com.google.firebase.auth.FirebaseAuthUserCollisionException && mail.equals(Fire.mail(user))) {
                // محاولة سابقة انقطع فيها الإنترنت، وإلا فهو اسم حُذف سابقاً
                Fire.auth().signInWithEmailAndPassword(mail, pass).addOnCompleteListener(s -> {
                    if (s.isSuccessful()) bootstrap(name, user, mail); else create(name, user, pass, Fire.freshMail(user));
                });
            } else fail(t.getException() instanceof com.google.firebase.FirebaseNetworkException ? "إنشاء الحساب يحتاج إنترنت. تأكد من الاتصال وأعد المحاولة."
                    : "تعذر الإنشاء: " + t.getException().getMessage());
        });
    }

    private void bootstrap(String name, String username, String mail) {
        String uid = Fire.auth().getCurrentUser().getUid();
        Fire.db().document("logins/" + uid).get(Source.SERVER).addOnCompleteListener(t -> {
            if (!t.isSuccessful()) { fail("تعذر الاتصال بقاعدة البيانات: " + t.getException().getMessage()); return; }
            if (t.getResult().exists()) { enter(); return; }
            Acc a = new Acc();
            a.name = name; a.username = username; a.role = Ledger.MANAGER;
            Map<String, Object> acc = a.profile();
            acc.put("balance", 0L);
            acc.put("lastOp", "");
            Fire.tenant = uid;
            WriteBatch b = Fire.db().batch();
            b.set(Fire.db().document("logins/" + uid), Fire.link("account", uid));
            b.set(Fire.name(username), Fire.link("mail", mail));
            b.set(Fire.at("accounts/" + uid), acc);
            b.commit().addOnCompleteListener(x -> {
                if (!x.isSuccessful()) { fail("تعذر الإعداد: " + x.getException().getMessage()); return; }
                WriteBatch p = Fire.db().batch();
                for (Pkg k : Pkg.defaults()) p.set(Fire.at("packages/" + k.id), k.map());
                p.commit();
                enter();
            });
        });
    }

    private void enter() { Session.load(err -> { if (err == null) open(); else fail(err); }); }

    private void fail(String m) {
        Fire.auth().signOut();
        new AlertDialog.Builder(this).setMessage(m).setPositiveButton("حسناً", null).show();
    }

    private void open() {
        startActivity(new Intent(this, Session.isClient() ? ClientActivity.class : MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        finish();
    }
}
