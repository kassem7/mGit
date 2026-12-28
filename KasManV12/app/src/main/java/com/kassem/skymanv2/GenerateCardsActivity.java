package com.kassem.skymanv2;

import static com.kassem.skymanv2.accounting.Tr.t;

import com.kassem.skymanv2.accounting.Billing;
import com.kassem.skymanv2.accounting.RouterOps;
import com.kassem.skymanv2.accounting.Session;

import android.Manifest;
import android.app.ProgressDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;

import android.widget.AutoCompleteTextView;
import android.content.Context;
import android.view.LayoutInflater;

import android.view.ViewGroup;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.pdf.PdfDocument;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.text.TextUtils;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.RadioGroup;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.core.content.FileProvider;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.kassem.skymanv2.RouterSockets;
import me.legrange.mikrotik.ApiConnection;
import me.legrange.mikrotik.MikrotikApiException;

public class GenerateCardsActivity extends Screen {

    private static final int PERMISSION_REQUEST_CODE = 100;
    private static final int PICK_IMAGE_REQUEST = 1;
    private static final SecureRandom random = new SecureRandom();
    private static final String CHARS = "0123456789";

    private EditText etPages, etUsernamePrefix, etUsernameLength, etPasswordLength, etValidityDays, etDataLimit, etNetworkName, etComment, etMikroComment;
    private RadioGroup radioGroupPassword;
    private Spinner spinnerProfiles;
    private Button btnGenerateCards, btnGenerateCardsTest;
    private ImageView btnBack;
    private TextView tvHeaderTitle;

    private SeekBar sbFontSize, sbPosX, sbPosY, sbCardsPerRow, sbCardsPerColumn;
    private TextView tvPerRowStatus, tvPerColumnStatus, tvTotalCardsStatus;
    private ImageView ivCardPreview;
    private CheckBox cbOnlyUserSymbol;
    private Bitmap customTemplateBitmap = null;

