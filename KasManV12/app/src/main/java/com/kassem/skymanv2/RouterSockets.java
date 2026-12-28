package com.kassem.skymanv2;

import static com.kassem.skymanv2.accounting.Tr.t;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.FilterOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;

import javax.net.SocketFactory;

import me.legrange.mikrotik.ApiConnection;
import me.legrange.mikrotik.ApiConnectionException;
import me.legrange.mikrotik.MikrotikApiException;
import me.legrange.mikrotik.ResultListener;

/**
 * اتصال سريع بالميكروتك.
 * مكتبة mikrotik تقرأ وتكتب بايتاً واحداً في كل مرة مباشرة على الشبكة، وهذا سبب رئيسي لبطء جلب الكروت.
 * هنا نعطيها مقبساً يقرأ دفعات كبيرة ويرسل كل أمر في حزمة واحدة.
 */
public final class RouterSockets extends SocketFactory {
    /** بعدها بلا أي رد نعد الاتصال ميتاً. أطول من مهلة الأمر في المكتبة (60 ثانية). */
    private static final long SILENCE_NS = 70_000_000_000L;

    private volatile ApiConnection owner;
    private volatile boolean lost;
    private volatile long asked; // وقت أول أمر لم يصل بعده أي رد، أو 0

    private RouterSockets() {}

    /**
     * المكتبة لا تنتبه لانقطاع الراوتر: تبقى isConnected صحيحة، ويدور خيط القراءة بلا توقف حتى تمتلئ ذاكرة الهاتف.
     * هنا نغلق الاتصال فور انقطاعه، فتعيد الشاشة الاتصال في الأمر التالي.
     */
    public static ApiConnection connect(String ip, int port) throws MikrotikApiException {
        RouterSockets s = new RouterSockets();
        ApiConnection c = ApiConnection.connect(s, ip, port, 10_000);
        s.owner = c;
        if (s.lost) s.lost();
        return c;
    }

    /** إغلاق اتصال قد يكون انقطع، فلا يحوّل نتيجة صحيحة إلى خطأ. */
    public static void close(ApiConnection c) { if (c != null) try { c.close(); } catch (MikrotikApiException ignored) {} }

    public static Socket socket() { return new RouterSockets().createSocket(); }

    private void lost() {
        lost = true;
        ApiConnection c = owner;
        if (c != null) try { c.close(); } catch (MikrotikApiException ignored) {} // أُغلق من قبل
    }

    /** مهلة جلب القوائم الكبيرة من راوتر بعيد أو ضعيف. */
    private static final int LIST_TIMEOUT_MS = 180_000;

    /**
     * يجلب الحقول المطلوبة فقط بدل كل حقول كل كرت.
     * query مثل "/ip/hotspot/user/print" وقد يحتوي where. إن رفض الراوتر قائمة الحقول نعيد الطلب كاملاً.
     */
    public static List<Map<String, String>> print(ApiConnection c, String query, String fields) throws MikrotikApiException {
        c.setTimeout(LIST_TIMEOUT_MS);
        try {
            return c.execute(query + " return " + fields);
        } catch (ApiConnectionException e) {
            throw e;
        } catch (MikrotikApiException e) {
            if (!c.isConnected()) throw e;
            return c.execute(query);
        }
    }

    /** مثل print لكنه يسلّم أول FIRST صف فور وصولها، حتى تظهر الشاشة قبل اكتمال قائمة كبيرة. */
    public static List<Map<String, String>> print(ApiConnection c, String query, String fields, Consumer<List<Map<String, String>>> first)
            throws MikrotikApiException, InterruptedException {
        return print(c, query, fields, first, () -> false);
    }

