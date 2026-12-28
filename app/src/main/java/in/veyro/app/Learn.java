package in.veyro.app;

import android.content.Context;
import android.content.Intent;
import in.veyro.core.Act;
import in.veyro.core.Cloud;
import in.veyro.core.Limits;
import in.veyro.core.Refused;
import in.veyro.core.Study;
import in.veyro.core.Tutor;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Everything for studying, however it was asked for: by the live voice, typed, or tapped in the app. Results are plain sentences, with a little more for the voice. */
final class Learn {
    private Learn() {}
    private static final List<String> MINE = Arrays.asList("study", "quiz_answer", "make_questions", "doubt", "homework", "exam", "study_youtube", "video_notes", "mock_test", "limits", "clipboard", "photo", "class_mode", "friend");
    static boolean knows(String name) { return MINE.contains(name); }
    /** Needs the internet, the camera, or another app, so it can't be done in an instant. */
    static boolean slow(Act x) { return x.is("make_questions", "video_notes", "mock_test", "clipboard", "friend") || (x.is("exam") && Arrays.asList("whatsapp", "calendar").contains(x.str("action"))) || (x.is("study") && Arrays.asList("homework", "doubts").contains(x.str("mode"))); }

    // ---------------------------------------------------------------- the round of questions that's going on
    static Study.Round round;
    static Study.Card before;                                                             // the question that was just answered
    static boolean right;
    static long judged;
    static Tutor.Paper paper;
    static long paperEnds;
    static String mode = "", topic = "";
    private static long until;
    /** For the AI, whichever way you talk to it. */
    static String context() {
        StringBuilder b = new StringBuilder();
        if (!mode.isEmpty() && System.currentTimeMillis() < until) b.append("\nThey're studying with you right now. ").append(Tutor.how(mode, topic));
        Study s = App.get().study;
        int due = s.due();
        if (due > 0) b.append("\nRevision questions waiting: ").append(due).append('.');
        List<Study.Homework> h = s.homework();
        if (!h.isEmpty()) b.append("\nHomework: ").append(h.size()).append(" open, next: ").append(line(h.get(0))).append('.');
        List<Study.Exam> e = s.exams();
        if (!e.isEmpty()) b.append("\nNext exam: ").append(e.get(0).subject).append(' ').append(s.when(e.get(0).day)).append('.');
        String c = closed();
        b.append(c.isEmpty() ? "\nNo apps are set to close during focus yet." : "\nClosed during focus: " + c + ".");
        if (!Permit.blocking(App.get())) b.append("\nBlocking needs switches in Android's settings that are still off. The function that blocks opens the page by itself.").append(Permit.strict(Permit.USAGE) ? " If they say that Android refuses the switch or shows \u201cRestricted setting\u201d, call set with restricted_setting: it opens Veyro's App info. " + Permit.HOW + " Then they come back." : "");
        return b.toString();
    }
    static void mode(String kind, String about) { mode = kind.equals("off") ? "" : kind; topic = about; until = System.currentTimeMillis() + 40 * 60_000L; spoke = System.currentTimeMillis(); }
    private static long spoke;
    /** You're in the middle of explaining or practising something: what you type is part of that, not a command. The AI can still act on it. */
    static boolean chatting() { boolean on = mode.matches("language|teach_back|homework|doubts") && System.currentTimeMillis() - spoke < 6 * 60_000L; if (on) spoke = System.currentTimeMillis(); return on; }

    static String closed() { return names(App.get().focus.blockedApps(), 3); }
    static String names(List<String> apps, int most) {
        List<String> n = new ArrayList<>();
        for (String p : apps) if (App.get().apps.all().containsKey(p)) n.add(App.get().apps.name(p));
        if (n.size() > most + 1) { int more = n.size() - most; n = new ArrayList<>(n.subList(0, most)); n.add(more + " more"); }
        return Doer.join(n);
    }
    /** "Maths, page 42", but "Maths, NCERT page 42". */
    static String name(Study.Homework h) {
        String w = h.what;
        if (h.subject.isEmpty()) return w;
        if (w.length() > 1 && Character.isLowerCase(w.charAt(1))) w = w.substring(0, 1).toLowerCase(java.util.Locale.ROOT) + w.substring(1);
        return h.subject + ", " + w;
    }
    static String line(Study.Homework h) { return name(h) + (h.due == 0 ? "" : ", due " + App.get().study.when(h.due)); }

