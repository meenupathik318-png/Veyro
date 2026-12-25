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
import android.graphics.PixelFormat;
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
 * Runs only during a focus session or while the floating orb is on. It shows the timer, and during focus it looks once a second at which app is in
 * front, covering the ones on your block list. With the screen off it does nothing.
 */
public final class Companion extends Service {
    private WindowManager windows;
    private View cover;
    private LinearLayout bubble;
    private OrbView orb;
    private TextView time;
    private String front = "";
    private long looked;
    private boolean ticking;
    private int seconds;
    /** The app being covered right now, "" for none. */
    static String covering = "";

    static boolean canOverlay(Context c) { return Settings.canDrawOverlays(c); }
    static boolean canSeeApps(Context c) {
        AppOpsManager m = c.getSystemService(AppOpsManager.class);
        int mode = m.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), c.getPackageName());
        return mode == AppOpsManager.MODE_ALLOWED;
    }

    /** Start, refresh or stop, whichever fits now. */
    static void update(Context c) {
        App a = App.get();
        SiteGuard.update(c);
        boolean wanted = a.focus.status().active || (a.focus.status().blocking && (!a.focus.blockedApps().isEmpty() || a.prefs.getBoolean("block_sites", false))) || (a.bubble() && canOverlay(c));
        Intent i = new Intent(c, Companion.class);
        try {
            if (wanted) c.startForegroundService(i); else c.stopService(i);
        } catch (RuntimeException e) { android.util.Log.w("Veyro", "Timer service couldn't start now", e); }      // Android refused a background start; the alarm still rings
    }

    @Override public IBinder onBind(Intent i) { return null; }

    @Override public void onCreate() {
        super.onCreate();
        windows = getSystemService(WindowManager.class);
        IntentFilter f = new IntentFilter(Intent.ACTION_SCREEN_ON);
        f.addAction(Intent.ACTION_SCREEN_OFF);
        registerReceiver(screen, f);
    }

    @Override public int onStartCommand(Intent i, int flags, int id) {
        Notification n = notification();
        if (Build.VERSION.SDK_INT >= 34) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE); else startForeground(1, n);
        if (looked == 0) looked = System.currentTimeMillis() - 3_600_000;                 // which app was already open when we started
        if (!ticking) { ticking = true; tick.run(); } else refresh();
        return START_STICKY;
    }

    private Notification notification() {
        Alarms.channels(this);
        FocusEngine.Status s = App.get().focus.status();
        Notification.Builder b = new Notification.Builder(this, Alarms.QUIET).setSmallIcon(R.drawable.ic_cloud).setOngoing(true).setOnlyAlertOnce(true).setContentIntent(Alarms.opens(this, s.active ? "focus" : "home"));
        if (Build.VERSION.SDK_INT >= 31) b.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE);      // or Android waits ten seconds
        if (!s.active) return b.setContentTitle(s.blocking ? "Productivity mode is on" : "Veyro is ready").setContentText(s.blocking ? "Your blocked apps stay closed." : "Tap the floating orb to talk.").setShowWhen(false).build();
        String title = s.paused ? "Paused" : s.onBreak() ? "Break" : s.strict.equals(FocusEngine.HARD) ? "Hard focus" : "Focus";
        b.setContentTitle(title + (s.cycles > 1 ? " · round " + s.cycle + " of " + s.cycles : "")).setContentText(s.task.isEmpty() ? "Tap to open" : s.task);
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
            if (++seconds % 30 == 0 && App.get().focus.status().active) App.get().pc.soon(false);
            boolean busy = App.get().focus.status().active || App.get().focus.status().blocking;
            if (getSystemService(PowerManager.class).isInteractive() && busy) App.MAIN.postDelayed(this, 1000); else ticking = false;
        }
    };
    private final BroadcastReceiver screen = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            App.MAIN.removeCallbacks(tick);
            ticking = Intent.ACTION_SCREEN_ON.equals(i.getAction());
            if (ticking) tick.run();
        }
    };

    private void refresh() {
        App a = App.get();
        a.focus.tick();
        FocusEngine.Status s = a.focus.status();
        boolean seen = canSeeApps(this);
        if (seen && s.blocking) look();
        boolean block = seen && s.blocking && a.focus.blockedApps().contains(front) && !a.apps.untouchable().contains(front);
        if (canOverlay(this)) { cover(block, s); bubble(a.bubble() || s.active, s); } else { cover(false, s); bubble(false, s); }
        if (block && !canOverlay(this)) home();
    }

    /** Which app came to the front last. */
    private void look() {
        long now = System.currentTimeMillis();
        UsageEvents events = getSystemService(UsageStatsManager.class).queryEvents(looked, now);
        UsageEvents.Event e = new UsageEvents.Event();
        while (events != null && events.hasNextEvent()) {
            events.getNextEvent(e);
            if (e.getEventType() == UsageEvents.Event.MOVE_TO_FOREGROUND) front = e.getPackageName();
        }
        looked = now - 1500;                                                              // events can arrive a little late
    }

    void home() { startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); }

    // ---------------------------------------------------------------- the cover over a blocked app
    private void cover(boolean on, FocusEngine.Status s) {
        if (!on || !covering.equals(front)) { if (cover != null) { windows.removeView(cover); cover = null; } covering = ""; }
        if (!on || cover != null) return;
        covering = front;
        LinearLayout l = Ui.column(this);
        l.setGravity(Gravity.CENTER);
        l.setBackgroundColor(Ui.BG);
        l.setPadding(Ui.dp(this, 32), Ui.dp(this, 48), Ui.dp(this, 32), Ui.dp(this, 48));
        OrbView o = new OrbView(this);
        o.setPalette("idle");
        l.addView(o, new LinearLayout.LayoutParams(Ui.dp(this, 150), Ui.dp(this, 150)));
        TextView t = Ui.text(this, App.get().apps.name(front) + " is blocked", 24, Ui.TEXT, true);
        t.setGravity(Gravity.CENTER);
        l.addView(t, Ui.wide(this, 20));
        TextView d = Ui.text(this, (s.active ? FocusEngine.mins(s.left) + " of focus left." : "Productivity mode is on.") + (s.task.isEmpty() ? "" : "\nYou're working on: " + s.task), 16, Ui.MUTED, false);
        d.setGravity(Gravity.CENTER);
        l.addView(d, Ui.wide(this, 10));
        l.addView(Ui.button(this, "Back to work", true, new View.OnClickListener() { @Override public void onClick(View v) { front = ""; home(); cover(false, null); } }), Ui.wide(this, 32));
        WindowManager.LayoutParams p = params(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS);
        if (Build.VERSION.SDK_INT >= 30) { p.setFitInsetsTypes(0); p.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS; }
        windows.addView(l, p);
        cover = l;
        Doer.media(this, android.view.KeyEvent.KEYCODE_MEDIA_PAUSE);                      // no sound from behind the cover
    }

    private static WindowManager.LayoutParams params(int w, int h, int flags) { return new WindowManager.LayoutParams(w, h, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, flags, PixelFormat.TRANSLUCENT); }

    // ---------------------------------------------------------------- the floating orb, with the time during focus
    private void bubble(boolean on, FocusEngine.Status s) {
        on = on && !MainActivity.visible && !TalkActivity.visible && cover == null;
        if (!on) { if (bubble != null) { windows.removeView(bubble); bubble = null; } return; }
        if (bubble == null) makeBubble();
        orb.setPalette(s.onBreak() ? "speaking" : s.strict.equals(FocusEngine.HARD) && s.active ? "error" : "idle");
        time.setVisibility(s.active ? View.VISIBLE : View.GONE);
        if (s.active) time.setText(s.paused ? "Paused" : clock(s.left));
    }

    private void makeBubble() {
        bubble = new LinearLayout(this);
        bubble.setGravity(Gravity.CENTER_VERTICAL);
        bubble.setContentDescription("Talk to Veyro");
        bubble.setBackground(Ui.round(0xe616161a, Ui.dp(this, 30), Ui.LINE));
        orb = new OrbView(this);
        orb.still = true;
        int size = Ui.dp(this, 48);
        bubble.addView(orb, new LinearLayout.LayoutParams(size, size));
        time = Ui.text(this, "", 16, Ui.TEXT, true);
        time.setFontFeatureSettings("tnum");
        time.setPadding(Ui.dp(this, 2), 0, Ui.dp(this, 14), 0);
        bubble.addView(time);
        final WindowManager.LayoutParams p = params(WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE);
        p.gravity = Gravity.TOP | Gravity.START;
        final android.content.SharedPreferences prefs = App.get().prefs;
        p.x = prefs.getInt("bubble_x", (getResources().getDisplayMetrics().widthPixels - Ui.dp(this, 120)) / 2);
        p.y = prefs.getInt("bubble_y", Ui.dp(this, 8));
        bubble.setOnTouchListener(new View.OnTouchListener() {
            float x0, y0; int px, py; boolean moved;
            @Override public boolean onTouch(View v, MotionEvent e) {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN: x0 = e.getRawX(); y0 = e.getRawY(); px = p.x; py = p.y; moved = false; return true;
                    case MotionEvent.ACTION_MOVE:
                        float dx = e.getRawX() - x0, dy = e.getRawY() - y0;
                        if (!moved && Math.hypot(dx, dy) < ViewConfiguration.get(Companion.this).getScaledTouchSlop()) return true;
                        moved = true;
                        p.x = px + (int) dx; p.y = Math.max(0, py + (int) dy);
                        if (bubble != null) windows.updateViewLayout(bubble, p);
                        return true;
                    case MotionEvent.ACTION_UP:
                        if (moved) prefs.edit().putInt("bubble_x", p.x).putInt("bubble_y", p.y).apply(); else v.performClick();
                        return true;
                    default: return false;
                }
            }
        });
        bubble.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { startActivity(new Intent(Companion.this, TalkActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); } });
        windows.addView(bubble, p);
    }

    /** Our own screens came or went: show or hide the floating orb at once. */
    static void screens(Context c) { if (App.get().bubble() || App.get().focus.status().active) update(c); }

    @Override public void onDestroy() {
        ticking = false;
        App.MAIN.removeCallbacks(tick);
        unregisterReceiver(screen);
        if (cover != null) windows.removeView(cover);
        if (bubble != null) windows.removeView(bubble);
        cover = null;
        covering = "";
        bubble = null;
        super.onDestroy();
    }
}
