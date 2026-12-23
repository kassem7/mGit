package com.kassem.skymanv2;

import android.app.AlertDialog;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import me.legrange.mikrotik.ApiConnection;
import me.legrange.mikrotik.MikrotikApiException;
import com.kassem.skymanv2.RouterSockets;

public class ConnectedUsersActivity extends AppCompatActivity {

    private String ip, username, password, port;
    private ApiConnection connection;
    private RecyclerView recyclerView;
    private ConnectedUsersAdapter adapter;
    private List<HotspotUser> connectedUserList = new ArrayList<>();
    private List<HotspotUser> filteredList = new ArrayList<>(); // قائمة للبحث
    private EditText searchBox; // إضافة حقل البحث
    private ImageView btnBack;
    private TextView tvHeaderTitle, tvConnectedUsersCount, tvNoConnectedUsers, tvSelectedConnectedCount;
    private Button btnRefresh, btnSelectAllConnected, btnDisconnectSelected;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_connected_users);

        // ربط عناصر الواجهة
        btnBack = findViewById(R.id.btnBack);
        searchBox = findViewById(R.id.searchBox); // تأكد من إضافته في الـ XML
        tvHeaderTitle = findViewById(R.id.tvHeaderTitle);
        tvConnectedUsersCount = findViewById(R.id.tvConnectedUsersCount);
        tvNoConnectedUsers = findViewById(R.id.tvNoConnectedUsers);
        tvSelectedConnectedCount = findViewById(R.id.tvSelectedConnectedCount);
        recyclerView = findViewById(R.id.recyclerViewConnectedUsers);
        btnRefresh = findViewById(R.id.btnRefreshConnectedUsers);
        btnSelectAllConnected = findViewById(R.id.btnSelectAllConnected);
        btnDisconnectSelected = findViewById(R.id.btnDisconnectSelected);

        // إعداد البحث
        if (searchBox != null) {
            searchBox.addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
                @Override public void onTextChanged(CharSequence s, int start, int before, int count) { applyFilters(); }
                @Override public void afterTextChanged(Editable s) {}
            });
        }

        // إعداد الهيدر
        if (tvHeaderTitle != null) {
            tvHeaderTitle.setText("المتصلين حاليًا");
        }
        if (btnBack != null) {
            btnBack.setOnClickListener(v -> finish());
        }

        // إعداد RecyclerView (نمرر القائمة المفلترة)
        recyclerView.setLayoutManager(new LinearLayoutManager(this));
        adapter = new ConnectedUsersAdapter(filteredList, this::showDisconnectDialog, count -> tvSelectedConnectedCount.setText("عدد المحددة: " + count));
        recyclerView.setAdapter(adapter);

        // استرجاع بيانات الاتصال
        ip = getIntent().getStringExtra("ip");
        username = getIntent().getStringExtra("username");
        password = getIntent().getStringExtra("password");
        port = getIntent().getStringExtra("port");

        // محاولة الاتصال وجلب المستخدمين
        connectAndGetConnectedUsers();

        // زر التحديث
        btnRefresh.setOnClickListener(v -> getConnectedUsers());

        // زر تحديد الكل
        btnSelectAllConnected.setOnClickListener(v -> {
            boolean selectAll = adapter.getSelectedCount() < filteredList.size();
            adapter.selectAll(selectAll);
            btnSelectAllConnected.setText(selectAll ? "إلغاء التحديد" : "تحديد الكل");
        });

        // زر قطع اتصال المحدد
        btnDisconnectSelected.setOnClickListener(v -> {
            List<HotspotUser> toDisconnect = adapter.getSelectedUsers();
            if (toDisconnect.isEmpty()) {
                Toast.makeText(this, "لم تحدد أي مستخدم لقطع الاتصال", Toast.LENGTH_SHORT).show();
                return;
            }
            new AlertDialog.Builder(this)
                    .setTitle("تأكيد قطع الاتصال")
                    .setMessage("هل أنت متأكد أنك تريد قطع اتصال " + toDisconnect.size() + " مستخدم/مستخدمين؟")
                    .setPositiveButton("نعم", (dialog, which) -> performDisconnectSelected(toDisconnect))
                    .setNegativeButton("إلغاء", null)
                    .show();
        });
    }

    // دالة الفلترة والبحث المتقدم
    private void applyFilters() {
    String searchText = searchBox.getText().toString().toLowerCase().trim();
    filteredList.clear();

    for (HotspotUser user : connectedUserList) {
        // إضافة المسار إلى شروط البحث
        boolean matchesSearch = (user.name != null && user.name.toLowerCase().contains(searchText)) ||
                                (user.profile != null && user.profile.toLowerCase().contains(searchText)) ||
                                (user.macAddress != null && user.macAddress.toLowerCase().contains(searchText)) ||
                                (user.starlinkPath != null && user.starlinkPath.toLowerCase().contains(searchText)); // هذا السطر هو الإضافة

        if (matchesSearch) {
            filteredList.add(user);
        }
    }
    adapter.notifyDataSetChanged();
}


    private void connectAndGetConnectedUsers() {
        new Thread(() -> {
            try {
                int portNumber = TextUtils.isEmpty(port) ? 8728 : Integer.parseInt(port);
                connection = ApiConnection.connect(RouterSockets.get(), ip, portNumber, 10000);
                connection.login(username, password);
                runOnUiThread(() -> {
                    Toast.makeText(ConnectedUsersActivity.this, "تم الاتصال بالميكروتك", Toast.LENGTH_SHORT).show();
                    getConnectedUsers();
                });
            } catch (MikrotikApiException e) {
                e.printStackTrace();
                runOnUiThread(() -> Toast.makeText(ConnectedUsersActivity.this, "فشل الاتصال: " + e.getMessage(), Toast.LENGTH_LONG).show());
            } catch (Exception e) {
                e.printStackTrace();
                runOnUiThread(() -> Toast.makeText(ConnectedUsersActivity.this, "خطأ أثناء الاتصال: " + e.getMessage(), Toast.LENGTH_LONG).show());
            }
        }).start();
    }

    private void getConnectedUsers() {
    new Thread(() -> {
        try {
            if (connection == null || !connection.isConnected()) {
                int portNumber = TextUtils.isEmpty(port) ? 8728 : Integer.parseInt(port);
                connection = ApiConnection.connect(RouterSockets.get(), ip, portNumber, 10000);
                connection.login(username, password);
            }

            List<Map<String, String>> activeUsers = RouterSockets.print(connection, "/ip/hotspot/active/print",
                    ".id,user,address,uptime,mac-address");

            List<HotspotUser> tempList = new ArrayList<>();

            for (Map<String, String> user : activeUsers) {
                String name = user.get("user");
                String address = user.get("address");
                String uptime = user.get("uptime");
                String id = user.get(".id");
                String macAddress = user.get("mac-address"); // استخراج الماك

                HotspotUser u = new HotspotUser(name, address, uptime, null, null, null, null, "active", null, id, null);
                u.macAddress = (macAddress != null) ? macAddress : "N/A"; // تعيين الماك
                tempList.add(u);
            }

            runOnUiThread(() -> {
                connectedUserList.clear();
                connectedUserList.addAll(tempList);
                applyFilters(); // تطبيق الفلترة بعد التحديث
                
                if (tvConnectedUsersCount != null) {
                    tvConnectedUsersCount.setText("عدد المتصلين: " + tempList.size());
                }
                if (tvNoConnectedUsers != null) {
                    tvNoConnectedUsers.setVisibility(tempList.isEmpty() ? View.VISIBLE : View.GONE);
                }
                Toast.makeText(ConnectedUsersActivity.this, "تم تحديث قائمة المتصلين", Toast.LENGTH_SHORT).show();
            });
            loadPaths(tempList);
        } catch (Exception e) {
            e.printStackTrace();
            runOnUiThread(() -> Toast.makeText(ConnectedUsersActivity.this, "فشل في جلب قائمة المتصلين: " + e.getMessage(), Toast.LENGTH_LONG).show());
        }
    }).start();
}


    /** المسارات تحتاج جدول اتصالات الجدار الناري وهو كبير، فنكملها بعد ظهور القائمة. */
    private void loadPaths(List<HotspotUser> shown) {
        if (shown.isEmpty()) return;
        java.util.Map<String, String> marks = new java.util.HashMap<>();
        try {
            for (Map<String, String> c : RouterSockets.print(connection, "/ip/firewall/connection/print", "src-address,connection-mark")) {
                String src = c.get("src-address"), mark = c.get("connection-mark");
                if (src != null && mark != null && !mark.isEmpty()) marks.put(src.split(":")[0], mark);
            }
        } catch (Exception e) { return; } // القائمة نفسها ظهرت، والمسار معلومة إضافية
        runOnUiThread(() -> {
            for (HotspotUser u : shown) u.starlinkPath = marks.get(u.profile); // profile هنا هو عنوان IP
            applyFilters();
        });
    }

    private void showDisconnectDialog(HotspotUser user) {
        new AlertDialog.Builder(this)
                .setTitle("قطع الاتصال")
                .setMessage("هل أنت متأكد أنك تريد قطع اتصال المستخدم " + user.name + "؟")
                .setPositiveButton("نعم", (dialog, which) -> disconnectUser(user.id))
                .setNegativeButton("إلغاء", null)
                .show();
    }

    private void disconnectUser(String userId) {
        new Thread(() -> {
            try {
                if (connection == null || !connection.isConnected()) {
                    int portNumber = TextUtils.isEmpty(port) ? 8728 : Integer.parseInt(port);
                    connection = ApiConnection.connect(RouterSockets.get(), ip, portNumber, 10000);
                    connection.login(username, password);
                }
                connection.execute("/ip/hotspot/active/remove .id=" + userId);
                runOnUiThread(() -> {
                    Toast.makeText(ConnectedUsersActivity.this, "تم قطع الاتصال بنجاح", Toast.LENGTH_SHORT).show();
                    getConnectedUsers();
                });
            } catch (Exception e) {
                e.printStackTrace();
                runOnUiThread(() -> Toast.makeText(ConnectedUsersActivity.this, "فشل قطع الاتصال: " + e.getMessage(), Toast.LENGTH_LONG).show());
            }
        }).start();
    }

    private void performDisconnectSelected(List<HotspotUser> toDisconnect) {
        new Thread(() -> {
            try {
                if (connection == null || !connection.isConnected()) {
                    int portNumber = TextUtils.isEmpty(port) ? 8728 : Integer.parseInt(port);
                    connection = ApiConnection.connect(RouterSockets.get(), ip, portNumber, 10000);
                    connection.login(username, password);
                }
                for (HotspotUser user : toDisconnect) {
                    if (user.id != null && !user.id.isEmpty()) {
                        connection.execute("/ip/hotspot/active/remove .id=" + user.id);
                    }
                }
                runOnUiThread(() -> {
                    Toast.makeText(ConnectedUsersActivity.this, "تم قطع اتصال المستخدمين المحددين", Toast.LENGTH_SHORT).show();
                    adapter.clearSelection();
                    getConnectedUsers();
                });
            } catch (Exception e) {
                e.printStackTrace();
                runOnUiThread(() -> Toast.makeText(ConnectedUsersActivity.this, "فشل قطع الاتصال: " + e.getMessage(), Toast.LENGTH_LONG).show());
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