    // ---------------------------------------------------------------- doing it
    private static String s(Map<String, Object> a, String k) { Object v = a.get(k); return v == null ? "" : v instanceof Double && (Double) v == Math.rint((Double) v) ? String.valueOf(((Double) v).longValue()) : String.valueOf(v).trim(); }
    private static int n(Map<String, Object> a, String k, int or) { Object v = a.get(k); return v instanceof Number ? ((Number) v).intValue() : or; }
    private static Map<String, Object> say(String t) { Map<String, Object> m = new LinkedHashMap<>(); m.put("result", t); return m; }
    private static Map<String, Object> with(Map<String, Object> m, Object... kv) { for (int i = 0; i + 1 < kv.length; i += 2) m.put((String) kv[i], kv[i + 1]); return m; }
    private static void page(String p) { App.MAIN.post(() -> App.open(App.get(), p)); }

    /** "Chapter 3 is done": ticked off in the exam plan. "" when there's no such chapter. */
    static String chapterDone(String said) {
        Study st = App.get().study;
        Object[] hit = st.chapter("", said);
        if (hit == null) return "";
        st.didChapter(((Study.Exam) hit[0]).id, (String) hit[1], true);
        return String.valueOf(plan("Ticked off: " + hit[1] + ". ").get("result"));
    }

    /** Typed, or planned by the AI: the answer as a sentence. */
    static String typed(Act a) { return String.valueOf(run(a.tool, a.args, false).get("result")); }

