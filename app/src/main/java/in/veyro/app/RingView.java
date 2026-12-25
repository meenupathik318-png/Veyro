package in.veyro.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;

/** The focus ring: how much of this block is left. */
final class RingView extends View {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private float part = 1;
    private int color = Ui.SKY;
    private String big = "", small = "";

    RingView(Context c) { super(c); }

    void show(float part, int color, String big, String small) {
        if (this.part == part && this.color == color && this.big.equals(big) && this.small.equals(small)) return;
        this.part = part; this.color = color; this.big = big; this.small = small;
        setContentDescription(big + " " + small);
        invalidate();
    }

    private static int mix(int a, int b, float t) { int r = 0xff; for (int s = 16; s >= 0; s -= 8) r = r << 8 | (int) ((a >> s & 255) + ((b >> s & 255) - (a >> s & 255)) * t); return r; }
    @Override protected void onDraw(Canvas g) {
        float s = Math.min(getWidth(), getHeight()), w = s * .045f, r = s / 2 - w * 1.5f, x = getWidth() / 2f, y = getHeight() / 2f;
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeWidth(w);
        p.setColor(Ui.LINE);
        g.drawCircle(x, y, r, p);
        p.setColor(color);
        if (part > 0) {
            p.setAlpha(34);
            p.setStrokeWidth(w * 2.4f);
            g.drawArc(x - r, y - r, x + r, y + r, -90, 360 * part, false, p);
            p.setAlpha(255);
            p.setStrokeWidth(w);
            android.graphics.SweepGradient sweep = new android.graphics.SweepGradient(x, y, new int[]{mix(color, 0xff10306b, .6f), color, mix(color, 0xffffffff, .55f)}, new float[]{0, .55f * part, Math.min(1, part + .02f)});      // deeper where it began, bright where it is now
            android.graphics.Matrix m = new android.graphics.Matrix();
            m.setRotate(-97, x, y);
            sweep.setLocalMatrix(m);
            p.setShader(sweep);
            g.drawArc(x - r, y - r, x + r, y + r, -90, 360 * part, false, p);
            p.setShader(null);
            double a = Math.toRadians(360 * part - 90);                                    // a bright head, like the sun on its way round
            p.setStyle(Paint.Style.FILL);
            p.setColor(0xffffffff);
            g.drawCircle(x + r * (float) Math.cos(a), y + r * (float) Math.sin(a), w * .34f, p);
        }
        p.setStyle(Paint.Style.FILL);
        p.setTextAlign(Paint.Align.CENTER);
        p.setTypeface(Ui.BOLD);
        p.setFontFeatureSettings("tnum");
        p.setTextSize(s * (big.length() > 5 ? .19f : .25f));
        p.setColor(Ui.TEXT);
        g.drawText(big, x, y + s * .055f, p);
        p.setTypeface(Ui.PLAIN);
        p.setTextSize(s * .072f);
        p.setColor(Ui.MUTED);
        g.drawText(small, x, y + s * .17f, p);
    }
}
