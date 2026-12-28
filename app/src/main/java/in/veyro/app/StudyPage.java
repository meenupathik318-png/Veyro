package in.veyro.app;

import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import in.veyro.core.Refused;
import in.veyro.core.Study;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Everything for learning in one place: today's five questions, and the ways to study. */
final class StudyPage extends MainActivity.Page {
    private MainActivity a;
    private LinearLayout daily, ways;
    private String drawn = "";

    @Override View build(final MainActivity a) {
        this.a = a;
        drawn = "";
        LinearLayout l = MainActivity.page(a, "Study");
        daily = Ui.row(a);
        l.addView(daily, Ui.wide(a, 4));
        ways = Ui.column(a);
        l.addView(ways, Ui.wide(a, 14));
        return MainActivity.scroll(a, l);
    }

    @Override void refresh() {
        final Study s = App.get().study;
        List<Study.Card> five = s.daily();
        int doubts = s.doubts(true).size(), work = s.homework().size(), due = s.due();
        List<Study.Exam> exams = s.exams();
        String key = five.size() + "|" + s.dailyDone() + s.dailyRow() + doubts + "|" + work + "|" + due + "|" + s.questions() + "|" + s.notes().size() + "|" + App.get().room.friends().size() + (App.get().room.friends().isEmpty() ? "" : App.get().room.friends().get(0).streak + App.get().room.friends().get(0).name) + (exams.isEmpty() ? "" : exams.get(0).subject + s.when(exams.get(0).day)) + (work > 0 ? Learn.line(s.homework().get(0)) : "");
        if (key.equals(drawn)) return;
        drawn = key;
        daily.removeAllViews();
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR, s.dailyDone() ? new int[]{0xff9be8c9, 0xff6fcfe0} : new int[]{Ui.AMBER, 0xffff9f7c});
        g.setCornerRadius(Ui.dp(a, 28));
        daily.setBackground(g);
        daily.setPadding(Ui.dp(a, 22), Ui.dp(a, 19), Ui.dp(a, 18), Ui.dp(a, 19));
        LinearLayout w = Ui.column(a);
        w.addView(Ui.text(a, s.dailyDone() ? "Done for today" : "Daily 5", 23, Ui.INK, true));
        Set<String> decks = new LinkedHashSet<>();
        for (Study.Card c : five) decks.add(c.deck.split(",")[0]);
        TextView t = Ui.text(a, s.dailyDone() ? s.dailyRow() > 1 ? s.dailyRow() + " days in a row. New ones tomorrow." : "New ones tomorrow." : five.isEmpty() ? "Five quick questions a day. First, let's make some from your notes." : "Five quick questions from " + Doer.join(new ArrayList<>(decks)), 15.5f, 0xff2b1a10, false);
        t.setLineSpacing(0, 1.08f);
        w.addView(t, Ui.wide(a, 3));
        daily.addView(w, Ui.share());
        TextView go = Ui.button(a, s.dailyDone() ? "More" : five.isEmpty() ? "Make" : "Start", false, v -> { if (five.isEmpty()) a.open("cards"); else quiz(a, "", !s.dailyDone()); });
        go.setBackground(Ui.press(Ui.INK, Ui.dp(a, 24), 0));
        go.setMinHeight(Ui.dp(a, 48));
        LinearLayout.LayoutParams gp = new LinearLayout.LayoutParams(-2, -2);
        gp.leftMargin = Ui.dp(a, 12);
        daily.addView(go, gp);

