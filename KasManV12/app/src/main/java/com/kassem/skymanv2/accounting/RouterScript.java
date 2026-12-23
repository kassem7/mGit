package com.kassem.skymanv2.accounting;

/** يولد سكربت RouterOS يسحب طلبات العملاء من Firebase كل دقيقة وينفذها على الراوتر نفسه. */
public final class RouterScript {
    private RouterScript() {}

    static final String AUTH = "https://identitytoolkit.googleapis.com/v1/accounts:signInWithPassword\\?key=";
    static final String STORE = "https://firestore.googleapis.com/v1/";

    static String loginBody(String mail, String pass) {
        return "{\"email\":\"" + mail + "\",\"password\":\"" + pass + "\",\"returnSecureToken\":true}";
    }

    static String queryBody(String network) {
        return "{\"structuredQuery\":{\"from\":[{\"collectionId\":\"ops\"}],\"where\":{\"compositeFilter\":{\"op\":\"AND\",\"filters\":["
                + eq("byRole", Ledger.CLIENT) + "," + eq("network", ascii(network)) + "," + eq("status", Ledger.PENDING) + "]}},\"limit\":1}}";
    }

    /** أسماء الشبكات العربية تُكتب بصيغة \\u حتى لا يفسدها WinBox. */
    static String ascii(String s) {
        StringBuilder b = new StringBuilder();
        for (char c : s.toCharArray()) {
            if (c < 32 || c > 126 || c == '"' || c == '\\') b.append(String.format("\\u%04x", (int) c)); else b.append(c);
        }
        return b.toString();
    }

    private static String eq(String f, String v) {
        return "{\"fieldFilter\":{\"field\":{\"fieldPath\":\"" + f + "\"},\"op\":\"EQUAL\",\"value\":{\"stringValue\":\"" + v + "\"}}}";
    }

    /** DOC و STATE يستبدلهما السكربت. */
    static String commitBody() {
        return "{\"writes\":[{\"update\":{\"name\":\"DOC\",\"fields\":{\"status\":{\"stringValue\":\"STATE\"},\"executor\":{\"stringValue\":\"router\"}}},"
                + "\"updateMask\":{\"fieldPaths\":[\"status\",\"executor\"]},\"currentDocument\":{\"exists\":true}}]}";
    }

    private static String q(String s) { return s.replace("\\", "\\\\").replace("\"", "\\\"").replace("$", "\\$"); }

