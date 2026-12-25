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
        /** The name was said. True to keep what follows as a request. */
        boolean woken();
        void level(float v);
        /** Only the name, then quiet. */
        void nothingMore();
        void request(byte[] wav);
    }
    /** Where the sound comes from: the microphone, or a recording in the tests. */
    interface Source { boolean read(short[] b); void close(); }

    static final int STEP = 1280, RATE = 16000;                                           // 80 ms
    private static Boolean loaded;
    private final Ear ear;
    private Source source;
    private volatile boolean on = true, running, end;
    private volatile Request request;

    Wake(Ear e) { this(e, null); }
    Wake(Ear e, Source s) { super("wake word"); ear = e; source = s; }

    private static native boolean init(byte[] model);
    private static native void reset();
    /** 1280 samples in; how sure it is that the name was just said. Above 0 is more likely than not. */
    private static native float feed(short[] pcm);
    /** How sure it is that somebody is speaking right now, after the last feed. */
    private static native float speech();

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
        static final float SURE = 1.95f;
        private final float[] last = {-20, -20, -20, -20, -20};
        private int at, quiet;
        boolean hears(float p) {
            last[at++ % last.length] = p;
            float s = 0;
            for (float x : last) s += x;
            boolean yes = quiet == 0 && s > SURE * last.length;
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
        byte[] wav() { return Wake.wav(pcm.toByteArray()); }
    }
    static byte[] wav(byte[] pcm) {
        java.nio.ByteBuffer b = java.nio.ByteBuffer.allocate(44 + pcm.length).order(java.nio.ByteOrder.LITTLE_ENDIAN);
        b.put("RIFF".getBytes()).putInt(36 + pcm.length).put("WAVEfmt ".getBytes()).putInt(16).putShort((short) 1).putShort((short) 1).putInt(RATE).putInt(RATE * 2).putShort((short) 2).putShort((short) 16).put("data".getBytes()).putInt(pcm.length).put(pcm);
        return b.array();
    }
    static float loud(short[] b) { double s = 0; for (short x : b) s += (double) x * x; return (float) Math.sqrt(s / b.length); }

    /** For tests: how often the name is heard in a recording. */
    static synchronized int count(short[] pcm) {
        if (!available()) return -1;
        reset();
        Judge j = new Judge();
        int n = 0;
        short[] b = new short[STEP];
        for (int i = 0; i + STEP <= pcm.length; i += STEP) { System.arraycopy(pcm, i, b, 0, STEP); if (j.hears(feed(b))) n++; }
        return n;
    }

    private static final class Mic implements Source {
        final AudioRecord r;
        Mic() {
            int size = Math.max(AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT), STEP * 2 * 12);
            r = new AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, size);
            if (r.getState() != AudioRecord.STATE_INITIALIZED) { r.release(); throw new IllegalStateException("no microphone"); }
            r.startRecording();
        }
        @Override public boolean read(short[] b) { int got = 0; while (got < b.length) { int k = r.read(b, got, b.length - got); if (k <= 0) return false; got += k; } return true; }
        @Override public void close() { try { r.stop(); } catch (IllegalStateException ignored) { } r.release(); }
    }

    @Override public void run() {
        android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_AUDIO);
        try {
            if (source == null) source = new Mic();
            synchronized (Wake.class) { reset(); }
            AudioManager audio = App.get().getSystemService(AudioManager.class);
            short[] b = new short[STEP], past = new short[STEP * 20];                      // the last 1.6 seconds, with the name in them
            float[] louds = new float[40];
            Judge j = new Judge();
            running = true;
            for (int n = 0; on; n++) {
                if (!source.read(b) || !on) return;
                if (n % 25 == 0 && request == null && audio.getMode() != AudioManager.MODE_NORMAL) { rest(2000); continue; }       // you're on a call
                float p, s;
                synchronized (Wake.class) { p = feed(b); s = speech(); }
                System.arraycopy(past, STEP, past, 0, past.length - STEP);
                System.arraycopy(b, 0, past, past.length - STEP, STEP);
                final float loud = louds[n % louds.length] = loud(b);
                final Request r = request;
                if (r != null) {
                    int state = end ? r.any() ? 1 : -1 : r.take(b, loud, s);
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
                    App.MAIN.post(new Runnable() { @Override public void run() { if (on && !ear.woken()) request = null; } });
                }
            }
        } catch (SecurityException | IllegalStateException e) { android.util.Log.w("Veyro", "Can't listen for the name", e); }
        finally { running = false; if (source != null) source.close(); }
    }
    private void rest(int ms) { try { sleep(ms); } catch (InterruptedException ignored) { } }
}
