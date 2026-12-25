import in.veyro.core.*;
import java.io.*;
import java.util.*;

/** A phone without a screen: reads one JSON list per line, does it, prints one JSON answer. The tests drive it. */
public class PhoneSim {
    static long now = -1, shift = 0;
    public static void main(String[] a) throws Exception {
        final File dir = new File(a[0]);
        Understander.Clock clock = () -> (now >= 0 ? now : System.currentTimeMillis()) + shift;
        LocalStore store = null; FocusEngine focus = null; SyncBook book = null; Link link = null; Link.Pc pc = null; Understander mind = null;
        BufferedReader r = new BufferedReader(new InputStreamReader(System.in, "UTF-8"));
        PrintStream out = new PrintStream(System.out, true, "UTF-8");
        for (String line; (line = r.readLine()) != null; ) {
            List<Object> c = Json.list(Json.parse(line));
            String s1 = c.size() > 1 && c.get(1) instanceof String ? (String) c.get(1) : null, s2 = c.size() > 2 && c.get(2) instanceof String ? (String) c.get(2) : null;
            Long n1 = c.size() > 1 && c.get(1) instanceof Long ? (Long) c.get(1) : null;
            Object v = "ok";
            try {
                switch ((String) c.get(0)) {
                    case "clock": now = n1; break;
                    case "shift": shift = n1; break;
                    case "open": store = new LocalStore(new File(dir, "memory.json"), clock); focus = new FocusEngine(new File(dir, "focus.json"), clock);
                        book = new SyncBook(new File(dir, "sync.json"), store, focus, clock); mind = new Understander(store, clock); break;
                    case "pair": pc = Link.pair(s1, "Test phone", clock); v = Arrays.asList(pc.id, pc.fingerprint, pc.key, pc.port); break;
                    case "pair_typed": pc = Link.pair("127.0.0.1", (int) (long) (Long) c.get(2), s1, null, "Test phone", clock); v = pc.fingerprint; break;
                    case "fake_pin": pc = new Link.Pc(pc.host, pc.port, s1, pc.id, pc.key, pc.name); break;
                    case "connect": { link = Link.connect(pc, clock); final FocusEngine f = focus; link.onFocus = f::adopt; v = link.welcome.get("commands"); break; }
                    case "sync": v = (long) link.sync(book); break;
                    case "focus_sync": link.focus(focus); break;
                    case "listen": link.listen((int) (long) n1); break;
                    case "command": v = link.command(s1); break;
                    case "hangup": link.close(); break;
                    case "digest": v = book.digest(); break;
                    case "items": v = book.export(); break;
                    case "remember": v = store.remember(s1); break;
                    case "forget": v = store.forget(s1); break;
                    case "facts": v = store.facts(); break;
                    case "teach": store.teach(s1, s2); break;
                    case "remind": store.addReminder(s1, (Long) c.get(2)); break;
                    case "due": v = store.takeDue(); break;
                    case "log": store.log(s1, s2, true); break;
                    case "talk": v = store.talk(500).size(); break;
                    case "read": { List<Object> l = new ArrayList<>(); for (Act x : mind.read(s1)) l.add(Arrays.asList(x.tool, x.args)); v = l; break; }
                    case "learned": v = mind.learned; break;
                    case "start": focus.start(n1 == null ? null : n1.intValue(), s2, null); break;
                    case "pomodoro": focus.pomodoro(num(c, 1), num(c, 2), num(c, 3), num(c, 4), (String) c.get(5), null); break;
                    case "preset": focus.preset(s1, s2); break;
                    case "stop": focus.stop(); break;
                    case "pause": focus.pause(); break;
                    case "resume": focus.resume(); break;
                    case "skip": focus.skipBreak(); break;
                    case "harden": focus.harden(); break;
                    case "tick": focus.tick(); break;
                    case "mode": focus.setMode(s1); break;
                    case "task": focus.addTask(s1); break;
                    case "done": focus.completeTask(s1, true); break;
                    case "undone": focus.completeTask(s1, false); break;
                    case "drop": focus.removeTask(s1); break;
                    case "block": focus.blockSite(s1); break;
                    case "unblock": focus.unblockSite(s1); break;
                    case "channel": focus.addChannel(s1); break;
                    case "site_blocked": v = focus.isSiteBlocked(s1); break;
                    case "adopt": focus.adopt(c.get(1), ((Number) c.get(2)).doubleValue()); break;
                    case "share": v = focus.share(); break;
                    case "next_change": v = focus.nextChange(); break;
                    case "status": { FocusEngine.Status t = focus.status(); List<Object> tasks = new ArrayList<>(); for (Map<String, Object> x : t.tasks) tasks.add(Arrays.asList(x.get("text"), x.get("done")));
                        v = Arrays.asList(t.mode, t.active, t.active ? t.kind : "", t.active ? t.strict : "", t.phase, t.cycle, t.cycles, t.left, t.sessionLeft, t.paused, t.blocking, t.task, tasks); break; }
                    default: throw new IllegalArgumentException("?" + c.get(0));
                }
            } catch (Refused e) { v = Collections.singletonMap("refused", e.getMessage()); }
              catch (IOException e) { v = Collections.singletonMap("io", String.valueOf(e.getMessage())); }
            out.println(Json.write(v));
        }
    }
    static Integer num(List<Object> c, int i) { return c.get(i) == null ? null : ((Long) c.get(i)).intValue(); }
}
