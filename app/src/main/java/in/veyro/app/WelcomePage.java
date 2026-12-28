package in.veyro.app;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.net.Uri;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import in.veyro.core.Refused;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;

/** The first minutes with Veyro: one thing at a time, and it goes on by itself when something is done. Everything can wait, and is also found under You. */
final class WelcomePage extends MainActivity.Page {
    private static final class Step { String title, text, button; BooleanSupplier done; Runnable go; int icon; }
    private MainActivity a;
    private LinearLayout l;
    private final List<Step> steps = new ArrayList<>();
    private int at;
    private boolean checking, asked;
    private String wrong = "";
    /** The tests look at one step at a time. */
    int only = -1;

    static boolean needed() { App a = App.get(); return !a.prefs.getBoolean("welcomed", false) && !a.cloud.configured() && a.store.talk(1).isEmpty() && a.focus.blockedApps().isEmpty(); }
    private void step(int icon, String title, String text, String button, BooleanSupplier done, Runnable go) { Step s = new Step(); s.icon = icon; s.title = title; s.text = text; s.button = button; s.done = done; s.go = go; steps.add(s); }

    @Override View build(final MainActivity a) {
        this.a = a;
        l = Ui.column(a);
        steps.clear();
        step(0, "Hi, I'm Veyro", "I listen, do things on your phone, and help you study. What should I call you?", "Next", () -> false, null);
        step(R.drawable.ic_mic, "Can I hear you?", "I only listen for my name, and to what you say after it.", "Allow the microphone", () -> Voice.allowed(a), () -> a.requestPermissions(new String[]{android.Manifest.permission.RECORD_AUDIO}, 6));
        step(R.drawable.ic_spark, "A brain, for free", "It's Google's AI, with your own free key. No card needed.\n\n1. Open the page and sign in with Google\n2. Tap Create API key, then copy it\n3. Come back here. I'll find it by myself", "Open the page", () -> App.get().cloud.has("gemini"), () -> a.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://aistudio.google.com/apikey"))));
        step(R.drawable.ic_cloud, "Always with you", "The orb floats over your apps. Tap it, or say \u201cVeyro\u201d. During focus it turns into your timer.\n\nNext: find Veyro in the list and turn it on.", "Allow it", () -> App.get().ready() && Overlay.allowed(a), () -> { App.get().prefs.edit().putBoolean("ready", true).apply(); a.askNotifications(); if (!Overlay.allowed(a)) BlockPage.overlay(a); else a.changed(); });
        step(R.drawable.ic_block, "Close what distracts you", "While you study, I can keep apps closed. For that I have to see which app is open. That stays on this phone.\n\nNext: find Veyro in the list and turn it on.", "Allow it", () -> Companion.canSeeApps(a), () -> { try { a.startActivity(new Intent(android.provider.Settings.ACTION_USAGE_ACCESS_SETTINGS)); } catch (RuntimeException e) { at++; refresh(); } });
        step(0, "What should close?", "Tap what distracts you most. You can change it any time.", "Done", () -> false, null);
        return MainActivity.scroll(a, l);
    }
    @Override void shown() { find(); super.shown(); }

    /** The key you've just copied, without having to paste it. */
    private void find() {
        if (steps.isEmpty() || at >= steps.size() || at != 2 || App.get().cloud.has("gemini") || checking) return;
        l.postDelayed(() -> {
            try {
                ClipData d = a.getSystemService(ClipboardManager.class).getPrimaryClip();
                String t = d == null || d.getItemCount() == 0 ? "" : String.valueOf(d.getItemAt(0).getText()).trim();
                if (t.matches("AIza[0-9A-Za-z_-]{30,50}|AQ\\.[0-9A-Za-z_-]{20,120}")) key(t);
            } catch (RuntimeException ignored) { }
        }, 400);
    }
    private void key(final String t) {
        if (checking) return;
        checking = true; wrong = "";
        draw();
        App.WORK.execute(() -> {
            String why = "";
            try { App.get().cloud.check("gemini", t.replaceAll("\\s", "")); App.get().keys.put("gemini", t.replaceAll("\\s", "")); } catch (Refused e) { why = e.getMessage(); }
            final String w = why;
            App.MAIN.post(() -> { checking = false; wrong = w; Talk.refreshed(); if (!a.isDestroyed()) refresh(); });
        });
    }

    @Override void refresh() {
        if (only >= 0) { at = only; draw(); return; }
        while (at < steps.size() && steps.get(at).done.getAsBoolean()) at++;
        if (at >= steps.size()) { over(); return; }
        draw();
    }
    private void over() { App.get().prefs.edit().putBoolean("welcomed", true).apply(); Companion.update(a); at = steps.size(); a.open("home"); }
    private void next() { at++; asked = false; wrong = ""; find(); refresh(); }

    private void draw() {
        l.removeAllViews();
        final Step s = steps.get(at);
        LinearLayout dots = Ui.row(a);
        for (int i = 0; i < steps.size(); i++) { View v = new View(a); v.setBackground(Ui.round(i <= at ? 0xffffffff : 0x55ffffff, Ui.dp(a, 3), 0)); LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, Ui.dp(a, 5), 1); p.leftMargin = i == 0 ? 0 : Ui.dp(a, 6); dots.addView(v, p); }
        l.addView(dots, Ui.wide(a, 6));
        OrbView o = new OrbView(a);
        if (checking) o.setPalette("thinking");
        LinearLayout.LayoutParams op = new LinearLayout.LayoutParams(Ui.dp(a, 250), Ui.dp(a, 250));
        op.gravity = Gravity.CENTER_HORIZONTAL;
        l.addView(o, op);
        TextView t = Ui.text(a, s.title, 30, Ui.TEXT, true), d = Ui.text(a, checking ? "I found your key and I'm checking it." : s.text, 17, 0xffd3dcf4, false);
        d.setLineSpacing(0, 1.14f);
        l.addView(t, Ui.wide(a, 26));
        l.addView(d, Ui.wide(a, 10));
        if (!wrong.isEmpty()) l.addView(Ui.text(a, wrong, 15.5f, Ui.PEACH, false), Ui.wide(a, 12));
        if (at == 0) {
            final EditText f = Ui.field(a, "Your name", x -> { App.get().prefs.edit().putString("name", x).apply(); next(); });
            f.setText(App.get().prefs.getString("name", ""));
            l.addView(f, Ui.wide(a, 18));
            l.addView(Ui.button(a, s.button, true, v -> { App.get().prefs.edit().putString("name", f.getText().toString().trim()).apply(); a.getSystemService(android.view.inputmethod.InputMethodManager.class).hideSoftInputFromWindow(f.getWindowToken(), 0); next(); }), Ui.wide(a, 14));
            return;
        }
        if (at == 5) {
            LinearLayout box = Ui.column(a);
            List<String> apps = Learn.app(in.veyro.core.Kinds.ALL);
            for (final String p : apps.subList(0, Math.min(14, apps.size()))) {
                LinearLayout r = Ui.toggle(a, App.get().apps.name(p), null, App.get().focus.blockedApps().contains(p), (b, on) -> { try { if (on) App.get().focus.blockApp(p); else App.get().focus.unblockApp(p); } catch (Refused ignored) { } });
                android.widget.ImageView i = new android.widget.ImageView(a);
                i.setImageDrawable(App.get().apps.icon(p));
                LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(Ui.dp(a, 32), Ui.dp(a, 32));
                ip.rightMargin = Ui.dp(a, 14);
                r.addView(i, 0, ip);
                Rows.add(box, r);
            }
            if (apps.isEmpty()) box.addView(Ui.text(a, "I see no games or social apps here. Good for you.", 16, Ui.MUTED, false));
            l.addView(box, Ui.wide(a, 14));
            l.addView(Ui.button(a, s.button, true, v -> over()), Ui.wide(a, 18));
            return;
        }
        if (!checking) l.addView(Ui.button(a, s.button, true, v -> { asked = true; s.go.run(); }), Ui.wide(a, 22));
        if (at == 2 && !checking) { final EditText f = Ui.field(a, "Or paste the key here", this::key); f.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD); f.setTypeface(Ui.PLAIN); f.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO); f.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_DONE | android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING); l.addView(f, Ui.wide(a, 10)); }
        l.addView(Ui.button(a, "Later", false, v -> next()), Ui.wide(a, 10));
    }
}
