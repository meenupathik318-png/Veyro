package in.veyro.core;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** From what was said to what was meant, with the last three minutes in mind. The same steps as the PC version. */
public final class Understander {
    public interface Clock { long now(); }
    private static final long MEMORY_MS = 180_000;
    private static final Map<String, String[]> SLOT = new HashMap<>();
    static {
        for (String r : new String[]{"open_application|name|open %s", "close_application|name|close %s", "open_website|site|open %s", "web_search|query|search %s", "play_youtube|query|play %s on youtube",
                "switch_window|app|switch to %s", "close_tabs|match|close the %s tab", "block|name|block %s", "unblock|name|unblock %s", "set_volume|level|volume %s", "start_focus|minutes|start a %s minute focus timer",
                "find_files|query|find file %s", "open_folder|folder|open %s folder", "switch_tab|match|switch to the %s tab", "add_task|task|add task %s", "type_text|text|type %s", "call|who|call %s"}) {
            String[] p = r.split("\\|");
            SLOT.put(p[0], new String[]{p[1], p[2]});
        }
    }

    private static final class Turn { final String said; List<Act> acts; final long at; Turn(String s, List<Act> a, long t) { said = s; acts = a; at = t; } }

    private final Memory store;
    private final Clock clock;
    private final List<Turn> turns = new ArrayList<>();
    /** The plain English reading of the last sentence. */
    public String meant = "";
    /** Set when a correction just became a habit. */
    public String learned;
    /** The whole sentence was one of the everyday ones: nothing in it is left to guess. */
    public boolean sure;

    public Understander(Memory store, Clock clock) { this.store = store; this.clock = clock; }

    /** An answer to "What should I close?": what to block. Null when it's about something else, empty for "nothing". */
    public static List<Act> toClose(String said) { return BlockGrammar.answer(said, System.currentTimeMillis()); }

    private static final java.util.regex.Pattern
            SEND_PLAN = Text.p("^(?:(?:please|now|and|then|ok(?:ay)?|also|yes|yeah)[, ]+)*(?:send|share|put|paste|forward|copy|post) (?:it|this|that|them)(?: to (?<w>(?!whats ?app\\b).+?))?(?<a> (?:on|in|to|into|via|over|through) (?:my )?whats ?app)?$|^(?:(?:ise|isko|ye|yeh|ab|haan)[, ]+)*whats ?app (?:pe|par|me|mein) (?:bhejo|bhej do|bhej|daalo|daal do|dalo|dal do|share karo|share kar do|copy karo|copy kar do|paste karo|paste kar do)$");

    public synchronized List<Act> read(String text) {
        learned = null; sure = false;
        List<Act> found = inner(text);
        turns.add(new Turn(text, copy(found), clock.now()));
        if (turns.size() > 12) turns.remove(0);
        return found;
    }

    /** The AI worked out the last sentence: keep that, so "again" and "it" still work. */
    public synchronized void replaceLast(List<Act> acts) { if (!turns.isEmpty()) turns.get(turns.size() - 1).acts = copy(acts); }

    private static List<Act> copy(List<Act> l) { List<Act> c = new ArrayList<>(); for (Act a : l) c.add(a.copy()); return c; }
    private static List<Act> one(Act a) { List<Act> l = new ArrayList<>(); if (a != null) l.add(a); return l; }
    private static List<Act> some(List<Act> l) { return l == null || l.isEmpty() ? null : l; }

    private Act last() {
        for (int i = turns.size() - 1; i >= 0; i--) {
            if (clock.now() - turns.get(i).at > MEMORY_MS) return null;
            List<Act> a = turns.get(i).acts;
            for (int k = a.size() - 1; k >= 0; k--) if (!a.get(k).is("reply", "help", "stop", "that_was_wrong")) return a.get(k);
        }
        return null;
    }

