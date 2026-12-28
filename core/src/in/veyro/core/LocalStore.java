package in.veyro.core;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/** What Veyro remembers on this phone: facts, phrases, routines, reminders, recent talk. The same rules as the PC's memory. */
public final class LocalStore implements Memory {
    static final int LEARN_AFTER = 2, TALK_KEEP = 200;
    private static final Pattern SECRET = Text.p("\\b(?:pass ?word|passcode|pin(?: code| number)?|otp|cvv|one time (?:code|password)|(?:card|account|aadhaa?r|pan) (?:number|no)|secret key|api key)\\b"),
            LONG_NUMBER = Pattern.compile("(?:\\d[ -]?){12,19}");
    private static final Set<String> STOP = Text.set("the|a|an|my|me|i|is|are|was|what|whats|do|you|about|of|that|to|in|on|for|remember|know|and|it|when|where|who|which|tell|please|your");

    private final File file;
    private final Understander.Clock clock;
    final Map<String, Object> facts, phrases, routines, reminders, talk;
    /** Text of a reminder -> the days it comes back on, like 0,1,2 with Monday 0. Stays on this phone; the PC sees the next one only. */
    private final Map<String, Object> repeats;
    /** Called after every change, so sync can note when it happened. */
    public Runnable changed = new Runnable() { @Override public void run() {} };

    public LocalStore(File file, Understander.Clock clock) {
        this.file = file;
        this.clock = clock;
        Map<String, Object> all = Files.read(file);
        facts = new LinkedHashMap<>(Json.map(all.get("facts")));
        phrases = new LinkedHashMap<>(Json.map(all.get("phrases")));
        routines = new LinkedHashMap<>(Json.map(all.get("routines")));
        reminders = new LinkedHashMap<>(Json.map(all.get("reminders")));
        talk = new LinkedHashMap<>(Json.map(all.get("talk")));
        repeats = new LinkedHashMap<>(Json.map(all.get("repeats")));
    }

    synchronized void save() {
        Map<String, Object> all = new LinkedHashMap<>();
        all.put("facts", facts); all.put("phrases", phrases); all.put("routines", routines); all.put("reminders", reminders); all.put("talk", talk); all.put("repeats", repeats);
        Files.write(file, all);
    }
    private void commit() { save(); changed.run(); }

    static boolean secret(String t) { return SECRET.matcher(t).find() || LONG_NUMBER.matcher(t).find(); }
    static void refuseSecrets(String t) {
        if (secret(t)) throw new Refused("I don't store passwords, PINs, codes or card numbers. Please keep those in a password manager.");
    }
    static String norm(String t) { return t.toLowerCase().replaceAll("[^\\p{L}\\p{N}_\\s']", " ").replaceAll("\\s+", " ").trim(); }

    // ---- facts
    public synchronized String remember(String text) {
        text = Text.strip(text.replaceAll("\\s+", " "), " .");
        if (text.isEmpty()) throw new Refused("Tell me what to remember.");
        refuseSecrets(text);
        if (!facts.containsKey(norm(text))) { facts.put(norm(text), text); commit(); }
        return text;
    }
    public synchronized List<String> facts() {
        List<String> l = new ArrayList<>();
        for (Object v : facts.values()) l.add((String) v);
        Collections.reverse(l);
        return l;
    }
    private static boolean mentions(String fact, String word) {
        for (String h : norm(fact).split(" ")) if (h.startsWith(word.substring(0, Math.min(5, word.length())))) return true;
        return false;
    }
    @Override public synchronized List<String> recall(String about, int limit) {
        List<String> words = new ArrayList<>(), all = facts();
        for (String w : norm(about).split(" ")) if (w.length() > 2 && !STOP.contains(w)) words.add(w);
        final Map<String, Integer> score = new LinkedHashMap<>();
        for (String f : all) {
            int n = 0;
            for (String w : words) if (mentions(f, w)) n++;
            if (words.isEmpty() || n > 0) score.put(f, n);
        }
        List<String> out = new ArrayList<>(score.keySet());
        Collections.sort(out, new Comparator<String>() { @Override public int compare(String a, String b) { return score.get(b) - score.get(a); } });
        return new ArrayList<>(out.subList(0, Math.min(limit, out.size())));
    }
    public synchronized List<String> forget(String about) {
        List<String> words = new ArrayList<>(), gone = new ArrayList<>();
        for (String w : norm(about).split(" ")) if (!w.isEmpty() && !STOP.contains(w)) words.add(w);
        if (words.isEmpty()) return gone;
        for (String f : facts()) {
            boolean every = true;
            for (String w : words) every &= mentions(f, w);
            if (every) gone.add(f);
        }
        for (String f : gone) facts.remove(norm(f));
        if (!gone.isEmpty()) commit();
        return gone;
    }

