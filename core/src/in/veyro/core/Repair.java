package in.veyro.core;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Second chances for commands that were misheard, mistyped or said loosely. */
final class Repair {
    private Repair() {}
    private static final Map<String, String> HEAD = Text.table(Tables.HEADS);
    private static final List<String> VERBS = Arrays.asList(("open|close|search|play|start|launch|pause|resume|increase|decrease|minimize|maximize|switch|unmute|unblock|refresh|"
            + "restart|volume|screenshot|schedule").split("\\|"));
    /** Real words, never "corrected": "block" looks like "unblock", "mute" like "unmute", and they mean the opposite. */
    private static final java.util.Set<String> REAL = new java.util.HashSet<>(Arrays.asList(Tables.VERBS.split("\\|")));
    private static List<Object[]> loose, phrases;

    private static List<Object[]> compile(String[] rows) {
        List<Object[]> l = new ArrayList<>();
        for (String r : rows) { int t = r.indexOf('\t'); l.add(new Object[]{Text.p(r.substring(0, t)), r.substring(t + 1)}); }
        return l;
    }

    static String fixName(String name) {
        String n = name.toLowerCase().trim();
        return n.length() < 4 || Grammar.known(n) ? null : Text.closest(n, Grammar.names(), 0.78);
    }

    static synchronized List<String> candidates(String text) {
        if (phrases == null) phrases = compile(Patterns.PHRASES);
        List<String> out = new ArrayList<>();
        String t = text.trim(), fixed = t;
        for (Object[] p : phrases) fixed = ((Pattern) p[0]).matcher(fixed).replaceAll((String) p[1]);
        if (fixed.matches("(?i)(?:clothes|closed?|shut|open|new|next)\\b.*")) {
            Matcher m = Text.p("\\btap(s?)$|\\btape(s)$").matcher(fixed);
            if (m.find()) fixed = fixed.substring(0, m.start()) + (fixed.toLowerCase().endsWith("s") ? "tabs" : "tab");
        }
        if (!fixed.equals(t)) out.add(fixed);
        int sp = fixed.indexOf(' ');
        String low = (sp < 0 ? fixed : fixed.substring(0, sp)).toLowerCase(), rest = sp < 0 ? "" : fixed.substring(sp + 1);
        if (low.equals("turned") && rest.matches("(?i).*\\b(?:up|down|on|off)")) { out.add(0, loosen("turn " + rest)); return out; }
        if (HEAD.containsKey(low) && !rest.isEmpty()) {
            String head = HEAD.get(low);
            if (head.equals("start")) rest = rest.replaceAll("(?i)^(?:a |an |the )?(?=\\d+ minute)", "a ");
            out.add(head + " " + rest);
        } else if (!rest.isEmpty() && !VERBS.contains(low) && !REAL.contains(low) && low.length() > 3) {
            String near = Text.closest(low, VERBS, 0.78);
            if (near != null) out.add(near + " " + rest);
        }
        List<String> keep = new ArrayList<>();
        for (String c : out) if (!c.equalsIgnoreCase(t)) keep.add(c);
        return keep;
    }

    static synchronized String loosen(String text) {
        if (loose == null) loose = compile(Patterns.LOOSE);
        Matcher f = Rx.at("r._FILLER", text.trim());
        String t = Text.strip(Rx.sub("r._MID", f == null ? text.trim() : text.trim().substring(f.end()), ""), " ,.");
        String cut = Text.strip(t.replaceAll("(?i)\\b(?:a (?:bit|little)|slightly)$", ""), " ,");
        if (!cut.isEmpty()) t = cut;
        if (Rx.at("r._SHOT", t) != null) return "take a screenshot";
        for (Object[] p : loose) {
            Matcher m = ((Pattern) p[0]).matcher(t);
            if (!m.lookingAt()) continue;
            StringBuilder b = new StringBuilder();                    // a group that didn't take part is empty, as in Python
            String with = (String) p[1];
            for (int i = 0; i < with.length(); i++) {
                if (with.charAt(i) == '$') { String g = m.group(with.charAt(++i) - '0'); b.append(g == null ? "" : g); } else b.append(with.charAt(i));
            }
            return b.toString();
        }
        return t;
    }
}
