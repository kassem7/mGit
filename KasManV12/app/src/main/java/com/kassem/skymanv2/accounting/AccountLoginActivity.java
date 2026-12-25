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

import java.util.HashMap;
import java.util.Map;

/** دخول المدير والموزع والعميل، وإنشاء حساب المدير في أول تشغيل. */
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
        EditText user = Ui.field(c, "اسم المستخدم", "", Ui.TEXT);
        EditText pass = Ui.field(c, "كلمة المرور", "", Ui.PASSWORD);
        login = Ui.button(this, "دخول", Ui.GREEN, v -> signIn(Ui.val(user), pass.getText().toString()));
        c.addView(login);
        body.addView(c);
        if (Session.appRole.equals(Ledger.MANAGER)) {
            // دخول ناقص يترك العمليات بلا تسجيل دون أن ينتبه المدير، فنخرجه بوضوح
            body.addView(Ui.soft(this, "متابعة بدون محاسبة", v -> { Fire.auth().signOut(); open(); }));
            body.addView(Ui.soft(this, "إعداد المحاسبة لأول مرة", v -> setup()));
        }
    }

    private static String title() {
        Acc a = new Acc();
        a.role = Session.appRole;
        return "ال" + a.roleText();
    }

    private void signIn(String user, String pass) {
        if (user.isEmpty() || pass.isEmpty()) { Ui.toast(this, "أدخل اسم المستخدم وكلمة المرور"); return; }
        if (!Fire.validUsername(user)) { Ui.toast(this, "اسم المستخدم أو كلمة المرور غير صحيحة"); return; }
        login.setEnabled(false);
        Fire.name(user).get(Source.SERVER).addOnCompleteListener(n -> {
            String mail = n.isSuccessful() ? n.getResult().getString("mail") : null;
            signInMail(mail == null ? Fire.mail(user) : mail, pass);
        });
    }

    private void signInMail(String mail, String pass) {
        Fire.auth().signInWithEmailAndPassword(mail, pass).addOnCompleteListener(t -> {
            if (!t.isSuccessful()) {
                login.setEnabled(true);
                boolean net = t.getException() instanceof com.google.firebase.FirebaseNetworkException;
                Ui.toast(this, net ? "أول دخول يحتاج إنترنت" : "اسم المستخدم أو كلمة المرور غير صحيحة");
                return;
            }
            Session.load(err -> {
                login.setEnabled(true);
                if (err == null) { open(); return; }
                Fire.auth().signOut();
                Ui.toast(this, err);
            });
        });
    }

    private void setup() {
        LinearLayout c = Ui.column(this);
        c.addView(Ui.text(this, "يُنشأ حساب المدير مرة واحدة فقط لكل نظام.", 14, Ui.GREY, false));
        EditText name = Ui.field(c, "الاسم", "", Ui.TEXT);
        EditText user = Ui.field(c, "اسم المستخدم (أحرف إنجليزية وأرقام)", "", Ui.TEXT);
        EditText pass = Ui.field(c, "كلمة المرور (8 أحرف على الأقل)", "", Ui.PASSWORD);
        Ui.form(this, "حساب المدير", c, "إنشاء", () -> {
            String n = Ui.val(name), u = Ui.val(user), p = pass.getText().toString();
            if (n.isEmpty() || !Fire.validUsername(u) || p.length() < 8) { Ui.toast(this, "أكمل البيانات بشكل صحيح"); return false; }
            Fire.auth().createUserWithEmailAndPassword(Fire.mail(u), p).addOnCompleteListener(t -> {
                if (t.isSuccessful()) { bootstrap(n, u); return; }
                // ربما أُنشئ الدخول في محاولة سابقة انقطع فيها الإنترنت
                Fire.auth().signInWithEmailAndPassword(Fire.mail(u), p).addOnCompleteListener(t2 -> {
                    if (t2.isSuccessful()) bootstrap(n, u);
                    else Ui.toast(this, "تعذر الإنشاء: " + t.getException().getMessage());
                });
            });
            return true;
        });
    }

    private void bootstrap(String name, String username) {
        String uid = Fire.auth().getCurrentUser().getUid();
        Fire.db().document("config/main").get(Source.SERVER).addOnCompleteListener(t -> {
            if (!t.isSuccessful()) { fail("تعذر الاتصال بقاعدة البيانات: " + t.getException().getMessage()); return; }
            if (t.getResult().exists()) { fail("النظام مُعدّ مسبقاً. ادخل بحساب المدير الحالي."); return; }
            Acc a = new Acc();
            a.name = name; a.username = username; a.role = Ledger.MANAGER;
            Map<String, Object> acc = a.profile();
            acc.put("balance", 0L);
            acc.put("lastOp", "");
            WriteBatch b = Fire.db().batch();
            b.set(Fire.db().document("config/main"), one("owner", uid));
            b.set(Fire.db().document("logins/" + uid), one("account", uid));
            b.set(Fire.db().document("accounts/" + uid), acc);
            b.commit().addOnCompleteListener(x -> {
                if (!x.isSuccessful()) { fail("تعذر الإعداد: " + x.getException().getMessage()); return; }
                WriteBatch p = Fire.db().batch();
                for (Pkg k : Pkg.defaults()) p.set(Fire.db().document("packages/" + k.id), k.map());
                p.commit();
                Session.load(err -> { if (err == null) open(); else fail(err); });
            });
        });
    }

    private void fail(String m) {
        Fire.auth().signOut();
        new AlertDialog.Builder(this).setMessage(m).setPositiveButton("حسناً", null).show();
    }

    static Map<String, Object> one(String k, Object v) { Map<String, Object> m = new HashMap<>(); m.put(k, v); return m; }

    private void open() {
        startActivity(new Intent(this, Session.isClient() ? ClientActivity.class : MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        finish();
    }
}
