package com.kassem.skymanv2.usermanager;
import com.kassem.skymanv2.accounting.Billing;
import com.kassem.skymanv2.accounting.Session;

import com.kassem.skymanv2.R;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.RadioGroup;
import android.widget.Spinner;
import android.widget.Toast;
import android.widget.TextView;

import android.widget.ImageView;
import androidx.appcompat.app.AppCompatActivity;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import me.legrange.mikrotik.ApiConnection;
import javax.net.SocketFactory;

public class AddUMCards extends AppCompatActivity {

    private String ip, username, password, port;
    private ImageView btnBack;
    private TextView tvHeaderTitle;
    private ApiConnection connection;
    private EditText etNewUserName, etNewUserPassword, etNewUserLimit, etNewUserComment, etNewUserDays;
    private Spinner spNewUserProfile, spNewUserUnit;
    private Button btnAddNewUser;
    private RadioGroup rgAccountType;

    private List<String> profileNames = new ArrayList<>();
    private List<Map<String, String>> fullProfilesList = new ArrayList<>();
    private List<Map<String, String>> allLimitations = new ArrayList<>();
    private List<Map<String, String>> profileToLimitLinks = new ArrayList<>();
    private boolean isVersion7 = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_add_umusers);

        // ربط العناصر
        etNewUserName = findViewById(R.id.etNewUserName);
        etNewUserPassword = findViewById(R.id.etNewUserPassword);
        spNewUserProfile = findViewById(R.id.spNewUserProfile);
        etNewUserDays = findViewById(R.id.etNewUserDays);
        etNewUserLimit = findViewById(R.id.etNewUserLimit);
        spNewUserUnit = findViewById(R.id.spNewUserUnit);
        etNewUserComment = findViewById(R.id.etNewUserComment);
        btnAddNewUser = findViewById(R.id.btnAddNewUser);
        rgAccountType = findViewById(R.id.rgAccountType);


        // عنوان الهيدر
    btnBack = findViewById(R.id.btnBack);
        tvHeaderTitle = findViewById(R.id.tvHeaderTitle);
       btnBack = findViewById(R.id.btnBack);
        tvHeaderTitle = findViewById(R.id.tvHeaderTitle);
            if (tvHeaderTitle != null)
        tvHeaderTitle.setText("إضافة كرت");
        // زر الرجوع
        if (btnBack != null) 
            btnBack.setOnClickListener(v -> finish());
        

        // --- إضافة حالة التفعيل (الكود الجديد) ---
        
    // إضافة سطر التفعيل المختصر هنا
    ActivationUmManager.setupHeaderStatus(this);
        // --- جعل الحقول للقراءة فقط كما طلبت ---
        etNewUserDays.setEnabled(false);
        etNewUserDays.setFocusable(false);
        etNewUserLimit.setEnabled(false);
        etNewUserLimit.setFocusable(false);
        spNewUserUnit.setEnabled(false); // الوحدة أيضاً للقراءة فقط

        ArrayAdapter<String> unitAdapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, new String[]{"GB", "MB"});
        spNewUserUnit.setAdapter(unitAdapter);

        ip = getIntent().getStringExtra("ip");
        username = getIntent().getStringExtra("username");
        password = getIntent().getStringExtra("password");
        port = getIntent().getStringExtra("port");

        rgAccountType.setOnCheckedChangeListener((group, checkedId) -> {
            etNewUserPassword.setVisibility(checkedId == R.id.rbUserOnly || checkedId == R.id.rbUserSamePass ? View.GONE : View.VISIBLE);
        });

        connectAndGetProfiles();
        btnAddNewUser.setOnClickListener(v -> addNewUMUser());
    }

    private void connectAndGetProfiles() {
        new Thread(() -> {
            try {
                int portNumber = TextUtils.isEmpty(port) ? 8728 : Integer.parseInt(port);
                connection = ApiConnection.connect(SocketFactory.getDefault(), ip, portNumber, 10000);
                connection.login(username, password);

                try {
                    // جلب بيانات v7
                    fullProfilesList = connection.execute("/user-manager/profile/print");
                    allLimitations = connection.execute("/user-manager/limitation/print");
                    profileToLimitLinks = connection.execute("/user-manager/profile-limitation/print");
                    isVersion7 = true;
                } catch (Exception e) {
                    // جلب بيانات v6
                    fullProfilesList = connection.execute("/tool/user-manager/profile/print");
                    allLimitations = connection.execute("/tool/user-manager/limitation/print");
                    profileToLimitLinks = connection.execute("/tool/user-manager/profile-limitation/print");
                    isVersion7 = false;
                }

                runOnUiThread(() -> {
                    profileNames.clear();
                    for (Map<String, String> p : fullProfilesList) {
                        if (p.get("name") != null) profileNames.add(p.get("name"));
                    }
                    ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, profileNames);
                    spNewUserProfile.setAdapter(adapter);
                    setupAutoFillListener();
                });
            } catch (Exception e) {
                runOnUiThread(() -> Toast.makeText(this, "خطأ اتصال: " + e.getMessage(), Toast.LENGTH_SHORT).show());
            }
        }).start();
    }

    private void setupAutoFillListener() {
    spNewUserProfile.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
        @Override
        public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
            if (profileNames == null || profileNames.isEmpty() || profileToLimitLinks == null || profileToLimitLinks.isEmpty()) {
                return;
            }

            String selectedProfile = profileNames.get(position);
            String linkedLimitName = null;

            for (Map<String, String> link : profileToLimitLinks) {
                if (selectedProfile.equals(link.get("profile"))) {
                    linkedLimitName = link.get("limitation");
                    break;
                }
            }

            if (linkedLimitName == null) {
                etNewUserDays.setText("0");
                etNewUserLimit.setText("0");
                return;
            }

            for (Map<String, String> limit : allLimitations) {
                if (linkedLimitName.equals(limit.get("name"))) {

                    // --- تحويل المدة إلى أيام فقط (حتى لو كانت بالأسابيع w) ---
                    String uptime = limit.get("session-limit"); 
                    if (uptime == null) uptime = limit.get("limit-uptime");
                    if (uptime == null) uptime = limit.get("uptime-limit");

                    if (uptime != null && !uptime.isEmpty()) {
                        int totalDays = 0;
                        try {
                            // إذا كان النص يحتوي على أسابيع (مثلاً 4w2d)
                            if (uptime.contains("w")) {
                                String[] parts = uptime.split("w");
                                int weeks = Integer.parseInt(parts[0].replaceAll("[^0-9]", ""));
                                totalDays += weeks * 7; // تحويل الأسابيع لأيام
                                
                                // إذا كان هناك أيام متبقية بعد حرف w
                                if (parts.length > 1 && parts[1].contains("d")) {
                                    totalDays += Integer.parseInt(parts[1].split("d")[0].replaceAll("[^0-9]", ""));
                                }
                            } 
                            // إذا كان يحتوي على أيام مباشرة (مثلاً 30d)
                            else if (uptime.contains("d")) {
                                totalDays = Integer.parseInt(uptime.split("d")[0].trim().replaceAll("[^0-9]", ""));
                            } 
                            else {
                                // إذا كان مجرد رقم
                                totalDays = Integer.parseInt(uptime.replaceAll("[^0-9]", ""));
                            }
                        } catch (Exception e) {
                            totalDays = 0;
                        }
                        etNewUserDays.setText(String.valueOf(totalDays));
                    } else {
                        etNewUserDays.setText("0");
                    }

                    // --- معالجة الجيجا بايت (نفس الكود الناجح السابق) ---
                    String transfer = limit.get("transfer-limit");
                    if (transfer == null) transfer = limit.get("limit-bytes-total");

                    if (transfer != null && !transfer.isEmpty()) {
                        try {
                            long rawValue = Long.parseLong(transfer.replaceAll("[^0-9]", ""));
                            if (transfer.toLowerCase().contains("k")) {
                                rawValue = rawValue * 1024;
                            }
                            double gbValue = (double) rawValue / (1024.0 * 1024.0 * 1024.0);
                            if (gbValue > 0) {
                                etNewUserLimit.setText(String.format("%.0f", gbValue));
                                spNewUserUnit.setSelection(0);
                            } else {
                                etNewUserLimit.setText("0");
                            }
                        } catch (Exception e) {
                            etNewUserLimit.setText("0");
                        }
                    } else {
                        etNewUserLimit.setText("0");
                    }
                    break;
                }
            }
        }
        @Override public void onNothingSelected(AdapterView<?> parent) {}
    });
}



    private void addNewUMUser() {
        String name = etNewUserName.getText().toString().trim();
        int checkedId = rgAccountType.getCheckedRadioButtonId();
        String pass = (checkedId == R.id.rbUserOnly) ? "" : (checkedId == R.id.rbUserSamePass) ? name : etNewUserPassword.getText().toString().trim();

        if (TextUtils.isEmpty(name)) {
            Toast.makeText(this, "أدخل الاسم", Toast.LENGTH_SHORT).show();
            return;
        }

        String comment = etNewUserComment.getText().toString().trim();
        if (Session.on()) {
            if (!Billing.validCard(this, name)) return;
            Billing.create(this, "um", ip, port, 1, name, t -> sendNewUMUser(name, pass, t.umProfile(), comment, t));
        } else if (spNewUserProfile.getSelectedItem() != null) {
            sendNewUMUser(name, pass, spNewUserProfile.getSelectedItem().toString(), comment, null);
        }
    }

    private void sendNewUMUser(String name, String pass, String profile, String comment, Billing.Ticket ticket) {
        new Thread(() -> {
            boolean connected = false;
            try {
                if (connection == null || !connection.isConnected()) throw new Exception("غير متصل بالراوتر");
                connected = true;

                // استخدام أسلوب المولد الناجح (علامات التنصيص)
                if (isVersion7) {
                    String cmd = "/user-manager/user/add name=\"" + name + "\" password=\"" + pass + "\" comment=\"" + comment + "\"";
                    connection.execute(cmd);
                    connection.execute("/user-manager/user-profile/add user=\"" + name + "\" profile=\"" + profile + "\"");
                } else {
                    String cmd = "/tool/user-manager/user/add username=\"" + name + "\" password=\"" + pass + "\" customer=\"" + username + "\" comment=\"" + comment + "\"";
                    connection.execute(cmd);
                    connection.execute("/tool/user-manager/user/create-and-activate-profile customer=\"" + username + "\" user=\"" + name + "\" profile=\"" + profile + "\"");
                }

                if (ticket != null) ticket.done(1, "");

                runOnUiThread(() -> {
                    Toast.makeText(this, "تمت الإضافة بنجاح", Toast.LENGTH_SHORT).show();
                    finish();
                });
            } catch (Exception e) {
                final String em = e.getMessage();
                if (ticket != null) ticket.failed(e, connected);
                runOnUiThread(() -> Toast.makeText(this, "فشل: " + em, Toast.LENGTH_LONG).show());
            }
        }).start();
    }
}
