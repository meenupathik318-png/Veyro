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

/** The app: Home, Focus, Study and You, with the buttons at the bottom, in reach of a thumb. A page is only built when you first open it. */
public final class MainActivity extends Activity implements App.OnChange {
    static boolean visible;
    private static int showing;                                                             // a new copy can appear before the old one is gone
    private static MainActivity me;
    abstract static class Page { View view; abstract View build(MainActivity a); void refresh() { } void shown() { refresh(); } void hidden() { } }
    private static final String[] KEYS = {"home", "focus", "block", "memory", "settings", "study", "quiz", "test", "cards", "doubts", "homework", "exams", "notes", "welcome", "friends", "voice", "orb", "messages", "key", "look", "pc", "data"}, NAMES = {"Home", "Focus", "Study", "You"};
    private static final int[] ICONS = {R.drawable.ic_house, R.drawable.ic_timer, R.drawable.ic_book, R.drawable.ic_user}, TABS = {0, 1, 5, 4}, UNDER = {0, 1, 1, 4, 4, 5, 5, 5, 5, 5, 5, 5, 5, 0, 5, 4, 4, 4, 4, 4, 4, 4};      // which page a button opens, and which button a page belongs to
    private final Page[] pages = {new HomePage(), new FocusPage(), new BlockPage(), new MemoryPage(), new SettingsPage(), new StudyPage(), new QuizPage(), new TestPage(), new ListPage("cards"), new ListPage("doubts"), new ListPage("homework"), new ListPage("exams"), new ListPage("notes"), new WelcomePage(), new ListPage("friends"), new SetPage("voice"), new SetPage("orb"), new SetPage("messages"), new SetPage("key"), new SetPage("look"), new SetPage("pc"), new SetPage("data")};
    private final LinearLayout[] tabs = new LinearLayout[4];
    private FrameLayout body;
    private LinearLayout foot;
    private int at = -1;
    /** Light or dark: what you chose, or what the phone does. */
    private static boolean light(android.content.Context c) { String k = App.get().prefs.getString("look", ""); return k.equals("light") || (!k.equals("dark") && (c.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) != Configuration.UI_MODE_NIGHT_YES); }

    @Override protected void onCreate(Bundle b) {
        Ui.wear(light(this) ? Ui.LIGHT : Ui.DARK);
        setTheme(Ui.look.light ? R.style.Veyro_Light : R.style.Veyro);
        super.onCreate(b);
        me = this;
        App.warm();
        edgeToEdge(this);
        getWindow().getDecorView().setBackgroundColor(Ui.BG);
        Ui.bars(getWindow());
        build();
        show(b != null ? b.getInt("at") : !getIntent().hasExtra("page") && WelcomePage.needed() ? 13 : index(getIntent()));
        if (b == null) pairing(getIntent());
    }

