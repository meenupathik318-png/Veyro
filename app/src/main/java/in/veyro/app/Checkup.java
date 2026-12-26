package in.veyro.app;

import android.content.Intent;
import android.media.MediaRecorder;
import android.os.Build;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import in.veyro.core.Gate;
import in.veyro.core.Live;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/** Looks at everything Veyro needs on this phone, really tries the microphone and the live connection, and offers the way to put right what isn't. */
final class Checkup {
    static final String HANDS = "This version can't tap in other apps or read their messages, because Android stops downloaded apps that can. The version with hands goes on from your PC, once, and keeps everything:\n\n"
            + "1. On the PC open github.com/meenupathik318-png/Veyro and download Install-Veyro-from-PC.bat\n\n"
            + "2. On the phone open Settings, About phone, and tap Build number seven times. Then in Developer options switch on USB debugging\n\n"
            + "3. Connect the phone with a USB cable, double-click the file and follow it. It switches on everything Veyro needs, after asking you";
    private static final class Line { final String name; String note; final boolean ok; final String fix; final View.OnClickListener go; Line(String n, String t, boolean o, String f, View.OnClickListener g) { name = n; note = t; ok = o; fix = f; go = g; } }
    private final MainActivity a;
    private final LinearLayout list;
    private final TextView head;
    private final List<Line> lines = new ArrayList<>();
    private boolean over;

    static void open(MainActivity a) { new Checkup(a); }
    private Checkup(MainActivity m) {
        a = m;
        LinearLayout all = Ui.column(a);
        int p = Ui.dp(a, 20);
        all.setPadding(p, p, p, Ui.dp(a, 8));
        head = Ui.text(a, "Having a look…", 22, Ui.TEXT, true);
        all.addView(head);
        list = Ui.column(a);
        all.addView(list, Ui.wide(a, 8));
        android.widget.ScrollView s = new android.widget.ScrollView(a);
        s.addView(all);
        android.app.AlertDialog d = new android.app.AlertDialog.Builder(a).setView(s).setPositiveButton("Close", null).setNeutralButton("Copy report", null).show();
        d.setOnDismissListener(x -> over = true);
        d.getButton(android.app.AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v -> {
            StringBuilder b = new StringBuilder("Veyro " + BuildConfig.VERSION_NAME + (BuildConfig.HANDS ? " with hands" : "") + ", " + Build.MANUFACTURER + " " + Build.MODEL + ", Android " + Build.VERSION.RELEASE + "\n");
            for (Line l : lines) b.append(l.ok ? "OK   " : "FIX  ").append(l.name).append(": ").append(l.note).append('\n');
            if (!Talk.trouble.isEmpty()) b.append("Last trouble: ").append(Talk.trouble).append('\n');
            a.getSystemService(android.content.ClipboardManager.class).setPrimaryClip(android.content.ClipData.newPlainText("Veyro check-up", b));
            ((TextView) v).setText("Copied");
        });
        App.WORK.execute(() -> { for (Line l : look(a)) { if (over) return; App.MAIN.post(() -> add(l)); } App.MAIN.post(this::done); });
    }
    private void done() { int n = 0; for (Line l : lines) if (!l.ok) n++; head.setText(n == 0 ? "Everything works" : n == 1 ? "One thing to put right" : n + " things to put right"); }
    private void add(Line l) {
        lines.add(l);
        LinearLayout r = Ui.row(a), w = Ui.column(a);
        r.setPadding(0, Ui.dp(a, 8), 0, Ui.dp(a, 8));
        android.widget.ImageView i = new android.widget.ImageView(a);
        i.setImageResource(l.ok ? R.drawable.ic_check : R.drawable.ic_close);
        i.setImageTintList(android.content.res.ColorStateList.valueOf(l.ok ? Ui.GREEN : Ui.AMBER));
        r.addView(i, new LinearLayout.LayoutParams(Ui.dp(a, 22), Ui.dp(a, 22)));
        w.setPadding(Ui.dp(a, 14), 0, Ui.dp(a, 6), 0);
        w.addView(Ui.text(a, l.name, 16, Ui.TEXT, true));
        w.addView(Ui.text(a, l.note, 14, Ui.MUTED, false));
        r.addView(w, Ui.share());
        r.setGravity(Gravity.CENTER_VERTICAL);
        if (!l.ok && l.go != null) { TextView b = Ui.button(a, l.fix, true, l.go); b.setMinHeight(Ui.dp(a, 42)); b.setContentDescription(l.fix + " " + l.name); r.addView(b, new LinearLayout.LayoutParams(-2, -2)); }
        list.addView(r);
    }

