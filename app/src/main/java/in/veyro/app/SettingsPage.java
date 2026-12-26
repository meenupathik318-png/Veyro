package in.veyro.app;

import android.content.Intent;
import android.net.Uri;
import android.provider.Settings;
import android.view.View;
import android.widget.CompoundButton;
import android.widget.LinearLayout;

/** Every switch here does something. */
final class SettingsPage extends MainActivity.Page {
    private MainActivity a;
    private LinearLayout languages, brain, pcCard, steps, stay, ease;
    private android.widget.TextView teach;
    private String drawn = "", busy = "";

    @Override View build(final MainActivity a) {
        this.a = a;
        drawn = "";
        LinearLayout l = MainActivity.page(a, "Settings");
        l.addView(Ui.button(a, "Check that everything works", false, new View.OnClickListener() { @Override public void onClick(View x) { Checkup.open(a); } }), Ui.wide(a, 14));
        steps = Ui.card(a);
        l.addView(steps, Ui.wide(a, 14));
        brain = Ui.card(a);
        l.addView(brain, Ui.wide(a, 14));
        pcCard = Ui.card(a);
        LinearLayout e = Ui.card(a);
        e.addView(Ui.title(a, "Live conversation"));
        e.addView(Ui.text(a, "Veyro hears you while you speak and answers right away. You can interrupt it. What you say in a conversation goes to Google's live AI, with your own free key.", 15, Ui.MUTED, false), Ui.wide(a, 4));
        toggle(e, "live", "Talk live", "Off: the phone's own speech service listens first, which is slower.", true);
        e.addView(Ui.text(a, "When nobody says anything, end it after", 16, Ui.TEXT, false), Ui.wide(a, 10));
        stay = Ui.row(a);
        e.addView(stay, Ui.wide(a, 8));
        e.addView(Ui.button(a, "Try another live voice", false, new View.OnClickListener() { @Override public void onClick(View x) {
            java.util.List<String> l = java.util.Arrays.asList("", "Aoede", "Charon", "Fenrir", "Kore", "Leda", "Orus", "Puck", "Zephyr");
            String n = l.get((l.indexOf(App.get().prefs.getString("live_voice", "")) + 1) % l.size());
            App.get().prefs.edit().putString("live_voice", n).putInt("live_plain", 0).apply();
            Talk.refreshed();
            android.widget.Toast.makeText(a, n.isEmpty() ? "Google's usual voice. Talk to Veyro to hear it." : "Voice: " + n + ". Talk to Veyro to hear it.", android.widget.Toast.LENGTH_LONG).show();
        } }), Ui.wide(a, 12));
        l.addView(e, Ui.wide(a, 14));

        LinearLayout v = Ui.card(a);
        v.addView(Ui.title(a, "Voice"));
        v.addView(Ui.text(a, "The language you speak. Typed Hinglish always works.", 15, Ui.MUTED, false), Ui.wide(a, 4));
        languages = Ui.row(a);
        v.addView(languages, Ui.wide(a, 10));
        toggle(v, "speak", "Speak replies", null, true);
        toggle(v, "hands_free", "Keep the conversation going", "The panel listens again after each answer, until you stay quiet.", true);
        toggle(v, "natural_voice", "More natural voice", "Speaks through Google's online voices. Starts a moment later.", false);
        toggle(v, "offline_speech", "Offline speech", "Saves data. The language has to be downloaded in the phone's speech settings.", false);
        v.addView(Ui.button(a, "Try another voice", false, new View.OnClickListener() { @Override public void onClick(View x) { Voice.another(a); } }), Ui.wide(a, 12));
        l.addView(v, Ui.wide(a, 14));

        LinearLayout q = Ui.card(a);
        q.addView(Ui.title(a, "Always with you"));
        q.addView(Ui.toggle(a, "Keep the orb on my screen", "Over every app. Tap it to talk, drag it to move.", App.get().ready(), new CompoundButton.OnCheckedChangeListener() { @Override public void onCheckedChanged(CompoundButton b, boolean on) { ready(on); } }), Ui.wide(a, 6));
        q.addView(Ui.toggle(a, "Wake up when I say \u201cVeyro\u201d", "The name is recognised on this phone. Listens while the screen is on, and uses some battery." + (android.os.Build.VERSION.SDK_INT < 29 ? " On this Android version other apps can't record sound meanwhile." : ""), App.get().wakes(), new CompoundButton.OnCheckedChangeListener() { @Override public void onCheckedChanged(CompoundButton b, boolean on) { App.get().prefs.edit().putBoolean("wake", on).apply(); Companion.update(a); Companion.ears(); } }), Ui.wide(a, 6));
        q.addView(Ui.text(a, "How easily the name wakes it", 16, Ui.TEXT, false), Ui.wide(a, 10));
        ease = Ui.row(a);
        q.addView(ease, Ui.wide(a, 8));
        teach = Ui.button(a, "Teach it your voice", true, new View.OnClickListener() { @Override public void onClick(View x) { Lesson.open(a); } });
        q.addView(teach, Ui.wide(a, 12));
        toggle(q, "ai_ears", "Let the AI hear the request", "What you say right after the name goes to your AI as sound, so nothing gets lost. Off: the phone's own speech service writes it down.", true);
        toggle(q, "ask_send", "Ask before sending a message", "Off: messages go out as soon as they're written.", true);
        q.addView(Ui.button(a, "Assistant gesture", false, new View.OnClickListener() { @Override public void onClick(View x) { assistant(a); } }), Ui.wide(a, 12));
        l.addView(q, Ui.wide(a, 14));

        l.addView(pcCard, Ui.wide(a, 14));

        LinearLayout w = Ui.card(a);
        w.addView(Ui.title(a, "How you answer messages"));
        w.addView(Ui.text(a, "Veyro follows this whenever it writes a reply for you. For example: Answer in English if they ever wrote in English. Leave out chats that only say thanks or ok.", 15, Ui.MUTED, false), Ui.wide(a, 4));
        final android.widget.EditText rules = Ui.field(a, "Your own rules", new Ui.OnText() { @Override public void entered(String t) { } });
        rules.setSingleLine(false);
        rules.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE | android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        rules.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_NONE);
        rules.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(1500)});
        rules.setMinLines(2);
        rules.setPadding(Ui.dp(a, 18), Ui.dp(a, 12), Ui.dp(a, 18), Ui.dp(a, 12));
        rules.setText(App.get().prefs.getString("reply_rules", ""));
        rules.addTextChangedListener(new android.text.TextWatcher() { @Override public void beforeTextChanged(CharSequence x, int i, int n, int m) { } @Override public void onTextChanged(CharSequence x, int i, int n, int m) { } @Override public void afterTextChanged(android.text.Editable x) { App.get().prefs.edit().putString("reply_rules", x.toString().trim()).apply(); } });
        w.addView(rules, Ui.wide(a, 10));
        l.addView(w, Ui.wide(a, 14));

        LinearLayout d = Ui.card(a);
        d.addView(Ui.title(a, "You and this phone"));
        final android.widget.EditText me = Ui.field(a, "Your name", new Ui.OnText() { @Override public void entered(String t) { } });
        me.setText(App.get().prefs.getString("name", App.get().name()));
        me.setOnFocusChangeListener(new View.OnFocusChangeListener() { @Override public void onFocusChange(View x, boolean has) { if (!has) App.get().prefs.edit().putString("name", me.getText().toString().trim()).apply(); } });
        d.addView(me, Ui.wide(a, 10));
        toggle(d, "updates", "Tell me about new versions", "Looks at Veyro's GitHub page twice a day at most.", true);
        toggle(d, "calm", "Calm motion", "Keeps the clouds still. Uses the least battery.", false);
        d.addView(Ui.button(a, "Permissions for Veyro", false, new View.OnClickListener() { @Override public void onClick(View x) { a.startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + a.getPackageName()))); } }), Ui.wide(a, 10));
        l.addView(d, Ui.wide(a, 14));

        LinearLayout p = Ui.card(a);
        p.addView(Ui.title(a, "Your data"));
        p.addView(Ui.text(a, "Veyro recognises its name on this phone and forgets the sound. From then until the conversation ends, what you say goes to your AI. Veyro looks at a screen only for something you asked, or when you speak while its eye is on, and sends that screen to the AI. It reads messages only when you ask, and leaves codes out. Password boxes, banking and payment apps are off limits. Veyro's own browser keeps its cookies apart from your usual one, and you can clear them here. Reminders, memories and focus stay on this phone, and on your PC if you pair it. Commands Veyro knows never leave the phone. What you say to the AI goes to Google Gemini (or Groq) with your own key, and Google may use what free accounts send to improve its products. Your voice goes to the phone's own speech service, as with the keyboard mic.", 15, Ui.MUTED, false), Ui.wide(a, 6));
        p.addView(Ui.button(a, "Clear Veyro's browser", false, new View.OnClickListener() { @Override public void onClick(View x) {
            android.webkit.CookieManager.getInstance().removeAllCookies(null);
            android.webkit.WebStorage.getInstance().deleteAllData();
            android.widget.Toast.makeText(a, "Veyro's browser is empty again.", android.widget.Toast.LENGTH_SHORT).show();
        } }), Ui.wide(a, 12));
        l.addView(p, Ui.wide(a, 14));
        if (!VeyroAccess.declared(a)) {
            LinearLayout h = Ui.card(a);
            h.addView(Ui.title(a, "Tapping inside other apps"));
            h.addView(Ui.text(a, "This version can't do that. Android's safety check stops downloaded apps that can, so there's a second version for it. It's put on the phone from a PC with a cable, on top of this one, and keeps everything.", 15, Ui.MUTED, false), Ui.wide(a, 4));
            h.addView(Ui.button(a, "How to get it", false, new View.OnClickListener() { @Override public void onClick(View x) { new android.app.AlertDialog.Builder(a).setTitle("The version with hands").setMessage(Checkup.HANDS).setPositiveButton("Close", null).show(); } }), Ui.wide(a, 12));
            l.addView(h, Ui.wide(a, 14));
        }
        l.addView(Ui.text(a, "Veyro " + version(), 14, Ui.MUTED, false), Ui.wide(a, 16));
        return MainActivity.scroll(a, l);
    }
    private void chips(LinearLayout row, final String key, int usual, Object[][] list) {
        row.removeAllViews();
        for (final Object[] x : list) {
            LinearLayout.LayoutParams p = Ui.share();
            p.leftMargin = row.getChildCount() == 0 ? 0 : Ui.dp(a, 8);
            android.widget.TextView c = Ui.chip(a, (String) x[1], App.get().prefs.getInt(key, usual) == (Integer) x[0], new View.OnClickListener() { @Override public void onClick(View v) { App.get().prefs.edit().putInt(key, (Integer) x[0]).apply(); if (key.startsWith("wake")) Companion.relearn(); refresh(); } });
            c.setPadding(Ui.dp(a, 6), Ui.dp(a, 6), Ui.dp(a, 6), Ui.dp(a, 6));
            row.addView(c, p);
        }
    }
    private String version() { try { return a.getPackageManager().getPackageInfo(a.getPackageName(), 0).versionName; } catch (android.content.pm.PackageManager.NameNotFoundException e) { return ""; } }

    private void toggle(LinearLayout card, final String key, String name, String note, boolean usual) {
        card.addView(Ui.toggle(a, name, note, App.get().prefs.getBoolean(key, usual), new CompoundButton.OnCheckedChangeListener() { @Override public void onCheckedChanged(CompoundButton b, boolean on) { App.get().prefs.edit().putBoolean(key, on).apply(); if (key.equals("speak") && !on) Voice.hush(); } }), Ui.wide(a, 6));
    }

    // ---------------------------------------------------------------- what's needed to be fully on
    static int stepsLeft(android.content.Context c) {
        App app = App.get();
        return (app.cloud.configured() ? 0 : 1) + (Voice.allowed(c) ? 0 : 1) + (VeyroAccess.declared(c) ? VeyroAccess.enabled(c) ? 0 : 1 : Assistant.chosen(c) ? 0 : 1) + (app.ready() && Overlay.allowed(c) ? 0 : 1)
                + (c.checkSelfPermission(android.Manifest.permission.READ_CONTACTS) == 0 ? 0 : 1) + (Maker.mayOpen(c) ? 0 : 1) + (!Inbox.declared() || Inbox.allowed(c) ? 0 : 1) + (!app.ready() || Maker.steady(c) ? 0 : 1);
    }
    private void steps() {
        steps.removeAllViews();
        int left = stepsLeft(a);
        steps.setVisibility(left == 0 ? View.GONE : View.VISIBLE);
        if (left == 0) return;
        steps.addView(Ui.title(a, left == 1 ? "One step left" : left + " steps left"));
        App app = App.get();
        if (!Voice.allowed(a)) step(R.drawable.ic_mic, "Microphone", "To hear you", new View.OnClickListener() { @Override public void onClick(View v) { a.requestPermissions(new String[]{android.Manifest.permission.RECORD_AUDIO}, 6); } });
        if (VeyroAccess.declared(a) && !VeyroAccess.enabled(a)) step(R.drawable.ic_hand, "Hands and eyes", "To send messages, tap, scroll and see your screen", new View.OnClickListener() { @Override public void onClick(View v) { hands(a); } });
        if (Inbox.declared() && !Inbox.allowed(a)) step(R.drawable.ic_chat, "Unread messages", "To read them to you, and send your answers", new View.OnClickListener() { @Override public void onClick(View v) { inbox(a); } });
        if (!VeyroAccess.declared(a) && !Assistant.chosen(a)) step(R.drawable.ic_eye, "Be my assistant", "Opens with the home gesture, and sees your screen when you ask", "Choose", new View.OnClickListener() { @Override public void onClick(View v) { assistant(a); } });
        if (!app.ready() || !Overlay.allowed(a)) step(R.drawable.ic_cloud, "Stay on my screen", "The orb over other apps, and waking up to \u201cVeyro\u201d", new View.OnClickListener() { @Override public void onClick(View v) { ready(true); } });
        if (a.checkSelfPermission(android.Manifest.permission.READ_CONTACTS) != 0) step(R.drawable.ic_chat, "Contacts", "To find people by name. They stay on this phone", new View.OnClickListener() { @Override public void onClick(View v) { a.requestPermissions(new String[]{android.Manifest.permission.READ_CONTACTS}, 7); } });
        if (!Maker.mayOpen(a)) step(R.drawable.ic_pc, "Open other apps", "In the list, allow \u201cOpen new windows while running in the background\u201d", new View.OnClickListener() { @Override public void onClick(View v) { Maker.openSwitch(a); } });
        if (app.ready() && !Maker.steady(a)) step(R.drawable.ic_timer, "Keep running", Maker.xiaomi() ? "Or the battery saver closes the orb. Also allow Autostart in App info" : "Or the battery saver closes the orb after a while", new View.OnClickListener() { @Override public void onClick(View v) { Maker.askSteady(a); } });
        if (!app.cloud.configured()) step(R.drawable.ic_spark, "AI brain", "Your free Google key, just below", null);
    }
    private void step(int icon, String name, String note, View.OnClickListener click) { step(icon, name, note, "Allow", click); }
    private void step(int icon, String name, String note, String button, View.OnClickListener click) {
        LinearLayout r = Ui.row(a), w = Ui.column(a);
        r.setMinimumHeight(Ui.dp(a, 72));
        android.widget.ImageView i = new android.widget.ImageView(a);
        i.setImageResource(icon);
        i.setImageTintList(android.content.res.ColorStateList.valueOf(Ui.AMBER));
        r.addView(i, new LinearLayout.LayoutParams(Ui.dp(a, 24), Ui.dp(a, 24)));
        w.setPadding(Ui.dp(a, 16), 0, Ui.dp(a, 8), 0);
        w.addView(Ui.text(a, name, 17, Ui.TEXT, true));
        w.addView(Ui.text(a, note, 15, Ui.MUTED, false));
        r.addView(w, Ui.share());
        if (click != null) { android.widget.TextView b = Ui.button(a, button, true, click); b.setMinHeight(Ui.dp(a, 44)); b.setContentDescription(button + " " + name); r.addView(b, new LinearLayout.LayoutParams(-2, -2)); }
        steps.addView(r, Ui.wide(a, 10));
    }
    /** Android has no direct question for this, so it says what to pick before Android's own screen. */
    static void assistant(final MainActivity a) {
        new android.app.AlertDialog.Builder(a).setTitle("Make Veyro your assistant").setMessage("Veyro then opens when you swipe up from a bottom corner, or hold the home button. When you ask about your screen, Android shows it to Veyro. It leaves out passwords and protected screens.\n\nThis replaces Gemini or Google Assistant on that gesture. You can change it back in the same place.\n\nNext: tap Default digital assistant app, then choose Veyro.")
                .setPositiveButton("Continue", new android.content.DialogInterface.OnClickListener() { @Override public void onClick(android.content.DialogInterface d, int w) {
                    try { a.startActivity(new Intent(Settings.ACTION_VOICE_INPUT_SETTINGS)); } catch (RuntimeException e) { a.startActivity(new Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)); }
                } }).setNegativeButton("Not now", null).show();
    }
    static void inbox(final MainActivity a) {
        new android.app.AlertDialog.Builder(a).setTitle("Read and answer your messages").setMessage("This lets Veyro see your notifications. It only looks at message apps, only when you ask, and leaves out codes. What it reads goes to the AI for that one request and isn't kept.\n\nAnswers go out only after you agree.\n\nNext: find Veyro in the list and switch it on.")
                .setPositiveButton("Continue", new android.content.DialogInterface.OnClickListener() { @Override public void onClick(android.content.DialogInterface d, int w) { a.startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)); } }).setNegativeButton("Not now", null).show();
    }
    /** Says plainly what this permission means before Android's own screen. */
    static void hands(final MainActivity a) {
        new android.app.AlertDialog.Builder(a).setTitle("Veyro hands and eyes").setMessage("This lets Veyro read what's on your screen and tap, type and scroll in your apps, using Android's accessibility access.\n\nIt does that only while carrying out something you asked. It asks before sending, and never touches passwords, banking or payment apps.\n\n"
                + "Next: find Veyro in the list and switch it on." + (android.os.Build.VERSION.SDK_INT >= 33 ? "\n\nIf Android says \u201cRestricted setting\u201d, tap App info here, then the three dots at the top, then Allow restricted settings. Then come back." : ""))
                .setPositiveButton("Continue", new android.content.DialogInterface.OnClickListener() { @Override public void onClick(android.content.DialogInterface d, int w) {
                    String me = new android.content.ComponentName(a, VeyroAccess.class).flattenToString();
                    android.os.Bundle b = new android.os.Bundle();
                    b.putString(":settings:fragment_args_key", me);
                    a.startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).putExtra(":settings:fragment_args_key", me).putExtra(":settings:show_fragment_args", b));
                } })
                .setNeutralButton("App info", new android.content.DialogInterface.OnClickListener() { @Override public void onClick(android.content.DialogInterface d, int w) { a.startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + a.getPackageName()))); } })
                .setNegativeButton("Not now", null).show();
    }
    private void ready(boolean on) {
        App.get().prefs.edit().putBoolean("ready", on).apply();
        a.askNotifications();
        if (on && !Overlay.allowed(a)) BlockPage.overlay(a); else Companion.update(a);
        refresh();
    }

    // ---------------------------------------------------------------- the AI brain
    private void brain() {
        final App app = App.get();
        brain.removeAllViews();
        brain.addView(Ui.title(a, "AI brain"));
        boolean on = app.cloud.configured();
        brain.addView(Ui.text(a, on ? "On. Ask or tell Veyro anything." : "This is what lets Veyro talk about anything. You need your own free key from Google. No card needed: don't turn on billing, and it can never cost you anything.", 15, on ? Ui.GREEN : Ui.MUTED, false), Ui.wide(a, 4));
        if (!on) {
            brain.addView(Ui.text(a, "1. Get the key, sign in with Google and tap Create API key\n2. Copy it\n3. Paste it here and save", 15, Ui.TEXT, false), Ui.wide(a, 10));
            brain.addView(Ui.button(a, "Get my free key", true, new View.OnClickListener() { @Override public void onClick(View v) { a.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://aistudio.google.com/apikey"))); } }), Ui.wide(a, 10));
        }
        provider("gemini", "Gemini key", "Chat, screen and videos");
        if (on) {
            provider("groq", "Groq key (optional)", "A second free allowance when Gemini's runs out, from console.groq.com");
            toggle(brain, "ai_memory", "Let the AI use my memories", "Sends what you asked Veyro to remember along with your messages.", false);
        }
    }
    private void provider(final String p, String name, String note) {
        final App app = App.get();
        if (app.cloud.has(p)) {
            LinearLayout r = Ui.row(a), w = Ui.column(a);
            w.addView(Ui.text(a, name.replace(" (optional)", ""), 16, Ui.TEXT, false));
            w.addView(Ui.text(a, "Saved, encrypted on this phone", 14, Ui.MUTED, false));
            r.addView(w, Ui.share());
            r.addView(Ui.icon(a, R.drawable.ic_close, Ui.MUTED, "Remove " + name, new View.OnClickListener() { @Override public void onClick(View v) { app.keys.put(p, ""); app.cloud.forgetTrouble(); Talk.refreshed(); app.tell(); refresh(); } }), new LinearLayout.LayoutParams(Ui.dp(a, 48), Ui.dp(a, 48)));
            brain.addView(r, Ui.wide(a, 8));
            return;
        }
        final Ui.OnText save = new Ui.OnText() { @Override public void entered(final String t) {
            busy = "Checking your key…";
            refresh();
            App.WORK.execute(new Runnable() { @Override public void run() {
                String why = "";
                try { String k = t.replaceAll("\\s", ""); if (k.length() < 20) throw new in.veyro.core.Refused("That's too short to be a key. Copy the whole thing."); app.cloud.check(p, k); app.keys.put(p, k); } catch (in.veyro.core.Refused e) { why = e.getMessage(); }
                final String w = why;
                App.MAIN.post(new Runnable() { @Override public void run() { busy = ""; Talk.refreshed(); app.tell(); if (!a.isDestroyed()) { refresh(); android.widget.Toast.makeText(a, w.isEmpty() ? "Veyro's AI brain is on." : w, android.widget.Toast.LENGTH_LONG).show(); } } });
            } });
        } };
        final android.widget.EditText f = Ui.field(a, name, save);
        f.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        f.setTypeface(Ui.PLAIN);
        f.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_DONE | android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        if (android.os.Build.VERSION.SDK_INT >= 26) f.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        LinearLayout r = Ui.row(a);
        r.addView(f, Ui.share());
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-2, -2);
        sp.leftMargin = Ui.dp(a, 8);
        r.addView(Ui.button(a, "Save", false, new View.OnClickListener() { @Override public void onClick(View v) { Ui.submit(f, save); } }), sp);
        brain.addView(r, Ui.wide(a, 12));
        brain.addView(Ui.text(a, busy.isEmpty() ? note : busy, 14, Ui.MUTED, false), Ui.wide(a, 4));
    }

    // ---------------------------------------------------------------- your PC
    private void pc() {
        final App app = App.get();
        pcCard.removeAllViews();
        pcCard.addView(Ui.title(a, "Your PC"));
        if (app.pc.pc() != null) {
            pcCard.addView(Ui.text(a, "Paired with " + app.pc.pc().name + ". " + app.pc.state, 15, Ui.MUTED, false), Ui.wide(a, 4));
            pcCard.addView(Ui.text(a, "Try: \u201con my PC, open Notepad\u201d.", 15, Ui.MUTED, false), Ui.wide(a, 4));
            LinearLayout r = Ui.row(a);
            r.addView(Ui.button(a, "Sync now", false, new View.OnClickListener() { @Override public void onClick(View v) { app.pc.state = "Syncing…"; app.pc.soon(true); refresh(); } }), Ui.share());
            LinearLayout.LayoutParams g = Ui.share();
            g.leftMargin = Ui.dp(a, 8);
            r.addView(Ui.button(a, "Unpair", false, new View.OnClickListener() { @Override public void onClick(View v) { app.pc.unpair(); } }), g);
            pcCard.addView(r, Ui.wide(a, 10));
            return;
        }
        pcCard.addView(Ui.text(a, "Share memories, reminders and focus sessions, and give your PC commands from here. Needs Veyro 1.1 on the PC and the same Wi-Fi.", 15, Ui.MUTED, false), Ui.wide(a, 4));
        pcCard.addView(Ui.text(a, "On the PC open Settings, Your phone, Pair a phone. Scan the code with your camera, or type it here:", 15, Ui.MUTED, false), Ui.wide(a, 8));
        final android.widget.EditText host = Ui.field(a, "PC address, like 192.168.1.5", new Ui.OnText() { @Override public void entered(String t) { } });
        final android.widget.EditText code = Ui.field(a, "12-letter code", new Ui.OnText() { @Override public void entered(String t) { } });
        host.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        code.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS | android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        pcCard.addView(host, Ui.wide(a, 10));
        pcCard.addView(code, Ui.wide(a, 8));
        pcCard.addView(Ui.button(a, "Pair with PC", false, new View.OnClickListener() { @Override public void onClick(View v) { if (host.length() > 0 && code.length() > 0) pair(code.getText().toString(), host.getText().toString()); } }), Ui.wide(a, 10));
    }
    void pair(final String code, final String host) {
        final App app = App.get();
        android.widget.Toast.makeText(a, "Pairing…", android.widget.Toast.LENGTH_SHORT).show();
        App.WORK.execute(new Runnable() { @Override public void run() {
            String why = "Paired with your PC.";
            try { app.pc.pair(code, host); } catch (in.veyro.core.Refused e) { why = e.getMessage(); } catch (java.io.IOException | NumberFormatException e) { why = "I couldn't reach that PC. Check the address, and that both are on the same Wi-Fi."; }
            final String w = why;
            App.MAIN.post(new Runnable() { @Override public void run() { app.tell(); if (!a.isDestroyed()) android.widget.Toast.makeText(a, w, android.widget.Toast.LENGTH_LONG).show(); } });
        } });
    }

    @Override void refresh() {
        steps();
        String key = App.get().cloud.has("gemini") + "|" + App.get().cloud.has("groq") + "|" + busy + "|" + App.get().pc.state + "|" + (App.get().pc.pc() != null);
        if (!key.equals(drawn)) { drawn = key; brain(); pc(); }                            // not while you're typing in one of the fields
        chips(stay, "stay", 45, new Object[][]{{20, "20 s"}, {45, "45 s"}, {120, "2 min"}, {0, "Never"}});
        chips(ease, "wake_ease", 1, new Object[][]{{0, "Strict"}, {1, "Normal"}, {2, "Easy"}});
        teach.setText(Wake.marks() != null ? "Teach it your voice again" : "Teach it your voice");
        languages.removeAllViews();
        for (final String[] x : new String[][]{{"mix", "Both"}, {"en-IN", "English"}, {"hi-IN", "Hindi"}}) {
            LinearLayout.LayoutParams lp = Ui.share();
            lp.leftMargin = x[0].equals("mix") ? 0 : Ui.dp(a, 8);
            languages.addView(Ui.chip(a, x[1], App.get().language().equals(x[0]), new View.OnClickListener() { @Override public void onClick(View v) { App.get().prefs.edit().putString("language", x[0]).apply(); refresh(); } }), lp);
        }
    }
}
