package com.kassem.skymanv2.usermanager;

import static com.kassem.skymanv2.accounting.Tr.t;

import com.kassem.skymanv2.ActivationManager;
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
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;


import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.Map;

import me.legrange.mikrotik.ApiConnection;
import com.kassem.skymanv2.RouterSockets;

public class UserManagerActivity extends com.kassem.skymanv2.Screen {

    private String ip, username, password, port;
    private ApiConnection connection;
    private RecyclerView recyclerView;
    private UserManagerAdapter adapter;
    private List<UserManagerUser> userList = new ArrayList<>();
    private List<UserManagerUser> filteredList = new ArrayList<>();
    private EditText searchBox;
    private String currentFilter = "all";
    private TextView tvSelectedCount;
    private android.widget.Button btnSelectAll;
    private android.widget.Button btnDelete;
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
          //ActivationManager.setupHeaderStatus(this);

        if (tvHeaderTitle != null) tvHeaderTitle.setText(t("إدارة مستخدمي يوزر منجر"));
        if (btnBack != null) btnBack.setOnClickListener(v -> finish());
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
        adapter = new UserManagerAdapter(filteredList,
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
            List<UserManagerUser> toDelete = adapter.getSelectedUsers();
            if (toDelete.isEmpty()) {
                Toast.makeText(this, t("لم تحدد أي كرت للحذف"), Toast.LENGTH_SHORT).show();
                return;
            }
            new AlertDialog.Builder(this)
                    .setTitle(t("تأكيد حذف"))
                    .setMessage(t("هل تريد حذف {0} كرت/كروت من اليوزر منجر؟", toDelete.size()))
                    .setNegativeButton(t("إلغاء"), null)
                    .setPositiveButton(t("حذف"), (dialog, which) -> performDeleteSelected(toDelete))
                    .show();
        });

        ip = getIntent().getStringExtra("ip");
        username = getIntent().getStringExtra("username");
        password = getIntent().getStringExtra("password");
        port = getIntent().getStringExtra("port");

        if (ip != null && username != null && password != null) {
            getUserManagerUsers();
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

    // ... (الواردات والحقول تبقى كما هي) ...

    private volatile int loadSeq; // رقم آخر تحميل: نتجاهل نتائج تحميل أقدم منه

    /**
     * الكروت تظهر أولاً، ثم يُكمل الاستهلاك.
     * في الإصدار 7 يأتي الاستهلاك بأمر منفصل، فلا نجعل القائمة تنتظره.
     */
    private void getUserManagerUsers() {
        int seq = ++loadSeq;
        if (progressDialog == null) progressDialog = new ProgressDialog(this);
        progressDialog.setMessage(t("جاري تحميل الكروت..."));
        progressDialog.show();

        new Thread(() -> {
            try {
                if (connection == null || !connection.isConnected()) {
                    int portNumber = TextUtils.isEmpty(port) ? 8728 : Integer.parseInt(port);
                    connection = RouterSockets.connect(ip, portNumber);
                    connection.login(username, password);
                }
                try {
                    connection.execute("/user-manager/user/print count-only");
                    rootPath = "/user-manager"; isVersion7 = true;
                } catch (Exception e) {
                    if (!connection.isConnected()) throw e;
                    rootPath = "/tool/user-manager"; isVersion7 = false;
                }

                Map<String, Long> limitBytes = new HashMap<>();
                Map<String, String> limitUptime = new HashMap<>(), profileLimit = new HashMap<>(), validity = new HashMap<>();
                Map<String, List<Map<String, String>>> attached = new HashMap<>();
                String limits = isVersion7 ? "/user-manager" : "/tool/user-manager/profile"; // مكان الحدود يختلف بين الإصدارين
                for (Map<String, String> m : RouterSockets.print(connection, limits + "/limitation/print", "name,transfer-limit,uptime-limit")) {
                    limitBytes.put(m.get("name"), parseMikrotikBytes(m.get("transfer-limit")));
                    limitUptime.put(m.get("name"), m.get("uptime-limit"));
                }
                for (Map<String, String> m : RouterSockets.print(connection, limits + "/profile-limitation/print", "profile,limitation"))
                    profileLimit.put(m.get("profile"), m.get("limitation"));
                if (isVersion7) {
                    for (Map<String, String> m : RouterSockets.print(connection, "/user-manager/profile/print", "name,validity"))
                        validity.put(m.get("name"), m.get("validity"));
                    started.clear();
                    live.clear();
                    for (Map<String, String> m : RouterSockets.print(connection, "/user-manager/user-profile/print", ".id,user,profile,state,end-time")) {
                        attached.computeIfAbsent(m.get("user"), k -> new ArrayList<>()).add(m);
                    }
                }
                Function<List<Map<String, String>>, List<Row>> toRows = rows -> {
                    List<Row> list = new ArrayList<>(rows.size());
                    for (Map<String, String> m : rows) {
                        Row r = new Row();
                        String name = isVersion7 ? m.get("name") : m.get("username");
                        String profile = m.get("actual-profile");
                        com.kassem.skymanv2.accounting.Um7.Pack pack = isVersion7 ? com.kassem.skymanv2.accounting.Um7.pack(attached.get(name), validity, m.get("comment")) : null;
                        if (pack != null) {
                            if (!pack.profile.isEmpty()) profile = pack.profile;
                            started.put(name, pack.since);
                            if (pack.live) live.add(name);
                        }
                        if (!isVersion7) {
                            r.used = parseLongSafe(m.get("download-used")) + parseLongSafe(m.get("upload-used"));
                            r.seconds = parseMikrotikTimeToSeconds(m.get("uptime-used"));
                        }
                        String lim = profileLimit.get(profile);
                        if (lim != null) {
                            Long b = limitBytes.get(lim);
                            r.limit = b == null ? 0 : b;
                            r.uptimeLimit = limitUptime.get(lim);
                            // تعبئة تراكمية: الباقي قبلها فوق حدود الباقة
                            if (pack != null && r.limit > 0) r.limit += pack.bytes;
                            if (pack != null && pack.seconds > 0 && parseMikrotikTimeToSeconds(r.uptimeLimit) > 0)
                                r.uptimeLimit = formatSecondsToReadable(parseMikrotikTimeToSeconds(r.uptimeLimit) + pack.seconds).replace(" ", "");
                        }
                        if (pack != null) r.meter = pack.meter;
                        r.none = pack != null ? pack.profile.isEmpty() : profile == null || profile.isEmpty();
                        r.user = new UserManagerUser(name, r.none ? t("بلا باقة") : profile != null ? profile : "Default", "", r.none ? "0 B" : r.limit > 0 ? formatBytes(r.limit) : t("غير محدود"), "", "",
                                m.get("comment"), "true".equals(m.get("disabled")) ? "inactive" : "active", "", m.get(".id"));
                        if (isVersion7) {
                            // لا نعرض صفراً مؤقتاً حتى لا يُحذف كرت مستعمل على أنه غير مستعمل
                            r.user.usageStatus = "loading";
                            r.user.used = r.user.remaining = r.user.uptime = t("جاري الحساب...");
                        } else r.show();
                        list.add(r);
                    }
                    return list;
                };
                List<Row> list = toRows.apply(RouterSockets.print(connection, rootPath + "/user/print", isVersion7
                        ? ".id,name,comment,disabled"
                        : ".id,username,comment,disabled,actual-profile,download-used,upload-used,uptime-used", rows -> {
                    List<Row> some = toRows.apply(rows);
                    onScreen(() -> {
                        if (seq != loadSeq) return;
                        userList.clear();
                        for (Row r : some) userList.add(r.user);
                        title(t("جاري تحميل بقية الكروت..."));
                        applyFilters();
                        hideProgress();
                    });
                }));
                onScreen(() -> {
                    if (seq != loadSeq) return;
                    userList.clear();
                    for (Row r : list) userList.add(r.user);
                    title(isVersion7 ? t("الكروت ({0}) — جاري حساب الاستهلاك", list.size()) : t("كروت اليوزر منجر ({0})", list.size()));
                    applyFilters();
                    hideProgress();
                });
                loadSessions(seq, list);
            } catch (Exception e) {
                onScreen(() -> {
                    if (seq != loadSeq) return;
                    hideProgress();
                    title(t("تعذر تحميل الكروت"));
                    Toast.makeText(this, t("خطأ في التحميل: {0}", e.getMessage()), Toast.LENGTH_LONG).show();
                });
            }
        }).start();
    }

    /** متى بدأت باقة كل كرت: اليوزر منجر 7 لا يحسب الجلسات التي قبلها، فالكرت المجدد ليس منتهياً. */
    private final Map<String, Long> started = new java.util.concurrent.ConcurrentHashMap<>();

    /** كروت يقبل اليوزر منجر 7 دخولها الآن. */
    private final Set<String> live = java.util.concurrent.ConcurrentHashMap.newKeySet();

    private void loadSessions(int seq, List<Row> list) {
        if (isVersion7) { usage7(seq, list); return; }
        // الإصدار 6 يعطي الاستهلاك مع الكرت، فنحتاج المتصلين الآن فقط
        Set<String> online = new HashSet<>();
        try {
            for (Map<String, String> s : RouterSockets.print(connection, "/tool/user-manager/session/print where active=true", "user")) online.add(s.get("user"));
        } catch (Exception e) { return; } // القائمة كاملة بدونها
        onScreen(() -> {
            if (seq != loadSeq) return;
            for (Row r : list) { r.connected = online.contains(r.user.name); r.show(); }
            applyFilters();
        });
    }

    /**
     * عداد الراوتر يعطي مجموع الكرت فوراً، لكنه يشمل باقاته السابقة. ما استُهلك قبل الباقة الحالية لا يتغير،
     * فنحسبه من سجل الجلسات مرة واحدة ونحفظه في الهاتف، ولا نقرأ السجل بعدها إلا لكرت جديد أو مجدد.
     */
    private void usage7(int seq, List<Row> list) {
        String prefix = ip + ":" + (TextUtils.isEmpty(port) ? "8728" : port) + "|";
        android.content.SharedPreferences saved = getSharedPreferences("UmUsageBefore", MODE_PRIVATE);
        try {
            List<String> ids = new ArrayList<>();
            for (Row r : list) ids.add(r.user.id);
            Map<String, long[]> first = com.kassem.skymanv2.accounting.RouterOps.totals(connection, ids);
            List<Row> check = new ArrayList<>();
            Map<Row, long[]> before = new HashMap<>();
            for (Row r : list) {
                long[] t = first == null ? null : first.get(r.user.id);
                Long s = started.get(r.user.name);
                r.since = s == null ? 0 : s;
                if (t == null) { check.add(r); continue; }
                r.total = new long[]{t[0] + t[1], t[2]};
                r.connected = t[3] > 0;
                if (com.kassem.skymanv2.accounting.Um7.over(t, r.meter)) { before.put(r, new long[]{r.meter[0] + r.meter[1], r.meter[2]}); continue; }
                // باقة محدودة لا نعرف متى بدأت: نبحث عن تعبئتها في سجل المحاسبة
                r.lookup = r.since == 0 && r.total[0] + r.total[1] > 0 && (r.limit > 0 || parseMikrotikTimeToSeconds(r.uptimeLimit) > 0);
                if (r.lookup) { check.add(r); continue; }
                long[] b = r.since == 0 || r.total[0] + r.total[1] == 0 ? new long[2] : saved(saved.getString(prefix + r.user.name, ""), r);
                if (b == null) check.add(r); else before.put(r, b);
            }
            Map<Row, long[]> exact = new HashMap<>(before); // نسخة للشاشة: الخيط يكمل ويغير الأصل
            int left = check.size();
            onScreen(() -> {
                if (seq != loadSeq) return;
                for (Row r : list) {
                    long[] b = exact.get(r);
                    if (b != null) { r.used = r.total[0] - b[0]; r.seconds = r.total[1] - b[1]; r.show(); }
                    else if (r.total != null) r.unsure(t("جاري التدقيق"));
                }
                title(left == 0 ? t("كروت اليوزر منجر ({0})", list.size()) : t("الكروت ({0}) — تدقيق {1} كرت", list.size(), left));
                applyFilters();
            });
            save(saved, prefix, list, before);
            if (check.isEmpty()) return;

            boolean lookup = false;
            for (Row r : check) lookup |= r.lookup;
            if (lookup) {
                Map<String, Long> refills = com.kassem.skymanv2.accounting.RefillLog.times(this, connection, ip, port);
                before.clear();
                for (java.util.Iterator<Row> i = check.iterator(); i.hasNext(); ) {
                    Row r = i.next();
                    if (!r.lookup) continue;
                    r.since = refills.getOrDefault(r.user.name, 0L);
                    started.put(r.user.name, r.since);
                    long[] b = r.since == 0 ? new long[2] : saved(saved.getString(prefix + r.user.name, ""), r);
                    if (b != null) { before.put(r, b); i.remove(); }
                }
                Map<Row, long[]> known = new HashMap<>(before);
                boolean end = check.isEmpty();
                onScreen(() -> {
                    if (seq != loadSeq) return;
                    for (Map.Entry<Row, long[]> k : known.entrySet()) {
                        Row r = k.getKey();
                        r.used = r.total[0] - k.getValue()[0]; r.seconds = r.total[1] - k.getValue()[1];
                        show7(r);
                    }
                    if (end) title(t("كروت اليوزر منجر ({0})", list.size()));
                    applyFilters();
                });
                if (end) return;
            }

            // الأحدث أولاً: الكرت المعبأ قريباً يكتمل بعد دفعة أو دفعتين
            Map<String, long[]> recent = new HashMap<>();
            try {
                com.kassem.skymanv2.accounting.SessionTail.read(connection, () -> seq != loadSeq, rows -> {
                    long oldest = Long.MAX_VALUE;
                    for (int i = 0; i < rows.size(); i++) {
                        Map<String, String> s = rows.get(i);
                        long at = com.kassem.skymanv2.accounting.RouterOps.epoch(s.get("started")), since = started.getOrDefault(s.get("user"), 0L);
                        if (at == 0) throw new IllegalStateException(t("تاريخ غير معروف"));
                        // آخر الدفعة كلها أقدم، لا جلسة واحدة بساعة خاطئة
                        if (i >= rows.size() - 5) oldest = oldest == Long.MAX_VALUE ? at : Math.max(oldest, at);
                        if (at < since) continue;
                        long[] u = recent.computeIfAbsent(s.get("user"), k -> new long[2]);
                        u[0] += parseMikrotikBytes(s.get("download")) + parseMikrotikBytes(s.get("upload"));
                        u[1] += parseMikrotikTimeToSeconds(s.get("uptime"));
                    }
                    List<Row> ready = new ArrayList<>();
                    for (Row r : check) if (rows.size() >= 5 && r.total != null && r.since > oldest) ready.add(r);
                    if (!ready.isEmpty()) try { finish(seq, saved, prefix, list, check, ready, recent); } catch (Exception e) { throw new IllegalStateException(e); }
                    return check.isEmpty();
                });
            } catch (Exception e) {
                if (!connection.isConnected()) throw e; // وإلا نقرأ السجل كاملاً
            }
            if (check.isEmpty() || seq != loadSeq) return;

            Map<String, long[]> now = new HashMap<>(), old = new HashMap<>(); // المستخدم ← {بايت، ثوانٍ} في الباقة الحالية وقبلها
            for (Map<String, String> s : RouterSockets.print(connection, "/user-manager/session/print", "user,download,upload,uptime,started", rows -> {}, () -> seq != loadSeq)) {
                Long since = started.get(s.get("user"));
                boolean earlier = since != null && since > 0 && com.kassem.skymanv2.accounting.RouterOps.epoch(s.get("started")) < since;
                long[] u = (earlier ? old : now).computeIfAbsent(s.get("user"), k -> new long[2]);
                u[0] += parseMikrotikBytes(s.get("download")) + parseMikrotikBytes(s.get("upload"));
                u[1] += parseMikrotikTimeToSeconds(s.get("uptime"));
            }
            if (seq != loadSeq) return;
            ids.clear();
            for (Row r : check) if (r.total != null) ids.add(r.user.id);
            Map<String, long[]> last = ids.isEmpty() ? null : com.kassem.skymanv2.accounting.RouterOps.totals(connection, ids);
            before.clear();
            for (Row r : check) {
                long[] u = now.getOrDefault(r.user.name, new long[2]), o = old.getOrDefault(r.user.name, new long[2]), t = last == null ? null : last.get(r.user.id);
                r.checked = u;
                if (r.total == null) { r.connected = now.containsKey(r.user.name); continue; }
                if (t == null) continue;
                // المتصل يستهلك أثناء القراءة، فالفرق بين العدادين يحدد أدنى وأعلى قيمة ممكنة لما قبل الباقة
                long[] end = {t[0] + t[1], t[2]}, b = new long[2];
                for (int i = 0; i < 2; i++) b[i] = Math.max(0, Math.max(r.total[i] - u[i], Math.min(end[i] - u[i], o[i])));
                before.put(r, b);
            }
            save(saved, prefix, list, before);
            onScreen(() -> {
                if (seq != loadSeq) return;
                for (Row r : check) { r.used = r.checked[0]; r.seconds = r.checked[1]; show7(r); }
                title(t("كروت اليوزر منجر ({0})", list.size()));
                applyFilters();
            });
        } catch (Exception e) {
            onScreen(() -> {
                if (seq != loadSeq) return;
                for (Row r : list) {
                    if (!r.user.usageStatus.equals("loading")) continue;
                    if (r.total != null) r.unsure(t("قد يشمل باقة سابقة"));
                    else r.user.used = r.user.remaining = r.user.uptime = t("غير متاح");
                }
                title(t("كروت اليوزر منجر ({0})", list.size()));
                Toast.makeText(this, t("تعذر تدقيق الاستهلاك: {0}", e.getMessage()), Toast.LENGTH_LONG).show();
                applyFilters();
            });
        }
    }

    /** كروت عُرفت كل جلساتها منذ بدء باقتها: نعرضها ونخرجها من قائمة التدقيق. */
    private void finish(int seq, android.content.SharedPreferences saved, String prefix, List<Row> list, List<Row> check, List<Row> ready, Map<String, long[]> used) throws Exception {
        List<String> ids = new ArrayList<>();
        for (Row r : ready) { r.checked = used.getOrDefault(r.user.name, new long[2]).clone(); ids.add(r.user.id); }
        Map<String, long[]> last = com.kassem.skymanv2.accounting.RouterOps.totals(connection, ids);
        Map<Row, long[]> before = new HashMap<>();
        for (Row r : ready) {
            long[] t = last == null ? null : last.get(r.user.id);
            // نحفظ ما قبل الباقة فقط إن لم يتحرك العداد أثناء القراءة، وإلا نعيد الحساب في المرة القادمة
            if (t != null && t[0] + t[1] == r.total[0] && t[2] == r.total[1] && r.total[0] >= r.checked[0] && r.total[1] >= r.checked[1])
                before.put(r, new long[]{r.total[0] - r.checked[0], r.total[1] - r.checked[1]});
        }
        save(saved, prefix, list, before);
        check.removeAll(ready);
        int left = check.size();
        onScreen(() -> {
            if (seq != loadSeq) return;
            for (Row r : ready) { r.used = r.checked[0]; r.seconds = r.checked[1]; show7(r); }
            title(left == 0 ? t("كروت اليوزر منجر ({0})", list.size()) : t("الكروت ({0}) — تدقيق {1} كرت", list.size(), left));
            applyFilters();
        });
    }

    /** الراوتر يقبل الكرت لكن حسابنا يقول إنه منتهٍ: عُبئ من مكان لا نعرفه، فنصدق الراوتر. */
    private void show7(Row r) {
        r.show();
        if (r.lookup && r.user.usageStatus.equals("expired") && live.contains(r.user.name)) {
            r.user.usageStatus = "loading";
            r.user.used += t(" (يشمل باقات سابقة)");
            r.user.remaining = t("معبأ، المتبقي غير معروف");
        }
    }

    /** المحفوظ لهذا الكرت بصيغة "بداية الباقة|بايت|ثوانٍ"، أو null إن كان لباقة أخرى أو أكبر من العداد. */
    private static long[] saved(String s, Row r) {
        String[] p = s.split("\\|");
        if (p.length != 3 || !p[0].equals(String.valueOf(r.since))) return null;
        long[] b = {Long.parseLong(p[1]), Long.parseLong(p[2])};
        return b[0] > r.total[0] || b[1] > r.total[1] ? null : b;
    }

    private static void save(android.content.SharedPreferences saved, String prefix, List<Row> list, Map<Row, long[]> before) {
        android.content.SharedPreferences.Editor e = saved.edit();
        Set<String> names = new HashSet<>();
        for (Row r : list) names.add(prefix + r.user.name);
        for (String k : saved.getAll().keySet()) if (k.startsWith(prefix) && !names.contains(k)) e.remove(k); // كروت حُذفت
        for (Map.Entry<Row, long[]> b : before.entrySet())
            if (b.getKey().since > 0) e.putString(prefix + b.getKey().user.name, b.getKey().since + "|" + b.getValue()[0] + "|" + b.getValue()[1]);
        e.apply();
    }

    private void title(String s) { if (tvHeaderTitle != null) tvHeaderTitle.setText(s); }
    private void hideProgress() { if (progressDialog != null && !isDestroyed()) progressDialog.dismiss(); }

    /** كرت مع أرقامه الخام. */
    private static final class Row {
        UserManagerUser user;
        long used, limit, seconds;
        String uptimeLimit;
        boolean connected, lookup;
        boolean none;          // بلا باقة: الراوتر يرفض دخوله
        long since;            // بداية الباقة الحالية، 0 إن كانت بلا مدة
        long[] meter;          // قراءة العداد عند التعبئة
        long[] total, checked; // {بايت، ثوانٍ}: عداد الراوتر منذ إنشاء الكرت، والباقة الحالية من السجل

        /** مجموع قد يشمل باقة سابقة: نعرضه مع التنبيه، ولا نصنف الكرت منتهياً أو غير مستعمل حتى لا يُحذف خطأً. */
        void unsure(String why) {
            used = total[0]; seconds = total[1];
            show();
            user.usageStatus = "loading";
            user.used += " (" + why + ")";
            if (limit > 0) user.remaining += " (" + why + ")";
        }

        void show() {
            long maxSeconds = parseMikrotikTimeToSeconds(uptimeLimit);
            boolean finished = none || (limit > 0 && used >= limit) || (maxSeconds > 0 && seconds >= maxSeconds);
            user.usageStatus = finished ? "expired" : connected || seconds > 0 || used > 1024 ? "used" : "unused";
            boolean timed = uptimeLimit != null && !uptimeLimit.equals("unlimited") && !uptimeLimit.equals("0s");
            user.uptime = formatSecondsToReadable(seconds) + (timed ? " / " + uptimeLimit : "");
            user.used = formatBytes(used);
            user.remaining = none ? "0 B" : limit > 0 ? formatBytes(Math.max(0, limit - used)) : t("غير محدود");
        }
    }


// أضف هذه الدالة المساعدة أيضاً (تأكد من وجود java.util.regex.* فوق)
// دالة مساعدة لتحويل وقت ميكروتك إلى ثواني للجمع (v7)

private static final java.util.regex.Pattern TIME = java.util.regex.Pattern.compile("(\\d+)([wdhms])");

private static long parseMikrotikTimeToSeconds(String time) {
    if (time == null || time.isEmpty() || time.equals("none") || time.equals("0s")) return 0;
    long totalSeconds = 0;
    try {
        if (time.contains(":") && !time.contains("d") && !time.contains("w")) {
            String[] parts = time.split(":");
            return Long.parseLong(parts[0]) * 3600 + Long.parseLong(parts[1]) * 60 + (long) Double.parseDouble(parts[2]);
        }
        java.util.regex.Matcher m = TIME.matcher(time.toLowerCase());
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
private static String formatSecondsToReadable(long totalSeconds) {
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
        loading.setMessage(t("جاري جلب البروفايلات..."));
        loading.show();

        new Thread(() -> {
            try {
                String profilePath = isVersion7 ? "/user-manager/profile/print" : "/tool/user-manager/profile/print";
                List<Map<String, String>> profiles = connection.execute(profilePath);
                List<String> profileNames = new ArrayList<>();
                for (Map<String, String> p : profiles)
                    if (!com.kassem.skymanv2.accounting.UmArchive.isLeftover(p.get("name")) || p.get("name").equals(user.profile)) profileNames.add(p.get("name")); // باقته الحالية تبقى مختارة

                onScreen(() -> {
                    loading.dismiss();
                    View view = com.kassem.skymanv2.accounting.Tr.view(getLayoutInflater().inflate(R.layout.dialog_edit_card, null));
                    EditText etCardName = view.findViewById(R.id.etCardName);
                    EditText etPassword = view.findViewById(R.id.etPassword);
                    Spinner spProfile = view.findViewById(R.id.spProfile);
                    EditText etComment = view.findViewById(R.id.etComment);

                    etCardName.setText(user.name);
                    etComment.setText(com.kassem.skymanv2.accounting.Um7.shown(user.comment));

                    ArrayAdapter<String> pAdapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, profileNames);
                    pAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
                    spProfile.setAdapter(pAdapter);
                    int pPos = pAdapter.getPosition(user.profile);
                    if (pPos >= 0) spProfile.setSelection(pPos);

                    new AlertDialog.Builder(this).setTitle(t("تعديل حساب")).setView(com.kassem.skymanv2.accounting.Press.watch(view))
                            .setPositiveButton(t("موافق"), (d, w) -> {
                                updateUserManagerUser(user, etCardName.getText().toString(), etPassword.getText().toString(), 
                                                      spProfile.getSelectedItem() == null ? safe(user.profile) : spProfile.getSelectedItem().toString(), etComment.getText().toString());
                            }).setNegativeButton(t("إلغاء"), null).show();
                });
            } catch (Exception e) { onScreen(() -> { loading.dismiss(); failed(e); }); }
        }).start();
    }

    private void renewUM7Accumulative(UserManagerUser user, String selectedProfile, String packageSize) {
    ProgressDialog pd = new ProgressDialog(this);
    pd.setMessage(t("جاري التجديد وتحديث الملاحظة..."));
    pd.show();

    new Thread(() -> {
        try {
            com.kassem.skymanv2.accounting.RouterOps.assignUm(connection, isVersion7, user.id, user.name, selectedProfile);

            onScreen(() -> {
                pd.dismiss();
                Toast.makeText(this, t("تم تجديد الكرت بنجاح بباقة: {0}", selectedProfile), Toast.LENGTH_SHORT).show();
                getUserManagerUsers(); // تحديث القائمة الرئيسية
            });
        } catch (Exception e) {
            onScreen(() -> {
                pd.dismiss();
                Toast.makeText(this, t("فشل التجديد: {0}", e.getMessage()), Toast.LENGTH_LONG).show();
            });
        }
    }).start();
}


       private void performDeleteSelected(List<UserManagerUser> toDelete) {
        ProgressDialog pd = new ProgressDialog(this);
        pd.setMessage(t("جاري الحذف..."));
        pd.show();

        new Thread(() -> {
            try {
                for (UserManagerUser u : toDelete) {
                    if (isVersion7) {
                        List<Map<String, String>> old = connection.execute("/user-manager/user-profile/print where user=" + com.kassem.skymanv2.ArchiveRouter.quote(u.name));
                        for (Map<String, String> o : old) connection.execute("/user-manager/user-profile/remove .id=" + o.get(".id"));
                        connection.execute("/user-manager/user/remove .id=" + u.id);
                    } else {
                        connection.execute("/tool/user-manager/user/remove .id=" + u.id);
                    }
                }
                onScreen(() -> { pd.dismiss(); adapter.clearSelection(); getUserManagerUsers(); });
            } catch (Exception e) { onScreen(() -> { pd.dismiss(); failed(e); getUserManagerUsers(); }); }
        }).start();
    }

    private void toggleUserEnable(UserManagerUser user) {
        new Thread(() -> {
            try {
                String val = "active".equalsIgnoreCase(user.statusEnable) ? "yes" : "no";
                String path = isVersion7 ? "/user-manager/user/set" : "/tool/user-manager/user/set";
                connection.execute(path + " .id=" + user.id + " disabled=" + val);
                onScreen(() -> {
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
        if (Character.isDigit(s.charAt(s.length() - 1)) && s.indexOf('.') < 0) return Long.parseLong(s); // الحالة المعتادة، بلا تعابير نمطية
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
   private static final ThreadLocal<java.text.DecimalFormat> SIZE = ThreadLocal.withInitial(() -> new java.text.DecimalFormat("#,##0.##", java.text.DecimalFormatSymbols.getInstance(java.util.Locale.US)));

   private static String formatBytes(long bytes) {
    if (bytes <= 0) return "0 B";
    final String[] units = new String[] { "B", "KB", "MB", "GB", "TB" };
    int digitGroups = (int) (Math.log10(bytes) / Math.log10(1024));
    return SIZE.get().format(bytes / Math.pow(1024, digitGroups)) + " " + units[digitGroups];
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
        onScreen(() -> {
            adapter.notifyDataSetChanged();
            if (tvSelectedCount != null) tvSelectedCount.setText(t("عدد المحددة: {0}", adapter.getSelectedCount()));
        });
    }

    private void failed(Exception e) { Toast.makeText(this, t("لم تكتمل العملية: {0}", com.kassem.skymanv2.Routers.why(e)), Toast.LENGTH_LONG).show(); }

    private String safe(String s) { return s == null ? "" : s; }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        loadSeq++;
        if (progressDialog != null) progressDialog.dismiss();
        new Thread(() -> {
            try { if (connection != null) connection.close(); } catch (Exception ignored) {}
        }).start();
    }

private void updateUserManagerUser(UserManagerUser user, String newName, String newPass, String newProfile, String newComment) {
    new Thread(() -> {
        try {
            String cmd = rootPath + "/user/set .id=" + user.id + (isVersion7 ? " name=" : " username=") + com.kassem.skymanv2.ArchiveRouter.quote(newName) + " comment=" + com.kassem.skymanv2.ArchiveRouter.quote(com.kassem.skymanv2.accounting.Um7.restore(newComment, user.comment));
            if (!newPass.isEmpty()) cmd += " password=" + com.kassem.skymanv2.ArchiveRouter.quote(newPass);
            connection.execute(cmd);
            if (!newProfile.equals(user.profile)) com.kassem.skymanv2.accounting.RouterOps.assignUm(connection, isVersion7, null, newName, newProfile);

            onScreen(() -> {
                Toast.makeText(this, t("تم تحديث البيانات بنجاح"), Toast.LENGTH_SHORT).show();
                getUserManagerUsers(); // إعادة جلب البيانات لتحديث الشاشة
            });
        } catch (Exception e) {
            runOnUiThread(() -> Toast.makeText(this, t("خطأ في التحديث: {0}", e.getMessage()), Toast.LENGTH_LONG).show());
        }
    }).start();
}
private void showItemPopupMenu(UserManagerUser user) {
    int pos = filteredList.indexOf(user);
    View anchor = (pos >= 0 && recyclerView.getLayoutManager() != null)
            ? recyclerView.getLayoutManager().findViewByPosition(pos)
            : recyclerView;

    PopupMenu popup = new PopupMenu(this, anchor, Gravity.END);
    popup.getMenu().add(0, 1, 0, t("تجديد الاشتراك"));
    if (!Session.isDistributor()) {
    popup.getMenu().add(0, 2, 1, t("تعديل الكرت"));
    popup.getMenu().add(0, 3, 2, t("حذف"));
    
    String toggleText = ("active".equalsIgnoreCase(user.statusEnable) ? t("تعطيل") : t("تفعيل"));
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
                        .setTitle(t("تأكيد الحذف"))
                        .setMessage(t("هل أنت متأكد من حذف الكرت: {0}؟", user.name))
                        .setNegativeButton(t("إلغاء"), null)
                        .setPositiveButton(t("حذف الآن"), (d, w) -> performDeleteUser(user))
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
    progressDialog.setMessage(t("جاري جلب الباقات..."));
    onScreen(() -> progressDialog.show());

    new Thread(() -> {
        try {
            // كشف المسار الصحيح بناءً على الإصدار
            String pPath = isVersion7 ? "/user-manager/profile/print" : "/tool/user-manager/profile/print";
            List<Map<String, String>> profiles = connection.execute(pPath);
            
            List<String> profileNames = new ArrayList<>();
            for (Map<String, String> p : profiles) {
                if (p.get("name") != null && !com.kassem.skymanv2.accounting.UmArchive.isLeftover(p.get("name"))) profileNames.add(p.get("name"));
            }

            onScreen(() -> {
                if (progressDialog != null) progressDialog.dismiss();
                String[] items = profileNames.toArray(new String[0]);
                new AlertDialog.Builder(this)
                        .setTitle(t("اختر بروفايل للتجديد"))
                        .setItems(items, (dialog, which) -> {
                            // تنفيذ التجديد الذكي
                            performFinalRenew(user, items[which]); 
                        })
                        .setNegativeButton(t("إلغاء"), null)
                        .show();
            });
        } catch (Exception e) {
            onScreen(() -> {
                if (progressDialog != null) progressDialog.dismiss();
                Toast.makeText(this, t("خطأ في الاتصال: {0}", e.getMessage()), Toast.LENGTH_SHORT).show();
            });
        }
    }).start();
}

    
        private void performFinalRenew(UserManagerUser user, String profileName) {
    new Thread(() -> {
        try {
            com.kassem.skymanv2.accounting.RouterOps.refill(connection, "um", user.name, 0, 0, profileName,
                    () -> com.kassem.skymanv2.accounting.RefillLog.times(this, connection, ip, port));

            onScreen(() -> {
                Toast.makeText(this, t("تم التجديد بنجاح: {0}", profileName), Toast.LENGTH_SHORT).show();
                getUserManagerUsers(); // تحديث القائمة فوراً
            });
        } catch (Exception e) {
            // قد يكون التجديد تم قبل انقطاع الرد، فنعرض السبب ونحدّث القائمة ليرى الحالة الفعلية
            onScreen(() -> { failed(e); getUserManagerUsers(); });
        }
    }).start();
}


private void performDeleteUser(UserManagerUser user) {
    new Thread(() -> {
        try {
            // التأكد من الاتصال بالسيرفر
            if (connection == null || !connection.isConnected()) {
                int portNumber = TextUtils.isEmpty(port) ? 8728 : Integer.parseInt(port);
                connection = RouterSockets.connect(ip, portNumber);
                connection.login(username, password);
            }

            if (isVersion7) {
                // منطق إصدار 7: تنظيف سجلات الربط أولاً لضمان حذف نظيف
                try {
                    List<Map<String, String>> profiles = connection.execute("/user-manager/user-profile/print where user=" + com.kassem.skymanv2.ArchiveRouter.quote(user.name));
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

            onScreen(() -> {
                Toast.makeText(UserManagerActivity.this, t("تم حذف الكرت بنجاح"), Toast.LENGTH_SHORT).show();
                getUserManagerUsers(); // تحديث القائمة
            });

        } catch (Exception e) {
            runOnUiThread(() -> Toast.makeText(UserManagerActivity.this, t("خطأ أثناء الحذف: {0}", e.getMessage()), Toast.LENGTH_LONG).show());
        }
    }).start();
}


}