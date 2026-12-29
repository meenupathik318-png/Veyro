package in.veyro.app;

import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.view.Gravity;
import android.view.View;
import android.view.animation.PathInterpolator;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import in.veyro.core.FocusEngine;
import in.veyro.core.Refused;

/**
 * The focus timer over other apps. It takes the orb's place: the ball draws in, a ring sweeps out of it, and the time appears beside it. A tap opens it, for pausing,
 * more minutes, talking or stopping. When the round is over the ring closes with a tick and turns back into the orb.
 */
@SuppressLint("ViewConstructor")
final class Island extends FrameLayout {
    interface Host { void talk(); /** Its size has to change. */ void place(boolean open); void gone(); }
    static final int WIDE = 170, HIGH = 78, CARD = 352;
    private final Host host;
    private final Capsule capsule;
    private OrbView orb;
    private LinearLayout card;
    private Ring big;
    private TextView time, task, closed;
    private float morph;                                                                   // 0 the orb, 1 the timer
    private float over = -1;                                                               // the moment after the last second, 0 to 1
    private ValueAnimator run;
    private long touched;
    private String drawn = "";
    boolean open, leaving;

    Island(Context c, Host h, OrbView from) {
        super(c);
        host = h;
        setClipChildren(false);
        setDefaultFocusHighlightEnabled(false);
        orb = new OrbView(c);
        orb.calmly = true;
        if (from != null) orb.like(from);
        int o = Ui.dp(c, HIGH);
        capsule = new Capsule(c);
        addView(capsule, new LayoutParams(Ui.dp(c, WIDE), o, Gravity.CENTER));
        addView(orb, new LayoutParams(o, o, Gravity.CENTER));
        capsule.setContentDescription("Focus timer");
        capsule.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
        if (from == null || !ValueAnimator.areAnimatorsEnabled()) set(1); else to(1, 760, null);
    }
    private void set(float m) {
        morph = m;
        if (orb != null) {
            float k = Math.min(1, m * 1.5f);
            orb.setAlpha(1 - k);
            orb.setScaleX(1 - .52f * k); orb.setScaleY(1 - .52f * k);
            orb.setTranslationX(-Ui.dp(getContext(), 48) * ease(m));
            orb.setVisibility(m > .7f ? INVISIBLE : VISIBLE);
        }
        capsule.invalidate();
    }
    private static float ease(float t) { return t * t * (3 - 2 * t); }
    private void to(float end, int ms, Runnable then) {
        if (run != null) run.cancel();
        run = ValueAnimator.ofFloat(morph, end);
        run.setDuration(ms);
        run.setInterpolator(new PathInterpolator(.45f, 0, .2f, 1));
        run.addUpdateListener(a -> set((Float) a.getAnimatedValue()));
        if (then != null) run.addListener(new android.animation.AnimatorListenerAdapter() { @Override public void onAnimationEnd(android.animation.Animator a) { then.run(); } });
        run.start();
    }
    /** Back into the orb. done: the round was finished, which deserves a moment. */
    void leave(boolean done) {
        if (leaving) return;
        leaving = true;
        fold();
        Runnable home = () -> { if (!isAttachedToWindow() || !ValueAnimator.areAnimatorsEnabled()) { host.gone(); return; } orb.setPalette("idle"); to(0, 620, host::gone); };
        if (!done || !ValueAnimator.areAnimatorsEnabled()) { if (done) postDelayed(home, 2200); else home.run(); if (done) { over = 1; capsule.invalidate(); } return; }
        performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
        ValueAnimator a = ValueAnimator.ofFloat(0, 1);
        a.setDuration(2300);
        a.addUpdateListener(x -> { over = (Float) x.getAnimatedValue(); capsule.invalidate(); });
        a.addListener(new android.animation.AnimatorListenerAdapter() { @Override public void onAnimationEnd(android.animation.Animator x) { over = -1; home.run(); } });
        a.start();
    }
    /** Once a second. */
    void tick() {
        capsule.invalidate();
        if (!open) return;
        fill();
        if (System.currentTimeMillis() - touched > 9000) fold();
    }

