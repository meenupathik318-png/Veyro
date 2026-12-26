package in.veyro.app;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.widget.FrameLayout;

/** The way in from the assistant gesture, quick settings, an earphone button or Share. It hands over to the floating panel, or holds the panel itself when Veyro may not float. */
public final class TalkActivity extends Activity implements Sheet.Host {
    static boolean visible;
    Sheet sheet;

    /** Shows an answer that was worked out while the panel was closed. */
    static void answer(Context c, String text, boolean ok) {
        if (Overlay.allowed(c)) { Companion.tell(c, text, ok); return; }
        try { c.startActivity(new Intent(c, TalkActivity.class).putExtra("answer", text).putExtra("ok", ok).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); } catch (RuntimeException ignored) { }
        Alarms.answer(c, text);                                                           // also as a notification, in case Android keeps the panel closed
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        visible = true;                                                                   // before the service asks for the microphone
        MainActivity.edgeToEdge(this);
        if (b != null) { finish(); return; }
        begin();
    }
    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); setIntent(i); begin(); }

    private void begin() {
        boolean share = Intent.ACTION_SEND.equals(getIntent().getAction()), told = getIntent().hasExtra("answer");
        if (!share && !told && !Voice.allowed(this)) { requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 1); return; }
        go();
    }
    @Override public void onRequestPermissionsResult(int code, String[] p, int[] r) {
        if (r.length > 0 && r[0] == PackageManager.PERMISSION_GRANTED) go();
        else { android.widget.Toast.makeText(this, "Without the microphone you can still type to Veyro.", android.widget.Toast.LENGTH_LONG).show(); finish(); }
    }

    private void go() {
        final Intent i = getIntent();
        final String share = Intent.ACTION_SEND.equals(i.getAction()) ? i.getStringExtra(Intent.EXTRA_TEXT) : null, told = i.getStringExtra("answer");
        if (Overlay.allowed(this)) {
            if (share == null && told == null) Companion.hear(this);
            else Companion.open(this, new Runnable() { @Override public void run() { Sheet s = Companion.sheet(); if (s == null) return; if (share != null) s.share(share); else { s.you(""); s.veyro(told, i.getBooleanExtra("ok", true)); } } });
            App.MAIN.postDelayed(new Runnable() { @Override public void run() { finish(); overridePendingTransition(0, 0); } }, 650);      // long enough for the service to get the microphone
            return;
        }
        if (sheet == null) {
            FrameLayout all = new FrameLayout(this);
            all.setBackgroundColor(0x73000000);
            all.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { finish(); } });
            sheet = new Sheet(this, this);
            sheet.arrange(true);
            FrameLayout.LayoutParams at = new FrameLayout.LayoutParams(Math.min(getResources().getDisplayMetrics().widthPixels - Ui.dp(this, 20), Ui.dp(this, 480)), -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
            at.bottomMargin = Ui.dp(this, 12);
            all.addView(sheet, at);
            all.setClipChildren(false);
            all.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() { @Override public WindowInsets onApplyWindowInsets(View v, WindowInsets w) { v.setPadding(0, 0, 0, MainActivity.bottom(w)); return w; } });
            setContentView(all);
        }
        if (share != null) sheet.share(share); else if (told != null) { sheet.you(""); sheet.veyro(told, i.getBooleanExtra("ok", true)); } else sheet.hear();
    }

    @Override public void enough() { }
    @Override public void close() { finish(); }
    @Override public void typing(boolean on) { }
    @Override public void place() { }
    @Override public boolean caption(CharSequence t) { return false; }
    @Override public void drag(int dx, int dy, boolean done) { }
    @Override public void needMic() { requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 1); }

    @Override protected void onStart() { super.onStart(); visible = true; Companion.screens(this); }
    @Override protected void onStop() { super.onStop(); visible = false; if (sheet != null && !isChangingConfigurations()) finish(); Companion.screens(this); }
    @Override protected void onDestroy() { Assistant.forget(); if (sheet != null) sheet.shut(); super.onDestroy(); }
}
