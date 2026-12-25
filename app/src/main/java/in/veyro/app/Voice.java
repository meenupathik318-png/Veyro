package in.veyro.app;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import java.util.ArrayList;
import java.util.Locale;

/** Hearing and speaking with the phone's own speech services. Both are loaded on first use and let go again when idle. */
final class Voice implements RecognitionListener {
    interface Ear { void partial(String text); void heard(String text); void level(float v); void failed(String why); }
    private static TextToSpeech mouth;
    private static boolean ready;
    private static String waiting;
    private static Runnable after;
    private static final Runnable REST = new Runnable() { @Override public void run() { if (mouth != null && !mouth.isSpeaking()) { mouth.shutdown(); mouth = null; ready = false; } } };

    private final Context context;
    private final Ear ear;
    private SpeechRecognizer recognizer;
    private boolean listening;
    private static int ears;                                                              // how many of these are listening now
    private String soFar = "";

    Voice(Context c, Ear e) { context = c; ear = e; }

    static boolean allowed(Context c) { return c.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED; }
    boolean listening() { return listening; }
    static boolean busy() { return ears > 0; }
    static boolean speaking() { return mouth != null && ready && mouth.isSpeaking(); }
    /** The wake word lets go of the microphone while someone talks to Veyro, and takes it back after. */
    private void set(boolean on) { if (on != listening) { listening = on; ears += on ? 1 : -1; Companion.ears(); } }

    void listen() {
        hush();
        if (listening) return;
        if (!SpeechRecognizer.isRecognitionAvailable(context)) { ear.failed("This phone has no speech service. Install \"Speech Recognition & Synthesis\" from Google, or type instead."); return; }
        if (recognizer == null) { recognizer = SpeechRecognizer.createSpeechRecognizer(context); recognizer.setRecognitionListener(this); }
        String lang = App.get().language();
        Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM).putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang)
                .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true).putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3).putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.getPackageName())
                .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, App.get().prefs.getBoolean("offline_speech", false));
        soFar = "";
        set(true);
        recognizer.startListening(i);
    }
    void finish() { if (listening && recognizer != null) recognizer.stopListening(); }
    void cancel() { set(false); if (recognizer != null) recognizer.cancel(); }
    void close() { set(false); if (recognizer != null) { recognizer.destroy(); recognizer = null; } }

    private static String first(Bundle b) { ArrayList<String> l = b == null ? null : b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION); return l == null || l.isEmpty() ? "" : l.get(0); }
    @Override public void onPartialResults(Bundle b) { String t = first(b); if (listening && !t.isEmpty()) { soFar = t; ear.partial(t); } }
    @Override public void onResults(Bundle b) { if (!listening) return; set(false); String t = first(b); if (t.isEmpty()) t = soFar; if (t.isEmpty()) ear.failed(""); else ear.heard(t); }
    @Override public void onRmsChanged(float db) { if (listening) ear.level((db + 2) / 12); }
    @Override public void onError(int code) {
        if (!listening) return;
        set(false);
        if (!soFar.isEmpty() && (code == SpeechRecognizer.ERROR_NO_MATCH || code == SpeechRecognizer.ERROR_SPEECH_TIMEOUT)) { ear.heard(soFar); return; }
        switch (code) {
            case SpeechRecognizer.ERROR_NO_MATCH: case SpeechRecognizer.ERROR_SPEECH_TIMEOUT: ear.failed(""); break;
            case SpeechRecognizer.ERROR_NETWORK: case SpeechRecognizer.ERROR_NETWORK_TIMEOUT: case SpeechRecognizer.ERROR_SERVER:
                ear.failed("Speech needs the internet right now. You can type, or turn on offline speech in Settings."); break;
            case SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS: ear.failed("The microphone isn't allowed for Veyro or for the phone's speech service."); break;
            case SpeechRecognizer.ERROR_RECOGNIZER_BUSY: close(); ear.failed("The microphone was busy. Try again."); break;
            case 12: case 13: ear.failed("The phone's speech service doesn't have this language offline. Turn off offline speech in Settings, or download the language."); break;
            default: close(); ear.failed("The speech service stopped (error " + code + "). Try again.");
        }
    }
    @Override public void onReadyForSpeech(Bundle b) { }
    @Override public void onBeginningOfSpeech() { }
    @Override public void onBufferReceived(byte[] b) { }
    @Override public void onEndOfSpeech() { ear.level(0); }
    @Override public void onEvent(int t, Bundle b) { }

    // ---------------------------------------------------------------- speaking
    /** then: runs on the main thread when the words are out (or at once if speech is off). */
    static void say(Context c, String text, Runnable then) {
        App.MAIN.removeCallbacks(REST);
        after = then;
        if (!App.get().speaks() || text.isEmpty()) { done(); return; }
        if (mouth == null) {
            waiting = text;
            mouth = new TextToSpeech(c.getApplicationContext(), new TextToSpeech.OnInitListener() {
                @Override public void onInit(int status) {
                    ready = status == TextToSpeech.SUCCESS && mouth != null;
                    String w = waiting;
                    waiting = null;
                    if (!ready) { if (mouth != null) { mouth.shutdown(); mouth = null; } done(); return; }
                    mouth.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                        @Override public void onStart(String id) { }
                        @Override public void onDone(String id) { done(); }
                        @Override public void onError(String id) { done(); }
                    });
                    if (w != null) speak(w);
                }
            });
        } else if (ready) speak(text); else waiting = text;
    }
    private static void speak(String text) {
        boolean hindi = text.codePoints().anyMatch(new java.util.function.IntPredicate() { @Override public boolean test(int x) { return x >= 0x900 && x < 0x980; } });
        Locale want = Locale.forLanguageTag(hindi ? "hi-IN" : "en-IN");
        if (mouth.isLanguageAvailable(want) >= TextToSpeech.LANG_AVAILABLE) mouth.setLanguage(want);
        if (mouth.speak(text, TextToSpeech.QUEUE_FLUSH, null, "veyro") != TextToSpeech.SUCCESS) done();
    }
    private static void done() {
        App.MAIN.post(new Runnable() { @Override public void run() { Runnable r = after; after = null; if (r != null) r.run(); App.MAIN.removeCallbacks(REST); App.MAIN.postDelayed(REST, 60_000); } });
    }
    static void hush() { after = null; waiting = null; if (mouth != null && ready) mouth.stop(); }
}
