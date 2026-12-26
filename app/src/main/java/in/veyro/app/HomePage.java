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

/** The sky for this hour, the orb in the middle of it, and the conversation underneath. */
final class HomePage extends MainActivity.Page implements Voice.Ear, Brain.Screen, Job.Watcher, Talk.Stage {
    private MainActivity a;
    private Voice voice;
    private OrbView orb;
    private LinearLayout talk, ideas, head, setup, live, fresh;
    private ScrollView scroll;
    private TextView hint, hello, liveText;
    private ImageView mic, end;
    private TextView partly, mineLine, hersLine;
    private Talk live_;
    private android.app.AlertDialog question;
    private boolean asking, talked, flat;
    private int top;

    void room(int t) { top = t; if (head != null) head.setPadding(Ui.dp(a, 22), t + Ui.dp(a, 14), Ui.dp(a, 22), 0); }

    @Override View build(final MainActivity a) {
        this.a = a;
        partly = mineLine = hersLine = null;
        if (voice == null) voice = new Voice(a, this);
        flat = a.getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE;
        FrameLayout root = new FrameLayout(a);
        LinearLayout all = new LinearLayout(a);
        all.setOrientation(flat ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        root.addView(all, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout up = Ui.column(a);
        up.setGravity(Gravity.CENTER_HORIZONTAL);
        head = Ui.column(a);
        hello = Ui.text(a, "", 32, 0xffffffff, true);
        if (android.os.Build.VERSION.SDK_INT >= 28) hello.setAccessibilityHeading(true);
        head.addView(hello);
        up.addView(head, new LinearLayout.LayoutParams(-1, -2));
        room(top);
        orb = new OrbView(a);
        orb.bright = true;
        orb.setContentDescription("Talk to Veyro");
        orb.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        orb.setDefaultFocusHighlightEnabled(false);
        orb.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { press(v); } });
        up.addView(orb, new LinearLayout.LayoutParams(1, 1));
        hint = Ui.text(a, "", 18, 0xffffffff, false);
        hint.setGravity(Gravity.CENTER);
        hint.setPadding(Ui.dp(a, 24), 0, Ui.dp(a, 24), Ui.dp(a, 6));
        up.addView(hint, new LinearLayout.LayoutParams(-1, -2));
        all.addView(up, flat ? new LinearLayout.LayoutParams(0, -1, 1) : new LinearLayout.LayoutParams(-1, -2));

        LinearLayout low = Ui.column(a);
        if (flat) low.setPadding(0, top, 0, 0);
        int p = Ui.dp(a, 18);
        scroll = new ScrollView(a) {
            @Override protected void onLayout(boolean c, int l, int t, int r, int b) { super.onLayout(c, l, t, r, b); if (!talked) post(new Runnable() { @Override public void run() { fit(); } }); }
        };
        scroll.setVerticalFadingEdgeEnabled(true);
        scroll.setFadingEdgeLength(Ui.dp(a, 24));
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setFillViewport(true);
        talk = Ui.column(a);
        talk.setGravity(Gravity.BOTTOM);
        talk.setPadding(p, 0, p, Ui.dp(a, 8));
        ideas = Ui.column(a);
        talk.addView(ideas, new LinearLayout.LayoutParams(-1, -2));
        scroll.addView(talk);
        low.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

        fresh = strip(R.drawable.ic_reload, new View.OnClickListener() { @Override public void onClick(View v) { a.startActivity(new android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(Update.GET))); } });
        low.addView(fresh, side(p));
        setup = strip(R.drawable.ic_spark, new View.OnClickListener() { @Override public void onClick(View v) { if (SettingsPage.stepsLeft(a) > 0) a.open("settings"); else Lesson.open(a); } });
        low.addView(setup, side(p));
        live = strip(R.drawable.ic_timer, new View.OnClickListener() { @Override public void onClick(View v) { a.open(App.get().focus.status().active ? "focus" : "memory"); } });
        liveText = (TextView) live.getChildAt(1);
        low.addView(live, side(p));

