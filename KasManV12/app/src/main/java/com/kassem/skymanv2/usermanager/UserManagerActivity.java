package com.kassem.skymanv2.usermanager;
import com.kassem.skymanv2.accounting.Billing;
import com.kassem.skymanv2.accounting.Session;

import com.kassem.skymanv2.R;
import android.text.TextUtils;
import android.app.AlertDialog;
import android.app.ProgressDialog;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.MenuItem;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.ImageView;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;


import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import me.legrange.mikrotik.ApiConnection;
import javax.net.SocketFactory;

public class UserManagerActivity extends AppCompatActivity {

    private String ip, username, password, port;
    private ApiConnection connection;
    private RecyclerView recyclerView;
    private UserManagerAdapter adapter;
    private List<UserManagerUser> userList = new ArrayList<>();
    private List<UserManagerUser> filteredList = new ArrayList<>();
    private EditText searchBox;
    private String currentFilter = "all";
    private TextView tvSelectedCount;
    private androidx.appcompat.widget.AppCompatButton btnSelectAll;
    private androidx.appcompat.widget.AppCompatButton btnDelete;
    private ImageView btnBack;
    private TextView tvHeaderTitle;
    
    private String rootPath = "/tool/user-manager"; 
    private ProgressDialog progressDialog;
    private boolean isVersion7 = false;
    
