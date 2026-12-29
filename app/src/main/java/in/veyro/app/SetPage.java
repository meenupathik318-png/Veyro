package in.veyro.app;

import android.content.Intent;
import android.net.Uri;
import android.provider.Settings;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

/** One group of settings on a page of its own. Every switch here does something. */
final class SetPage extends MainActivity.Page {
    private final String kind;
    private MainActivity a;
    private LinearLayout l, box;
    private TextView teach;
    private String drawn = "", busy = "";
    SetPage(String k) { kind = k; }

    @Override View build(final MainActivity a) {
        this.a = a;
        drawn = "";
        box = null;
        l = MainActivity.page(a, kind.equals("voice") ? "Voice and language" : kind.equals("orb") ? "Orb and wake word" : kind.equals("messages") ? "Messages" : kind.equals("key") ? "Google key" : kind.equals("look") ? "Appearance" : kind.equals("pc") ? "Your PC" : "Privacy and data");
        switch (kind) {
            case "voice": voice(); break;
            case "orb": orb(); break;
            case "messages": messages(); break;
            case "look": look(); break;
            case "data": data(); break;
            default: box = Ui.card(a); l.addView(box, Ui.wide(a, 10));
        }
        return MainActivity.scroll(a, l);
    }
    @Override void refresh() {
        if (teach != null) teach.setText(Wake.marks() != null ? "Teach it your voice again" : "Teach it your voice");
        if (box == null) return;
        String key = App.get().cloud.has("gemini") + "|" + App.get().cloud.has("groq") + "|" + busy + "|" + App.get().pc.state + "|" + (App.get().pc.pc() != null);
        if (key.equals(drawn)) return;                                                     // not while you're typing in one of the fields
        drawn = key;
        box.removeAllViews();
        if (kind.equals("key")) brain(); else pc();
    }

    // ---------------------------------------------------------------- the parts they're made of
    private LinearLayout group(String name) { if (!name.isEmpty()) Rows.head(l, name); LinearLayout g = Ui.column(a); l.addView(g, Ui.wide(a, 10)); return g; }
    private void note(String t) { TextView v = Ui.text(a, t, 15, Ui.MUTED, false); v.setLineSpacing(0, 1.1f); v.setPadding(Ui.dp(a, 4), 0, Ui.dp(a, 4), 0); l.addView(v, Ui.wide(a, 8)); }
    private void toggle(LinearLayout into, final String key, String name, String note, boolean usual) {
        Rows.add(into, Rows.toggle(a, 0, name, note, App.get().prefs.getBoolean(key, usual), (b, on) -> { App.get().prefs.edit().putBoolean(key, on).apply(); if (key.equals("speak") && !on) Voice.hush(); }), 16);
    }
    private void number(final String key, int usual, final int[] all, String... names) {
        int at = 0, now = App.get().prefs.getInt(key, usual);
        for (int i = 0; i < all.length; i++) if (all[i] == now) at = i;
        pick(names, at, i -> { App.get().prefs.edit().putInt(key, all[i]).apply(); if (key.startsWith("wake")) Companion.relearn(); });
    }
    private void pick(String[] names, int at, java.util.function.IntConsumer then) {
        final LinearLayout[] c = {null};
        c[0] = Rows.choice(a, names, at, i -> { Rows.choose(c[0], i); then.accept(i); });
        l.addView(c[0], Ui.wide(a, 10));
    }

