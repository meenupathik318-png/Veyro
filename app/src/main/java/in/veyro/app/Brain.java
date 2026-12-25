package in.veyro.app;

import android.app.Activity;
import in.veyro.core.Act;
import in.veyro.core.Refused;
import java.util.List;
import java.util.regex.Pattern;

/** One command from words to result: understand, ask first if it deletes something, do it, answer. */
final class Brain {
    interface Screen { void you(String text); void veyro(String text, boolean ok); void ask(); }
    private static final Pattern YES = Pattern.compile("(?i)(?:yes|yeah|yep|sure|confirm|do it|go ahead|ok|okay|haan|haa|ha|yes please|हाँ|हां)[.!]*"), NO = Pattern.compile("(?i)(?:no|nope|cancel|don'?t|stop|never ?mind|nahi+n?|नहीं)[.!]*"),
            QUESTION = Pattern.compile("(?i)^(?:what|who|whose|when|where|why|how|which|is|are|was|were|can|could|does|do|did|should|would|will|tell me|explain|define|calculate|convert)\\b.*");
    private static List<Act> pending;
    private static long until;

    static void handle(Activity from, String text, Screen screen) {
        text = text.trim();
        if (text.isEmpty()) return;
        screen.you(text);
        App a = App.get();
        a.apps.all();                                                                     // so app names are known, and misspellings fixable
        if (pending != null && System.currentTimeMillis() < until) {
            List<Act> p = pending;
            if (YES.matcher(text).matches()) { pending = null; run(from, text, p, true, screen); return; }
            if (NO.matcher(text).matches()) { pending = null; end(text, "Okay, cancelled.", true, screen); return; }
        }
        pending = null;
        List<Act> acts;
        try { acts = a.mind.read(text); } catch (Refused e) { end(text, e.getMessage(), false, screen); return; }
        if (acts.isEmpty()) {
            if (QUESTION.matcher(text).matches()) {
                String q = text;
                run(from, text, java.util.Collections.singletonList(new Act("web_search", "query", q, "why", "answer")), true, screen);
            } else end(text, "I heard \u201c" + text + "\u201d, but I don't know how to do that yet. Say \u201chelp\u201d to see what I can do.", false, screen);
            return;
        }
        run(from, text, acts, false, screen);
    }

    private static void run(Activity from, String text, List<Act> acts, boolean sure, Screen screen) {
        for (Act x : acts) {
            String ask = sure ? null : Doer.question(x);
            if (ask != null) { pending = acts; until = System.currentTimeMillis() + 30_000; screen.veyro(ask, true); screen.ask(); return; }
        }
        StringBuilder said = new StringBuilder();
        boolean ok = true;
        for (Act x : acts) {
            try {
                String r = Doer.run(from, x);
                if (!r.isEmpty()) said.append(said.length() > 0 ? " " : "").append(r);
            } catch (Refused e) { said.append(said.length() > 0 ? " " : "").append(e.getMessage()); ok = false; break; }
              catch (android.content.ActivityNotFoundException e) { said.append("There's no app on this phone for that."); ok = false; break; }
              catch (SecurityException e) { said.append("Android didn't allow that."); ok = false; break; }
        }
        String learned = App.get().mind.learned;
        if (learned != null) said.append(" ").append(learned);
        end(text, said.toString(), ok, screen);
    }

    private static void end(String text, String reply, boolean ok, Screen screen) {
        App.get().store.log(text, reply, ok);
        screen.veyro(reply, ok);
    }
}
