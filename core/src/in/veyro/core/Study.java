package in.veyro.core;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Everything you're learning: questions that come back until they stick, doubts to clear later, homework, exams and the plan for them.
 * A question you get right comes back after 1, 2, 4, 8, 16 and 35 days. One you get wrong comes back in the same round and again tomorrow.
 */
public final class Study {
    private static final int[] WAIT = {1, 2, 4, 8, 16, 35};
    public static final int DAILY = 5;
    private static final long DAY = 86_400_000L;

    public static final class Card { public long id; public String deck, q, a; public int box, seen, missed; public long due; }
    public static final class Deck { public String name; public int total, due, known; }
    public static final class Doubt { public long id, at; public String text, answer; public boolean done; }
    public static final class Homework { public long id, due; public String what, subject; public boolean done; }
    public static final class Exam { public long id, day; public String subject; public final List<String> chapters = new ArrayList<>(), done = new ArrayList<>(); }
    /** One thing to do on one day. */
    public static final class Step { public long day, exam; public String subject, what; public int minutes; public boolean last; }

    private final File file;
    private final Understander.Clock clock;
    private final Map<String, Object> all;
    /** Called after every change. */
    public Runnable changed = new Runnable() { @Override public void run() { } };

    public Study(File file, Understander.Clock clock) {
        this.file = file;
        this.clock = clock;
        all = new LinkedHashMap<>(Files.read(file));
        for (String k : new String[]{"cards", "doubts", "homework", "exams", "notes"}) if (!(all.get(k) instanceof List)) all.put(k, new ArrayList<Object>());
        if (!(all.get("prefs") instanceof Map)) all.put("prefs", new LinkedHashMap<String, Object>());
    }
    private void commit() { Files.write(file, all); changed.run(); }
    private long next() { long n = Json.num(all, "id", 0) + 1; all.put("id", n); return n; }
    private List<Object> list(String k) { return Json.list(all.get(k)); }
    private Map<String, Object> find(String k, long id) { for (Object o : list(k)) if (Json.num(Json.map(o), "id", 0) == id) return Json.map(o); return null; }
    public synchronized boolean remove(String k, long id) { Map<String, Object> m = find(k, id); if (m == null) return false; list(k).remove(m); commit(); return true; }

