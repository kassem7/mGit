package com.kassem.skymanv2.accounting;

import org.junit.Test;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.Assert.*;

/** كل نص في التطبيق مترجم إلى كل لغة وبنفس المتغيرات. */
public class LangTest {
    private static final Pattern AR = Pattern.compile("[\\u0621-\\u064a]");
    private static final String STR = "\"((?:[^\"\\\\]|\\\\.)*)\"";

    @Test public void fillAndPlural() {
        assertEquals("1 day", Tr.fill("{0} day¦{0} days", 1));
        assertEquals("3 days", Tr.fill("{0} day¦{0} days", 3));
        assertEquals("1 day", Tr.fill("{0} day¦{0} days", "1"));
        // قيمة تشبه المتغير لا تُستبدل مرة ثانية
        assertEquals("{1} b", Tr.fill("{0} {1}", "{1}", "b"));
        assertEquals("100% {x}", Tr.fill("100% {x}"));
        assertEquals("en", Tr.first("de"));
        assertEquals("hi", Tr.first("hi"));
    }

    @Test public void everyTextIsTranslated() throws Exception {
        Set<String> keys = keys();
        assertTrue("عدد النصوص " + keys.size(), keys.size() > 900);
        List<String> bad = new ArrayList<>();
        for (String code : Tr.CODES) {
            if (code.equals("ar")) continue;
            Map<String, String> m = read(new File("src/main/assets/lang/" + code + ".json"));
            for (String k : keys) {
                String v = m.get(k);
                if (v == null) { bad.add(code + " ناقص: " + k); continue; }
                for (String form : v.split("¦")) if (!args(k).equals(args(form))) bad.add(code + " متغيرات: " + k);
                if (AR.matcher(v).find()) bad.add(code + " عربي: " + v);
            }
        }
        assertTrue(String.join("\n", bad), bad.isEmpty());
    }

    private static Set<String> args(String s) {
        Set<String> r = new TreeSet<>();
        for (Matcher m = Pattern.compile("\\{\\d}").matcher(s); m.find(); ) r.add(m.group());
        return r;
    }

    private static Set<String> keys() throws Exception {
        Set<String> r = new TreeSet<>();
        Pattern java = Pattern.compile("\\b(?:t|key)\\(" + STR), xml = Pattern.compile("android:(?:text|hint|contentDescription)=" + STR);
        for (String dir : new String[]{"src/main/java", "../shared/java", "src/main/res/layout"})
            try (Stream<Path> w = Files.walk(new File(dir).toPath())) {
                for (Path p : w.filter(Files::isRegularFile).collect(Collectors.toList())) {
                    boolean x = p.toString().endsWith(".xml");
                    for (Matcher m = (x ? xml : java).matcher(text(p)); m.find(); )
                        if (AR.matcher(m.group(1)).find()) r.add(x ? unescape(m.group(1)).trim() : unescape(m.group(1)));
                }
            }
        return r;
    }

    private static Map<String, String> read(File f) throws Exception {
        Map<String, String> r = new HashMap<>();
        for (Matcher m = Pattern.compile(STR + ": " + STR).matcher(text(f.toPath())); m.find(); ) r.put(unescape(m.group(1)), unescape(m.group(2)));
        return r;
    }

    private static String text(Path p) throws Exception { return new String(Files.readAllBytes(p), StandardCharsets.UTF_8); }

    private static String unescape(String s) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c != '\\') { b.append(c); continue; }
            c = s.charAt(++i);
            if (c == 'u') { b.append((char) Integer.parseInt(s.substring(i + 1, i + 5), 16)); i += 4; }
            else b.append(c == 'n' ? '\n' : c);
        }
        return b.toString();
    }
}
