package in.veyro.app;

import android.app.Activity;
import android.content.Context;
import in.veyro.core.Act;
import in.veyro.core.Persona;
import in.veyro.core.Refused;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** One sentence from words to result. Clear short commands run at once, offline; everything else goes to the AI, which answers or plans the steps. Main thread only. */
final class Brain {
    interface Screen { void you(String text); void thinking(); void veyro(String text, boolean ok); void ask(); void working(boolean on); Job.Watcher watcher(); }
    private static final Pattern YES = Pattern.compile("(?i)(?:yes|yeah|yep|sure|done|next|ho ?gaya|kar ?diya|bhej ?diya|हो ?गया|भेज ?दिया|कर ?दिया|डन|confirm|do it|go ahead|ok|okay|send(?: it)?|haan|haa|ha|han|yes please|bhej ?(?:do|de)|kar ?(?:do|de)|हाँ|हां|भेज ?दो|भेजो|कर ?दो|ओके|यस|सेंड)(?: (?:send|bhej do|please|do it|भेज दो))?[.! ]*"),
            NO = Pattern.compile("(?i)(?:no|nope|cancel|don'?t(?: send)?|stop|never ?mind|nahi+n?|mat (?:bhejo|karo)|rehne do|नहीं|मत भेजो|रहने दो|नो|कैंसिल)[.! ]*"), STOP = Pattern.compile("(?i)(?:veyro |vero )?(?:stop|ruko|ruk ja(?:o)?|bas(?: karo)?|cancel|band karo|रुको|रुक जाओ|बस|बस करो|स्टॉप)[.! ]*"),
            QUESTION = Pattern.compile("(?i)^(?:what|who|whose|when|where|why|how|which|is|are|was|were|can|could|does|do|did|should|would|will|tell me|explain|define|calculate|convert)\\b.*"),
            VIDEO = Pattern.compile("(?:youtu\\.be/|youtube\\.com/(?:watch\\?(?:\\S*&)?v=|shorts/|live/|embed/))([A-Za-z0-9_-]{11})");
    /** Commands whose own words may be long, so length says nothing about them. */
    private static final List<String> WORDY = java.util.Arrays.asList("start_focus|start_pomodoro|add_schedule|remind_me|remember|teach_phrase|save_routine|add_task|send_text|recall|forget|on_pc|set_alarm|reply|study|doubt|homework|exam|limits|class_mode|mock_test|study_youtube|clipboard".split("\\|"));
    private static List<Act> pending;
    private static long until;
    private static int turn;

    private static long apps;
    /** It just asked which apps to close, so a bare list of names is the answer. */
    static void wantsApps() { apps = System.currentTimeMillis() + 60_000; }
    private static volatile Act exam;
    private static volatile long chapters;
    /** It just asked for the chapters of an exam, so a list of them is the answer. */
    static void wantsChapters(String subject, String date) { exam = new Act("exam", "action", "add", "subject", subject, "date", date); chapters = System.currentTimeMillis() + 120_000; }
    private static final Pattern NOT_NOW = Pattern.compile("(?i)(?:i don'?t know|not sure|skip|later|none|nothing|baad (?:me|mein)|pata nahi|abhi nahi)\\b.*");
    /** "Instagram and games", "everything except WhatsApp", "just YouTube", "nothing": null when it was about something else. */
    private static List<Act> toClose(String t) {
        List<Act> l = in.veyro.core.Understander.toClose(t);
        if (l == null || l.isEmpty()) return l;
        int known = 0, all = 0;
        for (Act x : l) if (x.is("block")) { all++; if (!in.veyro.core.Kinds.of(x.str("name")).isEmpty() || App.get().apps.find(x.str("name")) != null) known++; }
        return known > 0 && known * 2 >= all ? l : null;
    }
    static Boolean yesNo(String t) { t = t.trim(); return YES.matcher(t).matches() ? Boolean.TRUE : NO.matcher(t).matches() ? Boolean.FALSE : null; }
    static boolean isStop(String t) { return STOP.matcher(t.trim()).matches(); }

    static void handle(Context from, String said, Screen screen) { handle(from, said, null, screen); }

