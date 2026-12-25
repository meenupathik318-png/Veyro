package in.veyro.app;

import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;

/** Listens for its own name. The sound is checked on the phone, 80 thousandths of a second at a time, and thrown away; nothing is recorded or sent. */
final class Wake extends Thread {
    private static Boolean loaded;
    private final Runnable heard;
    private volatile boolean on = true;
    private volatile boolean running;

    Wake(Runnable heard) { super("wake"); this.heard = heard; }

    private static native boolean init(byte[] model);
    private static native void reset();
    /** 1280 samples in; how sure it is that the name was just said, 0 to 1. */
    private static native float feed(short[] pcm);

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
    void close() { on = false; interrupt(); }

    /** Two confident moments in a row, so a single stray sound isn't enough. */
    static final class Judge {
        private float last; private int quiet;
        boolean hears(float p) {
            boolean yes = quiet == 0 && ((p > .5f && last > .5f) || p > .92f);
            last = p;
            if (yes) quiet = 25; else if (quiet > 0) quiet--;                             // then deaf for two seconds
            return yes;
        }
    }
    /** For tests: how often the name is heard in a recording. */
    static synchronized int count(short[] pcm) {
        if (!available()) return -1;
        reset();
        Judge j = new Judge();
        int n = 0;
        short[] b = new short[1280];
        for (int i = 0; i + 1280 <= pcm.length; i += 1280) { System.arraycopy(pcm, i, b, 0, 1280); if (j.hears(feed(b))) n++; }
        return n;
    }

    @Override public void run() {
        android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_AUDIO);
        AudioRecord r = null;
        try {
            int size = Math.max(AudioRecord.getMinBufferSize(16000, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT), 1280 * 2 * 8);
            r = new AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, 16000, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, size);
            if (r.getState() != AudioRecord.STATE_INITIALIZED) return;
            r.startRecording();
            synchronized (Wake.class) { reset(); }
            AudioManager audio = App.get().getSystemService(AudioManager.class);
            short[] b = new short[1280];
            Judge j = new Judge();
            running = true;
            for (int n = 0; on; n++) {
                int got = 0;
                while (got < b.length && on) { int k = r.read(b, got, b.length - got); if (k <= 0) return; got += k; }
                if (!on) return;
                if (n % 25 == 0 && audio.getMode() != AudioManager.MODE_NORMAL) { rest(2000); continue; }       // you're on a call
                float p;
                synchronized (Wake.class) { p = feed(b); }
                if (j.hears(p)) App.MAIN.post(new Runnable() { @Override public void run() { if (on) heard.run(); } });
            }
        } catch (SecurityException | IllegalStateException e) { android.util.Log.w("Veyro", "Can't listen for the name", e); }
        finally { running = false; if (r != null) { try { r.stop(); } catch (IllegalStateException ignored) { } r.release(); } }
    }
    private void rest(int ms) { try { sleep(ms); } catch (InterruptedException ignored) { } }
}
