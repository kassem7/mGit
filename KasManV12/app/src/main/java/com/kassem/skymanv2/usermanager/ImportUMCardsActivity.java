package com.kassem.skymanv2.usermanager;

import static com.kassem.skymanv2.accounting.Tr.t;

import com.kassem.skymanv2.ActivationManager;
import com.kassem.skymanv2.accounting.Billing;
import com.kassem.skymanv2.accounting.Session;

import com.kassem.skymanv2.R;
import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.TextUtils;
import android.widget.Button;
import android.widget.Toast;
import android.widget.TextView;
import android.widget.ImageView;
import android.view.View;

import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.List;

import me.legrange.mikrotik.ApiConnection;
import com.kassem.skymanv2.RouterSockets;

public class ImportUMCardsActivity extends com.kassem.skymanv2.Screen {

    private String mikrotikIp, mikrotikUsername, mikrotikPassword, mikrotikPort;
    private Button btnImportCsv, btnUploadCards;
    private RecyclerView recyclerPreview;

    private List<CardDataUm> importedCards = new ArrayList<>();
    private CardPreviewUmAdapter adapter;
    private ImageView btnBack;
    private TextView tvHeaderTitle;
    private static final int PICK_FILE_REQUEST = 1;
    private ApiConnection connection;
    private String rootPath = "/tool/user-manager"; // الافتراضي لنسخة v6

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_import_um_cards); 

        // استلام بيانات الاتصال من الشاشة السابقة
        mikrotikIp = getIntent().getStringExtra("ip");
        mikrotikUsername = getIntent().getStringExtra("username");
        mikrotikPassword = getIntent().getStringExtra("password");
        mikrotikPort = getIntent().getStringExtra("port");

        // ربط عناصر الواجهة
        btnImportCsv = findViewById(R.id.btnImportCsv);
        btnUploadCards = findViewById(R.id.btnUploadCards);
        recyclerPreview = findViewById(R.id.recyclerPreview);
        
        //الهيدر 
        