    /** A request as a recording: the AI hears it itself. If that fails, the words come from a transcription. */
    static void hear(final Context from, final byte[] wav, final Sheet screen) {
        final App a = App.get();
        final boolean busy = screen.working();
        final int mine = busy ? turn : ++turn;
        if (!busy) screen.thinking();
        a.apps.all();
        final String context = context();
        App.WORK.execute(new Runnable() { @Override public void run() {
            Persona.Reply r = null; String words = null, why = "";
            if (a.cloud.has("gemini")) try { r = a.persona.hear(android.util.Base64.encodeToString(wav, android.util.Base64.NO_WRAP), context); } catch (Refused e) { why = e.getMessage(); }
            if (r == null && a.cloud.has("groq")) try { words = a.cloud.transcribe(wav); } catch (Refused e) { if (why.isEmpty()) why = e.getMessage(); }
            final Persona.Reply got = r; final String reason = why, text = r != null ? r.heard : words == null ? null : in.veyro.core.Persona.withoutName(words);
            App.MAIN.post(new Runnable() { @Override public void run() {
                if (mine != turn) return;
                if (busy) { if (text != null && isStop(text)) Job.halt(); return; }        // while working it only listens for "stop"
                if (text == null) screen.veyro(reason, false); else if (got != null && !text.isEmpty() && got.acts.isEmpty() && got.say.isEmpty()) screen.nothing();      // people talking, not to Veyro
                else if (text.isEmpty()) { if (got != null && got.onlyName) screen.afterName(); else screen.nothing(); } else handle(from, text, got, screen);
            } });
        } });
    }

    private static void handle(final Context from, String said, final Persona.Reply known, final Screen screen) {
        final String text = Skills.shop(said.trim());
        if (text.isEmpty()) return;
        final int mine = ++turn;                                                          // an answer to an older question never lands on a newer one
        screen.you(text);
        final App a = App.get();
        a.apps.all();                                                                     // so app names are known, and misspellings fixable
        if (pending != null && System.currentTimeMillis() < until) {
            List<Act> p = pending;
            Boolean yes = yesNo(text);
            if (yes != null) { pending = null; if (yes) run(from, text, p, "", true, screen); else end(text, "Okay, cancelled.", true, screen); return; }
        }
        pending = null;
        if (System.currentTimeMillis() < apps) {
            List<Act> close = toClose(text);
            if (close != null) { apps = 0; if (close.isEmpty()) end(text, "Okay, everything stays open.", true, screen); else run(from, text, close, "", true, screen); return; }
        }
        apps = 0;
        List<Act> read;
        try { read = a.mind.read(text); } catch (Refused e) { end(text, e.getMessage(), false, screen); return; }
        if (a.cloud.configured() && Learn.chatting() && !(read.size() == 1 && read.get(0).is("stop", "study", "start_focus", "end_focus", "pause_focus", "resume_focus", "focus_status", "set_volume", "change_volume", "set_mute", "media_control"))) read = new ArrayList<>();
        final List<Act> acts = read;
        final Act open = System.currentTimeMillis() < chapters ? exam : null;
        chapters = 0;
        if (open != null && acts.isEmpty() && text.length() < 400 && yesNo(text) == null && !text.endsWith("?") && !QUESTION.matcher(text).matches() && !NOT_NOW.matcher(text).matches()) { run(from, text, Collections.singletonList(open.with("chapters", text)), "", true, screen); return; }
        boolean chat = acts.isEmpty() || (acts.size() == 1 && acts.get(0).is("reply") && !acts.get(0).str("text").startsWith("Okay, I won"));
        if (!chat && (a.mind.sure || !a.cloud.configured() || !unsure(text, acts))) { run(from, text, acts, "", false, screen); return; }
        if (!a.cloud.configured()) {
            if (!acts.isEmpty()) run(from, text, acts, "", false, screen);
            else if (QUESTION.matcher(text).matches()) run(from, text, Collections.singletonList(new Act("web_search", "query", text, "why", "answer")), "", true, screen);
            else end(text, "I need my AI brain for that. It's free: open the You page and add your key.", false, screen);
            return;
        }
        if (known != null) { answer(from, text, acts, known, screen); return; }             // it already thought about it while listening
        screen.thinking();
        final String context = context();
        App.WORK.execute(new Runnable() { @Override public void run() {
            Persona.Reply r = null; String why = "";
            try { r = a.persona.think(text, context); } catch (Refused e) { why = e.getMessage(); }
            final Persona.Reply got = r; final String reason = why;
            App.MAIN.post(new Runnable() { @Override public void run() {
                if (mine != turn) return;
                if (got == null) { if (acts.isEmpty()) end(text, reason, false, screen); else Brain.run(from, text, acts, "", false, screen); return; }
                answer(from, text, acts, got, screen);
            } });
        } });
    }
    private static void answer(Context from, String text, List<Act> acts, Persona.Reply got, Screen screen) {
        Voice.as(got.say, got.speak);
        if (got.acts.isEmpty()) { boolean asks = got.say.trim().endsWith("?"); if (asks) screen.ask(); end(text, got.say.isEmpty() ? "I'm not sure what to say to that. Try again?" : got.say, true, screen); return; }
        App.get().mind.replaceLast(got.acts);
        run(from, text, got.acts, got.say, false, screen);
    }

