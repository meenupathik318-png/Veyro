package in.veyro.app;

import android.content.Intent;
import android.provider.Settings;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

/** You: is everything on, and a door to each group of settings. */
final class SettingsPage extends MainActivity.Page {
    private MainActivity a;
    private LinearLayout steps, veyro, app;

    @Override View build(final MainActivity a) {
        this.a = a;
        LinearLayout l = MainActivity.page(a, "You");
        steps = Ui.column(a);
        l.addView(steps, Ui.wide(a, 10));
        Rows.head(l, "Veyro");
        veyro = Ui.column(a);
        l.addView(veyro, Ui.wide(a, 10));
        Rows.head(l, "App");
        app = Ui.column(a);
        l.addView(app, Ui.wide(a, 10));
        TextView v = Ui.text(a, "Veyro " + BuildConfig.VERSION_NAME, 14, Ui.MUTED, false);
        v.setGravity(android.view.Gravity.CENTER);
        l.addView(v, Ui.wide(a, 20));
        return MainActivity.scroll(a, l);
    }

    @Override void refresh() {
        final App x = App.get();
        steps();
        String speak = x.language();
        veyro.removeAllViews();
        door(veyro, R.drawable.ic_voice, "Voice and language", (speak.equals("mix") ? "English and Hindi" : speak.startsWith("hi") ? "Hindi" : "English") + (x.prefs.getBoolean("live", true) ? ", live" : ""), "voice");
        door(veyro, R.drawable.ic_cloud, "Orb and wake word", !x.ready() ? "Off" : x.wakes() ? "Listens for \u201cVeyro\u201d" : "On your screen, tap to talk", "orb");
        door(veyro, R.drawable.ic_chat, "Messages", x.prefs.getBoolean("ask_send", true) ? "Asks before sending" : "Sends right away", "messages");
        int n = x.store.facts().size(), r = x.store.reminders().size();
        door(veyro, R.drawable.ic_memory, "What it remembers", n + r == 0 ? "Reminders, facts and routines" : n + (n == 1 ? " fact, " : " facts, ") + r + (r == 1 ? " reminder" : " reminders"), "memory");
        app.removeAllViews();
        door(app, R.drawable.ic_key, "Google key", x.cloud.configured() ? "On, and free" : "Needed for the AI brain", "key");
        String k = x.prefs.getString("look", "");
        door(app, R.drawable.ic_look, "Appearance", k.equals("light") ? "Light" : k.equals("dark") ? "Dark" : "Follows your phone", "look");
        door(app, R.drawable.ic_pc, "Your PC", x.pc.pc() != null ? "Paired with " + x.pc.pc().name : "Not paired", "pc");
        door(app, R.drawable.ic_shield, "Privacy and data", "What stays here, and what goes to the AI", "data");
        Rows.add(app, Rows.row(a, R.drawable.ic_user, "Your name", x.name().isEmpty() ? "Tell Veyro what to call you" : x.name(), v -> name()));
    }
    private void door(LinearLayout into, int icon, String name, String note, String page) { Rows.add(into, Rows.row(a, icon, name, note, v -> a.open(page))); }
    private void name() {
        final android.widget.EditText f = Ui.field(a, "Your name", t -> { });
        f.setText(App.get().prefs.getString("name", App.get().name()));
        f.setSelection(f.length());
        Ui.ask(a, "What should Veyro call you?", f, "Save", () -> { App.get().prefs.edit().putString("name", f.getText().toString().trim()).apply(); refresh(); }, "Cancel", null, false);
    }