    static Map<String, Object> run(String name, Map<String, Object> a, boolean voice) {
        App app = App.get();
        Study st = app.study;
        String action = s(a, "action"), text = s(a, "text"), about = s(a, "topic");
        switch (name) {
            case "study": return study(s(a, "mode"), about, voice);
            case "quiz_answer": return answered(Boolean.TRUE.equals(a.get("right")));
            case "photo": {
                byte[] b = Photo.take();
                if (b == null) throw new Refused("They didn't take a photo.");
                Map<String, Object> m = say("The photo was just sent to you.");
                m.put("jpeg", b);
                return m;
            }
            case "make_questions": {
                String from = s(a, "from");
                Tutor.Set q = from.equals("photo") ? photo(about) : from.equals("screen") ? screen(about) : questions(text, about);
                String deck = save(q, about);
                return with(say("I made " + q.questions.size() + " questions about " + deck + ". Say \u201cquiz me\u201d to start."), "set", deck, "first_question", q.questions.get(0)[0], "note", "Offer to start the quiz now.");
            }
            case "doubt": {
                if (action.equals("add")) { st.doubt(text); int n = st.doubts(true).size(); return say("It's in your doubt box" + (n > 1 ? ", with " + (n - 1) + " more" : "") + ". Say \u201cclear my doubts\u201d when you have time."); }
                if (action.equals("clear")) {
                    long id = n(a, "id", 0);
                    for (Study.Doubt d : st.doubts(true)) if (id == 0 && !text.isEmpty() && in.veyro.core.Text.ratio(d.text.toLowerCase(), text.toLowerCase()) > .5) id = d.id;
                    if (id == 0) throw new Refused("Which doubt? Give its id.");
                    st.clear(id, "");
                    return with(say("Cleared. " + left(st.doubts(true).size(), "doubt") + " left."), "doubts", doubts());
                }
                List<Study.Doubt> l = st.doubts(true);
                if (!voice) page("doubts");
                return with(say(l.isEmpty() ? "Your doubt box is empty." : left(l.size(), "doubt") + " waiting: " + l.get(0).text + (l.size() > 1 ? ", and " + (l.size() - 1) + " more." : ".")), "doubts", doubts());
            }
            case "homework": {
                if (action.equals("add")) {
                    long day = Study.day(s(a, "due"));
                    st.homework(s(a, "what"), s(a, "subject"), day);
                    if (day > 0) remind(s(a, "subject").isEmpty() ? s(a, "what") : s(a, "subject") + ", " + s(a, "what"), day);
                    return say("Noted: " + (s(a, "subject").isEmpty() ? "" : s(a, "subject") + ", ") + s(a, "what") + (day > 0 ? ", due " + st.when(day) + ". I'll remind you" : "") + ".");
                }
                List<Study.Homework> l = st.homework();
                if (action.equals("done")) {
                    Study.Homework h = st.homework(s(a, "what").isEmpty() ? s(a, "subject") : s(a, "what"));
                    if (h == null && l.size() == 1) h = l.get(0);
                    if (h == null) throw new Refused(l.isEmpty() ? "There's no homework on your list." : "Which one? On your list: " + list(l) + ".");
                    st.didHomework(h.id, true);
                    l = st.homework();
                    return say("Done: " + h.what + ". " + (l.isEmpty() ? "Nothing left." : left(l.size(), "thing") + " left."));
                }
                if (!voice) page("homework");
                return say(l.isEmpty() ? "No homework on your list." : "To do: " + list(l) + ".");
            }
            case "exam": return exam(action, a, voice);
            case "study_youtube": {
                if (action.endsWith("channel")) {
                    String c = text.isEmpty() ? Tube.channel() : text;
                    if (c.isEmpty()) throw new Refused("Which channel? Say its name.");
                    if (action.startsWith("remove")) { app.focus.removeChannel(c); Tube.changed(c); return say(c + " isn't a study channel any more."); }
                    app.focus.addChannel(c);
                    Tube.changed(c);
                    return say("Okay, " + c + " is a study channel from now on.");
                }
                Tube.search(text);
                return say(text.isEmpty() ? "Study YouTube is open. Search for what you want to learn." : "Here's " + text + ". Only study videos open here.");
            }
            case "video_notes": {
                String url = s(a, "link").contains("youtu") ? s(a, "link") : !Tube.video().isEmpty() ? Tube.video() : app.video();
                if (url.isEmpty()) throw new Refused("Share a YouTube video to Veyro first: open it, tap Share, then Veyro.");
                Tutor.Set v = Tutor.set(app.cloud.watch(url, Tutor.video(10)));
                if (v.notes.isEmpty()) throw new Refused("I couldn't make notes from that video.");
                String t = v.title.isEmpty() ? "Notes from the video" : v.title;
                st.note(t, v.notes, url);
                String deck = v.questions.isEmpty() ? "" : save(v, "");
                if (!voice) page("notes");
                return with(say("The notes are ready" + (deck.isEmpty() ? "." : ", with " + v.questions.size() + " questions for your revision.")), "title", t, "notes", v.notes, "note", "They're also shown on the screen and saved under Study, Notes. Tell them the two most important points.");
            }
            case "mock_test": {
                int n = Math.max(3, Math.min(20, n(a, "questions", 10)));
                Job.status("Writing your test");
                paper = Tutor.test(app.cloud.chat(Arrays.asList(Cloud.message("system", Tutor.SYSTEM), Cloud.message("user", Tutor.paper(about, s(a, "level").isEmpty() ? app.prefs.getString("level", "") : s(a, "level"), n))), true, "text", 6000));
                paperEnds = System.currentTimeMillis() + paper.items.size() * 60_000L;
                page("test");
                return with(say("Your test is on the screen: " + paper.items.size() + " questions, " + paper.items.size() + " minutes. Good luck."), "note", "Don't give answers while it runs.");
            }
            case "friend": {
                if (action.equals("join")) return say(Mate.join(s(a, "code")));
                if (action.equals("streaks")) { List<in.veyro.core.Room.Friend> l = app.room.friends(); if (!voice) page("friends"); if (l.isEmpty()) return say("You haven't studied with a friend yet. Say \u201cstudy with a friend\u201d to invite one."); List<String> t = new ArrayList<>(); for (in.veyro.core.Room.Friend f : l) t.add((f.name.isEmpty() ? "a friend" : f.name) + ": " + f.streak + (f.streak == 1 ? " day" : " days")); return say("Together: " + Doer.join(t) + "."); }
                String to = "", who = s(a, "who");
                for (in.veyro.core.Room.Friend f : app.room.friends()) if (!who.isEmpty() && in.veyro.core.Names.fit(who, f.name) > .75) to = f.code;
                String t = Mate.start(n(a, "minutes", 25), to);
                if (voice || !who.isEmpty()) { if (!who.isEmpty()) return with(say(Hands.ready() ? Skills.message(who, t, "whatsapp") : Skills.offer(who, t, "whatsapp", false)), "invitation", t); }
                Skills.share(t);
                return with(say("Your round is running. Pick your friend in WhatsApp and send the invitation."), "invitation", t);
            }
            case "class_mode": {
                String until = s(a, "until");
                if (!s(a, "days").isEmpty()) return say(Klass.weekly(s(a, "days"), s(a, "from"), until));
                int m = n(a, "minutes", 0);
                if (m == 0 && Klass.minute(until) >= 0) { java.util.Calendar c = java.util.Calendar.getInstance(); m = Klass.minute(until) - c.get(java.util.Calendar.HOUR_OF_DAY) * 60 - c.get(java.util.Calendar.MINUTE); if (m <= 0) throw new Refused("That time is already over."); }
                return say(Klass.start(m == 0 ? 45 : m));
            }
            case "limits": return limits(s(a, "what"), a);
            case "clipboard": return clipboard(action, text, s(a, "into"));
            default: throw new Refused("I can't do that.");
        }
    }
    private static String left(int n, String what) { return n == 0 ? "No " + what + "s" : n == 1 ? "1 " + what : n + " " + what + "s"; }
    private static String list(List<Study.Homework> l) { List<String> n = new ArrayList<>(); for (Study.Homework h : l.subList(0, Math.min(5, l.size()))) n.add(line(h)); return String.join("; ", n); }
    private static List<Object> doubts() { List<Object> l = new ArrayList<>(); for (Study.Doubt d : App.get().study.doubts(true)) { Map<String, Object> m = new LinkedHashMap<>(); m.put("id", d.id); m.put("doubt", d.text); l.add(m); } return l; }
    /** The evening before, or in a while when that's already over. */
    private static void remind(String what, long day) {
        long at = Study.start(day - 1) + 19 * 3_600_000L, now = System.currentTimeMillis();
        if (at < now + 600_000) at = Math.min(now + 2 * 3_600_000L, Study.start(day) - 90 * 60_000L);
        if (at < now + 60_000) return;
        App.get().store.addReminder("Homework: " + what, at / 1000);
        App.MAIN.post(() -> Alarms.next(App.get()));
    }

