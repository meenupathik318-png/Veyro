import in.veyro.core.*;
import java.io.File;
import java.util.*;

/** Questions that come back, the daily five, doubts, homework and the exam plan. */
public class StudyTest {
    static int n = 0;
    static void check(String name, boolean ok, Object got) { n++; if (!ok) { System.out.println("FAILED " + name + ": " + got); System.exit(1); } }
    static long now;
    public static void main(String[] a) throws Exception {
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Kolkata"));
        Calendar c = Calendar.getInstance(); c.clear(); c.set(2026, 11, 28, 21, 30); now = c.getTimeInMillis();
        File f = File.createTempFile("study", ".json"); f.delete();
        Understander.Clock clock = new Understander.Clock() { @Override public long now() { return now; } };
        Study s = new Study(f, clock);
        check("today", Study.date(s.today(), "yyyy-MM-dd").equals("2026-12-28") && s.today() == Study.day("2026-12-28"), Study.date(s.today(), "yyyy-MM-dd"));
        now += 3 * 3600_000L; check("half past midnight is the next day", s.today() == Study.day("2026-12-29"), Study.date(s.today(), "yyyy-MM-dd")); now -= 3 * 3600_000L;
        check("bad days", Study.day("2026-02-31") == 0 && Study.day("soon") == 0, "");
        check("midnight", new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm").format(new Date(Study.start(s.today()))).equals("2026-12-28 00:00"), new Date(Study.start(s.today())));

        List<String[]> q = new ArrayList<>();
        for (int i = 1; i <= 7; i++) q.add(new String[]{"Question " + i, "Answer " + i});
        check("adds", s.add("physics motion", q) == 7 && s.add("Physics Motion", q) == 0 && s.decks().size() == 1 && s.decks().get(0).name.equals("Physics motion"), s.decks().size());
        s.add("History", Arrays.asList(new String[]{"When did the revolt start?", "1857"}, new String[]{"", "x"}));
        check("finds a set by its words", s.deck("history").equals("History") && s.deck("motion").equals("Physics motion") && s.deck("chemistry").isEmpty(), s.deck("chemistry"));
        check("all due at first", s.due() == 8 && s.ask("History", 10, false).size() == 1, s.due());
        List<Study.Card> d = s.daily();
        Set<String> decks = new HashSet<>(); for (Study.Card x : d) decks.add(x.deck);
        check("the daily five mixes sets", d.size() == 5 && decks.size() == 2, d.size());
        Study.Round r = new Study.Round("Daily 5", d, true);
        long first = r.now().id;
        check("a miss comes back", r.answer(false, s) && r.now().id != first && r.done() == 0, r.done());
        int asked = 1; while (r.now() != null) { r.answer(true, s); asked++; }
        check("asked once more, then it's over", asked == 6 && r.right == 4 && r.missed() == 1 && r.done() == 5 && s.dailyDone() && s.dailyRow() == 1, asked + " " + r.right);
        List<Long> same = new ArrayList<>(); for (Study.Card x : s.daily()) same.add(x.id);
        check("the same five all day", same.contains(first) && same.size() == 5, same);
        s = new Study(f, clock);
        check("kept", s.questions() == 8 && s.dailyDone() && s.due() == 3, s.due());
        now += 86_400_000L;
        check("tomorrow all of them are back", s.due() == 8 && !s.dailyDone() && s.dailyRow() == 1, s.due());
        for (Study.Card x : s.ask("", 20, false)) s.mark(x.id, true, true);
        s.daily(); s.finishDaily(); check("two days in a row", s.dailyRow() == 2, s.dailyRow());
        now += 86_400_000L; check("then they wait longer", s.due() > 0 && s.due() < 8, s.due());
        now += 86_400_000L * 3; check("a missed day ends the row", s.dailyRow() == 0 && s.due() == 8, s.due());
        now -= 86_400_000L * 5;

        long id = s.doubt("why is the sky blue"); s.doubt("what is inertia");
        s.clear(id, "Light scatters."); check("doubts", s.doubts(true).size() == 1 && s.doubts(false).size() == 2, "");
        s.homework("page 42", "Maths", Study.day("2027-01-01")); s.homework("map of India", "Geography", Study.day("2026-12-30")); s.homework("read chapter 3", "English", 0);
        check("homework, the urgent one first", s.homework().get(0).subject.equals("Geography") && s.homework().get(2).subject.equals("English") && s.homework("maths").what.equals("Page 42") && s.when(s.homework().get(0).due).equals("in 2 days"), s.homework().get(0).what);
        s.didHomework(s.homework("maths").id, true); check("and ticked off", s.homework().size() == 2 && s.homework("quantum") == null, "");

        // exams
        s.exam("chemistry", Study.day("2027-01-06"), Arrays.asList("Atoms", "Chemical bonding", "Acids", "Metals"));
        s.exam("Physics", Study.day("2027-01-09"), Arrays.asList("Motion", "Force", "Gravity", "Work", "Sound"));
        List<Study.Step> p = s.plan();
        Map<Long, Integer> perDay = new TreeMap<>(); Set<String> seen = new HashSet<>(); boolean early = true;
        for (Study.Step x : p) { perDay.merge(x.day, 1, Integer::sum); seen.add(x.what); if (!x.last && x.day >= (x.subject.equals("Chemistry") ? Study.day("2027-01-05") : Study.day("2027-01-08"))) early = false; }
        check("every chapter before its exam", seen.containsAll(Arrays.asList("Atoms", "Chemical bonding", "Acids", "Metals", "Motion", "Force", "Gravity", "Work", "Sound")) && early, s.text());
        check("never more than fits", Collections.max(perDay.values()) <= 2, perDay);
        check("the day before is for going over it", s.text().contains("*Tue 5 Jan*\n\u2022 Chemistry: Go over everything") && s.text().contains("*Fri 8 Jan*\n\u2022 Physics: Go over everything"), s.text());
        long today = s.today(); String what = ""; long exam = 0; for (Study.Step x : p) if (x.day == today && what.isEmpty()) { what = x.what; exam = x.exam; }
        now += 86_400_000L; boolean moved = false; for (Study.Step x : s.plan()) if (x.what.equals(what)) moved = true;
        check("what you missed moves on", !what.isEmpty() && moved, what);
        s.didChapter(exam, what, true); moved = false; for (Study.Step x : s.plan()) if (x.what.equals(what)) moved = true;
        check("what you did is gone", !moved, what);
        s.exam("Biology", s.today() + 2, Arrays.asList("A", "B", "C", "D", "E", "F", "G", "H"));
        check("says when it's too tight", s.tight().startsWith("Biology is tight"), s.tight());
        System.out.println(s.text());
        try { s.exam("Old", s.today() - 1, new ArrayList<String>()); check("no exam in the past", false, ""); } catch (Refused e) { check("no exam in the past", true, ""); }
        System.out.println("ALL " + n + " STUDY TESTS PASSED");
    }
}
