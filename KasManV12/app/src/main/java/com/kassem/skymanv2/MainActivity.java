package com.kassem.skymanv2;

import com.kassem.skymanv2.accounting.AccountingActivity;
import com.kassem.skymanv2.accounting.Session;
import com.kassem.skymanv2.accounting.StatementActivity;

import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.view.animation.Animation;
import android.view.animation.AnimationUtils;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.TextView;
import androidx.appcompat.app.AppCompatActivity;

// استيراد الكلاس الخاص بالتفعيل
import com.kassem.skymanv2.ActivationManager; 

public class MainActivity extends AppCompatActivity {

    private Button btnDashboard, btnAddUser, btnTools, btnSettings;
    private ImageView logoImage;
    private TextView tvHeaderTitle, tvMainStatus;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        // 1. تسجيل الدخول الأول (لضمان تفعيل الفترة التجريبية فوراً)
        ActivationManager.isUserAuthorized(this);

        // --- تشغيل حركة الشعار ---
        logoImage = findViewById(R.id.logoImage);
        if (logoImage != null) {
            Animation animation = AnimationUtils.loadAnimation(this, R.anim.scale_anim);
            logoImage.startAnimation(animation);
        }

        // --- تعريف العناصر (Find Views) ---
        btnDashboard = findViewById(R.id.btnDashboard);
        btnAddUser = findViewById(R.id.btnAddUser);
        btnTools = findViewById(R.id.btnTools);
        btnSettings = findViewById(R.id.btnSettings);
        tvHeaderTitle = findViewById(R.id.tvHeaderTitle);
        tvMainStatus = findViewById(R.id.tvMainActivationStatus);

        // --- تحديث حالة التفعيل في أسفل الصفحة الرئيسية ---
        if (tvMainStatus != null) {
            // جلب الحالة (ستظهر "تجريبي" الآن لأننا استدعينا الفحص في أول السطر)
            String status = ActivationManager.getShortStatus(this);
            tvMainStatus.setText("حالة التطبيق: " + status);
            
            // تلوين النص بناءً على الحالة ليكون واضحاً
            if (status.contains("💎") || status.contains("📅")) {
                tvMainStatus.setTextColor(Color.parseColor("#4CAF50")); // أخضر
            } else if (status.contains("⚠️") || status.contains("❌")) {
                tvMainStatus.setTextColor(Color.parseColor("#FF5252")); // أحمر
            } else {
                tvMainStatus.setTextColor(Color.parseColor("#FFEB3B")); // أصفر (للتجريبي)
            }

            // إظهار التفاصيل عند الضغط
            tvMainStatus.setOnClickListener(v -> {
                ActivationManager.showSubscriptionDetails(this);
            });
        }

        // --- برمجة الأزرار والتنقل ---
        if (btnDashboard != null) {
            btnDashboard.setOnClickListener(v ->
                startActivity(new Intent(MainActivity.this, SavedNetworksActivity.class))
            );
        }

        if (btnAddUser != null) {
            btnAddUser.setOnClickListener(v ->
                startActivity(new Intent(MainActivity.this, AddUserActivity.class))
            );
        }

        if (btnTools != null) {
            btnTools.setOnClickListener(v ->
                startActivity(new Intent(MainActivity.this, ToolsActivity.class))
            );
        }

        Button btnAccounting = findViewById(R.id.btnAccounting);
        if (Session.isDistributor()) {
            btnAccounting.setText("حسابي");
            btnTools.setVisibility(android.view.View.GONE);
        }
        btnAccounting.setOnClickListener(v -> {
            if (Session.on()) {
                startActivity(new Intent(this, Session.isManager() ? AccountingActivity.class : StatementActivity.class));
            } else {
                new android.app.AlertDialog.Builder(this).setTitle("نظام المحاسبة")
                        .setMessage("لتفعيل المحاسبة أضف ملف google-services.json من مشروع Firebase إلى مجلد app/src/main/assets ثم أعد بناء التطبيق.")
                        .setPositiveButton("حسناً", null).show();
            }
        });

        if (btnSettings != null) {
            btnSettings.setOnClickListener(v ->
                startActivity(new Intent(MainActivity.this, SettingsActivity.class))
            );
        }
    }
    
    @Override
    protected void onResume() {
        super.onResume();
        // تحديث الحالة عند العودة للتطبيق (في حال أدخل كود تفعيل)
        if (tvMainStatus != null) {
            String status = ActivationManager.getShortStatus(this);
            tvMainStatus.setText("حالة التطبيق: " + status);
        }
    }
}
