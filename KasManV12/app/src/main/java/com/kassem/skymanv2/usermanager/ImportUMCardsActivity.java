package com.kassem.skymanv2.usermanager;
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
import javax.net.SocketFactory;

public class ImportUMCardsActivity extends AppCompatActivity {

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
        setContentView(R.layout.activity_usermanager); 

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
        tvHeaderTitle.setText("استيراد كروت");
        // زر الرجوع
        if (btnBack != null) 
            btnBack.setOnClickListener(v -> finish());
        

        // --- إضافة حالة التفعيل (الكود الجديد) ---
        
    // إضافة سطر التفعيل المختصر هنا
    ActivationUmManager.setupHeaderStatus(this);
    
        // إعداد القائمة العارضة للكروت
        recyclerPreview.setLayoutManager(new LinearLayoutManager(this));
        adapter = new CardPreviewUmAdapter(importedCards);
        recyclerPreview.setAdapter(adapter);

        // أحداث الأزرار
        btnImportCsv.setOnClickListener(v -> openFilePicker());
        
        btnUploadCards.setOnClickListener(v -> {
            if (importedCards.isEmpty()) {
                Toast.makeText(this, "⚠️ لا توجد كروت للاستيراد، اختر ملفاً أولاً", Toast.LENGTH_SHORT).show();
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
        startActivityForResult(Intent.createChooser(intent, "اختر ملف الكروت (CSV)"), PICK_FILE_REQUEST);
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
                if (line.trim().isEmpty()) continue;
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
            runOnUiThread(() -> {
                adapter.notifyDataSetChanged();
                Toast.makeText(this, "✅ تم تحميل " + importedCards.size() + " كرت للمعاينة", Toast.LENGTH_SHORT).show();
            });
        } catch (Exception e) {
            runOnUiThread(() -> Toast.makeText(this, "❌ خطأ أثناء قراءة الملف: " + e.getMessage(), Toast.LENGTH_LONG).show());
        }
    }

    private void processUpload(Billing.Ticket ticket) {
        int successCount = 0;
        try {
            int port = TextUtils.isEmpty(mikrotikPort) ? 8728 : Integer.parseInt(mikrotikPort);
            connection = ApiConnection.connect(SocketFactory.getDefault(), mikrotikIp, port, 10000);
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
                    // 1. أمر إضافة المستخدم
                    StringBuilder addCmd = new StringBuilder(rootPath + "/user/add");
                    if (rootPath.contains("tool")) {
                        addCmd.append("=username=").append(card.getUsername());
                        addCmd.append("=customer=").append(mikrotikUsername);
                    } else {
                        addCmd.append("=name=").append(card.getUsername());
                    }
                    addCmd.append("=password=").append(card.getPassword());
                    connection.execute(addCmd.toString());

                    // 2. أمر تفعيل البروفايل
                    if (!TextUtils.isEmpty(card.getProfile())) {
                        try {
                            if (rootPath.contains("tool")) {
                                connection.execute(rootPath + "/user/create-and-activate-profile=customer=" + mikrotikUsername + "=user=" + card.getUsername() + "=profile=" + card.getProfile());
                            } else {
                                connection.execute(rootPath + "/user/add-profile=numbers=" + card.getUsername() + "=profile=" + card.getProfile());
                            }
                        } catch (Exception ignored) {}
                    }

                    // 3. أمر إضافة القيود (حجم البيانات / وقت الصلاحية)
                    if (!TextUtils.isEmpty(card.getDataLimit()) || !TextUtils.isEmpty(card.getValidity())) {
                        StringBuilder setCmd = new StringBuilder(rootPath + "/user/set=numbers=" + card.getUsername());
                        
                        if (!TextUtils.isEmpty(card.getDataLimit())) {
                            long bytes = (long) (Double.parseDouble(card.getDataLimit()) * 1024 * 1024 * 1024);
                            String field = rootPath.contains("tool") ? "transfer-limit" : "limit-bytes-total";
                            setCmd.append("=").append(field).append("=").append(bytes);
                        }
                        
                        if (!TextUtils.isEmpty(card.getValidity())) {
                            String uptime = card.getValidity().contains("d") ? card.getValidity() : card.getValidity() + "d";
                            String field = rootPath.contains("tool") ? "uptime-limit" : "limit-uptime";
                            setCmd.append("=").append(field).append("=").append(uptime);
                        }
                        connection.execute(setCmd.toString());
                    }
                    successCount++;
                } catch (Exception e) {
                    // تجاهل الخطأ للكرت الفردي (مثل كرت موجود مسبقاً) واكمال البقية
                }
            }

            connection.close();
            int finalSuccessCount = successCount;
            runOnUiThread(() -> {
                Toast.makeText(this, "✅ تم الانتهاء. نجح رفع: " + finalSuccessCount + " كرت", Toast.LENGTH_LONG).show();
                finish();
            });

        } catch (Exception e) {
            runOnUiThread(() -> Toast.makeText(this, "❌ فشل الاتصال بالسيرفر: " + e.getMessage(), Toast.LENGTH_LONG).show());
        } finally {
            if (ticket != null) ticket.done(successCount, successCount < importedCards.size() ? "رُفع " + successCount + " من " + importedCards.size() : "");
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        try { if (connection != null && connection.isConnected()) connection.close(); } catch (Exception ignored) {}
    }
}
