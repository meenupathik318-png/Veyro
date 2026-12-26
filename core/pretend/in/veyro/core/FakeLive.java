package in.veyro.core;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Plays Google's live server in the tests: the same messages, a simple ear for when you stop talking, and a script for what it answers. */
public class FakeLive implements AutoCloseable {
    /** One open line to the app. */
    public final class Line {
        private final OutputStream out;
        public final Map<String, Object> setup;
        public final String model;
        private double talked, quiet;
        private boolean spoke, closed;
        Line(OutputStream o, Map<String, Object> s) { out = o; setup = s; model = Json.str(s, "model", ""); }
        private synchronized void frame(int kind, byte[] d) {
            try {
                if (closed) return;
                java.io.ByteArrayOutputStream f = new java.io.ByteArrayOutputStream();
                f.write(128 | kind);
                if (d.length < 126) f.write(d.length); else if (d.length < 65536) { f.write(126); f.write(d.length >> 8); f.write(d.length); } else { f.write(127); for (int i = 0; i < 4; i++) f.write(0); for (int i = 24; i >= 0; i -= 8) f.write(d.length >> i); }
                f.write(d);
                out.write(f.toByteArray());
                out.flush();
            } catch (IOException e) { closed = true; }
        }
        public void send(Object m) { frame(2, Json.write(m).getBytes(Link.UTF8)); }              // Google sends its JSON as binary frames
        public void content(String k, Object v) { send(Live.one("serverContent", Live.one(k, v))); }
        public void heard(String t) { content("inputTranscription", Live.one("text", t)); }
        /** Says something: the words, and the sound in pieces, faster than it plays. */
        public void speak(String words, byte[] pcm) {
            content("outputTranscription", Live.one("text", words));
            for (int i = 0; i < pcm.length; i += 9600) {
                Map<String, Object> blob = Live.one("mimeType", "audio/pcm;rate=24000");
                blob.put("data", Base64.getEncoder().encodeToString(Arrays.copyOfRange(pcm, i, Math.min(pcm.length, i + 9600))));
                content("modelTurn", Live.one("parts", Collections.singletonList(Live.one("inlineData", blob))));
            }
            content("turnComplete", true);
        }
        public void call(String id, String name, Object... pairs) {
            Map<String, Object> a = new LinkedHashMap<>(), c = Live.one("id", id);
            for (int i = 0; i + 1 < pairs.length; i += 2) a.put((String) pairs[i], pairs[i + 1]);
            c.put("name", name); c.put("args", a);
            send(Live.one("toolCall", Live.one("functionCalls", Collections.singletonList(c))));
        }
        public void interrupted() { content("interrupted", true); }
        public void hangUp(int code, String why) {
            byte[] w = why.getBytes(Link.UTF8), d = new byte[w.length + 2];
            d[0] = (byte) (code >> 8); d[1] = (byte) code;
            System.arraycopy(w, 0, d, 2, w.length);
            frame(8, d);
            closed = true;
        }
    }
    /** What this pretend model does. */
    public static class Script {
        /** Null to accept, or {code, reason} to hang up with. */
        public Object[] refuse(String key, Map<String, Object> setup) { return null; }
        public void open(Line l) { }
        /** You spoke for this long and stopped. */
        public void turn(Line l, double seconds) { }
        public void text(Line l, String t) { }
        public void picture(Line l, byte[] jpeg) { }
        public void result(Line l, String id, String name, Map<String, Object> response) { }
    }

    private final ServerSocket server;
    public Script script;
    public String models = "{\"models\":[{\"name\":\"models/gemini-4-live\",\"supportedGenerationMethods\":[\"bidiGenerateContent\"]}]}";
    public final List<Map<String, Object>> setups = Collections.synchronizedList(new ArrayList<Map<String, Object>>());
    public final List<String> keys = Collections.synchronizedList(new ArrayList<String>());
    public volatile double seconds;                                                           // of sound received
    public volatile int pauses, lines;
    public volatile Line line;
    /** Everything that came in as sound, for the tests to listen to. */
    public final java.io.ByteArrayOutputStream sound = new java.io.ByteArrayOutputStream();

    public FakeLive(Script s) throws IOException {
        script = s;
        server = new ServerSocket(0, 8, InetAddress.getByName("127.0.0.1"));
        Thread t = new Thread("fake live") { @Override public void run() {
            while (!server.isClosed()) try { final Socket c = server.accept(); Thread x = new Thread("fake line") { @Override public void run() { try { serve(c); } catch (IOException | RuntimeException e) { } finally { try { c.close(); } catch (IOException ignored) { } } } }; x.setDaemon(true); x.start(); } catch (IOException e) { return; }
        } };
        t.setDaemon(true);
        t.start();
    }
    public String base() { return "ws://127.0.0.1:" + server.getLocalPort(); }
    @Override public void close() throws IOException { server.close(); }

