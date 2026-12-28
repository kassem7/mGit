package com.kassem.skymanv2;

import static com.kassem.skymanv2.accounting.Tr.t;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.LinearLayout;

import androidx.appcompat.app.AppCompatActivity;

public class HotspotCardsActivity extends AppCompatActivity {

    private String ip, username, password, port;
    private ImageView btnBack;
    private TextView tvHeaderTitle;
    //private Button btnAddSingleCard;
    //private Button btnAddMultipleCards;
    //private Button btnImportFromFile;
    private LinearLayout btnAddSingleCard;
    private LinearLayout btnAddMultipleCards;
    private LinearLayout btnImportFromFile;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_hotspot_cards);

        // ربط عناصر الواجهة
        btnBack = findViewById(R.id.btnBack);
        tvHeaderTitle = findViewById(R.id.tvHeaderTitle);
        btnAddSingleCard = findViewById(R.id.btnAddSingleCard);
        btnAddMultipleCards = findViewById(R.id.btnAddMultipleCards);
        btnImportFromFile = findViewById(R.id.btnImportFromFile);

        // إعداد الهيدر
        if (tvHeaderTitle != null) {
            tvHeaderTitle.setText(t("كروت هوتسبوت"));
        }
        if (btnBack != null) {
            btnBack.setOnClickListener(v -> finish());
        }
        ActivationManager.setupHeaderStatus(this);


        // استرجاع بيانات الاتصال
        ip = getIntent().getStringExtra("ip");
        username = getIntent().getStringExtra("username");
        password = getIntent().getStringExtra("password");
        port = getIntent().getStringExtra("port");

        // زر إضافة بطاقة فقط
        btnAddSingleCard.setOnClickListener(v -> {
            Intent intent = new Intent(HotspotCardsActivity.this, AddHotspotUserActivity.class);
            intent.putExtra("ip", ip);
            intent.putExtra("username", username);
            intent.putExtra("password", password);
            intent.putExtra("port", port); // تمرير البورت
            startActivity(intent);
        });

        // تم تعديل هذا الجزء لربط زر "إضافة عدة بطائق" بـ Activity الجديد
                btnAddMultipleCards.setOnClickListener(v -> {
            Intent intent = new Intent(HotspotCardsActivity.this, GenerateCardsActivity.class);
            intent.putExtra("ip", ip);
            intent.putExtra("username", username);
            intent.putExtra("password", password);
            intent.putExtra("port", port);
            startActivity(intent);
        });
        
       // فتح شاشة استيراد الكروت
btnImportFromFile.setOnClickListener(v -> {
    Intent intent = new Intent(HotspotCardsActivity.this, ImportCardsActivity.class);
    intent.putExtra("ip", ip);
    intent.putExtra("username", username);
    intent.putExtra("password", password);
    intent.putExtra("port", port);
    startActivity(intent);
});


        // رسالة للأزرار تحت التطوير
       View.OnClickListener underDevelopment = v -> Toast.makeText(HotspotCardsActivity.this, t("هذه الميزة تحت التطوير حاليًا"), Toast.LENGTH_SHORT).show();
        
    }
}
