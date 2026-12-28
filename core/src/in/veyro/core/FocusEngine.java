package in.veyro.core;

import java.io.File;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Focus sessions, Pomodoro, Easy/Hard, tasks and the block list. The same rules and the same data as modes/engine.py on the PC.
 * Hard mode is enforced here, not in the screens: whatever would loosen it throws Refused. Times are wall-clock seconds.
 */
public final class FocusEngine {
    public interface Listener { void onFocus(String event); }
    public static final String EASY = "easy", HARD = "hard", SINGLE = "single", POMODORO = "pomodoro", WORK = "work", SHORT = "short_break", LONG = "long_break",
            CREATIVE = "creative", PRODUCTIVE = "productivity";
    static final List<String> DEFAULT_SITES = Arrays.asList("youtube.com", "instagram.com", "facebook.com", "x.com", "twitter.com", "reddit.com", "snapchat.com", "netflix.com",
            "primevideo.com", "hotstar.com");
    static final Object[][] DEFAULT_PREFS = {{"work_min", 25L}, {"short_min", 5L}, {"long_min", 15L}, {"cycles", 4L}, {"long_every", 4L}, {"strict", EASY}, {"goal_min", 120L}, {"nudges", true}};
    /** name, work, short, long, cycles, title */
    public static final Object[][] PRESETS = {{"quick", 15, 0, 0, 1, "Quick sprint"}, {"focus", 25, 0, 0, 1, "Focus"}, {"deep work", 50, 10, 20, 2, "Deep work"},
            {"marathon", 52, 17, 30, 3, "Marathon"}, {"exam", 45, 10, 20, 4, "Exam prep"}};
    static final int MAX_MINUTES = 480;

    public static final class Status {
        public String mode, kind = SINGLE, strict = EASY, phase = "", label = "", task = "";
        public boolean active, paused, blocking;
        public int cycle, cycles, left, total = 1, sessionLeft;
        public List<Map<String, Object>> tasks = new ArrayList<>();
        public boolean onBreak() { return phase.endsWith("break"); }
    }

    private final File file;
    private final Understander.Clock clock;
    private final List<Listener> listeners = new ArrayList<>();
    final Map<String, Object> state = new LinkedHashMap<>();
    private final SecureRandom random = new SecureRandom();

    public FocusEngine(File file, Understander.Clock clock) {
        this.file = file;
        this.clock = clock;
        state.put("mode", CREATIVE);
        state.put("session", null);
        state.put("ended", null);
        state.put("blocked_sites", new ArrayList<Object>(DEFAULT_SITES));
        state.put("blocked_apps", new ArrayList<Object>());
        state.put("study_channels", new ArrayList<Object>());
        state.put("next_tasks", new ArrayList<Object>());
        state.put("schedules", new ArrayList<Object>());
        state.put("fired", new LinkedHashMap<String, Object>());
        state.put("days", new LinkedHashMap<String, Object>());                    // "2026-12-25" -> focused seconds
        Map<String, Object> prefs = new LinkedHashMap<>(), saved = Files.read(file);
        for (Object[] p : DEFAULT_PREFS) prefs.put((String) p[0], p[1]);
        prefs.putAll(Json.map(saved.get("prefs")));
        for (String k : new ArrayList<>(state.keySet())) if (saved.get(k) != null) state.put(k, saved.get(k));
        state.put("prefs", prefs);
    }

    public synchronized void listen(Listener l) { listeners.add(l); }
    private double now() { return clock.now() / 1000.0; }
    Map<String, Object> session() { return state.get("session") == null ? null : Json.map(state.get("session")); }
    Map<String, Object> prefs() { return Json.map(state.get("prefs")); }
    List<Object> list(String k) { return Json.list(state.get(k)); }
    public synchronized boolean isHard() { return session() != null && HARD.equals(session().get("strict")); }
    private static double d(Map<String, Object> m, String k) { return Json.dbl(m, k, 0); }
    private static int i(Map<String, Object> m, String k) { return (int) Json.num(m, k, 0); }

    private void emit(String event) { for (Listener l : new ArrayList<>(listeners)) l.onFocus(event); }
    private void commit(String event) {
        if (session() != null && Text.set("started|paused|resumed|hardened|tasks").contains(event)) session().put("stamp", now());
        Files.write(file, state);
        emit(event);
    }