    private String mikrotikIp, mikrotikUsername, mikrotikPassword, mikrotikPort;
    private ProgressDialog progressDialog;
    private AutoCompleteTextView autoCompleteBackground;


    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_generate_cards);

        initViews();
        setupListeners();
        loadSettings();
        
        mikrotikIp = getIntent().getStringExtra("ip");
        mikrotikUsername = getIntent().getStringExtra("username");
        mikrotikPassword = getIntent().getStringExtra("password");
        mikrotikPort = getIntent().getStringExtra("port");

        setupBackgroundSpinner();
        setupProfilesSpinner();

        // طباعة التجربة تنتج كروتاً غير محسوبة، لذلك لا تظهر للموزع
        if (Session.isDistributor()) btnGenerateCardsTest.setVisibility(View.GONE);

        ivCardPreview.post(this::updateLivePreview);
    }

    private void initViews() {
        btnBack = findViewById(R.id.btnBack);
        tvHeaderTitle = findViewById(R.id.tvHeaderTitle);
        if (tvHeaderTitle != null) tvHeaderTitle.setText(t("إضافة كروت هوتسبوت"));
        if (btnBack != null) btnBack.setOnClickListener(v -> finish());

        etPages = findViewById(R.id.etNumberOfPages);
        etUsernameLength = findViewById(R.id.etUsernameLength);
        etPasswordLength = findViewById(R.id.etPasswordLength);
        etValidityDays = findViewById(R.id.etValidityDays);
        etDataLimit = findViewById(R.id.etDataLimit);
        etNetworkName = findViewById(R.id.etNetworkName);
        etComment = findViewById(R.id.etComment);
        etMikroComment = findViewById(R.id.etMikroComment);
        etUsernamePrefix = findViewById(R.id.etUsernamePrefix);
        radioGroupPassword = findViewById(R.id.radioGroupPassword);
        
        spinnerProfiles = findViewById(R.id.spinnerProfiles);
        btnGenerateCards = findViewById(R.id.btnGenerateCards);
        btnGenerateCardsTest = findViewById(R.id.btnGenerateCardsTest);

        ivCardPreview = findViewById(R.id.ivCardPreview);
        sbFontSize = findViewById(R.id.sbFontSize);
        sbPosX = findViewById(R.id.sbPosX);
        sbPosY = findViewById(R.id.sbPosY);
        sbCardsPerRow = findViewById(R.id.sbCardsPerRow);
        sbCardsPerColumn = findViewById(R.id.sbCardsPerColumn);
        cbOnlyUserSymbol = findViewById(R.id.cbOnlyUserSymbol);
        tvPerRowStatus = findViewById(R.id.tvPerRowStatus);
        tvPerColumnStatus = findViewById(R.id.tvPerColumnStatus);
        tvTotalCardsStatus = findViewById(R.id.tvTotalCardsStatus);
        autoCompleteBackground = findViewById(R.id.autoCompleteBackground);
    }

    private void setupListeners() {
        radioGroupPassword.setOnCheckedChangeListener((group, checkedId) -> {
            etPasswordLength.setVisibility(checkedId == R.id.rbRandomPassword ? View.VISIBLE : View.GONE);
            updateLivePreview();
        });

        SeekBar.OnSeekBarChangeListener moveListener = new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                updateLivePreview();
                saveSettings();
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) {}
        };
        sbFontSize.setOnSeekBarChangeListener(moveListener);
        sbPosX.setOnSeekBarChangeListener(moveListener);
        sbPosY.setOnSeekBarChangeListener(moveListener);

        SeekBar.OnSeekBarChangeListener gridListener = new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                int row = sbCardsPerRow.getProgress() <= 0 ? 1 : sbCardsPerRow.getProgress();
                int col = sbCardsPerColumn.getProgress() <= 0 ? 1 : sbCardsPerColumn.getProgress();
                tvPerRowStatus.setText(t("عدد الكروت بالعرض: {0}", row));
                tvPerColumnStatus.setText(t("عدد الكروت بالطول: {0}", col));
                tvTotalCardsStatus.setText(t("إجمالي الكروت في الصفحة: {0}", (row * col)));
                saveSettings();
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) {}
        };
        sbCardsPerRow.setOnSeekBarChangeListener(gridListener);
        sbCardsPerColumn.setOnSeekBarChangeListener(gridListener);

        android.text.TextWatcher watcher = new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { updateLivePreview(); }
            @Override public void afterTextChanged(android.text.Editable s) {}
        };
        etNetworkName.addTextChangedListener(watcher);
        etComment.addTextChangedListener(watcher);

        findViewById(R.id.btnUploadCustomTemplate).setOnClickListener(v -> openGallery());
        findViewById(R.id.btnDeleteCustomTemplate).setOnClickListener(v -> deleteCurrentTemplate());

        cbOnlyUserSymbol.setOnCheckedChangeListener((buttonView, isChecked) -> {
            toggleFields(!isChecked);
            updateLivePreview();
            saveSettings();
        });

        btnGenerateCards.setOnClickListener(v -> {
            if (ActivationManager.isUserAuthorized(this)) {
                checkPermissionAndStart(false);
            } else {
                ActivationManager.showActivationDialog(this);
            }
        });

        btnGenerateCardsTest.setOnClickListener(v -> checkPermissionAndStart(true));
    }

    private void checkPermissionAndStart(boolean isTest) {
        // من أندرويد 11 لا يُمنح هذا الإذن ولا يلزم للحفظ في التنزيلات
        if (android.os.Build.VERSION.SDK_INT < 30 && ContextCompat.checkSelfPermission(this, Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE}, PERMISSION_REQUEST_CODE);
        } else {
            validateAndStart(isTest);
        }
    }

   private void validateAndStart(boolean isTest) {
    String sPages = etPages.getText().toString().trim();
    int pages = count(sPages, 500);
    if (pages == 0) {
        Toast.makeText(this, t("الرجاء إدخال عدد الصفحات (من 1 إلى 500)"), Toast.LENGTH_SHORT).show();
        return;
    }

    int cardsPerRow = sbCardsPerRow.getProgress() <= 0 ? 1 : sbCardsPerRow.getProgress();
    int cardsPerColumn = sbCardsPerColumn.getProgress() <= 0 ? 1 : sbCardsPerColumn.getProgress();
    int totalCards = pages * (cardsPerRow * cardsPerColumn);

    if (!isTest && Session.on()) {
        if (spinnerProfiles.getSelectedItem() == null) {
            Toast.makeText(this, t("لم تُحمّل بروفايلات الراوتر بعد. تأكد من الاتصال ثم أعد المحاولة."), Toast.LENGTH_LONG).show();
            return;
        }
        Billing.create(this, "hotspot", mikrotikIp, mikrotikPort, totalCards, "", t -> {
            etDataLimit.setText(t.gb());
            if (t.days() > 0) etValidityDays.setText(String.valueOf(t.days()));
            generate(pages, totalCards, false, t);
        });
    } else generate(pages, totalCards, isTest, null);
}

    private void generate(int pages, int totalCards, boolean isTest, Billing.Ticket ticket) {
    // 1. تحضير بيانات الكروت
    String profile = ticket != null && !ticket.hotspotProfile().isEmpty() ? ticket.hotspotProfile() : (String) spinnerProfiles.getSelectedItem();
    List<CardData> prepared = prepareCardsData(totalCards, profile);

    showLoadingDialog(t("جاري العمل"), t("برجاء الانتظار..."));
    
    new Thread(() -> {
        try {
            // 2. إذا لم يكن وضع Test، يتم الرفع للميكروتك أولاً
            List<CardData> cards = prepared;
            if (!isTest) {
                List<CardData> uploaded = uploadCardsToMikrotik(prepared);
                if (ticket != null) {
                    // تُحسب وتُطبع الكروت التي قبلها الراوتر فقط
                    ticket.done(uploaded.size(), uploaded.size() < prepared.size() ? t("فشل رفع {0} كرت", (prepared.size() - uploaded.size())) : "");
                    cards = uploaded;
                    if (uploaded.isEmpty()) {
                        onScreen(() -> {
                            dismissLoadingDialog();
                            Toast.makeText(this, t("لم يُرفع أي كرت ولم يُحسب أي مبلغ"), Toast.LENGTH_LONG).show();
                        });
                        return;
                    }
                }
            }

            // 3. توليد سكريبت الميكروتك (نص) مقسم حسب الصفحات
            String scriptText = generateMikrotikScript(cards);

            // 4. توليد كائن الـ PDF (استدعاء الدالة الجديدة التي تعيد ملف)
            String selectedBg = autoCompleteBackground.getText().toString();
            PdfDocument pdfDoc = createPdfObject(cards, selectedBg, pages);

            onScreen(() -> {
                dismissLoadingDialog();
                if (pdfDoc != null) {
                    // 5. حفظ الملفين ومشاركتهم معاً
                    saveAndShareBoth(pdfDoc, scriptText);
                } else {
                    Toast.makeText(this, t("فشل إنشاء ملف PDF"), Toast.LENGTH_SHORT).show();
                }
            });

        } catch (Exception e) {
            onScreen(() -> {
                dismissLoadingDialog();
                Toast.makeText(this, t("حدث خطأ: {0}", e.getMessage()), Toast.LENGTH_SHORT).show();
            });
        }
    }).start();
}


    private List<CardData> prepareCardsData(int totalCards, String profile) {
        List<CardData> cards = new ArrayList<>();
        int uLen = 6;
        try { uLen = Integer.parseInt(etUsernameLength.getText().toString()); } catch (Exception e) {}
        
        String prefix = etUsernamePrefix.getText().toString();
        int passOption = radioGroupPassword.getCheckedRadioButtonId();

        for (int i = 0; i < totalCards; i++) {
            String uname = prefix + generateRandomString(uLen);
            String pwd = "";
            if (passOption == R.id.rbRandomPassword) {
                int pLen = 6;
                try { pLen = Integer.parseInt(etPasswordLength.getText().toString()); } catch (Exception e) {}
                pwd = generateRandomString(pLen);
            }
            else if (passOption == R.id.rbSamePassword) pwd = uname;

            cards.add(new CardData(uname, pwd, etValidityDays.getText().toString(), etDataLimit.getText().toString(),
                    etNetworkName.getText().toString(), etComment.getText().toString(), etMikroComment.getText().toString(),
                    profile));
        }
        return cards;
    }

    // إنشاء PDF بنفس الطريقة الأصلية
  private PdfDocument createPdfObject(List<CardData> cards, String backgroundName, int totalPages) {
    try {
        PdfDocument pdfDocument = new PdfDocument();
        // مقاسات الصفحة A4 ثابتة
        int pageWidth = 595;
        int pageHeight = 842;

        // جلب الإعدادات من الواجهة
        int cardsPerRow = sbCardsPerRow.getProgress() <= 0 ? 1 : sbCardsPerRow.getProgress();
        int cardsPerColumn = sbCardsPerColumn.getProgress() <= 0 ? 1 : sbCardsPerColumn.getProgress();
        int cardsPerPage = cardsPerRow * cardsPerColumn;

        // حساب حجم الكرت تلقائياً
        int cardWidth = (pageWidth - 20) / cardsPerRow;
        int cardHeight = (pageHeight - 20) / cardsPerColumn;

        CheckBox cbOnlyUserSymbol = findViewById(R.id.cbOnlyUserSymbol);
        float userSymbolSize = (sbFontSize != null) ? sbFontSize.getProgress() : 12f;
        float posXPercent = (sbPosX != null) ? sbPosX.getProgress() / 100f : 0.5f;
        float posYPercent = (sbPosY != null) ? sbPosY.getProgress() / 100f : 0.5f;

        Bitmap bgBitmap = null;
        if (customTemplateBitmap != null) {
            bgBitmap = customTemplateBitmap;
        } else {
            int bgResId = getResources().getIdentifier(backgroundName, "drawable", getPackageName());
            if (bgResId != 0) bgBitmap = BitmapFactory.decodeResource(getResources(), bgResId);
        }

        int cardIndex = 0;
        
        // الحلقة الخارجية: عدد الصفحات (totalPages)
        for (int p = 0; p < totalPages; p++) {
            
            // إذا انتهت الكروت تماماً قبل الوصول لعدد الصفحات، نتوقف (إلا إذا كنت تريد تكرارها)
            if (cardIndex >= cards.size()) break;

            PdfDocument.PageInfo pageInfo = new PdfDocument.PageInfo.Builder(pageWidth, pageHeight, p + 1).create();
            PdfDocument.Page page = pdfDocument.startPage(pageInfo);
            Canvas canvas = page.getCanvas();
            Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

            // حساب الهوامش لتوسيط المحتوى
            float horizontalMargin = (pageWidth - cardsPerRow * cardWidth) / 2f;
            float verticalMargin = (pageHeight - cardsPerColumn * cardHeight) / 2f;

            // الحلقة الداخلية: توزيع الكروت داخل الصفحة الواحدة
            for (int i = 0; i < cardsPerPage; i++) {
                if (cardIndex >= cards.size()) break;

                CardData card = cards.get(cardIndex++);

                int row = i / cardsPerRow;
                int col = i % cardsPerRow;
                float x = horizontalMargin + col * cardWidth;
                float y = verticalMargin + row * cardHeight;

                // 1. رسم الخلفية
                if (bgBitmap != null) {
                    canvas.drawBitmap(bgBitmap, null, new Rect((int)x, (int)y, (int)(x + cardWidth), (int)(y + cardHeight)), null);
                }

                // 2. حساب موقع الرمز المتحرك
                float moveX = x + (cardWidth * posXPercent);
                float moveY = y + (cardHeight * posYPercent);

                if (cbOnlyUserSymbol != null && cbOnlyUserSymbol.isChecked()) {
                    // حالة القالب الجاهز
                    paint.setColor(0xFF0033CC);
                    paint.setTextSize(userSymbolSize); 
                    paint.setFakeBoldText(true);
                    paint.setTextAlign(Paint.Align.CENTER);
                    canvas.drawText(card.getUsername(), moveX, moveY, paint);
                } else {
                    // حالة القالب الفارغ (كل البيانات)
                    
                    // اسم الشبكة
                    paint.setColor(0xFF900900);
                    paint.setTextSize(10f); // تصغير بسيط للتناسب مع التقسيم الجديد
                    paint.setFakeBoldText(true);
                    paint.setTextAlign(Paint.Align.CENTER);
                    canvas.drawText(card.getNetworkName(), x + cardWidth / 2f, y + (cardHeight * 0.2f), paint);

                    // الرمز 👈
                    paint.setColor(0xFF000000);
                    paint.setTextSize(8f);
                    paint.setFakeBoldText(false);
                    paint.setTextAlign(Paint.Align.RIGHT);
                    canvas.drawText(t("الرمز 👈"), x + cardWidth - 5, y + (cardHeight / 2f), paint);

                    // رقم الكرت (الرمز)
                    paint.setColor(0xFF0033CC);
                    paint.setTextSize(userSymbolSize); 
                    paint.setFakeBoldText(true);
                    paint.setTextAlign(Paint.Align.CENTER);
                    canvas.drawText(card.getUsername(), moveX, moveY, paint);

                    // الصلاحية
                    paint.setColor(0xFF000000);
                    paint.setTextSize(8f);
                    paint.setTextAlign(Paint.Align.LEFT);
                    canvas.drawText(t("{0} يوم", card.getValidityDays()), x + 5, y + (cardHeight / 2f), paint);

                    // السطر السفلي
                    paint.setTextAlign(Paint.Align.CENTER);
                    paint.setTextSize(8f);
                    String info = t("{0} - {1}جيجا", card.getComment(), card.getDataLimit());
                    canvas.drawText(info, x + cardWidth / 2f, y + cardHeight - 5, paint);
                }
            }
            pdfDocument.finishPage(page);
        }

   return pdfDocument;
    } catch (Exception e) {
        e.printStackTrace();
        return null;
    }
}


         /*   onScreen(() -> {
                dismissLoadingDialog();
                showSavePdfDialog(pdfDocument);
            });

        } catch (Exception e) {
            e.printStackTrace();
            runOnUiThread(this::dismissLoadingDialog);
        }
    }*/

    private void showSavePdfDialog(PdfDocument pdfDocument) {
        File downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
        EditText input = new EditText(this);
        input.setHint(t("أدخل اسم الملف..."));

        new androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle(t("حفظ PDF"))
                .setView(input)
                .setCancelable(false)
                .setPositiveButton(t("حفظ ومشاركة"), (dialog, which) -> {
                    String fileName = input.getText().toString().trim();
                    if (fileName.isEmpty()) fileName = "hotspot_cards_" + System.currentTimeMillis();
                    File finalFile = new File(downloads, fileName + ".pdf");

                    try (FileOutputStream fos = new FileOutputStream(finalFile)) {
                        pdfDocument.writeTo(fos);
                        pdfDocument.close();
                        Toast.makeText(this, t("تم الحفظ في التنزيلات"), Toast.LENGTH_SHORT).show();

                        Uri uri = FileProvider.getUriForFile(this, getPackageName() + ".provider", finalFile);
                        Intent intentShare = new Intent(Intent.ACTION_SEND);
                        intentShare.setType("application/pdf");
                        intentShare.putExtra(Intent.EXTRA_STREAM, uri);
                        intentShare.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                        startActivity(Intent.createChooser(intentShare, t("شارك الملف")));
                    } catch (IOException e) { e.printStackTrace(); }
                })
                .setNegativeButton(t("إلغاء"), (dialog, which) -> pdfDocument.close())
                .show();
    }

    private void updateLivePreview() {
    try {
        Bitmap baseBitmap = null;
        
        // جلب النص الظاهر في الـ AutoComplete
        String selectedBg = autoCompleteBackground.getText().toString();
        
        // --- التعديل الجوهري هنا ---
        // 1. تحقق أولاً إذا كان المتغير customTemplateBitmap يحتوي على صورة (تم جلبها في الـ Listener)
        // أو إذا كان النص المختار يشير إلى قالب محفوظ
        if (customTemplateBitmap != null && (selectedBg.contains(t("قالب محفوظ")) || selectedBg.startsWith("template_"))) {
            baseBitmap = customTemplateBitmap.copy(Bitmap.Config.ARGB_8888, true);
        } else {
            // 2. إذا لم يكن قالباً محفوظاً، ابحث عنه في الـ Drawable
            int resId = getResources().getIdentifier(selectedBg, "drawable", getPackageName());
            if (resId != 0) {
                baseBitmap = BitmapFactory.decodeResource(getResources(), resId).copy(Bitmap.Config.ARGB_8888, true);
            }
        }
        
        // إذا لم نجد صورة، لا تكمل الرسم
        if (baseBitmap == null) return; {
            Canvas canvas = new Canvas(baseBitmap);
            Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

            float w = baseBitmap.getWidth();
            float h = baseBitmap.getHeight();
            float s = w / 200f; // معامل التناسب الذكي

            // --- جلب قيم التحكم الخاصة بالرمز فقط ---
            float userSymbolSize = sbFontSize.getProgress() * s; // حجم الرمز المختار
            float moveX = (sbPosX.getProgress() / 100f) * w;    // موقع الرمز أفقي
            float moveY = (sbPosY.getProgress() / 100f) * h;    // موقع الرمز رأسي

            if (cbOnlyUserSymbol != null && cbOnlyUserSymbol.isChecked()) {
                
                // الحالة الأولى: طباعة الرمز فقط (تحكم كامل بالحجم والموقع)
                paint.setColor(0xFF0033CC);
                paint.setTextSize(userSymbolSize); 
                paint.setFakeBoldText(true);
                paint.setTextAlign(Paint.Align.CENTER);
                canvas.drawText("x528981", moveX, moveY, paint);

            } else {
                
                // الحالة الثانية: طباعة كافة المعلومات (الرمز فقط هو المتغير)
                
                // 1. اسم الشبكة (ثابت الحجم والمكان)
                paint.setColor(0xFF900900);
                paint.setTextSize(12f * s); 
                paint.setFakeBoldText(true);
                paint.setTextAlign(Paint.Align.CENTER);
                canvas.drawText(etNetworkName.getText().toString(), w / 2f, 15f * s, paint);

                // 2. الرمز 👈 (ثابت الحجم والمكان)
                paint.setColor(0xFF000000);
                paint.setTextSize(10f * s); 
                paint.setFakeBoldText(false);
                paint.setTextAlign(Paint.Align.RIGHT);
                canvas.drawText(t("الرمز 👈"), w - (10f * s), h / 2f + (4f * s), paint);

                // 3. رقم الكرت (الرمز المتغير - يتبع الـ SeekBar)
                paint.setColor(0xFF0033CC);
                paint.setTextSize(userSymbolSize); // متغير
                paint.setFakeBoldText(true);
                paint.setTextAlign(Paint.Align.CENTER);
                canvas.drawText("x528981", moveX, moveY, paint); // متغير المكان

                // 4. الصلاحية (ثابت الحجم والمكان)
                paint.setColor(0xFF000000);
                paint.setTextSize(10f * s);
                paint.setFakeBoldText(false);
                paint.setTextAlign(Paint.Align.LEFT);
                String days = t("{0} يوم", (etValidityDays.getText().toString().isEmpty() ? "0" : etValidityDays.getText().toString()));
                canvas.drawText(days, 5f * s, h / 2f + (4f * s), paint);

                // 5. السطر السفلي (ثابت الحجم والمكان)
                paint.setTextAlign(Paint.Align.CENTER);
                paint.setTextSize(10f * s);
                String infoText = t("{0} -- الحجم  {1} جيجا  ", etComment.getText().toString(), (etDataLimit.getText().toString().isEmpty() ? "0" : etDataLimit.getText().toString()));
                canvas.drawText(infoText, w / 2f, h - (5f * s), paint);
            }

            ivCardPreview.setImageBitmap(baseBitmap);
        }
    } catch (Exception e) {
        e.printStackTrace();
    }
}


    /** يعيد الكروت التي قبلها الراوتر. */
    private List<CardData> uploadCardsToMikrotik(List<CardData> cards) {
        List<CardData> uploaded = new ArrayList<>();
        try {
            int port = TextUtils.isEmpty(mikrotikPort) ? 8728 : Integer.parseInt(mikrotikPort);
            ApiConnection conn = RouterSockets.connect(mikrotikIp, port);
            conn.login(mikrotikUsername, mikrotikPassword);
            for (CardData card : cards) {
                String cmd = "/ip/hotspot/user/add name=" + ArchiveRouter.quote(card.getUsername());
                if (!card.getPassword().isEmpty()) cmd += " password=" + ArchiveRouter.quote(card.getPassword());
                cmd += " profile=" + ArchiveRouter.quote(card.getProfile());
                if (!card.getMikroComment().isEmpty()) cmd += " comment=" + ArchiveRouter.quote(card.getMikroComment());
                if (!card.getValidityDays().isEmpty()) cmd += " limit-uptime=" + card.getValidityDays() + "d";
                if (!card.getDataLimit().isEmpty()) {
                    long bytes = (long)(Double.parseDouble(card.getDataLimit()) * 1024 * 1024 * 1024);
                    cmd += " limit-bytes-total=" + bytes;
                }
                try {
                    conn.execute(cmd);
                    uploaded.add(card);
                } catch (MikrotikApiException e) {
                    if (!RouterOps.rejected(e)) throw e;
                    // كرت مرفوض (مكرر مثلاً): نكمل البقية
                }
            }
            RouterSockets.close(conn);
        } catch (Exception e) {
            runOnUiThread(() -> Toast.makeText(this, t("خطأ بالرفع: {0}", e.getMessage()), Toast.LENGTH_SHORT).show());
        }
        return uploaded;
    }

    private void saveSettings() {
    SharedPreferences sharedPreferences = getSharedPreferences("CardSettings", MODE_PRIVATE);
    SharedPreferences.Editor editor = sharedPreferences.edit();
    
    editor.putInt("fontSize", sbFontSize.getProgress());
    editor.putInt("posX", sbPosX.getProgress());
    editor.putInt("posY", sbPosY.getProgress());
    editor.putBoolean("onlySymbol", cbOnlyUserSymbol.isChecked());
        editor.putInt("cardsPerRow", sbCardsPerRow.getProgress());
editor.putInt("cardsPerColumn", sbCardsPerColumn.getProgress());

    
    editor.apply(); // حفظ البيانات في الخلفية
}

    
    private void loadSettings() {
    SharedPreferences sharedPreferences = getSharedPreferences("CardSettings", MODE_PRIVATE);
    
    // استرجاع القيم (مع وضع قيم افتراضية في حال أول مرة يفتح التطبيق)
    int fontSize = sharedPreferences.getInt("fontSize", 12);
    int posX = sharedPreferences.getInt("posX", 55);
    int posY = sharedPreferences.getInt("posY", 40);
    boolean onlySymbol = sharedPreferences.getBoolean("onlySymbol", false);
        
        int row = sharedPreferences.getInt("cardsPerRow", 4);
int col = sharedPreferences.getInt("cardsPerColumn", 14);
sbCardsPerRow.setProgress(row);
sbCardsPerColumn.setProgress(col);
// تحديث النصوص عند الفتح
tvPerRowStatus.setText(t("عدد الكروت بالعرض: {0}", row));
tvPerColumnStatus.setText(t("عدد الكروت بالطول: {0}", col));
tvTotalCardsStatus.setText(t("إجمالي الكروت في الصفحة: {0}", (row * col)));

    
   //  تطبيق القيم على العناصر في الواجهة
    sbFontSize.setProgress(fontSize);
    sbPosX.setProgress(posX);
    sbPosY.setProgress(posY);
    cbOnlyUserSymbol.setChecked(onlySymbol);
    
    // تحديث حالة الخانات بناءً على الـ CheckBox
    toggleFields(!onlySymbol);
}
    

    private void openGallery() {
        Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
        intent.setType("image/*");
        startActivityForResult(Intent.createChooser(intent, t("اختر القالب")), PICK_IMAGE_REQUEST);
    }

  @Override
