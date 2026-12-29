package com.kassem.skymanv2;

import static com.kassem.skymanv2.accounting.Tr.t;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.CompoundButton;
import android.widget.TextView;
import android.widget.Toast;

import com.kassem.skymanv2.accounting.LockActivity;
import com.kassem.skymanv2.accounting.Passwords;
import com.kassem.skymanv2.accounting.Session;
import com.kassem.skymanv2.accounting.Tr;

public class SettingsActivity extends Activity {
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_settings);
        ((TextView) findViewById(R.id.tvHeaderTitle)).setText(t("الإعدادات"));
        findViewById(R.id.btnBack).setOnClickListener(v -> finish());
        ActivationManager.setupHeaderStatus(this);

        CompoundButton lock = findViewById(R.id.switchLock);
        lock.setChecked(LockActivity.on(this));
        lock.setOnCheckedChangeListener((v, on) -> {
            if (on && !LockActivity.available(this)) {
                v.setChecked(false);
                Toast.makeText(this, t("فعّل قفل الشاشة في هاتفك أولاً"), Toast.LENGTH_LONG).show();
            } else LockActivity.set(this, on);
        });
        findViewById(R.id.layoutActivation).setOnClickListener(v -> ActivationManager.showActivationDialog(this));
        ((TextView) findViewById(R.id.tvLanguage)).setText(Tr.name());
        findViewById(R.id.layoutLanguage).setOnClickListener(v -> Tr.choose(this));
        if (Store.ON) {
            ((TextView) findViewById(R.id.licenceTitle)).setText(t("الاشتراك"));
            ((TextView) findViewById(R.id.licenceInfo)).setText(t("حالة الاشتراك والدفع عبر Google Play"));
        }
        ((TextView) findViewById(R.id.tvVersion)).setText(t("KasMan Pro، الإصدار {0}", BuildConfig.VERSION_NAME));

        TextView version = findViewById(R.id.tvVersion);
        ((android.widget.LinearLayout) version.getParent()).addView(com.kassem.skymanv2.accounting.Ui.legal(this), ((android.widget.LinearLayout) version.getParent()).indexOfChild(version));
        ((android.widget.LinearLayout) version.getParent()).addView(com.kassem.skymanv2.accounting.Ui.about(this));

        View account = findViewById(R.id.accountBlock);
        account.setVisibility(Session.on() ? View.VISIBLE : View.GONE);
        findViewById(R.id.layoutChangePassword).setOnClickListener(v -> Passwords.change(this));
        findViewById(R.id.layoutLogout).setOnClickListener(v -> new AlertDialog.Builder(this).setTitle(t("الخروج من حساب المحاسبة"))
                .setMessage(t("الدخول مرة أخرى يحتاج إنترنت. بعد الخروج لا تُسجل العمليات في المحاسبة."))
                .setPositiveButton(t("خروج"), (d, w) -> {
                    Session.signOut(this);
                    startActivity(new Intent(this, LoginActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK | Intent.FLAG_ACTIVITY_NEW_TASK));
                }).setNegativeButton(t("إلغاء"), null).show());
    }
}
