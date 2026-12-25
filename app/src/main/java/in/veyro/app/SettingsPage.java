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
    private LinearLayout languages;

    @Override View build(final MainActivity a) {
        this.a = a;
        LinearLayout l = MainActivity.page(a, "Settings");
        LinearLayout v = Ui.card(a);
        v.addView(Ui.title(a, "Voice"));
        v.addView(Ui.text(a, "The language you speak. Typed Hinglish always works.", 15, Ui.MUTED, false), Ui.wide(a, 4));
        languages = Ui.row(a);
        v.addView(languages, Ui.wide(a, 10));
        toggle(v, "speak", "Speak replies", null, true);
        toggle(v, "hands_free", "Keep the conversation going", "Listens again after each answer, until you stay quiet.", false);
        toggle(v, "offline_speech", "Offline speech", "Saves data. The language has to be downloaded in the phone's speech settings.", false);
        l.addView(v, Ui.wide(a, 14));

        LinearLayout q = Ui.card(a);
        q.addView(Ui.title(a, "Reach Veyro quickly"));
        q.addView(Ui.toggle(a, "Floating orb", "A small orb over other apps. Tap to talk, drag to move.", App.get().bubble(), new CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(CompoundButton b, boolean on) {
                App.get().prefs.edit().putBoolean("bubble", on).apply();
                if (on && !Companion.canOverlay(a)) BlockPage.overlay(a); else Companion.update(a);
            }
        }), Ui.wide(a, 6));
        q.addView(Ui.button(a, "Make Veyro the phone's assistant", false, new View.OnClickListener() { @Override public void onClick(View x) { a.startActivity(new Intent(Settings.ACTION_VOICE_INPUT_SETTINGS)); } }), Ui.wide(a, 10));
        q.addView(Ui.text(a, "Then a long press on home, or your phone's assistant gesture, opens Veyro. There's also a \u201cTalk to Veyro\u201d button you can add to quick settings.", 14, Ui.MUTED, false), Ui.wide(a, 8));
        l.addView(q, Ui.wide(a, 14));

        LinearLayout d = Ui.card(a);
        d.addView(Ui.title(a, "Phone"));
        toggle(d, "calm", "Calm motion", "Keeps the clouds still. Uses the least battery.", false);
        d.addView(Ui.button(a, "Permissions for Veyro", false, new View.OnClickListener() { @Override public void onClick(View x) { a.startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + a.getPackageName()))); } }), Ui.wide(a, 10));
        l.addView(d, Ui.wide(a, 14));

        LinearLayout p = Ui.card(a);
        p.addView(Ui.title(a, "Your data"));
        p.addView(Ui.text(a, "Veyro has no internet permission, so nothing you save here can leave this phone. Your voice goes to the phone's own speech service (usually Google), as it does with the keyboard mic.", 15, Ui.MUTED, false), Ui.wide(a, 6));
        l.addView(p, Ui.wide(a, 14));
        l.addView(Ui.text(a, "Veyro " + version(), 14, Ui.MUTED, false), Ui.wide(a, 16));
        return MainActivity.scroll(a, l);
    }
    private String version() { try { return a.getPackageManager().getPackageInfo(a.getPackageName(), 0).versionName; } catch (android.content.pm.PackageManager.NameNotFoundException e) { return ""; } }

    private void toggle(LinearLayout card, final String key, String name, String note, boolean usual) {
        card.addView(Ui.toggle(a, name, note, App.get().prefs.getBoolean(key, usual), new CompoundButton.OnCheckedChangeListener() { @Override public void onCheckedChanged(CompoundButton b, boolean on) { App.get().prefs.edit().putBoolean(key, on).apply(); if (key.equals("speak") && !on) Voice.hush(); } }), Ui.wide(a, 6));
    }

    @Override void refresh() {
        languages.removeAllViews();
        for (final String[] x : new String[][]{{"en-IN", "English"}, {"hi-IN", "Hindi"}}) {
            LinearLayout.LayoutParams lp = Ui.share();
            lp.leftMargin = x[0].equals("en-IN") ? 0 : Ui.dp(a, 8);
            languages.addView(Ui.chip(a, x[1], App.get().language().equals(x[0]), new View.OnClickListener() { @Override public void onClick(View v) { App.get().prefs.edit().putString("language", x[0]).apply(); refresh(); } }), lp);
        }
    }
}
