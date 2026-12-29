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
import in.veyro.core.Limits;

/**
 * Veyro outside its own app: the orb over other apps and the bar it turns into, the wake word, the focus timer and the cover over blocked apps. It runs only while
 * one of those is wanted, and rests when the screen is off.
 */
public final class Companion extends Service implements Sheet.Host {
    private static Companion me;
    private static Runnable waiting;                                                      // what to do once the panel is open
    private View cover;
    private LinearLayout bubble;
    private TextView words;                                                               // the subtitles
    private WindowManager.LayoutParams bubbleAt, sheetAt, wordsAt;
    private OrbView orb;
    private Island island;
    private WindowManager.LayoutParams islandAt;
    private Sheet sheet;
    private Wake wake;
    private String front = "";
    private long looked;
    private boolean ticking, mic, screenOn = true, hidden, tried;
    private int seconds;
    private long shownAt, asked;                                                          // when the orb came up, and when we last asked for the microphone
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
    /** The middle of the orb on the screen, null when it isn't there. */
    static int[] at() { View v = me == null ? null : me.sheet != null ? me.sheet.orb : me.island != null ? me.island : me.bubble != null ? me.orb : null; if (v == null || !v.isAttachedToWindow()) return null; int[] p = new int[2]; v.getLocationOnScreen(p); p[0] += v.getWidth() / 2; p[1] += v.getHeight() / 2; return p; }

    /** Start, refresh or stop, whichever fits now. */
    static void update(Context c) {
        App a = App.get();
        SiteGuard.update(c);
        FocusEngine.Status s = a.focus.status();
        boolean wanted = s.active || (a.limits.any() && canSeeApps(c)) || (s.blocking && (!a.focus.blockedApps().isEmpty() || a.prefs.getBoolean("block_sites", false))) || (a.ready() && canOverlay(c)) || open() || waiting != null || Talk.busy();
        Intent i = new Intent(c, Companion.class);
        try { if (wanted) c.startForegroundService(i); else c.stopService(i); }
        catch (RuntimeException e) { android.util.Log.w("Veyro", "Service couldn't start now", e); }           // Android refused a background start; the alarm still rings
    }
    /** Opens the panel over whatever is on the screen, then runs `then` with it. */
    static void open(Context c, Runnable then) { waiting = then; update(c); }
    static void hear(Context c) { open(c, new Runnable() { @Override public void run() { if (me != null) me.listen(); } }); }
    /** It turned out that Android only gives us silence: ask for the microphone again next time. */
    static void lost() { if (me != null) { me.mic = false; me.tried = false; } }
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
        String what = i == null || i.getAction() == null ? "" : i.getAction();
        foreground(!what.isEmpty());                                                      // a tap in the notifications is always enough for Android
        if (what.equals("talk")) waiting = new Runnable() { @Override public void run() { listen(); } };
        if (what.equals("end")) { Talk t = Talk.on(); if (t != null) t.end(); else close(); }
        if (looked == 0) looked = System.currentTimeMillis() - 3_600_000;                 // which app was already open when we started
        Runnable w = waiting;
        waiting = null;
        if (w != null) { showSheet(); if (sheet != null) w.run(); else startActivity(new Intent(this, TalkActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); }
        ear();
        if (!ticking) { ticking = true; tick.run(); } else refresh();
        return START_STICKY;
    }

