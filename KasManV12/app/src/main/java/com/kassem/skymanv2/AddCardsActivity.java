package com.kassem.skymanv2;

import static com.kassem.skymanv2.accounting.Tr.t;

import com.kassem.skymanv2.usermanager.UMCardsActivity;
import com.kassem.skymanv2.R;
import android.app.AlertDialog;
import android.content.Intent;
import android.os.Bundle;
import android.text.TextUtils;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import android.view.View;

import androidx.appcompat.app.AppCompatActivity;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

import com.kassem.skymanv2.RouterSockets;

import me.legrange.mikrotik.ApiConnection;
import me.legrange.mikrotik.MikrotikApiException;

public class AddCardsActivity extends AppCompatActivity {

    private String ip, username, password, port;

    // استبدال Buttons بـ LinearLayouts
    private LinearLayout btnAddHotCards, btnAddUsermanager;
    private ImageView btnBack;
    private TextView tvHeaderTitle;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_add_cards);

        // ربط عناصر الواجهة

        btnAddUsermanager = findViewById(R.id.btnAddUsermanager);
        btnAddHotCards = findViewById(R.id.btnAddHotCards);
       // btnHotspotCards = findViewById(R.id.btnHotspotCards);

        // عنوان الهيدر
       btnBack = findViewById(R.id.btnBack);
        tvHeaderTitle = findViewById(R.id.tvHeaderTitle);
            if (tvHeaderTitle != null)
        tvHeaderTitle.setText(t("إضافة الكروت"));
        // زر الرجوع
        if (btnBack != null) 
            btnBack.setOnClickListener(v -> finish());

        // --- إضافة حالة التفعيل (الكود الجديد) ---
        
    // إضافة سطر التفعيل المختصر هنا
    ActivationManager.setupHeaderStatus(this);

        // استلام بيانات الاتصال
        ip = getIntent().getStringExtra("ip");
        username = getIntent().getStringExtra("username");
        password = getIntent().getStringExtra("password");
        port = getIntent().getStringExtra("port");

        // التحقق من صحة البيانات
        if (TextUtils.isEmpty(ip) || TextUtils.isEmpty(username) || TextUtils.isEmpty(password)) {
            Toast.makeText(this, t("بيانات الشبكة ناقصة أو غير موجودة. الرجاء إضافة شبكة صحيحة."), Toast.LENGTH_LONG).show();
            if (btnAddUsermanager != null) {
                btnAddUsermanager.setEnabled(false);
            }
            return;
        }

        //زر اضافة كروت يوزر منجر
        if (btnAddUsermanager != null) {
            btnAddUsermanager.setOnClickListener(v -> {
                Intent intent = new Intent(AddCardsActivity.this, UMCardsActivity.class);
                addConnectionExtras(intent);
                startActivity(intent);
            });
        }

        // زر اضافة كروت هوتسبوت
        if (btnAddHotCards != null) {
            btnAddHotCards.setOnClickListener(v -> {
                Intent intent = new Intent(AddCardsActivity.this, HotspotCardsActivity.class);
                addConnectionExtras(intent);
                startActivity(intent);
            });
        }

    }

    /** دالة مساعدة لإضافة بيانات الاتصال لكل Intent **/
    private void addConnectionExtras(Intent intent) {
        intent.putExtra("ip", ip);
        intent.putExtra("username", username);
        intent.putExtra("password", password);
        intent.putExtra("port", port);
    }
}
