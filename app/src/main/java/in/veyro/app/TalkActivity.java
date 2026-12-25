package in.veyro.app;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/** The small sheet that slides up over whatever you're doing: from the floating orb, the quick setting, the assistant gesture or an earphone button. */
public final class TalkActivity extends Activity implements Voice.Ear, Brain.Screen {
    static boolean visible;
    private Voice voice;
    private OrbView orb;
    private TextView you, answer;
    private boolean asking;
    /** Shows an answer that was worked out while the sheet was closed. */
    static void answer(android.content.Context c, String text, boolean ok) {
        Intent i = new Intent(c, TalkActivity.class).putExtra("answer", text).putExtra("ok", ok).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try { c.startActivity(i); } catch (RuntimeException ignored) { }
        Alarms.answer(c, text);                                                           // also as a notification, in case Android keeps the sheet closed
    }
    private boolean takes(Intent i) {
        if (i == null) return false;
        if (i.hasExtra("answer")) {
            getSystemService(android.app.NotificationManager.class).cancel(4);
            voice.cancel();
            App.MAIN.removeCallbacks(leave);
            you.setText("");
            veyro(i.getStringExtra("answer"), i.getBooleanExtra("ok", true));
            i.removeExtra("answer");
            return true;
        }
        if (Intent.ACTION_SEND.equals(i.getAction()) && i.getStringExtra(Intent.EXTRA_TEXT) != null) { voice.cancel(); App.MAIN.removeCallbacks(leave); String t = i.getStringExtra(Intent.EXTRA_TEXT); i.setAction(null); Brain.shared(this, t, this); return true; }
        return false;
    }
    private final Runnable leave = new Runnable() { @Override public void run() { finish(); } };

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        voice = new Voice(this, this);
        FrameLayout all = new FrameLayout(this);
        all.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { finish(); } });
        final LinearLayout l = Ui.column(this);
        l.setGravity(Gravity.CENTER_HORIZONTAL);
        l.setClickable(true);
        l.setBackground(Ui.round(Ui.CARD, Ui.dp(this, 28), Ui.LINE));
        final int p = Ui.dp(this, 20);
        l.setPadding(p, p, p, p);
        orb = new OrbView(this);
        l.addView(orb, new LinearLayout.LayoutParams(Ui.dp(this, 112), Ui.dp(this, 112)));
        you = Ui.text(this, "", 18, Ui.TEXT, false);
        you.setGravity(Gravity.CENTER);
        l.addView(you, Ui.wide(this, 6));
        answer = Ui.text(this, "", 17, 0xffd9e9fa, false);
        answer.setGravity(Gravity.CENTER);
        answer.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        answer.setTextIsSelectable(true);
        final int tall = getResources().getDisplayMetrics().heightPixels * 2 / 5;
        android.widget.ScrollView s1 = new android.widget.ScrollView(this) { @Override protected void onMeasure(int w, int h) { super.onMeasure(w, MeasureSpec.makeMeasureSpec(tall, MeasureSpec.AT_MOST)); } };
        s1.addView(answer);
        l.addView(s1, Ui.wide(this, 6));
        LinearLayout row = Ui.row(this);
        final Ui.OnText send = new Ui.OnText() { @Override public void entered(String t) { Brain.handle(TalkActivity.this, t, TalkActivity.this); } };
        final EditText field = Ui.field(this, "Or type here", send);
        field.setOnFocusChangeListener(new View.OnFocusChangeListener() { @Override public void onFocusChange(View v, boolean has) { if (has) { voice.cancel(); App.MAIN.removeCallbacks(leave); orb.setPalette("idle"); } } });
        row.addView(field, Ui.share());
        int s = Ui.dp(this, 48);
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(s, s);
        sp.leftMargin = Ui.dp(this, 8);
        row.addView(Ui.icon(this, R.drawable.ic_mic, Ui.SKY, "Speak again", new View.OnClickListener() { @Override public void onClick(View v) { hear(); } }), sp);
        l.addView(row, Ui.wide(this, 16));
        final FrameLayout.LayoutParams at = new FrameLayout.LayoutParams(Math.min(getResources().getDisplayMetrics().widthPixels - Ui.dp(this, 16), Ui.dp(this, 480)), FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        at.bottomMargin = Ui.dp(this, 8);
        all.addView(l, at);
        all.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            @Override public WindowInsets onApplyWindowInsets(View v, WindowInsets i) { int bottom = MainActivity.bottom(i); v.setPadding(0, 0, 0, bottom); return i; }
        });
        MainActivity.edgeToEdge(this);
        setContentView(all);
        field.clearFocus();
        l.setFocusableInTouchMode(true);
        l.requestFocus();
        if (!takes(getIntent())) hear();
    }
    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); setIntent(i); if (!takes(i)) hear(); }

    private void hear() {
        App.MAIN.removeCallbacks(leave);
        if (!Voice.allowed(this)) { requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 1); return; }
        you.setText("");
        answer.setText("Listening…");
        orb.setPalette("listening");
        voice.listen();
    }
    @Override public void onRequestPermissionsResult(int code, String[] p, int[] r) {
        if (code != 1) return;
        if (r.length > 0 && r[0] == PackageManager.PERMISSION_GRANTED) hear(); else { answer.setText("Without the microphone you can still type."); orb.setPalette("idle"); }
    }

    // ---- hearing
    @Override public void partial(String t) { you.setText(t); }
    @Override public void heard(String t) { orb.setPalette("thinking"); Brain.handle(this, t, this); }
    @Override public void level(float v) { orb.setLevel(v); }
    @Override public void failed(String why) { orb.setPalette("idle"); answer.setText(why.isEmpty() ? "I didn't hear anything. Tap the mic to try again." : why); if (why.isEmpty()) App.MAIN.postDelayed(leave, 4000); }

    // ---- answering
    @Override public void you(String t) { asking = false; you.setText(t); answer.setText(""); }
    @Override public void thinking() { answer.setText("Thinking…"); orb.setPalette("thinking"); }
    @Override public void ask() { asking = true; }
    @Override public void veyro(final String t, boolean ok) {
        answer.setText(t);
        orb.setPalette(ok ? "speaking" : "error");
        final boolean stay = !ok;
        Voice.say(this, t, new Runnable() {
            @Override public void run() {
                if (isDestroyed()) return;
                orb.setPalette("idle");
                if (asking || App.get().handsFree()) { if (visible) hear(); } else App.MAIN.postDelayed(leave, stay ? 8000 : t.length() > 80 ? 20000 : Math.max(2500, App.get().speaks() ? 1500 : t.length() * 70L));
            }
        });
    }

    @Override protected void onStart() { super.onStart(); visible = true; Companion.screens(this); }
    @Override protected void onStop() { super.onStop(); visible = false; voice.cancel(); Companion.screens(this); }
    @Override protected void onDestroy() { App.MAIN.removeCallbacks(leave); voice.close(); super.onDestroy(); }
}
