package in.veyro.core;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.Closeable;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.Charset;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.security.cert.CertificateException;
import java.security.cert.X509Certificate;
import java.util.LinkedHashMap;
import java.util.Map;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509TrustManager;

/** The encrypted line to a paired PC. It accepts one certificate only: the one seen when pairing. */
public final class Link implements Closeable {
    static final Charset UTF8 = Charset.forName("UTF-8");
    private static final int MAX_LINE = 2_000_000;

    /** What pairing leaves behind. Keep the key in the phone's protected storage. */
    public static final class Pc {
        public final String host, fingerprint, id, key, name;
        public final int port;
        public Pc(String host, int port, String fingerprint, String id, String key, String name) { this.host = host; this.port = port; this.fingerprint = fingerprint; this.id = id; this.key = key; this.name = name; }
    }
    public interface OnFocus { void focus(Object shared, double offset); }

    private final SSLSocket socket;
    private final InputStream in;
    private final OutputStream out;
    private final Understander.Clock clock;
    private final String seen;
    private long number;
    public Map<String, Object> welcome;
    public OnFocus onFocus;

    /** want: the certificate to insist on, or null only while pairing, where the code proves it instead. */
    private Link(String host, int port, final String want, Understander.Clock clock) throws IOException {
        this.clock = clock;
        final String[] got = {null};
        X509TrustManager only = new X509TrustManager() {
            @Override public void checkClientTrusted(X509Certificate[] c, String a) throws CertificateException { throw new CertificateException("no"); }
            @Override public void checkServerTrusted(X509Certificate[] c, String a) throws CertificateException {
                got[0] = hex(sha256(c[0].getEncoded()));
                if (want != null && !MessageDigest.isEqual(want.getBytes(UTF8), got[0].getBytes(UTF8))) throw new CertificateException("This isn't the PC you paired with.");
            }
            @Override public X509Certificate[] getAcceptedIssuers() { return new X509Certificate[0]; }
        };
        try {
            SSLContext tls = SSLContext.getInstance("TLS");
            tls.init(null, new TrustManager[]{only}, new SecureRandom());
            Socket plain = new Socket();
            plain.connect(new InetSocketAddress(host, port), 5000);
            plain.setSoTimeout(20000);
            socket = (SSLSocket) tls.getSocketFactory().createSocket(plain, host, port, true);
            try { socket.startHandshake(); } catch (IOException e) { socket.close(); throw e; }
        } catch (GeneralSecurityException e) { throw new IOException(e); }
        seen = got[0];
        if (seen == null) { socket.close(); throw new IOException("no certificate"); }
        in = new BufferedInputStream(socket.getInputStream());
        out = socket.getOutputStream();
    }

    // ---------------------------------------------------------------- pairing and connecting
    /** From the QR code's link: veyro://pair?h=...&p=...&c=...&f=... */
    public static Pc pair(String link, String phoneName, Understander.Clock clock) throws IOException {
        Map<String, String> q = new LinkedHashMap<>();
        if (!link.startsWith("veyro://pair?")) throw new Refused("That isn't a Veyro pairing code.");
        for (String p : link.substring(13).split("&")) { int eq = p.indexOf('='); if (eq > 0) q.put(p.substring(0, eq), p.substring(eq + 1)); }
        if (q.get("h") == null || q.get("p") == null || !q.get("p").matches("\\d{1,5}") || q.get("c") == null) throw new Refused("That pairing code is incomplete.");
        return pair(q.get("h"), Integer.parseInt(q.get("p")), q.get("c"), q.get("f"), phoneName, clock);
    }

    /** fingerprint may be null when the code was typed by hand: the PC then has to prove it knows the code for the certificate we saw. */
    public static Pc pair(String host, int port, String code, String fingerprint, String phoneName, Understander.Clock clock) throws IOException {
        code = code.toUpperCase().replaceAll("[^A-Z2-7]", "");
        if (code.length() != 12) throw new Refused("The code has 12 letters and numbers.");
        try (Link l = new Link(host, port, fingerprint, clock)) {
            byte[] b = new byte[16];
            new SecureRandom().nextBytes(b);
            String nonce = hex(b);
            Map<String, Object> m = l.ask("pair", "nonce", nonce);
            if (!"proof".equals(m.get("t"))) throw new Refused("Your PC isn't waiting to pair. Show a new code on the PC.");
            if (!MessageDigest.isEqual(proof(code, "pc", l.seen, nonce).getBytes(UTF8), Json.str(m, "proof", "").getBytes(UTF8)))
                throw new Refused("That code doesn't match your PC. Check it, or show a new one.");
            m = l.ask("proof", "proof", proof(code, "phone", l.seen, Json.str(m, "nonce", "")), "name", phoneName);
            if (!"paired".equals(m.get("t"))) throw new Refused("That code didn't work. Show a new one on the PC.");
            return new Pc(host, port, l.seen, Json.str(m, "id", ""), Json.str(m, "key", ""), Json.str(m, "name", "PC"));
        }
    }

