package in.veyro.app;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/** The request being carried out right now: can be stopped at any moment, and asks before anything that can't be taken back. */
final class Job {
    interface Watcher { void status(String text); void question(String text, String yes); /** A step only the user may do; they say when it's done. */ void yours(String text); }
    private static volatile boolean stop;
    private static volatile Watcher watcher;
    private static volatile CountDownLatch waiting;
    private static volatile boolean answer, answered;
    static volatile boolean running;
    /** Working in Veyro's own browser. */
    static volatile boolean web;
    /** Where the answer goes: the panel can change while the work goes on. */
    static volatile Brain.Screen screen;
    static volatile String part = "";

    static synchronized void begin(Brain.Screen s) { stop = false; web = false; screen = s; watcher = s.watcher(); running = true; VeyroAccess.busy(true); }
    static synchronized void end() { running = false; web = false; watcher = null; VeyroAccess.busy(false); Pointer.gone(); }
    static void halt() { stop = true; reply(false); }
    static boolean stopped() { return stop && running; }

    static void status(String text) { final String shown = part + text; App.MAIN.post(new Runnable() { @Override public void run() { Watcher w = watcher; if (w != null) w.status(shown); } }); }

    /** Worker thread. Shows the question with a button and waits for a tap or a spoken yes. No answer means no. */
    static boolean ask(String text, String yes) { return wait(text, yes, 75); }
    /** Worker thread. Waits while the user does something themselves. False when they stopped or didn't come back. */
    static boolean yours(String text) { return yours(text, 300); }
    static boolean yours(String text, int seconds) { return wait(text, null, seconds); }
    static void move(Sheet s) { if (!running) return; screen = s; watcher = s; }
    static boolean mine(Watcher w) { return watcher == w; }
    private static boolean wait(final String text, final String yes, int seconds) {
        final CountDownLatch l = new CountDownLatch(1);
        answer = answered = false;
        waiting = l;
        App.MAIN.post(new Runnable() { @Override public void run() { Watcher w = watcher; if (w == null) reply(false); else if (yes == null) w.yours(part + text); else w.question(text, yes); } });
        try { l.await(seconds, TimeUnit.SECONDS); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        waiting = null;
        return answer && !stop;
    }
    static boolean asking() { return waiting != null; }
    static void reply(boolean yes) { CountDownLatch l = waiting; if (l != null) { answer = yes; answered = true; l.countDown(); } }
    /** The last step or question was turned down, and not just left alone. */
    static boolean declined() { return answered && !answer; }
}
