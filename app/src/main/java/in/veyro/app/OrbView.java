package in.veyro.app;

import android.animation.ValueAnimator;
import android.app.ActivityManager;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.SweepGradient;
import android.graphics.drawable.Drawable;
import android.os.PowerManager;
import android.os.SystemClock;
import android.view.View;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Veyro itself: a ball of air with real clouds drifting through it, in the light of this hour. The clouds are a short film that was rendered once, with depth and
 * shadows (assets/orb.film), and is tinted, bent and blended here, so it looks the same on every phone and costs next to nothing. It ripples with your voice, swirls
 * while it thinks, glows while it speaks, and gives way under your finger.
 */
final class OrbView extends View {
    private static final String[] NAMES = {"idle", "listening", "thinking", "speaking", "executing", "error", "muted", "connecting"};
    /** Top, middle, horizon and glow of the sky, light and shade of the clouds, for each mood. Idle has its own for every part of the day. */
    private static final int[][] SKY = {null, {0x0a4fd0, 0x29a5ff, 0xe4f8ff, 0x9fe0ff, 0xffffff, 0x7fb4ee}, {0x2a1f86, 0x7a5be8, 0xffb7dd, 0xc9a8ff, 0xffeefc, 0x8a78dd}, {0x06607a, 0x27b9ae, 0xfff1bd, 0x9ff0e0, 0xfffdf2, 0x6fc4bf}, {0x16309c, 0x4a78fa, 0xffd9a0, 0xffd28a, 0xfff7e8, 0x8b9fe8},
            {0x5a1a3c, 0xe2603f, 0xffd18e, 0xffab8f, 0xffefe6, 0xb5688a}, {0x2c3340, 0x5a6474, 0xa4aebc, 0x8d97a6, 0xdfe4ea, 0x7b8595}, {0x1258c9, 0x3d9df5, 0xc9ecff, 0x8fd0ff, 0xffffff, 0x86a9dc}},
            HOURS = {{0x060b28, 0x1b3a86, 0x6f97de, 0x7fa8ff, 0xcfdcff, 0x41598f}, {0x24306e, 0x8f7fc4, 0xffdcae, 0xffd9b0, 0xfff0dc, 0x6470b0}, {0x1258c9, 0x3d9df5, 0xc9ecff, 0x8fd0ff, 0xffffff, 0x86a9dc}, {0x2b2473, 0x9a63cc, 0xffb98c, 0xe6a8ff, 0xffe3cf, 0x8c6bb8}};
    /** How many pictures of the film go by in a second, for each mood. */
    private static final float[] PACE = {1.9f, 3.2f, 9, 3.6f, 8, 1, .4f, 5};
    /** The clouds drift this far from one picture to the next, in radii. Moving each picture along by its share keeps it smooth. */
    private static final float DRIFT = 6 / 1.85f / 48;

