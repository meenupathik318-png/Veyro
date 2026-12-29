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
    private String soFar = "", whole = "";                                                 // what's being said now, and the parts before the last pauses
    private boolean ending;
    private int parts;
    /** A pause isn't the end of a long request: "open WhatsApp and ... then ...". */
    private static final java.util.regex.Pattern OPEN_END = java.util.regex.Pattern.compile("(?i)(?:^|\\s)(?:and|then|after that|also|or|but|because|that|to|the|a|with|for|aur|phir|fir|toh|to|ki|ke|uske baad|और|फिर|के बाद|बाद|तो|कि|एंड|देन|लेकिन)[ ,.]*$");
    private final Runnable enough = new Runnable() { @Override public void run() { if (listening && soFar.isEmpty() && !whole.isEmpty()) deliver(whole); } };

    Voice(Context c, Ear e) { context = c; ear = e; }

    static boolean allowed(Context c) { return c.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED; }
    boolean listening() { return listening; }
    static boolean busy() { return ears > 0; }
    static boolean speaking() { return mouth != null && ready && mouth.isSpeaking(); }
    /** The wake word lets go of the microphone while someone talks to Veyro, and takes it back after. */
    private void set(boolean on) { if (on != listening) { listening = on; ears += on ? 1 : -1; Companion.ears(); } }

    /** The phone's real speech service: Google's if it's there, otherwise the maker's. */
    static android.content.ComponentName service(Context c) {
        android.content.ComponentName best = null;
        int top = -1;
        for (android.content.pm.ResolveInfo r : c.getPackageManager().queryIntentServices(new Intent(android.speech.RecognitionService.SERVICE_INTERFACE), 0)) {
            String p = r.serviceInfo.packageName;
            if (p.equals(c.getPackageName())) continue;
            int n = p.equals("com.google.android.googlequicksearchbox") ? 3 : p.equals("com.google.android.tts") ? 2 : p.startsWith("com.google.") ? 1 : 0;
            if (n > top) { top = n; best = new android.content.ComponentName(p, r.serviceInfo.name); }
        }
        return best;
    }

    void listen() {
        hush();
        if (listening) return;
        android.content.ComponentName own = Assistant.chosen(context) ? service(context) : null;       // as the assistant, Veyro itself is the usual one
        if (!SpeechRecognizer.isRecognitionAvailable(context) || (own == null && Assistant.chosen(context))) { ear.failed("This phone has no speech service. Install \"Speech Recognition & Synthesis\" from Google, or type instead."); return; }
        if (recognizer == null) { recognizer = own != null ? SpeechRecognizer.createSpeechRecognizer(context, own) : SpeechRecognizer.createSpeechRecognizer(context); recognizer.setRecognitionListener(this); }
        whole = "";
        parts = 0;
        ending = false;
        set(true);
        start();
    }
    private void start() {
        String lang = App.get().language();
        boolean mix = lang.equals("mix");
        if (mix) lang = "en-IN";
        Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM).putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang)
                .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true).putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3).putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.getPackageName())
                .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, App.get().prefs.getBoolean("offline_speech", false));
        if (mix && !App.get().prefs.getBoolean("one_language", false)) {                                                                        // both languages in one sentence, where the phone's speech service can do it
            ArrayList<String> both = new ArrayList<>(java.util.Arrays.asList("en-IN", "hi-IN"));
            i.putExtra("android.speech.extra.EXTRA_ADDITIONAL_LANGUAGES", new String[]{"hi-IN"});
            if (android.os.Build.VERSION.SDK_INT >= 34) i.putExtra(RecognizerIntent.EXTRA_ENABLE_LANGUAGE_DETECTION, true).putStringArrayListExtra(RecognizerIntent.EXTRA_LANGUAGE_DETECTION_ALLOWED_LANGUAGES, both)
                    .putExtra(RecognizerIntent.EXTRA_ENABLE_LANGUAGE_SWITCH, RecognizerIntent.LANGUAGE_SWITCH_BALANCED).putStringArrayListExtra(RecognizerIntent.EXTRA_LANGUAGE_SWITCH_ALLOWED_LANGUAGES, both);
        }
        soFar = "";
        recognizer.startListening(i);
    }
    /** One part is done. True when it's worth waiting whether more comes. */
    private boolean more(String t) {
        if (ending || t.isEmpty() || ++parts > 14) return false;
        boolean open = OPEN_END.matcher(t).find();
        if (!open && t.trim().split("\\s+").length < 9) return false;                    // short commands are answered at once
        whole = join(whole, t);
        ear.partial(whole);
        App.MAIN.removeCallbacks(enough);
        App.MAIN.postDelayed(new Runnable() { @Override public void run() { if (listening && recognizer != null) start(); } }, 40);
        App.MAIN.postDelayed(enough, open ? 2600 : 1100);
        return true;
    }
    private static String join(String a, String b) { return a.isEmpty() ? b.trim() : (a + " " + b.trim()).trim(); }
    private void deliver(String t) { App.MAIN.removeCallbacks(enough); set(false); if (recognizer != null) recognizer.cancel(); if (t.isEmpty()) ear.failed(""); else ear.heard(t); }
    void finish() { ending = true; if (listening && recognizer != null) { if (!whole.isEmpty() && soFar.isEmpty()) deliver(whole); else recognizer.stopListening(); } }
    void cancel() { App.MAIN.removeCallbacks(enough); set(false); if (recognizer != null) recognizer.cancel(); }
    void close() { App.MAIN.removeCallbacks(enough); set(false); if (recognizer != null) { recognizer.destroy(); recognizer = null; } }

    /** The best guess in letters you use. Some speech services ignore which languages they may choose from: then they don't get to choose any more. */
    private static String first(Bundle b) {
        ArrayList<String> l = b == null ? null : b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
        if (l == null || l.isEmpty()) return "";
        for (String t : l) if (!in.veyro.core.Script.foreign(t)) return t;
        App.get().prefs.edit().putBoolean("one_language", true).apply();
        return "";
    }
    @Override public void onPartialResults(Bundle b) { String t = first(b); if (listening && !t.isEmpty()) { soFar = t; App.MAIN.removeCallbacks(enough); ear.partial(join(whole, t)); } }
    @Override public void onResults(Bundle b) {
        if (!listening) return;
        String t = first(b);
        if (t.isEmpty()) t = soFar;
        if (!more(t)) deliver(join(whole, t));
    }
    @Override public void onRmsChanged(float db) { if (listening) ear.level((db + 2) / 12); }
    @Override public void onError(int code) {
        if (!listening) return;
        if (!whole.isEmpty() || (!soFar.isEmpty() && (code == SpeechRecognizer.ERROR_NO_MATCH || code == SpeechRecognizer.ERROR_SPEECH_TIMEOUT))) { deliver(join(whole, soFar)); return; }
        set(false);
        switch (code) {
            case SpeechRecognizer.ERROR_NO_MATCH: case SpeechRecognizer.ERROR_SPEECH_TIMEOUT: ear.failed(""); break;
            case SpeechRecognizer.ERROR_NETWORK: case SpeechRecognizer.ERROR_NETWORK_TIMEOUT: case SpeechRecognizer.ERROR_SERVER:
                ear.failed("Speech needs the internet right now. You can type, or turn on offline speech on the You page."); break;
            case SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS: ear.failed("The microphone isn't allowed for Veyro or for the phone's speech service."); break;
            case SpeechRecognizer.ERROR_RECOGNIZER_BUSY: close(); ear.failed("The microphone was busy. Try again."); break;
            case 12: case 13: ear.failed("The phone's speech service doesn't have this language offline. Turn off offline speech on the You page, or download the language."); break;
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
                        @Override public void onError(String id) { App.MAIN.post(new Runnable() { @Override public void run() { if (online && last != null && mouth != null) { String t = last; last = null; speak(t, true); } else done(); } }); }
                    });
                    if (w != null) speak(w, false);
                }
            });
        } else if (ready) speak(text, false); else waiting = text;
    }
    private static volatile String shown = "", spoken = "";
    /** How to pronounce a reply: Hinglish in Latin letters reads badly aloud, the same in Devanagari reads well. */
    static void as(String text, String speak) { if (!speak.isEmpty() && !text.isEmpty()) { shown = text; spoken = speak; } }
    private static String last;                                                            // to say it again with a voice from the phone when the online one fails
    private static boolean online;
    /** The voices for a language, best first within each kind, always in the same order. */
    private static java.util.List<android.speech.tts.Voice> voices(Locale l, boolean net) {
        java.util.List<android.speech.tts.Voice> out = new ArrayList<>();
        try {
            for (android.speech.tts.Voice v : mouth.getVoices())
                if (v.getLocale().getLanguage().equals(l.getLanguage()) && v.getLocale().getCountry().equals(l.getCountry()) && v.isNetworkConnectionRequired() == net && !v.getFeatures().contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED) && !v.getName().endsWith("-language")) out.add(v);
        } catch (RuntimeException e) { return new ArrayList<>(); }                         // some engines have no list
        java.util.Collections.sort(out, new java.util.Comparator<android.speech.tts.Voice>() { @Override public int compare(android.speech.tts.Voice a, android.speech.tts.Voice b) { return a.getQuality() != b.getQuality() ? b.getQuality() - a.getQuality() : a.getName().compareTo(b.getName()); } });
        return out;
    }
    /** Settings: the next voice, with a sample. */
    static void another(Context c) {
        App.get().prefs.edit().putInt("voice_n", App.get().prefs.getInt("voice_n", -1) + 1).apply();
        say(c, "Hi, I'm Veyro. अब मेरी आवाज़ ऐसी है.", null);
    }
    private static void speak(String text, boolean local) {
        if (!shown.isEmpty()) text = text.replace(shown, spoken);
        boolean hindi = text.codePoints().anyMatch(new java.util.function.IntPredicate() { @Override public boolean test(int x) { return x >= 0x900 && x < 0x980; } });
        Locale want = Locale.forLanguageTag(hindi ? "hi-IN" : "en-IN");
        if (mouth.isLanguageAvailable(want) >= TextToSpeech.LANG_AVAILABLE) mouth.setLanguage(want);
        int pick = App.get().prefs.getInt("voice_n", -1);
        online = !local && App.get().prefs.getBoolean("natural_voice", false);
        java.util.List<android.speech.tts.Voice> l = online ? voices(want, true) : new ArrayList<android.speech.tts.Voice>();
        if (l.isEmpty()) { online = false; if (pick >= 0) l = voices(want, false); }
        if (!l.isEmpty()) mouth.setVoice(l.get(Math.max(0, pick) % l.size()));
        last = text;
        if (mouth.speak(text, TextToSpeech.QUEUE_FLUSH, null, "veyro") != TextToSpeech.SUCCESS) done();
    }
    private static void done() {
        App.MAIN.post(new Runnable() { @Override public void run() { Runnable r = after; after = null; if (r != null) r.run(); App.MAIN.removeCallbacks(REST); App.MAIN.postDelayed(REST, 60_000); } });
    }
    static void hush() { after = null; waiting = null; if (mouth != null && ready) mouth.stop(); }
}