    private List<Map<String, String>> allLimitations = new ArrayList<>();
    private List<Map<String, String>> profileToLimitLinks = new ArrayList<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_usermanager);

        btnBack = findViewById(R.id.btnBack);
        tvHeaderTitle = findViewById(R.id.tvHeaderTitle);
      //اظهار حالة التفعيل 
          //ActivationUmManager.setupHeaderStatus(this);

        if (tvHeaderTitle != null) tvHeaderTitle.setText("إدارة مستخدمي يوزر منجر");
        if (btnBack != null) btnBack.setOnClickListener(v -> finish());
        ActivationUmManager.setupHeaderStatus(this);

        recyclerView = findViewById(R.id.recyclerViewUsers);
        searchBox = findViewById(R.id.searchBox);
        tvSelectedCount = findViewById(R.id.tvSelectedCount);
        btnSelectAll = findViewById(R.id.btnSelectAll);
        btnDelete = findViewById(R.id.btnDelete);

        androidx.appcompat.widget.AppCompatButton btnAll = findViewById(R.id.btnAll);
        androidx.appcompat.widget.AppCompatButton btnUsed = findViewById(R.id.btnUsed);
        androidx.appcompat.widget.AppCompatButton btnUnused = findViewById(R.id.btnUnused);
        androidx.appcompat.widget.AppCompatButton btnExpired = findViewById(R.id.btnExpired);

        recyclerView.setLayoutManager(new LinearLayoutManager(this));
        adapter = new UserManagerAdapter(filteredList,
                count -> tvSelectedCount.setText("عدد المحددة: " + count),
                user -> showItemPopupMenu(user)
        );
        recyclerView.setAdapter(adapter);

        btnSelectAll.setOnClickListener(v -> {
            boolean selectAll = adapter.getSelectedCount() < filteredList.size();
            adapter.selectAll(selectAll);
            btnSelectAll.setText(selectAll ? "إلغاء التحديد" : "تحديد الكل");
        });

        // الموزع يعبئ فقط؛ الحذف والتعديل للمدير
        if (Session.isDistributor()) {
            btnDelete.setVisibility(View.GONE);
            btnSelectAll.setVisibility(View.GONE);
        }

        btnDelete.setOnClickListener(v -> {
            List<UserManagerUser> toDelete = adapter.getSelectedUsers();
            if (toDelete.isEmpty()) {
                Toast.makeText(this, "لم تحدد أي كرت للحذف", Toast.LENGTH_SHORT).show();
                return;
            }
            new AlertDialog.Builder(this)
                    .setTitle("تأكيد حذف")
                    .setMessage("هل تريد حذف " + toDelete.size() + " كرت/كروت من اليوزر منجر؟")
                    .setNegativeButton("إلغاء", null)
                    .setPositiveButton("حذف", (dialog, which) -> performDeleteSelected(toDelete))
                    .show();
        });

        ip = getIntent().getStringExtra("ip");
        username = getIntent().getStringExtra("username");
        password = getIntent().getStringExtra("password");
        port = getIntent().getStringExtra("port");

        if (ip != null && username != null && password != null) {
            getUserManagerUsers();
        } else {
            Toast.makeText(this, "بيانات الاتصال غير متوفرة", Toast.LENGTH_SHORT).show();
        }

        searchBox.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { applyFilters(); }
            @Override public void afterTextChanged(android.text.Editable s) {}
        });

        btnAll.setOnClickListener(v -> { currentFilter = "all"; applyFilters(); });
        btnUsed.setOnClickListener(v -> { currentFilter = "used"; applyFilters(); });
        btnUnused.setOnClickListener(v -> { currentFilter = "unused"; applyFilters(); });
        btnExpired.setOnClickListener(v -> { currentFilter = "expired"; applyFilters(); });
    }

    // ... (الواردات والحقول تبقى كما هي) ...

 private void getUserManagerUsers() {
    if (progressDialog == null) {
        progressDialog = new ProgressDialog(this);
        progressDialog.setMessage("جاري تحديث البيانات بدقة...");
    }
    runOnUiThread(() -> progressDialog.show());

    new Thread(() -> {
        try {
            if (connection == null || !connection.isConnected()) {
                int portNumber = TextUtils.isEmpty(port) ? 8728 : Integer.parseInt(port);
                connection = ApiConnection.connect(SocketFactory.getDefault(), ip, portNumber, 10000);
                connection.login(username, password);
            }

            // فحص الإصدار وتحديد المسارات
            try {
                connection.execute("/user-manager/user/print count-only");
                rootPath = "/user-manager"; isVersion7 = true;
            } catch (Exception e) {
                rootPath = "/tool/user-manager"; isVersion7 = false;
            }

            // مابات لتخزين البيانات المساعدة لـ v7
            Map<String, Long> limitBytesMap = new HashMap<>();
            Map<String, String> limitUptimeMap = new HashMap<>();
            Map<String, String> profileToLimitationMap = new HashMap<>();
            Map<String, String> userToProfileMap = new HashMap<>();
            List<Map<String, String>> activeSessions = new ArrayList<>();

            if (isVersion7) {
                // جلب بيانات Limitation وربطها بالبروفايلات
                List<Map<String, String>> limits = connection.execute("/user-manager/limitation/print");
                for (Map<String, String> lim : limits) {
                    limitBytesMap.put(lim.get("name"), parseMikrotikBytes(lim.get("transfer-limit")));
                    limitUptimeMap.put(lim.get("name"), lim.get("uptime-limit"));
                }
                List<Map<String, String>> profLim = connection.execute("/user-manager/profile-limitation/print");
                for (Map<String, String> pl : profLim) {
                    profileToLimitationMap.put(pl.get("profile"), pl.get("limitation"));
                }
                List<Map<String, String>> userProf = connection.execute("/user-manager/user-profile/print");
                for (Map<String, String> up : userProf) {
                    userToProfileMap.put(up.get("user"), up.get("profile"));
                }
                activeSessions = connection.execute("/user-manager/session/print");
            } else {
                // جلب الجلسات النشطة لـ v6 لضمان الفورية
                try { activeSessions = connection.execute("/tool/user-manager/session/print"); } catch (Exception ignored) {}
            }

            List<Map<String, String>> users = connection.execute(rootPath + "/user/print");
            List<UserManagerUser> tempList = new ArrayList<>();

            for (Map<String, String> userMap : users) {
                String name = isVersion7 ? userMap.get("name") : userMap.get("username");
                String profile = isVersion7 ? userToProfileMap.get(name) : userMap.get("actual-profile");
                
                long totalUsed = 0;
                long totalLimit = 0;
                long consumedSec = 0;
                long limitUptimeSec = 0;
                String uptimeLimitStr = "unlimited";
                boolean isUserConnectedNow = false;

                if (isVersion7) {
                    // حساب بيانات v7 (تاريخي + جلسات مفتوحة)
                    totalUsed = parseMikrotikBytes(userMap.get("total-download")) + parseMikrotikBytes(userMap.get("total-upload"));
                    consumedSec = parseMikrotikTimeToSeconds(userMap.get("total-uptime"));

                    for (Map<String, String> sess : activeSessions) {
                        if (name != null && name.equals(sess.get("user"))) {
                            totalUsed += parseMikrotikBytes(sess.get("download")) + parseMikrotikBytes(sess.get("upload"));
                            consumedSec += parseMikrotikTimeToSeconds(sess.get("uptime"));
                            isUserConnectedNow = true; 
                        }
                    }
                    String limName = profileToLimitationMap.get(profile);
                    if (limName != null) {
                        totalLimit = limitBytesMap.getOrDefault(limName, 0L);
                        uptimeLimitStr = limitUptimeMap.getOrDefault(limName, "unlimited");
                        limitUptimeSec = parseMikrotikTimeToSeconds(uptimeLimitStr);
                    }
                } else {
                    // حساب بيانات v6
                    totalUsed = parseLongSafe(userMap.get("download-used")) + parseLongSafe(userMap.get("upload-used"));
                    consumedSec = parseMikrotikTimeToSeconds(userMap.get("uptime-used"));
                    totalLimit = parseLongSafe(userMap.get("transfer-limit"));
                    uptimeLimitStr = userMap.get("uptime-limit") != null ? userMap.get("uptime-limit") : "unlimited";
                    limitUptimeSec = parseMikrotikTimeToSeconds(uptimeLimitStr);

                    for (Map<String, String> sess : activeSessions) {
                        if (name != null && name.equals(sess.get("user"))) { isUserConnectedNow = true; break; }
                    }
                }

                // --- منطق الحالة الذكي المطور (أولوية المنتهي) ---
                String usageState = "unused"; 
                boolean isDataFinished = (totalLimit > 0 && totalUsed >= totalLimit);
                boolean isTimeFinished = (limitUptimeSec > 0 && consumedSec >= limitUptimeSec);

                if (isDataFinished || isTimeFinished) {
                    usageState = "expired"; // يظهر بالأحمر "منتهي" فوراً
                } else if (isUserConnectedNow) {
                    usageState = "used";    // يظهر بالأخضر "يعمل"
                } else if (consumedSec > 0 || totalUsed > 1024) {
                    usageState = "used";    // حالة مستخدم سابقاً
                }

                // تنسيق الوقت للعرض
                String uptimeDisplay = formatSecondsToReadable(consumedSec);
                if (uptimeLimitStr != null && !uptimeLimitStr.equals("unlimited") && !uptimeLimitStr.equals("0s")) {
                    uptimeDisplay += " / " + uptimeLimitStr;
                }

                tempList.add(new UserManagerUser(
                        name, profile != null ? profile : "Default",
                        uptimeDisplay, formatBytes(totalLimit), formatBytes(totalUsed),
                        (totalLimit > 0) ? formatBytes(Math.max(0, totalLimit - totalUsed)) : "غير محدود",
                        userMap.get("comment"),
                        "true".equals(userMap.get("disabled")) ? "inactive" : "active",
                        usageState, userMap.get(".id")
                ));
            }

            runOnUiThread(() -> {
                userList.clear();
                userList.addAll(tempList);
                applyFilters();
                if (progressDialog != null) progressDialog.dismiss();
            });

        } catch (Exception e) {
            runOnUiThread(() -> { if (progressDialog != null) progressDialog.dismiss(); });
        }
    }).start();
}


