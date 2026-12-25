package com.kassem.licence;

import java.math.BigInteger;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.MessageDigest;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.SecureRandom;
import java.security.Signature;
import java.security.spec.X509EncodedKeySpec;
import java.util.Arrays;
import java.util.Base64;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * كود التفعيل: بيانات (الجهاز وتاريخ الانتهاء) موقّعة بمفتاح خاص عند المالك وحده.
 * التطبيقات تحمل المفتاح العام فقط، وهو يتحقق من الكود ولا يستطيع إنشاءه.
 * كود الجهاز: 13 حرفاً من بصمته، ثم حرفا تدقيق يكشفان خطأ الكتابة.
 */
public final class LicenceCode {
    static final String PUBLIC_KEY = "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEFkqpRmOzlOoA8AMPguS0dYqRXMIj/gaYxzjqIyCG0DMPoDhNTLgCIxHLBXz3q5GHfGx/10pdrJ+n+Y8hKkqGtw==";

    private static final String ABC = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567";
    private static final int VERSION = 1, BODY = 16, SIG = 64;
    private static final Pattern CODE = Pattern.compile("KM[A-Z2-7]{128}");
    private static final Pattern DEVICE = Pattern.compile("(?<![A-Z0-9])[A-Z2-7]{5}-?[A-Z2-7]{5}-?[A-Z2-7]{5}(?![A-Z0-9])");
    private static final long DAY = 86_400_000L;

    /** أيام منذ 1970. expiry = 0 يعني أبدي، واليوم المذكور آخر يوم صالح. */
    public final int issued, expiry;
    public final String serial, text;

    private LicenceCode(int issued, int expiry, String serial, String text) {
        this.issued = issued; this.expiry = expiry; this.serial = serial; this.text = text;
    }

    public boolean forever() { return expiry == 0; }
    public static int day(long ms) { return (int) Math.floorDiv(ms, DAY); }
    public long expiresAt() { return forever() ? Long.MAX_VALUE : (expiry + 1L) * DAY; }

    // ---- كود الجهاز ----

    public static String device(String androidId) {
        try {
            byte[] h = MessageDigest.getInstance("SHA-256").digest(("KasMan/" + androidId).getBytes(StandardCharsets.UTF_8));
            String s = encode(Arrays.copyOf(h, 8));
            return s + check(s);
        } catch (GeneralSecurityException e) { throw new IllegalStateException(e); }
    }

    private static String check(String s) {
        int a = 7;
        for (char c : s.toCharArray()) a = (a * 37 + ABC.indexOf(c)) % 1021;
        return "" + ABC.charAt(a >> 5) + ABC.charAt(a & 31);
    }

    public static String pretty(String device) { return device.substring(0, 5) + "-" + device.substring(5, 10) + "-" + device.substring(10); }

    /** يستخرج كود جهاز صحيحاً من أي رسالة، أو null. */
    public static String findDevice(String message) {
        if (message == null) return null;
        Matcher m = DEVICE.matcher(message.toUpperCase(Locale.ROOT));
        for (int at = 0; m.find(at); at = m.start() + 1) {
            String d = m.group().replace("-", "");
            // آخر حرف من الثلاثة عشر يحمل 4 بتات فقط، فنرفض ما لا يعود إلى نفسه
            if (d.endsWith(check(d.substring(0, 13))) && encode(Arrays.copyOf(decode(d.substring(0, 13)), 8)).equals(d.substring(0, 13))) return d;
        }
        return null;
    }

    // ---- كود التفعيل ----

    public static String issue(PrivateKey key, String device, int issued, int expiry) throws GeneralSecurityException {
        byte[] serial = new byte[3];
        new SecureRandom().nextBytes(serial);
        byte[] body = ByteBuffer.allocate(BODY).put((byte) VERSION).putShort((short) issued).putShort((short) expiry)
                .put(decode(device.substring(0, 13)), 0, 8).put(serial).array();
        Signature s = Signature.getInstance("SHA256withECDSA");
        s.initSign(key);
        s.update(body);
        return "KM" + encode(ByteBuffer.allocate(BODY + SIG).put(body).put(raw(s.sign())).array());
    }

