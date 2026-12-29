package in.veyro.app;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.view.accessibility.AccessibilityNodeInfo;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import in.veyro.core.Cloud;
import in.veyro.core.Json;
import in.veyro.core.Refused;
import in.veyro.core.Study;
import in.veyro.core.StudyVideo;
import in.veyro.core.Tutor;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * YouTube for studying: you search, and only that. No home page, no Shorts, nothing suggested, and every video is checked by its title and channel before it plays.
 * It has a page of its own. With hands, the same rules can also hold inside the YouTube app.
 */
public final class Tube extends Activity {
    /** Tests put a pretend YouTube here. */
    static String base = "https://m.youtube.com", about = "https://www.youtube.com/oembed?format=json&url=";
    private static final StudyVideo.Known known = new StudyVideo.Known();
    private static Tube me;
    private static String wanted = "", lastChannel = "", lastVideo = "";
    static volatile boolean front;

    /** The channel of the video that's open, or was just turned away. */
    static String channel() { return lastChannel; }
    static String video() { return lastVideo; }
    static void search(String words) {
        App a = App.get();
        wanted = words;
        if (Hands.ready() && a.apps.all().containsKey(Skills.YT) && a.prefs.getBoolean("yt_app", true)) {
            a.prefs.edit().putBoolean("yt_study", true).apply();
            if (a.focus.status().blocking) {                                               // inside the app the rules need the timer to run
                Intent i = words.isEmpty() ? a.getPackageManager().getLaunchIntentForPackage(Skills.YT) : new Intent(Intent.ACTION_SEARCH).setPackage(Skills.YT).putExtra(android.app.SearchManager.QUERY, words);
                if (i != null) { a.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return; }
            }
        }
        a.startActivity(new Intent(a, Tube.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        App.MAIN.postDelayed(() -> { if (me != null && !wanted.isEmpty()) { String w = wanted; wanted = ""; me.find(w); } }, 60);
    }
    /** You decided about a channel. */
    static void changed(String channel) { known.clear(); App.MAIN.post(() -> { if (me != null && !me.held.isEmpty() && StudyVideo.key(channel).equals(StudyVideo.key(lastChannel))) me.play(me.held); }); }

    // ---------------------------------------------------------------- is it for studying?
    /** Worker thread. {verdict, title, channel} */
    private static Object[] check(String id, String title, String channel) {
        if (title.isEmpty() || channel.isEmpty()) try {
            java.net.HttpURLConnection c = (java.net.HttpURLConnection) new java.net.URL(about + Uri.encode("https://www.youtube.com/watch?v=" + id)).openConnection();
            c.setConnectTimeout(6000); c.setReadTimeout(6000);
            try (java.util.Scanner s = new java.util.Scanner(c.getInputStream(), "UTF-8").useDelimiter("\\A")) { java.util.Map<String, Object> m = Json.object(s.hasNext() ? s.next() : "{}"); title = Json.str(m, "title", title); channel = Json.str(m, "author_name", channel); } finally { c.disconnect(); }
        } catch (java.io.IOException | RuntimeException e) { android.util.Log.w("Veyro", "No title for " + id + ": " + e); }
        return new Object[]{judge(title, channel), title, channel};
    }
    /** Worker thread. The words decide the clear cases; the AI is asked once about each of the others. */
    static int judge(String title, String channel) {
        if (title.isEmpty()) return StudyVideo.UNSURE;
        int v = StudyVideo.judge(title, channel, App.get().focus.channels());
        if (v != StudyVideo.UNSURE) return v;
        Integer had = known.get(title, channel);
        if (had != null) return had;
        if (App.get().cloud.configured()) try { v = StudyVideo.answer(App.get().cloud.chat(Arrays.asList(Cloud.message("system", Tutor.SYSTEM), Cloud.message("user", StudyVideo.question(title, channel))), true, "text", 60)); } catch (Refused ignored) { }
        if (v != StudyVideo.UNSURE) known.put(title, channel, v);
        return v;
    }
    private static String cut(String t) { return t.length() > 60 ? t.substring(0, 58).trim() + "…" : t; }

    // ---------------------------------------------------------------- its own page
    private WebView page;
    private FrameLayout view;
    private LinearLayout start, note, wait;
    private EditText field;
    private TextView time;
    private final Runnable second = new Runnable() { @Override public void run() { if (!front || isDestroyed()) return; in.veyro.core.FocusEngine.Status s = App.get().focus.status(); time.setVisibility(s.active ? View.VISIBLE : View.GONE); if (s.active) { time.setText(Companion.clock(s.left)); time.setTextColor(Island.color(s)); } App.MAIN.postDelayed(this, 1000); } };
    private String query = "", held = "", playing = "";
    private final Set<String> fine = new HashSet<>();
    private final Runnable sift = this::sift;

    @SuppressLint("SetJavaScriptEnabled")
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        MainActivity.edgeToEdge(this);
        me = this;
        final LinearLayout all = Ui.column(this);
        FrameLayout root = new FrameLayout(this);
        SkyView sky = new SkyView(this);
        sky.show(286, 120, -1);
        root.addView(sky, new FrameLayout.LayoutParams(-1, -1));
        root.addView(all, new FrameLayout.LayoutParams(-1, -1));
        LinearLayout top = Ui.row(this);
        top.setPadding(Ui.dp(this, 6), Ui.dp(this, 8), Ui.dp(this, 14), Ui.dp(this, 10));
        top.addView(Ui.icon(this, R.drawable.ic_back, Night.TEXT, "Back", v -> onBackPressed()), new LinearLayout.LayoutParams(Ui.dp(this, 48), Ui.dp(this, 50)));
        field = Ui.field(this, "What do you want to learn?", this::find);
        field.setOnEditorActionListener((v, id, k) -> { String t = field.getText().toString().trim(); if (!t.isEmpty()) find(t); return true; });
        field.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        field.setBackground(Ui.round(0xe61e2a50, Ui.dp(this, 25), 0));
        top.addView(field, new LinearLayout.LayoutParams(0, Ui.dp(this, 50), 1));
        time = Ui.text(this, "", 15.5f, Night.TEXT, true);                                    // the round goes on while you watch
        time.setFontFeatureSettings("tnum");
        time.setGravity(Gravity.CENTER);
        time.setBackground(Ui.press(0xff1c2b56, Ui.dp(this, 25), 0));
        time.setPadding(Ui.dp(this, 14), 0, Ui.dp(this, 14), 0);
        time.setContentDescription("Focus timer");
        time.setOnClickListener(v -> App.open(this, "focus"));
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(-2, Ui.dp(this, 50));
        tp.leftMargin = Ui.dp(this, 8);
        top.addView(time, tp);
        OrbView orb = new OrbView(this);
        orb.still = true;
        orb.setContentDescription("Talk to Veyro");
        orb.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        orb.setDefaultFocusHighlightEnabled(false);
        orb.setOnClickListener(v -> { if (Overlay.allowed(this)) Companion.hear(this); else App.open(this, "home"); });
        LinearLayout.LayoutParams op = new LinearLayout.LayoutParams(Ui.dp(this, 64), Ui.dp(this, 64));
        op.setMargins(0, -Ui.dp(this, 7), -Ui.dp(this, 10), -Ui.dp(this, 7));
        top.addView(orb, op);
        all.addView(top);
        view = new FrameLayout(this);
        all.addView(view, new LinearLayout.LayoutParams(-1, 0, 1));
        if (WebView.getCurrentWebViewPackage() != null) {
            page = new WebView(this);
            page.setBackgroundColor(0xff0f0f0f);
            WebSettings s = page.getSettings();
            s.setJavaScriptEnabled(true); s.setDomStorageEnabled(true); s.setMediaPlaybackRequiresUserGesture(false); s.setAllowContentAccess(false); s.setAllowFileAccess(false);
            page.setWebViewClient(new Client());
            page.setWebChromeClient(new Full());
            page.setVisibility(View.GONE);
            view.addView(page, new FrameLayout.LayoutParams(-1, -1));
        }
        start = Ui.column(this);
        start.setPadding(Ui.dp(this, 24), Ui.dp(this, 24), Ui.dp(this, 24), 0);
        view.addView(start, new FrameLayout.LayoutParams(-1, -1));
        wait = Ui.column(this);
        wait.setGravity(Gravity.CENTER);
        wait.setBackgroundColor(Night.BG);
        wait.setClickable(true);
        OrbView o = new OrbView(this);
        o.setPalette("thinking");
        wait.addView(o, new LinearLayout.LayoutParams(Ui.dp(this, 170), Ui.dp(this, 170)));
        TextView w = Ui.text(this, "Checking that it's for studying", 17, Night.MUTED, false);
        w.setGravity(Gravity.CENTER);
        wait.addView(w);
        wait.setVisibility(View.GONE);
        view.addView(wait, new FrameLayout.LayoutParams(-1, -1));
        note = Ui.column(this);
        note.setBackground(Ui.round(Night.SHEET, Ui.dp(this, 26), Night.EDGE));
        int p = Ui.dp(this, 18);
        note.setPadding(p, p, p, Ui.dp(this, 14));
        note.setClickable(true);
        note.setVisibility(View.GONE);
        FrameLayout.LayoutParams np = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        np.setMargins(Ui.dp(this, 12), 0, Ui.dp(this, 12), Ui.dp(this, 12));
        view.addView(note, np);
        root.setOnApplyWindowInsetsListener((v, i) -> { all.setPadding(MainActivity.left(i), MainActivity.top(i), MainActivity.right(i), MainActivity.bottom(i)); return i; });
        setContentView(root);
        home();
    }
    /** Before the first search: what to search for, from your own plan. */
    private void home() {
        start.removeAllViews();
        start.setVisibility(View.VISIBLE);
        if (page != null) { page.setVisibility(View.GONE); if (!query.isEmpty()) page.loadUrl("about:blank"); }
        query = "";
        start.addView(Ui.text(this, "YouTube, only the useful part", 26, Night.TEXT, true));
        TextView t = Ui.text(this, "Search for what you want to learn. There's no home page and there are no Shorts, and a video that isn't for studying doesn't open.", 16, 0xffd3dcf4, false);
        t.setLineSpacing(0, 1.12f);
        start.addView(t, Ui.wide(this, 10));
        if (page == null) { start.addView(Ui.text(this, "This phone has no Android System WebView, which this page needs. Get it from the Play Store.", 16, Night.AMBER, false), Ui.wide(this, 20)); return; }
        Set<String> ideas = new java.util.LinkedHashSet<>();
        for (Study.Step s : App.get().study.plan()) if (ideas.size() < 4 && !s.last) ideas.add(s.subject + " " + s.what);
        for (Study.Deck d : App.get().study.decks()) if (ideas.size() < 5) ideas.add(d.name.replace(",", ""));
        if (ideas.isEmpty()) ideas.addAll(Arrays.asList("Laws of motion one shot", "Trigonometry basics", "Human eye and the colourful world", "English grammar tenses"));
        LinearLayout l = Ui.column(this);
        l.setPadding(0, Ui.dp(this, 128), 0, 0);
        for (final String i : ideas) { LinearLayout r = Rows.row(this, R.drawable.ic_search, i, null, v -> { field.setText(i); find(i); }); l.addView(r); }
        android.widget.ScrollView s = new android.widget.ScrollView(this);
        s.setVerticalScrollBarEnabled(false);
        s.addView(l);
        start.addView(s, new LinearLayout.LayoutParams(-1, 0, 1));
    }
    private void find(String words) {
        if (page == null || words.isEmpty()) return;
        query = words;
        if (!field.getText().toString().equals(words)) field.setText(words);
        field.clearFocus();
        getSystemService(android.view.inputmethod.InputMethodManager.class).hideSoftInputFromWindow(field.getWindowToken(), 0);
        note.setVisibility(View.GONE);
        wait.setVisibility(View.GONE);
        start.setVisibility(View.GONE);
        page.setVisibility(View.VISIBLE);
        page.requestFocus();
        held = playing = "";
        page.loadUrl(results());
        App.MAIN.removeCallbacks(sift);
        App.MAIN.postDelayed(sift, 900);
    }
    private String results() { return base + "/results?search_query=" + Uri.encode(query) + "&sp=EgIQAQ%253D%253D"; }

    /** results, watch, or anything else that YouTube would like you to see. */
    static String kind(String url) {
        Uri u = Uri.parse(url);
        String h = String.valueOf(u.getHost()), p = String.valueOf(u.getPath());
        if (url.startsWith("about:")) return "blank";
        if (h.equals(Uri.parse(base).getHost()) || h.endsWith("youtube.com") || h.equals("youtu.be")) {
            if (h.startsWith("consent.")) return "consent";
            if (p.startsWith("/results")) return "results";
            if (p.equals("/watch") || h.equals("youtu.be")) return "watch";
            if (p.startsWith("/shorts")) return "shorts";
            return "else";
        }
        return "away";
    }
    private static String id(String url) { Uri u = Uri.parse(url); String v = "youtu.be".equals(u.getHost()) ? u.getLastPathSegment() : u.getQueryParameter("v"); return v == null ? "" : v; }

    private static final String TIDY = "(function(){if(document.getElementById('veyro'))return;var s=document.createElement('style');s.id='veyro';s.textContent='ytm-mobile-topbar-renderer,ytm-pivot-bar-renderer,.mobile-topbar-header,ytm-reel-shelf-renderer,ytm-shorts-lockup-view-model,ytm-rich-section-renderer,ytm-comments-entry-point-header-renderer,"
            + "ytm-item-section-renderer[section-identifier=\\\"related-items\\\"],ytm-item-section-renderer[section-identifier=\\\"comments-entry-point\\\"],ytm-companion-slot,ad-slot-renderer,ytm-promoted-video-renderer,ytm-promoted-sparkles-web-renderer,ytm-chip-cloud-renderer,ytm-channel-renderer,ytm-compact-channel-renderer,ytm-compact-playlist-renderer,ytm-autonav-bar,a[href*=\\\"/shorts/\\\"],.veyro-no{display:none!important}"
            + "ytm-app,.page-container{padding-top:0!important}#player-container-id{top:0!important}';(document.head||document.documentElement).appendChild(s)})()";

    private final class Client extends WebViewClient {
        @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) { return r.isForMainFrame() && turn(r.getUrl().toString()); }
        @Override public void onPageStarted(WebView v, String url, Bitmap i) { v.evaluateJavascript(TIDY, null); }
        @Override public void onPageCommitVisible(WebView v, String url) { v.evaluateJavascript(TIDY, null); }
        @Override public void onPageFinished(WebView v, String url) { v.evaluateJavascript(TIDY, null); }
        @Override public void doUpdateVisitedHistory(WebView v, String url, boolean again) { v.evaluateJavascript(TIDY, null); if (kind(url).equals("watch")) look(id(url)); else if (turn(url)) back(); }
        @Override public void onReceivedError(WebView v, WebResourceRequest r, android.webkit.WebResourceError e) { if (r.isForMainFrame()) { page.setVisibility(View.GONE); say("I can't reach YouTube. Check the internet connection.", null, null, "Try again", () -> find(query)); } }
        @Override public boolean onRenderProcessGone(WebView v, android.webkit.RenderProcessGoneDetail d) { finish(); return true; }
    }
    /** True when that address isn't for studying. */
    private boolean turn(String url) {
        String k = kind(url);
        if (k.equals("results") || k.equals("watch") || k.equals("consent") || k.equals("blank")) return false;
        if (k.equals("shorts")) say("There are no Shorts here.", null, null, "Okay", null);
        return true;
    }
    private void back() { if (query.isEmpty()) home(); else page.loadUrl(results()); }

