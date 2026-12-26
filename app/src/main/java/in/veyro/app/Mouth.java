package in.veyro.app;

import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.os.Build;
import java.util.ArrayDeque;
import java.util.concurrent.LinkedBlockingDeque;

/** The live voice: plays 24 kHz sound as it arrives, can be cut off in the middle of a word, and knows how loud it is at this moment. */
final class Mouth extends Thread {
    private static final int RATE = 24000, PIECE = 480;                                   // 20 ms
    private final LinkedBlockingDeque<short[]> queue = new LinkedBlockingDeque<>();
    private final ArrayDeque<float[]> played = new ArrayDeque<>();                        // {ends at frame, loudness}
    private final AudioTrack track;
    private volatile boolean on = true;
    private volatile int turn;
    private long written, last, seen, moved;                                              // frames written, the last one you can hear, and where it was when somebody last asked
    private final java.util.concurrent.atomic.AtomicInteger waiting = new java.util.concurrent.atomic.AtomicInteger();      // pieces with sound in them, not written yet
    private volatile float gain = 1, quiet = 1;

    Mouth() {
        super("mouth");
        int least = AudioTrack.getMinBufferSize(RATE, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT);
        track = new AudioTrack.Builder().setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                .setAudioFormat(new AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(RATE).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build()).setTransferMode(AudioTrack.MODE_STREAM).setBufferSizeInBytes(Math.max(least, RATE / 5 * 2)).build();
        if (Build.VERSION.SDK_INT >= 31) track.setStartThresholdInFrames(PIECE * 3);       // short answers start at once too
        track.play();
        volume();
        setDaemon(true);
        start();
    }
    int session() { return track.getAudioSessionId(); }

    /** How much of it really comes out, at the volume set on the phone. */
    void volume() {
        AudioManager a = App.get().getSystemService(AudioManager.class);
        int now = a.getStreamVolume(AudioManager.STREAM_MUSIC), most = Math.max(1, a.getStreamMaxVolume(AudioManager.STREAM_MUSIC));
        float g = (float) Math.pow(now / (float) most, 2);
        if (Build.VERSION.SDK_INT >= 28) try { float db = a.getStreamVolumeDb(AudioManager.STREAM_MUSIC, now, android.media.AudioDeviceInfo.TYPE_BUILTIN_SPEAKER); if (!Float.isNaN(db) && db <= 0) g = (float) Math.pow(10, db / 20); } catch (RuntimeException ignored) { }
        gain = Math.max(.003f, g);
    }
    void play(byte[] pcm) {
        short[] s = new short[pcm.length / 2];
        for (int i = 0; i < s.length; i++) s[i] = (short) ((pcm[i * 2] & 255) | pcm[i * 2 + 1] << 8);
        put(s);
    }
    private void put(short[] s) { for (int i = 0; i < s.length; i += PIECE) { short[] p = java.util.Arrays.copyOfRange(s, i, Math.min(s.length, i + PIECE)); if (in.veyro.core.Gate.loud(p) > 12) waiting.incrementAndGet(); queue.add(p); } }
    /** The end of a sentence: a little silence pushes the last bit out, because Android starts and finishes in whole buffers. */
    void done() { put(new short[RATE / 4]); }
    /** Silence at once, whatever was still to come. */
    void cut() {
        synchronized (track) { turn++; queue.clear(); waiting.set(0); if (!on) return; track.pause(); track.flush(); written = last = seen = 0; synchronized (played) { played.clear(); } track.play(); }
        duck(false);
    }
    /** Steps back while you talk over it, until it's clear that you mean it. */
    void duck(boolean down) { float q = down ? .25f : 1; if (q != quiet && on) { quiet = q; track.setVolume(q); } }

    private long head() { return track.getPlaybackHeadPosition() & 0xffffffffL; }
    boolean busy() {
        if (waiting.get() > 0) return true;
        synchronized (track) {
            if (!on) return false;
            long h = head(), t = android.os.SystemClock.uptimeMillis();
            if (h != seen) { seen = h; moved = t; }
            return h + PIECE < last && t - moved < 600;                                    // stuck for that long means nothing more is coming out
        }
    }

    /** The loudest it was during the last third of a second, as it leaves the speaker. 0 when silent. */
    float loud() { return around(RATE * 38 / 100, RATE / 12) * gain * quiet; }
    /** For the orb: 0 to 1, right now. */
    float level() { return Math.min(1, around(RATE / 25, RATE / 25) / 7000); }
    private float around(int back, int ahead) {
        long h;
        synchronized (track) { if (!on) return 0; h = head(); }
        float top = 0;
        synchronized (played) {
            while (!played.isEmpty() && played.peekFirst()[0] < h - RATE) played.pollFirst();
            for (float[] p : played) if (p[0] > h - back && p[0] - PIECE < h + ahead) top = Math.max(top, p[1]);
        }
        return top;
    }

    @Override public void run() {
        android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_AUDIO);
        try {
            while (on) {
                short[] s = queue.poll(500, java.util.concurrent.TimeUnit.MILLISECONDS);
                if (s == null) continue;
                int t = turn;
                float loud = in.veyro.core.Gate.loud(s);
                synchronized (track) { if (t != turn) continue; if (loud > 12) { last = written + s.length; if (waiting.get() > 0) waiting.decrementAndGet(); moved = android.os.SystemClock.uptimeMillis(); } }
                synchronized (played) { played.add(new float[]{written + s.length, loud}); }
                for (int at = 0; at < s.length && on && t == turn; ) {
                    int n;
                    synchronized (track) { if (t != turn || !on) break; n = track.write(s, at, s.length - at, AudioTrack.WRITE_NON_BLOCKING); if (n > 0) { written += n; at += n; } }
                    if (n < 0) return;
                    if (at < s.length) sleep(8);
                }
            }
        } catch (InterruptedException ignored) { } finally { synchronized (track) { on = false; try { track.pause(); track.flush(); } catch (IllegalStateException ignored) { } track.release(); } }
    }
    void close() { on = false; interrupt(); }

    /** A short soft sound: rising when it starts to listen, falling when it stops. */
    void chime(boolean up) {
        int n = RATE * 17 / 100;
        short[] s = new short[n];
        double at = 0;
        for (int i = 0; i < n; i++) {
            double t = i / (double) n, f = up ? 520 + 360 * t : 760 - 330 * t;
            at += 2 * Math.PI * f / RATE;
            s[i] = (short) (3000 * Math.sin(Math.PI * Math.pow(t, .55)) * (Math.sin(at) + .28 * Math.sin(2 * at)));
        }
        put(s);
        done();
    }
}
