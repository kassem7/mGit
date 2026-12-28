package com.kassem.skymanv2.accounting;

import static com.kassem.skymanv2.accounting.Tr.t;

import com.kassem.skymanv2.RouterSockets;

import java.io.ByteArrayOutputStream;
import java.io.Closeable;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** اتصال API صغير يرسل نصوصاً متعددة الأسطر (مصدر السكربت)، وهو ما لا تدعمه مكتبة mikrotik. */
final class RawApi implements Closeable {
    static final class Trap extends IOException { Trap(String m) { super(m); } }

    private final Socket socket;
    private final DataInputStream in;
    private final OutputStream out;

    RawApi(String ip, int port, String user, String pass) throws IOException {
        socket = RouterSockets.socket();
        try {
            socket.connect(new InetSocketAddress(ip, port), 10_000);
            socket.setSoTimeout(60_000);
            in = new DataInputStream(socket.getInputStream());
            out = socket.getOutputStream();
            call("/login", "=name=" + user, "=password=" + pass);
        } catch (IOException e) { socket.close(); throw e; }
    }

    /** ينفذ أمراً ويعيد صفوفه. رفض الراوتر يصل كـ Trap. */
    List<Map<String, String>> call(String... words) throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        for (String w : words) {
            byte[] d = w.getBytes(StandardCharsets.UTF_8);
            length(b, d.length);
            b.write(d);
        }
        b.write(0);
        out.write(b.toByteArray());
        out.flush();
        List<Map<String, String>> rows = new ArrayList<>();
        String error = null;
        while (true) {
            String type = word();
            Map<String, String> m = new HashMap<>();
            for (String w; !(w = word()).isEmpty(); ) {
                int i = w.indexOf('=', 1);
                if (w.startsWith("=") && i > 0) m.put(w.substring(1, i), w.substring(i + 1));
            }
            if (type.equals("!re")) rows.add(m);
            else if (type.equals("!trap")) error = m.getOrDefault("message", t("خطأ من الراوتر"));
            else if (type.equals("!fatal")) throw new IOException(t("أغلق الراوتر الاتصال"));
            else if (type.equals("!done")) {
                if (error != null) throw new Trap(error);
                return rows;
            }
        }
    }

    private static void length(ByteArrayOutputStream b, int n) {
        if (n < 0x80) b.write(n);
        else if (n < 0x4000) { b.write(n >> 8 | 0x80); b.write(n); }
        else { b.write(n >> 16 | 0xC0); b.write(n >> 8); b.write(n); }
    }

    private String word() throws IOException {
        int n = in.readUnsignedByte();
        if ((n & 0x80) != 0) {
            int more = (n & 0xC0) == 0x80 ? 1 : (n & 0xE0) == 0xC0 ? 2 : (n & 0xF0) == 0xE0 ? 3 : 4;
            n = more == 4 ? 0 : n & (0x7F >> more);
            for (int i = 0; i < more; i++) n = n << 8 | in.readUnsignedByte();
        }
        byte[] d = new byte[n];
        in.readFully(d);
        return new String(d, StandardCharsets.UTF_8);
    }

    @Override public void close() { try { socket.close(); } catch (IOException ignored) {} }
}
