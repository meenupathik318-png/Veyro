package in.veyro.app;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;
import java.util.Calendar;
import java.util.Random;

/** The view from above the clouds, for the time it is now: dawn, day, dusk or a night with stars. Below, it sinks into the ink of the page. */
final class SkyView extends View {
    /** Top, middle and horizon of the sky, light and shade of the clouds. */
    private static final int[][] SKIES = {{0xff060b28, 0xff14286a, 0xff3a57a8, 0xff9db6ee, 0xff101f50}, {0xff24306e, 0xff8f7fc4, 0xffffdcae, 0xfffff0dc, 0xff6470b0}, {0xff1258c9, 0xff3d8fe8, 0xffcfeaff, 0xffffffff, 0xff5f88c8}, {0xff2b2473, 0xff8a5fc0, 0xffffb98c, 0xffffdcc2, 0xff4a3a8a}};
    private static final Bitmap[] seas = new Bitmap[4];
    private static final boolean[] coming = new boolean[4];
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final float[] stars = new float[3 * 80];
    private int kind = -1, forced = -1;
    private float line = 392, fade = 200, seen = 1;                                         // dp: the horizon, and how long the clouds take to sink into the dark
    private Shader air, sink;

    SkyView(Context c) {
        super(c);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        Random r = new Random(11);
        for (int i = 0; i < stars.length; i++) stars[i] = r.nextFloat();
        refresh();
    }
    static int pretend = -1;                                                               // the tests look at every hour
    /** 0 night, 1 dawn, 2 day, 3 dusk. */
    static int part() { if (pretend >= 0) return pretend; int h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY); return h < 5 || h >= 20 ? 0 : h < 8 ? 1 : h < 17 ? 2 : 3; }
    /** Where the horizon is, in dp from the top. sky: a part of the day, or -1 for now. */
    void show(float horizon, float fade, int sky) { if (line == horizon && this.fade == fade && forced == sky) return; line = horizon; this.fade = fade; forced = sky; refresh(); shade(); invalidate(); }
    void refresh() { int k = forced >= 0 ? forced : part(); if (kind == k) return; kind = k; ask(); shade(); invalidate(); }
    @Override protected void onSizeChanged(int w, int h, int ow, int oh) { shade(); }
    private float dp(float v) { return v * getResources().getDisplayMetrics().density; }
    private void shade() {
        if (getHeight() == 0 || kind < 0) return;
        int[] s = SKIES[kind];
        float y = dp(line);
        air = new LinearGradient(0, 0, 0, y, new int[]{s[0], s[1], s[2]}, new float[]{0, .55f, 1}, Shader.TileMode.CLAMP);
        sink = new LinearGradient(0, y + dp(fade) * .12f, 0, y + dp(fade), new int[]{Ui.BG & 0xffffff, Ui.BG & 0xffffff | 0x2a000000, Ui.BG & 0xffffff | 0x9a000000, Ui.BG & 0xffffff | 0xe8000000, Ui.BG}, new float[]{0, .28f, .62f, .84f, 1}, Shader.TileMode.CLAMP);
    }

    /** The clouds in the colours of this hour: worked out once, on the side. */
    private void ask() {
        final int k = kind;
        if (seas[k] != null || coming[k]) return;
        coming[k] = true;
        final boolean weak = getContext().getSystemService(android.app.ActivityManager.class).isLowRamDevice();
        App.WORK.execute(() -> {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inScaled = false; o.inMutable = true;
            if (weak) o.inSampleSize = 2;
            Bitmap b = BitmapFactory.decodeResource(getResources(), R.drawable.sea, o);
            int w = b.getWidth(), h = b.getHeight(), far = SKIES[k][2], light = SKIES[k][3], dark = SKIES[k][4];
            int[] row = new int[w];
            int[][] lit = new int[3][256];
            for (int c = 0; c < 3; c++) for (int i = 0; i < 256; i++) { int s = 16 - 8 * c, a = dark >> s & 255, z = light >> s & 255; lit[c][i] = a + (z - a) * i / 255; }
            int fr = far >> 16 & 255, fg = far >> 8 & 255, fb = far & 255;
            for (int y = 0; y < h; y++) {
                b.getPixels(row, 0, w, 0, y, w, 1);
                for (int x = 0; x < w; x++) {
                    int c = row[x], a = c >> 16 & 255, l = c >> 8 & 255, f = c & 255, r = lit[0][l], g = lit[1][l], u = lit[2][l];
                    row[x] = a << 24 | r + (fr - r) * f / 255 << 16 | g + (fg - g) * f / 255 << 8 | u + (fb - u) * f / 255;
                }
                b.setHasAlpha(true);
                b.setPixels(row, 0, w, 0, y, w, 1);
            }
            App.MAIN.post(() -> { seas[k] = b; coming[k] = false; for (int i = 0; i < 4; i++) if (i != k && i != kind) seas[i] = null; seen = android.animation.ValueAnimator.areAnimatorsEnabled() ? 0 : 1; invalidate(); });
        });
    }

    @Override protected void onDraw(Canvas g) {
        float w = getWidth(), y = dp(line);
        g.drawColor(Ui.BG);
        p.setShader(air);
        g.drawRect(0, 0, w, y + dp(fade), p);
        p.setShader(null);
        if (kind == 0) for (int i = 0; i < stars.length; i += 3) {
            float t = stars[i + 1];
            p.setColor(0xffffffff);
            p.setAlpha((int) (220 * (1 - t) * (.35f + .65f * stars[i + 2])));
            g.drawCircle(stars[i] * w, t * y * .92f, dp(.5f + stars[i + 2] * .8f), p);
        }
        Bitmap sea = seas[kind];
        if (sea != null) {
            float wide = Math.max(w, dp(412)), high = wide * sea.getHeight() / sea.getWidth(), top = y - high * .20f;
            p.setAlpha((int) (255 * seen));
            g.drawBitmap(sea, null, new RectF((w - wide) / 2, top, (w + wide) / 2, top + high), p);
            p.setAlpha(255);
            if (seen < 1) { seen = Math.min(1, seen + .08f); postInvalidateOnAnimation(); }
        }
        p.setShader(sink);
        g.drawRect(0, y, w, Math.max(getHeight(), y + dp(fade)), p);
        p.setShader(null);
    }
}
