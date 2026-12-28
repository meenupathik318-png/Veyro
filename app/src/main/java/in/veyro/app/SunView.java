package in.veyro.app;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PathMeasure;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;

/** A focus round as a day: the sun rises on the left, crosses the sky while you work, and sets when you're done. Before you start, you drag it to where the time should be. */
final class SunView extends View {
    interface Picked { void minutes(int m); }
    static final int[] STEPS = {5, 10, 15, 20, 25, 30, 35, 40, 45, 50, 55, 60, 70, 80, 90, 100, 120, 150, 180};
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path arc = new Path(), part = new Path();
    private final PathMeasure length = new PathMeasure();
    private float at = .3f, shown = -1;
    private int color = 0xfffff3d6, minutes = 25;
    private String big = "", small = "";
    private Picked picked;
    private boolean pulled;

    SunView(Context c) { super(c); setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES); }
    /** A running round. at: how much of it is over. */
    void show(float at, String big, String small, int color) {
        picked = null;
        this.at = at; this.color = color;
        if (!this.big.equals(big) || !this.small.equals(small)) { this.big = big; this.small = small; setContentDescription(big + " left. " + small); }
        invalidate();
    }
    /** Choosing: how long should it be? */
    void choose(int m, Picked then) { picked = then; minutes = m; color = 0xfffff3d6; int i = 0; for (int k = 0; k < STEPS.length; k++) if (STEPS[k] <= m) i = k; at = (i + .5f) / STEPS.length; words(); invalidate(); }
    private void words() { big = minutes >= 60 && minutes % 60 == 0 ? minutes / 60 + (minutes == 60 ? " hour" : " hours") : minutes + " min"; small = "Drag the sun"; setContentDescription(big + " of focus. Swipe up or down to change it"); }

    private float d() { return getResources().getDisplayMetrics().density; }
    private float cx() { return getWidth() / 2f; }
    private float rx() { return Math.min(getWidth() / 2f - 40 * d(), 176 * d()); }
    private float base() { return getHeight() - 34 * d(); }
    private float ry() { return Math.min(base() - 46 * d(), rx() * 1.32f); }
    private float x(float f) { return cx() + rx() * (float) Math.cos(Math.PI * (1 - f)); }
    private float y(float f) { return base() - ry() * (float) Math.sin(Math.PI * (1 - f)); }
    @Override protected void onSizeChanged(int w, int h, int ow, int oh) { arc.rewind(); for (int i = 0; i <= 90; i++) { if (i == 0) arc.moveTo(x(0), y(0)); else arc.lineTo(x(i / 90f), y(i / 90f)); } length.setPath(arc, false); }

    @Override protected void onDraw(Canvas g) {
        float d = d();
        if (shown < 0 || Math.abs(shown - at) > .5f) shown = at;
        shown += (at - shown) * (pulled ? .6f : .16f);
        if (Math.abs(at - shown) > .0006f) postInvalidateOnAnimation(); else shown = at;
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeWidth(2.2f * d);
        p.setColor(0x80ffffff);
        p.setPathEffect(new DashPathEffect(new float[]{.1f, 8 * d}, 0));
        g.drawPath(arc, p);
        p.setPathEffect(null);
        part.rewind();
        float far = 0, x = x(shown), y = y(shown);
        for (int i = 1; i <= 90 && i / 90f <= shown; i++) far = i;
        far = (float) lengthTo(shown);
        length.getSegment(0, far, part, true);
        p.setStrokeWidth(4 * d);
        p.setColor(0xffffffff);
        g.drawPath(part, p);
        p.setStyle(Paint.Style.FILL);
        float glow = 70 * d;
        p.setShader(new RadialGradient(x, y, glow, new int[]{color & 0xffffff | 0xd0000000, color & 0xffffff | 0x5a000000, color & 0xffffff}, new float[]{0, .38f, 1}, Shader.TileMode.CLAMP));
        g.drawCircle(x, y, glow, p);
        p.setShader(new RadialGradient(x - 5 * d, y - 6 * d, 24 * d, 0xffffffff, color, Shader.TileMode.CLAMP));
        g.drawCircle(x, y, (picked != null ? 19 : 17) * d, p);
        p.setShader(null);
        p.setTextAlign(Paint.Align.CENTER);
        p.setTypeface(Ui.BOLD);
        p.setFontFeatureSettings("tnum");
        p.setColor(0xffffffff);
        p.setShadowLayer(10 * d, 0, 2 * d, 0x40061436);
        float s = Math.min(84 * d, rx() * .5f);
        p.setTextSize(big.length() > 6 ? s * .62f : big.length() > 5 ? s * .74f : s);
        float middle = base() - ry() * .30f;
        g.drawText(big, cx(), middle, p);
        p.setTypeface(Ui.PLAIN);
        p.setTextSize(17.5f * d);
        p.setColor(0xf2ffffff);
        String t = small;
        while (t.length() > 3 && p.measureText(t) > rx() * 1.7f) t = t.substring(0, t.length() - 2).trim() + (t.endsWith("…") ? "" : "…").trim();
        g.drawText(t, cx(), middle + 32 * d, p);
        p.clearShadowLayer();
    }
    private double lengthTo(float f) { double l = 0; float px = x(0), py = y(0); int n = Math.max(1, Math.round(90 * f)); for (int i = 1; i <= n; i++) { float t = f * i / n, qx = x(t), qy = y(t); l += Math.hypot(qx - px, qy - py); px = qx; py = qy; } return l; }

    @SuppressLint("ClickableViewAccessibility")
    @Override public boolean onTouchEvent(MotionEvent e) {
        if (picked == null) return super.onTouchEvent(e);
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                if (Math.hypot(e.getX() - x(at), e.getY() - y(at)) > 74 * d() && Math.abs(Math.hypot((e.getX() - cx()) / rx(), (e.getY() - base()) / ry()) - 1) > .25) return false;
                pulled = true;
                getParent().requestDisallowInterceptTouchEvent(true);
                move(e);
                return true;
            case MotionEvent.ACTION_MOVE: move(e); return true;
            case MotionEvent.ACTION_UP: case MotionEvent.ACTION_CANCEL: pulled = false; picked.minutes(minutes); invalidate(); return true;
            default: return true;
        }
    }
    private void move(MotionEvent e) {
        double a = Math.atan2(Math.max(0, (base() - e.getY()) / ry()), (e.getX() - cx()) / rx());
        at = (float) Math.max(.02, Math.min(.98, 1 - a / Math.PI));
        set(STEPS[Math.max(0, Math.min(STEPS.length - 1, (int) (at * STEPS.length)))]);
        invalidate();
    }
    private void set(int m) { if (m == minutes) return; minutes = m; words(); performHapticFeedback(android.os.Build.VERSION.SDK_INT >= 27 ? HapticFeedbackConstants.TEXT_HANDLE_MOVE : HapticFeedbackConstants.CLOCK_TICK); }
    // for people who can't see it
    @Override public void onInitializeAccessibilityNodeInfo(android.view.accessibility.AccessibilityNodeInfo i) { super.onInitializeAccessibilityNodeInfo(i); if (picked != null) { i.setClassName("android.widget.SeekBar"); i.addAction(android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_FORWARD); i.addAction(android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_BACKWARD); } }
    @Override public boolean performAccessibilityAction(int action, android.os.Bundle b) {
        if (picked != null && (action == android.view.accessibility.AccessibilityNodeInfo.ACTION_SCROLL_FORWARD || action == android.view.accessibility.AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD)) {
            int k = 0; for (int i = 0; i < STEPS.length; i++) if (STEPS[i] <= minutes) k = i;
            k = Math.max(0, Math.min(STEPS.length - 1, k + (action == android.view.accessibility.AccessibilityNodeInfo.ACTION_SCROLL_FORWARD ? 1 : -1)));
            choose(STEPS[k], picked); picked.minutes(STEPS[k]);
            return true;
        }
        return super.performAccessibilityAction(action, b);
    }
}
