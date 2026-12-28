package in.veyro.app;

import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import in.veyro.core.Refused;
import in.veyro.core.Study;
import java.util.Arrays;
import java.util.List;

/** The lists behind Study: sets of questions, doubts, homework, exams and notes. */
final class ListPage extends MainActivity.Page {
    private final String kind;
    private MainActivity a;
    private LinearLayout l, list, top;
    ListPage(String k) { kind = k; }

    @Override View build(final MainActivity a) {
        this.a = a;
        l = MainActivity.page(a, kind.equals("cards") ? "Revise" : kind.equals("doubts") ? "Doubt box" : kind.equals("homework") ? "Homework" : kind.equals("exams") ? "Exams" : kind.equals("friends") ? "With a friend" : "Notes");
        top = Ui.column(a);
        l.addView(top, Ui.wide(a, 6));
        list = Ui.column(a);
        l.addView(list, Ui.wide(a, 16));
        switch (kind) {
            case "cards": {
                LinearLayout r = Ui.row(a);
                r.addView(Ui.button(a, "Photo of my notes", true, v -> StudyPage.wait(a, "Making questions from your notes", () -> made(Learn.photo("")))), Ui.share());
                LinearLayout.LayoutParams g = Ui.share();
                g.leftMargin = Ui.dp(a, 10); g.weight = .7f;
                r.addView(Ui.button(a, "Text or topic", false, v -> StudyPage.topic(a, "Make questions", "Paste your notes, or just name a topic.", "Class 10 History, nationalism in Europe", "Make them", t -> StudyPage.wait(a, "Making questions", () -> made(Learn.questions(t.length() < 90 ? "" : t, t.length() < 90 ? t : ""))))), g);
                top.addView(r);
                break;
            }
            case "doubts": top.addView(Ui.field(a, "What don't you get yet?", t -> { App.get().study.doubt(t); refresh(); })); break;
            case "homework": top.addView(Ui.field(a, "Maths page 42, due tomorrow", t -> { add(t); refresh(); })); break;
            case "friends": {
                LinearLayout r = Ui.row(a);
                r.addView(Ui.button(a, "Start together", true, v -> together("")), Ui.share());
                LinearLayout.LayoutParams g = Ui.share();
                g.leftMargin = Ui.dp(a, 10); g.weight = .8f;
                r.addView(Ui.button(a, "I have a code", false, v -> StudyPage.topic(a, "Join your friend", "The code from their message. You can paste the whole message, too.", "K7MP-Q2XA", "Join", t -> StudyPage.wait(a, "Looking for your friend", () -> done(Mate.join(t.matches("(?i)[a-z0-9]{4}-?[a-z0-9]{4}") ? t.toUpperCase(java.util.Locale.ROOT) : t))))), g);
                top.addView(r);
                break;
            }
            case "exams": top.addView(Ui.button(a, "Add an exam", true, v -> exam(null))); break;
            default: top.addView(Ui.field(a, "Paste a YouTube link", t -> { if (!t.contains("youtu")) { StudyPage.fail(a, "That isn't a YouTube link. Open the video, tap Share and then Copy link. Or share it to Veyro."); return; } StudyPage.wait(a, "Watching the video for you. A long one takes a minute or two", () -> Learn.typed(new in.veyro.core.Act("video_notes", "link", t))); }));
        }
        return MainActivity.scroll(a, l);
    }
    private void done(final String t) { App.MAIN.post(() -> { if (a.isDestroyed()) return; android.widget.Toast.makeText(a, t, android.widget.Toast.LENGTH_LONG).show(); a.open(App.get().focus.status().active ? "focus" : "friends"); }); }
    private void together(final String code) {
        StudyPage.wait(a, "Starting your round", () -> { final String t = Mate.start(App.get().prefs.getInt("minutes", 25), code); App.MAIN.post(() -> { if (a.isDestroyed()) return; refresh(); try { Skills.share(t); } catch (Refused e) { Learn.share(a, t); } }); });
    }
    private void made(in.veyro.core.Tutor.Set s) { final String d = Learn.save(s, ""); App.MAIN.post(() -> { if (!a.isDestroyed()) Ui.ask(a, d, s.questions.size() + " questions are ready. The first one: " + s.questions.get(0)[0], "Start", () -> StudyPage.quiz(a, d, false), "Later", null, false); }); }
    private void add(String t) {
        List<in.veyro.core.Act> x = App.get().mind.read("add homework: " + t);
        String subject = "";
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("(?i)^(maths?|mathematics|physics|chemistry|biology|science|english|hindi|sanskrit|history|geography|civics|sst|social science|economics|computer(?: science)?|accounts|business studies)\\b[,: ]*(.+)$").matcher(t);
        if (m.matches()) { subject = m.group(1); t = m.group(2); x = App.get().mind.read("add homework: " + t); }
        if (x.size() == 1 && x.get(0).is("homework")) { x.get(0).args.put("subject", subject.isEmpty() ? "" : Character.toUpperCase(subject.charAt(0)) + subject.substring(1)); Learn.typed(x.get(0)); } else App.get().study.homework(t, subject, 0);
    }

