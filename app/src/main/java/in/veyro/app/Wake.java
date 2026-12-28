package in.veyro.app;

import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;

/**
 * Listens for "Veyro", on this phone only. The sound goes through a small network and is forgotten; nothing is recorded, stored or sent.
 * Once the name is heard, what you say right after it is kept in memory as one request, so "Veyro, open WhatsApp and ..." works in one breath.
 */
final class Wake extends Thread {
    /** All on the main thread. */
    interface Ear {
        /** The name was said; sure: beyond doubt, otherwise it only sounded like it. */
        How woken(boolean sure);
        /** For LIVE: everything since just before the name, to begin with. More follows through Talk.early. */
        void live(short[] before);
        void level(float v);
        /** Only the name, then quiet. */
        void nothingMore();
        void request(byte[] wav);
        /** Android gives us silence instead of the microphone. */
        void blocked();
        /** It stopped by itself: another app took the microphone, or it broke. */
        default void over(Wake w) { }
    }
    /** What happens with the words after the name: nothing, they're kept as one request, or they go into a live conversation. */
    enum How { NO, KEEP, LIVE }
    /** Where the sound comes from: the microphone, or a recording in the tests. */
    interface Source { boolean read(short[] b); void close(); }

    static final int STEP = 1280, RATE = 16000;                                           // 80 ms
    private static Boolean loaded;
    private final Ear ear;
    private Source source;
    private volatile boolean on = true, running, end;
    /** For the tests: as if the microphone had been taken away. */
    volatile boolean gone;
    private volatile Request request;
    private final Object lock = new Object();
    private volatile boolean live;
    private final java.util.ArrayDeque<short[]> fresh = new java.util.ArrayDeque<>();
    /** Someone is teaching Veyro their voice, so the name means nothing for a moment. */
    static volatile boolean lesson;

    Wake(Ear e) { this(e, null); }
    Wake(Ear e, Source s) { super("wake word"); ear = e; source = s; }

    private static native boolean init(byte[] model);
    private static native void reset();
    /** 1280 samples in; how sure it is that the name was just said. Above 0 is more likely than not. */
    private static native float feed(short[] pcm);
    /** How sure it is that somebody is speaking right now, after the last feed. */
    private static native float speech();

    private static native void mark(float[] out);
    /** How much the last 0.6 seconds sound like the way you say it: 1 is the same. */
    private static native float like(float[] marks);

    static synchronized boolean available() {
        if (loaded == null) {
            loaded = false;
            try (InputStream in = App.get().getAssets().open("wake.bin")) {
                System.loadLibrary("wake");
                ByteArrayOutputStream o = new ByteArrayOutputStream();
                byte[] b = new byte[16384];
                for (int n; (n = in.read(b)) > 0; ) o.write(b, 0, n);
                loaded = init(o.toByteArray());
            } catch (IOException | UnsatisfiedLinkError e) { android.util.Log.w("Veyro", "No wake word on this phone", e); }
        }
        return loaded;
    }
    boolean running() { return running; }
    boolean taking() { return request != null; }
    void close() { on = false; interrupt(); }
    /** You tapped stop: that was the whole request. */
    void finish() { end = true; }

    /** Sure on average over 0.4 seconds. A stray sound rarely manages that. */
    static final class Judge {
        /** Beyond doubt. Anything less gets a second look before Veyro comes up. */
        static final float SURE = 2.2f;
        private final float need;
        private final float[] last = {-20, -20, -20, -20, -20}, own;
        private int at, quiet;
        boolean sure;
        Judge(float need, float[] own) { this.need = need; this.own = own; }
        boolean hears(float p) {
            last[at++ % last.length] = p;
            float s = 0;
            for (float x : last) s += x;
            s /= last.length;
            float same = own != null && s > -2 && quiet == 0 ? like(own) : -1;             // the way you say it counts for a lot
            boolean yes = quiet == 0 && (s > need || same > .66f);
            sure = s > SURE || same > .66f;
            if (yes) quiet = 25; else if (quiet > 0) quiet--;                             // then deaf for two seconds
            return yes;
        }
    }

