package in.veyro.app;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Intent;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.os.SystemClock;
import in.veyro.core.Act;
import in.veyro.core.Json;
import in.veyro.core.Understander;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Runs on a real or virtual phone: the sentence sets, everyday commands, app blocking, and a picture of every page. */
public final class SelfTest extends Instrumentation {
    private final StringBuilder log = new StringBuilder();
    private int failed;
    private Activity screen;
    private String said;
    private boolean fine;

    @Override public void onCreate(Bundle b) { super.onCreate(b); start(); }

    private void check(String name, boolean ok, Object got) { if (!ok) failed++; log.append(ok ? "ok    " : "FAIL  ").append(name).append(ok ? "" : "  -> " + got).append('\n'); }
    private void rest(int ms) { SystemClock.sleep(ms); }

    private String tell(final String text) {
        said = "";
        runOnMainSync(new Runnable() { @Override public void run() {
            Brain.handle(screen, text, new Brain.Screen() { @Override public void you(String t) { } @Override public void ask() { } @Override public void veyro(String t, boolean ok) { said = t; fine = ok; } });
        } });
        return said;
    }
    private void picture(String name) throws Exception {
        rest(900);
        Bitmap b = getUiAutomation().takeScreenshot();
        if (b == null) return;
        try (FileOutputStream o = new FileOutputStream(new File(getTargetContext().getExternalFilesDir(null), name + ".png"))) { b.compress(Bitmap.CompressFormat.PNG, 90, o); }
    }
    private void page(final String name) throws Exception { runOnMainSync(new Runnable() { @Override public void run() { ((MainActivity) screen).open(name); } }); picture(name); }
    private void front() { screen = startActivitySync(new Intent(getTargetContext(), MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); rest(600); }

    private boolean shown(String text) {
        for (android.service.notification.StatusBarNotification n : getTargetContext().getSystemService(android.app.NotificationManager.class).getActiveNotifications())
            if (String.valueOf(n.getNotification().extras.getCharSequence("android.text")).contains(text)) return true;
        return false;
    }

    @Override public void onStart() {
        try { all(); } catch (Throwable t) { failed++; log.append("CRASH ").append(android.util.Log.getStackTraceString(t)); }
        Bundle b = new Bundle();
        b.putString("stream", log + (failed == 0 ? "ALL PASSED\n" : failed + " FAILED\n"));
        finish(failed == 0 ? Activity.RESULT_OK : 1, b);
    }

    private void all() throws Exception {
        InputStream in = getTargetContext().getAssets().open("cases.json");
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        for (int n; (n = in.read(buf)) > 0; ) o.write(buf, 0, n);
        long t = SystemClock.elapsedRealtime();
        int total = 0;
        for (Map.Entry<String, Object> set : Json.object(o.toString("UTF-8")).entrySet()) {
            int good = 0;
            List<Object> cases = Json.list(set.getValue());
            for (Object c : cases) {
                List<Object> row = Json.list(c), want = Json.list(row.get(2));
                Understander u = new Understander(null, new Understander.Clock() { @Override public long now() { return System.currentTimeMillis(); } });
                List<Act> got = new ArrayList<>(), acting = new ArrayList<>();
                for (Object s : Json.list(row.get(1))) { got = u.read((String) s); total++; }
                for (Act x : got) if (!x.is("reply")) acting.add(x);
                boolean ok = acting.size() == want.size();
                for (int i = 0; ok && i < want.size(); i++) {
                    List<Object> w = Json.list(want.get(i));
                    ok = acting.get(i).tool.equals(w.get(0));
                    for (Map.Entry<String, Object> e : Json.map(w.get(1)).entrySet()) ok &= String.valueOf(acting.get(i).args.get(e.getKey())).equalsIgnoreCase(String.valueOf(e.getValue()));
                }
                if (ok) good++; else log.append("      miss ").append(row.get(1)).append(" got ").append(got).append('\n');
            }
            check("sentences: " + set.getKey() + " " + good + "/" + cases.size(), good >= cases.size() - 1, good);
        }
        log.append("      ").append(total).append(" sentences in ").append(SystemClock.elapsedRealtime() - t).append(" ms\n");

        final App app = App.get();
        front();
        picture("home-empty");
        check("time", tell("what time is it").startsWith("It's "), said);
        check("volume", tell("set volume to 40").contains("40") && fine, said);
        check("remember", tell("remember that my locker is number 12").contains("locker") && fine, said);
        check("recall", tell("what is my locker number").contains("12"), said);
        check("no secrets", tell("remember my card number is 4111 1111 1111 1111").contains("don't store") && !fine, said);
        check("teach", tell("when i say study time start a 50 minute focus timer").contains("study time"), said);
        check("reminder", tell("remind me in 20 minutes to call mom").contains("call mom") && app.store.reminders().size() == 1, said);
        check("Hindi", tell("कितने बजे हैं").startsWith("It's "), said);
        check("status", tell("battery status").startsWith("Battery"), said);
        check("unknown app", !tell("open zzyzx planner").isEmpty() && !fine, said);
        check("not possible is said plainly", tell("take a screenshot").contains("can't") && !fine, said);
        check("asks before clearing", tell("clear all reminders").contains("Say yes"), said);
        check("cancelled", tell("no").contains("cancelled") && app.store.reminders().size() == 1, said);
        check("confirmed", !tell("clear all reminders").isEmpty() && tell("yes").contains("deleted") && app.store.reminders().isEmpty(), said);
        check("routine", tell("make a routine called night: volume 20 then what time is it").contains("night") && tell("run my night routine").contains("20 percent"), said);
        check("schedule", tell("schedule focus every weekday at 6 pm for 45 minutes").contains("weekdays"), said);
        tell("remind me in 20 minutes to call mom");
        tell("remind me in 3 seconds to stretch");
        boolean rang = false;
        for (int i = 0; i < 30 && !rang; i++) { rest(500); rang = shown("stretch"); }
        check("a reminder rings by itself", rang && app.store.reminders().size() == 1, app.store.reminders().size());
        final Activity was = screen;
        runOnMainSync(new Runnable() { @Override public void run() { was.finish(); } });
        rest(800);
        front();                                                                          // opens again with the last conversation
        picture("home");
        page("focus");
        tell("add task maths chapter 3");
        check("start by phrase", tell("study time").contains("50 minutes"), said);
        check("only one session", tell("start a 25 minute focus timer").contains("already") && !fine, said);
        page("focus");
        picture("focus-running");
        check("timer notification", shown("maths chapter 3"), "none");
        check("paused", tell("pause the timer").contains("Paused") && app.focus.status().paused, said);
        tell("resume the timer");
        check("ended", tell("stop the focus session").contains("ended") && !app.focus.status().active, said);
        page("block");
        page("memory");
        page("settings");

        // blocking a real app: any one that has an icon and isn't essential
        String victim = null;
        for (String p : app.apps.all().keySet()) if (!app.apps.untouchable().contains(p) && !p.contains("google.android.gms") && getTargetContext().getPackageManager().getLaunchIntentForPackage(p) != null && (victim == null || p.contains("deskclock") || p.contains("calendar"))) victim = p;
        check("permissions given for the test", Companion.canSeeApps(getTargetContext()) && Companion.canOverlay(getTargetContext()), "no");
        check("block by name", tell("block " + app.apps.name(victim)).contains("blocked during focus"), said);
        check("start hard", tell("start a 30 minute hard focus").contains("Hard focus"), said);
        check("hard can't be stopped", !tell("stop the timer").isEmpty() && !fine && app.focus.status().active, said);
        check("hard can't be unblocked", !tell("unblock " + app.apps.name(victim)).isEmpty() && !fine, said);
        check("Veyro won't open it either", tell("open " + app.apps.name(victim)).contains("blocked"), said);
        getTargetContext().startActivity(getTargetContext().getPackageManager().getLaunchIntentForPackage(victim).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        boolean covered = false;
        for (int i = 0; i < 24 && !covered; i++) { rest(500); covered = Companion.covering.equals(victim); }
        check("covered " + victim, covered, Companion.covering);
        picture("blocked");
        getTargetContext().startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        for (int i = 0; i < 16 && !Companion.covering.isEmpty(); i++) rest(500);
        check("home screen is free", Companion.covering.isEmpty(), Companion.covering);
        picture("floating");
        getTargetContext().startActivity(new Intent(getTargetContext(), TalkActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        rest(1200);
        picture("talk");
        android.os.Debug.MemoryInfo m = new android.os.Debug.MemoryInfo();
        android.os.Debug.getMemoryInfo(m);
        log.append("      memory ").append(m.getTotalPss() / 1024).append(" MB\n");
    }
}
