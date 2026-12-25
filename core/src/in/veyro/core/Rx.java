package in.veyro.core;

import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** The shared sentence patterns. Each one is compiled the first time it's needed, which keeps startup and memory low. */
final class Rx {
    private Rx() {}
    private static final Map<String, String> TEXT = new HashMap<>();
    private static final Map<String, Pattern> READY = new HashMap<>();
    static {
        for (String row : Patterns.ALL) { int t = row.indexOf('\t'); TEXT.put(row.substring(0, t), row.substring(t + 1)); }
    }

    static synchronized Pattern get(String key) {
        Pattern p = READY.get(key);
        if (p == null) {
            String t = TEXT.get(key);
            if (t == null) throw new IllegalArgumentException("no pattern " + key);
            READY.put(key, p = Text.p(t));
        }
        return p;
    }

    /** At the start of the text, like Python's match. Null if it doesn't fit. */
    static Matcher at(String key, String s) { Matcher m = get(key).matcher(s); return m.lookingAt() ? m : null; }
    static Matcher full(String key, String s) { Matcher m = get(key).matcher(s); return m.matches() ? m : null; }
    static Matcher in(String key, String s) { Matcher m = get(key).matcher(s); return m.find() ? m : null; }
    static boolean has(String key, String s) { return in(key, s) != null; }
    static String sub(String key, String s, String with) { return get(key).matcher(s).replaceAll(with); }

    static String first(Matcher m) {
        for (int i = 1; i <= m.groupCount(); i++) if (m.group(i) != null) return m.group(i);
        return null;
    }
    static String or(String a, String b) { return a != null && !a.isEmpty() ? a : b; }
}