    /** What's said after the name, until you stop talking. */
    static final class Request {
        private final ByteArrayOutputStream pcm = new ByteArrayOutputStream();
        private final float floor;
        private int steps, said, still;
        Request(short[] before, float floor) { this.floor = floor; add(before); }
        private void add(short[] b) { byte[] o = new byte[b.length * 2]; for (int i = 0; i < b.length; i++) { o[i * 2] = (byte) b[i]; o[i * 2 + 1] = (byte) (b[i] >> 8); } pcm.write(o, 0, o.length); }
        /** 0: go on, 1: that's all of it, -1: nothing came after the name. */
        int take(short[] b, float loud, float speech) {
            add(b);
            boolean talking = loud > Math.max(110, floor * 2.3f) && speech > .3f;
            if (++steps > 2) { if (talking) { said++; still = 0; } else still++; }        // the first two are the end of the name itself
            if (said < 3) return steps > 18 ? -1 : 0;
            int patience = said < 30 ? 13 : 21;                                           // a longer request has longer pauses in it
            return still >= patience || steps > 45_000 / 80 ? 1 : 0;
        }
        boolean any() { return said > 0; }
        short[] all() { byte[] b = pcm.toByteArray(); short[] o = new short[b.length / 2]; for (int i = 0; i < o.length; i++) o[i] = (short) ((b[i * 2] & 255) | b[i * 2 + 1] << 8); return o; }
        byte[] wav() { return Wake.wav(pcm.toByteArray()); }
    }
    static byte[] wav(byte[] pcm) {
        java.nio.ByteBuffer b = java.nio.ByteBuffer.allocate(44 + pcm.length).order(java.nio.ByteOrder.LITTLE_ENDIAN);
        b.put("RIFF".getBytes()).putInt(36 + pcm.length).put("WAVEfmt ".getBytes()).putInt(16).putShort((short) 1).putShort((short) 1).putInt(RATE).putInt(RATE * 2).putShort((short) 2).putShort((short) 16).put("data".getBytes()).putInt(pcm.length).put(pcm);
        return b.array();
    }
    // ---------------------------------------------------------------- your own voice
    static final int MARK = 768;
    private static float[] marks;
    private static boolean looked;
    private static java.io.File file() { return new java.io.File(App.get().getFilesDir(), "voice.bin"); }
    /** How easily it wakes: chosen in Settings. */
    private static float need() { int k = App.get().prefs.getInt("wake_ease", 1); return k == 0 ? Judge.SURE : k == 2 ? .2f : 1.2f; }
    /** How you say the name, if you taught it. Kept on this phone only. */
    static synchronized float[] marks() {
        if (!looked) {
            looked = true;
            java.io.File f = file();
            if (f.length() > 0) try (java.io.DataInputStream in = new java.io.DataInputStream(new java.io.BufferedInputStream(new java.io.FileInputStream(f)))) { float[] m = new float[(int) (f.length() / 4)]; for (int i = 0; i < m.length; i++) m[i] = in.readFloat(); marks = m; } catch (IOException e) { marks = null; }
        }
        return marks;
    }
    static synchronized void learnt(java.util.List<float[]> l) {
        looked = true;
        marks = null;
        if (l.isEmpty()) { file().delete(); return; }
        float[] all = new float[l.size() * 3 * MARK];
        for (int i = 0; i < l.size(); i++) System.arraycopy(l.get(i), 0, all, i * 3 * MARK, 3 * MARK);
        try (java.io.DataOutputStream o = new java.io.DataOutputStream(new java.io.BufferedOutputStream(new java.io.FileOutputStream(file())))) { for (float x : all) o.writeFloat(x); marks = all; } catch (IOException e) { android.util.Log.w("Veyro", "Couldn't keep the voice", e); }
    }
    /** One recording of you saying the name, as the network sees it. Null when there's no single clear word in it. */
    static synchronized float[] learn(short[] pcm) {
        if (!available()) return null;
        reset();
        java.util.Random r = new java.util.Random(3);
        short[] b = new short[STEP];
        for (int i = 0; i < 22; i++) { for (int k = 0; k < STEP; k++) b[k] = (short) (r.nextGaussian() * 6); feed(b); }        // it needs a second of quiet to start from
        int n = pcm.length / STEP, best = -1, talk = 0;
        float[][] m = new float[n][MARK];
        float[] p = new float[n];
        for (int i = 0; i < n; i++) { System.arraycopy(pcm, i * STEP, b, 0, STEP); p[i] = feed(b); mark(m[i]); if (speech() > .5f && loud(b) > 60) talk++; if (i > 2 && i < n - 1 && (best < 0 || p[i] > p[best])) best = i; }
        if (best < 1 || talk < 3 || talk > 17 || p[best] < -7) return null;
        float[] out = new float[3 * MARK];
        for (int k = -1; k <= 1; k++) System.arraycopy(m[best + k], 0, out, (k + 1) * MARK, MARK);
        return out;
    }
    /** The same recording, heard with these marks and this ease: for the lesson's last step, and the tests. */
    static synchronized int count(short[] pcm, float need, float[] own) {
        if (!available()) return -1;
        reset();
        Judge j = new Judge(need, own);
        int n = 0;
        short[] b = new short[STEP];
        for (int i = 0; i + STEP <= pcm.length; i += STEP) { System.arraycopy(pcm, i, b, 0, STEP); if (j.hears(feed(b))) n++; }
        return n;
    }
    static float loud(short[] b) { double s = 0; for (short x : b) s += (double) x * x; return (float) Math.sqrt(s / b.length); }

    /** For tests: how often the name is heard in a recording. */
    static synchronized int count(short[] pcm) {
        if (!available()) return -1;
        reset();
        Judge j = new Judge(Judge.SURE, null);
        int n = 0;
        short[] b = new short[STEP];
        for (int i = 0; i + STEP <= pcm.length; i += STEP) { System.arraycopy(pcm, i, b, 0, STEP); if (j.hears(feed(b))) n++; }
        return n;
    }