    private List<Act> inner(String text) {
        String said = Grammar.clean(text);
        if (said.isEmpty()) said = text.trim();
        meant = said;
        String known = store == null ? null : store.meaningOf(said);
        if (known != null) { meant = known; return plain(known); }
        List<Act> follow = followUp(said);
        if (follow != null) return follow;
        Act spoken = PhoneGrammar.spoken(Hinglish.romanise(said));
        if (spoken != null) return one(spoken);
        Act before = last();
        if (before != null && before.is("exam")) {                                          // the plan is what "it" means now
            Matcher p = SEND_PLAN.matcher(Text.strip(Everyday.latin(said), " .,!?"));
            if (p.matches() && (p.group("w") != null || p.group("a") != null || !p.group().toLowerCase(java.util.Locale.ROOT).matches("(?:.*\\W)?(?:send|share|put|paste|forward|copy|post) (?:it|this|that|them)"))) { sure = true; return one(p.group("w") == null ? new Act("exam", "action", "whatsapp") : new Act("exam", "action", "whatsapp", "who", p.group("w"))); }
        }
        List<Act> day = Everyday.parse(said, clock.now());
        if (day != null) { sure = !day.isEmpty(); return day; }
        String hindi = Hinglish.translate(Hinglish.DEVA.matcher(said).find() ? said : text);
        if (Hinglish.NEGATED.equals(hindi) || Rx.at("u._NEG", said) != null) return one(new Act("reply", "text", "Okay, I won't."));
        if (hindi != null) {
            meant = hindi;
            List<Act> f = plain(hindi);
            if (!f.isEmpty()) return f;
        }
        List<Act> mind = changedMind(said);
        if (mind != null) return mind;
        List<Act> found = plain(said);
        if (PlainEnglish.misread(said, found)) found = new ArrayList<>();
        if (found.isEmpty() && store != null) {
            String about = SkillsGrammar.aboutMe(said);
            if (about != null && !store.recall(about, 1).isEmpty()) return one(new Act("recall", "about", about));
        }
        return found;
    }

    private List<Act> plain(String text) {
        List<Act> phone = PhoneGrammar.parse(text);
        if (phone != null) return phone;
        Act skill = SkillsGrammar.parse(text);
        if (skill != null) return one(skill);
        List<String> tried = new ArrayList<>();
        String loose = Repair.loosen(text);
        if (!loose.equalsIgnoreCase(text)) tried.add(loose);
        tried.add(text);
        for (String t : new ArrayList<>(tried)) tried.addAll(Repair.candidates(t));
        List<Act> best = new ArrayList<>();
        for (String t : tried) {
            List<Act> f = Grammar.parse(t);
            if (f.isEmpty() || Grammar.garbled(f)) continue;
            boolean sure = true;
            for (Act a : f) if (a.is("open_application", "close_application") && !Grammar.known(a.str("name"))) sure = false;
            if (sure) { meant = t; return f; }
            if (best.isEmpty()) best = f;
        }
        if (best.size() == 1 && best.get(0).is("open_application", "close_application")) {
            String near = Repair.fixName(best.get(0).str("name"));
            if (near != null) {
                String say = (best.get(0).is("open_application") ? "open " : "close ") + near;
                List<Act> again = Grammar.parse(say);
                if (!again.isEmpty()) { meant = say; return again; }
            }
        }
        return best;
    }

    // ---- "no wait"
    private List<Act> changedMind(String said) {
        Matcher m = Rx.in("u._NUM_FIX", said);
        if (m != null) {
            String[] first = m.group(1).split("\\s+");
            if (Text.number(first[first.length - 1]) != null && Text.number(m.group(2)) != null) {
                first[first.length - 1] = m.group(2);
                String fixed = (said.substring(0, m.start()) + String.join(" ", first) + said.substring(m.end())).trim();
                List<Act> f = plain(fixed);
                if (!f.isEmpty()) { meant = fixed; return f; }
            }
        }
        m = Rx.in("u._SWITCH", said);
        if (m == null) return null;
        String after = Text.strip(said.substring(m.end()), " ,");
        List<Act> first = plain(Text.strip(said.substring(0, m.start()), " ,"));
        if (first.isEmpty() || after.isEmpty()) return null;
        List<Act> out = new ArrayList<>(first.subList(0, first.size() - 1)), whole = plain(after);
        if (!whole.isEmpty() && hasVerb(after)) { out.addAll(whole); return out; }
        List<Act> s = swap(first.get(first.size() - 1), after);
        if (s == null) return null;
        out.addAll(s);
        return out;
    }

