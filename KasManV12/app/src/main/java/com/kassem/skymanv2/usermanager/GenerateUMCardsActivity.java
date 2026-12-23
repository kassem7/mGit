

package com.kassem.skymanv2.usermanager;
import com.kassem.skymanv2.accounting.Billing;
import com.kassem.skymanv2.accounting.Session;
import com.kassem.skymanv2.BackgroundDropdownHelper; 
import com.kassem.skymanv2.R;
import android.Manifest;
import android.content.pm.PackageManager;
import java.util.HashMap;
import android.widget.AdapterView;
import android.graphics.Color;
import android.widget.CheckBox;
import android.widget.SeekBar;
import android.widget.CompoundButton;import android.content.SharedPreferences;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.os.Bundle;
import android.os.Environment;
import android.text.TextUtils;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.RadioGroup;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.ImageView;
import android.content.Intent;
import android.net.Uri;

import android.widget.AutoCompleteTextView;
import android.content.Context;
import android.view.LayoutInflater;

import androidx.annotation.Nullable;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.core.content.FileProvider;

import android.graphics.pdf.PdfDocument;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Arrays;


import me.legrange.mikrotik.ApiConnection;
import me.legrange.mikrotik.MikrotikApiException;

import javax.net.SocketFactory;

public class GenerateUMCardsActivity extends AppCompatActivity {

        private static final int PERMISSION_REQUEST_CODE = 200;
    private static final SecureRandom random = new SecureRandom();
    private static final String CHARS = "0123456789";

    private ImageView btnBack;
    private TextView tvHeaderTitle;
    private EditText etPages, etUsernamePrefix, etUsernameLength, etPasswordLength,
            etValidityDays, etDataLimit, etNetworkName, etComment, etMikroComment;
    private RadioGroup radioGroupPassword;
    private Spinner spinnerProfiles;
    private Button btnGenerateCards;
   private Button btnGenerateCardsTest;
    private ImageView ivCardPreview;
    private static final int PICK_IMAGE_REQUEST = 1;
    private Bitmap customTemplateBitmap = null; // سيخزن الصورة المختارة
    private Button btnUploadCustomTemplate;
   private SeekBar sbFontSize; 
   // تعريف المتغير هناprivate SeekBar sbFontSize;
private SeekBar sbPosX; // إضافة هذا
private SeekBar sbPosY; // إضافة هذا

    
    // بيانات الميكروتك واكتشاف الإصدار تلقائياً
    private String mikrotikIp, mikrotikUsername, mikrotikPassword, mikrotikPort;
    private boolean isVersion7 = false; // هذا المتغير مهم جداً لتحديد نوع الأوامر المرسلة للسيرفر

    // قوائم الربط والبيانات (هذه هي التي ستمتلئ عند تشغيل setupProfilesSpinner)
    private List<String> profileNames = new ArrayList<>();
    private List<Map<String, String>> fullProfilesList = new ArrayList<>();
    private List<Map<String, String>> allLimitations = new ArrayList<>();
    private List<Map<String, String>> profileToLimitLinks = new ArrayList<>();
   private CheckBox cbOnlyUserSymbol;

private SeekBar sbCardsPerRow, sbCardsPerColumn;
private TextView tvPerRowStatus, tvPerColumnStatus, tvTotalCardsStatus;
private AutoCompleteTextView autoCompleteBackground;

   @Override
protected void onCreate(Bundle savedInstanceState) {
    super.onCreate(savedInstanceState);
    setContentView(R.layout.activity_generate_um_cards); 

    // --- الهيدر ---
    btnBack = findViewById(R.id.btnBack);  
    tvHeaderTitle = findViewById(R.id.tvHeaderTitle);  
    
    // 1.     

    if (tvHeaderTitle != null) {  
        tvHeaderTitle.setText("إضافة عدة كرووت");  
    }  

    if (btnBack != null) {  
        btnBack.setOnClickListener(v -> finish());  
    }

    // 2. تحديث حالة التفعيل وإضافة ميزة الضغط للتفاصيل
    
    // إضافة سطر التفعيل المختصر هنا
    ActivationUmManager.setupHeaderStatus(this);
        
        

    // --- ربط عناصر الواجهة ---
    tvPerRowStatus = findViewById(R.id.tvPerRowStatus);
tvPerColumnStatus = findViewById(R.id.tvPerColumnStatus);
tvTotalCardsStatus = findViewById(R.id.tvTotalCardsStatus);
sbCardsPerRow = findViewById(R.id.sbCardsPerRow);
sbCardsPerColumn = findViewById(R.id.sbCardsPerColumn);

    etPages = findViewById(R.id.etNumberOfPages);
    etUsernamePrefix = findViewById(R.id.etUsernamePrefix);
    etUsernameLength = findViewById(R.id.etUsernameLength);
    etPasswordLength = findViewById(R.id.etPasswordLength);
    etValidityDays = findViewById(R.id.etValidityDays);
    etDataLimit = findViewById(R.id.etDataLimit);
    etNetworkName = findViewById(R.id.etNetworkName);
    etComment = findViewById(R.id.etComment);
    etMikroComment = findViewById(R.id.etMikroComment);
    radioGroupPassword = findViewById(R.id.radioGroupPassword);
     autoCompleteBackground = findViewById(R.id.autoCompleteBackground);
    ivCardPreview = findViewById(R.id.ivCardPreview);
    btnUploadCustomTemplate = findViewById(R.id.btnUploadCustomTemplate);
    


    // ربط الزر الجديد الخاص بالحذف (الذي أضفناه في XML)
    Button btnDeleteCustomTemplate = findViewById(R.id.btnDeleteCustomTemplate);
    
    spinnerProfiles = findViewById(R.id.spinnerProfiles);
    btnGenerateCards = findViewById(R.id.btnGenerateCards);
   btnGenerateCardsTest = findViewById(R.id.btnGenerateCardsTest);
       cbOnlyUserSymbol = findViewById(R.id.cbOnlyUserSymbol);


    // --- جعل حقول الصلاحية والجيجا للقراءة فقط (Auto-filled) ---
       
       
       // ربط المتغير بالواجهة
sbFontSize = findViewById(R.id.sbFontSize);

// إضافة المستمع لتحديث المعاينة فوراً
sbFontSize = findViewById(R.id.sbFontSize);
sbPosX = findViewById(R.id.sbPosX); // تأكد أن الـ ID مطابق لما في XML
sbPosY = findViewById(R.id.sbPosY); // تأكد أن الـ ID مطابق لما في XML
        
       // مستمع موحد للأشرطة الثلاثة (الحجم، الموقع X، الموقع Y)
SeekBar.OnSeekBarChangeListener moveListener = new SeekBar.OnSeekBarChangeListener() {
    @Override
    public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
        // تحديث المعاينة فوراً أثناء التحريك
        updateLivePreview();
        // حفظ الإعدادات لكي لا تضيع عند إغلاق التطبيق
        saveSettings();
    }

    @Override public void onStartTrackingTouch(SeekBar seekBar) {}
    @Override public void onStopTrackingTouch(SeekBar seekBar) {}
};

// ربط المستمع بالأشرطة
sbFontSize.setOnSeekBarChangeListener(moveListener);
sbPosX.setOnSeekBarChangeListener(moveListener);
sbPosY.setOnSeekBarChangeListener(moveListener);


// ربط الـ CheckBox من الواجهة
cbOnlyUserSymbol = findViewById(R.id.cbOnlyUserSymbol);
        
