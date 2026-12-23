package com.kassem.skymanv2.accounting;

/** يولد سكربت RouterOS يسحب طلبات العملاء من Firebase كل نصف دقيقة وينفذها على الراوتر نفسه. */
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

    /** متغير على الراوتر يكتب فيه السكربت نتيجة آخر تشغيل، ليقرأها التطبيق. */
    static final String STATUS = "kasmanStatus";
    /** أقصى عدد طلبات في التشغيل الواحد. */
    private static final int BATCH = 20;

    static String build(String project, String key, String mail, String pass, String network, boolean v7) {
        return build(AUTH, STORE, "https", project, key, mail, pass, network, v7);
    }

    static String build(String auth, String store, String mode, String project, String key, String mail, String pass, String network, boolean v7) {
        String docs = store + "projects/" + project + "/databases/(default)/documents";
        String[] c = commitBody().split("DOC|STATE");
        String commit = "\"" + q(c[0]) + "\" . $doc . \"" + q(c[1]) + "\" . $state . \"" + q(c[2]) + "\"";
        String umFind = v7 ? "/user-manager user find name=" : "/tool user-manager user find username=";
        String umRun = v7
                ? "\":local old [/user-manager user-profile find user=\\\"$card\\\"]; /user-manager user-profile add user=\\\"$card\\\" profile=\\\"$prof\\\"; /user-manager user-profile remove \\$old\""
                : "\":local u [/tool user-manager user find username=\\\"$card\\\"]; :local cu [/tool user-manager user get \\$u customer]; "
                + "/tool user-manager user create-and-activate-profile \\$u customer=\\$cu profile=\\\"$prof\\\"; /tool user-manager user reset-counters \\$u\"";
        return "# KasMan customer refills. Installed and updated by the app, do not edit.\n"
                + ":global " + STATUS + "\n"
                + ":if ([:len [/system script job find script=\"" + RouterSetup.NAME + "\"]] > 1) do={ :error \"busy\" }\n"
                + ":local post do={\n"
                + "  :local h \"Content-Type: application/json\"\n"
                + "  :if ([:len $token] > 0) do={ :set h ($h . \",Authorization: Bearer \" . $token) }\n"
                + "  :local r [/tool fetch url=$url mode=" + mode + " http-method=post http-header-field=$h http-data=$body output=user as-value]\n"
                + "  :return ($r->\"data\")\n"
                + "}\n"
                + ":local val do={\n"
                + "  :local a [:find $json (\"\\\"\" . $key . \"\\\":\")]\n"
                + "  :if ([:typeof $a] = \"nil\") do={ :return \"\" }\n"
                // :find في RouterOS يبدأ بعد الموضع المعطى لا منه، لذلك نطرح واحداً
                + "  :set a ($a + [:len $key] + 2)\n"
                + "  :if ($wrapped = \"yes\") do={ :set a ([:find $json \"Value\\\":\" $a] + 6) }\n"
                + "  :set a [:find $json \"\\\"\" $a]\n"
                + "  :return [:pick $json ($a + 1) [:find $json \"\\\"\" $a]]\n"
                + "}\n"
                + ":local step \"login\"\n"
                + ":local n 0\n"
                + ":do {\n"
                // RouterOS يرفض ? و { داخل وسيط دالة، لذلك نمرر العناوين والأجسام في متغيرات
                + "  :local u \"" + auth + key + "\"\n"
                + "  :local b \"" + q(loginBody(mail, pass)) + "\"\n"
                + "  :local ask \"" + q(queryBody(network)) + "\"\n"
                + "  :local json [$post url=$u body=$b]\n"
                + "  :local tk [$val json=$json key=\"idToken\"]\n"
                + "  :local more true\n"
                + "  :while ($more && $n < " + BATCH + ") do={\n"
                + "    :set step \"query\"\n"
                + "    :set u \"" + docs + ":runQuery\"\n"
                + "    :set json [$post token=$tk url=$u body=$ask]\n"
                + "    :if ([:typeof [:find $json \"\\\"fields\\\"\"]] = \"nil\") do={ :set more false } else={\n"
                + "      :set n ($n + 1)\n"
                + "      :local doc [$val json=$json key=\"name\"]\n"
                + "      :local card [$val json=$json key=\"card\" wrapped=\"yes\"]\n"
                + "      :local svc [$val json=$json key=\"svc\" wrapped=\"yes\"]\n"
                + "      :local prof [$val json=$json key=\"umProfile\" wrapped=\"yes\"]\n"
                + "      :local size [:tonum [$val json=$json key=\"bytes\" wrapped=\"yes\"]]\n"
                + "      :local days [:tonum [$val json=$json key=\"days\" wrapped=\"yes\"]]\n"
                + "      :local there 0\n"
                + "      :if ($svc = \"um\") do={\n"
                + "        :local f [:parse \":return [:len [" + umFind + "\\\"$card\\\"]]\"]\n"
                + "        :set there [$f]\n"
                + "      } else={ :set there [:len [/ip hotspot user find name=$card]] }\n"
                + "      :local state \"done\"\n"
                + "      :if ($there = 0) do={ :set state \"error\" }\n"
                + "      # claim the order first so the manager phone cannot run it too\n"
                + "      :set step \"claim\"\n"
                + "      :set u \"" + docs + ":commit\"\n"
                + "      :set b (" + commit + ")\n"
                + "      :set json [$post token=$tk url=$u body=$b]\n"
                + "      :if ($there = 0) do={ :log error (\"kasman: no card \" . $card) } else={\n"
                + "        :do {\n"
                + "          :if ($svc = \"um\") do={\n"
                + "            :local f [:parse " + umRun + "]\n"
                + "            $f\n"
                + "          } else={\n"
                + "            :local id [/ip hotspot user find name=$card]\n"
                + "            :local left ([:tonum [/ip hotspot user get $id limit-bytes-total]] - [/ip hotspot user get $id bytes-in] - [/ip hotspot user get $id bytes-out])\n"
                + "            :if (!($left > 0)) do={ :set left 0 }\n"
                + "            /ip hotspot user set $id limit-bytes-total=($left + $size)\n"
                + "            :if ($days > 0) do={ /ip hotspot user set $id limit-uptime=($days . \"d\") }\n"
                + "            /ip hotspot user reset-counters $id\n"
                + "            /ip hotspot active remove [find user=$card]\n"
                + "          }\n"
                + "          :log info (\"kasman: refilled \" . $card)\n"
                + "        } on-error={\n"
                + "          :set state \"error\"\n"
                + "          :log error (\"kasman: refill failed \" . $card)\n"
                + "          :set b (" + commit + ")\n"
                + "          :set json [$post token=$tk url=$u body=$b]\n"
                + "        }\n"
                + "      }\n"
                + "    }\n"
                + "  }\n"
                + "  :set " + STATUS + " (\"ok \" . $n)\n"
                + "} on-error={ :set " + STATUS + " (\"error \" . $step) }\n";
    }
}
