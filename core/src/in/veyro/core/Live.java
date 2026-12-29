package in.veyro.core;

import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.LinkedBlockingQueue;

/**
 * A live conversation with Google's Gemini: sound goes out while you speak, a voice comes back, and it can call Veyro's functions in between.
 * It finds a live model your free key may use, tries simpler settings when one isn't accepted, and carries on after a dropped connection without forgetting anything.
 */
public final class Live {
    /** Told from the connection's own thread. */
    public interface Ear {
        /** Connected. Again after every reconnection. */
        void ready(boolean first);
        /** A piece of the voice: 24 kHz, 16 bit. */
        void voice(byte[] pcm);
        /** What you said, in pieces. */
        void mine(String text);
        /** What it thinks you're saying so far. Replaced by every newer guess. */
        void guess(String text);
        /** What Veyro says, in pieces. */
        void hers(String text);
        /** You spoke over it: forget what hasn't been played yet. */
        void cut();
        void over();
        void call(String id, String name, Map<String, Object> args);
        void dropped(List<String> ids);
        /** It's over and won't come back by itself. kind: key, quota, internet, place or trouble. */
        void closed(String kind, String why);
    }
    public static final class Setup {
        public String key = "", system = "", voice = "", model = "", handle = "", base = "wss://generativelanguage.googleapis.com";
        /** How simple the settings must be: 0 is everything, 4 the bare minimum. And single settings Google didn't take, by name. */
        public int plain;
        public String less = "";
        public boolean search = true;
        public List<Map<String, Object>> functions = new ArrayList<>();
        /** Names it should spell right, and the languages to expect. */
        public List<Object> words = new ArrayList<>(), languages = new ArrayList<>();
    }

    private static final String PATH = "/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent";
    /** Only preferences: the key is asked what it can use when the first one doesn't work. */
    static final List<String> LIKED = Arrays.asList("gemini-4-live", "gemini-3.8-live", "gemini-3.1-flash-live-preview", "gemini-2.5-flash-native-audio-preview-12-2025", "gemini-live-1");
    private static final Map<String, Long> RESTING = new HashMap<>();
    private static final int HOLD = 20_000 / 40;

    private final Setup set;
    private final Ear ear;
    private final LinkedBlockingQueue<String> out = new LinkedBlockingQueue<>();
    private final ArrayDeque<String> held = new ArrayDeque<>();                           // said before the line was open
    private volatile boolean on = true, ready, leaving, talking;
    private volatile Wire wire;
    private String handle;
    private long since;
    /** The model in use, and how simple the settings had to be. Remembered for next time. */
    public volatile String model = "";
    public volatile int plain;
    public volatile String less = "";
    public volatile long tokens;
    /** The server's own words when something went wrong, for the check-up. */
    public volatile String last = "";

    public Live(Setup s, Ear e) { set = s; ear = e; handle = s.handle; plain = s.plain; less = s.less; }

    public void start() {
        Thread r = new Thread("live") { @Override public void run() { go(); } }, w = new Thread("live out") { @Override public void run() { send(); } };
        r.setDaemon(true); w.setDaemon(true);
        r.start(); w.start();
    }
    public boolean ready() { return ready; }
    /** False once it has ended for good. */
    public boolean alive() { return on; }
    public String handle() { return handle; }

