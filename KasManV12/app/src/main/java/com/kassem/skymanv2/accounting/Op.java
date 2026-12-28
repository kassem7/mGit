package com.kassem.skymanv2.accounting;

import static com.kassem.skymanv2.accounting.Tr.t;

import java.util.HashMap;
import java.util.Map;

/** عملية واحدة في دفتر الحركات. */
public class Op {
    public String id = "", account = "", accountName = "", by = "", byName = "", byRole = "", kind = "", svc = "", network = "",
            card = "", packageId = "", packageName = "", umProfile = "", status = "", note = "", error = "";
    public long bytes, days, price, count, amount, delta, at;
    public boolean cash;

    public static Op from(String id, Map<String, Object> m) {
        Op o = new Op();
        o.id = id;
        o.account = s(m, "account"); o.accountName = s(m, "accountName"); o.by = s(m, "by"); o.byName = s(m, "byName");
        o.byRole = s(m, "byRole"); o.kind = s(m, "kind"); o.svc = s(m, "svc"); o.network = s(m, "network"); o.card = s(m, "card");
        o.packageId = s(m, "packageId"); o.packageName = s(m, "packageName"); o.umProfile = s(m, "umProfile");
        o.status = s(m, "status"); o.note = s(m, "note"); o.error = s(m, "error");
        o.bytes = n(m, "bytes"); o.days = n(m, "days"); o.price = n(m, "price"); o.count = n(m, "count");
        o.amount = n(m, "amount"); o.delta = n(m, "delta"); o.at = n(m, "at");
        o.cash = Boolean.TRUE.equals(m.get("cash"));
        return o;
    }

    public Map<String, Object> map() {
        Map<String, Object> m = new HashMap<>();
        m.put("account", account); m.put("accountName", accountName); m.put("by", by); m.put("byName", byName);
        m.put("byRole", byRole); m.put("kind", kind); m.put("svc", svc); m.put("network", network); m.put("card", card);
        m.put("packageId", packageId); m.put("packageName", packageName); m.put("umProfile", umProfile);
        m.put("status", status); m.put("note", note); m.put("error", error);
        m.put("bytes", bytes); m.put("days", days); m.put("price", price); m.put("count", count);
        m.put("amount", amount); m.put("delta", delta); m.put("at", at); m.put("cash", cash);
        return m;
    }

    public String title() {
        switch (kind) {
            case Ledger.PAYMENT: return t("استلام مبلغ");
            case Ledger.ADJUST: return t("دين مضاف");
            case Ledger.EXPENSE: return t("مصروف");
            case Ledger.CREATE: return t("إنشاء {0} كرت — {1}", count, Tr.show(packageName));
            default: return t("تعبئة {0} — {1}", card, Tr.show(packageName));
        }
    }

    public String statusText() {
        switch (status) {
            case Ledger.PENDING: return t("⏳ قيد الانتظار");
            case Ledger.RUNNING: return t("🔄 قيد التنفيذ");
            case Ledger.FAILED: return t("↩️ فشلت ولم تُحسب");
            case Ledger.ERROR: return t("⚠️ تحتاج مراجعة المدير");
            default: return t("✅ تمت");
        }
    }

    static String s(Map<String, Object> m, String k) { Object v = m.get(k); return v == null ? "" : v.toString(); }
    static long n(Map<String, Object> m, String k) { Object v = m.get(k); return v instanceof Number ? ((Number) v).longValue() : 0; }
}
