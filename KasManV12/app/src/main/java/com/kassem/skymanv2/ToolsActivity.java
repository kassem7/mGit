package com.kassem.skymanv2;

import android.os.Bundle;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.text.InputType;
import android.text.TextUtils;
import android.widget.EditText;
import android.widget.LinearLayout;

import androidx.appcompat.app.AppCompatActivity;

public class ToolsActivity extends AppCompatActivity {

    Button btnPing, btnBackup;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_tools);

        // header
        ImageView btnBack = findViewById(R.id.btnBack);
        TextView tvHeaderTitle = findViewById(R.id.tvHeaderTitle);
        tvHeaderTitle.setText("أدوات");
        btnBack.setOnClickListener(v -> finish());
        ActivationManager.setupHeaderStatus(this);

        btnPing = findViewById(R.id.btnPing);
        btnBackup = findViewById(R.id.btnBackup);

        btnPing.setOnClickListener(v -> {
            // مثال: اختبار اتصال
            Toast.makeText(this, "تشغيل اختبار الاتصال (Ping)", Toast.LENGTH_SHORT).show();
        });

                btnBackup.setOnClickListener(v -> {
    // جلب البيانات المحفوظة مسبقاً (إن وجدت)
    SharedPreferences prefs = getSharedPreferences("MikrotikArchivePrefs", MODE_PRIVATE);
    String savedIp = prefs.getString("last_ip", "");
    String savedUser = prefs.getString("last_user", "");
    String savedPass = prefs.getString("last_pass", "");
    String savedPort = prefs.getString("last_port", "8728");

    AlertDialog.Builder builder = new AlertDialog.Builder(ToolsActivity.this);
    builder.setTitle("بيانات الميكروتك (محفوظة)");

    LinearLayout layout = new LinearLayout(ToolsActivity.this);
    layout.setOrientation(LinearLayout.VERTICAL);
    layout.setPadding(50, 20, 50, 10);

    final EditText etIp = new EditText(ToolsActivity.this);
    etIp.setHint("آيبي الميكروتك");
    etIp.setText(savedIp); // وضع الآيبي المحفوظ
    layout.addView(etIp);

    final EditText etUser = new EditText(ToolsActivity.this);
    etUser.setHint("اسم المستخدم");
    etUser.setText(savedUser); // وضع المستخدم المحفوظ
    layout.addView(etUser);

    final EditText etPass = new EditText(ToolsActivity.this);
    etPass.setHint("كلمة المرور");
    etPass.setText(savedPass); // وضع كلمة المرور المحفوظة
    etPass.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
    layout.addView(etPass);

    final EditText etPort = new EditText(ToolsActivity.this);
    etPort.setHint("المنفذ");
    etPort.setText(savedPort);
    layout.addView(etPort);

    builder.setView(layout);

    builder.setPositiveButton("دخول وحفظ", (dialog, which) -> {
        String host = etIp.getText().toString().trim();
        String user = etUser.getText().toString().trim();
        String pass = etPass.getText().toString().trim();
        String port = etPort.getText().toString().trim();

        // حفظ البيانات للمرة القادمة
        SharedPreferences.Editor editor = prefs.edit();
        editor.putString("last_ip", host);
        editor.putString("last_user", user);
        editor.putString("last_pass", pass);
        editor.putString("last_port", port);
        editor.apply();

        // الانتقال لصفحة الأرشيف
        Intent intent = new Intent(ToolsActivity.this, ArchiveHotspotActivity.class);
        intent.putExtra("ip", host);
        intent.putExtra("username", user);
        intent.putExtra("password", pass);
        intent.putExtra("port", port);
        startActivity(intent);
    });

    builder.setNegativeButton("إلغاء", null);
    builder.show();
});


    }
}