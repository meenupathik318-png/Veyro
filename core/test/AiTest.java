import com.sun.net.httpserver.*;
import in.veyro.core.*;
import java.net.InetSocketAddress;
import java.util.*;

/** The AI brain against a pretend provider: good answers, broken ones, used-up allowances. */
public class AiTest {
    static Deque<Object[]> next = new ArrayDeque<>();
    static List<String> asked = new ArrayList<>();
    static int n = 0;
    static void check(String name, boolean ok, Object got) { n++; if (!ok) { System.out.println("FAILED " + name + ": " + got); System.exit(1); } }
    static String say(String content) { return Json.write(Collections.singletonMap("choices", Arrays.asList(Collections.singletonMap("message", Collections.singletonMap("content", content))))); }
    static byte[] dns(String host) {
        java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream(); o.write(7); o.write(9); o.write(1); for (int i = 0; i < 2; i++) o.write(0); o.write(1); for (int i = 0; i < 6; i++) o.write(0);
        for (String l : host.split("\\.")) { o.write(l.length()); for (char c : l.toCharArray()) o.write(c); } o.write(0); o.write(0); o.write(1); o.write(0); o.write(1); return o.toByteArray();
    }
    public static void main(String[] a) throws Exception {
        HttpServer s = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        s.createContext("/", x -> {
            String body = new String(x.getRequestBody().readAllBytes(), "ISO-8859-1"), path = x.getRequestURI().getPath();
            Object[] r = path.endsWith("/models") ? new Object[]{"good-key-good-key-good".equals(String.valueOf(x.getRequestHeaders().getFirst("Authorization")).replace("Bearer ", "")) ? 200 : 401, "{\"data\":[{\"id\":\"models/gemini-3.5-flash-lite\"},{\"id\":\"models/gemini-3.8-flash\"}]}"} : next.poll();
            if (!path.endsWith("/models")) asked.add(body);
            byte[] b = ((String) r[1]).getBytes("UTF-8"); x.sendResponseHeaders((Integer) r[0], b.length); x.getResponseBody().write(b); x.close();
        });
        s.start();
        String at = "http://127.0.0.1:" + s.getAddress().getPort();
        Cloud c = new Cloud(p -> p.equals("gemini") ? "good-key-good-key-good" : null).at("gemini", at).at("video", at + "/interactions");
        Persona p = new Persona(c);
        next.add(new Object[]{200, say("{\"actions\": [], \"say\": \"Tokyo.\"}")});
        Persona.Reply r = p.think("what is the capital of japan", "Focus session: 12 min left");
        check("answers", r.say.equals("Tokyo.") && r.acts.isEmpty(), r.say);
        check("context is sent", asked.get(0).contains("12 min left") && asked.get(0).contains("gemini-3.5-flash-lite"), asked);
        p.note("what is the capital of japan", "Tokyo.");
        next.add(new Object[]{200, say("```json\n{\"actions\": [{\"tool\":\"start_focus\",\"args\":{\"minutes\":15.0,\"strict\":\"mega\"}},{\"tool\":\"format_phone\",\"args\":{}},{\"tool\":\"set_volume\",\"args\":{\"level\":900}},{\"tool\":\"torch\",\"args\":{}}], \"say\": \"Shuru.\"}\n```")});
        r = p.think("haan laga do", "");
        check("only safe, complete actions", r.acts.toString().equals("[start_focus{minutes=15}]"), r.acts);
        check("remembers the conversation", asked.get(1).contains("Tokyo."), "");
        next.add(new Object[]{200, say("Just plain words, no JSON.")});
        check("plain words are fine", p.think("hi", "").say.startsWith("Just plain words"), "");
        next.add(new Object[]{400, "no reasoning_effort"}); next.add(new Object[]{200, say("{\"actions\":[],\"say\":\"ok\"}")});
        check("asks again plainly", p.think("x", "").say.equals("ok") && !asked.get(asked.size() - 1).contains("reasoning_effort"), "");
        next.add(new Object[]{429, "GenerateRequestsPerDay limit"}); next.add(new Object[]{200, say("{\"actions\":[],\"say\":\"from the second model\"}")});
        check("moves to the next model", p.think("x", "").say.contains("second") && asked.get(asked.size() - 1).contains("gemini-3.8-flash"), "");
        next.add(new Object[]{429, "per day"});
        String why = ""; try { p.think("x", ""); } catch (Refused e) { why = e.getMessage(); }
        check("says the allowance is used up", why.contains("tomorrow"), why);
        c.forgetTrouble();
        next.add(new Object[]{200, "{\"outputs\":[{\"type\":\"thought\",\"text\":\"hmm\"},{\"type\":\"text\",\"text\":\"It is about cats.\"}]}"});
        check("video", c.watch("https://www.youtube.com/watch?v=abcdefghijk", "sum up").equals("It is about cats."), "");
        next.add(new Object[]{200, say("A login page.")});
        check("picture", c.look("what is this", "AAAA", "sys").equals("A login page.") && asked.get(asked.size() - 1).contains("data:image/jpeg;base64,AAAA"), "");
        next.add(new Object[]{200, say("{\"heard\":\"Vero, torch on karo\",\"actions\":[{\"tool\":\"torch\",\"args\":{\"on\":true}}],\"say\":\"Lo, roshni.\",\"speak\":\"लो, रोशनी.\"}")});
        r = p.hear("QUJD", "It is evening");
        check("hears a recording", r.heard.equals("torch on karo") && r.acts.toString().equals("[torch{on=true}]") && r.speak.startsWith("लो") && asked.get(asked.size() - 1).contains("\"input_audio\":{\"data\":\"QUJD\",\"format\":\"wav\"}"), r.heard + r.acts + r.speak);
        next.add(new Object[]{200, say("{\"heard\":\"\",\"actions\":[],\"say\":\"\"}")});
        r = p.hear("QUJD", ""); check("not meant for it", r.heard.isEmpty() && !r.onlyName && r.acts.isEmpty(), r.heard);
        next.add(new Object[]{200, say("{\"heard\":\"Hey Vayro.\",\"actions\":[],\"say\":\"\"}")});
        r = p.hear("QUJD", ""); check("only the name", r.heard.isEmpty() && r.onlyName, r.heard);
        for (String[] w : new String[][]{{"Vero, open WhatsApp", "open WhatsApp"}, {"हे वेयरो, गाना चलाओ", "गाना चलाओ"}, {"very good morning", "very good morning"}, {"Hero ka gaana chalao", "Hero ka gaana chalao"}, {"are vero sun", "sun"}, {"where are you", "where are you"}}) check("name off: " + w[0], Persona.withoutName(w[0]).equals(w[1]), Persona.withoutName(w[0]));
        next.add(new Object[]{200, "{\"text\":\" Vero WhatsApp kholo \"}"});
        Cloud g = new Cloud(k -> k.equals("groq") ? "gsk_x" : null).at("groq", at);
        check("transcribes", g.transcribe(new byte[]{1, 2, 3}).equals("Vero WhatsApp kholo") && asked.get(asked.size() - 1).contains("whisper-large-v3-turbo") && asked.get(asked.size() - 1).contains("filename=\"request.wav\""), asked.get(asked.size() - 1));
        try { c.check("gemini", "wrong"); why = ""; } catch (Refused e) { why = e.getMessage(); } check("bad key", why.contains("wasn't accepted"), why);
        try { new Persona(new Cloud(q -> null)).think("hi", ""); why = ""; } catch (Refused e) { why = e.getMessage(); } check("no key", why.contains("isn't set up"), why);
        s.stop(0);
        // website blocking packets
        byte[] q = dns("m.YouTube.com"), pk = new byte[28 + q.length]; pk[0] = 0x45; pk[3] = (byte) pk.length; pk[9] = 17; pk[12] = 10; pk[15] = 2; pk[16] = 10; pk[19] = 1; pk[20] = 0x30; pk[21] = 0x39; pk[23] = 53; pk[25] = (byte) (8 + q.length); System.arraycopy(q, 0, pk, 28, q.length);
        check("reads a lookup", Arrays.equals(q, DnsFilter.query(pk, pk.length)) && "m.youtube.com".equals(DnsFilter.name(q)), DnsFilter.name(q));
        byte[] no = DnsFilter.refusal(q), back = DnsFilter.packet(pk, no);
        check("answers it", (no[3] & 15) == 3 && no[0] == 7 && back[15] == 1 && back[19] == 2 && back[21] == 53 && back[22] == 0x30 && back[23] == 0x39 && back.length == 28 + no.length, Arrays.toString(back));
        Random rnd = new Random(3);
        for (int i = 0; i < 200000; i++) { byte[] z = pk.clone(); for (int k = 0; k < 4; k++) z[rnd.nextInt(z.length)] = (byte) rnd.nextInt(); byte[] w = DnsFilter.query(z, rnd.nextInt(z.length + 1)); if (w != null && DnsFilter.name(w) != null) DnsFilter.refusal(w); }
        System.out.println(n + " AI and lookup checks passed, 200,000 damaged packets survived");
    }
}
