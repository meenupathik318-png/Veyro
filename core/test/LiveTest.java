import in.veyro.core.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;

/** The live conversation against a pretend Google: connecting, talking, functions, interruptions, dropped lines, refusals; and the gate that keeps Veyro from hearing itself. */
public class LiveTest {
    static int n = 0;
    static void check(String name, boolean ok, Object got) { n++; if (!ok) { System.out.println("FAILED " + name + ": " + got); System.exit(1); } }
    static short[] wav(String f) throws IOException { byte[] b = Files.readAllBytes(Paths.get("core/test/assets/" + f)); short[] s = new short[(b.length - 44) / 2]; for (int i = 0; i < s.length; i++) s[i] = (short) ((b[44 + 2 * i] & 255) | b[45 + 2 * i] << 8); return s; }
    static class Ears implements Live.Ear {
        final BlockingQueue<String> log = new LinkedBlockingQueue<>(); volatile int voice; volatile Live live;
        public void ready(boolean first) { log.add("ready " + first); } public void voice(byte[] p) { if (voice == 0) log.add("voice"); voice += p.length; } public void mine(String t) { log.add("mine " + t); } public void guess(String t) { } public void hers(String t) { log.add("hers " + t); }
        public void cut() { log.add("cut"); } public void over() { log.add("over"); } public void dropped(List<String> i) { log.add("dropped " + i); } public void closed(String k, String w) { log.add("closed " + k + " " + w); }
        public void call(String id, String name, Map<String, Object> a) { log.add("call " + name + " " + a); live.answer(id, name, Collections.singletonMap("result", "ok " + name)); }
        String next() throws Exception { String s = log.poll(8, TimeUnit.SECONDS); return s == null ? "nothing" : s; }
    }
    static Live.Setup setup(FakeLive f) { Live.Setup s = new Live.Setup(); s.base = f.base(); s.key = "the-key"; s.system = "You are Veyro"; s.voice = "Fola"; s.functions = LiveTools.functions(true, false, false); return s; }
    static Live start(FakeLive f, Ears e) { Live l = new Live(setup(f), e); e.live = l; l.start(); return l; }
    static void talk(Live l, short[] s) { for (int i = 0; i + 640 <= s.length; i += 640) l.audio(Arrays.copyOfRange(s, i, i + 640)); for (int i = 0; i < 25; i++) l.audio(new short[640]); }

