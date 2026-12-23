package com.kassem.skymanv2.accounting;

import static org.junit.Assert.*;

import org.junit.Test;

public class CardInfoTest {
    @Test public void times() {
        assertEquals(6479, CardInfo.seconds("1h47m59s"));
        assertEquals(30 * 86400, CardInfo.seconds("4w2d00:00:00"));
        assertEquals(86400 + 3700, CardInfo.seconds("1d01:01:40"));
        assertEquals(0, CardInfo.seconds("0"));
        assertEquals(0, CardInfo.seconds(null));
        assertEquals("1h47m59s", CardInfo.time(6479));
        assertEquals("4w2d", CardInfo.time(30 * 86400));
    }

    @Test public void card() {
        CardInfo i = CardInfo.parse("hotspot|2362016km|false|52022816768|563600000|23550000|1h47m59s|4w2d00:00:00|0|default");
        assertEquals("48.45 GB", CardInfo.size(i.limit));
        assertEquals("47.90 GB", CardInfo.size(i.left()));
        assertEquals(2, i.percent());
        assertEquals("نشط (قيد الاستخدام)", i.state());
        assertEquals("انتهى الرصيد", CardInfo.parse("um|a|false|100|90|20|0|0|0|P").state());
        assertEquals("موقوف", CardInfo.parse("um|a|true|100|0|0|0|0|0|").state());
        assertEquals("جديد (لم يُستخدم)", CardInfo.parse("um|a|false|0||0|0|0|1|a|b").state());
        assertNull(CardInfo.parse(CardInfo.NONE));
        assertNull(CardInfo.parse(null));
    }

    @Test public void currentPackageStart() {
        assertEquals(RouterOps.epoch("2026-12-23 19:53:15"), RouterOps.started("2027-01-22 19:53:15", "4w2d"));
        assertEquals(0, RouterOps.started("unlimited", "unlimited"));
        assertEquals(0, RouterOps.started(null, null));
    }
}
