package in.veyro.app;

import android.content.Intent;
import android.net.Uri;
import android.provider.Settings;
import android.view.View;
import android.widget.CompoundButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Switch;
import in.veyro.core.FocusEngine;
import in.veyro.core.Refused;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Which apps stay closed during focus, and the two permissions that takes. */
final class BlockPage extends MainActivity.Page {
    private MainActivity a;
    private LinearLayout setup, list, sites, guard;
    private final CompoundButton.OnCheckedChangeListener guarding = new CompoundButton.OnCheckedChangeListener() {
        @Override public void onCheckedChanged(CompoundButton b, boolean on) {
            if (!on && App.get().focus.isHard()) { android.widget.Toast.makeText(a, "Not during hard focus.", android.widget.Toast.LENGTH_LONG).show(); b.setChecked(true); return; }
            Intent ask = on ? android.net.VpnService.prepare(a) : null;
            if (ask != null) { a.startActivityForResult(ask, 5); return; }                // turned on once you agree
            App.get().prefs.edit().putBoolean("block_sites", on).apply();
            Companion.update(a);
        }
    };
    private String drawn = "";

    @Override View build(final MainActivity a) {
        this.a = a;
        drawn = "";
        LinearLayout l = MainActivity.page(a, "What closes");
        setup = Ui.card(a);
        l.addView(setup, Ui.wide(a, 6));
        LinearLayout w = Ui.card(a);
        w.addView(Ui.title(a, "Websites"));
        w.addView(Ui.text(a, "Works in every browser. Android shows it as a VPN, but nothing is sent anywhere: Veyro only checks site names, on this phone.", 15, Ui.MUTED, false), Ui.wide(a, 4));
        guard = Ui.toggle(a, "Block websites during focus", null, App.get().prefs.getBoolean("block_sites", false), guarding);
        w.addView(guard, Ui.wide(a, 6));
        sites = Ui.column(a);
        w.addView(sites);
        w.addView(Ui.field(a, "Add a site, like reddit.com", new Ui.OnText() { @Override public void entered(String t) { try { App.get().focus.blockSite(t); } catch (Refused e) { android.widget.Toast.makeText(a, e.getMessage(), android.widget.Toast.LENGTH_LONG).show(); } drawn = ""; refresh(); } }), Ui.wide(a, 8));
        l.addView(w, Ui.wide(a, 14));
        LinearLayout c = Ui.card(a);
        c.addView(Ui.text(a, "These apps stay closed during focus. Calls, settings and your home screen always work.", 15, Ui.MUTED, false));
        list = Ui.column(a);
        c.addView(list, Ui.wide(a, 14));
        l.addView(c, 2, Ui.wide(a, 14));
        return MainActivity.scroll(a, l);
    }

    @Override void refresh() {
        final boolean see = Companion.canSeeApps(a), over = Companion.canOverlay(a);
        final FocusEngine f = App.get().focus;
        String key = see + "|" + over + "|" + f.blockedApps() + "|" + f.isHard() + f.blockedSites() + App.get().prefs.getBoolean("block_sites", false);
        if (key.equals(drawn)) return;
        drawn = key;
        setup.setVisibility(see && over ? View.GONE : View.VISIBLE);
        setup.removeAllViews();
        setup.addView(Ui.title(a, "Allow blocking"));
        if (!see) {
            setup.addView(Ui.text(a, "Usage access lets Veyro see which app is open. That information never leaves this phone.", 15, Ui.MUTED, false), Ui.wide(a, 6));
            setup.addView(Ui.button(a, "Allow usage access", true, new View.OnClickListener() { @Override public void onClick(View v) { a.startActivity(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)); } }), Ui.wide(a, 10));
        }
        if (!over) {
            setup.addView(Ui.text(a, "Display over other apps lets Veyro cover a blocked app, and show the floating timer.", 15, Ui.MUTED, false), Ui.wide(a, 14));
            setup.addView(Ui.button(a, "Allow display over apps", see, new View.OnClickListener() { @Override public void onClick(View v) { overlay(a); } }), Ui.wide(a, 10));
        }
        Switch g = (Switch) guard.getChildAt(1);
        g.setOnCheckedChangeListener(null);
        g.setChecked(App.get().prefs.getBoolean("block_sites", false));
        g.setOnCheckedChangeListener(guarding);
        sites.removeAllViews();
        for (final String s : f.blockedSites()) {
            LinearLayout r = Ui.row(a);
            r.addView(Ui.text(a, s, 16, Ui.TEXT, false), Ui.share());
            r.addView(Ui.icon(a, R.drawable.ic_close, Ui.MUTED, "Remove " + s, new View.OnClickListener() { @Override public void onClick(View v) { try { f.unblockSite(s); } catch (Refused e) { android.widget.Toast.makeText(a, e.getMessage(), android.widget.Toast.LENGTH_LONG).show(); } } }), new LinearLayout.LayoutParams(Ui.dp(a, 48), Ui.dp(a, 48)));
            sites.addView(r);
        }
        list.removeAllViews();
        Set<String> never = App.get().apps.untouchable();
        List<String> blocked = f.blockedApps(), order = new ArrayList<>(), rest = new ArrayList<>();
        Map<String, String> all = App.get().apps.all();
        for (String p : all.keySet()) if (!never.contains(p)) { if (blocked.contains(p) || Apps.DISTRACTING.contains(p)) order.add(p); else rest.add(p); }
        section("Distracting", order, blocked);
        section("Other apps", rest, blocked);
    }
    static void overlay(MainActivity a) { a.startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + a.getPackageName()))); }

    private void section(String name, List<String> apps, List<String> blocked) {
        if (apps.isEmpty()) return;
        list.addView(Ui.title(a, name), Ui.wide(a, list.getChildCount() == 0 ? 0 : 18));
        for (final String p : apps) {
            LinearLayout r = Ui.row(a);
            r.setMinimumHeight(Ui.dp(a, 56));
            ImageView i = new ImageView(a);
            i.setImageDrawable(App.get().apps.icon(p));
            r.addView(i, new LinearLayout.LayoutParams(Ui.dp(a, 34), Ui.dp(a, 34)));
            android.widget.TextView t = Ui.text(a, App.get().apps.name(p), 16, Ui.TEXT, false);
            t.setPadding(Ui.dp(a, 14), 0, 0, 0);
            r.addView(t, Ui.share());
            final Switch s = new Switch(a);
            s.setChecked(blocked.contains(p));
            s.setContentDescription("Block " + App.get().apps.name(p));
            s.setMinHeight(Ui.dp(a, 48));
            s.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
                @Override public void onCheckedChanged(CompoundButton b, boolean on) {
                    FocusEngine f = App.get().focus;
                    try { if (on) f.blockApp(p); else f.unblockApp(p); }
                    catch (Refused e) { android.widget.Toast.makeText(a, e.getMessage(), android.widget.Toast.LENGTH_LONG).show(); s.setOnCheckedChangeListener(null); s.setChecked(!on); s.setOnCheckedChangeListener(this); }
                    drawn = Companion.canSeeApps(a) + "|" + Companion.canOverlay(a) + "|" + f.blockedApps() + "|" + f.isHard() + f.blockedSites() + App.get().prefs.getBoolean("block_sites", false);      // the switch already shows it
                }
            });
            r.addView(s);
            r.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { s.toggle(); } });
            list.addView(r);
        }
    }
}
