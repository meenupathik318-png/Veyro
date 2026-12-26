package in.veyro.app;

import android.app.assist.AssistContent;
import android.app.assist.AssistStructure;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Rect;
import android.os.Bundle;
import android.os.RemoteException;
import android.os.SystemClock;
import android.service.voice.VoiceInteractionService;
import android.service.voice.VoiceInteractionSession;
import android.service.voice.VoiceInteractionSessionService;
import android.speech.RecognitionListener;
import android.speech.RecognitionService;
import android.speech.SpeechRecognizer;
import android.text.InputType;
import android.view.View;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * Veyro as the phone's assistant app, the place Gemini has otherwise. Android then opens it with the assistant gesture, and hands it what's on the screen when
 * it asks: that needs no special access, and Android leaves out password boxes and protected screens by itself. Veyro asks only when you want it to look.
 */
public final class Assistant extends VoiceInteractionService {
    static final class Sight { volatile Hands.Seen seen; volatile Bitmap picture; String url = ""; final long at = SystemClock.elapsedRealtime(); }
    private static volatile Assistant me;
    private static volatile Sight sight;
    private static volatile CountDownLatch waiting;

    static boolean chosen(Context c) { try { return isActiveService(c, new ComponentName(c, Assistant.class)); } catch (RuntimeException e) { return me != null; } }
    /** Chosen, and connected to Android right now. */
    static boolean on() { return me != null; }

    @Override public void onReady() { super.onReady(); me = this; if (!App.get().prefs.contains("ready")) App.get().prefs.edit().putBoolean("ready", true).apply(); App.get().tell(); Companion.update(this); }
    @Override public void onShutdown() { me = null; super.onShutdown(); }
    @Override public void onDestroy() { me = null; super.onDestroy(); }