// أضف هذه الدالة المساعدة أيضاً (تأكد من وجود java.util.regex.* فوق)
// دالة مساعدة لتحويل وقت ميكروتك إلى ثواني للجمع (v7)

private long parseMikrotikTimeToSeconds(String time) {
    if (time == null || time.isEmpty() || time.equals("none") || time.equals("0s")) return 0;
    long totalSeconds = 0;
    try {
        if (time.contains(":") && !time.contains("d") && !time.contains("w")) {
            String[] parts = time.split(":");
            return Long.parseLong(parts[0]) * 3600 + Long.parseLong(parts[1]) * 60 + (long) Double.parseDouble(parts[2]);
        }
        java.util.regex.Pattern p = java.util.regex.Pattern.compile("(\\d+)([wdhms])");
        java.util.regex.Matcher m = p.matcher(time.toLowerCase());
        while (m.find()) {
            long value = Long.parseLong(m.group(1));
            switch (m.group(2)) {
                case "w": totalSeconds += value * 7 * 24 * 3600; break;
                case "d": totalSeconds += value * 24 * 3600; break;
                case "h": totalSeconds += value * 3600; break;
                case "m": totalSeconds += value * 60; break;
                case "s": totalSeconds += value; break;
            }
        }
    } catch (Exception e) { e.printStackTrace(); }
    return totalSeconds;
}





