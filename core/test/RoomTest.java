import in.veyro.core.*;
import com.sun.net.httpserver.*;
import java.io.File;
import java.net.InetSocketAddress;
import java.util.*;

/** Two phones, one code, and a pretend message board between them. */
public class RoomTest {
    static int n = 0;
    static void check(String name, boolean ok, Object got) { n++; if (!ok) { System.out.println("FAILED " + name + ": " + got); System.exit(1); } }
    static long now;
    public static void main(String[] a) throws Exception {
        Calendar c = Calendar.getInstance(); c.clear(); c.set(2026, 11, 28, 18, 0); now = c.getTimeInMillis();
        final Map<String, List<String>> board = new HashMap<>();
        HttpServer s = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        s.createContext("/", x -> {
            String p = x.getRequestURI().getPath().substring(1); StringBuilder o = new StringBuilder();
            if (x.getRequestMethod().equals("POST")) { board.computeIfAbsent(p, k -> new ArrayList<>()).add(new String(x.getRequestBody().readAllBytes(), "UTF-8")); o.append("{}"); }
            else { o.append("{\"id\":\"x\",\"time\":1,\"event\":\"open\",\"topic\":\"t\"}\n"); for (String m : board.getOrDefault(p.replace("/json", ""), new ArrayList<>())) o.append("{\"id\":\"y\",\"time\":2,\"event\":\"message\",\"topic\":\"t\",\"message\":\"").append(m).append("\"}\n"); }
            byte[] b = o.toString().getBytes("UTF-8"); x.sendResponseHeaders(200, b.length); x.getResponseBody().write(b); x.close();
        });
        s.start();
        Understander.Clock clock = () -> now;
        File f1 = File.createTempFile("room", ".json"), f2 = File.createTempFile("room", ".json"); f1.delete(); f2.delete();
        Room me = new Room(f1, clock), you = new Room(f2, clock);
        me.base = you.base = "http://127.0.0.1:" + s.getAddress().getPort();
        String code = Room.code();
        check("a code", code.matches("[A-HJ-NP-Z2-9]{8}") && Room.find("Study with me! Open Veyro and say: join " + Room.pretty(code) + ". 25 minutes").equals(code), code);
        check("found in any words", Room.find("join abcd efg2").equals("ABCDEFG2") && Room.find("join K7MP Q2XA").equals("K7MPQ2XA") && Room.find("hello there").isEmpty() && Room.find("start a study session").isEmpty(), Room.find("start a study session"));
        me.with(code); me.tell(code, "start", "Ansh", 25, now);
        List<Room.Note> l = you.hear(code);
        check("the friend finds the round", l.size() == 1 && l.get(0).kind.equals("start") && l.get(0).minutes == 25 && l.get(0).name.equals("Ansh") && l.get(0).at == now, l.size());
        you.with(code); you.tell(code, "join", "Rahul", 25, now);
        check("and I see that he joined, but not my own notes", me.hear(code).size() == 1 && me.friends().get(0).name.equals("Rahul"), me.friends().get(0).name);
        check("nobody else can read it", !board.toString().contains("Ansh") && !board.keySet().toString().contains(code) && me.hear("ZZZZZZZ9").isEmpty(), board);
        for (int d = 0; d < 3; d++) {
            me.done(code); me.tell(code, "done", "Ansh", 25, now); you.done(code); you.tell(code, "done", "Rahul", 25, now); me.hear(code); you.hear(code);
            check("streak " + (d + 1), me.friends().get(0).streak == d + 1 && you.friends().get(0).streak == d + 1 && me.friends().get(0).themToday, me.friends().get(0).streak);
            now += 86_400_000L;
        }
        check("still there the next morning", me.friends().get(0).streak == 3 && !me.friends().get(0).meToday, me.friends().get(0).streak);
        now += 86_400_000L; check("gone after a missed day", me.friends().get(0).streak == 0, me.friends().get(0).streak);
        me = new Room(f1, clock); check("kept", me.friends().size() == 1 && me.now().equals(code), me.now());
        me.leave(); me.forget(code); check("forgotten", me.friends().isEmpty() && me.now().isEmpty(), "");
        s.stop(0);
        System.out.println("ALL " + n + " ROOM TESTS PASSED");
    }
}
