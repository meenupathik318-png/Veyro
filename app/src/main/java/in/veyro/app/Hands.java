package in.veyro.app;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.graphics.Bitmap;
import android.graphics.Path;
import android.graphics.Rect;
import android.os.Build;
import android.os.Bundle;
import android.util.Base64;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;
import in.veyro.core.ChatScreen;
import in.veyro.core.Refused;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

/** Looking at and touching other apps. Always called from a worker thread. Password fields are never read, touched or photographed. */
final class Hands {
    static final class Item {
        AccessibilityNodeInfo node; String text = "", id = "", kind = "text"; final Rect box = new Rect(); boolean tap, type, on;
        /** On a page in Veyro's own browser: which one it is, a spot where it can be touched, and whether it's a list to pick from. */
        int web = -1, x, y; boolean pick;
        boolean says(Pattern p) { return p.matcher(text).find(); }
        boolean named(String... ids) { for (String i : ids) if (id.equals(i)) return true; return false; }
    }
    static final class Seen {
        String app = "", name = "", /** The address, for a page in our own browser: a shop may write "pay" on its pages, a bank is one by its address. */ site = ""; boolean secret, keyboard, /** Perhaps a password box: its words are left out, and no picture is passed on. */ unsure; final List<Item> items = new ArrayList<>(); /** The same as a tree, when it came from the phone's assistant view. */ ChatScreen.Part tree;
        Item find(String regex) { Pattern p = Pattern.compile(regex, Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE); for (Item i : items) if (i.says(p)) return i; return null; }
        Item id(String... ids) { for (Item i : items) if (i.named(ids)) return i; return null; }
        Item box() { Item best = null; for (Item i : items) if (i.type && (best == null || i.box.top > best.box.top)) best = i; return best; }
        String lines() { return lines(7500); }
        String lines(int most) {
            StringBuilder b = new StringBuilder("App: ").append(name.isEmpty() ? app : name).append(keyboard ? " (keyboard open)" : "").append('\n');
            int n = 0;
            for (Item i : items) {
                n++;
                if (b.length() > most) { b.append("(more below, scroll)\n"); break; }
                b.append('[').append(n).append("] ").append(i.kind);
                if (!i.text.isEmpty()) b.append(" \"").append(i.text.length() > 190 ? i.text.substring(0, 190) + "…" : i.text).append('"');
                if (i.on) b.append(" (on)");
                b.append('\n');
            }
            return n == 0 ? b.append("(nothing readable here, use look)").toString() : b.toString();
        }
    }
    /** Apps where Veyro keeps its hands off, whatever the request. */
    private static final Pattern MONEY = Pattern.compile("(?i)paisa|phonepe|paytm|bhim|upiapp|\\bupi\\b|\\bbank|banking|wallet|\\bpay\\b|cred\\.club|trading|zerodha|groww|upstox|crypto|coinbase|binance|razorpay|paypal|mobikwik|freecharge|authenticator|password|bitwarden|1password|lastpass|keepass");

    private static VeyroAccess a() {
        VeyroAccess a = VeyroAccess.on;
        if (a == null) throw new Refused(Doer.NEEDS);
        return a;
    }
    static boolean ready() { return VeyroAccess.on != null; }
    /** Something here can be read and touched: other apps with the special access, or a page in Veyro's own browser. */
    static boolean able() { return ready() || Web.on(); }
    static void rest(long ms) { try { Thread.sleep(ms); } catch (InterruptedException e) { Thread.currentThread().interrupt(); } }

    /** Waits until the screen has been quiet for a moment, at most `most` ms. */
    static void settle(long most) {
        if (Web.on()) { Web.settle(most); return; }
        long end = System.currentTimeMillis() + most;
        rest(250);
        while (System.currentTimeMillis() < end && System.currentTimeMillis() - VeyroAccess.changed < 420) rest(80);
        fresh();
    }
    private static volatile long cleared;
    /** Android hands out copies of what it read before, and on some versions those are out of date after a page has changed. */
    private static void fresh() {
        VeyroAccess a = VeyroAccess.on;
        if (a == null) return;
        if (Build.VERSION.SDK_INT >= 33) { a.clearCache(); return; }
        long t = android.os.SystemClock.uptimeMillis();
        if (t - cleared < 400) return;
        cleared = t;
        android.accessibilityservice.AccessibilityServiceInfo i = a.getServiceInfo();
        if (i != null) a.setServiceInfo(i);                                               // the only way to have them thrown away before Android 13
    }

