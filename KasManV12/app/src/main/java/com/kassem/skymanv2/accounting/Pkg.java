package com.kassem.skymanv2.accounting;

import static com.kassem.skymanv2.accounting.Tr.t;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** باقة. prevPrice يسمح بترحيل عمليات الموزع التي سجلها أوفلاين قبل وصول السعر الجديد إليه. */
public class Pkg {
    public static final long GB = 1024L * 1024L * 1024L;
    public String id = "", name = "", umProfile = "", hotspotProfile = "";
    public long bytes, price, prevPrice, days;
    public boolean active = true;

    public static Pkg from(String id, Map<String, Object> m) {
        Pkg p = new Pkg();
        p.id = id; p.name = Op.s(m, "name"); p.umProfile = Op.s(m, "umProfile"); p.hotspotProfile = Op.s(m, "hotspotProfile");
        p.bytes = Op.n(m, "bytes"); p.price = Op.n(m, "price"); p.prevPrice = Op.n(m, "prevPrice"); p.days = Op.n(m, "days");
        p.active = Boolean.TRUE.equals(m.get("active"));
        return p;
    }

    public Map<String, Object> map() {
        Map<String, Object> m = new HashMap<>();
        m.put("name", name); m.put("umProfile", umProfile); m.put("hotspotProfile", hotspotProfile); m.put("bytes", bytes);
        m.put("price", price); m.put("prevPrice", prevPrice); m.put("days", days); m.put("active", active);
        return m;
    }

    public String gb() {
        double g = bytes / (double) GB;
        return g == Math.rint(g) ? String.valueOf((long) g) : String.valueOf(g);
    }

    public String label() { return Tr.show(name) + " — " + Ledger.money(price); }

    public static List<Pkg> defaults() {
        long[][] d = {{2, 500}, {4, 1000}, {8, 2000}, {12, 3000}, {24, 6000}, {36, 9000}, {40, 10000}, {48, 12000}};
        List<Pkg> l = new ArrayList<>();
        for (long[] x : d) {
            Pkg p = new Pkg();
            p.id = "gb" + x[0]; p.name = x[0] + " جيجا"; // يُحفظ بالعربية ويُعرض لكل مستخدم بلغته
            p.bytes = x[0] * GB; p.price = p.prevPrice = x[1];
            l.add(p);
        }
        return l;
    }
}
