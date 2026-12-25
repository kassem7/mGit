package com.kassem.owner;

import com.kassem.licence.LicenceCode;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.HashMap;
import java.util.Map;

/** جهاز صدر له تفعيل. */
final class Device {
    static final int ACTIVE = 1, SOON = 2, EXPIRED = 3, REVOKED = 4;
    static final int SOON_DAYS = 7;
    String id = "", name = "", phone = "", code = "";
    int issued, expiry; // أيام منذ 1970، و0 أبدي
    boolean revoked;
    long updated;

    int left() { return expiry - LicenceCode.day(System.currentTimeMillis()); }
    int state() { return revoked ? REVOKED : expiry == 0 ? ACTIVE : left() < 0 ? EXPIRED : left() <= SOON_DAYS ? SOON : ACTIVE; }
    static String date(int day) { return java.time.LocalDate.ofEpochDay(day).toString(); }
    String until() { return expiry == 0 ? "دائم" : "حتى " + date(expiry); }

    Map<String, Object> map() {
        Map<String, Object> m = new HashMap<>();
        m.put("name", name); m.put("phone", phone); m.put("code", code); m.put("issued", (long) issued); m.put("expiry", (long) expiry);
        m.put("revoked", revoked); m.put("updated", updated);
        return m;
    }

    static Device from(String id, Map<String, Object> m) {
        Device d = new Device();
        d.id = id; d.name = text(m, "name"); d.phone = text(m, "phone"); d.code = text(m, "code");
        d.issued = (int) num(m, "issued"); d.expiry = (int) num(m, "expiry"); d.updated = num(m, "updated");
        d.revoked = Boolean.TRUE.equals(m.get("revoked"));
        return d;
    }

    String json() { return new JSONObject(map()).toString(); }
    static Device from(String id, String json) throws JSONException {
        JSONObject j = new JSONObject(json);
        Map<String, Object> m = new HashMap<>();
        for (java.util.Iterator<String> i = j.keys(); i.hasNext(); ) { String k = i.next(); m.put(k, j.get(k)); }
        return from(id, m);
    }

    private static String text(Map<String, Object> m, String k) { Object v = m.get(k); return v == null ? "" : v.toString(); }
    private static long num(Map<String, Object> m, String k) { Object v = m.get(k); return v instanceof Number ? ((Number) v).longValue() : 0; }
}