protected void onActivityResult(int requestCode, int resultCode, Intent data) {
    super.onActivityResult(requestCode, resultCode, data);
    if (requestCode == PICK_IMAGE_REQUEST && resultCode == RESULT_OK && data != null) {
        try {
            Bitmap selectedBitmap = BitmapFactory.decodeStream(getContentResolver().openInputStream(data.getData()));
            
            // 1. الحفظ في الذاكرة بنفس الصيغة التي يقرأها الكلاس المساعد
            String fileName = "template_" + System.currentTimeMillis() + ".png";
            File mypath = new File(getFilesDir(), fileName);
            
            FileOutputStream fos = new FileOutputStream(mypath);
            selectedBitmap.compress(Bitmap.CompressFormat.PNG, 100, fos);
            fos.close();

            // 2. إعادة تشغيل الـ Setup لتظهر الصورة الجديدة في القائمة
            setupBackgroundSpinner();
            
            Toast.makeText(this, t("تم حفظ القالب بنجاح"), Toast.LENGTH_SHORT).show();
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}


    private void toggleFields(boolean state) {
        etValidityDays.setEnabled(state);
        etDataLimit.setEnabled(state);
        etNetworkName.setEnabled(state);
        etComment.setEnabled(state);
    }

  private void setupBackgroundSpinner() {
    BackgroundDropdownHelper.setup(this, autoCompleteBackground, backgroundName -> {
        if (backgroundName.startsWith("template_")) {
            // إذا كان الاسم يبدأ بـ template_ فهو ملف محفوظ في الذاكرة
            File imgFile = new File(getFilesDir(), backgroundName);
            customTemplateBitmap = BitmapFactory.decodeFile(imgFile.getAbsolutePath());
        } else {
            // إذا كان اسماً عادياً (مثل card18) فهو من ملفات drawable
            customTemplateBitmap = null; 
        }
        updateLivePreview(); // تحديث المعاينة فوراً
    });
}



    private void setupProfilesSpinner() {
        new Thread(() -> {
            List<String> profiles = new ArrayList<>();
            try {
                int port = TextUtils.isEmpty(mikrotikPort) ? 8728 : Integer.parseInt(mikrotikPort);
                ApiConnection conn = RouterSockets.connect(mikrotikIp, port);
                conn.login(mikrotikUsername, mikrotikPassword);
                List<Map<String, String>> res = conn.execute("/ip/hotspot/user/profile/print");
                for (Map<String, String> m : res) {
                    if (m.get("name") != null) profiles.add(m.get("name"));
                }
                conn.close();
                onScreen(() -> {
                    ArrayAdapter<String> ad = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, profiles);
                    spinnerProfiles.setAdapter(ad);
                });
            } catch (Exception ignored) {}
        }).start();
    }

    private void showLoadingDialog(String title, String msg) {
        progressDialog = new ProgressDialog(this);
        progressDialog.setTitle(title);
        progressDialog.setMessage(msg);
        progressDialog.setCancelable(false);
        progressDialog.show();
    }

    private void dismissLoadingDialog() {
        if (progressDialog != null && progressDialog.isShowing()) progressDialog.dismiss();
    }

    private String generateRandomString(int len) {
        StringBuilder sb = new StringBuilder(len);
        for (int i = 0; i < len; i++) sb.append(CHARS.charAt(random.nextInt(CHARS.length())));
        return sb.toString();
    }

    private void deleteCurrentTemplate() {
    File directory = getFilesDir();
    File[] files = directory.listFiles((dir, name) -> name.startsWith("template_") && name.endsWith(".png"));

    if (files != null && files.length > 0) {
        for (File file : files) {
            file.delete(); // مسح الملفات فعلياً
        }
        customTemplateBitmap = null;
        setupBackgroundSpinner(); // لتحديث القائمة المنسدلة فوراً
        updateLivePreview();
        Toast.makeText(this, t("تم حذف القوالب بنجاح"), Toast.LENGTH_SHORT).show();
    }
}


    
   



//لحفظ القالب
private String saveImageToInternalStorage(Bitmap bitmap) {
    File directory = getFilesDir(); // مجلد التطبيق الخاص
    File mypath = new File(directory, "custom_card_template.png");

    FileOutputStream fos = null;
    try {
        fos = new FileOutputStream(mypath);
        // حفظ الصورة بجودة عالية
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, fos);
    } catch (Exception e) {
        e.printStackTrace();
    } finally {
        try { if (fos != null) fos.close(); } catch (IOException e) { e.printStackTrace(); }
    }
    return mypath.getAbsolutePath();
}

    private static class CardData {
        private final String username, password, validityDays, dataLimit, networkName, comment, mikroComment, profile;
        CardData(String u, String p, String v, String d, String n, String c, String mc, String pr) {
            this.username = u; this.password = p; this.validityDays = v; this.dataLimit = d;
            this.networkName = n; this.comment = c; this.mikroComment = mc; this.profile = pr;
        }
        public String getUsername() { return username; }
        public String getPassword() { return password; }
        public String getValidityDays() { return validityDays; }
        public String getDataLimit() { return dataLimit; }
        public String getNetworkName() { return networkName; }
        public String getComment() { return comment; }
        public String getMikroComment() { return mikroComment; }
        public String getProfile() { return profile; }
    }