    private static boolean hasVerb(String t) { return t.trim().contains(" ") && Grammar.VERBS.contains(t.split(" ", 2)[0].toLowerCase()); }

    /** The same action on something else. */
    private List<Act> swap(Act old, String with) {
        String[] slot = SLOT.get(old.tool);
        if (slot == null) return null;
        with = Text.strip(with, " .,?!").replaceAll("(?i)^(?:the|a|an|to|it to|on|in|open|for)\\s+", "");
        if (with.isEmpty()) return null;
        if (slot[0].equals("level") || slot[0].equals("minutes")) {
            Matcher m = NUM.matcher(with);
            Integer n = m.matches() ? Text.number(m.group(1)) : null;
            if (n == null) return null;
            meant = String.format(slot[1], n);
            return one(old.with(slot[0], n));
        }
        if (with.split("\\s+").length > 6) return null;
        if (old.is("web_search", "play_youtube")) {
            Act a = old.with("query", newQuery(old.str("query"), with));
            meant = String.format(slot[1], a.str("query"));
            return one(a);
        }
        String say = String.format(slot[1], with);
        List<Act> f = plain(say);
        return some(f);
    }
    private static final Pattern NUM = Text.p("^(\\d+|[a-z]+(?: [a-z]+)?)(?: ?(?:%|percent|minutes?|mins?))?$"), LEAD = Text.p("^(in|to|from|for|of|at|about)\\s+(.+)$"),
            TAIL = Text.p("^(.*\\b(in|to|from|for|of|at|about))\\s+(.+)$");

    static String newQuery(String old, String now) {
        Matcher lead = LEAD.matcher(now), tail = TAIL.matcher(old);
        boolean l = lead.matches(), t = tail.matches();
        if (t && l && lead.group(1).equalsIgnoreCase(tail.group(2))) return tail.group(1) + " " + lead.group(2);
        if (t && !l && now.split("\\s+").length <= 2 && java.util.Collections.disjoint(Arrays.asList(now.toLowerCase().split("\\s+")), Arrays.asList(old.toLowerCase().split("\\s+")))) return tail.group(1) + " " + now;
        return l ? old + " " + now : now;
    }

    // ---- about the last thing
    private List<Act> followUp(String said) {
        Act last = last();
        if (last == null) return null;
        if (Rx.at("u._AGAIN", said) != null) { meant = "again: " + last; return one(last.copy()); }
        if (last.is("change_volume")) {
            if (Rx.at("u._MORE", said) != null) return one(last.copy());
            if (Rx.at("u._LESS", said) != null) { int d = Math.floorDiv(-last.num("delta", 10), 2); return one(new Act("change_volume", "delta", d == 0 ? 5 : d)); }
        }
        if (Rx.at("u._UNDO", said) != null) return some(one(inverse(last)));
        Matcher m = Rx.at("u._NOT_X", said);
        if (m != null) { List<Act> f = replaceWord(last, m.group(1), m.group(2)); if (f != null) return corrected(f); }
        m = Rx.at("u._MEANT", said);
        if (m == null) m = Rx.at("u._NO", said);
        if (m != null && !m.group(1).trim().isEmpty()) {
            String rest = Text.strip(m.group(1), " ,.");
            if (hasVerb(rest) || (rest.contains(" ") && Hinglish.isHindi(rest))) {
                String h = Hinglish.translate(rest);
                List<Act> f = plain(h != null && !h.equals(Hinglish.NEGATED) ? h : rest);
                if (!f.isEmpty()) return corrected(f);
            }
            List<Act> s = swap(last, rest);
            return s == null ? null : corrected(s);
        }
        m = Rx.at("u._ALSO", said);
        if (m != null) { List<Act> s = swap(last, m.group(1)); if (s != null) return s; }
        m = Rx.at("u._MAKE", said);
        if (m != null && last.is("set_volume", "start_focus", "change_volume")) {
            List<Act> s = swap(last.is("change_volume") ? new Act("set_volume", "level", 0) : last, m.group(1));
            if (s != null) return s;
        }
        m = Rx.at("u._SAME", said);
        if (m != null && last.args.containsKey("query")) {
            String where = m.group(2) != null ? m.group(2).toLowerCase().trim() : m.group(1).toLowerCase().contains("youtube") ? "youtube" : "";
            boolean br = Grammar.BROWSERS.containsKey(where);
            return one(new Act("web_search", "query", last.args.get("query"), "engine", br ? null : Grammar.ENGINES.get(where), "browser", br ? where : null));
        }
        m = Rx.at("u._IT", said);
        return m == null ? null : some(one(onIt(m.group(1).toLowerCase(), last)));
    }

