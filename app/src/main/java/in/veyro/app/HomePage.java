package in.veyro.app;

import android.Manifest;
import android.content.res.Configuration;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import in.veyro.core.FocusEngine;
import java.util.List;
import java.util.Map;

/** The orb, what was said, and the mic. */
final class HomePage extends MainActivity.Page implements Voice.Ear, Brain.Screen {
    private MainActivity a;
    private Voice voice;
    private OrbView orb;
    private LinearLayout talk;
    private ScrollView scroll;
    private TextView hint, live;
    private android.widget.ImageView mic;
    private boolean asking;
    private LinearLayout brain;

    @Override View build(final MainActivity a) {
        this.a = a;
        if (voice == null) voice = new Voice(a, this);
        boolean flat = a.getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE;
        LinearLayout all = new LinearLayout(a);
        all.setOrientation(flat ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        LinearLayout top = Ui.column(a);
        top.setGravity(Gravity.CENTER);
        orb = new OrbView(a);
        android.util.DisplayMetrics m = a.getResources().getDisplayMetrics();
        int size = Math.min(Ui.dp(a, 250), (int) (Math.min(m.widthPixels, m.heightPixels * (flat ? 1f : .62f)) * (flat ? .55f : .62f)));
        top.addView(orb, new LinearLayout.LayoutParams(size, size));
        hint = Ui.text(a, "", 16, Ui.MUTED, false);
        hint.setGravity(Gravity.CENTER);
        hint.setPadding(Ui.dp(a, 24), 0, Ui.dp(a, 24), Ui.dp(a, 8));
        top.addView(hint);
        all.addView(top, flat ? new LinearLayout.LayoutParams(0, -1, 1) : new LinearLayout.LayoutParams(-1, -2));

        LinearLayout low = Ui.column(a);
        scroll = new ScrollView(a);
        talk = Ui.column(a);
        int p = Ui.dp(a, 16);
        talk.setPadding(p, 0, p, p / 2);
        scroll.addView(talk);
        low.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        HorizontalScrollView ideas = new HorizontalScrollView(a);
        ideas.setHorizontalScrollBarEnabled(false);
        LinearLayout chips = Ui.row(a);
        chips.setPadding(p, 0, p, 0);
        for (final String s : new String[]{"Tell me something interesting", "Start a 25 minute focus", "What's on my screen?", "Torch on", "Help me plan my day"}) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
            lp.rightMargin = p / 2;
            chips.addView(Ui.chip(a, s, false, new View.OnClickListener() { @Override public void onClick(View v) { Brain.handle(a, s, HomePage.this); } }), lp);
        }
        ideas.addView(chips);
        brain = Ui.card(a);
        brain.addView(Ui.text(a, "Give Veyro its AI brain", 17, Ui.TEXT, true));
        brain.addView(Ui.text(a, "Then it can talk about anything, like on your PC. It's free and takes a minute.", 15, Ui.MUTED, false), Ui.wide(a, 4));
        brain.addView(Ui.button(a, "Set it up", true, new View.OnClickListener() { @Override public void onClick(View v) { a.open("settings"); } }), Ui.wide(a, 12));
        LinearLayout.LayoutParams bp = Ui.wide(a, 0);
        bp.setMargins(p, 0, p, p * 3 / 4);
        low.addView(brain, bp);
        low.addView(ideas);
        LinearLayout row = Ui.row(a);
        row.setPadding(p, p * 3 / 4, p, p);
        final Ui.OnText send = new Ui.OnText() { @Override public void entered(String t) { voice.cancel(); Brain.handle(a, t, HomePage.this); } };
        final EditText field = Ui.field(a, "Type to Veyro", send);
        row.addView(field, Ui.share());
        int s = Ui.dp(a, 48);
        row.addView(Ui.icon(a, R.drawable.ic_send, Ui.MUTED, "Send", new View.OnClickListener() { @Override public void onClick(View v) { Ui.submit(field, send); } }), new LinearLayout.LayoutParams(s, s));
        int big = Ui.dp(a, 60);
        mic = Ui.icon(a, R.drawable.ic_mic, Ui.BG, "Talk to Veyro", new View.OnClickListener() { @Override public void onClick(View v) { v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY); if (voice.listening()) voice.finish(); else hear(); } });
        mic.setBackground(Ui.press(Ui.TEXT, big / 2f, 0));
        row.addView(mic, new LinearLayout.LayoutParams(big, big));
        low.addView(row);
        all.addView(low, flat ? new LinearLayout.LayoutParams(0, -1, 1) : new LinearLayout.LayoutParams(-1, 0, 1));

