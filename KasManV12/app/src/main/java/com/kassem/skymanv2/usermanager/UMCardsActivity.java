package com.kassem.skymanv2.usermanager;

import static com.kassem.skymanv2.accounting.Tr.t;

import com.kassem.skymanv2.ActivationManager;
import com.kassem.skymanv2.R;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.LinearLayout;

import androidx.appcompat.app.AppCompatActivity;

public class UMCardsActivity extends AppCompatActivity {

    private String ip, username, password, port;
    private ImageView btnBack;
    private TextView tvHeaderTitle;
    private LinearLayout btnAddSingleCard;
    private LinearLayout btnAddMultipleCards;
    private LinearLayout btnImportFromFile;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_um_cards);

        // ربط عناصر الواجهة
        btnBack = findViewById(R.id.btnBack);
        tvHeaderTitle = findViewById(R.id.tvHeaderTitle);
        btnAddSingleCard = findViewById(R.id.btnAddSingleCard);
        btnAddMultipleCards = findViewById(R.id.btnAddMultipleCards);
        btnImportFromFile = findViewById(R.id.btnImportFromFile);

        // إعداد الهيدر
        tvHeaderTitle.setText(t("إضافة كروت - User Manager"));
        btnBack.setOnClickListener(v -> finish());
        ActivationManager.setupHeaderStatus(this);


        // استرجاع بيانات الاتصال
        ip = getIntent().getStringExtra("ip");
        username = getIntent().getStringExtra("username");
        password = getIntent().getStringExtra("password");
        port = getIntent().getStringExtra("port");

        // زر إضافة كرت واحد
        btnAddSingleCard.setOnClickListener(v -> {
            Intent intent = new Intent(UMCardsActivity.this, AddUMCards.class);
            intent.putExtra("ip", ip);
            intent.putExtra("username", username);
            intent.putExtra("password", password);
            intent.putExtra("port", port);
            startActivity(intent);
        });

        // زر إنشاء عدة كروت
        btnAddMultipleCards.setOnClickListener(v -> {
            Intent intent = new Intent(UMCardsActivity.this, GenerateUMCardsActivity.class);
            intent.putExtra("ip", ip);
            intent.putExtra("username", username);
            intent.putExtra("password", password);
            intent.putExtra("port", port);
            startActivity(intent);
        });

        // زر استيراد من ملف
        btnImportFromFile.setOnClickListener(v -> {
            Intent intent = new Intent(UMCardsActivity.this, ImportUMCardsActivity.class);
            intent.putExtra("ip", ip);
            intent.putExtra("username", username);
            intent.putExtra("password", password);
            intent.putExtra("port", port);
            startActivity(intent);
        });
    }
}
