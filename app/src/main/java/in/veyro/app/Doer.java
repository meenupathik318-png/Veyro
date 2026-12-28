package in.veyro.app;

import android.Manifest;
import android.app.Activity;
import android.app.ActivityManager;
import android.app.DownloadManager;
import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.hardware.camera2.CameraAccessException;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.media.AudioManager;
import android.net.Uri;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Environment;
import android.os.StatFs;
import android.provider.AlarmClock;
import android.provider.ContactsContract;
import android.provider.Settings;
import android.view.KeyEvent;
import in.veyro.core.Act;
import in.veyro.core.FocusEngine;
import in.veyro.core.Grammar;
import in.veyro.core.LocalStore;
import in.veyro.core.Refused;
import in.veyro.core.Text;
import java.text.DateFormat;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Carries out one act on this phone and says what happened. Throws Refused, with the reason, when it can't. */
final class Doer {
    private Doer() {}
    private static int depth;
    static final String NEEDS = BuildConfig.HANDS ? "I need my hands for that. Switch on \u201cVeyro hands and eyes\u201d on the You page, then ask again." : "I can't tap inside other apps in this version. I can work on websites in my own browser, look at your screen when I'm your assistant app, and get messages ready to send.";

    /** A yes is needed first for things that delete more than one item. */
    static String question(Act a) {
        App app = App.get();
        if (a.is("clear_reminders") && !app.store.reminders().isEmpty()) return "Delete all " + app.store.reminders().size() + " reminders? Say yes to confirm.";
        if (a.is("clear_tasks")) return "Clear your whole task list? Say yes to confirm.";
        if (a.is("remove_schedule") && a.str("which").equals("all")) return "Delete all your focus schedules? Say yes to confirm.";
        return null;
    }