    /** The film. Pictures are unpacked just before they're needed, and only a handful are kept. Main thread, except for the unpacking. */
    private static final class Film {
        static byte[] data; static int count; static int[] at;
        private static final java.util.concurrent.ExecutorService hand = java.util.concurrent.Executors.newSingleThreadExecutor(r -> { Thread t = new Thread(() -> { android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND); r.run(); }, "film"); t.setDaemon(true); return t; });
        private static final Map<Integer, Bitmap> kept = new LinkedHashMap<Integer, Bitmap>(16, .75f, true) { @Override protected boolean removeEldestEntry(Map.Entry<Integer, Bitmap> e) { return size() > 6; } };
        private static final java.util.Set<Integer> asked = new java.util.HashSet<>();
        static void load(Context c) {
            if (data != null) return;
            try (java.io.InputStream in = c.getAssets().open("orb.film")) {
                java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream(1 << 19);
                byte[] b = new byte[1 << 15];
                for (int n; (n = in.read(b)) > 0; ) o.write(b, 0, n);
                java.nio.ByteBuffer d = java.nio.ByteBuffer.wrap(data = o.toByteArray());
                at = new int[(count = d.getInt()) + 1];
                for (int i = 0; i <= count; i++) at[i] = d.getInt();
            } catch (java.io.IOException e) { throw new IllegalStateException(e); }
        }
        private static Bitmap unpack(int i, boolean small) {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inScaled = false;
            if (small) o.inSampleSize = 2;
            return BitmapFactory.decodeByteArray(data, at[i], at[i + 1] - at[i], o);
        }
        /** Null while it's still being unpacked. must: wait for it. */
        static Bitmap get(final int n, final boolean small, boolean must, final View tell) {
            final int i = (n % count + count) % count, key = small ? ~i : i;
            Bitmap b = kept.get(key);
            if (b != null || (asked.contains(key) && !must)) return b;
            if (must) { b = unpack(i, small); if (b != null) kept.put(key, b); return b; }
            asked.add(key);
            hand.execute(() -> { final Bitmap x = unpack(i, small); if (x != null) x.prepareToDraw(); App.MAIN.post(() -> { asked.remove(key); if (x != null) kept.put(key, x); if (tell.isAttachedToWindow()) tell.invalidate(); }); });
            return null;
        }
    }

    /** Doesn't move at all: a picture. */
    boolean still;
    /** Floats over other apps, so it only stirs now and then while nothing happens. */
    boolean calmly;
    private final boolean weak;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG), sum = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Path shape = new Path();
    private final Matrix matrix = new Matrix();
    private static final int GRID = 14;
    private final float[] net = new float[(GRID + 1) * (GRID + 1) * 2];
    private Drawable off;
    private int state;
    private final float[][] sky = new float[6][3];
    private final float[] on = new float[NAMES.length];                                    // how much of each mood shows right now
    private boolean painted, touched;
    private float nightly, level, want, pace = 2, reel = (System.currentTimeMillis() / 500) % 48, time = (System.currentTimeMillis() % 60_000) / 1000f;
    private float px = 1, py = 1, vx, vy, tx = 1, ty = 1, tilt, tiltV, lean, leanV, dragX, dragY;
    private long last, awake, stirred;

    OrbView(Context c) {
        super(c);
        weak = c.getSystemService(ActivityManager.class).isLowRamDevice();
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        Film.load(c);
        sum.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.ADD));
        awake = SystemClock.uptimeMillis();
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
        reel = o.reel; time = o.time; state = o.state; level = o.level; nightly = o.nightly; pace = o.pace; px = o.px; py = o.py; vx = o.vx; vy = o.vy; painted = o.painted;
        for (int i = 0; i < sky.length; i++) sky[i] = o.sky[i].clone();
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
        int[] colours = state == 0 ? HOURS[h] : SKY[state];
        float off = 0;
        for (int i = 0; i < sky.length; i++) { float b = sky[i][0] + sky[i][1] + sky[i][2]; toward(sky[i], colours[i], k); off += Math.abs(sky[i][0] + sky[i][1] + sky[i][2] - b); }
        for (int i = 0; i < on.length; i++) { float t = i == state ? 1 : 0; off += Math.abs(t - on[i]); on[i] += (t - on[i]) * k; if (Math.abs(t - on[i]) < .004f) on[i] = t; }
        nightly += ((state == 0 && h == 0 ? 1 : 0) - nightly) * k;
        painted = true;
        level += (want - level) * (1 - (float) Math.exp(-dt * (want > level ? 26 : 9)));
        // springs
        float s;
        if (moves) for (int i = 0; i < 2; i++) {
            float d = dt / 2;
            vx += (-420 * (px - tx) - 15 * vx) * d; px += vx * d; vy += (-420 * (py - ty) - 15 * vy) * d; py += vy * d;
            tiltV += (-160 * (tilt - dragX * .10f) - 14 * tiltV) * d; tilt += tiltV * d; leanV += (-160 * (lean - dragY * .10f) - 14 * leanV) * d; lean += leanV * d;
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
        if (!moves) go = 0;
        time += dt * (state == 6 ? .25f : go);
        pace += (PACE[state] + (state == 1 || state == 3 ? 5 * level : 0) - pace) * (1 - (float) Math.exp(-dt * 3));
        reel = (reel + dt * go * pace) % Film.count;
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
        paint(g, x, y, ball);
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

    // ---------------------------------------------------------------- the picture
    private static int color(float[] c, float a) { return (int) (255 * Math.max(0, Math.min(1, a))) << 24 | (int) (255 * c[0]) << 16 | (int) (255 * c[1]) << 8 | (int) (255 * c[2]); }
    private static float[] mix(float[] a, float[] b, float t) { return new float[]{a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t, a[2] + (b[2] - a[2]) * t}; }
    private static float smooth(float a, float b, float x) { x = Math.max(0, Math.min(1, (x - a) / (b - a))); return x * x * (3 - 2 * x); }
    private static final float[] DOWN = {0, .14f, .28f, .42f, .55f, .68f, .84f, 1}, EDGE = {0, .70f, .82f, .90f, .95f, .985f, 1}, OUT = {0, .665f, .72f, .78f, .86f, .93f, 1};

    /** How far the skin of the ball is out in this direction, with a voice behind it. */
    private float rim(double a, float v) { return 1 + v * (float) (.050 * Math.sin(a * 2 + time * 2.3) + .036 * Math.sin(a * 3 - time * 3.4) + .016 * Math.sin(a * 5 + time * 5.1)) + v * .03f; }

    private void paint(Canvas g, float x, float y, float R) {
        Shader.TileMode c = Shader.TileMode.CLAMP;
        float voice = Math.max(on[1], on[3]) * level, m = on[6];
        paint.setColorFilter(null);
        g.save();
        g.translate(x, y);
        // light around it
        float halo = (.26f + .5f * voice + .12f * (on[2] + on[4])) * (1 - m * .7f);
        int[] air = new int[OUT.length];
        for (int i = 0; i < air.length; i++) air[i] = color(sky[3], OUT[i] < .66f ? halo : halo * (float) Math.exp(-(OUT[i] / .665f - 1) * 6.5f) * (1 - smooth(.86f, 1, OUT[i])));
        paint.setStyle(Paint.Style.FILL);
        paint.setAlpha(255);
        paint.setShader(new RadialGradient(0, 0, R / .665f, air, OUT, c));
        g.drawCircle(0, 0, R / .665f, paint);
        paint.setShader(null);
        if (on[1] * level > .04f) {                                                       // rings that leave it while it hears you
            paint.setStyle(Paint.Style.STROKE);
            for (int i = 0; i < 2; i++) { float f = (time * .75f + i * .5f) % 1, s = (1 - f) * (1 - f) * on[1] * smooth(.04f, .5f, level); paint.setStrokeWidth(R * .03f * (1 - f)); paint.setColor(color(sky[3], .55f * s)); g.drawCircle(0, 0, R * (1.02f + f * .42f), paint); }
            paint.setStyle(Paint.Style.FILL);
        }
        g.scale(px, py);
        // the ball
        boolean bent = voice > .015f, swirl = on[2] > .02f;
        shape.rewind();
        if (!bent) shape.addCircle(0, 0, R, Path.Direction.CW);
        else {
            for (int i = 0; i <= 72; i++) { double a = i * Math.PI / 36; float r = R * rim(a, voice); if (i == 0) shape.moveTo((float) Math.cos(a) * r, (float) Math.sin(a) * r); else shape.lineTo((float) Math.cos(a) * r, (float) Math.sin(a) * r); }
            shape.close();
        }
        int[] blue = new int[DOWN.length];
        for (int i = 0; i < blue.length; i++) { float up = 1 - DOWN[i]; blue[i] = color(mix(mix(sky[2], sky[1], smooth(0, .46f, up)), sky[0], smooth(.42f, 1.02f, up)), 1); }
        fill(g, new LinearGradient(0, -R, 0, R, blue, DOWN, c), 1);
        if (nightly > .05f) { paint.setShader(null); for (int i = 0; i < STARS.length; i += 3) { paint.setColor(0xffffffff); paint.setAlpha((int) (nightly * 255 * STARS[i + 2] * (.6f + .4f * Math.sin(time * 1.7f + i)))); g.drawCircle(STARS[i] * R, STARS[i + 1] * R, R * .011f + .4f, paint); } }
        // the clouds, two pictures of the film added up by their share, so nothing flickers between them
        boolean small = weak || R < 150;
        int n = (int) reel;
        Bitmap a = Film.get(n, small, false, this), b = Film.get(n + 1, small, false, this);
        if (a == null && b == null && shown == null) a = Film.get(n, small, true, this);
        if (moving()) Film.get(n + 2, small, false, this);
        float f = reel - n;
        if (a == null) { a = b != null ? b : shown; f = 0; if (a == b) b = null; }
        if (b == null) f = 0;
        shown = a;
        if (a != null) {
            int layer = g.saveLayer(-R * 1.2f, -R * 1.2f, R * 1.2f, R * 1.2f, null);
            clouds(g, a, 1 - f, -DRIFT * f * R, R, voice, bent || swirl);
            if (f > .004f) clouds(g, b, f, DRIFT * (1 - f) * R, R, voice, bent || swirl);
            g.restoreToCount(layer);
        }
        if (on[3] > .02f) fill(g, new RadialGradient(0, R * .30f, R * (.75f + .35f * level), color(sky[2], on[3] * (.10f + .60f * level)), color(sky[2], 0), c), 1);      // a light inside, as loud as its voice
        // the air gets thicker toward the edge, the sun comes from the upper left
        float[] rim = mix(sky[1], sky[3], .65f);
        int[] edge = new int[EDGE.length];
        for (int i = 0; i < edge.length; i++) { float z = 1 - (float) Math.sqrt(1 - EDGE[i] * EDGE[i]); edge[i] = color(rim, (float) Math.pow(z, 3.2) * .66f); }
        fill(g, new RadialGradient(0, 0, R * (1 + voice * .05f), edge, EDGE, c), 1);
        fill(g, new LinearGradient(-R * .30f, -R * .40f, R * .62f, R * .92f, new int[]{0x00000000, 0x12000618, 0x52000618}, new float[]{0, .5f, 1}, c), 1);
        fill(g, new RadialGradient(-R * .50f, -R * .56f, R * .62f, 0x30ffffff, 0x00ffffff, c), 1);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Math.max(1.2f, R * .014f));
        fill(g, new LinearGradient(-R * .6f, -R, R * .5f, R, new int[]{0x90ffffff, 0x14ffffff, color(sky[2], .30f)}, new float[]{0, .5f, 1}, c), 1);
        float run = Math.max(on[2] * .8f, on[4]);
        if (run > .02f) {                                                                 // the light that runs around the edge
            SweepGradient s = new SweepGradient(0, 0, new int[]{0x00ffffff, 0x00ffffff, on[4] > on[2] ? 0xffffdd9a : 0xfff4e8ff, 0x00ffffff}, new float[]{0, .45f, .97f, 1});
            matrix.setRotate((float) Math.toDegrees(time * (on[2] * 3 + on[4] * 3.6f)) % 360);
            s.setLocalMatrix(matrix);
            paint.setStrokeWidth(R * .055f);
            paint.setShader(s);
            paint.setAlpha((int) (255 * run));
            g.drawCircle(0, 0, R * .985f, paint);
        }
        paint.setShader(null);
        paint.setStyle(Paint.Style.FILL);
        g.restore();
    }
    private Bitmap shown;
    private static final float[] STARS = {-.35f, -.62f, .9f, .12f, -.80f, .7f, .38f, -.55f, .8f, -.08f, -.45f, .5f, .60f, -.30f, .6f, -.62f, -.34f, .7f, .22f, -.28f, .45f, -.22f, -.86f, .5f};
    private void fill(Canvas g, Shader s, float a) { paint.setShader(s); paint.setAlpha((int) (255 * a)); g.drawPath(shape, paint); }

    /** One picture of the film in today's colours: its red is light on the clouds, its green how much cloud there is. */
    private void clouds(Canvas g, Bitmap b, float share, float dx, float R, float voice, boolean bend) {
        float[] l = sky[4], s = sky[5];
        float most = share * (1 - on[6] * .25f);
        sum.setColorFilter(new ColorMatrixColorFilter(new float[]{l[0] - s[0], 0, 0, 0, s[0] * 255, l[1] - s[1], 0, 0, 0, s[1] * 255, l[2] - s[2], 0, 0, 0, s[2] * 255, 0, most, 0, 0, 0}));
        dx += tilt * R;
        float dy = lean * R;
        if (!bend) { matrix.setScale(2 * R / b.getWidth(), 2 * R / b.getHeight()); matrix.postTranslate(dx - R, dy - R); g.drawBitmap(b, matrix, sum); return; }
        float turn = on[2] * 1.15f * (float) Math.sin(time * .9f);
        for (int j = 0, k = 0; j <= GRID; j++) for (int i = 0; i <= GRID; i++) {
            float u = 2f * i / GRID - 1, v = 2f * j / GRID - 1, r = (float) Math.sqrt(u * u + v * v);
            double a = Math.atan2(v, u);
            float out = r * (1 + (rim(a, voice) - 1) * Math.min(1, r));
            a += turn * Math.max(0, 1 - r * r);
            net[k++] = (float) Math.cos(a) * out * R + dx;
            net[k++] = (float) Math.sin(a) * out * R + dy;
        }
        g.drawBitmapMesh(b, GRID, GRID, net, 0, null, 0, sum);
    }
}
