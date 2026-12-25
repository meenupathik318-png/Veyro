package in.veyro.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.view.View;
import java.util.Calendar;
import java.util.Random;

/** The sky outside, for the time it is now: dawn, day, dusk or a night with stars. It sinks into the dark of the page below. */
final class SkyView extends View {
    private static final int[][] SKIES = {{0xff070b1f, 0xff101c46, 0xff27396f}, {0xff24306e, 0xff94628f, 0xffeeb08a}, {0xff0f4fae, 0xff3f8bdc, 0xff9accf5}, {0xff1b1e54, 0xff824a80, 0xffe39a6b}};
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
    private final float[] stars = new float[3 * 70];
    private int[] sky;
    private boolean night;

    SkyView(Context c) {
        super(c);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        Random r = new Random(11);
        for (int i = 0; i < stars.length; i++) stars[i] = r.nextFloat();
        refresh();
    }
    static int part() { int h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY); return h < 5 || h >= 20 ? 0 : h < 8 ? 1 : h < 17 ? 2 : 3; }
    private boolean tall = true;
    /** The whole sky on Home, a strip of it at the top of the other pages. */
    void tall(boolean on) { if (tall == on) return; tall = on; shade(); invalidate(); }
    void refresh() { int k = part(); night = k == 0; if (sky != SKIES[k]) { sky = SKIES[k]; shade(); invalidate(); } }
    @Override protected void onSizeChanged(int w, int h, int ow, int oh) { shade(); }
    private Shader air;
    private void shade() {
        if (getHeight() == 0) return;
        int bg = Ui.BG;
        if (!tall) { air = new LinearGradient(0, 0, 0, Math.min(getHeight(), 300 * getResources().getDisplayMetrics().density), new int[]{mix(sky[0], bg, .1f), mix(sky[1], bg, .4f), mix(sky[1], bg, .8f), bg}, new float[]{0, .4f, .7f, 1}, Shader.TileMode.CLAMP); return; }
        int glow = mix(sky[1], sky[2], .55f);                                             // the bright band low in the sky, then back through its own colour into the dark: never through grey
        air = new LinearGradient(0, 0, 0, getHeight(), new int[]{sky[0], sky[1], glow, mix(sky[1], bg, .25f), mix(sky[0], bg, .45f), mix(sky[0], bg, .82f), bg, bg}, new float[]{0, .2f, .36f, .47f, .57f, .67f, .78f, 1}, Shader.TileMode.CLAMP);
    }
    private static int mix(int a, int b, float t) { int r = 0xff; for (int s = 16; s >= 0; s -= 8) r = r << 8 | (int) ((a >> s & 255) + ((b >> s & 255) - (a >> s & 255)) * t); return r; }

    @Override protected void onDraw(Canvas g) {
        p.setShader(air);
        g.drawRect(0, 0, getWidth(), getHeight(), p);
        p.setShader(null);
        if (!night) return;
        float d = getResources().getDisplayMetrics().density;
        for (int i = 0; i < stars.length; i += 3) {
            float y = stars[i + 1] * (tall ? .5f : .16f);
            p.setColor(0xffffffff);
            p.setAlpha((int) (210 * (1 - y * (tall ? 1.7f : 5f)) * (.35f + .65f * stars[i + 2])));
            g.drawCircle(stars[i] * getWidth(), y * getHeight(), d * (.5f + stars[i + 2] * .8f), p);
        }
        p.setAlpha(255);
    }
}
