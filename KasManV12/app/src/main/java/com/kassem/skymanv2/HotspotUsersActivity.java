package com.kassem.skymanv2;

import static com.kassem.skymanv2.accounting.Tr.t;

import com.kassem.skymanv2.accounting.Billing;
import com.kassem.skymanv2.accounting.Session;
import android.text.TextUtils;
import android.app.AlertDialog;
import android.content.Intent;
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
import android.widget.Button;
import android.view.LayoutInflater;
import android.widget.ImageView;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import me.legrange.mikrotik.ApiConnection;
import me.legrange.mikrotik.MikrotikApiException;
import com.kassem.skymanv2.RouterSockets;

public class HotspotUsersActivity extends Screen {

    private String ip, username, password, port;
    private ApiConnection connection;
    private RecyclerView recyclerView;
    private HotspotUsersAdapter adapter;
    private List<HotspotUser> userList = new ArrayList<>();
    private List<HotspotUser> filteredList = new ArrayList<>();
    private EditText searchBox;
    private String currentFilter = "all";
    private TextView tvSelectedCount;
    private android.widget.Button btnSelectAll;
    private android.widget.Button btnDelete;
    private ImageView btnBack;
    private TextView tvHeaderTitle;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_hotspot_users);
        
        // --- header (تحقّق من وجود العناصر قبل الاستدعاء) ---
        btnBack = findViewById(R.id.btnBack);
        tvHeaderTitle = findViewById(R.id.tvHeaderTitle);
        if (tvHeaderTitle != null) {
            tvHeaderTitle.setText(t(" إدارة مستخدمي هوتسبوت"));
        }
        if (btnBack != null) {
            btnBack.setOnClickListener(v -> finish());
        }
        ActivationManager.setupHeaderStatus(this);
        recyclerView = findViewById(R.id.recyclerViewUsers);
        searchBox = findViewById(R.id.searchBox);
        tvSelectedCount = findViewById(R.id.tvSelectedCount);
        btnSelectAll = findViewById(R.id.btnSelectAll);
        btnDelete = findViewById(R.id.btnDelete);

        android.widget.Button btnAll = findViewById(R.id.btnAll);
        android.widget.Button btnUsed = findViewById(R.id.btnUsed);
        android.widget.Button btnUnused = findViewById(R.id.btnUnused);
        android.widget.Button btnExpired = findViewById(R.id.btnExpired);

        recyclerView.setLayoutManager(new LinearLayoutManager(this));

        adapter = new HotspotUsersAdapter(filteredList,
                count -> tvSelectedCount.setText(t("عدد المحددة: {0}", count)),
                user -> showItemPopupMenu(user)
        );
        recyclerView.setAdapter(adapter);

        btnSelectAll.setOnClickListener(v -> {
            boolean selectAll = adapter.getSelectedCount() < filteredList.size();
            adapter.selectAll(selectAll);
            btnSelectAll.setText(selectAll ? t("إلغاء التحديد") : t("تحديد الكل"));
        });

        // الموزع يعبئ فقط؛ الحذف والتعديل للمدير
        if (Session.isDistributor()) {
            btnDelete.setVisibility(View.GONE);
            btnSelectAll.setVisibility(View.GONE);
        }

        btnDelete.setOnClickListener(v -> {
            List<HotspotUser> toDelete = adapter.getSelectedUsers();
            if (toDelete.isEmpty()) {
                Toast.makeText(this, t("لم تحدد أي كرت للحذف"), Toast.LENGTH_SHORT).show();
                return;
            }
            new AlertDialog.Builder(this)
                    .setTitle(t("تأكيد حذف"))
                    .setMessage(t("هل تريد حذف {0} كرت/كروت من الهوتسبوت؟", toDelete.size()))
                    .setNegativeButton(t("إلغاء"), null)
                    .setPositiveButton(t("حذف"), (dialog, which) -> performDeleteSelected(toDelete))
                    .show();
        });

        ip = getIntent().getStringExtra("ip");
        username = getIntent().getStringExtra("username");
        password = getIntent().getStringExtra("password");
        port = getIntent().getStringExtra("port");

        if (ip != null && username != null && password != null) {
            getHotspotUsers();
        } else {
            Toast.makeText(this, t("بيانات الاتصال غير متوفرة"), Toast.LENGTH_SHORT).show();
        }

        searchBox.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { applyFilters(); }
            @Override public void afterTextChanged(android.text.Editable s) {}
        });

        View[] filters = {btnAll, btnUsed, btnUnused, btnExpired};
        String[] keys = {"all", "used", "unused", "expired"};
        for (int i = 0; i < 4; i++) {
            int at = i;
            filters[i].setSelected(i == 0);
            filters[i].setOnClickListener(v -> {
                currentFilter = keys[at];
                for (View f : filters) f.setSelected(f == v);
                applyFilters();
            });
        }
    }

    // --------------------- Popup menu على البطاقة -----------------------
    private void showItemPopupMenu(HotspotUser user) {
        int pos = filteredList.indexOf(user);
        View anchor = (pos >= 0 && recyclerView.getLayoutManager() != null)
                ? recyclerView.getLayoutManager().findViewByPosition(pos)
                : recyclerView;

        PopupMenu popup = new PopupMenu(this, anchor, Gravity.END);
        popup.getMenu().add(0, 1, 0, t("تجديد الاشتراك"));
        if (!Session.isDistributor()) {
        popup.getMenu().add(0, 2, 1, t("تعديل الكرت"));
        popup.getMenu().add(0, 3, 2, t("حذف"));
        popup.getMenu().add(0, 4, 3, ("active".equalsIgnoreCase(user.statusEnable) ? t("تعطيل") : t("تفعيل")));
        }

        popup.setOnMenuItemClickListener((MenuItem item) -> {
            switch (item.getItemId()) {
                case 1: // تجديد
                    if (Session.on()) {
                        Billing.refill(this, "hotspot", ip, port, username, password, safe(user.name),
                                () -> showRenewDialog(user, 0), this::getHotspotUsers);
                    } else showRenewDialog(user, 0);
                    return true;
                case 2: // تعديل
                    showEditCardDialog(user);
                    return true;
                case 3: // حذف
                    new AlertDialog.Builder(this)
                            .setTitle(t("تأكيد حذف"))
                            .setMessage(t("حذف الكرت {0} ؟", safe(user.name)))
                            .setNegativeButton(t("إلغاء"), null)
                            .setPositiveButton(t("حذف"), (d, w) -> performDeleteUser(user))
                            .show();
                    return true;
                case 4: // تعطيل/تفعيل
                    toggleUserEnable(user);
                    return true;
            }
            return false;
        });

        popup.show();
    }

    // ------------------ نافذة تعديل الكرت -------------------
    private void showEditCardDialog(HotspotUser user) {
        new Thread(() -> {
            // القائمة من الراوتر، وبروفايل الكرت الحالي فيها دائماً حتى لا يتغير دون قصد
            java.util.LinkedHashSet<String> names = new java.util.LinkedHashSet<>();
            names.add(safe(user.profile));
            try {
                if (connection == null || !connection.isConnected()) connection = Routers.connect(ip, port, username, password);
                for (Map<String, String> p : connection.execute("/ip/hotspot/user/profile/print")) names.add(p.get("name"));
            } catch (Exception e) {
                runOnUiThread(() -> Toast.makeText(this, Routers.why(e), Toast.LENGTH_LONG).show());
                return;
            }
            names.remove("");
            onScreen(() -> { if (!isFinishing()) showEditCardDialog(user, names.toArray(new String[0])); });
        }).start();
    }

    private void showEditCardDialog(HotspotUser user, String[] names) {
        View view = com.kassem.skymanv2.accounting.Tr.view(getLayoutInflater().inflate(R.layout.dialog_edit_card, null));

        EditText etCardName = view.findViewById(R.id.etCardName);
        EditText etPassword = view.findViewById(R.id.etPassword);
        Spinner spProfile = view.findViewById(R.id.spProfile);
        EditText etComment = view.findViewById(R.id.etComment);

        etCardName.setText(user.name);
        etPassword.setText("");
        etComment.setText(user.comment);

        ArrayAdapter<String> profileAdapter = new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_item,
                names);
        profileAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spProfile.setAdapter(profileAdapter);

        int profilePos = profileAdapter.getPosition(user.profile);
        if (profilePos >= 0) spProfile.setSelection(profilePos);

        new AlertDialog.Builder(this)
                .setTitle(t("تعديل حساب هوتسبوت"))
                .setView(com.kassem.skymanv2.accounting.Press.watch(view))
                .setPositiveButton(t("موافق"), (dialog, which) -> {
                    String newName = etCardName.getText().toString().trim();
                    String newPass = etPassword.getText().toString().trim();
                    String newProfile = spProfile.getSelectedItem().toString();
                    String newComment = etComment.getText().toString().trim();

                    updateHotspotUser(user.id, newName, newPass, newProfile, newComment);
                })
                .setNegativeButton(t("إلغاء"), null)
                .show();
    }

    // ------------------ تنفيذ تعديل الكرت -------------------
    private void updateHotspotUser(String userId, String name, String newPass, String profile, String comment) {
        new Thread(() -> {
            try {
                if (connection == null || !connection.isConnected()) {
                    int portNumber = TextUtils.isEmpty(port) ? 8728 : Integer.parseInt(port);
                    connection = RouterSockets.connect(ip, portNumber);
                    connection.login(username, password);
                }

                StringBuilder cmd = new StringBuilder("/ip/hotspot/user/set .id=" + userId);
                if (!name.isEmpty()) cmd.append(" name=").append(ArchiveRouter.quote(name));
                if (!newPass.isEmpty()) cmd.append(" password=").append(ArchiveRouter.quote(newPass));
                if (!profile.isEmpty()) cmd.append(" profile=").append(ArchiveRouter.quote(profile));
                cmd.append(" comment=").append(ArchiveRouter.quote(comment));

                connection.execute(cmd.toString());

                onScreen(() -> {
                    Toast.makeText(this, t("تم تعديل الكرت بنجاح"), Toast.LENGTH_SHORT).show();
                    getHotspotUsers();
                });
            } catch (Exception e) {
                runOnUiThread(() -> Toast.makeText(this, t("خطأ: {0}", e.getMessage()), Toast.LENGTH_LONG).show());
            }
        }).start();
    }

    // باقي الدوال كما في ملفك الأصلي...

    // ------------------ حوار اختيار المدة السريعة (7/15/30/يدوي) -------------------
    private void showRenewChoiceDialog(HotspotUser user) {
        final String[] options = new String[] {t("7 أيام"), t("15 أيام"), t("30 أيام"), t("يدوي")};
        new AlertDialog.Builder(this)
                .setTitle(t("اختر مدة التجديد"))
                .setItems(options, (dialog, which) -> {
                    if (which == 3) {
                        // يدوي -> نعرض نافذة التجديد الفعلية بدون تعبئة مسبقة
                        showRenewDialog(user,30); // default عند الفتح يمكن تركها 30 أو 0
                    } else {
                        int days = (which == 0) ? 7 : (which == 1) ? 15 : 30;
                        // نفتح حوار التجديد ونعطيه قيمة days لملء الحقل تلقائياً
                        showRenewDialog(user, days);
                    }
                })
                .setNegativeButton(t("إلغاء"), null)
                .show();
    }

    // ------------------ نافذة التجديد (تدعم ملء الأيام تلقائيًا) -------------------
    private void showRenewDialog(HotspotUser user, int prefillDays) {
        // نبني العرض برمجياً حتى لا نحتاج لتعديل layout xml
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (12 * getResources().getDisplayMetrics().density);
        root.setPadding(pad, pad, pad, pad);

        TextView tvCard = new TextView(this);
        tvCard.setText(t("الكرت: {0}", safe(user.name)));
        tvCard.setTextSize(16);
        tvCard.setPadding(0,0,0,8);
        root.addView(tvCard);

        // صف للأزرار القصيرة (7/15/30)
        LinearLayout presets = new LinearLayout(this);
        presets.setOrientation(LinearLayout.HORIZONTAL);
        presets.setPadding(0,0,0,8);

        android.widget.Button b7 = new android.widget.Button(this);
        b7.setText("7");
        android.widget.Button b15 = new android.widget.Button(this);
        b15.setText("15");
        android.widget.Button b30 = new android.widget.Button(this);
        b30.setText("30");

        LinearLayout.LayoutParams lpBtn = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        lpBtn.setMargins(6,0,6,0);
        presets.addView(b7, lpBtn);
        presets.addView(b15, lpBtn);
        presets.addView(b30, lpBtn);
        root.addView(presets);

        // حقل الأيام اليدوي
        EditText etDays = new EditText(this);
        etDays.setHint(t("المدة (ايام) — اختر او اكتب المدة "));
        etDays.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_SIGNED);
        root.addView(etDays);

        // فاصل
        View divider = new View(this);
        LinearLayout.LayoutParams divLp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, (int)(1 * getResources().getDisplayMetrics().density));
        divLp.setMargins(0,12,0,12);
        divider.setLayoutParams(divLp);
        divider.setBackgroundColor(0xFFCCCCCC);
        root.addView(divider);

        // حقل الحجم (كما في السابق: مقدار + وحدة GB/MB)
        EditText etAmount = new EditText(this);
        etAmount.setHint(t("حجم التجديد (مثال: 4 أو 0.5)"));
        etAmount.setInputType(InputType.TYPE_NUMBER_FLAG_DECIMAL | InputType.TYPE_CLASS_NUMBER);
        root.addView(etAmount);

        Spinner spUnit = new Spinner(this);
        ArrayAdapter<String> spinnerAdapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, new String[]{"GB", "MB"});
        spinnerAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spUnit.setAdapter(spinnerAdapter);
        root.addView(spUnit);

        // عند اختيار الأزرار المسبقة نملأ حقل الأيام اليدوي
        b7.setOnClickListener(v -> etDays.setText("7"));
        b15.setOnClickListener(v -> etDays.setText("15"));
        b30.setOnClickListener(v -> etDays.setText("30"));

        // إذا كانت قيمة prefillDays > 0 نضعها في الحقل
        if (prefillDays > 0) etDays.setText(String.valueOf(prefillDays));

        AlertDialog dlg = new AlertDialog.Builder(this)
                .setTitle(t("تجديد الاشتراك"))
                .setView(com.kassem.skymanv2.accounting.Press.watch(root))
                .setPositiveButton(t("تجديد"), null) // نتحكم في الضغط لاحقاً حتى لا يغلق الديالوج تلقائياً على الخطأ
                .setNegativeButton(t("إلغاء"), (d, w) -> {})
                .create();

        dlg.setOnShowListener(dialog -> {
            android.widget.Button btnPos = dlg.getButton(AlertDialog.BUTTON_POSITIVE);
            btnPos.setOnClickListener(v -> {
                // قراءة القيم
                String daysStr = etDays.getText().toString().trim();
                int days = 0;
                try {
                    if (!daysStr.isEmpty()) days = Integer.parseInt(daysStr);
                } catch (NumberFormatException ex) {
                    Toast.makeText(this, t("قيمة الأيام غير صحيحة"), Toast.LENGTH_SHORT).show();
                    return;
                }

                String amountStr = etAmount.getText().toString().trim();
                if (amountStr.isEmpty()) {
                    // نسمح بإجراء التجديد فقط للمدة (أي يمكن تجديد الوقت فقط بدون بيانات) — هذا قرار مرن
                    // لكن لو أردت إجبار إدخال حجم، أعد تقييد ذلك هنا.
                }
                double amount = 0;
                try {
                    if (!amountStr.isEmpty()) amount = Double.parseDouble(amountStr.replace(",", "."));
                } catch (NumberFormatException ex) {
                    Toast.makeText(this, t("قيمة الحجم غير صحيحة"), Toast.LENGTH_SHORT).show();
                    return;
                }
                String unit = (String) spUnit.getSelectedItem();
                long extraBytes = 0;
                if (amount > 0) {
                    if ("GB".equalsIgnoreCase(unit)) {
                        extraBytes = (long) (amount * 1024L * 1024L * 1024L);
                    } else {
                        extraBytes = (long) (amount * 1024L * 1024L);
                    }
                }

                // استدعاء تنفيذ التجديد: نمرّر days و extraBytes
                performRenewUserWithTime(user, extraBytes, days);
                dlg.dismiss();
            });
        });

        dlg.show();
    }

    // -------------- تنفيذ التجديد مع ضبط الوقت (limit-uptime) وتصفير الuptime والعدادات ----------------
    private void performRenewUserWithTime(HotspotUser user, long extraBytes, int days) {
        new Thread(() -> {
            try {
                if (connection == null || !connection.isConnected()) {
                    int portNumber = TextUtils.isEmpty(port) ? 8728 : Integer.parseInt(port);
                    connection = RouterSockets.connect(ip, portNumber);
                    connection.login(username, password);
                }

                // حساب المتبقي الحالي (بايت) من النص المحلي
                long currentRemaining = parseBytes(user.remaining);
                long newLimit;
                if (extraBytes > 0) {
                    // نضيف extraBytes إلى الحد الحالي (المتبقي) => إشارة أنك تريد زيادة الحد الإجمالي بمقدار extraBytes
                    newLimit = currentRemaining + extraBytes;
                } else {
                    // إن لم تُعطَ بيانات إضافية، نترك الحد بدون تغيير (أو يمكن جعله 0)
                    newLimit = parseBytes(user.limit); // نأخذ الحد الحالي المعروض
                }

                // نبني أمر set: نحدّث limit-bytes-total، limit-uptime (إن days>0)، ونصفّر العدادات
                StringBuilder cmd = new StringBuilder();
                cmd.append("/ip/hotspot/user/set .id=").append(user.id)
                        .append(" limit-bytes-total=").append(newLimit);

                if (days > 0) {
                    // صيغة الأيام في RouterOS عادة مثل "30d"
                    cmd.append(" limit-uptime=").append(days).append("d");
                }

                // تنفيذ التعديل على المستخدم
                connection.execute(cmd.toString());

                // تصفير العدادات
                connection.execute("/ip/hotspot/user/reset-counters .id=" + user.id);

                // إزالة أي جلسات نشطة للمستخدم حتى يبدأ uptime من الصفر
                try {
                    for (Map<String, String> on : connection.execute("/ip/hotspot/active/print where user=" + ArchiveRouter.quote(user.name)))
                        connection.execute("/ip/hotspot/active/remove .id=" + on.get(".id"));
                } catch (Exception ex) {
                    // لا مشكلة إن لم توجد جلسة
                }

                // تحديث محلي سريع للواجهة (بدون انتظار إعادة جلب كاملة)
                onScreen(() -> {
                    user.limit = formatBytes(newLimit);
                    user.used = formatBytes(0);
                    user.remaining = formatBytes(newLimit);
                    user.usageStatus = "unused";
                    user.uptime = "0s"; // نصيّاً نعيّن صفر
                    adapter.notifyDataSetChanged();
                    Toast.makeText(HotspotUsersActivity.this, t("تم تجديد الكرت بنجاح"), Toast.LENGTH_SHORT).show();
                });

            } catch (Exception e) {
                e.printStackTrace();
                runOnUiThread(() ->
                        Toast.makeText(HotspotUsersActivity.this, t("خطأ في التجديد: {0}", e.getMessage()), Toast.LENGTH_LONG).show()
                );
            }
        }).start();
    }

    // ------------------ حذف مستخدم واحد -------------------
    private void performDeleteUser(HotspotUser user) {
        new Thread(() -> {
            try {
                if (connection == null || !connection.isConnected()) {
                    int portNumber = TextUtils.isEmpty(port) ? 8728 : Integer.parseInt(port);
                    connection = RouterSockets.connect(ip, portNumber);
                    connection.login(username, password);
                }
                if (user.id != null && !user.id.isEmpty()) {
                    connection.execute("/ip/hotspot/user/remove .id=" + user.id);
                }
                onScreen(() -> {
                    Toast.makeText(HotspotUsersActivity.this, t("تم حذف الكرت"), Toast.LENGTH_SHORT).show();
                    getHotspotUsers();
                });
            } catch (Exception e) {
                e.printStackTrace();
                runOnUiThread(() -> Toast.makeText(HotspotUsersActivity.this, t("خطأ أثناء الحذف: {0}", e.getMessage()), Toast.LENGTH_LONG).show());
            }
        }).start();
    }

    // ------------------ حذف محدد متعدد (كما كان سابقاً) -------------------
    // ------------------ حذف محدد متعدد (مع نافذة جاري الحذف) -------------------
