package in.veyro.app;

import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;

/** The floating orb under your finger: a tap, a long press, or pulled along. It gives way at once, so you always feel that it noticed. */
abstract class Grip implements View.OnTouchListener {
    private final OrbView orb;
    private float x0, y0, lx, ly;
    private boolean moved, held;
    private VelocityTracker speed;
    private View on;
    Grip(OrbView o) { orb = o; }
    abstract void tap();
    abstract void hold();
    abstract void move(int dx, int dy);
    abstract void drop();
    void outside() { }
    private void press(boolean down) { if (orb != null) orb.press(down); }

    private final Runnable long_ = new Runnable() { @Override public void run() { if (on == null || moved) return; held = true; on.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS); press(false); hold(); } };
    @Override public boolean onTouch(View v, MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                on = v; x0 = lx = e.getRawX(); y0 = ly = e.getRawY(); moved = held = false;
                speed = VelocityTracker.obtain();
                v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                press(true);
                v.postDelayed(long_, ViewConfiguration.getLongPressTimeout() + 120);
                return true;
            case MotionEvent.ACTION_MOVE:
                if (held) return true;
                if (!moved && Math.hypot(e.getRawX() - x0, e.getRawY() - y0) < ViewConfiguration.get(v.getContext()).getScaledTouchSlop() * 1.4) return true;      // a thumb is never quite still
                if (!moved) { moved = true; v.removeCallbacks(long_); }
                MotionEvent r = MotionEvent.obtain(e);
                r.setLocation(e.getRawX(), e.getRawY());
                speed.addMovement(r);
                r.recycle();
                speed.computeCurrentVelocity(1000);
                if (orb != null) orb.drag(speed.getXVelocity(), speed.getYVelocity());
                move(Math.round(e.getRawX() - lx), Math.round(e.getRawY() - ly));
                lx = e.getRawX(); ly = e.getRawY();
                return true;
            case MotionEvent.ACTION_UP: case MotionEvent.ACTION_CANCEL:
                v.removeCallbacks(long_);
                on = null;
                if (speed != null) { speed.recycle(); speed = null; }
                if (!held) press(false);
                if (moved) drop(); else if (!held && e.getActionMasked() == MotionEvent.ACTION_UP) { v.playSoundEffect(android.view.SoundEffectConstants.CLICK); tap(); }
                return true;
            case MotionEvent.ACTION_OUTSIDE: outside(); return true;
            default: return false;
        }
    }
}
