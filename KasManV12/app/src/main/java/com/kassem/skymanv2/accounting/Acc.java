package com.kassem.skymanv2.accounting;

import static com.kassem.skymanv2.accounting.Tr.t;

import java.util.HashMap;
import java.util.Map;

/** حساب مدير أو موزع أو عميل أو راوتر. */
public class Acc {
    public String id = "", name = "", username = "", role = "", network = "", svc = "hotspot", card = "", lastOp = "";
    /** للمدير: بريد استرجاع كلمة المرور ورقم دخوله. */
    public String recovery = "", recoveryUid = "";
    public long balance, creditLimit;
    /** لحساب الراوتر: رقم نسخة السكربت المثبتة عليه. */
    public long script;
    public boolean active = true;

    public static Acc from(String id, Map<String, Object> m) {
        Acc a = new Acc();
        a.id = id; a.name = Op.s(m, "name"); a.username = Op.s(m, "username"); a.role = Op.s(m, "role");
        a.network = Op.s(m, "network"); a.svc = Op.s(m, "svc"); a.card = Op.s(m, "card"); a.lastOp = Op.s(m, "lastOp");
        a.recovery = Op.s(m, "recovery"); a.recoveryUid = Op.s(m, "recoveryUid");
        a.balance = Op.n(m, "balance"); a.creditLimit = Op.n(m, "creditLimit"); a.script = Op.n(m, "script");
        a.active = Boolean.TRUE.equals(m.get("active"));
        return a;
    }

    /** كل الحقول ما عدا الرصيد، لأنه لا يتغير إلا مع عملية. */
    public Map<String, Object> profile() {
        Map<String, Object> m = new HashMap<>();
        m.put("name", name); m.put("username", username); m.put("role", role); m.put("network", network);
        m.put("svc", svc); m.put("card", card); m.put("creditLimit", creditLimit); m.put("active", active);
        return m;
    }

    public String roleText() {
        switch (role) {
            case Ledger.MANAGER: return t("مدير");
            case Ledger.DISTRIBUTOR: return t("موزع");
            case Ledger.ROUTER: return t("راوتر");
            default: return t("عميل");
        }
    }
}