    // ---------------------------------------------------------------- quiz, and the other ways of studying
    private static Map<String, Object> study(String kind, String about, boolean voice) {
        App app = App.get();
        if (kind.equals("off")) { round = null; mode("off", ""); app.tell(); return say(Tutor.how("off", "")); }
        if (!Arrays.asList("quiz", "daily_5", "teach_back", "homework", "language", "doubts").contains(kind)) throw new Refused("There's no such way of studying.");
        if (kind.equals("quiz") || kind.equals("daily_5")) {
            begin(about, kind.equals("daily_5"));
            if (voice) { mode("quiz", about); if (MainActivity.visible) page("quiz"); return question(with(new LinkedHashMap<>(), "how", Tutor.how("quiz", ""))); }
            page("quiz");
            return say(round.total + (round.total == 1 ? " question" : " questions") + ". Here's the first one.");
        }
        mode(kind, about);
        if (voice) {
            Map<String, Object> m = with(new LinkedHashMap<>(), "how", Tutor.how(kind, about));
            if (kind.equals("doubts")) m.put("doubts", doubts());
            if (kind.equals("homework")) m.put("note", "If the question is on paper, call photo. If it's on their screen, call look.");
            return m;
        }
        switch (kind) {
            case "teach_back": return say("Okay, I'm your student. Explain" + (about.isEmpty() ? " something you've learnt" : " " + about) + " to me.");
            case "language": return say(about.toLowerCase().contains("hindi") ? "Chaliye, baat karte hain. Aaj aapka din kaisa raha?" : "Okay, let's talk. How was your day today?");
            case "doubts": { List<Study.Doubt> l = app.study.doubts(true); if (l.isEmpty()) { mode("off", ""); return say("Your doubt box is empty."); } return say("First one: " + l.get(0).text + " " + ask(l.get(0).text)); }
            default: {
                byte[] b = about.isEmpty() || about.length() < 12 ? Photo.take() : null;
                if (b == null) return say("Tell me the question, and which step you're stuck on.");
                Job.status("Reading the question");
                return say(app.cloud.look("Here's my homework. " + about, android.util.Base64.encodeToString(b, android.util.Base64.NO_WRAP), Tutor.how("homework", about) + " Read the question in the picture. Say in one sentence which question you mean, then give one small hint for the first step. Plain sentences without markdown, in the language of the question or Hinglish.").replaceAll("[*#`]", ""));
            }
        }
    }
    private static String ask(String doubt) { return App.get().cloud.chat(Arrays.asList(Cloud.message("system", "Explain it to a school student in four short sentences with an everyday example, without markdown. Same language as the question."), Cloud.message("user", doubt)), false, "text", 500).replaceAll("[*#`]", ""); }

