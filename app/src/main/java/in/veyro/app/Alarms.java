package in.veyro.app;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import in.veyro.core.FocusEngine;
import java.util.List;

/** One alarm for the next thing that has to happen: a timer phase, a reminder or a schedule. Nothing runs in between. */
public final class Alarms extends BroadcastReceiver {
    static final String QUIET = "timer", LOUD = "reminders", PHASE = "phases";

    @Override public void onReceive(Context c, Intent i) { wake(c.getApplicationContext()); }

    static void wake(Context c) {
        App a = App.get();
        a.focus.tick();
        try { a.focus.runDue(); } catch (RuntimeException ignored) { }
        for (String what : a.store.takeDue()) show(c, LOUD, what.hashCode(), "Reminder", what);
        next(c);
        Companion.update(c);
    }

    static void onFocus(Context c, String event) {
        FocusEngine.Status s = App.get().focus.status();
        Klass.onFocus(c, event);
        Mate.onFocus(event);
        if (event.equals("completed")) Companion.complete();
        if (event.equals("completed")) show(c, PHASE, 2, "Focus complete", "Well done. " + FocusEngine.mins(App.get().focus.focusedToday()) + " of focus today.");
        else if (event.equals("phase")) show(c, PHASE, 2, s.onBreak() ? "Break time" : "Back to work", s.onBreak() ? "Rest for " + FocusEngine.mins(s.total) + "." : "Round " + s.cycle + " of " + s.cycles + (s.task.isEmpty() ? "" : ": " + s.task));
        if (!event.equals("tasks")) next(c);
        Companion.update(c);
    }

    /** Sets the alarm for whatever comes first. */
    static void next(Context c) {
        App a = App.get();
        long at = min(a.focus.nextChange(), a.focus.nextSchedule());
        List<Object[]> r = a.store.reminders();
        if (!r.isEmpty()) at = min(at, (Long) r.get(0)[0] * 1000);
        AlarmManager m = c.getSystemService(AlarmManager.class);
        PendingIntent p = PendingIntent.getBroadcast(c, 0, new Intent(c, Alarms.class), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        App.MAIN.removeCallbacks(SOON);
        if (at == 0) { m.cancel(p); return; }
        at = Math.max(at, System.currentTimeMillis() + 200);
        if (at - System.currentTimeMillis() < 600_000) App.MAIN.postDelayed(SOON, at - System.currentTimeMillis() + 30);      // to the second while Veyro is in memory; Android's alarm covers the rest
        if (Build.VERSION.SDK_INT < 31 || m.canScheduleExactAlarms()) m.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, p);
        else m.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, p);
    }
    private static final Runnable SOON = new Runnable() { @Override public void run() { wake(App.get()); } };
    private static long min(long a, long b) { return a == 0 ? b : b == 0 ? a : Math.min(a, b); }

    static void channels(Context c) {
        NotificationManager m = c.getSystemService(NotificationManager.class);
        m.createNotificationChannel(new NotificationChannel(QUIET, "Running timer", NotificationManager.IMPORTANCE_LOW));
        m.createNotificationChannel(new NotificationChannel(PHASE, "Timer finished and breaks", NotificationManager.IMPORTANCE_HIGH));
        m.createNotificationChannel(new NotificationChannel(LOUD, "Reminders", NotificationManager.IMPORTANCE_HIGH));
    }

    static PendingIntent opens(Context c, String page) {
        return PendingIntent.getActivity(c, page.hashCode(), new Intent(c, MainActivity.class).putExtra("page", page).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    static void answer(Context c, String text) {
        channels(c);
        c.getSystemService(NotificationManager.class).notify(4, new Notification.Builder(c, QUIET).setSmallIcon(R.drawable.ic_cloud).setContentTitle("Veyro").setContentText(text).setStyle(new Notification.BigTextStyle().bigText(text))
                .setAutoCancel(true).setContentIntent(opens(c, "home")).build());
    }

    /** Studying paid off: minutes for reels. */
    static void earned(Context c, int seconds) { show(c, PHASE, 6, "You earned " + FocusEngine.mins(seconds), "You have " + FocusEngine.mins(App.get().limits.bank()) + " for " + Learn.endless() + "."); }

    static void together(Context c, in.veyro.core.Room.Friend f) { show(c, PHASE, 8, "You both did it", (f.name.isEmpty() ? "Your friend" : f.name) + " finished too. " + (f.streak > 1 ? f.streak + " days in a row together." : "That's day one together.")); }

    private static void show(Context c, String channel, int id, String title, String text) {
        channels(c);
        c.getSystemService(NotificationManager.class).notify(id, new Notification.Builder(c, channel).setSmallIcon(R.drawable.ic_cloud).setContentTitle(title).setContentText(text)
                .setStyle(new Notification.BigTextStyle().bigText(text)).setAutoCancel(true).setCategory(Notification.CATEGORY_REMINDER).setContentIntent(opens(c, channel.equals(LOUD) ? "home" : "focus")).build());
    }
}
