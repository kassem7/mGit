package com.kassem.skymanv2.accounting;

/** يولد سكربت RouterOS يسحب طلبات العملاء من Firebase كل بضع ثوانٍ وينفذها على الراوتر نفسه. */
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

    /** طلبات الاستعلام عن الكروت. */
    static String askBody(String network) {
        return "{\"structuredQuery\":{\"from\":[{\"collectionId\":\"cards\"}],\"where\":{\"compositeFilter\":{\"op\":\"AND\",\"filters\":["
                + eq("network", ascii(network)) + "," + eq("status", "ask") + "]}},\"limit\":1}}";
    }

    /** DOC و DATA يستبدلهما السكربت. */
    static String infoBody() {
        return "{\"writes\":[{\"update\":{\"name\":\"DOC\",\"fields\":{\"status\":{\"stringValue\":\"ok\"},\"data\":{\"stringValue\":\"DATA\"}}},"
                + "\"updateMask\":{\"fieldPaths\":[\"status\",\"data\"]},\"updateTransforms\":[{\"fieldPath\":\"at\",\"setToServerValue\":\"REQUEST_TIME\"}],\"currentDocument\":{\"exists\":true}}]}";
    }

    /** يعيد تفاصيل كرت يوزر منجر من الإصدار 7. يحسب الجلسات منذ بدء الباقة الحالية فقط، كما يفعل اليوزر منجر نفسه. */
    private static final String UM7 = ":local u [/user-manager user find name=$card]\n" +
            ":if ([:len $u] = 0) do={ :return \"\" }\n" +
            ":local a \"\"\n" +
            ":foreach x in=[/user-manager user-profile find user=$card] do={ :if (([:len $a] = 0) || ([/user-manager user-profile get $x state] = \"running-active\")) do={ :set a $x } }\n" +
            ":local p \"\"\n" +
            ":local lim 0\n" +
            ":local lt 0s\n" +
            ":local all 1\n" +
            ":local since 0s\n" +
            ":if ([:len $a] > 0) do={\n" +
            ":set p [/user-manager user-profile get $a profile]\n" +
            ":foreach l in=[/user-manager profile-limitation find profile=$p] do={ :local k [/user-manager limitation find name=[/user-manager profile-limitation get $l limitation]]; :set lim [/user-manager limitation get $k transfer-limit]; :set lt [/user-manager limitation get $k uptime-limit] }\n" +
            ":do { :set since ([:totime [/user-manager user-profile get $a end-time]] - [/user-manager profile get [find name=$p] validity]); :if ([:typeof $since] = \"time\") do={ :set all 0 } } on-error={}\n" +
            "}\n" +
            // باقة بلا مدة: وقت التعبئة مكتوب آخر الملاحظة، انظر RouterOps.mark
            ":if ($all = 1) do={ :do { :local cm [/user-manager user get $u comment]; :local n [:len $cm]; :local m [:totime [:pick $cm ($n - 20) ($n - 1)]]; :if (([:pick $cm ($n - 21)] = \"[\") && ([:typeof $m] = \"time\")) do={ :set since $m; :set all 0 } } on-error={} }\n" +
            ":local dn 0\n" +
            ":local up 0\n" +
            ":local t 0s\n" +
            ":foreach s in=[/user-manager session find user=$card] do={\n" +
            ":local ok true\n" +
            ":if ($all = 0) do={ :set ok ([:totime [/user-manager session get $s started]] >= $since) }\n" +
            ":if ($ok) do={ :set dn ($dn + [/user-manager session get $s download]); :set up ($up + [/user-manager session get $s upload]); :set t ($t + [/user-manager session get $s uptime]) } }\n" +
            ":return ([/user-manager user get $u disabled] . \"|\" . $lim . \"|\" . $dn . \"|\" . $up . \"|\" . $t . \"|\" . $lt . \"|\" . $all . \"|\" . $p)";
    /** يعبئ كرت الإصدار 7 ثم يكتب وقت التعبئة آخر ملاحظته بنفس صيغة RouterOps.mark، دون تغيير بقيتها. */
    private static final String REFILL7 = ":local d ([/system clock get date] . \" \" . [/system clock get time])\n" +
            ":local old [/user-manager user-profile find user=\"CARD\"]\n" +
            "/user-manager user-profile add user=\"CARD\" profile=\"PROF\"\n" +
            "/user-manager user-profile remove $old\n" +
            ":if ([:pick $d 4] = \"-\") do={ :do {\n" +
            ":local u [/user-manager user find name=\"CARD\"]\n" +
            ":local cm \"\"\n" +
            ":do { :set cm [:tostr [/user-manager user get $u comment]] } on-error={}\n" +
            ":local p ([:len $cm] - 21)\n" +
            ":if ($p >= 0) do={ :if ([:pick $cm $p] = \"[\") do={ :if ($p > 0) do={ :set p ($p - 1) }; :set cm [:pick $cm 0 $p] } }\n" +
            ":if ([:len $cm] > 0) do={ :set cm ($cm . \" \") }\n" +
            "/user-manager user set $u comment=($cm . \"[\" . $d . \"]\")\n" +
            "} on-error={} }";
    private static final String UM6 = ":local u [/tool user-manager user find username=$card]\n" +
            ":if ([:len $u] = 0) do={ :return \"\" }\n" +
            ":local g do={ :local r 0; :do { :set r [/tool user-manager user get $u $k] } on-error={}; :if ([:len $r] = 0) do={ :set r 0 }; :return $r }\n" +
            ":local p [$g u=$u k=\"actual-profile\"]\n" +
            ":local lim 0\n" +
            ":local lt 0s\n" +
            ":foreach l in=[/tool user-manager profile profile-limitation find profile=$p] do={ :local k [/tool user-manager profile limitation find name=[/tool user-manager profile profile-limitation get $l limitation]]; :set lim [/tool user-manager profile limitation get $k transfer-limit]; :set lt [/tool user-manager profile limitation get $k uptime-limit] }\n" +
            ":return ([/tool user-manager user get $u disabled] . \"|\" . $lim . \"|\" . [$g u=$u k=\"download-used\"] . \"|\" . [$g u=$u k=\"upload-used\"] . \"|\" . [$g u=$u k=\"uptime-used\"] . \"|\" . $lt . \"|0|\" . $p)";

    private static String q(String s) { return s.replace("\\", "\\\\").replace("\"", "\\\"").replace("$", "\\$").replace("\n", "\\n"); }

    /** متغير على الراوتر يكتب فيه السكربت نتيجة آخر تشغيل، ليقرأها التطبيق. */
    static final String STATUS = "kasmanStatus";
    /** يُزاد مع كل تغيير في السكربت، فيعرض تطبيق المدير تحديثه على الراوترات القديمة. */
    static final int VERSION = 4;
    /** رمز الدخول محفوظ في الراوتر 50 دقيقة، فلا يسجل الدخول من جديد في كل مرة. */
    static final String[] GLOBALS = {STATUS, "kasmanToken", "kasmanSince"};
    /** أقصى عدد طلبات في التشغيل الواحد. */
    private static final int BATCH = 20;

    static String build(String project, String key, String mail, String pass, String network, boolean v7) {
        return build(AUTH, STORE, "https", project, key, mail, pass, network, v7);
    }

    static String build(String auth, String store, String mode, String project, String key, String mail, String pass, String network, boolean v7) {
        String docs = store + "projects/" + project + "/databases/(default)/documents";
        String[] c = commitBody().split("DOC|STATE");
        String commit = "\"" + q(c[0]) + "\" . $doc . \"" + q(c[1]) + "\" . $state . \"" + q(c[2]) + "\"";
        String[] f = infoBody().split("DOC|DATA");
        String info = "\"" + q(f[0]) + "\" . $doc . \"" + q(f[1]) + "\" . $data . \"" + q(f[2]) + "\"";
        String umFind = v7 ? "/user-manager user find name=" : "/tool user-manager user find username=";
        String umRun = v7
                ? "\"" + q(REFILL7).replace("CARD", "$card").replace("PROF", "$prof") + "\""
                : "\":local u [/tool user-manager user find username=\\\"$card\\\"]; :local cu [/tool user-manager user get \\$u customer]; "
                + "/tool user-manager user create-and-activate-profile \\$u customer=\\$cu profile=\\\"$prof\\\"; /tool user-manager user reset-counters \\$u\"";
        return "# KasMan customer refills. Installed and updated by the app, do not edit.\n"
                + ":global " + STATUS + "\n"
                + ":global kasmanToken\n"
                + ":global kasmanSince\n"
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
                + "  :local json \"\"\n"
                + "  :local tk \"\"\n"
                + "  :local now [/system resource get uptime]\n"
                + "  :if (([:len $kasmanToken] > 0) && ([:typeof $kasmanSince] = \"time\")) do={ :if (($now - $kasmanSince) < 50m) do={ :set tk $kasmanToken } }\n"
                + "  :if ([:len $tk] = 0) do={\n"
                + "    :set json [$post url=$u body=$b]\n"
                + "    :set tk [$val json=$json key=\"idToken\"]\n"
                + "    :set kasmanToken $tk\n"
                + "    :set kasmanSince $now\n"
                + "  }\n"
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
                // الاستعلامات بعد التعبئة، حتى يرى العميل رصيده الجديد
                + "  :set step \"info\"\n"
                + "  :set ask \"" + q(askBody(network)) + "\"\n"
                + "  :set more true\n"
                + "  :local i 0\n"
                + "  :while ($more && $i < " + BATCH + ") do={\n"
                + "    :set u \"" + docs + ":runQuery\"\n"
                + "    :set json [$post token=$tk url=$u body=$ask]\n"
                + "    :if ([:typeof [:find $json \"\\\"fields\\\"\"]] = \"nil\") do={ :set more false } else={\n"
                + "      :set i ($i + 1)\n"
                + "      :local doc [$val json=$json key=\"name\"]\n"
                + "      :local card [$val json=$json key=\"card\" wrapped=\"yes\"]\n"
                + "      :local svc [$val json=$json key=\"svc\" wrapped=\"yes\"]\n"
                + "      :local r \"\"\n"
                + "      :do {\n"
                + "        :if ($svc = \"um\") do={\n"
                + "          :local f [:parse \"" + q(v7 ? UM7 : UM6) + "\"]\n"
                + "          :set r [$f card=$card]\n"
                + "        } else={\n"
                + "          :local id [/ip hotspot user find name=$card]\n"
                + "          :if ([:len $id] > 0) do={\n"
                + "            :set r ([/ip hotspot user get $id disabled] . \"|\" . [:tonum [/ip hotspot user get $id limit-bytes-total]] . \"|\" . [/ip hotspot user get $id bytes-out] . \"|\" . [/ip hotspot user get $id bytes-in] . \"|\" . [/ip hotspot user get $id uptime] . \"|\" . [/ip hotspot user get $id limit-uptime] . \"|0|\" . [/ip hotspot user get $id profile])\n"
                + "          }\n"
                + "        }\n"
                + "      } on-error={ :log warning (\"kasman: cannot read card \" . $card) }\n"
                + "      :local data \"" + CardInfo.NONE + "\"\n"
                + "      :if ([:len $r] > 0) do={ :set data ($svc . \"|\" . $card . \"|\" . $r) }\n"
                + "      :set u \"" + docs + ":commit\"\n"
                + "      :do {\n"
                + "        :set b (" + info + ")\n"
                + "        :set json [$post token=$tk url=$u body=$b]\n"
                + "      } on-error={\n"
                + "        # a profile name that is not valid text must not block the answer\n"
                + "        :local cut 0\n"
                + "        :for x from=0 to=([:len $data] - 1) do={ :if ([:pick $data $x] = \"|\") do={ :set cut ($x + 1) } }\n"
                + "        :set data [:pick $data 0 $cut]\n"
                + "        :set b (" + info + ")\n"
                + "        :set json [$post token=$tk url=$u body=$b]\n"
                + "      }\n"
                + "    }\n"
                + "  }\n"
                + "  :set " + STATUS + " (\"ok \" . $n)\n"
                + "} on-error={ :set kasmanToken \"\"; :set " + STATUS + " (\"error \" . $step) }\n";
    }
}