    /** Something of ours that Android counts as being on the screen: one of our pages, the assistant, or the floating orb itself once it's been up for a moment. */
    private boolean seen() { return MainActivity.visible || TalkActivity.visible || Web.front || Assistant.on() || ((bubble != null || sheet != null || island != null) && !hidden && android.os.SystemClock.uptimeMillis() - shownAt > 250); }
    /**
     * Android gives the microphone only to a service that's started while something of ours is on the screen, and lets it keep it from then on. After Android has
     * restarted Veyro in the background there's nothing on the screen yet: so first the orb comes up, then the service asks again.
     */
    private void foreground(boolean tapped) {
        Notification n = notification();
        boolean may = Voice.allowed(this) && (mic || tapped || seen());
        if (Build.VERSION.SDK_INT >= 30 && may && (App.get().ready() || waiting != null || tapped || mic || Talk.busy())) {
            asked = android.os.SystemClock.uptimeMillis();
            try { startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE | (Build.VERSION.SDK_INT >= 34 ? ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE : 0)); mic = true; if (BuildConfig.DEBUG) android.util.Log.i("Veyro", "Microphone for the service"); return; }
            catch (RuntimeException e) { mic = false; android.util.Log.w("Veyro", "No microphone in the background yet: " + e.getMessage()); }
        }
        if (Build.VERSION.SDK_INT < 30) mic = Voice.allowed(this);
        if (Build.VERSION.SDK_INT >= 34) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE); else startForeground(1, n);
    }
    /** The orb is up now: ask for the microphone again. */
    private final Runnable again = new Runnable() { @Override public void run() { if (me != null && !mic && !tried && Voice.allowed(Companion.this) && seen()) { tried = true; update(Companion.this); } } };

    private Notification notification() {
        Alarms.channels(this);
        FocusEngine.Status s = App.get().focus.status();
        Notification.Builder b = new Notification.Builder(this, Alarms.QUIET).setSmallIcon(R.drawable.ic_cloud).setOngoing(true).setOnlyAlertOnce(true).setContentIntent(Alarms.opens(this, s.active ? "focus" : "home"));
        if (Build.VERSION.SDK_INT >= 31) b.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE);      // or Android waits ten seconds
        if (Voice.allowed(this)) {                                                        // these work even where the phone's maker blocks everything else
            boolean on = Talk.busy();
            b.addAction(new Notification.Action.Builder(android.graphics.drawable.Icon.createWithResource(this, on ? R.drawable.ic_close : R.drawable.ic_mic), on ? "End" : "Talk",
                    android.app.PendingIntent.getForegroundService(this, on ? 21 : 20, new Intent(this, Companion.class).setAction(on ? "end" : "talk"), android.app.PendingIntent.FLAG_IMMUTABLE | android.app.PendingIntent.FLAG_UPDATE_CURRENT)).build());
        }
        if (Talk.busy() && !s.active) return b.setContentTitle("Talking with you").setContentText("Tap End to stop.").setShowWhen(false).build();
        if (!s.active) return b.setContentTitle(s.blocking ? "Productive mode is on" : "Veyro is ready").setContentText(s.blocking ? "Your blocked apps stay closed." : App.get().wakes() ? "Say \u201cVeyro\u201d, or tap the orb." : "Tap the orb to talk.").setShowWhen(false).build();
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
            if (s.active && seconds % 5 == 0) Mate.look();
            if (sheet != null && sheet.idleFor() > (App.get().ready() ? 12_000 : 45_000)) close();
            boolean limits = App.get().limits.any() && canSeeApps(Companion.this);
            if (screenOn && (s.active || s.blocking || sheet != null || limits)) App.MAIN.postDelayed(this, s.active || sheet != null || (limits && endless) ? 1000 : 2000); else ticking = false;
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

    private boolean endless;                                                               // an app without an end is open right now
    private int spent;
    private long counted;
    private static java.util.List<String> reels; private static long reelsAt;
    private static boolean endless(String app) { if (reels == null || System.currentTimeMillis() - reelsAt > 60_000) { reels = Learn.app(in.veyro.core.Kinds.REELS); reelsAt = System.currentTimeMillis(); } return reels.contains(app); }

    private static java.util.List<String> late; private static long lateAt;
    private static boolean nightly(String app) { if (late == null || System.currentTimeMillis() - lateAt > 20_000) { late = Learn.nightly(); lateAt = System.currentTimeMillis(); } return late.contains(app); }

    private void refresh() {
        App a = App.get();
        a.focus.tick();
        FocusEngine.Status s = a.focus.status();
        boolean limits = a.limits.any(), seen = canSeeApps(this);
        if (seen && (s.blocking || limits)) { if (VeyroAccess.on != null) { if (!VeyroAccess.front.isEmpty()) front = VeyroAccess.front; } else look(); }
        boolean mine = a.apps.untouchable().contains(front), block = seen && s.blocking && a.focus.blockedApps().contains(front) && !mine;
        if (block && front.equals(Skills.YT) && Tube.guards()) block = false;               // only study videos there: Tube watches it
        // outside focus: minutes for reels, and sleep
        int rule = Limits.FREE;
        endless = seen && limits && !mine && endless(front) && (VeyroAccess.on == null || Tube.reels(front));
        long now = android.os.SystemClock.elapsedRealtime();
        if (seen && limits && !mine && endless(front)) rule = a.limits.check();
        if (seen && limits && !mine && a.limits.night() && nightly(front)) rule = Limits.NIGHT;     // games and films too, when it's time to sleep
        if (rule == Limits.EARN && s.onBreak()) rule = Limits.FREE;
        if (rule != Limits.FREE && rule != Limits.NIGHT && VeyroAccess.on != null && !endless) rule = Limits.FREE;      // chatting in the same app is fine
        if (endless && rule == Limits.FREE && screenOn && cover == null) { if (counted > 0) spent += (int) Math.min(3000, now - counted); counted = now; if (spent >= 5000) { a.limits.used(spent / 1000); spent %= 1000; } } else { counted = 0; if (spent >= 1000) { a.limits.used(spent / 1000); spent = 0; } }
        if (endless && rule == Limits.FREE) { int left = a.limits.left(); if (left > 0 && left <= 60 && !warned) { warned = true; android.widget.Toast.makeText(this, "One more minute of " + a.apps.name(front) + ".", android.widget.Toast.LENGTH_LONG).show(); } else if (left > 60) warned = false; }
        if (canOverlay(this)) { cover(block || rule != Limits.FREE, block ? Limits.FREE : rule, s); island(s); bubble(a.ready() && !s.active && island == null); } else { cover(false, 0, s); bubble(false); if (island != null) { Overlay.remove(island); island = null; } }
        if ((block || rule != Limits.FREE) && !canOverlay(this)) home();
        if (seen && front.equals(Skills.YT) && Tube.guards()) Tube.watch(this);
    }
    private boolean warned;
    private OrbView left;
    private long leftAt;
    /** Told at once by the accessibility service, instead of within a second. */
    static void fronted(String app) { if (me != null && (App.get().focus.status().blocking || App.get().limits.any())) me.refresh(); }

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
        Talk t = Talk.on();
        boolean want = App.get().ready() && App.get().wakes() && mic && screenOn && !Voice.busy() && !Wake.lesson && Wake.available() && canOverlay(this) && (t == null || (wake != null && !t.direct() && Build.VERSION.SDK_INT >= 29));
        if (want && wake == null) { wake = new Wake(hearing); wakeAt = android.os.SystemClock.elapsedRealtime(); wake.start(); }
        else if (!want && wake != null) { wake.close(); wake = null; }
    }
    static void ears() { if (me != null) me.ear(); }
    private long wakeAt, pause;
    private final Runnable listenAgain = this::ear;
    /** For the tests: the microphone is gone. */
    static void unplug() { if (me != null && me.wake != null) me.wake.gone = true; }
    /** A setting for the name changed. */
    static void relearn() { if (me != null && me.wake != null) { me.wake.close(); me.wake = null; } ears(); }
    static Wake.Ear hearing() { return me == null ? null : me.hearing; }
    final Wake.Ear hearing = new Wake.Ear() {
        @Override public Wake.How woken(boolean sure) {
            if (Job.asking() || Talk.busy()) return Wake.How.NO;
            if (orb != null) orb.hop();
            if (!sure && !Talk.can()) return Wake.How.NO;                                  // nobody here to take the second look
            boolean itself = App.get().hearsItself();
            if (sheet != null && sheet.working()) return itself ? Wake.How.KEEP : Wake.How.NO;      // "Veyro, stop"
            if (Talk.can()) {
                if (sure) { feel(); showSheet(); }
                return sheet != null || !sure ? Wake.How.LIVE : Wake.How.NO;
            }
            feel();
            Voice.hush();
            showSheet();
            if (sheet == null) return Wake.How.NO;
            if (itself) sheet.awake(); else sheet.afterName();
            return itself ? Wake.How.KEEP : Wake.How.NO;
        }
        @Override public void live(short[] before) { if (sheet != null) sheet.live(before); else Talk.start(new Maybe(), before, null); }
        @Override public void level(float v) { if (sheet != null && !sheet.working() && !sheet.live()) sheet.level(v); }
        @Override public void nothingMore() { if (sheet != null && !sheet.working() && !sheet.live()) sheet.afterName(); }
        @Override public void request(byte[] wav) { if (sheet != null) sheet.request(wav); }
        /** A call, a voice message or another assistant had the microphone. Without this the name would stay unheard until the screen goes off and on. */
        @Override public void over(Wake w) {
            if (wake != w) return;
            wake = null;
            pause = android.os.SystemClock.elapsedRealtime() - wakeAt > 30_000 ? 1500 : Math.min(30_000, Math.max(1500, pause * 2));
            App.MAIN.removeCallbacks(listenAgain);
            App.MAIN.postDelayed(listenAgain, pause);
        }
        @Override public void blocked() { if (!mic) return; android.util.Log.w("Veyro", "The microphone only gives silence"); mic = false; tried = false; ear(); App.MAIN.postDelayed(again, 3000); }
    };
    private void feel() { View v = sheet != null ? sheet : bubble; if (v != null) v.performHapticFeedback(android.view.HapticFeedbackConstants.CONTEXT_CLICK); }
    @Override public void enough() { if (wake != null) wake.finish(); }

    /** It only sounded like the name. The live voice listens along unseen, and Veyro comes up when it really was. */
    private final class Maybe implements Talk.Stage {
        private boolean up;
        private final StringBuilder heard = new StringBuilder();
        Maybe() { App.MAIN.postDelayed(new Runnable() { @Override public void run() { Talk t = Talk.on(); if (!up && t != null && t.stage() == Maybe.this) t.end(); } }, 5500); }
        private void rise() { if (up) return; up = true; showSheet(); feel(); Talk t = Talk.on(); if (sheet != null && t != null) sheet.adopt(t); else if (t != null) t.end(); }
        @Override public void caption(String t, boolean mine) { if (!mine) { rise(); return; } if (in.veyro.core.Persona.named(t)) rise(); }
        @Override public void mood(String m) { if (m.equals("speaking")) rise(); }
        @Override public void level(float v) { }
        @Override public void working(boolean on) { if (on) rise(); }
        @Override public void status(String t) { }
        @Override public void question(String t, String y) { rise(); }
        @Override public void settled() { }
        @Override public void yours(String t) { rise(); }
        @Override public void show(String h, String t) { rise(); }
        @Override public void watching(boolean on) { }
        @Override public void ended(String k, String w) { }
        @Override public boolean unseen() { return !up; }
    }

    // ---------------------------------------------------------------- the bar
    private int screenW() { return getResources().getDisplayMetrics().widthPixels; }
    private int screenH() { android.graphics.Point p = new android.graphics.Point(); Overlay.windows().getDefaultDisplay().getRealSize(p); return p.y; }
    /** The orb lives in the lower half, so everything opens upwards from it. Not while you type, because the keyboard is there. */
    private boolean low() { return App.get().prefs.getInt("orb_y", 0) > screenH() * .52f && (sheet == null || !sheet.typing()); }
    @Override public void onConfigurationChanged(android.content.res.Configuration c) {
        super.onConfigurationChanged(c);
        if (bubble != null) { Overlay.remove(bubble); bubble = null; refresh(); }
        if (island != null) { Overlay.remove(island); island = null; refresh(); }          // it may have been outside the turned screen
        if (sheet != null) { sheet.arrange(low()); place(); }
    }
    private void showSheet() {
        if (sheet != null || !canOverlay(this)) return;
        sheet = new Sheet(Overlay.context(), this);
        wide = false;
        sheet.arrange(low());
        sheetAt = Overlay.params(-2, -2, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS);
        sheetAt.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE;
        where();
        sheet.unfold(orb, Math.abs(App.get().prefs.getInt("orb_dx", 0)) < Ui.dp(this, 30));
        if (!Overlay.add(sheet, sheetAt)) { sheet.shut(); sheet = null; return; }
        if (bubble == null) shownAt = android.os.SystemClock.uptimeMillis();
        Web.covered(true);
        refresh();
        if (!ticking) { ticking = true; App.MAIN.postDelayed(tick, 1000); }
    }
    /** Where the orb was, but always whole on the screen; with a card open, across the width. */
    private void where() {
        boolean card = sheet.carded();
        int w = screenW(), bar = sheet.bar.getWidth() > 0 ? sheet.bar.getWidth() + Ui.dp(this, 8) : Ui.dp(this, 250), room = Math.max(0, (w - bar) / 2 - Ui.dp(this, 4)), dx = App.get().prefs.getInt("orb_dx", 0), size = Ui.dp(this, Sheet.ORB);
        int left = w / 2 + dx - size / 2;                                                 // the orb's own left edge
        sheetAt.width = card ? Math.min(w - Ui.dp(this, 16), Ui.dp(this, 440)) : -2;
        sheetAt.x = card ? 0 : Math.abs(dx) < Ui.dp(this, 30) ? 0 : Math.max(-room, Math.min(room, dx < 0 ? left + bar / 2 - w / 2 : left + size - bar / 2 - w / 2));
        int y = Math.max(0, Math.min(sheet.typing() ? Ui.dp(this, 90) : screenH() - size, App.get().prefs.getInt("orb_y", Ui.dp(this, 2))));
        sheetAt.gravity = (low() ? Gravity.BOTTOM : Gravity.TOP) | Gravity.CENTER_HORIZONTAL;
        sheetAt.y = low() ? Math.max(0, screenH() - y - size - (Build.VERSION.SDK_INT >= 30 ? Ui.dp(this, 24) : 0)) : y;
    }
    private boolean wide;
    @Override public void place() {
        if (sheet == null || sheetAt == null || !sheet.isAttachedToWindow()) return;
        if (sheet.carded() != wide) { wide = !wide; where(); Overlay.update(sheet, sheetAt); }      // together with the card itself, so nobody sees it narrow first
        final Sheet s = sheet;
        s.removeCallbacks(settle);
        s.post(settle);
        s.postDelayed(settle, 140);
    }
    private final Runnable settle = new Runnable() { @Override public void run() { if (sheet == null) return; where(); Overlay.update(sheet, sheetAt); sheet.requestLayout(); sheet.invalidate(); } };
    @Override public void drag(int dx, int dy, boolean done) {
        if (sheet == null) return;
        android.content.SharedPreferences p = App.get().prefs;
        if (!done) { sheetAt.x += dx; sheetAt.y += low() ? -dy : dy; Overlay.update(sheet, sheetAt); shiftX += dx; shiftY += dy; return; }
        int size = Ui.dp(this, Sheet.ORB), half = screenW() / 2 - size / 2;
        p.edit().putInt("orb_dx", Math.max(-half, Math.min(half, p.getInt("orb_dx", 0) + shiftX))).putInt("orb_y", Math.max(0, Math.min(screenH() - size, p.getInt("orb_y", Ui.dp(this, 2)) + shiftY))).apply();
        shiftX = shiftY = 0;
        sheet.arrange(low());
        place();
        if (words != null) caption(words.getText());
    }
    private int shiftX, shiftY;
    /** Subtitles in a window of their own that lets every touch through. */
    @Override public boolean caption(CharSequence t) {
        if (sheet == null || !canOverlay(this)) return true;
        if (t == null || t.length() == 0 || sheet.carded()) { if (words != null) { Overlay.remove(words); words = null; } return true; }
        int size = Ui.dp(this, Sheet.ORB), y = Math.max(0, App.get().prefs.getInt("orb_y", Ui.dp(this, 2)));
        if (words == null) {
            TextView v = Ui.text(Overlay.context(), "", 17, Night.TEXT, false);
            Sheet.dress(v);
            v.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
            wordsAt = Overlay.params(-2, -2, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE);
            wordsAt.alpha = VeyroAccess.on != null || Build.VERSION.SDK_INT < 31 ? .92f : .8f;      // Android lets touches through see-through windows only
            wordsAt.gravity = (low() ? Gravity.BOTTOM : Gravity.TOP) | Gravity.CENTER_HORIZONTAL;
            wordsAt.y = low() ? Math.max(0, screenH() - y + Ui.dp(this, 4)) : y + size;
            v.setText(t);
            if (hidden) v.setVisibility(View.INVISIBLE);
            if (Overlay.add(v, wordsAt)) words = v;
        } else {
            words.setText(t);
            int g = (low() ? Gravity.BOTTOM : Gravity.TOP) | Gravity.CENTER_HORIZONTAL, at = low() ? Math.max(0, screenH() - y + Ui.dp(this, 4)) : y + size;
            if (wordsAt.gravity != g || wordsAt.y != at) { wordsAt.gravity = g; wordsAt.y = at; Overlay.update(words, wordsAt); }
        }
        return true;
    }
    @Override public void close() {
        if (sheet == null) return;
        if (sheet.working()) Job.halt();
        final Sheet s = sheet;
        sheet = null;
        left = s.orb;                                                                     // the timer grows out of it when a round has begun
        leftAt = android.os.SystemClock.uptimeMillis();
        s.shut();
        if (words != null) { Overlay.remove(words); words = null; }
        Overlay.remove(s);
        shownAt = android.os.SystemClock.uptimeMillis();
        Web.covered(false);
        ear();
        refresh();
        if (bubble != null) { orb.like(s.orb); orb.setPalette("idle"); orb.hop(); }
        if (!App.get().ready() && !App.get().focus.status().active) App.MAIN.post(new Runnable() { @Override public void run() { update(Companion.this); } });
    }
    @Override public void typing(boolean on) {
        if (sheet == null) return;
        if (on) sheetAt.flags &= ~WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE; else sheetAt.flags |= WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE;
        sheet.arrange(low());
        where();
        Overlay.update(sheet, sheetAt);
    }

    /** You tapped the orb. Whatever Android thinks of it, something happens right away. */
    private void listen() {
        showSheet();
        if (sheet == null) { needMic(); return; }
        if (!Voice.allowed(this)) { needMic(); return; }
        if (mic) { sheet.hear(); return; }
        tried = false;                                                                    // the bar is on the screen, so the microphone can be asked for again
        App.MAIN.postDelayed(new Runnable() { @Override public void run() {
            if (sheet == null) return;
            waiting = new Runnable() { @Override public void run() { if (sheet == null) return; if (mic) sheet.hear(); else needMic(); } };
            update(Companion.this);
        } }, 280);
    }
    /** No microphone from here: our own page gets it, and if the phone's maker keeps that page closed too, it says what to do. */
    @Override public void needMic() {
        final boolean allowed = Voice.allowed(this);
        try { startActivity(new Intent(this, TalkActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); } catch (RuntimeException e) { android.util.Log.w("Veyro", "Couldn't come to the front", e); }
        App.MAIN.postDelayed(new Runnable() { @Override public void run() {
            if (me == null || TalkActivity.visible || MainActivity.visible || mic || sheet == null || Talk.busy()) return;
            sheet.ended("mic", allowed ? "Android is keeping the microphone from me right now. Pull down your notifications and tap Talk on Veyro's line, or open Veyro once." : "I need the microphone to hear you. Open Veyro and allow it.");
        } }, 1400);
    }

    /** Worker thread: touches meant for the app underneath go through our own windows. */
    static void through(final boolean on) { set(new Runnable() { @Override public void run() {
        if (me == null) return;
        int f = WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        if (me.sheet != null) { me.sheetAt.flags = on ? me.sheetAt.flags | f : me.sheetAt.flags & ~f; Overlay.update(me.sheet, me.sheetAt); }
        if (me.island != null) { me.islandAt.flags = on ? me.islandAt.flags | f : me.islandAt.flags & ~f; Overlay.update(me.island, me.islandAt); }
        if (me.bubble != null) { me.bubbleAt.flags = on ? me.bubbleAt.flags | f : me.bubbleAt.flags & ~f; Overlay.update(me.bubble, me.bubbleAt); }
    } }); }
    /** Worker thread: out of the picture while the screen is photographed. Not in a conversation, where the bar would keep blinking. */
    static void hide(boolean on) { if (!on || !Talk.busy()) vanish(on); }
    static void vanish(final boolean on) { set(new Runnable() { @Override public void run() {
        if (me == null) return;
        me.hidden = on;
        if (me.words != null) me.words.setVisibility(on ? View.INVISIBLE : View.VISIBLE);
        if (me.sheet != null) me.sheet.setVisibility(on ? View.INVISIBLE : View.VISIBLE);
        if (me.bubble != null) me.bubble.setVisibility(on ? View.INVISIBLE : View.VISIBLE);
        if (me.island != null) me.island.setVisibility(on ? View.INVISIBLE : View.VISIBLE);
    } }); }
    private static void set(final Runnable r) {
        final java.util.concurrent.CountDownLatch l = new java.util.concurrent.CountDownLatch(1);
        App.MAIN.post(new Runnable() { @Override public void run() { r.run(); l.countDown(); } });
        try { l.await(1, java.util.concurrent.TimeUnit.SECONDS); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
    }

    // ---------------------------------------------------------------- the cover over a blocked app
    private int why = -1;
    private void cover(boolean on, int rule, FocusEngine.Status s) {
        if (!on || !covering.equals(front) || why != rule) { if (cover != null) { Overlay.remove(cover); cover = null; } covering = ""; }
        if (!on || cover != null) return;
        why = rule;
        final App a = App.get();
        String app = a.apps.name(front), head, note, yes;
        Runnable go = null;
        View.OnClickListener more = null;
        if (rule == Limits.NIGHT) { head = "It's sleep time"; note = app + " opens again at " + Doer.pretty(a.limits.sleepTo()) + (endless(front) ? ". The reels will still be there." : ". It can wait until then."); yes = "Good night"; }
        else if (rule == Limits.EARN) { head = "Earn it first"; note = "25 minutes of study give you 5 minutes of " + app + "."; yes = "Start 25 minutes"; go = () -> { try { a.focus.start(25, null, null); } catch (in.veyro.core.Refused ignored) { } }; }
        else if (rule == Limits.SPENT) { head = "That's all for today"; note = "Your " + a.limits.daily() + " minutes of reels are used up."; yes = "Close"; more = v -> { if (a.limits.more()) cover(false, 0, null); else ((TextView) v).setText("That was already the second time today"); }; }
        else { head = app + " is closed"; note = (s.active ? FocusEngine.mins(s.left) + " of focus left." : "Productive mode is on.") + (s.task.isEmpty() ? "" : "\nYou're working on: " + s.task); yes = "Back to work"; if (front.equals(Skills.YT)) more = v -> { leave(); Tube.search(""); }; }
        android.widget.FrameLayout f = new android.widget.FrameLayout(this);
        SkyView sky = new SkyView(this);
        sky.show(300, 165, rule == Limits.NIGHT ? 0 : -1);
        f.addView(sky, new android.widget.FrameLayout.LayoutParams(-1, -1));
        LinearLayout l = Ui.column(this);
        l.setGravity(Gravity.CENTER_HORIZONTAL);
        l.setPadding(Ui.dp(this, 28), Ui.dp(this, 74), Ui.dp(this, 28), Ui.dp(this, 48));
        l.addView(new OrbView(this), new LinearLayout.LayoutParams(Ui.dp(this, 210), Ui.dp(this, 210)));
        TextView t = Ui.text(this, head, 30, Night.TEXT, true);
        t.setGravity(Gravity.CENTER);
        l.addView(t, Ui.wide(this, 122));
        TextView d = Ui.text(this, note, 17, 0xffc9d3ee, false);
        d.setGravity(Gravity.CENTER);
        l.addView(d, Ui.wide(this, 10));
        View gap = new View(this);
        l.addView(gap, new LinearLayout.LayoutParams(1, 0, 1));
        final Runnable then = go;
        l.addView(Ui.button(this, yes, true, v -> { leave(); if (then != null) then.run(); }), Ui.wide(this, 24));
        if (more != null) l.addView(Ui.button(this, rule == Limits.SPENT ? "5 more minutes" : "Study YouTube instead", false, more), Ui.wide(this, 10));
        f.addView(l, new android.widget.FrameLayout.LayoutParams(-1, -1));
        WindowManager.LayoutParams p = Overlay.params(-1, -1, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS);
        Overlay.edges(p);
        if (!Overlay.add(f, p)) return;
        cover = f;
        covering = front;
        Doer.media(this, android.view.KeyEvent.KEYCODE_MEDIA_PAUSE);                      // no sound from behind the cover
    }
    private void leave() { front = ""; VeyroAccess.front = ""; home(); cover(false, 0, null); }

    // ---------------------------------------------------------------- the focus timer, in the orb's place
    private void island(FocusEngine.Status s) {
        boolean room = !MainActivity.visible && !TalkActivity.visible && !Web.front && !Tube.front && cover == null && sheet == null;
        if (island != null && !s.active && !island.leaving && room) { island.leave(finished); finished = false; return; }
        if (!room || (!s.active && (island == null || !island.leaving))) { if (island != null) { Overlay.remove(island); island = null; } if (!s.active) finished = false; return; }
        if (island != null) { if (!island.leaving) island.tick(); return; }
        if (!s.active) return;
        final int w = Ui.dp(this, Island.WIDE), h = Ui.dp(this, Island.HIGH), dx = App.get().prefs.getInt("orb_dx", 0), half = screenW() / 2 - w / 2;
        final Island n = new Island(this, new Island.Host() {
            @Override public void talk() { listen(); }
            @Override public void gone() { if (island != null) { Overlay.remove(island); island = null; } if (me != null) refresh(); }
            @Override public void place(boolean open) {
                if (island == null) return;
                islandAt.width = open ? Math.min(screenW() - Ui.dp(Companion.this, 20), Ui.dp(Companion.this, Island.CARD)) : w;
                islandAt.height = open ? -2 : h;
                islandAt.x = open ? 0 : Math.max(-half, Math.min(half, App.get().prefs.getInt("orb_dx", 0)));
                boolean low = App.get().prefs.getInt("orb_y", 0) > screenH() * .6f;
                islandAt.y = Math.max(0, open && low ? screenH() - Ui.dp(Companion.this, 300) : App.get().prefs.getInt("orb_y", Ui.dp(Companion.this, 2)) + (open ? Ui.dp(Companion.this, 14) : 0));
                Overlay.update(island, islandAt);
            }
        }, bubble != null ? orb : left != null && android.os.SystemClock.uptimeMillis() - leftAt < 2500 ? left : null);
        left = null;
        islandAt = Overlay.params(w, h, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS | WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH);
        islandAt.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        islandAt.x = Math.max(-half, Math.min(half, dx));
        islandAt.y = Math.max(0, Math.min(screenH() - h, App.get().prefs.getInt("orb_y", Ui.dp(this, 2))));
        n.setOnTouchListener(new Grip(null) {
            private int at = islandAt.x;
            @Override void tap() { n.tap(); }
            @Override void hold() { App.open(Companion.this, "focus"); }
            @Override void move(int x, int y) { if (n.open) return; at += x; islandAt.x = Math.abs(at) < Ui.dp(Companion.this, 26) ? 0 : at; islandAt.y = Math.max(0, islandAt.y + y); if (island != null) Overlay.update(island, islandAt); }
            @Override void drop() { if (n.open) return; int o = screenW() / 2 - Ui.dp(Companion.this, Sheet.ORB) / 2; at = Math.max(-half, Math.min(half, islandAt.x)); App.get().prefs.edit().putInt("orb_dx", Math.max(-o, Math.min(o, islandAt.x))).putInt("orb_y", Math.min(screenH() - h, islandAt.y)).apply(); }
            @Override void outside() { n.fold(); }
        });
        if (hidden) n.setVisibility(View.INVISIBLE);
        if (bubble != null) { Overlay.remove(bubble); bubble = null; }
        if (!Overlay.add(n, islandAt)) return;
        island = n;
        shownAt = android.os.SystemClock.uptimeMillis();
        if (!mic && !tried) { App.MAIN.removeCallbacks(again); App.MAIN.postDelayed(again, 600); }
    }
    private static boolean finished;
    /** The last round ran to its end, so the timer says goodbye with a tick. */
    static void complete() { finished = true; }
    static boolean timer() { return me != null && me.island != null; }
    static Island island() { return me == null ? null : me.island; }

    /** Runs it while a window of ours has the focus: Android only shows the clipboard to whoever you're typing in. */
    static void focused(final Runnable r) {
        if (me == null || me.sheet == null || MainActivity.visible || Web.front || me.sheet.typing()) { r.run(); return; }
        final Companion c = me;
        c.sheetAt.flags &= ~WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE;
        Overlay.update(c.sheet, c.sheetAt);
        App.MAIN.postDelayed(() -> { r.run(); if (c.sheet != null && !c.sheet.typing()) { c.sheetAt.flags |= WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE; Overlay.update(c.sheet, c.sheetAt); } }, 350);
    }

    // ---------------------------------------------------------------- the floating orb
    private void bubble(boolean on) {
        on = on && !MainActivity.visible && !TalkActivity.visible && !Web.front && !Tube.front && cover == null && sheet == null;
        if (!on) { if (bubble != null) { Overlay.remove(bubble); bubble = null; } return; }
        if (bubble == null) makeBubble();
    }

    private boolean makeBubble() {
        final LinearLayout b = new LinearLayout(this);
        b.setGravity(Gravity.CENTER_VERTICAL);
        b.setContentDescription("Talk to Veyro");
        b.setDefaultFocusHighlightEnabled(false);
        orb = new OrbView(this);
        orb.calmly = true;
        int size = Ui.dp(this, Sheet.ORB);
        b.addView(orb, new LinearLayout.LayoutParams(size, size));
        final WindowManager.LayoutParams p = Overlay.params(-2, -2, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS);
        p.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;                              // in the middle until you drag it somewhere else
        final android.content.SharedPreferences prefs = App.get().prefs;
        final int half = screenW() / 2 - size / 2;
        p.x = Math.max(-half, Math.min(half, prefs.getInt("orb_dx", 0)));
        p.y = Math.max(0, Math.min(screenH() - size, prefs.getInt("orb_y", Ui.dp(this, 2))));
        b.setOnTouchListener(new Grip(orb) {
            private int dx = p.x;
            @Override void tap() { b.performClick(); }
            @Override void hold() { App.open(Companion.this, "home"); }
            @Override void move(int x, int y) {
                dx += x;
                p.x = Math.abs(dx) < Ui.dp(Companion.this, 26) ? 0 : dx;                  // snaps to the middle
                p.y = Math.max(0, p.y + y);
                if (bubble != null) Overlay.update(bubble, p);
            }
            @Override void drop() {
                dx = p.x = Math.max(-half, Math.min(half, p.x));
                p.y = Math.min(screenH() - Ui.dp(Companion.this, Sheet.ORB), p.y);
                if (bubble != null) Overlay.update(bubble, p);
                prefs.edit().putInt("orb_dx", p.x).putInt("orb_y", p.y).apply();
            }
        });
        b.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { listen(); } });
        if (hidden) b.setVisibility(View.INVISIBLE);
        if (!Overlay.add(b, p)) return false;
        bubble = b;
        bubbleAt = p;
        shownAt = android.os.SystemClock.uptimeMillis();
        if (!mic && !tried) { App.MAIN.removeCallbacks(again); App.MAIN.postDelayed(again, 600); }
        return true;
    }

    /** You left the page in the middle of a conversation: it comes along. */
    static void carry(Context c) { final Talk t = Talk.on(); if (t != null && t.stage() instanceof HomePage) carry(c, t.stage(), ((HomePage) t.stage())::leave); else if (t != null && t.stage() instanceof QuizPage) carry(c, t.stage(), null); }
    static void carry(Context c, final Talk.Stage from, final Runnable let) {
        final Talk t = Talk.on();
        if (t == null || t.stage() != from) return;
        if (canOverlay(c)) open(c, () -> { Talk x = Talk.on(); if (x != null && x.stage() == from && sheet() != null) { sheet().adopt(x); from.left(); if (let != null) let.run(); } });
        else if (!Job.running && !MainActivity.visible) t.end();
    }
    /** Our own screens came or went: show or hide the floating orb at once. */
    static void screens(Context c) {
        if (!MainActivity.visible) carry(c);
        if (App.get().ready() || App.get().focus.status().active || open() || App.get().limits.any()) update(c); }

    @Override public void onDestroy() {
        ticking = false;
        me = null;
        App.MAIN.removeCallbacks(tick);
        App.MAIN.removeCallbacks(listenAgain);
        unregisterReceiver(screen);
        if (wake != null) wake.close();
        if (sheet != null) { sheet.shut(); Overlay.remove(sheet); }
        if (cover != null) Overlay.remove(cover);
        if (bubble != null) Overlay.remove(bubble);
        if (island != null) Overlay.remove(island);
        if (words != null) Overlay.remove(words);
        App.MAIN.removeCallbacks(again);
        covering = "";
        super.onDestroy();
    }
}