    /** The quick reading may have caught only a piece of a longer or stranger request. */
    static boolean unsure(String text, List<Act> acts) {
        boolean wordy = false;
        for (Act x : acts) {
            if (WORDY.contains(x.tool)) wordy = true;
            if (x.is("open_application", "switch_window", "close_application") && App.get().apps.find(x.str(x.is("switch_window") ? "app" : "name")) == null && in.veyro.core.Grammar.siteUrl(x.str("name")) == null) return true;
            if (x.is("web_search", "play_youtube") && x.str("query").split("\\s+").length > 9) return true;
            if (x.is("reply")) return true;
            for (String k : new String[]{"who", "name", "target"}) if (x.str(k).split("\\s+").length > 4) return true;      // nobody's name is that long
        }
        return !wordy && text.split("\\s+").length > 9;
    }

    /** Steps the live voice asked for. Main thread. */
    static void live(List<Act> acts, String text, Screen relay) { App.get().apps.all(); run(App.get(), text, acts, "", false, relay); }

    /** What the AI may know right now. Remembered facts only go along if you switched that on. */
    static String context() { return context(false); }
    /** live: for the voice, whose functions have other names and bring their own explanation. */
    static String context(boolean live) {
        App a = App.get();
        in.veyro.core.FocusEngine.Status s = a.focus.status();
        StringBuilder b = new StringBuilder(new java.text.SimpleDateFormat("EEEE d MMMM yyyy, h:mm a", java.util.Locale.ENGLISH).format(new java.util.Date()));
        if (s.active) b.append("\nFocus session: ").append(s.left / 60).append(" min left, ").append(s.onBreak() ? "on a break" : "working").append(", ").append(s.strict).append(" mode").append(s.task.isEmpty() ? "" : ", task: " + s.task);
        if (!VeyroAccess.front.isEmpty()) b.append("\nApp on the screen: ").append(a.apps.name(VeyroAccess.front));
        if (!live) b.append(Hands.ready() ? "\nYour hands and eyes are on: you can work inside other apps." : "\nYou can't tap inside other apps. do_on_phone and watch_shorts work on websites in your own browser, so use do_on_phone for anything a website can do. send_text opens the chat with the message typed, and the user presses send. reply_chat reads the chat that's open on the screen." + (VeyroAccess.declared(a) ? " The user can switch your hands on in Settings." : "") + (Assistant.on() ? "" : " To see the screen without a popup, you have to be the phone's assistant app, chosen in Settings."));
        if (Web.on() && live) b.append("\nYour own browser is open, with ").append(Web.host()).append(" on it."); else if (Web.on()) b.append("\nYour own browser is open. click_on, type_text, scroll and describe_screen work on its page.");
        b.append(Learn.context());
        b.append("\nTheir own online shop is Treatflix, at treatflix.in. Speech recognition may write it as Tweetflix.");
        if (a.video().length() > 0) b.append("\nThe user shared a YouTube video with you.");
        if (a.pc.pc() != null) b.append("\nTheir PC is paired.");
        if (!a.name().isEmpty()) b.append("\nTheir name: ").append(a.name());
        if (a.prefs.getBoolean("ai_memory", false)) { List<String> f = a.store.facts(); if (!f.isEmpty()) b.append("\nThings they asked you to remember: ").append(String.join("; ", f.subList(0, Math.min(25, f.size())))); }
        return b.toString();
    }

