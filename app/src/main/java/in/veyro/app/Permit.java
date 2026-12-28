package in.veyro.app;

import android.app.AppOpsManager;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.SystemClock;
import android.provider.Settings;

/**
 * The switches that only you can turn on, on Android's own pages. This opens the right page by itself, notices when it's done, and goes on to the next one.
 * Newer Androids say "Restricted setting" the first time, because Veyro doesn't come from the Play Store. Then it shows how you allow that.
 */
final class Permit {
    private Permit() {}
    static final String USAGE = "usage", OVERLAY = "overlay", HANDS = "hands", NOTES = "notes";
    private static AppOpsManager.OnOpChangedListener watch;
    private static long asked, left;
    private static String trying = "";
    private static boolean lifting;

    static boolean blocking(Context c) { return Companion.canSeeApps(c) && Companion.canOverlay(c); }
    static boolean has(String which) {
        App a = App.get();
        return which.equals(USAGE) ? Companion.canSeeApps(a) : which.equals(OVERLAY) ? Companion.canOverlay(a) : which.equals(HANDS) ? VeyroAccess.enabled(a) : Inbox.allowed(a);
    }

    // ---------------------------------------------------------------- blocking needs two of them, one after the other
    /** Opens the page of the first switch that's missing. "" when nothing is. */
    static String open(final Context c) {
        if (blocking(c)) return "";
        final Context a = App.get();
        final boolean see = Companion.canSeeApps(a);
        if (System.currentTimeMillis() - asked < 4000) return see ? OVER : SEE;             // it's just been opened
        asked = System.currentTimeMillis();
        AppOpsManager m = a.getSystemService(AppOpsManager.class);
        if (watch != null) m.stopWatchingMode(watch);
        watch = (op, pkg) -> App.MAIN.postDelayed(Permit::next, 350);
        m.startWatchingMode(see ? AppOpsManager.OPSTR_SYSTEM_ALERT_WINDOW : AppOpsManager.OPSTR_GET_USAGE_STATS, a.getPackageName(), watch);
        go(c, see ? OVERLAY : USAGE);
        return see ? OVER : SEE;
    }
    private static final String SEE = "To close apps, Android needs one switch from you. I've opened the page: find Veyro there and turn it on.", OVER = "One more switch, so I can cover a closed app: turn on Veyro on the page I've opened.";
    private static void next() {
        App a = App.get();
        if (!Companion.canSeeApps(a)) return;
        AppOpsManager m = a.getSystemService(AppOpsManager.class);
        if (watch != null) { m.stopWatchingMode(watch); watch = null; }
        Overlay.refused = false;
        a.tell();
        if (!Companion.canOverlay(a)) { asked = 0; open(a); return; }
        trying = "";
        Companion.update(a);
        String closed = Learn.closed();
        if (Talk.on() != null) Talk.on().brief("Both switches are on now, so blocking works." + (closed.isEmpty() ? "" : " Closed during focus: " + closed + ".") + " Tell them in a few words.");
        else Companion.tell(a, closed.isEmpty() ? "That's all I needed. Tell me what to close." : "That's all I needed. " + closed + (closed.contains(",") || closed.contains(" and ") ? " stay closed." : " stays closed."), true);
        App.open(a, a.focus.status().active ? "focus" : "home");
    }

    // ---------------------------------------------------------------- one switch
    static void go(Context c, String which) {
        trying = which; lifting = false; left = SystemClock.elapsedRealtime();
        Uri me = Uri.parse("package:" + App.get().getPackageName());
        Intent[] pages;
        if (which.equals(USAGE)) pages = new Intent[]{new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, me), new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)};
        else if (which.equals(OVERLAY)) pages = new Intent[]{new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, me), new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION)};
        else if (which.equals(NOTES)) pages = new Intent[]{new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)};
        else {
            String name = new android.content.ComponentName(App.get(), VeyroAccess.class).flattenToString();
            android.os.Bundle b = new android.os.Bundle();
            b.putString(":settings:fragment_args_key", name);
            pages = new Intent[]{new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).putExtra(":settings:fragment_args_key", name).putExtra(":settings:show_fragment_args", b), new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)};
        }
        for (Intent i : pages) try { c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return; } catch (RuntimeException ignored) { }
        trying = "";
    }

    // ---------------------------------------------------------------- "Restricted setting"
    /** Does this Android refuse the switch until you've allowed it once in App info? From Android 13 for hands and messages, from 15 for the other two. */
    static boolean strict(String which) {
        if (Build.VERSION.SDK_INT < (which.equals(USAGE) || which.equals(OVERLAY) ? 35 : 33)) return false;
        try { return App.get().getPackageManager().getInstallSourceInfo(App.get().getPackageName()).getPackageSource() != android.content.pm.PackageInstaller.PACKAGE_SOURCE_STORE; } catch (android.content.pm.PackageManager.NameNotFoundException | RuntimeException e) { return true; }
    }
    static final String HOW = "Tap the three dots at the top right, then Allow restricted settings.";
    /** Veyro's own page in Android's settings, where the block is lifted. Coming back opens the switch again. */
    static void info(Context c) {
        if (trying.isEmpty()) trying = !Companion.canSeeApps(App.get()) ? USAGE : !Companion.canOverlay(App.get()) ? OVERLAY : VeyroAccess.declared(App.get()) && !VeyroAccess.enabled(App.get()) ? HANDS : "";
        lifting = !trying.isEmpty(); left = SystemClock.elapsedRealtime();
        c.startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + App.get().getPackageName())).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    }
    /** You're back in Veyro. When the switch is still off, Android has most likely refused it. */
    static void back(final MainActivity a) {
        if (trying.isEmpty() || SystemClock.elapsedRealtime() - left < 900) return;
        final String w = trying;
        if (has(w)) { trying = ""; return; }
        if (lifting) { go(a, w); return; }
        trying = "";
        if (strict(w)) blocked(a, w);
    }
    static android.app.Dialog help;                                                       // only while it's open
    static void blocked(final MainActivity a, final String w) {
        help = Ui.ask(a, "Did Android refuse the switch?", "If it said \u201cRestricted setting\u201d: that's because Veyro doesn't come from the Play Store. You allow it once:\n\n1. Tap App info below\n2. Tap the three dots at the top right\n3. Tap Allow restricted settings\n\nThen come back, and I'll open the switch again.",
                "App info", () -> { trying = w; info(a); }, "Not now", null, false);
        help.setOnDismissListener(d -> help = null);
    }
}
