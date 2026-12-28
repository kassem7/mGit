package com.kassem.skymanv2.accounting;

import static com.kassem.skymanv2.accounting.Tr.t;

import com.kassem.skymanv2.RouterSockets;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;

import me.legrange.mikrotik.ApiConnection;

/**
 * يقرأ سجل جلسات اليوزر منجر 7 من الأحدث إلى الأقدم.
 * الراوتر يبحث في السجل كله عند أي شرط، لكنه يعطي الجلسة برقمها فوراً، والأرقام متسلسلة بترتيب البدء.
 */
public final class SessionTail {
    private static final String PRINT = "/user-manager/session/print";
    private static final int BLOCK = 50, NEAR = 6, MAX_MISSING = 300;

    private final ApiConnection c;
    private final BooleanSupplier stop;
    private int missing;

    private SessionTail(ApiConnection c, BooleanSupplier stop) { this.c = c; this.stop = stop; }

    /**
     * يسلّم الجلسات دفعات حتى يكتفي done (يعيد true). يعيد false إن لم تنفع الطريقة أو احتاجت أكثر من ثلث السجل،
     * وعندها تكون قراءته كاملاً أسرع.
     */
    public static boolean read(ApiConnection c, BooleanSupplier stop, Predicate<List<Map<String, String>>> done) throws Exception {
        return new SessionTail(c, stop).read(done);
    }

    /** استهلاك كرت منذ since: {تنزيل، رفع، ثوانٍ}. since=0 يعني كل جلساته. */
    static long[] used(ApiConnection c, String card, long since) throws Exception {
        if (since > 0) try {
            long[] t = new long[3];
            if (read(c, () -> false, rows -> {
                for (Map<String, String> s : rows) if (card.equals(s.get("user"))) add(t, s, since);
                boolean old = rows.size() >= 5;
                for (int i = Math.max(0, rows.size() - 5); i < rows.size(); i++) old &= RouterOps.epoch(rows.get(i).get("started")) < since;
                return old;
            })) return t;
        } catch (Exception e) { if (!c.isConnected()) throw e; }
        long[] t = new long[3];
        for (Map<String, String> s : RouterSockets.print(c, PRINT + " where user=\"" + card + "\"", "user,download,upload,uptime,started")) add(t, s, since);
        return t;
    }

    private static void add(long[] t, Map<String, String> s, long since) {
        if (since > 0 && RouterOps.epoch(s.get("started")) < since) return;
        t[0] += CardInfo.num(s.get("download")); t[1] += CardInfo.num(s.get("upload")); t[2] += CardInfo.seconds(s.get("uptime"));
    }

    private boolean read(Predicate<List<Map<String, String>>> done) throws Exception {
        long count = 0;
        for (Map<String, String> m : c.execute(PRINT + " count-only")) if (m.get("ret") != null) count = Long.parseLong(m.get("ret"));
        long first = first();
        if (count <= 0 || first < 0) return false;
        long id = newest(first + count - 1), budget = Math.max(500, count / 3);
        if (id < 0) return false;
        for (long seen = 0; seen < budget && !stop.getAsBoolean(); ) {
            List<Map<String, String>> rows = new ArrayList<>();
            while (rows.size() < BLOCK && id >= first) {
                List<Map<String, String>> some = get(id, Math.max(first, id - (BLOCK - rows.size()) + 1));
                rows.addAll(some);
                id -= some.size();
                if (rows.size() < BLOCK && id >= first) { id--; if (++missing > MAX_MISSING) return false; } // جلسة محذوفة: نتخطاها
            }
            seen += rows.size();
            if (done.test(rows)) return true;
            if (id < first) return false;
        }
        return false;
    }

    /** أقدم رقم في السجل: أول صف يصل، ثم نوقف القراءة. */
    private long first() throws Exception {
        List<Map<String, String>> r = RouterSockets.some(c, PRINT + " return .id", 1);
        return r.isEmpty() ? -1 : number(r.get(0).get(".id"));
    }

    /** أحدث رقم. لا يقل عن low لأن الأرقام لا تتكرر، ويزيد عنه بعدد الجلسات المحذوفة. */
    private long newest(long low) throws Exception {
        long hit = near(low), above = low + 1;
        if (hit < 0) hit = low;
        long limit = low * 2 + 1024;
        long top = -1;
        for (long step = 8; low + step <= limit; step *= 2) {
            long n = near(low + step);
            if (n >= 0) { hit = Math.max(hit, n); top = -1; } else if (top < 0) top = low + step;
        }
        if (top < 0) return -1;
        above = top;
        while (above - hit > NEAR) {
            long mid = (above + hit) / 2, n = near(mid);
            if (n >= 0) hit = Math.max(n, mid); else above = mid;
        }
        for (long i = hit + 1; i <= hit + 32; i++) if (!get(i, i).isEmpty()) hit = i; // جلسات بدأت الآن أو بعد فجوة صغيرة
        return hit;
    }

    private long near(long id) throws Exception {
        for (long i = id; i < id + NEAR; i++) if (!get(i, i).isEmpty()) return i;
        return -1;
    }

    /** الجلسات من from نزولاً إلى to، وتتوقف عند أول رقم محذوف. */
    private List<Map<String, String>> get(long from, long to) throws Exception {
        StringBuilder b = new StringBuilder();
        for (long i = from; i >= to; i--) b.append(b.length() == 0 ? "*" : ",*").append(Long.toHexString(i).toUpperCase(java.util.Locale.US));
        List<Map<String, String>> rows = RouterSockets.some(c, PRINT + " from=" + b + " return .id,user,download,upload,uptime,started", Integer.MAX_VALUE);
        // الترتيب والتتابع شرط الطريقة كلها
        for (int i = 0; i < rows.size(); i++) if (number(rows.get(i).get(".id")) != from - i) throw new IllegalStateException(t("ترتيب غير متوقع"));
        return rows;
    }

    private static long number(String id) { return Long.parseLong(id.substring(1), 16); }
}