// دالة لتحويل الثواني إلى صيغة وقت ميكروتك
private String formatSecondsToReadable(long totalSeconds) {
    if (totalSeconds <= 0) return "0s";

    long weeks = totalSeconds / (7 * 24 * 3600);
    long remainderAfterWeeks = totalSeconds % (7 * 24 * 3600);
    
    long days = remainderAfterWeeks / (24 * 3600);
    long remainderAfterDays = remainderAfterWeeks % (24 * 3600);
    
    long hours = remainderAfterDays / 3600;
    long remainderAfterHours = remainderAfterDays % 3600;
    
    long minutes = remainderAfterHours / 60;
    long seconds = remainderAfterHours % 60;

    StringBuilder sb = new StringBuilder();
    
    if (weeks > 0) sb.append(weeks).append("w ");
    if (days > 0) sb.append(days).append("d ");
    if (hours > 0) sb.append(hours).append("h ");
    if (minutes > 0) sb.append(minutes).append("m ");
    
    // نظهر الثواني فقط إذا كان الوقت الإجمالي أقل من ساعة لضمان نظافة الواجهة
    if (seconds > 0 && hours == 0 && days == 0 && weeks == 0) {
        sb.append(seconds).append("s");
    }

    String result = sb.toString().trim();
    return result.isEmpty() ? "0s" : result;
}





    private void showEditCardDialog(UserManagerUser user) {
        ProgressDialog loading = new ProgressDialog(this);
        loading.setMessage("جاري جلب البروفايلات...");
        loading.show();

        new Thread(() -> {
            try {
                String profilePath = isVersion7 ? "/user-manager/profile/print" : "/tool/user-manager/profile/print";
                List<Map<String, String>> profiles = connection.execute(profilePath);
                List<String> profileNames = new ArrayList<>();
                for (Map<String, String> p : profiles) profileNames.add(p.get("name"));

                runOnUiThread(() -> {
                    loading.dismiss();
                    View view = getLayoutInflater().inflate(R.layout.dialog_edit_card, null);
                    EditText etCardName = view.findViewById(R.id.etCardName);
                    EditText etPassword = view.findViewById(R.id.etPassword);
                    Spinner spProfile = view.findViewById(R.id.spProfile);
                    EditText etComment = view.findViewById(R.id.etComment);

                    etCardName.setText(user.name);
                    etComment.setText(user.comment);

                    ArrayAdapter<String> pAdapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, profileNames);
                    pAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
                    spProfile.setAdapter(pAdapter);
                    int pPos = pAdapter.getPosition(user.profile);
                    if (pPos >= 0) spProfile.setSelection(pPos);

                    new AlertDialog.Builder(this).setTitle("تعديل حساب").setView(view)
                            .setPositiveButton("موافق", (d, w) -> {
                                updateUserManagerUser(user, etCardName.getText().toString(), etPassword.getText().toString(), 
                                                      spProfile.getSelectedItem().toString(), etComment.getText().toString());
                            }).setNegativeButton("إلغاء", null).show();
                });
            } catch (Exception e) { runOnUiThread(() -> loading.dismiss()); }
        }).start();
    }

    private void renewUM7Accumulative(UserManagerUser user, String selectedProfile, String packageSize) {
    ProgressDialog pd = new ProgressDialog(this);
    pd.setMessage("جاري التجديد وتحديث الملاحظة...");
    pd.show();

    new Thread(() -> {
        try {
            if (isVersion7) {
                // v7: حذف الربط القديم وإضافة الربط بالبروفايل الجديد
                List<Map<String, String>> old = connection.execute("/user-manager/user-profile/print where user=\"" + user.name + "\"");
                for (Map<String, String> o : old) {
                    connection.execute("/user-manager/user-profile/remove .id=" + o.get(".id"));
                }
                connection.execute("/user-manager/user-profile/add user=\"" + user.name + "\" profile=\"" + selectedProfile + "\"");
                
                // تحديث الملاحظة وتصفير العداد
                connection.execute("/user-manager/user/set .id=" + user.id + " comment=\"" + selectedProfile + "\"");
            } else {
                // v6: تحديث البروفايل والملاحظة مباشرة
                connection.execute("/tool/user-manager/user/set .id=" + user.id + 
                                 " profile=\"" + selectedProfile + "\" comment=\"" + selectedProfile + "\"");
            }
            
            // تصفير العدادات للنظامين
            String resetPath = isVersion7 ? "/user-manager/user/reset-counters" : "/tool/user-manager/user/reset-counters";
            connection.execute(resetPath + " .id=" + user.id);

            runOnUiThread(() -> {
                pd.dismiss();
                Toast.makeText(this, "تم تجديد الكرت بنجاح بباقة: " + selectedProfile, Toast.LENGTH_SHORT).show();
                getUserManagerUsers(); // تحديث القائمة الرئيسية
            });
        } catch (Exception e) {
            runOnUiThread(() -> {
                pd.dismiss();
                Toast.makeText(this, "فشل التجديد: " + e.getMessage(), Toast.LENGTH_LONG).show();
            });
        }
    }).start();
}


       private void performDeleteSelected(List<UserManagerUser> toDelete) {
        ProgressDialog pd = new ProgressDialog(this);
        pd.setMessage("جاري الحذف...");
        pd.show();

        new Thread(() -> {
            try {
                for (UserManagerUser u : toDelete) {
                    if (isVersion7) {
                        List<Map<String, String>> old = connection.execute("/user-manager/user-profile/print where user=\"" + u.name + "\"");
                        for (Map<String, String> o : old) connection.execute("/user-manager/user-profile/remove .id=" + o.get(".id"));
                        connection.execute("/user-manager/user/remove .id=" + u.id);
                    } else {
                        connection.execute("/tool/user-manager/user/remove .id=" + u.id);
                    }
                }
                runOnUiThread(() -> { pd.dismiss(); adapter.clearSelection(); getUserManagerUsers(); });
            } catch (Exception e) { runOnUiThread(() -> pd.dismiss()); }
        }).start();
    }

    private void toggleUserEnable(UserManagerUser user) {
        new Thread(() -> {
            try {
                String val = "active".equalsIgnoreCase(user.statusEnable) ? "yes" : "no";
                String path = isVersion7 ? "/user-manager/user/set" : "/tool/user-manager/user/set";
                connection.execute(path + " .id=" + user.id + " disabled=" + val);
                runOnUiThread(() -> {
                    user.statusEnable = "yes".equals(val) ? "inactive" : "active";
                    adapter.notifyDataSetChanged();
                });
            } catch (Exception ignored) {}
        }).start();
    }


       // تحويل أحجام ميكروتك النصية إلى أرقام (Bytes)
    private long parseMikrotikBytes(Object obj) {
    if (obj == null) return 0L;
    String s = String.valueOf(obj).toLowerCase().trim();
    if (s.isEmpty() || s.equals("none") || s.equals("unlimited")) return 0L;

    try {
        double value = Double.parseDouble(s.replaceAll("[^0-9.]", ""));
        if (s.contains("gib") || s.contains("gb")) return (long) (value * 1024 * 1024 * 1024);
        if (s.contains("mib") || s.contains("mb")) return (long) (value * 1024 * 1024);
        if (s.contains("kib") || s.contains("kb")) return (long) (value * 1024);
        return (long) value;
    } catch (Exception e) {
        return 0L;
    }
}


    // تحويل الأرقام الطويلة إلى نص مقروء (مثلاً: 1024 يصبح 1 KB)
   private String formatBytes(long bytes) {
    if (bytes <= 0) return "0 B";
    final String[] units = new String[] { "B", "KB", "MB", "GB", "TB" };
    int digitGroups = (int) (Math.log10(bytes) / Math.log10(1024));
    return new java.text.DecimalFormat("#,##0.##").format(bytes / Math.pow(1024, digitGroups)) + " " + units[digitGroups];
}


    // دالة لاستخراج الأرقام فقط من النصوص (Safe Parse)
    private long parseLongSafe(String value) {
        try {
            if (value == null || value.isEmpty()) return 0L;
            return Long.parseLong(value.replaceAll("[^0-9]", ""));
        } catch (Exception e) { return 0L; }
    }
    // بناء نص حالة الوقت (الوقت المستخدم / الحد الأقصى)
    private String buildTimeStatus(String used, String limit) {
        String usedVal = (used != null && !used.isEmpty()) ? used : "0s";
        if (limit != null && !limit.equals("unlimited") && !limit.equals("0")) {
            return usedVal + " / " + limit;
        }
        return usedVal;
    }

    // تحديد حالة الكرت (منتهي، مستخدم، أو غير مستخدم) بناءً على الاستهلاك
    private String resolveUsageStatus(long used, long limit, String uptimeUsed, String uptimeLimit) {
    // 1. فحص المنتهي (Expired)
    // إذا وصل للاستهلاك الكامل أو انتهى وقته
    if (limit > 0 && used >= limit) return "expired";
    
    // ملاحظة: المقارنة مع الوقت تحتاج دالة تحويل، لكن ببساطة:
    if (uptimeLimit != null && !uptimeLimit.equals("unlimited") && uptimeUsed != null) {
        // إذا كان الوقت المستخدم يساوي أو أكبر من المسموح (منطق تقريبي)
        if (uptimeUsed.equals(uptimeLimit)) return "expired";
    }

    // 2. فحص المستخدم (Used)
    // في v7، الـ uptimeUsed غالباً يأتي بصيغة "1w2d03:04:05" أو "0s"
    boolean hasUptime = uptimeUsed != null && !uptimeUsed.equals("0s") && !uptimeUsed.equals("00:00:00");
    
    if (used > 0 || hasUptime) {
        return "used";
    }

    // 3. غير مستخدم (Unused)
    return "unused";
}


    private void applyFilters() {
        String searchText = searchBox.getText().toString().toLowerCase().trim();
        filteredList.clear();
        for (UserManagerUser user : userList) {
            // فلترة حسب الحالة (الكل، منتهي، الخ)
            boolean matchesFilter = currentFilter.equals("all") || (user.usageStatus != null && user.usageStatus.equals(currentFilter));
            
            // فلترة حسب نص البحث (الاسم، البروفايل، أو الملاحظة)
            boolean matchesSearch = (user.name != null && user.name.toLowerCase().contains(searchText)) ||
                    (user.profile != null && user.profile.toLowerCase().contains(searchText)) ||
                    (user.comment != null && user.comment.toLowerCase().contains(searchText));
            
            if (matchesFilter && matchesSearch) {
                filteredList.add(user);
            }
        }
        runOnUiThread(() -> {
            adapter.notifyDataSetChanged();
            if (tvSelectedCount != null) tvSelectedCount.setText("عدد المحددة: " + adapter.getSelectedCount());
        });
    }

    private String safe(String s) { return s == null ? "" : s; }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        new Thread(() -> {
            try { if (connection != null) connection.close(); } catch (Exception ignored) {}
        }).start();
    }

