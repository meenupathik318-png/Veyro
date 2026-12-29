package in.veyro.app;

import android.Manifest;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import in.veyro.core.FocusEngine;
import java.util.List;

/** The orb, what's next for you, what you use most, and the conversation. */
final class HomePage extends MainActivity.Page implements Voice.Ear, Brain.Screen, Job.Watcher, Talk.Stage {
    private MainActivity a;
    private Voice voice;
    private OrbView orb;
    private LinearLayout talk, ideas, lines, quick, head, mode;
    private ScrollView scroll;
    private TextView hint, hello;
    private ImageView mic, end;
    private TextView partly, mineLine, hersLine;
    private Talk live_;
    private android.app.Dialog question;
    private boolean asking, talked, flat;
    private String drawn = "";

    @Override View build(final MainActivity a) {
        this.a = a;
        partly = mineLine = hersLine = null;
        drawn = "";
        if (voice == null) voice = new Voice(a, this);
        flat = a.getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE;
        LinearLayout all = new LinearLayout(a);
        all.setOrientation(flat ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);

        LinearLayout up = Ui.column(a);
        up.setGravity(flat ? Gravity.CENTER : Gravity.CENTER_HORIZONTAL);
        int side = Ui.dp(a, 20);
        head = Ui.column(a);
        head.setPadding(side, Ui.dp(a, 12), side, 0);
        hello = Ui.text(a, "", 26, Ui.TEXT, true);
        hello.setMaxLines(1);
        hello.setEllipsize(android.text.TextUtils.TruncateAt.END);
        hello.setPadding(Ui.dp(a, 4), 0, 0, 0);
        if (android.os.Build.VERSION.SDK_INT >= 28) hello.setAccessibilityHeading(true);
        head.addView(hello);
        mode = Rows.choice(a, new String[]{"Creative", "Productive"}, App.get().focus.status().blocking ? 1 : 0, this::mode);
        head.addView(mode, Ui.wide(a, 14));
        up.addView(head, new LinearLayout.LayoutParams(-1, -2));
        orb = new OrbView(a);
        orb.setContentDescription("Talk to Veyro");
        orb.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        orb.setDefaultFocusHighlightEnabled(false);
        orb.setOnClickListener(this::press);
        up.addView(orb, new LinearLayout.LayoutParams(1, 1));
        hint = Ui.text(a, "", 18, Ui.TEXT, true);
        hint.setGravity(Gravity.CENTER);
        up.addView(hint, new LinearLayout.LayoutParams(-1, -2));
        all.addView(up, flat ? new LinearLayout.LayoutParams(0, -1, 1) : new LinearLayout.LayoutParams(-1, -2));

        LinearLayout low = Ui.column(a);
        int p = side;
        scroll = new ScrollView(a) {
            @Override protected void onLayout(boolean c, int l, int t, int r, int b) { super.onLayout(c, l, t, r, b); if (!talked) post(HomePage.this::fit); }
        };
        scroll.setVerticalFadingEdgeEnabled(true);
        scroll.setFadingEdgeLength(Ui.dp(a, 24));
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setFillViewport(true);
        talk = Ui.column(a);
        talk.setGravity(Gravity.CENTER_VERTICAL);
        talk.setPadding(p, 0, p, Ui.dp(a, 4));
        ideas = Ui.column(a);
        lines = Ui.column(a);
        ideas.addView(lines);
        quick = Rows.beside(a, Rows.tile(a, R.drawable.ic_timer, "Focus", null, v -> a.open("focus")), Rows.tile(a, R.drawable.ic_camera, "Homework", null, v -> StudyPage.help(a)), Rows.tile(a, R.drawable.ic_eye, "My screen", null, v -> say("What's on my screen?")));
        ideas.addView(quick, Ui.wide(a, 10));
        talk.addView(ideas, new LinearLayout.LayoutParams(-1, -2));
        scroll.addView(talk);
        low.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

        LinearLayout bar = Ui.row(a);
        android.graphics.drawable.GradientDrawable box = Ui.surface(a);
        box.setCornerRadius(Ui.dp(a, 28));
        bar.setBackground(box);
        bar.setPadding(Ui.dp(a, 6), Ui.dp(a, 4), Ui.dp(a, 5), Ui.dp(a, 4));
        final Ui.OnText send = new Ui.OnText() { @Override public void entered(String t) { voice.cancel(); if (live_ != null) live_.type(t); else Brain.handle(a, t, HomePage.this); } };
        final EditText field = Ui.field(a, "Ask or tell Veyro", send);
        field.setBackground(null);
        field.setMinHeight(Ui.dp(a, 52));
        bar.addView(field, Ui.share());
        final ImageView go = Ui.icon(a, R.drawable.ic_send, Ui.INK, "Send", v -> Ui.submit(field, send));
        go.setVisibility(View.GONE);
        int s = Ui.dp(a, 48);
        go.setBackground(Ui.press(Ui.SKY, s / 2f, 0));
        bar.addView(go, new LinearLayout.LayoutParams(s, s));
        mic = Ui.icon(a, R.drawable.ic_mic, Ui.INK, "Talk to Veyro", this::press);
        mic.setBackground(Ui.press(Ui.SKY, s / 2f, 0));
        bar.addView(mic, new LinearLayout.LayoutParams(s, s));
        end = Ui.icon(a, R.drawable.ic_close, Ui.TEXT, "End the conversation", new View.OnClickListener() { @Override public void onClick(View v) { v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY); if (live_ != null) live_.end(); } });
        end.setVisibility(View.GONE);
        bar.addView(end, new LinearLayout.LayoutParams(s, s));
        field.addTextChangedListener(new android.text.TextWatcher() {                      // the button is whatever you need next
            @Override public void beforeTextChanged(CharSequence x, int i, int n, int m) { }
            @Override public void onTextChanged(CharSequence x, int i, int n, int m) { go.setVisibility(x.length() > 0 ? View.VISIBLE : View.GONE); mic.setVisibility(x.length() > 0 ? View.GONE : View.VISIBLE); }
            @Override public void afterTextChanged(android.text.Editable e) { }
        });
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(-1, -2);
        bp.setMargins(side, Ui.dp(a, 8), side, Ui.dp(a, 12));
        low.addView(bar, bp);
        all.addView(low, flat ? new LinearLayout.LayoutParams(0, -1, 1) : new LinearLayout.LayoutParams(-1, 0, 1));
        size();
        idle();
        return all;
    }
    private void say(String t) { if (live_ != null) live_.type(t); else Brain.handle(a, t, this); }

    private void mode(int n) {
        String m = n == 1 ? FocusEngine.PRODUCTIVE : FocusEngine.CREATIVE;
        if (n == 1 && App.get().focus.blockedApps().isEmpty()) { a.open("block"); return; }
        try { String t = Doer.run(a, new in.veyro.core.Act("set_mode", "mode", m)); android.widget.Toast.makeText(a, t, android.widget.Toast.LENGTH_SHORT).show(); } catch (in.veyro.core.Refused e) { android.widget.Toast.makeText(a, e.getMessage(), android.widget.Toast.LENGTH_LONG).show(); }
        idle();
    }

    /** What matters next, the most urgent first. Only when nothing does, a few ideas. */
    private void next() {
        final App app = App.get();
        in.veyro.core.Study st = app.study;
        FocusEngine.Status s = app.focus.status();
        java.util.List<Object[]> l = new java.util.ArrayList<>();                          // icon, name, note, the word on the button, what it does
        String newest = Update.ready();
        if (!newest.isEmpty()) l.add(new Object[]{R.drawable.ic_reload, "Veyro " + newest + " is ready", "A new version for you", "Get it", (Runnable) () -> a.startActivity(new android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(Update.GET)))});
        int left = SettingsPage.stepsLeft(a);
        boolean teach = left == 0 && app.ready() && app.wakes() && Wake.marks() == null, key = app.cloud.configured();      // the best cure for "it doesn't hear its name"
        if (left > 0 || teach) l.add(new Object[]{R.drawable.ic_spark, teach ? "Teach Veyro its name" : !key ? "Give Veyro its AI brain" : left + (left == 1 ? " step left" : " steps left"), teach ? "Say it three times, that's all" : !key ? "Free, with your own Google key" : "To set Veyro up fully", teach ? "Start" : "Set up", (Runnable) () -> { if (teach) Lesson.open(a); else a.open(key ? "settings" : "key"); }});
        if (s.active) l.add(new Object[]{R.drawable.ic_timer, FocusEngine.mins(s.left) + (s.onBreak() ? " of break left" : " of focus left"), s.task.isEmpty() ? Island.word(s) : s.task, "Open", (Runnable) () -> a.open("focus")});
        List<Object[]> due = new java.util.ArrayList<>(app.store.reminders());
        due.removeIf(x -> String.valueOf(x[1]).startsWith("Homework: ") && !st.homework().isEmpty());      // it has a line of its own
        if (!due.isEmpty() && (Long) due.get(0)[0] * 1000 - System.currentTimeMillis() < 12 * 3_600_000L) l.add(new Object[]{R.drawable.ic_timer, String.valueOf(due.get(0)[1]), Doer.when((Long) due.get(0)[0] * 1000), "Open", (Runnable) () -> a.open("memory")});
        if (st.questions() > 0 && !st.dailyDone()) {
            java.util.Set<String> decks = new java.util.LinkedHashSet<>();
            List<in.veyro.core.Study.Card> five = st.daily();
            for (in.veyro.core.Study.Card c : five) decks.add(c.deck.split(",")[0]);
            if (!five.isEmpty()) l.add(new Object[]{R.drawable.ic_cards, five.size() + (five.size() == 1 ? " question" : " questions") + " for today", Doer.join(new java.util.ArrayList<>(decks)) + ", 2 minutes", "Start", (Runnable) () -> StudyPage.quiz(a, "", true)});
        }
        List<in.veyro.core.Study.Homework> h = st.homework();
        if (!h.isEmpty()) l.add(new Object[]{R.drawable.ic_list, Learn.name(h.get(0)), (h.get(0).due == 0 ? "Homework" : "Due " + st.when(h.get(0).due)) + (h.size() > 1 ? ", " + (h.size() - 1) + " more" : ""), "Open", (Runnable) () -> a.open("homework")});
        List<in.veyro.core.Study.Exam> e = st.exams();
        if (!e.isEmpty()) { String today = "Tap to see the plan"; for (in.veyro.core.Study.Step x : st.plan()) if (x.day == st.today()) { today = "Today: " + x.what + ", " + x.minutes + " min"; break; } l.add(new Object[]{R.drawable.ic_calendar, e.get(0).subject + " exam " + st.when(e.get(0).day), today, "Plan", (Runnable) () -> a.open("exams")}); }
        if (st.questions() == 0) l.add(new Object[]{R.drawable.ic_cards, "Turn notes into questions", "From a photo, a text or a topic", "Try", (Runnable) () -> a.open("cards")});
        l.add(new Object[]{R.drawable.ic_chat, "Message mummy that I'll be late", "Written for you, sent after your yes", "Try", (Runnable) () -> say("Message mummy that I'll be late")});
        StringBuilder all = new StringBuilder();
        for (Object[] x : l) all.append(x[1]).append(x[2]);
        if (all.toString().equals(drawn)) return;
        drawn = all.toString();
        lines.removeAllViews();
        for (Object[] x : l.subList(0, Math.min(3, l.size()))) {
            View.OnClickListener go = v -> ((Runnable) x[4]).run();
            LinearLayout r = Rows.row(a, (Integer) x[0], (String) x[1], (String) x[2], go);
            r.removeViewAt(r.getChildCount() - 1);
            boolean first = lines.getChildCount() == 0;                                    // one clear thing to do; the others wait behind it
            TextView b = Ui.button(a, (String) x[3], first, go);
            b.setTextSize(16);
            b.setMinHeight(Ui.dp(a, 42));
            b.setPadding(Ui.dp(a, 15), 0, Ui.dp(a, 15), 0);
            r.addView(b, new LinearLayout.LayoutParams(-2, -2));
            Rows.add(lines, r);
        }
        scroll.post(this::fit);
    }

    /** Only as many lines as there's room for, never a cut one. The three quick buttons come right after the first. */
    private void fit() {
        int room = scroll.getHeight() - talk.getPaddingTop() - talk.getPaddingBottom(), one = Ui.dp(a, 66), low = Ui.dp(a, 76) + Ui.dp(a, 10);
        for (int i = 0; i < lines.getChildCount(); i += 2) if (lines.getChildAt(i).getHeight() > 0) one = Math.max(one, lines.getChildAt(i).getHeight());
        if (quick.getHeight() > 0) low = quick.getHeight() + Ui.dp(a, 10);
        boolean tiles = room >= one + low;
        int n = Math.max(1, (room - (tiles ? low : 0)) / (one + Ui.dp(a, 1)));
        if (quick.getVisibility() != (tiles ? View.VISIBLE : View.GONE)) quick.setVisibility(tiles ? View.VISIBLE : View.GONE);
        for (int i = 0; i < lines.getChildCount(); i++) { int v = (i + 1) / 2 < n ? View.VISIBLE : View.GONE; if (lines.getChildAt(i).getVisibility() != v) lines.getChildAt(i).setVisibility(v); }
    }
    /** A big orb to start with; once you're talking it makes room for the words. */
    private void size() {
        android.util.DisplayMetrics m = a.getResources().getDisplayMetrics();
        float words = Math.max(1, a.getResources().getConfiguration().fontScale);
        int big = flat ? (int) (m.heightPixels * .42f) : Math.min(Math.min(Ui.dp(a, 270), (int) (m.widthPixels * .68f)), m.heightPixels - Ui.dp(a, 440 * words)), d = Math.max(Ui.dp(a, 132), talked && !flat ? Math.min(big, Ui.dp(a, 170)) : big);
        LinearLayout.LayoutParams l = (LinearLayout.LayoutParams) orb.getLayoutParams();
        l.width = l.height = d;
        l.gravity = Gravity.CENTER_HORIZONTAL;
        l.topMargin = -Math.round(d * .10f);
        l.bottomMargin = -Math.round(d * .10f);                                             // the light around it may reach under its neighbours
        orb.setLayoutParams(l);
        hint.setPadding(Ui.dp(a, 24), Ui.dp(a, 6), Ui.dp(a, 24), Ui.dp(a, 12));
    }

    private void idle() {
        int h = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY);
        String me = App.get().name().trim();
        hello.setText((h < 4 || h >= 17 ? "Good evening" : h < 12 ? "Good morning" : "Good afternoon") + (me.isEmpty() ? "" : ", " + me.split("\\s+")[0]));
        if (live_ == null) {
            orb.setPalette("idle");
            orb.setLevel(0);
            mic.setImageResource(R.drawable.ic_mic);
            mic.setContentDescription("Talk to Veyro");
            mic.setBackground(Ui.press(Ui.SKY, Ui.dp(a, 24), 0));
            mic.setImageTintList(ColorStateList.valueOf(Ui.INK));
            end.setVisibility(View.GONE);
            hint.setText(Companion.listeningForName() ? "Tap to talk, or say \u201cVeyro\u201d" : "Tap to talk");
        }
        Rows.choose(mode, App.get().focus.status().blocking ? 1 : 0);
        if (!talked) next();
    }
    @Override void refresh() { if (!voice.listening()) idle(); }
    @Override void shown() { Talk t = Talk.on(); if (t != null && t.stage() != this) { Sheet s = Companion.sheet(); if (s != null) { s.let(); Companion.shut(); } join(t); } super.shown(); String b = brief; brief = null; if (b != null) start(b); else if (t == null && Voice.allowed(a)) Talk.warm(); }
    @Override void hidden() { if (live_ != null && MainActivity.visible) Companion.carry(a); if (voice != null) { voice.cancel(); if (orb != null) idle(); drop(); } }
    /** The conversation goes on in the floating bar. */
    void leave() { live_ = null; if (question != null) { question.dismiss(); question = null; } if (orb != null) idle(); }
    private void join(Talk t) { live_ = t; end.setVisibility(View.VISIBLE); t.stage(this); }
    void close() { if (voice != null) voice.close(); }
    private static String brief; private static byte[] photo;
    /** Another page wants to talk with you about something: teaching it back, practising a language, a photo of homework. */
    static void talk(MainActivity a, String brief, byte[] photo) { HomePage.brief = brief; HomePage.photo = photo; a.open("home"); }
    private void start(final String b) {
        final byte[] p = photo;
        photo = null;
        if (!Voice.allowed(a) || !(Talk.busy() || Talk.can())) {                            // without the live voice, in writing or with the phone's own speech
            thinking();
            if (p == null) App.WORK.execute(() -> { String x; boolean ok = true; try { x = Learn.typed(new in.veyro.core.Act("study", "mode", Learn.mode, "topic", Learn.topic)); } catch (in.veyro.core.Refused e) { x = e.getMessage(); ok = false; } final String y = x; final boolean fine = ok; App.MAIN.post(() -> { if (!a.isDestroyed()) { asking = fine; veyro(y, fine); } }); });
            else App.WORK.execute(() -> { String x; boolean ok = true; try { x = App.get().cloud.look("Here's my homework.", android.util.Base64.encodeToString(p, android.util.Base64.NO_WRAP), in.veyro.core.Tutor.how("homework", "") + " Say in one sentence which question you mean, then give one small hint for the first step. Plain sentences without markdown.").replaceAll("[*#`]", ""); } catch (in.veyro.core.Refused e) { x = e.getMessage(); ok = false; } final String y = x; final boolean fine = ok; App.MAIN.post(() -> { if (!a.isDestroyed()) { App.get().persona.note("Help me with this question.", y); veyro(y, fine); } }); });
            if (p != null) line("Photo of a question", true, true);
            return;
        }
        mineLine = hersLine = null;
        join(Talk.start(this, null, null));
        Companion.update(a);
        if (p != null) Talk.on().see(p);
        Talk.on().brief(b);
    }

    private TextView line(String text, boolean mine, boolean ok) {
        if (text == null || text.isEmpty()) return null;
        if (!talked) { talked = true; talk.setGravity(Gravity.BOTTOM); ideas.setVisibility(View.GONE); if (!flat) hello.setVisibility(View.GONE); size(); }
        TextView t = Ui.text(a, text, mine ? 17 : 18, ok || mine ? Ui.TEXT : Ui.AMBER, false);
        int p = Ui.dp(a, 15);
        if (mine) { t.setPadding(p, p * 2 / 3, p, p * 2 / 3); t.setBackground(Ui.round(Ui.TINT, Ui.dp(a, 18), 0)); } else t.setPadding(Ui.dp(a, 4), Ui.dp(a, 4), Ui.dp(a, 28), Ui.dp(a, 4));
        t.setTextIsSelectable(true);
        t.setMaxWidth((int) (a.getResources().getDisplayMetrics().widthPixels * (mine ? .8f : .92f)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.gravity = mine ? Gravity.END : Gravity.START;
        lp.topMargin = Ui.dp(a, mine ? 14 : 8);
        talk.addView(t, lp);
        while (talk.getChildCount() > 41) talk.removeViewAt(1);
        if (!mine) t.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        scroll.post(new Runnable() { @Override public void run() { scroll.fullScroll(View.FOCUS_DOWN); } });
        return t;
    }
    private void drop() { if (partly != null) { talk.removeView(partly); partly = null; } }

    private void press(View v) {
        v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
        orb.hop();
        if (live_ != null) { live_.tap(); return; }
        if (voice.listening()) voice.finish(); else hear();
    }
    void hear() {
        if (!Voice.allowed(a)) { a.requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 1); return; }
        if (Talk.busy() || (Talk.can() && !asking && !Job.running)) { mineLine = hersLine = null; join(Talk.start(this, null, null)); Companion.update(a); return; }
        plain();
    }
    private void plain() {
        orb.setPalette("listening");
        hint.setText("I'm listening");
        mic.setImageResource(R.drawable.ic_stop);
        mic.setContentDescription("Stop listening");
        voice.listen();
    }
    void micAnswer(boolean yes) { Companion.update(a); if (yes) hear(); else hint.setText("Without the microphone you can still type"); }

    @Override public void partial(String t) { if (partly == null) { partly = line(t, true, true); if (partly != null) partly.setAlpha(.7f); } else partly.setText(t); }
    @Override public void heard(String t) { drop(); idle(); orb.setPalette("thinking"); Brain.handle(a, t, this); }
    @Override public void level(float v) { orb.setLevel(v); }
    @Override public void failed(String why) { drop(); idle(); if (!why.isEmpty()) hint.setText(why); }

    // ---------------------------------------------------------------- the live conversation
    @Override public void mood(String m) {
        orb.setPalette(m);
        boolean off = live_ != null && live_.muted();
        hint.setText(m.equals("connecting") ? "Connecting…" : m.equals("speaking") ? "Tap the orb to interrupt" : m.equals("thinking") ? "Thinking" : m.equals("executing") ? "Working on it" : m.equals("muted") ? "Muted. Tap the orb to talk" : "I'm listening");
        mic.setImageResource(off ? R.drawable.ic_mic_off : R.drawable.ic_mic);
        mic.setImageTintList(ColorStateList.valueOf(off ? 0xffffffff : Ui.INK));
        mic.setBackground(Ui.press(off ? 0xffd9482b : Ui.SKY, Ui.dp(a, 24), 0));
        mic.setContentDescription(off ? "Unmute" : "Mute");
    }
    @Override public void caption(String t, boolean mine) {
        TextView v = mine ? mineLine : hersLine;
        String was = v == null ? "" : v.getText().toString();
        boolean same = v != null && (mine ? hersLine == null : t.startsWith(was.substring(0, Math.min(12, was.length()))) && t.length() >= was.length() - 2);
        if (same) { if (!was.equals(t)) { v.setText(t); scroll.post(new Runnable() { @Override public void run() { scroll.fullScroll(View.FOCUS_DOWN); } }); } return; }
        v = line(t, mine, true);
        if (mine) { mineLine = v; hersLine = null; } else hersLine = v;
    }
    @Override public void settled() { asking = false; if (question != null) { question.dismiss(); question = null; } }
    @Override public void show(String head, String t) { line(head.isEmpty() ? t : head + "\n\n" + t, false, true); }
    @Override public void watching(boolean on) { }
    @Override public void ended(String kind, String why) {
        live_ = null;
        settled();
        idle();
        if (kind.isEmpty()) return;
        orb.setPalette("error");
        hint.setText(why);
        if (!kind.equals("mic")) App.MAIN.postDelayed(new Runnable() { @Override public void run() { if (live_ == null && !a.isDestroyed() && MainActivity.visible && !Job.running) plain(); } }, 1600);
    }

    @Override public void you(String t) { asking = false; mineLine = hersLine = null; line(t, true, true); }
    @Override public void thinking() { orb.setPalette("thinking"); hint.setText("Thinking"); }
    @Override public void ask() { asking = true; }
    @Override public void working(boolean on) { orb.setPalette(on ? "executing" : "idle"); }
    @Override public Job.Watcher watcher() { return this; }
    @Override public void status(String t) { hint.setText(t); }
    @Override public void yours(String text) { hint.setText(text); settled(); question = Ui.ask(a, "", text, "Done", () -> settle(true), "Stop", Job::halt, true); }
    @Override public void question(String text, String yes) {
        settled();
        asking = true;
        int n = text.indexOf('\n');
        question = Ui.ask(a, n > 0 ? text.substring(0, n) : text, n > 0 ? text.substring(n).trim() : "", yes, () -> settle(true), "Don't", () -> settle(false), true);
    }
    private void settle(boolean yes) { question = null; asking = false; if (live_ != null && live_.asking()) live_.agreed(yes); else if (live_ != null && live_.stepping()) live_.went(yes); else Job.reply(yes); }
    @Override public void veyro(String t, boolean ok) {
        line(t, false, ok);
        idle();
        orb.setPalette(ok ? "speaking" : "error");
        Voice.say(a, t, new Runnable() { @Override public void run() { if (a.isDestroyed() || Job.running || live_ != null) return; if (!voice.listening()) idle(); if (asking && MainActivity.visible && Voice.allowed(a)) hear(); } });
        if (App.get().focus.status().active || !App.get().store.reminders().isEmpty()) a.askNotifications();
    }
}
