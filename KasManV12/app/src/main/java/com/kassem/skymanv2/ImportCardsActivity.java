package com.kassem.skymanv2;

import static com.kassem.skymanv2.accounting.Tr.t;

import com.kassem.skymanv2.accounting.Billing;
import com.kassem.skymanv2.accounting.Session;

import android.net.Uri;
import android.os.Bundle;
import android.text.TextUtils;
import android.util.Xml;
import android.widget.Button;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import org.xmlpull.v1.XmlPullParser;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import com.kassem.skymanv2.R;
import android.widget.TextView;
import android.widget.ImageView;
import android.view.View;

import me.legrange.mikrotik.ApiConnection;
import me.legrange.mikrotik.MikrotikApiException;

import com.kassem.skymanv2.RouterSockets;

public class ImportCardsActivity extends Screen {

    private ImageView btnBack;
    private TextView tvHeaderTitle;

    private Button btnImportCsv, btnImportTxt, btnImportExcel, btnUploadCards,btnImportScript;
    private String mikrotikIp, mikrotikUsername, mikrotikPassword, mikrotikPort;

    private ActivityResultLauncher<String> filePickerLauncher;
    private String currentFileType = "csv";

    private final List<CardData> previewCards = new ArrayList<>();
    private CardPreviewAdapter adapter;
    private RecyclerView recyclerPreview;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_import_cards);
        
          // عنوان الهيدر
    btnBack = findViewById(R.id.btnBack);
        tvHeaderTitle = findViewById(R.id.tvHeaderTitle);
       btnBack = findViewById(R.id.btnBack);
        tvHeaderTitle = findViewById(R.id.tvHeaderTitle);
            if (tvHeaderTitle != null)
        tvHeaderTitle.setText(t("استيراد كروت من ملفات"));
        // زر الرجوع
        if (btnBack != null) 
            btnBack.setOnClickListener(v -> finish());
        // --- إضافة حالة التفعيل (الكود الجديد) -
       // إضافة سطر التفعيل المختصر هنا
    ActivationManager.setupHeaderStatus(this);

        btnImportCsv = findViewById(R.id.btnImportCsv);
        btnImportTxt = findViewById(R.id.btnImportTxt);
        btnImportExcel = findViewById(R.id.btnImportExcel);
       btnImportScript = findViewById(R.id.btnImportScript);
        btnImportScript.setOnClickListener(v -> {
    currentFileType = "script";
    filePickerLauncher.launch("*/*");
});
        btnUploadCards = findViewById(R.id.btnUploadCards);
        recyclerPreview = findViewById(R.id.recyclerPreview);

        recyclerPreview.setLayoutManager(new LinearLayoutManager(this));
        adapter = new CardPreviewAdapter(previewCards);
        recyclerPreview.setAdapter(adapter);
     
       // عنوان الهيدر
    
        
       btnBack = findViewById(R.id.btnBack);
        tvHeaderTitle = findViewById(R.id.tvHeaderTitle);
            if (tvHeaderTitle != null)
        tvHeaderTitle.setText(t("استيراد كروت"));
        // زر الرجوع
        if (btnBack != null) 
            btnBack.setOnClickListener(v -> finish());
        

        // --- إضافة حالة التفعيل (الكود الجديد) ---
        
    // إضافة سطر التفعيل المختصر هنا
    ActivationManager.setupHeaderStatus(this);

        // بيانات الميكروتك
        mikrotikIp = getIntent().getStringExtra("ip");
        mikrotikUsername = getIntent().getStringExtra("username");
        mikrotikPassword = getIntent().getStringExtra("password");
        mikrotikPort = getIntent().getStringExtra("port");

        // اختيار الملفات
        filePickerLauncher = registerForActivityResult(
                new ActivityResultContracts.GetContent(),
                uri -> {
                    if (uri != null) {
                        switch (currentFileType) {
                            case "csv":
                            case "txt": importTextFile(uri); break;
                            case "excel": importExcelFile(uri); break;
                            case "script":
    importMikrotikScript(uri); // استدعاء دالتك الخاصة بالسكريبت
    break;
                        }
                    }
                }
        );

        btnImportCsv.setOnClickListener(v -> {
            currentFileType = "csv";
            filePickerLauncher.launch("*/*");
        });

        btnImportTxt.setOnClickListener(v -> {
            currentFileType = "txt";
            filePickerLauncher.launch("*/*");
        });

        btnImportExcel.setOnClickListener(v -> {
            currentFileType = "excel";
            filePickerLauncher.launch("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        });

        btnUploadCards.setOnClickListener(v -> {
            if (previewCards.isEmpty()) {
                Toast.makeText(this, t("لا يوجد كروت للرفع"), Toast.LENGTH_SHORT).show();
            } else {
                if (Session.on()) {
                    Billing.create(this, "hotspot", mikrotikIp, mikrotikPort, previewCards.size(), "",
                            t -> new Thread(() -> uploadCardsToMikrotik(previewCards, t)).start());
                } else new Thread(() -> uploadCardsToMikrotik(previewCards, null)).start();
            }
        });
    }

    private static final java.util.regex.Pattern BLOCK = java.util.regex.Pattern.compile("in=\\{([^}]*)\\}\\s*do=\\{([^}]*)\\}");

    /** كل كتل السكربت الذي ينتجه التطبيق، كتلة لكل صفحة. */
    static List<CardData> parseScript(String script) {
        List<CardData> list = new ArrayList<>();
        java.util.regex.Matcher m = BLOCK.matcher(script);
        while (m.find()) {
            String add = m.group(2), days = scriptValue(add, "limit-uptime"), size = scriptValue(add, "limit-bytes-total");
            if (!days.isEmpty()) days = String.valueOf(com.kassem.skymanv2.accounting.CardInfo.seconds(days) / 86400);
            for (String u : m.group(1).split(";")) {
                String user = u.replace("\"", "").trim();
                if (!user.isEmpty()) list.add(new CardData(user, scriptValue(add, "password"), "0".equals(days) ? "" : days, gb(size),
                        "", "", scriptValue(add, "comment"), scriptValue(add, "profile")));
            }
        }
        return list;
    }

    private static String scriptValue(String add, String key) {
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("(?:^|\\s)" + key + "=(?:\"([^\"]*)\"|(\\S+))").matcher(add);
        return !m.find() ? "" : m.group(1) != null ? m.group(1) : m.group(2);
    }

    /** 2048M أو 2G أو بايتات ← جيجا. */
    private static String gb(String size) {
        if (size.isEmpty() || size.matches("0+[kKMG]?")) return "";
        char u = Character.toUpperCase(size.charAt(size.length() - 1));
        String n = Character.isDigit(u) ? size : size.substring(0, size.length() - 1);
        long mul = u == 'G' ? 1L << 30 : u == 'M' ? 1L << 20 : u == 'K' ? 1L << 10 : 1;
        try {
            return new java.math.BigDecimal(n).multiply(java.math.BigDecimal.valueOf(mul)).divide(java.math.BigDecimal.valueOf(1L << 30)).stripTrailingZeros().toPlainString();
        } catch (NumberFormatException e) { return size; } // يظهر في المعاينة ويُرفض عند الرفع
    }

   private void importMikrotikScript(Uri uri) {
    try {
        InputStream inputStream = getContentResolver().openInputStream(uri);
        BufferedReader reader = new BufferedReader(new InputStreamReader(inputStream));

        previewCards.clear();
        StringBuilder scriptBuilder = new StringBuilder();
        String line;
        while ((line = reader.readLine()) != null) {
            scriptBuilder.append(line).append("\n");
        }

        String script = scriptBuilder.toString();

        previewCards.addAll(parseScript(script));
        if (previewCards.isEmpty()) throw new Exception(t("صيغة الملف غير صحيحة"));

        reader.close();
        inputStream.close();
        onScreen(() -> adapter.notifyDataSetChanged());

    } catch (Exception e) {
        e.printStackTrace();
        runOnUiThread(() -> Toast.makeText(this, t("فشل في قراءة Script: {0}", e.getMessage()), Toast.LENGTH_LONG).show());
    }
}

    /** ---------------- CSV/TXT ---------------- **/
    private void importTextFile(Uri uri) {
        new Thread(() -> {
            try {
                InputStream inputStream = getContentResolver().openInputStream(uri);
                BufferedReader reader = new BufferedReader(new InputStreamReader(inputStream));

                List<CardData> list = new ArrayList<>();
                String line;
                while ((line = reader.readLine()) != null) {
                    if (list.isEmpty()) line = line.replace("\uFEFF", ""); // علامة يضيفها إكسل أول الملف
                    if (list.isEmpty() && (line.toLowerCase(Locale.ROOT).startsWith("username") || line.startsWith("اسم"))) continue; // صف العناوين
                    // نفترض: username,password,validityDays,dataLimit,networkName,comment,mikroComment,profile
                    String[] parts = line.split(",");
                    if (parts.length >= 1) {
                        String username = parts[0].trim();
                        if (username.isEmpty()) continue;

                        String password     = parts.length > 1 ? parts[1].trim() : "";
                        String validity     = parts.length > 2 ? parts[2].trim() : "";
                        String dataLimit    = parts.length > 3 ? parts[3].trim() : "";
                        String networkName  = parts.length > 4 ? parts[4].trim() : "";
                        String comment      = parts.length > 5 ? parts[5].trim() : "";
                        String mikroComment = parts.length > 6 ? parts[6].trim() : "";
                        String profile      = parts.length > 7 ? parts[7].trim() : "";

                        list.add(new CardData(username, password, validity, dataLimit,
                                networkName, comment, mikroComment, profile));
                    }
                }
                reader.close();
                inputStream.close();

                onScreen(() -> {
                    previewCards.clear();
                    previewCards.addAll(list);
                    adapter.notifyDataSetChanged();
                });

            } catch (Exception e) {
                e.printStackTrace();
                runOnUiThread(() ->
                        Toast.makeText(this, t("فشل في قراءة الملف: {0}", e.getMessage()), Toast.LENGTH_LONG).show()
                );
            }
        }).start();
    }

    /** ---------------- XLSX بدون مكتبات خارجية ---------------- **/
    private void importExcelFile(Uri uri) {
        new Thread(() -> {
            try {
                // انسخ الملف إلى ملف مؤقت لنقدر نستخدم ZipFile (يتطلب File)
                File tmp = copyContentUriToCache(uri, "import_", ".xlsx");

                List<String> sharedStrings = readSharedStrings(tmp);
                List<CardData> list = readFirstSheetAsCards(tmp, sharedStrings);

                onScreen(() -> {
                    previewCards.clear();
                    previewCards.addAll(list);
                    adapter.notifyDataSetChanged();
                });

                // (اختياري) حذف الملف المؤقت
                // noinspection ResultOfMethodCallIgnored
                tmp.delete();

            } catch (Exception e) {
                e.printStackTrace();
                runOnUiThread(() ->
                        Toast.makeText(this, t("فشل في قراءة ملف Excel: {0}", e.getMessage()), Toast.LENGTH_LONG).show()
                );
            }
        }).start();
    }

    private File copyContentUriToCache(Uri uri, String prefix, String suffix) throws Exception {
        File outFile = File.createTempFile(prefix, suffix, getCacheDir());
        try (InputStream in = new BufferedInputStream(getContentResolver().openInputStream(uri));
             FileOutputStream fos = new FileOutputStream(outFile);
             BufferedOutputStream out = new BufferedOutputStream(fos)) {
            byte[] buf = new byte[8192];
            int r;
            while ((r = in.read(buf)) != -1) out.write(buf, 0, r);
            out.flush();
        }
        return outFile;
    }

    private List<String> readSharedStrings(File xlsxFile) throws Exception {
        List<String> sst = new ArrayList<>();
        try (ZipFile zip = new ZipFile(xlsxFile)) {
            ZipEntry entry = zip.getEntry("xl/sharedStrings.xml");
            if (entry == null) return sst; // ممكن ما يكون فيه shared strings

            XmlPullParser parser = Xml.newPullParser();
            parser.setInput(zip.getInputStream(entry), "UTF-8");

            StringBuilder current = null;
            boolean inT = false;

            int event = parser.getEventType();
            while (event != XmlPullParser.END_DOCUMENT) {
                if (event == XmlPullParser.START_TAG) {
                    String name = parser.getName();
                    if ("si".equals(name)) {
                        current = new StringBuilder();
                    } else if ("t".equals(name)) {
                        inT = true;
                    }
                } else if (event == XmlPullParser.TEXT) {
                    if (inT && current != null) current.append(parser.getText());
                } else if (event == XmlPullParser.END_TAG) {
                    String name = parser.getName();
                    if ("t".equals(name)) {
                        inT = false;
                    } else if ("si".equals(name)) {
                        sst.add(current == null ? "" : current.toString());
                        current = null;
                    }
                }
                event = parser.next();
            }
        }
        return sst;
    }

    private List<CardData> readFirstSheetAsCards(File xlsxFile, List<String> sst) throws Exception {
        List<CardData> list = new ArrayList<>();

        ZipEntry sheetEntry = null;
        try (ZipFile zip = new ZipFile(xlsxFile)) {
            // حاول إيجاد أول ورقة: xl/worksheets/sheet1.xml أو أي sheet*.xml
            sheetEntry = zip.getEntry("xl/worksheets/sheet1.xml");
            if (sheetEntry == null) {
                Enumeration<? extends ZipEntry> e = zip.entries();
                while (e.hasMoreElements()) {
                    ZipEntry ze = e.nextElement();
                    if (ze.getName().startsWith("xl/worksheets/sheet") && ze.getName().endsWith(".xml")) {
                        sheetEntry = ze;
                        break;
                    }
                }
            }
            if (sheetEntry == null) throw new Exception(t("لم يتم العثور على ورقة العمل الأولى"));

            XmlPullParser parser = Xml.newPullParser();
            parser.setInput(zip.getInputStream(sheetEntry), "UTF-8");

            String[] cols = null;
            boolean headerChecked = false;

            // متغيرات مؤقتة لقراءة كل خلية
            String cellRef = null;       // مثل A1, B2...
            String cellType = null;      // s / inlineStr / null
            String valueText = null;     // النص داخل <v> أو inline
            String inlineStr = null;     // لنوع inlineStr
            boolean inV = false;
            boolean inInlineT = false;

            int event = parser.getEventType();
            while (event != XmlPullParser.END_DOCUMENT) {
                if (event == XmlPullParser.START_TAG) {
                    String name = parser.getName();
                    if ("row".equals(name)) {
                        cols = new String[8]; // A..H
                    } else if ("c".equals(name)) {
                        cellRef = parser.getAttributeValue(null, "r");
                        cellType = parser.getAttributeValue(null, "t");
                        valueText = null;
                        inlineStr = null;
                        inV = false;
                        inInlineT = false;
                    } else if ("v".equals(name)) {
                        inV = true;
                        valueText = "";
                    } else if ("is".equals(name)) {
                        inlineStr = "";
                    } else if ("t".equals(name)) {
                        // t داخل inlineStr
                        if (inlineStr != null) inInlineT = true;
                    }
                } else if (event == XmlPullParser.TEXT) {
                    if (inV && valueText != null) {
                        valueText += parser.getText();
                    }
                    if (inInlineT && inlineStr != null) {
                        inlineStr += parser.getText();
                    }
                } else if (event == XmlPullParser.END_TAG) {
                    String name = parser.getName();
                    if ("v".equals(name)) {
                        inV = false;
                    } else if ("t".equals(name)) {
                        inInlineT = false;
                    } else if ("c".equals(name)) {
                        // انتهت خلية: حدد العمود
                        int colIndex = refToColIndex(cellRef); // A->0, B->1...
                        if (colIndex >= 0 && colIndex < 8) {
                            String finalVal;
                            if ("s".equals(cellType)) {
                                // shared string index
                                if (valueText == null || valueText.isEmpty()) {
                                    finalVal = "";
                                } else {
                                    int idx = safeInt(valueText);
                                    finalVal = (idx >= 0 && idx < sst.size()) ? sst.get(idx) : "";
                                }
                            } else if ("inlineStr".equals(cellType)) {
                                finalVal = inlineStr == null ? "" : inlineStr;
                            } else {
                                finalVal = valueText == null ? "" : valueText;
                            }
                            cols[colIndex] = finalVal != null ? finalVal.trim() : "";
                        }
                        // نظف
                        cellRef = null; cellType = null; valueText = null; inlineStr = null;
                    } else if ("row".equals(name)) {
                        if (cols != null) {
                            // تحقق من صف رأس أعمدة مرة واحدة
                            if (!headerChecked) {
                                headerChecked = true;
                                String first = safe(cols, 0).toLowerCase(Locale.ROOT);
                                if (first.contains("username") || first.contains("اسم")) {
                                    cols = null; // تجاهل الصف
                                    continue;
                                }
                            }

                            // ابنِ CardData (اسم المستخدم مطلوب)
                            String username = safe(cols, 0);
                            if (!TextUtils.isEmpty(username)) {
                                String password     = safe(cols, 1);
                                String validity     = safe(cols, 2);
                                String dataLimit    = safe(cols, 3);
                                String networkName  = safe(cols, 4);
                                String comment      = safe(cols, 5);
                                String mikroComment = safe(cols, 6);
                                String profile      = safe(cols, 7);

                                list.add(new CardData(username, password, validity, dataLimit,
                                        networkName, comment, mikroComment, profile));
                            }
                        }
                        cols = null;
                    }
                }
                event = parser.next();
            }
        }
        return list;
    }

    private static int refToColIndex(String cellRef) {
        if (cellRef == null || cellRef.isEmpty()) return -1;
        // استخرج الحروف من البداية (A..Z..)
        int i = 0;
        int col = 0;
        while (i < cellRef.length()) {
            char ch = cellRef.charAt(i);
            if (ch >= 'A' && ch <= 'Z') {
                col = col * 26 + (ch - 'A' + 1);
                i++;
            } else if (ch >= 'a' && ch <= 'z') {
                col = col * 26 + (ch - 'a' + 1);
                i++;
            } else {
                break;
            }
        }
        return col - 1; // صفرية
    }

    private static int safeInt(String s) {
        try { return Integer.parseInt(s.trim()); } catch (Exception e) { return -1; }
    }

    private static String safe(String[] arr, int idx) {
        if (arr == null || idx < 0 || idx >= arr.length) return "";
        String v = arr[idx];
        return v == null ? "" : v;
    }

    /** ---------------- رفع الكروت ---------------- **/
    private void uploadCardsToMikrotik(List<CardData> cards, Billing.Ticket ticket) {
        int uploaded = 0;
        String refused = null;
        try {
            int portNumber = TextUtils.isEmpty(mikrotikPort) ? 8728 : Integer.parseInt(mikrotikPort);
            ApiConnection connection = RouterSockets.connect(mikrotikIp, portNumber);
            connection.login(mikrotikUsername, mikrotikPassword);

            for (CardData card : cards) {
                String command = "/ip/hotspot/user/add name=" + ArchiveRouter.quote(card.getUsername());
                if (!TextUtils.isEmpty(card.getPassword())) command += " password=" + ArchiveRouter.quote(card.getPassword());
                String note = TextUtils.isEmpty(card.getMikroComment()) ? card.getComment() : card.getMikroComment();
                if (!TextUtils.isEmpty(note)) command += " comment=" + ArchiveRouter.quote(note);
                if (!TextUtils.isEmpty(card.getValidity())) command += " limit-uptime=" + card.getValidity() + "d";
                if (!TextUtils.isEmpty(card.getDataLimit())) {
                    try {
                        long bytes = (long)(Double.parseDouble(card.getDataLimit()) * 1024 * 1024 * 1024);
                        command += " limit-bytes-total=" + bytes;
                    } catch (NumberFormatException e) { refused = t("حجم غير صالح: {0}", card.getDataLimit()); continue; } // لا نرفعه بلا حد
                }
                if (!TextUtils.isEmpty(card.getProfile())) command += " profile=" + ArchiveRouter.quote(card.getProfile());
                try {
                    connection.execute(command);
                    uploaded++;
                } catch (MikrotikApiException e) {
                    // كرت مرفوض (موجود مثلاً): نكمل البقية، وإلا تعذر إكمال ملف رُفع نصفه
                    if (!com.kassem.skymanv2.accounting.RouterOps.rejected(e)) throw e;
                    refused = e.getMessage();
                }
            }

            RouterSockets.close(connection);
            String done = uploaded == cards.size() ? t("تم رفع الكروت بنجاح") : t("رُفع {0} من {1} كرت. لم يُقبل الباقي: {2}", uploaded, cards.size(), refused);
            runOnUiThread(() -> Toast.makeText(this, done, Toast.LENGTH_LONG).show());

        } catch (MikrotikApiException e) {
            e.printStackTrace();
            runOnUiThread(() -> Toast.makeText(this, t("فشل في رفع الكروت: {0}", e.getMessage()), Toast.LENGTH_LONG).show());
        } catch (Exception e) {
            e.printStackTrace();
            runOnUiThread(() -> Toast.makeText(this, t("خطأ أثناء رفع الكروت: {0}", e.getMessage()), Toast.LENGTH_LONG).show());
        } finally {
            if (ticket != null) ticket.done(uploaded, uploaded < cards.size() ? t("رُفع {0} من {1}", uploaded, cards.size()) : "");
        }
    }
}
