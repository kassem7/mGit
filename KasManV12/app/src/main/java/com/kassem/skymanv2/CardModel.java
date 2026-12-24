package com.kassem.skymanv2;

import com.kassem.skymanv2.accounting.CardInfo;

import java.util.Map;

/** كرت هوتسبوت محفوظ في الأرشيف. */
public class CardModel {
    /** مجلدات الإصدارات القديمة حفظت المتبقي فقط، فالقيم الأخرى غير معروفة. */
    public static final long UNKNOWN = -1;

    public enum State {
        NEW("غير مستخدم", 0xFF2E7D32), USED("مستعمل", 0xFF1A73E8), DONE("منتهي", 0xFFD93025), OLD("مجلد قديم", 0xFF70757A);
        public final String label;
        public final int color;
        State(String label, int color) { this.label = label; this.color = color; }
    }

    public long id;
    public String name = "", password = "", profile = "default", server = "", comment = "";
    /** limit = 0 يعني بلا حد، وكذلك maxSeconds. */
    public long limit, used, seconds, maxSeconds;
    public boolean disabled, selected;

    public static CardModel fromRouter(Map<String, String> u) {
        CardModel c = new CardModel();
        c.name = text(u.get("name"));
        c.password = text(u.get("password"));
        c.profile = u.get("profile") == null ? "default" : u.get("profile");
        c.server = text(u.get("server"));
        c.comment = text(u.get("comment"));
        c.limit = CardInfo.num(u.get("limit-bytes-total"));
        c.used = CardInfo.num(u.get("bytes-in")) + CardInfo.num(u.get("bytes-out"));
        c.seconds = CardInfo.seconds(u.get("uptime"));
        c.maxSeconds = CardInfo.seconds(u.get("limit-uptime"));
        c.disabled = "true".equals(u.get("disabled"));
        return c;
    }

    private static String text(String s) { return s == null ? "" : s; }

    public State state() {
        if (limit == UNKNOWN || used == UNKNOWN) return State.OLD;
        if ((limit > 0 && used >= limit) || (maxSeconds > 0 && seconds >= maxSeconds)) return State.DONE;
        return used > 0 || seconds > 0 ? State.USED : State.NEW;
    }

    public long left() { return limit <= 0 ? 0 : Math.max(0, limit - Math.max(0, used)); }

    /** نعيد المتبقي لأن عداد الراوتر يبدأ من صفر. صفر عند الراوتر يعني بلا حد، فالمنتهي يعود ببايت واحد. */
    public long restoreBytes() { return limit == 0 ? 0 : Math.max(1, left()); }
    public long restoreSeconds() { return maxSeconds <= 0 ? 0 : Math.max(1, maxSeconds - seconds); }

    /**
     * تعبئة الكرت داخل الأرشيف: الحجم يُضاف إلى المتبقي ويبدأ الاستهلاك من الصفر، والأيام تصبح مدة جديدة كاملة.
     * ما لم يُدخل يبقى كما هو. الكرت بلا حد حجم يبقى بلا حد.
     */
    public void renew(long bytes, long days) {
        if (bytes > 0) {
            if (limit != 0) limit = left() + bytes;
            used = 0;
        }
        if (days > 0) { maxSeconds = days * 86400; seconds = 0; }
    }

    public boolean matches(String q) {
        return name.toLowerCase().contains(q) || profile.toLowerCase().contains(q) || comment.toLowerCase().contains(q);
    }
}
