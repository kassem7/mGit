package com.kassem.skymanv2;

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

public class SettingsActivity extends Activity {
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_settings);
        ((TextView) findViewById(R.id.tvHeaderTitle)).setText("الإعدادات");
        findViewById(R.id.btnBack).setOnClickListener(v -> finish());
        ActivationManager.setupHeaderStatus(this);

        CompoundButton lock = findViewById(R.id.switchLock);
        lock.setChecked(LockActivity.on(this));
        lock.setOnCheckedChangeListener((v, on) -> {
            if (on && !LockActivity.available(this)) {
                v.setChecked(false);
                Toast.makeText(this, "فعّل قفل الشاشة في هاتفك أولاً", Toast.LENGTH_LONG).show();
            } else LockActivity.set(this, on);
        });
        findViewById(R.id.layoutActivation).setOnClickListener(v -> ActivationManager.showActivationDialog(this));
        ((TextView) findViewById(R.id.tvVersion)).setText("KasMan Pro، الإصدار " + BuildConfig.VERSION_NAME + "\nتصميم وتطوير المهندس قاسم صالح مثنى المطّار\n738732700");

        View account = findViewById(R.id.accountBlock);
        account.setVisibility(Session.on() ? View.VISIBLE : View.GONE);
        findViewById(R.id.layoutChangePassword).setOnClickListener(v -> Passwords.change(this));
        findViewById(R.id.layoutLogout).setOnClickListener(v -> new AlertDialog.Builder(this).setTitle("الخروج من حساب المحاسبة")
                .setMessage("الدخول مرة أخرى يحتاج إنترنت. بعد الخروج لا تُسجل العمليات في المحاسبة.")
                .setPositiveButton("خروج", (d, w) -> {
                    Session.signOut(this);
                    startActivity(new Intent(this, LoginActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK | Intent.FLAG_ACTIVITY_NEW_TASK));
                }).setNegativeButton("إلغاء", null).show());
    }
}
