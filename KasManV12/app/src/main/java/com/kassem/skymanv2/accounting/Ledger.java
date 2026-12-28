package com.kassem.skymanv2.accounting;

import static com.kassem.skymanv2.accounting.Tr.t;

import java.util.Collection;
import java.util.Map;
import java.util.TreeMap;

/** حسابات النظام بدون أي اعتماد على أندرويد. الرصيد الموجب = رصيد مسبق، والسالب = دين. */
public final class Ledger {
    private Ledger() {}

    public static final String MANAGER = "manager", DISTRIBUTOR = "distributor", CLIENT = "client", ROUTER = "router";
    public static final String REFILL = "refill", CREATE = "create", PAYMENT = "payment", ADJUST = "adjust", EXPENSE = "expense";
    public static final String PENDING = "pending", RUNNING = "running", DONE = "done", FAILED = "failed", ERROR = "error";

    public static boolean isSale(String kind) { return REFILL.equals(kind) || CREATE.equals(kind); }

    /** أثر العملية على رصيد الحساب. */
    public static long delta(String kind, long amount, boolean cash, String status) {
        if (FAILED.equals(status) || EXPENSE.equals(kind)) return 0;
        if (PAYMENT.equals(kind)) return amount;
        if (ADJUST.equals(kind)) return -amount;
        return cash ? 0 : -amount;
    }

    /** المبلغ الذي يمكن للحساب صرفه الآن: رصيده مضافاً إليه سقف الدين. */
    public static long available(long balance, long creditLimit) { return balance + Math.max(0, creditLimit); }

    public static boolean canSpend(long balance, long creditLimit, long amount) {
        return amount <= available(balance, creditLimit);
    }

    public static String money(long v) {
        return t("{0} ريال", String.format(java.util.Locale.US, "%,d", v));
    }

    public static String balanceText(long b) {
        return b == 0 ? t("الحساب مصفّى") : b < 0 ? t("عليه {0}", money(-b)) : t("له {0}", money(b));
    }

    /** ملخص فترة: المبيعات تُحسب عند البيع، والنقد عند استلامه. */
    public static final class Report {
        public long sales, cashSales, payments, expenses, cards, refills;
        public final Map<String, long[]> byPackage = new TreeMap<>();
        public final Map<String, Long> byAccount = new TreeMap<>();
        public long cashIn() { return cashSales + payments; }
        public long netCash() { return cashIn() - expenses; }
    }

    public static Report report(Collection<Op> ops) {
        Report r = new Report();
        for (Op o : ops) {
            if (FAILED.equals(o.status)) continue;
            if (PAYMENT.equals(o.kind)) r.payments += o.amount;
            else if (EXPENSE.equals(o.kind)) r.expenses += o.amount;
            else if (isSale(o.kind)) {
                r.sales += o.amount;
                if (o.cash) r.cashSales += o.amount;
                if (CREATE.equals(o.kind)) r.cards += o.count; else r.refills += o.count;
                long[] p = r.byPackage.computeIfAbsent(o.packageName, k -> new long[2]);
                p[0] += o.count;
                p[1] += o.amount;
                r.byAccount.merge(o.cash ? t("نقدي") : o.accountName, o.amount, Long::sum);
            }
        }
        return r;
    }
}
