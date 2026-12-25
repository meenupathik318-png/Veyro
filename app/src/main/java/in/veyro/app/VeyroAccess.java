package in.veyro.app;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.AccessibilityServiceInfo;
import android.content.ComponentName;
import android.content.Context;
import android.provider.Settings;
import android.view.accessibility.AccessibilityEvent;

/**
 * Veyro's hands and eyes, switched on by you in Android's accessibility settings. It reads a screen or taps something only while carrying out a request of yours,
 * and otherwise just notes which app is in front, for focus blocking.
 */
public final class VeyroAccess extends AccessibilityService {
    static volatile VeyroAccess on;
    static volatile String front = "";
    static volatile long changed;

    static boolean declared(Context c) { return BuildConfig.HANDS; }
    static boolean enabled(Context c) {
        if (on != null) return true;
        String all = Settings.Secure.getString(c.getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        if (all == null) return false;
        ComponentName me = new ComponentName(c, VeyroAccess.class);
        for (String s : all.split(":")) if (me.equals(ComponentName.unflattenFromString(s))) return true;
        return false;
    }

    @Override protected void onServiceConnected() {
        on = this;
        busy(false);
        if (!App.get().prefs.contains("ready")) App.get().prefs.edit().putBoolean("ready", true).apply();       // with hands it can also stay on the screen; the switch is in Settings
        App.get().tell();
        Companion.update(this);
    }

    /** While working, Android also reports small changes on the screen, so Veyro knows when an app has finished loading. */
    static void busy(boolean working) {
        VeyroAccess a = on;
        if (a == null) return;
        AccessibilityServiceInfo i = a.getServiceInfo();
        if (i == null) return;
        i.eventTypes = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED | (working ? AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED | AccessibilityEvent.TYPE_VIEW_SCROLLED | AccessibilityEvent.TYPE_WINDOWS_CHANGED : 0);
        i.notificationTimeout = working ? 60 : 100;
        a.setServiceInfo(i);
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent e) {
        changed = System.currentTimeMillis();
        if (e.getEventType() != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED || e.getPackageName() == null || e.getClassName() == null) return;
        String p = e.getPackageName().toString();
        if (p.equals("com.android.systemui") || p.equals(getPackageName()) || p.contains("inputmethod")) return;
        if (App.get().apps.all().containsKey(p) || App.get().apps.untouchable().contains(p)) { front = p; Companion.fronted(p); }
    }
    @Override public void onInterrupt() { }
    @Override public boolean onUnbind(android.content.Intent i) { on = null; front = ""; App.get().tell(); return super.onUnbind(i); }
    @Override public void onDestroy() { on = null; front = ""; super.onDestroy(); }
}
