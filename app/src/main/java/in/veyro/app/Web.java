package in.veyro.app;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Rect;
import android.net.Uri;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.PixelCopy;
import android.view.View;
import android.view.WindowInsets;
import android.webkit.JsPromptResult;
import android.webkit.JsResult;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import in.veyro.core.Json;
import in.veyro.core.Refused;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * Veyro's own browser. Here it can read, point, type and scroll without any special access, because the page is its own. The phone's engine draws the websites;
 * everything around them is native. The static methods are the worker's side: they wait until the page has answered.
 */
public final class Web extends Activity implements Sheet.Host {
    private static volatile Web me;
    static volatile boolean front;
    private static CountDownLatch opening;
    private static String script;

    private WebView page;
    private FrameLayout frame, view;
    private LinearLayout tools;
    private TextView place;
    private View line;
    private Sheet sheet;
    private volatile int progress = 100;
    private volatile String trouble = "";
    private volatile long began;
    private int bottom;

    static boolean on() { Web w = me; return w != null && !w.isFinishing() && (front || Job.web); }
    static Web now() { Web w = me; if (w == null || w.isFinishing()) throw new Refused("The page was closed, so I stopped."); return w; }

    // ---------------------------------------------------------------- the worker's side
    private static <T> T main(final java.util.concurrent.Callable<T> c) {
        final Object[] got = {null};
        final CountDownLatch l = new CountDownLatch(1);
        App.MAIN.post(new Runnable() { @Override public void run() { try { got[0] = c.call(); } catch (Exception e) { android.util.Log.w("Veyro", "Page step failed", e); } l.countDown(); } });
        try { l.await(6, TimeUnit.SECONDS); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        @SuppressWarnings("unchecked") T t = (T) got[0];
        return t;
    }
    /** Shows the browser, and moves the conversation into it when Veyro may not float over other apps. */
    static void open() {
        if (WebView.getCurrentWebViewPackage() == null) throw new Refused("This phone has no Android System WebView, which my browser needs. Get it from the Play Store.");
        Job.web = true;
        if (me != null && !me.isFinishing()) { if (!front) { App.get().startActivity(new Intent(App.get(), Web.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); for (int i = 0; i < 40 && !front; i++) Hands.rest(150); Hands.rest(300); } return; }
        CountDownLatch l = opening = new CountDownLatch(1);
        App.get().startActivity(new Intent(App.get(), Web.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        try { if (!l.await(8, TimeUnit.SECONDS)) throw new Refused("Android didn't let me open my browser. Open Veyro and ask me there."); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        Hands.rest(250);
    }
    static void go(final String address) {
        open();
        final Web w = now();
        final String url = address.replaceFirst("^http://(?!127\\.0\\.0\\.1)", "https://");
        w.check(url);
        w.trouble = "";
        w.progress = 0;
        w.began = 0;
        main(new java.util.concurrent.Callable<Object>() { @Override public Object call() { w.page.loadUrl(url); return null; } });
        for (int i = 0; i < 100 && w.began == 0 && w.trouble.isEmpty() && !Job.stopped(); i++) Hands.rest(100);      // the old page is still there until the new one answers
        settle(15_000);
        if (!w.trouble.isEmpty()) throw new Refused(w.trouble);
    }
    static String address() { final Web w = now(); String u = main(new java.util.concurrent.Callable<String>() { @Override public String call() { return w.page.getUrl(); } }); return u == null ? "" : u; }
    static String host() { try { String h = Uri.parse(address()).getHost(); return h == null ? "" : h.replaceFirst("^(?:www|m)\\.", ""); } catch (RuntimeException e) { return ""; } }

    static String run(final String js) {
        final Web w = now();
        final CountDownLatch l = new CountDownLatch(1);
        final String[] got = {null};
        App.MAIN.post(new Runnable() { @Override public void run() { w.page.evaluateJavascript(js, new ValueCallback<String>() { @Override public void onReceiveValue(String v) { got[0] = v; l.countDown(); } }); } });
        try { l.await(5, TimeUnit.SECONDS); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        return got[0] == null || got[0].equals("null") ? "" : got[0];
    }
    private static String quiet(String s) { return s.startsWith("\"") && s.length() > 1 ? String.valueOf(Json.list(Json.object("{\"a\":[" + s + "]}").get("a")).get(0)) : s; }
    static String text(String js) { return quiet(run(js)); }

    /** Until the page has loaded and stopped changing, at most `most` ms. */
    static void settle(long most) {
        long end = SystemClock.uptimeMillis() + most;
        Hands.rest(300);
        while (SystemClock.uptimeMillis() < end && !Job.stopped()) {
            Web w = now();
            if (!w.trouble.isEmpty()) return;
            if (w.progress >= 90) {
                String q = run("(function(){var s=window[Symbol.for('veyro')];return document.readyState=='loading'?0:s?Date.now()-s.at:-1})()");
                if (q.equals("-1")) { look(); } else if (!q.isEmpty()) try { if (Double.parseDouble(q) > 450) return; } catch (NumberFormatException e) { return; }
            }
            Hands.rest(140);
        }
    }

    static Hands.Seen look() {
        if (script == null) try (InputStream in = App.get().getAssets().open("look.js")) {
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            byte[] b = new byte[8192];
            for (int n; (n = in.read(b)) > 0; ) o.write(b, 0, n);
            script = o.toString("UTF-8");
        } catch (java.io.IOException e) { throw new Refused("My browser is incomplete. Install Veyro again."); }
        Hands.Seen s = new Hands.Seen();
        s.app = "web";
        s.name = "Veyro's browser";
        String raw = run(script);
        if (raw.isEmpty()) return s;
        Map<String, Object> o = Json.object(raw);
        s.secret = Json.bool(o, "secret", false);
        String url = Json.str(o, "url", "");
        s.site = host(url);
        if (s.site.isEmpty()) s.site = "web";
        double down = Json.num(o, "down", -1);
        s.name = "browser, page \u201c" + Json.str(o, "title", "") + "\u201d at " + (url.length() > 120 ? url.substring(0, 120) : url) + (down < 0 ? ", all of it on screen" : ", scrolled " + (int) down + "% down");
        int n = 0;
        for (Object x : Json.list(o.get("items"))) {
            List<Object> r = Json.list(x);
            Hands.Item i = new Hands.Item();
            int f = in(r, 8);
            i.web = n++;
            i.kind = String.valueOf(r.get(0));
            i.text = String.valueOf(r.get(1));
            i.box.set(in(r, 2), in(r, 3), in(r, 4), in(r, 5));
            i.x = in(r, 6); i.y = in(r, 7);
            i.tap = (f & 1) != 0; i.type = (f & 2) != 0; i.pick = (f & 4) != 0; i.on = (f & 8) != 0;
            s.items.add(i);
        }
        return s;
    }
    private static int in(List<Object> r, int n) { Object v = r.get(n); return v instanceof Number ? ((Number) v).intValue() : 0; }

    static android.graphics.Point size() { Web w = now(); return new android.graphics.Point(Math.max(1, w.page.getWidth()), Math.max(1, w.page.getHeight())); }

    /** Touches it, and makes sure the page noticed. */
    static boolean tap(Hands.Item i) {
        run("(function(){var s=window[Symbol.for('veyro')];if(s){s.hit=0;addEventListener('click',function(){s.hit=1},{capture:true,once:true})}})()");
        float x = i.x, y = i.y;                                                           // the page may have moved since it was looked at
        String now = text("(function(){" + el(i) + "if(!e||!e.isConnected)return '';var r=e.getBoundingClientRect(),v=window.visualViewport||{offsetLeft:0,offsetTop:0,scale:1,width:innerWidth,height:innerHeight},k=v.scale*(window.devicePixelRatio||1),l=Math.max(0,r.left-v.offsetLeft),t=Math.max(0,r.top-v.offsetTop),R=Math.min(v.width,r.right-v.offsetLeft),b=Math.min(v.height,r.bottom-v.offsetTop);return R-l<3||b-t<3?'':Math.round(l*k)+' '+Math.round(t*k)+' '+Math.round((l+R)/2*k)+' '+Math.round((t+b)/2*k)})()");
        if (now.matches("\\d+ \\d+ \\d+ \\d+")) { String[] p = now.split(" "); if (Math.abs(Integer.parseInt(p[0]) - i.box.left) > 6 || Math.abs(Integer.parseInt(p[1]) - i.box.top) > 6) { x = Integer.parseInt(p[2]); y = Integer.parseInt(p[3]); } }
        String from = address();
        long began = now().began;
        touch(x, y);
        String js = "(function(){var s=window[Symbol.for('veyro')];return !s||s.hit===undefined||s.hit?1:0})()";
        for (int t = 0; t < 6 && run(js).equals("0"); t++) Hands.rest(200);
        if (run(js).equals("0")) { run("(function(){" + el(i) + "if(e&&e.click)e.click()})()"); settle(4000); }
        if (i.kind.equals("link")) { for (int t = 0; t < 20 && address().equals(from) && now().began == began && !Job.stopped(); t++) Hands.rest(130); if (now().began != began) settle(12_000); }      // a slow site answers later
        return true;
    }
    /** A real touch, at a spot on the page. */
    static boolean touch(final float x, final float y) { return drag(x, y, x, y, 70); }
    static boolean drag(final float x1, final float y1, final float x2, final float y2, final long ms) {
        final Web w = now();
        int[] at = new int[2];
        w.page.getLocationOnScreen(at);
        Pointer.to(at[0] + x1, at[1] + y1);
        final long down = SystemClock.uptimeMillis();
        finger(w, down, MotionEvent.ACTION_DOWN, x1, y1);
        if (x1 != x2 || y1 != y2) for (long t = 0; (t = SystemClock.uptimeMillis() - down) < ms; ) { float k = t / (float) ms; finger(w, down, MotionEvent.ACTION_MOVE, x1 + (x2 - x1) * k, y1 + (y2 - y1) * k); Hands.rest(12); }
        else Hands.rest(ms);
        if (x1 != x2 || y1 != y2) finger(w, down, MotionEvent.ACTION_MOVE, x2, y2);
        finger(w, down, MotionEvent.ACTION_UP, x2, y2);
        settle(6000);
        return true;
    }
    private static void finger(final Web w, final long down, final int what, final float x, final float y) {
        main(new java.util.concurrent.Callable<Object>() { @Override public Object call() {
            MotionEvent e = MotionEvent.obtain(down, SystemClock.uptimeMillis(), what, x, y, 0);
            e.setSource(InputDevice.SOURCE_TOUCHSCREEN);
            w.page.dispatchTouchEvent(e);
            e.recycle();
            if (what == MotionEvent.ACTION_UP) w.keyboard();
            return null;
        } });
    }
    /** False when the page had nowhere left to go. */
    static boolean swipe(String way) {
        String before = marks();
        android.graphics.Point m = size();
        float w = m.x, h = m.y;
        switch (way) {
            case "up": drag(w / 2, h * .28f, w / 2, h * .78f, 300); break;
            case "left": drag(w * .16f, h / 2, w * .86f, h / 2, 280); break;
            case "right": drag(w * .84f, h / 2, w * .14f, h / 2, 280); break;
            default: drag(w / 2, h * .78f, w / 2, h * .28f, 300);
        }
        return !marks().equals(before);
    }
    private static String marks() { StringBuilder b = new StringBuilder(); for (Hands.Item i : look().items) b.append(i.text).append(i.box.top / 8).append(';'); return b.toString(); }

    private static String el(Hands.Item i) { return "var e=(window[Symbol.for('veyro')]||{els:[]}).els[" + i.web + "];"; }
    static boolean write(Hands.Item i, String text) {
        int[] at = new int[2];
        now().page.getLocationOnScreen(at);
        Pointer.to(at[0] + i.x, at[1] + i.y);
        String t = Json.write(text), js;
        if (i.pick) js = "(function(){" + el(i) + "if(!e||!e.options)return false;var w=" + t + ".toLowerCase(),b=-1;for(var n=0;n<e.options.length;n++){var o=e.options[n].text.trim().toLowerCase();if(o===w){b=n;break}if(b<0&&o&&(o.indexOf(w)>=0||w.indexOf(o)>=0))b=n}if(b<0)return false;e.selectedIndex=b;e.dispatchEvent(new Event('input',{bubbles:true}));e.dispatchEvent(new Event('change',{bubbles:true}));return true})()";
        else js = "(function(){" + el(i) + "if(!e||e.type==='password')return false;var t=" + t + ";e.focus();if(e.isContentEditable){var r=document.createRange();r.selectNodeContents(e);var s=getSelection();s.removeAllRanges();s.addRange(r);return document.execCommand('insertText',false,t)}"
                + "try{e.select()}catch(x){}document.execCommand('insertText',false,t);if(e.value!==t){var p=e.tagName==='TEXTAREA'?HTMLTextAreaElement:HTMLInputElement;Object.getOwnPropertyDescriptor(p.prototype,'value').set.call(e,t);e.dispatchEvent(new Event('input',{bubbles:true}));e.dispatchEvent(new Event('change',{bubbles:true}))}return e.value===t})()";
        boolean ok = run(js).equals("true");
        settle(2500);
        return ok;
    }
    /** What the form's own button says, so a form that buys or posts something isn't sent off as if it were a search. */
    static String button(Hands.Item i) { return text("(function(){" + el(i) + "var f=e&&e.form;if(!f)return '';var b=f.querySelector('button:not([type=button]),input[type=submit]');return b?(b.innerText||b.value||b.getAttribute('aria-label')||'').trim().slice(0,80):''})()"); }
    static boolean enter(Hands.Item i) {
        final Web w = now();
        run("(function(){" + el(i) + "if(e)e.focus()})()");
        main(new java.util.concurrent.Callable<Object>() { @Override public Object call() {
            w.page.requestFocus();
            w.page.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER));
            w.page.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER));
            w.keyboard();
            return null;
        } });
        Hands.rest(500);
        settle(9000);
        return true;
    }
    static void back() { final Web w = now(); main(new java.util.concurrent.Callable<Object>() { @Override public Object call() { if (w.page.canGoBack()) w.page.goBack(); return null; } }); Hands.rest(400); settle(8000); }
    /** Leaves the page; the browser itself goes when nothing else needs it. */
    static void blank() { final Web w = me; if (w != null) main(new java.util.concurrent.Callable<Object>() { @Override public Object call() { w.page.loadUrl("about:blank"); return null; } }); Hands.rest(500); }
    static void leave() { final Web w = me; if (w != null) App.MAIN.post(new Runnable() { @Override public void run() { w.finish(); } }); }

    static String picture() {
        final Web w = now();
        Companion.hide(true);
        final Bitmap[] got = {null};
        final CountDownLatch l = new CountDownLatch(1);
        App.MAIN.post(new Runnable() { @Override public void run() {
            Pointer.gone();
            int[] at = new int[2];
            w.page.getLocationInWindow(at);
            final Bitmap b = Bitmap.createBitmap(Math.max(1, w.page.getWidth()), Math.max(1, w.page.getHeight()), Bitmap.Config.ARGB_8888);
            try { PixelCopy.request(w.getWindow(), new Rect(at[0], at[1], at[0] + b.getWidth(), at[1] + b.getHeight()), b, new PixelCopy.OnPixelCopyFinishedListener() { @Override public void onPixelCopyFinished(int r) { if (r == PixelCopy.SUCCESS) got[0] = b; l.countDown(); } }, App.MAIN); }
            catch (IllegalArgumentException e) { l.countDown(); }
        } });
        try { l.await(4, TimeUnit.SECONDS); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        Companion.hide(false);
        return got[0] == null ? null : Hands.jpeg(got[0]);
    }

    // ---------------------------------------------------------------- the screen
    /** Sites you blocked stay blocked here too, and so does the website of an app you blocked. */
    static String blocked(String url) {
        App a = App.get();
        if (a.focus.isSiteBlocked(url)) return host(url);
        if (!a.focus.status().blocking) return null;
        String h = host(url);
        for (String p : a.focus.blockedApps()) {
            String site = p.equals(Skills.YT) ? "youtube.com" : host(String.valueOf(in.veyro.core.Grammar.siteUrl(a.apps.name(p))));
            if (site.contains(".") && (h.equals(site) || h.endsWith("." + site))) return a.apps.name(p);
        }
        return null;
    }
    private static String host(String url) { String h = Uri.parse(url).getHost(); return h == null ? "" : h.toLowerCase().replaceFirst("^www\\.", ""); }
    private void check(String url) { String b = blocked(url); if (b != null) throw new Refused(b + " is blocked until this focus block ends."); }

    @SuppressLint("SetJavaScriptEnabled")
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        MainActivity.edgeToEdge(this);
        frame = new FrameLayout(this);
        frame.setBackgroundColor(Night.BG);
        final LinearLayout all = Ui.column(this);
        LinearLayout top = Ui.column(this);
        place = Ui.text(this, "", 15, Night.MUTED, true);
        place.setSingleLine(true);
        place.setGravity(Gravity.CENTER);
        place.setMinHeight(Ui.dp(this, 40));
        place.setPadding(Ui.dp(this, 20), 0, Ui.dp(this, 20), 0);
        top.addView(place, new LinearLayout.LayoutParams(-1, -2));
        line = new View(this);
        line.setBackgroundColor(Night.SKY);
        line.setPivotX(0);
        line.setScaleX(0);
        top.addView(line, new LinearLayout.LayoutParams(-1, Ui.dp(this, 2)));
        all.addView(top);

        page = new WebView(this);
        page.setBackgroundColor(Night.BG);
        WebSettings s = page.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setUseWideViewPort(true);
        s.setLoadWithOverviewMode(true);
        s.setBuiltInZoomControls(true);
        s.setDisplayZoomControls(false);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setAllowContentAccess(false);
        s.setAllowFileAccess(false);
        s.setSaveFormData(false);
        page.setWebViewClient(new Client());
        page.setWebChromeClient(new Chrome());
        page.setDownloadListener(new android.webkit.DownloadListener() { @Override public void onDownloadStart(String url, String a, String d, String m, long n) { if (!Job.running && url.startsWith("https://")) outside(url); } });      // your own browser asks and keeps it safely
        view = new FrameLayout(this);
        view.addView(page, new FrameLayout.LayoutParams(-1, -1));
        all.addView(view, new LinearLayout.LayoutParams(-1, 0, 1));

        tools = Ui.row(this);
        tools.setPadding(Ui.dp(this, 10), 0, Ui.dp(this, 10), 0);
        tool(R.drawable.ic_back, "Back", new View.OnClickListener() { @Override public void onClick(View v) { if (page.canGoBack()) page.goBack(); else finish(); } });
        tool(R.drawable.ic_reload, "Reload", new View.OnClickListener() { @Override public void onClick(View v) { page.reload(); } });
        OrbView orb = new OrbView(this);
        orb.still = true;
        orb.setContentDescription("Talk to Veyro");
        orb.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        orb.setDefaultFocusHighlightEnabled(false);
        orb.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { talk(); } });
        tools.addView(orb, new LinearLayout.LayoutParams(0, Ui.dp(this, 62), 1));
        tool(R.drawable.ic_out, "Open in your own browser", new View.OnClickListener() { @Override public void onClick(View v) { String u = page.getUrl(); if (u != null && u.startsWith("https://")) outside(u); } });
        tool(R.drawable.ic_close, "Close", new View.OnClickListener() { @Override public void onClick(View v) { finish(); } });
        all.addView(tools, new LinearLayout.LayoutParams(-1, Ui.dp(this, 64)));
        frame.addView(all, new FrameLayout.LayoutParams(-1, -1));
        frame.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() { @Override public WindowInsets onApplyWindowInsets(View v, WindowInsets i) {
            bottom = MainActivity.bottom(i);
            boolean typing = MainActivity.typing(i);
            all.setPadding(MainActivity.left(i), MainActivity.top(i), MainActivity.right(i), bottom);
            tools.setVisibility(typing ? View.GONE : View.VISIBLE);
            if (sheet != null) sheet.setLayoutParams(under());
            return i;
        } });
        setContentView(frame);
        page.loadUrl("about:blank");
        me = this;
        covered(Companion.open());
        if (!Overlay.allowed(this) && Job.running) take();
        if (opening != null) opening.countDown();
    }
    private void tool(int icon, String name, View.OnClickListener click) { tools.addView(Ui.icon(this, icon, Night.TEXT, name, click), new LinearLayout.LayoutParams(0, Ui.dp(this, 52), 1)); }
    private FrameLayout.LayoutParams under() {
        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(Math.min(getResources().getDisplayMetrics().widthPixels - Ui.dp(this, 16), Ui.dp(this, 480)), -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        p.bottomMargin = bottom + Ui.dp(this, 4);
        return p;
    }
    private Sheet sheet() { if (sheet == null) { sheet = new Sheet(this, this); sheet.arrange(true); frame.addView(sheet, under()); covered(true); } return sheet; }
    /** The panel this was asked in is gone by now, so its work goes on in one here. */
    private void take() { Sheet s = sheet(); Job.move(s); s.working(true); }
    private void talk() { if (Overlay.allowed(this)) Companion.hear(this); else sheet().hear(); }
    private void keyboard() { if (Job.running) getSystemService(android.view.inputmethod.InputMethodManager.class).hideSoftInputFromWindow(frame.getWindowToken(), 0); }
    private void outside(String url) { try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); } catch (RuntimeException e) { android.widget.Toast.makeText(this, "No app on this phone opens that.", android.widget.Toast.LENGTH_SHORT).show(); } }
    private void where(String url) { String h = host(String.valueOf(url)); place.setText(h.isEmpty() ? "Veyro's browser" : h); }

    private final class Client extends WebViewClient {
        @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
            Uri u = r.getUrl();
            String kind = String.valueOf(u.getScheme()).toLowerCase(), url = u.toString();
            if (kind.equals("https") || url.startsWith("http://127.0.0.1:") || kind.equals("about") || kind.equals("blob") || kind.equals("data")) {
                String b = r.isForMainFrame() ? blocked(url) : null;
                if (b != null) { stop(b + " is blocked until this focus block ends."); return true; }
                return false;
            }
            if (kind.equals("http")) { if (r.isForMainFrame()) v.loadUrl("https" + url.substring(4)); return r.isForMainFrame(); }
            if (kind.equals("intent")) { String s = url.replaceFirst("(?s).*S\\.browser_fallback_url=([^;]*).*", "$1"); if (!s.equals(url) && Uri.decode(s).startsWith("https://")) v.loadUrl(Uri.decode(s)); return true; }
            if (!Job.running && r.hasGesture() && kind.matches("tel|mailto|sms|geo|whatsapp|market|upi")) outside(url);      // only when you tapped it yourself
            return true;
        }
        @Override public void onPageStarted(WebView v, String url, Bitmap i) {
            boolean blank = url.startsWith("about:");
            v.setBackgroundColor(blank ? Night.BG : 0xffffffff);                              // paper white, as websites expect
            if (blank) { where(url); return; }
            trouble = ""; began = SystemClock.uptimeMillis(); progress = 0; where(url); String b = blocked(url); if (b != null) { v.stopLoading(); stop(b + " is blocked until this focus block ends."); } }
        @Override public void onPageFinished(WebView v, String url) { progress = 100; bar(); where(url); }
        @Override public void doUpdateVisitedHistory(WebView v, String url, boolean again) { where(url); String b = blocked(url); if (b != null) stop(b + " is blocked until this focus block ends."); }
        @Override public void onReceivedError(WebView v, WebResourceRequest r, WebResourceError e) {
            if (!r.isForMainFrame()) return;
            int c = e.getErrorCode();
            if (BuildConfig.DEBUG) android.util.Log.i("Veyro", "Page error " + c + " " + e.getDescription() + " " + r.getUrl());
            stop(c == ERROR_HOST_LOOKUP ? "I couldn't reach " + host(r.getUrl().toString()) + ". Check the address and the internet connection." : c == ERROR_CONNECT || c == ERROR_TIMEOUT || c == ERROR_IO ? "The page didn't load. Check the internet connection." : "That page didn't open.");
        }
        @Override public void onReceivedSslError(WebView v, android.webkit.SslErrorHandler h, android.net.http.SslError e) { h.cancel(); stop("That site's certificate isn't right, so I didn't open it."); }
        @Override public boolean onRenderProcessGone(WebView v, android.webkit.RenderProcessGoneDetail d) { trouble = "The page ran out of memory."; finish(); return true; }
    }
    private void stop(String why) { trouble = why; progress = 100; bar(); page.loadUrl("about:blank"); if (!Job.running) android.widget.Toast.makeText(this, why, android.widget.Toast.LENGTH_LONG).show(); }
    private void bar() { line.animate().cancel(); line.setAlpha(1); line.animate().scaleX(progress / 100f).setDuration(160).start(); if (progress >= 100) line.animate().alpha(0).setStartDelay(220).withEndAction(new Runnable() { @Override public void run() { line.setScaleX(0); line.animate().setStartDelay(0); } }).start(); }

    private final class Chrome extends WebChromeClient {
        @Override public void onProgressChanged(WebView v, int p) { if (progress < 100) { progress = Math.max(progress, Math.min(p, 99)); bar(); } }
        /** While Veyro works, a page's own popups are waved off, never agreed to. */
        @Override public boolean onJsAlert(WebView v, String u, String m, JsResult r) { if (!Job.running) return false; r.confirm(); return true; }
        @Override public boolean onJsConfirm(WebView v, String u, String m, JsResult r) { if (!Job.running) return false; r.cancel(); return true; }
        @Override public boolean onJsPrompt(WebView v, String u, String m, String d, JsPromptResult r) { if (!Job.running) return false; r.cancel(); return true; }
        @Override public boolean onJsBeforeUnload(WebView v, String u, String m, JsResult r) { r.confirm(); return true; }
        @Override public Bitmap getDefaultVideoPoster() { return Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888); }
    }
    FrameLayout board() { return frame; }
    /** The panel or strip is in front of the buttons. */
    static void covered(boolean on) { Web w = me; if (w != null) w.tools.setAlpha(on ? 0 : 1); }

    // ---------------------------------------------------------------- the panel, when it lives in here
    @Override public void close() { if (sheet == null) return; if (sheet.working()) { Job.halt(); return; } sheet.shut(); frame.removeView(sheet); sheet = null; covered(false); }
    @Override public void enough() { }
    @Override public void typing(boolean on) { }
    @Override public void place() { }
    @Override public boolean caption(CharSequence t) { return false; }
    @Override public void drag(int dx, int dy, boolean done) { }
    @Override public void needMic() { requestPermissions(new String[]{android.Manifest.permission.RECORD_AUDIO}, 1); }
    @Override public void onRequestPermissionsResult(int code, String[] p, int[] r) { if (r.length > 0 && r[0] == 0 && sheet != null) sheet.hear(); }

    @Override public void onBackPressed() { if (sheet != null && !sheet.working()) close(); else if (page.canGoBack() && !Job.running) page.goBack(); else super.onBackPressed(); }
    @Override public void onConfigurationChanged(Configuration c) { super.onConfigurationChanged(c); if (sheet != null) sheet.setLayoutParams(under()); }
    @Override protected void onStart() { super.onStart(); front = true; if (!Overlay.allowed(this) && Job.running && sheet == null) take(); Companion.screens(this); }
    @Override protected void onResume() { super.onResume(); page.onResume(); }
    @Override protected void onStop() { super.onStop(); if (!Job.web) page.onPause(); if (me == this) front = false; Companion.screens(this); }      // no sound from a page you've left
    @Override protected void onDestroy() {
        if (me == this) { me = null; front = false; if (Job.web && Job.running) Job.halt(); }
        if (sheet != null) sheet.shut();
        view.removeView(page);
        page.destroy();
        super.onDestroy();
    }
}
