package com.kassem.skymanv2;

import static org.junit.Assert.*;

import org.junit.Test;

import java.io.*;

public class SkipEmptyTest {
    private static void say(ByteArrayOutputStream o, String... words) {
        for (String w : words) {
            if (w.length() < 0x80) o.write(w.length()); else { o.write(w.length() >> 8 | 0x80); o.write(w.length()); }
            o.write(w.getBytes(), 0, w.length());
        }
        o.write(0);
    }

    @Test public void onlyEmptySentencesAreDropped() throws IOException {
        String big = "=comment=" + new String(new char[300]).replace('\0', 'x');
        ByteArrayOutputStream in = new ByteArrayOutputStream(), want = new ByteArrayOutputStream();
        say(in, "!empty", ".tag=1"); say(in, "!done", ".tag=1"); say(in, "!re", "!empty", big); say(in, "!empty"); say(in, "!empty", ".tag=2"); say(in, "!done");
        say(want, "!done", ".tag=1"); say(want, "!re", "!empty", big); say(want, "!done");
        for (int step : new int[]{1, 7, 4096}) {
            InputStream s = new RouterSockets.SkipEmpty(new ByteArrayInputStream(in.toByteArray()));
            ByteArrayOutputStream got = new ByteArrayOutputStream();
            byte[] b = new byte[step];
            for (int n; (n = step == 1 ? s.read() : s.read(b)) >= 0; ) if (step == 1) got.write(n); else got.write(b, 0, n);
            assertArrayEquals(want.toByteArray(), got.toByteArray());
        }
    }
}