    // ---------------------------------------------------------------- what goes out
    /** 16 kHz, 16 bit. Kept until the line is open, so nothing said early is lost. */
    public void audio(short[] pcm) {
        byte[] b = new byte[pcm.length * 2];
        for (int i = 0; i < pcm.length; i++) { b[i * 2] = (byte) pcm[i]; b[i * 2 + 1] = (byte) (pcm[i] >> 8); }
        put("{\"realtimeInput\":{\"audio\":{\"data\":\"" + Base64.getEncoder().encodeToString(b) + "\",\"mimeType\":\"audio/pcm;rate=16000\"}}}", false);
    }
    /** The microphone is off for a while, so the last words count as finished. */
    public void pause() { put("{\"realtimeInput\":{\"audioStreamEnd\":true}}", false); }
    /** What the camera would be: a JPEG of the screen. At most one a second. */
    public void picture(byte[] jpeg) { if (ready) put("{\"realtimeInput\":{\"video\":{\"data\":\"" + Base64.getEncoder().encodeToString(jpeg) + "\",\"mimeType\":\"image/jpeg\"}}}", true); }
    public void text(String t) { put(Json.write(one("realtimeInput", one("text", t))), false); }
    /** The result of a function. */
    public void answer(String id, String name, Object result) {
        Map<String, Object> r = new LinkedHashMap<>();
        if (!id.isEmpty()) r.put("id", id);
        r.put("name", name); r.put("response", result instanceof Map ? result : one("result", result));
        put(Json.write(one("toolResponse", one("functionResponses", Collections.singletonList(r)))), false);
    }
    static Map<String, Object> one(String k, Object v) { Map<String, Object> m = new LinkedHashMap<>(); m.put(k, v); return m; }

    private void put(String m, boolean fresh) {
        if (!on) return;
        synchronized (held) {
            if (!ready) { if (fresh) return; held.add(m); if (held.size() > HOLD) held.poll(); return; }
            if (fresh && out.size() > 12) return;                                         // a slow line: words matter more than another picture
            out.add(m);
        }
    }
    private void send() {
        long pinged = System.currentTimeMillis();
        while (on) try {
            String m = out.poll(5, java.util.concurrent.TimeUnit.SECONDS);
            Wire w = wire;
            if (w == null || !w.open) { if (m != null) synchronized (held) { if (!ready) { held.add(m); if (held.size() > HOLD) held.poll(); } } continue; }
            if (m != null) w.text(m);
            if (System.currentTimeMillis() - pinged > 20_000) { pinged = System.currentTimeMillis(); w.ping(); }
        } catch (InterruptedException e) { return; } catch (IOException e) { Wire w = wire; if (w != null) w.close(); }      // the reader notices and reconnects
    }

    /** Hangs up. Safe from any thread. */
    public void end() {
        on = false;
        ready = false;
        final Wire w = wire;
        if (w != null) { Thread t = new Thread("live end") { @Override public void run() { w.close(); } }; t.setDaemon(true); t.start(); }
        out.add("");
    }