    /** stop: يوقف القراءة عندما لا تعود الشاشة تحتاجها، حتى لا تبطئ ما بعدها. */
    public static List<Map<String, String>> print(ApiConnection c, String query, String fields, Consumer<List<Map<String, String>>> first, java.util.function.BooleanSupplier stop)
            throws MikrotikApiException, InterruptedException {
        List<Map<String, String>> rows = new ArrayList<>();
        MikrotikApiException[] error = new MikrotikApiException[1];
        AtomicLong last = new AtomicLong(System.nanoTime());
        CountDownLatch end = new CountDownLatch(1);
        c.setTimeout(LIST_TIMEOUT_MS);
        String tag = c.execute(query + " return " + fields, new ResultListener() {
            @Override public void receive(Map<String, String> row) {
                last.set(System.nanoTime());
                rows.add(row);
                if (rows.size() == FIRST) first.accept(new ArrayList<>(rows));
            }
            @Override public void error(MikrotikApiException e) { error[0] = e; end.countDown(); }
            @Override public void completed() { end.countDown(); }
        });
        while (!end.await(1, TimeUnit.SECONDS)) {
            if (stop.getAsBoolean()) { try { c.cancel(tag); } catch (MikrotikApiException ignored) {} return rows; }
            if (!c.isConnected()) throw new ApiConnectionException(t("انقطع الاتصال بالراوتر"));
            if (System.nanoTime() - last.get() > 60_000_000_000L) {
                try { c.cancel(tag); } catch (MikrotikApiException ignored) {}
                throw new ApiConnectionException(t("توقف الراوتر عن الرد"));
            }
        }
        if (error[0] == null) return rows;
        if (!c.isConnected() || error[0] instanceof ApiConnectionException) throw error[0];
        return c.execute(query);
    }

    /** يعيد أول max صف ثم يوقف القراءة. إن قال الراوتر "no such item" نعيد ما وصل قبلها. */
    public static List<Map<String, String>> some(ApiConnection c, String command, int max) throws MikrotikApiException, InterruptedException {
        List<Map<String, String>> rows = java.util.Collections.synchronizedList(new ArrayList<>());
        MikrotikApiException[] error = new MikrotikApiException[1];
        CountDownLatch end = new CountDownLatch(1);
        String tag = c.execute(command, new ResultListener() {
            @Override public void receive(Map<String, String> row) {
                if (rows.size() < max) rows.add(row);
                if (rows.size() >= max) end.countDown();
            }
            @Override public void error(MikrotikApiException e) { error[0] = e; end.countDown(); }
            @Override public void completed() { end.countDown(); }
        });
        for (int s = 0; !end.await(1, TimeUnit.SECONDS); s++)
            if (s >= 60 || !c.isConnected()) throw new ApiConnectionException(t("توقف الراوتر عن الرد"));
        if (rows.size() >= max) try { c.cancel(tag); } catch (MikrotikApiException ignored) {}
        else if (error[0] != null && !String.valueOf(error[0].getMessage()).contains("no such item")) throw error[0];
        return new ArrayList<>(rows);
    }

    private static final int FIRST = 100;

    private final class FastSocket extends Socket {
        private InputStream in;
        private OutputStream out;

        @Override public synchronized InputStream getInputStream() throws IOException {
            if (in == null) in = new Watched(new SkipEmpty(new BufferedInputStream(super.getInputStream(), 64 * 1024)));
            return in;
        }

        @Override public synchronized OutputStream getOutputStream() throws IOException {
            if (out == null) {
                setTcpNoDelay(true);
                out = new FlushAtEnd(super.getOutputStream());
            }
            return out;
        }
    }

    /** نهاية البيانات عند المكتبة كلمة فارغة تتكرر بلا نهاية، فنجعلها خطأً ونغلق. */
    private final class Watched extends java.io.FilterInputStream {
        Watched(InputStream i) { super(i); }
        @Override public int read() throws IOException {
            int b;
            try { b = in.read(); } catch (IOException e) { lost(); throw e; }
            return got(b);
        }
        @Override public int read(byte[] b, int off, int len) throws IOException {
            int n;
            try { n = in.read(b, off, len); } catch (IOException e) { lost(); throw e; }
            return got(n);
        }
        private int got(int n) throws IOException {
            if (n < 0) { lost(); throw new IOException(t("انقطع الاتصال بالراوتر")); }
            asked = 0;
            return n;
        }
    }

