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
            if (c < 32 || c > 126 || c == '"' || c == '\\') b.append(String.format(java.util.Locale.ROOT, "\\u%04x", (int) c)); else b.append(c);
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
            ":local cm \"\"\n" +
            ":do { :set cm [:tostr [/user-manager user get $u comment]] } on-error={}\n" +
            ":local mk 0s\n" +
            ":local mb 0\n" +
            ":local mt 0s\n" +
            ":local has 0\n" +
            ":local base \"\"\n" +
            ":local i [:find $cm \"[20\"]\n" +
            ":if ([:typeof $i] = \"num\") do={ :do {\n" +
            ":local m [:totime [:pick $cm ($i + 1) ($i + 20)]]\n" +
            ":if ([:typeof $m] = \"time\") do={\n" +
            ":set mk $m\n" +
            ":set has 1\n" +
            ":local z [:find $cm \"]\" $i]\n" +
            ":local s ($i + 20)\n" +
            ":local e [:find $cm \"MB\" $i]\n" +
            ":if ([:typeof $e] = \"num\") do={ :set mb ([:tonum [:pick $cm ($s + 2) $e]] * 1048576); :set s ($e + 2) }\n" +
            ":local y [:find $cm \" @\" $i]\n" +
            ":if ([:typeof $y] = \"num\") do={ :set base [:pick $cm ($y + 2) $z]; :set z $y }\n" +
            ":if ($s < $z) do={ :set mt [:totime [:pick $cm ($s + 2) $z]] }\n" +
            "} } on-error={} }\n" +
            ":local xs [/user-manager user-profile find user=$card]\n" +
            ":local a \"\"\n" +
            ":local act \"\"\n" +
            ":foreach x in=$xs do={ :set a $x; :if (([:len $act] = 0) && ([/user-manager user-profile get $x state] = \"running-active\")) do={ :set act $x } }\n" +
            ":local many (([:len $xs] > 1) && ($has = 1))\n" +
            ":local meter \"\"\n" +
            ":if ((!$many) && ([:len $act] > 0)) do={ :set a $act }\n" +
            ":local p \"\"\n" +
            ":local lim 0\n" +
            ":local lt 0s\n" +
            ":local all 1\n" +
            ":local since 0s\n" +
            ":if ([:len $a] > 0) do={\n" +
            ":set p [/user-manager user-profile get $a profile]\n" +
            ":foreach l in=[/user-manager profile-limitation find profile=$p] do={ :local k [/user-manager limitation find name=[/user-manager profile-limitation get $l limitation]]; :set lim [/user-manager limitation get $k transfer-limit]; :set lt [/user-manager limitation get $k uptime-limit] }\n" +
            ":do { :set since ([:totime [/user-manager user-profile get $a end-time]] - [/user-manager profile get [find name=$p] validity]); :if ([:typeof $since] = \"time\") do={ :set all 0 } } on-error={}\n" +
            ":if ($has = 1) do={ :if ($many || ($all = 1) || (($mk + 5s) >= $since)) do={ :set since $mk; :set all 0; :set meter $base; :if ($lim > 0) do={ :set lim ($lim + $mb) }; :if ($lt > 0s) do={ :set lt ($lt + $mt) } } }\n" +
            "}\n" +
            ":local dn 0\n" +
            ":local up 0\n" +
            ":local t 0s\n" +
            ":local done false\n" +
            ":if ([:len $tot] > 0) do={\n" +
            ":local cut do={ :local a [:find $v \"/\"]; :local b [:find $v \"/\" $a]; :return {[:tonum [:pick $v 0 $a]]; [:tonum [:pick $v ($a + 1) $b]]; [:totime [:pick $v ($b + 1) [:len $v]]]} }\n" +
            ":local n [$cut v=$tot]\n" +
            ":if ($all = 1) do={ :set dn ($n->0); :set up ($n->1); :set t ($n->2); :set done true }\n" +
            ":if ([:len $meter] > 0) do={ :local m [$cut v=$meter]; :if ((($n->0) >= ($m->0)) && (($n->1) >= ($m->1)) && (($n->2) >= ($m->2))) do={ :set dn (($n->0) - ($m->0)); :set up (($n->1) - ($m->1)); :set t (($n->2) - ($m->2)); :set done true } }\n" +
            "}\n" +
            ":if (!$done) do={ :foreach s in=[/user-manager session find user=$card] do={\n" +
            ":local ok true\n" +
            ":if ($all = 0) do={ :set ok ([:totime [/user-manager session get $s started]] >= $since) }\n" +
            ":if ($ok) do={ :set dn ($dn + [/user-manager session get $s download]); :set up ($up + [/user-manager session get $s upload]); :set t ($t + [/user-manager session get $s uptime]) } } }\n" +
            ":return ([/user-manager user get $u disabled] . \"|\" . $lim . \"|\" . $dn . \"|\" . $up . \"|\" . $t . \"|\" . $lt . \"|\" . $all . \"|\" . $p)";
    /**
     * عداد الكرت "تنزيل/رفع/وقت". monitor لا يعيد قيمة داخل سكربت، فنشغله كأمر ونقرأ ما يطبعه.
     * في نص مستقل لأن الإصدارات القديمة لا تعرف as-string؛ يفشل وحده ونرجع إلى سجل الجلسات.
     */
    private static final String TOTAL7 = ":local o [:execute (\":local q [/user-manager user monitor [find name=\\\"\" . $card . \"\\\"] once as-value]; :put ((\\$q->\\\"total-download\\\") . \\\"/\\\" . (\\$q->\\\"total-upload\\\") . \\\"/\\\" . (\\$q->\\\"total-uptime\\\") . \\\"#\\\")\") as-string]\n" +
            ":local e [:find $o \"#\"]\n" +
            ":if (([:typeof $e] != \"num\") || ($e < 5)) do={ :return \"\" }\n" +
            ":return [:pick $o 0 $e]";
    /** هل للكرت باقة محدودة لم تنته؟ 1 تعني تعبئة تراكمية، وعندها تُقطع جلسته ليُحسب ما بعدها على الرصيد الجديد. */
    private static final String PLAN7 = ":local act \"\"\n" +
            ":foreach x in=[/user-manager user-profile find user=\"CARD\"] do={ :local s [/user-manager user-profile get $x state]; :if (([:len $act] = 0) && (($s = \"running-active\") || ($s = \"waiting\"))) do={ :set act $x } }\n" +
            ":local ok 0\n" +
            ":if ([:len $act] > 0) do={ :foreach l in=[/user-manager profile-limitation find profile=[/user-manager user-profile get $act profile]] do={ :local k [/user-manager limitation find name=[/user-manager profile-limitation get $l limitation]]; :if (([/user-manager limitation get $k transfer-limit] > 0) || ([/user-manager limitation get $k uptime-limit] > 0s)) do={ :set ok 1 } } }\n" +
            ":if ($ok = 1) do={ :local h [/ip hotspot active find user=\"CARD\"]; :if ([:len $h] > 0) do={ /ip hotspot active remove $h; :delay 2s } }\n" +
            ":return $ok";
    /** يعبئ كرت الإصدار 7 بقواعد Um7.refill ويكتب العلامة آخر ملاحظته دون تغيير بقيتها. inf نتيجة UM7 قبل التعبئة. */
    private static final String REFILL7 = ":local xs [/user-manager user-profile find user=\"CARD\"]\n" +
            ":local dead [:toarray \"\"]\n" +
            ":local act 0\n" +
            ":foreach x in=$xs do={ :local s [/user-manager user-profile get $x state]; :if (($plan = 1) && (($s = \"running-active\") || ($s = \"waiting\"))) do={ :set act 1 }; :if ($act = 0) do={ :set dead ($dead , $x) } }\n" +
            "/user-manager user-profile add user=\"CARD\" profile=\"PROF\"\n" +
            ":foreach x in=$dead do={ /user-manager user-profile remove $x }\n" +
            ":if ($plan = 0) do={ /ip hotspot active remove [find user=\"CARD\"] }\n" +
            ":if ([:pick $d 4] = \"-\") do={ :do {\n" +
            ":local more \"\"\n" +
            ":local at \"\"\n" +
            ":if ([:len $tot] > 0) do={ :set at (\" @\" . $tot) }\n" +
            ":if ([:len $inf] > 0) do={ :do {\n" +
            ":local t (\"|\" . $inf)\n" +
            ":local v [:toarray \"\"]\n" +
            ":local s 0\n" +
            ":for k from=1 to=6 do={ :local e [:find $t \"|\" $s]; :set v ($v , [:pick $t ($s + 1) $e]); :set s $e }\n" +
            ":local left ([:tonum ($v->1)] - [:tonum ($v->2)] - [:tonum ($v->3)])\n" +
            ":local wait ([:totime ($v->5)] - [:totime ($v->4)])\n" +
            ":local open (([:tonum ($v->1)] = 0) || ($left > 0))\n" +
            ":local time (([:totime ($v->5)] = 0s) || ($wait > 0s))\n" +
            ":if ($open && $time) do={\n" +
            ":if ($left >= 1048576) do={ :set more (\" +\" . ($left / 1048576) . \"MB\") }\n" +
            ":if ($wait > 0s) do={ :set more ($more . \" +\" . $wait) }\n" +
            "}\n" +
            "} on-error={} }\n" +
            ":local u [/user-manager user find name=\"CARD\"]\n" +
            ":local cm \"\"\n" +
            ":do { :set cm [:tostr [/user-manager user get $u comment]] } on-error={}\n" +
            ":local i [:find $cm \"[20\"]\n" +
            ":if ([:typeof $i] = \"num\") do={ :if ($i > 0) do={ :set i ($i - 1) }; :set cm [:pick $cm 0 $i] }\n" +
            ":if ([:len $cm] > 0) do={ :set cm ($cm . \" \") }\n" +
            "/user-manager user set $u comment=($cm . \"[\" . $d . $more . $at . \"]\")\n" +
            "} on-error={} }";
    private static final String UM6 = ":local u [/tool user-manager user find username=$card]\n" +
            ":if ([:len $u] = 0) do={ :return \"\" }\n" +
            ":local g do={ :local r 0; :do { :set r [/tool user-manager user get $u $k] } on-error={}; :if ([:len $r] = 0) do={ :set r 0 }; :return $r }\n" +
            ":local p [$g u=$u k=\"actual-profile\"]\n" +
            ":local lim 0\n" +
            ":local lt 0s\n" +
            ":foreach l in=[/tool user-manager profile profile-limitation find profile=$p] do={ :local k [/tool user-manager profile limitation find name=[/tool user-manager profile profile-limitation get $l limitation]]; :set lim [/tool user-manager profile limitation get $k transfer-limit]; :set lt [/tool user-manager profile limitation get $k uptime-limit] }\n" +
            ":return ([/tool user-manager user get $u disabled] . \"|\" . $lim . \"|\" . [$g u=$u k=\"download-used\"] . \"|\" . [$g u=$u k=\"upload-used\"] . \"|\" . [$g u=$u k=\"uptime-used\"] . \"|\" . $lt . \"|0|\" . $p)";

    private static String card(String s) { return q(s).replace("CARD", "$card").replace("PROF", "$prof"); }
    private static String q(String s) { return s.replace("\\", "\\\\").replace("\"", "\\\"").replace("$", "\\$").replace("\n", "\\n"); }

    /** متغير على الراوتر يكتب فيه السكربت نتيجة آخر تشغيل، ليقرأها التطبيق. */
    static final String STATUS = "kasmanStatus";
    /** يُزاد مع كل تغيير في السكربت، فيعرض تطبيق المدير تحديثه على الراوترات القديمة. */
    static final int VERSION = 6;
    /** رمز الدخول محفوظ في الراوتر 50 دقيقة، فلا يسجل الدخول من جديد في كل مرة. */
    static final String[] GLOBALS = {STATUS, "kasmanToken", "kasmanSince"};
    /** أقصى عدد طلبات في التشغيل الواحد. */
    private static final int BATCH = 20;

    static String build(String project, String base, String key, String mail, String pass, String network, boolean v7) {
        return build(AUTH, STORE, "https", project, base, key, mail, pass, network, v7);
    }

    static String build(String auth, String store, String mode, String project, String base, String key, String mail, String pass, String network, boolean v7) {
        String docs = store + "projects/" + project + "/databases/(default)/documents";
        // الاستعلام داخل بيانات شبكة المدير وحدها، والكتابة باسم الوثيقة الكامل
        String query = docs + (base.isEmpty() ? "" : "/" + base.substring(0, base.length() - 1)) + ":runQuery";
        String[] c = commitBody().split("DOC|STATE");
        String commit = "\"" + q(c[0]) + "\" . $doc . \"" + q(c[1]) + "\" . $state . \"" + q(c[2]) + "\"";
        String[] f = infoBody().split("DOC|DATA");
        String info = "\"" + q(f[0]) + "\" . $doc . \"" + q(f[1]) + "\" . $data . \"" + q(f[2]) + "\"";
        String umFind = v7 ? "/user-manager user find name=" : "/tool user-manager user find username=";
        String umRun = v7
                ? "\"" + card(REFILL7) + "\""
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
                + "    :set u \"" + query + "\"\n"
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
                + (v7 ? "            :local d ([/system clock get date] . \" \" . [/system clock get time])\n"
                + "            :local g [:parse \"" + card(PLAN7) + "\"]\n"
                + "            :local plan [$g]\n"
                + "            :local inf \"\"\n"
                + "            :local tot \"\"\n"
                + "            :do { :set g [:parse \"" + q(TOTAL7) + "\"]; :set tot [$g card=$card] } on-error={}\n"
                + "            :if ($plan = 1) do={ :do { :set g [:parse \"" + q(UM7) + "\"]; :set inf [$g card=$card tot=$tot] } on-error={} }\n"
                + "            :local f [:parse " + umRun + "]\n"
                + "            [$f plan=$plan inf=$inf d=$d tot=$tot]\n"
                : "            :local f [:parse " + umRun + "]\n            $f\n")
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
                + "    :set u \"" + query + "\"\n"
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
                + (v7 ? "          :local tot \"\"\n"
                + "          :do { :local g [:parse \"" + q(TOTAL7) + "\"]; :set tot [$g card=$card] } on-error={}\n"
                + "          :set r [$f card=$card tot=$tot]\n" : "          :set r [$f card=$card]\n")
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