    // ---------------------------------------------------------------- the connection
    private void go() {
        List<String> tried = new ArrayList<>(), can = null;
        String name = set.model.isEmpty() ? null : set.model, kind = "trouble", why = "The live connection didn't work.";
        int again = 0;
        boolean first = true;
        while (on) {
            if (name == null) name = next(can, tried);
            if (name == null && can == null) {                                             // ask Google which ones this key has
                try { can = models(); } catch (Wire.Closed e) { last = e.getMessage(); String k = kind(e.code, e.why); if (k.equals("key") || k.equals("place")) { stop(k, plain(k)); return; } can = new ArrayList<>(); }
                catch (IOException e) { if (++again > 2) { stop("internet", plain("internet")); return; } nap(900); continue; }
                continue;
            }
            if (name == null) { stop(kind, why); return; }
            Wire w = null;
            boolean was = false;
            try {
                w = wire = new Wire(set.base + PATH, Collections.singletonMap("x-goog-api-key", set.key), 9000);
                w.text(Json.write(one("setup", setup(name))));
                w.patience(14_000);
                while (on) {
                    Map<String, Object> m = Json.object(new String(w.read(), Link.UTF8));
                    if (m.containsKey("setupComplete")) {
                        was = true; again = 0; leaving = false; model = name; since = System.currentTimeMillis();
                        w.patience(75_000);
                        synchronized (held) { out.clear(); out.addAll(held); held.clear(); ready = true; }
                        ear.ready(first);
                        first = false;
                    }
                    if (m.get("error") != null) { Map<String, Object> e = Json.map(m.get("error")); throw new Wire.Closed((int) Json.num(e, "code", 1011), Json.str(e, "message", "")); }
                    take(m);
                    if (leaving && !talking) break;                                       // Google asked us to dial again; a quiet moment is best
                }
                w.close();
                synchronized (held) { ready = false; }
                if (!on) return;
                continue;
            } catch (Wire.Closed e) { last = e.getMessage(); kind = kind(e.code, e.why); }
            catch (IOException e) { last = String.valueOf(e); kind = "internet"; }
            catch (IllegalArgumentException e) { last = "unreadable: " + e.getMessage(); kind = "again"; }
            finally { synchronized (held) { ready = false; } if (w != null) w.close(); }
            if (!on) return;
            if (was) { kind = kind.equals("key") || kind.equals("quota") || kind.equals("place") ? kind : "again"; if (System.currentTimeMillis() - since > 60_000) again = 0; }
            why = plain(kind);
            if (kind.equals("key") || kind.equals("place")) { stop(kind, why); return; }
            if (kind.equals("quota")) { synchronized (RESTING) { RESTING.put(name, System.currentTimeMillis() + (Text.p("(?i)per ?day|daily|RPD").matcher(last).find() ? 3_600_000 : 60_000)); } tried.add(name); name = null; handle = ""; continue; }
            if (kind.equals("model")) { tried.add(name); name = null; handle = ""; continue; }
            if (kind.equals("shape")) { if (!handle.isEmpty()) { handle = ""; continue; } String d = plain > 0 ? null : blamed(last); if (d != null) { less += d + ","; continue; } if (++plain <= 4) continue; plain = 0; less = ""; tried.add(name); name = null; continue; }
            if (++again > 3) { stop(kind.equals("again") ? "trouble" : kind, why); return; }      // the internet, or the server's mood
            if (again == 2) handle = was ? handle : "";
            nap(new int[]{0, 250, 900, 2000}[again]);
        }
    }
    private void nap(long ms) { try { Thread.sleep(ms); } catch (InterruptedException ignored) { } }
    private void stop(String kind, String why) { if (!on) return; on = false; ready = false; out.add(""); ear.closed(kind, why); }

    /**
     * The setting a refusal is about. Only that one is left out then. Dropping everything at once used to throw the languages away too, and Google guessed:
     * Hindi came back in Urdu. Null when the refusal doesn't say, or that one is gone already.
     */
    private String blamed(String why) {
        String t = why.toLowerCase(java.util.Locale.ROOT).replace("_", "").replace(" ", "");
        for (String[] x : new String[][]{{"codes", "languagecode", "bcp-47", "bcp47"}, {"words", "customvocabulary", "vocabulary"}, {"small", "mediaresolution"}, {"search", "googlesearch"}, {"ears", "activitydetection", "silenceduration", "prefixpadding", "realtimeinputconfig"}, {"window", "targettokens", "triggertokens", "slidingwindow", "contextwindow"}, {"voice", "voicename", "voiceconfig", "speechconfig", "voiceid"}})
            for (int i = 1; i < x.length; i++) if (t.contains(x[i])) { String n = x[0].equals("codes") && has("codes") ? "languages" : x[0]; return has(n) ? null : n; }
        return null;
    }
    private boolean has(String gone) { return ("," + less).contains("," + gone + ","); }
    /** Everyday names for the languages when the Indian ones aren't known. */
    private List<Object> codes() { List<Object> l = new ArrayList<>(); for (Object o : set.languages) l.add(has("codes") && o.equals("en-IN") ? "en-US" : o); return l; }

