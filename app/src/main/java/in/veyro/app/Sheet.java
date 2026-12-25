package in.veyro.app;

import android.animation.ValueAnimator;
import android.content.Context;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** The panel that stays with you over other apps: the orb in the middle, what was said, and the mic. It listens, thinks, works and answers in one place. */
final class Sheet extends FrameLayout implements Voice.Ear, Brain.Screen, Job.Watcher {
    interface Host { void close(); void enough(); void typing(boolean on); void small(boolean on); void needMic(); }
    static Brain.Screen echo;                                                              // tests listen in here
    private final Host host;
    private final Voice voice;
    final OrbView orb;
    private final LinearLayout card, big, buttons, small;
    private final TextView you, answer, status;
    private final TextView done;
    private final EditText field;
    private final LinearLayout typeRow;
    private final ImageView mic;
    private boolean asking, working, shut, taking, woken;
    private long lastBusy = System.currentTimeMillis();

    Sheet(Context c, Host h) {
        super(c);
        host = h;
        voice = new Voice(c, this);
        int p = Ui.dp(c, 20);
        card = Ui.column(c);
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        card.setClickable(true);
        card.setDefaultFocusHighlightEnabled(false);                                      // or Android tints a square over the round corners
        setDefaultFocusHighlightEnabled(false);
        card.setBackground(Ui.round(Ui.SHEET, Ui.dp(c, 32), Ui.EDGE));

        big = Ui.column(c);
        big.setGravity(Gravity.CENTER_HORIZONTAL);
        big.setPadding(p, Ui.dp(c, 58), p, Ui.dp(c, 14));
        you = Ui.text(c, "", 16, Ui.MUTED, false);
        you.setGravity(Gravity.CENTER);
        you.setMaxLines(3);
        you.setEllipsize(android.text.TextUtils.TruncateAt.START);
        big.addView(you, Ui.wide(c, 0));
        answer = Ui.text(c, "", 20, Ui.TEXT, false);
        answer.setGravity(Gravity.CENTER);
        answer.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        final int tall = c.getResources().getDisplayMetrics().heightPixels * 2 / 5;
        ScrollView s = new ScrollView(c) { @Override protected void onMeasure(int w, int hh) { super.onMeasure(w, MeasureSpec.makeMeasureSpec(tall, MeasureSpec.AT_MOST)); } };
        s.addView(answer);
        big.addView(s, Ui.wide(c, 4));
        buttons = Ui.row(c);
        big.addView(buttons, Ui.wide(c, 14));

        typeRow = Ui.row(c);
        Ui.OnText send = new Ui.OnText() { @Override public void entered(String t) { type(false); say(t); } };
        field = Ui.field(c, "Ask or tell Veyro anything", send);
        typeRow.addView(field, Ui.share());
        final Ui.OnText go = send;
        typeRow.addView(Ui.icon(c, R.drawable.ic_send, Ui.SKY, "Send", new OnClickListener() { @Override public void onClick(View v) { Ui.submit(field, go); } }), square(c, 48));
        typeRow.setVisibility(GONE);
        big.addView(typeRow, Ui.wide(c, 8));

        FrameLayout foot = new FrameLayout(c);
        foot.addView(Ui.icon(c, R.drawable.ic_keyboard, Ui.MUTED, "Type instead", new OnClickListener() { @Override public void onClick(View v) { type(typeRow.getVisibility() != VISIBLE); } }), at(c, 48, Gravity.START | Gravity.CENTER_VERTICAL));
        mic = Ui.icon(c, R.drawable.ic_mic, Ui.INK, "Talk", new OnClickListener() { @Override public void onClick(View v) { v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY); if (taking) host.enough(); else if (voice.listening()) voice.finish(); else hear(); } });
        mic.setBackground(Ui.press(Ui.TEXT, Ui.dp(c, 30), 0));
        foot.addView(mic, at(c, 60, Gravity.CENTER));
        foot.addView(Ui.icon(c, R.drawable.ic_close, Ui.MUTED, "Close", new OnClickListener() { @Override public void onClick(View v) { host.close(); } }), at(c, 48, Gravity.END | Gravity.CENTER_VERTICAL));
        big.addView(foot, Ui.wide(c, 14));
        card.addView(big);

        small = Ui.row(c);                                                                // while Veyro works in other apps, only this much stays
        small.setPadding(Ui.dp(c, 58), Ui.dp(c, 6), Ui.dp(c, 6), Ui.dp(c, 6));
        status = Ui.text(c, "", 16, Ui.TEXT, true);
        status.setMaxLines(3);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        small.addView(status, Ui.share());
        TextView stop = Ui.button(c, "Stop", false, new OnClickListener() { @Override public void onClick(View v) { Job.halt(); status.setText("Stopping…"); } });
        stop.setMinHeight(Ui.dp(c, 44));
        done = Ui.button(c, "Done", true, new OnClickListener() { @Override public void onClick(View v) { status.setText("Carrying on"); answered(true); } });
        done.setMinHeight(Ui.dp(c, 44));
        done.setVisibility(GONE);
        small.addView(stop, new LinearLayout.LayoutParams(-2, -2));
        LinearLayout.LayoutParams gap = new LinearLayout.LayoutParams(-2, -2);
        gap.leftMargin = Ui.dp(c, 6);
        small.addView(done, gap);
        small.setVisibility(GONE);
        card.addView(small, Ui.wide(c, 0));

