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

    @Override protected void onDraw(Canvas g) {
        float s = Math.min(getWidth(), getHeight()), w = s * .045f, r = s / 2 - w, x = getWidth() / 2f, y = getHeight() / 2f;
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeWidth(w);
        p.setColor(Ui.LINE);
        g.drawCircle(x, y, r, p);
        p.setColor(color);
        if (part > 0) g.drawArc(x - r, y - r, x + r, y + r, -90, 360 * part, false, p);
        p.setStyle(Paint.Style.FILL);
        p.setTextAlign(Paint.Align.CENTER);
        p.setTypeface(Ui.BOLD);
        p.setFontFeatureSettings("tnum");
        p.setTextSize(s * (big.length() > 5 ? .17f : .22f));
        p.setColor(Ui.TEXT);
        g.drawText(big, x, y + s * .055f, p);
        p.setTypeface(Ui.PLAIN);
        p.setTextSize(s * .065f);
        p.setColor(Ui.MUTED);
        g.drawText(small, x, y + s * .17f, p);
    }
}