    static int color(FocusEngine.Status s) { return s.onBreak() ? Night.GREEN : s.paused ? Night.AMBER : s.strict.equals(FocusEngine.HARD) ? Night.PEACH : Night.SKY; }
    static String word(FocusEngine.Status s) { return s.task.equals(Klass.NAME) && !s.paused ? "Class" : s.paused ? "Paused" : s.onBreak() ? "Break" : s.strict.equals(FocusEngine.HARD) ? "Hard focus" : s.cycles > 1 ? "Round " + s.cycle + " of " + s.cycles : "Focus"; }

    /** The ring that empties, with a bright head. */
    static void ring(Canvas g, Paint p, float x, float y, float r, float w, float part, int color, float a) {
        p.setShader(null);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(w);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setColor(color);
        p.setAlpha((int) (52 * a));
        g.drawCircle(x, y, r, p);
        if (part <= .002f) return;
        p.setAlpha((int) (255 * a));
        g.drawArc(x - r, y - r, x + r, y + r, -90, -360 * part, false, p);
        double t = Math.toRadians(-90 - 360 * part);
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xffffffff);
        p.setAlpha((int) (255 * a));
        g.drawCircle(x + r * (float) Math.cos(t), y + r * (float) Math.sin(t), w * .95f, p);
    }

    private final class Capsule extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private Drawable lock;
        Capsule(Context c) { super(c); p.setFontFeatureSettings("tnum"); }
        @Override protected void onDraw(Canvas g) {
            float d = getResources().getDisplayMetrics().density, m = ease(morph), x = getWidth() / 2f, y = getHeight() / 2f, w = (52 + (146 - 52) * m) * d, h = 50 * d;
            if (m < .02f) return;
            FocusEngine.Status s = App.get().focus.status();
            int color = over >= 0 ? Night.GREEN : color(s);
            float a = Math.min(1, m * 1.6f), l = x - w / 2;
            RectF r = new RectF(l, y - h / 2, x + w / 2, y + h / 2);
            p.setStyle(Paint.Style.FILL);
            for (int i = 3; i > 0; i--) { p.setShader(null); p.setColor(0xff000614); p.setAlpha((int) (20 * a)); g.drawRoundRect(r.left - i * 1.6f * d, r.top - i * .6f * d, r.right + i * 1.6f * d, r.bottom + i * 2.2f * d, h / 2 + i * 2 * d, h / 2 + i * 2 * d, p); }      // a soft shadow, also on white pages
            p.setAlpha((int) (250 * a));
            p.setShader(new LinearGradient(0, r.top, 0, r.bottom, 0xff222b3b, Night.BG, Shader.TileMode.CLAMP));
            g.drawRoundRect(r, h / 2, h / 2, p);
            p.setShader(null);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(d);
            p.setColor(0xffa9c4ff);
            p.setAlpha((int) (46 * a));
            r.inset(d / 2, d / 2);
            g.drawRoundRect(r, h / 2, h / 2, p);
            float in = Math.max(0, Math.min(1, (m - .4f) / .6f)), cx = l + 26 * d, rr = 13 * d;
            if (over >= 0) {
                float grow = Math.min(1, over * 4), tick = Math.max(0, Math.min(1, (over - .16f) * 5));
                ring(g, p, cx, y, rr, 3.2f * d, 0, Night.GREEN, 1);
                p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(3.2f * d); p.setColor(Night.GREEN); p.setAlpha(255);
                g.drawArc(cx - rr, y - rr, cx + rr, y + rr, -90, 360 * grow, false, p);
                android.graphics.Path t = new android.graphics.Path();
                t.moveTo(cx - 5.4f * d, y + .4f * d);
                float one = Math.min(1, tick * 2.4f), two = Math.max(0, (tick - .42f) / .58f);
                t.lineTo(cx - 5.4f * d + 3.8f * d * one, y + .4f * d + 3.8f * d * one);
                if (two > 0) t.lineTo(cx - 1.6f * d + 7.4f * d * two, y + 4.2f * d - 8.2f * d * two);
                if (tick > 0) g.drawPath(t, p);
                float burst = Math.max(0, Math.min(1, (over - .2f) * 2.6f));
                if (burst > 0 && burst < 1) for (int i = 0; i < 10; i++) { double z = i * Math.PI / 5 + .3; float q = rr + (6 + 15 * (1 - (1 - burst) * (1 - burst))) * d; p.setStyle(Paint.Style.FILL); p.setColor(i % 2 == 0 ? Night.GREEN : Night.AMBER); p.setAlpha((int) (255 * (1 - burst))); g.drawCircle(cx + q * (float) Math.cos(z), y + q * (float) Math.sin(z), 1.9f * d * (1 - burst * .5f), p); }
            } else ring(g, p, cx, y, rr, 3.2f * d, (s.total == 0 ? 1 : s.left / (float) s.total) * in, color, in);
            if (in > 0) {
                float tx = l + 53 * d, up = (1 - in) * 5 * d;
                p.setStyle(Paint.Style.FILL);
                p.setTypeface(Ui.BOLD);
                p.setTextSize(11.5f * d);
                p.setColor(color);
                p.setAlpha((int) (255 * in));
                g.drawText(over >= 0 ? "Well done" : word(s), tx, y - 6.5f * d + up, p);
                p.setTextSize(19.5f * d);
                p.setColor(Night.TEXT);
                p.setAlpha((int) (255 * in));
                g.drawText(over >= 0 ? "Complete" : Companion.clock(s.left), tx, y + 13.5f * d + up, p);
            }
            setContentDescription((over >= 0 ? "Focus complete" : word(s) + ", " + FocusEngine.mins(s.left) + " left") + ". Tap to open");
        }
    }
    private static final class Ring extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        Ring(Context c) { super(c); }
        @Override protected void onDraw(Canvas g) { FocusEngine.Status s = App.get().focus.status(); float w = getWidth() * .085f; ring(g, p, getWidth() / 2f, getHeight() / 2f, getWidth() / 2f - w * 1.3f, w, s.total == 0 ? 1 : s.left / (float) s.total, color(s), 1); }
    }

    // ---------------------------------------------------------------- opened
    void tap() { if (leaving) return; if (open) fold(); else unfold(); }
    void unfold() {
        Context c = getContext();
        open = true;
        touched = System.currentTimeMillis();
        card = Ui.column(c);
        card.setClickable(true);
        android.graphics.drawable.GradientDrawable b = new android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0xfc1c2b56, 0xfc0a1022});
        b.setCornerRadius(Ui.dp(c, 32));
        b.setStroke(Math.max(1, Ui.dp(c, 1)), 0x2ea9c4ff);
        card.setBackground(b);
        int p = Ui.dp(c, 20);
        card.setPadding(p, p, p, Ui.dp(c, 16));
        LinearLayout top = Ui.row(c), words = Ui.column(c);
        big = new Ring(c);
        top.addView(big, new LinearLayout.LayoutParams(Ui.dp(c, 68), Ui.dp(c, 68)));
        time = Ui.text(c, "", 38, Night.TEXT, true);
        time.setFontFeatureSettings("tnum");
        task = Ui.text(c, "", 15, Night.MUTED, false);
        task.setMaxLines(2);
        words.addView(time);
        words.addView(task, Ui.wide(c, 2));
        words.setPadding(Ui.dp(c, 16), 0, 0, 0);
        top.addView(words, Ui.share());
        top.addView(Ui.icon(c, R.drawable.ic_close, Night.MUTED, "Close", v -> fold()), new LinearLayout.LayoutParams(Ui.dp(c, 44), Ui.dp(c, 44)));
        card.addView(top);
        card.addView(new LinearLayout(c), Ui.wide(c, 14));
        closed = Ui.text(c, "", 14.5f, Night.MUTED, false);
        card.addView(closed, Ui.wide(c, 12));
        drawn = "";
        fill();
        host.place(true);
        capsule.setVisibility(INVISIBLE);
        addView(card, new LayoutParams(-1, -2, Gravity.TOP));
        if (ValueAnimator.areAnimatorsEnabled()) { card.setPivotY(0); card.setPivotX(Ui.dp(c, CARD) / 2f); card.setScaleX(.5f); card.setScaleY(.35f); card.setAlpha(0); card.animate().scaleX(1).scaleY(1).alpha(1).setDuration(280).setInterpolator(new PathInterpolator(.2f, .9f, .25f, 1.06f)).start(); }
    }
    void fold() {
        if (!open) return;
        open = false;
        final View v = card;
        card = null;
        capsule.setVisibility(VISIBLE);
        Runnable end = () -> { removeView(v); if (!open) host.place(false); };
        if (v == null) return;
        if (ValueAnimator.areAnimatorsEnabled()) v.animate().scaleX(.5f).scaleY(.35f).alpha(0).setDuration(170).withEndAction(end).start(); else end.run();
    }
    private void act(Runnable r) { touched = System.currentTimeMillis(); performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY); try { r.run(); } catch (Refused e) { android.widget.Toast.makeText(getContext(), e.getMessage(), android.widget.Toast.LENGTH_LONG).show(); } drawn = ""; if (open) fill(); }
    private void fill() {
        final Context c = getContext();
        final FocusEngine f = App.get().focus;
        FocusEngine.Status s = f.status();
        time.setText(Companion.clock(s.left));
        big.invalidate();
        String key = s.phase + s.paused + s.strict + s.active;
        task.setText(s.task.isEmpty() ? word(s) : s.task);
        if (key.equals(drawn)) return;
        drawn = key;
        LinearLayout r = (LinearLayout) card.getChildAt(1);
        r.removeAllViews();
        boolean hard = s.strict.equals(FocusEngine.HARD);
        if (s.onBreak()) r.addView(pill(R.drawable.ic_play, "Skip the break", true, () -> f.skipBreak()), Ui.share());
        else if (!hard) r.addView(pill(s.paused ? R.drawable.ic_play : R.drawable.ic_pause, s.paused ? "Resume" : "Pause", true, () -> { if (f.status().paused) f.resume(); else f.pause(); }), Ui.share());
        if (!s.onBreak()) { LinearLayout.LayoutParams g = hard ? Ui.share() : new LinearLayout.LayoutParams(Ui.dp(c, 70), Ui.dp(c, 50)); g.leftMargin = hard ? 0 : Ui.dp(c, 8); r.addView(pill(0, hard ? "+5 minutes" : "+5", false, () -> f.extend(5)), g); }
        r.addView(round(R.drawable.ic_mic, Night.TEXT, "Talk to Veyro", v -> { fold(); host.talk(); }), side(c));
        if (!hard) r.addView(round(R.drawable.ic_stop, Night.ROSE, "End focus", v -> act(() -> { fold(); f.stop(); })), side(c));
        String names = Learn.closed();
        int bank = App.get().limits.earns() ? App.get().limits.bank() : 0;
        closed.setText((hard ? "It runs until the time is up. " : "") + (names.isEmpty() ? "No apps are closed. Tell me which ones." : names + (names.contains(",") || names.contains(" and ") ? " are closed" : " is closed")) + (bank > 60 ? ". Earned: " + FocusEngine.mins(bank) : ""));
    }
    private static LinearLayout.LayoutParams side(Context c) { LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(Ui.dp(c, 50), Ui.dp(c, 50)); p.leftMargin = Ui.dp(c, 8); return p; }
    private View pill(int icon, String name, boolean main, Runnable go) {
        TextView t = Ui.button(getContext(), name, main, v -> act(go));
        t.setTextSize(16);
        t.setMinHeight(Ui.dp(getContext(), 50));
        t.setPadding(Ui.dp(getContext(), 10), 0, Ui.dp(getContext(), 10), 0);
        if (!main) t.setBackground(Ui.press(Night.RAISED, Ui.dp(getContext(), 25), 0));
        return t;
    }
    private View round(int icon, int color, String name, OnClickListener click) { View v = Ui.icon(getContext(), icon, color, name, click); v.setBackground(Ui.press(Night.RAISED, Ui.dp(getContext(), 25), 0)); return v; }
}
