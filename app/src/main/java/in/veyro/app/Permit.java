package in.veyro.app;

import android.app.AppOpsManager;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.provider.Settings;

/** Blocking needs two switches that only you can turn on. This opens the right page by itself, notices when it's done, and goes on to the next one. */
final class Permit {
    private Permit() {}
    private static AppOpsManager.OnOpChangedListener watch;
    private static long asked;

    static boolean blocking(Context c) { return Companion.canSeeApps(c) && Companion.canOverlay(c); }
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
        page(c, see);
        return see ? OVER : SEE;
    }
    private static final String SEE = "To close apps, Android needs one switch from you. I've opened the page: find Veyro there and turn it on.", OVER = "One more switch, so I can cover a closed app: turn on Veyro on the page I've opened.";
    private static void page(Context c, boolean see) {
        Uri me = Uri.parse("package:" + App.get().getPackageName());
        for (Intent i : see ? new Intent[]{new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, me), new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION)} : new Intent[]{new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, me), new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)})
            try { c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return; } catch (RuntimeException ignored) { }
    }
    private static void next() {
        App a = App.get();
        if (!Companion.canSeeApps(a)) return;
        AppOpsManager m = a.getSystemService(AppOpsManager.class);
        if (watch != null) { m.stopWatchingMode(watch); watch = null; }
        Overlay.refused = false;
        a.tell();
        if (!Companion.canOverlay(a)) { asked = 0; open(a); return; }
        Companion.update(a);
        String closed = Learn.closed();
        if (Talk.on() != null) Talk.on().brief("Both switches are on now, so blocking works." + (closed.isEmpty() ? "" : " Closed during focus: " + closed + ".") + " Tell them in a few words.");
        else Companion.tell(a, closed.isEmpty() ? "That's all I needed. Tell me what to close." : "That's all I needed. " + closed + (closed.contains(",") || closed.contains(" and ") ? " stay closed." : " stays closed."), true);
        App.open(a, a.focus.status().active ? "focus" : "home");
    }
}