    /** Sets up a round. Throws Refused when there's nothing to ask. */
    static void begin(String about, boolean daily) {
        Study s = App.get().study;
        String deck = s.deck(about);
        if (!about.isEmpty() && deck.isEmpty()) throw new Refused("There are no questions about " + about + " yet. I can make some: from a photo of your notes, from text, or just from the topic.");
        List<Study.Card> l = daily ? s.daily() : s.ask(deck, 10, false);
        if (l.isEmpty()) l = s.ask(deck, 10, true);
        if (l.isEmpty()) throw new Refused("You have no questions yet. I can make some: from a photo of your notes, from text, or just from a topic.");
        round = new Study.Round(daily ? "Daily 5" : deck.isEmpty() ? "Revision" : deck, l, daily);
        before = null;
        App.get().tell();
    }
    private static Map<String, Object> question(Map<String, Object> m) {
        Study.Card c = round == null ? null : round.now();
        if (c == null) return m;
        m.put("question", c.q); m.put("correct_answer", c.a); m.put("left", round.total - round.done());
        return m;
    }
    /** Your answer to the question that's open. */
    static Map<String, Object> answered(boolean ok) {
        if (round == null || round.now() == null) return say("No quiz is running.");
        before = round.now();
        right = ok;
        judged = System.currentTimeMillis();
        boolean again = round.answer(ok, App.get().study);
        App.get().tell();
        Map<String, Object> m = new LinkedHashMap<>();
        if (!ok) m.put("note", again ? "This one comes back in a moment." : "This one comes back tomorrow.");
        if (round.now() == null) {
            mode("off", "");
            return with(m, "finished", true, "result", round.right + " of " + round.total + " right at the first try." + (round.missed() > 0 ? " " + round.missed() + " to look at again tomorrow." : " Perfect round.") + (round.daily && App.get().study.dailyRow() > 1 ? " " + App.get().study.dailyRow() + " days in a row." : ""));
        }
        return question(m);
    }
    /** A typed answer, judged by the AI. {right or null, what to say} */
    static Object[] judge(String said) {
        Study.Card c = round == null ? null : round.now();
        if (c == null) return new Object[]{null, ""};
        return Tutor.checked(App.get().cloud.chat(Arrays.asList(Cloud.message("system", Tutor.SYSTEM), Cloud.message("user", Tutor.check(c.q, c.a, said))), true, "text", 300));
    }

