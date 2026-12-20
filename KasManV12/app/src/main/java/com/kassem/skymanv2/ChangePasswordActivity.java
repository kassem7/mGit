package com.kassem.skymanv2;

import android.content.SharedPreferences;
import android.os.Bundle;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

public class ChangePasswordActivity extends AppCompatActivity {

    private static final String PREFS_NAME = "AppPrefs";
    private static final String KEY_PASSWORD = "password";
    private static final String DEFAULT_PASSWORD = "1234";

    private EditText etOldPassword, etNewPassword, etConfirmPassword;
    private Button btnSave;
    private SharedPreferences prefs;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_change_password);

        // --- الهيدر ---
        ImageView btnBack = findViewById(R.id.btnBack);
        TextView tvHeaderTitle = findViewById(R.id.tvHeaderTitle);
        tvHeaderTitle.setText("تغيير كلمة المرور");
        btnBack.setOnClickListener(v -> finish());

        // --- الحقول ---
        etOldPassword = findViewById(R.id.etOldPassword);
        etNewPassword = findViewById(R.id.etNewPassword);
        etConfirmPassword = findViewById(R.id.etConfirmPassword);
        btnSave = findViewById(R.id.btnSave);

        prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        String currentPassword = prefs.getString(KEY_PASSWORD, DEFAULT_PASSWORD);

        btnSave.setOnClickListener(v -> {
            String oldPass = etOldPassword.getText().toString().trim();
            String newPass = etNewPassword.getText().toString().trim();
            String confirmPass = etConfirmPassword.getText().toString().trim();

            if (oldPass.isEmpty() || newPass.isEmpty() || confirmPass.isEmpty()) {
                Toast.makeText(this, "يرجى ملء جميع الحقول", Toast.LENGTH_SHORT).show();
                return;
            }

            if (!oldPass.equals(currentPassword)) {
                Toast.makeText(this, "كلمة المرور القديمة غير صحيحة", Toast.LENGTH_SHORT).show();
                return;
            }

            if (!newPass.equals(confirmPass)) {
                Toast.makeText(this, "كلمة المرور الجديدة غير متطابقة", Toast.LENGTH_SHORT).show();
                return;
            }

            // حفظ كلمة المرور الجديدة
            prefs.edit().putString(KEY_PASSWORD, newPass).apply();
            Toast.makeText(this, "تم تغيير كلمة المرور بنجاح", Toast.LENGTH_SHORT).show();
            finish();
        });
    }
}