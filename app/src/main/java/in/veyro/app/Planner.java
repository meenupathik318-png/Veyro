package in.veyro.app;

import android.Manifest;
import android.content.ContentResolver;
import android.content.ContentUris;
import android.content.ContentValues;
import android.database.Cursor;
import android.net.Uri;
import android.provider.CalendarContract.Calendars;
import android.provider.CalendarContract.Events;
import android.provider.CalendarContract.Reminders;
import in.veyro.core.Refused;
import in.veyro.core.Study;
import java.util.TimeZone;

/** Puts the study plan into your own calendar, each step with a reminder. Doing it again replaces the old steps. */
final class Planner {
    private Planner() {}
    static boolean allowed() { return App.get().checkSelfPermission(Manifest.permission.WRITE_CALENDAR) == 0 && App.get().checkSelfPermission(Manifest.permission.READ_CALENDAR) == 0; }

    /** Worker thread. */
    static String calendar() {
        App a = App.get();
        Study s = a.study;
        if (s.exams().isEmpty()) throw new Refused("There's no plan yet. Tell me the subject, the date and the chapters.");
        if (!allowed()) {
            App.MAIN.post(() -> { App.open(a, "exams"); App.MAIN.postDelayed(MainActivity::askCalendar, 700); });
            for (int i = 0; i < 120 && !allowed(); i++) Hands.rest(250);
            if (!allowed()) throw new Refused("Allow the calendar for Veyro, then ask again.");
        }
        ContentResolver r = a.getContentResolver();
        long id = -1; String name = "";
        try (Cursor c = r.query(Calendars.CONTENT_URI, new String[]{Calendars._ID, Calendars.CALENDAR_DISPLAY_NAME, Calendars.ACCOUNT_TYPE, Calendars.IS_PRIMARY, Calendars.CALENDAR_ACCESS_LEVEL}, null, null, null)) {
            int best = 0;
            while (c != null && c.moveToNext()) {
                if (c.getInt(4) < Calendars.CAL_ACCESS_CONTRIBUTOR) continue;
                int k = 1 + ("com.google".equals(c.getString(2)) ? 4 : 0) + (c.getInt(3) == 1 ? 2 : 0);
                if (k > best) { best = k; id = c.getLong(0); name = c.getString(1); }
            }
        }
        if (id < 0) throw new Refused("There's no calendar on this phone I can write to. Open Google Calendar once and sign in, then ask again.");
        for (String old : a.prefs.getString("plan_events", "").split(",")) if (!old.isEmpty()) try { r.delete(ContentUris.withAppendedId(Events.CONTENT_URI, Long.parseLong(old)), null, null); } catch (RuntimeException ignored) { }
        StringBuilder made = new StringBuilder();
        String[] t = s.startsAt().split(":");
        long begin = (Integer.parseInt(t[0]) * 60L + Integer.parseInt(t[1])) * 60_000, day = 0, at = 0;
        int n = 0;
        for (Study.Step x : s.plan()) {
            if (x.day != day) { day = x.day; at = Study.start(day) + begin; if (at + x.minutes * 60_000L < System.currentTimeMillis()) at = System.currentTimeMillis() + 15 * 60_000L; }
            made.append(add(r, id, "Study " + x.subject + ": " + x.what, at, at + x.minutes * 60_000L, false, 10)).append(',');
            at += x.minutes * 60_000L + 10 * 60_000L;
            n++;
        }
        for (Study.Exam e : s.exams()) { made.append(add(r, id, e.subject + " exam", e.day * 86_400_000L, (e.day + 1) * 86_400_000L, true, 6 * 60)).append(','); n++; }
        a.prefs.edit().putString("plan_events", made.toString()).apply();
        return n + " entries are in your calendar" + (name.isEmpty() ? "" : " (" + name + ")") + ". Each one reminds you 10 minutes before.";
    }
    private static long add(ContentResolver r, long id, String title, long from, long to, boolean whole, int before) {
        ContentValues v = new ContentValues();
        v.put(Events.CALENDAR_ID, id); v.put(Events.TITLE, title); v.put(Events.DESCRIPTION, "From your study plan in Veyro"); v.put(Events.DTSTART, from); v.put(Events.DTEND, to);
        v.put(Events.EVENT_TIMEZONE, whole ? "UTC" : TimeZone.getDefault().getID()); v.put(Events.ALL_DAY, whole ? 1 : 0); v.put(Events.HAS_ALARM, 1);
        Uri u = r.insert(Events.CONTENT_URI, v);
        if (u == null) throw new Refused("Your calendar didn't take the plan.");
        long e = ContentUris.parseId(u);
        v = new ContentValues();
        v.put(Reminders.EVENT_ID, e); v.put(Reminders.METHOD, Reminders.METHOD_ALERT); v.put(Reminders.MINUTES, before);
        r.insert(Reminders.CONTENT_URI, v);
        return e;
    }
}