    /**
     * منذ RouterOS 7.18 تبدأ إجابة القائمة الفارغة بجملة "!empty" قبل "!done". المكتبة لا تعرفها فتتعطل وتبقى تنتظر.
     * نحذف هذه الجملة من الوارد. الكلمة في البروتوكول: طولها ثم بايتاتها، والجملة تنتهي بكلمة طولها صفر.
     */
    static final class SkipEmpty extends InputStream {
        private static final byte[] EMPTY = "!empty".getBytes(java.nio.charset.StandardCharsets.US_ASCII);
        private final InputStream in;
        private byte[] word = new byte[0]; // الكلمة الحالية مع طولها
        private int at, head;              // موضع القراءة، وعدد بايتات الطول
        private boolean start = true;      // التالية أول كلمة في جملة

        SkipEmpty(InputStream in) { this.in = in; }

        private boolean fill() throws IOException {
            while (at == word.length) {
                if (!next()) return false;
                if (start && word.length - head == EMPTY.length && java.util.Arrays.equals(java.util.Arrays.copyOfRange(word, head, word.length), EMPTY)) {
                    do { if (!next()) return false; } while (word.length > head);
                    at = word.length;
                    continue;
                }
                start = word.length == head;
            }
            return true;
        }

        private boolean next() throws IOException {
            int b = in.read();
            if (b < 0) return false;
            head = (b & 0x80) == 0 ? 1 : (b & 0xC0) == 0x80 ? 2 : (b & 0xE0) == 0xC0 ? 3 : (b & 0xF0) == 0xE0 ? 4 : 5;
            byte[] h = new byte[head];
            h[0] = (byte) b;
            int n = head == 5 ? 0 : b & (0xFF >> head);
            for (int i = 1; i < head; i++) {
                int x = in.read();
                if (x < 0) return false;
                h[i] = (byte) x;
                n = n << 8 | x;
            }
            if (n < 0) throw new IOException(t("كلمة أطول من الممكن"));
            word = java.util.Arrays.copyOf(h, head + n);
            for (int i = head; i < word.length; ) {
                int k = in.read(word, i, word.length - i);
                if (k < 0) return false;
                i += k;
            }
            at = 0;
            return true;
        }

        @Override public int read() throws IOException { return fill() ? word[at++] & 0xFF : -1; }
        @Override public int read(byte[] b, int off, int len) throws IOException {
            if (len == 0) return 0;
            if (!fill()) return -1;
            int n = Math.min(len, word.length - at);
            System.arraycopy(word, at, b, off, n);
            at += n;
            return n;
        }
        @Override public void close() throws IOException { in.close(); }
    }

    /** المكتبة لا تستدعي flush. كل أمر في بروتوكول الميكروتك ينتهي ببايت صفر، فنرسل عنده. */
    private final class FlushAtEnd extends FilterOutputStream {
        FlushAtEnd(OutputStream o) { super(new BufferedOutputStream(o, 8 * 1024)); }
        @Override public void write(int b) throws IOException { out.write(b); if ((b & 0xFF) == 0) send(); }
        @Override public void write(byte[] b, int off, int len) throws IOException {
            out.write(b, off, len);
            if (len > 0 && b[off + len - 1] == 0) send();
        }
        private void send() throws IOException {
            long now = System.nanoTime(), since = asked;
            if (since != 0 && now - since > SILENCE_NS) { lost(); throw new IOException(t("توقف الراوتر عن الرد")); }
            if (since == 0) asked = now;
            try { out.flush(); } catch (IOException e) { lost(); throw e; }
        }
    }

    @Override public Socket createSocket() { return new FastSocket(); }
    @Override public Socket createSocket(String host, int port) throws IOException { return open(new InetSocketAddress(host, port)); }
    @Override public Socket createSocket(InetAddress host, int port) throws IOException { return open(new InetSocketAddress(host, port)); }
    @Override public Socket createSocket(String host, int port, InetAddress local, int localPort) throws IOException { return createSocket(host, port); }
    @Override public Socket createSocket(InetAddress host, int port, InetAddress local, int localPort) throws IOException { return createSocket(host, port); }
    private Socket open(InetSocketAddress a) throws IOException { Socket s = new FastSocket(); s.connect(a, 10_000); return s; }
}
