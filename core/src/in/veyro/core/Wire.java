package in.veyro.core;

import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Map;
import javax.net.ssl.SSLParameters;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;

/** One WebSocket connection (RFC 6455), as small as it can be. One thread reads, any thread writes. */
public final class Wire {
    /** The server said no, or goodbye. code: its HTTP status or WebSocket close code. */
    public static final class Closed extends IOException {
        public final int code;
        public final String why;
        public Closed(int code, String why) { super(code + " " + why); this.code = code; this.why = why; }
    }
    private static final int MOST = 24_000_000;
    private final Socket socket;
    private final DataInputStream in;
    private final OutputStream out;
    private final SecureRandom random = new SecureRandom();
    private boolean said;
    volatile boolean open = true;

    /** url: wss://... or ws://... (tests only). */
    public Wire(String url, Map<String, String> headers, int timeout) throws IOException {
        java.net.URI u = java.net.URI.create(url);
        boolean safe = "wss".equals(u.getScheme());
        int port = u.getPort() > 0 ? u.getPort() : safe ? 443 : 80;
        Socket s = null;
        IOException trouble = null;
        for (InetAddress a : InetAddress.getAllByName(u.getHost())) {                      // a phone can have an address that leads nowhere: try them all
            Socket t = new Socket();
            try { t.connect(new InetSocketAddress(a, port), Math.max(2500, timeout / 3)); s = t; break; } catch (IOException e) { trouble = e; try { t.close(); } catch (IOException ignored) { } }
        }
        if (s == null) throw trouble != null ? trouble : new IOException("no address");
        try {
            s.setTcpNoDelay(true);
            s.setSoTimeout(timeout);
            if (safe) {
                SSLSocket t = (SSLSocket) ((SSLSocketFactory) SSLSocketFactory.getDefault()).createSocket(s, u.getHost(), port, true);
                SSLParameters p = t.getSSLParameters();
                p.setEndpointIdentificationAlgorithm("HTTPS");                              // the certificate has to be for this very host
                t.setSSLParameters(p);
                t.startHandshake();
                s = t;
            }
            socket = s;
            in = new DataInputStream(new java.io.BufferedInputStream(s.getInputStream(), 16384));
            out = s.getOutputStream();
            byte[] k = new byte[16];
            random.nextBytes(k);
            String key = base64(k);
            StringBuilder b = new StringBuilder("GET ").append(u.getRawPath().isEmpty() ? "/" : u.getRawPath()).append(u.getRawQuery() == null ? "" : "?" + u.getRawQuery()).append(" HTTP/1.1\r\nHost: ").append(u.getHost()).append(port == (safe ? 443 : 80) ? "" : ":" + port)
                    .append("\r\nUpgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Version: 13\r\nSec-WebSocket-Key: ").append(key).append("\r\n");
            for (Map.Entry<String, String> h : headers.entrySet()) b.append(h.getKey()).append(": ").append(h.getValue().replaceAll("[\\r\\n]", "")).append("\r\n");
            out.write(b.append("\r\n").toString().getBytes(Link.UTF8));
            out.flush();
            String first = line();
            int code = 0, length = 0;
            try { code = Integer.parseInt(first.split(" ")[1]); } catch (RuntimeException e) { throw new IOException("That's not a web server: " + first); }
            String accept = "";
            for (String h; !(h = line()).isEmpty(); ) {
                String low = h.toLowerCase(java.util.Locale.ROOT);
                if (low.startsWith("sec-websocket-accept:")) accept = h.substring(21).trim();
                if (low.startsWith("content-length:")) try { length = Integer.parseInt(h.substring(15).trim()); } catch (NumberFormatException ignored) { }
            }
            if (code != 101) {
                byte[] body = new byte[Math.max(0, Math.min(length, 4000))];
                try { in.readFully(body); } catch (IOException ignored) { }
                throw new Closed(code, new String(body, Link.UTF8).trim());
            }
            if (!accept.equals(accept(key))) throw new IOException("The handshake came back wrong");
        } catch (IOException | RuntimeException e) { s.close(); throw e; }
    }
    static String accept(String key) {
        try { return base64(MessageDigest.getInstance("SHA-1").digest((key + "258EAFA5-E914-47DA-95CA-C5AB0DC85B11").getBytes(Link.UTF8))); } catch (java.security.NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }
    static String base64(byte[] b) { return java.util.Base64.getEncoder().encodeToString(b); }
    private String line() throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        for (int c; (c = in.read()) != '\n'; ) { if (c < 0) throw new EOFException("hung up"); if (c != '\r') b.write(c); if (b.size() > 16000) throw new IOException("too long"); }
        return new String(b.toByteArray(), Link.UTF8);
    }

