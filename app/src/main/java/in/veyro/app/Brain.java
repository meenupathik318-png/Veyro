package in.veyro.app;

import android.app.Activity;
import android.net.Uri;
import in.veyro.core.Act;
import in.veyro.core.Persona;
import in.veyro.core.Refused;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** One sentence from words to result. Clear commands run at once, offline; everything else goes to the AI, which answers or picks the actions. */
final class Brain {
    interface Screen { void you(String text); void thinking(); void veyro(String text, boolean ok); void ask(); }
    private static final Pattern YES = Pattern.compile("(?i)(?:yes|yeah|yep|sure|confirm|do it|go ahead|ok|okay|haan|haa|ha|yes please|हाँ|हां)[.!]*"), NO = Pattern.compile("(?i)(?:no|nope|cancel|don'?t|stop|never ?mind|nahi+n?|नहीं)[.!]*"),
            QUESTION = Pattern.compile("(?i)^(?:what|who|whose|when|where|why|how|which|is|are|was|were|can|could|does|do|did|should|would|will|tell me|explain|define|calculate|convert)\\b.*"),
            VIDEO = Pattern.compile("(?:youtu\\.be/|youtube\\.com/(?:watch\\?(?:\\S*&)?v=|shorts/|live/|embed/))([A-Za-z0-9_-]{11})");
    private static List<Act> pending;
    private static long until;
    private static int turn;

    static void handle(final Activity from, String said, final Screen screen) {
        final String text = said.trim();
        if (text.isEmpty()) return;
        final int mine = ++turn;                                                          // an answer to an older question never lands on a newer one
        screen.you(text);
        final App a = App.get();
        a.apps.all();                                                                     // so app names are known, and misspellings fixable
        if (pending != null && System.currentTimeMillis() < until) {
            List<Act> p = pending;
            if (YES.matcher(text).matches()) { pending = null; run(from, text, p, "", true, screen); return; }
            if (NO.matcher(text).matches()) { pending = null; end(text, "Okay, cancelled.", true, screen); return; }
        }
        pending = null;
        final List<Act> acts;
        try { acts = a.mind.read(text); } catch (Refused e) { end(text, e.getMessage(), false, screen); return; }
        boolean chat = acts.isEmpty() || (acts.size() == 1 && acts.get(0).is("reply") && !acts.get(0).str("text").startsWith("Okay, I won"));
        if (!chat) { run(from, text, acts, "", false, screen); return; }
        if (!a.cloud.configured()) {
            if (!acts.isEmpty()) run(from, text, acts, "", false, screen);
            else if (QUESTION.matcher(text).matches()) run(from, text, Collections.singletonList(new Act("web_search", "query", text, "why", "answer")), "", true, screen);
            else end(text, "I need my AI brain to talk about that. It's free: open Settings and add your key.", false, screen);
            return;
        }
        screen.thinking();
        final String context = context();
        App.WORK.execute(new Runnable() { @Override public void run() {
            Persona.Reply r = null; String why = "";
            try { r = a.persona.think(text, context); } catch (Refused e) { why = e.getMessage(); }
            final Persona.Reply got = r; final String reason = why;
            App.MAIN.post(new Runnable() { @Override public void run() {
                if (mine != turn || from.isDestroyed()) return;
                if (got == null) { if (acts.isEmpty()) end(text, reason, false, screen); else Brain.run(from, text, acts, "", false, screen); return; }
                if (got.acts.isEmpty()) { end(text, got.say.isEmpty() ? "I'm not sure what to say to that. Try again?" : got.say, true, screen); return; }
                a.mind.replaceLast(got.acts);
                Brain.run(from, text, got.acts, got.say, false, screen);
            } });
        } });
    }

    /** What the AI may know right now. Remembered facts only go along if you switched that on. */
    private static String context() {
        App a = App.get();
        in.veyro.core.FocusEngine.Status s = a.focus.status();
        StringBuilder b = new StringBuilder(new java.text.SimpleDateFormat("EEEE d MMMM yyyy, h:mm a", java.util.Locale.ENGLISH).format(new java.util.Date()));
        if (s.active) b.append("\nFocus session: ").append(s.left / 60).append(" min left, ").append(s.onBreak() ? "on a break" : "working").append(", ").append(s.strict).append(" mode").append(s.task.isEmpty() ? "" : ", task: " + s.task);
        if (a.video().length() > 0) b.append("\nThe user shared a YouTube video with you.");
        if (a.pc.pc() != null) b.append("\nTheir PC is paired.");
        if (a.prefs.getBoolean("ai_memory", false)) { List<String> f = a.store.facts(); if (!f.isEmpty()) b.append("\nThings they asked you to remember: ").append(String.join("; ", f.subList(0, Math.min(25, f.size())))); }
        return b.toString();
    }

    private static boolean looks(Act x) { return x.is("describe_screen", "explain_error", "summarise_page", "read_aloud", "read_screen"); }
    private static boolean slow(Act x) { return x.is("on_pc", "summarise_video", "ask_video", "find_in_video"); }