    // ---- phrases
    static Map<String, Object> phrase(String means, long times, boolean taught) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("means", means); m.put("times", times); m.put("taught", taught);
        return m;
    }
    public synchronized void teach(String heard, String means) {
        refuseSecrets(heard + " " + means);
        phrases.put(norm(heard), phrase(means.trim(), 1, true));
        commit();
    }
    @Override public synchronized boolean noteCorrection(String heard, String means) {
        heard = norm(heard);
        if (heard.isEmpty() || heard.equals(norm(means)) || secret(heard + " " + means)) return false;
        Map<String, Object> row = Json.map(phrases.get(heard));
        if (Json.bool(row, "taught", false)) return false;
        long times = norm(Json.str(row, "means", "")).equals(norm(means)) ? Json.num(row, "times", 0) + 1 : 1;
        phrases.put(heard, phrase(means.trim(), times, false));
        commit();
        return times == LEARN_AFTER;
    }
    @Override public synchronized String meaningOf(String heard) {
        Map<String, Object> row = Json.map(phrases.get(norm(heard)));
        return Json.bool(row, "taught", false) || Json.num(row, "times", 0) >= LEARN_AFTER ? Json.str(row, "means", null) : null;
    }
    public synchronized boolean forgetPhrase(String heard) { boolean had = phrases.remove(norm(heard)) != null; if (had) commit(); return had; }

    /** {what you say, what it means}, only the ones in use. */
    public synchronized List<String[]> phrases() {
        List<String[]> l = new ArrayList<>();
        for (String k : phrases.keySet()) if (meaningOf(k) != null) l.add(new String[]{k, meaningOf(k)});
        return l;
    }
    public synchronized void deleteFact(String text) { if (facts.remove(norm(text)) != null) commit(); }
    public synchronized void deleteReminder(long due, String text) { if (reminders.remove(due + " " + text) != null) { repeats.remove(text); commit(); } }

    // ---- routines
    public synchronized void saveRoutine(String name, String steps) { refuseSecrets(steps); routines.put(norm(name), steps.trim()); commit(); }
    public synchronized String routine(String name) { return (String) routines.get(norm(name)); }
    public synchronized List<String> routines() { List<String> l = new ArrayList<>(routines.keySet()); Collections.sort(l); return l; }
    public synchronized boolean deleteRoutine(String name) { boolean had = routines.remove(norm(name)) != null; if (had) commit(); return had; }

    // ---- reminders: "due text" -> true, due in seconds
    public synchronized void addReminder(String text, long dueSeconds) { addReminder(text, dueSeconds, ""); }
    /** days: like 0,1,2 with Monday 0, for one that comes back at the same time; "" for once. */
    public synchronized void addReminder(String text, long dueSeconds, String days) {
        refuseSecrets(text);
        text = text.trim();
        if (days.matches("[0-6](?:,[0-6])*")) {
            for (Object[] r : reminders()) if (text.equals(r[1]) && repeats.containsKey(text)) reminders.remove(r[0] + " " + r[1]);      // a new time replaces the old one
            repeats.put(text, days);
        } else repeats.remove(text);
        reminders.put(dueSeconds + " " + text, true);
        commit();
    }
    /** The days it comes back on, "" when it doesn't. */
    public synchronized String repeats(String text) { Object d = repeats.get(text); return d == null ? "" : String.valueOf(d); }
    /** The same time on the next of these days. */
    static long next(long dueSeconds, String days, long nowMs) {
        java.util.Calendar c = java.util.Calendar.getInstance();
        c.setTimeInMillis(dueSeconds * 1000);
        for (int i = 0; i < 800; i++) {
            c.add(java.util.Calendar.DATE, 1);
            if (c.getTimeInMillis() > nowMs && days.contains(String.valueOf((c.get(java.util.Calendar.DAY_OF_WEEK) + 5) % 7))) break;
        }
        return c.getTimeInMillis() / 1000;
    }
    /** Soonest first: {due in seconds, text}. */
    public synchronized List<Object[]> reminders() {
        List<Object[]> l = new ArrayList<>();
        for (String k : reminders.keySet()) { int sp = k.indexOf(' '); l.add(new Object[]{Long.valueOf(k.substring(0, sp)), k.substring(sp + 1)}); }
        Collections.sort(l, new Comparator<Object[]>() { @Override public int compare(Object[] a, Object[] b) { return ((Long) a[0]).compareTo((Long) b[0]); } });
        return l;
    }
    public synchronized List<String> takeDue() {
        List<String> due = new ArrayList<>();
        for (Object[] r : reminders()) if ((Long) r[0] <= clock.now() / 1000) { due.add((String) r[1]); reminders.remove(r[0] + " " + r[1]); if (repeats.containsKey(r[1])) reminders.put(next((Long) r[0], repeats((String) r[1]), clock.now()) + " " + r[1], true); }
        if (!due.isEmpty()) commit();
        return due;
    }
    public synchronized void clear(String what) {
        Map<String, Object> m = what.equals("facts") ? facts : what.equals("phrases") ? phrases : what.equals("routines") ? routines : what.equals("reminders") ? reminders : what.equals("talk") ? talk : null;
        if (m == null) throw new IllegalArgumentException(what);
        m.clear();
        if (m == reminders) repeats.clear();
        commit();
    }

    // ---- recent talk
    public synchronized void log(String said, String reply, boolean ok) {
        if (secret(said)) said = "(hidden)";
        long at = clock.now();
        while (talk.containsKey(String.valueOf(at))) at++;
        talk.put(String.valueOf(at), line(said, reply, ok));
        trim();
        commit();
    }
    static Map<String, Object> line(String said, String reply, boolean ok) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("said", cut(said)); m.put("reply", cut(reply)); m.put("ok", ok);
        return m;
    }
    private static String cut(String s) { return s.length() > 300 ? s.substring(0, 300) : s; }
    void trim() { List<String> k = talkKeys(); for (int i = TALK_KEEP; i < k.size(); i++) talk.remove(k.get(i)); }
    /** Newest first. */
    synchronized List<String> talkKeys() {
        List<String> k = new ArrayList<>(talk.keySet());
        Collections.sort(k, new Comparator<String>() { @Override public int compare(String a, String b) { return Long.valueOf(b).compareTo(Long.valueOf(a)); } });
        return k;
    }
    public synchronized List<Map<String, Object>> talk(int limit) {
        List<Map<String, Object>> l = new ArrayList<>();
        for (String k : talkKeys()) { if (l.size() == limit) break; l.add(Json.map(talk.get(k))); }
        return l;
    }
}
