package in.veyro.app;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** The app: five pages with the buttons at the bottom, in reach of a thumb. A page is only built when you first open it. */
public final class MainActivity extends Activity implements App.OnChange {
    static boolean visible;
    private static int showing;                                                             // a new copy can appear before the old one is gone
    abstract static class Page { View view; abstract View build(MainActivity a); void refresh() { } void shown() { refresh(); } void hidden() { } }
    private static final String[] KEYS = {"home", "focus", "block", "memory", "settings"}, NAMES = {"Home", "Focus", "Block", "Memory", "Settings"};
    private static final int[] ICONS = {R.drawable.ic_home, R.drawable.ic_timer, R.drawable.ic_block, R.drawable.ic_memory, R.drawable.ic_settings};
    private final Page[] pages = {new HomePage(), new FocusPage(), new BlockPage(), new MemoryPage(), new SettingsPage()};
    private final LinearLayout[] tabs = new LinearLayout[5];                                // no tab for Block: it opens from Focus
    SkyView sky;
    private FrameLayout body;
    private int at = -1, top;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        edgeToEdge(this);
        build();
        show(b != null ? b.getInt("at") : index(getIntent()));
        if (b == null) pairing(getIntent());
    }

    private void build() {
        FrameLayout root = new FrameLayout(this);
        sky = new SkyView(this);
        root.addView(sky, new FrameLayout.LayoutParams(-1, -1));
        final LinearLayout all = Ui.column(this);
        root.addView(all, new FrameLayout.LayoutParams(-1, -1));
        body = new FrameLayout(this);
        all.addView(body, new LinearLayout.LayoutParams(-1, 0, 1));
        LinearLayout bar = Ui.row(this);
        for (int i = 0; i < 5; i++) {
            if (i == 2) continue;
            final int n = i;
            LinearLayout t = Ui.column(this);
            t.setGravity(Gravity.CENTER);
            t.setMinimumHeight(Ui.dp(this, 64));
            ImageView v = new ImageView(this);
            v.setImageResource(ICONS[i]);
            v.setScaleType(ImageView.ScaleType.CENTER);
            t.addView(v, new LinearLayout.LayoutParams(Ui.dp(this, 60), Ui.dp(this, 32)));
            TextView name = Ui.text(this, NAMES[i], 12, Ui.MUTED, true);
            name.setSingleLine(true);
            t.addView(name, new LinearLayout.LayoutParams(-2, -2));
            t.setDefaultFocusHighlightEnabled(false);
            t.setContentDescription(NAMES[i]);
            t.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View x) { show(n); } });
            tabs[i] = t;
            bar.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
        }
        final LinearLayout foot = Ui.column(this);
        foot.addView(bar);
        all.addView(foot);
        all.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            @Override public WindowInsets onApplyWindowInsets(View v, WindowInsets i) {
                boolean typing = typing(i);
                top = top(i);
                body.setPadding(left(i), at == 0 ? 0 : top, right(i), typing ? bottom(i) : 0);       // the sky on Home goes right up to the edge
                if (pages[0].view != null) ((HomePage) pages[0]).room(top);
                foot.setPadding(left(i), 0, right(i), typing ? 0 : bottom(i));
                foot.setVisibility(typing ? View.GONE : View.VISIBLE);                        // more room while you type
                return i;
            }
        });
        setContentView(root);
    }

    private static int index(Intent i) { return i == null || i.getStringExtra("page") == null ? 0 : Math.max(0, java.util.Arrays.asList(KEYS).indexOf(i.getStringExtra("page"))); }
    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); setIntent(i); if (i.hasExtra("page")) show(index(i)); pairing(i); }
    /** The QR code on the PC opens this. Always asks: a web page could hold such a link too. */
    private void pairing(Intent i) {
        if (i == null || i.getData() == null || !"veyro".equals(i.getData().getScheme())) return;
        final String link = i.getData().toString();
        i.setData(null);
        show(4);
        new android.app.AlertDialog.Builder(this).setTitle("Pair with your PC?").setMessage("Only continue if you just scanned the code in Veyro on your own PC, at " + android.net.Uri.parse(link).getQueryParameter("h") + ".")
                .setPositiveButton("Pair", new android.content.DialogInterface.OnClickListener() { @Override public void onClick(android.content.DialogInterface d, int w) { ((SettingsPage) pages[4]).pair(link, ""); } }).setNegativeButton("Cancel", null).show();
    }
    void open(String page) { show(java.util.Arrays.asList(KEYS).indexOf(page)); }

    private void show(int n) {
        if (at == n && pages[n].view != null) { pages[n].shown(); return; }
        if (at >= 0) pages[at].hidden();
        at = n;
        if (pages[n].view == null) pages[n].view = pages[n].build(this);
        sky.tall(n == 0);
        sky.refresh();
        body.setPadding(body.getPaddingLeft(), n == 0 ? 0 : top, body.getPaddingRight(), body.getPaddingBottom());
        if (n == 0) ((HomePage) pages[0]).room(top);
        body.removeAllViews();
        body.addView(pages[n].view, new FrameLayout.LayoutParams(-1, -1));
        for (int i = 0; i < 5; i++) {
            if (tabs[i] == null) continue;
            boolean me = i == (n == 2 ? 1 : n);
            int c = me ? Ui.TEXT : Ui.MUTED;
            tabs[i].getChildAt(0).setBackground(Ui.press(me ? 0x33ffffff : 0, Ui.dp(this, 16), 0));
            ((ImageView) tabs[i].getChildAt(0)).setImageTintList(ColorStateList.valueOf(c));
            ((TextView) tabs[i].getChildAt(1)).setTextColor(c);
            tabs[i].setSelected(me);
        }
        pages[n].shown();
    }

    @Override public void changed() { if (at >= 0 && visible) pages[at].refresh(); }
    @Override public void onBackPressed() { if (at == 2) show(1); else if (at != 0) show(0); else super.onBackPressed(); }
    @Override protected void onSaveInstanceState(Bundle b) { super.onSaveInstanceState(b); b.putInt("at", at); }
    @Override public void onConfigurationChanged(Configuration c) { super.onConfigurationChanged(c); for (Page p : pages) p.view = null; int n = at; pages[n].hidden(); at = -1; show(n); }
    @Override protected void onStart() { super.onStart(); showing++; visible = true; App.get().watch(this); App.get().focus.tick(); Overlay.refused = false; Update.check(); Companion.screens(this); App.get().pc.soon(true); }
    @Override protected void onResume() { super.onResume(); if (at >= 0) pages[at].shown(); }
    @Override protected void onStop() { super.onStop(); showing--; visible = showing > 0; App.get().unwatch(this); if (at >= 0) pages[at].hidden(); Companion.screens(this); }
    @Override protected void onDestroy() { ((HomePage) pages[0]).close(); super.onDestroy(); }
    @Override public void onRequestPermissionsResult(int code, String[] p, int[] r) { Companion.update(this);
        if (code == 1) ((HomePage) pages[0]).micAnswer(r.length > 0 && r[0] == 0); else if (at >= 0) pages[at].refresh(); }
    @Override protected void onActivityResult(int code, int result, Intent d) { if (code == 5 && result == RESULT_OK) { App.get().prefs.edit().putBoolean("block_sites", true).apply(); Companion.update(this); } if (at >= 0) pages[at].refresh(); }

    /** Asked the first time there's something to show, not at the start. */
    void askNotifications() {
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 2);
    }

    // ---------------------------------------------------------------- screen edges, on every Android version
    static void edgeToEdge(Activity a) {
        if (Build.VERSION.SDK_INT >= 30) a.getWindow().setDecorFitsSystemWindows(false);
        else a.getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
    }
    static boolean typing(WindowInsets i) { return Build.VERSION.SDK_INT >= 30 ? i.isVisible(WindowInsets.Type.ime()) : i.getSystemWindowInsetBottom() > i.getStableInsetBottom() + 200; }
    static int bottom(WindowInsets i) { return Build.VERSION.SDK_INT >= 30 ? i.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.ime()).bottom : i.getSystemWindowInsetBottom(); }
    static int top(WindowInsets i) { return Build.VERSION.SDK_INT >= 30 ? i.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout()).top : i.getSystemWindowInsetTop(); }
    static int left(WindowInsets i) { return Build.VERSION.SDK_INT >= 30 ? i.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout()).left : i.getSystemWindowInsetLeft(); }
    static int right(WindowInsets i) { return Build.VERSION.SDK_INT >= 30 ? i.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout()).right : i.getSystemWindowInsetRight(); }

    /** A scrolling page whose content never gets wider than is comfortable to read. */
    static View scroll(Activity a, LinearLayout content) {
        android.widget.ScrollView s = new android.widget.ScrollView(a);
        s.setFillViewport(true);
        FrameLayout f = new FrameLayout(a);
        int side = Ui.dp(a, 16), wide = a.getResources().getDisplayMetrics().widthPixels;
        content.setPadding(side, Ui.dp(a, 12), side, Ui.dp(a, 24));
        f.addView(content, new FrameLayout.LayoutParams(Math.min(wide, Ui.dp(a, 600)), -2, Gravity.CENTER_HORIZONTAL));
        s.addView(f);
        return s;
    }
    static LinearLayout page(Activity a, String title) {
        LinearLayout l = Ui.column(a);
        TextView t = Ui.text(a, title, 34, Ui.TEXT, true);
        if (Build.VERSION.SDK_INT >= 28) t.setAccessibilityHeading(true);
        t.setPadding(Ui.dp(a, 4), Ui.dp(a, 10), 0, Ui.dp(a, 2));
        l.addView(t);
        return l;
    }
}
