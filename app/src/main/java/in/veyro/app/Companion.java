package in.veyro.app;

import android.app.AppOpsManager;
import android.app.Notification;
import android.app.Service;
import android.app.usage.UsageEvents;
import android.app.usage.UsageStatsManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;
import android.os.PowerManager;
import android.os.Process;
import android.provider.Settings;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;
import in.veyro.core.FocusEngine;

/**
 * Veyro outside its own app: the orb and panel over other apps, the wake word, the focus timer and the cover over blocked apps. It runs only while one of those is
 * wanted, and rests when the screen is off.
 */
public final class Companion extends Service implements Sheet.Host {
    private static Companion me;
    private static Runnable waiting;                                                      // what to do once the panel is open
    private View cover;
    private LinearLayout bubble;
    private WindowManager.LayoutParams bubbleAt, sheetAt;
    private OrbView orb;
    private TextView time;
    private Sheet sheet;
    private Wake wake;
    private String front = "";
    private long looked;
    private boolean ticking, mic, screenOn = true, hidden;
    private int seconds;
    /** The app being covered right now, "" for none. */
    static String covering = "";

    static boolean canOverlay(Context c) { return Overlay.allowed(c); }
    static boolean canSeeApps(Context c) {
        if (VeyroAccess.on != null) return true;
        AppOpsManager m = c.getSystemService(AppOpsManager.class);
        return m.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), c.getPackageName()) == AppOpsManager.MODE_ALLOWED;
    }
    static boolean listeningForName() { return me != null && me.wake != null && me.wake.running(); }
    /** The microphone is ours, so talking can start at once. */
    static boolean hears() { return me != null && me.mic; }
    static boolean open() { return me != null && me.sheet != null; }
    static void shut() { if (me != null) me.close(); }
    static Sheet sheet() { return me == null ? null : me.sheet; }

    /** Start, refresh or stop, whichever fits now. */
    static void update(Context c) {
        App a = App.get();
        SiteGuard.update(c);
        FocusEngine.Status s = a.focus.status();
        boolean wanted = s.active || (s.blocking && (!a.focus.blockedApps().isEmpty() || a.prefs.getBoolean("block_sites", false))) || (a.ready() && canOverlay(c)) || open() || waiting != null;
        Intent i = new Intent(c, Companion.class);
        try { if (wanted) c.startForegroundService(i); else c.stopService(i); }
        catch (RuntimeException e) { android.util.Log.w("Veyro", "Service couldn't start now", e); }           // Android refused a background start; the alarm still rings
    }
    /** Opens the panel over whatever is on the screen, then runs `then` with it. */
    static void open(Context c, Runnable then) { waiting = then; update(c); }
    static void hear(Context c) { open(c, new Runnable() { @Override public void run() { if (sheet() != null) sheet().hear(); } }); }
    static void tell(Context c, final String text, final boolean ok) { open(c, new Runnable() { @Override public void run() { if (sheet() != null) { sheet().you(""); sheet().veyro(text, ok); } } }); }

    @Override public IBinder onBind(Intent i) { return null; }

    @Override public void onCreate() {
        super.onCreate();
        me = this;
        IntentFilter f = new IntentFilter(Intent.ACTION_SCREEN_ON);
        f.addAction(Intent.ACTION_SCREEN_OFF);
        registerReceiver(screen, f);
        screenOn = getSystemService(PowerManager.class).isInteractive();
    }

    @Override public int onStartCommand(Intent i, int flags, int id) {
        foreground();
        if (looked == 0) looked = System.currentTimeMillis() - 3_600_000;                 // which app was already open when we started
        Runnable w = waiting;
        waiting = null;
        if (w != null) { showSheet(); if (sheet != null) w.run(); else startActivity(new Intent(this, TalkActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); }
        ear();
        if (!ticking) { ticking = true; tick.run(); } else refresh();
        return START_STICKY;
    }

    /** The microphone is only granted to a service that starts while one of our screens is open, and is kept from then on. */
    private void foreground() {
        Notification n = notification();
        boolean may = Voice.allowed(this) && (mic || MainActivity.visible || TalkActivity.visible || Web.front || Assistant.on());      // Android trusts the assistant app with it at any time
        if (Build.VERSION.SDK_INT >= 30 && may && (App.get().ready() || waiting != null || mic)) {
            try { startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE | (Build.VERSION.SDK_INT >= 34 ? ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE : 0)); mic = true; return; }
            catch (RuntimeException e) { mic = false; android.util.Log.w("Veyro", "No microphone in the background yet", e); }
        }
        if (Build.VERSION.SDK_INT < 30) mic = Voice.allowed(this);
        if (Build.VERSION.SDK_INT >= 34) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE); else startForeground(1, n);
    }

    private Notification notification() {
        Alarms.channels(this);
        FocusEngine.Status s = App.get().focus.status();
        Notification.Builder b = new Notification.Builder(this, Alarms.QUIET).setSmallIcon(R.drawable.ic_cloud).setOngoing(true).setOnlyAlertOnce(true).setContentIntent(Alarms.opens(this, s.active ? "focus" : "home"));
        if (Build.VERSION.SDK_INT >= 31) b.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE);      // or Android waits ten seconds
        if (!s.active) return b.setContentTitle(s.blocking ? "Productivity mode is on" : "Veyro is ready").setContentText(s.blocking ? "Your blocked apps stay closed." : App.get().wakes() ? "Say \u201cVeyro\u201d, or tap the orb." : "Tap the orb to talk.").setShowWhen(false).build();
        String title = s.paused ? "Paused" : s.onBreak() ? "Break" : s.strict.equals(FocusEngine.HARD) ? "Hard focus" : "Focus";
        b.setContentTitle(title + (s.cycles > 1 ? ", round " + s.cycle + " of " + s.cycles : "")).setContentText(s.task.isEmpty() ? "Tap to open" : s.task);
        if (s.paused) b.setShowWhen(false).setContentText(clock(s.left) + " left");
        else b.setUsesChronometer(true).setChronometerCountDown(true).setShowWhen(true).setWhen(System.currentTimeMillis() + s.left * 1000L);      // the system draws the countdown
        return b.build();
    }
    static String clock(int s) { return s >= 3600 ? String.format(java.util.Locale.US, "%d:%02d:%02d", s / 3600, s / 60 % 60, s % 60) : String.format(java.util.Locale.US, "%d:%02d", s / 60, s % 60); }

    // ---------------------------------------------------------------- once a second, screen on only
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (!ticking) return;
            refresh();
            FocusEngine.Status s = App.get().focus.status();
            if (++seconds % 30 == 0 && s.active) App.get().pc.soon(false);
            if (sheet != null && sheet.idleFor() > (App.get().ready() ? 25_000 : 60_000)) close();
            if (screenOn && (s.active || s.blocking || sheet != null)) App.MAIN.postDelayed(this, 1000); else ticking = false;
        }
    };
    private final BroadcastReceiver screen = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            App.MAIN.removeCallbacks(tick);
            screenOn = Intent.ACTION_SCREEN_ON.equals(i.getAction());
            ear();
            ticking = screenOn;
            if (screenOn) tick.run(); else if (sheet != null && !sheet.working()) close();
        }
    };

    private void refresh() {
        App a = App.get();
        a.focus.tick();
        FocusEngine.Status s = a.focus.status();
        boolean seen = canSeeApps(this);
        if (seen && s.blocking) { if (VeyroAccess.on != null) { if (!VeyroAccess.front.isEmpty()) front = VeyroAccess.front; } else look(); }
        boolean block = seen && s.blocking && a.focus.blockedApps().contains(front) && !a.apps.untouchable().contains(front);
        if (canOverlay(this)) { cover(block, s); bubble(a.ready() || s.active, s); } else { cover(false, s); bubble(false, s); }
        if (block && !canOverlay(this)) home();
    }
    /** Told at once by the accessibility service, instead of within a second. */
    static void fronted(String app) { if (me != null && App.get().focus.status().blocking) me.refresh(); }

    /** Which app came to the front last. */
    private void look() {
        long now = System.currentTimeMillis();
        UsageEvents events = getSystemService(UsageStatsManager.class).queryEvents(looked, now);
        UsageEvents.Event e = new UsageEvents.Event();
        while (events != null && events.hasNextEvent()) { events.getNextEvent(e); if (e.getEventType() == UsageEvents.Event.MOVE_TO_FOREGROUND) front = e.getPackageName(); }
        looked = now - 1500;                                                              // events can arrive a little late
    }
    void home() { startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); }

    // ---------------------------------------------------------------- the wake word
    /** Listens for the name only while it can be useful: switched on, screen on, and nothing else using the microphone. */
    private void ear() {
        boolean want = App.get().ready() && App.get().wakes() && mic && screenOn && !Voice.busy() && Wake.available() && canOverlay(this);
        if (want && wake == null) { wake = new Wake(hearing); wake.start(); }
        else if (!want && wake != null) { wake.close(); wake = null; }
    }
    static void ears() { if (me != null) me.ear(); }
    static Wake.Ear hearing() { return me == null ? null : me.hearing; }
    final Wake.Ear hearing = new Wake.Ear() {
        @Override public boolean woken() {
            if (Job.asking()) return false;
            boolean itself = App.get().hearsItself();
            if (sheet != null && sheet.working()) return itself;                          // "Veyro, stop"
            Voice.hush();
            showSheet();
            if (sheet == null) return false;
            sheet.performHapticFeedback(android.view.HapticFeedbackConstants.CONTEXT_CLICK);
            if (itself) sheet.awake(); else sheet.afterName();
            return itself;
        }
        @Override public void level(float v) { if (sheet != null && !sheet.working()) sheet.level(v); }
        @Override public void nothingMore() { if (sheet != null && !sheet.working()) sheet.afterName(); }
        @Override public void request(byte[] wav) { if (sheet != null) sheet.request(wav); }
    };
    @Override public void enough() { if (wake != null) wake.finish(); }

    // ---------------------------------------------------------------- the panel
    private void showSheet() {
        if (sheet != null || !canOverlay(this)) return;
        sheet = new Sheet(Overlay.context(), this);
        sheetAt = Overlay.params(Math.min(getResources().getDisplayMetrics().widthPixels - Ui.dp(this, 20), Ui.dp(this, 480)), -2, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL);
        sheetAt.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        sheetAt.y = Ui.dp(this, 12);
        sheetAt.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE;
        if (!Overlay.add(sheet, sheetAt)) { sheet.shut(); sheet = null; return; }
        Web.covered(true);
        refresh();
        if (!ticking) { ticking = true; App.MAIN.postDelayed(tick, 1000); }
    }
    @Override public void close() {
        if (sheet == null) return;
        if (sheet.working()) Job.halt();
        sheet.shut();
        Overlay.remove(sheet);
        sheet = null;
        Web.covered(false);
        ear();
        refresh();
        if (!App.get().ready() && !App.get().focus.status().active) App.MAIN.post(new Runnable() { @Override public void run() { update(Companion.this); } });
    }
    @Override public void typing(boolean on) {
        if (sheet == null) return;
        if (on) sheetAt.flags &= ~WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE; else sheetAt.flags |= WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE;
        Overlay.update(sheet, sheetAt);
    }
    /** While working it's a slim strip at the top, out of the way of the app underneath. */
    @Override public void small(boolean on) {
        if (sheet == null) return;
        sheetAt.gravity = (on && !Web.front ? Gravity.TOP : Gravity.BOTTOM) | Gravity.CENTER_HORIZONTAL;
        sheetAt.y = Ui.dp(this, on ? 6 : 12);
        Overlay.update(sheet, sheetAt);
    }
    @Override public void needMic() { startActivity(new Intent(this, TalkActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); }

    /** Worker thread: touches meant for the app underneath go through our own windows. */
    static void through(final boolean on) { set(new Runnable() { @Override public void run() {
        if (me == null) return;
        int f = WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        if (me.sheet != null) { me.sheetAt.flags = on ? me.sheetAt.flags | f : me.sheetAt.flags & ~f; Overlay.update(me.sheet, me.sheetAt); }
        if (me.bubble != null) { me.bubbleAt.flags = on ? me.bubbleAt.flags | f : me.bubbleAt.flags & ~f; Overlay.update(me.bubble, me.bubbleAt); }
    } }); }
    /** Worker thread: out of the picture while the screen is photographed. */
    static void hide(final boolean on) { set(new Runnable() { @Override public void run() {
        if (me == null) return;
        me.hidden = on;
        if (me.sheet != null) me.sheet.setVisibility(on ? View.INVISIBLE : View.VISIBLE);
        if (me.bubble != null) me.bubble.setVisibility(on ? View.INVISIBLE : View.VISIBLE);
    } }); }
    private static void set(final Runnable r) {
        final java.util.concurrent.CountDownLatch l = new java.util.concurrent.CountDownLatch(1);
        App.MAIN.post(new Runnable() { @Override public void run() { r.run(); l.countDown(); } });
        try { l.await(1, java.util.concurrent.TimeUnit.SECONDS); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
    }

    // ---------------------------------------------------------------- the cover over a blocked app
    private void cover(boolean on, FocusEngine.Status s) {
        if (!on || !covering.equals(front)) { if (cover != null) { Overlay.remove(cover); cover = null; } covering = ""; }
        if (!on || cover != null) return;
        LinearLayout l = Ui.column(this);
        l.setGravity(Gravity.CENTER);
        l.setBackgroundColor(Ui.BG);
        l.setPadding(Ui.dp(this, 32), Ui.dp(this, 48), Ui.dp(this, 32), Ui.dp(this, 48));
        OrbView o = new OrbView(this);
        l.addView(o, new LinearLayout.LayoutParams(Ui.dp(this, 190), Ui.dp(this, 190)));
        TextView t = Ui.text(this, App.get().apps.name(front) + " is blocked", 28, Ui.TEXT, true);
        t.setGravity(Gravity.CENTER);
        l.addView(t, Ui.wide(this, 12));
        TextView d = Ui.text(this, (s.active ? FocusEngine.mins(s.left) + " of focus left." : "Productivity mode is on.") + (s.task.isEmpty() ? "" : "\nYou're working on: " + s.task), 17, Ui.MUTED, false);
        d.setGravity(Gravity.CENTER);
        l.addView(d, Ui.wide(this, 8));
        l.addView(Ui.button(this, "Back to work", true, new View.OnClickListener() { @Override public void onClick(View v) { front = ""; VeyroAccess.front = ""; home(); cover(false, null); } }), Ui.wide(this, 32));
        WindowManager.LayoutParams p = Overlay.params(-1, -1, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS);
        Overlay.edges(p);
        if (!Overlay.add(l, p)) return;
        cover = l;
        covering = front;
        Doer.media(this, android.view.KeyEvent.KEYCODE_MEDIA_PAUSE);                      // no sound from behind the cover
    }

    // ---------------------------------------------------------------- the floating orb, with the time during focus
    private void bubble(boolean on, FocusEngine.Status s) {
        on = on && !MainActivity.visible && !TalkActivity.visible && !Web.front && cover == null && sheet == null;
        if (!on) { if (bubble != null) { Overlay.remove(bubble); bubble = null; } return; }
        if (bubble == null && !makeBubble()) return;
        orb.setPalette(s.onBreak() ? "speaking" : s.strict.equals(FocusEngine.HARD) && s.active ? "error" : "idle");
        time.setVisibility(s.active ? View.VISIBLE : View.GONE);
        if (s.active) time.setText(s.paused ? "Paused" : clock(s.left));
    }

    private boolean makeBubble() {
        final LinearLayout b = new LinearLayout(this);
        b.setGravity(Gravity.CENTER_VERTICAL);
        b.setContentDescription("Talk to Veyro");
        b.setBackground(Ui.round(0xe616161a, Ui.dp(this, 30), Ui.LINE));
        orb = new OrbView(this);
        orb.still = true;
        int size = Ui.dp(this, 52);
        b.addView(orb, new LinearLayout.LayoutParams(size, size));
        time = Ui.text(this, "", 17, Ui.TEXT, true);
        time.setFontFeatureSettings("tnum");
        time.setPadding(Ui.dp(this, 2), 0, Ui.dp(this, 16), 0);
        b.addView(time);
        final WindowManager.LayoutParams p = Overlay.params(-2, -2, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE);
        p.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;                              // in the middle until you drag it somewhere else
        final android.content.SharedPreferences prefs = App.get().prefs;
        p.x = prefs.getInt("orb_dx", 0);
        p.y = prefs.getInt("orb_y", Ui.dp(this, 6));
        b.setOnTouchListener(new View.OnTouchListener() {
            float x0, y0; int px, py; boolean moved;
            @Override public boolean onTouch(View v, MotionEvent e) {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN: x0 = e.getRawX(); y0 = e.getRawY(); px = p.x; py = p.y; moved = false; return true;
                    case MotionEvent.ACTION_MOVE:
                        float dx = e.getRawX() - x0, dy = e.getRawY() - y0;
                        if (!moved && Math.hypot(dx, dy) < ViewConfiguration.get(Companion.this).getScaledTouchSlop()) return true;
                        moved = true;
                        p.x = px + (int) dx; p.y = Math.max(0, py + (int) dy);
                        if (Math.abs(p.x) < Ui.dp(Companion.this, 26)) p.x = 0;           // snaps to the middle
                        if (bubble != null) Overlay.update(bubble, p);
                        return true;
                    case MotionEvent.ACTION_UP: if (moved) prefs.edit().putInt("orb_dx", p.x).putInt("orb_y", p.y).apply(); else v.performClick(); return true;
                    default: return false;
                }
            }
        });
        b.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { if (mic) { showSheet(); if (sheet != null) sheet.hear(); } else needMic(); } });
        if (hidden) b.setVisibility(View.INVISIBLE);
        if (!Overlay.add(b, p)) return false;
        bubble = b;
        bubbleAt = p;
        return true;
    }

    /** Our own screens came or went: show or hide the floating orb at once. */
    static void screens(Context c) {
        if (me != null && me.sheet != null && me.sheet.folded()) me.small(true);              // top or bottom, whichever leaves the page free
        if (App.get().ready() || App.get().focus.status().active || open()) update(c); }

    @Override public void onDestroy() {
        ticking = false;
        me = null;
        App.MAIN.removeCallbacks(tick);
        unregisterReceiver(screen);
        if (wake != null) wake.close();
        if (sheet != null) { sheet.shut(); Overlay.remove(sheet); }
        if (cover != null) Overlay.remove(cover);
        if (bubble != null) Overlay.remove(bubble);
        covering = "";
        super.onDestroy();
    }
}
