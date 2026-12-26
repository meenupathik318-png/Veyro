package in.veyro.core;

import java.util.ArrayDeque;

/**
 * Decides which sound goes out. Veyro must not hear its own voice from the speaker and answer itself, yet you should be able to speak over it; and silence
 * needn't be sent at all. It learns how loud the speaker comes back into the microphone, and lets sound through that is clearly louder than that.
 */
public final class Gate {
    public interface Out { void send(short[] frame); /** Nothing more for a while. */ void pause(); }
    public static final int FRAME = 640;                                                  // 40 ms at 16 kHz
    private static final int BEFORE = 9, LEARN = 18, AFTER = 45;
    private final ArrayDeque<short[]> before = new ArrayDeque<>();
    private final float[] ratios = new float[60];
    private int learnt, over, open, still = AFTER, heard;
    private boolean sending, told = true;
    private float floor = 160, echo, own;
    /** Someone is talking into the microphone right now. */
    public volatile boolean talking;
    /** You began to speak over Veyro. */
    public volatile boolean barged;

    /** usual: the echo learnt last time on this phone, 0 when it isn't known. */
    public Gate(float usual) { echo = usual > 0 ? usual : .5f; if (usual > 0) learnt = LEARN / 2; }
    /** You're already in the middle of a sentence: everything goes out from here. */
    public void midway() { sending = true; told = false; still = 0; }
    /** The mic hears this much of what the speaker plays. */
    public float echo() { return learnt >= LEARN ? echo : 0; }

    public static float loud(short[] f) { double s = 0; for (short x : f) s += (double) x * x; return (float) Math.sqrt(s / Math.max(1, f.length)); }

    /** One frame. played: the loudest the speaker was over the last third of a second, 0 when it's quiet. */
    public void take(short[] f, float played, Out out) {
        float loud = loud(f);
        if (played > 60) {
            own = Math.max(own * .8f, played);
            float r = loud / own, bound = Math.max(Math.max(300, floor * 2.5f), echo * own * 1.9f);
            boolean above = loud > bound && learnt >= LEARN;
            over = above ? Math.min(6, over + 1) : Math.max(0, over - 1);
            if (open == 0 && over >= 3) { open = 22; barged = true; flush(out); }
            if (open > 0) {
                if (loud > bound * .6f) open = 22; else open--;
                talking = loud > bound * .6f;
                out.send(f);
                sending = true; told = false;
                return;
            }
            talking = false;
            learn(r);
            keep(f);
            if (sending || !told) { sending = false; told = true; out.pause(); }
            return;
        }
        own *= .5f; over = 0;
        if (open > 0) open = 0;
        boolean active = loud > Math.max(110, floor * 2.1f);
        floor += (loud - floor) * (loud < floor ? .25f : active ? .004f : .03f);
        floor = Math.max(12, Math.min(floor, 2500));
        heard = active ? Math.min(5, heard + 1) : Math.max(0, heard - 1);
        talking = heard >= 2 && active;
        if (active) still = 0; else still++;
        if (still < AFTER) {
            if (!sending) { sending = true; flush(out); }
            told = false;
            out.send(f);
        } else {
            keep(f);
            if (sending || !told) { sending = false; told = true; out.pause(); }
        }
    }
    private void keep(short[] f) { before.add(f); if (before.size() > BEFORE) before.poll(); }
    private void flush(Out out) { while (!before.isEmpty()) out.send(before.poll()); }

    /** The echo is nearly always below this share of what's played. */
    private void learn(float r) {
        ratios[learnt % ratios.length] = r;
        learnt++;
        if (learnt < LEARN || learnt % 6 != 0) return;
        int n = Math.min(learnt, ratios.length);
        float[] s = java.util.Arrays.copyOf(ratios, n);
        java.util.Arrays.sort(s);
        float high = s[(int) (n * .93f)] * 1.08f;
        echo = high < echo ? echo + (high - echo) * .5f : high;
        echo = Math.max(.01f, Math.min(3, echo));
    }
}