        LinearLayout bar = Ui.row(a);
        bar.setBackground(Ui.round(Ui.RAISED, Ui.dp(a, 34), 0));
        bar.setPadding(Ui.dp(a, 6), Ui.dp(a, 6), Ui.dp(a, 6), Ui.dp(a, 6));
        final Ui.OnText send = new Ui.OnText() { @Override public void entered(String t) { voice.cancel(); if (live_ != null) live_.type(t); else Brain.handle(a, t, HomePage.this); } };
        final EditText field = Ui.field(a, "Ask or tell Veyro anything", send);
        field.setBackground(null);
        field.setMinHeight(Ui.dp(a, 54));
        bar.addView(field, Ui.share());
        final ImageView go = Ui.icon(a, R.drawable.ic_send, Ui.SKY, "Send", new View.OnClickListener() { @Override public void onClick(View v) { Ui.submit(field, send); } });
        go.setVisibility(View.GONE);
        int s = Ui.dp(a, 54);
        bar.addView(go, new LinearLayout.LayoutParams(s, s));
        mic = Ui.icon(a, R.drawable.ic_mic, Ui.INK, "Talk to Veyro", new View.OnClickListener() { @Override public void onClick(View v) { press(v); } });
        mic.setBackground(Ui.press(Ui.TEXT, s / 2f, 0));
        bar.addView(mic, new LinearLayout.LayoutParams(s, s));
        end = Ui.icon(a, R.drawable.ic_close, Ui.TEXT, "End the conversation", new View.OnClickListener() { @Override public void onClick(View v) { v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY); if (live_ != null) live_.end(); } });
        end.setVisibility(View.GONE);
        bar.addView(end, new LinearLayout.LayoutParams(s, s));
        field.addTextChangedListener(new android.text.TextWatcher() {                      // the button is whatever you need next
            @Override public void beforeTextChanged(CharSequence x, int i, int n, int m) { }
            @Override public void onTextChanged(CharSequence x, int i, int n, int m) { go.setVisibility(x.length() > 0 ? View.VISIBLE : View.GONE); mic.setVisibility(x.length() > 0 ? View.GONE : View.VISIBLE); }
            @Override public void afterTextChanged(android.text.Editable e) { }
        });
        LinearLayout.LayoutParams bp = side(Ui.dp(a, 14));
        bp.topMargin = Ui.dp(a, 10);
        bp.bottomMargin = Ui.dp(a, 14);
        low.addView(bar, bp);
        all.addView(low, flat ? new LinearLayout.LayoutParams(0, -1, 1) : new LinearLayout.LayoutParams(-1, 0, 1));
        suggest();
        size();
        idle();
        return root;
    }
    private LinearLayout.LayoutParams side(int p) { LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-1, -2); l.setMargins(p, Ui.dp(a, 8), p, 0); return l; }
    /** One line that leads somewhere. */
    private LinearLayout strip(int icon, View.OnClickListener click) {
        LinearLayout r = Ui.row(a);
        r.setBackground(Ui.press(0x1affffff, Ui.dp(a, 20), 0));
        r.setPadding(Ui.dp(a, 14), Ui.dp(a, 4), Ui.dp(a, 8), Ui.dp(a, 4));
        r.setMinimumHeight(Ui.dp(a, 52));
        ImageView i = new ImageView(a);
        i.setImageResource(icon);
        i.setImageTintList(ColorStateList.valueOf(Ui.AMBER));
        r.addView(i, new LinearLayout.LayoutParams(Ui.dp(a, 22), Ui.dp(a, 22)));
        TextView t = Ui.text(a, "", 16, Ui.TEXT, false);
        t.setPadding(Ui.dp(a, 12), 0, Ui.dp(a, 8), 0);
        r.addView(t, Ui.share());
        ImageView n = new ImageView(a);
        n.setImageResource(R.drawable.ic_next);
        n.setImageTintList(ColorStateList.valueOf(Ui.MUTED));
        r.addView(n, new LinearLayout.LayoutParams(Ui.dp(a, 22), Ui.dp(a, 22)));
        r.setOnClickListener(click);
        return r;
    }

    private void suggest() {
        ideas.removeAllViews();
        Object[][] list = {{R.drawable.ic_chat, "Message mummy that I'll be late"}, {R.drawable.ic_play, "Play lofi music on YouTube"}, {R.drawable.ic_search, "Find the cheapest running shoes online"}, {R.drawable.ic_eye, "What's on my screen?"}, {R.drawable.ic_timer, "Start a 25 minute focus"}};
        for (final Object[] x : list) {
            LinearLayout r = Ui.row(a);
            r.setMinimumHeight(Ui.dp(a, 50));
            r.setPadding(Ui.dp(a, 6), 0, 0, 0);
            r.setBackground(Ui.press(0, Ui.dp(a, 16), 0));
            ImageView i = new ImageView(a);
            i.setImageResource((Integer) x[0]);
            i.setImageTintList(ColorStateList.valueOf(0xffe3f1ff));
            r.addView(i, new LinearLayout.LayoutParams(Ui.dp(a, 22), Ui.dp(a, 22)));
            TextView t = Ui.text(a, (String) x[1], 17, Ui.TEXT, false);
            t.setPadding(Ui.dp(a, 16), 0, 0, 0);
            r.addView(t, Ui.share());
            r.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { if (live_ != null) live_.type((String) x[1]); else Brain.handle(a, (String) x[1], HomePage.this); } });
            ideas.addView(r);
        }
    }

    /** Only as many suggestions as there's room for, never a cut one. */
    private void fit() {
        int room = (scroll.getHeight() - Ui.dp(a, 16)) / Ui.dp(a, 50);
        for (int i = 0; i < ideas.getChildCount(); i++) { int v = i < room ? View.VISIBLE : View.GONE; if (ideas.getChildAt(i).getVisibility() != v) ideas.getChildAt(i).setVisibility(v); }
    }
    /** A big orb to start with; once you're talking it makes room for the words. */
    private void size() {
        android.util.DisplayMetrics m = a.getResources().getDisplayMetrics();
        int big = Math.min(Ui.dp(a, 330), (int) (flat ? m.heightPixels * .47f : Math.min(m.widthPixels * .84f, m.heightPixels * .36f))), d = talked && !flat ? big * 6 / 10 : big;
        LinearLayout.LayoutParams l = (LinearLayout.LayoutParams) orb.getLayoutParams();
        l.width = l.height = d;
        l.gravity = Gravity.CENTER_HORIZONTAL;
        orb.setLayoutParams(l);
    }

    private void idle() {
        if (a.sky != null) a.sky.refresh();
        if (live_ == null) {
            orb.setPalette("idle");
            orb.setLevel(0);
            mic.setImageResource(R.drawable.ic_mic);
            mic.setContentDescription("Talk to Veyro");
            mic.setBackground(Ui.press(Ui.TEXT, Ui.dp(a, 27), 0));
            mic.setImageTintList(ColorStateList.valueOf(Ui.INK));
            end.setVisibility(View.GONE);
        }
        App app = App.get();
        String part = new String[]{"Good evening", "Good morning", "Good afternoon", "Good evening"}[SkyView.part()], n = app.name();
        int h = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY);
        if (h >= 8 && h < 12) part = "Good morning";
        if (h < 5) part = "Still up";
        hello.setText(n.isEmpty() ? part : part + ", " + n);
        if (live_ == null) hint.setText(Companion.listeningForName() ? "Say \u201cVeyro\u201d, or tap the orb" : "Tap the orb and talk");
        String newest = Update.ready();
        fresh.setVisibility(newest.isEmpty() ? View.GONE : View.VISIBLE);
        ((TextView) fresh.getChildAt(1)).setText("Veyro " + newest + " is ready. Tap to get it");
        int left = SettingsPage.stepsLeft(a);
        boolean teach = left == 0 && app.ready() && app.wakes() && Wake.marks() == null;    // the best cure for "it doesn't hear its name"
        setup.setVisibility(left > 0 || teach ? View.VISIBLE : View.GONE);
        ((TextView) setup.getChildAt(1)).setText(teach ? "Teach Veyro how you say its name" : !app.cloud.configured() ? "Give Veyro its AI brain, free" : !Hands.ready() && VeyroAccess.declared(a) ? "Give Veyro hands, so it can use your apps" : !VeyroAccess.declared(a) && !Assistant.chosen(a) ? "Make Veyro your phone's assistant" : left + (left == 1 ? " step" : " steps") + " left to switch Veyro fully on");
        FocusEngine.Status s = app.focus.status();
        List<Object[]> due = app.store.reminders();
        live.setVisibility(s.active || !due.isEmpty() ? View.VISIBLE : View.GONE);
        if (s.active) liveText.setText(FocusEngine.mins(s.left) + (s.onBreak() ? " of break left" : " of focus left") + (s.task.isEmpty() ? "" : ", " + s.task));
        else if (!due.isEmpty()) liveText.setText(Doer.when((Long) due.get(0)[0] * 1000) + ", " + due.get(0)[1]);
    }
    @Override void refresh() { if (!voice.listening()) idle(); }
    @Override void shown() { Talk t = Talk.on(); if (t != null && t.stage() != this) { Sheet s = Companion.sheet(); if (s != null) { s.let(); Companion.shut(); } join(t); } super.shown(); }
    @Override void hidden() { if (live_ != null && MainActivity.visible) Companion.carry(a); if (voice != null) { voice.cancel(); if (orb != null) idle(); drop(); } }
    /** The conversation goes on in the floating bar. */
    void leave() { live_ = null; if (question != null) { question.dismiss(); question = null; } if (orb != null) idle(); }
    private void join(Talk t) { live_ = t; end.setVisibility(View.VISIBLE); t.stage(this); }
    void close() { if (voice != null) voice.close(); }

    private TextView line(String text, boolean mine, boolean ok) {
        if (text == null || text.isEmpty()) return null;
        if (!talked) { talked = true; ideas.setVisibility(View.GONE); size(); }
        TextView t = Ui.text(a, text, mine ? 17 : 19, mine ? Ui.TEXT : ok ? 0xffeaf3fc : Ui.AMBER, false);
        int p = Ui.dp(a, 15);
        if (mine) { t.setPadding(p, p * 2 / 3, p, p * 2 / 3); t.setBackground(Ui.round(0x24ffffff, Ui.dp(a, 20), 0)); } else t.setPadding(Ui.dp(a, 4), Ui.dp(a, 4), Ui.dp(a, 28), Ui.dp(a, 4));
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
        mic.setBackground(Ui.press(off ? 0xffe2603f : Ui.TEXT, Ui.dp(a, 27), 0));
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
    @Override public void yours(String text) { hint.setText(text); new android.app.AlertDialog.Builder(a).setMessage(text).setCancelable(false).setPositiveButton("Done", new android.content.DialogInterface.OnClickListener() { @Override public void onClick(android.content.DialogInterface d, int w) { settle(true); } })
            .setNegativeButton("Stop", new android.content.DialogInterface.OnClickListener() { @Override public void onClick(android.content.DialogInterface d, int w) { Job.halt(); } }).show(); }
    @Override public void question(String text, String yes) {
        asking = true;
        question = new android.app.AlertDialog.Builder(a).setMessage(text).setCancelable(false).setPositiveButton(yes, new android.content.DialogInterface.OnClickListener() { @Override public void onClick(android.content.DialogInterface d, int w) { settle(true); } })
                .setNegativeButton("Don't", new android.content.DialogInterface.OnClickListener() { @Override public void onClick(android.content.DialogInterface d, int w) { settle(false); } }).show();
    }
    private void settle(boolean yes) { question = null; asking = false; if (live_ != null && live_.asking()) live_.agreed(yes); else Job.reply(yes); }
    @Override public void veyro(String t, boolean ok) {
        line(t, false, ok);
        idle();
        orb.setPalette(ok ? "speaking" : "error");
        Voice.say(a, t, new Runnable() { @Override public void run() { if (a.isDestroyed() || Job.running || live_ != null) return; if (!voice.listening()) idle(); if (asking && MainActivity.visible && Voice.allowed(a)) hear(); } });
        if (App.get().focus.status().active || !App.get().store.reminders().isEmpty()) a.askNotifications();
    }
}