        ways.removeAllViews();
        add(R.drawable.ic_cards, Ui.AMBER, "Revise my notes", s.questions() == 0 ? "A photo or text becomes questions" : due == 0 ? s.questions() + " questions, none due today" : due + " of " + s.questions() + " questions are due", v -> a.open("cards"));
        add(R.drawable.ic_teach, Ui.GREEN, "Teach it back", "You explain, it finds what you missed", v -> topic(a, "Teach it back", "What do you want to explain?", "Photosynthesis", "Start", x -> begin(a, "teach_back", x)));
        add(R.drawable.ic_question, Ui.SKY, "Doubt box", doubts == 0 ? "Park a question, clear it later" : doubts + " waiting", v -> a.open("doubts"));
        add(R.drawable.ic_camera, Ui.VIOLET, "Homework help", "Hints first, the full answer if you ask", v -> help(a));
        add(R.drawable.ic_video, Ui.ROSE, "Study YouTube", "Only search, no Shorts", v -> Tube.search(""));
        add(R.drawable.ic_calendar, Ui.PEACH, "Exams", exams.isEmpty() ? "A plan that moves along with you" : exams.get(0).subject + " " + s.when(exams.get(0).day), v -> a.open("exams"));
        add(R.drawable.ic_list, Ui.SKY, "Homework", work == 0 ? "What's due, and a reminder" : Learn.line(s.homework().get(0)) + (work > 1 ? ", " + (work - 1) + " more" : ""), v -> a.open("homework"));
        List<in.veyro.core.Room.Friend> mates = App.get().room.friends();
        add(R.drawable.ic_user, Ui.GREEN, "With a friend", mates.isEmpty() ? "The same timer on both phones" : (mates.get(0).name.isEmpty() ? "Together" : "With " + mates.get(0).name) + (mates.get(0).streak > 0 ? ": " + mates.get(0).streak + (mates.get(0).streak == 1 ? " day" : " days in a row") : ""), v -> a.open("friends"));
        add(R.drawable.ic_moon, Ui.VIOLET, "Class mode", "Quiet phone, then it asks for homework", v -> lesson(a));
        add(R.drawable.ic_pen, Ui.GREEN, "Mock test", "Timed, with marks and weak topics", v -> topic(a, "Mock test", "Which subject and chapter?", "Class 10 Physics, electricity", "Write it", x -> test(a, x)));
        add(R.drawable.ic_play, Ui.AMBER, "Video to notes", s.notes().isEmpty() ? "Short notes and questions from a lecture" : s.notes().size() + (s.notes().size() == 1 ? " note saved" : " notes saved"), v -> a.open("notes"));
        add(R.drawable.ic_globe, Ui.VIOLET, "Practise a language", "A relaxed chat, with gentle corrections", v -> topic(a, "Practise a language", "Which one?", "English", "Start", x -> begin(a, "language", x)));
    }
    private void add(int icon, int color, String name, String note, View.OnClickListener c) { Rows.add(ways, Rows.row(a, icon, color, name, note, c)); }

    // ---------------------------------------------------------------- what the lines do; other pages use these too
    /** One line to type, then go. */
    static void topic(final MainActivity a, String title, String ask, String like, String go, final Ui.OnText then) {
        LinearLayout l = Ui.column(a);
        l.addView(Ui.text(a, ask, 16, Ui.MUTED, false));
        final android.app.Dialog[] d = {null};
        final EditText f = Ui.field(a, like, t -> { d[0].dismiss(); then.entered(t); });
        f.setSingleLine(false);
        f.setMaxLines(4);
        f.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_GO);
        f.setRawInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        f.setPadding(Ui.dp(a, 18), Ui.dp(a, 12), Ui.dp(a, 18), Ui.dp(a, 12));
        l.addView(f, Ui.wide(a, 12));
        d[0] = Ui.ask(a, title, l, go, () -> { String t = f.getText().toString().trim(); then.entered(t.isEmpty() ? f.getHint().toString() : t); }, "Cancel", null, false);
        d[0].getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE | android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        f.requestFocus();
    }
    static void fail(MainActivity a, String t) { if (!a.isDestroyed()) Ui.ask(a, "", t, "Okay", null, "", null, false); }
    static void begin(MainActivity a, String kind, String topic) { Learn.mode(kind, topic); HomePage.talk(a, "They tapped it in the app: " + in.veyro.core.Tutor.how(kind, topic) + " Start now, with one short sentence.", null); }
    static void quiz(MainActivity a, String deck, boolean daily) { try { Learn.begin(deck, daily); a.open("quiz"); } catch (Refused e) { a.open("cards"); } }

    /** Something that takes a while, with the orb thinking meanwhile. */
    static void wait(final MainActivity a, String what, final Runnable work) {
        LinearLayout l = Ui.column(a);
        l.setGravity(Gravity.CENTER_HORIZONTAL);
        OrbView o = new OrbView(a);
        o.setPalette("thinking");
        l.addView(o, new LinearLayout.LayoutParams(Ui.dp(a, 150), Ui.dp(a, 150)));
        TextView t = Ui.text(a, what, 17, Ui.TEXT, false);
        t.setGravity(Gravity.CENTER);
        l.addView(t, Ui.wide(a, 2));
        final boolean[] left = {false};
        final android.app.Dialog d = Ui.ask(a, "", l, "Cancel", () -> left[0] = true, "", null, false);
        App.WORK.execute(() -> {
            String why = "";
            try { work.run(); } catch (Refused e) { why = e.getMessage(); } catch (RuntimeException e) { android.util.Log.w("Veyro", "Study step failed", e); why = "That didn't work. Try once more."; }
            final String w = why;
            App.MAIN.post(() -> { if (a.isDestroyed()) return; try { d.dismiss(); } catch (RuntimeException ignored) { } if (!w.isEmpty() && !left[0]) fail(a, w); });
        });
    }
    static void help(final MainActivity a) {
        App.WORK.execute(() -> { final byte[] b = Photo.take(); App.MAIN.post(() -> { if (a.isDestroyed()) return; Learn.mode("homework", ""); if (b != null) HomePage.talk(a, "They took a photo of their homework; you see it now. " + in.veyro.core.Tutor.how("homework", "") + " Say which question you see and give the first small hint.", b); else HomePage.talk(a, in.veyro.core.Tutor.how("homework", "") + " Ask which question it is.", null); }); });
    }
    /** How long is the class? */
    static void lesson(final MainActivity a) {
        LinearLayout l = Ui.column(a);
        l.addView(Ui.text(a, "Your phone goes quiet and the distracting apps close. When the time is over, I ask for your homework.\n\nFor every week, just say it: \u201cclass mode Monday to Friday from 8 to 2\u201d.", 16, 0xffd3dcf4, false));
        final int[] m = {45};
        final int[] all = {40, 45, 60, 90};
        final LinearLayout c = Rows.choice(a, new String[]{"40 min", "45 min", "1 hour", "1½ h"}, 1, null);
        for (int i = 0; i < 4; i++) { final int k = i; c.getChildAt(i).setOnClickListener(v -> { m[0] = all[k]; Rows.choose(c, k); }); }
        l.addView(c, Ui.wide(a, 16));
        Ui.ask(a, "Class mode", l, "Start", () -> { try { String t = Klass.start(m[0]); android.widget.Toast.makeText(a, t, android.widget.Toast.LENGTH_LONG).show(); } catch (Refused e) { fail(a, e.getMessage()); } }, "Cancel", null, false);
    }
    static void test(final MainActivity a, final String what) { wait(a, "Writing your test", () -> Learn.typed(new in.veyro.core.Act("mock_test", "topic", what))); }
}
