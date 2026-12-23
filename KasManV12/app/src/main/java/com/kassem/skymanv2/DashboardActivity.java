package com.kassem.skymanv2;
import com.kassem.skymanv2.accounting.Session;
import com.kassem.skymanv2.usermanager.UserManagerActivity;

import android.app.AlertDialog;
import android.content.Intent;
import android.os.Bundle;
import android.text.TextUtils;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

import javax.net.SocketFactory;

import me.legrange.mikrotik.ApiConnection;
import me.legrange.mikrotik.MikrotikApiException;

public class DashboardActivity extends AppCompatActivity {

    private String ip, username, password, port;
    private ApiConnection connection;

    // استبدال Buttons بـ LinearLayouts
    private LinearLayout btnShowHotspotUsers, btnLogout, btnBackup, btnShowBackups, btnShowUsermanager, btnShowConnectedUsers, btnAddMainCards;
    private ImageView btnBack;
    private TextView tvHeaderTitle, tvStatusConnected;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_dashboard);

        // ربط عناصر الواجهة
        btnBack = findViewById(R.id.btnBack);
        tvHeaderTitle = findViewById(R.id.tvHeaderTitle);
        tvStatusConnected = findViewById(R.id.tvStatusConnected);

        btnShowHotspotUsers = findViewById(R.id.btnShowHotspotUsers);
        btnLogout = findViewById(R.id.btnLogout);
        btnBackup = findViewById(R.id.btnBackup);
        btnShowBackups = findViewById(R.id.btnShowBackups);
        btnShowConnectedUsers = findViewById(R.id.btnShowConnectedUsers);
       btnShowUsermanager = findViewById(R.id.btnShowUsermanager);
       btnAddMainCards = findViewById(R.id.btnAddMainCards);
       // btnHotspotCards = findViewById(R.id.btnHotspotCards);

        // عنوان الهيدر
        if (tvHeaderTitle != null) {
            tvHeaderTitle.setText("لوحة التحكم");
        }

        // زر الرجوع
        if (btnBack != null) {
            btnBack.setOnClickListener(v -> finish());
        }
        ActivationManager.setupHeaderStatus(this);
        if (Session.isDistributor()) {
            if (btnBackup != null) btnBackup.setVisibility(android.view.View.GONE);
            if (btnShowBackups != null) btnShowBackups.setVisibility(android.view.View.GONE);
        }

        // استلام بيانات الاتصال
        ip = getIntent().getStringExtra("ip");
        username = getIntent().getStringExtra("username");
        password = getIntent().getStringExtra("password");
        port = getIntent().getStringExtra("port");

        // التحقق من صحة البيانات
        if (TextUtils.isEmpty(ip) || TextUtils.isEmpty(username) || TextUtils.isEmpty(password)) {
            Toast.makeText(this, "بيانات الشبكة ناقصة أو غير موجودة. الرجاء إضافة شبكة صحيحة.", Toast.LENGTH_LONG).show();
            if (btnShowHotspotUsers != null) {
                btnShowHotspotUsers.setEnabled(false);
            }
            return;
        }

        // الاتصال بالميكروتك
        connectToMikrotik(ip, username, password, port);

        // زر عرض مستخدمي الهوتسبوت
        if (btnShowHotspotUsers != null) {
            btnShowHotspotUsers.setOnClickListener(v -> {
                Intent intent = new Intent(DashboardActivity.this, HotspotUsersActivity.class);
                addConnectionExtras(intent);
                startActivity(intent);
            });
        }
        
   // زر عىض مستخدمي اليوزر منجر
        if (btnShowUsermanager != null) {
            btnShowUsermanager.setOnClickListener(v -> {
                Intent intent = new Intent(DashboardActivity.this, UserManagerActivity.class);
                addConnectionExtras(intent);
                startActivity(intent);
            });
        }


        // زر عرض المستخدمين المتصلين حاليًا
        if (btnShowConnectedUsers != null) {
            btnShowConnectedUsers.setOnClickListener(v -> {
                Intent intent = new Intent(DashboardActivity.this, ConnectedUsersActivity.class);
                addConnectionExtras(intent);
                startActivity(intent);
            });
        }

        // زر إضافة الكروت
        if (btnAddMainCards != null) {
            btnAddMainCards.setOnClickListener(v -> {
                Intent intent = new Intent(DashboardActivity.this, AddCardsActivity.class);
                addConnectionExtras(intent);
                startActivity(intent);
            });
        }

        // زر النسخة الاحتياطية
        if (btnBackup != null) {
            btnBackup.setOnClickListener(v -> showBackupDialog());
        }

        // زر عرض النسخ الاحتياطية
        if (btnShowBackups != null) {
            btnShowBackups.setOnClickListener(v -> {
                Intent intent = new Intent(DashboardActivity.this, BackupFilesActivity.class);
                addConnectionExtras(intent);
                startActivity(intent);
            });
        }

        // زر تسجيل الخروج
        if (btnLogout != null) {
            btnLogout.setOnClickListener(v -> logout());
        }
    }

    /** دالة مساعدة لإضافة بيانات الاتصال لكل Intent **/
    private void addConnectionExtras(Intent intent) {
        intent.putExtra("ip", ip);
        intent.putExtra("username", username);
        intent.putExtra("password", password);
        intent.putExtra("port", port);
    }

    /** الاتصال بالميكروتك **/
    private void connectToMikrotik(String ip, String username, String password, String port) {
        new Thread(() -> {
            try {
                int portNumber = TextUtils.isEmpty(port) ? 8728 : Integer.parseInt(port);
                connection = ApiConnection.connect(SocketFactory.getDefault(), ip, portNumber, 10000);
                connection.login(username, password);

                runOnUiThread(() -> {
                    Toast.makeText(DashboardActivity.this, "تم الاتصال بالميكروتك بنجاح ✅", Toast.LENGTH_SHORT).show();
                    if (tvStatusConnected != null) {
                        tvStatusConnected.setVisibility(TextView.VISIBLE);
                    }
                });

            } catch (MikrotikApiException e) {
                runOnUiThread(() ->
                        Toast.makeText(DashboardActivity.this, "فشل الاتصال: " + e.getMessage(), Toast.LENGTH_LONG).show()
                );
            } catch (Exception e) {
                runOnUiThread(() ->
                        Toast.makeText(DashboardActivity.this, "خطأ أثناء الاتصال: " + e.getMessage(), Toast.LENGTH_LONG).show()
                );
            }
        }).start();
    }

    /** نافذة إنشاء النسخة الاحتياطية **/
    private void showBackupDialog() {
        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle("إنشاء نسخة احتياطية");

        final EditText input = new EditText(this);
        String defaultName = "backup-" + new SimpleDateFormat("yyyy-MM-dd-HH-mm-ss", Locale.getDefault()).format(new Date());
        input.setText(defaultName);
        input.setHint("ادخل اسم الملف");
        builder.setView(input);

        builder.setPositiveButton("إنشاء", (dialog, which) -> {
            String backupName = input.getText().toString().trim();
            if (backupName.isEmpty()) backupName = defaultName;
            if (!backupName.toLowerCase().endsWith(".backup")) backupName += ".backup";
            performBackup(backupName);
        });

        builder.setNegativeButton("إلغاء", (dialog, which) -> dialog.cancel());
        builder.show();
    }

    /** تنفيذ النسخ الاحتياطي **/
    private void performBackup(String name) {
        new Thread(() -> {
            try {
                if (connection == null || !connection.isConnected()) {
                    int portNumber = TextUtils.isEmpty(port) ? 8728 : Integer.parseInt(port);
                    connection = ApiConnection.connect(SocketFactory.getDefault(), ip, portNumber, 10000);
                    connection.login(username, password);
                }

                String command = "/system/backup/save name=" + name;
                connection.execute(command);

                runOnUiThread(() ->
                        Toast.makeText(DashboardActivity.this, "تم إنشاء النسخة الاحتياطية بنجاح: " + name, Toast.LENGTH_LONG).show()
                );

            } catch (Exception e) {
                runOnUiThread(() ->
                        Toast.makeText(DashboardActivity.this, "فشل إنشاء النسخة الاحتياطية: " + e.getMessage(), Toast.LENGTH_LONG).show()
                );
            }
        }).start();
    }

    /** تسجيل الخروج **/
    private void logout() {
        try {
            if (connection != null && connection.isConnected()) {
                connection.close();
            }
        } catch (Exception ignored) {}

        Intent intent = new Intent(DashboardActivity.this, SavedNetworksActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_NEW_TASK);
        startActivity(intent);
        finish();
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