    /** How long silence may last before the line counts as dead. */
    public void patience(int ms) throws IOException { socket.setSoTimeout(ms); }

    /** The next whole message, text or binary. Answers pings by itself. Throws Closed when the server ends it. */
    public byte[] read() throws IOException {
        ByteArrayOutputStream whole = null;
        while (true) {
            int a = in.readUnsignedByte(), b = in.readUnsignedByte(), kind = a & 15;
            long n = b & 127;
            if (n == 126) n = in.readUnsignedShort(); else if (n == 127) n = in.readLong();
            if (n < 0 || n > MOST) throw new IOException("message too big");
            byte[] mask = null;
            if ((b & 128) != 0) { mask = new byte[4]; in.readFully(mask); }
            byte[] d = new byte[(int) n];
            in.readFully(d);
            if (mask != null) for (int i = 0; i < d.length; i++) d[i] ^= mask[i & 3];
            if (kind == 9) { write(10, d); continue; }
            if (kind == 10) continue;
            if (kind == 8) {
                int code = d.length >= 2 ? (d[0] & 255) << 8 | d[1] & 255 : 1005;
                String why = d.length > 2 ? new String(d, 2, d.length - 2, Link.UTF8) : "";
                open = false;
                try { if (!said) write(8, d.length >= 2 ? new byte[]{d[0], d[1]} : new byte[0]); } catch (IOException ignored) { }
                close();
                throw new Closed(code, why);
            }
            boolean last = (a & 128) != 0;
            if (last && whole == null) return d;
            if (whole == null) whole = new ByteArrayOutputStream(d.length * 2);
            whole.write(d, 0, d.length);
            if (whole.size() > MOST) throw new IOException("message too big");
            if (last) return whole.toByteArray();
        }
    }

    public void text(String t) throws IOException { write(1, t.getBytes(Link.UTF8)); }
    public void ping() throws IOException { write(9, new byte[0]); }

    private synchronized void write(int kind, byte[] d) throws IOException {
        int n = d.length, head = n < 126 ? 6 : n < 65536 ? 8 : 14;
        byte[] f = new byte[head + n], mask = new byte[4];
        random.nextBytes(mask);
        f[0] = (byte) (128 | kind);
        if (n < 126) f[1] = (byte) (128 | n);
        else if (n < 65536) { f[1] = (byte) 254; f[2] = (byte) (n >> 8); f[3] = (byte) n; }
        else { f[1] = (byte) 255; for (int i = 0; i < 4; i++) f[6 + i] = (byte) (n >> 24 - 8 * i); }
        System.arraycopy(mask, 0, f, head - 4, 4);
        for (int i = 0; i < n; i++) f[head + i] = (byte) (d[i] ^ mask[i & 3]);
        out.write(f);
        out.flush();
    }

    /** Says goodbye and hangs up. Never throws. */
    public void close() {
        boolean polite;
        synchronized (this) { polite = open && !said; said = true; }
        open = false;
        if (polite) try { write(8, new byte[]{3, (byte) 232}); } catch (IOException ignored) { }
        try { socket.close(); } catch (IOException ignored) { }
    }
}
