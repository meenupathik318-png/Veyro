package in.veyro.core;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The free AI models, with your own free key: Google Gemini first, Groq as a second. When one model's free allowance runs out it moves to the next.
 * Model names change every few months, so the ones below are only preferences: each provider is asked what your key can use.
 */
public final class Cloud {
    public interface Keys { String key(String provider); }
    public static final String[] PROVIDERS = {"gemini", "groq"};
    private static final Map<String, String[]> MODELS = new HashMap<>();
    static {
        MODELS.put("gemini text", new String[]{"gemini-3.5-flash-lite", "gemini-3.1-flash-lite", "gemini-3.8-flash", "gemini-3.6-flash"});
        MODELS.put("gemini vision", new String[]{"gemini-3.8-flash", "gemini-3.5-flash-lite", "gemini-3.6-flash", "gemini-3.1-flash-lite"});
        MODELS.put("gemini sound", new String[]{"gemini-3.5-flash-lite", "gemini-3.8-flash", "gemini-3.1-flash-lite", "gemini-3.6-flash"});
        MODELS.put("groq text", new String[]{"openai/gpt-oss-120b", "qwen/qwen3.8-27b", "openai/gpt-oss-20b"});
    }
    private final Keys keys;
    private final Map<String, String> bases = new HashMap<>();
    private final Map<String, List<String>> have = new HashMap<>();
    private final Map<String, Long> resting = new HashMap<>();
    private String why = "";

    public Cloud(Keys keys) {
        this.keys = keys;
        bases.put("gemini", "https://generativelanguage.googleapis.com/v1beta/openai");
        bases.put("groq", "https://api.groq.com/openai/v1");
        bases.put("video", "https://generativelanguage.googleapis.com/v1beta/interactions");
    }
    /** For tests: talk to another address. */
    public Cloud at(String name, String url) { bases.put(name, url); return this; }

    /** The start of the last raw answer, for the tests. */
    public volatile String odd = "";
    private String pinned;
    /** For tests: use exactly this model. */
    public Cloud pin(String model) { pinned = model; return this; }

    public boolean configured() { for (String p : PROVIDERS) if (has(p)) return true; return false; }
    public boolean has(String provider) { String k = keys.key(provider); return k != null && !k.isEmpty(); }
    public synchronized void forgetTrouble() { resting.clear(); have.clear(); why = ""; }

    private boolean awake(String name) { Long until = resting.get(name); return until == null || System.currentTimeMillis() >= until; }
    private void rest(String name, long seconds) { resting.put(name, System.currentTimeMillis() + seconds * 1000); }

    /** Milliseconds until a resting model for this job is usable again; 0 if one is ready or none exists. */
    public synchronized long nextIn(String job) {
        long best = Long.MAX_VALUE, now = System.currentTimeMillis();
        if (pinned != null) return Math.max(0, (resting.containsKey(pinned) ? resting.get(pinned) : 0) - now);
        for (String p : PROVIDERS) if (has(p) && MODELS.get(p + " " + job) != null) for (String m : MODELS.get(p + " " + job)) {
            if (have.get(p) != null && !have.get(p).contains(m)) continue;
            long t = Math.max(resting.containsKey(p) ? resting.get(p) : 0, resting.containsKey(m) ? resting.get(m) : 0) - now;
            if (t <= 0) return 0;
            best = Math.min(best, t);
        }
        return best == Long.MAX_VALUE ? 0 : best;
    }

    private synchronized List<String[]> choices(String job) {
        List<String[]> out = new ArrayList<>();
        for (String p : PROVIDERS) {
            String[] want = MODELS.get(p + " " + job);
            if (want == null || !has(p) || !awake(p)) continue;
            if (pinned != null) { if (awake(pinned)) out.add(new String[]{p, pinned}); continue; }
            List<String> can = have.get(p), use = new ArrayList<>();
            for (String m : want) if (can == null || can.contains(m)) use.add(m);
            if (use.isEmpty()) {                                                          // every name we know was retired: take a lookalike
                List<String> like = new ArrayList<>();
                for (String m : can) if (m.matches(p.equals("gemini") ? "gemini-[\\d.]+-flash(?:-lite)?" : ".*(?:gpt-oss|qwen).*")) like.add(m);
                Collections.sort(like, Collections.reverseOrder());
                use.addAll(like.subList(0, Math.min(2, like.size())));
            }
            for (String m : use) if (awake(m)) out.add(new String[]{p, m});
        }
        return out;
    }