    /** kind: VOICE_RECOGNITION for plain sound, VOICE_COMMUNICATION to have the phone take out what its own speaker plays. */
    static final class Mic implements Source {
        final AudioRecord r;
        private android.media.audiofx.AcousticEchoCanceler echo;
        Mic(int kind, int buffer) {
            int size = Math.max(AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT), buffer * 2);
            r = new AudioRecord(kind, RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, size);
            if (r.getState() != AudioRecord.STATE_INITIALIZED) { r.release(); throw new IllegalStateException("no microphone"); }
            r.startRecording();
            if (r.getRecordingState() != AudioRecord.RECORDSTATE_RECORDING) { r.release(); throw new IllegalStateException("the microphone is taken"); }
            if (kind == MediaRecorder.AudioSource.VOICE_COMMUNICATION && android.media.audiofx.AcousticEchoCanceler.isAvailable()) try { echo = android.media.audiofx.AcousticEchoCanceler.create(r.getAudioSessionId()); if (echo != null) echo.setEnabled(true); } catch (RuntimeException ignored) { }
        }
        /** Android gives us silence instead of the microphone: we're not allowed right now, or another app comes first. */
        boolean silenced() { if (android.os.Build.VERSION.SDK_INT < 29) return false; android.media.AudioRecordingConfiguration c = r.getActiveRecordingConfiguration(); return c != null && c.isClientSilenced(); }
        @Override public boolean read(short[] b) { int got = 0; while (got < b.length) { int k = r.read(b, got, b.length - got); if (k <= 0) return false; got += k; } return true; }
        @Override public void close() { if (echo != null) echo.release(); try { r.stop(); } catch (IllegalStateException ignored) { } r.release(); }
    }

    @Override public void run() {
        android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_AUDIO);
        try {
            if (source == null) source = new Mic(MediaRecorder.AudioSource.VOICE_RECOGNITION, STEP * 12);
            synchronized (Wake.class) { reset(); }
            AudioManager audio = App.get().getSystemService(AudioManager.class);
            short[] b = new short[STEP], past = new short[STEP * 20];                      // the last 1.6 seconds, with the name in them
            float[] louds = new float[40];
            Judge j = new Judge(need(), marks());
            running = true;
            for (int n = 0; on; n++) {
                if (!source.read(b) || !on || gone) return;
                if (n % 25 == 0 && request == null && audio.getMode() != AudioManager.MODE_NORMAL) { rest(2000); continue; }       // you're on a call
                float p, s;
                synchronized (Wake.class) { p = feed(b); s = speech(); }
                System.arraycopy(past, STEP, past, 0, past.length - STEP);
                System.arraycopy(b, 0, past, past.length - STEP, STEP);
                final float loud = louds[n % louds.length] = loud(b);
                if (n == 30 && source instanceof Mic && ((Mic) source).silenced()) App.MAIN.post(() -> { if (on) ear.blocked(); });
                if (live) {                                                               // the conversation has its own microphone in a moment; until then it hears through this one
                    synchronized (fresh) { fresh.add(b.clone()); }
                    Talk t = Talk.on();
                    if (t != null) while (true) { short[] x; synchronized (fresh) { x = fresh.poll(); } if (x == null) break; t.early(x); }
                    continue;
                }
                final Request r = request;
                if (r != null) {
                    int state;
                    synchronized (lock) { if (live) { synchronized (fresh) { fresh.add(b.clone()); } continue; } state = end ? r.any() ? 1 : -1 : r.take(b, loud, s); }
                    App.MAIN.post(new Runnable() { @Override public void run() { if (on) ear.level((float) Math.min(1, Math.log10(1 + loud / 90) / 1.6)); } });
                    if (state == 0) continue;
                    request = null;
                    final byte[] wav = state > 0 ? r.wav() : null;
                    App.MAIN.post(new Runnable() { @Override public void run() { if (!on) return; if (wav != null) ear.request(wav); else ear.nothingMore(); } });
                } else if (j.hears(p)) {
                    float floor = Float.MAX_VALUE;
                    for (int i = 0; i < Math.min(n + 1, louds.length); i++) floor = Math.min(floor, louds[i]);
                    end = false;
                    request = new Request(past, floor);                                   // from now on, before anyone has answered, so no word is lost
                    final boolean sure = j.sure;
                    App.MAIN.post(() -> {
                        if (!on) return;
                        How h = ear.woken(sure);
                        if (h == How.NO) request = null;
                        if (h != How.LIVE) return;
                        short[] all;
                        synchronized (lock) { Request q = request; all = q == null ? new short[0] : q.all(); request = null; live = true; }
                        ear.live(all);
                    });
                }
            }
        } catch (RuntimeException e) { android.util.Log.w("Veyro", "Can't listen for the name", e); }      // whatever happens here, it never takes the app down
        finally { running = false; if (source != null) source.close(); if (on) App.MAIN.post(() -> ear.over(this)); }
    }
    private void rest(int ms) { try { sleep(ms); } catch (InterruptedException ignored) { } }
}