    private void serve(Socket c) throws IOException {
        c.setTcpNoDelay(true);
        DataInputStream in = new DataInputStream(new java.io.BufferedInputStream(c.getInputStream()));
        StringBuilder head = new StringBuilder();
        for (int b; !head.toString().endsWith("\r\n\r\n") && (b = in.read()) >= 0; ) head.append((char) b);
        java.util.regex.Matcher k = java.util.regex.Pattern.compile("(?i)sec-websocket-key: (\\S+)").matcher(head), g = java.util.regex.Pattern.compile("(?i)x-goog-api-key: (\\S+)").matcher(head);
        String key = g.find() ? g.group(1) : "";
        keys.add(key);
        OutputStream out = c.getOutputStream();
        if (!k.find()) { byte[] b = models.getBytes(Link.UTF8); out.write(("HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Length: " + b.length + "\r\nConnection: close\r\n\r\n").getBytes(Link.UTF8)); out.write(b); return; }
        out.write(("HTTP/1.1 101 Switching Protocols\r\nUpgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Accept: " + Wire.accept(k.group(1)) + "\r\n\r\n").getBytes(Link.UTF8));
        lines++;
        Line l = null;
        while (true) {
            int a = in.readUnsignedByte(), b = in.readUnsignedByte();
            long n = b & 127;
            if (n == 126) n = in.readUnsignedShort(); else if (n == 127) n = in.readLong();
            byte[] mask = new byte[4], d = new byte[(int) n];
            if ((b & 128) == 0) throw new IOException("a client has to mask");
            in.readFully(mask); in.readFully(d);
            for (int i = 0; i < d.length; i++) d[i] ^= mask[i & 3];
            if ((a & 15) == 8) return;
            if ((a & 15) != 1 && (a & 15) != 2) continue;
            Map<String, Object> m = Json.object(new String(d, Link.UTF8));
            if (m.containsKey("setup")) {
                Map<String, Object> s = Json.map(m.get("setup"));
                setups.add(s);
                l = new Line(out, s);
                Object[] no = script.refuse(key, s);
                if (no != null) { l.hangUp((Integer) no[0], (String) no[1]); return; }
                line = l;
                l.send(Live.one("setupComplete", new LinkedHashMap<String, Object>()));
                Map<String, Object> r = Live.one("newHandle", "handle-" + lines);
                r.put("resumable", true);
                l.send(Live.one("sessionResumptionUpdate", r));
                script.open(l);
                continue;
            }
            if (l == null) throw new IOException("something before the setup");
            Map<String, Object> r = Json.map(m.get("realtimeInput"));
            String s = Json.str(Json.map(r.get("audio")), "data", "");
            if (!s.isEmpty()) hear(l, Base64.getDecoder().decode(s));
            s = Json.str(Json.map(r.get("video")), "data", "");
            if (!s.isEmpty()) script.picture(l, Base64.getDecoder().decode(s));
            if (Json.bool(r, "audioStreamEnd", false)) { pauses++; if (l.spoke) end(l); }
            if (r.get("text") instanceof String) script.text(l, (String) r.get("text"));
            for (Object f : Json.list(Json.map(m.get("toolResponse")).get("functionResponses"))) { Map<String, Object> x = Json.map(f); script.result(l, Json.str(x, "id", ""), Json.str(x, "name", ""), Json.map(x.get("response"))); }
        }
    }
    private void hear(Line l, byte[] b) {
        synchronized (sound) { sound.write(b, 0, b.length); }
        double sum = 0, t = b.length / 32000.0;
        for (int i = 0; i + 1 < b.length; i += 2) { int v = (short) ((b[i] & 255) | b[i + 1] << 8); sum += (double) v * v; }
        seconds += t;
        if (Math.sqrt(sum / Math.max(1, b.length / 2)) > 350) { l.talked += t; l.quiet = 0; if (l.talked > .25) l.spoke = true; }
        else { l.quiet += t; if (l.spoke && l.quiet > .7) end(l); else if (l.quiet > 1.5) l.talked = 0; }
    }
    private void end(Line l) { double s = l.talked; l.talked = l.quiet = 0; l.spoke = false; script.turn(l, s); }
}