    /** يجد كود تفعيل صحيحاً لهذا الجهاز داخل أي رسالة. null إن لم يوجد أو كان مزوّراً أو لجهاز آخر. */
    public static LicenceCode find(String message, String device) { return find(message, device, publicKey()); }

    static LicenceCode find(String message, String device, PublicKey key) {
        if (message == null) return null;
        Matcher m = CODE.matcher(message.toUpperCase(Locale.ROOT).replaceAll("\\s+", ""));
        for (int at = 0; m.find(at); at = m.start() + 1) {
            byte[] b = decode(m.group().substring(2));
            ByteBuffer r = ByteBuffer.wrap(b);
            if (r.get() != VERSION) continue;
            int issued = r.getShort() & 0xFFFF, expiry = r.getShort() & 0xFFFF;
            byte[] dev = new byte[8], serial = new byte[3];
            r.get(dev).get(serial);
            if (!encode(dev).equals(device.substring(0, 13))) continue;
            try {
                Signature s = Signature.getInstance("SHA256withECDSA");
                s.initVerify(key);
                s.update(b, 0, BODY);
                if (s.verify(der(Arrays.copyOfRange(b, BODY, BODY + SIG)))) return new LicenceCode(issued, expiry, encode(serial), m.group());
            } catch (GeneralSecurityException ignored) {}
        }
        return null;
    }

    /** الرسالة فيها شيء يشبه الكود، لنميّز "كود لجهاز آخر" عن "لا يوجد كود". */
    public static boolean looksLike(String message) {
        return message != null && CODE.matcher(message.toUpperCase(Locale.ROOT).replaceAll("\\s+", "")).find();
    }

    private static PublicKey publicKey() {
        try { return KeyFactory.getInstance("EC").generatePublic(new X509EncodedKeySpec(Base64.getDecoder().decode(PUBLIC_KEY))); }
        catch (GeneralSecurityException e) { throw new IllegalStateException(e); }
    }

    // ---- تحويلات ----

    static String encode(byte[] b) {
        StringBuilder s = new StringBuilder();
        int acc = 0, bits = 0;
        for (byte x : b) {
            acc = acc << 8 | x & 0xFF;
            bits += 8;
            while (bits >= 5) { bits -= 5; s.append(ABC.charAt(acc >> bits & 31)); }
            acc &= (1 << bits) - 1;
        }
        if (bits > 0) s.append(ABC.charAt(acc << 5 - bits & 31));
        return s.toString();
    }

    static byte[] decode(String s) {
        byte[] out = new byte[s.length() * 5 / 8];
        int acc = 0, bits = 0, n = 0;
        for (char c : s.toCharArray()) {
            acc = acc << 5 | ABC.indexOf(c);
            bits += 5;
            if (bits >= 8) { bits -= 8; out[n++] = (byte) (acc >> bits); acc &= (1 << bits) - 1; }
        }
        return out;
    }

    /** توقيع جافا بصيغة DER متغيرة الطول، ونحن نحفظه 64 بايتاً ثابتة. */
    private static byte[] raw(byte[] der) {
        byte[] out = new byte[SIG];
        int at = 2;
        for (int k = 0; k < 2; k++) {
            int len = der[at + 1];
            byte[] v = new BigInteger(1, Arrays.copyOfRange(der, at + 2, at + 2 + len)).toByteArray();
            int from = Math.max(0, v.length - 32), n = v.length - from;
            System.arraycopy(v, from, out, 32 * k + 32 - n, n);
            at += 2 + len;
        }
        return out;
    }

    private static byte[] der(byte[] raw) {
        byte[] r = new BigInteger(1, Arrays.copyOf(raw, 32)).toByteArray(), s = new BigInteger(1, Arrays.copyOfRange(raw, 32, 64)).toByteArray();
        return ByteBuffer.allocate(6 + r.length + s.length).put((byte) 0x30).put((byte) (4 + r.length + s.length))
                .put((byte) 2).put((byte) r.length).put(r).put((byte) 2).put((byte) s.length).put(s).array();
    }
}