        orb = new OrbView(c);
        orb.setClickable(true);
        orb.setDefaultFocusHighlightEnabled(false);
        orb.setOnClickListener(new OnClickListener() { @Override public void onClick(View v) { if (working) return; if (taking) host.enough(); else if (voice.listening()) voice.finish(); else hear(); } });
        LayoutParams cp = new LayoutParams(-1, -2);
        cp.topMargin = Ui.dp(c, 62);
        addView(card, cp);
        addView(orb, new LayoutParams(Ui.dp(c, 130), Ui.dp(c, 130), Gravity.TOP | Gravity.CENTER_HORIZONTAL));
        setClipChildren(false);
        if (ValueAnimator.areAnimatorsEnabled()) { setTranslationY(Ui.dp(c, 60)); setAlpha(0); animate().translationY(0).alpha(1).setDuration(230).setInterpolator(new DecelerateInterpolator(1.8f)).start(); }
        card.setOnTouchListener(new OnTouchListener() {                                    // pull down to put it away
            float y0;
            @Override public boolean onTouch(View v, MotionEvent e) {
                if (e.getActionMasked() == MotionEvent.ACTION_DOWN) { y0 = e.getRawY(); return true; }
                if (e.getActionMasked() == MotionEvent.ACTION_UP) { if (!working && e.getRawY() - y0 > Ui.dp(getContext(), 70)) host.close(); return true; }
                return true;
            }
        });
        rest("Tap the orb, or say \u201cVeyro\u201d");
    }
    private static LinearLayout.LayoutParams square(Context c, int dp) { return new LinearLayout.LayoutParams(Ui.dp(c, dp), Ui.dp(c, dp)); }
    private static LayoutParams at(Context c, int dp, int gravity) { return new LayoutParams(Ui.dp(c, dp), Ui.dp(c, dp), gravity); }

    private void rest(String hint) { lastBusy = System.currentTimeMillis(); orb.setPalette("idle"); if (hint != null) answer.setText(hint); face(false); }
    private void face(boolean listening) { mic.setImageResource(listening ? R.drawable.ic_stop : R.drawable.ic_mic); mic.setContentDescription(listening ? "Stop listening" : "Talk"); }
    /** Ms since anything happened here, so the panel can fold itself back into the orb. */
    long idleFor() { return taking || voice.listening() || working || asking || typeRow.getVisibility() == VISIBLE || Voice.speaking() ? 0 : System.currentTimeMillis() - lastBusy; }
    boolean working() { return working; }

    private void type(boolean on) {
        typeRow.setVisibility(on ? VISIBLE : GONE);
        host.typing(on);
        if (on) { voice.cancel(); rest(null); field.requestFocus(); postDelayed(new Runnable() { @Override public void run() { getContext().getSystemService(android.view.inputmethod.InputMethodManager.class).showSoftInput(field, 0); } }, 180); }
        else getContext().getSystemService(android.view.inputmethod.InputMethodManager.class).hideSoftInputFromWindow(field.getWindowToken(), 0);
    }

    // ---- hearing
    void hear() {
        if (shut) return;
        taking = false;
        lastBusy = System.currentTimeMillis();
        if (!Voice.allowed(getContext())) { host.needMic(); return; }
        if (!asking) { you.setText(""); buttons.removeAllViews(); answer.setText("I'm listening"); }
        orb.setPalette("listening");
        face(true);
        voice.listen();
    }
    @Override public void partial(String t) { you.setText(t); }
    @Override public void heard(String t) { woken = false; face(false); say(t); }
    /** The name was heard, and what follows it is already being kept. */
    void awake() { lastBusy = System.currentTimeMillis(); taking = true; asking = false; you.setText(""); buttons.removeAllViews(); answer.setText("I'm listening"); orb.setPalette("listening"); face(true); }
    /** Only the name so far: listen the usual way, and leave again if nothing comes. */
    void afterName() { asking = false; woken = true; hear(); }
    void request(byte[] wav) { taking = false; if (!working) face(false); lastBusy = System.currentTimeMillis(); Brain.hear(getContext(), wav, this); }
    /** That wasn't meant for Veyro. */
    /** You saw it happen, so there's no need for a panel in the way of it. */
    void quiet(String t) { if (echo != null) echo.veyro(t, true); done.setVisibility(GONE); host.close(); }
    void nothing() { taking = false; if (!working) host.close(); }
    @Override public void level(float v) { orb.setLevel(v); }
    @Override public void failed(String why) { if (woken && why.isEmpty()) { host.close(); return; } woken = false; if (asking && Job.asking()) { orb.setPalette("executing"); face(false); return; } rest(why.isEmpty() ? "Tap the orb, or say \u201cVeyro\u201d" : why); }

    /** Something to do or answer, spoken or typed. */
    void say(String t) {
        if (Job.asking()) { Boolean yes = Brain.yesNo(t); if (yes != null) { answered(yes); return; } hear(); return; }
        if (working) { if (Brain.isStop(t)) { Job.halt(); return; } }
        Brain.handle(getContext(), t, this);
    }
    void share(String t) { Brain.shared(getContext(), t, this); }

    // ---- answering
    @Override public void you(String t) { asking = false; buttons.removeAllViews(); you.setText(t); answer.setText(""); }
    @Override public void thinking() { orb.setPalette("thinking"); answer.setText("Thinking…"); lastBusy = System.currentTimeMillis(); }
    @Override public void ask() { asking = true; }
    @Override public void veyro(final String t, boolean ok) {
        fold(false);
        if (echo != null) echo.veyro(t, ok);
        lastBusy = System.currentTimeMillis();
        answer.setText(t);
        answer.setTextSize(t.length() > 140 ? 17 : 20);
        orb.setPalette(ok ? "speaking" : "error");
        if (!ok && ((BuildConfig.HANDS && t.contains(Doer.NEEDS)) || t.contains("in Settings") || t.contains("open Settings"))) {      // it says where to go, so it takes you there
            buttons.removeAllViews();
            buttons.addView(Ui.button(getContext(), "Open Veyro's settings", true, new OnClickListener() { @Override public void onClick(View v) { getContext().startActivity(new android.content.Intent(getContext(), MainActivity.class).putExtra("page", "settings").addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)); host.close(); } }), Ui.share());
        }
        Voice.say(getContext(), t, new Runnable() { @Override public void run() {
            if (shut || voice.listening() || working) return;
            lastBusy = System.currentTimeMillis();
            if (asking || App.get().handsFree()) hear(); else rest(null);
        } });
    }

    // ---- working in other apps
    @Override public Job.Watcher watcher() { return this; }
    @Override public void working(boolean on) { working = on; if (on) { voice.cancel(); face(false); orb.setPalette("executing"); status.setText("Working on it"); } fold(on); lastBusy = System.currentTimeMillis(); }
    /** The strip stays small, because you need the screen underneath. */
    @Override public void yours(String text) {
        fold(true);
        orb.setPalette("speaking");
        status.setText(text);
        done.setVisibility(VISIBLE);
        if (echo != null) echo.watcher().yours(text);
        Voice.say(getContext(), text, null);
    }
    @Override public void status(String t) { status.setText(t); if (echo != null) echo.watcher().status(t); }
    private boolean folded;
    boolean folded() { return folded; }
    /** Strip or panel. It fades over the change, so the window is never seen jumping. */
    private void fold(boolean on) {
        if ((!on && working && !asking) || folded == on) return;
        folded = on;
        animate().cancel();
        setTranslationY(0);
        setAlpha(0);
        postOnAnimation(new Runnable() { @Override public void run() { if (shut) return; shape(folded); postDelayed(new Runnable() { @Override public void run() { animate().alpha(1).setDuration(170).start(); } }, 40); } });
    }
    private void shape(boolean on) {
        big.setVisibility(on ? GONE : VISIBLE);
        small.setVisibility(on ? VISIBLE : GONE);
        int d = Ui.dp(getContext(), on ? 64 : 130);
        LayoutParams o = (LayoutParams) orb.getLayoutParams(), c = (LayoutParams) card.getLayoutParams();
        o.width = o.height = d;
        o.gravity = on ? Gravity.START | Gravity.CENTER_VERTICAL : Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        c.topMargin = on ? 0 : Ui.dp(getContext(), 62);
        orb.setLayoutParams(o);
        card.setLayoutParams(c);
        host.small(on);
    }
    @Override public void question(String text, String yes) {
        asking = true;
        fold(false);
        you.setText("");
        answer.setText(text);
        buttons.removeAllViews();
        LinearLayout.LayoutParams g = Ui.share();
        g.leftMargin = Ui.dp(getContext(), 10);
        buttons.addView(Ui.button(getContext(), "Don't", false, new OnClickListener() { @Override public void onClick(View v) { answered(false); } }), Ui.share());
        buttons.addView(Ui.button(getContext(), yes, true, new OnClickListener() { @Override public void onClick(View v) { answered(true); } }), g);
        if (echo != null) echo.watcher().question(text, yes);
        Voice.say(getContext(), text.replace("\n", " "), new Runnable() { @Override public void run() { if (!shut && Job.asking() && Voice.allowed(getContext())) hear(); } });
    }
    void answered(boolean yes) { Voice.hush(); voice.cancel(); buttons.removeAllViews(); done.setVisibility(GONE); asking = false; fold(true); orb.setPalette("executing"); Job.reply(yes); }

    void shut() { shut = true; Voice.hush(); voice.close(); if (Job.asking() && Job.mine(this)) Job.reply(false); }
}