//دالة توليد الكروت وحفظ السكربت مقسم 

    private String generateMikrotikScript(List<CardData> cards) {
    if (cards == null || cards.isEmpty()) return "";

    StringBuilder sb = new StringBuilder();
    int cardsPerRow = sbCardsPerRow.getProgress() <= 0 ? 1 : sbCardsPerRow.getProgress();
    int cardsPerColumn = sbCardsPerColumn.getProgress() <= 0 ? 1 : sbCardsPerColumn.getProgress();
    int cardsPerPage = cardsPerRow * cardsPerColumn;

    for (int i = 0; i < cards.size(); i += cardsPerPage) {
        sb.append(":foreach user in={");
        for (int j = i; j < (i + cardsPerPage) && j < cards.size(); j++) {
            sb.append("\"").append(cards.get(j).getUsername()).append("\"");
            if (j < (i + cardsPerPage - 1) && j < (cards.size() - 1)) sb.append(";");
        }

        CardData c = cards.get(0);
        int mb = 0;
        try { mb = (int)(Double.parseDouble(c.getDataLimit()) * 1024); } catch (Exception ignored) {}

        sb.append("} do={ /ip hotspot user add name=$user password=\"\" profile=\"")
          .append(c.getProfile()).append("\" limit-bytes-total=").append(mb).append("M ")
          .append("limit-uptime=").append(c.getValidityDays()).append("d ")
          .append("server=all comment=\"").append(c.getMikroComment()).append("\" }\n\n");
    }
    return sb.toString();
}

    private void saveAndShareBoth(PdfDocument pdfDoc, String scriptText) {
    File downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
    String baseName = "hotspot_" + System.currentTimeMillis();
    File pdfFile = new File(downloads, baseName + ".pdf");
    File txtFile = new File(downloads, baseName + ".txt");

    try {
        // حفظ PDF
        FileOutputStream fosPdf = new FileOutputStream(pdfFile);
        pdfDoc.writeTo(fosPdf);
        pdfDoc.close();
        fosPdf.close();

        // حفظ Text
        FileOutputStream fosTxt = new FileOutputStream(txtFile);
        fosTxt.write(scriptText.getBytes());
        fosTxt.close();

        // مشاركة الملفين
        ArrayList<Uri> uris = new ArrayList<>();
        uris.add(FileProvider.getUriForFile(this, getPackageName() + ".provider", pdfFile));
        uris.add(FileProvider.getUriForFile(this, getPackageName() + ".provider", txtFile));

        Intent intent = new Intent(Intent.ACTION_SEND_MULTIPLE);
        intent.setType("*/*");
        intent.putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        startActivity(Intent.createChooser(intent, t("مشاركة الملفات")));

    } catch (IOException e) {
        Toast.makeText(this, t("خطأ في الحفظ: {0}", e.getMessage()), Toast.LENGTH_SHORT).show();
    }
}


}