    public static void main(String[] a) throws Exception {
        final byte[] voice = new byte[48000]; new Random(1).nextBytes(voice);
        final List<String> results = Collections.synchronizedList(new ArrayList<>()), texts = Collections.synchronizedList(new ArrayList<>());
        FakeLive.Script good = new FakeLive.Script() {
            @Override public void turn(FakeLive.Line l, double s) { l.heard("open "); l.heard("WhatsApp"); l.call("f1", "open_app", "name", "WhatsApp"); }
            @Override public void result(FakeLive.Line l, String id, String name, Map<String, Object> r) { results.add(id + " " + name + " " + r); l.speak("It's open.", voice); }
            @Override public void text(FakeLive.Line l, String t) { texts.add(t); if (t.equals("drop")) l.hangUp(1006, ""); else if (t.equals("away")) l.send(Collections.singletonMap("goAway", Collections.singletonMap("timeLeft", "10s"))); else if (t.equals("over")) l.interrupted(); else l.speak("You wrote " + t, voice); }
        };
        try (FakeLive f = new FakeLive(good)) {
            Ears e = new Ears();
            Live l = start(f, e);
            talk(l, wav("heard-english.wav"));                                            // before the line is even open
            check("connects", e.next().equals("ready true"), e.log);
            check("hears early words", e.next().equals("mine open ") && e.next().equals("mine WhatsApp"), e.log);
            check("calls a function", e.next().equals("call open_app {name=WhatsApp}"), e.log);
            check("speaks", e.next().equals("hers It's open.") && e.next().equals("voice") && e.next().equals("over") && e.voice == voice.length, e.voice);
            check("the result went back", results.toString().equals("[f1 open_app {result=ok open_app}]"), results);
            check("the key stays out of the address", f.keys.get(0).equals("the-key"), f.keys);
            Map<String, Object> s = f.setups.get(0);
            check("the setup", s.get("model").equals("models/gemini-4-live") && s.toString().contains("responseModalities=[AUDIO]") && s.toString().contains("voiceName=Fola") && s.toString().contains("googleSearch") && s.toString().contains("inputAudioTranscription"), s);
            l.text("over"); check("interrupted", e.next().equals("cut"), e.log);
            l.text("drop"); check("comes back after a dropped line", e.next().equals("ready false"), e.log);
            check("with its memory", f.setups.get(1).get("sessionResumption").toString().equals("{handle=handle-1}"), f.setups.get(1).get("sessionResumption"));
            l.text("away"); l.text("hello"); String x; do x = e.next(); while (!x.equals("ready false") && !x.equals("nothing")); check("moves over when asked", x.equals("ready false") && f.setups.size() == 3, x + f.setups.size());
            l.end(); Thread.sleep(300); check("hangs up", !l.ready(), "");
        }
        // refusals
        final int[] times = {0};
        try (FakeLive f = new FakeLive(new FakeLive.Script() { @Override public Object[] refuse(String k, Map<String, Object> s) { times[0]++; return s.toString().contains("googleSearch") ? new Object[]{1007, "Invalid JSON payload received. Unknown name \"x\""} : null; } })) {
            Ears e = new Ears(); Live l = start(f, e); check("simpler settings", e.next().equals("ready true") && l.plain == 1 && times[0] == 2, e.log + " " + l.plain); l.end();
        }
        // one refused setting takes only itself along, and the languages are the last to go
        for (String[] x : new String[][]{{"googleSearch", "Unknown name \"googleSearch\" at 'setup.tools[1]'", "search,", "[en-IN, hi-IN]"}, {"customVocabulary", "customVocabulary is not supported by this model", "words,", "[en-IN, hi-IN]"}, {"en-IN", "Unsupported language code en-IN: invalid BCP-47", "codes,", "[en-US, hi-IN]"}, {"languageCodes", "languageCodes is not supported", "codes,languages,", ""}, {"voiceName", "Request contains an invalid argument.", "", "[en-IN, hi-IN]"}})
            try (FakeLive f = new FakeLive(new FakeLive.Script() { @Override public Object[] refuse(String k, Map<String, Object> s) { return s.toString().contains(x[0]) ? new Object[]{1007, x[1]} : null; } })) {
                Ears e = new Ears(); Live.Setup s = setup(f); s.languages.addAll(Arrays.asList("en-IN", "hi-IN")); s.words.add("Veyro"); Live l = new Live(s, e); e.live = l; l.start();
                String got = e.next(), last = String.valueOf(f.setups.get(f.setups.size() - 1).get("inputAudioTranscription"));
                check("without " + x[0], got.equals("ready true") && l.less.equals(x[2]) && (x[3].isEmpty() ? !last.contains("languageCodes") : last.contains("languageCodes=" + x[3])), got + " " + l.less + " " + l.plain + " " + last); l.end();
            }
        for (String y : "\u06c1\u0627\u06ba \u0628\u06be\u06cc\u062c \u062f\u0648|\u0627\u0648\u067e\u0646 \u0648\u0627\u0679\u0633 \u0627\u06cc\u067e|\u0a16\u0a4b\u0a32\u0a4b|\u043f\u0440\u0438|\u4f60\u597d".split("\\|")) check("foreign: " + y, Script.foreign(y), "");
        for (String y : "open WhatsApp|WhatsApp \u0916\u094b\u0932\u094b|haan|25|\u0939\u093e\u0901 \u092d\u0947\u091c \u0926\u094b|caf\u00e9|".split("\\|", -1)) check("yours: " + y, !Script.foreign(y), "");
        check("yes in other letters", Boolean.TRUE.equals(Say.yes(Script.quick("\u06c1\u0627\u06ba\u06d4"))) && Boolean.FALSE.equals(Say.yes(Script.quick("\u0646\u06c1\u06cc\u06ba"))) && Script.quick("\u0627\u0648\u067e\u0646 \u0648\u0627\u0679\u0633 \u0627\u06cc\u067e") == null, "");
        try (FakeLive f = new FakeLive(new FakeLive.Script() { @Override public Object[] refuse(String k, Map<String, Object> s) { return s.get("model").equals("models/gemini-9-live") ? null : new Object[]{1008, "models/gemini-4-live is not found for API version v1beta, or is not supported for bidiGenerateContent."}; } })) {
            f.models = "{\"models\":[{\"name\":\"models/gemini-3.8-flash\",\"supportedGenerationMethods\":[\"generateContent\"]},{\"name\":\"models/gemini-9-live\",\"supportedGenerationMethods\":[\"bidiGenerateContent\"]},{\"name\":\"models/gemini-9-live-translate\",\"supportedGenerationMethods\":[\"bidiGenerateContent\"]}]}";
            Ears e = new Ears(); Live l = start(f, e); check("another model", e.next().equals("ready true") && l.model.equals("gemini-9-live"), l.model); l.end();
        }
        try (FakeLive f = new FakeLive(new FakeLive.Script() { @Override public Object[] refuse(String k, Map<String, Object> s) { return new Object[]{1007, "API key not valid. Please pass a valid API key."}; } })) {
            Ears e = new Ears(); start(f, e); String x = e.next(); check("a wrong key", x.startsWith("closed key Google didn't accept"), x);
        }
        try (FakeLive f = new FakeLive(new FakeLive.Script() { @Override public Object[] refuse(String k, Map<String, Object> s) { return new Object[]{1011, "You exceeded your current quota, please check your plan"}; } })) {
            Ears e = new Ears(); start(f, e); String x = e.next(); check("used up", x.startsWith("closed quota"), x);
        }
        { Ears e = new Ears(); Live.Setup s = new Live.Setup(); s.base = "ws://127.0.0.1:9"; s.key = "k"; s.model = "m"; new Live(s, e).start(); String x = e.next(); check("no internet", x.startsWith("closed internet"), x); }

        // only what was meant
        for (String y : "yes|haan|haan bhej do|send it|ok send|yes, send them all|theek hai bhejo|हाँ भेज दो|जी हाँ|bhej do na|go ahead|sab ko bhej do|okay.|yes please".split("\\|")) check("yes: " + y, Boolean.TRUE.equals(Say.yes(y)), Say.yes(y));
        for (String y : "no|don't send|nahi|mat bhejo|rehne do|नहीं|cancel|wait|not now|ruko|nahi yaar|don’t".replace("’", "'").split("\\|")) check("no: " + y, Boolean.FALSE.equals(Say.yes(y)), Say.yes(y));
        for (String y : "done|sent|I've sent it|ho gaya|bhej diya|send kar diya|kar diya|next|okay done|haan ho gaya|हो गया|भेज दिया|I pressed it|sent, next|maine bhej diya|yes|go on".split("\\|")) check("did it: " + y, Boolean.TRUE.equals(Say.did(y)), Say.did(y));
        for (String y : "skip|skip this one|cancel|leave it|rehne do|छोड़ दो".split("\\|")) check("leave it out: " + y, Boolean.FALSE.equals(Say.did(y)), Say.did(y));
        for (String y : "not yet|wait|ruko|bhej do|send it|you send it|kaunsa button|what does it say|nahi hua|tap done|abhi nahi|bhejo".split("\\|")) check("still at it: " + y, Say.did(y) == null, Say.did(y));
        for (String y : "yes but change hi to hello|what does it say|send it to Rahul instead|bhej do papa ko|umm|make it shorter|send money".split("\\|")) check("neither: " + y, Say.yes(y) == null, Say.yes(y));

        // functions to actions
        Object[][] calls = {{"open_app", "{\"name\":\"WhatsApp\"}", "[open_application{name=WhatsApp}]"}, {"set", "{\"what\":\"volume\",\"value\":\"30\"}", "[set_volume{level=30}]"}, {"set", "{\"what\":\"volume\",\"value\":\"up\"}", "[change_volume{delta=20}]"}, {"set", "{\"what\":\"torch\",\"value\":\"on\"}", "[torch{on=true}]"},
            {"set", "{\"what\":\"brightness\",\"value\":\"down 30\"}", "[change_brightness{delta=-30}]"}, {"set", "{\"what\":\"wifi\",\"value\":\"off\"}", "[open_panel{what=wifi}]"}, {"send_message", "{\"who\":\"Amritansh\",\"text\":\"hi kya kar raha hai\"}", "[send_text{who=Amritansh, text=hi kya kar raha hai, app=whatsapp}]"},
            {"focus", "{\"action\":\"start\",\"minutes\":25.0,\"hard\":true}", "[start_focus{minutes=25, strict=hard}]"}, {"memory", "{\"action\":\"remember\",\"text\":\"locker 12\"}", "[remember{fact=locker 12}]"}, {"alarm", "{\"at\":\"6:30\"}", "[set_alarm{at=06:30}]"}, {"remind", "{\"about\":\"call mom\",\"in_seconds\":3600}", "[remind_me{about=call mom, seconds=3600}]"},
            {"look", "{}", "[]"}, {"tap", "{\"target\":4}", "[]"}, {"tap", "{}", "null"}, {"format_phone", "{}", "null"}, {"send_message", "{\"who\":\"X\"}", "null"}, {"key", "{\"which\":\"home\"}", "[show_desktop]"}, {"reels", "{}", "[watch_shorts{count=3}]"}};
        Map<String, Object> egg = new LinkedHashMap<>(), sums = new LinkedHashMap<>(); egg.put("seconds", 420); egg.put("label", "Eggs"); sums.put("seconds", 1500); sums.put("label", "Maths study");
        check("a study timer is always ours", LiveTools.acts("timer", sums).toString().equals("[start_focus{minutes=25}]") && LiveTools.acts("timer", egg).get(0).is("set_timer"), LiveTools.acts("timer", sums));
        for (Object[] c : calls) { String got = String.valueOf(LiveTools.acts((String) c[0], Json.object((String) c[1]))); check(c[0] + " " + c[1], got.equals(c[2]), got); }
        String all = Json.write(LiveTools.functions(true, true, true)), some = Json.write(LiveTools.functions(false, false, false));
        check("what each version offers", all.contains("\"tap\"") && all.contains("\"pc\"") && !all.contains("full_version") && !some.contains("\"tap\"") && some.contains("unread_messages") && some.contains("presses send in each") && !all.contains("presses send in each") && some.contains("full_version") && some.contains("\"job\""), some);
        System.out.println("functions: " + LiveTools.functions(true, true, true).size() + " with hands (" + all.length() / 4 + " tokens or so), " + LiveTools.functions(false, false, false).size() + " without (" + some.length() / 4 + ")");

        String full = LiveTools.system(true, "It is Saturday.", "Always say hi first.", "They: hello"), less = LiveTools.system(false, "It is Saturday.", "", "");
        check("the instructions fit the version", full.contains("send_replies") && full.contains("Always say hi first.") && full.contains("They: hello") && !full.contains("full_version") && less.contains("full_version") && less.contains("they press send themselves") && !less.contains("%s"), less);
        System.out.println("instructions: " + full.length() / 4 + " tokens or so");
        // the gate: speech gets out whole, silence doesn't, and its own voice from the speaker never does
        short[] you = wav("heard-english.wav"), other = wav("heard-hindi.wav");
        for (float back : new float[]{.02f, .1f, .4f, 1.0f, 2.0f}) for (int lag : new int[]{1, 3, 6}) {
            final int[] sent = {0}, paused = {0};
            Gate g = new Gate(0); Gate.Out o = new Gate.Out() { public void send(short[] x) { sent[0]++; } public void pause() { paused[0]++; } };
            Random r = new Random(4); int frames = other.length / 640;
            for (int i = 0; i < 60; i++) g.take(noise(r, 25), 0, o);
            check("silence stays here", sent[0] <= 45 && paused[0] <= 1, sent[0]);
            int before = sent[0], leaked = 0; float[] loud = new float[frames];
            for (int k = 0; k < 3; k++) for (int i = 0; i < frames; i++) {                 // Veyro speaks, three replies long
                short[] v = Arrays.copyOfRange(other, i * 640, i * 640 + 640); loud[i] = Gate.loud(v); float played = 0; for (int j = Math.max(0, i - 8); j <= i; j++) played = Math.max(played, loud[j]);
                short[] m = noise(r, 25); if (i >= lag) for (int j = 0; j < 640; j++) m[j] = clip(m[j] + other[(i - lag) * 640 + j] * back);
                g.take(m, played, o);
            }
            leaked = sent[0] - before;
            check("own voice, echo " + back + " after " + lag * 40 + " ms", leaked == 0, leaked + " frames got out");
            if (back <= .4f) {                                                            // now you speak over it
                g.barged = false; before = sent[0]; int first = -1;
                for (int i = 0; i < Math.min(frames, you.length / 640); i++) {
                    float played = 0; for (int j = Math.max(0, i - 8); j <= i; j++) played = Math.max(played, loud[j]);
                    short[] m = noise(r, 25); for (int j = 0; j < 640; j++) m[j] = clip(m[j] + (i >= lag ? other[(i - lag) * 640 + j] * back : 0) + you[i * 640 + j] * 1.0);
                    g.take(m, played, o); if (g.barged && first < 0) first = i;
                }
                if (back <= .1f) check("you can speak over it, echo " + back, first >= 0, first);
                if (lag == 3) System.out.printf("echo %.2f: spoken over after %s%n", back, first < 0 ? "never" : first * 40 + " ms");
            }
        }
        final int[] c = {0, 0}; Gate g = new Gate(0); Gate.Out o = new Gate.Out() { public void send(short[] x) { c[0]++; } public void pause() { c[1]++; } };
        Random r = new Random(9); for (int i = 0; i < 80; i++) g.take(noise(r, 30), 0, o); int b4 = c[0];
        for (int i = 0; i + 640 <= you.length; i += 640) { short[] m = noise(r, 30); for (int j = 0; j < 640; j++) m[j] = clip(m[j] + you[i + j] * .25); g.take(m, 0, o); }
        check("quiet speech goes out whole", c[0] - b4 >= you.length / 640 * .9, c[0] - b4 + " of " + you.length / 640);
        System.out.println("ALL " + n + " LIVE TESTS PASSED");
        System.exit(0);
    }
    static short clip(double v) { return (short) Math.max(-32768, Math.min(32767, Math.round(v))); }
    static short[] noise(Random r, double loud) { short[] s = new short[640]; for (int i = 0; i < 640; i++) s[i] = (short) (r.nextGaussian() * loud); return s; }
}
