package com.kassem.skymanv2.accounting;

import android.app.Activity;
import android.widget.EditText;
import android.widget.LinearLayout;

import com.google.firebase.auth.EmailAuthProvider;
import com.google.firebase.auth.FirebaseUser;

/** تغيير كلمة مرور الحساب الحالي. */
public final class Passwords {
    private Passwords() {}

    public static void change(Activity a) {
        LinearLayout c = Ui.column(a);
        EditText old = Ui.field(c, "كلمة المرور الحالية", "", Ui.PASSWORD);
        EditText now = Ui.field(c, "كلمة المرور الجديدة (8 أحرف على الأقل)", "", Ui.PASSWORD);
        Ui.form(a, "تغيير كلمة المرور", c, "حفظ", () -> {
            String o = old.getText().toString(), n = now.getText().toString();
            if (o.isEmpty() || n.length() < 8) { Ui.toast(a, "أكمل البيانات بشكل صحيح"); return false; }
            FirebaseUser u = Fire.auth().getCurrentUser();
            u.reauthenticate(EmailAuthProvider.getCredential(u.getEmail(), o))
                    .onSuccessTask(x -> u.updatePassword(n))
                    .addOnCompleteListener(t -> Ui.toast(a.getApplicationContext(), t.isSuccessful() ? "تم تغيير كلمة المرور"
                            : t.getException() instanceof com.google.firebase.FirebaseNetworkException ? "يحتاج إنترنت" : "كلمة المرور الحالية غير صحيحة"));
            return true;
        });
    }
}
