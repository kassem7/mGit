package com.kassem.skymanv2.accounting;

import static org.junit.Assert.*;

import org.junit.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.List;

public class LedgerTest {
    private static Op op(String kind, long amount, long count, boolean cash, String status) {
        Op o = new Op();
        o.kind = kind; o.amount = amount; o.count = count; o.cash = cash; o.status = status;
        o.packageName = "2 جيجا"; o.accountName = "أحمد";
        o.delta = Ledger.delta(kind, amount, cash, status);
        return o;
    }

    @Test public void deltas() {
        assertEquals(-500, Ledger.delta(Ledger.REFILL, 500, false, Ledger.PENDING));
        assertEquals(0, Ledger.delta(Ledger.REFILL, 500, true, Ledger.DONE));
        assertEquals(0, Ledger.delta(Ledger.CREATE, 500, false, Ledger.FAILED));
        assertEquals(700, Ledger.delta(Ledger.PAYMENT, 700, false, Ledger.DONE));
        assertEquals(-700, Ledger.delta(Ledger.ADJUST, 700, false, Ledger.DONE));
        assertEquals(0, Ledger.delta(Ledger.EXPENSE, 700, false, Ledger.DONE));
    }

    @Test public void prepaidAndCredit() {
        assertTrue(Ledger.canSpend(500, 0, 500));
        assertFalse(Ledger.canSpend(499, 0, 500));
        assertTrue(Ledger.canSpend(-1000, 1500, 500));
        assertFalse(Ledger.canSpend(-1001, 1500, 500));
    }

    @Test public void report() {
        Ledger.Report r = Ledger.report(Arrays.asList(
                op(Ledger.REFILL, 500, 1, false, Ledger.DONE), op(Ledger.CREATE, 5000, 10, true, Ledger.DONE),
                op(Ledger.REFILL, 500, 0, false, Ledger.FAILED), op(Ledger.PAYMENT, 300, 0, false, Ledger.DONE),
                op(Ledger.EXPENSE, 1000, 0, false, Ledger.DONE), op(Ledger.ADJUST, 900, 0, false, Ledger.DONE)));
        assertEquals(5500, r.sales);
        assertEquals(5300, r.cashIn());
        assertEquals(4300, r.netCash());
        assertEquals(10, r.cards);
        assertEquals(1, r.refills);
        assertArrayEquals(new long[]{11, 5500}, r.byPackage.get("2 جيجا"));
        assertEquals(Long.valueOf(5000), r.byAccount.get("نقدي"));
    }

    @Test public void requestedPackages() {
        long[] prices = {500, 1000, 2000, 3000, 6000, 9000, 10000, 12000};
        String[] gb = {"2", "4", "8", "12", "24", "36", "40", "48"};
        List<Pkg> l = Pkg.defaults();
        assertEquals(8, l.size());
        for (int i = 0; i < 8; i++) { assertEquals(prices[i], l.get(i).price); assertEquals(gb[i], l.get(i).gb()); }
    }

    @Test public void refillKeepsRemaining() {
        assertEquals(Pkg.GB * 3, RouterOps.newLimit(Pkg.GB * 2, Pkg.GB, Pkg.GB * 2));
        assertEquals(Pkg.GB * 2, RouterOps.newLimit(Pkg.GB, Pkg.GB * 5, Pkg.GB * 2));
    }

    @Test public void routerScript() throws Exception {
        assertEquals("\\u0634 1", RouterScript.ascii("ش 1"));
        String own = RouterScript.build("demo-kasman", "tenants/T1/", "k", "r@kasman.local", "secret123", "n1", true);
        assertEquals(2, own.split("/documents/tenants/T1:runQuery", -1).length - 1);
        assertFalse(own.contains("/documents:runQuery"));
        assertTrue(own.contains("/documents:commit"));
        for (boolean v7 : new boolean[]{true, false}) {
            String s = RouterScript.build("demo-kasman", "", "k", "r@kasman.local", "secret123", "n1", v7);
            assertFalse(s.contains("DOC")); assertFalse(s.contains("STATE"));
            int d = 0, sq = 0; boolean q = false, esc = false;
            for (String line : s.split("\n")) {
                if (line.startsWith("#")) continue;
                for (char c : line.toCharArray()) {
                    if (esc) { esc = false; continue; }
                    if (c == '\\') esc = true; else if (c == '"') q = !q;
                    else if (!q) { if (c == '{') d++; if (c == '}') d--; if (c == '[') sq++; if (c == ']') sq--; }
                }
                assertFalse("اقتباس غير مغلق: " + line, q);
            }
            assertEquals(0, d); assertEquals(0, sq);
        }
        // تُستعمل في اختبار الطلبات على محاكي Firebase
        String out = System.getProperty("kasman.bodies");
        if (out != null) Files.write(Paths.get(out), (RouterScript.queryBody("n1") + "\n" + RouterScript.commitBody()).getBytes(StandardCharsets.UTF_8));
    }
}
