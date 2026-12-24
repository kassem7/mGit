package com.kassem.skymanv2;

import android.app.AlertDialog;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.Menu;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.ProgressBar;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.snackbar.Snackbar;
import com.kassem.skymanv2.accounting.CardInfo;
import com.kassem.skymanv2.accounting.RouterOps;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import me.legrange.mikrotik.ApiConnection;

/** أرشيف كروت الهوتسبوت: نسخ محفوظة على الجوال تُعدل دون اتصال ثم تُستعاد إلى الراوتر. */
public class ArchiveHotspotActivity extends AppCompatActivity implements ArchiveAdapter.Listener {
    private static final long GB = 1L << 30, MB = 1L << 20;

    private String ip, username, password, port;
    private ArchiveDatabaseHelper db;
    private ArchiveAdapter adapter;
    private RecyclerView rvCards;
    private TextView tvStatus, tvStats, tvFolder, progressText;
    private CheckBox chkAll;
    private Spinner spProfile;
    private AlertDialog progress;
    private long folder = -1;
    private List<String> routerProfiles = Collections.singletonList("default");
    private final Map<ArchiveAdapter.Filter, TextView> chips = new EnumMap<>(ArchiveAdapter.Filter.class);

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_archive_hotspot);
        ip = getIntent().getStringExtra("ip");
        username = getIntent().getStringExtra("username");
        password = getIntent().getStringExtra("password");
        port = getIntent().getStringExtra("port");

        db = new ArchiveDatabaseHelper(this);
        tvStatus = findViewById(R.id.tvConnectionStatus);
        tvStats = findViewById(R.id.tvStats);
        tvFolder = findViewById(R.id.tvCurrentFolderName);
        chkAll = findViewById(R.id.chkSelectAll);
        spProfile = findViewById(R.id.spNewProfile);
        rvCards = findViewById(R.id.rvCards);
        adapter = new ArchiveAdapter(this);
        rvCards.setLayoutManager(new LinearLayoutManager(this));
        rvCards.setAdapter(adapter);
        buildChips();
        setupSwipeToDelete();

        findViewById(R.id.btnBack).setOnClickListener(v -> finish());
        findViewById(R.id.btnOpenArchive).setOnClickListener(v -> showFolders());
        findViewById(R.id.btnOpenFoldersList).setOnClickListener(v -> showFolders());
        findViewById(R.id.btnSyncAll).setOnClickListener(v -> pull("سحب كامل", ""));
        findViewById(R.id.btnSync500).setOnClickListener(v -> pull("سحب 500", "500"));
        findViewById(R.id.btnRestore).setOnClickListener(v -> { if (some()) restore(adapter.selected()); });
        findViewById(R.id.btnDelete).setOnClickListener(v -> { if (some()) confirmDelete(adapter.selected()); });
        findViewById(R.id.btnUpdateProfile).setOnClickListener(v -> updateProfiles());
        findViewById(R.id.btnShare).setOnClickListener(v -> { if (some()) share(adapter.selected()); });
        // نقرة المستخدم فقط، حتى لا يمسح تحديثنا للخانة ما حدده
        chkAll.setOnClickListener(v -> adapter.selectAll(chkAll.isChecked()));
        ((EditText) findViewById(R.id.etSearch)).addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { adapter.setQuery(s.toString()); }
            @Override public void afterTextChanged(Editable s) {}
        });
        showLatestFolder();
        checkConnection();
    }

    // ---------------- الحالة والأعداد ----------------

    private void buildChips() {
        LinearLayout row = findViewById(R.id.filterRow);
        for (ArchiveAdapter.Filter f : ArchiveAdapter.Filter.values()) {
            TextView t = new TextView(this);
            t.setTextSize(12);
            t.setTypeface(null, android.graphics.Typeface.BOLD);
            t.setPadding(dp(10), dp(6), dp(10), dp(6));
            t.setOnClickListener(v -> adapter.setFilter(f));
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2);
            p.setMarginEnd(dp(8));
            row.addView(t, p);
            chips.put(f, t);
        }
        HorizontalScrollView scroll = findViewById(R.id.filterScroll);
        scroll.post(() -> scroll.fullScroll(View.FOCUS_RIGHT)); // نبدأ من "الكل" في اليمين
    }

    private void paintChips() {
        for (Map.Entry<ArchiveAdapter.Filter, TextView> e : chips.entrySet()) {
            String label;
            int text, back;
            switch (e.getKey()) {
                case USED: label = "مستعمل"; text = 0xFF1A73E8; back = 0xFFE8F0FE; break;
                case NEW: label = "غير مستخدم"; text = 0xFF188038; back = 0xFFE6F4EA; break;
                case DONE: label = "منتهي"; text = 0xFFD93025; back = 0xFFFCE8E6; break;
                case DISABLED: label = "معطّل"; text = 0xFF5F6368; back = 0xFFF1F3F4; break;
                default: label = "الكل"; text = 0xFF1A73E8; back = 0xFFFFFFFF;
            }
            GradientDrawable g = new GradientDrawable();
            g.setColor(back);
            g.setCornerRadius(dp(4));
            g.setStroke(dp(e.getKey() == adapter.getFilter() ? 2 : 1), e.getKey() == adapter.getFilter() ? text : 0xFFE0E0E0);
            e.getValue().setBackground(g);
            e.getValue().setTextColor(text);
            e.getValue().setText(label + " (" + adapter.count(e.getKey()) + ")");
        }
    }

    @Override public void onSelectionChanged() {
        int shown = adapter.getItemCount(), selected = adapter.selected().size();
        tvStats.setText("المعروض: " + shown + " | المحدد: " + selected);
        chkAll.setChecked(shown > 0 && selected == shown);
        paintChips();
    }

    private boolean some() {
        if (!adapter.selected().isEmpty()) return true;
        toast("حدد كروتاً أولاً");
        return false;
    }

    // ---------------- المجلدات ----------------

    private void showLatestFolder() {
        try (Cursor c = db.getAllFolders()) {
            if (c.moveToFirst()) open(c.getLong(0), c.getString(c.getColumnIndexOrThrow("name")));
            else {
                folder = -1;
                tvFolder.setText("المجلد الحالي: لا يوجد، اسحب الكروت أولاً");
                adapter.setCards(Collections.emptyList());
            }
        }
    }

    private void open(long id, String name) {
        folder = id;
        tvFolder.setText("المجلد الحالي: " + name);
        adapter.setCards(db.getCardsByFolder(id));
        rvCards.scrollToPosition(0);
        fillProfiles();
    }

    private void showFolders() {
        BottomSheetDialog d = new BottomSheetDialog(this);
        View view = getLayoutInflater().inflate(R.layout.dialog_folders_sheet, null);
        RecyclerView list = view.findViewById(R.id.rvFolders);
        list.setLayoutManager(new LinearLayoutManager(this));
        Cursor cursor = db.getAllFolders();
        list.setAdapter(new FolderAdapter(cursor, new FolderAdapter.OnFolderClickListener() {
            @Override public void onFolderClick(long id, String name) { open(id, name); d.dismiss(); }
            @Override public void onFolderDelete(long id, String name) {
                new AlertDialog.Builder(ArchiveHotspotActivity.this).setTitle("حذف المجلد")
                        .setMessage("هل تريد حذف المجلد '" + name + "' بجميع كروته نهائياً؟")
                        .setPositiveButton("حذف", (x, w) -> {
                            db.deleteFolder(id);
                            d.dismiss();
                            if (id == folder) showLatestFolder();
                            showFolders();
                        }).setNegativeButton("إلغاء", null).show();
            }
        }));
        d.setOnDismissListener(x -> cursor.close());
        d.setContentView(view);
        d.show();
    }

    private String freeName(String base) {
        String n = base;
        for (int i = 1; db.isFolderNameExists(n); i++) n = base + " " + i;
        return n;
    }

    // ---------------- الراوتر ----------------

    private interface Task { void run(ApiConnection c) throws Exception; }

    private void online(String message, Task task) {
        showProgress(message);
        new Thread(() -> {
            ApiConnection c = null;
            try {
                c = RouterOps.connect(ip, port, username, password);
                task.run(c);
            } catch (Exception e) {
                ui(() -> { hideProgress(); alert("لم تكتمل العملية", String.valueOf(e.getMessage())); });
            } finally {
                if (c != null) try { c.close(); } catch (Exception ignored) {}
            }
        }).start();
    }

    private void ui(Runnable r) { runOnUiThread(() -> { if (!isFinishing() && !isDestroyed()) r.run(); }); }

    private void checkConnection() {
        new Thread(() -> {
            ApiConnection c = null;
            try {
                c = RouterOps.connect(ip, port, username, password);
                String v = String.valueOf(c.execute("/system/resource/print").get(0).get("version")).split("\\.")[0];
                List<String> p = ArchiveRouter.profiles(c);
                ui(() -> {
                    tvStatus.setText("متصل بالمايكروتك (RouterOS v" + v + ")");
                    tvStatus.setTextColor(Color.parseColor("#B9F6CA"));
                    routerProfiles = p;
                    fillProfiles();
                });
            } catch (Exception e) {
                ui(() -> {
                    tvStatus.setText("غير متصل. تعديل الأرشيف متاح");
                    tvStatus.setTextColor(Color.parseColor("#FFCCCC"));
                });
            } finally {
                if (c != null) try { c.close(); } catch (Exception ignored) {}
            }
        }).start();
    }

    private void pull(String base, String only) {
        online("جاري سحب الكروت...", c -> {
            List<CardModel> cards = ArchiveRouter.pull(c);
            cards.removeIf(k -> !k.comment.contains(only));
            String name = freeName(base);
            if (cards.isEmpty()) { ui(() -> { hideProgress(); toast("لا توجد كروت لسحبها"); }); return; }
            long id = db.saveFolder(name, cards);
            ui(() -> { hideProgress(); open(id, name); toast("حُفظ " + cards.size() + " كرت باسم: " + name + " ✅"); });
        });
    }

    private void restore(List<CardModel> cards) {
        online("جاري فحص الكروت على السيرفر...", c -> {
            Map<String, String> there = ArchiveRouter.existing(c);
            int n = 0;
            for (CardModel k : cards) if (there.containsKey(k.name)) n++;
            if (n == 0) { send(c, cards, there, false); return; }
            int found = n;
            ui(() -> {
                hideProgress();
                AlertDialog.Builder b = new AlertDialog.Builder(this).setTitle("كروت موجودة على السيرفر")
                        .setMessage(found + " من " + cards.size() + " موجودة الآن على السيرفر.\n\nالاستبدال يضع رصيد الأرشيف مكان رصيدها الحالي ويصفر عدادها، حتى لو استهلك صاحبها بعد السحب.")
                        .setPositiveButton("استبدال", (d, w) -> online("جاري الاستعادة...", x -> send(x, cards, ArchiveRouter.existing(x), true)))
                        .setNegativeButton("إلغاء", null);
                if (found < cards.size()) b.setNeutralButton("إضافة الناقص فقط", (d, w) -> online("جاري الاستعادة...", x -> send(x, cards, ArchiveRouter.existing(x), false)));
                b.show();
            });
        });
    }

    private void send(ApiConnection c, List<CardModel> cards, Map<String, String> there, boolean replace) throws Exception {
        ArchiveRouter.Result r = ArchiveRouter.restore(c, cards, there, replace, i -> {
            if (i % 20 == 0) ui(() -> { if (progressText != null) progressText.setText("جاري الاستعادة... " + i + " / " + cards.size()); });
        });
        ui(() -> {
            hideProgress();
            alert(r.failed == 0 ? "تمت الاستعادة ✅" : "اكتملت مع أخطاء",
                    "أضيف: " + r.added + "\nاستُبدل: " + r.updated + "\nتُرك كما هو: " + r.skipped + "\nفشل: " + r.failed
                            + (r.error.isEmpty() ? "" : "\n\nأول خطأ: " + r.error));
        });
    }

    // ---------------- قائمة الكرت ----------------

    @Override public void onMenu(View anchor, CardModel card) {
        PopupMenu m = new PopupMenu(this, anchor, Gravity.END);
        String[] items = {"استعادة هذا الكرت للسيرفر", "تجديد / شحن الرصيد أوفلاين", "تعديل بيانات الكرت أوفلاين",
                card.disabled ? "تفعيل الكرت أوفلاين" : "تعطيل الكرت أوفلاين", "حذف الكرت من المجلد"};
        for (int i = 0; i < items.length; i++) m.getMenu().add(Menu.NONE, i, i, items[i]);
        m.setOnMenuItemClickListener(x -> {
            switch (x.getItemId()) {
                case 0: restore(Collections.singletonList(card)); break;
                case 1: renew(card); break;
                case 2: edit(card); break;
                case 3: card.disabled = !card.disabled; saved(card, card.disabled ? "عُطل الكرت في الأرشيف" : "فُعل الكرت في الأرشيف"); break;
                default: confirmDelete(Collections.singletonList(card));
            }
            return true;
        });
        m.show();
    }

    private void saved(CardModel card, String message) {
        db.update(Collections.singletonList(card));
        adapter.refresh();
        toast(message);
    }

    private EditText field(LinearLayout box, String label, String value, int type) {
        TextView t = new TextView(this);
        t.setText(label);
        t.setTextSize(12);
        EditText e = new EditText(this);
        e.setInputType(type);
        e.setText(value);
        box.addView(t);
        box.addView(e);
        return e;
    }

    private LinearLayout box() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        l.setPadding(dp(20), dp(10), dp(20), dp(4));
        return l;
    }

    private interface Check { boolean ok(); }

    /** يبقى الحوار مفتوحاً إن كان الإدخال خاطئاً. */
    private void form(String title, View body, String action, Check save) {
        android.widget.ScrollView s = new android.widget.ScrollView(this);
        s.addView(body);
        AlertDialog d = new AlertDialog.Builder(this).setTitle(title).setView(s).setPositiveButton(action, null).setNegativeButton("إلغاء", null).create();
        d.setOnShowListener(x -> d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> { if (save.ok()) d.dismiss(); }));
        d.show();
    }

    private void renew(CardModel card) {
        LinearLayout b = box();
        TextView now = new TextView(this);
        now.setText("المتبقي الآن: " + (card.limit == 0 ? "بلا حد" : card.limit == CardModel.UNKNOWN ? "غير معروف" : CardInfo.size(card.left())) + "\nالحجم الجديد يُضاف إلى المتبقي. لا تُسجل هذه التعبئة في المحاسبة.");
        b.addView(now);
        EditText size = field(b, "الحجم", "", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        Spinner unit = new Spinner(this);
        unit.setAdapter(list(java.util.Arrays.asList("GB", "MB")));
        b.addView(unit);
        EditText days = field(b, "المدة بالأيام (اتركها فارغة لتبقى كما هي)", "", InputType.TYPE_CLASS_NUMBER);
        form("تجديد " + card.name, b, "تجديد", () -> {
            double v = number(size);
            double d = number(days);
            if (v < 0 || d < 0 || v > 100000 || d > 3650 || (v == 0 && d == 0)) { toast("أدخل حجماً أو مدة صحيحة"); return false; }
            if (card.limit == CardModel.UNKNOWN && v == 0) { toast("رصيد هذا الكرت غير معروف، أدخل الحجم"); return false; }
            card.renew((long) (v * (unit.getSelectedItemPosition() == 0 ? GB : MB)), (long) d);
            saved(card, "شُحن الكرت في الأرشيف ✅");
            return true;
        });
    }

    /** الفارغ صفر، وغير الرقم -1. */
    private static double number(EditText e) {
        String s = e.getText().toString().trim();
        try { return s.isEmpty() ? 0 : Double.parseDouble(s); } catch (NumberFormatException x) { return -1; }
    }

    private void edit(CardModel card) {
        LinearLayout b = box();
        int text = InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS;
        EditText name = field(b, "اسم الكرت", card.name, text);
        EditText pass = field(b, "كلمة المرور", card.password, text | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
        EditText profile = field(b, "البروفايل", card.profile, text);
        EditText comment = field(b, "ملاحظة", card.comment, text);
        form("تعديل " + card.name, b, "حفظ", () -> {
            String n = name.getText().toString().trim(), p = profile.getText().toString().trim();
            if (n.isEmpty() || p.isEmpty()) { toast("الاسم والبروفايل مطلوبان"); return false; }
            for (CardModel k : adapter.cards()) if (k != card && k.name.equals(n)) { toast("يوجد كرت بهذا الاسم في المجلد"); return false; }
            card.name = n;
            card.password = pass.getText().toString();
            card.profile = p;
            card.comment = comment.getText().toString().trim();
            saved(card, "حُفظ التعديل في الأرشيف ✅");
            return true;
        });
    }

    // ---------------- المحدد ----------------

    private void remove(List<CardModel> cards) {
        db.delete(cards);
        adapter.cards().removeAll(new java.util.HashSet<>(cards));
        adapter.refresh();
    }

    private void confirmDelete(List<CardModel> cards) {
        new AlertDialog.Builder(this).setTitle("تأكيد الحذف")
                .setMessage("حذف " + (cards.size() == 1 ? "الكرت " + cards.get(0).name : cards.size() + " كرت") + " من هذا المجلد؟ لا يتأثر السيرفر.")
                .setPositiveButton("حذف", (d, w) -> { remove(cards); toast("حُذف " + cards.size() + " كرت من المجلد"); })
                .setNegativeButton("إلغاء", null).show();
    }

    private void setupSwipeToDelete() {
        new ItemTouchHelper(new ItemTouchHelper.SimpleCallback(0, ItemTouchHelper.LEFT | ItemTouchHelper.RIGHT) {
            @Override public boolean onMove(RecyclerView r, RecyclerView.ViewHolder a, RecyclerView.ViewHolder b) { return false; }
            @Override public void onSwiped(RecyclerView.ViewHolder h, int direction) {
                int p = h.getAdapterPosition();
                if (p == RecyclerView.NO_POSITION) return;
                CardModel card = adapter.at(p);
                int index = adapter.cards().indexOf(card);
                long from = folder;
                adapter.cards().remove(card);
                adapter.refresh();
                boolean[] undone = {false};
                Snackbar.make(rvCards, "حُذف الكرت: " + card.name, Snackbar.LENGTH_LONG)
                        .setAction("تراجع", v -> {
                            undone[0] = true;
                            if (from != folder) return; // فُتح مجلد آخر، والكرت لم يُحذف من مجلده
                            adapter.cards().add(Math.min(index, adapter.cards().size()), card);
                            adapter.refresh();
                        }).setActionTextColor(Color.YELLOW)
                        .addCallback(new Snackbar.Callback() {
                            @Override public void onDismissed(Snackbar s, int event) { if (!undone[0]) db.delete(Collections.singletonList(card)); }
                        }).show();
            }
        }).attachToRecyclerView(rvCards);
    }

    private ArrayAdapter<String> list(List<String> items) {
        ArrayAdapter<String> a = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, items);
        a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        return a;
    }

    /** بروفايلات الراوتر، ومعها بروفايلات المجلد إن كنا بلا اتصال. */
    private void fillProfiles() {
        Object old = spProfile.getSelectedItem();
        Set<String> names = new LinkedHashSet<>(routerProfiles);
        for (CardModel c : adapter.cards()) names.add(c.profile);
        List<String> l = new ArrayList<>(names);
        spProfile.setAdapter(list(l));
        if (old != null && l.contains(old.toString())) spProfile.setSelection(l.indexOf(old.toString()));
    }

    private void updateProfiles() {
        if (!some()) return;
        String typed = ((EditText) findViewById(R.id.etManualProfile)).getText().toString().trim();
        String p = typed.isEmpty() ? String.valueOf(spProfile.getSelectedItem()) : typed;
        List<CardModel> cards = adapter.selected();
        for (CardModel c : cards) c.profile = p;
        db.update(cards);
        adapter.refresh();
        toast("صار بروفايل " + cards.size() + " كرت في الأرشيف: " + p);
    }

    private static String csv(String s) { return "\"" + s.replace("\"", "\"\"") + "\""; }

    private void share(List<CardModel> cards) {
        StringBuilder b = new StringBuilder("\ufeffالاسم,البروفايل,الباقة,المستهلك,المتبقي,الحالة,التعليق\n");
        for (CardModel c : cards) {
            b.append(csv(c.name)).append(',').append(csv(c.profile)).append(',')
                    .append(c.limit == 0 ? "بلا حد" : c.limit < 0 ? "غير معروف" : CardInfo.size(c.limit)).append(',')
                    .append(c.used < 0 ? "غير معروف" : CardInfo.size(c.used)).append(',')
                    .append(c.limit == 0 ? "بلا حد" : c.limit < 0 ? "غير معروف" : CardInfo.size(c.left())).append(',')
                    .append(c.state().label).append(c.disabled ? " (معطل)" : "").append(',').append(csv(c.comment)).append('\n');
        }
        try {
            java.io.File f = new java.io.File(getExternalFilesDir(null), "Backup_Cards.csv");
            try (java.io.Writer w = new java.io.OutputStreamWriter(new java.io.FileOutputStream(f), java.nio.charset.StandardCharsets.UTF_8)) { w.write(b.toString()); }
            Intent s = new Intent(Intent.ACTION_SEND).setType("text/csv").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    .putExtra(Intent.EXTRA_STREAM, androidx.core.content.FileProvider.getUriForFile(this, getPackageName() + ".provider", f));
            startActivity(Intent.createChooser(s, "تصدير عبر:"));
        } catch (Exception e) { toast("تعذر التصدير: " + e.getMessage()); }
    }

    // ---------------- أدوات ----------------

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }
    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_LONG).show(); }
    private void alert(String title, String text) { new AlertDialog.Builder(this).setTitle(title).setMessage(text).setPositiveButton("حسناً", null).show(); }

    private void showProgress(String message) {
        LinearLayout l = new LinearLayout(this);
        l.setPadding(dp(20), dp(20), dp(20), dp(20));
        l.setGravity(Gravity.CENTER_VERTICAL);
        progressText = new TextView(this);
        progressText.setText(message);
        progressText.setPadding(dp(16), 0, dp(16), 0);
        l.addView(new ProgressBar(this));
        l.addView(progressText);
        progress = new AlertDialog.Builder(this).setCancelable(false).setView(l).show();
    }

    private void hideProgress() { if (progress != null) progress.dismiss(); progress = null; }

    @Override protected void onDestroy() { hideProgress(); super.onDestroy(); }
}
