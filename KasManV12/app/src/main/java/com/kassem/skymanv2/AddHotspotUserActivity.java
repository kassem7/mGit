package com.kassem.skymanv2;

import static com.kassem.skymanv2.accounting.Tr.t;

import com.kassem.skymanv2.accounting.Billing;
import com.kassem.skymanv2.accounting.Session;

import android.os.Bundle;
import android.text.TextUtils;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import me.legrange.mikrotik.ApiConnection;
import me.legrange.mikrotik.MikrotikApiException;
import com.kassem.skymanv2.RouterSockets;

public class AddHotspotUserActivity extends Screen {

    private String ip, username, password, port;
    private ApiConnection connection;
    private ImageView btnBack;
    private TextView tvHeaderTitle;
    private EditText etNewUserName, etNewUserPassword, etNewUserLimit, etNewUserComment, etNewUserDays;
    private Spinner spNewUserProfile, spNewUserUnit;
    private Button btnAddNewUser;

    private List<String> profileNames = new ArrayList<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_add_hotspot_user);

        // ربط عناصر الواجهة
        
        etNewUserName = findViewById(R.id.etNewUserName);
        etNewUserPassword = findViewById(R.id.etNewUserPassword);
        spNewUserProfile = findViewById(R.id.spNewUserProfile);
        etNewUserDays = findViewById(R.id.etNewUserDays);
        etNewUserLimit = findViewById(R.id.etNewUserLimit);
        spNewUserUnit = findViewById(R.id.spNewUserUnit);
        etNewUserComment = findViewById(R.id.etNewUserComment);
        btnAddNewUser = findViewById(R.id.btnAddNewUser);

        // إعداد الهيدر
       btnBack = findViewById(R.id.btnBack);
        tvHeaderTitle = findViewById(R.id.tvHeaderTitle);
        if (tvHeaderTitle != null) 
            tvHeaderTitle.setText(t("إضافة مستخدم جديد"));
        
        if (btnBack != null) 
            btnBack.setOnClickListener(v -> finish());
        
            // إضافة سطر التفعيل المختصر هنا
    ActivationManager.setupHeaderStatus(this);

        // إعداد Spinner لوحدات الحجم (GB, MB)
        ArrayAdapter<String> unitAdapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, new String[]{"GB", "MB"});
        unitAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spNewUserUnit.setAdapter(unitAdapter);

        // استرجاع بيانات الاتصال
        ip = getIntent().getStringExtra("ip");
        username = getIntent().getStringExtra("username");
        password = getIntent().getStringExtra("password");
        port = getIntent().getStringExtra("port");

        // محاولة الاتصال وجلب البروفايلات
        connectAndGetProfiles();

        // زر الإضافة
        btnAddNewUser.setOnClickListener(v -> addNewHotspotUser());
    }

    private void connectAndGetProfiles() {
        new Thread(() -> {
            try {
                int portNumber = TextUtils.isEmpty(port) ? 8728 : Integer.parseInt(port);
                connection = RouterSockets.connect(ip, portNumber);
                connection.login(username, password);

                List<Map<String, String>> profiles = connection.execute("/ip/hotspot/user/profile/print");
                profileNames.clear();
                for (Map<String, String> profile : profiles) {
                    profileNames.add(profile.get("name"));
                }

                onScreen(() -> {
                    ArrayAdapter<String> profileAdapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, profileNames);
                    profileAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
                    spNewUserProfile.setAdapter(profileAdapter);
                    Toast.makeText(this, t("تم جلب البروفايلات بنجاح"), Toast.LENGTH_SHORT).show();
                });

            } catch (MikrotikApiException e) {
                e.printStackTrace();
                runOnUiThread(() -> Toast.makeText(this, t("فشل الاتصال: {0}", e.getMessage()), Toast.LENGTH_LONG).show());
            } catch (Exception e) {
                e.printStackTrace();
                runOnUiThread(() -> Toast.makeText(this, t("خطأ أثناء الاتصال: {0}", e.getMessage()), Toast.LENGTH_LONG).show());
            }
        }).start();
    }

    private void addNewHotspotUser() {
        String name = etNewUserName.getText().toString().trim();
        String pass = etNewUserPassword.getText().toString().trim();
        String profile = (String) spNewUserProfile.getSelectedItem();
        String daysStr = etNewUserDays.getText().toString().trim();
        String limitStr = etNewUserLimit.getText().toString().trim();
        String unit = (String) spNewUserUnit.getSelectedItem();
        String comment = etNewUserComment.getText().toString().trim();

        if (TextUtils.isEmpty(name) || TextUtils.isEmpty(profile)) {
            Toast.makeText(this, t("يرجى تعبئة الحقول الأساسية (اسم المستخدم والبروفايل)"), Toast.LENGTH_SHORT).show();
            return;
        }

        final long limitBytes;
        if (!TextUtils.isEmpty(limitStr)) {
            try {
                double amount = Double.parseDouble(limitStr);
                if ("GB".equalsIgnoreCase(unit)) {
                    limitBytes = (long) (amount * 1024L * 1024L * 1024L);
                } else {
                    limitBytes = (long) (amount * 1024L * 1024L);
                }
            } catch (NumberFormatException e) {
                Toast.makeText(this, t("قيمة الحجم غير صحيحة"), Toast.LENGTH_SHORT).show();
                return;
            }
        } else {
            limitBytes = 0;
        }

        final String limitUptime;
        if (!TextUtils.isEmpty(daysStr)) {
            try {
                int days = Integer.parseInt(daysStr);
                limitUptime = days + "d";
            } catch (NumberFormatException e) {
                Toast.makeText(this, t("قيمة الأيام غير صحيحة"), Toast.LENGTH_SHORT).show();
                return;
            }
        } else {
            limitUptime = null;
        }

        if (Session.on()) {
            if (!Billing.validCard(this, name)) return;
            Billing.create(this, "hotspot", ip, port, 1, name, t -> sendNewHotspotUser(name, pass,
                    t.hotspotProfile().isEmpty() ? profile : t.hotspotProfile(), t.bytes(),
                    t.days() > 0 ? t.days() + "d" : limitUptime, comment, t));
        } else sendNewHotspotUser(name, pass, profile, limitBytes, limitUptime, comment, null);
    }

    private void sendNewHotspotUser(String name, String pass, String profile, long limitBytes, String limitUptime,
                                    String comment, Billing.Ticket ticket) {
        new Thread(() -> {
            boolean connected = false;
            try {
                if (connection == null || !connection.isConnected()) {
                    int portNumber = TextUtils.isEmpty(port) ? 8728 : Integer.parseInt(port);
                    connection = RouterSockets.connect(ip, portNumber);
                    connection.login(username, password);
                }

                StringBuilder command = new StringBuilder("/ip/hotspot/user/add");
                command.append(" name=").append(ArchiveRouter.quote(name));
                
                if (!TextUtils.isEmpty(pass)) {
                    command.append(" password=").append(ArchiveRouter.quote(pass));
                }
                
                command.append(" profile=").append(ArchiveRouter.quote(profile));
                if (limitBytes > 0) {
                    command.append(" limit-bytes-total=").append(limitBytes);
                }
                if (limitUptime != null) {
                    command.append(" limit-uptime=").append(limitUptime);
                }
                if (!TextUtils.isEmpty(comment)) {
                    command.append(" comment=").append(ArchiveRouter.quote(comment));
                }

                connected = true;
                connection.execute(command.toString());
                if (ticket != null) ticket.done(1, "");

                onScreen(() -> {
                    Toast.makeText(AddHotspotUserActivity.this, t("تم إضافة المستخدم بنجاح: {0}", name), Toast.LENGTH_LONG).show();
                    finish();
                });

            } catch (Exception e) {
                e.printStackTrace();
                if (ticket != null) ticket.failed(e, connected);
                runOnUiThread(() -> Toast.makeText(AddHotspotUserActivity.this, t("فشل في إضافة المستخدم: {0}", e.getMessage()), Toast.LENGTH_LONG).show());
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
