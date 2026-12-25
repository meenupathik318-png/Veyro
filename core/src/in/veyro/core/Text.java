package in.veyro.core;

import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Shared text helpers: patterns, numbers, lengths of time, clock times, near matches. */
public final class Text {
    private Text() {}

    static Pattern p(String regex) { return Pattern.compile(regex, Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE); }
    static Set<String> set(String bars) { return new HashSet<>(Arrays.asList(bars.split("\\|"))); }
    static Map<String, String> table(String[] rows) {
        Map<String, String> m = new HashMap<>();
        for (String r : rows) { int at = r.indexOf('='); m.put(r.substring(0, at), r.substring(at + 1)); }
        return m;
    }

    static String strip(String s, String chars) {
        int a = 0, b = s.length();
        while (a < b && (chars.indexOf(s.charAt(a)) >= 0 || s.charAt(a) <= ' ')) a++;
        while (b > a && (chars.indexOf(s.charAt(b - 1)) >= 0 || s.charAt(b - 1) <= ' ')) b--;
        return s.substring(a, b);
    }

    public static String norm(String s) { return s.toLowerCase().replaceAll("[^\\w\\s'\\u0900-\\u097f]", " ").replaceAll("\\s+", " ").trim(); }

    // ---- numbers
    private static final Map<String, Integer> UNITS = new HashMap<>();
    static {
        String[] ones = "zero one two three four five six seven eight nine ten eleven twelve thirteen fourteen fifteen sixteen seventeen eighteen nineteen".split(" ");
        for (int i = 0; i < ones.length; i++) UNITS.put(ones[i], i);
        String[] tens = "twenty thirty forty fifty sixty seventy eighty ninety".split(" ");
        for (int i = 0; i < tens.length; i++) UNITS.put(tens[i], 20 + 10 * i);
        UNITS.put("a", 1); UNITS.put("an", 1); UNITS.put("hundred", 100); UNITS.put("full", 100); UNITS.put("max", 100); UNITS.put("maximum", 100);
    }

    /** "45", "forty five", "twenty-five", "half" is not a number here. */
    public static Integer number(String s) {
        s = s.toLowerCase().replace('-', ' ').replaceAll("\\s*(?:%|percent|per cent)$", "").trim();
        if (s.matches("\\d{1,6}")) return Integer.parseInt(s);
        int total = 0;
        boolean any = false;
        for (String w : s.split("\\s+")) {
            if (w.equals("and")) continue;
            Integer u = UNITS.get(w);
            if (u == null) return null;
            total = u == 100 && any ? Math.max(1, total) * 100 : total + u;
            any = true;
        }
        return any ? total : null;
    }

    static final String NUM = "(?:\\d+(?:\\.\\d+)?|(?:twenty|thirty|forty|fifty|sixty|seventy|eighty|ninety)(?:[ -](?:one|two|three|four|five|six|seven|eight|nine))?|"
            + "one|two|three|four|five|six|seven|eight|nine|ten|eleven|twelve|thirteen|fourteen|fifteen|sixteen|seventeen|eighteen|nineteen|an|a)";
    private static final Pattern HALF = p("\\b(?:(an|one|a|two|three|" + NUM + ") and a half|half an?|(" + NUM + ") and half) ?hours?\\b|\\b(an|one) hour and a half\\b");
    static final Pattern DUR = p("\\b(" + NUM + ")[ -]?(hours?|hrs?|minutes?|mins?)\\b|(\\d+)([hm])\\b");