private void updateUserManagerUser(UserManagerUser user, String newName, String newPass, String newProfile, String newComment) {
    new Thread(() -> {
        try {
            if (isVersion7) {
                // منطق إصدار 7
                // 1. تحديث الاسم والملاحظة وكلمة المرور
                String setCmd = "/user-manager/user/set .id=" + user.id + " name=\"" + newName + "\" comment=\"" + newComment + "\"";
                if (!newPass.isEmpty()) setCmd += " password=\"" + newPass + "\"";
                connection.execute(setCmd);

                // 2. تحديث البروفايل (إذا تغير) عبر جدول الربط
                if (!newProfile.equals(user.profile)) {
                    List<Map<String, String>> old = connection.execute("/user-manager/user-profile/print where user=\"" + user.name + "\"");
                    for (Map<String, String> o : old) {
                        connection.execute("/user-manager/user-profile/remove .id=" + o.get(".id"));
                    }
                    connection.execute("/user-manager/user-profile/add user=\"" + newName + "\" profile=\"" + newProfile + "\"");
                }
            } else {
                // منطق إصدار 6
                String cmd = "/tool/user-manager/user/set .id=" + user.id + 
                             " username=\"" + newName + "\" profile=\"" + newProfile + "\" comment=\"" + newComment + "\"";
                if (!newPass.isEmpty()) cmd += " password=\"" + newPass + "\"";
                connection.execute(cmd);
            }

            runOnUiThread(() -> {
                Toast.makeText(this, "تم تحديث البيانات بنجاح", Toast.LENGTH_SHORT).show();
                getUserManagerUsers(); // إعادة جلب البيانات لتحديث الشاشة
            });
        } catch (Exception e) {
            runOnUiThread(() -> Toast.makeText(this, "خطأ في التحديث: " + e.getMessage(), Toast.LENGTH_LONG).show());
        }
    }).start();
}
private void showItemPopupMenu(UserManagerUser user) {
    int pos = filteredList.indexOf(user);
    View anchor = (pos >= 0 && recyclerView.getLayoutManager() != null)
            ? recyclerView.getLayoutManager().findViewByPosition(pos)
            : recyclerView;

    PopupMenu popup = new PopupMenu(this, anchor, Gravity.END);
    popup.getMenu().add(0, 1, 0, "تجديد الاشتراك");
    if (!Session.isDistributor()) {
    popup.getMenu().add(0, 2, 1, "تعديل الكرت");
    popup.getMenu().add(0, 3, 2, "حذف");
    
    String toggleText = ("active".equalsIgnoreCase(user.statusEnable) ? "تعطيل" : "تفعيل");
    popup.getMenu().add(0, 4, 3, toggleText);
    }

    popup.setOnMenuItemClickListener((MenuItem item) -> {
        switch (item.getItemId()) {
            case 1:
                if (Session.on()) {
                    Billing.refill(this, "um", ip, port, username, password, safe(user.name),
                            () -> showRenewDialog(user, 0), this::getUserManagerUsers);
                } else showRenewDialog(user, 0);
                return true;
            case 2: showEditCardDialog(user); return true;
            case 3:
                new AlertDialog.Builder(this)
                        .setTitle("تأكيد الحذف")
                        .setMessage("هل أنت متأكد من حذف الكرت: " + user.name + "؟")
                        .setNegativeButton("إلغاء", null)
                        .setPositiveButton("حذف الآن", (d, w) -> performDeleteUser(user))
                        .show();
                return true;
            case 4: toggleUserEnable(user); return true;
        }
        return false;
    });
    popup.show();
}

