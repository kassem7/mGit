package com.kassem.skymanv2;

import static com.kassem.skymanv2.accounting.Tr.t;

import com.kassem.skymanv2.accounting.CardInfo;
import com.kassem.skymanv2.accounting.RouterOps;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntConsumer;

import me.legrange.mikrotik.ApiConnection;

/** سحب كروت الهوتسبوت من الراوتر إلى الأرشيف وإعادتها إليه. لليوزر منجر انظر UmArchive. */
public final class ArchiveRouter {
    private ArchiveRouter() {}

    public static final class Result {
        public int added, updated, skipped, failed;
        public String error = "";
    }

    static List<CardModel> pull(ApiConnection c) throws Exception {
        List<CardModel> out = new ArrayList<>();
        for (Map<String, String> u : RouterSockets.print(c, "/ip/hotspot/user/print",
                "name,password,server,comment,profile,limit-bytes-total,limit-uptime,uptime,bytes-in,bytes-out,disabled")) {
            // حساب ثابت في كل راوتر وليس كرتاً
            if (u.get("name") != null && !"default-trial".equals(u.get("name"))) out.add(CardModel.fromRouter(u));
        }
        return out;
    }

    static List<String> profiles(ApiConnection c) throws Exception {
        List<String> out = new ArrayList<>();
        for (Map<String, String> p : RouterSockets.print(c, "/ip/hotspot/user/profile/print", "name")) out.add(p.get("name"));
        return out;
    }

    /** الكروت الموجودة الآن على الراوتر: الاسم ← الرقم. */
    static Map<String, String> existing(ApiConnection c) throws Exception {
        Map<String, String> out = new HashMap<>();
        for (Map<String, String> u : RouterSockets.print(c, "/ip/hotspot/user/print", ".id,name")) out.put(u.get("name"), u.get(".id"));
        return out;
    }

    /** خطأ في كرت لا يوقف البقية. انقطاع الاتصال يوقفها لأن ما بعده سيفشل كله. */
    static Result restore(ApiConnection c, List<CardModel> cards, Map<String, String> there, boolean replace, IntConsumer progress) throws Exception {
        Result r = new Result();
        Map<String, String> online = new HashMap<>();
        if (replace) for (Map<String, String> a : RouterSockets.print(c, "/ip/hotspot/active/print", ".id,user")) online.put(a.get("user"), a.get(".id"));
        for (int i = 0; i < cards.size(); i++) {
            CardModel k = cards.get(i);
            String id = there.get(k.name);
            progress.accept(i + 1);
            if (id != null && !replace) { r.skipped++; continue; }
            try {
                if (k.limit == CardModel.UNKNOWN) throw new IllegalArgumentException(t("رصيده غير معروف لأنه من مجلد قديم. جدده في الأرشيف أولاً"));
                if (id == null) {
                    c.execute("/ip/hotspot/user/add name=" + quote(k.name) + (k.server.isEmpty() || k.server.equals("all") ? "" : " server=" + quote(k.server)) + fields(k, false));
                    r.added++;
                } else {
                    c.execute("/ip/hotspot/user/set .id=" + id + fields(k, true));
                    c.execute("/ip/hotspot/user/reset-counters .id=" + id);
                    r.updated++;
                    // الجلسة المفتوحة تكمل على الرصيد القديم؛ نقطعها. فشل القطع لا يلغي الاستعادة
                    if (online.containsKey(k.name)) try { c.execute("/ip/hotspot/active/remove .id=" + online.get(k.name)); } catch (Exception ignored) {}
                }
            } catch (Exception e) {
                if (!(e instanceof IllegalArgumentException) && !RouterOps.rejected(e))
                    throw new Exception(t("انقطع الاتصال عند الكرت {0}. اكتمل قبله {1} كرت", k.name, (r.added + r.updated)), e);
                r.failed++;
                if (r.error.isEmpty()) r.error = k.name + ": " + e.getMessage();
            }
        }
        return r;
    }

    private static String fields(CardModel k, boolean set) {
        return " profile=" + quote(k.profile) + " limit-bytes-total=" + k.restoreBytes() + " limit-uptime=" + CardInfo.time(k.restoreSeconds())
                + " disabled=" + (k.disabled ? "yes" : "no")
                // المجلدات القديمة لم تحفظ كلمة المرور، فلا نمسح الموجودة على الراوتر
                + (k.password.isEmpty() ? "" : " password=" + quote(k.password))
                + (k.comment.isEmpty() && !set ? "" : " comment=" + quote(k.comment));
    }

    public static String quote(String s) {
        s = s.replace('\n', ' ').replace('\r', ' ');
        if (!s.contains("\"")) return '"' + s + '"';
        if (!s.contains("'")) return "'" + s + "'";
        throw new IllegalArgumentException(t("نص يحتوي علامتي التنصيص معاً"));
    }
}
