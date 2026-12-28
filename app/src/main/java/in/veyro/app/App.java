package in.veyro.app;

import android.app.Application;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import in.veyro.core.FocusEngine;
import in.veyro.core.LocalStore;
import in.veyro.core.Understander;
import java.io.File;
import java.util.ArrayList;
import java.util.List;

/** The one copy of memory, focus and settings that every screen shares. */
public final class App extends Application {
    interface OnChange { void changed(); }
    private static App me;
    static final Handler MAIN = new Handler(Looper.getMainLooper());
    LocalStore store;
    FocusEngine focus;
    Understander mind;
    SharedPreferences prefs;
    Apps apps;
    Keys keys;
    in.veyro.core.Cloud cloud;
    in.veyro.core.Persona persona;
    PcLink pc;
    in.veyro.core.Study study;
    in.veyro.core.Limits limits;
    in.veyro.core.Room room;
    /** Everything that waits for a network, so the screen never does. */
    static final java.util.concurrent.ExecutorService WORK = java.util.concurrent.Executors.newCachedThreadPool();
    private final List<OnChange> watchers = new ArrayList<>();

    static App get() { return me; }
    /** One of our own pages. */
    static void open(Context c, String page) { try { c.startActivity(new android.content.Intent(c, MainActivity.class).putExtra("page", page).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)); } catch (RuntimeException e) { android.util.Log.w("Veyro", "Couldn't open " + page, e); } }

    @Override public void onCreate() {
        super.onCreate();
        me = this;
        Ui.fonts(this);
        Understander.Clock clock = new Understander.Clock() { @Override public long now() { return System.currentTimeMillis(); } };
        File dir = getFilesDir();
        store = new LocalStore(new File(dir, "memory.json"), clock);
        focus = new FocusEngine(new File(dir, "focus.json"), clock);
        mind = new Understander(store, clock);
        prefs = getSharedPreferences("settings", Context.MODE_PRIVATE);
        apps = new Apps(this);
        keys = new Keys(prefs);
        cloud = new in.veyro.core.Cloud(new in.veyro.core.Cloud.Keys() { @Override public String key(String provider) { return keys.get(provider); } });
        persona = new in.veyro.core.Persona(cloud);
        pc = new PcLink(this);
        study = new in.veyro.core.Study(new File(dir, "study.json"), clock);
        study.changed = this::tell;
        limits = new in.veyro.core.Limits(new File(dir, "limits.json"), clock);
        room = new in.veyro.core.Room(new File(dir, "friends.json"), clock);
        focus.studied = seconds -> { int e = limits.studied(seconds); if (e >= 60) MAIN.post(() -> Alarms.earned(App.this, e)); };
        store.changed = new Runnable() { @Override public void run() { tell(); pc.soon(false); } };
        focus.listen(new FocusEngine.Listener() { @Override public void onFocus(String event) { Alarms.onFocus(App.this, event); tell(); pc.soon(false); } });
        focus.tick();
    }

    private static boolean warmed;
    /** Gets the sentence rules ready in the background, so the first thing you say isn't the slow one. Only once Veyro is really used: waiting costs nothing. */
    static void warm() {
        if (warmed) return;
        warmed = true;
        Thread t = new Thread(() -> {
            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND);
            try { new Understander(null, System::currentTimeMillis).read("so what about that then"); } catch (RuntimeException ignored) { }
        }, "warm");
        t.start();
    }

    void watch(OnChange w) { if (!watchers.contains(w)) watchers.add(w); }
    void unwatch(OnChange w) { watchers.remove(w); }
    void tell() {
        MAIN.post(new Runnable() { @Override public void run() { for (OnChange w : new ArrayList<>(watchers)) w.changed(); } });
    }

    String language() { return prefs.getString("language", "mix"); }
    boolean speaks() { return prefs.getBoolean("speak", true); }
    boolean handsFree() { return prefs.getBoolean("hands_free", true); }
    /** Stays on the screen as an orb, like an assistant. */
    boolean ready() { return prefs.getBoolean("ready", prefs.getBoolean("bubble", false)); }
    /** Before Android 10 only one app at a time gets the microphone, so there it would spoil your voice messages: off unless you want it. */
    boolean wakes() { return prefs.getBoolean("wake", android.os.Build.VERSION.SDK_INT >= 29); }
    /** After the wake word the AI hears the request itself: nothing is lost between the name and the first word, and mixed Hindi and English come through. */
    boolean hearsItself() { return prefs.getBoolean("ai_ears", true) && cloud.configured(); }
    /** What to call you: from "my name is ...", or typed in Settings. */
    String name() {
        String n = prefs.getString("name", "");
        if (n.isEmpty()) for (String f : store.facts()) if (f.toLowerCase().matches("my name is \\S+.{0,30}")) { n = f.substring(11).trim(); break; }
        return n.isEmpty() ? n : Character.toUpperCase(n.charAt(0)) + n.substring(1);
    }
    /** The YouTube video you shared last. */
    String video() { return prefs.getString("video", ""); }
    boolean calm() { return prefs.getBoolean("calm", false); }
}
