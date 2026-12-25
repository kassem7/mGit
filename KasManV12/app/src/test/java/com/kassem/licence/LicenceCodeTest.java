package com.kassem.licence;

import static org.junit.Assert.*;

import org.junit.Test;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.spec.ECGenParameterSpec;

public class LicenceCodeTest {
    private static KeyPair pair() throws Exception {
        KeyPairGenerator g = KeyPairGenerator.getInstance("EC");
        g.initialize(new ECGenParameterSpec("secp256r1"));
        return g.generateKeyPair();
    }

    @Test public void deviceCodeSurvivesMessagesAndCatchesTypos() {
        for (int i = 0; i < 500; i++) {
            String d = LicenceCode.device("id" + i);
            assertEquals(15, d.length());
            assertEquals(d, LicenceCode.findDevice("السلام عليكم\nكود جهازي: " + LicenceCode.pretty(d) + "\nشكرا"));
            assertEquals(d, LicenceCode.findDevice(d.toLowerCase()));
            char c = d.charAt(4) == 'A' ? 'B' : 'A';
            assertNull(LicenceCode.findDevice(d.substring(0, 4) + c + d.substring(5)));
        }
        assertNull(LicenceCode.findDevice(null));
        assertNull(LicenceCode.findDevice("مرحبا ABCDE-FGHIJ-KLMNO"));
    }

    @Test public void signedCodeWorksOnlyOnItsDevice() throws Exception {
        KeyPair k = pair();
        String a = LicenceCode.device("a"), b = LicenceCode.device("b");
        for (int i = 0; i < 200; i++) { // أطوال التوقيع تتغير
            String code = LicenceCode.issue(k.getPrivate(), a, 20000 + i, i % 2 == 0 ? 0 : 60000);
            assertEquals(130, code.length());
            LicenceCode l = LicenceCode.find("كودك:\n" + code.substring(0, 60) + "\n" + code.substring(60) + "\nشكراً", a, k.getPublic());
            assertNotNull(l);
            assertEquals(20000 + i, l.issued);
            assertEquals(i % 2 == 0, l.forever());
            assertNull(LicenceCode.find(code, b, k.getPublic()));
            assertNull("مفتاح آخر", LicenceCode.find(code, a));
        }
    }

    @Test public void changingAnyLetterBreaksIt() throws Exception {
        KeyPair k = pair();
        String d = LicenceCode.device("a"), code = LicenceCode.issue(k.getPrivate(), d, 20000, 20030);
        for (int i = 2; i < code.length(); i++) {
            char c = code.charAt(i) == 'Q' ? 'R' : 'Q';
            assertNull("" + i, LicenceCode.find(code.substring(0, i) + c + code.substring(i + 1), d, k.getPublic()));
        }
        assertTrue(LicenceCode.looksLike(code));
        assertFalse(LicenceCode.looksLike("KM123"));
    }
}