    /** What a refusal means. The wording changes, so this looks for the words that matter. */
    static String kind(int code, String why) {
        String t = why.toLowerCase(java.util.Locale.ROOT);
        if (t.contains("location") && t.contains("support")) return "place";
        if (t.contains("api key") || t.contains("api_key") || t.contains("unauthenticated") || code == 401 || (code == 403 && !t.contains("model"))) return "key";
        if (code == 429 || t.contains("quota") || t.contains("exhausted") || t.contains("rate limit") || t.contains("billing") || t.contains("prepayment")) return "quota";
        if (code == 404 || t.contains("not found") || t.contains("not supported for bidi") || (t.contains("model") && (t.contains("not available") || t.contains("permission") || t.contains("access")))) return "model";
        if (code == 1007 || code == 400 || code == 1003 || t.contains("invalid") || t.contains("unknown name") || t.contains("not supported") || t.contains("unsupported") || t.contains("not implemented") || t.contains("must be")) return "shape";
        return "again";
    }
    static String plain(String kind) {
        switch (kind) {
            case "key": return "Google didn't accept your key. Check it on the You page.";
            case "quota": return "Google's free live allowance is used up for now.";
            case "place": return "Google doesn't offer its live voice where you are.";
            case "internet": return "I can't reach the internet right now.";
            default: return "The live connection didn't work.";
        }
    }
    private static boolean rests(String m) { synchronized (RESTING) { Long t = RESTING.get(m); return t != null && System.currentTimeMillis() < t; } }
    static void wakeAll() { synchronized (RESTING) { RESTING.clear(); } }
    private static String next(List<String> can, List<String> tried) {
        if (can == null) { String m = LIKED.get(0); return tried.contains(m) || rests(m) ? null : m; }
        for (String m : LIKED) if (can.contains(m) && !tried.contains(m) && !rests(m)) return m;
        for (String m : can) if (!LIKED.contains(m) && !tried.contains(m) && !rests(m)) return m;
        return null;
    }
    /** The models of this key that can hold a live conversation, newest first. */
    List<String> models() throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(set.base.replaceFirst("^ws", "http") + "/v1beta/models?pageSize=1000").openConnection();
        try {
            c.setConnectTimeout(8000); c.setReadTimeout(12000); c.setInstanceFollowRedirects(false);
            c.setRequestProperty("x-goog-api-key", set.key);
            int code = c.getResponseCode();
            java.io.InputStream in = code >= 400 ? c.getErrorStream() : c.getInputStream();
            java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            if (in != null) for (int n; (n = in.read(buf)) > 0 && o.size() < 4_000_000; ) o.write(buf, 0, n);
            String body = new String(o.toByteArray(), Link.UTF8);
            if (code != 200) throw new Wire.Closed(code, body.length() > 600 ? body.substring(0, 600) : body);
            List<String> l = new ArrayList<>();
            for (Object x : Json.list(Json.object(body).get("models"))) {
                String n = Json.str(Json.map(x), "name", "").replaceFirst("^models/", "");
                if (Json.list(Json.map(x).get("supportedGenerationMethods")).contains("bidiGenerateContent") && !n.matches(".*(?:translate|duplex|robot|music|lyria).*")) l.add(n);
            }
            Collections.sort(l, Collections.reverseOrder());
            return l;
        } catch (IllegalArgumentException e) { throw new IOException("unreadable list"); } finally { c.disconnect(); }
    }

    Map<String, Object> setup(String name) {
        Map<String, Object> s = new LinkedHashMap<>(), g = one("responseModalities", Collections.singletonList("AUDIO"));
        s.put("model", "models/" + name);
        if (plain < 1) {
            if (!has("small")) g.put("mediaResolution", "MEDIA_RESOLUTION_HIGH");                              // few pictures, but with small print
            if (!set.voice.isEmpty() && !has("voice")) g.put("speechConfig", one("voiceConfig", one("prebuiltVoiceConfig", one("voiceName", set.voice))));
        }
        s.put("generationConfig", g);
        s.put("systemInstruction", one("parts", Collections.singletonList(one("text", set.system))));
        List<Object> tools = new ArrayList<>();
        if (!set.functions.isEmpty()) tools.add(one("functionDeclarations", set.functions));
        if (set.search && plain < 1 && !has("search")) tools.add(one("googleSearch", new LinkedHashMap<String, Object>()));
        if (!tools.isEmpty()) s.put("tools", tools);
        if (plain < 4) {
            Map<String, Object> w = new LinkedHashMap<>();
            if (plain < 1 && !set.words.isEmpty() && !has("words")) w.put("customVocabulary", set.words);
            boolean known = plain < 2 && !set.languages.isEmpty() && !has("languages");
            if (known) w.put("languageCodes", codes());
            s.put("inputAudioTranscription", w); s.put("outputAudioTranscription", known ? one("languageCodes", codes()) : new LinkedHashMap<String, Object>());
        }
        if (plain < 2 && !has("ears")) {
            Map<String, Object> ears = one("silenceDurationMs", 550L);                    // Google advises 500 to 800; every bit of it is waiting
            ears.put("prefixPaddingMs", 200L);
            s.put("realtimeInputConfig", one("automaticActivityDetection", ears));
        }
        if (plain < 3) {                                                                  // the free allowance counts the whole conversation again each turn, so it's kept short
            Map<String, Object> z = one("slidingWindow", plain < 1 && !has("window") ? one("targetTokens", 6000L) : new LinkedHashMap<String, Object>());
            if (plain < 1 && !has("window")) z.put("triggerTokens", 14000L);
            s.put("contextWindowCompression", z);
            s.put("sessionResumption", handle.isEmpty() ? new LinkedHashMap<String, Object>() : one("handle", handle));
        }
        return s;
    }

    private void take(Map<String, Object> m) {
        Map<String, Object> c = Json.map(m.get("serverContent"));
        if (!c.isEmpty()) {
            if (Json.bool(c, "interrupted", false)) { talking = false; ear.cut(); }
            String t = Json.str(Json.map(c.get("interimInputTranscription")), "text", "");
            if (!t.isEmpty()) ear.guess(t);
            t = Json.str(Json.map(c.get("inputTranscription")), "text", "");
            if (!t.isEmpty()) ear.mine(t);
            for (Object p : Json.list(Json.map(c.get("modelTurn")).get("parts"))) {
                String d = Json.str(Json.map(Json.map(p).get("inlineData")), "data", "");
                if (d.length() <= 8) continue;                                            // a few empty bytes sometimes come first
                byte[] b;
                try { b = Base64.getDecoder().decode(d); } catch (IllegalArgumentException e) { b = Base64.getUrlDecoder().decode(d); }
                talking = true;
                ear.voice(b);
            }
            t = Json.str(Json.map(c.get("outputTranscription")), "text", "");
            if (!t.isEmpty()) ear.hers(t);
            if (Json.bool(c, "turnComplete", false)) { talking = false; ear.over(); }
        }
        for (Object f : Json.list(Json.map(m.get("toolCall")).get("functionCalls"))) { Map<String, Object> x = Json.map(f); ear.call(Json.str(x, "id", ""), Json.str(x, "name", ""), Json.map(x.get("args"))); }
        List<String> gone = new ArrayList<>();
        for (Object i : Json.list(Json.map(m.get("toolCallCancellation")).get("ids"))) gone.add(String.valueOf(i));
        if (!gone.isEmpty()) ear.dropped(gone);
        Map<String, Object> r = Json.map(m.get("sessionResumptionUpdate"));
        if (Json.bool(r, "resumable", false) && !Json.str(r, "newHandle", "").isEmpty()) handle = Json.str(r, "newHandle", "");
        if (m.containsKey("goAway")) leaving = true;
        long n = Json.num(Json.map(m.get("usageMetadata")), "totalTokenCount", 0);
        if (n > 0) tokens = n;
    }
}