    private static boolean looks(Act x) { return x.is("describe_screen", "explain_error", "summarise_page", "read_aloud", "read_screen"); }
    private static boolean hands(Act x) { return x.is("unread_messages", "answer_unread", "do_on_phone", "reply_chat", "watch_shorts", "click_on", "browser_click", "type_text", "type_into", "scroll", "close_application", "close_window", "take_screenshot")
            || (x.is("lock_pc", "find_website") && Hands.ready()) || (x.is("send_text") && !x.str("app").equals("sms")) || x.is("play_youtube") || (x.is("phone_key") && Hands.ready()) || (x.is("phone_key") && Web.on()); }
    /** The screen can be looked at without Android's popup. */
    private static boolean sees() { return Hands.able() || (Assistant.on() && (Overlay.allowed(App.get()) || !MainActivity.visible)); }
    private static boolean slow(Act x) { return Learn.slow(x) || x.is("on_pc", "summarise_video", "ask_video", "find_in_video") || hands(x) || (looks(x) && sees()); }

    /** The PC's words for things that are different on a phone, and routines written out, so their steps can use the hands too. */
    private static List<Act> plain(List<Act> acts, int depth) {
        App a = App.get();
        List<Act> out = new ArrayList<>();
        for (Act x : acts) {
            if (x.is("close_tabs") && a.apps.find(x.str("match")) != null) x = new Act("close_application", "name", x.str("match"));
            if (x.is("close_application") && !Hands.ready() && a.focus.status().active && a.apps.find(x.str("name")) != null) x = new Act("block", "name", x.str("name"));      // "Instagram band karo" while studying
            if (x.is("close_application")) out.add(x);
            else if (x.is("press_shortcut") && (x.str("shortcut").equals("copy") || x.str("shortcut").equals("paste"))) out.add(new Act("clipboard", "action", x.str("shortcut")));
            else if (x.is("run_routine") && depth < 2 && a.store.routine(x.str("name")) != null) {
                List<Act> steps;
                try { steps = new in.veyro.core.Understander(a.store, new in.veyro.core.Understander.Clock() { @Override public long now() { return System.currentTimeMillis(); } }).read(a.store.routine(x.str("name"))); } catch (Refused e) { steps = new ArrayList<>(); }
                boolean uses = false;
                for (Act s : steps) uses |= slow(s) || s.is("close_tabs", "run_routine");
                if (uses) out.addAll(plain(steps, depth + 1)); else out.add(x);
            } else if (x.is("block") && !out.isEmpty() && out.get(out.size() - 1).is("block")) out.set(out.size() - 1, new Act("block", "name", out.get(out.size() - 1).str("name") + ", " + x.str("name")));      // one answer for all of them
            else out.add(x);
        }
        return out;
    }

    private static void run(final Context from, final String text, final List<Act> asked, final String say, final boolean sure, final Screen screen) {
        final List<Act> acts = plain(asked, 0);
        if (acts.size() > 1 && !Hands.ready() && !Overlay.allowed(App.get()))              // WhatsApp would cover us and end the work, so it comes last
            for (int i = 0, n = acts.size(); i < n; i++) if (acts.get(i).is("send_text")) { acts.add(acts.remove(i)); break; }
        for (Act x : acts) {
            String ask = sure ? null : Doer.question(x);
            if (ask != null) { pending = acts; until = System.currentTimeMillis() + 30_000; screen.veyro(ask, true); screen.ask(); return; }
        }
        boolean out = false, wait = false;
        for (Act x : acts) { wait |= slow(x); out |= hands(x) || (looks(x) && sees()); }
        if (out && !(screen instanceof Sheet) && !Talk.busy() && Overlay.allowed(from)) {                 // leaving our own app: carry on in the floating panel
            Companion.open(from, new Runnable() { @Override public void run() { Sheet s = Companion.sheet(); if (s == null) return; s.you(text); if (from instanceof Activity) ((Activity) from).moveTaskToBack(true); work(from, text, acts, say, s); } });
            return;
        }
        if (wait) work(from, text, acts, say, screen); else quick(from, text, acts, say, screen);
    }