       sbCardsPerRow = findViewById(R.id.sbCardsPerRow);
sbCardsPerColumn = findViewById(R.id.sbCardsPerColumn);

       loadSettings();

// إضافة مستمع لحدث التغيير
cbOnlyUserSymbol.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
    @Override
    public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
        if (isChecked) {
            // --- في حالة تحديد "قالب جاهز" (تعطيل الخانات) ---
            
            // خانة الصلاحية
            etValidityDays.setEnabled(false);
            etValidityDays.setFocusable(false);
            
            // خانة حجم البيانات
            etDataLimit.setEnabled(false);
            etDataLimit.setFocusable(false);
            
            // خانة اسم الشبكة
            etNetworkName.setEnabled(false);
            etNetworkName.setFocusable(false);
            
            // خانة التعليق
            etComment.setEnabled(false);
            etComment.setFocusable(false);
            
            // (اختياري) يمكنك إضافة تنبيه بسيط للمستخدم
            Toast.makeText(GenerateUMCardsActivity.this, "تم تعطيل الخانات للقالب الجاهز", Toast.LENGTH_SHORT).show();

        } else {
            // --- في حالة إلغاء التحديد (تفعيل الخانات مرة أخرى) ---
            
            etValidityDays.setEnabled(true);
            etValidityDays.setFocusableInTouchMode(true);
            etValidityDays.setFocusable(true);

            etDataLimit.setEnabled(true);
            etDataLimit.setFocusableInTouchMode(true);
            etDataLimit.setFocusable(true);
            
            etNetworkName.setEnabled(true);
            etNetworkName.setFocusableInTouchMode(true);
            etNetworkName.setFocusable(true);

            etComment.setEnabled(true);
            etComment.setFocusableInTouchMode(true);
            etComment.setFocusable(true);
        }
        
        // تحديث المعاينة فوراً لتعكس التغيير
        updateLivePreview();
    }
});

// إضافة مستمع موحد للأشرطة الثلاثة لتحديث المعاينة فوراًحريك
SeekBar.OnSeekBarChangeListener gridListener = new SeekBar.OnSeekBarChangeListener() {
    @Override
    public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
        // منع القيمة من أن تكون صفر
        
        int rowCount = sbCardsPerRow.getProgress() == 0 ? 1 : sbCardsPerRow.getProgress();
        int colCount = sbCardsPerColumn.getProgress() == 0 ? 1 : sbCardsPerColumn.getProgress();
        
        // تحديث النصوص
        tvPerRowStatus.setText("عدد الكروت بالعرض: " + rowCount);
        tvPerColumnStatus.setText("عدد الكروت بالطول: " + colCount);
        tvTotalCardsStatus.setText("إجمالي الكروت في الصفحة: " + (rowCount * colCount));
        updateLivePreview();
        saveSettings(); // حفظ الإعدادات
         // تحديث المعاينة (اختياري)
    }
    @Override public void onStartTrackingTouch(SeekBar seekBar) {}
    @Override public void onStopTrackingTouch(SeekBar seekBar) {}
};