    @Override void refresh() {
        final Study s = App.get().study;
        list.removeAllViews();
        switch (kind) {
            case "cards":
                for (final Study.Deck d : s.decks()) Rows.add(list, Rows.with(a, R.drawable.ic_cards, d.due > 0 ? Ui.AMBER : Ui.GREEN, d.name, d.total + (d.total == 1 ? " question, " : " questions, ") + (d.due == 0 ? "none due today" : d.due + " due") + (d.known > 0 ? ", " + d.known + " known well" : ""), v -> StudyPage.quiz(a, d.name, false), R.drawable.ic_close, "Delete " + d.name, v -> Ui.ask(a, "Delete \u201c" + d.name + "\u201d?", d.total + " questions will be gone.", "Delete", () -> s.removeDeck(d.name), "Keep", null, false)));
                none("Take a photo of a page and you get questions about it. They come back after 1, 2, 4, 8 and 16 days, until you know them.");
                break;
            case "doubts":
                if (s.doubts(true).size() > 0) list.addView(Ui.button(a, "Clear them with Veyro", false, v -> StudyPage.begin(a, "doubts", "")), Ui.wide(a, 0));
                LinearLayout in = Ui.column(a);
                for (final Study.Doubt d : s.doubts(true)) Rows.add(in, Rows.with(a, R.drawable.ic_question, Ui.SKY, d.text, android.text.format.DateUtils.getRelativeTimeSpanString(d.at, System.currentTimeMillis(), 60_000).toString(), v -> explain(d), R.drawable.ic_check, "Cleared: " + d.text, v -> s.clear(d.id, "")));
                if (in.getChildCount() > 0) list.addView(in, Ui.wide(a, 8));
                none("Say \u201cI have a doubt: why is the sky blue?\u201d at any time, also in the middle of a focus round. It waits here until you have time.");
                break;
            case "homework":
                for (final Study.Homework h : s.homework()) Rows.add(list, Rows.with(a, R.drawable.ic_list, h.due != 0 && h.due <= s.today() + 1 ? Ui.ROSE : Ui.SKY, (h.subject.isEmpty() ? "" : h.subject + ", ") + h.what, h.due == 0 ? "No day set" : "Due " + s.when(h.due), null, R.drawable.ic_check, "Done: " + h.what, v -> { v.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS); s.didHomework(h.id, true); }));
                none("Say \u201cmaths homework page 42, due tomorrow\u201d. You get a reminder the evening before.");
                break;
            case "exams": exams(s); break;
            case "friends":
                for (final in.veyro.core.Room.Friend f : App.get().room.friends()) Rows.add(list, Rows.with(a, R.drawable.ic_user, f.meToday && f.themToday ? Ui.GREEN : Ui.SKY, f.name.isEmpty() ? "Waiting for " + in.veyro.core.Room.pretty(f.code) : f.name, (f.streak == 0 ? "No streak yet" : f.streak + (f.streak == 1 ? " day" : " days in a row")) + (f.meToday && f.themToday ? ", both done today" : f.themToday ? ", waiting for you today" : f.meToday ? ", you're done today" : ""), v -> together(f.code), R.drawable.ic_close, "Remove " + f.name, v -> { App.get().room.forget(f.code); refresh(); }));
                none("Start a round and send the invitation. Your friend says the code to their Veyro, and both phones run the same timer. When both finish, your streak grows.\n\nThe phones leave each other encrypted notes on ntfy.sh, a free public message board. Only the two of you can read them.");
                break;
            default:
                for (final Study.Note n : s.notes()) Rows.add(list, Rows.with(a, R.drawable.ic_book, Ui.VIOLET, n.title, n.text.replace('\n', ' '), v -> note(n), R.drawable.ic_close, "Delete " + n.title, v -> s.remove("notes", n.id)));
                none("Paste the link of a lecture, or share it to Veyro. You get short notes and questions for your revision.");
        }
    }
    private void none(String t) { if (list.getChildCount() > 0) return; TextView v = Ui.text(a, t, 16, Ui.MUTED, false); v.setLineSpacing(0, 1.14f); list.addView(v, Ui.wide(a, 30)); }

    private void explain(final Study.Doubt d) { Learn.mode("doubts", ""); HomePage.talk(a, "They want this doubt cleared (id " + d.id + "): " + d.text + "\n" + in.veyro.core.Tutor.how("doubts", ""), null); }
    private void note(final Study.Note n) {
        TextView t = Ui.text(a, n.text, 16.5f, 0xffdde5f8, false);
        t.setLineSpacing(Ui.dp(a, 4), 1.1f);
        t.setTextIsSelectable(true);
        Ui.ask(a, n.title, t, "Done", null, "Share", () -> Learn.share(a, "*" + n.title + "*\n" + n.text), false);
    }

    // ---------------------------------------------------------------- exams
    private void exams(final Study s) {
        List<Study.Exam> l = s.exams();
        LinearLayout in = Ui.column(a);
        for (final Study.Exam e : l) Rows.add(in, Rows.with(a, R.drawable.ic_calendar, Ui.ROSE, e.subject, Study.date(e.day, "EEE d MMM") + ", " + s.when(e.day) + (e.chapters.isEmpty() ? "" : ". " + e.done.size() + " of " + e.chapters.size() + " chapters done"), v -> exam(e), R.drawable.ic_close, "Remove " + e.subject, v -> s.remove("exams", e.id)));
        if (in.getChildCount() > 0) list.addView(in);
        if (l.isEmpty()) { none("Tell it the subject, the date and the chapters. You get a plan for every day until then, and what you miss moves on to the next days."); return; }
        LinearLayout r = Ui.row(a);
        r.addView(Ui.button(a, "To my calendar", false, v -> StudyPage.wait(a, "Writing it into your calendar", () -> { final String t = Planner.calendar(); App.MAIN.post(() -> { if (!a.isDestroyed()) StudyPage.fail(a, t); }); })), Ui.share());
        LinearLayout.LayoutParams g = Ui.share();
        g.leftMargin = Ui.dp(a, 10);
        r.addView(Ui.button(a, "To WhatsApp", false, v -> { try { Skills.share(s.text()); } catch (Refused e) { Learn.share(a, s.text()); } }), g);
        list.addView(r, Ui.wide(a, 16));
        LinearLayout h = Ui.row(a);
        h.addView(Ui.title(a, "Your plan"), Ui.share());
        for (final int d : new int[]{-15, 15}) { TextView b = Ui.button(a, d < 0 ? "\u2212" : "+", false, v -> { s.minutes(s.minutes() + d); }); b.setContentDescription(d < 0 ? "Less time a day" : "More time a day"); b.setMinHeight(Ui.dp(a, 42)); LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(Ui.dp(a, 48), -2); if (d > 0) { TextView m = Ui.text(a, s.minutes() + " min a day", 15, Ui.MUTED, false); m.setPadding(Ui.dp(a, 10), 0, Ui.dp(a, 10), 0); h.addView(m); } h.addView(b, p); }
        list.addView(h, Ui.wide(a, 26));
        String tight = s.tight();
        if (!tight.isEmpty()) list.addView(Ui.text(a, tight, 15, Ui.AMBER, false), Ui.wide(a, 8));
        long day = 0;
        LinearLayout box = null;
        for (final Study.Step x : s.plan()) {
            if (x.day != day) { day = x.day; list.addView(Ui.text(a, x.day == s.today() ? "Today" : x.day == s.today() + 1 ? "Tomorrow" : Study.date(x.day, "EEEE d MMM"), 15, x.day == s.today() ? Ui.SKY : Ui.MUTED, true), Ui.wide(a, 18)); box = Ui.column(a); list.addView(box, Ui.wide(a, 2)); }
            if (x.last) Rows.add(box, Rows.row(a, R.drawable.ic_spark, Ui.AMBER, x.what, x.subject + ", " + x.minutes + " min", null));
            else Rows.add(box, Rows.with(a, R.drawable.ic_book, Ui.SKY, x.what, x.subject + ", " + x.minutes + " min", v -> { try { App.get().focus.start(x.minutes, null, Arrays.asList(x.subject + ", " + x.what)); a.open("focus"); } catch (Refused e) { StudyPage.fail(a, e.getMessage()); } }, R.drawable.ic_check, "Done: " + x.what, v -> { v.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS); s.didChapter(x.exam, x.what, true); }));
        }
    }
    private void exam(final Study.Exam old) {
        LinearLayout f = Ui.column(a);
        final android.widget.EditText subject = Ui.field(a, "Subject, like Chemistry", t -> { }), chapters = Ui.field(a, "Chapters, one per line", t -> { });
        chapters.setSingleLine(false);
        chapters.setMinLines(4);
        chapters.setGravity(android.view.Gravity.TOP);
        chapters.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE | android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        chapters.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_NONE);
        chapters.setPadding(Ui.dp(a, 18), Ui.dp(a, 14), Ui.dp(a, 18), Ui.dp(a, 14));
        final long[] day = {old != null ? old.day : App.get().study.today() + 14};
        final TextView when = Ui.button(a, "On " + Study.date(day[0], "EEE d MMM"), false, null);
        when.setOnClickListener(v -> { java.util.Calendar c = java.util.Calendar.getInstance(); c.setTimeInMillis(Study.start(day[0]) + 43_200_000L); new android.app.DatePickerDialog(a, (p, y, m, d) -> { day[0] = Study.day(y + "-" + (m + 1) + "-" + d); when.setText("On " + Study.date(day[0], "EEE d MMM")); }, c.get(java.util.Calendar.YEAR), c.get(java.util.Calendar.MONTH), c.get(java.util.Calendar.DATE)).show(); });
        if (old != null) { subject.setText(old.subject); chapters.setText(String.join("\n", old.chapters)); }
        f.addView(subject); f.addView(when, Ui.wide(a, 10)); f.addView(chapters, Ui.wide(a, 10));
        Ui.ask(a, old == null ? "New exam" : "Change the exam", f, "Save", () -> {
            try {
                Study s = App.get().study;
                String name = subject.getText().toString().trim();
                List<String> done = new java.util.ArrayList<>();
                if (old != null) { done = old.done; if (!name.isEmpty()) s.remove("exams", old.id); }
                long id = s.exam(name, day[0], Arrays.asList(chapters.getText().toString().split("\\s*[\\n;]+\\s*")));
                for (String c : done) s.didChapter(id, c, true);
            } catch (Refused e) { StudyPage.fail(a, e.getMessage()); }
        }, "Cancel", null, false);
    }
}