btnBack = findViewById(R.id.btnBack);
        tvHeaderTitle = findViewById(R.id.tvHeaderTitle);
            if (tvHeaderTitle != null)
        tvHeaderTitle.setText(t("استيراد كروت"));
        // زر الرجوع
        if (btnBack != null) 
            btnBack.setOnClickListener(v -> finish());
        

        // --- إضافة حالة التفعيل (الكود الجديد) ---
        
    // إضافة سطر التفعيل المختصر هنا
    ActivationManager.setupHeaderStatus(this);
    
        // إعداد القائمة العارضة للكروت
        recyclerPreview.setLayoutManager(new LinearLayoutManager(this));
        adapter = new CardPreviewUmAdapter(importedCards);
        recyclerPreview.setAdapter(adapter);

        // أحداث الأزرار
        btnImportCsv.setOnClickListener(v -> openFilePicker());
        
        btnUploadCards.setOnClickListener(v -> {
            if (importedCards.isEmpty()) {
                Toast.makeText(this, t("⚠️ لا توجد كروت للاستيراد، اختر ملفاً أولاً"), Toast.LENGTH_SHORT).show();
                return;
            }
            if (Session.on()) {
                Billing.create(this, "um", mikrotikIp, mikrotikPort, importedCards.size(), "",
                        t -> new Thread(() -> processUpload(t)).start());
            } else new Thread(() -> processUpload(null)).start();
        });
    }

    private void openFilePicker() {
        Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
        intent.setType("*/*"); // يدعم اختيار أي ملف ليتم فلترته لاحقاً
        startActivityForResult(Intent.createChooser(intent, t("اختر ملف الكروت (CSV)")), PICK_FILE_REQUEST);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == PICK_FILE_REQUEST && resultCode == Activity.RESULT_OK && data != null) {
            Uri uri = data.getData();
            if (uri != null) {
                readCsvFile(uri);
            }
        }
    }

    private void readCsvFile(Uri uri) {
        try {
            importedCards.clear();
            InputStream inputStream = getContentResolver().openInputStream(uri);
            BufferedReader reader = new BufferedReader(new InputStreamReader(inputStream));

            String line;
            while ((line = reader.readLine()) != null) {
                if (importedCards.isEmpty()) line = line.replace("\uFEFF", ""); // علامة يضيفها إكسل أول الملف
                if (line.trim().isEmpty() || importedCards.isEmpty() && (line.toLowerCase(java.util.Locale.ROOT).startsWith("username") || line.startsWith("اسم"))) continue;
                String[] parts = line.split(",");
                if (parts.length >= 2) {
                    String user = parts[0].trim();
                    String pass = parts[1].trim();
                    String validity = (parts.length > 2) ? parts[2].trim() : "";
                    String limit = (parts.length > 3) ? parts[3].trim() : "";
                    // البروفايل غالباً في العمود الثامن (Index 7) بناءً على تصميمك
                    String profile = (parts.length > 7) ? parts[7].trim() : "";
                    
                    importedCards.add(new CardDataUm(user, pass, validity, limit, "", "", "", profile));
                }
            }
            reader.close();
            onScreen(() -> {
                adapter.notifyDataSetChanged();
                Toast.makeText(this, t("✅ تم تحميل {0} كرت للمعاينة", importedCards.size()), Toast.LENGTH_SHORT).show();
            });
        } catch (Exception e) {
            runOnUiThread(() -> Toast.makeText(this, t("❌ خطأ أثناء قراءة الملف: {0}", e.getMessage()), Toast.LENGTH_LONG).show());
        }
    }

    private void processUpload(Billing.Ticket ticket) {
        int successCount = 0;
        try {
            int port = TextUtils.isEmpty(mikrotikPort) ? 8728 : Integer.parseInt(mikrotikPort);
            connection = RouterSockets.connect(mikrotikIp, port);
            connection.login(mikrotikUsername, mikrotikPassword);

            // فحص إصدار الميكروتك (v6 أم v7) لتحديد المسار الصحيح
          // تغيير فحص المسار (v6 أو v7)
try {
    // نحاول تنفيذ أمر طباعة بسيط جداً بدون باراميترات إضافية
    connection.execute("/user-manager/profile/print"); 
    rootPath = "/user-manager"; // إذا نجح فهو إصدار 7
} catch (Exception e) {
    rootPath = "/tool/user-manager"; // إذا فشل فهو إصدار 6
}

            for (CardDataUm card : importedCards) {
                try {
                    // حجم الكرت ومدته يأتيان من البروفايل في اليوزر منجر، فلا نرفع كرتاً بلا بروفايل
                    if (TextUtils.isEmpty(card.getProfile())) continue;
                    com.kassem.skymanv2.accounting.RouterOps.addUm(connection, !rootPath.contains("tool"), card.getUsername(),
                            card.getPassword(), "", card.getProfile());
                    successCount++;
                } catch (Exception e) {
                    // تجاهل الخطأ للكرت الفردي (مثل كرت موجود مسبقاً) واكمال البقية، إلا إن انقطع الراوتر
                    if (!com.kassem.skymanv2.accounting.RouterOps.rejected(e) && !(e instanceof IllegalArgumentException)) break;
                }
            }

            RouterSockets.close(connection);
            int finalSuccessCount = successCount;
            onScreen(() -> {
                Toast.makeText(this, t("تم الانتهاء. رُفع {0} من {1} كرت", finalSuccessCount, importedCards.size()), Toast.LENGTH_LONG).show();
                finish();
            });

        } catch (Exception e) {
            runOnUiThread(() -> Toast.makeText(this, t("❌ فشل الاتصال بالسيرفر: {0}", e.getMessage()), Toast.LENGTH_LONG).show());
        } finally {
            if (ticket != null) ticket.done(successCount, successCount < importedCards.size() ? t("رُفع {0} من {1}", successCount, importedCards.size()) : "");
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        try { if (connection != null && connection.isConnected()) connection.close(); } catch (Exception ignored) {}
    }
}
