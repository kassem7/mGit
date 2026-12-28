package com.kassem.skymanv2.accounting;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.TextView;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** لغات التطبيق. النص العربي في الكود هو المفتاح، والترجمات في assets/lang. ما لا ترجمة له يظهر بالعربية. */
public final class Tr {
    private Tr() {}

    static final List<String> CODES = Arrays.asList("ar", "en", "zh", "hi", "es", "fr");
    private static final String[] NAMES = {"العربية", "English", "中文", "हिन्दी", "Español", "Français"};
    /** يفصل صيغة المفرد عن الجمع، ويختارها أول رقم في الجملة. */
    private static final char PLURAL = '¦';

    /** لعناصر لا يعرفها الكود المشترك. */
    public interface Extra { void apply(View v); }
    public static Extra extra;

    private static volatile Map<String, String> map = Collections.emptyMap();
    private static volatile String lang = "ar";
    private static boolean english;

    public static void init(Context c) {
        SharedPreferences p = c.getSharedPreferences("Lang", Context.MODE_PRIVATE);
        String code = p.getString("code", null);
        if (code == null) {
            // من يحدّث التطبيق يبقى على العربية التي اعتادها، والجديد يبدأ بلغة هاتفه
            code = updated(c) ? "ar" : first(Resources.getSystem().getConfiguration().getLocales().get(0).getLanguage());
            p.edit().putString("code", code).apply();
        }
        load(c, code);
    }

    static String first(String phone) { return CODES.contains(phone) ? phone : "en"; }

    private static boolean updated(Context c) {
        try {
            android.content.pm.PackageInfo i = c.getPackageManager().getPackageInfo(c.getPackageName(), 0);
            return i.firstInstallTime != i.lastUpdateTime;
        } catch (Exception e) { return true; }
    }

    static void load(Context c, String code) {
        Map<String, String> m = new HashMap<>();
        if (!code.equals("ar")) try (InputStream in = c.getAssets().open("lang/" + code + ".json")) {
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            byte[] b = new byte[16384];
            for (int n; (n = in.read(b)) > 0; ) o.write(b, 0, n);
            JSONObject j = new JSONObject(o.toString("UTF-8"));
            for (Iterator<String> i = j.keys(); i.hasNext(); ) { String k = i.next(); m.put(k, j.getString(k)); }
        } catch (Exception e) { code = "ar"; m.clear(); }
        map = m;
        lang = code;
        digits();
    }

    /** أرقام ونقاط عشرية إنجليزية مع كل لغة غير العربية. العربية تبقى على إعداد الهاتف. */
    private static void digits() {
        if (!arabic()) { english = true; Locale.setDefault(Locale.ENGLISH); }
        else if (english) { english = false; Locale.setDefault(Resources.getSystem().getConfiguration().getLocales().get(0)); }
    }

    public static boolean arabic() { return lang.equals("ar"); }
    public static String name() { return NAMES[CODES.indexOf(lang)]; }
    public static int direction() { return arabic() ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR; }
    public static int textDirection() { return arabic() ? View.TEXT_DIRECTION_RTL : View.TEXT_DIRECTION_LTR; }

    /** يعلّم نصاً ثابتاً يُترجم عند العرض، لأن الثوابت تُحسب قبل اختيار اللغة. */
    public static String key(String ar) { return ar; }

    public static String t(String ar, Object... a) {
        String s = map.get(ar);
        return fill(s == null ? ar : s, a);
    }

    static String fill(String s, Object... a) {
        int cut = s.indexOf(PLURAL);
        if (cut >= 0) s = a.length > 0 && "1".equals(String.valueOf(a[0])) ? s.substring(0, cut) : s.substring(cut + 1);
        if (a.length == 0) return s;
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            int n = c == '{' && i + 2 < s.length() && s.charAt(i + 2) == '}' ? s.charAt(i + 1) - '0' : -1;
            if (n >= 0 && n < a.length) { b.append(a[n]); i += 2; } else b.append(c);
        }
        return b.toString();
    }

    /** نصوص كتبها جهاز عربي في قاعدة البيانات، يقرؤها كل مستخدم بلغته. */
    private static final String[] STORED = {key("{0} جيجا"), key("راوتر {0}"), key("الكرت غير موجود على الراوتر: {0}"), key("تعذر الاتصال بالراوتر: {0}")};

    public static String show(String s) {
        if (arabic() || s == null) return s;
        if (map.containsKey(s)) return t(s);
        for (String k : STORED) {
            int at = k.indexOf("{0}");
            Matcher m = Pattern.compile(Pattern.quote(k.substring(0, at)) + "(.+)" + Pattern.quote(k.substring(at + 3)), Pattern.DOTALL).matcher(s);
            if (m.matches()) return t(k, m.group(1));
        }
        return s;
    }

    /** يترجم نصوص ملف الواجهة ويقلب اتجاهها. لا يغير شيئاً في العربية. */
    public static <V extends View> V view(V v) {
        if (!arabic()) walk(v);
        return v;
    }

    private static void walk(View v) {
        v.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        CharSequence d = v.getContentDescription();
        if (d != null && map.containsKey(d.toString())) v.setContentDescription(t(d.toString()));
        if (v instanceof TextView) {
            TextView x = (TextView) v;
            if (!(v instanceof EditText) && map.containsKey(x.getText().toString())) x.setText(t(x.getText().toString()));
            if (x.getHint() != null && map.containsKey(x.getHint().toString())) x.setHint(t(x.getHint().toString()));
        }
        if (extra != null) extra.apply(v);
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) walk(((ViewGroup) v).getChildAt(i));
    }

    /** النوافذ وقوائم النظام داخل الشاشة تأخذ اتجاهها من إعداداتها. */
    @SuppressWarnings("deprecation")
    public static void prepare(Activity a) {
        if (arabic()) return;
        Resources r = a.getResources();
        Configuration c = new Configuration(r.getConfiguration());
        c.setLocale(new Locale(lang));
        r.updateConfiguration(c, r.getDisplayMetrics());
        digits();
    }

    public static void choose(Activity a) {
        new AlertDialog.Builder(a).setTitle("🌐 Language / اللغة").setSingleChoiceItems(NAMES, CODES.indexOf(lang), (d, i) -> {
            d.dismiss();
            if (CODES.get(i).equals(lang)) return;
            a.getSharedPreferences("Lang", Context.MODE_PRIVATE).edit().putString("code", CODES.get(i)).apply();
            load(a, CODES.get(i));
            Intent n = a.getPackageManager().getLaunchIntentForPackage(a.getPackageName());
            if (n == null) a.recreate(); else a.startActivity(n.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        }).show();
    }
}
