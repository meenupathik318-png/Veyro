package in.veyro.app;

import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.media.MediaRecorder;
import android.os.SystemClock;
import in.veyro.core.Act;
import in.veyro.core.Gate;
import in.veyro.core.Live;
import in.veyro.core.LiveTools;
import in.veyro.core.Refused;
import java.util.ArrayDeque;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * A live conversation. What you say goes to Google's live model while you say it, and a voice answers; in between it may call Veyro's functions.
 * The microphone, the speaker, those functions and whatever shows the conversation come together here. One at a time; begins and ends on the main thread.
 */
final class Talk implements Live.Ear {
    /** Whatever shows the conversation: the floating bar, or the app's own page. Main thread. */
    interface Stage {
        /** connecting, listening, thinking, speaking, executing or muted. */
        void mood(String mood);
        /** How loud you or Veyro are right now, 0 to 1. */
        void level(float v);
        void caption(String text, boolean mine);
        void working(boolean on);
        void status(String text);
        void question(String text, String yes);
        /** The question is settled. */
        void settled();
        void yours(String text);
        void show(String title, String text);
        void watching(boolean on);
        /** kind: "" when it simply ended, else what went wrong: key, quota, internet, place, trouble, mic. */
        void ended(String kind, String why);
        /** Listening along without showing anything yet, because it isn't sure that you called. */
        default boolean unseen() { return false; }
        /** The conversation goes on somewhere else. */
        default void left() { }
    }

    private static Talk now;
    private static long tired;                                                             // the live way isn't worth trying again before this
    private static String lastModel = "", handle = "";
    private static long handleAt;
    /** Tests put a pretend server and a recording here. */
    static String server;
    static Wake.Source mic;
    /** For the check-up. */
    static volatile String trouble = "";
    static volatile long answeredIn;

    static Talk on() { return now != null && now.active ? now : null; }
    static boolean busy() { return on() != null; }
    /** It can be used: switched on, with a Google key, and it didn't just fail. */
    static boolean can() { App a = App.get(); return a.prefs.getBoolean("live", true) && a.cloud.has("gemini") && SystemClock.elapsedRealtime() >= tired; }
    static void refreshed() { tired = 0; handle = ""; if (now != null && !now.active) now.hang(); }

    private final Live live;
    private final Set<String> gone = Collections.synchronizedSet(new HashSet<String>());
    private final ExecutorService order = Executors.newSingleThreadExecutor();             // things that touch the screen happen one after another
    private final ArrayDeque<String> later = new ArrayDeque<>();                           // news for the voice, told when nobody is speaking
    private Stage stage;
    private Gate gate;
    private volatile Mouth mouth;
    private Ears ears;
    private Wake.Source given;
    private volatile boolean active, muted, direct, skip, asking, watching;
    private volatile int jobs;
    private long jobsAt;
    private boolean showing, quieted, lost;
    private volatile Relay asker, step;                                                    // whose question is open, and whose step you're doing yourself right now
    private final List<Relay> open = new java.util.concurrent.CopyOnWriteArrayList<>();     // calls that aren't finished yet
    private String sent = "";                                                              // the last message that really went out, so it can't go twice by mistake
    private long sentAt;
    private volatile long touched, stopped, spoke, ducked, byeAt;
    private boolean named;
    private String mood = "";
    private final StringBuilder you = new StringBuilder(), her = new StringBuilder(), line = new StringBuilder();
    private boolean fresh = true;                                                         // the next words of yours start a new sentence
    private long yesAt;
    private AudioFocusRequest focus;

    private Talk() {
        App a = App.get();
        Live.Setup s = new Live.Setup();
        s.key = a.keys.get("gemini");
        s.voice = a.prefs.getString("live_voice", "");
        s.model = lastModel.isEmpty() ? a.prefs.getString("live_model", "") : lastModel;
        remembered(s);
        if (server != null) s.base = server;
        String lang = a.language();
        Collections.addAll(s.languages, lang.equals("en-IN") ? new Object[]{"en-IN"} : lang.equals("hi-IN") ? new Object[]{"hi-IN", "en-IN"} : new Object[]{"en-IN", "hi-IN"});
        Collections.addAll(s.words, "Veyro", "Treatflix", "WhatsApp", "YouTube", "Instagram");
        boolean hands = Hands.ready();
        s.functions = LiveTools.functions(hands, a.pc.pc() != null, !a.video().isEmpty());
        s.system = LiveTools.system(hands, Brain.context(true), a.prefs.getString("reply_rules", ""), a.persona.lately(), lang);
        if (SystemClock.elapsedRealtime() - handleAt < 600_000) s.handle = handle;
        live = new Live(s, this);
        live.start();
    }