    // ---------------------------------------------------------------- how it talks
    private void voice() {
        final String[] speak = {"mix", "en-IN", "hi-IN"};
        l.addView(head("I speak"), Ui.wide(a, 10));
        pick(new String[]{"Both", "English", "Hindi"}, Math.max(0, java.util.Arrays.asList(speak).indexOf(App.get().language())), i -> { App.get().prefs.edit().putString("language", speak[i]).apply(); Talk.refreshed(); });
        note("If only one language is chosen, Veyro mixes up fewer words. Typed Hinglish always works.");
        LinearLayout g = group("Conversation");
        toggle(g, "live", "Talk live", "Hears you while you speak and answers at once. What you say goes to Google's live AI with your own free key. Off: the phone's own speech service listens first, which is slower.", true);
        toggle(g, "speak", "Speak replies", null, true);
        toggle(g, "hands_free", "Keep the conversation going", "Listens again after each answer, until you stay quiet.", true);
        Rows.head(l, "When it's quiet, end after");
        number("stay", 45, new int[]{20, 45, 120, 0}, "20 s", "45 s", "2 min", "Never");
        g = group("The sound of its voice");
        final java.util.List<String> all = java.util.Arrays.asList("", "Aoede", "Charon", "Fenrir", "Kore", "Leda", "Orus", "Puck", "Zephyr");
        LinearLayout v = Rows.row(a, R.drawable.ic_voice, "Voice in a live talk", "", null);
        final TextView is = (TextView) ((LinearLayout) v.getChildAt(1)).getChildAt(1);
        final Runnable show = () -> { String n = App.get().prefs.getString("live_voice", ""); is.setText(n.isEmpty() ? "Google's usual one" : n); };
        show.run();
        v.addView(small("Next", "Next live voice", x -> {
            App.get().prefs.edit().putString("live_voice", all.get((all.indexOf(App.get().prefs.getString("live_voice", "")) + 1) % all.size())).putInt("live_plain", 0).putString("live_less", "").apply();
            Talk.refreshed();
            show.run();
        }), new LinearLayout.LayoutParams(-2, -2));
        Rows.add(g, v);
        LinearLayout w = Rows.row(a, R.drawable.ic_play, "Voice for other answers", "The phone's own voices", null);
        w.addView(small("Next", "Try another voice", x -> Voice.another(a)), new LinearLayout.LayoutParams(-2, -2));
        Rows.add(g, w);
        g = group("");
        toggle(g, "natural_voice", "More natural voice", "Speaks through Google's online voices. Starts a moment later.", false);
        toggle(g, "offline_speech", "Offline speech", "Saves data. The language has to be downloaded in the phone's speech settings.", false);
    }
    private TextView head(String t) { TextView v = Ui.title(a, t); v.setPadding(Ui.dp(a, 4), 0, 0, 0); return v; }
    private TextView small(String t, String what, View.OnClickListener go) { TextView b = Ui.button(a, t, false, go); b.setTextSize(16); b.setMinHeight(Ui.dp(a, 44)); b.setPadding(Ui.dp(a, 15), 0, Ui.dp(a, 15), 0); b.setContentDescription(what); return b; }

    // ---------------------------------------------------------------- the orb and its name
    private void orb() {
        LinearLayout g = group("");
        Rows.add(g, Rows.toggle(a, 0, "Keep the orb on my screen", "Over every app. Tap it to talk, drag it to move.", App.get().ready(), (b, on) -> SettingsPage.ready(a, on)), 16);
        Rows.add(g, Rows.toggle(a, 0, "Wake up when I say \u201cVeyro\u201d", "The name is recognised on this phone. Listens while the screen is on, and uses some battery." + (android.os.Build.VERSION.SDK_INT < 29 ? " On this Android version other apps can't record sound meanwhile." : ""), App.get().wakes(), (b, on) -> { App.get().prefs.edit().putBoolean("wake", on).apply(); Companion.update(a); Companion.ears(); }), 16);
        toggle(g, "ai_ears", "Let the AI hear the request", "What you say right after the name goes to your AI as sound, so nothing gets lost. Off: the phone's own speech service writes it down.", true);
        Rows.head(l, "How easily the name wakes it");
        number("wake_ease", 1, new int[]{0, 1, 2}, "Strict", "Normal", "Easy");
        note("Wakes up by itself? Choose Strict. Doesn't hear you? Teach it your voice first, then try Easy.");
        teach = Ui.button(a, "Teach it your voice", true, v -> Lesson.open(a));
        l.addView(teach, Ui.wide(a, 14));
        g = group("Another way to call it");
        Rows.add(g, Rows.row(a, R.drawable.ic_hand, "Assistant gesture", "Swipe up from a corner, or hold the home button", v -> SettingsPage.assistant(a)));
    }