    // ---------------------------------------------------------------- looking
    static Seen look() {
        if (Web.on()) return Web.look();
        Seen s = seen();
        for (int i = 0; i < 3 && broken(s); i++) s = seen();
        return s;
    }
    private static final Pattern STOPPED = Pattern.compile("(?i).*(?:keeps stopping|(?:has|have) stopped|stopped working|रुक गया|बंद हो गया|बार-बार बंद).*"), HANGS = Pattern.compile("(?i).*(?:isn.?t responding|not responding|जवाब नहीं दे).*");
    /** Android's message that some other app has stopped lies on top of everything, so it's put away first. */
    private static boolean broken(Seen s) {
        if (!s.app.equals("android")) return false;
        boolean stopped = false, hangs = false;
        for (Item i : s.items) { stopped |= i.says(STOPPED); hangs |= i.says(HANGS); }
        if (!stopped && !hangs) return false;
        Item b = s.find(hangs ? "^(?:wait|इंतज़ार करें|इंतजार करें)$" : "^(?:close app|close|ok|ऐप्लिकेशन बंद करें|ऐप बंद करें|बंद करें|ठीक है)$");
        if (b == null || b.node == null || !b.node.performAction(AccessibilityNodeInfo.ACTION_CLICK)) { VeyroAccess a = VeyroAccess.on; if (a == null) return false; a.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_BACK); }
        rest(700);
        fresh();
        return true;
    }
    private static Seen seen() {
        VeyroAccess a = a();
        Seen s = new Seen();
        AccessibilityNodeInfo root = front(a, s);
        if (root == null) return s;
        s.app = String.valueOf(root.getPackageName());
        s.name = App.get().apps.name(s.app);
        android.util.DisplayMetrics m = a.getResources().getDisplayMetrics();
        walk(root, s, new Rect(0, 0, Math.max(m.widthPixels, 1), Math.max(m.heightPixels, m.widthPixels) + 400), new HashSet<String>(), 0);
        return s;
    }
    /** The app in front, below Veyro's own windows. */
    private static AccessibilityNodeInfo front(VeyroAccess a, Seen s) {
        AccessibilityNodeInfo root = null;
        String me = a.getPackageName();
        for (AccessibilityWindowInfo x : a.getWindows()) {
            if (x.getType() == AccessibilityWindowInfo.TYPE_INPUT_METHOD) s.keyboard = true;
            if (x.getType() != AccessibilityWindowInfo.TYPE_APPLICATION || x.isInPictureInPictureMode() || (root != null && !x.isActive())) continue;      // front first, and never a video floating in the corner
            AccessibilityNodeInfo r = x.getRoot();
            if (r != null && !me.contentEquals(r.getPackageName() == null ? "" : r.getPackageName())) root = r;
        }
        if (root == null) { root = a.getRootInActiveWindow(); if (root != null && me.contentEquals(root.getPackageName() == null ? "" : root.getPackageName()) && !BuildConfig.DEBUG) root = null; }
        return root;
    }
    /** The app in front as a tree of parts, the way it's built. Null when there's nothing to see. */
    static ChatScreen.Part tree() {
        AccessibilityNodeInfo root = front(a(), new Seen());
        return root == null ? null : part(root, new int[]{1500}, 0);
    }
    private static ChatScreen.Part part(AccessibilityNodeInfo n, int[] left, int depth) {
        ChatScreen.Part p = new ChatScreen.Part();
        Rect b = new Rect();
        n.getBoundsInScreen(b);
        String id = n.getViewIdResourceName();
        p.l = b.left; p.t = b.top; p.r = b.right; p.b = b.bottom;
        p.id = id == null ? "" : id.substring(id.indexOf('/') + 1);
        p.kind = String.valueOf(n.getClassName());
        p.text = n.isPassword() || n.getText() == null ? "" : n.getText().toString().trim();
        p.about = n.isPassword() || n.getContentDescription() == null ? "" : n.getContentDescription().toString().trim();
        p.tap = n.isClickable(); p.type = n.isEditable(); p.own = n;
        for (int i = 0; i < n.getChildCount() && depth < 60; i++) { AccessibilityNodeInfo c = n.getChild(i); if (c != null && c.isVisibleToUser() && left[0]-- > 0) p.add(part(c, left, depth + 1)); }
        return p;
    }
    /** A part of that tree, to be tapped. */
    static Item item(ChatScreen.Part p) { Item i = new Item(); i.node = (AccessibilityNodeInfo) p.own; i.text = p.words(); i.id = p.id; i.tap = p.tap; i.type = p.type; i.box.set(p.l, p.t, p.r, p.b); return i; }
    /** The app's video still floating in a corner: put away. */
    static boolean unfloat(String app) {
        for (AccessibilityWindowInfo x : a().getWindows()) {
            if (!x.isInPictureInPictureMode()) continue;
            AccessibilityNodeInfo r = x.getRoot();
            if (r != null && !app.contentEquals(r.getPackageName() == null ? "" : r.getPackageName())) continue;
            if (r != null && r.performAction(AccessibilityNodeInfo.ACTION_DISMISS)) { rest(700); return true; }
            Rect b = new Rect();
            x.getBoundsInScreen(b);
            android.graphics.Point m = size();
            fling(b.centerX(), b.centerY(), m.x / 2f, m.y * .93f, 700);                   // onto the cross at the bottom
            rest(700);
            return true;
        }
        return false;
    }
    /** What an item says now, not when it was last looked at. */
    static String again(Item i) { return i.node != null && i.node.refresh() ? words(i.node) : ""; }
    private static String words(AccessibilityNodeInfo n) {
        CharSequence t = n.getText(), d = n.getContentDescription();
        String a = t == null ? "" : t.toString().trim(), b = d == null ? "" : d.toString().trim();
        String hint = Build.VERSION.SDK_INT >= 26 && n.isEditable() && a.isEmpty() && n.getHintText() != null ? n.getHintText().toString() : "";
        return (!a.isEmpty() ? a : !b.isEmpty() ? b : hint).replaceAll("\\s+", " ");
    }
    /** Is `in` the same words as t, only properly separated? */
    private static boolean same(String t, String in) {
        String all = letters(t);
        int n = 0;
        String[] parts = in.split(" · ");
        for (int i = 0; i < parts.length; i++) { String p = letters(parts[i]); if (all.contains(p)) n += p.length(); else if (i < parts.length - 1) return false; }
        return n * 2 >= Math.min(all.length(), 150);
    }
    private static String letters(String t) { return t.replaceAll("[\\s·…]", ""); }
    private static String inside(AccessibilityNodeInfo n, int depth) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < n.getChildCount() && b.length() < 210; i++) {
            AccessibilityNodeInfo c = n.getChild(i);
            if (c == null || c.isPassword() || !c.isVisibleToUser() || c.isClickable() || c.isEditable()) continue;
            String t = words(c);
            if (t.isEmpty() && depth < 9) t = inside(c, depth + 1);
            if (!t.isEmpty() && b.indexOf(t) < 0) b.append(b.length() > 0 ? " · " : "").append(t);
        }
        return b.toString();
    }
    private static void walk(AccessibilityNodeInfo n, Seen s, Rect screen, Set<String> told, int depth) {
        if (n == null || s.items.size() > 220 || depth > 60 || !n.isVisibleToUser()) return;
        if (n.isPassword()) { s.secret = true; return; }
        Item i = new Item();
        n.getBoundsInScreen(i.box);
        boolean seen = Rect.intersects(i.box, screen) && i.box.width() > 2 && i.box.height() > 2;
        boolean click = n.isClickable() || n.isCheckable(), type = n.isEditable();
        String t = words(n);
        boolean took = false;
        if (seen && (click || type || !t.isEmpty())) {
            if (click && !type) {
                String in = t.isEmpty() || n.getChildCount() > 0 ? inside(n, 0) : "";
                if (t.isEmpty() || (in.contains(" · ") && same(t, in))) t = in;      // browsers glue the words of a link together: "₹39₹991 Month"
            }
            String cls = String.valueOf(n.getClassName());
            i.node = n; i.text = t; i.tap = click; i.type = type; i.on = n.isChecked() || (n.isSelected() && click);
            i.kind = type ? "field" : n.isCheckable() ? "switch" : click ? (cls.contains("Image") ? "icon" : cls.contains("Button") ? "button" : "tap") : "text";
            String id = n.getViewIdResourceName();
            i.id = id == null ? "" : id.substring(id.indexOf('/') + 1);
            String mark = t + i.box.centerX() / 8 + ":" + i.box.centerY() / 8;
            if ((!t.isEmpty() || type || click) && told.add(mark)) { s.items.add(i); took = click && !type; }
        }
        for (int k = 0; k < n.getChildCount(); k++) {
            AccessibilityNodeInfo c = n.getChild(k);
            if (c == null) continue;
            if (took && !c.isClickable() && !c.isEditable() && c.getChildCount() == 0 && i.text.contains(words(c))) { if (c.isPassword()) s.secret = true; continue; }      // its words are already on the button
            walk(c, s, screen, told, depth + 1);
        }
    }
    interface Wanted { Item in(Seen s); }
    /** The same, but only in this app: a home screen has a search box too, and a slow phone shows it a little longer. */
    static Wanted in(final String app, final Wanted w) { return new Wanted() { @Override public Item in(Seen s) { return s.app.equals(app) ? w.in(s) : null; } }; }
    /** Keeps looking until something shows up. Null if it never does. */
    private static final Pattern LATER = Pattern.compile("(?i)^(?:no,? thanks|not now|maybe later|skip|remind me later|अभी नहीं)$");
    /** Moves a popup that's in the way, without deciding anything for you: permission questions are only put off. */
    static void clear(boolean offers) { if (Web.on()) return; for (int i = 0; i < 3 && !Job.stopped() && aside(look(), offers); i++) rest(350); }
    /** offers: also say "not now" to an app's own suggestions, not only put off Android's questions. */
    private static boolean aside(Seen s, boolean offers) {
        if (s.app.endsWith("permissioncontroller") || s.app.endsWith("packageinstaller")) { back(); return true; }
        Item stuck = s.app.equals("android") ? s.find("isn.?t responding") : null;
        if (stuck == null && !offers) return false;
        for (Item i : s.items) if (i.tap && (stuck != null ? i.text.equalsIgnoreCase("wait") : i.says(LATER))) { i.node.performAction(AccessibilityNodeInfo.ACTION_CLICK); settle(1200); return true; }
        return false;
    }
    static Item await(long ms, Wanted w) {
        long end = System.currentTimeMillis() + ms;
        int popups = 0;
        long next = System.currentTimeMillis() + 900;
        do { Seen s = look(); Item i = w.in(s); if (i != null) return i; if (popups < 3 && !Web.on() && aside(s, true)) { popups++; end += 1500; } rest(280); if (System.currentTimeMillis() > next) { next = System.currentTimeMillis() + 900; if (!Web.on()) fresh(); } } while (System.currentTimeMillis() < end && !Job.stopped());
        return null;
    }

    static void guard(Seen s) {
        if (!s.app.isEmpty() && MONEY.matcher(s.site.isEmpty() ? s.app + " " + s.name : s.site.replace('.', ' ')).find()) throw new Refused("I keep my hands off payment, banking and password apps. That part is yours.");
    }

    // ---------------------------------------------------------------- touching
    static boolean tap(Item i) {
        if (i.web >= 0) return Web.tap(i);
        guard(look());
        Pointer.to(i.box.centerX(), i.box.centerY());
        AccessibilityNodeInfo n = i.node;
        for (int k = 0; n != null && k < 6; k++) { if (n.isPassword()) return false; if (n.isClickable() && n.performAction(AccessibilityNodeInfo.ACTION_CLICK)) { settle(2600); return true; } n = n.getParent(); }
        return touch(i.box.centerX(), i.box.centerY());
    }
    static boolean touch(float x, float y) {
        if (Web.on()) return Web.touch(x, y);
        Pointer.to(x, y);
        Path p = new Path();
        p.moveTo(x, y);
        boolean ok = stroke(p, 60);
        settle(2600);
        return ok;
    }
    static boolean swipe(String way) {
        if (Web.on()) return Web.swipe(way);
        a();
        android.graphics.Point m = size();
        float w = m.x, h = m.y, x = w / 2, y = h / 2;
        Path p = new Path();
        switch (way) {
            case "up": p.moveTo(x, h * .32f); p.lineTo(x, h * .74f); break;
            case "left": p.moveTo(w * .18f, y); p.lineTo(w * .84f, y); break;
            case "right": p.moveTo(w * .82f, y); p.lineTo(w * .16f, y); break;
            default: p.moveTo(x, h * .74f); p.lineTo(x, h * .30f);
        }
        boolean ok = stroke(p, 320);
        settle(1600);
        return ok;
    }
    static boolean fling(float x1, float y1, float x2, float y2, long ms) { if (Web.on()) return Web.drag(x1, y1, x2, y2, ms); Path p = new Path(); p.moveTo(x1, y1); p.lineTo(x2, y2); boolean ok = stroke(p, ms); settle(1200); return ok; }
    static android.graphics.Point size() { if (Web.on()) return Web.size(); android.graphics.Point p = new android.graphics.Point(); a().getSystemService(android.view.WindowManager.class).getDefaultDisplay().getRealSize(p); return p; }

    private static boolean stroke(final Path p, final long ms) {
        final VeyroAccess a = a();
        final CountDownLatch done = new CountDownLatch(1);
        final boolean[] ok = {false};
        Companion.through(true);                                                          // Veyro's own panel must not catch the touch
        rest(40);
        boolean sent = a.dispatchGesture(new GestureDescription.Builder().addStroke(new GestureDescription.StrokeDescription(p, 0, ms)).build(), new AccessibilityService.GestureResultCallback() {
            @Override public void onCompleted(GestureDescription g) { ok[0] = true; done.countDown(); }
            @Override public void onCancelled(GestureDescription g) { done.countDown(); }
        }, App.MAIN);
        try { if (sent) done.await(ms + 2500, TimeUnit.MILLISECONDS); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        Companion.through(false);
        return ok[0];
    }

    static boolean write(Item i, String text) {
        if (i.web >= 0) return Web.write(i, text);
        guard(look());
        if (i.node.isPassword()) throw new Refused("That's a password box. I never type into those.");
        Pointer.to(i.box.centerX(), i.box.centerY());
        i.node.performAction(AccessibilityNodeInfo.ACTION_FOCUS);
        if (!i.node.isFocused()) i.node.performAction(AccessibilityNodeInfo.ACTION_CLICK);
        Bundle b = new Bundle();
        b.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text);
        boolean ok = i.node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, b);
        settle(1200);
        return ok;
    }
    /** What's really typed in a box right now. Empty when there's only its grey hint. */
    static String typed(Item i) {
        if (i.web >= 0) return i.text;
        if (i.node == null || !i.node.refresh() || i.node.isPassword() || i.node.isShowingHintText() || i.node.getText() == null) return "";
        return i.node.getText().toString();
    }
    static boolean enter(Item i) {
        if (i.web >= 0) return Web.enter(i);
        boolean ok = Build.VERSION.SDK_INT >= 30 && i.node.refresh() && i.node.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.getId());
        settle(3000);
        return ok;
    }
    static void back() { if (Web.on()) { Web.back(); return; } a().performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK); settle(1500); }
    static void home() { a().performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME); settle(1500); }
    static void recents() { a().performGlobalAction(AccessibilityService.GLOBAL_ACTION_RECENTS); rest(500); settle(1800); }
    static boolean global(int action) { return a().performGlobalAction(action); }

    // ---------------------------------------------------------------- a picture, Android 11 and newer
    static String picture() { byte[] b = shot(1300, 74); return b == null ? null : Base64.encodeToString(b, Base64.NO_WRAP); }
    static byte[] shot(int most, int quality) {
        if (Web.on()) return Eyes.bytes(Web.picture());
        if (Build.VERSION.SDK_INT < 30) return null;
        final VeyroAccess a = a();
        if (look().secret) return null;
        Companion.hide(true);
        rest(120);
        final CountDownLatch done = new CountDownLatch(1);
        final Bitmap[] got = {null};
        a.takeScreenshot(android.view.Display.DEFAULT_DISPLAY, App.WORK, new AccessibilityService.TakeScreenshotCallback() {
            @Override public void onSuccess(AccessibilityService.ScreenshotResult r) {
                try { Bitmap h = Bitmap.wrapHardwareBuffer(r.getHardwareBuffer(), r.getColorSpace()); if (h != null) got[0] = h.copy(Bitmap.Config.ARGB_8888, false); } finally { r.getHardwareBuffer().close(); done.countDown(); }
            }
            @Override public void onFailure(int code) { done.countDown(); }
        });
        try { done.await(4, TimeUnit.SECONDS); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        Companion.hide(false);
        return got[0] == null ? null : jpeg(got[0], most, quality);
    }
    static String jpeg(Bitmap b) { return Base64.encodeToString(jpeg(b, 1300, 74), Base64.NO_WRAP); }
    static byte[] jpeg(Bitmap b, int most, int quality) {
        float s = Math.min(1f, (float) most / Math.max(b.getWidth(), b.getHeight()));
        Bitmap small = Bitmap.createScaledBitmap(b, Math.round(b.getWidth() * s), Math.round(b.getHeight() * s), true);
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        small.compress(Bitmap.CompressFormat.JPEG, quality, o);
        return o.toByteArray();
    }
}
