package in.veyro.app;

import android.util.Base64;
import in.veyro.core.Act;
import in.veyro.core.Refused;
import java.util.Map;

/**
 * What's on the screen, seen the best way this phone allows: a page in Veyro's own browser, its hands, the phone's assistant view, or a screen share you agreed to.
 * Screens with a password box, and banking or payment apps, stay private. Worker thread.
 */
final class Eyes {
    private Eyes() {}
    static final class Sight { String words = "", note = ""; byte[] jpeg; }
    private static volatile Hands.Seen last;
    private static volatile long at;

    private static boolean assistant() { return Assistant.on() && (Overlay.allowed(App.get()) || !MainActivity.visible); }
    static boolean able() { return Hands.able() || assistant() || Look.on(); }
    /** Android's own question. The answer comes to Talk.allowed. */
    static void ask() { App.MAIN.post(() -> LookActivity.stay(App.get())); }
    static void shut() { Look.end(); }
    static volatile boolean refused;
    static final String NO = "To see that, I need your yes to Android's question. If you make me your assistant app on the You page, I don't have to ask again.";
    /** Worker thread: puts Android's question and waits for your answer. After a yes the screen can be seen until shut(). */
    static boolean allowed() {
        if (able()) return true;
        refused = false;
        Job.status("Allow me to see the screen");
        ask();
        for (int i = 0; i < 180 && !able() && !refused; i++) { if (Job.stopped()) throw new Refused("Stopped."); Hands.rest(250); }
        if (!able()) return false;
        Hands.rest(900);                                                                  // the question fades out first
        return true;
    }

    /** words: also everything written on it, numbered for tapping. */
    static Sight look(boolean words) {
        Sight s = new Sight();
        Hands.Seen x;
        String extra = "";
        if (Hands.able()) {
            x = Hands.look();
            check(x);
            s.jpeg = Hands.shot(1100, 62);
        } else if (assistant()) {
            Assistant.Sight a = Assistant.look();
            if (a == null) { if (Look.on()) return shared(s); throw new Refused("Android didn't show me the screen just now."); }
            x = a.seen == null ? new Hands.Seen() : a.seen;
            check(x);
            s.jpeg = a.picture == null || x.unsure ? null : Hands.jpeg(a.picture, 1100, 62);
            if (s.jpeg == null && x.items.isEmpty()) throw new Refused("This app keeps its screen private, so I can't look at it.");
            if (!a.url.isEmpty()) extra = "Address of the page: " + a.url + "\n";
        } else if (Look.on()) return shared(s);
        else throw new Refused(Doer.NEEDS);
        last = x;
        at = System.currentTimeMillis();
        if (words) s.words = extra + x.lines(6000);
        return s;
    }
    private static Sight shared(Sight s) { s.jpeg = Look.frame(); if (s.jpeg == null) throw new Refused("The shared screen didn't give me a picture."); return s; }
    private static void check(Hands.Seen x) {
        if (x.secret) throw new Refused("There's a password box on this screen, so I'm not looking.");
        Hands.guard(x);
    }

    /** One tap, some typing or a scroll, and what the screen looks like after it. */
    static Sight touch(String what, Map<String, Object> a) {
        String said;
        if (what.equals("scroll")) said = Hands.swipe(Talk.str(a, "way").isEmpty() ? "down" : Talk.str(a, "way")) ? "Scrolled." : "It doesn't scroll any further that way.";
        else if (what.equals("type")) {
            said = Skills.step(new Act("type_into", "text", Talk.str(a, "text"), "field", Talk.str(a, "into")));
            if (Boolean.TRUE.equals(a.get("enter"))) { Hands.Item box = null; for (Hands.Item i : Hands.look().items) if (i.type && (box == null || i.text.equals(Talk.str(a, "text")))) box = i; said = box != null && Hands.enter(box) ? "Typed and submitted." : "Typed it, but there's no enter key. Tap a send or search button."; }
        } else {
            String t = Talk.str(a, "target").replaceAll("\\.0$|[\\[\\]#]", "");
            Hands.Seen s = last;
            if (t.matches("\\d{1,3}") && s != null && System.currentTimeMillis() - at < 90_000 && Integer.parseInt(t) >= 1 && Integer.parseInt(t) <= s.items.size()) {
                Hands.Item i = s.items.get(Integer.parseInt(t) - 1), now = null;
                for (Hands.Item n : Hands.look().items) if (n.text.equals(i.text) && n.kind.equals(i.kind) && (now == null || near(n, i) < near(now, i))) now = n;       // the list may have moved since
                if (now == null) throw new Refused("That's not on the screen any more. Look again.");
                said = Skills.tapSafely(now) ? "Tapped" + (now.text.isEmpty() ? "." : " " + (now.text.length() > 40 ? now.text.substring(0, 40) : now.text) + ".") : "The tap didn't arrive.";
            } else said = Skills.step(new Act("click_on", "target", t));
        }
        Hands.settle(2500);
        Sight s;
        try { s = look(true); } catch (Refused e) { s = new Sight(); s.words = e.getMessage(); }
        if (s.words.split("\n").length > 5) s.jpeg = null;                                // the words say enough
        s.note = said;
        return s;
    }
    private static int near(Hands.Item a, Hands.Item b) { return Math.abs(a.box.centerX() - b.box.centerX()) + Math.abs(a.box.centerY() - b.box.centerY()); }

    /** Veyro's pointer goes there and stays a moment, so you can see where to tap. */
    static Object point(int x, int y) {
        if (!Overlay.allowed(App.get())) return Talk.one("error", "Veyro isn't allowed to draw over other apps, so it can't point. Describe the spot instead.");
        android.graphics.Point s = new android.graphics.Point();
        Overlay.windows().getDefaultDisplay().getRealSize(s);
        Pointer.show(s.x * Math.max(0, Math.min(1000, x)) / 1000f, s.y * Math.max(0, Math.min(1000, y)) / 1000f);
        return Talk.one("result", "Your pointer is on that spot now.");
    }
    static byte[] bytes(String b64) { return b64 == null ? null : Base64.decode(b64, Base64.DEFAULT); }
}
