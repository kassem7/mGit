package com.kassem.skymanv2.accounting;

import static com.kassem.skymanv2.accounting.Tr.t;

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
        LinearLayout body = Ui.screen(this, Session.appRole.equals(Ledger.MANAGER) ? t("دخول المحاسبة") : t("دخول {0}", title()));
        if (Session.signedIn()) {
            body.addView(Ui.text(this, t("جاري الدخول..."), 16, Ui.GREY, false));
            Session.load(err -> { if (err == null) open(); else form(body, err); });
        } else form(body, null);
    }

    private void form(LinearLayout body, String err) {
        body.removeAllViews();
        LinearLayout c = Ui.card(this);
        if (err != null) c.addView(Ui.text(this, err, 14, Ui.RED, true));
        boolean manager = Session.appRole.equals(Ledger.MANAGER);
        EditText code = null;
        if (Fire.linked()) {
            c.addView(Ui.text(this, t("الشبكة: {0}", Net.label(this)), 14, Ui.GREY, false));
            c.addView(Ui.soft(this, t("تغيير الشبكة"), v -> Ui.confirm(this, t("تغيير الشبكة"), t("ستحتاج إلى رمز الشبكة للدخول إليها مرة أخرى."), t("تغيير"), () -> { Net.leave(this); form(body, null); })));
        } else code = Ui.field(c, manager ? t("رمز الشبكة") : t("رمز الشبكة (يعطيك إياه المدير، ويُكتب أول مرة فقط)"), "", Ui.TEXT);
        EditText net = code;
        EditText user = Ui.field(c, manager ? t("اسم المستخدم أو البريد") : t("اسم المستخدم"), "", Ui.TEXT);
        EditText pass = Ui.field(c, t("كلمة المرور"), "", Ui.PASSWORD);
        login = Ui.button(this, t("دخول"), Ui.GREEN, v -> join(net == null ? "" : Ui.val(net), () -> signIn(Ui.val(user), pass.getText().toString())));
        c.addView(login);
        body.addView(c);
        body.addView(Ui.soft(this, "🌐 " + Tr.name(), v -> Tr.choose(this)));
        if (manager) {
            if (Net.waiting(this)) body.addView(Ui.button(this, t("إنشاء حساب المدير"), Ui.BLUE, v -> setup()));
            body.addView(Ui.soft(this, t("نسيت كلمة المرور"), v -> Recovery.forgot(this)));
            // دخول ناقص يترك العمليات بلا تسجيل دون أن ينتبه المدير، فنخرجه بوضوح
            body.addView(Ui.soft(this, t("متابعة بدون محاسبة"), v -> { Fire.auth().signOut(); open(); }));
            body.addView(Ui.soft(this, t("إنشاء شبكة أو استعادتها بحساب جوجل"), v -> startActivity(new Intent(this, NetworkSetupActivity.class))));
        }
    }

    /** يصل إلى قاعدة الشبكة من رمزها، ثم يكمل الدخول. */
    private void join(String code, Runnable next) {
        if (code.isEmpty()) { next.run(); return; }
        login.setEnabled(false);
        Net.join(this, code, err -> {
            login.setEnabled(true);
            if (err == null) next.run(); else Ui.toast(this, err);
        });
    }

    private static String title() {
        Acc a = new Acc();
        a.role = Session.appRole;
        return t("ال{0}", a.roleText());
    }

    private void signIn(String user, String pass) {
        if (user.isEmpty() || pass.isEmpty()) { Ui.toast(this, t("أدخل اسم المستخدم وكلمة المرور")); return; }
        if (Session.appRole.equals(Ledger.MANAGER) && Recovery.valid(user)) { login.setEnabled(false); signInMail(user, pass, true); return; }
        if (!Fire.validUsername(user)) { Ui.toast(this, t("اسم المستخدم أو كلمة المرور غير صحيحة")); return; }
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
                Ui.toast(this, net ? t("أول دخول يحتاج إنترنت") : t("اسم المستخدم أو كلمة المرور غير صحيحة{0}", (Fire.linked() ? "" : t(". إن كانت أول مرة فاكتب رمز الشبكة"))));
                return;
            }
            Session.load(err -> {
                login.setEnabled(true);
                if (err == null) { Net.recall(getApplicationContext()); if (byMail) Recovery.sync(getApplicationContext(), pass); open(); return; }
                Fire.auth().signOut();
                Ui.toast(this, err);
            });
        });
    }

    /** أول مدير في قاعدته الجديدة. القواعد تقبل واحداً فقط ثم تغلق. */
    private void setup() {
        LinearLayout c = Ui.column(this);
        c.addView(Ui.text(this, t("قاعدتك جاهزة. اختر اسماً وكلمة مرور لحساب المدير، وبهما تدخل المحاسبة من أي هاتف."), 13, Ui.GREY, false));
        EditText name = Ui.field(c, t("الاسم"), "", Ui.TEXT);
        EditText user = Ui.field(c, t("اسم المستخدم (أحرف إنجليزية وأرقام)"), "", Ui.TEXT);
        EditText pass = Ui.field(c, t("كلمة المرور (8 أحرف على الأقل)"), "", Ui.PASSWORD);
        Ui.form(this, t("حساب المدير"), c, t("إنشاء"), () -> {
            String n = Ui.val(name), u = Ui.val(user), p = pass.getText().toString();
            if (n.isEmpty() || !Fire.validUsername(u) || p.length() < 8) { Ui.toast(this, t("أكمل البيانات بشكل صحيح")); return false; }
            Ui.toast(this, t("جاري إنشاء الحساب..."));
            create(n, u, p, Fire.mail(u));
            return true;
        });
    }

    private void create(String name, String user, String pass, String mail) {
        Fire.auth().createUserWithEmailAndPassword(mail, pass).addOnCompleteListener(t -> {
            if (t.isSuccessful()) bootstrap(name, user, mail);
            else if (t.getException() instanceof com.google.firebase.auth.FirebaseAuthUserCollisionException && mail.equals(Fire.mail(user))) {
                // محاولة سابقة انقطع فيها الإنترنت
                Fire.auth().signInWithEmailAndPassword(mail, pass).addOnCompleteListener(s -> {
                    if (s.isSuccessful()) bootstrap(name, user, mail); else create(name, user, pass, Fire.freshMail(user));
                });
            } else fail(t.getException() instanceof com.google.firebase.FirebaseNetworkException ? t("إنشاء الحساب يحتاج إنترنت. تأكد من الاتصال وأعد المحاولة.")
                    : t("تعذر الإنشاء: {0}", t.getException().getMessage()));
        });
    }

    private void bootstrap(String name, String username, String mail) {
        String uid = Fire.auth().getCurrentUser().getUid();
        Fire.db().document("logins/" + uid).get(Source.SERVER).addOnCompleteListener(t -> {
            if (!t.isSuccessful()) { fail(t("تعذر الاتصال بقاعدتك: {0}\n\nإذا ربطتها قبل قليل فانتظر دقيقتين ثم أعد المحاولة.", t.getException().getMessage())); return; }
            if (t.getResult().exists()) { Net.founded(this); enter(); return; }
            Net.publish(this, (code, err) -> {
                if (err != null) { fail(err); return; }
                Acc a = new Acc();
                a.name = name; a.username = username; a.role = Ledger.MANAGER;
                Map<String, Object> acc = a.profile(), cfg = new java.util.HashMap<>();
                acc.put("balance", 0L);
                acc.put("lastOp", "");
                cfg.put("manager", uid);
                cfg.put("code", code);
                WriteBatch b = Fire.db().batch();
                b.set(Fire.db().document("config/main"), cfg);
                b.set(Fire.db().document("logins/" + uid), Fire.link("account", uid));
                b.set(Fire.name(username), Fire.link("mail", mail));
                b.set(Fire.at("accounts/" + uid), acc);
                b.commit().addOnCompleteListener(x -> Fire.db().document("logins/" + uid).get(Source.SERVER).addOnCompleteListener(y -> {
                    // قد يُنفذ الحفظ ثم ينقطع الرد، فالحكم لما في الخادم
                    if (!y.isSuccessful() || !y.getResult().exists()) {
                        fail(t("تعذر إنشاء المدير. إذا كان لهذه القاعدة مدير من قبل فادخل بحسابه، وإلا فانتظر دقيقتين ثم أعد المحاولة.{0}", (x.isSuccessful() ? "" : "\n\n" + x.getException().getMessage())));
                        return;
                    }
                    WriteBatch p = Fire.db().batch();
                    for (Pkg k : Pkg.defaults()) p.set(Fire.at("packages/" + k.id), k.map());
                    p.commit();
                    Net.founded(this);
                    enter();
                }));
            });
        });
    }

    private void enter() { Session.load(err -> { if (err == null) open(); else fail(err); }); }

    private void fail(String m) {
        Fire.auth().signOut();
        if (isFinishing() || isDestroyed()) return;
        new AlertDialog.Builder(this).setMessage(m).setPositiveButton(t("حسناً"), null).show();
    }

    private void open() {
        startActivity(new Intent(this, Session.isClient() ? ClientActivity.class : MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        finish();
    }
}
