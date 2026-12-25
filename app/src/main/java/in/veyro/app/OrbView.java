package in.veyro.app;

import android.animation.ValueAnimator;
import android.app.ActivityManager;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.os.PowerManager;
import android.os.SystemClock;
import android.view.View;

/** The round window onto the sky, the same picture as on the PC. It redraws slowly when idle and not at all on weak phones or in battery saver. */
final class OrbView extends View {
    private static final int[][] SKY = {{0xff0f3f8f, 0xff3c86dc, 0xffa9d8ff}, {0xff0a63c9, 0xff38a7ff, 0xffd2f1ff}, {0xff1d1a5e, 0xff5d4bc4, 0xffe2a3d8}, {0xff0b5e74, 0xff33b3a6, 0xfff4e9b8},
            {0xff14308c, 0xff3f6df0, 0xffb9ccff}, {0xff5a1f45, 0xffe0603f, 0xffffd08a}};
    private static final String[] NAMES = {"idle", "listening", "thinking", "speaking", "executing", "error"};
    private static Bitmap near, far;
    boolean still;
    /** On the open sky the glow is light, not blue on blue. */
    boolean bright;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG), cloud = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Matrix matrix = new Matrix();
    private final boolean weak;
    private int state;
    private int[] from = SKY[0].clone(), now = SKY[0].clone();
    private long changed, start = SystemClock.uptimeMillis();
    private float level, shown, fall;
    private Shader halo, sky, edge, pool, shine, rim, nearShader, farShader;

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
        nearShader = new BitmapShader(near, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT);
        farShader = new BitmapShader(far, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT);
    }

    void setPalette(String name) {
        int i = java.util.Arrays.asList(NAMES).indexOf(name);
        if (i < 0 || i == state) return;
        state = i;
        from = now.clone();
        changed = SystemClock.uptimeMillis();
        invalidate();
    }
    /** How loud you're speaking, 0 to 1. */
    void setLevel(float v) { level = Math.max(0, Math.min(1, v)); if (state == 1) invalidate(); }

    @Override protected void onSizeChanged(int w, int h, int ow, int oh) { build(); }

    private static int alpha(int color, float a) { return (color & 0xffffff) | ((int) Math.max(0, Math.min(255, a)) << 24); }
    private static int mix(int a, int b, float t) {
        return Color.rgb((int) (Color.red(a) + (Color.red(b) - Color.red(a)) * t), (int) (Color.green(a) + (Color.green(b) - Color.green(a)) * t), (int) (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t));
    }

    private void build() {
        float R = Math.min(getWidth(), getHeight()) / 2f, cx = getWidth() / 2f, cy = getHeight() / 2f, r = R * 0.74f;
        if (R <= 0) return;
        int top = now[0], mid = now[1], low = now[2];
        Shader.TileMode c = Shader.TileMode.CLAMP;
        int around = bright ? mix(mid, 0xffffffff, .62f) : mid;
        halo = new RadialGradient(cx, cy, R, new int[]{alpha(around, bright ? 120 : 100), alpha(around, bright ? 120 : 100), alpha(around, bright ? 40 : 34), alpha(around, 0)}, new float[]{0, .68f, .84f, 1}, c);
        sky = new LinearGradient(0, cy - r, 0, cy + r, now, new float[]{0, .55f, 1}, c);
        edge = new RadialGradient(cx, cy, r * 1.06f, new int[]{0, 0, alpha(top, 110), alpha(top, 215)}, new float[]{0, .7f, .93f, 1}, c);
        pool = new RadialGradient(cx, cy + r * .95f, r * .95f, alpha(low, 150), alpha(low, 0), c);
        shine = new RadialGradient(cx - r * .3f, cy - r * .52f, r * .52f, 0x69ffffff, 0x00ffffff, c);
        rim = new LinearGradient(0, cy - r, 0, cy + r, new int[]{0x82ffffff, 0x14ffffff, 0x50ffffff}, new float[]{0, .45f, 1}, c);
    }

    @Override protected void onDraw(Canvas g) {
        long t0 = SystemClock.uptimeMillis();
        float mix = Math.min(1, (t0 - changed) / 380f);
        boolean blending = !java.util.Arrays.equals(now, SKY[state]);
        if (blending) { for (int i = 0; i < 3; i++) now[i] = mix >= 1 ? SKY[state][i] : mix(from[i], SKY[state][i], mix); build(); }
        if (sky == null) return;
        shown += (level - shown) * .35f;
        fall += ((state == 4 ? 1 : 0) - fall) * .12f;
        float R = Math.min(getWidth(), getHeight()) / 2f, cx = getWidth() / 2f, cy = getHeight() / 2f, t = (t0 - start) / 1000f;
        float breathe = state == 3 ? .015f * (float) Math.sin(t * 7) : 0, r = R * (.70f + .045f * (state == 1 ? shown : 0) + breathe);
        paint.setStyle(Paint.Style.FILL);
        circle(g, halo, cx, cy, R);
        circle(g, sky, cx, cy, r);
        clouds(g, farShader, far, 2.9f, .030f * (state == 2 ? 3 : 1), 158, t, R, cx, cy, r);
        clouds(g, nearShader, near, 3.6f, .062f * (state == 2 ? 3 : 1), 245, t, R, cx, cy, r);
        circle(g, edge, cx, cy, r);
        circle(g, pool, cx, cy, r);
        circle(g, shine, cx, cy, r);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Math.max(1.5f, R * .013f));
        circle(g, rim, cx, cy, r - paint.getStrokeWidth() / 2);
        if (blending) postInvalidateOnAnimation();
        else if (moving()) postInvalidateDelayed(state == 0 ? 80 : 33);                       // idle clouds are slow: 12 frames a second is plenty
    }
    private boolean moving() { return !still && !weak && !App.get().calm() && isShown() && ValueAnimator.areAnimatorsEnabled() && !getContext().getSystemService(PowerManager.class).isPowerSaveMode(); }
    private void circle(Canvas g, Shader s, float x, float y, float r) { paint.setShader(s); g.drawCircle(x, y, r, paint); }
    private void clouds(Canvas g, Shader s, Bitmap b, float scale, float speed, int strength, float t, float R, float cx, float cy, float r) {
        float size = R * .74f * scale, x = (t * speed * (1 - .85f * fall)) % 1, y = (.3f + .02f * (float) Math.sin(t * .4f) + t * speed * 16 * fall) % 1;
        matrix.setScale(size / b.getWidth(), size / b.getHeight());
        matrix.postTranslate(cx - x * size, cy - y * size);
        s.setLocalMatrix(matrix);
        cloud.setShader(s);
        cloud.setAlpha(strength);
        g.drawCircle(cx, cy, r, cloud);
    }
    @Override protected void onVisibilityChanged(View v, int visibility) { super.onVisibilityChanged(v, visibility); if (visibility == VISIBLE) invalidate(); }
    @Override public void onWindowFocusChanged(boolean has) { super.onWindowFocusChanged(has); if (has) invalidate(); }
}