    // ---------------------------------------------------------------- state
    public synchronized Status status() {
        Status r = new Status();
        Map<String, Object> s = session();
        r.mode = (String) state.get("mode");
        if (s == null) {
            r.blocking = PRODUCTIVE.equals(r.mode);
            for (Object t : list("next_tasks")) r.tasks.add(task((String) t));
        } else {
            r.active = true;
            r.kind = (String) s.get("kind"); r.strict = (String) s.get("strict"); r.phase = (String) s.get("phase"); r.label = Json.str(s, "label", "");
            r.cycle = i(s, "cycle"); r.cycles = i(s, "cycles"); r.paused = s.get("paused_left") != null; r.blocking = WORK.equals(r.phase);
            double left = r.paused ? d(s, "paused_left") : d(s, "phase_started") + d(s, "phase_len") - now();
            r.left = (int) Math.max(0, Math.rint(left));
            r.total = Math.max(1, i(s, "phase_len"));
            r.sessionLeft = r.left + future(s);
            for (Object t : Json.list(s.get("tasks"))) r.tasks.add(new LinkedHashMap<>(Json.map(t)));
        }
        for (Map<String, Object> t : r.tasks) if (r.task.isEmpty() && !Json.bool(t, "done", false)) r.task = (String) t.get("text");
        return r;
    }

    private static int future(Map<String, Object> s) {
        if (SINGLE.equals(s.get("kind"))) return 0;
        int total = 0, cycle = i(s, "cycle");
        String phase = (String) s.get("phase");
        while (true) {
            if (WORK.equals(phase)) {
                if (cycle >= i(s, "cycles")) return total;
                phase = cycle % i(s, "long_every") == 0 ? LONG : SHORT;
                total += length(s, phase);
            } else { cycle++; phase = WORK; total += i(s, "work"); }
        }
    }
    private static int length(Map<String, Object> s, String phase) { return i(s, WORK.equals(phase) ? "work" : LONG.equals(phase) ? "long" : "short"); }
    private static void enter(Map<String, Object> s, String phase, double at) { s.put("phase", phase); s.put("phase_started", at); s.put("phase_len", (long) length(s, phase)); }

    public static String mins(double seconds) {
        long m = Math.max(1, (long) Math.rint(seconds / 60)), h = m / 60;
        if (h == 0) return m + (m == 1 ? " minute" : " minutes");
        return h + (h == 1 ? " hour" : " hours") + (m % 60 > 0 ? " " + m % 60 + " minutes" : "");
    }

    // ---------------------------------------------------------------- sessions
    private static int pick(Integer a, Object pref) { return a != null ? a : ((Number) pref).intValue(); }
    static Map<String, Object> task(String text) { Map<String, Object> t = new LinkedHashMap<>(); t.put("text", text); t.put("done", false); t.put("done_at", null); return t; }

    public synchronized Status start(Integer minutes, String strict, Collection<String> tasks) { return begin(SINGLE, pick(minutes, prefs().get("work_min")), 0, 0, 1, strict, tasks, ""); }
    public synchronized Status pomodoro(Integer work, Integer rest, Integer longRest, Integer cycles, String strict, Collection<String> tasks) {
        Map<String, Object> p = prefs();
        return begin(POMODORO, pick(work, p.get("work_min")), pick(rest, p.get("short_min")), pick(longRest, p.get("long_min")), pick(cycles, p.get("cycles")), strict, tasks, "");
    }
    public synchronized Status preset(String name, String strict) {
        if (name.equals("sprint")) name = "quick";
        for (Object[] p : PRESETS) if (p[0].equals(name)) return begin((int) p[4] > 1 ? POMODORO : SINGLE, (int) p[1], (int) p[2], (int) p[3], (int) p[4], strict, null, (String) p[5]);
        throw new Refused("I don't have a " + name + " preset. There's quick, focus, deep work, marathon and exam.");
    }

