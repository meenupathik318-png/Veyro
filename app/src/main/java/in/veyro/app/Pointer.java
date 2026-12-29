package in.veyro.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;
import android.view.WindowManager;

/** Veyro's own pointer, so you can see where it taps. Only a picture: it lets every touch through. */
final class Pointer extends View {
    private static Pointer me;
    private static float x = -1, y = -1;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path arrow = new Path();
    private float fromX, fromY;
    private long moved;
    private static long until;
    private Web home;

    private Pointer(Context c) {
        super(c);
        float d = c.getResources().getDisplayMetrics().density;
        arrow.moveTo(0, 0); arrow.lineTo(0, 21 * d); arrow.lineTo(5.4f * d, 16.4f * d); arrow.lineTo(9.2f * d, 24.5f * d); arrow.lineTo(13 * d, 22.7f * d); arrow.lineTo(9.3f * d, 14.8f * d); arrow.lineTo(16 * d, 14.6f * d);
        arrow.close();
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
    }
    /** Worker thread: glides there, then returns. */
    static void to(final float tx, final float ty) {
        App.MAIN.post(new Runnable() { @Override public void run() {
            if (me != null && me.home != (Web.on() ? Web.now() : null)) drop();
            if (me == null && Web.on()) {
                me = new Pointer(Web.now());
                me.home = Web.now();
                Web.now().board().addView(me, new android.widget.FrameLayout.LayoutParams(-1, -1));
                if (x < 0) { android.util.DisplayMetrics m = me.getResources().getDisplayMetrics(); x = m.widthPixels / 2f; y = m.heightPixels / 2f; }
            }
            if (me == null) {
                me = new Pointer(App.get());
                WindowManager.LayoutParams p = Overlay.params(-1, -1, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS);
                Overlay.edges(p);
                p.alpha = .8f;                                                            // Android only lets touches through see-through windows
                if (!Overlay.add(me, p)) { me = null; return; }
                android.graphics.Point s = new android.graphics.Point();
                Overlay.windows().getDefaultDisplay().getRealSize(s);
                if (x < 0) { x = s.x / 2f; y = s.y / 2f; }
            }
            me.fromX = x; me.fromY = y; x = tx; y = ty;
            me.moved = android.os.SystemClock.uptimeMillis();
            me.invalidate();
        } });
        Hands.rest(App.get().calm() ? 60 : 300);
    }
    /** Stays there for a moment, with a ring around the spot: "here". */
    static void show(float tx, float ty) {
        until = android.os.SystemClock.uptimeMillis() + 7000;
        to(tx, ty);
        App.MAIN.postDelayed(new Runnable() { @Override public void run() { if (android.os.SystemClock.uptimeMillis() >= until && !Job.running) drop(); } }, 7100);
    }
    static void gone() { App.MAIN.post(new Runnable() { @Override public void run() { drop(); } }); }
    private static void drop() { if (me == null) return; if (me.home != null) me.home.board().removeView(me); else Overlay.remove(me); me = null; }

    @Override protected void onDraw(Canvas g) {
        long t = android.os.SystemClock.uptimeMillis() - moved;
        float d = getResources().getDisplayMetrics().density, k = Math.min(1, t / 260f), e = 1 - (1 - k) * (1 - k) * (1 - k), cx = fromX + (x - fromX) * e, cy = fromY + (y - fromY) * e;
        int[] at = new int[2];
        getLocationOnScreen(at);
        cx -= at[0]; cy -= at[1];
        if (t > 240 && t < 720) {
            float r = (t - 240) / 480f;
            p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(3 * d); p.setColor(Night.SKY); p.setAlpha((int) (255 * (1 - r)));
            g.drawCircle(cx, cy, (6 + 26 * r) * d, p);
        }
        g.save();
        g.translate(cx, cy);
        p.setAlpha(255);
        p.setStyle(Paint.Style.FILL); p.setColor(0xffffffff); g.drawPath(arrow, p);
        p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(1.6f * d); p.setStrokeJoin(Paint.Join.ROUND); p.setColor(0xff0f3f8f); g.drawPath(arrow, p);
        g.restore();
        long now = android.os.SystemClock.uptimeMillis();
        if (now < until) {
            float r = (t % 1300) / 1300f;
            p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(4 * d); p.setColor(Night.AMBER); p.setAlpha((int) (235 * (1 - r)));
            g.drawCircle(cx, cy, (14 + 34 * r) * d, p);
        }
        if (t < 740 || now < until) postInvalidateOnAnimation();
    }
}
