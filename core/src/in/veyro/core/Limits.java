package in.veyro.core;

import java.io.File;
import java.util.Calendar;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Rules for reels and other endless apps outside a focus round: a limit for the day, minutes you have to earn by studying, and a time to sleep.
 * 25 minutes of study earn 5 minutes. Hard limits can't be loosened while they hold.
 */
public final class Limits {
    public static final int FREE = 0, SPENT = 1, EARN = 2, NIGHT = 3;
    static final int RATE = 5, MOST = 3600;
    private final File file;
    private final Understander.Clock clock;
    private final Map<String, Object> s;

    public Limits(File file, Understander.Clock clock) { this.file = file; this.clock = clock; s = new LinkedHashMap<>(Files.read(file)); }
    private void save() { Files.write(file, s); }
    private long n(String k) { return Json.num(s, k, 0); }
    private void day() { long d = Study.day(clock.now()); if (n("day") != d) { s.put("day", d); s.put("used", 0L); s.put("extra", 0L); } }

    /** Minutes a day, 0 for no limit. */
    public synchronized int daily() { return (int) n("limit"); }
    public synchronized void daily(int minutes) { s.put("limit", (long) Math.max(0, Math.min(600, minutes))); save(); }
    public synchronized boolean earns() { return Json.bool(s, "earn", false); }
    public synchronized void earns(boolean on) { s.put("earn", on); save(); }
    /** Seconds in the bank. */
    public synchronized int bank() { return (int) n("bank"); }
    public synchronized int usedToday() { day(); return (int) n("used"); }

    /** "22:30" and "06:00", or "" for no sleep time. */
    public synchronized String sleepFrom() { return Json.str(s, "from", ""); }
    public synchronized String sleepTo() { return Json.str(s, "to", "06:00"); }
    public synchronized void sleep(String from, String to) {
        if (!from.isEmpty() && (!from.matches("(?:[01]\\d|2[0-3]):[0-5]\\d") || !to.matches("(?:[01]\\d|2[0-3]):[0-5]\\d") || from.equals(to))) throw new Refused("When should it start, and when should it end?");
        s.put("from", from); if (!from.isEmpty()) s.put("to", to);
        save();
    }
    private static int min(String t) { return Integer.parseInt(t.substring(0, 2)) * 60 + Integer.parseInt(t.substring(3)); }
    public synchronized boolean night() {
        String from = sleepFrom();
        if (from.isEmpty()) return false;
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(clock.now());
        int t = c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE), a = min(from), b = min(sleepTo());
        return a < b ? t >= a && t < b : t >= a || t < b;
    }

    public synchronized boolean any() { return daily() > 0 || earns() || !sleepFrom().isEmpty(); }
    /** May an endless app be open right now? */
    public synchronized int check() {
        day();
        if (night()) return NIGHT;
        if (earns() && bank() <= 0) return EARN;
        if (daily() > 0 && n("used") >= daily() * 60L + n("extra")) return SPENT;
        return FREE;
    }
    /** Seconds until it closes, -1 for never. */
    public synchronized int left() {
        day();
        long a = daily() > 0 ? daily() * 60L + n("extra") - n("used") : Long.MAX_VALUE, b = earns() ? n("bank") : Long.MAX_VALUE, m = Math.min(a, b);
        return m == Long.MAX_VALUE ? -1 : (int) Math.max(0, m);
    }
    /** An endless app was open for this long. */
    public synchronized void used(int seconds) {
        if (seconds <= 0) return;
        day();
        s.put("used", n("used") + seconds);
        if (earns()) s.put("bank", Math.max(0, n("bank") - seconds));
        save();
    }
    /** You studied for this long. Returns the seconds you've earned with it. */
    public synchronized int studied(int seconds) {
        int e = seconds / RATE;
        if (e <= 0 || !earns()) return 0;
        s.put("bank", Math.min(MOST, n("bank") + e));
        save();
        return e;
    }
    /** Five more minutes, twice a day at most. */
    public synchronized boolean more() { day(); if (n("extra") >= 600) return false; s.put("extra", n("extra") + 300); save(); return true; }
}
