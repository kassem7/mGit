package com.kassem.skymanv2;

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
    private static final RouterSockets ONE = new RouterSockets();
    private RouterSockets() {}

    public static SocketFactory get() { return ONE; }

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
            if (!c.isConnected()) throw new ApiConnectionException("انقطع الاتصال بالراوتر");
            if (System.nanoTime() - last.get() > 60_000_000_000L) {
                try { c.cancel(tag); } catch (MikrotikApiException ignored) {}
                throw new ApiConnectionException("توقف الراوتر عن الرد");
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
            if (s >= 60 || !c.isConnected()) throw new ApiConnectionException("توقف الراوتر عن الرد");
        if (rows.size() >= max) try { c.cancel(tag); } catch (MikrotikApiException ignored) {}
        else if (error[0] != null && !String.valueOf(error[0].getMessage()).contains("no such item")) throw error[0];
        return new ArrayList<>(rows);
    }

    private static final int FIRST = 100;

    private static final class FastSocket extends Socket {
        private InputStream in;
        private OutputStream out;

        @Override public synchronized InputStream getInputStream() throws IOException {
            if (in == null) in = new BufferedInputStream(super.getInputStream(), 64 * 1024);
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

    /** المكتبة لا تستدعي flush. كل أمر في بروتوكول الميكروتك ينتهي ببايت صفر، فنرسل عنده. */
    private static final class FlushAtEnd extends FilterOutputStream {
        FlushAtEnd(OutputStream o) { super(new BufferedOutputStream(o, 8 * 1024)); }
        @Override public void write(int b) throws IOException { out.write(b); if ((b & 0xFF) == 0) out.flush(); }
        @Override public void write(byte[] b, int off, int len) throws IOException {
            out.write(b, off, len);
            if (len > 0 && b[off + len - 1] == 0) out.flush();
        }
    }

    @Override public Socket createSocket() { return new FastSocket(); }
    @Override public Socket createSocket(String host, int port) throws IOException { return open(new InetSocketAddress(host, port)); }
    @Override public Socket createSocket(InetAddress host, int port) throws IOException { return open(new InetSocketAddress(host, port)); }
    @Override public Socket createSocket(String host, int port, InetAddress local, int localPort) throws IOException { return createSocket(host, port); }
    @Override public Socket createSocket(InetAddress host, int port, InetAddress local, int localPort) throws IOException { return createSocket(host, port); }
    private static Socket open(InetSocketAddress a) throws IOException { Socket s = new FastSocket(); s.connect(a, 10_000); return s; }
}
