package com.kassem.skymanv2;

import static com.kassem.skymanv2.accounting.Tr.t;

import android.content.Context;
import android.os.Bundle;
import android.text.TextUtils;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Locale;

import me.legrange.mikrotik.ApiConnection;
import me.legrange.mikrotik.MikrotikApiException;
import com.kassem.skymanv2.RouterSockets;

public class BackupFilesActivity extends Screen {

    private String ip, username, password, port;
    private ApiConnection connection;
    private RecyclerView recyclerViewBackups;
    private List<BackupFile> backupFileList = new ArrayList<>();
    private BackupAdapter backupAdapter;
    private ImageView btnBack;
    private TextView tvHeaderTitle;
    private Button btnRefreshBackups;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_backup_files);

        // --- ربط عناصر الواجهة ---
        btnBack = findViewById(R.id.btnBack);
        tvHeaderTitle = findViewById(R.id.tvHeaderTitle);
        recyclerViewBackups = findViewById(R.id.recyclerViewBackups);
        btnRefreshBackups = findViewById(R.id.btnRefreshBackups);

        // إعداد الهيدر
        if (tvHeaderTitle != null) {
            tvHeaderTitle.setText(t("ملفات النسخ الاحتياطي"));
        }
        if (btnBack != null) {
            btnBack.setOnClickListener(v -> finish());
        }
        ActivationManager.setupHeaderStatus(this);

        // إعداد الـ RecyclerView
        recyclerViewBackups.setLayoutManager(new LinearLayoutManager(this));
        backupAdapter = new BackupAdapter(backupFileList);
        recyclerViewBackups.setAdapter(backupAdapter);

        // استرجاع بيانات الشبكة من الـ Intent
        ip = getIntent().getStringExtra("ip");
        username = getIntent().getStringExtra("username");
        password = getIntent().getStringExtra("password");
        port = getIntent().getStringExtra("port");
        
        // محاولة الاتصال بالميكروتك وجلب الملفات
        connectToMikrotikAndGetFiles();
        
        // زر تحديث القائمة
        if (btnRefreshBackups != null) {
            btnRefreshBackups.setOnClickListener(v -> getBackupFiles());
        }
    }
    
    private void connectToMikrotikAndGetFiles() {
        new Thread(() -> {
            try {
                int portNumber = TextUtils.isEmpty(port) ? 8728 : Integer.parseInt(port);
                connection = RouterSockets.connect(ip, portNumber);
                connection.login(username, password);

                onScreen(() -> {
                    Toast.makeText(BackupFilesActivity.this, t("تم الاتصال بالميكروتك"), Toast.LENGTH_SHORT).show();
                    getBackupFiles();
                });

            } catch (MikrotikApiException e) {
                e.printStackTrace();
                runOnUiThread(() ->
                        Toast.makeText(BackupFilesActivity.this, t("فشل الاتصال: {0}", e.getMessage()), Toast.LENGTH_LONG).show()
                );
            } catch (Exception e) {
                e.printStackTrace();
                runOnUiThread(() ->
                        Toast.makeText(BackupFilesActivity.this, t("خطأ أثناء الاتصال: {0}", e.getMessage()), Toast.LENGTH_LONG).show()
                );
            }
        }).start();
    }

    private void getBackupFiles() {
        new Thread(() -> {
            try {
                if (connection == null || !connection.isConnected()) {
                    int portNumber = TextUtils.isEmpty(port) ? 8728 : Integer.parseInt(port);
                    connection = RouterSockets.connect(ip, portNumber);
                    connection.login(username, password);
                }

                List<Map<String, String>> files = connection.execute("/file/print");
                List<BackupFile> tempList = new ArrayList<>();

                for (Map<String, String> file : files) {
                    String fileName = file.get("name");
                    if (fileName != null && fileName.toLowerCase().endsWith(".backup")) {
                        String fileSize = file.get("size");
                        String creationTime = file.get("creation-time");
                        tempList.add(new BackupFile(fileName, formatSize(fileSize), creationTime));
                    }
                }

                onScreen(() -> {
                    backupAdapter.updateData(tempList);
                    Toast.makeText(BackupFilesActivity.this, t("تم تحديث قائمة النسخ الاحتياطية"), Toast.LENGTH_SHORT).show();
                });

            } catch (Exception e) {
                e.printStackTrace();
                runOnUiThread(() ->
                        Toast.makeText(BackupFilesActivity.this, t("فشل في جلب قائمة الملفات: {0}", e.getMessage()), Toast.LENGTH_LONG).show()
                );
            }
        }).start();
    }
    
    // دالة مساعدة لتنسيق حجم الملف
    private String formatSize(String size) {
        try {
            long bytes = Long.parseLong(size);
            if (bytes < 1024) return bytes + " B";
            int exp = (int) (Math.log(bytes) / Math.log(1024));
            String pre = "KMGTPE".charAt(exp - 1) + "";
            return String.format(Locale.US, "%.2f %sB", bytes / Math.pow(1024, exp), pre);
        } catch (NumberFormatException | NullPointerException e) {
            return "N/A";
        }
    }


    @Override
    protected void onDestroy() {
        super.onDestroy();
        try {
            if (connection != null && connection.isConnected()) {
                connection.close();
            }
        } catch (Exception ignored) {}
    }
}
