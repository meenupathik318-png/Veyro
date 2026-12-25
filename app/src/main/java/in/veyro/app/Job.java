package in.veyro.app;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/** The request being carried out right now: can be stopped at any moment, and asks before anything that can't be taken back. */
final class Job {
    interface Watcher { void status(String text); void question(String text, String yes); }
    private static volatile boolean stop;
    private static volatile Watcher watcher;
    private static volatile CountDownLatch waiting;
    private static volatile boolean answer;
    static volatile boolean running;
    static volatile String part = "";

    static synchronized void begin(Watcher w) { stop = false; watcher = w; running = true; VeyroAccess.busy(true); }
    static synchronized void end() { running = false; watcher = null; VeyroAccess.busy(false); Pointer.gone(); }
    static void halt() { stop = true; reply(false); }
    static boolean stopped() { return stop && running; }

    static void status(String text) { final String shown = part + text; App.MAIN.post(new Runnable() { @Override public void run() { Watcher w = watcher; if (w != null) w.status(shown); } }); }

    /** Worker thread. Shows the question with a button and waits for a tap or a spoken yes. No answer means no. */
    static boolean ask(final String text, final String yes) {
        final CountDownLatch l = new CountDownLatch(1);
        answer = false;
        waiting = l;
        App.MAIN.post(new Runnable() { @Override public void run() { Watcher w = watcher; if (w != null) w.question(text, yes); else reply(false); } });
        try { l.await(75, TimeUnit.SECONDS); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        waiting = null;
        return answer && !stop;
    }
    static boolean asking() { return waiting != null; }
    static void reply(boolean yes) { CountDownLatch l = waiting; if (l != null) { answer = yes; l.countDown(); } }
}