private long getLimitForProfile(String profile) {
    if (profile == null) return 0;
    long totalLimit = 0;
    // البحث في قائمة الـ Profile-Limitations التي جلبناها في getUserManagerUsers
    for (Map<String, String> link : profileToLimitLinks) {
        if (profile.equals(link.get("profile"))) {
            String limName = link.get("limitation");
            for (Map<String, String> lim : allLimitations) {
                if (limName != null && limName.equals(lim.get("name"))) {
                    String bytes = isVersion7 ? lim.get("limit-bytes-total") : lim.get("transfer-limit");
                    long b = parseMikrotikBytes(bytes);
                    if (b > 0) totalLimit += b;
                }
            }
        }
    }
    return totalLimit;
}

    
        private void showRenewDialog(UserManagerUser user, int type) {
    if (progressDialog == null) progressDialog = new ProgressDialog(this);
    progressDialog.setMessage("جاري جلب الباقات...");
    runOnUiThread(() -> progressDialog.show());

    new Thread(() -> {
        try {
            // كشف المسار الصحيح بناءً على الإصدار
            String pPath = isVersion7 ? "/user-manager/profile/print" : "/tool/user-manager/profile/print";
            List<Map<String, String>> profiles = connection.execute(pPath);
            
            List<String> profileNames = new ArrayList<>();
            for (Map<String, String> p : profiles) {
                if (p.get("name") != null) profileNames.add(p.get("name"));
            }

            runOnUiThread(() -> {
                if (progressDialog != null) progressDialog.dismiss();
                String[] items = profileNames.toArray(new String[0]);
                new AlertDialog.Builder(this)
                        .setTitle("اختر بروفايل للتجديد")
                        .setItems(items, (dialog, which) -> {
                            // تنفيذ التجديد الذكي
                            performFinalRenew(user, items[which]); 
                        })
                        .setNegativeButton("إلغاء", null)
                        .show();
            });
        } catch (Exception e) {
            runOnUiThread(() -> {
                if (progressDialog != null) progressDialog.dismiss();
                Toast.makeText(this, "خطأ في الاتصال: " + e.getMessage(), Toast.LENGTH_SHORT).show();
            });
        }
    }).start();
}

    
        private void performFinalRenew(UserManagerUser user, String profileName) {
    new Thread(() -> {
        try {
            if (isVersion7) {
                // منطق الإصدار 7: حذف سجلات الربط القديمة ثم إضافة الربط الجديد
                try {
                    List<Map<String, String>> old = connection.execute("/user-manager/user-profile/print where user=\"" + user.name + "\"");
                    for (Map<String, String> o : old) {
                        connection.execute("/user-manager/user-profile/remove .id=" + o.get(".id"));
                    }
                } catch (Exception ignored) {}
                
                connection.execute("/user-manager/user-profile/add user=\"" + user.name + "\" profile=\"" + profileName + "\"");
                connection.execute("/user-manager/user/set .id=" + user.id + " comment=\"" + profileName + "\"");
                connection.execute("/user-manager/user/reset-counters .id=" + user.id);
            } else {
                // منطق الإصدار 6: تحديث مباشر للملف والملاحظة والعدادات
                connection.execute("/tool/user-manager/user/set .id=" + user.id + " profile=\"" + profileName + "\" comment=\"" + profileName + "\"");
                connection.execute("/tool/user-manager/user/reset-counters .id=" + user.id);
            }

            runOnUiThread(() -> {
                Toast.makeText(this, "تم التجديد بنجاح: " + profileName, Toast.LENGTH_SHORT).show();
                getUserManagerUsers(); // تحديث القائمة فوراً
            });
        } catch (Exception e) {
            // حتى لو حدث خطأ في الاستجابة، نحدث القائمة لأن العملية غالباً نجحت في السيرفر
            runOnUiThread(() -> getUserManagerUsers());
        }
    }).start();
}