    /** What Google didn't take last time. Every new version of Veyro asks again. */
    static void remembered(Live.Setup s) {
        android.content.SharedPreferences p = App.get().prefs;
        if (p.getInt("live_for", 0) != BuildConfig.VERSION_CODE) p.edit().putInt("live_for", BuildConfig.VERSION_CODE).putInt("live_plain", 0).putString("live_less", "").apply();
        s.plain = p.getInt("live_plain", 0); s.less = p.getString("live_less", "");
    }
    /** Dials already, because you'll probably talk in a moment: then the first word doesn't wait for the line. Hung up again when nothing comes. */
    static void warm() {
        if (!can() || (now != null && now.live.alive())) return;
        now = new Talk();
        App.MAIN.postDelayed(now.hang, 100_000);
    }

    // ---------------------------------------------------------------- beginning and ending
    /** before: what the wake word already heard, so nothing is lost. mic: a recording, in the tests. */
    static Talk start(Stage s, short[] before, Wake.Source mic) {
        if (now != null && now.active) { now.stage(s); return now; }
        Voice.hush();
        if (now == null || !now.live.alive()) now = new Talk();
        Talk t = now;
        try { t.begin(s, before, mic); }
        catch (RuntimeException e) { android.util.Log.w("Veyro", "The conversation couldn't start", e); trouble = String.valueOf(e); tired = SystemClock.elapsedRealtime() + 30_000; t.active = false; t.stage = null; t.hang(); App.MAIN.post(() -> s.ended("trouble", "This phone's sound didn't start.")); }
        return t;
    }
    private void begin(Stage s, short[] before, Wake.Source mic) {
        App.MAIN.removeCallbacks(hang);
        stage = s;
        given = mic != null ? mic : Talk.mic;
        gate = new Gate(App.get().prefs.getFloat("echo", 0));
        mouth = new Mouth();
        muted = direct = skip = asking = quieted = lost = showing = false;
        asker = step = null;
        jobs = 0;
        byeAt = stopped = 0;
        mood = "";
        fresh = true;
        named = before != null;
        turn++; writing = waits = false; rested = true;
        you.setLength(0); her.setLength(0); line.setLength(0);
        touched = SystemClock.elapsedRealtime();
        AudioManager a = App.get().getSystemService(AudioManager.class);
        focus = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT).setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANT).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                .setOnAudioFocusChangeListener(c -> { if (c == AudioManager.AUDIOFOCUS_LOSS || c == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) sound(true); else if (c == AudioManager.AUDIOFOCUS_GAIN) sound(false); }, App.MAIN).build();
        if (!s.unseen()) a.requestAudioFocus(focus);                                       // your music only stops when you really called
        synchronized (out) { active = true; if (before != null) early(before); }           // last of all: from this moment the wake word's thread hands over its sound, and what came before goes first
        if (before == null) mouth.chime(true);
        listen();
        App.MAIN.removeCallbacks(tick);
        tick.run();
        Companion.ears();
    }
    /** Another place shows it from now on. */
    void stage(Stage s) { if (stage == s) return; if (stage != null && stage.unseen()) App.get().getSystemService(AudioManager.class).requestAudioFocus(focus); stage = s; mood = ""; s.working(showing); s.watching(watching); if (line.length() > 0) s.caption(line.toString(), false); Relay r = asker, d = step; if (r != null && asking) s.question(r.text, r.yes); else if (d != null) s.yours(d.text); }
    Stage stage() { return stage; }

    private void listen() { if (ears != null) ears.go = false; ears = new Ears(given); ears.start(); }

    /** Ends it, for you or by itself. The line stays open a little longer, so calling again is instant. */
    void end() { finish("", ""); }
    private void finish(String kind, String why) {
        if (!active) return;
        active = false;
        App.MAIN.removeCallbacks(tick);
        if (ears != null) { ears.go = false; ears = null; }
        if (gate.echo() > 0) App.get().prefs.edit().putFloat("echo", gate.echo()).apply();
        final Mouth m = mouth;
        if (kind.isEmpty()) m.cut();
        if (kind.isEmpty() && stage != null && !stage.unseen()) m.chime(false);
        App.MAIN.postDelayed(m::close, 700);
        App.get().getSystemService(AudioManager.class).abandonAudioFocusRequest(focus);
        note();
        Relay r = asker;
        if (r != null && asking) Job.reply(false);
        asker = step = null; asking = false;
        if (jobs > 0 && kind.isEmpty()) Job.halt();
        if (watching) watch(false);
        synchronized (later) { later.clear(); }
        given = null;
        Stage s = stage;
        stage = null;
        if (live.alive()) { live.pause(); App.MAIN.postDelayed(hang, 100_000); }
        if (s != null) s.ended(kind, why);
        Companion.ears();
        App.get().tell();
        Companion.update(App.get());
    }
    private final Runnable hang = this::hang;
    private void hang() { if (active) return; if (!live.handle().isEmpty()) { handle = live.handle(); handleAt = SystemClock.elapsedRealtime(); } live.end(); order.shutdown(); if (now == this) now = null; }
    /** Something else wants to be heard: a call, or the video you asked for. Its sound shouldn't come in as if you had said it. */
    private void sound(boolean theirs) {
        if (!active || lost == theirs) return;
        lost = theirs;
        if (theirs && !muted) { quieted = true; mute(true); } else if (!theirs && quieted) { quieted = false; mute(false); }
    }

    void mute(boolean on) {
        if (!active || muted == on) return;
        muted = on;
        touched = SystemClock.elapsedRealtime();
        if (on) { if (ears != null) { ears.go = false; ears = null; } live.pause(); gate.talking = false; } else { gate = new Gate(gate.echo() > 0 ? gate.echo() : App.get().prefs.getFloat("echo", 0)); listen(); }
        refresh();
    }
    boolean muted() { return muted; }
    /** The orb was tapped: speak when it was muted, silence when it was talking, and mute otherwise. */
    void tap() { if (speaking()) { hush(); if (muted) mute(false); } else mute(!muted); }
    boolean watching() { return watching; }
    boolean speaking() { Mouth m = mouth; return m != null && m.busy(); }
    /** You tapped while it spoke: quiet, and listen. */
    void hush() { skip = true; mouth.cut(); touched = SystemClock.elapsedRealtime(); refresh(); }
    void type(String t) { touched = SystemClock.elapsedRealtime(); you.setLength(0); you.append(t); fresh = true; if (stage != null) stage.caption(t, true); mouth.cut(); skip = false; stopped = touched; live.text(t); }

    // ---------------------------------------------------------------- hearing
    private final Gate.Out out = new Gate.Out() {
        @Override public void send(short[] f) { live.audio(f); keep(f); }
        @Override public void pause() { live.pause(); rested = true; }
    };
    private final ArrayDeque<short[]> recent = new ArrayDeque<>();                         // what you said last, at most 14 seconds, in case it has to be written down again
    private boolean rested;
    private void keep(short[] f) { synchronized (recent) { if (rested) { recent.clear(); rested = false; } recent.add(f); if (recent.size() > 350) recent.poll(); } }
    private byte[] recording() {
        synchronized (recent) {
            java.nio.ByteBuffer b = java.nio.ByteBuffer.allocate(recent.size() * Gate.FRAME * 2).order(java.nio.ByteOrder.LITTLE_ENDIAN);
            for (short[] f : recent) for (short x : f) b.putShort(x);
            return Wake.wav(b.array());
        }
    }
    /** Sound from the wake word's microphone, until our own runs. */
    void early(short[] s) {
        synchronized (out) {
            if (!active || direct || gate == null) return;
            for (int i = 0; i + Gate.FRAME <= s.length; i += Gate.FRAME) { short[] f = java.util.Arrays.copyOfRange(s, i, i + Gate.FRAME); live.audio(f); keep(f); }
            gate.midway();
        }
    }
    boolean direct() { return direct; }

    private final class Ears extends Thread {
        private final Wake.Source from;
        volatile boolean go = true;
        volatile float level;
        Ears(Wake.Source s) { super("ears"); from = s; }
        @Override public void run() {
            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_AUDIO);
            Wake.Source s = from;
            boolean told = false;
            try {
                if (s == null) for (int i = 0; s == null; i++) try { s = new Wake.Mic(MediaRecorder.AudioSource.VOICE_COMMUNICATION, Gate.FRAME * 8); } catch (SecurityException e) { throw e; } catch (RuntimeException e) { if (i >= 5 || !go) throw e; sleep(160); }
                short[] f = new short[Gate.FRAME];
                int nothing = 0, talk = 0, still = 0;
                while (go) {
                    if (!s.read(f)) { if (go && from == null) throw new IllegalStateException("the microphone stopped"); if (from != null) while (go) sleep(200); return; }
                    if (!go) return;
                    if (!direct) { synchronized (out) { direct = true; } App.MAIN.post(Companion::ears); }
                    float loud = Gate.loud(f), played = mouth.loud();
                    nothing = loud == 0 ? nothing + 1 : 0;
                    if (!told && nothing >= 45 && from == null && (s instanceof Wake.Mic)) { told = true; final boolean kept = ((Wake.Mic) s).silenced(); App.MAIN.post(() -> deaf(kept)); }
                    synchronized (out) { gate.take(f, played, out); }
                    level = (float) Math.min(1, Math.log10(1 + loud / 90) / 1.6);
                    long t = SystemClock.elapsedRealtime();
                    if (gate.talking) { talk++; still = 0; touched = t; if (talk == 4) onset(); } else if (talk > 0 && ++still >= 14) { if (talk > 6) stopped = t; talk = 0; }
                    if (gate.barged) { gate.barged = false; ducked = t; mouth.duck(true); }
                    else if (ducked > 0 && t - ducked > 900 && !gate.talking) { ducked = 0; mouth.duck(false); }
                }
            } catch (InterruptedException ignored) { }
            catch (RuntimeException e) { android.util.Log.w("Veyro", "No microphone for the conversation", e); App.MAIN.post(() -> { if (go) finish("mic", "I couldn't get the microphone. Another app may be using it."); }); }
            finally { if (s != null) s.close(); }
        }
    }
    /** Only silence comes from the microphone. */
    private void deaf(boolean kept) {
        if (!active) return;
        if (kept) {
            boolean other = App.get().getSystemService(AudioManager.class).getActiveRecordingConfigurations().size() > 1;
            if (!other) Companion.lost();
            finish("mic", other ? "Another app is using the microphone right now." : "Android is keeping the microphone from me while I'm in the background. Pull down your notifications and tap Talk on Veyro's line, or open Veyro once.");
        }
        else if (stage != null) stage.caption("I only hear silence. Is the microphone switched off in quick settings?", false);
    }
    /** You began to say something: with the eye on, it gets a look at what you're looking at. */
    private void onset() { if (watching) App.WORK.execute(() -> { for (int i = 0; i < 3 && watching; i++) { try { Eyes.Sight e = Eyes.look(false); if (e.jpeg != null) { if (watching) live.picture(e.jpeg); return; } } catch (RuntimeException ignored) { } Hands.rest(500); } }); }

    // ---------------------------------------------------------------- once every tenth of a second, while it lasts
    private final Runnable tick = new Runnable() { @Override public void run() { if (!active) return; refresh(); if (active) App.MAIN.postDelayed(this, 90); } };
    private void refresh() {
        long t = SystemClock.elapsedRealtime();
        boolean speaking = mouth.busy(), talking = gate.talking && !muted, thinking = stopped > 0 && t - stopped < 7000 && !speaking;
        if (speaking) { touched = t; if (stopped > 0) { answeredIn = spoke - stopped; stopped = 0; } }
        Stage s = stage;
        if (s == null) return;
        boolean show = jobs > 0 && t - jobsAt > 700;
        if (show != showing) { showing = show; s.working(show); }
        String m = speaking && !(talking && ducked > 0) ? "speaking" : talking ? "listening" : asking ? "listening" : jobs > 0 ? "executing" : thinking ? "thinking" : muted ? "muted" : !live.ready() ? "connecting" : "listening";
        if (!m.equals(mood)) { mood = m; s.mood(m); }
        Ears e = ears;
        s.level(m.equals("speaking") ? mouth.level() : e != null && talking ? e.level : e != null ? e.level * .35f : 0);
        if (byeAt > 0 && !speaking && t - byeAt > 900 && (t - spoke > 1200 || t - byeAt > 6000)) { end(); return; }
        if (held != null && live.ready()) { live.picture(held); held = null; }
        if (!speaking && !talking && live.ready()) { String n; synchronized (later) { n = later.poll(); } if (n != null) { live.text(n); touched = t; } }
        if (you.length() > 0 && !writing && yesAt > 0 && t > yesAt) { yesAt = 0; settle(you.toString()); }
        if (lost && jobs == 0 && !speaking && !asking && t - touched > 3500) { synchronized (later) { if (later.isEmpty()) { end(); return; } } }
        int stay = App.get().prefs.getInt("stay", 45);
        if (stay > 0 && !asking && jobs == 0 && !watching && t - touched > (muted ? 300_000 : stay * 1000L)) end();
    }

    // ---------------------------------------------------------------- what the live model sends
    @Override public void ready(boolean first) {
        lastModel = live.model;
        trouble = "";
        if (server == null) App.get().prefs.edit().putString("live_model", live.model).putInt("live_plain", live.plain).putString("live_less", live.less).apply();
        if (BuildConfig.DEBUG) android.util.Log.i("Veyro", "Live with " + live.model + ", settings " + live.plain + " without " + live.less);
    }
    @Override public void voice(byte[] pcm) {
        if (skip || !active) return;
        if (!mouth.busy()) spoke = SystemClock.elapsedRealtime();
        mouth.play(pcm);
    }
    @Override public void guess(final String t) { App.MAIN.post(() -> { if (active && stage != null && !mouth.busy() && !odd(t)) stage.caption(t, true); }); }
    /** In letters you don't use. Practising a language is the exception. */
    private static boolean odd(String t) { return in.veyro.core.Script.foreign(t) && !(Learn.mode.equals("language") && Learn.chatting()); }
    private boolean writing, waits;                                                       // the words are being written down again, and the turn ended meanwhile
    private int turn;
    /** Google wrote what you said in Urdu or something else. It understood you all the same; the words on the screen come from the recording then. */
    private void rewrite() {
        String quick = in.veyro.core.Script.quick(you.toString());
        if (quick != null) { you.setLength(0); you.append(quick); if (stage != null) stage.caption(quick, true); return; }
        if (writing) return;
        writing = true;
        final int mine = turn;
        App.WORK.execute(() -> {
            Hands.rest(350);                                                              // the last words may still be on their way
            String t = "";
            try { t = App.get().cloud.write(recording()); } catch (RuntimeException e) { android.util.Log.w("Veyro", "Couldn't write it down again", e); }
            final String right = in.veyro.core.Persona.withoutName(t);
            App.MAIN.post(() -> {
                writing = false;
                if (!active || mine != turn) return;
                you.setLength(0); you.append(right);
                if (stage != null && !right.isEmpty() && line.length() == 0) stage.caption(right, true);
                if (right.isEmpty()) { if (waits) { waits = false; calls = 0; } return; }
                if (asking || step != null) { yesAt = 0; settle(right); }
                if (waits) { waits = false; note(); missed(); }
            });
        });
    }
    @Override public void mine(final String t) {
        skip = false;
        App.MAIN.post(() -> {
            if (!active) return;
            if (fresh) { note(); you.setLength(0); her.setLength(0); line.setLength(0); fresh = false; turn++; writing = waits = false; }
            you.append(t);
            if (odd(you.toString())) rewrite(); else if (stage != null) stage.caption(you.toString().trim(), true);
            if (asking || step != null) yesAt = SystemClock.elapsedRealtime() + 450;       // the words come in pieces
        });
    }
    @Override public void hers(final String t) {
        if (skip) return;
        App.MAIN.post(() -> { if (!active) return; fresh = true; her.append(t); line.append(t); if (stage != null && !odd(line.toString())) stage.caption(line.toString().trim(), false); });
    }
    @Override public void cut() { final Mouth m = mouth; m.cut(); ducked = 0; App.MAIN.post(() -> { fresh = true; line.setLength(0); if (her.length() > 0) her.append("… "); }); }
    @Override public void over() { skip = false; mouth.done(); App.MAIN.post(() -> { fresh = true; line.setLength(0); if (her.length() > 0) her.append(' '); if (writing) { waits = true; return; } note(); missed(); }); }
    @Override public void dropped(List<String> ids) { gone.addAll(ids); for (Relay o : open) if (!o.began && ids.contains(o.id)) open.remove(o); }      // taken back before it started: it may be asked for again
    @Override public void closed(final String kind, final String why) {
        trouble = why + " (" + live.last + ")";
        android.util.Log.w("Veyro", "Live ended: " + kind + ", " + live.last);
        App.MAIN.post(() -> {
            handle = "";
            tired = SystemClock.elapsedRealtime() + (kind.equals("internet") ? 5_000 : kind.equals("quota") ? 120_000 : kind.equals("trouble") ? 30_000 : 3_600_000);
            if (active) finish(kind, why); else hang();
        });
    }
    private volatile int calls;                                                           // since it last finished speaking
    private final Map<String, Long> did = new java.util.concurrent.ConcurrentHashMap<>();
    private String judged = "";
    private static final Set<String> PLAIN = new HashSet<>(java.util.Arrays.asList("start_focus", "start_pomodoro", "end_focus", "extend_focus", "pause_focus", "block", "unblock", "set_alarm", "remind_me", "limits", "class_mode", "set_mode", "do_not_disturb", "torch", "set_volume", "change_volume", "set_mute", "homework", "doubt", "focus_goal", "add_schedule"));
    /** It answered but did nothing, although what you said was one of the plain everyday requests: then the phone does it, and tells the voice. */
    private void missed() {
        int n = calls;
        calls = 0;
        String said = you.toString().trim();
        boolean seen = said.isEmpty() || said.equals(judged);
        judged = said;
        if (n > 0 || seen || !active || asking || step != null || jobs > 0 || Learn.chatting()) return;
        in.veyro.core.Understander u = new in.veyro.core.Understander(null, System::currentTimeMillis);
        List<Act> acts;
        try { acts = u.read(said); } catch (RuntimeException e) { return; }
        if (acts.isEmpty() || (!u.sure && said.split("\\s+").length > 8)) return;      // short and plain, or known from the first word to the last
        boolean asks = her.toString().trim().endsWith("?");                                // it wants to know something first; a round starts anyway
        long t = SystemClock.elapsedRealtime();
        for (Act x : acts) {
            Long at = did.get(x.tool);
            if (!PLAIN.contains(x.tool) || (x.is("homework", "doubt") && !x.str("action").matches("add|done")) || (asks && !x.is("start_focus", "block")) || (at != null && t - at < 30_000)) return;
        }
        for (Act x : acts) did.put(x.tool, t);
        Relay r = new Relay("self" + t, acts.get(0).tool, new LinkedHashMap<String, Object>());
        gone.add(r.id);                                                                   // the voice didn't ask for this, so it hears about it in words
        r.began = true;
        if (BuildConfig.DEBUG) android.util.Log.i("Veyro", "It only talked, so the phone does " + acts);
        Brain.live(acts, said, r);
    }
    /** One exchange goes into the history, so the other ways of talking know about it too. */
    private void note() {
        String a = you.toString().trim(), b = her.toString().trim();
        if (a.isEmpty() || b.isEmpty() || (a + b).equals(noted) || writing || odd(a)) return;
        noted = a + b;
        App.get().persona.note(a, b);
        App.get().store.log(a, b, true);
    }
    private String noted = "";

    // ---------------------------------------------------------------- functions
    private static final Set<String> AT_ONCE = new HashSet<>(java.util.Arrays.asList("stop", "bye", "show", "full_version", "phone_status", "memory", "set", "media", "timer", "alarm", "remind", "task", "focus", "block", "point", "share_screen", "study", "quiz_answer", "doubt", "homework", "limits", "study_youtube", "class_mode"));
    @Override public void call(final String id, final String name, final Map<String, Object> args) {
        touched = SystemClock.elapsedRealtime();
        stopped = 0;
        calls++;
        did.put(name, touched);
        if (BuildConfig.DEBUG) android.util.Log.i("Veyro", "Call " + name + " " + args);
        final Relay r = new Relay(id, name, args), q = asker != null ? asker : step;
        if (AT_ONCE.contains(name) || (name.equals("look") && q != null)) { App.WORK.execute(r); App.MAIN.postDelayed(r::wait_, 3500); return; }      // looking is fine while a question is open
        if (name.equals("send_message") && r.words().equals(sent) && touched - sentAt < 90_000) { live.answer(id, name, one("result", "That exact message was sent a moment ago. There's nothing more to do.")); return; }
        if (!AGAIN.contains(name)) for (Relay o : open) if (o.name.equals(name) && !o.silent && (o.args.equals(args) || name.equals("unread_messages"))) { live.answer(id, name, one("status", "That's already under way. The phone will tell you when it's done.")); return; }
        if (q != null && q.name.startsWith("send_")) q.drop(!q.name.equals(name));           // they want it differently, or something else first
        open.add(r);
        order.execute(r);
        App.MAIN.postDelayed(r::wait_, 3500);
    }
    /** The same call twice means twice. */
    private static final Set<String> AGAIN = new HashSet<>(java.util.Arrays.asList("tap", "type", "scroll", "key"));

    /** One function call on its way through Veyro's usual machinery, and its result on the way back to the voice. */
    private final class Relay implements Runnable, Brain.Screen, Job.Watcher {
        private final String id, name;
        private final Map<String, Object> args;
        private final java.util.concurrent.CountDownLatch done = new java.util.concurrent.CountDownLatch(1);
        private boolean answered, finished;
        volatile boolean silent, began;
        String text = "", yes = "";
        Relay(String id, String name, Map<String, Object> args) { this.id = id; this.name = name; this.args = args; }
        String words() { return (str(args, "who") + "|" + str(args, "text")).toLowerCase(java.util.Locale.ROOT).replaceAll("[^\\p{L}\\p{N}\\p{M}|]+", ""); }

        /** False when the line doesn't wait for an answer to this call any more: then it's told in words. */
        private synchronized boolean answer(Object result) { if (answered) return false; answered = true; if (gone.contains(id)) return false; live.answer(id, name, result); return true; }
        /** The question it's asking doesn't count any more. tell: the voice should know that nothing was sent. */
        void drop(boolean tell) {
            silent = true;
            if (tell) phone("Because they went on with something else, this was closed and nothing was sent: " + text.replace('\n', ' '));
            App.MAIN.post(() -> { if (asker == this || step == this) { settled(this); Job.halt(); } });
        }
        private synchronized void finish(String t, boolean ok) {
            if (finished) return;
            finished = true;
            open.remove(this);
            App.MAIN.post(() -> settled(this));
            if (silent) { done.countDown(); return; }
            String said = t.isEmpty() ? "Done." : t;
            if (ok && name.equals("send_message") && said.startsWith("Sent ")) { sent = words(); sentAt = SystemClock.elapsedRealtime(); }
            if (!active) { if (answered) App.MAIN.post(() -> TalkActivity.answer(App.get(), said, ok)); done.countDown(); return; }      // the conversation is over, so it's told the usual way
            if (!answer(one(ok ? "result" : "error", said))) phone((ok ? "Finished " : "Didn't work, ") + name.replace('_', ' ') + ": " + said);
            done.countDown();
        }
        /** It takes longer: the voice can go on meanwhile. */
        void wait_() { synchronized (this) { if (!answered) answer(one("status", began ? "Still working on it. The phone will tell you when it's done, so don't say that it is." : "Waiting for the step before it. The phone will tell you when it's done.")); } }

        @Override public void run() {
            began = true;
            if (gone.contains(id) || !active) { open.remove(this); return; }
            try {
                List<Act> acts = LiveTools.acts(name, args);
                if (acts == null) { finish("That call isn't complete. Check what it needs, or ask the user.", false); return; }
                for (Act x : acts) did.put(x.tool, SystemClock.elapsedRealtime());
                if (acts.isEmpty()) { Object o = own(this, name, args); if (o != null) synchronized (this) { finished = true; if (!silent && !answer(o)) phone("Result of " + name + ": " + in.veyro.core.Json.write(o) + " Go on with what they asked."); } return; }
                String words = you.toString().trim();
                final String what = words.isEmpty() ? name.replace('_', ' ') : words;
                App.MAIN.post(() -> { try { Brain.live(acts, what, this); } catch (RuntimeException e) { android.util.Log.w("Veyro", "Call failed", e); finish("Something went wrong with that.", false); } });
                done.await(20, java.util.concurrent.TimeUnit.MINUTES);
            } catch (Refused e) { finish(e.getMessage(), false); } catch (InterruptedException e) { finish("Stopped.", false); }
            catch (RuntimeException e) { android.util.Log.w("Veyro", "Call failed", e); finish("Something went wrong with that.", false); }
            finally { open.remove(this); App.MAIN.post(() -> settled(this)); }
        }

        // Veyro's machinery reports here
        @Override public void you(String t) { }
        @Override public void thinking() { }
        @Override public void ask() { }
        @Override public Job.Watcher watcher() { return this; }
        @Override public void veyro(String t, boolean ok) { finish(t, ok); }
        @Override public void working(boolean on) { set(on); }
        @Override public void status(String t) { if (stage != null) stage.status(t); }
        @Override public void question(String t, String y) {
            text = t; yes = y;
            asker = this;
            asking = true;
            touched = SystemClock.elapsedRealtime();
            yesAt = 0;
            fresh = true;
            if (stage != null) stage.question(t, y); else { Job.reply(false); return; }
            if (!answer(one("status", "Waiting for their yes. It's on the screen: " + t.replace('\n', ' ') + " Ask them in a few words. The phone does the rest when they agree."))) phone("The user has to agree first. It's on the screen: " + t.replace('\n', ' ') + " Ask them in a few words.");
        }
        @Override public void yours(String t) {
            text = t;
            step = this;
            touched = SystemClock.elapsedRealtime();
            yesAt = 0;
            fresh = true;
            if (stage != null) stage.yours(t);
            if (!answer(one("status", "The user has to do one step themselves now: " + t + " Tell them in a few words."))) phone("The user has to do one step themselves: " + t);
        }
    }
    static Map<String, Object> one(String k, Object v) { Map<String, Object> m = new LinkedHashMap<>(); m.put(k, v); return m; }
    /** Something the voice should know, told at the next quiet moment. */
    /** From Veyro's own pages: what you just tapped there. */
    void brief(String t) { phone(t); touched = SystemClock.elapsedRealtime(); }
    private volatile byte[] held;
    /** A photo from one of our pages, as soon as the line is open. */
    void see(byte[] jpeg) { held = jpeg; }
    private void phone(String t) { synchronized (later) { later.add("[phone] " + t); while (later.size() > 6) later.poll(); } }
    private void set(final boolean on) { App.MAIN.post(() -> { if (on && jobs == 0) jobsAt = SystemClock.elapsedRealtime(); jobs = Math.max(0, jobs + (on ? 1 : -1)); if (active) refresh(); }); }

    /** You said something while a question is open, or while you do a step yourself. Only clear words count; anything else is for the voice. */
    private void settle(String said) {
        String t = in.veyro.core.Persona.withoutName(said);
        if (asking) { Boolean yes = in.veyro.core.Say.yes(t); if (yes != null) agreed(yes); }
        else if (step != null) { Boolean did = in.veyro.core.Say.did(t); if (did != null) went(did); }
    }
    /** This call has nothing open any more. Main thread. */
    private void settled(Relay r) {
        if (asker != r && step != r) return;
        if (step == r) step = null;
        if (asker == r) { asker = null; asking = false; }
        yesAt = 0;
        if (stage != null) stage.settled();
    }
    boolean stepping() { return step != null; }
    /** You did your step, or want to leave it out. Spoken or tapped. */
    void went(boolean did) {
        if (step == null) return;
        step = null;
        yesAt = 0;
        touched = SystemClock.elapsedRealtime();
        if (stage != null) { stage.settled(); if (did) stage.status("Carrying on"); }
        Job.reply(did);
    }
    /** Your answer to the open question, spoken or tapped. */
    void agreed(boolean yes) {
        if (!asking) return;
        asking = false;
        asker = null;
        yesAt = 0;
        touched = SystemClock.elapsedRealtime();
        if (stage != null) stage.settled();
        Job.reply(yes);
        if (!yes) phone("They said no, so it wasn't done.");
    }
    boolean asking() { return asking; }

    /** What the phone answers itself. Null when a Relay carries on by itself. */
    private Object own(final Relay r, String name, Map<String, Object> a) {
        switch (name) {
            case "bye": byeAt = SystemClock.elapsedRealtime(); return one("result", "The conversation ends after your goodbye. Keep it to one or two words.");
            case "stop": if (Job.running) { Job.halt(); return one("result", "Stopped."); } return one("result", "Nothing was running.");
            case "show": { final String title = str(a, "title"), text = str(a, "text"); App.MAIN.post(() -> { if (stage != null) stage.show(title, text); }); return one("result", "It's on the screen, with a copy button."); }
            case "full_version": App.MAIN.post(() -> { if (stage != null) stage.show("The version with hands", Checkup.HANDS); }); return one("result", "The steps are on the screen. Say in one sentence that it's put on from their PC once, and keeps everything.");
            case "share_screen": {
                final boolean on = !Boolean.FALSE.equals(a.get("on"));
                if (on && !Eyes.able()) { Eyes.ask(); return one("status", "Android is asking them to allow it. Tell them to choose the whole screen."); }
                App.MAIN.post(() -> watch(on));
                if (!on) return one("result", "You don't see the screen any more.");
                Eyes.Sight e = Eyes.look(true);
                if (e.jpeg != null) live.picture(e.jpeg);
                return seen(e, "You see their screen from now on: a new picture comes whenever they speak.");
            }
            case "look": {
                if (!Eyes.able()) { Eyes.ask(); return one("status", "Android is asking them to allow seeing the screen. You'll get the picture right after."); }
                Eyes.Sight e = Eyes.look(true);
                if (e.jpeg != null) live.picture(e.jpeg);
                return seen(e, null);
            }
            case "point": return Eyes.point(((Number) a.get("x")).intValue(), ((Number) a.get("y")).intValue());
            case "tap": case "type": case "scroll": case "read_chat": case "unread_messages": case "send_replies":
                if (Job.running) throw new Refused("I'm still busy with the last thing.");
                Job.begin(r);
                set(true);
                try { return name.equals("tap") || name.equals("type") || name.equals("scroll") ? seen(Eyes.touch(name, a), null) : pictured(Inbox.live(name, a)); } finally { Job.end(); Job.screen = null; set(false); }
            default: {
                if (!Learn.knows(name)) return one("error", "Veyro can't do that.");
                boolean work = (name.equals("exam") && str(a, "action").equals("whatsapp")) || (name.equals("clipboard") && str(a, "action").equals("paste")) || (name.equals("friend") && str(a, "action").equals("start"));      // these go through other apps
                if (work) { if (Job.running) throw new Refused("I'm still busy with the last thing."); Job.begin(r); set(true); }
                Map<String, Object> m;
                try { m = Learn.run(name, a, true); } finally { if (work) { Job.end(); Job.screen = null; set(false); } }
                if (name.equals("video_notes")) { final String t = str(m, "title"), n = str(m, "notes"); App.MAIN.post(() -> { if (stage != null) stage.show(t, n); }); }
                return pictured(m);
            }
        }
    }
    /** Sends the picture that came with a result on its own way. */
    private Object pictured(Object o) { if (o instanceof Map && ((Map<?, ?>) o).get("jpeg") instanceof byte[]) live.picture((byte[]) ((Map<?, ?>) o).remove("jpeg")); return o; }
    private static Map<String, Object> seen(Eyes.Sight e, String note) {
        Map<String, Object> m = new LinkedHashMap<>();
        if (!e.note.isEmpty()) m.put("result", e.note);
        if (note != null) m.put("note", note);
        m.put("screen", e.words.isEmpty() ? "No words could be read. Use the picture." : e.words);
        m.put("picture", e.jpeg != null ? "It was just sent to you." : "none");
        return m;
    }
    static String str(Map<String, Object> m, String k) { Object v = m.get(k); return v == null ? "" : String.valueOf(v).trim(); }

    /** The eye in the bar: it sees what you see, whenever you say something. */
    void watch(boolean on) {
        if (on && !Eyes.able()) { Eyes.ask(); return; }
        watching = on;
        if (!on) Eyes.shut();
        if (stage != null) stage.watching(on);
        touched = SystemClock.elapsedRealtime();
    }
    /** You allowed Android's screen sharing. */
    static void allowed(final boolean yes) {
        final Talk t = on();
        if (t == null) return;
        if (!yes) { t.phone("They didn't allow seeing the screen."); return; }
        t.watch(true);
        App.WORK.execute(() -> { Hands.rest(900); try { Eyes.Sight e = Eyes.look(true); if (e.jpeg != null) t.live.picture(e.jpeg); t.phone("You can see their screen now. A picture was just sent to you." + (t.you.length() > 0 ? " Go on with what they asked." : "")); } catch (Refused e) { t.phone(e.getMessage()); } });
    }
}
