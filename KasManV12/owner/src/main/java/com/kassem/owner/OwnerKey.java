package com.kassem.owner;

import android.content.Context;

import com.kassem.licence.Vault;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.util.Base64;

import javax.crypto.Cipher;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * المفتاح الذي يصدر الأكواد. داخل التطبيق مشفّر برمز المالك، فلا يفيد من يحصل على ملف التطبيق وحده.
 * بعد إدخال الرمز مرة واحدة يُحفظ مشفّراً بمفتاح هذا الهاتف.
 */
final class OwnerKey {
    private OwnerKey() {}

    static boolean ready(Context c) { return Vault.prefs(c, "Key").getString("pk", null) != null; }

    static PrivateKey get(Context c) throws GeneralSecurityException {
        return KeyFactory.getInstance("EC").generatePrivate(new PKCS8EncodedKeySpec(Base64.getDecoder().decode(Vault.prefs(c, "Key").getString("pk", ""))));
    }

    /** بطيء عمداً. يرمي خطأ إن كان الرمز غير صحيح. */
    static void unlock(Context c, String passcode) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (InputStream in = c.getAssets().open("owner.key")) {
            byte[] b = new byte[1024];
            for (int n; (n = in.read(b)) > 0; ) out.write(b, 0, n);
        }
        byte[] f = Base64.getDecoder().decode(out.toString("US-ASCII").trim());
        char[] pass = passcode.toUpperCase(java.util.Locale.ROOT).replaceAll("[^A-Z0-9]", "").toCharArray();
        if (pass.length == 0) throw new GeneralSecurityException("empty");
        byte[] k = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(new PBEKeySpec(pass, java.util.Arrays.copyOf(f, 16), 200_000, 256)).getEncoded();
        Cipher x = Cipher.getInstance("AES/GCM/NoPadding");
        x.init(Cipher.DECRYPT_MODE, new SecretKeySpec(k, "AES"), new GCMParameterSpec(128, f, 16, 12));
        byte[] pk = x.doFinal(f, 28, f.length - 28);
        Vault.prefs(c, "Key").edit().putString("pk", Base64.getEncoder().encodeToString(pk)).commit();
    }
}