    /** Worker thread. */
    static List<String> report(MainActivity a) { List<String> l = new ArrayList<>(); for (Line x : look(a)) l.add((x.ok ? "OK " : "FIX ") + x.name + ": " + x.note); return l; }
    private static List<Line> look(final MainActivity a) {
        List<Line> l = new ArrayList<>();
        App app = App.get();
        // the microphone, really listened to
        if (!Voice.allowed(a)) l.add(new Line("Microphone", "Not allowed yet, so Veyro can't hear you.", false, "Allow", v -> a.requestPermissions(new String[]{android.Manifest.permission.RECORD_AUDIO}, 6)));
        else {
            String why = "";
            Wake.Mic m = null;
            try {
                m = new Wake.Mic(MediaRecorder.AudioSource.VOICE_COMMUNICATION, Gate.FRAME * 8);
                short[] b = new short[Gate.FRAME];
                float top = 0;
                for (int i = 0; i < 22 && m.read(b); i++) top = Math.max(top, Gate.loud(b));
                if (m.silenced()) why = "Another app is using it right now."; else if (top == 0) why = "It only gives silence. Look for a switched-off microphone in quick settings.";
            } catch (RuntimeException e) { why = "It couldn't be opened. Another app may be using it."; } finally { if (m != null) m.close(); }
            l.add(new Line("Microphone", why.isEmpty() ? "It hears you." : why, why.isEmpty(), "Look", v -> a.startActivity(new Intent(Settings.ACTION_PRIVACY_SETTINGS))));
        }
        // the live connection, really tried
        if (!app.cloud.has("gemini")) l.add(new Line("Live voice", "Needs your free Google key.", false, "Add", v -> a.open("settings")));
        else {
            final CountDownLatch done = new CountDownLatch(1);
            final String[] got = {"", "It took too long to answer."};
            Live.Setup s = new Live.Setup();
            s.key = app.keys.get("gemini"); s.system = "Say nothing."; s.model = app.prefs.getString("live_model", ""); s.plain = app.prefs.getInt("live_plain", 0);
            if (Talk.server != null) s.base = Talk.server;
            long t = SystemClock.elapsedRealtime();
            Live x = new Live(s, new Live.Ear() {
                @Override public void ready(boolean first) { got[0] = "ok"; done.countDown(); }
                @Override public void closed(String kind, String why) { got[1] = why; done.countDown(); }
                @Override public void voice(byte[] p) { } @Override public void mine(String p) { } @Override public void guess(String p) { } @Override public void hers(String p) { } @Override public void cut() { } @Override public void over() { }
                @Override public void call(String i, String n, Map<String, Object> m) { } @Override public void dropped(List<String> i) { }
            });
            x.start();
            try { done.await(25, TimeUnit.SECONDS); } catch (InterruptedException ignored) { }
            t = SystemClock.elapsedRealtime() - t;
            boolean ok = got[0].equals("ok");
            if (!ok) Talk.trouble = got[1] + " (" + x.last + ")"; else Talk.refreshed();
            l.add(new Line("Live voice", ok ? "Connected in " + String.format(java.util.Locale.US, "%.1f", t / 1000f) + " seconds, with " + x.model + "." : got[1] + (x.last.isEmpty() ? "" : "\n" + (x.last.length() > 160 ? x.last.substring(0, 160) : x.last)), ok, "Key", v -> a.open("settings")));
            x.end();
        }
        boolean over = Overlay.allowed(a);
        l.add(new Line("Orb on the screen", over ? app.ready() ? "Allowed and switched on." : "Allowed, but switched off in Settings." : "Not allowed yet, so the orb can't float.", over && app.ready(), over ? "Switch on" : "Allow", v -> { app.prefs.edit().putBoolean("ready", true).apply(); if (!Overlay.allowed(a)) BlockPage.overlay(a); else Companion.update(a); }));
        boolean ears = Companion.listeningForName();
        if (app.ready()) l.add(new Line("Listening for \u201cVeyro\u201d", ears ? Wake.marks() != null ? "On, and it knows your voice." : "On. It hears you better once you've taught it your voice." : !app.wakes() ? "Switched off in Settings." : !Wake.available() ? "This phone can't do it." : "Not running right now.", ears, "Settings", v -> a.open("settings")));
        boolean me = Assistant.chosen(a);
        if (!BuildConfig.HANDS || me) l.add(new Line("Assistant app", me ? "Veyro opens with the gesture and can see the screen." : "Another app has that place, so Veyro can't see the screen.", me, "Choose", v -> SettingsPage.assistant(a)));
        if (BuildConfig.HANDS) {
            boolean h = VeyroAccess.on != null;
            l.add(new Line("Hands", h ? "On: Veyro can tap and type for you." : VeyroAccess.enabled(a) ? "Switched on, but Android has stopped it. Switch it off and on again." : "Off, so Veyro can't tap or type.", h, "Switch on", v -> SettingsPage.hands(a)));
            boolean n = Inbox.allowed(a);
            l.add(new Line("Unread messages", n ? "Veyro can read and answer them." : "Off. Without it, Veyro has to open each chat.", n, "Allow", v -> SettingsPage.inbox(a)));
        } else l.add(new Line("Tapping in other apps", "Not in this version.", false, "How", v -> new android.app.AlertDialog.Builder(a).setTitle("The version with hands").setMessage(HANDS).setPositiveButton("Close", null).show()));
        boolean c = a.checkSelfPermission(android.Manifest.permission.READ_CONTACTS) == 0;
        l.add(new Line("Contacts", c ? "Veyro finds people by name." : "Not allowed, so Veyro doesn't know who is who.", c, "Allow", v -> a.requestPermissions(new String[]{android.Manifest.permission.READ_CONTACTS}, 7)));
        if (!Maker.mayOpen(a)) l.add(new Line("Opening other apps", "Your phone's maker blocks it.", false, "Allow", v -> Maker.openSwitch(a)));
        boolean k = Maker.steady(a);
        l.add(new Line("Battery saver", k ? "Leaves Veyro alone." : "May close Veyro in the background.", k, "Change", v -> Maker.askSteady(a)));
        return l;
    }
}
