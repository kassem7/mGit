package com.kassem.skymanv2.accounting;

import static org.junit.Assert.*;

import org.junit.Test;

import java.util.*;

public class Um7Test {
    private static final long AT = RouterOps.epoch("2026-12-24 05:31:25"), MB = 1024 * 1024;

    private static Map<String, String> row(String id, String profile, String state, String end) {
        Map<String, String> m = new HashMap<>();
        m.put(".id", id); m.put("profile", profile); m.put("state", state); m.put("end-time", end);
        return m;
    }

    private static Um7.Pack pack(String note, Map<String, String>... rows) {
        Map<String, String> v = new HashMap<>();
        v.put("A", "unlimited"); v.put("B", "unlimited"); v.put("M", "4w2d");
        return Um7.pack(Arrays.asList(rows), v, note);
    }

    @Test public void markIsReplacedAndRead() {
        String s = Um7.Mark.write("abd_20_7 [2026-01-01 01:01:01 +5MB +1d02:03:04]", AT, 1258 * MB + 5, 183600, null);
        assertEquals("abd_20_7 [2026-12-24 05:31:25 +1258MB +2d3h]", s);
        Um7.Mark k = Um7.Mark.read(s);
        assertEquals(AT, k.at); assertEquals(1258 * MB, k.bytes); assertEquals(183600, k.seconds);
        assertEquals("[2026-12-24 05:31:25]", Um7.Mark.write(null, AT, 0, 0, null));
        assertEquals(93784, Um7.Mark.read("x [2026-01-01 01:01:01 +5MB +1d02:03:04]").seconds);
        assertEquals(0, Um7.Mark.read("3000").at);
    }

    @Test public void meterIsKeptButHidden() {
        String s = Um7.Mark.write("3000", AT, 40 * MB, 3600, new long[]{4000000000L, 5, 93784});
        assertEquals("3000 [2026-12-24 05:31:25 +40MB +1h @4000000000/5/1d2h3m4s]", s);
        assertArrayEquals(new long[]{4000000000L, 5, 93784}, Um7.Mark.read(s).meter);
        assertArrayEquals(new long[]{1, 2, 950400 + 3600}, Um7.Mark.read("x [2026-12-24 05:31:25 @1/2/1w4d01:00:00]").meter);
        assertEquals("3000 [2026-12-24 05:31:25 +40MB +1h]", Um7.shown(s));
        assertEquals("ali " + s.substring(5), Um7.restore("ali [2026-12-24 05:31:25 +40MB +1h]", s));
        assertEquals("ali", Um7.restore("ali", s));
        assertEquals("x", Um7.restore("x", "y"));
    }

    @Test public void unfinishedCardStacks() {
        Um7.Pack p = pack("B [2026-12-24 05:31:25 +40MB]", row("*A", "B", "running", "unlimited"), row("*9", "A", "running-active", "unlimited"));
        assertEquals("B", p.profile); assertEquals(AT, p.since); assertEquals(40 * MB, p.bytes); assertTrue(p.live);
    }

    @Test public void replacedAndUnknownCards() {
        Um7.Pack p = pack("A [2026-12-24 05:31:25]", row("*9", "A", "running", "unlimited"));
        assertEquals(AT, p.since); assertEquals(0, p.bytes); assertFalse(p.live);
        assertEquals(0, pack("A", row("*9", "A", "running-active", "unlimited")).since);
        // تجديد من Winbox بعد آخر تعبئة: العلامة قديمة
        p = pack("M [2026-11-01 00:00:00 +40MB]", row("*9", "M", "running-active", "2027-01-20 10:00:00"));
        assertEquals(RouterOps.epoch("2026-12-21 10:00:00"), p.since); assertEquals(0, p.bytes);
        assertEquals("", pack(null).profile);
    }
}
