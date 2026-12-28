package com.kassem.skymanv2;

import static com.kassem.skymanv2.accounting.Tr.t;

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

import com.kassem.skymanv2.RouterSockets;

import me.legrange.mikrotik.ApiConnection;
import me.legrange.mikrotik.MikrotikApiException;

public class DashboardActivity extends Screen {

    private String ip, username, password, port;
    private ApiConnection connection;

    // استبدال Buttons بـ LinearLayouts
    private LinearLayout btnShowHotspotUsers, btnBackup, btnShowBackups, btnShowUsermanager, btnShowConnectedUsers, btnAddMainCards;
    private ImageView btnBack;
    private TextView tvHeaderTitle;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_dashboard);

        // ربط عناصر الواجهة
        btnBack = findViewById(R.id.btnBack);
        tvHeaderTitle = findViewById(R.id.tvHeaderTitle);

        btnShowHotspotUsers = findViewById(R.id.btnShowHotspotUsers);
        btnBackup = findViewById(R.id.btnBackup);
        btnShowBackups = findViewById(R.id.btnShowBackups);
        btnShowConnectedUsers = findViewById(R.id.btnShowConnectedUsers);
       btnShowUsermanager = findViewById(R.id.btnShowUsermanager);
       btnAddMainCards = findViewById(R.id.btnAddMainCards);
       // btnHotspotCards = findViewById(R.id.btnHotspotCards);

        // عنوان الهيدر
        if (tvHeaderTitle != null) {
            tvHeaderTitle.setText(getIntent().hasExtra("name") ? getIntent().getStringExtra("name") : t("لوحة التحكم"));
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
            Toast.makeText(this, t("بيانات الشبكة ناقصة أو غير موجودة. الرجاء إضافة شبكة صحيحة."), Toast.LENGTH_LONG).show();
            if (btnShowHotspotUsers != null) {
                btnShowHotspotUsers.setEnabled(false);
            }
            return;
        }

        // الاتصال بالميكروتك
        findViewById(R.id.routerCard).setOnClickListener(v -> refresh());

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

    }

    /** دالة مساعدة لإضافة بيانات الاتصال لكل Intent **/
    private void addConnectionExtras(Intent intent) {
        intent.putExtra("ip", ip);
        intent.putExtra("username", username);
        intent.putExtra("password", password);
        intent.putExtra("port", port);
    }

    @Override protected void onResume() {
        super.onResume();
        if (!TextUtils.isEmpty(ip)) refresh();
    }

    private void refresh() {
        TextView online = findViewById(R.id.routerOnline), info = findViewById(R.id.routerInfo);
        Routers.pulse(this, ip, port, username, password, p -> {
            online.setText(p.error == null ? String.valueOf(p.online) : t("غير متصل"));
            info.setText(p.error == null ? t("{0}\n{1}، RouterOS {2}", p.line(), p.board, p.version) : t("{0}\nاضغط للمحاولة مرة أخرى", p.error));
        });
    }

    /** نافذة إنشاء النسخة الاحتياطية **/
    private void showBackupDialog() {
        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle(t("إنشاء نسخة احتياطية"));

        final EditText input = new EditText(this);
        String defaultName = "backup-" + new SimpleDateFormat("yyyy-MM-dd-HH-mm-ss", Locale.US).format(new Date());
        input.setText(defaultName);
        input.setHint(t("ادخل اسم الملف"));
        builder.setView(input);

        builder.setPositiveButton(t("إنشاء"), (dialog, which) -> {
            String backupName = input.getText().toString().trim();
            if (backupName.isEmpty()) backupName = defaultName;
            if (!backupName.toLowerCase().endsWith(".backup")) backupName += ".backup";
            performBackup(backupName);
        });

        builder.setNegativeButton(t("إلغاء"), (dialog, which) -> dialog.cancel());
        builder.show();
    }

    /** تنفيذ النسخ الاحتياطي **/
    private void performBackup(String name) {
        new Thread(() -> {
            try {
                if (connection == null || !connection.isConnected()) {
                    int portNumber = TextUtils.isEmpty(port) ? 8728 : Integer.parseInt(port);
                    connection = RouterSockets.connect(ip, portNumber);
                    connection.login(username, password);
                }

                String command = "/system/backup/save name=" + ArchiveRouter.quote(name);
                connection.execute(command);

                runOnUiThread(() ->
                        Toast.makeText(DashboardActivity.this, t("تم إنشاء النسخة الاحتياطية بنجاح: {0}", name), Toast.LENGTH_LONG).show()
                );

            } catch (Exception e) {
                runOnUiThread(() ->
                        Toast.makeText(DashboardActivity.this, t("فشل إنشاء النسخة الاحتياطية: {0}", e.getMessage()), Toast.LENGTH_LONG).show()
                );
            }
        }).start();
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