    static String build(String project, String key, String mail, String pass, String network, boolean v7) {
        String docs = STORE + "projects/" + project + "/databases/(default)/documents";
        String[] c = commitBody().split("DOC|STATE");
        String commit = "\"" + q(c[0]) + "\" . $doc . \"" + q(c[1]) + "\" . $state . \"" + q(c[2]) + "\"";
        String umFind = v7 ? "/user-manager user find name=" : "/tool user-manager user find username=";
        String umRun = v7
                ? "\":local old [/user-manager user-profile find user=\\\"$card\\\"]; /user-manager user-profile add user=\\\"$card\\\" profile=\\\"$prof\\\"; /user-manager user-profile remove \\$old\""
                : "\":local u [/tool user-manager user find username=\\\"$card\\\"]; :local cu [/tool user-manager user get \\$u customer]; "
                + "/tool user-manager user create-and-activate-profile \\$u customer=\\$cu profile=\\\"$prof\\\"; /tool user-manager user reset-counters \\$u\"";
        return "# KasMan: تنفيذ تعبئة العملاء من الراوتر\n"
                + "# WinBox: System > Scripts > اسم السكربت kasman-refill ، الصق كل ما يلي\n"
                + "# ثم شغّل هذا السطر مرة واحدة في Terminal:\n"
                + "# /system scheduler add name=kasman-refill interval=1m on-event=\"/system script run kasman-refill\"\n\n"
                + ":if ([:len [/system script job find script=\"kasman-refill\"]] > 1) do={ :error \"busy\" }\n"
                + ":local post do={\n"
                + "  :local h \"Content-Type: application/json\"\n"
                + "  :if ([:len $token] > 0) do={ :set h ($h . \",Authorization: Bearer \" . $token) }\n"
                + "  :local r [/tool fetch url=$url mode=https http-method=post http-header-field=$h http-data=$body output=user as-value]\n"
                + "  :return ($r->\"data\")\n"
                + "}\n"
                + ":local val do={\n"
                + "  :local a [:find $json (\"\\\"\" . $key . \"\\\":\")]\n"
                + "  :if ([:typeof $a] = \"nil\") do={ :return \"\" }\n"
                + "  :set a ($a + [:len $key] + 3)\n"
                + "  :if ($wrapped = \"yes\") do={ :set a ([:find $json \"Value\\\":\" $a] + 7) }\n"
                + "  :set a ([:find $json \"\\\"\" $a] + 1)\n"
                + "  :return [:pick $json $a [:find $json \"\\\"\" $a]]\n"
                + "}\n"
                + ":local json [$post url=\"" + AUTH + key + "\" body=\"" + q(loginBody(mail, pass)) + "\"]\n"
                + ":local tk [$val json=$json key=\"idToken\"]\n"
                + ":set json [$post token=$tk url=\"" + docs + ":runQuery\" body=\"" + q(queryBody(network)) + "\"]\n"
                + ":if ([:typeof [:find $json \"\\\"fields\\\"\"]] = \"nil\") do={ :error \"no orders\" }\n"
                + ":local doc [$val json=$json key=\"name\"]\n"
                + ":local card [$val json=$json key=\"card\" wrapped=\"yes\"]\n"
                + ":local svc [$val json=$json key=\"svc\" wrapped=\"yes\"]\n"
                + ":local prof [$val json=$json key=\"umProfile\" wrapped=\"yes\"]\n"
                + ":local size [:tonum [$val json=$json key=\"bytes\" wrapped=\"yes\"]]\n"
                + ":local days [:tonum [$val json=$json key=\"days\" wrapped=\"yes\"]]\n"
                + ":local there 0\n"
                + ":if ($svc = \"um\") do={\n"
                + "  :local f [:parse \":return [:len [" + umFind + "\\\"$card\\\"]]\"]\n"
                + "  :set there [$f]\n"
                + "} else={ :set there [:len [/ip hotspot user find name=$card]] }\n"
                + ":local state \"done\"\n"
                + ":if ($there = 0) do={ :set state \"error\" }\n"
                + "# نحجز الطلب أولاً حتى لا ينفذه جهاز المدير أيضاً\n"
                + ":set json [$post token=$tk url=\"" + docs + ":commit\" body=(" + commit + ")]\n"
                + ":if ($there = 0) do={ :error (\"kasman: no card \" . $card) }\n"
                + ":do {\n"
                + "  :if ($svc = \"um\") do={\n"
                + "    :local f [:parse " + umRun + "]\n"
                + "    $f\n"
                + "  } else={\n"
                + "    :local u [/ip hotspot user find name=$card]\n"
                + "    :local left ([:tonum [/ip hotspot user get $u limit-bytes-total]] - [/ip hotspot user get $u bytes-in] - [/ip hotspot user get $u bytes-out])\n"
                + "    :if (!($left > 0)) do={ :set left 0 }\n"
                + "    /ip hotspot user set $u limit-bytes-total=($left + $size)\n"
                + "    :if ($days > 0) do={ /ip hotspot user set $u limit-uptime=($days . \"d\") }\n"
                + "    /ip hotspot user reset-counters $u\n"
                + "    /ip hotspot active remove [find user=$card]\n"
                + "  }\n"
                + "  :log info (\"kasman: refilled \" . $card)\n"
                + "} on-error={\n"
                + "  :set state \"error\"\n"
                + "  :log error (\"kasman: refill failed \" . $card)\n"
                + "  $post token=$tk url=\"" + docs + ":commit\" body=(" + commit + ")\n"
                + "}\n";
    }
}