    private List<Act> corrected(List<Act> found) {
        for (int i = turns.size() - 1; i >= 0; i--) {
            Turn t = turns.get(i);
            boolean acted = false;
            for (Act a : t.acts) if (!a.is("reply", "help", "that_was_wrong")) acted = true;
            if (!acted) continue;
            String[] slot = found.size() == 1 ? SLOT.get(found.get(0).tool) : null;
            if (store != null && slot != null && t.acts.size() == 1 && t.acts.get(0).tool.split("_")[0].equals(found.get(0).tool.split("_")[0])) {
                String heard = Grammar.clean(t.said), means = String.format(slot[1], found.get(0).str(slot[0]));
                if (store.noteCorrection(heard, means)) learned = "From now on, \u201c" + heard + "\u201d means " + means + ".";
            }
            break;
        }
        return found;
    }

    private List<Act> replaceWord(Act last, String wrong, String right) {
        String[] slot = SLOT.get(last.tool);
        if (slot == null) return null;
        String v = last.str(slot[0]);
        if (v.toLowerCase().contains(wrong.toLowerCase()) && !v.equalsIgnoreCase(wrong)) {
            Act a = last.with(slot[0], v.replaceAll("(?i)" + Pattern.quote(wrong), Matcher.quoteReplacement(right)));
            meant = String.format(slot[1], a.str(slot[0]));
            return one(a);
        }
        return swap(last, right);
    }

    private static Act inverse(Act a) {
        switch (a.tool) {
            case "set_mute": return new Act("set_mute", "muted", !Boolean.TRUE.equals(a.args.get("muted")));
            case "torch": return new Act("torch", "on", !Boolean.TRUE.equals(a.args.get("on")));
            case "change_volume": return new Act("change_volume", "delta", -a.num("delta", 10));
            case "open_application": return new Act("close_application", "name", a.args.get("name"));
            case "close_application": return new Act("open_application", "name", a.args.get("name"));
            case "open_website": case "web_search": case "new_tab": case "play_youtube": return new Act("browser_action", "action", "close_tab");
            case "browser_action": return a.str("action").equals("close_tab") ? new Act("browser_action", "action", "reopen_tab") : null;
            case "organize_files": return new Act("undo_organize");
            case "block": return new Act("unblock", "name", a.args.get("name"));
            case "unblock": return new Act("block", "name", a.args.get("name"));
            case "add_task": return new Act("remove_task", "task", a.args.get("task"));
            case "minimize_window": case "maximize_window": { Act b = new Act(a.is("minimize_window") ? "maximize_window" : "minimize_window"); b.args.putAll(a.args); return b; }
            default: return null;
        }
    }

    private static Act onIt(String verb, Act last) {
        boolean web = last.is("open_website", "web_search", "new_tab", "play_youtube", "find_website", "open_first_result");
        Object app = last.args.containsKey("name") ? last.args.get("name") : last.args.get("app");
        if (Text.set("close|shut|quit").contains(verb)) return web ? new Act("browser_action", "action", "close_tab") : app != null && !last.is("close_application") ? new Act("close_application", "name", app) : null;
        if (verb.startsWith("maxim") || verb.startsWith("minim")) return new Act(verb.startsWith("max") ? "maximize_window" : "minimize_window", "app", app);
        if (verb.equals("block") || verb.equals("unblock")) { Object n = app != null ? app : last.args.get("site"); return n == null ? null : new Act(verb, "name", n); }
        if (verb.equals("play") && last.args.containsKey("query")) return new Act("play_youtube", "query", last.args.get("query"));
        return verb.equals("open") && app != null ? new Act("open_application", "name", app) : null;
    }
}
