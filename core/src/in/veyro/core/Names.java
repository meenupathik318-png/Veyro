package in.veyro.core;

import java.util.ArrayList;
import java.util.List;

/** Matching people's names by sound, so "अमृतांश", "Amritansh" and "amrutansh" are the same person. */
public final class Names {
    private Names() {}
    static String key(String s) {
        StringBuilder b = new StringBuilder();
        for (String w : Hinglish.romanise(s).toLowerCase().split("[^\\p{L}\\p{N}]+")) if (!w.isEmpty()) b.append(b.length() > 0 ? " " : "").append(Hinglish.sound(w).replace('u', 'a'));
        return b.toString();
    }
    public static String latin(String s) {
        String t = Hinglish.romanise(s).trim();
        return t.isEmpty() ? s : Character.toUpperCase(t.charAt(0)) + t.substring(1);
    }
    /** 0 to 1: how well a contact fits what was said. */
    public static double fit(String said, String name) {
        String a = key(said), b = key(name);
        if (a.isEmpty() || b.isEmpty()) return 0;
        if (a.equals(b)) return 1;
        double best = Text.ratio(a, b);
        String[] want = a.split(" "), have = b.split(" ");
        double sum = 0;
        for (String w : want) { double top = 0; for (String h : have) top = Math.max(top, w.equals(h) ? 1 : w.length() >= 3 && h.startsWith(w) ? .93 : Text.ratio(w, h)); sum += top; }
        return Math.max(best, sum / want.length * (want.length >= have.length ? .98 : .95));      // a first name alone still counts
    }
    /** The names that fit best, only those that are really close, best first. */
    public static List<String> find(String said, List<String> names) {
        double top = 0;
        for (String n : names) top = Math.max(top, fit(said, n));
        List<String> out = new ArrayList<>();
        if (top < .78) return out;
        for (String n : names) if (fit(said, n) >= top - .02 && !out.contains(n)) out.add(n);
        return out;
    }
}