    /** Worker thread: what's on the screen now. Null when Android gives nothing. It stays in memory only until the answer is there. */
    static Sight look() {
        Sight s = take();
        if (s != null && s.picture != null && !told(s) && Overlay.allowed(App.get())) { Hands.rest(600); s = take(); }      // a busy app sometimes answers with an empty page
        return s != null && s.picture != null && !told(s) ? null : s;
    }
    /** The words are how Veyro knows that there's a password box. Without them no picture goes to the AI. */
    private static boolean told(Sight s) { return s.seen != null && (s.seen.secret || !s.seen.items.isEmpty()); }
    /** The same, also without the words: for a screenshot that stays on the phone. */
    static Sight take() {
        final Assistant a = me;
        if (a == null) return null;
        Sight s = sight;
        if (s != null && !Overlay.allowed(a)) {                                            // our own panel is in front by now; this is from just before it opened
            for (int i = 0; i < 50 && (s.seen == null || s.picture == null) && SystemClock.elapsedRealtime() - s.at < 9000; i++) Hands.rest(150);
            return SystemClock.elapsedRealtime() - s.at < 180_000 ? s : null;
        }
        sight = null;
        Companion.hide(true);
        Hands.rest(220);
        CountDownLatch l = waiting = new CountDownLatch(2);
        App.MAIN.post(new Runnable() { @Override public void run() { Bundle b = new Bundle(); b.putBoolean("look", true); a.showSession(b, VoiceInteractionSession.SHOW_WITH_ASSIST | VoiceInteractionSession.SHOW_WITH_SCREENSHOT); } });
        try { l.await(8, TimeUnit.SECONDS); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        s = sight;                                                                        // before anything else can put it away
        sight = null;
        waiting = null;
        Companion.hide(false);
        if (BuildConfig.DEBUG) android.util.Log.i("Veyro", "Looked: " + (s == null ? "nothing" : (s.seen == null ? "no words" : s.seen.app + " " + s.seen.items.size() + " items, secret " + s.seen.secret + ", unsure " + s.seen.unsure) + (s.picture == null ? ", no picture" : ", picture") + ", " + (SystemClock.elapsedRealtime() - s.at) + " ms"));
        return s != null && s.seen == null && s.picture == null ? null : s;
    }
    static void forget() { sight = null; }

    public static final class Sessions extends VoiceInteractionSessionService { @Override public VoiceInteractionSession onNewSession(Bundle b) { return new Session(this); } }

    private static final class Session extends VoiceInteractionSession {
        private final Runnable done = new Runnable() { @Override public void run() { hide(); if (waiting == null && Overlay.allowed(App.get())) sight = null; } };
        Session(Context c) { super(c); }
        @Override public void onCreate() { super.onCreate(); setUiEnabled(false); }
        @Override public void onShow(Bundle b, int flags) {
            super.onShow(b, flags);
            final Sight mine = sight = new Sight();
            App.MAIN.postDelayed(new Runnable() { @Override public void run() { if (sight == mine) sight = null; } }, 180_000);
            App.MAIN.removeCallbacks(done);
            App.MAIN.postDelayed(done, 9000);
            if (b != null && b.getBoolean("look")) return;
            Context c = App.get();
            if (Companion.hears() && Overlay.allowed(c)) Companion.hear(c); else c.startActivity(new Intent(c, TalkActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        }
        private void got() { CountDownLatch l = waiting; if (l != null) { l.countDown(); if (l.getCount() == 0) { App.MAIN.removeCallbacks(done); App.MAIN.post(done); } } }
        @SuppressWarnings("deprecation") @Override public void onHandleAssist(Bundle data, AssistStructure structure, AssistContent content) {
            Sight s = sight;
            if (BuildConfig.DEBUG) android.util.Log.i("Veyro", "Screen described: " + (structure == null ? "no" : String.valueOf(structure.getActivityComponent())) + (s == null ? ", too late" : ", after " + (SystemClock.elapsedRealtime() - s.at) + " ms"));
            if (s != null) try {
                if (structure != null && structure.getWindowNodeCount() > 0) s.seen = read(structure);
                if (content != null && content.getWebUri() != null) s.url = content.getWebUri().toString();
            } catch (RuntimeException e) { android.util.Log.w("Veyro", "Couldn't read the screen", e); }
            got();
        }
        @Override public void onHandleScreenshot(Bitmap b) { Sight s = sight; if (s != null) s.picture = b; got(); }
    }

    // ---------------------------------------------------------------- Android's description of the screen, in Veyro's own form
    private static Hands.Seen read(AssistStructure a) {
        Hands.Seen s = new Hands.Seen();
        s.app = a.getActivityComponent() == null ? "" : a.getActivityComponent().getPackageName();
        s.name = App.get().apps.name(s.app);
        for (int i = 0; i < a.getWindowNodeCount(); i++) {
            AssistStructure.WindowNode w = a.getWindowNodeAt(i);
            walk(w.getRootViewNode(), s, w.getLeft(), w.getTop(), 0);
            in.veyro.core.ChatScreen.Part p = s.secret || w.getRootViewNode() == null ? null : part(w.getRootViewNode(), w.getLeft(), w.getTop(), 0, new int[]{1500});
            if (p != null) if (s.tree == null) s.tree = p; else s.tree.add(p);
        }
        return s;
    }
    private static in.veyro.core.ChatScreen.Part part(AssistStructure.ViewNode n, int x, int y, int depth, int[] left) {
        in.veyro.core.ChatScreen.Part p = new in.veyro.core.ChatScreen.Part();
        p.l = x + n.getLeft(); p.t = y + n.getTop(); p.r = p.l + n.getWidth(); p.b = p.t + n.getHeight();
        p.id = n.getIdEntry() == null ? "" : n.getIdEntry();
        p.kind = String.valueOf(n.getClassName()); p.text = clean(n.getText()); p.about = clean(n.getContentDescription()); p.tap = n.isClickable(); p.type = p.kind.contains("EditText");
        for (int k = 0; k < n.getChildCount() && depth < 60; k++) { AssistStructure.ViewNode c = n.getChildAt(k); if (c != null && c.getVisibility() == View.VISIBLE && left[0]-- > 0) p.add(part(c, p.l - n.getScrollX(), p.t - n.getScrollY(), depth + 1, left)); }
        return p;
    }
    private static void walk(AssistStructure.ViewNode n, Hands.Seen s, int x, int y, int depth) {
        if (n == null || n.getVisibility() != View.VISIBLE || depth > 80 || s.items.size() > 500) return;
        int kind = n.getInputType() & InputType.TYPE_MASK_CLASS, how = n.getInputType() & InputType.TYPE_MASK_VARIATION, l = x + n.getLeft(), t = y + n.getTop();
        if ((kind == InputType.TYPE_CLASS_TEXT && (how == InputType.TYPE_TEXT_VARIATION_PASSWORD || how == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD || how == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD))
                || (kind == InputType.TYPE_CLASS_NUMBER && how == InputType.TYPE_NUMBER_VARIATION_PASSWORD)) { s.secret = true; return; }
        String cls = String.valueOf(n.getClassName()), words = clean(n.getText());
        boolean type = cls.contains("EditText");
        if (type && n.getText() == null && how == 0) {                                     // Android leaves the words of a password box out, and doesn't say why
            if ((n.getHint() + " " + n.getIdEntry() + " " + n.getContentDescription()).matches("(?is).*(?:pass|\\bpin|otp|cvv|पासवर्ड|पिन).*")) { s.secret = true; return; }
            s.unsure = true;
        }
        if (words.isEmpty()) words = clean(n.getContentDescription());
        if (words.isEmpty() && type) words = n.getHint() == null ? "" : clean(n.getHint());
        if (!words.isEmpty() || type) {
            Hands.Item i = new Hands.Item();
            i.text = words; i.type = type; i.tap = n.isClickable(); i.on = n.isChecked();
            i.id = n.getIdEntry() == null ? "" : n.getIdEntry();
            i.kind = type ? "field" : cls.contains("Button") ? "button" : "text";
            i.box.set(new Rect(l, t, l + n.getWidth(), t + n.getHeight()));
            Hands.Item last = s.items.isEmpty() ? null : s.items.get(s.items.size() - 1);
            if (last == null || !last.text.equals(words) || !Rect.intersects(last.box, i.box)) s.items.add(i);
        }
        for (int k = 0; k < n.getChildCount(); k++) walk(n.getChildAt(k), s, l - n.getScrollX(), t - n.getScrollY(), depth + 1);
    }
    private static String clean(CharSequence c) { return c == null ? "" : c.toString().replaceAll("[\\s\\u200b-\\u200f]+", " ").trim(); }

    // ---------------------------------------------------------------- speech, for other apps
    /** Android expects an assistant to bring speech recognition with it, and other apps then ask Veyro for it. They're passed on to the phone's real speech service. */
    public static final class Ears extends RecognitionService {
        private SpeechRecognizer real;
        private void drop() { if (real != null) { real.destroy(); real = null; } }
        @Override protected void onStartListening(Intent i, final Callback c) {
            drop();
            ComponentName n = Voice.service(this);
            if (n == null) { try { c.error(SpeechRecognizer.ERROR_CLIENT); } catch (RemoteException ignored) { } return; }
            real = SpeechRecognizer.createSpeechRecognizer(this, n);
            real.setRecognitionListener(new RecognitionListener() {
                @Override public void onReadyForSpeech(Bundle b) { try { c.readyForSpeech(b); } catch (RemoteException ignored) { } }
                @Override public void onBeginningOfSpeech() { try { c.beginningOfSpeech(); } catch (RemoteException ignored) { } }
                @Override public void onRmsChanged(float v) { try { c.rmsChanged(v); } catch (RemoteException ignored) { } }
                @Override public void onBufferReceived(byte[] b) { try { c.bufferReceived(b); } catch (RemoteException ignored) { } }
                @Override public void onEndOfSpeech() { try { c.endOfSpeech(); } catch (RemoteException ignored) { } }
                @Override public void onError(int e) { try { c.error(e); } catch (RemoteException ignored) { } }
                @Override public void onResults(Bundle b) { try { c.results(b); } catch (RemoteException ignored) { } }
                @Override public void onPartialResults(Bundle b) { try { c.partialResults(b); } catch (RemoteException ignored) { } }
                @Override public void onEvent(int t, Bundle b) { }
            });
            real.startListening(i);
        }
        @Override protected void onStopListening(Callback c) { if (real != null) real.stopListening(); }
        @Override protected void onCancel(Callback c) { if (real != null) real.cancel(); }
        @Override public void onDestroy() { drop(); super.onDestroy(); }
    }
}
