package com.kassem.skymanv2;

import com.kassem.skymanv2.accounting.Passwords;
import com.kassem.skymanv2.accounting.Session;

import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.ImageView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

public class SettingsActivity extends AppCompatActivity {

    LinearLayout layoutChangePassword, layoutLogout;
    TextView tvHeaderTitle;

    private static final String PREFS_NAME = "AppPrefs";
    private static final String KEY_LOGGED_IN = "logged_in";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_settings);

        // --- الهيدر ---
        ImageView btnBack = findViewById(R.id.btnBack);
        tvHeaderTitle = findViewById(R.id.tvHeaderTitle);
        tvHeaderTitle.setText("الإعدادات");
        btnBack.setOnClickListener(v -> finish());
        ActivationManager.setupHeaderStatus(this);

        // --- الروابط ---
        layoutChangePassword = findViewById(R.id.layoutChangePassword);
        layoutLogout = findViewById(R.id.layoutLogout);

        // تغيير كلمة المرور
        layoutChangePassword.setOnClickListener(v -> {
            if (Session.on()) Passwords.change(this);
            else startActivity(new Intent(SettingsActivity.this, ChangePasswordActivity.class));
        });

        // تسجيل الخروج
        layoutLogout.setOnClickListener(v -> {
            SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
            prefs.edit().putBoolean(KEY_LOGGED_IN, false).apply();
            Session.signOut(this);
            Toast.makeText(this, "تم تسجيل الخروج", Toast.LENGTH_SHORT).show();

            Intent intent = new Intent(SettingsActivity.this, LoginActivity.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(intent);
            finishAffinity();
        });
    }
}