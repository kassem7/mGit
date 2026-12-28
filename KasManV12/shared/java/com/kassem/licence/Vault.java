package com.kassem.licence;

import static com.kassem.skymanv2.accounting.Tr.t;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import android.util.Log;

import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/**
 * تخزين مشفّر بمفتاح داخل مخزن مفاتيح أندرويد، لا يخرج من الجهاز.
 * يُستعمل لكلمات مرور الراوتر وحالة التفعيل. القيم نصوص فقط، والأسماء غير مشفرة.
 */
public final class Vault implements SharedPreferences {
    private static final String ALIAS = "kasman.vault", MARK = "v1:";
    private static SecretKey key;
    private final SharedPreferences p;
    private final String name;

    private Vault(SharedPreferences p, String name) { this.p = p; this.name = name; }

    public static SharedPreferences prefs(Context c, String name) { return new Vault(c.getSharedPreferences(name, Context.MODE_PRIVATE), name); }

    private static synchronized SecretKey key() throws Exception {
        if (key != null) return key;
        KeyStore ks = KeyStore.getInstance("AndroidKeyStore");
        ks.load(null);
        key = (SecretKey) ks.getKey(ALIAS, null);
        if (key == null) {
            KeyGenerator g = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
            g.init(new KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256).build());
            key = g.generateKey();
        }
        return key;
    }

    /** اسم الحقل داخل التشفير، فلا يمكن نقل قيمة من حقل إلى آخر. */
    private byte[] bind(String field) { return (name + "/" + field).getBytes(StandardCharsets.UTF_8); }

    private String seal(String field, String v) {
        if (v == null) return null;
        try {
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.ENCRYPT_MODE, key());
            c.updateAAD(bind(field));
            byte[] ct = c.doFinal(v.getBytes(StandardCharsets.UTF_8)), iv = c.getIV(), out = new byte[12 + ct.length];
            System.arraycopy(iv, 0, out, 0, 12);
            System.arraycopy(ct, 0, out, 12, ct.length);
            return MARK + Base64.encodeToString(out, Base64.NO_WRAP);
        } catch (Exception e) {
            // جهاز مخزن مفاتيحه معطّل: يبقى التخزين الخاص بالتطبيق بدل توقف التطبيق
            Log.w("Vault", t("التشفير غير متاح"), e);
            return v;
        }
    }

    private String open(String field, String v) {
        if (v == null || !v.startsWith(MARK)) return v;
        try {
            byte[] b = Base64.decode(v.substring(MARK.length()), Base64.NO_WRAP);
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.DECRYPT_MODE, key(), new GCMParameterSpec(128, b, 0, 12));
            c.updateAAD(bind(field));
            return new String(c.doFinal(b, 12, b.length - 12), StandardCharsets.UTF_8);
        } catch (Exception e) { Log.w("Vault", t("قيمة لا تُفتح"), e); return null; }
    }

    @Override public Map<String, ?> getAll() {
        Map<String, String> m = new HashMap<>();
        for (Map.Entry<String, ?> e : p.getAll().entrySet()) {
            String v = e.getValue() instanceof String ? open(e.getKey(), (String) e.getValue()) : null;
            if (v != null) m.put(e.getKey(), v);
        }
        return m;
    }
    @Override public String getString(String k, String d) { String v = open(k, p.getString(k, null)); return v == null ? d : v; }
    @Override public Set<String> getStringSet(String k, Set<String> d) { throw new UnsupportedOperationException(); }
    @Override public int getInt(String k, int d) { return (int) getLong(k, d); }
    @Override public long getLong(String k, long d) { try { return Long.parseLong(getString(k, "")); } catch (NumberFormatException e) { return d; } }
    @Override public float getFloat(String k, float d) { throw new UnsupportedOperationException(); }
    @Override public boolean getBoolean(String k, boolean d) { return Boolean.parseBoolean(getString(k, "" + d)); }
    @Override public boolean contains(String k) { return p.contains(k); }
    @Override public void registerOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener l) { p.registerOnSharedPreferenceChangeListener(l); }
    @Override public void unregisterOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener l) { p.unregisterOnSharedPreferenceChangeListener(l); }

    @Override public Editor edit() {
        Editor e = p.edit();
        return new Editor() {
            @Override public Editor putString(String k, String v) { e.putString(k, seal(k, v)); return this; }
            @Override public Editor putStringSet(String k, Set<String> v) { throw new UnsupportedOperationException(); }
            @Override public Editor putInt(String k, int v) { return putString(k, "" + v); }
            @Override public Editor putLong(String k, long v) { return putString(k, "" + v); }
            @Override public Editor putFloat(String k, float v) { throw new UnsupportedOperationException(); }
            @Override public Editor putBoolean(String k, boolean v) { return putString(k, "" + v); }
            @Override public Editor remove(String k) { e.remove(k); return this; }
            @Override public Editor clear() { e.clear(); return this; }
            @Override public boolean commit() { return e.commit(); }
            @Override public void apply() { e.apply(); }
        };
    }
}