    private static void go(Context c, Intent i) { c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); }
    private static void web(Context c, String url) { go(c, new Intent(Intent.ACTION_VIEW, Uri.parse(url))); }
    private static String cap(String s) { return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1); }
    static String join(List<String> l) { return l.size() < 2 ? String.join("", l) : String.join(", ", l.subList(0, l.size() - 1)) + " and " + l.get(l.size() - 1); }
    static String when(long ms) {
        String t = DateFormat.getTimeInstance(DateFormat.SHORT).format(new Date(ms));
        SimpleDateFormat d = new SimpleDateFormat("yyyyMMdd", Locale.US);
        return d.format(new Date(ms)).equals(d.format(new Date())) ? t : t + " on " + new SimpleDateFormat("EEEE", Locale.getDefault()).format(new Date(ms));
    }
    static void media(Context c, int key) {
        AudioManager m = c.getSystemService(AudioManager.class);
        m.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, key));
        m.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, key));
    }

    static String run(Context c, Act a) {
        App app = App.get();
        FocusEngine f = app.focus;
        LocalStore store = app.store;
        AudioManager sound = c.getSystemService(AudioManager.class);
        int music = AudioManager.STREAM_MUSIC, most = sound.getStreamMaxVolume(music);
        switch (a.tool) {
            case "reply": return a.str("text");
            case "stop": Voice.hush(); return "";
            case "help": return "Ask me anything, or try: message mummy on WhatsApp, saying I'm on my way. Play a song on YouTube. What's on my screen? Reply to this chat. Search weather in Delhi. Start a 25 minute focus. Block Instagram. Remind me at 6 pm to call mom. Remember my locker is 12. Torch on. Set an alarm for 7. Call papa.";

            // ---- apps and web
            case "open_application": case "switch_window": {
                String name = a.str(a.is("open_application") ? "name" : "app"), pkg = app.apps.find(name);
                if (pkg != null && f.isAppBlocked(pkg)) throw new Refused(app.apps.name(pkg) + " is blocked until this focus block ends.");
                if (pkg != null && app.apps.open(c, pkg)) return "Opening " + app.apps.name(pkg) + ".";
                if (Grammar.siteUrl(name) != null) { web(c, Grammar.siteUrl(name)); return "Opening " + cap(name) + "."; }
                throw new Refused("I couldn't find an app called " + name + " on this phone.");
            }
            case "open_website": {
                String site = a.str("site"), pkg = app.apps.find(site);
                if (pkg != null && !site.contains(".")) return run(c, new Act("open_application", "name", site));
                web(c, Grammar.siteUrl(site));
                return "Opening " + cap(site) + ".";
            }
            case "web_search": case "find_website": return search(c, a);
            case "play_youtube": {
                return Skills.play(a.str("query"));
            }
            case "play_on": web(c, "https://open.spotify.com/search/" + Uri.encode(a.str("query"))); return "Here's " + a.str("query") + " on Spotify.";
            case "treatflix_admin": web(c, "https://treatflix.in"); return "Opening Treatflix.";
            case "open_folder":
                if (!a.str("folder").equals("downloads")) throw new Refused("I can only open the downloads folder on the phone for now.");
                go(c, new Intent(DownloadManager.ACTION_VIEW_DOWNLOADS));
                return "Here are your downloads.";
            case "show_desktop": case "minimize_window": go(c, new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)); return "";
            case "phone_key":
                if (!a.str("key").equals("home")) throw new Refused(NEEDS);
                go(c, new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME));
                return "";
            case "close_application": case "close_window":
                throw new Refused(NEEDS);

            // ---- sound, light and the phone itself
            case "set_volume": sound.setStreamVolume(music, Math.round(a.num("level", 50) * most / 100f), 0); return "Volume " + a.num("level", 50) + " percent.";
            case "change_volume": {
                int now = sound.getStreamVolume(music), step = Math.max(1, Math.round(Math.abs(a.num("delta", 10)) * most / 100f));
                int v = Math.max(0, Math.min(most, now + (a.num("delta", 10) < 0 ? -step : step)));
                sound.setStreamVolume(music, v, 0);
                return "Volume " + Math.round(v * 100f / most) + " percent.";
            }
            case "get_volume_level": return "The volume is at " + Math.round(sound.getStreamVolume(music) * 100f / most) + " percent.";
            case "set_mute": sound.adjustStreamVolume(music, Boolean.TRUE.equals(a.args.get("muted")) ? AudioManager.ADJUST_MUTE : AudioManager.ADJUST_UNMUTE, 0); return Boolean.TRUE.equals(a.args.get("muted")) ? "Muted." : "Sound is back on.";
            case "media_control": {
                String w = a.str("action");
                FocusEngine.Status now = f.status();
                if (now.active && Boolean.TRUE.equals(a.args.get("timer")) && !sound.isMusicActive()) {      // just "pause" or "continue": it's about the round that's running
                    if (now.paused) { f.resume(); return "Back on. " + FocusEngine.mins(f.status().left) + " left."; }
                    f.pause();
                    return "Paused. Say continue when you're ready.";
                }
                media(c, w.equals("next") ? KeyEvent.KEYCODE_MEDIA_NEXT : w.equals("previous") ? KeyEvent.KEYCODE_MEDIA_PREVIOUS : KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE);
                return w.equals("next") ? "Next." : w.equals("previous") ? "Previous." : "Okay.";
            }
            case "torch": return torch(c, Boolean.TRUE.equals(a.args.get("on")));
            case "set_brightness": case "change_brightness": {
                if (!Settings.System.canWrite(c)) { go(c, new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:" + c.getPackageName()))); throw new Refused("Allow Veyro to change settings here, then ask again."); }
                int now = Settings.System.getInt(c.getContentResolver(), Settings.System.SCREEN_BRIGHTNESS, 128);
                int v = Math.max(3, Math.min(255, a.is("set_brightness") ? Math.round(a.num("level", 50) * 2.55f) : now + Math.round(a.num("delta", 20) * 2.55f)));
                Settings.System.putInt(c.getContentResolver(), Settings.System.SCREEN_BRIGHTNESS_MODE, 0);
                Settings.System.putInt(c.getContentResolver(), Settings.System.SCREEN_BRIGHTNESS, v);
                return "Brightness " + Math.round(v / 2.55f) + " percent.";
            }
            case "do_not_disturb": {
                NotificationManager n = c.getSystemService(NotificationManager.class);
                if (!n.isNotificationPolicyAccessGranted()) { go(c, new Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)); throw new Refused("Allow Do Not Disturb access for Veyro here, then ask again."); }
                boolean on = Boolean.TRUE.equals(a.args.get("on"));
                n.setInterruptionFilter(on ? NotificationManager.INTERRUPTION_FILTER_PRIORITY : NotificationManager.INTERRUPTION_FILTER_ALL);
                return on ? "Do Not Disturb is on." : "Do Not Disturb is off.";
            }
            case "open_panel": return panel(c, a.str("what"));
            case "tell_time": return "It's " + DateFormat.getTimeInstance(DateFormat.SHORT).format(new Date()) + ".";
            case "tell_date": return "It's " + new SimpleDateFormat("EEEE, d MMMM yyyy", Locale.getDefault()).format(new Date()) + ".";
            case "system_status": return status(c);
            case "set_timer": {
                int s = a.num("seconds", 60);
                go(c, new Intent(AlarmClock.ACTION_SET_TIMER).putExtra(AlarmClock.EXTRA_LENGTH, s).putExtra(AlarmClock.EXTRA_MESSAGE, a.str("label").isEmpty() ? "Veyro" : a.str("label")).putExtra(AlarmClock.EXTRA_SKIP_UI, true));
                return "Timer set for " + ((s >= 60 ? FocusEngine.mins(s / 60 * 60) : "") + (s >= 60 && s % 60 != 0 ? " and " : "") + (s % 60 != 0 ? s % 60 + " seconds" : "")) + ".";
            }
            case "set_alarm": {
                String[] t = a.str("at").split(":");
                go(c, new Intent(AlarmClock.ACTION_SET_ALARM).putExtra(AlarmClock.EXTRA_HOUR, Integer.parseInt(t[0])).putExtra(AlarmClock.EXTRA_MINUTES, Integer.parseInt(t[1])).putExtra(AlarmClock.EXTRA_SKIP_UI, true));
                return "Alarm set for " + pretty(a.str("at")) + ".";
            }

            // ---- people: Veyro fills it in, you press call or send
            case "call": { String[] p = person(c, a.str("who")); go(c, new Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", p[1], null))); return "Here's " + p[0] + ". Press call."; }
            case "send_text": {
                String[] p = person(c, a.str("who"));
                if (!a.str("app").equals("sms") && (app.apps.all().containsKey("com.whatsapp") || app.apps.all().containsKey("com.whatsapp.w4b"))) {
                    String n = international(p[1]);
                    web(c, "https://wa.me/" + n + "?text=" + Uri.encode(a.str("text")));
                } else go(c, new Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", p[1], null)).putExtra("sms_body", a.str("text")));
                return "Your message to " + p[0] + " is ready. Check it and press send.";
            }

            // ---- memory
            case "remember": return "I'll remember: " + store.remember(a.str("fact")) + ".";
            case "recall": {
                List<String> l = store.recall(a.str("about"), 5);
                if (l.isEmpty()) throw new Refused(a.str("about").isEmpty() ? "You haven't asked me to remember anything yet." : "I don't have anything about " + a.str("about") + ".");
                return "You told me: " + String.join(". ", l) + ".";
            }
            case "forget": { List<String> l = store.forget(a.str("about")); if (l.isEmpty()) throw new Refused("I don't have anything about " + a.str("about") + "."); return "Forgotten: " + String.join(". ", l) + "."; }
            case "teach_phrase": store.teach(a.str("phrase"), a.str("meaning")); return "Got it. When you say \u201c" + a.str("phrase") + "\u201d, I'll " + a.str("meaning") + ".";
            case "forget_phrase": if (!store.forgetPhrase(a.str("phrase"))) throw new Refused("I haven't learned that phrase."); return "Forgotten.";
            case "that_was_wrong": return "Sorry. Tell me what you meant, like: no, I meant open Chrome.";
            case "save_routine": store.saveRoutine(a.str("name"), a.str("steps")); return "Saved. Say \u201crun my " + a.str("name") + " routine\u201d.";
            case "list_routines": { List<String> l = store.routines(); return l.isEmpty() ? "You don't have any routines yet." : "Your routines: " + join(l) + "."; }
            case "delete_routine": if (!store.deleteRoutine(a.str("name"))) throw new Refused("I don't have a routine called " + a.str("name") + "."); return "Deleted.";
            case "run_routine": return routine(c, a.str("name"));
            case "remind_me": {
                long due = System.currentTimeMillis() / 1000 + a.num("seconds", 600);
                store.addReminder(a.str("about"), due, a.str("days"));
                Alarms.next(c);
                return "I'll remind you " + (store.repeats(a.str("about").trim()).isEmpty() ? "at " + when(due * 1000) : days(store.repeats(a.str("about").trim())) + " at " + DateFormat.getTimeInstance(DateFormat.SHORT).format(new Date(due * 1000))) + ": " + a.str("about") + ".";
            }
            case "list_reminders": {
                List<String> l = new ArrayList<>();
                for (Object[] r : store.reminders()) l.add(r[1] + " at " + when((Long) r[0] * 1000) + (store.repeats((String) r[1]).isEmpty() ? "" : ", " + days(store.repeats((String) r[1]))));
                return l.isEmpty() ? "You have no reminders." : "Reminders: " + join(l) + ".";
            }
            case "clear_reminders": store.clear("reminders"); Alarms.next(c); return "All reminders are deleted.";

            // ---- focus
            case "start_focus": case "start_pomodoro": case "focus_preset": {
                List<String> tasks = a.str("tasks").isEmpty() ? null : Arrays.asList(a.str("tasks").split("; "));
                String strict = a.args.containsKey("strict") ? a.str("strict") : null;
                if (Boolean.TRUE.equals(a.args.get("keep")) && f.status().active) {         // "block Instagram for an hour" while a round is running: it lasts at least that long
                    int more = a.num("minutes", 25) - (f.status().left + 59) / 60;
                    for (; more > 0; more -= 120) f.extend(Math.min(120, more));
                    return FocusEngine.mins(f.status().left) + " to go.";
                }
                FocusEngine.Status s = a.is("start_focus") ? f.start((Integer) a.args.get("minutes"), strict, tasks) : a.is("focus_preset") ? f.preset(a.str("name"), strict)
                        : f.pomodoro((Integer) a.args.get("work"), (Integer) a.args.get("short"), null, (Integer) a.args.get("cycles"), strict, tasks);
                return started(c, s);
            }
            case "end_focus": if (!f.status().active) { f.setMode(FocusEngine.CREATIVE); return "Focus is off."; } return "Focus ended after " + FocusEngine.mins(f.stop()) + ".";
            case "extend_focus": f.extend(a.num("minutes", 5)); return FocusEngine.mins(f.status().left) + " to go.";
            case "study": case "make_questions": case "doubt": case "homework": case "exam": case "study_youtube": case "video_notes": case "mock_test": case "limits": case "clipboard": case "class_mode": case "friend": return Learn.typed(a);
            case "pause_focus": f.pause(); return "Paused.";
            case "resume_focus": f.resume(); return "Back on. " + FocusEngine.mins(f.status().left) + " left.";
            case "skip_break": f.skipBreak(); return "Back to work.";
            case "focus_status": { FocusEngine.Status s = f.status(); return !s.active ? "No focus session is running." : FocusEngine.mins(s.left) + (s.onBreak() ? " of break left." : " left.") + (s.cycles > 1 ? " Round " + s.cycle + " of " + s.cycles + "." : ""); }
            case "set_focus_strictness": f.setPref("strict", a.str("strict")); return "New sessions will be " + a.str("strict") + ".";
            case "set_mode": f.setMode(a.str("mode")); return a.str("mode").equals(FocusEngine.CREATIVE) ? "Creative mode. Nothing is blocked." : "Productivity mode is on." + blockNote(c);
            case "add_task": return "Added: " + f.addTask(a.str("task")) + ".";
            case "complete_task": {                                                        // a chapter of the exam plan, a task of this round, or both
                String chapter = Learn.chapterDone(a.str("task"));
                try { return "Done: " + f.completeTask(a.str("task"), true) + "."; } catch (in.veyro.core.Refused e) { if (chapter.isEmpty()) throw e; return chapter; }
            }
            case "uncomplete_task": return "Unticked: " + f.completeTask(a.str("task"), false) + ".";
            case "remove_task": return "Removed: " + f.removeTask(a.str("task")) + ".";
            case "clear_tasks": f.clearTasks(); return "Your task list is empty.";
            case "list_tasks": {
                List<String> l = new ArrayList<>();
                for (Map<String, Object> t : f.status().tasks) if (!Boolean.TRUE.equals(t.get("done"))) l.add((String) t.get("text"));
                return l.isEmpty() ? "Nothing left on your list." : "Still to do: " + join(l) + ".";
            }
            case "focus_goal": if (a.args.containsKey("minutes")) { f.setPref("goal_min", (long) a.num("minutes", 120)); return "Your daily goal is " + FocusEngine.mins(a.num("minutes", 120) * 60) + "."; }
                { int d = f.focusedToday() / 60; long g = (Long) f.pref("goal_min"); return d >= g ? "Goal reached: " + FocusEngine.mins(d * 60) + " today." : (d == 0 ? "Nothing yet today" : FocusEngine.mins(d * 60) + " so far") + ". " + FocusEngine.mins((g - d) * 60) + " to go."; }
            case "focus_stats": {
                if (a.str("period").equals("streak")) { int n = f.streak(); return n == 0 ? "No streak yet. One session today starts it." : "Your streak is " + n + (n == 1 ? " day." : " days."); }
                int total = 0;
                for (int m : f.minutesPerDay(a.str("period").equals("week") ? 7 : 1)) total += m;
                return (total == 0 ? "No focus time" : FocusEngine.mins(total * 60) + " of focus") + (a.str("period").equals("week") ? " in the last 7 days." : " today.");
            }
            case "add_schedule": f.addSchedule(a.str("days"), a.str("at"), a.num("minutes", 60), a.str("kind"), a.str("strict")); return "Scheduled: " + schedule(f.schedules().get(f.schedules().size() - 1)) + ".";
            case "list_schedules": { List<String> l = new ArrayList<>(); for (Map<String, Object> s : f.schedules()) l.add(schedule(s)); return l.isEmpty() ? "You have no focus schedules." : "Scheduled: " + join(l) + "."; }
            case "remove_schedule": return unschedule(f, a.str("which"));

            // ---- block list
            case "block": return Learn.block(a.str("name")) + blockNote(c);
            case "unblock": {
                String kind = in.veyro.core.Kinds.of(a.str("name"));
                if (!kind.isEmpty()) { int n = 0; for (String p : Learn.app(kind)) if (f.blockedApps().contains(p)) { f.unblockApp(p); n++; } if (kind.equals(in.veyro.core.Kinds.ALL)) for (String p : f.blockedApps()) { f.unblockApp(p); n++; } if (n == 0) throw new Refused("None of those are on your list."); return cap(kind) + " can stay open again."; }
                String pkg = app.apps.find(a.str("name")), site = Grammar.siteUrl(a.str("name")), host = site == null ? "" : site.replaceAll("^https?://(?:www\\.)?", "").replaceAll("/.*", "");
                boolean had = f.blockedSites().contains(host);
                if (had) f.unblockSite(host);
                if (had && (pkg == null || !f.blockedApps().contains(pkg))) return cap(a.str("name")) + " is off your website list.";
                if (pkg == null || !f.blockedApps().contains(pkg)) throw new Refused(cap(a.str("name")) + " isn't on your block list."); f.unblockApp(pkg); return app.apps.name(pkg) + " is off your block list."; }
            case "show_block_list": { List<String> l = new ArrayList<>(); for (String p : f.blockedApps()) l.add(app.apps.name(p)); return l.isEmpty() ? "Your block list is empty." : "Blocked during focus: " + join(l) + "."; }

            // ---- not on the phone yet: say so plainly
            case "do_on_phone": case "watch_shorts": case "reply_chat": case "unread_messages": case "answer_unread": throw new Refused(NEEDS);
            case "on_pc": case "summarise_video": case "ask_video": case "find_in_video": throw new Refused("That can't be a step in a routine yet. Say it by itself.");
            case "take_screenshot": throw new Refused(NEEDS);
            case "lock_pc": case "sleep_pc": throw new Refused(NEEDS);
            case "shutdown_pc": case "restart_pc": throw new Refused("Android doesn't let apps turn the phone off. Hold the power button.");
            case "describe_screen": case "read_screen": case "read_aloud": case "explain_error": case "summarise_page": throw new Refused("Looking at the screen can't be a step in a routine. Say it by itself.");
            case "click_on": case "browser_click": case "type_into": case "type_text": case "scroll": throw new Refused(NEEDS);
            case "read_notifications": throw new Refused("I can't read notifications in this version.");
            default: throw new Refused("That works on the PC, but not on the phone yet.");
        }
    }

    // ---------------------------------------------------------------- helpers
    private static String search(Context c, Act a) {
        String q = Uri.encode(a.str("query")), url;
        switch (a.str("engine")) {
            case "youtube": return run(c, new Act("play_youtube", "query", a.str("query")));
            case "maps": go(c, new Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + q))); return "Looking for " + a.str("query") + " on the map.";
            case "bing": url = "https://www.bing.com/search?q="; break;
            case "duckduckgo": url = "https://duckduckgo.com/?q="; break;
            case "brave": url = "https://search.brave.com/search?q="; break;
            case "wikipedia": url = "https://en.wikipedia.org/w/index.php?search="; break;
            case "amazon": url = "https://www.amazon.in/s?k="; break;
            case "flipkart": url = "https://www.flipkart.com/search?q="; break;
            case "github": url = "https://github.com/search?q="; break;
            case "reddit": url = "https://www.reddit.com/search/?q="; break;
            case "images": url = "https://www.google.com/search?udm=2&q="; break;
            default: url = "https://www.google.com/search?q=";
        }
        web(c, url + q);
        return a.args.containsKey("why") ? "I can't answer that by myself yet, so I searched for it." : "Searching for " + a.str("query") + ".";
    }

    static String started(Context c, FocusEngine.Status s) {
        String t = s.cycles > 1 ? s.cycles + " rounds of " + FocusEngine.mins(s.total) : FocusEngine.mins(s.total), closed = Learn.closed();
        String say = (s.strict.equals(FocusEngine.HARD) ? "Hard focus" : "Focus") + " started: " + t + ".";
        if (closed.isEmpty() && App.get().focus.blockedSites().isEmpty()) { Brain.wantsApps(); return say + " What should I close? For example: Instagram and games."; }
        return say + (closed.isEmpty() ? "" : " Closed: " + closed + ".") + blockNote(c);
    }
    /** Opens the page for the switch that's still missing, and says what to do there. */
    static String blockNote(Context c) {
        if (App.get().focus.blockedApps().isEmpty()) return "";
        String n = Permit.open(c);
        return n.isEmpty() ? "" : " " + n;
    }

    private static String torch(Context c, boolean on) {
        CameraManager m = c.getSystemService(CameraManager.class);
        try {
            for (String id : m.getCameraIdList()) if (Boolean.TRUE.equals(m.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE))) { m.setTorchMode(id, on); return on ? "Torch on." : "Torch off."; }
        } catch (CameraAccessException | IllegalArgumentException e) { throw new Refused("The camera is in use, so I can't switch the torch."); }
        throw new Refused("This phone has no torch.");
    }

    private static String panel(Context c, String what) {
        String i;
        switch (what) {
            case "wifi": case "wi fi": i = Build.VERSION.SDK_INT >= 29 ? Settings.Panel.ACTION_WIFI : Settings.ACTION_WIFI_SETTINGS; break;
            case "mobile data": i = Build.VERSION.SDK_INT >= 29 ? Settings.Panel.ACTION_INTERNET_CONNECTIVITY : Settings.ACTION_DATA_ROAMING_SETTINGS; break;
            case "bluetooth": i = Settings.ACTION_BLUETOOTH_SETTINGS; break;
            case "location": i = Settings.ACTION_LOCATION_SOURCE_SETTINGS; break;
            case "airplane mode": i = Settings.ACTION_AIRPLANE_MODE_SETTINGS; break;
            case "restricted": Permit.info(c); return "This is Veyro's page in the settings. " + Permit.HOW + " Then come back, and I'll open the switch again.";
            default: i = Settings.ACTION_WIRELESS_SETTINGS;
        }
        go(c, new Intent(i));
        return "Android wants you to switch that yourself. Here it is.";
    }

    private static String status(Context c) {
        Intent b = c.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        int level = b == null ? 0 : b.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) * 100 / Math.max(1, b.getIntExtra(BatteryManager.EXTRA_SCALE, 100));
        boolean charging = b != null && b.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0;
        ActivityManager.MemoryInfo m = new ActivityManager.MemoryInfo();
        c.getSystemService(ActivityManager.class).getMemoryInfo(m);
        StatFs s = new StatFs(Environment.getDataDirectory().getPath());
        return "It's " + DateFormat.getTimeInstance(DateFormat.SHORT).format(new Date()) + ", " + new SimpleDateFormat("EEEE d MMMM yyyy", Locale.ENGLISH).format(new Date()) + ". " + String.format(Locale.US, "Battery %d percent%s. %.1f of %.1f GB memory free. %.0f GB storage free.", level, charging ? " and charging" : "", m.availMem / 1e9, m.totalMem / 1e9, s.getAvailableBytes() / 1e9);
    }

    static String pretty(String hhmm) {
        java.util.Calendar x = java.util.Calendar.getInstance();
        x.set(java.util.Calendar.HOUR_OF_DAY, Integer.parseInt(hhmm.substring(0, 2)));
        x.set(java.util.Calendar.MINUTE, Integer.parseInt(hhmm.substring(3)));
        return DateFormat.getTimeInstance(DateFormat.SHORT).format(x.getTime());
    }
    /** "0,1,2,3,4" as "on weekdays". */
    static String days(String d) {
        String[] names = {"Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday"};
        String[] all = d.split(",");
        if (all.length == 7) return "every day";
        if (d.equals("0,1,2,3,4")) return "on weekdays";
        List<String> l = new ArrayList<>();
        for (String x : all) l.add(names[Integer.parseInt(x)]);
        return "every " + join(l);
    }
    static String schedule(Map<String, Object> s) {
        String[] names = {"Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun"};
        List<String> d = new ArrayList<>();
        List<?> days = (List<?>) s.get("days");
        for (Object o : days) d.add(names[((Number) o).intValue()]);
        String when = days.size() == 7 ? "every day" : days.toString().equals("[0, 1, 2, 3, 4]") ? "weekdays" : join(d);
        return FocusEngine.mins(((Number) s.get("minutes")).longValue() * 60) + " at " + pretty((String) s.get("at")) + ", " + when + (FocusEngine.HARD.equals(s.get("strict")) ? ", hard" : "");
    }
    private static String unschedule(FocusEngine f, String which) {
        if (f.schedules().isEmpty()) throw new Refused("You have no focus schedules.");
        if (which.equals("all")) { f.removeSchedule("all"); return "All schedules are deleted."; }
        Map<String, Object> hit = f.schedules().size() == 1 ? f.schedules().get(0) : null;
        for (Map<String, Object> s : f.schedules()) if (schedule(s).toLowerCase().contains(which.toLowerCase())) hit = s;
        if (hit == null) throw new Refused("Which one? Say its time, or open Focus to pick it.");
        String t = schedule(hit);
        f.removeSchedule((String) hit.get("id"));
        return "Deleted: " + t + ".";
    }

    private static String routine(Context c, String name) {
        String steps = App.get().store.routine(name);
        if (steps == null) throw new Refused("I don't have a routine called " + name + ".");
        if (depth > 0) throw new Refused("A routine can't start another routine.");
        depth++;
        try {
            List<Act> acts = App.get().mind.read(steps);
            if (acts.isEmpty()) throw new Refused("I couldn't follow the steps of " + name + ".");
            StringBuilder b = new StringBuilder();
            for (Act x : acts) { if (question(x) != null) throw new Refused("That routine deletes things, so say that step yourself."); b.append(b.length() > 0 ? " " : "").append(run(c, x)); }
            return b.toString();
        } finally { depth--; }
    }

    /** {name, number} from your contacts, or a number you said. */
    private static String[] person(Context c, String who) {
        String digits = who.replaceAll("[^0-9+]", "");
        if (digits.length() >= 3 && who.matches("[0-9+ \\-]+")) return new String[]{who, digits};
        if (c.checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            if (c instanceof Activity) ((Activity) c).requestPermissions(new String[]{Manifest.permission.READ_CONTACTS}, 7);
            throw new Refused("I need your contacts to find " + who + ". Allow it" + (c instanceof Activity ? "" : " in Veyro's settings") + ", then ask again.");
        }
        String[] p = contact(who);
        if (p == null) throw new Refused("I couldn't find " + who + " in your contacts.");
        return p;
    }
    /** {name, number} of the contact that sounds like this, null if there's none or contacts aren't allowed. */
    static String[] contact(String who) {
        String digits = who.replaceAll("[^0-9+]", "");
        if (digits.length() >= 7 && who.matches("[0-9+ \\-]+")) return new String[]{who, digits};
        App a = App.get();
        if (a.checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) return null;
        java.util.Map<String, String> all = new java.util.LinkedHashMap<>();
        try (Cursor r = a.getContentResolver().query(ContactsContract.CommonDataKinds.Phone.CONTENT_URI, new String[]{ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER}, null, null,
                ContactsContract.CommonDataKinds.Phone.IS_SUPER_PRIMARY + " DESC, " + ContactsContract.CommonDataKinds.Phone.TYPE + "=2 DESC")) {
            while (r != null && r.moveToNext()) if (r.getString(0) != null && r.getString(1) != null && !all.containsKey(r.getString(0))) all.put(r.getString(0), r.getString(1));
        }
        List<String> names = in.veyro.core.Names.find(who, new ArrayList<>(all.keySet()));
        if (names.isEmpty()) return null;
        if (names.size() > 1) for (String n : names) if (n.equalsIgnoreCase(who)) return new String[]{n, all.get(n)};
        if (names.size() > 1) throw new Refused("I found " + join(names.subList(0, Math.min(4, names.size()))) + ". Tell me the full name.");
        return new String[]{names.get(0), all.get(names.get(0))};
    }
    static String international(String number) {
        String n = number.replaceAll("[^0-9+]", "").replaceAll("^00", "+").replaceAll("^0+", "");
        return n.startsWith("+") ? n.substring(1) : n.length() == 10 ? "91" + n : n;
    }
}
