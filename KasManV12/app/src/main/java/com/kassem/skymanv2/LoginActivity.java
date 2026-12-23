package com.kassem.skymanv2;

import com.kassem.skymanv2.accounting.AccountLoginActivity;
import com.kassem.skymanv2.accounting.Fire;

import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.widget.Button;
import android.widget.EditText;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

public class LoginActivity extends AppCompatActivity {

    private static final String PREFS_NAME = "AppPrefs";
    private static final String KEY_PASSWORD = "password";
    private static final String KEY_LOGGED_IN = "logged_in";
    
    // ✅ كلمة المرور الافتراضية الجديدة (مُجزأة باستخدام SHA-256)
    private static final String DEFAULT_PASSWORD_HASH = "29e597bfee1df689667f55bfecca35b55352ef26751ebb7d3bb05149fca35358";

    private EditText etPassword;
    private Button btnLogin;
    private SharedPreferences prefs;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // عند تفعيل المحاسبة يكون الدخول باسم مستخدم ودور
        if (Fire.configured()) {
            startActivity(new Intent(this, AccountLoginActivity.class));
            finish();
            return;
        }

        prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);

        // ✅ إذا المستخدم مسجل دخول مسبقًا، افتح MainActivity مباشرة
        if (prefs.getBoolean(KEY_LOGGED_IN, false)) {
            startActivity(new Intent(this, MainActivity.class));
            finish();
            return;
        }

        setContentView(R.layout.activity_login);

        etPassword = findViewById(R.id.etPassword);
        btnLogin = findViewById(R.id.btnLogin);

        // قراءة التجزئة المحفوظة أو التجزئة الافتراضية
        String savedPasswordHash = prefs.getString(KEY_PASSWORD, DEFAULT_PASSWORD_HASH);

        btnLogin.setOnClickListener(v -> {
            String input = etPassword.getText().toString().trim();

            if (input.isEmpty()) {
                Toast.makeText(this, "يرجى إدخال كلمة المرور", Toast.LENGTH_SHORT).show();
                return;
            }

            // 1. تجزئة الإدخال من المستخدم باستخدام دالة HashUtils
            String inputHash = HashUtils.sha256(input);

            if (inputHash == null) {
                Toast.makeText(this, "حدث خطأ في معالجة كلمة المرور", Toast.LENGTH_SHORT).show();
                return;
            }
            
            // 2. مقارنة تجزئة الإدخال بالتجزئة المخزنة
            if (inputHash.equals(savedPasswordHash)) {
                // ✅ تخزين حالة تسجيل الدخول
                prefs.edit().putBoolean(KEY_LOGGED_IN, true).apply();

                // الانتقال إلى MainActivity
                startActivity(new Intent(this, MainActivity.class));
                finish();
            } else {
                Toast.makeText(this, "كلمة المرور غير صحيحة!", Toast.LENGTH_SHORT).show();
                etPassword.setText("");
            }
        });
    }
}