sbCardsPerRow.setOnSeekBarChangeListener(gridListener);
sbCardsPerColumn.setOnSeekBarChangeListener(gridListener);



        
       


    // --- إعدادات المعاينة الحية (Live Preview Logic) ---
    android.text.TextWatcher liveWatcher = new android.text.TextWatcher() {
        @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
        @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
            updateLivePreview(); 
        }
        @Override public void afterTextChanged(android.text.Editable s) {}
    };

    etNetworkName.addTextChangedListener(liveWatcher);
    etComment.addTextChangedListener(liveWatcher);

    // برمجة أزرار الإضافة والحذف
    btnUploadCustomTemplate.setOnClickListener(v -> openGallery());
    btnDeleteCustomTemplate.setOnClickListener(v -> deleteCurrentTemplate());

    // --- استلام بيانات الاتصال ---
    mikrotikIp = getIntent().getStringExtra("ip");
    mikrotikUsername = getIntent().getStringExtra("username");
    mikrotikPassword = getIntent().getStringExtra("password");
    mikrotikPort = getIntent().getStringExtra("port");

    radioGroupPassword.setOnCheckedChangeListener((group, checkedId) ->
            etPasswordLength.setVisibility(checkedId == R.id.rbRandomPassword ? View.VISIBLE : View.GONE)
    );

    // --- تشغيل الدوال الأساسية ---
    // هذه الدالة الآن ستقوم بفحص جميع القوالب المحفوظة وعرضها مرقمة
    setupBackgroundSpinner();
    setupProfilesSpinner(); 



    btnGenerateCards.setOnClickListener(v -> {
    // 1. فحص هل المستخدم لا يزال في الفترة التجريبية أو قام بالتفعيل مسبقاً
    if (ActivationUmManager.isUserAuthorized(this)) {
        
        // --- كودك الأصلي (سيعمل فقط إذا كان المستخدم مخولاً) ---
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.Q) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.WRITE_EXTERNAL_STORAGE)
                    != PackageManager.PERMISSION_GRANTED) {
                ActivityCompat.requestPermissions(this,
                        new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE},
                        PERMISSION_REQUEST_CODE);
                return;
            }
        }
        validateAndStartGeneration();
        // --- نهاية كودك الأصلي ---

    } else {
        // 2. إذا انتهت الـ 7 أيام ولم يتم التفعيل، تظهر رسالة طلب الكود
        ActivationUmManager.showActivationDialog(this);
    }
});

        // طباعة التجربة تنتج كروتاً غير محسوبة، لذلك لا تظهر للموزع
        if (Session.isDistributor()) btnGenerateCardsTest.setVisibility(View.GONE);
        //تجربة الطباعة
        btnGenerateCardsTest.setOnClickListener(v -> {
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.Q) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.WRITE_EXTERNAL_STORAGE)
                    != PackageManager.PERMISSION_GRANTED) {
                ActivityCompat.requestPermissions(this,
                        new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE},
                        PERMISSION_REQUEST_CODE);
                return;
            }
        }
        validateAndStartGenerationTest();
    });

    // تحديث المعاينة لأول مرة
   ivCardPreview.post(() -> updateLivePreview());
}




    // تحميل صور الخلفيات من مجلد drawable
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
        Toast.makeText(this, "تم حذف القوالب بنجاح", Toast.LENGTH_SHORT).show();
    }
}




    
 private void openGallery() {
    Intent intent = new Intent();
    intent.setType("image/*");
    intent.setAction(Intent.ACTION_GET_CONTENT);
    startActivityForResult(Intent.createChooser(intent, "اختر قالب الكرت"), PICK_IMAGE_REQUEST);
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
            
            Toast.makeText(this, "تم حفظ القالب بنجاح", Toast.LENGTH_SHORT).show();
        } catch (Exception e) {
            e.printStackTrace();
        }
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




    // جلب بروفايلات User Manager من الميكروتك
        private void setupProfilesSpinner() {
    new Thread(() -> {
        try {
            int portNumber = TextUtils.isEmpty(mikrotikPort) ? 8728 : Integer.parseInt(mikrotikPort);
            ApiConnection connection = ApiConnection.connect(SocketFactory.getDefault(), mikrotikIp, portNumber, 10000);
            connection.login(mikrotikUsername, mikrotikPassword);

            try {
                // محاولة جلب بيانات v7
                fullProfilesList = connection.execute("/user-manager/profile/print");
                allLimitations = connection.execute("/user-manager/limitation/print");
                profileToLimitLinks = connection.execute("/user-manager/profile-limitation/print");
                isVersion7 = true;
            } catch (Exception e) {
                // التراجع لجلب بيانات v6
                fullProfilesList = connection.execute("/tool/user-manager/profile/print");
                allLimitations = connection.execute("/tool/user-manager/limitation/print");
                profileToLimitLinks = connection.execute("/tool/user-manager/profile-limitation/print");
                isVersion7 = false;
            }
            connection.close();

            runOnUiThread(() -> {
                profileNames.clear();
                for (Map<String, String> p : fullProfilesList) {
                    if (p.get("name") != null) profileNames.add(p.get("name"));
                }
                
                ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, profileNames);
                adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
                spinnerProfiles.setAdapter(adapter);
                
                // تشغيل المستمع التلقائي
                setupAutoFillListener();
            });
        } catch (Exception e) {
            e.printStackTrace();
            runOnUiThread(() -> Toast.makeText(this, "فشل جلب البيانات: " + e.getMessage(), Toast.LENGTH_LONG).show());
        }
    }).start();
}

