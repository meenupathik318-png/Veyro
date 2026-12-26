package in.veyro.app;

import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
import android.app.ActivityManager;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RuntimeShader;
import android.graphics.Shader;
import android.graphics.SweepGradient;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.PowerManager;
import android.os.SystemClock;
import android.view.View;

/**
 * Veyro itself: a glass ball with the sky of this hour inside. It ripples with your voice, swirls while it thinks, glows while it speaks, sends lights around its edge
 * while it works, and gives way under your finger. On Android 13 and newer the phone's graphics chip draws it (assets/orb.agsl); older phones get a painted version
 * of the same thing. At rest it only stirs now and then, so it costs next to nothing.
 */
final class OrbView extends View {
    private static final String[] NAMES = {"idle", "listening", "thinking", "speaking", "executing", "error", "muted", "connecting"};
    /** Top, middle, horizon and glow of each mood. Idle has one sky for every part of the day. */
    private static final int[][] SKY = {null, {0x0757c2, 0x1f9cff, 0xdff6ff, 0x9fe0ff}, {0x1f1766, 0x6a50d8, 0xf0a8dc, 0xc9a8ff}, {0x07566e, 0x25b0a6, 0xfff0c2, 0x9ff0e0}, {0x12298a, 0x3f6df5, 0xc4d4ff, 0xffd28a},
            {0x5a1a3c, 0xe2603f, 0xffd18e, 0xffab8f}, {0x2c3340, 0x5a6474, 0xa4aebc, 0xa4aebc}, {0x0a4aa6, 0x2f8fee, 0xcfeeff, 0x8fd0ff}},
            HOURS = {{0x070c26, 0x1c3a80, 0x6f95da, 0x7fa8ff}, {0x3266b8, 0x7db4f0, 0xffd9b8, 0xffd9b0}, {0x0a4aa6, 0x2f8fee, 0xcfeeff, 0x8fd0ff}, {0x2a2368, 0x8a5fc8, 0xffb48e, 0xe0a8ff}};
    private static Bitmap near, far, nearThin, farThin, nearSmall, farSmall;
    private static String program;

    /** Doesn't move at all: a picture. */
    boolean still;
    /** Floats over other apps, so it only stirs now and then while nothing happens. */
    boolean calmly;
    /** On the open sky of the home page. */
    boolean bright;
    private final boolean weak;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private RuntimeShader gpu;
    private BitmapShader nearSky, farSky;
    private final Matrix matrix = new Matrix();
    private final Path shape = new Path();
    private Drawable off;
    private int state;
    private final float[][] sky = new float[4][3];
    private final float[] on = new float[NAMES.length];                                    // how much of each mood shows right now
    private boolean painted, touched;
    private float nightly, level, want, spin = (System.currentTimeMillis() % 100_000) / 1000f, time = (System.currentTimeMillis() % 60_000) / 1000f;
    private float px = 1, py = 1, vx, vy, tx = 1, ty = 1, tilt, tiltV, lean, leanV, dragX, dragY;
    private long last, awake, stirred;

