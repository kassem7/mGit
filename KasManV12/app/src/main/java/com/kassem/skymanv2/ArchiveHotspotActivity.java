package com.kassem.skymanv2;

import static com.kassem.skymanv2.accounting.Tr.t;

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
import android.widget.Button;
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
import com.kassem.skymanv2.accounting.UmArchive;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import me.legrange.mikrotik.ApiConnection;

/** أرشيف كروت الهوتسبوت، أو اليوزر منجر مع um=true: نسخ محفوظة على الجوال تُعدل دون اتصال ثم تُستعاد إلى الراوتر. */
public class ArchiveHotspotActivity extends AppCompatActivity implements ArchiveAdapter.Listener {
    private static final long GB = 1L << 30, MB = 1L << 20;

    private String ip, username, password, port;
    private ArchiveDatabaseHelper db;
    private ArchiveAdapter adapter;
    private RecyclerView rvCards;
    private TextView tvStatus, tvStats, tvFolder, tvFolderInfo, tvEmpty, progressText;
    private CheckBox chkAll;
    private Button btnRestore;
    private View selectionBar;
    private boolean um;
    private AlertDialog progress;
    private long folder = -1;
    private List<String> routerProfiles = Collections.singletonList("default");
    /** باقات اليوزر منجر وحدودها. فارغة حتى نتصل. */
    private Map<String, long[]> packages = Collections.emptyMap();
    private final Map<ArchiveAdapter.Filter, TextView> chips = new EnumMap<>(ArchiveAdapter.Filter.class);

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_archive_hotspot);
        ip = getIntent().getStringExtra("ip");
        username = getIntent().getStringExtra("username");
        password = getIntent().getStringExtra("password");
        port = getIntent().getStringExtra("port");

        um = getIntent().getBooleanExtra("um", false);
        getWindow().setStatusBarColor(0xFF157EED);
        ((TextView) findViewById(R.id.tvTitle)).setText(um ? t("أرشيف اليوزر منجر") : t("أرشيف الهوتسبوت"));

        db = new ArchiveDatabaseHelper(this, um);
        tvStatus = findViewById(R.id.tvConnectionStatus);
        tvStats = findViewById(R.id.tvStats);
        tvFolder = findViewById(R.id.tvCurrentFolderName);
        chkAll = findViewById(R.id.chkSelectAll);
        tvFolderInfo = findViewById(R.id.tvFolderInfo);
        tvEmpty = findViewById(R.id.tvEmpty);
        btnRestore = findViewById(R.id.btnRestore);
        selectionBar = findViewById(R.id.selectionBar);
        rvCards = findViewById(R.id.rvCards);
        adapter = new ArchiveAdapter(this, um);
        rvCards.setLayoutManager(new LinearLayoutManager(this));
        rvCards.setAdapter(adapter);
        buildChips();
        setupSwipeToDelete();

        findViewById(R.id.btnBack).setOnClickListener(v -> finish());
        findViewById(R.id.btnOpenFoldersList).setOnClickListener(v -> showFolders());
        findViewById(R.id.btnSyncAll).setOnClickListener(v -> pull(t("سحب كامل"), k -> true));
        Button some = findViewById(R.id.btnSync500);
        if (um) some.setText(t("سحب باقة"));
        some.setOnClickListener(v -> {
            if (um) choosePackage(t("سحب كروت باقة"), (n, size) -> pull(t("باقة {0}", n), k -> k.profile.equals(n)));
            else pull(t("سحب 500"), k -> k.comment.contains("500"));
        });
        btnRestore.setOnClickListener(v -> { if (some()) restore(adapter.selected()); });
        findViewById(R.id.btnDelete).setOnClickListener(v -> { if (some()) confirmDelete(adapter.selected()); });
        View swap = findViewById(R.id.btnUpdateProfile);
        swap.setContentDescription(um ? t("تبديل باقة المحدد") : t("تبديل بروفايل المحدد"));
        swap.setOnClickListener(v -> updateProfiles());
        findViewById(R.id.btnShare).setOnClickListener(v -> { if (some()) share(adapter.selected()); });
        // نقرة المستخدم فقط، حتى لا يمسح تحديثنا للخانة ما حدده
        chkAll.setOnClickListener(v -> adapter.selectAll(chkAll.isChecked()));
        EditText search = findViewById(R.id.etSearch);
        search.setHint(um ? t("ابحث بالاسم أو الباقة أو الملاحظة") : t("ابحث بالاسم أو البروفايل أو الملاحظة"));
        search.addTextChangedListener(new TextWatcher() {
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
            t.setTextSize(13);
            t.setTypeface(null, android.graphics.Typeface.BOLD);
            t.setGravity(Gravity.CENTER);
            t.setMinHeight(dp(40));
            t.setPadding(dp(14), 0, dp(14), 0);
            t.setOnClickListener(v -> adapter.setFilter(f));
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2);
            p.setMarginEnd(dp(8));
            row.addView(t, p);
            chips.put(f, t);
        }
        HorizontalScrollView scroll = findViewById(R.id.filterScroll);
        // نبدأ من "الكل" في أول الصف، ونعود إليه عندما يتغير عرض الأزرار مع أعدادها
        row.addOnLayoutChangeListener((v, l, t, right, b, ol, ot, or, ob) -> {
            if (right - l != or - ol && adapter.getFilter() == ArchiveAdapter.Filter.ALL) scroll.post(() -> scroll.scrollTo(com.kassem.skymanv2.accounting.Tr.arabic() ? row.getWidth() : 0, 0));
        });
    }

    private void paintChips() {
        for (Map.Entry<ArchiveAdapter.Filter, TextView> e : chips.entrySet()) {
            String label;
            int color;
            switch (e.getKey()) {
                case USED: label = t("مستعمل"); color = CardModel.State.USED.color; break;
                case NEW: label = t("غير مستخدم"); color = CardModel.State.NEW.color; break;
                case DONE: label = t("منتهي"); color = CardModel.State.DONE.color; break;
                case DISABLED: label = t("معطّل"); color = 0xFF5F6B7A; break;
                default: label = t("الكل"); color = 0xFF17324D;
            }
            boolean on = e.getKey() == adapter.getFilter();
            GradientDrawable g = new GradientDrawable();
            g.setColor(on ? color : CardModel.tint(color));
            g.setCornerRadius(dp(20));
            e.getValue().setBackground(g);
            e.getValue().setSelected(on);
            e.getValue().setTextColor(on ? Color.WHITE : color);
            e.getValue().setText(label + " (" + adapter.count(e.getKey()) + ")");
        }
    }

    @Override public void onSelectionChanged() {
        int shown = adapter.getItemCount(), selected = adapter.selected().size();
        tvStats.setText(selected == 0 ? t("المعروض {0} كرت", shown) : t("المحدد {0} من {1}", selected, shown));
        selectionBar.setVisibility(selected == 0 ? View.GONE : View.VISIBLE);
        btnRestore.setText(t("استعادة للسيرفر ({0})", selected));
        tvEmpty.setVisibility(shown == 0 ? View.VISIBLE : View.GONE);
        tvEmpty.setText(folder < 0 ? t("لا توجد كروت محفوظة.\nاضغط «سحب كل الكروت» لحفظ نسخة على الجوال.") : adapter.cards().isEmpty() ? t("هذا المجلد فارغ.") : t("لا يوجد كرت يطابق البحث أو الحالة المختارة."));
        chkAll.setChecked(shown > 0 && selected == shown);
        paintChips();
    }

    private boolean some() {
        if (!adapter.selected().isEmpty()) return true;
        toast(t("حدد كروتاً أولاً"));
        return false;
    }

    // ---------------- المجلدات ----------------

    private void showLatestFolder() {
        try (Cursor c = db.getAllFolders()) {
            if (c.moveToFirst()) open(c.getLong(0), c.getString(1), FolderAdapter.info(c));
            else {
                folder = -1;
                tvFolder.setText(t("لا يوجد مجلد"));
                tvFolderInfo.setText(t("اسحب الكروت أولاً"));
                adapter.setCards(Collections.emptyList());
            }
        }
    }

    private void open(long id, String name, String info) {
        folder = id;
        tvFolder.setText(name);
        tvFolderInfo.setText(info);
        adapter.setCards(db.getCardsByFolder(id));
        rvCards.scrollToPosition(0);
    }

    private void show(long id) {
        try (Cursor c = db.getAllFolders()) {
            while (c.moveToNext()) if (c.getLong(0) == id) { open(id, c.getString(1), FolderAdapter.info(c)); return; }
        }
    }

    private void showFolders() {
        BottomSheetDialog d = new BottomSheetDialog(this);
        View view = com.kassem.skymanv2.accounting.Tr.view(getLayoutInflater().inflate(R.layout.dialog_folders_sheet, null));
        RecyclerView list = view.findViewById(R.id.rvFolders);
        list.setLayoutManager(new LinearLayoutManager(this));
        Cursor cursor = db.getAllFolders();
        list.setAdapter(new FolderAdapter(cursor, new FolderAdapter.OnFolderClickListener() {
            @Override public void onFolderClick(long id, String name) { show(id); d.dismiss(); }
            @Override public void onFolderDelete(long id, String name) {
                new AlertDialog.Builder(ArchiveHotspotActivity.this).setTitle(t("حذف المجلد"))
                        .setMessage(t("هل تريد حذف المجلد '{0}' بجميع كروته نهائياً؟", name))
                        .setPositiveButton(t("حذف"), (x, w) -> {
                            db.deleteFolder(id);
                            d.dismiss();
                            if (id == folder) showLatestFolder();
                            showFolders();
                        }).setNegativeButton(t("إلغاء"), null).show();
            }
        }));
        d.setOnDismissListener(x -> cursor.close());
        if (cursor.getCount() == 0) { cursor.close(); toast(t("لا توجد مجلدات بعد. اسحب الكروت أولاً")); return; }
        d.setContentView(com.kassem.skymanv2.accounting.Press.watch(view));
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
                ui(() -> { hideProgress(); alert(t("لم تكتمل العملية"), String.valueOf(e.getMessage())); });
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
                Map<String, long[]> packs = um ? UmArchive.packages(c) : Collections.emptyMap();
                List<String> p = um ? new ArrayList<>(packs.keySet()) : ArchiveRouter.profiles(c);
                ui(() -> {
                    tvStatus.setText(t("متصل بالميكروتك، الإصدار {0}", v));
                    tvStatus.setTextColor(Color.parseColor("#B9F6CA"));
                    routerProfiles = p;
                    packages = packs;
                });
            } catch (Exception e) {
                ui(() -> {
                    tvStatus.setText(t("غير متصل. تعديل الأرشيف متاح"));
                    tvStatus.setTextColor(Color.parseColor("#FFCCCC"));
                });
            } finally {
                if (c != null) try { c.close(); } catch (Exception ignored) {}
            }
        }).start();
    }

    private void pull(String base, java.util.function.Predicate<CardModel> only) {
        online(t("جاري سحب الكروت..."), c -> {
            List<CardModel> cards = um ? UmArchive.pull(getApplicationContext(), c, ip, port) : ArchiveRouter.pull(c);
            cards.removeIf(only.negate());
            String name = freeName(base);
            if (cards.isEmpty()) { ui(() -> { hideProgress(); toast(t("لا توجد كروت لسحبها")); }); return; }
            long id = db.saveFolder(name, cards);
            ui(() -> { hideProgress(); show(id); toast(t("حُفظ {0} كرت باسم: {1} ✅", cards.size(), name)); });
        });
    }

    private void restore(List<CardModel> cards) {
        online(t("جاري فحص الكروت على السيرفر..."), c -> {
            Map<String, String> there = existing(c);
            int n = 0;
            for (CardModel k : cards) if (there.containsKey(k.name)) n++;
            if (n == 0) { send(c, cards, there, false); return; }
            int found = n;
            ui(() -> {
                hideProgress();
                AlertDialog.Builder b = new AlertDialog.Builder(this).setTitle(t("كروت موجودة على السيرفر"))
                        .setMessage(t("{0} من {1} موجودة الآن على السيرفر.\n\nالاستبدال يضع رصيد الأرشيف مكان رصيدها الحالي ويصفر عدادها، حتى لو استهلك صاحبها بعد السحب.", found, cards.size()))
                        .setPositiveButton(t("استبدال"), (d, w) -> online(t("جاري الاستعادة..."), x -> send(x, cards, existing(x), true)))
                        .setNegativeButton(t("إلغاء"), null);
                if (found < cards.size()) b.setNeutralButton(t("إضافة الناقص فقط"), (d, w) -> online(t("جاري الاستعادة..."), x -> send(x, cards, existing(x), false)));
                b.show();
            });
        });
    }

    private Map<String, String> existing(ApiConnection c) throws Exception { return um ? UmArchive.existing(c) : ArchiveRouter.existing(c); }

    private void send(ApiConnection c, List<CardModel> cards, Map<String, String> there, boolean replace) throws Exception {
        java.util.function.IntConsumer step = i -> {
            if (i % 20 == 0) ui(() -> { if (progressText != null) progressText.setText(t("جاري الاستعادة... {0} / {1}", i, cards.size())); });
        };
        ArchiveRouter.Result r = um ? UmArchive.restore(c, cards, there, replace, step) : ArchiveRouter.restore(c, cards, there, replace, step);
        ui(() -> {
            hideProgress();
            alert(r.failed == 0 ? t("تمت الاستعادة ✅") : t("اكتملت مع أخطاء"),
                    t("أضيف: {0}\nاستُبدل: {1}\nتُرك كما هو: {2}\nفشل: {3}{4}", r.added, r.updated, r.skipped, r.failed, (r.error.isEmpty() ? "" : t("\n\nأول خطأ: {0}", r.error))));
        });
    }

    // ---------------- قائمة الكرت ----------------

    @Override public void onMenu(View anchor, CardModel card) {
        PopupMenu m = new PopupMenu(this, anchor, Gravity.END);
        String[] items = {t("استعادة هذا الكرت للسيرفر"), t("تجديد / شحن الرصيد أوفلاين"), t("تعديل بيانات الكرت أوفلاين"),
                card.disabled ? t("تفعيل الكرت أوفلاين") : t("تعطيل الكرت أوفلاين"), t("حذف الكرت من المجلد")};
        for (int i = 0; i < items.length; i++) m.getMenu().add(Menu.NONE, i, i, items[i]);
        m.setOnMenuItemClickListener(x -> {
            switch (x.getItemId()) {
                case 0: restore(Collections.singletonList(card)); break;
                case 1: if (um) renewUm(card); else renew(card); break;
                case 2: edit(card); break;
                case 3: card.disabled = !card.disabled; saved(card, card.disabled ? t("عُطل الكرت في الأرشيف") : t("فُعل الكرت في الأرشيف")); break;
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
        l.setLayoutDirection(com.kassem.skymanv2.accounting.Tr.direction());
        l.setPadding(dp(20), dp(10), dp(20), dp(4));
        return l;
    }

    private interface Check { boolean ok(); }

    /** يبقى الحوار مفتوحاً إن كان الإدخال خاطئاً. */
    private void form(String title, View body, String action, Check save) {
        android.widget.ScrollView s = new android.widget.ScrollView(this);
        s.addView(com.kassem.skymanv2.accounting.Press.watch(body));
        AlertDialog d = new AlertDialog.Builder(this).setTitle(title).setView(s).setPositiveButton(action, null).setNegativeButton(t("إلغاء"), null).create();
        d.setOnShowListener(x -> d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> { if (save.ok()) d.dismiss(); }));
        d.show();
    }

    private void renew(CardModel card) {
        LinearLayout b = box();
        TextView now = new TextView(this);
        now.setText(t("المتبقي الآن: {0}\nالحجم الجديد يُضاف إلى المتبقي. لا تُسجل هذه التعبئة في المحاسبة.", (card.limit == 0 ? t("بلا حد") : card.limit == CardModel.UNKNOWN ? t("غير معروف") : CardInfo.size(card.left()))));
        b.addView(now);
        EditText size = field(b, t("الحجم"), "", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        Spinner unit = new Spinner(this);
        unit.setAdapter(list(java.util.Arrays.asList("GB", "MB")));
        b.addView(unit);
        EditText days = field(b, t("المدة بالأيام (اتركها فارغة لتبقى كما هي)"), "", InputType.TYPE_CLASS_NUMBER);
        form(t("تجديد {0}", card.name), b, t("تجديد"), () -> {
            double v = number(size);
            double d = number(days);
            if (v < 0 || d < 0 || v > 100000 || d > 3650 || (v == 0 && d == 0)) { toast(t("أدخل حجماً أو مدة صحيحة")); return false; }
            if (card.state() == CardModel.State.OLD && v == 0) { toast(t("رصيد هذا الكرت غير معروف، أدخل الحجم")); return false; }
            card.renew((long) (v * (unit.getSelectedItemPosition() == 0 ? GB : MB)), (long) d);
            saved(card, t("شُحن الكرت في الأرشيف ✅"));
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
        EditText name = field(b, t("اسم الكرت"), card.name, text);
        EditText pass = field(b, t("كلمة المرور"), card.password, text | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
        EditText profile = um ? null : field(b, t("البروفايل"), card.profile, text); // باقة اليوزر منجر تُبدل من التجديد لأن الرصيد يتبعها
        EditText comment = field(b, t("ملاحظة"), card.comment, text);
        form(t("تعديل {0}", card.name), b, t("حفظ"), () -> {
            String n = name.getText().toString().trim(), p = um ? card.profile : profile.getText().toString().trim();
            if (n.isEmpty() || (!um && p.isEmpty())) { toast(um ? t("الاسم مطلوب") : t("الاسم والبروفايل مطلوبان")); return false; }
            for (CardModel k : adapter.cards()) if (k != card && k.name.equals(n)) { toast(t("يوجد كرت بهذا الاسم في المجلد")); return false; }
            card.name = n;
            card.password = pass.getText().toString();
            card.profile = p;
            card.comment = comment.getText().toString().trim();
            saved(card, t("حُفظ التعديل في الأرشيف ✅"));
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
        new AlertDialog.Builder(this).setTitle(t("تأكيد الحذف"))
                .setMessage(t("حذف {0} من هذا المجلد؟ لا يتأثر السيرفر.", (cards.size() == 1 ? t("الكرت {0}", cards.get(0).name) : t("{0} كرت", cards.size()))))
                .setPositiveButton(t("حذف"), (d, w) -> { remove(cards); toast(t("حُذف {0} كرت من المجلد", cards.size())); })
                .setNegativeButton(t("إلغاء"), null).show();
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
                Snackbar.make(rvCards, t("حُذف الكرت: {0}", card.name), Snackbar.LENGTH_LONG)
                        .setAction(t("تراجع"), v -> {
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

    private interface Chosen { void pack(String name, long[] size); }

    /** باقات اليوزر منجر. نحتاج حدودها، فلا نختار منها قبل الاتصال. */
    private void choosePackage(String title, Chosen then) {
        if (packages.isEmpty()) {
            online(t("جاري جلب الباقات..."), c -> {
                Map<String, long[]> p = UmArchive.packages(c);
                ui(() -> { hideProgress(); packages = p; if (p.isEmpty()) toast(t("لا توجد باقات في اليوزر منجر")); else choosePackage(title, then); });
            });
            return;
        }
        List<String> names = new ArrayList<>(packages.keySet()), rows = new ArrayList<>();
        for (String n : names) {
            long[] s = packages.get(n);
            rows.add("\u2066" + n + "\u2069: " + (s[0] > 0 ? "\u2066" + CardInfo.size(s[0]) + "\u2069" : t("حجم بلا حد")) + (s[1] > 0 ? t("، \u2066{0}\u2069", CardInfo.time(s[1])) : ""));
        }
        new AlertDialog.Builder(this).setTitle(title).setItems(rows.toArray(new String[0]), (d, i) -> then.pack(names.get(i), packages.get(names.get(i))))
                .setNegativeButton(t("إلغاء"), null).show();
    }

    /** كقاعدة التعبئة أونلاين: الباقي يُضاف إلى الباقة الجديدة. */
    private void renewUm(CardModel card) {
        choosePackage(t("تجديد {0} بباقة", card.name), (n, size) -> {
            card.refill(n, size[0], size[1]);
            saved(card, t("جُدد الكرت في الأرشيف بباقة {0} ✅ ولا يُسجل في المحاسبة", n));
        });
    }

    private void updateProfiles() {
        List<CardModel> cards = adapter.selected();
        if (cards.isEmpty()) return;
        if (um) {
            choosePackage(t("تبديل باقة {0} كرت", cards.size()), (n, size) -> new AlertDialog.Builder(this).setTitle(t("تبديل الباقة"))
                    .setMessage(t("تبدأ الكروت المحددة ({0}) باقة {1} كاملة، ويُلغى ما بقي لها. لإضافة الباقي استعمل «تجديد» من قائمة الكرت.", cards.size(), n))
                    .setPositiveButton(t("تبديل"), (d, w) -> { for (CardModel c : cards) c.replace(n, size[0], size[1]); switched(cards, n); })
                    .setNegativeButton(t("إلغاء"), null).show());
            return;
        }
        // بروفايلات الراوتر، ومعها بروفايلات المجلد إن كنا بلا اتصال
        Set<String> names = new LinkedHashSet<>(routerProfiles);
        for (CardModel c : adapter.cards()) names.add(c.profile);
        LinearLayout b = box();
        Spinner known = new Spinner(this);
        known.setAdapter(list(new ArrayList<>(names)));
        b.addView(known);
        EditText typed = field(b, t("أو اكتب اسم بروفايل آخر"), "", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        form(t("تبديل بروفايل {0} كرت", cards.size()), b, t("تبديل"), () -> {
            String t = typed.getText().toString().trim(), p = t.isEmpty() ? String.valueOf(known.getSelectedItem()) : t;
            for (CardModel c : cards) c.profile = p;
            switched(cards, p);
            return true;
        });
    }

    private void switched(List<CardModel> cards, String profile) {
        db.update(cards);
        adapter.refresh();
        toast(t("صار {0}{1} كرت في الأرشيف: {2}", (um ? t("باقة ") : t("بروفايل ")), cards.size(), profile));
    }

    private static String csv(String s) { return "\"" + s.replace("\"", "\"\"") + "\""; }

    private void share(List<CardModel> cards) {
        StringBuilder b = new StringBuilder(t("\ufeffالاسم,البروفايل,الباقة,المستهلك,المتبقي,الحالة,التعليق\n"));
        for (CardModel c : cards) {
            b.append(csv(c.name)).append(',').append(csv(c.profile)).append(',')
                    .append(c.limit == 0 ? t("بلا حد") : c.limit < 0 ? t("غير معروف") : CardInfo.size(c.limit)).append(',')
                    .append(c.used < 0 ? t("غير معروف") : CardInfo.size(c.used)).append(',')
                    .append(c.limit == 0 ? t("بلا حد") : c.limit < 0 ? t("غير معروف") : CardInfo.size(c.left())).append(',')
                    .append(c.state().label()).append(c.disabled ? t(" (معطل)") : "").append(',').append(csv(c.comment)).append('\n');
        }
        try {
            java.io.File f = new java.io.File(getExternalFilesDir(null), "Backup_Cards.csv");
            try (java.io.Writer w = new java.io.OutputStreamWriter(new java.io.FileOutputStream(f), java.nio.charset.StandardCharsets.UTF_8)) { w.write(b.toString()); }
            Intent s = new Intent(Intent.ACTION_SEND).setType("text/csv").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    .putExtra(Intent.EXTRA_STREAM, androidx.core.content.FileProvider.getUriForFile(this, getPackageName() + ".provider", f));
            startActivity(Intent.createChooser(s, t("تصدير عبر:")));
        } catch (Exception e) { toast(t("تعذر التصدير: {0}", e.getMessage())); }
    }

    // ---------------- أدوات ----------------

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }
    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_LONG).show(); }
    private void alert(String title, String text) { new AlertDialog.Builder(this).setTitle(title).setMessage(text).setPositiveButton(t("حسناً"), null).show(); }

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