    /** Steps that are done in an instant. */
    private static void quick(Context from, String text, List<Act> acts, String say, Screen screen) {
        List<String> said = new ArrayList<>();
        for (Act x : acts) {
            if (looks(x)) {                                                               // without hands, Android asks each time
                if (!App.get().cloud.has("gemini")) { said.add("Looking at the screen needs the free Gemini key. Add it on the You page."); finish(text, acts, "", said, false, screen); return; }
                LookActivity.start(from, question(x, text));
                return;
            }
            try { String r = Doer.run(from, x); if (!r.isEmpty()) said.add(r); }
            catch (RuntimeException e) { said.add(why(e)); finish(text, acts, "", said, false, screen); return; }
        }
        finish(text, acts, say, said, true, screen);
    }
    private static String why(RuntimeException e) {
        if (e instanceof Refused) return e.getMessage();
        if (e instanceof android.content.ActivityNotFoundException) return "There's no app on this phone for that.";
        if (e instanceof SecurityException) return "Android didn't allow that.";
        android.util.Log.w("Veyro", "Step failed", e);
        return "Something went wrong with that step.";
    }
    private static String question(Act x, String text) {
        return x.is("describe_screen") && !x.str("question").isEmpty() ? x.str("question") : x.is("explain_error") ? "What does this error mean and how do I fix it?" : x.is("summarise_page") ? "Summarise what's on this screen." : x.is("read_aloud") ? "Read out the main text on this screen." : text;
    }

    /** Steps that take a while, one after another on a worker. If one fails the rest still happen, and you're told which. */
    private static void work(final Context from, final String text, final List<Act> acts, final String say, final Screen screen) {
        if (Job.running) { screen.veyro("I'm still busy with the last thing. Say stop, or wait a moment.", false); return; }
        boolean h = false;
        for (Act x : acts) h |= hands(x);
        final boolean busy = h;
        Job.begin(screen);
        if (busy) screen.working(true); else screen.thinking();
        App.WORK.execute(new Runnable() { @Override public void run() {
            final List<String> said = new ArrayList<>();
            boolean ok = true, any = false;
            try {
                for (int i = 0; i < acts.size(); i++) {
                    Act x = acts.get(i);
                    Job.part = acts.size() > 1 ? i + 1 + " of " + acts.size() + ": " : "";
                    try {
                        String r = slow(x) ? slowly(x, text, i + 1 < acts.size()) : Doer.run(App.get(), x);
                        if (!r.isEmpty()) said.add(r);
                        any = true;
                        if (busy && i + 1 < acts.size() && !slow(x)) { Hands.rest(1100); Hands.settle(5000); }
                    } catch (RuntimeException e) { said.add(why(e)); ok = false; if (Job.stopped()) break; }
                }
            } finally {
                Job.part = "";
                if (Web.on() && Web.host().isEmpty()) Web.leave();                            // nothing on it any more
                Job.end();
            }
            final boolean good = ok || (any && acts.size() > 1);
            App.MAIN.post(new Runnable() { @Override public void run() { Screen now = Job.screen;
                Job.screen = null;
                if (now instanceof Sheet || busy) now.working(false);
                if (good && acts.size() == 1 && now instanceof Sheet && ((acts.get(0).is("send_text") && !Hands.ready() && Overlay.allowed(from)) || (acts.get(0).is("play_youtube") && !said.isEmpty() && said.get(0).startsWith("Playing")))) { String r = String.join(" ", said); App.get().store.log(text, r, true); App.get().persona.note(text, r); ((Sheet) now).quiet(r); return; }
                finish(text, acts, busy ? "" : say, said, good, now);
            } });
        } });
    }

    private static void finish(String text, List<Act> acts, String say, List<String> said, boolean ok, Screen screen) {
        String reply = !say.isEmpty() && !Persona.resultIsAnswer(acts) ? say : String.join(" ", said);
        if (ok && !say.isEmpty() && reply.equals(say)) for (Act x : acts) if (x.is("start_focus", "start_pomodoro", "block")) reply += Doer.blockNote(App.get());
        if (ok && Math.max(apps, chapters) > System.currentTimeMillis()) screen.ask();     // "What should I close?", "Which chapters?"
        String learned = App.get().mind.learned;
        end(text, learned == null ? reply.isEmpty() ? "Done." : reply : reply + " " + learned, ok, screen);
    }

    private static void end(String text, String reply, boolean ok, Screen screen) {
        App.get().store.log(text, reply, ok);
        App.get().persona.note(text, reply);
        screen.veyro(reply, ok);
    }