        List<Map<String, Object>> old = App.get().store.talk(6);
        for (int i = old.size() - 1; i >= 0; i--) { line((String) old.get(i).get("said"), true, true); line((String) old.get(i).get("reply"), false, Boolean.TRUE.equals(old.get(i).get("ok"))); }
        idle();
        return all;
    }

    private void idle() {
        brain.setVisibility(App.get().cloud.configured() ? View.GONE : View.VISIBLE);
        orb.setPalette("idle");
        mic.setImageResource(R.drawable.ic_mic);
        mic.setContentDescription("Talk to Veyro");
        FocusEngine.Status s = App.get().focus.status();
        hint.setText(s.active ? FocusEngine.mins(s.left) + (s.onBreak() ? " of break left" : " of focus left") : "Tap the mic and talk. English, Hindi or Hinglish.");
    }
    @Override void refresh() { if (!voice.listening()) idle(); }
    @Override void hidden() { if (voice != null) { voice.cancel(); if (orb != null) idle(); drop(); } }
    void close() { if (voice != null) voice.close(); }

    private void line(String text, boolean mine, boolean ok) {
        if (text == null || text.isEmpty()) return;
        TextView t = Ui.text(a, text, 16, mine ? Ui.TEXT : ok ? 0xffd9e9fa : Ui.AMBER, false);
        int p = Ui.dp(a, 14);
        t.setPadding(p, p * 2 / 3, p, p * 2 / 3);
        t.setTextIsSelectable(true);
        t.setMaxWidth((int) (a.getResources().getDisplayMetrics().widthPixels * .82f));
        t.setBackground(Ui.round(mine ? Ui.RAISED : Ui.CARD, Ui.dp(a, 18), mine ? 0 : Ui.LINE));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.gravity = mine ? Gravity.END : Gravity.START;
        lp.topMargin = Ui.dp(a, 8);
        talk.addView(t, lp);
        while (talk.getChildCount() > 40) talk.removeViewAt(0);
        if (!mine) t.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        scroll.post(new Runnable() { @Override public void run() { scroll.fullScroll(View.FOCUS_DOWN); } });
    }
    private void drop() { if (live != null) { talk.removeView(live); live = null; } }

    private void hear() {
        if (!Voice.allowed(a)) { a.requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 1); return; }
        orb.setPalette("listening");
        hint.setText("Listening…");
        mic.setImageResource(R.drawable.ic_stop);
        mic.setContentDescription("Stop listening");
        voice.listen();
    }
    void micAnswer(boolean yes) { if (yes) hear(); else hint.setText("Without the microphone you can still type."); }

    @Override public void partial(String t) {
        if (live == null) { line(t, true, true); live = (TextView) talk.getChildAt(talk.getChildCount() - 1); live.setAlpha(.7f); } else live.setText(t);
    }
    @Override public void heard(String t) { drop(); idle(); orb.setPalette("thinking"); Brain.handle(a, t, this); }
    @Override public void level(float v) { orb.setLevel(v); }
    @Override public void failed(String why) { drop(); idle(); hint.setText(why.isEmpty() ? "I didn't hear anything. Tap the mic to try again." : why); }

    @Override public void you(String t) { asking = false; line(t, true, true); }
    @Override public void thinking() { orb.setPalette("thinking"); hint.setText("Thinking…"); }
    @Override public void ask() { asking = true; }
    @Override public void veyro(String t, boolean ok) {
        line(t, false, ok);
        orb.setPalette(ok ? "speaking" : "error");
        Voice.say(a, t, new Runnable() { @Override public void run() { if (a.isDestroyed()) return; if (!voice.listening()) idle(); if ((asking || App.get().handsFree()) && MainActivity.visible && Voice.allowed(a)) hear(); } });
        if (App.get().focus.status().active || !App.get().store.reminders().isEmpty()) a.askNotifications();
    }
}