    // ---------------------------------------------------------------- days
    /** Days since 1970 where you are. */
    public static long day(long ms) { return Math.floorDiv(ms + java.util.TimeZone.getDefault().getOffset(ms), DAY); }
    public long today() { return day(clock.now()); }
    /** Midnight at the start of that day. */
    public static long start(long day) { long ms = day * DAY; return ms - java.util.TimeZone.getDefault().getOffset(ms - java.util.TimeZone.getDefault().getOffset(ms)); }
    /** "2026-12-31", or 0 when that's no day. */
    public static long day(String iso) {
        java.util.regex.Matcher m = Text.p("(\\d{4})-(\\d{1,2})-(\\d{1,2})").matcher(iso.trim());
        if (!m.matches()) return 0;
        Calendar c = Calendar.getInstance();
        c.clear();
        c.setLenient(false);
        try { c.set(Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)) - 1, Integer.parseInt(m.group(3)), 12, 0); return day(c.getTimeInMillis()); } catch (IllegalArgumentException e) { return 0; }
    }
    public static String date(long day, String pattern) { return new java.text.SimpleDateFormat(pattern, Locale.ENGLISH).format(new java.util.Date(start(day) + DAY / 2)); }
    /** "today", "tomorrow", "in 9 days", "2 days ago". */
    public String when(long day) { long n = day - today(); return n == 0 ? "today" : n == 1 ? "tomorrow" : n == -1 ? "yesterday" : n > 0 ? "in " + n + " days" : -n + " days ago"; }

    // ---------------------------------------------------------------- questions
    private static Card card(Map<String, Object> m) {
        Card c = new Card();
        c.id = Json.num(m, "id", 0); c.deck = Json.str(m, "deck", ""); c.q = Json.str(m, "q", ""); c.a = Json.str(m, "a", "");
        c.box = (int) Json.num(m, "box", 0); c.seen = (int) Json.num(m, "seen", 0); c.missed = (int) Json.num(m, "missed", 0); c.due = Json.num(m, "due", 0);
        return c;
    }
    /** Adds questions to a set. The same question isn't added twice. Returns how many are new. */
    public synchronized int add(String deck, List<String[]> questions) {
        deck = title(deck, "My notes");
        java.util.Set<String> had = new java.util.HashSet<>();
        for (Object o : list("cards")) had.add(LocalStore.norm(Json.str(Json.map(o), "q", "")));
        for (Object o : list("cards")) if (LocalStore.norm(Json.str(Json.map(o), "deck", "")).equals(LocalStore.norm(deck))) { deck = Json.str(Json.map(o), "deck", deck); break; }
        int n = 0;
        for (String[] x : questions) {
            String q = x[0].trim(), a = x[1].trim();
            if (q.isEmpty() || a.isEmpty() || !had.add(LocalStore.norm(q))) continue;
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", next()); m.put("deck", deck); m.put("q", q); m.put("a", a); m.put("box", 0L); m.put("seen", 0L); m.put("missed", 0L); m.put("due", today());
            list("cards").add(m);
            n++;
        }
        if (n > 0) commit();
        return n;
    }
    private static String title(String s, String or) { s = s == null ? "" : s.replaceAll("\\s+", " ").trim(); return s.isEmpty() ? or : Character.toUpperCase(s.charAt(0)) + s.substring(1, Math.min(60, s.length())); }
    public synchronized List<Deck> decks() {
        Map<String, Deck> l = new LinkedHashMap<>();
        for (Object o : list("cards")) {
            Card c = card(Json.map(o));
            Deck d = l.get(c.deck);
            if (d == null) { l.put(c.deck, d = new Deck()); d.name = c.deck; }
            d.total++;
            if (c.due <= today()) d.due++;
            if (c.box >= 3) d.known++;
        }
        return new ArrayList<>(l.values());
    }
    /** The set that's meant by a few words, "" for none. */
    public synchronized String deck(String words) {
        String w = LocalStore.norm(words);
        if (w.isEmpty()) return "";
        String best = "";
        double most = .8;
        for (Deck d : decks()) {
            String n = LocalStore.norm(d.name);
            double r = n.equals(w) ? 2 : n.contains(w) || w.contains(n) ? 1 : Text.ratio(n, w);
            if (r > most) { most = r; best = d.name; }
        }
        return best;
    }
    public synchronized void removeDeck(String name) { for (Object o : new ArrayList<>(list("cards"))) if (name.equals(Json.str(Json.map(o), "deck", ""))) list("cards").remove(o); commit(); }
    public synchronized int due() { int n = 0; for (Deck d : decks()) n += d.due; return n; }
    public synchronized int questions() { return list("cards").size(); }

    /** What to ask now: what's due first, the shakiest first. With ahead, also the ones that aren't due yet. deck "": all of them. */
    public synchronized List<Card> ask(String deck, int most, boolean ahead) {
        List<Card> l = new ArrayList<>();
        for (Object o : list("cards")) { Card c = card(Json.map(o)); if ((deck.isEmpty() || c.deck.equals(deck)) && (ahead || c.due <= today())) l.add(c); }
        final long today = today();
        Collections.sort(l, new java.util.Comparator<Card>() {
            @Override public int compare(Card a, Card b) {
                boolean x = a.due <= today, y = b.due <= today;
                if (x != y) return x ? -1 : 1;
                if (a.box != b.box) return a.box - b.box;
                return a.due != b.due ? Long.compare(a.due, b.due) : Long.compare(a.id, b.id);
            }
        });
        return new ArrayList<>(l.subList(0, Math.min(most, l.size())));
    }
    /** You answered it. first: not one that came back within the same round. */
    public synchronized void mark(long id, boolean right, boolean first) {
        Map<String, Object> m = find("cards", id);
        if (m == null) return;
        int box = (int) Json.num(m, "box", 0);
        m.put("seen", Json.num(m, "seen", 0) + 1);
        if (!right) { m.put("missed", Json.num(m, "missed", 0) + 1); m.put("box", 0L); m.put("due", today() + 1); }
        else if (first) { m.put("due", today() + WAIT[Math.min(box, WAIT.length - 1)]); m.put("box", (long) Math.min(box + 1, WAIT.length)); }
        else m.put("due", today() + 1);                                                    // right at the second try: once more tomorrow
        m.put("at", clock.now());
        commit();
    }

    /** Five questions a day, from everything you've added, the same five all day. Mixes the sets. */
    public synchronized List<Card> daily() {
        if (Json.num(all, "daily_day", 0) != today()) {
            List<Card> from = ask("", 400, true);
            List<Object> ids = new ArrayList<>();
            java.util.Set<String> decks = new java.util.HashSet<>();
            for (int round = 0; round < 2 && ids.size() < DAILY; round++) for (Card c : from) {
                if (ids.size() >= DAILY) break;
                if (ids.contains(c.id) || (round == 0 && !decks.add(c.deck))) continue;
                ids.add(c.id);
            }
            if (ids.isEmpty()) return new ArrayList<>();
            all.put("daily_day", today()); all.put("daily", ids); all.put("daily_done", false);
            Files.write(file, all);
        }
        List<Card> l = new ArrayList<>();
        for (Object o : Json.list(all.get("daily"))) { Map<String, Object> m = find("cards", ((Number) o).longValue()); if (m != null) l.add(card(m)); }
        return l;
    }
    public synchronized boolean dailyDone() { return Json.num(all, "daily_day", 0) == today() && Json.bool(all, "daily_done", false); }
    public synchronized void finishDaily() { all.put("daily_done", true); all.put("daily_last", today()); all.put("daily_row", Json.num(all, "daily_last_seen", -9) >= today() - 1 ? Json.num(all, "daily_row", 0) + (Json.num(all, "daily_last_seen", -9) == today() ? 0 : 1) : 1L); all.put("daily_last_seen", today()); commit(); }
    /** Days in a row with the daily five done. */
    public synchronized int dailyRow() { return Json.num(all, "daily_last_seen", -9) >= today() - 1 ? (int) Json.num(all, "daily_row", 0) : 0; }

    /** One round of questions. What you miss comes back after a few others, until you've had it right. */
    public static final class Round {
        public final String name; public final boolean daily;
        private final List<Card> left; private final java.util.Set<Long> missed = new java.util.HashSet<>(); private final Map<Long, Integer> tries = new java.util.HashMap<>();
        public final int total; public int right;
        public Round(String name, List<Card> cards, boolean daily) { this.name = name; this.daily = daily; left = new ArrayList<>(cards); total = left.size(); }
        public Card now() { return left.isEmpty() ? null : left.get(0); }
        public int missed() { return missed.size(); }
        public int done() { return total - new java.util.HashSet<>(ids()).size(); }
        private List<Long> ids() { List<Long> l = new ArrayList<>(); for (Card c : left) l.add(c.id); return l; }
        /** True when the question comes back in this round. */
        public boolean answer(boolean ok, Study s) {
            Card c = now();
            if (c == null) return false;
            left.remove(0);
            int n = tries.containsKey(c.id) ? tries.get(c.id) + 1 : 1;
            tries.put(c.id, n);
            s.mark(c.id, ok, n == 1);
            if (ok) { if (n == 1) right++; }
            else { missed.add(c.id); if (n < 3) left.add(Math.min(left.size(), 3), c); }
            if (left.isEmpty() && daily) s.finishDaily();
            return !ok && n < 3;
        }
    }

    // ---------------------------------------------------------------- doubts
    public synchronized long doubt(String text) {
        text = text.replaceAll("\\s+", " ").trim();
        if (text.isEmpty()) throw new Refused("What's the doubt?");
        Map<String, Object> m = new LinkedHashMap<>();
        long id = next();
        m.put("id", id); m.put("text", text); m.put("at", clock.now()); m.put("done", false); m.put("answer", "");
        list("doubts").add(m);
        commit();
        return id;
    }
    public synchronized List<Doubt> doubts(boolean open) {
        List<Doubt> l = new ArrayList<>();
        for (Object o : list("doubts")) { Map<String, Object> m = Json.map(o); if (open && Json.bool(m, "done", false)) continue; Doubt d = new Doubt(); d.id = Json.num(m, "id", 0); d.at = Json.num(m, "at", 0); d.text = Json.str(m, "text", ""); d.answer = Json.str(m, "answer", ""); d.done = Json.bool(m, "done", false); l.add(d); }
        return l;
    }
    public synchronized void clear(long id, String answer) { Map<String, Object> m = find("doubts", id); if (m == null) return; m.put("done", true); if (!answer.isEmpty()) m.put("answer", answer); commit(); }

    // ---------------------------------------------------------------- notes, mostly from videos
    public static final class Note { public long id, at; public String title, text, from; }
    public synchronized long note(String title, String text, String from) {
        for (Object o : new ArrayList<>(list("notes"))) if (!from.isEmpty() && from.equals(Json.str(Json.map(o), "from", ""))) list("notes").remove(o);      // the same video again
        Map<String, Object> m = new LinkedHashMap<>();
        long id = next();
        m.put("id", id); m.put("title", title(title, "Notes")); m.put("text", text); m.put("from", from); m.put("at", clock.now());
        list("notes").add(0, m);
        while (list("notes").size() > 200) list("notes").remove(list("notes").size() - 1);
        commit();
        return id;
    }
    public synchronized List<Note> notes() {
        List<Note> l = new ArrayList<>();
        for (Object o : list("notes")) { Map<String, Object> m = Json.map(o); Note n = new Note(); n.id = Json.num(m, "id", 0); n.at = Json.num(m, "at", 0); n.title = Json.str(m, "title", ""); n.text = Json.str(m, "text", ""); n.from = Json.str(m, "from", ""); l.add(n); }
        return l;
    }

    // ---------------------------------------------------------------- homework
    public synchronized long homework(String what, String subject, long due) {
        what = title(what, "");
        if (what.isEmpty()) throw new Refused("What's the homework?");
        Map<String, Object> m = new LinkedHashMap<>();
        long id = next();
        m.put("id", id); m.put("what", what); m.put("subject", title(subject, "")); m.put("due", due); m.put("done", false);
        list("homework").add(m);
        commit();
        return id;
    }
    /** What's still to do, the most urgent first. */
    public synchronized List<Homework> homework() {
        List<Homework> l = new ArrayList<>();
        for (Object o : list("homework")) { Map<String, Object> m = Json.map(o); if (Json.bool(m, "done", false)) continue; Homework h = new Homework(); h.id = Json.num(m, "id", 0); h.due = Json.num(m, "due", 0); h.what = Json.str(m, "what", ""); h.subject = Json.str(m, "subject", ""); l.add(h); }
        Collections.sort(l, new java.util.Comparator<Homework>() { @Override public int compare(Homework a, Homework b) { return Long.compare(a.due == 0 ? Long.MAX_VALUE : a.due, b.due == 0 ? Long.MAX_VALUE : b.due); } });
        return l;
    }
    public synchronized void didHomework(long id, boolean done) { Map<String, Object> m = find("homework", id); if (m != null) { m.put("done", done); commit(); } }
    /** The one that's meant by a few words. Null when none fits. */
    public synchronized Homework homework(String words) {
        Homework best = null;
        double most = .6;
        String w = LocalStore.norm(words);
        for (Homework h : homework()) { String n = LocalStore.norm(h.subject + " " + h.what); double r = !w.isEmpty() && n.contains(w) ? 1 : Text.ratio(n, w); if (r > most) { most = r; best = h; } }
        return best;
    }

    // ---------------------------------------------------------------- exams, and a plan that moves along by itself
    public synchronized long exam(String subject, long day, List<String> chapters) {
        subject = title(subject, "");
        if (subject.isEmpty()) throw new Refused("Which subject is the exam in?");
        if (day < today()) throw new Refused("That day is already over. When is the exam?");
        Map<String, Object> m = null;
        for (Object o : list("exams")) if (LocalStore.norm(Json.str(Json.map(o), "subject", "")).equals(LocalStore.norm(subject)) && Json.num(Json.map(o), "day", 0) >= today()) m = Json.map(o);
        if (m == null) { m = new LinkedHashMap<>(); m.put("id", next()); m.put("subject", subject); m.put("chapters", new ArrayList<Object>()); m.put("done", new ArrayList<Object>()); list("exams").add(m); }
        m.put("day", day);
        for (String c : chapters) if (!title(c, "").isEmpty() && !Json.list(m.get("chapters")).contains(title(c, ""))) Json.list(m.get("chapters")).add(title(c, ""));
        commit();
        return Json.num(m, "id", 0);
    }
    /** Chapters with an "and" in their name, as in Indian school books. Everywhere else "and" stands between two of them. */
    private static final java.util.regex.Pattern PAIR = Text.p("(?:.*, ?)?(?:work(?: power)? and (?:energy|power)|light and .*|heat and temperature|force and (?:pressure|motion|laws of motion)|motion and .*|acids?(?: bases?)? and (?:bases?|salts?)(?: and salts?)?|metals? and non.?metals?|control and co.?ordination|heredity and evolution|.*reactions? and equations?|carbon and .*|"
            + "atoms? and (?:molecules?|nuclei)|electricity and .*|electric current and .*|magnetism and .*|(?:human )?eye and .*|tissues? and organs?|structure and functions?|health and .*|crop production and .*|coal and petroleum|combustion and flame|stars and .*|(?:sets|relations) and (?:relations|functions)|permutations? and combinations?|ratio and proportions?|"
            + "surface areas? and volumes?|area and perimeter|perimeter and area|lines and angles|sequences? and series|matrices and determinants|limits and .*|continuity and differentiability|simple and compound interest|profit and loss|(?:speed|time) and (?:work|distance|time)|(?:mean )?median and mode|statistics and probability|resources and development|"
            + "forests? and .*|land and .*|water and .*|money and credit|(?:gender )?religion and caste|print culture and .*|supply and demand|demand and supply|mirrors? and lens(?:es)?|mass and (?:weight|energy)|cause and effect|living and non.?living.*|gravitation and .*|.+ and (?:its|their|the) .+)");
    /** "algebra, light and sound, and chapter 5 to 7" as five chapters. */
    public static List<String> chapters(String said) {
        List<String> out = new ArrayList<>();
        String t = said.trim().replaceAll("(?i)^(?:the )?(?:chapters?|topics?) (?:are|is|hai|hain)[ :]+|[.!]+$", "").replaceAll("(?i) (?:hai|hain|he)$", "");
        List<String> parts = new ArrayList<>();
        if (t.contains(";")) parts.addAll(java.util.Arrays.asList(t.split("\\s*;\\s*")));
        else {
            parts.addAll(java.util.Arrays.asList(t.split("\\s*[,\\n]\\s*")));
            String last = parts.remove(parts.size() - 1), bare = last.replaceAll("(?i)^(?:and|aur|or) ", "");
            java.util.regex.Matcher m = Text.p("(.+) (?:and|aur|&|\\+) (.+)").matcher(bare);
            if (bare.equals(last) && m.matches() && !PAIR.matcher(bare).matches()) { parts.addAll(java.util.Arrays.asList(m.group(1).split("(?i)\\s+(?:and|aur|&|\\+)\\s+"))); parts.add(m.group(2)); } else parts.add(bare);
        }
        for (String p : parts) {
            java.util.regex.Matcher m = Text.p("(chapters?|ch\\.?|lessons?|units?)? ?(\\d{1,2}) ?(?:to|se|till|until|-|\u2013) ?(\\d{1,2})(?: tak)?").matcher(p.trim());
            if (m.matches() && Integer.parseInt(m.group(2)) < Integer.parseInt(m.group(3)) && Integer.parseInt(m.group(3)) - Integer.parseInt(m.group(2)) < 30) {
                String kind = m.group(1) == null || m.group(1).toLowerCase(java.util.Locale.ROOT).startsWith("ch") ? "Chapter " : m.group(1).toLowerCase(java.util.Locale.ROOT).startsWith("l") ? "Lesson " : "Unit ";
                for (int k = Integer.parseInt(m.group(2)); k <= Integer.parseInt(m.group(3)); k++) out.add(kind + k);
            } else if (p.trim().matches("\\d{1,2}")) out.add("Chapter " + p.trim());
            else if (p.trim().length() > 1) out.add(p.trim());
        }
        return out;
    }
    /** Exams that are still to come, the next one first. */
    public synchronized List<Exam> exams() {
        List<Exam> l = new ArrayList<>();
        for (Object o : list("exams")) {
            Map<String, Object> m = Json.map(o);
            Exam e = new Exam();
            e.id = Json.num(m, "id", 0); e.day = Json.num(m, "day", 0); e.subject = Json.str(m, "subject", "");
            for (Object c : Json.list(m.get("chapters"))) e.chapters.add(String.valueOf(c));
            for (Object c : Json.list(m.get("done"))) e.done.add(String.valueOf(c));
            if (e.day >= today()) l.add(e);
        }
        Collections.sort(l, new java.util.Comparator<Exam>() { @Override public int compare(Exam a, Exam b) { return Long.compare(a.day, b.day); } });
        return l;
    }
    /** Which chapter is meant: the closest name, and "chapter 3" is never chapter 4. Null when there's none like it. */
    public synchronized Object[] chapter(String subject, String said) {
        Object[] best = null;
        double top = .6;
        String want = plainly(said), no = want.replaceAll("\\D+", " ").trim();
        if (want.isEmpty()) return null;
        for (Exam e : exams()) {
            if (!subject.trim().isEmpty() && Text.ratio(e.subject.toLowerCase(java.util.Locale.ROOT), subject.trim().toLowerCase(java.util.Locale.ROOT)) <= .6) continue;
            for (String c : e.chapters) {
                String have = plainly(c), nr = have.replaceAll("\\D+", " ").trim();
                if (!no.isEmpty() && !nr.isEmpty() && !no.equals(nr)) continue;
                double r = Text.ratio(have, want);
                if (have.length() > 3 && (" " + want + " ").contains(" " + have + " ")) r = Math.max(r, .95);
                if (r > top) { top = r; best = new Object[]{e, c}; }
            }
        }
        return best;
    }
    private static String plainly(String s) {
        StringBuilder b = new StringBuilder();
        for (String w : s.toLowerCase(java.util.Locale.ROOT).replaceAll("[^\\p{L}\\p{N} ]", " ").trim().split("\\s+")) { Integer n = w.isEmpty() ? null : Text.number(w); b.append(b.length() > 0 ? " " : "").append(n == null ? w : String.valueOf(n)); }
        return b.toString();
    }
    public synchronized void didChapter(long exam, String chapter, boolean done) {
        Map<String, Object> m = find("exams", exam);
        if (m == null) return;
        Json.list(m.get("done")).remove(chapter);
        if (done) { Json.list(m.get("done")).add(chapter); m.put("studied", today()); }
        commit();
    }
    public synchronized int minutes() { return (int) Json.num(Json.map(all.get("prefs")), "minutes", 90); }
    public synchronized void minutes(int m) { Json.map(all.get("prefs")).put("minutes", (long) Math.max(15, Math.min(600, m))); commit(); }
    public synchronized String startsAt() { return Json.str(Json.map(all.get("prefs")), "at", "18:00"); }
    public synchronized void startsAt(String at) { if (at.matches("(?:[01]\\d|2[0-3]):[0-5]\\d")) { Json.map(all.get("prefs")).put("at", at); commit(); } }

    /**
     * What to study on which day until the last exam. Chapters that aren't done are spread over the days before their exam, and the day before each exam is for going over
     * everything. It's worked out fresh each time, so what you missed yesterday is simply part of the days that are left.
     */
    public synchronized List<Step> plan() {
        List<Step> out = new ArrayList<>();
        List<Exam> exams = exams();
        if (exams.isEmpty()) return out;
        int budget = minutes(), each = Math.max(20, Math.min(60, budget / 2));
        Map<Long, List<String>> left = new LinkedHashMap<>();
        java.util.Set<Long> reserved = new java.util.HashSet<>();
        for (Exam e : exams) { List<String> l = new ArrayList<>(e.chapters); l.removeAll(e.done); left.put(e.id, l); if (e.day - today() >= 2) reserved.add(e.day - 1); }
        long last = exams.get(exams.size() - 1).day;
        for (long d = today(); d < last; d++) {
            int free = budget;
            for (Exam e : exams) if (e.day - 1 == d) {
                Step s = new Step();
                List<String> l = left.get(e.id);
                s.day = d; s.exam = e.id; s.subject = e.subject; s.last = true; s.minutes = Math.max(30, budget);
                s.what = l.isEmpty() ? "Go over everything" : "Last chapters: " + String.join(", ", l);
                l.clear();
                out.add(s);
                free = 0;
            }
            while (free >= Math.min(each, budget)) {
                Exam best = null;
                double need = 0;
                for (Exam e : exams) {
                    int n = left.get(e.id).size();
                    if (n == 0 || e.day <= d) continue;
                    int days = 0;
                    for (long x = d; x < e.day; x++) if (!reserved.contains(x) || (x == d)) days++;
                    double k = n / (double) Math.max(1, days) + 1.0 / (e.day - d + 1) * .01;
                    if (k > need) { need = k; best = e; }
                }
                if (best == null) break;
                int had = 0;
                for (Step s : out) if (s.day == d) had++;
                int slots = Math.max(1, budget / each), days = 0, todo = 0;
                for (Exam e : exams) if (e.day > d) todo += left.get(e.id).size();
                for (long x = d; x < last; x++) if (!reserved.contains(x)) days++;
                if (had > 0 && had >= Math.min(slots, (int) Math.ceil(need)) && had >= Math.ceil((todo + had) / (double) Math.max(1, days))) break;      // no cramming when there's time
                Step s = new Step();
                s.day = d; s.exam = best.id; s.subject = best.subject; s.what = left.get(best.id).remove(0); s.minutes = each;
                out.add(s);
                free -= each;
            }
        }
        return out;
    }
    /** What didn't fit before its exam: subject and how many chapters. */
    public synchronized String tight() {
        for (Exam e : exams()) { int n = 0; for (Step s : plan()) if (s.exam == e.id && s.last && s.what.startsWith("Last chapters")) n = s.what.split(", ").length; if (n > 2) return e.subject + " is tight: " + n + " chapters are left for the last day. More minutes a day would help."; }
        return "";
    }
    /** The plan as a neat message. */
    public synchronized String text() {
        Map<Long, StringBuilder> days = new java.util.TreeMap<>();
        for (Exam e : exams()) line(days, e.day).append("\uD83D\uDCDD ").append(e.subject).append(" exam\n");
        for (Step s : plan()) line(days, s.day).append("\u2022 ").append(s.subject).append(": ").append(s.what).append(" (").append(s.minutes).append(" min)\n");
        StringBuilder b = new StringBuilder("*My study plan*\n");
        for (Map.Entry<Long, StringBuilder> d : days.entrySet()) b.append("\n*").append(date(d.getKey(), "EEE d MMM")).append("*\n").append(d.getValue());
        return b.toString().trim();
    }
    private static StringBuilder line(Map<Long, StringBuilder> days, long day) { StringBuilder b = days.get(day); if (b == null) days.put(day, b = new StringBuilder()); return b; }
}