    // ---------------------------------------------------------------- making questions
    static Tutor.Set questions(String notes, String about) {
        if (notes.isEmpty() && about.isEmpty()) throw new Refused("What should the questions be about?");
        Job.status("Making questions");
        boolean only = notes.length() < 90;
        return good(App.get().cloud.chat(Arrays.asList(Cloud.message("system", Tutor.SYSTEM), Cloud.message("user", only ? Tutor.topic(about.isEmpty() ? notes : about + (notes.isEmpty() ? "" : " (" + notes + ")"), 10) : Tutor.cards(notes, about, 12))), true, "text", 4000));
    }
    static Tutor.Set photo(String about) {
        byte[] b = Photo.take();
        if (b == null) throw new Refused("There was no photo.");
        Job.status("Reading your notes");
        return good(App.get().cloud.look(Tutor.cards("", about, 12), android.util.Base64.encodeToString(b, android.util.Base64.NO_WRAP), Tutor.SYSTEM));
    }
    private static Tutor.Set screen(String about) {
        Eyes.Sight e = Eyes.look(true);
        if (e.words.length() > 200) return questions(e.words, about.isEmpty() ? "what this screen teaches" : about);
        if (e.jpeg == null) throw new Refused("I couldn't read this screen.");
        return good(App.get().cloud.look(Tutor.cards("", about, 12), android.util.Base64.encodeToString(e.jpeg, android.util.Base64.NO_WRAP), Tutor.SYSTEM));
    }
    private static Tutor.Set good(String raw) { Tutor.Set s = Tutor.set(raw); if (s.questions.isEmpty()) throw new Refused("I found nothing to ask about in that. Is the page sharp and readable?"); return s; }
    static String save(Tutor.Set q, String about) {
        String deck = q.subject.isEmpty() ? about.isEmpty() ? "My notes" : about : q.subject;
        App.get().study.add(deck, q.questions);
        String real = App.get().study.deck(deck);
        return real.isEmpty() ? deck : real;
    }