private void validateAndStartGenerationTest() {
    String prefix = etUsernamePrefix.getText().toString().trim();
    String sPages = etPages.getText().toString().trim();
    String sUsernameLength = etUsernameLength.getText().toString().trim();

    // التحقق من المدخلات
    if (TextUtils.isEmpty(sPages) || Integer.parseInt(sPages) <= 0) {
        Toast.makeText(this, "الرجاء إدخال عدد الصفحات (أكبر من 0)", Toast.LENGTH_SHORT).show();
        return;
    }
    if (TextUtils.isEmpty(sUsernameLength) || Integer.parseInt(sUsernameLength) <= 0) {
        Toast.makeText(this, "الرجاء إدخال طول اسم المستخدم (أكبر من 0)", Toast.LENGTH_SHORT).show();
        return;
    }

    int pages = Integer.parseInt(sPages);
    int usernameLength = Integer.parseInt(sUsernameLength);
    int checkedRadioButtonId = radioGroupPassword.getCheckedRadioButtonId();
    int passwordLength = 0;

    if (checkedRadioButtonId == R.id.rbRandomPassword) {
        String sPass = etPasswordLength.getText().toString().trim();
        if (TextUtils.isEmpty(sPass) || Integer.parseInt(sPass) <= 0) {
            Toast.makeText(this, "الرجاء إدخال طول كلمة المرور (أكبر من 0)", Toast.LENGTH_SHORT).show();
            return;
        }
        passwordLength = Integer.parseInt(sPass);
    }

    String selectedProfile = (String) spinnerProfiles.getSelectedItem();
    int cardsPerPage = 100;
    int totalCards = pages * cardsPerPage;
    List<CardData> cards = new ArrayList<>(totalCards);

    // 1. إظهار شريط التقدم قبل بدء العمل
    android.app.ProgressDialog progressDialog = new android.app.ProgressDialog(this);
    progressDialog.setTitle("جاري معالجة الكروت");
    progressDialog.setMessage("جاري الطباعة...");
    progressDialog.setProgressStyle(android.app.ProgressDialog.STYLE_HORIZONTAL);
    progressDialog.setMax(totalCards);
    progressDialog.setCancelable(false); // منع المستخدم من الإغلاق حتى ينتهي العمل
    progressDialog.show();

    // 2. إنشاء البيانات في الخلفية
    for (int i = 0; i < totalCards; i++) {
        String unameRandomPart = generateRandomString(usernameLength);
        String uname = prefix + unameRandomPart;
        String pwd;

        if (checkedRadioButtonId == R.id.rbRandomPassword) {
            pwd = generateRandomString(passwordLength);
        } else if (checkedRadioButtonId == R.id.rbSamePassword) {
            pwd = uname;
        } else {
            pwd = "";
        }

        cards.add(new CardData(uname, pwd,
                etValidityDays.getText().toString().trim(),
                etDataLimit.getText().toString().trim(),
                etNetworkName.getText().toString().trim(),
                etComment.getText().toString().trim(),
                etMikroComment.getText().toString().trim(),
                selectedProfile));
    }

    // 3. بدء عملية الرفع والطباعة في Thread منفصل
    new Thread(() -> {
        // الرفع للميكروتك (مررنا الـ progressDialog ليتم تحديثه من داخل الدالة)
       // uploadCardsToUserManager(cards, progressDialog);

        runOnUiThread(() -> {
            // تحديث الرسالة لتوضيح بدء عملية إنشاء الـ PDF
            progressDialog.setMessage("جاري إنشاء ملف PDF للطباعة...");
            
            String selectedBg = autoCompleteBackground.getText().toString();
            
            // استدعاء دالة الـ PDF
            createPdfWithCardLayout(cards, selectedBg, pages);
            
            // إغلاق شريط التقدم بعد الانتهاء تماماً
            if (progressDialog.isShowing()) {
                progressDialog.dismiss();
            }
        });
    }).start();
}

    // تحقق من الإدخالات وابدأ التوليد
    private void validateAndStartGeneration() {
    String prefix = etUsernamePrefix.getText().toString().trim();
    String sPages = etPages.getText().toString().trim();
    String sUsernameLength = etUsernameLength.getText().toString().trim();

    // التحقق من المدخلات
    if (TextUtils.isEmpty(sPages) || Integer.parseInt(sPages) <= 0) {
        Toast.makeText(this, "الرجاء إدخال عدد الصفحات (أكبر من 0)", Toast.LENGTH_SHORT).show();
        return;
    }
    if (TextUtils.isEmpty(sUsernameLength) || Integer.parseInt(sUsernameLength) <= 0) {
        Toast.makeText(this, "الرجاء إدخال طول اسم المستخدم (أكبر من 0)", Toast.LENGTH_SHORT).show();
        return;
    }

    int pages = Integer.parseInt(sPages);
    int usernameLength = Integer.parseInt(sUsernameLength);
    int checkedRadioButtonId = radioGroupPassword.getCheckedRadioButtonId();
    int passwordLength = 0;

    if (checkedRadioButtonId == R.id.rbRandomPassword) {
        String sPass = etPasswordLength.getText().toString().trim();
        if (TextUtils.isEmpty(sPass) || Integer.parseInt(sPass) <= 0) {
            Toast.makeText(this, "الرجاء إدخال طول كلمة المرور (أكبر من 0)", Toast.LENGTH_SHORT).show();
            return;
        }
        passwordLength = Integer.parseInt(sPass);
    }

    int cardsPerPage = 100;
    int totalCards = pages * cardsPerPage;
    int finalPasswordLength = passwordLength;
    if (Session.on()) {
        Billing.create(this, "um", mikrotikIp, mikrotikPort, totalCards, "", t -> {
            etDataLimit.setText(t.gb());
            if (t.days() > 0) etValidityDays.setText(String.valueOf(t.days()));
            generate(prefix, pages, totalCards, usernameLength, finalPasswordLength, t.umProfile(), t);
        });
    } else {
        generate(prefix, pages, totalCards, usernameLength, passwordLength, (String) spinnerProfiles.getSelectedItem(), null);
    }
}

    private void generate(String prefix, int pages, int totalCards, int usernameLength, int passwordLength,
                          String selectedProfile, Billing.Ticket ticket) {
    int checkedRadioButtonId = radioGroupPassword.getCheckedRadioButtonId();
    List<CardData> cards = new ArrayList<>(totalCards);

    // 1. إظهار شريط التقدم قبل بدء العمل
    android.app.ProgressDialog progressDialog = new android.app.ProgressDialog(this);
    progressDialog.setTitle("جاري معالجة الكروت");
    progressDialog.setMessage("جاري الرفع إلى الميكروتك وتجهيز الطباعة...");
    progressDialog.setProgressStyle(android.app.ProgressDialog.STYLE_HORIZONTAL);
    progressDialog.setMax(totalCards);
    progressDialog.setCancelable(false); // منع المستخدم من الإغلاق حتى ينتهي العمل
    progressDialog.show();

    // 2. إنشاء البيانات في الخلفية
    for (int i = 0; i < totalCards; i++) {
        String unameRandomPart = generateRandomString(usernameLength);
        String uname = prefix + unameRandomPart;
        String pwd;

        if (checkedRadioButtonId == R.id.rbRandomPassword) {
            pwd = generateRandomString(passwordLength);
        } else if (checkedRadioButtonId == R.id.rbSamePassword) {
            pwd = uname;
        } else {
            pwd = "";
        }

        cards.add(new CardData(uname, pwd,
                etValidityDays.getText().toString().trim(),
                etDataLimit.getText().toString().trim(),
                etNetworkName.getText().toString().trim(),
                etComment.getText().toString().trim(),
                etMikroComment.getText().toString().trim(),
                selectedProfile));
    }

    // 3. بدء عملية الرفع والطباعة في Thread منفصل
    new Thread(() -> {
        // الرفع للميكروتك (مررنا الـ progressDialog ليتم تحديثه من داخل الدالة)
        List<CardData> uploaded = uploadCardsToUserManager(cards, progressDialog);
        // مع المحاسبة تُحسب وتُطبع الكروت التي قبلها الراوتر فقط
        if (ticket != null) {
            ticket.done(uploaded.size(), uploaded.size() < cards.size() ? "فشل رفع " + (cards.size() - uploaded.size()) + " كرت" : "");
            if (uploaded.isEmpty()) return;
        }
        List<CardData> printable = ticket != null ? uploaded : cards;

        runOnUiThread(() -> {
            // تحديث الرسالة لتوضيح بدء عملية إنشاء الـ PDF
            progressDialog.setMessage("جاري إنشاء ملف PDF للطباعة...");
            
            String selectedBg = autoCompleteBackground.getText().toString();
            
            // استدعاء دالة الـ PDF
            createPdfWithCardLayout(printable, selectedBg, pages);
            
            // إغلاق شريط التقدم بعد الانتهاء تماماً
            if (progressDialog.isShowing()) {
                progressDialog.dismiss();
            }
        });
    }).start();
}


   // رفع الكروت إلى User Manager مع تحديث شريط التقدم
