package in.veyro.app;

import android.content.Intent;
import android.net.Uri;
import android.provider.Settings;
import android.view.View;
import android.widget.CompoundButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;
import in.veyro.core.FocusEngine;
import in.veyro.core.Refused;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Which apps stay closed during focus, and the two permissions that takes. */
final class BlockPage extends MainActivity.Page {
    private MainActivity a;
    private LinearLayout setup, list, others, sites, guard;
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
        TextView t = Ui.text(a, "These stay closed during focus. Calls, settings and your home screen always work.", 15.5f, Ui.MUTED, false);
        t.setPadding(Ui.dp(a, 4), 0, Ui.dp(a, 4), 0);
        l.addView(t, Ui.wide(a, 4));
        setup = Ui.card(a);
        l.addView(setup, Ui.wide(a, 14));
        list = Ui.column(a);
        l.addView(list, Ui.wide(a, 20));
        Rows.head(l, "Websites");
        LinearLayout w = Ui.column(a);
        guard = Rows.toggle(a, R.drawable.ic_globe, "Block websites during focus", "In every browser. Android shows it as a VPN, but nothing is sent anywhere", App.get().prefs.getBoolean("block_sites", false), guarding);
        Rows.add(w, guard);
        l.addView(w, Ui.wide(a, 10));
        sites = Ui.column(a);
        l.addView(sites, Ui.wide(a, 10));
        l.addView(Ui.field(a, "Add a site, like reddit.com", new Ui.OnText() { @Override public void entered(String t) { try { App.get().focus.blockSite(t); } catch (Refused e) { android.widget.Toast.makeText(a, e.getMessage(), android.widget.Toast.LENGTH_LONG).show(); } drawn = ""; refresh(); } }), Ui.wide(a, 10));
        others = Ui.column(a);
        l.addView(others, Ui.wide(a, 24));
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
            setup.addView(Ui.button(a, "Allow usage access", true, new View.OnClickListener() { @Override public void onClick(View v) { Permit.go(a, Permit.USAGE); } }), Ui.wide(a, 10));
        }
        if (!over) {
            setup.addView(Ui.text(a, "Display over other apps lets Veyro cover a blocked app, and show the floating timer.", 15, Ui.MUTED, false), Ui.wide(a, 14));
            setup.addView(Ui.button(a, "Allow display over apps", see, new View.OnClickListener() { @Override public void onClick(View v) { overlay(a); } }), Ui.wide(a, 10));
        }
        Switch g = (Switch) guard.getChildAt(2);
        g.setOnCheckedChangeListener(null);
        g.setChecked(App.get().prefs.getBoolean("block_sites", false));
        g.setOnCheckedChangeListener(guarding);
        sites.removeAllViews();
        sites.setBackground(null);
        for (final String x : f.blockedSites()) Rows.add(sites, Rows.with(a, R.drawable.ic_globe, x, null, null, R.drawable.ic_close, "Remove " + x, v -> { try { f.unblockSite(x); } catch (Refused e) { android.widget.Toast.makeText(a, e.getMessage(), android.widget.Toast.LENGTH_LONG).show(); } }));
        list.removeAllViews();
        Set<String> never = App.get().apps.untouchable();
        List<String> blocked = f.blockedApps(), order = new ArrayList<>(), rest = new ArrayList<>();
        Map<String, String> all = App.get().apps.all();
        for (String p : all.keySet()) if (!never.contains(p)) { if (blocked.contains(p) || Apps.DISTRACTING.contains(p)) order.add(p); else rest.add(p); }
        others.removeAllViews();
        section(list, "Distracting", order, blocked);
        section(others, "Other apps", rest, blocked);
    }
    static void overlay(MainActivity a) { Permit.go(a, Permit.OVERLAY); }

    private void section(LinearLayout into, String name, List<String> apps, List<String> blocked) {
        if (apps.isEmpty()) return;
        Rows.head(into, name);
        LinearLayout g = Ui.column(a);
        into.addView(g, Ui.wide(a, 10));
        for (final String p : apps) {
            LinearLayout r = Ui.row(a);
            r.setMinimumHeight(Ui.dp(a, 60));
            r.setPadding(Ui.dp(a, 14), 0, Ui.dp(a, 12), 0);
            ImageView i = new ImageView(a);
            i.setImageDrawable(App.get().apps.icon(p));
            r.addView(i, new LinearLayout.LayoutParams(Ui.dp(a, 38), Ui.dp(a, 38)));
            android.widget.TextView t = Ui.text(a, App.get().apps.name(p), 17, Ui.TEXT, false);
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
            Rows.add(g, r);
        }
    }
}