    // ---------------------------------------------------------------- exams
    private static Map<String, Object> exam(String action, Map<String, Object> a, boolean voice) {
        Study st = App.get().study;
        if (a.containsKey("minutes_a_day")) st.minutes(n(a, "minutes_a_day", 90));
        if (!s(a, "at").isEmpty()) st.startsAt(s(a, "at"));
        switch (action) {
            case "add": {
                long day = Study.day(s(a, "date"));
                if (day == 0) throw new Refused("When is the exam? I need the date.");
                st.exam(s(a, "subject"), day, Study.chapters(s(a, "chapters")));
                if (!voice && s(a, "chapters").isEmpty() && open(st, s(a, "subject"))) { Brain.wantsChapters(s(a, "subject"), s(a, "date")); return say("Your " + s(a, "subject") + " exam is " + st.when(day) + ". Which chapters are in it? I'll make you a plan."); }
                if (!voice) page("exams");
                return with(plan("Your " + s(a, "subject") + " exam is " + st.when(day) + ". "), "note", s(a, "chapters").isEmpty() ? "Ask which chapters are in it, then call this again with them." : "Offer to put the plan into their calendar, or to send it to them on WhatsApp.");
            }
            case "chapter_done": {
                Object[] hit = st.chapter(s(a, "subject"), s(a, "chapters"));
                if (hit == null) throw new Refused("I couldn't find that chapter in your plan.");
                st.didChapter(((Study.Exam) hit[0]).id, (String) hit[1], true);
                return plan("Ticked off: " + hit[1] + ". ");
            }
            case "remove": {
                for (Study.Exam e : st.exams()) if (in.veyro.core.Text.ratio(e.subject.toLowerCase(), s(a, "subject").toLowerCase()) > .6) { st.remove("exams", e.id); return say("Removed the " + e.subject + " exam."); }
                throw new Refused("I couldn't find that exam.");
            }
            case "calendar": return say(Planner.calendar());
            case "whatsapp": {
                if (st.exams().isEmpty()) throw new Refused("There's no plan yet. Tell me the subject, the date and the chapters.");
                String who = s(a, "who"), t = st.text();
                if (who.isEmpty()) { Skills.share(t); return say("The plan is in WhatsApp. Pick who gets it, and press send."); }
                return say(Hands.ready() ? Skills.message(who, t, "whatsapp") : Skills.offer(who, t, "whatsapp", false));
            }
            default:
                if (!voice) page("exams");
                if (st.exams().isEmpty()) return say("You have no exams yet. Tell me the subject, the date and the chapters, and I'll make a plan.");
                return plan("");
        }
    }
    /** No chapters yet for this exam. */
    private static boolean open(Study st, String subject) { for (Study.Exam e : st.exams()) if (e.subject.equalsIgnoreCase(subject.trim())) return e.chapters.isEmpty(); return true; }
    private static Map<String, Object> plan(String head) {
        Study st = App.get().study;
        StringBuilder today = new StringBuilder();
        for (Study.Step x : st.plan()) if (x.day == st.today()) today.append(today.length() > 0 ? ", then " : "").append(x.subject).append(": ").append(x.what).append(" for ").append(x.minutes).append(" minutes");
        String tight = st.tight();
        return with(say(head + (today.length() == 0 ? "Nothing planned for today." : "Today: " + today + ".") + (tight.isEmpty() ? "" : " " + tight)), "whole_plan", st.text());
    }

    // ---------------------------------------------------------------- limits
    private static Map<String, Object> limits(String what, Map<String, Object> a) {
        App app = App.get();
        Limits l = app.limits;
        boolean on = !Boolean.FALSE.equals(a.get("on"));
        String said;
        switch (what) {
            case "reels_a_day": {
                int n = on ? n(a, "minutes", 20) : 0;
                if (n < l.daily() || l.daily() == 0 || l.check() == Limits.FREE) l.daily(n); else throw new Refused("Today's minutes are used up. You can change the limit tomorrow.");
                said = n == 0 ? "The daily limit is off." : n + " minutes a day for " + endless() + ". After that they close until tomorrow.";
                break;
            }
            case "earn_reels": l.earns(on); said = on ? "Deal. 25 minutes of study earn you 5 minutes of " + endless() + ". Until then they stay closed." : "You don't have to earn them any more."; break;
            case "sleep": {
                if (!on) { if (l.night()) throw new Refused("It's sleep time now. You can switch it off in the morning."); l.sleep("", ""); said = "Sleep mode is off."; break; }
                String from = s(a, "from").isEmpty() ? l.sleepFrom().isEmpty() ? "22:30" : l.sleepFrom() : s(a, "from"), to = s(a, "to").isEmpty() ? l.sleepTo() : s(a, "to");
                l.sleep(from, to);
                said = "From " + Doer.pretty(from) + " to " + Doer.pretty(to) + ", " + (nightly().isEmpty() ? "distracting apps" : names(nightly(), 3)) + (nightly().size() == 1 ? " stays" : " stay") + " closed. Sleep well.";
                break;
            }
            default: throw new Refused("Which limit: minutes a day, earning them, or sleep?");
        }
        App.MAIN.post(() -> { app.tell(); Companion.update(app); });
        String note = l.any() ? Permit.open(app) : "";
        return say(said + (note.isEmpty() ? "" : " " + note));
    }
    /** The endless apps on this phone, in words. */
    /** What sleep time closes: everything distracting, and what's on your own list. */
    static List<String> nightly() { List<String> l = app(in.veyro.core.Kinds.ALL); for (String p : App.get().focus.blockedApps()) if (!l.contains(p) && !App.get().apps.untouchable().contains(p)) l.add(p); return l; }
    static String endless() { String n = names(app(in.veyro.core.Kinds.REELS), 3); return n.isEmpty() ? "reels" : n; }
    static List<String> app(String kind) {
        List<String> l = new ArrayList<>();
        java.util.Set<String> never = App.get().apps.untouchable();
        android.content.pm.PackageManager pm = App.get().getPackageManager();
        for (String p : App.get().apps.all().keySet()) {
            if (never.contains(p)) continue;
            int c = -1; boolean game = false;
            try { android.content.pm.ApplicationInfo i = pm.getApplicationInfo(p, 0); c = i.category; game = (i.flags & android.content.pm.ApplicationInfo.FLAG_IS_GAME) != 0; } catch (android.content.pm.PackageManager.NameNotFoundException ignored) { }
            if (in.veyro.core.Kinds.fits(kind, p, c, game)) l.add(p);
        }
        return l;
    }