private void performDeleteUser(UserManagerUser user) {
    new Thread(() -> {
        try {
            // التأكد من الاتصال بالسيرفر
            if (connection == null || !connection.isConnected()) {
                int portNumber = TextUtils.isEmpty(port) ? 8728 : Integer.parseInt(port);
                connection = ApiConnection.connect(SocketFactory.getDefault(), ip, portNumber, 10000);
                connection.login(username, password);
            }

            if (isVersion7) {
                // منطق إصدار 7: تنظيف سجلات الربط أولاً لضمان حذف نظيف
                try {
                    List<Map<String, String>> profiles = connection.execute("/user-manager/user-profile/print where user=\"" + user.name + "\"");
                    for (Map<String, String> p : profiles) {
                        connection.execute("/user-manager/user-profile/remove .id=" + p.get(".id"));
                    }
                } catch (Exception ignored) { }
                
                // حذف المستخدم من مسار v7
                connection.execute("/user-manager/user/remove .id=" + user.id);
            } else {
                // منطق إصدار 6: حذف مباشر من المسار القديم
                connection.execute("/tool/user-manager/user/remove .id=" + user.id);
            }

            runOnUiThread(() -> {
                Toast.makeText(UserManagerActivity.this, "تم حذف الكرت بنجاح", Toast.LENGTH_SHORT).show();
                getUserManagerUsers(); // تحديث القائمة
            });

        } catch (Exception e) {
            runOnUiThread(() -> Toast.makeText(UserManagerActivity.this, "خطأ أثناء الحذف: " + e.getMessage(), Toast.LENGTH_LONG).show());
        }
    }).start();
}


}