    private Status begin(String kind, int work, int rest, int longRest, int cycles, String strict, Collection<String> tasks, String label) {
        if (session() != null) throw new Refused(isHard() ? "A hard focus session is already running." : "A focus session is already running. End it first, or say add task to add to it.");
        if (!EASY.equals(strict) && !HARD.equals(strict)) strict = (String) prefs().get("strict");
        if (work < 1 || work > MAX_MINUTES || rest < 0 || rest > MAX_MINUTES || longRest < 0 || longRest > MAX_MINUTES || cycles < 1 || cycles > 12)
            throw new Refused("Pick a length between 1 minute and 8 hours.");
        List<Object> todo = new ArrayList<>();
        if (tasks != null) for (String t : tasks) if (!t.trim().isEmpty()) todo.add(task(t.trim()));      // what you just named comes first
        for (Object t : list("next_tasks")) todo.add(task((String) t));
        state.put("next_tasks", new ArrayList<Object>());
        byte[] b = new byte[6];
        random.nextBytes(b);
        StringBuilder id = new StringBuilder();
        for (byte x : b) id.append(String.format(java.util.Locale.US, "%02x", x & 255));
        Map<String, Object> s = new LinkedHashMap<>();
        s.put("id", id.toString()); s.put("kind", kind); s.put("strict", strict); s.put("label", label); s.put("source", "phone");
        s.put("work", work * 60L); s.put("short", rest * 60L); s.put("long", longRest * 60L); s.put("cycles", (long) cycles); s.put("long_every", prefs().get("long_every"));
        s.put("started", now()); s.put("cycle", 1L); s.put("paused_left", null); s.put("focused", 0L); s.put("tasks", todo); s.put("prev_mode", CREATIVE);
        enter(s, WORK, now());
        state.put("session", s);
        state.put("mode", PRODUCTIVE);
        commit("started");
        return status();
    }

    /** End early (Easy only). Returns seconds focused. */
    public synchronized int stop() {
        if (session() == null) throw new Refused("There's no focus session running.");
        if (isHard()) throw new Refused("This is a hard focus session. It ends in " + mins(status().sessionLeft) + ".");
        return finish(false);
    }

