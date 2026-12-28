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
        check("chapters as people say them", Study.chapters("algebra, light and sound, and chapter 5 to 7").toString().equals("[algebra, light and sound, Chapter 5, Chapter 6, Chapter 7]") && Study.chapters("force and gravitation").size() == 2 && Study.chapters("1 se 5").size() == 5
                && Study.chapters("Chemical bonding; Metals").size() == 2 && Study.chapters("").isEmpty() && Study.chapters("cells, tissues and plants").size() == 3 && Study.chapters("algebra, circles and statistics").size() == 3 && Study.chapters("work and energy").size() == 1 && Study.chapters("life processes, control and coordination").size() == 2 && Study.chapters("maths aur physics aur chemistry").size() == 3 && Study.chapters("chapters are motion, work and energy").toString().equals("[motion, work and energy]"), Study.chapters("algebra, light and sound, and chapter 5 to 7"));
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
        s.exam("Geography", s.today() + 20, Arrays.asList("Chapter 1", "Chapter 2", "Chapter 3", "Rivers and lakes"));
        check("chapter 3 is chapter 3", s.chapter("", "chapter 3")[1].equals("Chapter 3") && s.chapter("", "chapter three")[1].equals("Chapter 3") && s.chapter("", "chapter 7") == null && s.chapter("geography", "chapter 1")[1].equals("Chapter 1")
                && s.chapter("", "rivers and lakes")[1].equals("Rivers and lakes") && s.chapter("", "gravity")[1].equals("Gravity") && s.chapter("maths", "chapter 3") == null && s.chapter("", "my room") == null, "");
        for (Study.Exam e : s.exams()) if (e.subject.equals("Geography")) s.remove("exams", e.id);
        s.exam("Biology", s.today() + 2, Arrays.asList("A", "B", "C", "D", "E", "F", "G", "H"));
        check("says when it's too tight", s.tight().startsWith("Biology is tight"), s.tight());
        System.out.println(s.text());
        try { s.exam("Old", s.today() - 1, new ArrayList<String>()); check("no exam in the past", false, ""); } catch (Refused e) { check("no exam in the past", true, ""); }
        // what can be said without any AI
        Understander u = new Understander(new LocalStore(File.createTempFile("mem", ".json"), clock), clock);
        String[][] say = {{"I want to study", "[start_focus]"}, {"start focus session", "[start_focus]"}, {"study session", "[start_focus]"}, {"mujhe padhna hai", "[start_focus]"}, {"ab ek ghante padhai karni hai", "[start_focus{minutes=60}]"}, {"padhai shuru karo", "[start_focus]"}, {"पढ़ाई करनी है", "[start_focus]"}, {"5 more minutes", "[extend_focus{minutes=5}]"}, {"aur 10 minute", "[extend_focus{minutes=10}]"},
                {"block Instagram and games", "[block{name=Instagram}, block{name=games}]"}, {"quiz me on physics", "[study{mode=quiz, topic=physics}]"}, {"daily five", "[study{mode=daily_5}]"}, {"let me explain photosynthesis", "[study{mode=teach_back, topic=photosynthesis}]"}, {"help me with my homework", "[study{mode=homework}]"}, {"practice english", "[study{mode=language, topic=english}]"},
                {"I have a doubt about inertia", "[doubt{action=add, text=inertia}]"}, {"my doubts", "[doubt{action=list}]"}, {"what's my homework", "[homework{action=list}]"}, {"done with my maths homework", "[homework{action=done, what=maths}]"}, {"search laws of motion on study youtube", "[study_youtube{action=search, text=laws of motion}]"}, {"magnet brains is a study channel", "[study_youtube{action=allow_channel, text=magnet brains}]"},
                {"limit reels to 20 minutes a day", "[limits{what=reels_a_day, minutes=20}]"}, {"earn my reels", "[limits{what=earn_reels, on=true}]"}, {"sleep mode from 10:30 pm to 6 am", "[limits{what=sleep, on=true, from=22:30, to=06:00}]"}, {"sleep mode at 11", "[limits{what=sleep, on=true, from=23:00}]"}, {"put my plan in google calendar", "[exam{action=calendar}]"}, {"send my study plan on whatsapp to papa", "[exam{action=whatsapp, who=papa}]"},
                {"study with a friend", "[friend{action=start}]"}, {"study with my friend for 45 minutes", "[friend{action=start, minutes=45}]"}, {"study with Rahul", "[friend{action=start, who=Rahul}]"}, {"join K7MP-Q2XA", "[friend{action=join, code=K7MPQ2XA}]"}, {"join k7mp q2xa", "[friend{action=join, code=K7MPQ2XA}]"}, {"class mode for 40 minutes", "[class_mode{minutes=40}]"}, {"class mode until 2 pm", "[class_mode{until=14:00}]"}, {"class mode monday to friday from 8 to 2", "[class_mode{days=0,1,2,3,4, from=08:00, until=14:00}]"}, {"I'm in class until 1:30", "[class_mode{until=13:30}]"}, {"mock test on chemical bonding", "[mock_test{topic=chemical bonding}]"}, {"no homework today", "[reply{text=Good. Then today is yours.}]"},
                {"message mummy that my homework is done", "[send_text{who=mummy, text=my homework is done, app=whatsapp}]"}, {"open instagram", "[open_website{site=instagram}]"}, {"play lofi on youtube", "[play_youtube{query=lofi}]"}, {"call papa", "[call{who=papa}]"}, {"what is homework in hindi", "[]"}, {"explain newton's first law", "[]"}};
        for (String[] x : say) check("\u201c" + x[0] + "\u201d", String.valueOf(u.read(x[0])).equals(x[1]), u.read(x[0]));
        // after "What should I close?"
        String[][] close = {{"Instagram and games.", "[block{name=Instagram}, block{name=games}]"}, {"Just Instagram", "[block{name=Instagram}]"}, {"Only Instagram and YouTube please", "[block{name=Instagram}, block{name=YouTube}]"}, {"Everything except WhatsApp.", "[block{name=everything}]"}, {"everything", "[block{name=everything}]"},
                {"Umm, Instagram, Snapchat and all the games on my phone", "[block{name=Instagram}, block{name=Snapchat}, block{name=all the games}]"}, {"block Instagram for one hour", "[start_focus{minutes=60, keep=true}, block{name=Instagram}]"}, {"Instagram aur games band karo", "[block{name=Instagram}, block{name=games}]"},
                {"nothing", "[]"}, {"No, thanks.", "[]"}, {"kuch nahi", "[]"}, {"Yeah, YouTube", "[block{name=YouTube}]"}, {"इंस्टाग्राम और गेम्स", "[block{name=instagram}, block{name=games}]"}, {"what is the capital of France and why is it called that by the people", "null"}};
        for (String[] x : close) check("\u201c" + x[0] + "\u201d as an answer", String.valueOf(Understander.toClose(x[0])).equals(x[1]), Understander.toClose(x[0]));
        // "it" is the plan, right after the plan
        Understander w = new Understander(new LocalStore(File.createTempFile("mem", ".json"), clock), clock);
        w.read("my maths exam is on 10 january"); w.read("algebra and geometry");
        check("send it on WhatsApp", String.valueOf(w.read("send it on WhatsApp")).equals("[exam{action=whatsapp}]"), w.read("send it on WhatsApp"));
        check("send it to Rahul", String.valueOf(w.read("send it to Rahul")).equals("[exam{action=whatsapp, who=Rahul}]"), w.read("send it to Rahul"));
        check("put it in my calendar", String.valueOf(w.read("now put it in my calendar")).equals("[exam{action=calendar}]"), w.read("now put it in my calendar"));
        check("homework with its day", u.read("maths homework page 42 due tomorrow").get(0).str("due").matches("\\d{4}-\\d\\d-\\d\\d") && u.read("maths homework page 42 due tomorrow").get(0).str("what").equals("page 42"), u.read("maths homework page 42 due tomorrow"));
        check("kinds of apps", Kinds.of("all games").equals(Kinds.GAMES) && Kinds.of("social media apps").equals(Kinds.SOCIAL) && Kinds.of("reels").equals(Kinds.REELS) && Kinds.of("sab kuch").equals(Kinds.ALL) && Kinds.of("Instagram").isEmpty() && Kinds.parts("Instagram, YouTube aur games").size() == 3, Kinds.parts("Instagram, YouTube aur games"));
        check("which app is which", Kinds.fits(Kinds.GAMES, "com.some.game", 0, true) && !Kinds.fits(Kinds.SOCIAL, "com.whatsapp", 4, false) && Kinds.fits(Kinds.ALL, "com.instagram.android", 4, false) && !Kinds.fits(Kinds.ALL, "com.google.android.apps.maps", 6, false), "");
        // the live voice's functions
        for (Map<String, Object> x : LiveTools.functions(false, false, false)) if (Arrays.asList("study", "doubt", "homework", "limits", "clipboard", "photo", "class_mode").contains(x.get("name"))) check("the voice may call " + x.get("name"), LiveTools.acts((String) x.get("name"), new HashMap<String, Object>()) != null && LiveTools.acts((String) x.get("name"), new HashMap<String, Object>()).isEmpty(), "");
        System.out.println("ALL " + n + " STUDY TESTS PASSED");
    }
}