private List<CardData> uploadCardsToUserManager(List<CardData> cards, android.app.ProgressDialog progressDialog) {
    List<CardData> uploaded = new ArrayList<>();
    StringBuilder errorLog = new StringBuilder();
    int successCount = 0;
    int failCount = 0;

    try {
        int portNumber = TextUtils.isEmpty(mikrotikPort) ? 8728 : Integer.parseInt(mikrotikPort);
        ApiConnection connection = ApiConnection.connect(SocketFactory.getDefault(), mikrotikIp, portNumber, 10000);
        connection.login(mikrotikUsername, mikrotikPassword);

        // حلقة تكرارية لرفع الكروت
        for (int i = 0; i < cards.size(); i++) {
            CardData card = cards.get(i);
            final int currentProgress = i + 1;

            // تحديث شريط التقدم في الواجهة
            runOnUiThread(() -> {
                progressDialog.setProgress(currentProgress);
                progressDialog.setMessage("جاري رفع الكرت رقم: " + currentProgress + " من " + cards.size());
            });

            try {
                if (isVersion7) {
                    // --- نظام الإصدار 7 ---
                    String addUserCmd = "/user-manager/user/add name=\"" + card.getUsername() + "\"" +
                                        " password=\"" + card.getPassword() + "\"";
                    if (!TextUtils.isEmpty(card.getMikroComment())) {
                        addUserCmd += " comment=\"" + card.getMikroComment() + "\"";
                    }
                    connection.execute(addUserCmd);

                    if (!TextUtils.isEmpty(card.getProfile())) {
                        String addProfileCmd = "/user-manager/user-profile/add user=\"" + card.getUsername() + "\"" +
                                               " profile=\"" + card.getProfile() + "\"";
                        connection.execute(addProfileCmd);
                    }
                } else {
                    // --- نظام الإصدار 6 ---
                    String addUserCmd = "/tool/user-manager/user/add username=\"" + card.getUsername() + "\"" +
                                        " password=\"" + card.getPassword() + "\"" +
                                        " customer=admin";
                    if (!TextUtils.isEmpty(card.getMikroComment())) {
                        addUserCmd += " comment=\"" + card.getMikroComment() + "\"";
                    }
                    connection.execute(addUserCmd);
                    
                    if (!TextUtils.isEmpty(card.getProfile())) {
                        String addProfileCmd = "/tool/user-manager/user/create-and-activate-profile" +
                                               " customer=admin" +
                                               " user=\"" + card.getUsername() + "\"" +
                                               " profile=\"" + card.getProfile() + "\"";
                        connection.execute(addProfileCmd);
                    }
                }
                successCount++;
                uploaded.add(card);
            } catch (Exception cmdEx) {
                failCount++;
                errorLog.append("• ").append(card.getUsername()).append(": ")
                        .append(cmdEx.getMessage()).append("\n");
            }
        }
        connection.close();

        // عرض النتيجة النهائية
        final int finalSuccess = successCount;
        final int finalFail = failCount;
        final String finalErrors = errorLog.toString();

        runOnUiThread(() -> {
            // إغلاق شريط التقدم قبل إظهار التقرير
            if (progressDialog != null && progressDialog.isShowing()) {
                progressDialog.dismiss();
            }

            androidx.appcompat.app.AlertDialog.Builder builder = new androidx.appcompat.app.AlertDialog.Builder(this);
            builder.setTitle("تقرير مزامنة الميكروتك");
            
            String summary = "✅ تم رفع: " + finalSuccess + " كرت\n" +
                             "❌ فشل رفع: " + finalFail + " كرت";
            
            if (finalFail > 0) {
                builder.setMessage(summary + "\n\nأسباب الفشل:\n" + finalErrors);
            } else {
                builder.setMessage(summary + "\n\nتمت المزامنة مع اليوزر منجر بنجاح تام!");
            }
            
            builder.setPositiveButton("العودة للطباعة مرة أخرى", (dialog, which) -> {
                // هنا سيتم استدعاء دالة الطباعة تلقائياً من دالة validateAndStartGeneration
            });
            builder.setCancelable(false);
            builder.show();
        });

    } catch (Exception e) {
        runOnUiThread(() -> {
            if (progressDialog != null && progressDialog.isShowing()) {
                progressDialog.dismiss();
            }
            Toast.makeText(this, "خطأ في الاتصال الرئيسي: " + e.getMessage(), Toast.LENGTH_LONG).show();
        });
    }
    return uploaded;
}




    // إنشاء PDF بنفس الطريقة الأصلية
  private void createPdfWithCardLayout(List<CardData> cards, String backgroundName, int totalPages) {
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
                    canvas.drawText("الرمز 👈", x + cardWidth - 5, y + (cardHeight / 2f), paint);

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
                    canvas.drawText(card.getValidityDays() + " يوم", x + 5, y + (cardHeight / 2f), paint);

                    // السطر السفلي
                    paint.setTextAlign(Paint.Align.CENTER);
                    paint.setTextSize(8f);
                    String info = card.getComment() + " - " + card.getDataLimit() + "جيجا";
                    canvas.drawText(info, x + cardWidth / 2f, y + cardHeight - 5, paint);
                }
            }
            pdfDocument.finishPage(page);
        }

        


        // حفظ ومشاركة PDF
        runOnUiThread(() -> {
            File downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
            int counter = 1;
            File pdfFileTemp;
            do {
                pdfFileTemp = new File(downloads, "hotspot_cards_" + counter + ".pdf");
                counter++;
            } while (pdfFileTemp.exists());

            final File pdfFileFinal = pdfFileTemp;
            EditText input = new EditText(GenerateUMCardsActivity.this);
            input.setHint("أدخل اسم الملف...");

            new androidx.appcompat.app.AlertDialog.Builder(GenerateUMCardsActivity.this)
                    .setTitle("حفظ PDF")
                    .setView(input)
                    .setPositiveButton("حفظ", (dialog, which) -> {
                        String fileName = input.getText().toString().trim();
                        if (fileName.isEmpty()) fileName = pdfFileFinal.getName().replace(".pdf", "");
                        File finalFile = new File(downloads, fileName + ".pdf");

                        try (FileOutputStream fos = new FileOutputStream(finalFile)) {
                            pdfDocument.writeTo(fos);
                            pdfDocument.close();
                            Toast.makeText(GenerateUMCardsActivity.this, "تم الحفظ بنجاح", Toast.LENGTH_SHORT).show();

                            Uri uri = FileProvider.getUriForFile(GenerateUMCardsActivity.this, getPackageName() + ".provider", finalFile);
                            Intent intentShare = new Intent(Intent.ACTION_SEND);
                            intentShare.setType("application/pdf");
                            intentShare.putExtra(Intent.EXTRA_STREAM, uri);
                            intentShare.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                            startActivity(Intent.createChooser(intentShare, "شارك الملف"));
                        } catch (IOException e) {
                            e.printStackTrace();
                        }
                    })
                    .setNegativeButton("إلغاء", (dialog, which) -> pdfDocument.close())
                    .show();
        });

    } catch (Exception e) {
        e.printStackTrace();
    }
}



    private String generateRandomString(int length) {
        StringBuilder sb = new StringBuilder(length);
        for (int i = 0; i < length; i++)
            sb.append(CHARS.charAt(random.nextInt(CHARS.length())));
        return sb.toString();
    }

    private static class CardData {
        private final String username, password, validityDays, dataLimit, networkName, comment, mikroComment, profile;

        CardData(String username, String password, String validityDays, String dataLimit,
                 String networkName, String comment, String mikroComment, String profile) {
            this.username = username;
            this.password = password;
            this.validityDays = validityDays;
            this.dataLimit = dataLimit;
            this.networkName = networkName;
            this.comment = comment;
            this.mikroComment = mikroComment;
            this.profile = profile;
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

   private void updateLivePreview() {
    try {
        Bitmap baseBitmap = null;
        
        // --- التعديل 1: جلب النص من الـ AutoComplete بدلاً من الـ Spinner ---
        String selectedBg = autoCompleteBackground.getText().toString();
        
        // جلب العناصر (تأكد من تعريفهم في بداية الكلاس)
        CheckBox cbOnlyUserSymbol = findViewById(R.id.cbOnlyUserSymbol);
        if (sbFontSize == null) sbFontSize = findViewById(R.id.sbFontSize);
        if (sbPosX == null) sbPosX = findViewById(R.id.sbPosX);
        if (sbPosY == null) sbPosY = findViewById(R.id.sbPosY);

        if (selectedBg.isEmpty()) return;

        // --- التعديل 2: منطق التحقق من القالب المرفوع بناءً على الاسم ---
        // نتحقق إذا كان الاسم يبدأ بـ template_ أو يحتوي على كلمة "قالب محفوظ"
        if (customTemplateBitmap != null && (selectedBg.startsWith("template_") || selectedBg.contains("قالب محفوظ"))) {
            baseBitmap = customTemplateBitmap.copy(Bitmap.Config.ARGB_8888, true);
        } else {
            // البحث في drawable النظام
            int resId = getResources().getIdentifier(selectedBg, "drawable", getPackageName());
            if (resId != 0) {
                baseBitmap = BitmapFactory.decodeResource(getResources(), resId).copy(Bitmap.Config.ARGB_8888, true);
            }
        }

        // --- من هنا يبدأ كود الرسم (Canvas) الخاص بك دون أي تغيير في التنسيق ---
        if (baseBitmap != null) {
            Canvas canvas = new Canvas(baseBitmap);
            Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

            float w = baseBitmap.getWidth();
            float h = baseBitmap.getHeight();
            float s = w / 200f; // معامل التناسب الذكي

            // جلب قيم التحكم الخاصة بالرمز فقط
            float userSymbolSize = sbFontSize.getProgress() * s; 
            float moveX = (sbPosX.getProgress() / 100f) * w;    
            float moveY = (sbPosY.getProgress() / 100f) * h;    

            if (cbOnlyUserSymbol != null && cbOnlyUserSymbol.isChecked()) {
                // الحالة الأولى: طباعة الرمز فقط
                paint.setColor(0xFF0033CC);
                paint.setTextSize(userSymbolSize); 
                paint.setFakeBoldText(true);
                paint.setTextAlign(Paint.Align.CENTER);
                canvas.drawText("x528981", moveX, moveY, paint);
            } else {
                // الحالة الثانية: طباعة كافة المعلومات
                // 1. اسم الشبكة
                paint.setColor(0xFF900900);
                paint.setTextSize(12f * s); 
                paint.setFakeBoldText(true);
                paint.setTextAlign(Paint.Align.CENTER);
                canvas.drawText(etNetworkName.getText().toString(), w / 2f, 15f * s, paint);

                // 2. الرمز 👈
                paint.setColor(0xFF000000);
                paint.setTextSize(10f * s); 
                paint.setFakeBoldText(false);
                paint.setTextAlign(Paint.Align.RIGHT);
                canvas.drawText("الرمز 👈", w - (10f * s), h / 2f + (4f * s), paint);

                // 3. رقم الكرت (الرمز المتغير)
                paint.setColor(0xFF0033CC);
                paint.setTextSize(userSymbolSize); 
                paint.setFakeBoldText(true);
                paint.setTextAlign(Paint.Align.CENTER);
                canvas.drawText("x528981", moveX, moveY, paint); 

                // 4. الصلاحية
                paint.setColor(0xFF000000);
                paint.setTextSize(10f * s);
                paint.setFakeBoldText(false);
                paint.setTextAlign(Paint.Align.LEFT);
                String days = (etValidityDays.getText().toString().isEmpty() ? "0" : etValidityDays.getText().toString()) + " يوم";
                canvas.drawText(days, 5f * s, h / 2f + (4f * s), paint);

                // 5. السطر السفلي
                paint.setTextAlign(Paint.Align.CENTER);
                paint.setTextSize(10f * s);
                String infoText = etComment.getText().toString() + " -- الحجم  " + 
                                 (etDataLimit.getText().toString().isEmpty() ? "0" : etDataLimit.getText().toString()) + " جيجا  ";
                canvas.drawText(infoText, w / 2f, h - (5f * s), paint);
            }

            ivCardPreview.setImageBitmap(baseBitmap);
        }
    } catch (Exception e) {
        e.printStackTrace();
    }
}




    // نهاية دالة updateLivePreview
  
  
    
   private void setupAutoFillListener() {
    spinnerProfiles.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
        @Override
        public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
            if (profileNames == null || profileNames.isEmpty() || profileToLimitLinks == null || profileToLimitLinks.isEmpty()) {
                return;
            }

            String selectedProfile = profileNames.get(position);
            String linkedLimitName = null;

            // الربط بين البروفايل والمحدد
            for (Map<String, String> link : profileToLimitLinks) {
                if (selectedProfile.equals(link.get("profile"))) {
                    linkedLimitName = link.get("limitation");
                    break;
                }
            }

            if (linkedLimitName == null) {
                etValidityDays.setText("0");
                etDataLimit.setText("0");
                updateLivePreview(); // تحديث المعاينة حتى لو القيمة صفر
                return;
            }

            for (Map<String, String> limit : allLimitations) {
                if (linkedLimitName.equals(limit.get("name"))) {

                    // --- تحويل المدة إلى أيام (منطق الكود الناجح) ---
                    String uptime = limit.get("session-limit"); 
                    if (uptime == null) uptime = limit.get("limit-uptime");
                    if (uptime == null) uptime = limit.get("uptime-limit");

                    if (uptime != null && !uptime.isEmpty()) {
                        int totalDays = 0;
                        try {
                            if (uptime.contains("w")) {
                                String[] parts = uptime.split("w");
                                int weeks = Integer.parseInt(parts[0].replaceAll("[^0-9]", ""));
                                totalDays += weeks * 7;
                                if (parts.length > 1 && parts[1].contains("d")) {
                                    totalDays += Integer.parseInt(parts[1].split("d")[0].replaceAll("[^0-9]", ""));
                                }
                            } else if (uptime.contains("d")) {
                                totalDays = Integer.parseInt(uptime.split("d")[0].trim().replaceAll("[^0-9]", ""));
                            } else {
                                totalDays = Integer.parseInt(uptime.replaceAll("[^0-9]", ""));
                            }
                        } catch (Exception e) { totalDays = 0; }
                        etValidityDays.setText(String.valueOf(totalDays));
                    } else {
                        etValidityDays.setText("0");
                    }

   // --- معالجة الجيجا بايت (منطق الكود الناجح والمعدل للدقة) ---
// --- معالجة الجيجا بايت (النسخة النهائية لحل مشكلة الـ 11 جيجا) ---
String transfer = limit.get("transfer-limit");
if (transfer == null) transfer = limit.get("limit-bytes-total");

if (transfer != null && !transfer.isEmpty()) {
    try {
        double rawValue = Double.parseDouble(transfer.replaceAll("[^0-9]", ""));
        
        // التحويل من بايت إلى جيجا
        // سنستخدم القسمة على 1073741824 (وهي 1024*1024*1024) 
        // ثم نستخدم Math.ceil للتقريب لأعلى رقم صحيح
        double gbValue = rawValue / (1024.0 * 1024.0 * 1024.0);

        if (gbValue > 0) {
            // Math.ceil ستحول 10.1 أو 10.5 أو 10.9 كلها إلى 11
            int finalGb = (int) Math.ceil(gbValue);
            
            // تصحيح إضافي: إذا كان الرقم قريباً جداً من الصفر بعد القسمة 
            // (مثل حالة الـ 11 جيجا التي تظهر 10.2) سيعطينا 11.
            etDataLimit.setText(String.valueOf(finalGb));
        } else {
            etDataLimit.setText("0");
        }
    } catch (Exception e) { 
        etDataLimit.setText("0"); 
    }
} else {
    etDataLimit.setText("0");
}


// تحديث المعاينة الحية فوراً
updateLivePreview();
                    break;
                }
            }
        }
        @Override public void onNothingSelected(AdapterView<?> parent) {}
    });
}