    /** Minutes in "an hour and 20 minutes", "1h 30m", "half an hour", "90 minutes"; null if none. */
    public static Integer minutes(String t) {
        t = t.toLowerCase();
        Matcher h = HALF.matcher(t);
        if (h.find()) {
            String lead = h.group(1) != null ? h.group(1) : h.group(2) != null ? h.group(2) : h.group(3);
            Integer n = lead == null ? Integer.valueOf(0) : number(lead);
            return (n == null ? 0 : n) * 60 + 30;
        }
        double total = 0;
        boolean any = false;
        Matcher m = DUR.matcher(t);
        while (m.find()) {
            String n = m.group(1) != null ? m.group(1) : m.group(3), u = m.group(2) != null ? m.group(2) : m.group(4);
            Double v = n.matches("\\d+\\.\\d+") ? Double.valueOf(n) : number(n) == null ? null : Double.valueOf(number(n));
            if (v == null) continue;
            total += u.toLowerCase().startsWith("h") ? v * 60 : v;
            any = true;
        }
        return any ? Integer.valueOf((int) Math.round(total)) : null;
    }

    private static final Pattern CLOCK = p("\\b(?:at |by )?(\\d{1,2})(?:[:.](\\d{2})| (\\d{2}))? ?(a\\.?m\\.?|p\\.?m\\.?)(?![a-z])|\\b(?:at|by) (\\d{1,2})(?:[:.](\\d{2}))?(?:\\s*o'?clock)?(?: in the (morning|evening|afternoon|night)| (tonight))?\\b"
            + "|\\b(noon|midnight)\\b");

    /** Minutes after midnight for "5 pm", "at 7:30", "17:00", "noon"; null if there's no clock time. "at 5" means the afternoon. */
    public static Integer clock(String t) {
        t = t.toLowerCase();
        Matcher m = CLOCK.matcher(t);
        if (!m.find()) return null;
        if (m.group(9) != null) return m.group(9).equals("noon") ? 720 : 0;
        boolean marked = m.group(1) != null;
        int h = Integer.parseInt(marked ? m.group(1) : m.group(5));
        String ms = marked ? (m.group(2) != null ? m.group(2) : m.group(3)) : m.group(6);
        int min = ms == null ? 0 : Integer.parseInt(ms);
        if (h > 23 || min > 59) return null;
        if (marked) {
            boolean pm = m.group(4).startsWith("p");
            if (h > 12) return null;
            h = h % 12 + (pm ? 12 : 0);
        } else {
            String part = m.group(7) != null ? m.group(7) : m.group(8) != null ? "night" : "";
            if (part.equals("morning")) h %= 24;
            else if (!part.isEmpty() && h < 12) h += 12;
            else if (part.isEmpty() && h >= 1 && h <= 7) h += 12;
        }
        return h * 60 + min;
    }

    static String hhmm(int minutes) { return String.format(java.util.Locale.US, "%02d:%02d", minutes / 60, minutes % 60); }

    // ---- near matches (the same measure as Python's difflib, so both versions agree)
    public static double ratio(String a, String b) {
        if (a.isEmpty() && b.isEmpty()) return 1;
        return 2.0 * matched(a, 0, a.length(), b, 0, b.length()) / (a.length() + b.length());
    }

    private static int matched(String a, int a0, int a1, String b, int b0, int b1) {
        int best = 0, bi = a0, bj = b0;
        int[] prev = new int[b1 - b0 + 1];
        for (int i = a0; i < a1; i++) {
            int[] row = new int[b1 - b0 + 1];
            for (int j = b0; j < b1; j++) {
                if (a.charAt(i) == b.charAt(j)) {
                    int k = row[j - b0 + 1] = prev[j - b0] + 1;
                    if (k > best) { best = k; bi = i - k + 1; bj = j - k + 1; }
                }
            }
            prev = row;
        }
        return best == 0 ? 0 : best + matched(a, a0, bi, b, b0, bj) + matched(a, bi + best, a1, b, bj + best, b1);
    }

    public static String closest(String word, Collection<String> options, double cutoff) {
        String hit = null;
        double top = cutoff;
        for (String o : options) {
            if (2.0 * Math.min(word.length(), o.length()) / (word.length() + o.length()) < top) continue;      // can't reach it
            double r = ratio(word, o);
            if (r > top || (r == top && (hit == null || o.compareTo(hit) > 0))) { top = r; hit = o; }
        }
        return hit;
    }
}