    /** A video wants to open: it waits until it's clear what it is. */
    private void look(final String id) {
        if (id.isEmpty() || id.equals(playing)) return;
        playing = id;
        lastVideo = "https://www.youtube.com/watch?v=" + id;
        if (fine.contains(id)) return;
        wait.setVisibility(View.VISIBLE);
        note.setVisibility(View.GONE);
        hush();
        App.WORK.execute(() -> { final Object[] r = check(id, "", ""); App.MAIN.post(() -> { if (!isDestroyed() && id.equals(playing)) verdict(id, (Integer) r[0], (String) r[1], (String) r[2]); }); });
    }
    private void hush() { if (page != null) page.evaluateJavascript("(function(){window.__veyro=setInterval(function(){document.querySelectorAll('video').forEach(function(v){if(!v.paused)v.pause()})},120)})()", null); }
    private void verdict(final String id, int v, final String title, final String channel) {
        lastChannel = channel;
        if (v == StudyVideo.YES) { play(id); return; }
        held = id;
        playing = "";
        wait.setVisibility(View.GONE);
        back();
        final Runnable yes = () -> { try { if (!channel.isEmpty()) App.get().focus.addChannel(channel); } catch (Refused e) { if (!e.getMessage().contains("already")) { say(e.getMessage(), null, null, "Okay", null); return; } } known.clear(); play(id); };
        String name = title.isEmpty() ? "that video" : "\u201c" + cut(title) + "\u201d";
        say(v == StudyVideo.NO ? name + " isn't for studying, so I closed it." : "I can't tell what " + name + " is about." + (channel.isEmpty() ? "" : " Is " + channel + " a study channel?"), channel.isEmpty() ? "It is for studying" : "It's a study channel", yes, "Okay", null);
    }
    private void play(String id) {
        fine.add(id);
        held = "";
        playing = id;
        note.setVisibility(View.GONE);
        wait.setVisibility(View.GONE);
        start.setVisibility(View.GONE);
        page.setVisibility(View.VISIBLE);
        if (kind(String.valueOf(page.getUrl())).equals("watch") && id(page.getUrl()).equals(id)) page.evaluateJavascript("(function(){clearInterval(window.__veyro);var v=document.querySelector('video');if(v)v.play()})()", null);
        else page.loadUrl(base + "/watch?v=" + id);
    }
    /** Something to know, with up to two things to do. */
    private void say(String text, String yes, Runnable go, String no, Runnable leave) {
        note.removeAllViews();
        TextView t = Ui.text(this, text, 16.5f, Night.TEXT, false);
        t.setLineSpacing(0, 1.1f);
        t.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        note.addView(t);
        LinearLayout r = Ui.row(this);
        r.addView(Ui.button(this, no, yes == null, v -> { note.setVisibility(View.GONE); if (leave != null) leave.run(); }), Ui.share());
        if (yes != null) { LinearLayout.LayoutParams g = Ui.share(); g.leftMargin = Ui.dp(this, 10); r.addView(Ui.button(this, yes, true, v -> { note.setVisibility(View.GONE); go.run(); }), g); }
        note.addView(r, Ui.wide(this, 14));
        note.setVisibility(View.VISIBLE);
    }
    /** Takes what isn't for studying out of the results, as far as the words already say so. */
    private void sift() {
        if (isDestroyed() || page == null) return;
        App.MAIN.removeCallbacks(sift);
        if (!front) { App.MAIN.postDelayed(sift, 1500); return; }
        if (kind(String.valueOf(page.getUrl())).equals("results")) page.evaluateJavascript("(function(){var o=[],n=0;document.querySelectorAll('ytm-video-with-context-renderer,ytm-compact-video-renderer').forEach(function(e,i){if(e.dataset.veyro)return;var a=e.querySelector('a[href*=\"/watch\"]'),t=e.querySelector('h3,h4,.media-item-headline'),c=e.querySelector('ytm-badge-and-byline-renderer span,.media-item-metadata span,.ytm-badge-and-byline-item-byline');"
                + "if(!t)return;e.dataset.veyro=i+1;o.push([i+1,t.textContent.trim(),c?c.textContent.trim():''])});return JSON.stringify(o)})()", raw -> {
            try {
                List<Object> l = Json.list(Json.object("{\"a\":" + String.valueOf(Json.list(Json.object("{\"a\":[" + raw + "]}").get("a")).get(0)) + "}").get("a"));
                StringBuilder no = new StringBuilder();
                List<String> mine = App.get().focus.channels();
                for (Object x : l) { List<Object> r = Json.list(x); if (StudyVideo.judge(String.valueOf(r.get(1)), String.valueOf(r.get(2)), mine) == StudyVideo.NO) no.append(no.length() > 0 ? "," : "").append(((Number) r.get(0)).intValue()); }
                if (no.length() > 0) page.evaluateJavascript("[" + no + "].forEach(function(n){var e=document.querySelector('[data-veyro=\"'+n+'\"]');if(e)e.classList.add('veyro-no')})", null);
            } catch (RuntimeException ignored) { }
        });
        App.MAIN.postDelayed(sift, 900);
    }
    /** Full screen for a video. */
    private final class Full extends android.webkit.WebChromeClient {
        private View big; private CustomViewCallback done;
        @Override public void onShowCustomView(View v, CustomViewCallback c) { big = v; done = c; v.setBackgroundColor(0xff000000); ((FrameLayout) getWindow().getDecorView()).addView(v, new FrameLayout.LayoutParams(-1, -1)); setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE); }
        @Override public void onHideCustomView() { if (big == null) return; ((FrameLayout) getWindow().getDecorView()).removeView(big); big = null; done.onCustomViewHidden(); setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED); }
        @Override public Bitmap getDefaultVideoPoster() { return Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888); }
    }
    @Override public void onBackPressed() {
        if (note.getVisibility() == View.VISIBLE) { note.setVisibility(View.GONE); return; }
        wait.setVisibility(View.GONE);
        if (page != null && kind(String.valueOf(page.getUrl())).equals("watch")) { playing = ""; back(); }
        else if (!query.isEmpty()) { field.setText(""); home(); }
        else super.onBackPressed();
    }
    @Override protected void onStart() { super.onStart(); front = true; App.MAIN.removeCallbacks(second); second.run(); Companion.screens(this); if (page != null) page.onResume(); if (!wanted.isEmpty()) { String w = wanted; wanted = ""; find(w); } }
    @Override protected void onStop() { super.onStop(); front = false; Companion.screens(this); if (page != null) page.onPause(); }
    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); if (!wanted.isEmpty()) { String w = wanted; wanted = ""; find(w); } }
    @Override protected void onDestroy() { if (me == this) me = null; App.MAIN.removeCallbacks(sift); if (page != null) { view.removeView(page); page.destroy(); page = null; } super.onDestroy(); }
    /** For the tests: what the page shows. */
    static String state() { Tube t = me; return t == null || t.note == null ? "closed" : (t.start.getVisibility() == View.VISIBLE ? "start " : "") + (t.wait.getVisibility() == View.VISIBLE ? "checking " : "") + (t.note.getVisibility() == View.VISIBLE ? "note:" + ((TextView) t.note.getChildAt(0)).getText() + " " : "") + (t.page == null ? "" : kind(String.valueOf(t.page.getUrl())) + " " + t.playing); }
    static WebView web() { return me == null ? null : me.page; }

    // ---------------------------------------------------------------- the same rules inside the YouTube app, with hands
    static boolean guards() { return Hands.ready() && App.get().prefs.getBoolean("yt_study", false) && App.get().focus.status().blocking; }
    private static volatile boolean looking, reels;
    private static volatile long turned;
    private static String judged = "";
    private static final String[] SHORTS = {"com.google.android.youtube:id/reel_recycler", "com.google.android.youtube:id/reel_player_page_container", "com.google.android.youtube:id/reel_watch_player", "app.revanced.android.youtube:id/reel_recycler", "com.instagram.android:id/clips_viewer_view_pager", "com.instagram.android:id/clips_viewer_video_layout"};
    private static boolean shorts(AccessibilityNodeInfo root, String app) {
        if (root == null) return false;
        for (String s : SHORTS) if (s.startsWith(app + ":")) for (AccessibilityNodeInfo n : root.findAccessibilityNodeInfosByViewId(s)) if (n.isVisibleToUser()) return true;
        return false;
    }
    /** Is this endless app showing its endless part right now? Apps that are nothing else always do. Main thread; the looking is done on the side. */
    static boolean reels(final String app) {
        if (!app.startsWith("com.google.android.youtube") && !app.equals("com.instagram.android")) return true;
        if (!looking) { looking = true; App.WORK.execute(() -> { try { VeyroAccess a = VeyroAccess.on; reels = a != null && shorts(a.getRootInActiveWindow(), app); } catch (RuntimeException e) { reels = false; } finally { looking = false; } }); }
        return reels;
    }
    /** Once a second while YouTube is open during focus. */
    static void watch(final Companion c) {
        if (looking || System.currentTimeMillis() - turned < 1500) return;
        looking = true;
        App.WORK.execute(() -> {
            try {
                final VeyroAccess a = VeyroAccess.on;
                AccessibilityNodeInfo root = a == null ? null : a.getRootInActiveWindow();
                if (root == null || !Skills.YT.contentEquals(root.getPackageName())) return;
                if (shorts(root, Skills.YT)) { away("No Shorts while you study.", null); return; }
                String[] now = playing(c, root);
                if (now != null && !now[0].isEmpty()) {
                    String key = now[0] + "|" + now[1];
                    if (key.equals(judged)) return;
                    int v = judge(now[0], now[1]);
                    lastChannel = now[1];
                    if (v == StudyVideo.YES) { judged = key; return; }
                    Doer.media(c, android.view.KeyEvent.KEYCODE_MEDIA_PAUSE);
                    away((v == StudyVideo.NO ? "\u201c" + cut(now[0]) + "\u201d isn't for studying, so I closed it." : "I can't tell what \u201c" + cut(now[0]) + "\u201d is about, so I closed it.") + (now[1].isEmpty() ? "" : " If " + now[1] + " is a study channel, tell me."), now[1]);
                    return;
                }
                // the home page: straight on to the search
                for (AccessibilityNodeInfo n : root.findAccessibilityNodeInfosByText("Home")) if (n.isSelected() && n.isVisibleToUser()) {
                    for (AccessibilityNodeInfo s : root.findAccessibilityNodeInfosByText("Search")) { AccessibilityNodeInfo t = s; while (t != null && !t.isClickable()) t = t.getParent(); if (t != null && s.isVisibleToUser() && String.valueOf(s.getContentDescription()).matches("(?i)search(?: youtube)?")) { turned = System.currentTimeMillis(); t.performAction(AccessibilityNodeInfo.ACTION_CLICK); return; } }
                }
            } catch (RuntimeException e) { android.util.Log.w("Veyro", "Couldn't look at YouTube", e); } finally { looking = false; }
        });
    }
    private static void away(String why, String channel) {
        turned = System.currentTimeMillis();
        VeyroAccess a = VeyroAccess.on;
        if (a != null) a.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_BACK);
        App.MAIN.post(() -> { if (Talk.on() != null) Talk.on().brief(why); else Companion.tell(App.get(), why, true); });
    }
    /** Title and channel of what's playing: from the player's own controls, or read off the page. */
    private static String[] playing(Companion c, AccessibilityNodeInfo root) {
        if (Inbox.on()) try {
            for (MediaController m : c.getSystemService(MediaSessionManager.class).getActiveSessions(new android.content.ComponentName(c, Inbox.class))) {
                if (!m.getPackageName().equals(Skills.YT)) continue;
                MediaMetadata d = m.getMetadata();
                PlaybackState s = m.getPlaybackState();
                if (d == null || s == null || s.getState() == PlaybackState.STATE_STOPPED || s.getState() == PlaybackState.STATE_NONE) continue;
                String t = d.getString(MediaMetadata.METADATA_KEY_TITLE), by = d.getString(MediaMetadata.METADATA_KEY_ARTIST);
                if (t != null && !t.isEmpty()) return new String[]{t, by == null ? "" : by};
            }
        } catch (SecurityException ignored) { }
        String by = "", title = "";
        for (AccessibilityNodeInfo n : root.findAccessibilityNodeInfosByText("Subscribe to ")) { java.util.regex.Matcher m = java.util.regex.Pattern.compile("(?i)subscribe to (.+?)\\.?$").matcher(String.valueOf(n.getContentDescription())); if (n.isVisibleToUser() && m.find()) by = m.group(1); }
        if (by.isEmpty()) return null;
        for (AccessibilityNodeInfo n : root.findAccessibilityNodeInfosByText("views")) { String t = String.valueOf(n.getContentDescription() != null ? n.getContentDescription() : n.getText()); java.util.regex.Matcher m = java.util.regex.Pattern.compile("(?i)^(.+?)[,·.]?\\s*[\\d.,]+ ?[KMB]?(?: lakh| crore| thousand| million)? views").matcher(t); if (n.isVisibleToUser() && m.find() && m.group(1).length() > title.length()) title = m.group(1); }
        return title.isEmpty() ? null : new String[]{title, by};
    }
}
