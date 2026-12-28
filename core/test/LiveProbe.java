import in.veyro.core.*;
import java.util.*;

/** Knocks on Google's real live address with a made-up key: is the handshake right, and what does it say to a wrong key, a wrong setting, a wrong model? */
public class LiveProbe {
    static void go(String name, Map<String, String> head, Object setup) {
        String url = "wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent";
        long t = System.currentTimeMillis();
        try {
            Wire w = new Wire(url, head, 9000);
            System.out.println("== " + name + ": connected after " + (System.currentTimeMillis() - t) + " ms");
            if (setup != null) w.text(Json.write(Collections.singletonMap("setup", setup)));
            while (true) System.out.println("   " + new String(w.read(), "UTF-8"));
        } catch (Wire.Closed e) { System.out.println("== " + name + ": closed " + e.code + " after " + (System.currentTimeMillis() - t) + " ms: " + (e.why.length() > 700 ? e.why.substring(0, 700) : e.why)); }
        catch (Exception e) { System.out.println("== " + name + ": " + e); }
    }
    public static void main(String[] a) throws Exception {
        String fake = "AIzaSyD-0000000000000000000000000000000";
        Live.Setup s = new Live.Setup(); s.key = fake; s.system = "You are Veyro"; s.voice = "Fola"; s.words.add("Treatflix"); s.languages.add("en-IN"); s.languages.add("hi-IN"); s.functions = LiveTools.functions(true, true, true);
        java.lang.reflect.Method m = Live.class.getDeclaredMethod("setup", String.class); m.setAccessible(true);
        System.out.println("functions: " + s.functions.size() + ", " + Json.write(s.functions).length() + " characters");      // 0.6 has many more than 0.5
        Live.Ear none = new Live.Ear() { public void ready(boolean f) { System.out.println("ready"); } public void voice(byte[] p) { } public void mine(String t) { } public void guess(String t) { } public void hers(String t) { } public void cut() { } public void over() { } public void call(String i, String n, Map<String, Object> x) { } public void dropped(List<String> i) { } public void closed(String k, String w) { System.out.println("== the app would say: " + k + ", " + w); } };
        Live l = new Live(s, none);
        for (int plain = 0; plain < 4; plain++) { l.plain = plain; go("our setup, level " + plain, Collections.singletonMap("x-goog-api-key", fake), m.invoke(l, "gemini-4-live")); }
        s.functions = LiveTools.functions(false, false, false); s.system = LiveTools.system(false, "", "", "");
        go("the setup of the version without hands", Collections.singletonMap("x-goog-api-key", fake), m.invoke(new Live(s, none), "gemini-4-live"));
        Map<String, Object> odd = new LinkedHashMap<>(); odd.put("model", "models/gemini-4-live"); odd.put("nonsenseField", 1);
        go("a wrong setting", Collections.singletonMap("x-goog-api-key", fake), odd);
        go("no key", Collections.emptyMap(), odd);
        go("a wrong model", Collections.singletonMap("x-goog-api-key", fake), Collections.singletonMap("model", "models/no-such-model"));
        l.start(); Thread.sleep(9000); System.out.println("last: " + l.last);
        // every kind of message the app sends, checked for names Google doesn't know
        List<String> sent = new ArrayList<>();
        sent.add("{\"realtimeInput\":{\"audio\":{\"data\":\"AAAA\",\"mimeType\":\"audio/pcm;rate=16000\"}}}"); sent.add("{\"realtimeInput\":{\"video\":{\"data\":\"AAAA\",\"mimeType\":\"image/jpeg\"}}}"); sent.add("{\"realtimeInput\":{\"text\":\"hi\"}}"); sent.add("{\"realtimeInput\":{\"audioStreamEnd\":true}}");
        sent.add("{\"toolResponse\":{\"functionResponses\":[{\"id\":\"1\",\"name\":\"look\",\"response\":{\"result\":\"x\"}}]}}"); sent.add("{\"toolResponse\":{\"functionResponses\":[{\"id\":\"1\",\"name\":\"look\",\"response\":{\"result\":\"x\"},\"scheduling\":\"WHEN_IDLE\"}]}}"); sent.add("{\"realtimeInput\":{\"wrongName\":true}}");
        for (String m2 : sent) try { Wire w = new Wire("wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent", Collections.singletonMap("x-goog-api-key", fake), 9000); w.text(m2); while (true) System.out.println("   " + new String(w.read(), "UTF-8")); }
            catch (Wire.Closed e) { System.out.println("== " + m2 + " -> " + e.code + " " + e.why); }
        java.net.HttpURLConnection c = (java.net.HttpURLConnection) new java.net.URL("https://generativelanguage.googleapis.com/$discovery/rest?version=v1beta").openConnection();
        Map<String, Object> d = Json.map(Json.object(new String(c.getInputStream().readAllBytes(), "UTF-8")).get("schemas"));
        for (String k : "BidiGenerateContentSetup|GenerationConfig|ProactivityConfig|HistoryConfig|RealtimeInputConfig|AutomaticActivityDetection|SlidingWindow|SessionResumptionConfig|AudioTranscriptionConfig|SpeechConfig|VoiceConfig|PrebuiltVoiceConfig|FunctionDeclaration|FunctionResponse|FunctionResponsePart|Tool|BidiGenerateContentRealtimeInput|BidiGenerateContentClientContent|BidiGenerateContentServerContent|BidiGenerateContentServerMessage|BidiGenerateContentTranscription|BidiGenerateContentToolCallCancellation|GoAway|SessionResumptionUpdate|ThinkingConfig".split("\\|")) {
            StringBuilder o = new StringBuilder("## " + k + ": ");
            for (Map.Entry<String, Object> e : Json.map(Json.map(d.get(k)).get("properties")).entrySet()) { Map<String, Object> v = Json.map(e.getValue()); o.append(e.getKey()).append(" (").append(v.containsKey("$ref") ? v.get("$ref") : v.get("type")).append(v.get("enum") != null ? " " + v.get("enum") : "").append("), "); }
            System.out.println(o);
        }
        for (String k : "ProactivityConfig|FunctionResponse|FunctionResponsePart|BidiGenerateContentRealtimeInput|AutomaticActivityDetection|PrebuiltVoiceConfig|SlidingWindow|HistoryConfig".split("\\|")) for (Map.Entry<String, Object> e : Json.map(Json.map(d.get(k)).get("properties")).entrySet()) System.out.println("## " + k + "." + e.getKey() + ": " + Json.str(Json.map(e.getValue()), "description", "") + " " + (Json.map(e.getValue()).get("enumDescriptions") == null ? "" : Json.map(e.getValue()).get("enumDescriptions")));
        System.exit(0);
    }
}