    // ---------------------------------------------------------------- messages
    private void messages() {
        LinearLayout g = group("");
        toggle(g, "ask_send", "Ask before sending a message", "Off: messages go out as soon as they're written.", true);
        Rows.head(l, "How you answer people");
        note("Veyro follows this whenever it writes a reply for you.");
        final android.widget.EditText rules = Ui.field(a, "For example: Answer in English if they ever wrote in English. Leave out chats that only say thanks or ok.", t -> { });
        rules.setSingleLine(false);
        rules.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE | android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        rules.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_NONE);
        rules.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(1500)});
        rules.setMinLines(4);
        rules.setGravity(android.view.Gravity.TOP);
        int p = Ui.dp(a, 16);
        rules.setPadding(p, p, p, p);
        rules.setBackground(Ui.surface(a));
        rules.setText(App.get().prefs.getString("reply_rules", ""));
        rules.addTextChangedListener(new android.text.TextWatcher() { @Override public void beforeTextChanged(CharSequence x, int i, int n, int m) { } @Override public void onTextChanged(CharSequence x, int i, int n, int m) { } @Override public void afterTextChanged(android.text.Editable x) { App.get().prefs.edit().putString("reply_rules", x.toString().trim()).apply(); } });
        l.addView(rules, Ui.wide(a, 10));
        if (!VeyroAccess.declared(a)) {
            g = group("Tapping inside other apps");
            Rows.add(g, Rows.row(a, R.drawable.ic_hand, "The version with hands", "Sends for you. It's put on from a PC, on top of this one", v -> Ui.ask(a, "The version with hands", "This version can't tap inside other apps. Android's safety check stops downloaded apps that can, so there's a second version for it. It keeps everything you have here.\n\n" + Checkup.HANDS, "Close", null, "", null, false)));
        }
    }

    // ---------------------------------------------------------------- light or dark
    private void look() {
        final String[] all = {"", "light", "dark"};
        l.addView(head("Colours"), Ui.wide(a, 10));
        pick(new String[]{"Same as phone", "Light", "Dark"}, Math.max(0, java.util.Arrays.asList(all).indexOf(App.get().prefs.getString("look", ""))), i -> { if (all[i].equals(App.get().prefs.getString("look", ""))) return; App.get().prefs.edit().putString("look", all[i]).apply(); a.recreate(); });
        LinearLayout g = group("Motion");
        toggle(g, "calm", "Calm motion", "Keeps the clouds still. Uses the least battery.", false);
    }

    // ---------------------------------------------------------------- what's kept, and what's sent
    private void data() {
        String[][] all = {
            {"Stays on this phone", "Reminders, memories, homework, exams and focus, and on your PC if you pair it. Commands Veyro knows never leave the phone. Its name is recognised here too, and the sound is forgotten."},
            {"Goes to the AI", "From when you call it until the conversation ends, what you say goes to Google Gemini (or Groq) with your own key. Google may use what free accounts send to improve its products. Without live talk, your voice goes to the phone's own speech service, as with the keyboard mic."},
            {"Your screen", "Veyro looks only for something you asked, or when you speak while its eye is on, and sends that screen to the AI."},
            {"Your messages", "Veyro reads them only when you ask, and leaves codes out."},
            {"Never", "Password boxes, banking and payment apps are off limits."}};
        LinearLayout g = group("");
        for (String[] x : all) {
            LinearLayout c = Ui.column(a);
            int p = Ui.dp(a, 16);
            c.setPadding(p, Ui.dp(a, 13), p, Ui.dp(a, 13));
            c.addView(Ui.text(a, x[0], 17, Ui.TEXT, true));
            TextView t = Ui.text(a, x[1], 15, Ui.MUTED, false);
            t.setLineSpacing(0, 1.1f);
            c.addView(t, Ui.wide(a, 3));
            Rows.add(g, c, 16);
        }
        g = group("Yours to change");
        Rows.add(g, Rows.row(a, R.drawable.ic_lock, "Permissions", "What this phone lets Veyro do", v -> a.startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + a.getPackageName())))));
        Rows.add(g, Rows.row(a, R.drawable.ic_globe, "Clear Veyro's browser", "Its cookies are apart from your usual browser", v -> {
            android.webkit.CookieManager.getInstance().removeAllCookies(null);
            android.webkit.WebStorage.getInstance().deleteAllData();
            android.widget.Toast.makeText(a, "Veyro's browser is empty again.", android.widget.Toast.LENGTH_SHORT).show();
        }));
        toggle(g, "updates", "Tell me about new versions", "Looks at Veyro's GitHub page twice a day at most.", true);
    }

    // ---------------------------------------------------------------- the AI brain
    private void brain() {
        boolean on = App.get().cloud.configured();
        box.addView(Ui.title(a, on ? "The AI brain is on" : "Give Veyro its AI brain"));
        TextView t = Ui.text(a, on ? "Ask or tell Veyro anything." : "This is what lets Veyro talk about anything. You need your own free key from Google. No card needed: don't turn on billing, and it can never cost you anything.", 15, Ui.MUTED, false);
        t.setLineSpacing(0, 1.1f);
        box.addView(t, Ui.wide(a, 4));
        if (!on) {
            box.addView(Ui.text(a, "1. Get the key, sign in with Google and tap Create API key\n2. Copy it\n3. Paste it here and save", 16, Ui.TEXT, false), Ui.wide(a, 12));
            box.addView(Ui.button(a, "Get my free key", true, v -> a.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://aistudio.google.com/apikey")))), Ui.wide(a, 14));
        }
        provider("gemini", "Gemini key", "Chat, screen and videos");
        if (on) {
            provider("groq", "Groq key (optional)", "A second free allowance when Gemini's runs out, from console.groq.com");
            box.addView(Ui.toggle(a, "Let the AI use my memories", "Sends what you asked Veyro to remember along with your messages.", App.get().prefs.getBoolean("ai_memory", false), (b, yes) -> App.get().prefs.edit().putBoolean("ai_memory", yes).apply()), Ui.wide(a, 10));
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
            box.addView(r, Ui.wide(a, 8));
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
        box.addView(r, Ui.wide(a, 12));
        box.addView(Ui.text(a, busy.isEmpty() ? note : busy, 14, Ui.MUTED, false), Ui.wide(a, 4));
    }

    // ---------------------------------------------------------------- your PC
    private void pc() {
        final App app = App.get();
        box.addView(Ui.title(a, app.pc.pc() != null ? "Paired with " + app.pc.pc().name : "Pair your PC"));
        if (app.pc.pc() != null) {
            box.addView(Ui.text(a, app.pc.state, 15, Ui.MUTED, false), Ui.wide(a, 4));
            box.addView(Ui.text(a, "Try: \u201con my PC, open Notepad\u201d.", 15, Ui.MUTED, false), Ui.wide(a, 4));
            LinearLayout r = Ui.row(a);
            r.addView(Ui.button(a, "Sync now", false, new View.OnClickListener() { @Override public void onClick(View v) { app.pc.state = "Syncing…"; app.pc.soon(true); refresh(); } }), Ui.share());
            LinearLayout.LayoutParams g = Ui.share();
            g.leftMargin = Ui.dp(a, 8);
            r.addView(Ui.button(a, "Unpair", false, new View.OnClickListener() { @Override public void onClick(View v) { app.pc.unpair(); } }), g);
            box.addView(r, Ui.wide(a, 10));
            return;
        }
        box.addView(Ui.text(a, "Share memories, reminders and focus sessions, and give your PC commands from here. Needs Veyro 1.1 on the PC and the same Wi-Fi.", 15, Ui.MUTED, false), Ui.wide(a, 4));
        box.addView(Ui.text(a, "On the PC open Settings, Your phone, Pair a phone. Scan the code with your camera, or type it here:", 15, Ui.MUTED, false), Ui.wide(a, 8));
        final android.widget.EditText host = Ui.field(a, "PC address, like 192.168.1.5", new Ui.OnText() { @Override public void entered(String t) { } });
        final android.widget.EditText code = Ui.field(a, "12-letter code", new Ui.OnText() { @Override public void entered(String t) { } });
        host.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        code.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS | android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        box.addView(host, Ui.wide(a, 10));
        box.addView(code, Ui.wide(a, 8));
        box.addView(Ui.button(a, "Pair with PC", true, new View.OnClickListener() { @Override public void onClick(View v) { if (host.length() > 0 && code.length() > 0) pair(a, code.getText().toString(), host.getText().toString()); } }), Ui.wide(a, 10));
    }
    static void pair(final MainActivity a, final String code, final String host) {
        final App app = App.get();
        android.widget.Toast.makeText(a, "Pairing…", android.widget.Toast.LENGTH_SHORT).show();
        App.WORK.execute(new Runnable() { @Override public void run() {
            String why = "Paired with your PC.";
            try { app.pc.pair(code, host); } catch (in.veyro.core.Refused e) { why = e.getMessage(); } catch (java.io.IOException | NumberFormatException e) { why = "I couldn't reach that PC. Check the address, and that both are on the same Wi-Fi."; }
            final String w = why;
            App.MAIN.post(new Runnable() { @Override public void run() { app.tell(); if (!a.isDestroyed()) android.widget.Toast.makeText(a, w, android.widget.Toast.LENGTH_LONG).show(); } });
        } });
    }

}
