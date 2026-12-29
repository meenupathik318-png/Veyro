package in.veyro.app;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.drawable.Drawable;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.animation.OvershootInterpolator;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * Veyro over other apps, as small as it can be: the orb, and beside it a button for the microphone, the eye, typing and closing. What's said appears as subtitles that
 * let every touch through, and a card only comes up when there's something to decide or to read. It carries a live conversation when that's possible, and otherwise
 * listens, thinks and answers with the phone's own speech.
 */
final class Sheet extends LinearLayout implements Voice.Ear, Brain.Screen, Job.Watcher, Talk.Stage {
    interface Host {
        void close(); void enough(); void typing(boolean on); void needMic();
        /** Its size or its place has to change. */
        void place();
        /** Shows the subtitles in a window of their own. False: there's no such thing here, so the bar shows them itself. */
        boolean caption(CharSequence text);
        /** Pulled along by this much; done: let go. */
        void drag(int dx, int dy, boolean done);
    }
    static Brain.Screen echo;                                                              // tests listen in here
    static final int ORB = 78, BAR = 58;
    private final Host host;
    private final Voice voice;
    final OrbView orb;
    final LinearLayout bar;
    private final FrameLayout row;
    private final Skin skin = new Skin();
    private final LinearLayout card, buttons, typeRow;
    private final TextView text, title, words, stop, done;
    private final ScrollView scroll;
    private final EditText field;
    private final ImageView mute, eye, keys, shutter;
    private Talk talk;
    private boolean asking, working, shut, taking, woken, fresh = true, low;
    private String said = "";
    private long lastBusy = System.currentTimeMillis();

