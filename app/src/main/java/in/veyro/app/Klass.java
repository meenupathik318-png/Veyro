package in.veyro.app;

import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.media.AudioManager;
import in.veyro.core.FocusEngine;
import in.veyro.core.Refused;
import java.util.Arrays;

/** Class mode: the phone is quiet and the distracting apps stay closed until the bell. Then it asks for the homework while you still remember it. */
final class Klass {
    private Klass() {}
    static final String NAME = "Class";
    static String start(int minutes) {
        FocusEngine.Status s = App.get().focus.start(Math.max(5, Math.min(480, minutes)), null, Arrays.asList(NAME));
        String closed = Learn.closed(), quiet = App.get().getSystemService(NotificationManager.class).isNotificationPolicyAccessGranted() ? "Your phone is quiet" : App.get().getSystemService(AudioManager.class).getRingerMode() != AudioManager.RINGER_MODE_NORMAL ? "Your phone won't ring" : "";
        if (!closed.isEmpty()) quiet += (quiet.isEmpty() ? "" : ", and ") + closed + (closed.contains(",") || closed.contains(" and ") ? " are" : " is") + " closed";
        return "Class mode for " + FocusEngine.mins(s.total) + "." + (quiet.isEmpty() ? "" : " " + quiet + ".") + Doer.blockNote(App.get());
    }
    /** days like 0,1,2 with Monday 0. */
    static String weekly(String days, String from, String until) {
        int a = minute(from), b = minute(until);
        if (a < 0 || b <= a) throw new Refused("From when to when is your class?");
        App.get().focus.addSchedule(days, from, b - a, FocusEngine.SINGLE, null, NAME);
        return "Noted. Class mode starts by itself at " + Doer.pretty(from) + " and ends at " + Doer.pretty(until) + ".";
    }
    static int minute(String t) { return t.matches("(?:[01]\\d|2[0-3]):[0-5]\\d") ? Integer.parseInt(t.substring(0, 2)) * 60 + Integer.parseInt(t.substring(3)) : -1; }

    /** Called for everything that happens to the timer. */
    static void onFocus(Context c, String event) {
        App a = App.get();
        AudioManager m = c.getSystemService(AudioManager.class);
        NotificationManager n = c.getSystemService(NotificationManager.class);
        boolean mine = false;
        for (java.util.Map<String, Object> t : a.focus.status().tasks) mine |= NAME.equals(t.get("text"));
        if (event.equals("started") && mine) {
            a.prefs.edit().putInt("class_ringer", m.getRingerMode()).putInt("class_filter", n.getCurrentInterruptionFilter()).apply();
            try { if (n.isNotificationPolicyAccessGranted()) n.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY); else if (m.getRingerMode() == AudioManager.RINGER_MODE_NORMAL && c.getSystemService(android.os.Vibrator.class).hasVibrator()) m.setRingerMode(AudioManager.RINGER_MODE_VIBRATE); } catch (SecurityException ignored) { }
        } else if ((event.equals("completed") || event.equals("ended")) && a.prefs.contains("class_ringer")) {
            try { if (n.isNotificationPolicyAccessGranted()) n.setInterruptionFilter(Math.max(1, a.prefs.getInt("class_filter", 1))); else if (m.getRingerMode() == AudioManager.RINGER_MODE_VIBRATE) m.setRingerMode(a.prefs.getInt("class_ringer", AudioManager.RINGER_MODE_NORMAL)); } catch (SecurityException | IllegalArgumentException ignored) { }
            a.prefs.edit().remove("class_ringer").remove("class_filter").apply();
            a.focus.dropTask(NAME);
            Alarms.channels(c);
            Learn.mode("off", "");
            PendingIntent talk = PendingIntent.getForegroundService(c, 23, new Intent(c, Companion.class).setAction("talk"), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
            n.notify(7, new Notification.Builder(c, Alarms.LOUD).setSmallIcon(R.drawable.ic_cloud).setContentTitle("Class is over").setContentText("Any homework? Tell me now, and I'll remind you.").setAutoCancel(true).setContentIntent(Alarms.opens(c, "homework"))
                    .addAction(new Notification.Action.Builder(android.graphics.drawable.Icon.createWithResource(c, R.drawable.ic_mic), "Tell Veyro", talk).build()).build());
        }
    }
}