    // ---------------------------------------------------------------- what's needed to be fully on
    static int stepsLeft(android.content.Context c) {
        App app = App.get();
        return (app.cloud.configured() ? 0 : 1) + (Voice.allowed(c) ? 0 : 1) + (VeyroAccess.declared(c) ? VeyroAccess.enabled(c) ? 0 : 1 : Assistant.chosen(c) ? 0 : 1) + (app.ready() && Overlay.allowed(c) ? 0 : 1)
                + (Companion.canSeeApps(c) ? 0 : 1) + (c.checkSelfPermission(android.Manifest.permission.READ_CONTACTS) == 0 ? 0 : 1) + (Maker.mayOpen(c) ? 0 : 1) + (!Inbox.declared() || Inbox.allowed(c) ? 0 : 1) + (!app.ready() || Maker.steady(c) ? 0 : 1);
    }
    private void steps() {
        steps.removeAllViews();
        steps.setBackground(null);
        int left = stepsLeft(a);
        if (left == 0) { Rows.add(steps, Rows.row(a, R.drawable.ic_check, "Veyro is ready", "Tap to check that everything works", v -> Checkup.open(a))); return; }
        LinearLayout r = Rows.row(a, R.drawable.ic_spark, left == 1 ? "One step left" : left + " steps left", "Then Veyro can do everything", null);
        TextView c = Ui.button(a, "Check", false, v -> Checkup.open(a));
        c.setTextSize(16);
        c.setMinHeight(Ui.dp(a, 44));
        c.setContentDescription("Check that everything works");
        r.addView(c, new LinearLayout.LayoutParams(-2, -2));
        Rows.add(steps, r);
        App app = App.get();
        if (!Voice.allowed(a)) step(R.drawable.ic_mic, "Microphone", "To hear you", new View.OnClickListener() { @Override public void onClick(View v) { a.requestPermissions(new String[]{android.Manifest.permission.RECORD_AUDIO}, 6); } });
        if (VeyroAccess.declared(a) && !VeyroAccess.enabled(a)) step(R.drawable.ic_hand, "Hands and eyes", "To send messages, tap, scroll and see your screen", new View.OnClickListener() { @Override public void onClick(View v) { hands(a); } });
        if (Inbox.declared() && !Inbox.allowed(a)) step(R.drawable.ic_chat, "Unread messages", "To read them to you, and send your answers", new View.OnClickListener() { @Override public void onClick(View v) { inbox(a); } });
        if (!VeyroAccess.declared(a) && !Assistant.chosen(a)) step(R.drawable.ic_eye, "Be my assistant", "Opens with the home gesture, and sees your screen when you ask", "Choose", new View.OnClickListener() { @Override public void onClick(View v) { assistant(a); } });
        if (!app.ready() || !Overlay.allowed(a)) step(R.drawable.ic_cloud, "Stay on my screen", "The orb over other apps, and waking up to \u201cVeyro\u201d", new View.OnClickListener() { @Override public void onClick(View v) { ready(true); } });
        if (!Companion.canSeeApps(a)) step(R.drawable.ic_block, "Close apps for you", "To see which app is open. That stays on this phone", new View.OnClickListener() { @Override public void onClick(View v) { Permit.go(a, Permit.USAGE); } });
        if (a.checkSelfPermission(android.Manifest.permission.READ_CONTACTS) != 0) step(R.drawable.ic_chat, "Contacts", "To find people by name. They stay on this phone", new View.OnClickListener() { @Override public void onClick(View v) { a.requestPermissions(new String[]{android.Manifest.permission.READ_CONTACTS}, 7); } });
        if (!Maker.mayOpen(a)) step(R.drawable.ic_pc, "Open other apps", "In the list, allow \u201cOpen new windows while running in the background\u201d", new View.OnClickListener() { @Override public void onClick(View v) { Maker.openSwitch(a); } });
        if (app.ready() && !Maker.steady(a)) step(R.drawable.ic_timer, "Keep running", Maker.xiaomi() ? "Or the battery saver closes the orb. Also allow Autostart in App info" : "Or the battery saver closes the orb after a while", new View.OnClickListener() { @Override public void onClick(View v) { Maker.askSteady(a); } });
        if (!app.cloud.configured()) step(R.drawable.ic_key, "AI brain", "Your own free Google key", "Open", v -> a.open("key"));
    }
    private void step(int icon, String name, String note, View.OnClickListener click) { step(icon, name, note, "Allow", click); }
    private void step(int icon, String name, String note, String button, View.OnClickListener click) {
        LinearLayout r = Rows.row(a, icon, name, null, null), w = (LinearLayout) r.getChildAt(1);
        w.addView(Ui.text(a, note, 15, Ui.MUTED, false), Ui.wide(a, 2));                 // the whole reason, never cut
        TextView b = Ui.button(a, button, steps.getChildCount() < 2, click);
        b.setTextSize(16);
        b.setMinHeight(Ui.dp(a, 44));
        b.setPadding(Ui.dp(a, 15), 0, Ui.dp(a, 15), 0);
        b.setContentDescription(button + " " + name);
        r.addView(b, new LinearLayout.LayoutParams(-2, -2));
        Rows.add(steps, r);
    }
    /** Android has no direct question for this, so it says what to pick before Android's own screen. */
    static void assistant(final MainActivity a) {
        Ui.ask(a, "Make Veyro your assistant", "Veyro then opens when you swipe up from a bottom corner, or hold the home button. When you ask about your screen, Android shows it to Veyro. It leaves out passwords and protected screens.\n\nThis replaces Gemini or Google Assistant on that gesture. You can change it back in the same place.\n\nNext: tap Default digital assistant app, then choose Veyro.",
                "Continue", () -> { try { a.startActivity(new Intent(Settings.ACTION_VOICE_INPUT_SETTINGS)); } catch (RuntimeException e) { a.startActivity(new Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)); } }, "Not now", null, false);
    }
    static void inbox(final MainActivity a) {
        Ui.ask(a, "Read and answer your messages", "This lets Veyro see your notifications. It only looks at message apps, only when you ask, and leaves out codes. What it reads goes to the AI for that one request and isn't kept.\n\nAnswers go out only after you agree.\n\nNext: find Veyro in the list and switch it on.",
                "Continue", () -> Permit.go(a, Permit.NOTES), "Not now", null, false);
    }
    /** Says plainly what this permission means before Android's own screen. */
    static void hands(final MainActivity a) {
        Ui.ask(a, "Veyro hands and eyes", "This lets Veyro read what's on your screen and tap, type and scroll in your apps, using Android's accessibility access.\n\nIt does that only while carrying out something you asked. It asks before sending, and never touches passwords, banking or payment apps.\n\nNext: find Veyro in the list and switch it on."
                + (Permit.strict(Permit.HANDS) ? "\n\nIf Android refuses, come back here and I'll show you how to allow it." : ""), "Continue", () -> Permit.go(a, Permit.HANDS), "Not now", null, false);
    }
    private void ready(boolean on) { ready(a, on); refresh(); }
    static void ready(MainActivity a, boolean on) {
        App.get().prefs.edit().putBoolean("ready", on).apply();
        a.askNotifications();
        if (on && !Overlay.allowed(a)) BlockPage.overlay(a); else Companion.update(a);
    }
}
