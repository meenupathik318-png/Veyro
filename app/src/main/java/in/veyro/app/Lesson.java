package in.veyro.app;

import android.app.Dialog;
import android.media.MediaRecorder;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;

/** You say "Veyro" a few times, and from then on it knows how that sounds from you. The recordings are gone afterwards; what stays, stays on this phone. */
final class Lesson {
    private static final int TIMES = 4;
    private final MainActivity a;
    private final Dialog box;
    private final OrbView orb;
    private final TextView head, note, button;
    private final List<float[]> learnt = new ArrayList<>();
    private volatile boolean over;
    private boolean trying;
    /** Tests speak through this. */
    static Wake.Source source;

    static void open(MainActivity a) {
        if (!Voice.allowed(a)) { a.requestPermissions(new String[]{android.Manifest.permission.RECORD_AUDIO}, 6); return; }
        if (!Wake.available()) { android.widget.Toast.makeText(a, "This phone can't listen for the name.", android.widget.Toast.LENGTH_LONG).show(); return; }
        new Lesson(a);
    }
    private Lesson(MainActivity m) {
        a = m;
        Wake.lesson = true;
        Companion.ears();
        LinearLayout l = Ui.column(a);
        l.setGravity(Gravity.CENTER_HORIZONTAL);
        l.setBackgroundColor(Ui.BG);
        int p = Ui.dp(a, 28);
        l.setPadding(p, p * 2, p, p);
        orb = new OrbView(a);
        l.addView(orb, new LinearLayout.LayoutParams(Ui.dp(a, 250), Ui.dp(a, 250)));
        head = Ui.text(a, "", 28, Ui.TEXT, true);
        head.setGravity(Gravity.CENTER);
        l.addView(head, Ui.wide(a, 12));
        note = Ui.text(a, "", 17, Ui.MUTED, false);
        note.setGravity(Gravity.CENTER);
        l.addView(note, Ui.wide(a, 10));
        View gap = new View(a);
        l.addView(gap, new LinearLayout.LayoutParams(-1, 0, 1));
        button = Ui.button(a, "Cancel", false, v -> close());
        l.addView(button, Ui.wide(a, 10));
        box = new Dialog(a, android.R.style.Theme_DeviceDefault_NoActionBar);
        box.setContentView(l);
        box.setOnDismissListener(d -> { over = true; Wake.lesson = false; Companion.relearn(); a.changed(); });
        if (box.getWindow() != null) { Ui.bars(box.getWindow()); box.getWindow().addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS); box.getWindow().setStatusBarColor(Ui.BG); box.getWindow().setNavigationBarColor(Ui.BG); }
        if (box.getWindow() != null) box.getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        box.show();
        ask("Say \u201cVeyro\u201d", "The way you'd call it, from where the phone usually is.");
        Thread t = new Thread("lesson") { @Override public void run() { listen(); } };
        t.start();
    }
    private void close() { box.dismiss(); }
    private void ask(String h, String n) { head.setText(h); note.setText(n); orb.setPalette("listening"); }

    private void listen() {
        Wake.Source s = null;
        try {
            for (int i = 0; s == null; i++) try { s = source != null ? source : new Wake.Mic(MediaRecorder.AudioSource.VOICE_RECOGNITION, Wake.STEP * 12); } catch (IllegalStateException e) { if (i > 5) throw e; Thread.sleep(200); }
            short[] b = new short[Wake.STEP], word = new short[Wake.STEP * 24];
            float floor = 80;
            int at = 0, still = 0, tries = 0;
            boolean on = false;
            while (!over && s.read(b)) {
                final float loud = Wake.loud(b);
                App.MAIN.post(() -> orb.setLevel((float) Math.min(1, Math.log10(1 + loud / 90) / 1.6)));
                boolean talks = loud > Math.max(140, floor * 3);
                if (!talks) floor += (loud - floor) * .1f;
                System.arraycopy(word, Wake.STEP, word, 0, word.length - Wake.STEP);      // the last two seconds
                System.arraycopy(b, 0, word, word.length - Wake.STEP, Wake.STEP);
                if (talks) { on = true; still = 0; at++; } else if (on) still++;
                if (!on || (still < 7 && at < 22)) continue;
                final boolean fits = at >= 3 && at < 18;
                on = false; at = still = 0;
                if (!fits) continue;
                if (trying) {
                    int n = Wake.count(word, 1.2f, Wake.marks());
                    App.MAIN.post(() -> { if (over) return; if (n > 0) { orb.hop(); orb.setPalette("speaking"); head.setText("I heard you"); note.setText("Say it as often as you like, also from further away. When it works from where you usually are, you're done."); } else { orb.setPalette("listening"); note.setText("Not that time. Once more?"); } });
                    continue;
                }
                float[] m = Wake.learn(word);
                if (m != null) { learnt.add(m); tries = 0; } else tries++;
                final int k = learnt.size(), bad = tries;
                final boolean good = m != null;
                if (k == TIMES) { Wake.learnt(learnt); trying = true; }
                App.MAIN.post(() -> {
                    if (over) return;
                    if (good) { orb.hop(); orb.performHapticFeedback(android.view.HapticFeedbackConstants.CONTEXT_CLICK); }
                    if (k == TIMES) { ask("Now I know your voice", "Try it: say \u201cVeyro\u201d once more."); button.setText("Done"); }
                    else if (good) ask("Again, please", k + " of " + TIMES + ". Say \u201cVeyro\u201d" + (k == 2 ? ", a bit louder or softer than before." : "."));
                    else ask(k == 0 ? "Say \u201cVeyro\u201d" : "Once more", bad > 2 ? "I don't get a clear word. Find a quieter spot, and say only \u201cVeyro\u201d." : "That wasn't clear. Say only \u201cVeyro\u201d.");
                });
            }
        } catch (IllegalStateException | SecurityException e) { App.MAIN.post(() -> { if (!over) { head.setText("No microphone"); note.setText("Another app may be using it. Close it and try again."); } }); }
        catch (InterruptedException ignored) { } finally { if (s != null) s.close(); }
    }
}
