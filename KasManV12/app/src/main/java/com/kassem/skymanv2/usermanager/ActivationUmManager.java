package com.kassem.skymanv2.usermanager;
import com.kassem.skymanv2.R;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

import android.graphics.Color;
import android.net.Uri;
import android.provider.Settings;
import android.view.MotionEvent;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;
import java.security.MessageDigest;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class ActivationUmManager {

    private static final String PREF_NAME = "AppActivationPrefs";
    private static final String KEY_EXPIRY_DATE = "expiry_date";
    private static final String KEY_FIRST_RUN = "first_run_time";
    
    private static final String SALT_MONTH = "MONTH_SKY_2026";
    private static final String SALT_YEAR = "YEAR_SKY_2026";
    private static final String SALT_FOREVER = "FOREVER_SKY_2026";

    // أضف ID جهازك هنا ليتم حظره وإلغاء تفعيله فوراً
    private static final String[] BLACKLISTED_DEVICES = {
        "ضع_معرف_جهازك_هنا" 
    };

    public static String getDeviceId(Context context) {
        return Settings.Secure.getString(context.getContentResolver(), Settings.Secure.ANDROID_ID);
    }

    // دالة لجلب الحالة المختصرة (للهيدر)
    public static String getShortStatus(Context context) {
    if (isDeviceBlacklisted(context)) return "⚠️ محظور";

    SharedPreferences prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
    long expiryDate = prefs.getLong(KEY_EXPIRY_DATE, 0);
    long currentTime = System.currentTimeMillis();

    // فحص المدفوع
    if (expiryDate == -1) return "💎 أبدي";
    if (expiryDate > currentTime) {
        long diff = expiryDate - currentTime;
        return (diff > (40L * 24 * 60 * 60 * 1000)) ? "📅 سنوي" : "⏳ شهري";
    }

    // فحص التجريبي
    long firstRun = prefs.getLong(KEY_FIRST_RUN, 0);
    
    // إذا كان اول تشغيل الان او خلال اسبوع
    if (firstRun == 0 || currentTime <= (firstRun + (7L * 24 * 60 * 60 * 1000))) {
        long daysLeft = 7;
        if (firstRun != 0) {
            daysLeft = ( (firstRun + (7L * 24 * 60 * 60 * 1000)) - currentTime) / (24 * 60 * 60 * 1000);
        }
        return "🎁 تجريبي: " + (daysLeft > 0 ? daysLeft : 1) + "ي";
    }

    return "❌ غير مفعل";
}


    // دالة لإظهار تفاصيل الاشتراك عند الضغط على الحالة
    public static void showSubscriptionDetails(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        long expiryDate = prefs.getLong(KEY_EXPIRY_DATE, 0);
        String message;

        if (isDeviceBlacklisted(context)) {
            message = "تم حظر هذا الجهاز من قبل المطور.";
        } else if (expiryDate == -1) {
            message = "نوع الاشتراك: أبدي (مدى الحياة)\nشكراً لدعمكم!";
        } else if (expiryDate > System.currentTimeMillis()) {
            String date = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(new Date(expiryDate));
            message = "اشتراكك ساري المفعول.\nتاريخ الانتهاء: " + date;
        } else {
            message = "لا يوجد اشتراك نشط حالياً أو انتهت الفترة التجريبية.";
        }

        new AlertDialog.Builder(context)
                .setTitle("تفاصيل الاشتراك")
                .setMessage(message)
                .setPositiveButton("حسناً", null)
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
        final EditText etCode = new EditText(context);
        etCode.setHint("أدخل كود التفعيل هنا");
        etCode.setCompoundDrawablesWithIntrinsicBounds(0, 0, android.R.drawable.ic_menu_edit, 0);
        String deviceId = getDeviceId(context);

        etCode.setOnTouchListener((v, event) -> {
            if (event.getAction() == MotionEvent.ACTION_UP) {
                if (event.getRawX() >= (etCode.getRight() - etCode.getCompoundDrawables()[2].getBounds().width())) {
                    ClipboardManager clipboard = (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
                    clipboard.setPrimaryClip(ClipData.newPlainText("ID", deviceId));
                    Toast.makeText(context, "تم نسخ المعرف", Toast.LENGTH_SHORT).show();
                    return true;
                }
            }
            return false;
        });

        new AlertDialog.Builder(context)
                .setTitle("تفعيل البرنامج")
                .setMessage("معرف جهازك:\n" + deviceId)
                .setView(etCode)
                .setCancelable(false)
                .setPositiveButton("تفعيل", (dialog, which) -> {
                    if (tryActivate(context, etCode.getText().toString().trim())) {
                        Toast.makeText(context, "تم التفعيل! أعد فتح القائمة", Toast.LENGTH_LONG).show();
                    } else {
                        Toast.makeText(context, "الكود خاطئ!", Toast.LENGTH_SHORT).show();
                        if (context instanceof Activity) ((Activity) context).finish();
                    }
                })
                .setNegativeButton("واتساب", (dialog, which) -> {
                    context.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/967738732700?text=ID:" + deviceId)));
                    if (context instanceof Activity) ((Activity) context).finish();
                }).show();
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
    // البحث عن العنصر في الواجهة الحالية
    TextView tvStatus = activity.findViewById(R.id.tvActivationStatus);
    
    if (tvStatus != null) {
        // جلب الحالة النصية
        String status = getShortStatus(activity);
        tvStatus.setText(status);

        // التنسيق اللوني
        if (status.contains("💎") || status.contains("📅")) {
            tvStatus.setTextColor(Color.parseColor("#4CAF50")); // أخضر
        } else if (status.contains("🎁") || status.contains("⏳")) {
            tvStatus.setTextColor(Color.parseColor("#FFEB3B")); // أصفر
        } else {
            tvStatus.setTextColor(Color.parseColor("#FFCDD2")); // أحمر فاتح
        }

        // إضافة ميزة الضغط لإظهار التفاصيل
        tvStatus.setOnClickListener(v -> showSubscriptionDetails(activity));
    }
}


}