    /** Checks a key by asking which models it can use. Throws Refused with the reason if it doesn't work. */
    public void check(String provider, String key) {
        try {
            Answer a = send(bases.get(provider) + "/models", null, provider, key, 15000);
            if (a.code == 400 || a.code == 401 || a.code == 403) throw new Refused("That key wasn't accepted. Copy the whole key and try again.");
            if (a.code != 200) throw new Refused("The key couldn't be checked right now (error " + a.code + "). Try again in a minute.");
            List<String> l = new ArrayList<>();
            for (Object o : Json.list(Json.object(a.body).get("data"))) l.add(Json.str(Json.map(o), "id", "").replaceFirst("^models/", ""));
            synchronized (this) { if (!l.isEmpty()) have.put(provider, l); resting.clear(); }
        } catch (IOException | IllegalArgumentException e) { throw new Refused("I couldn't reach the internet to check that key."); }
    }
    private void discover() {
        if (pinned == null) for (String p : PROVIDERS) if (has(p) && !have.containsKey(p)) { try { check(p, keys.key(p)); } catch (Refused ignored) { } }
    }

    static final class Answer { int code; String body; }
    private static Answer send(String url, String json, String provider, String key, int timeout) throws IOException { return send(url, json == null ? null : json.getBytes(Link.UTF8), "application/json", provider, key, timeout); }
    private static Answer send(String url, byte[] b, String type, String provider, String key, int timeout) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        boolean whole = false;
        try {
            c.setConnectTimeout(10000);
            c.setReadTimeout(timeout);
            c.setInstanceFollowRedirects(false);                                          // a key never follows a redirect somewhere else
            if (url.endsWith("/interactions")) c.setRequestProperty("x-goog-api-key", key); else c.setRequestProperty("Authorization", "Bearer " + key);
            c.setRequestProperty("User-Agent", "Veyro-Android");
            if (b != null) {
                c.setDoOutput(true);
                c.setRequestProperty("Content-Type", type);
                c.setFixedLengthStreamingMode(b.length);
                c.getOutputStream().write(b);
            }
            Answer a = new Answer();
            a.code = c.getResponseCode();
            InputStream in = a.code >= 400 ? c.getErrorStream() : c.getInputStream();
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            if (in != null) for (int n; (n = in.read(buf)) > 0 && o.size() < 4_000_000; ) o.write(buf, 0, n);
            a.body = new String(o.toByteArray(), Link.UTF8);
            if (in != null) in.close();
            whole = true;
            return a;
        } finally { if (!whole) c.disconnect(); }                                          // a line that ended well is kept for the next question, which saves a good part of a second
    }

    private synchronized void trouble(String provider, String model, Answer a) {
        String name = provider.equals("gemini") ? "Gemini" : "Groq";
        if (a.code == 429) {
            boolean day = Text.p("per ?day|RPD|TPD|daily").matcher(a.body).find();
            rest(model, day ? 3600 : 25);
            why = day ? "Today's free " + name + " allowance is used up. It comes back tomorrow." : name + " is busy for a few seconds. Try again shortly.";
        } else if (a.code == 401 || a.code == 403) { rest(provider, 600); why = name + " didn't accept your key. Check it on the You page."; }
        else if (a.code == 400 || a.code == 404 || a.code == 410) { rest(model, 86400); why = name + " doesn't offer the model I tried."; }
        else { rest(model, 30); why = name + " has a problem right now. Try again in a minute."; }
    }

    public static Map<String, Object> message(String role, Object content) { Map<String, Object> m = new LinkedHashMap<>(); m.put("role", role); m.put("content", content); return m; }

    /** The first available model's answer. Throws Refused, with a plain reason, when none could. */
    public String chat(List<Map<String, Object>> messages, boolean json, String job, int most) {
        if (!configured()) throw new Refused("My AI brain isn't set up yet. Open the You page and add your free key.");
        discover();
        for (String[] pm : choices(job)) {
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("model", pm[1]); body.put("messages", messages); body.put("max_tokens", most); body.put("temperature", json ? 0.3 : 0.4); body.put("reasoning_effort", "low");
            if (json) body.put("response_format", Collections.singletonMap("type", "json_object"));
            for (int attempt = 0; attempt < 2; attempt++) {
                try {
                    Answer a = send(bases.get(pm[0]) + "/chat/completions", Json.write(body), pm[0], keys.key(pm[0]), pinned != null ? 300000 : job.equals("vision") || job.equals("sound") ? 45000 : 25000);
                    if (a.code == 400 && attempt == 0) { body.remove("reasoning_effort"); body.remove("response_format"); continue; }
                    if (a.code != 200) { odd = a.code + " " + (a.body.length() > 300 ? a.body.substring(0, 300) : a.body); trouble(pm[0], pm[1], a); break; }
                    odd = a.body.length() > 300 ? a.body.substring(0, 300) : a.body;
                    List<Object> c = Json.list(Json.object(a.body).get("choices"));
                    String text = c.isEmpty() ? "" : Json.str(Json.map(Json.map(c.get(0)).get("message")), "content", "").trim();
                    if (!text.isEmpty()) return text;
                    break;
                } catch (IOException e) { why = "I can't reach the internet right now, so only my built-in commands work."; if (e instanceof java.net.UnknownHostException) throw new Refused(why); break; }
                  catch (IllegalArgumentException e) { if (odd.isEmpty()) odd = String.valueOf(e.getMessage()); why = "The answer came back broken. Try again."; break; }
            }
        }
        throw new Refused(why.isEmpty() ? "No free AI model is available right now." : why);
    }

    /** Words from a recording, by Groq's free Whisper: good with mixed Hindi and English. */
    public String transcribe(byte[] wav) {
        String t = transcribe(wav, "");
        return Script.foreign(t) ? transcribe(wav, "hi") : t;                             // Whisper likes to write Hindi as Urdu when it may choose
    }
    /** Only the words of a recording, in letters you'd type them in. For when the live transcription wrote them in others. */
    public String write(byte[] wav) {
        if (has("groq")) try { String t = transcribe(wav, "hi"); if (!t.isEmpty() && !Script.foreign(t)) return t; } catch (Refused ignored) { }
        Map<String, Object> words = new LinkedHashMap<>(), sound = new LinkedHashMap<>(), data = new LinkedHashMap<>();
        words.put("type", "text"); words.put("text", "Write down what is said, word for word, and nothing else. The speaker is Indian and speaks English, Hindi or both. English and mixed sentences in Latin letters, pure Hindi in Devanagari. Never Arabic letters. The app's name is Veyro. If nobody speaks, answer with a single dash.");
        data.put("data", java.util.Base64.getEncoder().encodeToString(wav)); data.put("format", "wav");
        sound.put("type", "input_audio"); sound.put("input_audio", data);
        String t = chat(Collections.singletonList(message("user", Arrays.<Object>asList(words, sound))), false, "sound", 400).trim();
        return t.equals("-") || Script.foreign(t) ? "" : t;
    }
    private String transcribe(byte[] wav, String language) {
        if (!has("groq")) throw new Refused("I need a free Groq key for that.");
        String edge = "veyro" + Long.toHexString(System.nanoTime());
        java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream();
        try {
            for (String[] f : new String[][]{{"language", language}, {"model", "whisper-large-v3-turbo"}, {"response_format", "json"}, {"temperature", "0"}, {"prompt", "Veyro, WhatsApp kholo aur message bhejo. YouTube, Google, reels."}})
                if (!f[1].isEmpty()) o.write(("--" + edge + "\r\nContent-Disposition: form-data; name=\"" + f[0] + "\"\r\n\r\n" + f[1] + "\r\n").getBytes(Link.UTF8));
            o.write(("--" + edge + "\r\nContent-Disposition: form-data; name=\"file\"; filename=\"request.wav\"\r\nContent-Type: audio/wav\r\n\r\n").getBytes(Link.UTF8));
            o.write(wav);
            o.write(("\r\n--" + edge + "--\r\n").getBytes(Link.UTF8));
            Answer a = send(bases.get("groq") + "/audio/transcriptions", o.toByteArray(), "multipart/form-data; boundary=" + edge, "groq", keys.key("groq"), 30000);
            if (a.code != 200) { odd = a.code + " " + a.body; trouble("groq", "whisper", a); throw new Refused(why); }
            return Json.str(Json.object(a.body), "text", "").trim();
        } catch (IOException e) { throw new Refused("I can't reach the internet right now."); } catch (IllegalArgumentException e) { throw new Refused("The answer came back broken. Try again."); }
    }

    /** Ask about one picture (JPEG, base64). */
    public String look(String question, String jpeg, String system) {
        if (!has("gemini")) throw new Refused("Looking at the screen needs a free Gemini key. Add it on the You page.");
        Map<String, Object> t = new LinkedHashMap<>(), i = new LinkedHashMap<>();
        t.put("type", "text"); t.put("text", question);
        i.put("type", "image_url"); i.put("image_url", Collections.singletonMap("url", "data:image/jpeg;base64," + jpeg));
        return chat(Arrays.asList(message("system", system), message("user", Arrays.<Object>asList(t, i))), false, "vision", 1500);
    }

    /** Gemini watches a public YouTube video, picture and sound, and answers. */
    public String watch(String url, String question) {
        if (!has("gemini")) throw new Refused("Watching videos needs a free Gemini key. Add it on the You page.");
        discover();
        for (String[] pm : choices("vision")) {
            if (!pm[0].equals("gemini")) continue;
            Map<String, Object> t = new LinkedHashMap<>(), v = new LinkedHashMap<>(), body = new LinkedHashMap<>();
            t.put("type", "text"); t.put("text", question);
            v.put("type", "video"); v.put("uri", url);
            body.put("model", pm[1]); body.put("store", false); body.put("input", Arrays.<Object>asList(t, v));
            try {
                Answer a = send(bases.get("video"), Json.write(body), "gemini", keys.key("gemini"), 150000);
                if (a.code != 200) { trouble(pm[0], pm[1], a); continue; }
                String text = words(Json.parse(a.body));
                if (!text.isEmpty()) return text;
            } catch (IOException e) { why = "I couldn't reach the internet, or the video took too long."; } catch (IllegalArgumentException e) { why = "The answer came back broken. Try again."; }
        }
        throw new Refused(why.isEmpty() ? "Gemini couldn't watch that video. It has to be public." : why);
    }
    /** The model's words, wherever the reply keeps them. */
    static String words(Object reply) {
        String direct = Json.str(Json.map(reply), "output_text", "");
        if (!direct.isEmpty()) return direct.trim();
        StringBuilder b = new StringBuilder();
        walk(reply, false, b);
        return b.toString().trim();
    }
    private static void walk(Object n, boolean in, StringBuilder b) {
        if (n instanceof List) { for (Object o : (List<?>) n) walk(o, in, b); return; }
        if (!(n instanceof Map)) return;
        Map<String, Object> m = Json.map(n);
        String kind = Json.str(m, "type", "");
        if (kind.equals("thought") || kind.equals("user_input")) return;
        boolean now = in || kind.equals("model_output") || "model".equals(m.get("role"));
        if (now && m.get("text") instanceof String) b.append(b.length() > 0 ? "\n" : "").append(m.get("text"));
        for (Map.Entry<String, Object> e : m.entrySet()) if (!e.getKey().equals("input")) walk(e.getValue(), now || e.getKey().equals("outputs") || e.getKey().equals("output"), b);
    }
}
