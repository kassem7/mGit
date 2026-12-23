package com.kassem.skymanv2;

import com.kassem.skymanv2.R;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;
import android.view.View;
import android.database.Cursor;
import android.widget.LinearLayout;

import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.recyclerview.widget.ItemTouchHelper;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.kassem.skymanv2.RouterSockets;
import me.legrange.mikrotik.ApiConnection;

public class ArchiveHotspotActivity extends AppCompatActivity {

    private String ip, username, password, port;
    private RecyclerView rvCards;
    private ArchiveAdapter adapter;
    private List<CardModel> cardList = new ArrayList<>();
    private ArchiveDatabaseHelper dbHelper;
    
    private TextView tvConnectionStatus, tvStats, tvCurrentFolderName;
    private EditText etSearch;
    private CheckBox chkSelectAll;
    private AlertDialog progressDialog;
    private EditText etManualProfile;
    
    private long currentFolderId = -1;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_archive_hotspot);

        // 1. استقبال البيانات
        ip = getIntent().getStringExtra("ip");
        username = getIntent().getStringExtra("username");
        password = getIntent().getStringExtra("password");
        port = getIntent().getStringExtra("port");

        // 2. تعريف العناصر الأساسية
        dbHelper = new ArchiveDatabaseHelper(this);
        rvCards = findViewById(R.id.rvCards);
        tvConnectionStatus = findViewById(R.id.tvConnectionStatus);
        tvStats = findViewById(R.id.tvStats);
        tvCurrentFolderName = findViewById(R.id.tvCurrentFolderName); 
        etSearch = findViewById(R.id.etSearch);
        chkSelectAll = findViewById(R.id.chkSelectAll);
        etManualProfile = findViewById(R.id.etManualProfile);
        
        LinearLayout btnOpenFoldersList = findViewById(R.id.btnOpenFoldersList);

        rvCards.setLayoutManager(new LinearLayoutManager(this));
        rvCards.setHasFixedSize(true);

        setupSwipeToDelete();

        // 3. تعريف الأزرار
        ImageView btnBack = findViewById(R.id.btnBack);
        Button btnSyncAll = findViewById(R.id.btnSyncAll);
        Button btnSync500 = findViewById(R.id.btnSync500);
        Button btnRestore = findViewById(R.id.btnRestore);
        Button btnDelete = findViewById(R.id.btnDelete);
        Spinner spNewProfile = findViewById(R.id.spNewProfile);
        Button btnUpdateProfile = findViewById(R.id.btnUpdateProfile);
        ImageButton btnShare = findViewById(R.id.btnShare);

        // إعداد قائمة البروفايلات
        String[] profiles = {"default", "1G", "2G", "5G", "500MB"}; 
        ArrayAdapter<String> adapterSp = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, profiles);
        adapterSp.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spNewProfile.setAdapter(adapterSp);

        // 4. برمجة الأحداث
        btnBack.setOnClickListener(v -> finish());
        
        findViewById(R.id.btnOpenArchive).setOnClickListener(v -> showFoldersDialog());

        if (btnOpenFoldersList != null) {
            btnOpenFoldersList.setOnClickListener(v -> showFoldersDialog());
        }

        // استخدام منطق الترقيم التلقائي عند السحب
        btnSyncAll.setOnClickListener(v -> {
            String folderName = getNextFileName("سحب كامل");
            runSyncTask(folderName);
        });

        btnSync500.setOnClickListener(v -> {
            String folderName = getNextFileName("سحب 500");
            runSyncTask(folderName);
        });
        
        btnRestore.setOnClickListener(v -> restoreSelectedCards());
        btnDelete.setOnClickListener(v -> confirmDeleteSelected());

        btnUpdateProfile.setOnClickListener(v -> {
            String manualP = etManualProfile.getText().toString().trim();
            String spinnerP = spNewProfile.getSelectedItem().toString();
            String finalProfile = !manualP.isEmpty() ? manualP : spinnerP;
            updateSelectedProfiles(finalProfile);
        });
        
        btnShare.setOnClickListener(v -> shareSelectedCards());

        etSearch.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                if (adapter != null) {
                    adapter.filter(s.toString());
                    updateStats(); 
                }
            }
            @Override public void afterTextChanged(Editable s) {}
        });

        chkSelectAll.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (adapter != null) adapter.selectAll(isChecked);
        });

        loadInitialData();
        checkInitialConnection();
    }

    // --- منطق الترقيم التلقائي لأسماء الملفات ---

    private String getNextFileName(String baseName) {
        if (!checkIfFileExists(baseName)) {
            return baseName;
        }
        
        int counter = 1;
        String finalName;
        do {
            finalName = baseName + " " + counter;
            counter++;
        } while (checkIfFileExists(finalName));
        
        return finalName;
    }

    private boolean checkIfFileExists(String name) {
        return dbHelper.isFolderNameExists(name); 
    }

    // --- التحديث التلقائي والوظائف الأساسية ---

    private void setupSwipeToDelete() {
        ItemTouchHelper.SimpleCallback touchHelperCallback = new ItemTouchHelper.SimpleCallback(0, ItemTouchHelper.LEFT | ItemTouchHelper.RIGHT) {
            @Override
            public boolean onMove(RecyclerView recyclerView, RecyclerView.ViewHolder viewHolder, RecyclerView.ViewHolder target) {
                return false;
            }

            @Override
            public void onSwiped(RecyclerView.ViewHolder viewHolder, int direction) {
                int position = viewHolder.getAdapterPosition();
                CardModel deletedCard = cardList.get(position);
                
                cardList.remove(position);
                adapter.notifyItemRemoved(position);
                updateStats();

                com.google.android.material.snackbar.Snackbar snackbar = com.google.android.material.snackbar.Snackbar
                        .make(rvCards, "تم حذف الكرت: " + deletedCard.getName(), com.google.android.material.snackbar.Snackbar.LENGTH_LONG);
                
                snackbar.setAction("تراجع", v -> {
                    cardList.add(position, deletedCard);
                    adapter.notifyItemInserted(position);
                    updateStats();
                });

                snackbar.addCallback(new com.google.android.material.snackbar.Snackbar.Callback() {
                    @Override
                    public void onDismissed(com.google.android.material.snackbar.Snackbar transientBottomBar, int event) {
                        if (event != DISMISS_EVENT_ACTION) {
                            dbHelper.deleteCard(deletedCard.getName());
                            // تم الحذف فعلياً من القاعدة، والقائمة محدثة بصرياً بالفعل
                        }
                    }
                });
                snackbar.setActionTextColor(Color.YELLOW);
                snackbar.show();
            }
        };
        new ItemTouchHelper(touchHelperCallback).attachToRecyclerView(rvCards);
    }

    private void showFoldersDialog() {
        com.google.android.material.bottomsheet.BottomSheetDialog dialog = 
            new com.google.android.material.bottomsheet.BottomSheetDialog(this);
        
        View view = getLayoutInflater().inflate(R.layout.dialog_folders_sheet, null);
        RecyclerView rvFolders = view.findViewById(R.id.rvFolders);
        rvFolders.setLayoutManager(new LinearLayoutManager(this));

        Cursor cursor = dbHelper.getAllFolders();
        FolderAdapter folderAdapter = new FolderAdapter(cursor, new FolderAdapter.OnFolderClickListener() {
            @Override
            public void onFolderClick(long id, String name) {
                if (tvCurrentFolderName != null) {
                    tvCurrentFolderName.setText("المجلد الحالي: " + name);
                }
                loadFolderCards(id);
                dialog.dismiss();
            }

            @Override
            public void onFolderDelete(long id, String name) {
                new androidx.appcompat.app.AlertDialog.Builder(ArchiveHotspotActivity.this)
                    .setTitle("حذف المجلد")
                    .setMessage("هل تريد حذف المجلد '" + name + "' بجميع كروته نهائياً؟")
                    .setPositiveButton("حذف", (d, w) -> {
                        dbHelper.deleteFolder(id);
                        showFoldersDialog(); 
                        dialog.dismiss();
                    })
                    .setNegativeButton("إلغاء", null)
                    .show();
            }
        });

        rvFolders.setAdapter(folderAdapter);
        dialog.setContentView(view);
        dialog.show();
    }

    private void runSyncTask(String typeName) {
        showProgress("جاري إنشاء مجلد وسحب الكروت...");
        new Thread(() -> {
            try {
                currentFolderId = dbHelper.createFolder(typeName);
                int p = TextUtils.isEmpty(port) ? 8728 : Integer.parseInt(port);
                ApiConnection connection = ApiConnection.connect(RouterSockets.get(), ip, p, 15000);
                connection.login(username, password);

                List<Map<String, String>> results = RouterSockets.print(connection, "/ip/hotspot/user/print",
                        "name,comment,profile,limit-bytes-total,bytes-in,bytes-out");
                List<CardModel> cards = new java.util.ArrayList<>();
                for (Map<String, String> u : results) {
                    String name = u.get("name");
                    String comment = u.get("comment") != null ? u.get("comment") : "";
                    String profile = u.get("profile") != null ? u.get("profile") : "default";

                    if (typeName.contains("500") && !comment.contains("500")) continue;

                    long limit = Long.parseLong(u.get("limit-bytes-total") != null ? u.get("limit-bytes-total") : "0");
                    long used = Long.parseLong(u.get("bytes-in") != null ? u.get("bytes-in") : "0") +
                               Long.parseLong(u.get("bytes-out") != null ? u.get("bytes-out") : "0");
                    long remain = (limit > used) ? (limit - used) : 0;

                    cards.add(new CardModel(name, String.valueOf(remain), profile, comment));
                }
                dbHelper.saveCards(currentFolderId, cards);
                connection.close();
                
                runOnUiThread(() -> {
                    hideProgress();
                    if (tvCurrentFolderName != null) tvCurrentFolderName.setText("المجلد الحالي: " + typeName);
                    // تحديث القائمة فوراً بعد السحب
                    loadFolderCards(currentFolderId);
                    Toast.makeText(this, "تم الحفظ باسم: " + typeName + " ✅", Toast.LENGTH_SHORT).show();
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    hideProgress();
                    Toast.makeText(this, "خطأ: " + e.getMessage(), Toast.LENGTH_LONG).show();
                });
            }
        }).start();
    }

    private void loadInitialData() {
        android.database.Cursor cursor = dbHelper.getAllFolders();
        if (cursor != null && cursor.moveToFirst()) {
            String folderName = cursor.getString(cursor.getColumnIndexOrThrow("name"));
            if (tvCurrentFolderName != null) tvCurrentFolderName.setText("المجلد الحالي: " + folderName);
            loadFolderCards(cursor.getLong(0));
            cursor.close();
        }
    }

    private void updateStats() {
        runOnUiThread(() -> {
            if (adapter != null) {
                int displayed = adapter.getDisplayCount();
                int selected = adapter.getSelectedCount();
                tvStats.setText("كروت المجلد الحالي: " + displayed + " | المحدد: " + selected);
            }
        });
    }

    private void confirmDeleteSelected() {
    if (adapter == null) return;
    
    // جلب الكروت المحددة من القائمة المعروضة أمام المستخدم حالياً
    List<CardModel> selected = adapter.getSelectedCards();
    
    if (selected.isEmpty()) {
        Toast.makeText(this, "حدد كروت أولاً", Toast.LENGTH_SHORT).show();
        return;
    }

    new AlertDialog.Builder(this)
        .setTitle("تأكيد الحذف")
        .setMessage("هل تريد حذف " + selected.size() + " كرت من هذه القاعدة فقط؟")
        .setPositiveButton("حذف", (dialog, which) -> {
            int successCount = 0;
            
            // البدء بعملية الحذف من قاعدة البيانات
            for (CardModel card : selected) {
                // استدعاء الدالة التي عدلناها في DatabaseHelper
                if (dbHelper.deleteCardFromFolder(card.getName(), currentFolderId)) {
                    successCount++;
                }
            }
            
            // إذا تم حذف أي عنصر بنجاح، نقوم بتحديث الواجهة
            if (successCount > 0) {
                // إعادة جلب البيانات من القاعدة لتعكس التغيير فوراً
                loadFolderCards(currentFolderId); 
                
                // إعادة تعيين خانة "تحديد الكل"
                if (chkSelectAll != null) chkSelectAll.setChecked(false);
                
                Toast.makeText(this, "تم حذف " + successCount + " كرت بنجاح ✅", Toast.LENGTH_SHORT).show();
            } else {
                // هذه الرسالة لن تظهر إلا إذا كان هناك خلل في بيانات الكرت نفسه
                Toast.makeText(this, "لم يتم العثور على الكروت المحددة في هذه القاعدة ❌", Toast.LENGTH_LONG).show();
            }
        })
        .setNegativeButton("إلغاء", null)
        .show();
}


    private void restoreSelectedCards() {
        if (adapter == null) return;
        List<CardModel> selected = adapter.getSelectedCards();
        if (selected.isEmpty()) return;
        new Thread(() -> {
            try {
                int p = TextUtils.isEmpty(port) ? 8728 : Integer.parseInt(port);
                ApiConnection conn = ApiConnection.connect(RouterSockets.get(), ip, p, 15000);
                conn.login(username, password);
                for (CardModel card : selected) {
                    String cmd = String.format("/ip/hotspot/user/add name=\"%s\" limit-bytes-total=%s profile=\"%s\" comment=\"%s\"",
                            card.getName(), card.getRemain(), card.getProfile(), card.getComment());
                    conn.execute(cmd);
                }
                conn.close();
                runOnUiThread(() -> Toast.makeText(this, "تمت الاستعادة بنجاح ✅", Toast.LENGTH_SHORT).show());
            } catch (Exception e) {
                runOnUiThread(() -> Toast.makeText(this, "فشل: " + e.getMessage(), Toast.LENGTH_LONG).show());
            }
        }).start();
    }

    private void updateSelectedProfiles(String newProfile) {
        if (adapter == null) return;
        List<CardModel> selected = adapter.getSelectedCards();
        if (selected.isEmpty()) { Toast.makeText(this, "حدد كروت للتعديل", Toast.LENGTH_SHORT).show(); return; }
        
        for (CardModel card : selected) {
            dbHelper.updateCardProfile(card.getName(), newProfile);
            card.setProfile(newProfile);
        }
        adapter.notifyDataSetChanged();
        Toast.makeText(this, "تم تحديث " + selected.size() + " كرت بنجاح", Toast.LENGTH_SHORT).show();
    }
    
    private void shareSelectedCards() {
        if (adapter == null) return;
        List<CardModel> selected = adapter.getSelectedCards();
        if (selected.isEmpty()) { Toast.makeText(this, "حدد كروت للمشاركة", Toast.LENGTH_SHORT).show(); return; }
        
        StringBuilder sb = new StringBuilder();
        sb.append('\ufeff').append("الاسم,الرصيد,البروفايل,التعليق\n");
        for (CardModel card : selected) {
            sb.append(card.getName()).append(",").append(formatSize(card.getRemain())).append(",")
              .append(card.getProfile()).append(",").append(card.getComment()).append("\n");
        }
        try {
            java.io.File file = new java.io.File(getExternalFilesDir(null), "Backup_Cards.csv");
            java.io.FileWriter writer = new java.io.FileWriter(file);
            writer.write(sb.toString());
            writer.close();
            android.net.Uri path = androidx.core.content.FileProvider.getUriForFile(this, getPackageName() + ".provider", file);
            Intent share = new Intent(Intent.ACTION_SEND);
            share.setType("text/csv");
            share.putExtra(Intent.EXTRA_STREAM, path);
            share.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(share, "تصدير عبر:"));
        } catch (Exception e) { e.printStackTrace(); }
    }

    private String formatSize(String bytesStr) {
        try {
            long bytes = Long.parseLong(bytesStr);
            if (bytes >= 1073741824) return String.format("%.2f GB", bytes / 1073741824.0);
            if (bytes >= 1048576) return String.format("%.2f MB", bytes / 1048576.0);
            return (bytes / 1024) + " KB";
        } catch (Exception e) { return "0 MB"; }
    }

    private void checkInitialConnection() {
        new Thread(() -> {
            try {
                int p = TextUtils.isEmpty(port) ? 8728 : Integer.parseInt(port);
                ApiConnection conn = ApiConnection.connect(RouterSockets.get(), ip, p, 5000);
                conn.login(username, password);
                conn.close();
                runOnUiThread(() -> {
                    tvConnectionStatus.setText("متصل بالمايكروتك ✅");
                    tvConnectionStatus.setTextColor(Color.GREEN);
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    tvConnectionStatus.setText("غير متصل ❌");
                    tvConnectionStatus.setTextColor(Color.parseColor("#FFCCCC"));
                });
            }
        }).start();
    }

    private void showProgress(String message) {
        runOnUiThread(() -> {
            AlertDialog.Builder builder = new AlertDialog.Builder(this);
            builder.setCancelable(false);
            android.widget.LinearLayout layout = new android.widget.LinearLayout(this);
            layout.setOrientation(android.widget.LinearLayout.HORIZONTAL);
            layout.setPadding(50, 50, 50, 50);
            layout.setGravity(android.view.Gravity.CENTER_VERTICAL);
            android.widget.ProgressBar progressBar = new android.widget.ProgressBar(this);
            progressBar.setPadding(0, 0, 30, 0);
            TextView textView = new TextView(this);
            textView.setText(message);
            textView.setTextColor(Color.BLACK);
            layout.addView(progressBar);
            layout.addView(textView);
            builder.setView(layout);
            progressDialog = builder.create();
            progressDialog.show();
        });
    }

    private void hideProgress() {
        runOnUiThread(() -> { if (progressDialog != null) progressDialog.dismiss(); });
    }

    private void loadFolderCards(long folderId) {
    if (folderId == -1) return;
    currentFolderId = folderId;
    
    // جلب البيانات الطازجة من قاعدة البيانات
    List<CardModel> newCards = dbHelper.getCardsByFolder(folderId);
    
    if (adapter == null) {
        cardList = new ArrayList<>(newCards);
        adapter = new ArchiveAdapter(cardList, this::updateStats);
        rvCards.setAdapter(adapter);
    } else {
        // تحديث احترافي للقوائم داخل الأدابتر
        adapter.updateData(newCards);
    }
    
    updateStats();
    // تصفير زر "تحديد الكل" عند تحميل مجلد جديد
    if (chkSelectAll != null) chkSelectAll.setChecked(false);
}

}
