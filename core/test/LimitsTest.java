import in.veyro.core.*;
import java.io.File;
import java.util.*;

/** Reels limits, earned minutes, sleep time, longer focus, and which videos are for studying. */
public class LimitsTest {
    static int n = 0;
    static void check(String name, boolean ok, Object got) { n++; if (!ok) { System.out.println("FAILED " + name + ": " + got); System.exit(1); } }
    static long now;
    static long at(int d, int h, int m) { Calendar c = Calendar.getInstance(); c.clear(); c.set(2026, 11, d, h, m); return c.getTimeInMillis(); }
    public static void main(String[] a) throws Exception {
        Understander.Clock clock = new Understander.Clock() { @Override public long now() { return now; } };
        File f = File.createTempFile("limits", ".json"); f.delete();
        now = at(28, 17, 0);
        Limits l = new Limits(f, clock);
        check("no rules, no limits", l.check() == Limits.FREE && l.left() == -1 && !l.any(), l.check());
        l.daily(10); l.used(300); check("half used", l.check() == Limits.FREE && l.left() == 300, l.left());
        l.used(320); check("spent", l.check() == Limits.SPENT && l.left() == 0, l.left());
        check("five more, twice", l.more() && l.check() == Limits.FREE && l.more() && !l.more(), l.left());
        now = at(29, 7, 0); check("a new day", l.check() == Limits.FREE && l.left() == 600 && l.usedToday() == 0, l.left());
        l.daily(0); l.earns(true); check("nothing earned yet", l.check() == Limits.EARN, l.check());
        check("25 minutes earn 5", l.studied(1500) == 300 && l.check() == Limits.FREE && l.left() == 300, l.left());
        l.used(299); check("one second left", l.check() == Limits.FREE, l.left()); l.used(20); check("used up", l.check() == Limits.EARN && l.bank() == 0, l.bank());
        l = new Limits(f, clock); check("kept", l.earns() && l.bank() == 0, "");
        l.earns(false); l.sleep("22:30", "06:00");
        now = at(29, 22, 29); check("not yet night", l.check() == Limits.FREE, ""); now = at(29, 22, 30); check("night", l.check() == Limits.NIGHT, ""); now = at(30, 5, 59); check("still night", l.check() == Limits.NIGHT, ""); now = at(30, 6, 0); check("morning", l.check() == Limits.FREE, "");
        try { l.sleep("25:00", "06:00"); check("no such time", false, ""); } catch (Refused e) { check("no such time", true, ""); }

        // a longer session, and what it earns
        File g = File.createTempFile("focus", ".json"); g.delete();
        final int[] got = {0};
        FocusEngine e = new FocusEngine(g, clock);
        e.studied = s -> got[0] += s;
        e.start(25, "hard", null); e.extend(5);
        check("30 minutes now", e.status().left == 1800 && e.status().total == 1800, e.status().left);
        now += 1800_000L; e.tick(); check("counted in full", !e.status().active && got[0] == 1800, got[0]);
        got[0] = 0; e.pomodoro(25, 5, 15, 2, "easy", null); now += 600_000L; e.extend(5);
        check("a round gets longer", e.status().left == 1200 && e.status().total == 1500, e.status().left);
        e.pause(); e.extend(5); check("also while paused", e.status().left == 1500, e.status().left); e.resume(); now += 1500_000L; e.tick();
        check("then the break", e.status().onBreak() && got[0] == 1500, e.status().phase);
        FocusEngine y = new FocusEngine(File.createTempFile("mode", ".json"), clock);
        y.setMode("Productive"); check("productive is a mode", y.status().blocking, y.status().blocking); y.setMode("creative"); check("creative is one, too", !y.status().blocking, "");
        FocusEngine k = new FocusEngine(File.createTempFile("class", ".json"), clock);
        k.addTask("maths"); k.start(40, null, Arrays.asList("Class")); k.stop(); k.dropTask("Class"); k.start(25, null, null);
        check("a class doesn't stay behind as a task", k.status().tasks.size() == 1 && String.valueOf(k.status().tasks).contains("maths"), k.status().tasks); k.stop();
        try { new FocusEngine(File.createTempFile("xxx", ".json"), clock).extend(5); check("nothing to extend", false, ""); } catch (Refused x) { check("nothing to extend", true, ""); }

        // videos
        String[][] yes = {{"Laws of Motion One Shot | Class 9 Physics", "Physics Wallah"}, {"Trigonometry in 20 minutes", "Some Teacher"}, {"Photosynthesis explained", "Amoeba Sisters"}, {"The most beautiful equation in math", "Mathologer"}, {"गणित अध्याय 4 कक्षा 10", "शिक्षक"}, {"What is a derivative? Calculus lesson", "x"},
                {"NEET 2027 Biology PYQ", "Seep"}, {"Python tutorial for beginners", "CodeWithHarry"}, {"French Revolution full chapter", "Digraj Singh"}, {"But what is a neural network?", "3Blue1Brown"}};
        for (String[] v : yes) check("study: " + v[0], StudyVideo.judge(v[0], v[1], Collections.<String>emptyList()) == StudyVideo.YES, StudyVideo.judge(v[0], v[1], Collections.<String>emptyList()));
        String[][] no = {{"BGMI funny gameplay with friends", "Mortal"}, {"Kesariya - Official Music Video", "Sony Music India"}, {"My daily vlog in Goa", "Flying Beast"}, {"Avengers Doomsday Trailer", "Marvel"}, {"Try not to laugh challenge", "x"}, {"Best comedy scenes", "Goldmines"}, {"Dance #shorts", "y"}};
        for (String[] v : no) check("not study: " + v[0], StudyVideo.judge(v[0], v[1], Collections.<String>emptyList()) == StudyVideo.NO, StudyVideo.judge(v[0], v[1], Collections.<String>emptyList()));
        String[][] ask = {{"I built a rocket in my garden", "Mark Rober"}, {"Physics teacher prank gone wrong", "Funny School"}, {"The truth about India", "Dhruv Rathee"}};
        for (String[] v : ask) check("for the AI: " + v[0], StudyVideo.judge(v[0], v[1], Collections.<String>emptyList()) == StudyVideo.UNSURE, StudyVideo.judge(v[0], v[1], Collections.<String>emptyList()));
        check("your own channel counts", StudyVideo.judge("Our school trip vlog", "My School TV", Arrays.asList("@myschooltv")) == StudyVideo.YES, "");
        check("the AI's answer", StudyVideo.answer("{\"study\": false}") == StudyVideo.NO && StudyVideo.answer("{\"study\": true}") == StudyVideo.YES && StudyVideo.answer("maybe") == StudyVideo.UNSURE, "");
        System.out.println("ALL " + n + " LIMITS TESTS PASSED");
    }
}