    OrbView(Context c) {
        super(c);
        weak = c.getSystemService(ActivityManager.class).isLowRamDevice();
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        if (near == null) {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inScaled = false;
            if (weak) o.inSampleSize = 2;
            near = BitmapFactory.decodeResource(getResources(), R.drawable.clouds_near, o);
            far = BitmapFactory.decodeResource(getResources(), R.drawable.clouds_far, o);
        }
        if (Build.VERSION.SDK_INT >= 33 && !weak) try { gpu = Gpu.make(c); Gpu.sky(gpu, near, far); } catch (RuntimeException e) { gpu = null; android.util.Log.w("Veyro", "The orb is painted instead", e); }
        if (gpu == null) {
            if (nearThin == null) { nearThin = thin(near, .30f, .95f, 1); farThin = thin(far, .25f, 1, .6f); }
            nearSky = new BitmapShader(nearThin, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT);
            farSky = new BitmapShader(farThin, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT);
        }
        awake = SystemClock.uptimeMillis();
    }
    boolean drawnByGpu() { return gpu != null; }
    /** Only the dense parts of the clouds, with more open sky between them. */
    private static Bitmap thin(Bitmap b, float lo, float hi, float most) {
        int w = b.getWidth(), h = b.getHeight();
        int[] p = new int[w * h], map = new int[256];
        for (int i = 0; i < 256; i++) { float k = Math.max(0, Math.min(1, (i / 255f - lo) / (hi - lo))); map[i] = (int) (k * k * (3 - 2 * k) * most * 255) << 24; }
        b.getPixels(p, 0, w, 0, 0, w, h);
        for (int i = 0; i < p.length; i++) p[i] = map[p[i] >>> 24] | (p[i] & 0xffffff);
        return Bitmap.createBitmap(p, w, h, Bitmap.Config.ARGB_8888);
    }
    @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        if (gpu == null || Math.min(w, h) > 420) return;
        if (nearSmall == null) { nearSmall = Bitmap.createScaledBitmap(near, near.getWidth() / 2, near.getHeight() / 2, true); farSmall = Bitmap.createScaledBitmap(far, far.getWidth() / 2, far.getHeight() / 2, true); }      // a small orb needs smaller clouds, or they flicker
        Gpu.sky(gpu, nearSmall, farSmall);
    }

    void setPalette(String name) {
        int i = java.util.Arrays.asList(NAMES).indexOf(name);
        if (i < 0 || i == state) return;
        state = i;
        awake = SystemClock.uptimeMillis();
        invalidate();
    }
    /** How loud you or Veyro are, 0 to 1. */
    void setLevel(float v) { want = Math.max(0, Math.min(1, v)); if (state == 1 || state == 3) invalidate(); }

    /** Goes on where another one left off, so one orb seems to turn into the other. */
    void like(OrbView o) {
        spin = o.spin; time = o.time; state = o.state; level = o.level; nightly = o.nightly; px = o.px; py = o.py; vx = o.vx; vy = o.vy; painted = o.painted;
        for (int i = 0; i < 4; i++) sky[i] = o.sky[i].clone();
        System.arraycopy(o.on, 0, on, 0, on.length);
        last = 0;
        invalidate();
    }

    // ---- under your finger
    void press(boolean down) { touched = down; tx = down ? 1.07f : 1; ty = down ? .92f : 1; if (!down) { vx -= 1.6f; vy += 1.6f; dragX = dragY = 0; } awake = SystemClock.uptimeMillis(); invalidate(); }
    /** It leans back and stretches while it's pulled along. Pixels per second. */
    void drag(float x, float y) {
        float d = getResources().getDisplayMetrics().density;
        dragX = Math.max(-1, Math.min(1, x / (1400 * d))); dragY = Math.max(-1, Math.min(1, y / (1400 * d)));
        tx = 1 + .16f * Math.abs(dragX) - .09f * Math.abs(dragY); ty = 1 + .16f * Math.abs(dragY) - .09f * Math.abs(dragX);
        awake = SystemClock.uptimeMillis();
        invalidate();
    }
    /** A little jump: "yes, I'm here". */
    void hop() { vx += 3.4f; vy -= 3.4f; awake = SystemClock.uptimeMillis(); invalidate(); }

    // ---- once per picture
    private static void toward(float[] c, int rgb, float k) { c[0] += ((rgb >> 16 & 255) / 255f - c[0]) * k; c[1] += ((rgb >> 8 & 255) / 255f - c[1]) * k; c[2] += ((rgb & 255) / 255f - c[2]) * k; }
    private boolean step() {
        long now = SystemClock.uptimeMillis();
        float dt = last == 0 ? .016f : Math.min(.05f, (now - last) / 1000f);
        last = now;
        boolean moves = moving();
        float k = !painted || !moves ? 1 : 1 - (float) Math.exp(-dt * 7);
        int h = SkyView.part();
        int[] want4 = state == 0 ? HOURS[h] : SKY[state];
        float off = 0;
        for (int i = 0; i < 4; i++) { float b = sky[i][0] + sky[i][1] + sky[i][2]; toward(sky[i], want4[i], k); off += Math.abs(sky[i][0] + sky[i][1] + sky[i][2] - b); }
        for (int i = 0; i < on.length; i++) { float t = i == state ? 1 : 0; off += Math.abs(t - on[i]); on[i] += (t - on[i]) * k; if (Math.abs(t - on[i]) < .004f) on[i] = t; }
        nightly += ((state == 0 && h == 0 ? 1 : 0) - nightly) * k;
        painted = true;
        level += (want - level) * (1 - (float) Math.exp(-dt * (want > level ? 26 : 9)));
        // springs
        float s = 0;
        if (moves) for (int i = 0; i < 2; i++) {
            float d = dt / 2;
            vx += (-420 * (px - tx) - 15 * vx) * d; px += vx * d; vy += (-420 * (py - ty) - 15 * vy) * d; py += vy * d;
            tiltV += (-160 * (tilt - dragX * .10f) - 14 * tiltV) * d; tilt += tiltV * d; leanV += (-160 * (lean - dragY * .8f) - 14 * leanV) * d; lean += leanV * d;
        } else { px = py = 1; tilt = lean = 0; }
        s = Math.abs(vx) + Math.abs(vy) + Math.abs(px - tx) + Math.abs(py - ty) + Math.abs(tiltV) + Math.abs(leanV);
        px = Math.max(.7f, Math.min(1.4f, px)); py = Math.max(.7f, Math.min(1.4f, py));
        // at rest over other apps: a slow breath every few seconds, and otherwise nothing at all
        float go = 1;
        boolean busy = state != 0 || off > .01f || s > .02f || touched || now - awake < 6000;
        if (calmly && !busy) {
            float t = (now - stirred) / 2600f;
            if (t >= 1) { go = 0; } else go = (float) Math.sin(Math.PI * Math.max(0, t));
        } else if (calmly) stirred = now - 2600;
        time += dt * (state == 6 ? .25f : go);
        spin += dt * go * (state == 6 ? .004f : state == 2 ? .10f : state == 4 ? .05f : .022f);
        breathing = calmly && !busy && now - stirred < 2600;
        if (breathing) { float b = (float) Math.sin(Math.PI * (now - stirred) / 2600f); breath = 1 + .035f * b * b; } else breath = 1;
        return busy || breathing;
    }
    private boolean breathing;
    private float breath = 1;
    private boolean moving() { return !still && !weak && !App.get().calm() && isShown() && ValueAnimator.areAnimatorsEnabled() && !getContext().getSystemService(PowerManager.class).isPowerSaveMode(); }

    @Override protected void onDraw(Canvas g) {
        boolean moves = moving(), busy = step();
        float w = getWidth(), h = getHeight(), ball = Math.min(w, h) / 2 * .665f * breath, x = w / 2, y = h / 2;
        if (ball <= 0) return;
        if (gpu != null && g.isHardwareAccelerated()) { Gpu.set(gpu, this, x, y, ball); paint.setShader(gpu); paint.setAlpha(255); paint.setStyle(Paint.Style.FILL); g.drawRect(0, 0, w, h, paint); }
        else paint(g, x, y, ball);
        if (on[6] > .05f) {                                                               // muted
            if (off == null) { off = getContext().getDrawable(R.drawable.ic_mic_off); if (off != null) off.setTint(0xffffffff); }
            int s = Math.round(ball * .52f);
            if (off != null) { off.setAlpha((int) (235 * on[6])); off.setBounds((int) x - s, (int) y - s, (int) x + s, (int) y + s); off.draw(g); }
        }
        if (!moves) { removeCallbacks(again); return; }
        if (busy) { if (state == 0 && !touched && Math.abs(vx) + Math.abs(vy) < .05f) postInvalidateDelayed(33); else if (state == 6) postInvalidateDelayed(66); else postInvalidateDelayed(16); }
        else if (!calmly) postInvalidateDelayed(33);
        else { removeCallbacks(again); postDelayed(again, 6500); }
    }
    private final Runnable again = new Runnable() { @Override public void run() { stirred = SystemClock.uptimeMillis(); last = stirred; invalidate(); } };
    @Override protected void onDetachedFromWindow() { super.onDetachedFromWindow(); removeCallbacks(again); }
    @Override protected void onVisibilityChanged(View v, int visibility) { super.onVisibilityChanged(v, visibility); if (visibility == VISIBLE) { last = 0; awake = SystemClock.uptimeMillis(); invalidate(); } }
    @Override public void onWindowFocusChanged(boolean has) { super.onWindowFocusChanged(has); if (has) { last = 0; invalidate(); } }

    // ---------------------------------------------------------------- drawn by the graphics chip
    @SuppressLint("NewApi")
    private static final class Gpu {
        static RuntimeShader make(Context c) {
            if (program == null) try (java.io.InputStream in = c.getAssets().open("orb.agsl")) { byte[] b = new byte[20000]; int at = 0; for (int k; (k = in.read(b, at, b.length - at)) > 0; ) at += k; program = new String(b, 0, at, java.nio.charset.StandardCharsets.UTF_8); } catch (java.io.IOException e) { throw new IllegalStateException(e); }
            return new RuntimeShader(program);
        }
        static void sky(RuntimeShader s, Bitmap n, Bitmap f) {
            BitmapShader a = new BitmapShader(n, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT), b = new BitmapShader(f, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT);
            a.setFilterMode(BitmapShader.FILTER_MODE_LINEAR); b.setFilterMode(BitmapShader.FILTER_MODE_LINEAR);
            s.setInputShader("near", a); s.setInputShader("far", b);
            s.setFloatUniform("nearSize", n.getWidth(), n.getHeight()); s.setFloatUniform("farSize", f.getWidth(), f.getHeight());
        }
        static void set(RuntimeShader s, OrbView o, float x, float y, float R) {
            float[] on = o.on;
            s.setFloatUniform("mid", x, y); s.setFloatUniform("R", R); s.setFloatUniform("t", o.time); s.setFloatUniform("spin", o.spin % 100);
            s.setFloatUniform("level", o.level); s.setFloatUniform("listen", on[1]); s.setFloatUniform("think", Math.min(1, on[2] + on[7] * .35f)); s.setFloatUniform("speak", on[3]); s.setFloatUniform("work", on[4]); s.setFloatUniform("mute", on[6]); s.setFloatUniform("night", o.nightly);
            s.setFloatUniform("tilt", -o.tilt, .12f + o.lean); s.setFloatUniform("pull", o.px, o.py);
            s.setFloatUniform("top", o.sky[0]); s.setFloatUniform("body", o.sky[1]); s.setFloatUniform("low", o.sky[2]); s.setFloatUniform("glow", o.sky[3]);
        }
    }

    // ---------------------------------------------------------------- painted, for older phones
    private static int color(float[] c, float a) { return ((int) (Math.max(0, Math.min(1, a)) * 255) << 24) | ((int) (c[0] * 255) << 16) | ((int) (c[1] * 255) << 8) | (int) (c[2] * 255); }
    private static final int[] PLAIN = {0xd9ffffff, 0x1fffffff, 0x73ffffff};
    private void paint(Canvas g, float x, float y, float R) {
        float voice = Math.max(on[1], on[3]) * level, m = on[6];
        Shader.TileMode c = Shader.TileMode.CLAMP;
        g.save();
        g.translate(x, y);
        g.scale(px, py);
        paint.setAlpha(255);
        paint.setStyle(Paint.Style.FILL);
        float glow = (.34f + .5f * voice + .12f * (on[2] + on[4])) * (1 - m * .7f);
        paint.setShader(new RadialGradient(0, R * .13f, R * 1.35f, new int[]{0x55000000, 0x46000000, 0}, new float[]{0, .68f, 1}, c)); g.drawCircle(0, R * .13f, R * 1.35f, paint);
        paint.setShader(new RadialGradient(0, 0, R * 1.48f, new int[]{color(sky[3], glow), color(sky[3], glow), color(sky[3], glow * .3f), color(sky[3], 0)}, new float[]{0, .67f, .82f, 1}, c)); g.drawCircle(0, 0, R * 1.48f, paint);
        if (on[1] > .1f && level > .06f) for (int i = 0; i < 2; i++) {
            float f = (time * .75f + i * .5f) % 1;
            paint.setShader(null); paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(R * .03f); paint.setColor(color(sky[3], (1 - f) * (1 - f) * on[1] * Math.min(1, level * 2) * .8f));
            g.drawCircle(0, 0, R * (1 + f * .36f), paint);
        }
        shape.rewind();
        for (int i = 0; i <= 60; i++) {
            double a = i * Math.PI / 30;
            float r = R * (1 + voice * (float) (.050 * Math.sin(a * 2 + time * 2.3) + .040 * Math.sin(a * 3 - time * 3.4) + .017 * Math.sin(a * 5 + time * 5.1)) + voice * .035f);
            if (i == 0) shape.moveTo((float) Math.cos(a) * r, (float) Math.sin(a) * r); else shape.lineTo((float) Math.cos(a) * r, (float) Math.sin(a) * r);
        }
        shape.close();
        paint.setStyle(Paint.Style.FILL);
        fill(g, new LinearGradient(0, -R, 0, R, new int[]{color(sky[0], 1), color(sky[1], 1), color(sky[2], 1)}, new float[]{0, .58f, 1}, c), 1);
        clouds(g, farSky, farThin, 2.5f, .55f, 1 - nightly * .45f, R);
        clouds(g, nearSky, nearThin, 3.0f, 1, 1 - nightly * .34f, R);
        if (on[3] > .02f) fill(g, new RadialGradient(0, R * .22f, R * (.7f + .3f * level), color(sky[2], on[3] * (.2f + .6f * level)), color(sky[2], 0), c), 1);
        fill(g, new RadialGradient(0, 0, R * 1.03f, new int[]{0, 0, color(sky[0], .34f), color(sky[0], .80f)}, new float[]{0, .60f, .88f, 1}, c), 1);
        fill(g, new RadialGradient(-R * .16f, -R * .36f, R * 1.36f, new int[]{0, 0, color(sky[2], .55f), 0xebffffff}, new float[]{0, .80f, .93f, 1}, c), 1 - m * .5f);      // light gathering at the bottom of the glass
        fill(g, new RadialGradient(-R * .36f, -R * .52f, R * .46f, new int[]{0xa8ffffff, 0x4dffffff, 0x00ffffff}, new float[]{0, .45f, 1}, c), 1);
        fill(g, new RadialGradient(-R * .62f, -R * .28f, R * .065f, 0xccffffff, 0x00ffffff, c), 1);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Math.max(1.5f, R * .035f));
        fill(g, new LinearGradient(-R * .5f, -R, R * .4f, R, PLAIN, new float[]{0, .5f, 1}, c), 1);
        float run = Math.max(on[2], on[4]);
        if (run > .02f) {                                                                 // the light that runs around the edge
            SweepGradient s = new SweepGradient(0, 0, new int[]{0x00ffffff, 0x00ffffff, on[4] > on[2] ? 0xffffdd9a : 0xffffffff, 0x00ffffff}, new float[]{0, .45f, .97f, 1});
            matrix.setRotate((float) Math.toDegrees(time * (on[2] * 3 + on[4] * 3.6f)) % 360);
            s.setLocalMatrix(matrix);
            paint.setStrokeWidth(R * .10f);
            paint.setStrokeCap(Paint.Cap.BUTT);
            g.scale(.95f, .95f);
            fill(g, s, run);
        }
        g.restore();
    }
    private void fill(Canvas g, Shader s, float a) { paint.setShader(s); paint.setAlpha((int) (255 * a)); g.drawPath(shape, paint); }
    private void clouds(Canvas g, Shader s, Bitmap b, float scale, float speed, float strength, float R) {
        float size = R * scale * 1.1f, x = (spin * speed * 1.4f + .33f + tilt) % 1, y = (.36f + .02f * (float) Math.sin(time * .5f) + lean * .1f + (on[4] > .1f ? time * .08f : 0)) % 1;
        matrix.setScale(size / b.getWidth(), size / b.getHeight());
        matrix.postTranslate(-x * size, -y * size);
        if (on[2] > .02f) matrix.postRotate((float) Math.toDegrees(time * .9f) * on[2]);
        s.setLocalMatrix(matrix);
        fill(g, s, Math.max(0, strength) * (1 - on[6] * .5f));
    }
}