    /** "Instagram and games": closes each of them during focus and says which ones that are. */
    static String block(String said) {
        App app = App.get();
        if (said.trim().isEmpty()) { Brain.wantsApps(); return "What should I close? Say the names, like Instagram and games."; }
        List<String> done = new ArrayList<>(), not = new ArrayList<>();
        String never = "";
        for (String part : in.veyro.core.Kinds.parts(said)) {
            String kind = in.veyro.core.Kinds.of(part);
            if (!kind.isEmpty()) { List<String> l = app(kind); if (l.isEmpty()) not.add("any " + (kind.equals(in.veyro.core.Kinds.ALL) ? "distracting apps" : kind)); for (String p : l) { app.focus.blockApp(p); if (!done.contains(p)) done.add(p); } continue; }
            String pkg = app.apps.find(part), site = in.veyro.core.Grammar.siteUrl(part);
            if (pkg != null && app.apps.untouchable().contains(pkg)) { never = " I never close " + app.apps.name(pkg) + ", so your phone stays usable."; continue; }
            if (site != null) app.focus.blockSite(site);
            if (pkg != null) { app.focus.blockApp(pkg); if (!done.contains(pkg)) done.add(pkg); }
            else if (site != null) done.add("site:" + part);
            else not.add(part);
        }
        List<String> n = new ArrayList<>();
        for (String p : done) n.add(p.startsWith("site:") ? Character.toUpperCase(p.charAt(5)) + p.substring(6) : app.apps.name(p));
        if (n.isEmpty() && !never.isEmpty()) throw new Refused(never.trim());
        if (n.isEmpty()) throw new Refused("I couldn't find " + Doer.join(not) + " on this phone.");
        int more = n.size() - 6;
        if (more > 1) { n = new ArrayList<>(n.subList(0, 6)); n.add(more + " more"); }
        boolean running = app.focus.status().active;
        return Doer.join(n) + (n.size() == 1 ? " is" : " are") + (running ? " closed until this ends." : " closed during focus.") + (not.isEmpty() ? "" : " I couldn't find " + Doer.join(not) + ".") + never;
    }

    // ---------------------------------------------------------------- copy and paste
    private static Map<String, Object> clipboard(String action, String text, String into) {
        if (action.equals("read")) { String t = Clip.get(); if (t.isEmpty()) throw new Refused("Nothing is copied, or Android doesn't let me read it right now."); return with(say("Copied: " + (t.length() > 300 ? t.substring(0, 300) + "…" : t)), "text", t.length() > 4000 ? t.substring(0, 4000) : t); }
        if (action.equals("copy") && text.isEmpty() && Clip.selected()) return say("Copied.");
        if (action.equals("copy")) { if (text.isEmpty()) text = App.get().persona.last(); if (text.isEmpty()) throw new Refused("What should I copy?"); Clip.put(text); return say("Copied. Hold your finger on any text box and tap Paste."); }
        return say(Clip.paste(text, into));
    }
    static void share(Context c, String text) { c.startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); }
}
