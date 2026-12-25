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
    private LinearLayout setup, list;
    private String drawn = "";

    @Override View build(MainActivity a) {
        this.a = a;
        drawn = "";
        LinearLayout l = MainActivity.page(a, "Block");
        l.addView(Ui.text(a, "These apps stay closed during focus. Calls, settings and your home screen always work.", 15, Ui.MUTED, false), Ui.wide(a, 4));
        setup = Ui.card(a);
        l.addView(setup, Ui.wide(a, 14));
        LinearLayout c = Ui.card(a);
        list = Ui.column(a);
        c.addView(list);
        l.addView(c, Ui.wide(a, 14));
        return MainActivity.scroll(a, l);
    }

    @Override void refresh() {
        final boolean see = Companion.canSeeApps(a), over = Companion.canOverlay(a);
        final FocusEngine f = App.get().focus;
        String key = see + "|" + over + "|" + f.blockedApps() + "|" + f.isHard();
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
                    drawn = Companion.canSeeApps(a) + "|" + Companion.canOverlay(a) + "|" + f.blockedApps() + "|" + f.isHard();      // the switch already shows it
                }
            });
            r.addView(s);
            r.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { s.toggle(); } });
            list.addView(r);
        }
    }
}
