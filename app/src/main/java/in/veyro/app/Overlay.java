package in.veyro.app;

import android.content.Context;
import android.graphics.PixelFormat;
import android.os.Build;
import android.provider.Settings;
import android.view.View;
import android.view.WindowManager;

/** Windows over other apps. With Veyro's hands on they need no other permission; otherwise "display over other apps". */
final class Overlay {
    private Overlay() {}
    /** Android refused a window although it says they're allowed: Android 8 does that for a while after the switch was changed. */
    static boolean refused;
    static boolean allowed(Context c) { return VeyroAccess.on != null || (!refused && Settings.canDrawOverlays(c)); }
    static Context context() { return VeyroAccess.on != null ? VeyroAccess.on : App.get(); }
    static WindowManager windows() { return (WindowManager) context().getSystemService(Context.WINDOW_SERVICE); }

    static WindowManager.LayoutParams params(int w, int h, int flags) {
        return new WindowManager.LayoutParams(w, h, VeyroAccess.on != null ? WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY : WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                flags | WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED, PixelFormat.TRANSLUCENT);
    }
    /** Right up to the edges of the glass. */
    static void edges(WindowManager.LayoutParams p) { if (Build.VERSION.SDK_INT >= 30) { p.setFitInsetsTypes(0); p.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS; } }

    static boolean add(View v, WindowManager.LayoutParams p) {
        try { WindowManager w = windows(); v.setTag(R.id.window, w); w.addView(v, p); return true; } catch (RuntimeException e) { refused = VeyroAccess.on == null; android.util.Log.w("Veyro", "Overlay refused", e); return false; }
    }
    static void update(View v, WindowManager.LayoutParams p) { try { ((WindowManager) v.getTag(R.id.window)).updateViewLayout(v, p); } catch (RuntimeException ignored) { } }
    static void remove(View v) { try { ((WindowManager) v.getTag(R.id.window)).removeViewImmediate(v); } catch (RuntimeException ignored) { } }
}
