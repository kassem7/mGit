package com.kassem.skymanv2;
import com.kassem.skymanv2.R;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Typeface; // أضف هذا للخط العريض

import android.graphics.Color;
import android.net.Uri;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import java.security.MessageDigest;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class ActivationManager {

    private static final String PREF_NAME = "AppActivationPrefs";
    private static final String KEY_EXPIRY_DATE = "expiry_date";
    private static final String KEY_FIRST_RUN = "first_run_time";
    
    private static final String SALT_MONTH = "MONTH_SKY_2026";
    private static final String SALT_YEAR = "YEAR_SKY_2026";
    private static final String SALT_FOREVER = "FOREVER_SKY_2026";

    private static final String[] BLACKLISTED_DEVICES = {
        "ضع_معرف_جهازك_هنا" 
    };

    public static String getDeviceId(Context context) {
        return Settings.Secure.getString(context.getContentResolver(), Settings.Secure.ANDROID_ID);
    }

    public static String getShortStatus(Context context) {
        if (isDeviceBlacklisted(context)) return "⚠️ محظور";

        SharedPreferences prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        long expiryDate = prefs.getLong(KEY_EXPIRY_DATE, 0);
        long currentTime = System.currentTimeMillis();

        if (expiryDate == -1) return "💎 أبدي";
        if (expiryDate > currentTime) {
            long diff = expiryDate - currentTime;
            return (diff > (40L * 24 * 60 * 60 * 1000)) ? "📅 سنوي" : "⏳ شهري";
        }

        long firstRun = prefs.getLong(KEY_FIRST_RUN, 0);
        if (firstRun == 0 || currentTime <= (firstRun + (7L * 24 * 60 * 60 * 1000))) {
            long daysLeft = 7;
            if (firstRun != 0) {
                daysLeft = ( (firstRun + (30L * 24 * 60 * 60 * 1000)) - currentTime) / (24 * 60 * 60 * 1000);
            }
            return "🎁 تجريبي: " + (daysLeft > 0 ? daysLeft : 1) + "ي";
        }
        return "❌ غير مفعل";
    }

    public static void showSubscriptionDetails(final Context context) {
    SharedPreferences prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
    long expiryDate = prefs.getLong(KEY_EXPIRY_DATE, 0);
    String message;
    String actionButtonText = "تفعيل الاشتراك";

    // التحقق من الحظر أولاً
    if (isDeviceBlacklisted(context)) {
        message = "تم حظر هذا الجهاز من قبل المطور.";
        new AlertDialog.Builder(context).setTitle("تنبيه").setMessage(message).setPositiveButton("حسناً", null).show();
        return;
    }

    // تجهيز الرسالة بناءً على الحالة
    if (expiryDate == -1) {
        message = "نوع الاشتراك: أبدي (مدى الحياة)\nشكراً لدعمكم وثقتكم بنا!";
        actionButtonText = "تغيير الكود";
    } else if (expiryDate > System.currentTimeMillis()) {
        String date = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(new Date(expiryDate));
        message = "اشتراكك ساري المفعول.\nتاريخ الانتهاء: " + date;
        actionButtonText = "تمديد الاشتراك";
    } else {
        message = "لا يوجد اشتراك نشط حالياً أو انتهت الفترة التجريبية.";
        actionButtonText = "تفعيل الآن";
    }

    // --- بناء الواجهة المخصصة للنافذة ---
    LinearLayout layout = new LinearLayout(context);
    layout.setOrientation(LinearLayout.VERTICAL);
    layout.setPadding(50, 40, 50, 40);
    layout.setGravity(Gravity.CENTER); // توسيط المحتوى

    // 1. العنوان في الوسط
    TextView tvTitle = new TextView(context);
    tvTitle.setText("تفاصيل الاشتراك");
    tvTitle.setTextSize(20);
    tvTitle.setTextColor(Color.BLACK);
    tvTitle.setTypeface(null, android.graphics.Typeface.BOLD);

    tvTitle.setGravity(Gravity.CENTER);
    tvTitle.setPadding(0, 0, 0, 30);
    layout.addView(tvTitle);

    // 2. نص الرسالة في الوسط
    TextView tvMessage = new TextView(context);
    tvMessage.setText(message);
    tvMessage.setTextSize(16);
    tvMessage.setGravity(Gravity.CENTER);
    tvMessage.setTextColor(Color.DKGRAY);
    layout.addView(tvMessage);

    // بناء الـ Dialog
    new AlertDialog.Builder(context)
            .setView(layout) // استخدام الواجهة الموسطة
            .setPositiveButton(actionButtonText, (dialog, which) -> showActivationDialog(context))
            .setNegativeButton("إغلاق", null)
            .show();
}


    public static boolean isDeviceBlacklisted(Context context) {
        String currentId = getDeviceId(context);
        for (String id : BLACKLISTED_DEVICES) {
            if (currentId.equalsIgnoreCase(id)) return true;
        }
        return false;
    }

    public static boolean isUserAuthorized(Context context) {
        if (isDeviceBlacklisted(context)) {
            context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE).edit().clear().apply();
            return false;
        }
        SharedPreferences prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        long expiryDate = prefs.getLong(KEY_EXPIRY_DATE, 0);
        long currentTime = System.currentTimeMillis();
        if (expiryDate == -1 || expiryDate > currentTime) return true;
        long firstRun = prefs.getLong(KEY_FIRST_RUN, 0);
        if (firstRun == 0) {
            firstRun = currentTime;
            prefs.edit().putLong(KEY_FIRST_RUN, firstRun).apply();
            return true;
        }
        return currentTime <= (firstRun + (7L * 24 * 60 * 60 * 1000));
    }

    public static boolean tryActivate(Context context, String inputCode) {
        String deviceId = getDeviceId(context);
        long currentTime = System.currentTimeMillis();
        SharedPreferences.Editor editor = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE).edit();
        if (inputCode.equalsIgnoreCase(generateHash(deviceId + SALT_MONTH))) {
            editor.putLong(KEY_EXPIRY_DATE, currentTime + (30L * 24 * 60 * 60 * 1000)).apply();
            return true;
        } else if (inputCode.equalsIgnoreCase(generateHash(deviceId + SALT_YEAR))) {
            editor.putLong(KEY_EXPIRY_DATE, currentTime + (365L * 24 * 60 * 60 * 1000)).apply();
            return true;
        } else if (inputCode.equalsIgnoreCase(generateHash(deviceId + SALT_FOREVER))) {
            editor.putLong(KEY_EXPIRY_DATE, -1).apply();
            return true;
        }
        return false;
    }

    public static void showActivationDialog(final Context context) {
    String deviceId = getDeviceId(context);
    
    // إنشاء الحاوية الرئيسية
    LinearLayout layout = new LinearLayout(context);
    layout.setOrientation(LinearLayout.VERTICAL);
    layout.setPadding(40, 40, 40, 20);
    layout.setGravity(Gravity.CENTER_HORIZONTAL); // توسيط كل العناصر بداخلها

    // 1. عنوان مخصص بدلاً من setTitle (ليظهر في الوسط تماماً)
    TextView tvTitle = new TextView(context);
    tvTitle.setText("تفعيل البرنامج");
    tvTitle.setTextSize(20);
    tvTitle.setTextColor(Color.BLACK);
    tvTitle.setTypeface(null, android.graphics.Typeface.BOLD);
 // عريض
    tvTitle.setPadding(0, 0, 0, 40);
    tvTitle.setGravity(Gravity.CENTER);
    layout.addView(tvTitle);

    // 2. نص توضيحي
    TextView tvInstructions = new TextView(context);
    tvInstructions.setText("اضغط على رقم المعرف أدناه لنسخه: وارساله لتفعيل");
    tvInstructions.setTextSize(14);
    tvInstructions.setGravity(Gravity.CENTER);
    layout.addView(tvInstructions);

    // 3. نص المعرف مع أيقونة النسخ (إيموجي)
    TextView tvId = new TextView(context);
    tvId.setText(deviceId + "  📋");
    tvId.setTextSize(16);
    tvId.setPadding(0, 20, 0, 30);
    tvId.setTextColor(Color.parseColor("#157eed"));
    tvId.setGravity(Gravity.CENTER);
    
    tvId.setOnClickListener(v -> {
        ClipboardManager clipboard = (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
        clipboard.setPrimaryClip(ClipData.newPlainText("ID", deviceId));
        Toast.makeText(context, "تم نسخ المعرف بنجاح ✅", Toast.LENGTH_SHORT).show();
    });
    layout.addView(tvId);

    // 4. خانة إدخال الكود
    final EditText etCode = new EditText(context);
    etCode.setHint("أدخل كود التفعيل هنا");
    etCode.setGravity(Gravity.CENTER);
    layout.addView(etCode);

    new AlertDialog.Builder(context)
            // قمنا بحذف setTitle من هنا
            .setView(layout)
            .setCancelable(true)
            .setPositiveButton("تفعيل", (dialog, which) -> {
                String input = etCode.getText().toString().trim();
                if (tryActivate(context, input)) {
                    Toast.makeText(context, "تم التفعيل بنجاح! 🎉", Toast.LENGTH_LONG).show();
                } else {
                    Toast.makeText(context, "الكود غير صحيح ❌", Toast.LENGTH_SHORT).show();
                }
            })
            .setNegativeButton("واتساب", (dialog, which) -> {
                String url = "https://wa.me/967738732700?text=أريد تفعيل التطبيق\nID: " + deviceId;
                context.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
            })
            .setNeutralButton("إغلاق", null)
            .show();
}


    private static String generateHash(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("MD5");
            byte[] array = md.digest(input.getBytes());
            StringBuilder sb = new StringBuilder();
            for (byte b : array) sb.append(Integer.toHexString((b & 0xFF) | 0x100).substring(1, 3));
            return sb.toString().substring(0, 8).toUpperCase();
        } catch (Exception e) { return null; }
    }

    public static void setupHeaderStatus(Activity activity) {
        TextView tvStatus = activity.findViewById(R.id.tvActivationStatus);
        if (tvStatus != null) {
            String status = getShortStatus(activity);
            tvStatus.setText(status);
            if (status.contains("💎") || status.contains("📅")) {
                tvStatus.setTextColor(Color.parseColor("#4CAF50"));
            } else if (status.contains("🎁") || status.contains("⏳")) {
                tvStatus.setTextColor(Color.parseColor("#FFEB3B"));
            } else {
                tvStatus.setTextColor(Color.parseColor("#FFCDD2"));
            }
            tvStatus.setOnClickListener(v -> showSubscriptionDetails(activity));
        }
    }
}
