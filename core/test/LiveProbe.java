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
        Live.Setup s = new Live.Setup(); s.key = fake; s.system = "You are Veyro"; s.voice = "Fola"; s.functions = LiveTools.functions(true, true, true);
        java.lang.reflect.Method m = Live.class.getDeclaredMethod("setup", String.class); m.setAccessible(true);
        Live.Ear none = new Live.Ear() { public void ready(boolean f) { System.out.println("ready"); } public void voice(byte[] p) { } public void mine(String t) { } public void hers(String t) { } public void cut() { } public void over() { } public void call(String i, String n, Map<String, Object> x) { } public void dropped(List<String> i) { } public void closed(String k, String w) { System.out.println("== the app would say: " + k + ", " + w); } };
        Live l = new Live(s, none);
        for (int plain = 0; plain < 4; plain++) { l.plain = plain; go("our setup, level " + plain, Collections.singletonMap("x-goog-api-key", fake), m.invoke(l, "gemini-4-live")); }
        Map<String, Object> odd = new LinkedHashMap<>(); odd.put("model", "models/gemini-4-live"); odd.put("nonsenseField", 1);
        go("a wrong setting", Collections.singletonMap("x-goog-api-key", fake), odd);
        go("no key", Collections.emptyMap(), odd);
        go("a wrong model", Collections.singletonMap("x-goog-api-key", fake), Collections.singletonMap("model", "models/no-such-model"));
        l.start(); Thread.sleep(9000); System.out.println("last: " + l.last);
        java.net.HttpURLConnection c = (java.net.HttpURLConnection) new java.net.URL("https://generativelanguage.googleapis.com/v1beta/models?pageSize=1000").openConnection();
        c.setRequestProperty("x-goog-api-key", fake); System.out.println("models: " + c.getResponseCode() + " " + new String(c.getErrorStream().readAllBytes()).replaceAll("\\s+", " "));
        c = (java.net.HttpURLConnection) new java.net.URL("https://generativelanguage.googleapis.com/$discovery/rest?version=v1beta").openConnection();
        System.out.println("discovery: " + c.getResponseCode());
        if (c.getResponseCode() == 200) { String d = new String(c.getInputStream().readAllBytes(), "UTF-8"); for (String k : new String[]{"BidiGenerateContentSetup", "RealtimeInputConfig", "AutomaticActivityDetection", "ContextWindowCompressionConfig", "SessionResumptionConfig", "AudioTranscriptionConfig", "SpeechConfig", "FunctionDeclaration", "FunctionResponse", "BidiGenerateContentRealtimeInput", "BidiGenerateContentServerContent"}) { int i = d.indexOf("\"" + k + "\": {"); System.out.println(k + ": " + (i < 0 ? "not there" : d.substring(i, Math.min(d.length(), i + 2600)).replaceAll("\\s+", " "))); } }
        System.exit(0);
    }
}
