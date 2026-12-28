package com.kassem.skymanv2;

import com.kassem.skymanv2.accounting.CardInfo;
import com.kassem.skymanv2.accounting.Tr;

import java.util.Map;

/** كرت هوتسبوت أو يوزر منجر محفوظ في الأرشيف. */
public class CardModel {
    /** قيمة لا نعرفها: مجلدات الإصدارات القديمة حفظت المتبقي فقط. */
    public static final long UNKNOWN = -1;

    public enum State {
        NEW(Tr.key("غير مستخدم"), 0xFF2E7D32), USED(Tr.key("مستعمل"), 0xFF1769C2), DONE(Tr.key("منتهي"), 0xFFC62828), OLD(Tr.key("غير معروف"), 0xFF5F6B7A);
        private final String label;
        public final int color;
        State(String label, int color) { this.label = label; this.color = color; }
        public String label() { return Tr.t(label); }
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

    /** درجة فاتحة من اللون للخلفيات. */
    public static int tint(int color) {
        int r = 0xFF000000;
        for (int i = 0; i <= 16; i += 8) r |= (255 - (255 - (color >> i & 255)) * 14 / 100) << i;
        return r;
    }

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

    /** باقة يوزر منجر كاملة تحل محل رصيد الكرت. */
    public void replace(String pack, long bytes, long time) {
        profile = pack; limit = bytes; maxSeconds = time; used = 0; seconds = 0;
    }

    /** تعبئة بباقة يوزر منجر، كقاعدة التعبئة أونلاين: تُضاف إلى باقي باقة محدودة لم تنته، وإلا تحل محلها. */
    public void refill(String pack, long bytes, long time) {
        boolean add = (state() == State.NEW || state() == State.USED) && (limit > 0 || maxSeconds > 0);
        long b = add && limit > 0 && bytes > 0 ? left() : 0, t = add && maxSeconds > 0 && time > 0 ? maxSeconds - seconds : 0;
        replace(pack, bytes + b, time + t);
    }

    /** 0..100 من المتبقي حجماً أو وقتاً، أيهما أقل. -1 إن كان بلا حد أو غير معروف. */
    public int percentLeft() {
        if (state() == State.OLD || (limit <= 0 && maxSeconds <= 0)) return -1;
        double p = 1;
        if (limit > 0) p = Math.min(p, (double) left() / limit);
        if (maxSeconds > 0) p = Math.min(p, Math.max(0, (double) (maxSeconds - seconds) / maxSeconds));
        return (int) Math.ceil(p * 100);
    }

    public boolean matches(String q) {
        return name.toLowerCase().contains(q) || profile.toLowerCase().contains(q) || comment.toLowerCase().contains(q);
    }
}
