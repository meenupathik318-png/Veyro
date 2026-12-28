package in.veyro.app;

import in.veyro.core.Json;
import in.veyro.core.Link;
import in.veyro.core.Refused;
import in.veyro.core.SyncBook;
import in.veyro.core.Understander;
import java.io.File;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;

/** The paired PC: a short connection whenever something changed, never a permanent one. Works on the same Wi-Fi only. */
final class PcLink {
    private final App app;
    private final Understander.Clock clock = new Understander.Clock() { @Override public long now() { return System.currentTimeMillis(); } };
    private SyncBook book;
    private Link.Pc pc;
    private boolean read;
    private long notBefore;
    volatile String state = "";
    private final Runnable go = new Runnable() { @Override public void run() { App.WORK.execute(new Runnable() { @Override public void run() { sync(); } }); } };

    PcLink(App a) { app = a; }

    synchronized Link.Pc pc() {
        if (!read) {
            read = true;
            String s = app.keys.get("pc");
            if (!s.isEmpty()) { Map<String, Object> m = Json.object(s); pc = new Link.Pc(Json.str(m, "host", ""), (int) Json.num(m, "port", 0), Json.str(m, "fp", ""), Json.str(m, "id", ""), Json.str(m, "key", ""), Json.str(m, "name", "PC")); }
        }
        return pc;
    }
    private synchronized void keep(Link.Pc p) {
        pc = p;
        read = true;
        if (p == null) { app.keys.put("pc", ""); return; }
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("host", p.host); m.put("port", (long) p.port); m.put("fp", p.fingerprint); m.put("id", p.id); m.put("key", p.key); m.put("name", p.name);
        app.keys.put("pc", Json.write(m));
    }
    private synchronized SyncBook book() { if (book == null) book = new SyncBook(new File(app.getFilesDir(), "sync.json"), app.store, app.focus, clock); return book; }

    /** Worker thread. Pairs from a scanned link or a typed code. */
    void pair(String linkOrCode, String host) throws IOException {
        String me = android.os.Build.MODEL;
        String[] at = host.trim().split(":");
        keep(linkOrCode.startsWith("veyro://") ? Link.pair(linkOrCode, me, clock) : Link.pair(at[0], at.length > 1 ? Integer.parseInt(at[1]) : 8766, linkOrCode, null, me, clock));
        notBefore = 0;
        sync();
    }
    void unpair() { keep(null); state = ""; app.tell(); }

    /** Something changed here, or the app was opened. */
    void soon(boolean asked) {
        if (pc() == null) return;
        if (asked) notBefore = 0;
        if (System.currentTimeMillis() < notBefore) return;
        App.MAIN.removeCallbacks(go);
        App.MAIN.postDelayed(go, asked ? 0 : 1200);
    }

    private void sync() {
        Link.Pc p = pc();
        if (p == null) return;
        try (Link l = Link.connect(p, clock)) {
            l.focus(app.focus);
            l.sync(book());
            state = "Up to date, " + java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT).format(new java.util.Date());
            notBefore = System.currentTimeMillis() + 1500;
            Alarms.next(app);
        } catch (Refused e) { state = e.getMessage(); notBefore = System.currentTimeMillis() + 60_000; }
          catch (IOException e) { state = "Not reachable. The PC must be on, with Veyro open and on the same Wi-Fi."; notBefore = System.currentTimeMillis() + 60_000; }
        app.tell();
    }

    /** Worker thread. */
    String command(String text) {
        Link.Pc p = pc();
        if (p == null) throw new Refused("No PC is paired yet. Pair it on the You page.");
        try (Link l = Link.connect(p, clock)) { return l.command(text); }
        catch (IOException e) { throw new Refused("I can't reach your PC. It must be on, with Veyro open and on the same Wi-Fi."); }
    }
}