private void saveSettings() {
    // استخدام اسم ملف مختلف "UserCardSettings" لليوزر منجر
    SharedPreferences sharedPreferences = getSharedPreferences("UserCardSettings", MODE_PRIVATE);
    SharedPreferences.Editor editor = sharedPreferences.edit();
    
    editor.putInt("fontSize", sbFontSize.getProgress());
    editor.putInt("posX", sbPosX.getProgress());
    editor.putInt("posY", sbPosY.getProgress());
    editor.putBoolean("onlySymbol", cbOnlyUserSymbol.isChecked());
    editor.putInt("cardsPerRow", sbCardsPerRow.getProgress());
    editor.putInt("cardsPerColumn", sbCardsPerColumn.getProgress());
    
    // حفظ اسم القالب المختار حالياً لفتحه تلقائياً المرة القادمة
    if (autoCompleteBackground != null) {
        editor.putString("lastTemplate", autoCompleteBackground.getText().toString());
    }
    
    editor.apply(); 
}

private void loadSettings() {
    SharedPreferences sharedPreferences = getSharedPreferences("UserCardSettings", MODE_PRIVATE);
    
    // استرجاع القيم مع الحفاظ على القيم الافتراضية الخاصة بك
    int fontSize = sharedPreferences.getInt("fontSize", 12);
    int posX = sharedPreferences.getInt("posX", 55);
    int posY = sharedPreferences.getInt("posY", 40);
    boolean onlySymbol = sharedPreferences.getBoolean("onlySymbol", false);
    int row = sharedPreferences.getInt("cardsPerRow", 4);
    int col = sharedPreferences.getInt("cardsPerColumn", 14);
    
    // تطبيق القيم على عناصر الواجهة
    sbFontSize.setProgress(fontSize);
    sbPosX.setProgress(posX);
    sbPosY.setProgress(posY);
    cbOnlyUserSymbol.setChecked(onlySymbol);
    sbCardsPerRow.setProgress(row);
    sbCardsPerColumn.setProgress(col);

    // تحديث نصوص الحالة (Status Texts)
    if (tvPerRowStatus != null) tvPerRowStatus.setText("عدد الكروت بالعرض: " + row);
    if (tvPerColumnStatus != null) tvPerColumnStatus.setText("عدد الكروت بالطول: " + col);
    if (tvTotalCardsStatus != null) tvTotalCardsStatus.setText("إجمالي الكروت في الصفحة: " + (row * col));

    // استرجاع اسم القالب وتعيينه في الـ AutoComplete بدون تفعيل الفلتر
    String lastTemplate = sharedPreferences.getString("lastTemplate", "card18");
    if (autoCompleteBackground != null) {
        autoCompleteBackground.setText(lastTemplate, false);
    }
    
    // تحديث رؤية العناصر (مثل إخفاء اسم الشبكة إذا كان رمز فقط)
    toggleFields(!onlySymbol);
}
    
   // دالة للتحكم في تفعيل أو تعطيل خانات الإدخال
private void toggleFields(boolean state) {
    // التأكد من أن الخانات ليست null قبل تغيير حالتها لتجنب الانهيار
    if (etValidityDays != null) {
        etValidityDays.setEnabled(state);
        etValidityDays.setFocusable(state);
        etValidityDays.setFocusableInTouchMode(state);
    }

    if (etDataLimit != null) {
        etDataLimit.setEnabled(state);
        etDataLimit.setFocusable(state);
        etDataLimit.setFocusableInTouchMode(state);
    }

    if (etNetworkName != null) {
        etNetworkName.setEnabled(state);
        etNetworkName.setFocusable(state);
        etNetworkName.setFocusableInTouchMode(state);
    }

    if (etComment != null) {
        etComment.setEnabled(state);
        etComment.setFocusable(state);
        etComment.setFocusableInTouchMode(state);
    }
}



}