    /** Told how much was studied, whenever a round ends. */
    public java.util.function.IntConsumer studied;
    private void credit(double seconds, double at) {
        if (studied != null) studied.accept((int) seconds);
        Map<String, Object> days = Json.map(state.get("days"));
        java.text.SimpleDateFormat f = new java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US);
        String day = f.format(new java.util.Date((long) (at * 1000)));
        days.put(day, Json.num(days, day, 0) + (long) seconds);
        state.put("days", days);
    }

    private int finish(boolean completed) {
        Map<String, Object> s = session();
        double at = now(), focused = d(s, "focused");
        if (!completed && WORK.equals(s.get("phase"))) {
            double run = s.get("paused_left") != null ? d(s, "phase_len") - d(s, "paused_left") : at - d(s, "phase_started");
            run = Math.max(0, Math.min(d(s, "phase_len"), run));
            focused += run;
            if (run >= 1) credit(run, at);
        }
        List<Object> left = new ArrayList<>();
        if (!completed) for (Object t : Json.list(s.get("tasks"))) if (!Json.bool(Json.map(t), "done", false)) left.add(Json.map(t).get("text"));
        state.put("next_tasks", left);
        Map<String, Object> ended = new LinkedHashMap<>();
        ended.put("id", s.get("id")); ended.put("at", at);
        state.put("ended", ended);
        state.put("session", null);
        state.put("mode", Json.str(s, "prev_mode", CREATIVE));
        commit(completed ? "completed" : "ended");
        return (int) focused;
    }

    public synchronized void pause() {
        Map<String, Object> s = session();
        if (s == null) throw new Refused("There's no focus timer to pause.");
        if (isHard()) throw new Refused("Hard focus has no pause.");
        if (s.get("paused_left") != null) throw new Refused("The timer is already paused.");
        s.put("paused_left", Math.max(0, d(s, "phase_started") + d(s, "phase_len") - now()));
        commit("paused");
    }
    private void unpause(Map<String, Object> s) { s.put("phase_started", now() - (d(s, "phase_len") - d(s, "paused_left"))); s.put("paused_left", null); }
    public synchronized void resume() {
        Map<String, Object> s = session();
        if (s == null || s.get("paused_left") == null) throw new Refused("The focus timer isn't paused.");
        unpause(s);
        commit("resumed");
    }
    public synchronized void skipBreak() {
        Map<String, Object> s = session();
        if (s == null || WORK.equals(s.get("phase"))) throw new Refused("You're not on a break.");
        s.put("cycle", i(s, "cycle") + 1L);
        enter(s, WORK, now());
        s.put("stamp", now());
        commit("phase");
    }
    /** A little longer. Also in a hard session: that only makes it stricter. */
    public synchronized void extend(int minutes) {
        Map<String, Object> s = session();
        if (s == null) throw new Refused("There's no focus timer running.");
        if (minutes < 1 || minutes > 120) throw new Refused("Between 1 minute and 2 hours, please.");
        if (isHard() && !WORK.equals(s.get("phase"))) throw new Refused("A break in a hard session can't get longer.");
        if (SINGLE.equals(s.get("kind"))) {
            if (d(s, "work") + minutes * 60 > MAX_MINUTES * 60L) throw new Refused("8 hours is the most.");
            s.put("work", i(s, "work") + minutes * 60L); s.put("phase_len", i(s, "phase_len") + minutes * 60L);
            if (s.get("paused_left") != null) s.put("paused_left", d(s, "paused_left") + minutes * 60);
        } else if (s.get("paused_left") != null) s.put("paused_left", Math.min(d(s, "phase_len"), d(s, "paused_left") + minutes * 60));
        else s.put("phase_started", Math.min(now(), d(s, "phase_started") + minutes * 60));         // the length of a round stays what the PC knows
        commit("resumed");
    }
    public synchronized boolean harden() {
        Map<String, Object> s = session();
        if (s == null || isHard()) return false;
        if (s.get("paused_left") != null) unpause(s);
        s.put("strict", HARD);
        commit("hardened");
        return true;
    }

    /** Walk through every phase that has ended, also after a long sleep or a restart. */
    public synchronized void tick() {
        Map<String, Object> s = session();
        if (s == null || s.get("paused_left") != null) return;
        for (int n = 0; n < 64; n++) {
            double end = d(s, "phase_started") + d(s, "phase_len");
            if (now() < end) return;
            if (WORK.equals(s.get("phase"))) {
                s.put("focused", (long) (d(s, "focused") + d(s, "phase_len")));
                credit(d(s, "phase_len"), end);
                if (SINGLE.equals(s.get("kind")) || i(s, "cycle") >= i(s, "cycles")) { finish(true); return; }
                enter(s, i(s, "cycle") % i(s, "long_every") == 0 ? LONG : SHORT, end);
            } else { s.put("cycle", i(s, "cycle") + 1L); enter(s, WORK, end); }
            commit("phase");
        }
    }

    /** When the current phase ends (ms), so one alarm can be set instead of checking every second. 0 = nothing to wait for. */
    public synchronized long nextChange() {
        Map<String, Object> s = session();
        return s == null || s.get("paused_left") != null ? 0 : (long) Math.ceil((d(s, "phase_started") + d(s, "phase_len")) * 1000);
    }

    // ---------------------------------------------------------------- the same session on another device
    public synchronized Map<String, Object> share() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("session", state.get("session"));
        m.put("ended", state.get("ended"));
        return Json.object(Json.write(m));                                      // a copy
    }

    /** Join in with the other device's session. offset: our clock minus theirs. A hard session here is never ended, paused or shortened from there. */
    public synchronized void adopt(Object from, double offset) {
        if (!(from instanceof Map)) return;
        Map<String, Object> theirs = Json.map(from), mine = session(), ended = Json.map(theirs.get("ended"));
        if (mine != null && mine.get("id").equals(ended.get("id"))) {
            boolean over = status().sessionLeft <= 5;
            if (!isHard() || over) finish(over);
            return;
        }
        Map<String, Object> s = valid(theirs.get("session"), offset);
        if (s == null || s.get("id").equals(Json.map(state.get("ended")).get("id"))) return;
        boolean newHard = HARD.equals(s.get("strict")), same = mine != null && mine.get("id").equals(s.get("id"));
        if (same) {
            boolean newer = d(s, "stamp") > d(mine, "stamp");
            if (isHard()) {
                if (newer && !mine.get("tasks").equals(s.get("tasks"))) { mine.put("tasks", s.get("tasks")); mine.put("stamp", s.get("stamp")); Files.write(file, state); emit("tasks"); }
                return;
            }
            if (!newHard && !newer) return;
            s.put("focused", mine.get("focused"));
        } else if (mine != null) {
            int c = Double.compare(d(mine, "started"), d(s, "started"));
            if (c == 0) c = ((String) mine.get("id")).compareTo((String) s.get("id"));
            if (isHard() || (!newHard && c <= 0)) return;
            finish(false);
        }
        state.put("session", s);
        state.put("mode", PRODUCTIVE);
        Files.write(file, state);
        emit(same ? "resumed" : "started");
        tick();
    }

    private static Map<String, Object> valid(Object from, double offset) {
        if (!(from instanceof Map)) return null;
        Map<String, Object> t = Json.map(from), s = new LinkedHashMap<>();
        try {
            String id = (String) t.get("id"), kind = (String) t.get("kind"), strict = (String) t.get("strict"), phase = (String) t.get("phase");
            long work = (Long) t.get("work"), rest = (Long) t.get("short"), big = (Long) t.get("long"), cycles = (Long) t.get("cycles"), cycle = (Long) t.get("cycle"), every = (Long) t.get("long_every");
            long most = MAX_MINUTES * 60L;
            if (!id.matches("[0-9a-f]{12}") || work < 60 || work > most || rest < 0 || rest > most || big < 0 || big > most || cycle < 1 || cycles < cycle || cycles > 12 || every < 1 || every > 12
                    || !Text.set("single|pomodoro").contains(kind) || !Text.set("easy|hard").contains(strict) || !Text.set("work|short_break|long_break").contains(phase)) return null;
            s.put("id", id); s.put("kind", kind); s.put("strict", strict); s.put("label", Json.str(t, "label", "")); s.put("source", "pc");
            s.put("work", work); s.put("short", rest); s.put("long", big); s.put("cycles", cycles); s.put("long_every", every); s.put("started", need(t, "started") + offset); s.put("cycle", cycle);
            enter(s, phase, need(t, "phase_started") + offset);
            Double paused = t.get("paused_left") == null ? null : Double.valueOf(need(t, "paused_left"));
            if (paused != null && (HARD.equals(strict) || paused < 0 || paused > d(s, "phase_len"))) return null;
            s.put("paused_left", paused);
            s.put("focused", 0L);
            s.put("stamp", (t.get("stamp") == null ? need(t, "started") : need(t, "stamp")) + offset);
            List<Object> tasks = new ArrayList<>();
            for (Object o : (List<?>) t.get("tasks")) {
                Map<String, Object> x = task((String) Json.map(o).get("text"));
                x.put("done", Json.map(o).get("done") == Boolean.TRUE);
                x.put("done_at", Json.map(o).get("done_at"));
                tasks.add(x);
            }
            if (tasks.size() > 100) return null;
            s.put("tasks", tasks);
            s.put("prev_mode", CREATIVE);
            return s;
        } catch (ClassCastException | NullPointerException e) { return null; }
    }
    private static double need(Map<String, Object> m, String k) { return ((Number) m.get(k)).doubleValue(); }

    // ---------------------------------------------------------------- modes and preferences
    public synchronized void setMode(String mode) {
        mode = mode != null && mode.toLowerCase(java.util.Locale.ROOT).startsWith("prod") ? PRODUCTIVE : CREATIVE;      // "productive" is what people say
        if (CREATIVE.equals(mode) && session() != null) {
            if (isHard()) throw new Refused("You're in a hard focus session. Creative mode comes back in " + mins(status().sessionLeft) + ".");
            finish(false);
        } else if (!mode.equals(state.get("mode"))) { state.put("mode", mode); commit("mode"); }
    }
    public synchronized void setPref(String key, Object value) { if (prefs().containsKey(key)) { prefs().put(key, value); commit("prefs"); } }
    public synchronized int focusedToday() {
        String day = new java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(new java.util.Date(clock.now()));
        return (int) Json.num(Json.map(state.get("days")), day, 0);
    }

    /** Focused minutes per day, oldest first, ending today. */
    public synchronized int[] minutesPerDay(int days) {
        int[] out = new int[days];
        java.util.Calendar c = calendar();
        for (int k = days - 1; k >= 0; k--) { out[k] = (int) (Json.num(Json.map(state.get("days")), day(c), 0) / 60); c.add(java.util.Calendar.DAY_OF_MONTH, -1); }
        return out;
    }
    /** Days in a row with some focus. Today still counts as open until midnight. */
    public synchronized int streak() {
        java.util.Calendar c = calendar();
        int n = 0;
        if (Json.num(Json.map(state.get("days")), day(c), 0) >= 60) n++;
        for (int k = 0; k < 3650; k++) { c.add(java.util.Calendar.DAY_OF_MONTH, -1); if (Json.num(Json.map(state.get("days")), day(c), 0) < 60) break; n++; }
        return n;
    }
    private java.util.Calendar calendar() { java.util.Calendar c = java.util.Calendar.getInstance(); c.setTimeInMillis(clock.now()); return c; }
    private static String day(java.util.Calendar c) { return String.format(java.util.Locale.US, "%04d-%02d-%02d", c.get(java.util.Calendar.YEAR), c.get(java.util.Calendar.MONTH) + 1, c.get(java.util.Calendar.DAY_OF_MONTH)); }
    public synchronized Object pref(String key) { return prefs().get(key); }
    public synchronized List<String> blockedApps() { List<String> l = new ArrayList<>(); for (Object o : list("blocked_apps")) l.add((String) o); return l; }

    // ---------------------------------------------------------------- schedules
    /** days: "0,1,2" with Monday = 0. at: "17:00". */
    public synchronized void addSchedule(String days, String at, int minutes, String kind, String strict) { addSchedule(days, at, minutes, kind, strict, ""); }
    /** label: what the time is for; it becomes the task. */
    public synchronized void addSchedule(String days, String at, int minutes, String kind, String strict, String label) {
        if (!days.matches("[0-6](?:,[0-6])*")) throw new Refused("Which days?");
        if (!at.matches("(?:[01]\\d|2[0-3]):[0-5]\\d")) throw new Refused("What time should it start?");
        if (minutes < 1 || minutes > MAX_MINUTES) throw new Refused("Pick a length between 1 minute and 8 hours.");
        List<Object> d = new ArrayList<>();
        for (String x : days.split(",")) d.add(Long.valueOf(x));
        for (Object o : list("schedules")) { Map<String, Object> s = Json.map(o); if (at.equals(s.get("at")) && !java.util.Collections.disjoint(Json.list(s.get("days")), d)) throw new Refused("You already have a schedule at that time on one of those days."); }
        Map<String, Object> s = new LinkedHashMap<>();
        s.put("id", String.format(java.util.Locale.US, "%08x", random.nextInt())); s.put("days", d); s.put("at", at); s.put("minutes", (long) minutes);
        s.put("kind", POMODORO.equals(kind) ? POMODORO : SINGLE); s.put("strict", HARD.equals(strict) ? HARD : EASY); s.put("label", label); s.put("enabled", true);
        list("schedules").add(s);
        commit("schedules");
    }
    public synchronized List<Map<String, Object>> schedules() { List<Map<String, Object>> l = new ArrayList<>(); for (Object o : list("schedules")) l.add(Json.map(o)); return l; }
    public synchronized void removeSchedule(String id) {
        for (Object o : new ArrayList<>(list("schedules"))) if (id.equals("all") || id.equals(Json.map(o).get("id"))) list("schedules").remove(o);
        commit("schedules");
    }
    private long startsAt(Map<String, Object> s, int daysAhead) {
        java.util.Calendar c = calendar();
        c.add(java.util.Calendar.DAY_OF_MONTH, daysAhead);
        if (!Json.list(s.get("days")).contains((long) ((c.get(java.util.Calendar.DAY_OF_WEEK) + 5) % 7))) return 0;
        String[] at = ((String) s.get("at")).split(":");
        c.set(java.util.Calendar.HOUR_OF_DAY, Integer.parseInt(at[0])); c.set(java.util.Calendar.MINUTE, Integer.parseInt(at[1])); c.set(java.util.Calendar.SECOND, 0); c.set(java.util.Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }
    /** When the next schedule starts (ms), 0 if there is none. */
    public synchronized long nextSchedule() {
        long best = 0;
        for (Map<String, Object> s : schedules()) for (int k = 0; k <= 7; k++) { long t = startsAt(s, k); if (t > clock.now()) { best = best == 0 ? t : Math.min(best, t); break; } }
        return best;
    }
    /** Starts a schedule whose time came in the last ten minutes. Once a day each. */
    public synchronized boolean runDue() {
        for (Map<String, Object> s : schedules()) {
            long t = startsAt(s, 0), late = clock.now() - t;
            Map<String, Object> fired = Json.map(state.get("fired"));
            if (t == 0 || late < 0 || late > 600_000 || day(calendar()).equals(fired.get(s.get("id")))) continue;
            fired.put((String) s.get("id"), day(calendar()));
            state.put("fired", fired);
            if (session() != null) { Files.write(file, state); continue; }
            int m = (int) Json.num(s, "minutes", 60);
            if (POMODORO.equals(s.get("kind"))) pomodoro(null, null, null, Math.max(1, Math.min(12, Math.round(m / 30f))), (String) s.get("strict"), null); else start(m, (String) s.get("strict"), Json.str(s, "label", "").isEmpty() ? null : java.util.Collections.singletonList(Json.str(s, "label", "")));
            return true;
        }
        return false;
    }

    // ---------------------------------------------------------------- tasks
    private static String plain(String t) { return t.toLowerCase().replaceAll("[^a-z0-9 ]+", "").trim(); }
    private List<String> texts() {
        List<String> l = new ArrayList<>();
        if (session() == null) for (Object o : list("next_tasks")) l.add((String) o);
        else for (Object o : Json.list(session().get("tasks"))) l.add((String) Json.map(o).get("text"));
        return l;
    }
    public synchronized String addTask(String text) {
        text = text.trim().replaceAll("\\.+$", "");
        if (text.isEmpty()) throw new Refused("What's the task?");
        for (String t : texts()) if (plain(t).equals(plain(text)) && t.equalsIgnoreCase(text)) throw new Refused(text + " is already on your list.");
        if (session() != null) Json.list(session().get("tasks")).add(task(text)); else list("next_tasks").add(text);
        commit("tasks");
        return text;
    }
    private int find(String query, List<String> items) {
        String q = plain(query);
        java.util.regex.Matcher m = Pattern.compile("(?:the |task )*(first|second|third|fourth|fifth|last|one|two|three|[1-5])(?: one| task)?").matcher(q);
        if (m.matches()) { Integer n = Grammar.ordinal(m.group(1)); int at = n == -1 ? items.size() - 1 : n - 1; return at >= 0 && at < items.size() ? at : -1; }
        List<String> all = new ArrayList<>();
        for (String t : items) all.add(plain(t));
        if (all.contains(q)) return all.indexOf(q);
        for (int k = 0; k < all.size(); k++) if (!q.isEmpty() && (all.get(k).contains(q) || q.contains(all.get(k)))) return k;
        String near = Text.closest(q, all, 0.6);
        return near == null ? -1 : all.indexOf(near);
    }
    public synchronized String completeTask(String query, boolean done) {
        List<Object> tasks = session() == null ? new ArrayList<Object>() : Json.list(session().get("tasks"));
        if (tasks.isEmpty()) throw new Refused("You don't have any tasks in this session.");
        int at = -1;
        if (query == null || query.isEmpty()) {
            for (int k = 0; k < tasks.size() && at < 0; k++) if (Json.bool(Json.map(tasks.get(k)), "done", false) != done) at = k;
            if (at < 0) throw new Refused(done ? "All your tasks are already ticked off." : "Nothing to untick.");
        } else if ((at = find(query, texts())) < 0) throw new Refused("I couldn't find a task called " + query + ".");
        Map<String, Object> t = Json.map(tasks.get(at));
        t.put("done", done);
        t.put("done_at", done ? now() : null);
        commit("tasks");
        return (String) t.get("text");
    }
    public synchronized String removeTask(String query) {
        int at = find(query, texts());
        if (at < 0) throw new Refused("I couldn't find a task called " + query + ".");
        String text = texts().get(at);
        (session() != null ? Json.list(session().get("tasks")) : list("next_tasks")).remove(at);
        commit("tasks");
        return text;
    }
    /** Takes out what was never a task of yours, like the name of a class, so the next round doesn't pick it up. */
    public synchronized void dropTask(String text) {
        boolean hit = false;
        for (Object x : new ArrayList<>(list("next_tasks"))) if (text.equals(x)) hit |= list("next_tasks").remove(x);
        if (session() != null) for (Object x : new ArrayList<>(Json.list(session().get("tasks")))) if (text.equals(Json.map(x).get("text"))) hit |= Json.list(session().get("tasks")).remove(x);
        if (hit) commit("tasks");
    }
    public synchronized void clearTasks() { if (session() != null) session().put("tasks", new ArrayList<Object>()); state.put("next_tasks", new ArrayList<Object>()); commit("tasks"); }
    synchronized void setNextTask(String text, boolean there) {
        List<Object> l = list("next_tasks");
        if (there == l.contains(text)) return;
        if (there) l.add(text); else l.remove(text);
        commit("tasks");
    }

    // ---------------------------------------------------------------- block list and study channels
    private void guard(String what) { if (isHard()) throw new Refused("You can't " + what + " during a hard focus session. It ends in " + mins(status().sessionLeft) + "."); }
    static String site(String text) {
        String s = text.trim().toLowerCase().replaceAll("^[a-z]+://", "").replaceAll("^www\\.", "").replaceAll("/+$", "").split("[?#]", 2)[0];
        return s.length() <= 200 && s.matches("[a-z0-9-]+(?:\\.[a-z0-9-]+)+(?:/[A-Za-z0-9._~/@%-]*)?") ? s : null;
    }
    public synchronized String blockSite(String text) {
        String s = site(text);
        if (s == null) throw new Refused(text + " doesn't look like a website address.");
        if (!list("blocked_sites").contains(s)) { list("blocked_sites").add(s); commit("blocklist"); }
        return s;
    }
    public synchronized void unblockSite(String text) {
        guard("unblock websites");
        String s = site(text);
        if (s == null || !list("blocked_sites").remove(s)) throw new Refused(text + " isn't on your block list.");
        commit("blocklist");
    }
    /** Phone apps, by package name. They stay on this phone: the PC has its own app list. */
    public synchronized void blockApp(String pkg) { if (!list("blocked_apps").contains(pkg)) { list("blocked_apps").add(pkg); commit("blocklist"); } }
    public synchronized void unblockApp(String pkg) { guard("unblock apps"); if (list("blocked_apps").remove(pkg)) commit("blocklist"); }
    public synchronized boolean isAppBlocked(String pkg) { return status().blocking && list("blocked_apps").contains(pkg); }
    public synchronized boolean hasBlockedSites() { return !list("blocked_sites").isEmpty(); }
    public synchronized List<String> blockedSites() { List<String> l = new ArrayList<>(); for (Object o : list("blocked_sites")) l.add((String) o); return l; }
    /** True for a page on the list, including its subdomains: "m.youtube.com/shorts" for "youtube.com". */
    public synchronized boolean isSiteBlocked(String address) {
        if (!status().blocking) return false;
        String s = site(address);
        if (s == null) return false;
        for (Object o : list("blocked_sites")) {
            String b = (String) o, host = b.split("/")[0], path = b.substring(host.length()), mine = s.split("/")[0];
            if ((mine.equals(host) || mine.endsWith("." + host)) && s.substring(mine.length()).startsWith(path)) return true;
        }
        return false;
    }
    static String channelKey(String t) { return t.toLowerCase().replaceAll("^@+", "").replaceAll("[^\\p{L}\\p{N}]", ""); }
    public synchronized List<String> channels() { List<String> l = new ArrayList<>(); for (Object o : list("study_channels")) l.add((String) o); return l; }
    public synchronized void addChannel(String name) {
        guard("allow new channels");
        for (Object c : list("study_channels")) if (channelKey((String) c).equals(channelKey(name))) throw new Refused(name + " is already a study channel.");
        list("study_channels").add(name.trim());
        commit("channels");
    }
    public synchronized void removeChannel(String name) {
        for (Object c : new ArrayList<>(list("study_channels"))) if (channelKey((String) c).equals(channelKey(name))) { list("study_channels").remove(c); commit("channels"); return; }
        throw new Refused(name + " isn't one of your study channels.");
    }
}
