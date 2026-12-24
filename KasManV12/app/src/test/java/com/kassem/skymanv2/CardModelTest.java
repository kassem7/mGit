package com.kassem.skymanv2;

import static org.junit.Assert.*;

import org.junit.Test;

public class CardModelTest {
    private static CardModel card(long limit, long used) { CardModel c = new CardModel(); c.limit = limit; c.used = used; return c; }

    @Test public void finishedCardNeverComesBackUnlimited() {
        assertEquals(CardModel.State.DONE, card(100, 100).state());
        assertEquals(1, card(100, 150).restoreBytes());
        assertEquals(40, card(100, 60).restoreBytes());
        assertEquals(0, card(0, 500).restoreBytes());
        CardModel t = card(0, 5); t.maxSeconds = 60; t.seconds = 60;
        assertEquals(CardModel.State.DONE, t.state());
        assertEquals(1, t.restoreSeconds());
    }

    @Test public void renewAddsToWhatIsLeft() {
        CardModel c = card(100, 60); c.seconds = 10; c.maxSeconds = 50;
        c.renew(200, 0);
        assertEquals(240, c.limit); assertEquals(0, c.used); assertEquals(50, c.maxSeconds); assertEquals(10, c.seconds);
        c.used = 30; c.renew(0, 2);
        assertEquals(210, c.left()); assertEquals(172800, c.restoreSeconds());
        CardModel open = card(0, 9); open.renew(5, 0); assertEquals(0, open.limit);
        CardModel old = card(CardModel.UNKNOWN, CardModel.UNKNOWN); old.renew(5, 0); assertEquals(5, old.limit); assertEquals(CardModel.State.NEW, old.state());
    }

    @Test public void quoting() {
        assertEquals("\"a b\"", ArchiveRouter.quote("a b"));
        assertEquals("'a\"b'", ArchiveRouter.quote("a\"b"));
        assertThrows(IllegalArgumentException.class, () -> ArchiveRouter.quote("a\"b'c"));
    }
}