    private static String slowly(final Act x, final String text, boolean more) {
        App a = App.get();
        if (looks(x)) { String r = Skills.describe(question(x, text)); if (r != null) return r; App.MAIN.post(new Runnable() { @Override public void run() { LookActivity.start(App.get(), question(x, text)); } }); return "Allow it once, and I'll look."; }
        switch (x.tool) {
            case "on_pc": return a.pc.command(x.str("command"));
            case "make_questions": case "video_notes": case "mock_test": case "clipboard": case "exam": case "study": case "friend": return Learn.typed(x);
            case "send_text": return !Skills.hasChat() ? Doer.run(a, x) : Hands.ready() ? Skills.message(x.str("who"), x.str("text"), x.str("app")) : Skills.offer(x.str("who"), x.str("text"), x.str("app"), more);
            case "unread_messages": return Inbox.tell(x.str("app"));
            case "answer_unread": return Inbox.answerAll(x.str("app"), x.str("hint"));
            case "reply_chat": return Skills.reply(x.str("who"), x.str("hint"));
            case "play_youtube": return Skills.youtube(x.str("query"));
            case "watch_shorts": return Skills.shorts(x.num("count", 3), more);
            case "do_on_phone": return Skills.task(x.str("goal"), "Today is " + context().split("\n")[0] + ".");
            case "find_website": return Skills.task("Search Google for the " + x.str("query") + " website and open it.", "");
            case "close_application": case "close_window": return Skills.close(x.str("name"));
            case "phone_key": if (x.str("key").equals("back")) Hands.back(); else if (x.str("key").equals("recents")) Hands.recents(); else Hands.home(); return "";
            case "take_screenshot": if (!Hands.ready()) return Skills.screenshot(); if (android.os.Build.VERSION.SDK_INT < 28) throw new Refused("This Android version doesn't let me take screenshots. Press power and volume down together."); Companion.hide(true); Hands.rest(200); Hands.global(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_TAKE_SCREENSHOT); Hands.rest(900); Companion.hide(false); return "Screenshot taken.";
            case "lock_pc": if (!Hands.ready() || android.os.Build.VERSION.SDK_INT < 28) return Doer.run(a, x); Hands.global(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN); return "Locked.";
            case "click_on": case "browser_click": case "type_text": case "type_into": case "scroll": if (!Hands.able()) return Doer.run(a, x); return Skills.step(x);
            default:
        }
        String url = a.video(), style = " Answer in plain spoken sentences without markdown, in the language of this request.";
        if (url.isEmpty()) throw new Refused("Share a YouTube video to Veyro first: open the video, tap Share, then choose Veyro.");
        String q = x.is("summarise_video") ? "Summarise this video in about five short sentences, with the most useful points and roughly when they come up." : x.is("find_in_video") ? "At what time in this video do they talk about " + x.str("topic") + "? Give the time and one sentence about what is said."
                : x.str("question") + (x.args.containsKey("at") ? " This is about the moment at " + x.num("at", 0) / 60 + ":" + String.format(java.util.Locale.US, "%02d", x.num("at", 0) % 60) + "." : "");
        return a.cloud.watch(url, q + style).replaceAll("[*#`]", "");
    }

    /** Something shared to Veyro from another app. */
    static void shared(Context from, String text, Screen screen) {
        String code = text.contains("Veyro") ? in.veyro.core.Room.find(text) : "";           // a friend's invitation
        if (!code.isEmpty()) { screen.you("Join " + in.veyro.core.Room.pretty(code)); run(from, text, Collections.singletonList(new Act("friend", "action", "join", "code", code)), "", true, screen); return; }
        Matcher m = VIDEO.matcher(text);
        if (m.find()) {
            App.get().prefs.edit().putString("video", "https://www.youtube.com/watch?v=" + m.group(1)).apply();
            ++turn;
            screen.you("Summarise this video");
            run(from, "Summarise this video", Collections.singletonList(new Act("summarise_video")), "", true, screen);
            return;
        }
        if (!App.get().cloud.configured()) { screen.you("Shared text"); screen.veyro("I need my AI brain for that. It's free: open the You page and add your key.", false); return; }
        String t = text.length() > 6000 ? text.substring(0, 6000) : text;
        App.get().persona.note("I'm sharing this text with you:\n" + t, "Got it. What should I do with it?");
        screen.you(t.length() > 120 ? t.substring(0, 120) + "…" : t);
        screen.veyro("Got it. Should I summarise it, explain it, or make revision questions from it?", true);
        screen.ask();
    }
}