    /** The dark glass behind the buttons. It grows out of the orb. */
    private final class Skin extends Drawable {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG), e = new Paint(Paint.ANTI_ALIAS_FLAG);
        float open = 1;
        Skin() { e.setColor(0x3aa9c4ff); e.setStyle(Paint.Style.STROKE); e.setStrokeWidth(2); }
        @Override public void draw(Canvas g) {
            float h = Ui.dp(getContext(), BAR), y = getBounds().exactCenterY(), l = getBounds().left + Ui.dp(getContext(), (ORB - BAR) / 2f), r = getBounds().right, mid = l + h / 2;
            if (open <= .02f || r - l < h) return;
            float to = mid + h / 2 + (r - mid - h / 2) * open;
            p.setShader(new android.graphics.LinearGradient(0, y - h / 2, 0, y + h / 2, 0xf61c2b56, 0xf60a1022, android.graphics.Shader.TileMode.CLAMP));
            g.drawRoundRect(l, y - h / 2, to, y + h / 2, h / 2, h / 2, p);
            g.drawRoundRect(l + 1, y - h / 2 + 1, to - 1, y + h / 2 - 1, h / 2, h / 2, e);
        }
        @Override public void setAlpha(int a) { } @Override public void setColorFilter(android.graphics.ColorFilter f) { } @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    Sheet(Context c, Host h) {
        super(c);
        App.warm();
        host = h;
        voice = new Voice(c, this);
        setOrientation(VERTICAL);
        setGravity(Gravity.CENTER_HORIZONTAL);
        setClipChildren(false); setClipToPadding(false);
        setDefaultFocusHighlightEnabled(false);

        // ---- the bar
        bar = Ui.row(c);
        bar.setClipChildren(false); bar.setClipToPadding(false);
        bar.setBackground(skin);
        bar.setPadding(0, 0, Ui.dp(c, 6), 0);
        orb = new OrbView(c);
        orb.setContentDescription("Veyro");
        orb.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
        orb.setDefaultFocusHighlightEnabled(false);
        orb.setOnClickListener(v -> tapped());
        bar.addView(orb, new LayoutParams(Ui.dp(c, ORB), Ui.dp(c, ORB)));
        mute = button(R.drawable.ic_mic, "Mute", v -> { buzz(v); if (talk != null) talk.mute(!talk.muted()); });
        eye = button(R.drawable.ic_eye, "Let Veyro see the screen", v -> { buzz(v); if (talk != null) talk.watch(!talk.watching()); });
        stop = Ui.button(c, "Stop", false, v -> { buzz(v); Job.halt(); caption("Stopping…", 0); });
        done = Ui.button(c, "Done", true, v -> { buzz(v); caption("Carrying on", 0); answered(true); });
        for (TextView t : new TextView[]{stop, done}) { t.setMinHeight(Ui.dp(c, 42)); t.setVisibility(GONE); LayoutParams p = new LayoutParams(-2, -2); p.rightMargin = Ui.dp(c, 6); bar.addView(t, p); }
        keys = button(R.drawable.ic_keyboard, "Type instead", v -> { buzz(v); type(typing() ? false : true); });
        shutter = button(R.drawable.ic_close, "Close", v -> { buzz(v); leave(); });
        row = new FrameLayout(c);
        row.setClipChildren(false);
        row.addView(bar, new FrameLayout.LayoutParams(-2, Ui.dp(c, ORB), Gravity.CENTER));
        row.setPadding(0, 0, Ui.dp(c, 8), 0);
        pull(orb, true); pull(bar, false);

        // ---- subtitles, where there's no window for them
        words = Ui.text(c, "", 17, Night.TEXT, false);
        dress(words);
        words.setVisibility(GONE);

        // ---- the card
        card = Ui.column(c);
        card.setClickable(true);
        card.setBackground(Ui.round(Night.SHEET, Ui.dp(c, 28), Night.EDGE));
        int p = Ui.dp(c, 18);
        card.setPadding(p, p, p, Ui.dp(c, 14));
        title = Ui.text(c, "", 17, Night.TEXT, true);
        card.addView(title, Ui.wide(c, 0));
        text = Ui.text(c, "", 17, Night.TEXT, false);
        text.setTextIsSelectable(false);
        text.setAccessibilityLiveRegion(ACCESSIBILITY_LIVE_REGION_POLITE);
        final int tall = c.getResources().getDisplayMetrics().heightPixels * 2 / 5;
        scroll = new ScrollView(c) { @Override protected void onMeasure(int w, int hh) { super.onMeasure(w, MeasureSpec.makeMeasureSpec(tall, MeasureSpec.AT_MOST)); } };
        scroll.setVerticalFadingEdgeEnabled(true);
        scroll.addView(text);
        card.addView(scroll, Ui.wide(c, 6));
        typeRow = Ui.row(c);
        final Ui.OnText send = t -> { type(false); say(t); };
        field = Ui.field(c, "Ask or tell Veyro anything", send);
        typeRow.addView(field, Ui.share());
        typeRow.addView(Ui.icon(c, R.drawable.ic_send, Night.SKY, "Send", v -> Ui.submit(field, send)), new LayoutParams(Ui.dp(c, 48), Ui.dp(c, 48)));
        typeRow.setVisibility(GONE);
        card.addView(typeRow, Ui.wide(c, 4));
        buttons = Ui.row(c);
        card.addView(buttons, Ui.wide(c, 14));
        card.setVisibility(GONE);
        arrange(false);
        controls();
        orb.setPalette("idle");
    }
    private ImageView button(int icon, String name, OnClickListener click) {
        ImageView v = Ui.icon(getContext(), icon, Night.TEXT, name, click);
        bar.addView(v, new LayoutParams(Ui.dp(getContext(), 46), Ui.dp(getContext(), 46)));
        return v;
    }
    private static void buzz(View v) { v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY); }
    static void dress(TextView t) {
        Context c = t.getContext();
        t.setGravity(Gravity.CENTER);
        t.setMaxLines(6);
        t.setMaxWidth(Ui.dp(c, 400));
        t.setPadding(Ui.dp(c, 18), Ui.dp(c, 10), Ui.dp(c, 18), Ui.dp(c, 11));
        t.setBackground(Ui.round(0xff0d1530, Ui.dp(c, 22), 0));
        t.setLineSpacing(0, 1.08f);
    }
    /** below: the bar is at the bottom of the screen, so everything else goes above it. */
    void arrange(boolean below) {
        if (getChildCount() > 0 && below == low) return;
        low = below;
        removeAllViews();
        LayoutParams w = new LayoutParams(-2, -2), k = new LayoutParams(-1, -2), b = new LayoutParams(-2, -2);
        w.setMargins(0, Ui.dp(getContext(), 4), 0, Ui.dp(getContext(), 4)); k.setMargins(0, Ui.dp(getContext(), 4), 0, Ui.dp(getContext(), 4));
        if (below) { addView(card, k); addView(words, w); addView(row, b); } else { addView(row, b); addView(words, w); addView(card, k); }
    }
    boolean carded() { return card.getVisibility() == VISIBLE; }
    /** The orb becomes the bar. */
    void unfold(OrbView from, boolean centred) {
        if (from != null) orb.like(from);
        orb.hop();
        if (!ValueAnimator.areAnimatorsEnabled()) return;
        skin.open = 0;
        for (int i = 1; i < bar.getChildCount(); i++) { View v = bar.getChildAt(i); v.setAlpha(0); v.setScaleX(.4f); v.setScaleY(.4f); v.animate().alpha(1).scaleX(1).scaleY(1).setStartDelay(60 + i * 28).setDuration(260).setInterpolator(new OvershootInterpolator(1.6f)).start(); }
        ValueAnimator a = ValueAnimator.ofFloat(0, 1);
        a.setDuration(300);
        a.setInterpolator(new android.view.animation.DecelerateInterpolator(2));
        a.addUpdateListener(x -> { skin.open = (Float) x.getAnimatedValue(); bar.invalidate(); });
        a.start();
        if (centred) bar.post(() -> { float d = (bar.getWidth() - Ui.dp(getContext(), ORB)) / 2f; orb.setTranslationX(d); orb.animate().translationX(0).setDuration(330).setInterpolator(new OvershootInterpolator(.9f)).start(); });
    }

    /** Dragging the bar, by the orb or the glass, moves it. A tap on the orb is still a tap. */
    private void pull(final View v, final boolean taps) {
        v.setOnTouchListener(new Grip(orb) {
            @Override void tap() { if (taps) v.performClick(); }
            @Override void hold() { if (taps) { App.open(getContext(), "home"); } }
            @Override void move(int dx, int dy) { host.drag(dx, dy, false); }
            @Override void drop() { host.drag(0, 0, true); }
        });
    }

    // ---------------------------------------------------------------- what's shown
    private void controls() {
        boolean live = talk != null;
        mute.setVisibility(live ? VISIBLE : GONE);
        eye.setVisibility(live && !working ? VISIBLE : GONE);
        keys.setVisibility(working || done.getVisibility() == VISIBLE ? GONE : VISIBLE);
        stop.setVisibility(working ? VISIBLE : GONE);
        if (live) {
            boolean m = talk.muted();
            mute.setImageResource(m ? R.drawable.ic_mic_off : R.drawable.ic_mic);
            mute.setContentDescription(m ? "Unmute" : "Mute");
            mute.setBackground(Ui.press(m ? 0xffe2603f : 0, Ui.dp(getContext(), 23), 0));
            eye.setImageTintList(android.content.res.ColorStateList.valueOf(talk.watching() ? Night.INK : Night.TEXT));
            eye.setBackground(Ui.press(talk.watching() ? Night.AMBER : 0, Ui.dp(getContext(), 23), 0));
            eye.setContentDescription(talk.watching() ? "Stop seeing the screen" : "Let Veyro see the screen");
        }
        host.place();
    }
    private final Runnable clear = () -> words(null);
    private void words(CharSequence t) {
        if (host.caption(t)) return;
        words.setText(t == null ? "" : t);
        words.setVisibility(t == null ? GONE : VISIBLE);
    }
    /** ms: how long it stays; 0 for a few seconds, -1 until something else comes. */
    private void caption(String t, long ms) { caption(t, ms, false); }
    private void caption(String t, long ms, boolean mine) {
        removeCallbacks(clear);
        if (t.isEmpty()) { words(null); return; }
        android.text.SpannableString s = new android.text.SpannableString(tail(t, 170));
        if (mine) s.setSpan(new android.text.style.ForegroundColorSpan(0xff9fc6ec), 0, s.length(), 0);
        words(s);
        if (ms >= 0) postDelayed(clear, ms > 0 ? ms : 3200);
    }
    /** The end of it, from the start of a sentence if that fits. */
    static String tail(String t, int most) {
        t = t.trim();
        if (t.length() <= most) return t;
        String end = t.substring(t.length() - most);
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("[.!?।…]\\s+").matcher(end);
        if (m.find() && end.length() - m.end() > 30) return end.substring(m.end());
        return "… " + end.substring(end.indexOf(' ') + 1);
    }
    private void card(String head, CharSequence body, View... below) {
        title.setText(head);
        title.setVisibility(head.isEmpty() ? GONE : VISIBLE);
        text.setText(body);
        scroll.setVisibility(body.length() == 0 ? GONE : VISIBLE);
        scroll.scrollTo(0, 0);
        buttons.removeAllViews();
        for (int i = 0; i < below.length; i++) { LayoutParams g = Ui.share(); g.leftMargin = i == 0 ? 0 : Ui.dp(getContext(), 10); buttons.addView(below[i], g); }
        buttons.setVisibility(below.length == 0 ? GONE : VISIBLE);
        boolean was = carded();
        card.setVisibility(VISIBLE);
        host.place();
        if (!was && ValueAnimator.areAnimatorsEnabled()) { card.setAlpha(0); card.setTranslationY(Ui.dp(getContext(), low ? 14 : -14)); card.animate().alpha(1).translationY(0).setDuration(190).start(); }
    }
    private void uncard() { if (!carded()) return; card.setVisibility(GONE); typeRow.setVisibility(GONE); host.typing(false); host.place(); }
    boolean typing() { return typeRow.getVisibility() == VISIBLE; }
    private void type(boolean on) {
        android.view.inputmethod.InputMethodManager m = getContext().getSystemService(android.view.inputmethod.InputMethodManager.class);
        if (on) {
            voice.cancel();
            if (!asking) card("", "");
            typeRow.setVisibility(VISIBLE);
            host.typing(true);
            field.requestFocus();
            postDelayed(() -> m.showSoftInput(field, 0), 180);
        } else { m.hideSoftInputFromWindow(field.getWindowToken(), 0); typeRow.setVisibility(GONE); host.typing(false); if (!asking) uncard(); }
    }
    /** Ms since anything happened here, so it can fold itself back into the orb. */
    long idleFor() { return talk != null || taking || voice.listening() || working || asking || carded() || Voice.speaking() ? 0 : System.currentTimeMillis() - lastBusy; }
    boolean working() { return working; }
    boolean live() { return talk != null; }

    // ---------------------------------------------------------------- your finger
    private void tapped() {
        orb.hop();
        buzz(orb);
        if (talk != null) { talk.tap(); return; }
        if (working) { caption("I'm on it. Tap Stop if you don't want it any more.", 0); return; }
        if (taking) host.enough(); else if (voice.listening()) voice.finish(); else hear();
    }
    private void leave() { if (talk != null) talk.end(); else host.close(); }

    // ---------------------------------------------------------------- hearing
    /** Your turn: live when that's possible, otherwise with the phone's own speech service. */
    void hear() {
        if (shut) return;
        lastBusy = System.currentTimeMillis();
        if (!Voice.allowed(getContext())) { host.needMic(); return; }
        if (Talk.busy() || (Talk.can() && !asking && !working)) { live(null); return; }
        plain();
    }
    void live(short[] before) { fresh = true; taking = false; voice.cancel(); talk = Talk.start(this, before, null); controls(); }
    private void plain() {
        taking = false;
        if (!asking) { uncard(); caption("I'm listening", -1); }
        orb.setPalette("listening");
        voice.listen();
    }
    @Override public void partial(String t) { caption(t, -1, true); }
    @Override public void heard(String t) { woken = false; say(t); }
    /** The name was heard, and what follows it is already being kept. */
    void awake() { lastBusy = System.currentTimeMillis(); taking = true; asking = false; uncard(); caption("I'm listening", -1); orb.setPalette("listening"); }
    /** Only the name so far: listen the usual way, and leave again if nothing comes. */
    void afterName() { asking = false; woken = true; hear(); }
    void request(byte[] wav) { taking = false; lastBusy = System.currentTimeMillis(); Brain.hear(getContext(), wav, this); }
    /** You saw it happen, so nothing needs to stay in the way of it. */
    void quiet(String t) { if (echo != null) echo.veyro(t, true); host.close(); }
    /** That wasn't meant for Veyro. */
    void nothing() { taking = false; if (!working) host.close(); }
    @Override public void failed(String why) {
        if (woken && why.isEmpty()) { host.close(); return; }
        woken = false;
        if (asking && Job.asking()) { orb.setPalette("executing"); return; }
        orb.setPalette("idle");
        lastBusy = System.currentTimeMillis();
        caption(why.isEmpty() ? "Tap the orb, or say \u201cVeyro\u201d" : why, 5000);
    }
    /** Something to do or answer, spoken or typed. */
    void say(String t) {
        if (talk != null) { talk.type(t); return; }
        if (Job.asking()) { Boolean yes = Brain.yesNo(t); if (yes != null) { answered(yes); return; } hear(); return; }
        if (working) { if (Brain.isStop(t)) { Job.halt(); return; } }
        Brain.handle(getContext(), t, this);
    }
    void share(String t) { Brain.shared(getContext(), t, this); }

    // ---------------------------------------------------------------- the live conversation
    @Override public void mood(String m) {
        orb.setPalette(m);
        lastBusy = System.currentTimeMillis();
        if (m.equals("connecting")) { if (fresh) postDelayed(() -> { if (talk != null && said.isEmpty() && !shut) caption("Connecting…", 6000); }, 1500); }
        else if (m.equals("muted")) caption("Muted. Tap the orb to talk", 2600);
        else if (fresh && m.equals("listening")) { fresh = false; if (said.isEmpty()) caption("I'm listening", 2600); }
        controls();
    }
    @Override public void level(float v) { orb.setLevel(v); }
    @Override public void caption(String t, boolean mine) { said = t; fresh = false; caption(t, mine ? 6000 : 4200, mine); if (echo != null && !mine) echo.you(t); }
    @Override public void watching(boolean on) { controls(); if (on) caption("I see your screen when you talk", 3000); }
    @Override public void settled() { asking = false; done.setVisibility(GONE); uncard(); controls(); }
    @Override public void show(String head, String t) {
        card(head, t, Ui.button(getContext(), "Copy", false, v -> { getContext().getSystemService(android.content.ClipboardManager.class).setPrimaryClip(android.content.ClipData.newPlainText("Veyro", t)); ((TextView) v).setText("Copied"); }),
                Ui.button(getContext(), "Close", true, v -> uncard()));
        if (echo != null) echo.watcher().status("CARD " + head + ": " + t);
    }
    @Override public void ended(String kind, String why) {
        talk = null;
        said = "";
        if (shut) return;
        controls();
        if (kind.isEmpty()) { postDelayed(host::close, carded() && !asking ? 60_000 : 120); if (carded() && !asking) orb.setPalette("idle"); return; }
        orb.setPalette("error");
        if (kind.equals("mic")) { card("", why, Ui.button(getContext(), "Open Veyro", true, v -> { App.open(getContext(), "home"); host.close(); })); if (echo != null) echo.veyro(why, false); return; }
        caption(why + (working ? "" : " I'll go on the simple way."), 5000);
        lastBusy = System.currentTimeMillis();
        if (!working) postDelayed(() -> { if (!shut && talk == null && !working) plain(); }, 1400);
    }

    // ---------------------------------------------------------------- answering, without the live voice
    @Override public void you(String t) { asking = false; if (!typing()) uncard(); caption(t, -1, true); }
    @Override public void thinking() { orb.setPalette("thinking"); lastBusy = System.currentTimeMillis(); }
    @Override public void ask() { asking = true; }
    @Override public void veyro(final String t, boolean ok) {
        if (echo != null) echo.veyro(t, ok);
        lastBusy = System.currentTimeMillis();
        orb.setPalette(ok ? "speaking" : "error");
        boolean settings = !ok && ((BuildConfig.HANDS && t.contains(Doer.NEEDS)) || t.contains("You page"));
        if (settings) { caption("", 0); card("", t, Ui.button(getContext(), "Open Veyro's settings", true, v -> { App.open(getContext(), t.contains("key") ? "key" : "settings"); host.close(); })); }      // it says where to go, so it takes you there
        else if (t.length() > 190) { caption("", 0); card("", t, Ui.button(getContext(), "Close", false, v -> { Voice.hush(); host.close(); })); }
        else caption(t, -1);
        Voice.say(getContext(), t, () -> {
            if (shut || voice.listening() || working || talk != null) return;
            lastBusy = System.currentTimeMillis();
            if (asking || (App.get().handsFree() && !carded())) hear(); else { orb.setPalette("idle"); if (!carded()) postDelayed(clear, 2500); }
        });
    }

    // ---------------------------------------------------------------- working in other apps
    @Override public Job.Watcher watcher() { return this; }
    @Override public void working(boolean on) {
        working = on;
        lastBusy = System.currentTimeMillis();
        if (on) { voice.cancel(); if (talk == null) orb.setPalette("executing"); if (!asking) uncard(); if (talk == null) caption("Working on it", -1); } else done.setVisibility(GONE);
        controls();
    }
    @Override public void status(String t) { caption(t, talk != null ? 5000 : -1); if (echo != null) echo.watcher().status(t); }
    /** The bar stays small, because you need the screen underneath. */
    @Override public void yours(String t) {
        orb.setPalette("speaking");
        done.setVisibility(VISIBLE);
        controls();
        caption(t, -1);
        if (echo != null) echo.watcher().yours(t);
        if (talk == null) Voice.say(getContext(), t, null);
    }
    @Override public void question(String t, String yes) {
        asking = true;
        int n = t.indexOf('\n');
        caption("", 0);
        card(n > 0 ? t.substring(0, n) : "", n > 0 ? t.substring(n).trim() : t, Ui.button(getContext(), "Don't", false, v -> answered(false)), Ui.button(getContext(), yes, true, v -> answered(true)));
        performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK);
        if (echo != null) echo.watcher().question(t, yes);
        if (talk == null) Voice.say(getContext(), t.replace("\n", " "), () -> { if (!shut && Job.asking() && Voice.allowed(getContext())) hear(); });
    }
    void answered(boolean yes) {
        done.setVisibility(GONE);
        if (talk != null && talk.asking()) { talk.agreed(yes); return; }
        if (talk != null && talk.stepping()) { talk.went(yes); return; }
        Voice.hush(); voice.cancel(); asking = false; uncard(); orb.setPalette("executing"); controls();
        Job.reply(yes);
    }

    void shut() { shut = true; Voice.hush(); voice.close(); removeCallbacks(clear); words(null); if (talk != null && talk.stage() == this) { Talk t = talk; talk = null; t.end(); } if (Job.asking() && Job.mine(this)) Job.reply(false); }
    /** Somewhere else shows the conversation from now on. */
    void let() { talk = null; }
    /** A conversation that began somewhere else goes on here. */
    void adopt(Talk t) { voice.cancel(); fresh = false; talk = t; t.stage(this); controls(); }
}