    private static void run(Activity from, String text, List<Act> acts, String say, boolean sure, Screen screen) {
        for (Act x : acts) {
            String ask = sure ? null : Doer.question(x);
            if (ask != null) { pending = acts; until = System.currentTimeMillis() + 30_000; screen.veyro(ask, true); screen.ask(); return; }
        }
        step(from, text, acts, 0, say, new ArrayList<String>(), screen, turn);
    }

    private static void step(final Activity from, final String text, final List<Act> acts, int at, final String say, final List<String> said, final Screen screen, final int mine) {
        for (int i = at; i < acts.size(); i++) {
            final Act x = acts.get(i);
            if (looks(x)) {
                if (!App.get().cloud.has("gemini")) { said.add("Looking at the screen needs the free Gemini key. Add it in Settings."); finish(text, acts, "", said, false, screen); return; }
                LookActivity.start(from, x.is("describe_screen") && !x.str("question").isEmpty() ? x.str("question") : x.is("explain_error") ? "What does this error mean and how do I fix it?" : x.is("summarise_page") ? "Summarise what's on this screen."
                        : x.is("read_aloud") ? "Read out the main text on this screen." : text);
                return;
            }
            if (slow(x)) {
                screen.thinking();
                final int next = i + 1;
                App.WORK.execute(new Runnable() { @Override public void run() {
                    String r; boolean ok = true;
                    try { r = slowly(x); } catch (Refused e) { r = e.getMessage(); ok = false; }
                    final String t = r; final boolean good = ok;
                    App.MAIN.post(new Runnable() { @Override public void run() {
                        if (mine != turn || from.isDestroyed()) return;
                        said.add(t);
                        if (good) step(from, text, acts, next, say, said, screen, mine); else finish(text, acts, "", said, false, screen);
                    } });
                } });
                return;
            }
            try { String r = Doer.run(from, x); if (!r.isEmpty()) said.add(r); }
            catch (Refused e) { said.add(e.getMessage()); finish(text, acts, "", said, false, screen); return; }
            catch (android.content.ActivityNotFoundException e) { said.add("There's no app on this phone for that."); finish(text, acts, "", said, false, screen); return; }
            catch (SecurityException e) { said.add("Android didn't allow that."); finish(text, acts, "", said, false, screen); return; }
        }
        finish(text, acts, say, said, true, screen);
    }

    private static void finish(String text, List<Act> acts, String say, List<String> said, boolean ok, Screen screen) {
        String reply = !say.isEmpty() && !Persona.resultIsAnswer(acts) ? say : String.join(" ", said);
        if (ok && !say.isEmpty() && reply.equals(say)) for (Act x : acts) if (x.is("start_focus", "start_pomodoro", "block")) reply += Doer.blockNote(App.get());
        String learned = App.get().mind.learned;
        end(text, learned == null ? reply : reply + " " + learned, ok, screen);
    }

    private static void end(String text, String reply, boolean ok, Screen screen) {
        App.get().store.log(text, reply, ok);
        App.get().persona.note(text, reply);
        screen.veyro(reply, ok);
    }

    private static String slowly(Act x) {
        App a = App.get();
        if (x.is("on_pc")) return a.pc.command(x.str("command"));
        String url = a.video(), style = " Answer in plain spoken sentences without markdown, in the language of this request.";
        if (url.isEmpty()) throw new Refused("Share a YouTube video to Veyro first: open the video, tap Share, then choose Veyro.");
        String q = x.is("summarise_video") ? "Summarise this video in about five short sentences, with the most useful points and roughly when they come up." : x.is("find_in_video") ? "At what time in this video do they talk about " + x.str("topic") + "? Give the time and one sentence about what is said."
                : x.str("question") + (x.args.containsKey("at") ? " This is about the moment at " + x.num("at", 0) / 60 + ":" + String.format(java.util.Locale.US, "%02d", x.num("at", 0) % 60) + "." : "");
        return a.cloud.watch(url, q + style).replaceAll("[*#`]", "");
    }

    /** Something shared to Veyro from another app. */
    static void shared(Activity from, String text, Screen screen) {
        Matcher m = VIDEO.matcher(text);
        if (m.find()) {
            App.get().prefs.edit().putString("video", "https://www.youtube.com/watch?v=" + m.group(1)).apply();
            ++turn;
            screen.you("Summarise this video");
            run(from, "Summarise this video", Collections.singletonList(new Act("summarise_video")), "", true, screen);
            return;
        }
        if (!App.get().cloud.configured()) { screen.you("Shared text"); screen.veyro("I need my AI brain for that. It's free: open Settings and add your key.", false); return; }
        String t = text.length() > 6000 ? text.substring(0, 6000) : text;
        App.get().persona.note("I'm sharing this text with you:\n" + t, "Got it. What should I do with it?");
        screen.you(t.length() > 120 ? t.substring(0, 120) + "…" : t);
        screen.veyro("Got it. Should I summarise it, explain it or translate it?", true);
        screen.ask();
    }
}