    public static Link connect(Pc pc, Understander.Clock clock) throws IOException {
        Link l = new Link(pc.host, pc.port, pc.fingerprint, clock);
        try {
            l.welcome = l.ask("auth", "id", pc.id, "key", pc.key);
            if (!"welcome".equals(l.welcome.get("t"))) throw new Refused("Your PC doesn't know this phone any more. Pair again.");
            return l;
        } catch (IOException | RuntimeException e) { l.close(); throw e; }
    }

    // ---------------------------------------------------------------- talking
    private static Map<String, Object> message(String t, Object... pairs) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("t", t);
        for (int i = 0; i < pairs.length; i += 2) m.put((String) pairs[i], pairs[i + 1]);
        return m;
    }
    private double now() { return clock.now() / 1000.0; }

    private synchronized Map<String, Object> ask(String t, Object... pairs) throws IOException {
        Map<String, Object> m = message(t, pairs);
        long n = ++number;
        m.put("n", n);
        out.write((Json.write(m) + "\n").getBytes(UTF8));
        out.flush();
        while (true) {
            Map<String, Object> r = read();
            if ("focus".equals(r.get("t"))) { push(r); continue; }                   // news from the PC arrived first
            if (r.get("n") == null || r.get("n").equals(n)) return r;
        }
    }
    private void push(Map<String, Object> m) { if (onFocus != null) onFocus.focus(m.get("focus"), now() - Json.dbl(m, "now", now())); }

    private Map<String, Object> read() throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        for (int c; (c = in.read()) != '\n'; ) {
            if (c < 0) throw new IOException("The PC closed the connection.");
            if (b.size() > MAX_LINE) throw new IOException("too much data");
            b.write(c);
        }
        try { return Json.object(new String(b.toByteArray(), UTF8)); } catch (IllegalArgumentException e) { throw new IOException(e); }
    }

    /** Waits up to ms for news from the PC. */
    public synchronized void listen(int ms) throws IOException {
        in.mark(1);
        socket.setSoTimeout(ms);
        try {
            if (in.read() < 0) throw new IOException("The PC closed the connection.");
            in.reset();
        } catch (java.net.SocketTimeoutException e) { return; } finally { socket.setSoTimeout(20000); }
        Map<String, Object> m = read();
        if ("focus".equals(m.get("t"))) push(m);
    }

    /** Swap changes with the PC. Nothing is sent when both already agree. Returns how many items changed here. */
    public int sync(SyncBook book) throws IOException {
        if (book.digest().equals(welcome.get("digest"))) return 0;
        Map<String, Object> r = ask("sync", "now", now(), "items", book.export());
        if (!"ok".equals(r.get("t"))) throw new IOException("sync refused");
        int n = book.merge(Json.map(r.get("items")), now() - Json.dbl(r, "now", now()));
        welcome.put("digest", book.digest());
        return n;
    }
    public void focus(FocusEngine focus) throws IOException {
        Map<String, Object> r = ask("focus", "now", now(), "focus", focus.share());
        focus.adopt(r.get("focus"), now() - Json.dbl(r, "now", now()));
    }
    public String command(String text) throws IOException {
        socket.setSoTimeout(75000);
        try {
            Map<String, Object> r = ask("command", "text", text);
            if ("refused".equals(r.get("t"))) throw new Refused("Commands from your phone are switched off on the PC. Turn them on in Veyro's settings there.");
            return Json.str(r, "reply", "Done.");
        } finally { socket.setSoTimeout(20000); }
    }
    @Override public void close() { try { socket.close(); } catch (IOException ignored) { } }

    // ---------------------------------------------------------------- hashes
    static byte[] sha256(byte[] b) { try { return MessageDigest.getInstance("SHA-256").digest(b); } catch (GeneralSecurityException e) { throw new IllegalStateException(e); } }
    static String hex(byte[] b) { StringBuilder s = new StringBuilder(); for (byte x : b) s.append(Character.forDigit((x >> 4) & 15, 16)).append(Character.forDigit(x & 15, 16)); return s.toString(); }
    static String proof(String code, String who, String fingerprint, String nonce) {
        try {
            Mac m = Mac.getInstance("HmacSHA256");
            m.init(new SecretKeySpec(code.getBytes(UTF8), "HmacSHA256"));
            return hex(m.doFinal((who + "|" + fingerprint + "|" + nonce).getBytes(UTF8)));
        } catch (GeneralSecurityException e) { throw new IllegalStateException(e); }
    }
}
