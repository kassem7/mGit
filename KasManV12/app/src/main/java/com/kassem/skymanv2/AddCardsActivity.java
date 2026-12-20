package com.kassem.skymanv2;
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

import javax.net.SocketFactory;

import me.legrange.mikrotik.ApiConnection;
import me.legrange.mikrotik.MikrotikApiException;

public class AddCardsActivity extends AppCompatActivity {

    private String ip, username, password, port;
    private ApiConnection connection;

    // استبدال Buttons بـ LinearLayouts
    private LinearLayout btnAddHotCards, btnLogout, btnCardsAdd, btnPrintCards, btnAddUsermanager, btnAddPPP;
    private ImageView btnBack;
    private TextView tvHeaderTitle, tvStatusConnected;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_add_cards);
        
       

        // ربط عناصر الواجهة
        
        tvStatusConnected = findViewById(R.id.tvStatusConnected);

        btnAddUsermanager = findViewById(R.id.btnAddUsermanager);
        btnLogout = findViewById(R.id.btnLogout);
        btnAddHotCards = findViewById(R.id.btnAddHotCards);
        btnAddPPP = findViewById(R.id.btnAddPPP);
        btnCardsAdd = findViewById(R.id.btnCardsAdd);
       btnPrintCards = findViewById(R.id.btnPrintCards);
       // btnHotspotCards = findViewById(R.id.btnHotspotCards);

       
        // عنوان الهيدر
       btnBack = findViewById(R.id.btnBack);
        tvHeaderTitle = findViewById(R.id.tvHeaderTitle);
            if (tvHeaderTitle != null)
        tvHeaderTitle.setText("إضافة الكروت");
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
            Toast.makeText(this, "بيانات الشبكة ناقصة أو غير موجودة. الرجاء إضافة شبكة صحيحة.", Toast.LENGTH_LONG).show();
            if (btnAddUsermanager != null) {
                btnAddUsermanager.setEnabled(false);
            }
            return;
        }

        // الاتصال بالميكروتك
        connectToMikrotik(ip, username, password, port);
        
       
        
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

        

        // زر اضافة مستخدم PPP
       if (btnAddPPP != null) {
    btnAddPPP.setOnClickListener(v -> 
        Toast.makeText(AddCardsActivity.this, "هذه الميزة تحت التطوير حاليًا", Toast.LENGTH_SHORT).show()
    );
}

        
        /*if (btnAddPPP != null) {
            btnAddPPP.setOnClickListener(v -> {
                Intent intent = new Intent(AddCardsActivity.this, AddUMCards.class);
                addConnectionExtras(intent);
                startActivity(intent);
            });
        }*/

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
                    Toast.makeText(AddCardsActivity.this, "تم الاتصال بالميكروتك بنجاح ✅", Toast.LENGTH_SHORT).show();
                    if (tvStatusConnected != null) {
                        tvStatusConnected.setVisibility(TextView.VISIBLE);
                    }
                });

            } catch (MikrotikApiException e) {
                runOnUiThread(() ->
                        Toast.makeText(AddCardsActivity.this, "فشل الاتصال: " + e.getMessage(), Toast.LENGTH_LONG).show()
                );
            } catch (Exception e) {
                runOnUiThread(() ->
                        Toast.makeText(AddCardsActivity.this, "خطأ أثناء الاتصال: " + e.getMessage(), Toast.LENGTH_LONG).show()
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
                        Toast.makeText(AddCardsActivity.this, "تم إنشاء النسخة الاحتياطية بنجاح: " + name, Toast.LENGTH_LONG).show()
                );

            } catch (Exception e) {
                runOnUiThread(() ->
                        Toast.makeText(AddCardsActivity.this, "فشل إنشاء النسخة الاحتياطية: " + e.getMessage(), Toast.LENGTH_LONG).show()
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

        Intent intent = new Intent(AddCardsActivity.this, DashboardActivity.class);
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