    private void build() {
        FrameLayout root = new FrameLayout(this);
        final LinearLayout all = Ui.column(this);
        root.addView(all, new FrameLayout.LayoutParams(-1, -1));
        body = new FrameLayout(this);
        all.addView(body, new LinearLayout.LayoutParams(-1, 0, 1));
        LinearLayout bar = Ui.row(this);
        for (int i = 0; i < 4; i++) {
            final int n = TABS[i];
            LinearLayout t = Ui.column(this);
            t.setGravity(Gravity.CENTER);
            t.setMinimumHeight(Ui.dp(this, 64));
            ImageView v = new ImageView(this);
            v.setImageResource(ICONS[i]);
            v.setScaleType(ImageView.ScaleType.CENTER);
            t.addView(v, new LinearLayout.LayoutParams(Ui.dp(this, 60), Ui.dp(this, 30)));
            TextView name = Ui.text(this, NAMES[i], 13, Ui.MUTED, true);
            name.setSingleLine(true);
            t.addView(name, new LinearLayout.LayoutParams(-2, -2));
            t.setBackground(Ui.press(0, Ui.dp(this, 20), 0));
            t.setDefaultFocusHighlightEnabled(false);
            t.setContentDescription(NAMES[i]);
            t.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View x) { x.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY); show(n); } });
            tabs[i] = t;
            bar.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
        }
        foot = Ui.column(this);
        foot.setBackgroundColor(Ui.CARD);
        View edge = new View(this);
        edge.setBackgroundColor(Ui.LINE);
        foot.addView(edge, new LinearLayout.LayoutParams(-1, Math.max(1, Ui.dp(this, 1))));
        foot.addView(bar);
        all.addView(foot);
        all.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            @Override public WindowInsets onApplyWindowInsets(View v, WindowInsets i) {
                boolean typing = typing(i);
                body.setPadding(left(i), top(i), right(i), typing ? bottom(i) : 0);
                foot.setPadding(left(i), 0, right(i), typing ? 0 : bottom(i));
                foot.setVisibility(typing || at == 13 ? View.GONE : View.VISIBLE);                        // more room while you type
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
        open("pc");
        Ui.ask(this, "Pair with your PC?", "Only continue if you just scanned the code in Veyro on your own PC, at " + android.net.Uri.parse(link).getQueryParameter("h") + ".", "Pair", () -> SetPage.pair(this, link, ""), "Cancel", null, false);
    }
    void open(String page) { show(Math.max(0, java.util.Arrays.asList(KEYS).indexOf(page))); }

    private void show(int n) {
        if (at == n && pages[n].view != null) { pages[n].shown(); return; }
        if (at >= 0) pages[at].hidden();
        at = n;
        if (pages[n].view == null) pages[n].view = pages[n].build(this);
        foot.setVisibility(n == 13 ? View.GONE : View.VISIBLE);
        body.removeAllViews();
        body.addView(pages[n].view, new FrameLayout.LayoutParams(-1, -1));
        for (int i = 0; i < 4; i++) {
            boolean on = TABS[i] == UNDER[n];
            int c = on ? Ui.SKY : Ui.MUTED;
            ((ImageView) tabs[i].getChildAt(0)).setImageTintList(ColorStateList.valueOf(c));
            ((TextView) tabs[i].getChildAt(1)).setTextColor(c);
            tabs[i].setSelected(on);
        }
        pages[n].shown();
    }

    @Override public void changed() { if (at >= 0 && visible) pages[at].refresh(); }
    @Override public void onBackPressed() { if (at != UNDER[at]) show(UNDER[at]); else if (at != 0) show(0); else super.onBackPressed(); }
    @Override protected void onSaveInstanceState(Bundle b) { super.onSaveInstanceState(b); b.putInt("at", at); }
    @Override public void onConfigurationChanged(Configuration c) { super.onConfigurationChanged(c); if (light(this) != Ui.look.light) { recreate(); return; } for (Page p : pages) p.view = null; int n = at; pages[n].hidden(); at = -1; show(n); }
    @Override protected void onStart() { super.onStart(); showing++; visible = true; App.get().watch(this); App.get().focus.tick(); Overlay.refused = false; Update.check(); Companion.screens(this); App.get().pc.soon(true); Mate.late(); }
    @Override protected void onResume() { super.onResume(); if (at >= 0) pages[at].shown(); Permit.back(this); }
    @Override protected void onStop() { super.onStop(); showing--; visible = showing > 0; App.get().unwatch(this); if (at >= 0) pages[at].hidden(); Companion.screens(this); }
    @Override protected void onDestroy() { if (me == this) me = null; ((HomePage) pages[0]).close(); super.onDestroy(); }
    /** For the tests: one step of the first minutes. */
    void welcome(int step) { ((WelcomePage) pages[13]).only = step; open("welcome"); }
    static void askCalendar() { if (me != null) me.requestPermissions(new String[]{Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR}, 8); }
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
        int side = Ui.dp(a, 20), wide = a.getResources().getDisplayMetrics().widthPixels;
        content.setClipToPadding(false);
        content.setPadding(side, Ui.dp(a, 8), side, Ui.dp(a, 28));
        f.addView(content, new FrameLayout.LayoutParams(Math.min(wide, Ui.dp(a, 600)), -2, Gravity.CENTER_HORIZONTAL));
        s.addView(f);
        return s;
    }
    static LinearLayout page(Activity a, String title) {
        LinearLayout l = Ui.column(a), r = Ui.row(a);
        final MainActivity m = a instanceof MainActivity ? (MainActivity) a : null;
        boolean deep = m != null && m.at >= 0 && m.at != UNDER[m.at];                      // a page behind one of the four
        if (deep) { LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(Ui.dp(a, 48), Ui.dp(a, 48)); p.leftMargin = -Ui.dp(a, 12); r.addView(Ui.icon(a, R.drawable.ic_back, Ui.TEXT, "Back", v -> m.onBackPressed()), p); }
        TextView t = Ui.text(a, title, deep ? 24 : 30, Ui.TEXT, true);
        if (Build.VERSION.SDK_INT >= 28) t.setAccessibilityHeading(true);
        t.setPadding(Ui.dp(a, 4), 0, 0, 0);
        r.setMinimumHeight(Ui.dp(a, 52));
        r.addView(t, Ui.share());
        l.addView(r);
        return l;
    }
}
