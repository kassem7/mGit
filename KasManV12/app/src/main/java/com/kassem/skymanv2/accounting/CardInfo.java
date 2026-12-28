package com.kassem.skymanv2.accounting;

import static com.kassem.skymanv2.accounting.Tr.t;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * تفاصيل كرت كما يرسلها الراوتر أو جهاز المدير في نص واحد:
 * svc|card|disabled|limit|download|upload|uptime|uptimeLimit|all|profile
 * all=1 تعني أن الاستهلاك قد يشمل باقات سابقة لأن الراوتر لا يعطي تاريخ بدء الباقة.
 */
public final class CardInfo {
    static final String NONE = "none";
    String svc, card, profile;
    boolean disabled, all;
    long limit, download, upload, seconds, maxSeconds;

    /** null إذا كان النص ناقصاً أو الكرت غير موجود. */
    static CardInfo parse(String s) {
        String[] p = s == null ? new String[0] : s.split("\\|", 10);
        if (p.length < 10) return null;
        CardInfo i = new CardInfo();
        i.svc = p[0]; i.card = p[1]; i.disabled = p[2].equals("true") || p[2].equals("yes");
        i.limit = num(p[3]); i.download = num(p[4]); i.upload = num(p[5]);
        i.seconds = seconds(p[6]); i.maxSeconds = seconds(p[7]); i.all = p[8].equals("1"); i.profile = p[9];
        return i;
    }

    static String join(String svc, String card, String disabled, long limit, long down, long up, long seconds, long max, boolean all, String profile) {
        return svc + "|" + card + "|" + disabled + "|" + limit + "|" + down + "|" + up + "|" + time(seconds) + "|" + time(max) + "|" + (all ? 1 : 0) + "|" + profile;
    }

    long used() { return download + upload; }
    long left() { return Math.max(0, limit - used()); }
    int percent() { return limit <= 0 ? 0 : used() <= 0 ? 0 : (int) Math.max(1, Math.min(100, used() * 100.0 / limit)); }
    /** كرت يوزر منجر بلا باقة: الراوتر يرفض دخوله. */
    boolean none() { return "um".equals(svc) && (profile == null || profile.isEmpty()); }
    boolean finished() { return none() || (limit > 0 && used() >= limit) || (maxSeconds > 0 && seconds >= maxSeconds); }

    String state() {
        if (disabled) return t("موقوف");
        if (none()) return t("بلا باقة، يحتاج تعبئة");
        if (finished()) return t("انتهى الرصيد");
        return used() > 0 || seconds > 0 ? t("نشط (قيد الاستخدام)") : t("جديد (لم يُستخدم)");
    }

    public static long num(String s) { try { return Long.parseLong(s); } catch (Exception e) { return 0; } }

    private static final Pattern UNIT = Pattern.compile("(\\d+)([wdhms])"), CLOCK = Pattern.compile("(\\d+):(\\d+):(\\d+)");

    /** يقرأ صيغتي الميكروتك: 1h47m59s و 4w2d00:00:00. */
    public static long seconds(String s) {
        if (s == null) return 0;
        long t = 0;
        Matcher m = UNIT.matcher(s);
        while (m.find()) t += num(m.group(1)) * ("w".equals(m.group(2)) ? 604800 : "d".equals(m.group(2)) ? 86400 : "h".equals(m.group(2)) ? 3600 : "m".equals(m.group(2)) ? 60 : 1);
        m = CLOCK.matcher(s);
        // بعد d تأتي الساعة مباشرة: 4w2d00:00:00
        if (m.find()) t += num(m.group(1)) * 3600 + num(m.group(2)) * 60 + num(m.group(3));
        return t;
    }

    public static String time(long s) {
        if (s <= 0) return "0s";
        StringBuilder b = new StringBuilder();
        long[] n = {604800, 86400, 3600, 60, 1};
        for (int i = 0; i < 5; i++) { if (s / n[i] > 0) b.append(s / n[i]).append("wdhms".charAt(i)); s %= n[i]; }
        return b.toString();
    }

    public static String size(long b) {
        String[] u = {"B", "KB", "MB", "GB", "TB"};
        double v = b;
        int i = 0;
        while (v >= 1024 && i < 4) { v /= 1024; i++; }
        return i == 0 ? b + " B" : String.format(Locale.US, "%.2f %s", v, u[i]);
    }
}
