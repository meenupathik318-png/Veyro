package in.veyro.app;

import android.app.AppOpsManager;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.PowerManager;
import android.os.Process;
import android.provider.Settings;

/** What some phone makers add on top of Android that would keep an assistant from working. */
final class Maker {
    private Maker() {}
    static boolean xiaomi() { String m = (Build.MANUFACTURER + " " + Build.BRAND).toLowerCase(java.util.Locale.ROOT); return m.contains("xiaomi") || m.contains("redmi") || m.contains("poco"); }

    /** Xiaomi has a switch of its own for opening an app while another one is on the screen. Without it nothing happens, and nothing says why. */
    static boolean mayOpen(Context c) {
        if (!xiaomi()) return true;
        try {
            AppOpsManager m = c.getSystemService(AppOpsManager.class);
            return (Integer) AppOpsManager.class.getMethod("checkOpNoThrow", int.class, int.class, String.class).invoke(m, 10021, Process.myUid(), c.getPackageName()) == AppOpsManager.MODE_ALLOWED;
        } catch (ReflectiveOperationException | RuntimeException e) { return true; }        // can't tell: don't nag
    }
    static void openSwitch(Context c) {
        Intent i = new Intent("miui.intent.action.APP_PERM_EDITOR").setClassName("com.miui.securitycenter", "com.miui.permcenter.permissions.PermissionsEditorActivity").putExtra("extra_pkgname", c.getPackageName());
        try { c.startActivity(i); } catch (RuntimeException e) { c.startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + c.getPackageName()))); }
    }

    /** Battery savers stop apps that stay in the background, which is just where the orb lives. */
    static boolean steady(Context c) { return c.getSystemService(PowerManager.class).isIgnoringBatteryOptimizations(c.getPackageName()); }
    @SuppressWarnings("BatteryLife")
    static void askSteady(Context c) {
        try { c.startActivity(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:" + c.getPackageName()))); }
        catch (RuntimeException e) { c.startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)); }
    }
}