private void performDeleteSelected(List<HotspotUser> toDelete) {
    // إنشاء حوار "جاري الحذف..."
    onScreen(() -> {
        AlertDialog progressDialog = new AlertDialog.Builder(HotspotUsersActivity.this)
                .setView(com.kassem.skymanv2.accounting.Tr.view(getLayoutInflater().inflate(R.layout.dialog_progress, null)))
                .setCancelable(false)
                .create();
        progressDialog.show();

        new Thread(() -> {
            try {
                if (connection == null || !connection.isConnected()) {
                    int portNumber = TextUtils.isEmpty(port) ? 8728 : Integer.parseInt(port);
                    connection = RouterSockets.connect(ip, portNumber);
                    connection.login(username, password);
                }

                for (HotspotUser u : toDelete) {
                    if (u.id != null && !u.id.isEmpty()) {
                        connection.execute("/ip/hotspot/user/remove .id=" + u.id);
                    }
                }

                onScreen(() -> {
                    progressDialog.dismiss();
                    Toast.makeText(HotspotUsersActivity.this, t("تم الحذف بنجاح"), Toast.LENGTH_SHORT).show();
                    adapter.clearSelection();
                    getHotspotUsers();
                });

            } catch (Exception e) {
                e.printStackTrace();
                onScreen(() -> {
                    progressDialog.dismiss();
                    Toast.makeText(HotspotUsersActivity.this, t("خطأ أثناء الحذف: {0}", e.getMessage()), Toast.LENGTH_LONG).show();
                });
            }
        }).start();
    });
}

    // ------------------ تبديل تفعيل/تعطيل المستخدم -------------------
    private void toggleUserEnable(HotspotUser user) {
        new Thread(() -> {
            try {
                if (connection == null || !connection.isConnected()) {
                    int portNumber = TextUtils.isEmpty(port) ? 8728 : Integer.parseInt(port);
                    connection = RouterSockets.connect(ip, portNumber);
                    connection.login(username, password);
                }
                if (user.id == null || user.id.isEmpty()) throw new Exception(t(".id غير متوفر"));

                if ("active".equalsIgnoreCase(user.statusEnable)) {
                    // تعطيل
                    connection.execute("/ip/hotspot/user/set .id=" + user.id + " disabled=yes");
                } else {
                    // تفعيل
                    connection.execute("/ip/hotspot/user/set .id=" + user.id + " disabled=no");
                }

                onScreen(() -> {
                    // عكس الحالة محلياً ثم تحديث الواجهة
                    user.statusEnable = "active".equalsIgnoreCase(user.statusEnable) ? "inactive" : "active";
                    adapter.notifyDataSetChanged();
                    Toast.makeText(HotspotUsersActivity.this, t("تم تحديث حالة الكرت"), Toast.LENGTH_SHORT).show();
                });

            } catch (Exception e) {
                e.printStackTrace();
                runOnUiThread(() -> Toast.makeText(HotspotUsersActivity.this, t("خطأ أثناء التحديث: {0}", e.getMessage()), Toast.LENGTH_LONG).show());
            }
        }).start();
    }

    private List<HotspotUser> toCards(List<Map<String, String>> users) {
        List<HotspotUser> tempList = new ArrayList<>();
        for (Map<String, String> user : users) {
            String name = user.get("name");
            String profile = user.get("profile");
            String uptime = user.get("uptime");
            String comment = user.get("comment");

            String limitBytesTotal = user.get("limit-bytes-total");

            String bytesIn = user.get("bytes-in");
            String bytesOut = user.get("bytes-out");

            long limit = parseLongSafe(limitBytesTotal);
            long in = parseLongSafe(bytesIn);
            long out = parseLongSafe(bytesOut);

            long used = in + out;
            long remaining = limit > 0 ? limit - used : 0;

            String statusEnable = "true".equals(user.get("disabled")) ? "inactive" : "active";

            String usageStatus;
            if (remaining <= 0 && limit > 0) {
                usageStatus = "expired";
            } else if (used == 0) {
                usageStatus = "unused";
            } else {
                usageStatus = "used";
            }

            String id = user.get(".id");
            if (id == null) id = "";

            tempList.add(new HotspotUser(
                    name, profile, uptime,
                    formatBytes(limit), formatBytes(used),
                    formatBytes(remaining), comment,
                    statusEnable, usageStatus, id, null
            ));
        }
        return tempList;
    }

    // ------------------ الحصول على المستخدمين من الراوتر -------------------
    private void getHotspotUsers() {
        if (tvHeaderTitle != null) tvHeaderTitle.setText(t("جاري تحميل الكروت..."));
        new Thread(() -> {
            try {
                if (connection == null || !connection.isConnected()) {
                    int portNumber = TextUtils.isEmpty(port) ? 8728 : Integer.parseInt(port);
                    connection = RouterSockets.connect(ip, portNumber);
                    connection.login(username, password);
                }

                // لا نجلب /ip/firewall/connection هنا: كانت أثقل طلب ونتيجتها لا تُعرض في هذه الشاشة
                List<HotspotUser> tempList = toCards(RouterSockets.print(connection, "/ip/hotspot/user/print",
                        ".id,name,profile,uptime,comment,limit-bytes-total,bytes-in,bytes-out,disabled",
                        rows -> {
                            List<HotspotUser> some = toCards(rows);
                            onScreen(() -> {
                                userList.clear();
                                userList.addAll(some);
                                applyFilters();
                            });
                        }));

                onScreen(() -> {
                    userList.clear();
                    userList.addAll(tempList);
                    if (tvHeaderTitle != null) tvHeaderTitle.setText(t("كروت الهوتسبوت ({0})", tempList.size()));
                    applyFilters();
                });

            } catch (Exception e) {
                e.printStackTrace();
                onScreen(() -> {
                    if (tvHeaderTitle != null) tvHeaderTitle.setText(t("تعذر تحميل الكروت"));
                    Toast.makeText(HotspotUsersActivity.this, t("خطأ في الاتصال: {0}", e.getMessage()), Toast.LENGTH_LONG).show();
                });
            }
        }).start();
    }


    private void applyFilters() {
        String searchText = searchBox.getText().toString().toLowerCase().trim();
        filteredList.clear();

        for (HotspotUser user : userList) {
            boolean matchesFilter = currentFilter.equals("all") || (user.usageStatus != null && user.usageStatus.equals(currentFilter));
            boolean matchesSearch = (user.name != null && user.name.toLowerCase().contains(searchText)) ||
                    (user.profile != null && user.profile.toLowerCase().contains(searchText)) ||
                    (user.comment != null && user.comment.toLowerCase().contains(searchText));

            if (matchesFilter && matchesSearch) {
                filteredList.add(user);
            }
        }

        adapter.notifyDataSetChanged();
        tvSelectedCount.setText(t("عدد المحددة: {0}", adapter.getSelectedCount()));
    }

    // ------------------ مساعدة التحويلات -------------------
    // تحويل سلسلة مثل "12.34 GB" إلى بايت
    private long parseBytes(String value) {
        try {
            if (value == null || value.isEmpty()) return 0;
            String s = value.trim();
            String[] parts = s.split("\\s+");
            double number = Double.parseDouble(parts[0].replace(",", "."));
            String unit = parts.length > 1 ? parts[1].toUpperCase() : "";

            switch (unit) {
                case "KB": return (long) (number * 1024L);
                case "MB": return (long) (number * 1024L * 1024L);
                case "GB": return (long) (number * 1024L * 1024L * 1024L);
                case "B": return (long) number;
                default:
                    if (unit.startsWith("K")) return (long) (number * 1024L);
                    if (unit.startsWith("M")) return (long) (number * 1024L * 1024L);
                    if (unit.startsWith("G")) return (long) (number * 1024L * 1024L * 1024L);
                    return (long) number;
            }
        } catch (Exception e) {
            return 0;
        }
    }

    private long parseLongSafe(String value) {
        try {
            return (value != null && !value.isEmpty()) ? Long.parseLong(value) : 0;
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private String formatBytes(long bytes) {
        if (bytes < 1024) return bytes + " B";
        int exp = (int) (Math.log(bytes) / Math.log(1024));
        String pre = "KMGTPE".charAt(exp - 1) + "";
        return String.format(java.util.Locale.US, "%.2f %sB", bytes / Math.pow(1024, exp), pre);
    }

    private String safe(String s) { return s == null ? "" : s; }
}
