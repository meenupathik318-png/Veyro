package in.veyro.core;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Hindi and Hinglish commands -> the plain English command they mean. Same method and word tables as the PC version. */
final class Hinglish {
    private Hinglish() {}
    static final String NEGATED = "\0negated";
    static final Pattern DEVA = Pattern.compile("[\\u0900-\\u097f]");

    private static final Map<Character, String> CONS = new HashMap<>(), VOWEL = new HashMap<>(), SIGN = new HashMap<>();
    static {
        fill(CONS, "कखगघङचछजझञटठडढणतथदधनपफबभमयरलवशषसह", "k kh g gh n ch chh j jh n t th d dh n t th d dh n p ph b bh m y r l v sh sh s h");
        fill(VOWEL, "अआइईउऊऋएऐओऔऑऍ", "a aa i ee u oo ri e ai o au o e");
        fill(SIGN, "ािीुूृेैोौॉॅ", "aa i ee u oo ri e ai o au o e");
        fill(CONS, "\u0958\u0959\u095a\u095b\u095c\u095d\u095e\u095f", "k kh g z r r f y");
    }
    private static void fill(Map<Character, String> m, String chars, String latin) {
        String[] l = latin.split(" ");
        for (int i = 0; i < l.length; i++) m.put(chars.charAt(i), l[i]);
    }

    static String romanise(String t) {
        if (!DEVA.matcher(t).find()) return t;
        t = t.replace("\u200d", "").replace("\u200c", "");
        StringBuilder out = new StringBuilder();
        int i = 0;
        while (i < t.length()) {
            char ch = t.charAt(i);
            if (CONS.containsKey(ch)) {
                String base = CONS.get(ch);
                i++;
                if (i < t.length() && t.charAt(i) == '\u093c') {
                    base = base.equals("j") ? "z" : base.equals("ph") ? "f" : base.equals("d") || base.equals("dh") ? "r" : base;
                    i++;
                }
                char nx = i < t.length() ? t.charAt(i) : 0;
                out.append(base);
                if (SIGN.containsKey(nx)) { out.append(SIGN.get(nx)); i++; }
                else if (nx == '\u094d') i++;
                else if (CONS.containsKey(nx) || nx == '\u0902' || nx == '\u0901') out.append('a');
                continue;
            }
            if (VOWEL.containsKey(ch)) out.append(VOWEL.get(ch));
            else if (ch == '\u0902' || ch == '\u0901') out.append('n');
            else if (ch >= '\u0966' && ch <= '\u096f') out.append((char) ('0' + ch - '\u0966'));
            else if (ch == '\u0964') out.append('.');
            else if (ch < '\u0900' || ch > '\u097f') out.append(ch);
            i++;
        }
        return out.toString();
    }

    private static final String[][] SOUNDS = {{"chh", "c"}, {"ch", "c"}, {"sh", "s"}, {"kh", "k"}, {"gh", "g"}, {"th", "t"}, {"dh", "d"}, {"bh", "b"},
            {"ph", "f"}, {"jh", "j"}, {"ck", "k"}, {"q", "k"}, {"w", "v"}, {"z", "j"}, {"au", "o"}, {"ou", "o"}, {"ai", "e"}, {"ay", "e"}, {"ee", "i"},
            {"ea", "i"}, {"oo", "u"}, {"aa", "a"}, {"y", "i"}, {"x", "ks"}};

    static String sound(String word) {
        String w = word.toLowerCase().replaceAll("[^a-z0-9]", "");
        if (w.matches("\\d+")) return w;
        for (String[] s : SOUNDS) w = w.replace(s[0], s[1]);
        w = w.replaceAll("(.)\\1+", "$1");
        String cut = w.replaceAll("(?<=..)[aeiouhv]+$", "");
        return cut.isEmpty() ? w : cut;
    }

    private static final Map<String, String> EXACT = new HashMap<>(), SOUND = new HashMap<>();
    private static final Map<String, Integer> NUMBERS = new HashMap<>(), FRACTIONS = new HashMap<>(), NUM_SOUND = new HashMap<>();
    private static final Set<String> STRONG = Text.set(Tables.STRONG), WEAK = Text.set(Tables.WEAK), HEADS = Text.set(Tables.ENGLISH_HEADS);
    private static final Set<String> VERB_HEADS = Text.set("open|close|search|play|start|stop|go|call|show|find|take|set|turn");
    static {
        for (String row : Tables.WORDS) {
            int at = row.indexOf('=');
            for (String w : row.substring(at + 1).split(" ")) {
                if (!EXACT.containsKey(w)) EXACT.put(w, row.substring(0, at));
                if (!SOUND.containsKey(sound(w))) SOUND.put(sound(w), row.substring(0, at));
            }
        }
        for (Map.Entry<String, String> e : Text.table(Tables.NUMBERS).entrySet()) NUMBERS.put(e.getKey(), Integer.valueOf(e.getValue()));
        for (Map.Entry<String, String> e : Text.table(Tables.FRACTIONS).entrySet()) FRACTIONS.put(e.getKey(), Integer.valueOf(e.getValue()));
        Set<String> risky = Text.set("do|ek|das|che|saat|sath");
        for (Map.Entry<String, Integer> e : NUMBERS.entrySet()) if (!risky.contains(e.getKey())) NUM_SOUND.put(sound(e.getKey()), e.getValue());
    }
    private static boolean at(Map<String, String> m, String k, String... starts) {
        String v = m.get(k);
        if (v != null) for (String s : starts) if (v.startsWith(s)) return true;
        return false;
    }

    static boolean isHindi(String text) {
        if (DEVA.matcher(text).find()) return true;
        List<String> words = new ArrayList<>();
        Matcher m = Pattern.compile("[a-z]+").matcher(text.toLowerCase());
        while (m.find()) words.addAll(unglue(m.group()));
        if (words.isEmpty()) return false;
        int strong = 0, weak = 0, n = words.size();
        for (String w : words) { if (STRONG.contains(w)) strong++; if (WEAK.contains(w)) weak++; }
        String first = words.get(0), last = words.get(n - 1);
        if (strong >= 1 && (strong + weak >= 2 || n <= 4 || STRONG.contains(last))) return true;
        if (n == 2 && Text.set("khol|kholo|chalao|roko|hatao").contains(last) && !HEADS.contains(first)) return true;
        if (Text.set("lo|kar|karo|do").contains(last) && n <= 3 && !HEADS.contains(first) && !VERB_HEADS.contains(first)) return true;
        if (weak >= 2 && (WEAK.contains(last) || EXACT.containsKey(last)) && !HEADS.contains(first)) return true;
        if (HEADS.contains(first) || n > 9) return false;
        int verbs = 0, nouns = 0;
        for (int i = 0; i < n; i++) {
            String w = words.get(i);
            if (w.length() <= 3) continue;
            if (i > 0 && at(SOUND, sound(w), "V:open", "V:play", "V:put", "V:search")) verbs++;
            if (at(SOUND, sound(w), "N:")) nouns++;
        }
        return verbs >= 1 && verbs + nouns >= 2 && !VERB_HEADS.contains(first);
    }

    private static final Pattern GLUE = Pattern.compile("^([a-z]{2,}?)(karo|kardo|karna|kariye|kar|kholo|chalao|lagao|cardo|karthu|karu)$");

    static List<String> unglue(String word) {
        List<String> same = Arrays.asList(word);
        if (EXACT.containsKey(word) || STRONG.contains(word) || word.length() < 6) return same;
        Matcher m = GLUE.matcher(word);
        if (!m.find()) return same;
        String head = m.group(1), tail = m.group(2);
        tail = tail.equals("cardo") || tail.equals("karthu") ? "kardo" : tail.equals("karu") ? "karo" : tail;
        for (String v : new String[]{"kam", "band", "bandh", "khol", "tez"})
            if (head.endsWith(v) && head.length() > v.length() + 2) return Arrays.asList(head.substring(0, head.length() - v.length()), v, tail);
        if (at(EXACT, head, "V:", "E:", "N:") || at(SOUND, sound(head), "V:", "E:")) return Arrays.asList(head, tail);
        return same;
    }

    private static final class Tok {
        final String text; String tag; final int num;
        Tok(String text, String tag, int num) { this.text = text; this.tag = tag; this.num = num; }
        String name() { return tag.startsWith("E:") || tag.startsWith("N:") ? tag.substring(2) : text; }
    }

    private static Tok tag(String w, boolean fuzzy) {
        w = w.toLowerCase();
        if (w.matches("\\d{1,6}")) return new Tok(w, "NUM", Integer.parseInt(w));
        boolean amb = w.equals("do") || w.equals("ek");
        if (EXACT.containsKey(w) && !amb) return new Tok(w, EXACT.get(w), 0);
        if (FRACTIONS.containsKey(w)) return new Tok(w, "FRAC", FRACTIONS.get(w));
        if (NUMBERS.containsKey(w)) return new Tok(w, amb ? "NUM?" : "NUM", NUMBERS.get(w));
        String key = sound(w);
        if (w.length() > 3 || fuzzy) {
            if (NUM_SOUND.containsKey(key) && key.length() > 2 && !SOUND.containsKey(key)) return new Tok(w, "NUM", NUM_SOUND.get(key));
            if (SOUND.containsKey(key) && (key.length() > 2 || fuzzy)) return new Tok(w, SOUND.get(key), 0);
        }
        if (fuzzy && key.length() >= 3) {
            Set<String> all = new HashSet<>(SOUND.keySet());
            all.addAll(NUM_SOUND.keySet());
            String hit = Text.closest(key, all, 0.74);
            if (hit != null) return SOUND.containsKey(hit) ? new Tok(w, SOUND.get(hit), 0) : new Tok(w, "NUM", NUM_SOUND.get(hit));
        }
        return new Tok(w, "", 0);
    }

    private static final Pattern SPLIT = Text.p("\\s*(?:[.;!?\\u0964]+\\s*|,\\s+|\\s&\\s|\\b(?:aur|phir|fir|uske baad|iske baad|and then|and|then)\\b|(?<=\\s)(?:और|फिर|उसके बाद)(?=\\s))\\s*");

    static String translate(String text) {
        if (!isHindi(text)) return null;
        boolean deva = DEVA.matcher(text).find();
        List<String> words = new ArrayList<>(Arrays.asList(text.trim().split("\\s+")));
        while (words.size() > 1 && Wake.isName(words.get(0))) words.remove(0);
        text = String.join(" ", words);
        List<String> parts = new ArrayList<>();
        for (String p : SPLIT.split(text)) {
            if (Text.strip(p, " ,.").isEmpty()) continue;
            String prev = parts.isEmpty() ? null : parts.get(parts.size() - 1);
            boolean join = prev != null && prev.split("\\s+").length <= 2 && tag(p.trim().split("\\s+")[0], false).tag.startsWith("V:");
            if (join) for (String w : prev.split("\\s+")) { String t = tag(w, false).tag; if (t.startsWith("V:") || t.equals("K")) join = false; }
            if (join) parts.set(parts.size() - 1, prev + " " + p); else parts.add(p);
        }
        List<String> out = new ArrayList<>();
        for (String p : parts) {
            String e = clause(p, deva);
            if (e == null) { if (deva || isHindi(p)) return null; e = p.trim(); }
            if (e.equals(NEGATED)) return NEGATED;
            out.add(e);
        }
        return out.isEmpty() ? null : String.join(" and ", out);
    }

    private static String clause(String part, boolean deva) {
        List<Tok> toks = new ArrayList<>();
        Matcher m = Pattern.compile("[A-Za-z0-9.']+").matcher(romanise(part));
        boolean fuzzy = DEVA.matcher(part).find();
        while (m.find()) for (String w : unglue(Text.strip(m.group().toLowerCase(), ".'"))) if (!w.isEmpty()) toks.add(tag(w, fuzzy));
        for (int i = 0; i < toks.size(); i++) {                 // "kar do" is one verb, "do ghante" is two hours
            Tok t = toks.get(i);
            if (t.tag.equals("NUM?")) {
                String nx = i + 1 < toks.size() ? toks.get(i + 1).tag : "";
                t.tag = nx.equals("N:minute") || nx.equals("N:hour") || nx.equals("E:tab") ? "NUM" : t.text.equals("do") ? "D" : "X:fill";
            } else if ((t.text.equals("de") || t.text.equals("dena")) && i > 0 && (toks.get(i - 1).tag.startsWith("V:") || toks.get(i - 1).tag.equals("K"))) t.tag = "D";
            else if (Text.set("tak|sirf|bas|phirse").contains(t.text)) t.tag = "X:fill";
        }
        if (toks.isEmpty()) return null;
        Set<String> tags = new HashSet<>(), texts = new HashSet<>();
        for (Tok t : toks) { tags.add(t.tag); texts.add(t.text); }
        String verb = null;
        for (Tok t : toks) if (t.tag.startsWith("V:")) verb = t.tag.substring(2);
        boolean did = tags.contains("K") || tags.contains("D");
        Tok eng = null, loan = null;
        for (Tok t : toks) {
            if (Text.set("E:search|E:open|E:close|E:play|E:start|E:block|E:unblock|E:mute|E:pause|E:type|E:next").contains(t.tag)) eng = t;
            if (loan == null && Text.set("skip|cancel|restart|lock|minimize|maximize|refresh|delete|save|copy|paste|unmute|resume|call").contains(t.text)) loan = t;
        }
        if (eng != null && (did || verb == null || verb.equals("put"))) { verb = eng.tag.substring(2); eng.tag = "USED"; }
        if (loan != null && did) { verb = loan.text; loan.tag = "USED"; }
        if (tags.contains("NEG") && (verb != null || did)) return NEGATED;
        String v = verb == null ? "" : verb;
        Integer minutes = null, number = null;
        for (int i = 0; i < toks.size(); i++) {
            Tok t = toks.get(i);
            String nx = i + 1 < toks.size() ? toks.get(i + 1).tag : "";
            if (t.tag.equals("NUM") && number == null) number = t.num;
            if (t.tag.equals("FRAC") && nx.equals("N:hour")) minutes = t.num;
            else if (t.tag.equals("NUM") && nx.equals("N:hour")) minutes = (minutes == null ? 0 : minutes) + t.num * 60;
            else if (t.tag.equals("NUM") && nx.equals("N:minute")) minutes = (minutes == null ? 0 : minutes) + t.num;
        }
        String place = null, engine = null;
        for (int i = 0; i + 1 < toks.size(); i++) {
            Tok t = toks.get(i);
            String nx = toks.get(i + 1).tag;
            if (!nx.equals("P:in") && !nx.equals("P:on")) continue;
            if (Text.set("brave|chrome|edge|firefox").contains(t.name())) { place = t.name(); t.tag = "USED"; }
            else if (Text.set("youtube|google|amazon|flipkart|wikipedia|bing|reddit|maps").contains(t.name())) { engine = t.name(); t.tag = "USED"; }
        }
        String on = (engine != null ? " on " + engine : "") + (place != null ? " in " + place : "");

        if ((tags.contains("N:time") && tags.contains("Q")) || (texts.contains("time") && (tags.contains("Q") || v.equals("tell") || v.equals("see")))) return "what time is it";
        if (tags.contains("N:date") || (tags.contains("N:day") && (tags.contains("Q") || tags.contains("N:today")))) return "what is the date today";
        if (tags.contains("N:weather") || texts.contains("weather")) {
            String extra = rest(toks, true, false, "weather");
            String when = tags.contains("N:tomorrow") ? " tomorrow" : tags.contains("N:today") && verb == null ? " today" : "";
            return "search weather" + (extra.isEmpty() ? "" : " in " + extra) + when + on;
        }
        if (tags.contains("N:memory") && (v.equals("remind") || did)) {
            String what = rest(toks, false, true, "baad|yaad|peene|karne");
            return "remind me in " + (minutes == null ? 10 : minutes) + " minutes to " + (what.isEmpty() ? "check this" : what);
        }
        if (tags.contains("E:timer") || tags.contains("E:focus") || tags.contains("E:pomodoro")) {
            if (v.equals("close") || v.equals("remove") || v.equals("cancel") || (v.equals("stop") && !tags.contains("E:timer"))) return "end focus";
            if (v.equals("stop") || v.equals("pause")) return "pause the timer";
            if (tags.contains("Q") || texts.contains("bacha") || texts.contains("baaki") || texts.contains("baki")) return "how much time is left";
            if (tags.contains("E:pomodoro")) return "start a pomodoro";
            if (minutes != null || v.equals("put") || v.equals("start") || v.equals("play") || did) return "start a " + (minutes == null ? 25 : minutes) + " minute focus timer";
        }
        if (minutes != null && (v.equals("put") || v.equals("start")) && rest(toks, true, false, "").isEmpty()) return "start a " + minutes + " minute focus timer";
        if (tags.contains("N:volume") || tags.contains("E:volume") || texts.contains("sound")) {
            if (number != null && !v.equals("up") && !v.equals("down")) return "set volume to " + number;
            if (v.equals("up") || v.equals("down")) return "volume " + v + (number != null ? " by " + number : "");
            if (v.equals("close") || v.equals("stop") || v.equals("mute")) return "mute";
            return null;
        }
        if (v.equals("mute") || v.equals("unmute")) return v;
        if (tags.contains("N:song") || tags.contains("E:music") || (tags.contains("E:video") && (tags.contains("N:next") || tags.contains("N:previous") || tags.contains("E:next")))) {
            if (tags.contains("N:next") || tags.contains("E:next") || v.equals("next") || v.equals("skip")) return "next song";
            if (tags.contains("N:previous")) return "previous song";
            if (v.equals("stop") || v.equals("close") || v.equals("pause")) return "pause music";
            if (v.equals("play") || v.equals("put") || v.equals("start") || v.equals("see")) {
                String who = rest(toks, true, false, "");
                return "play " + (who.isEmpty() ? "popular hindi " : who + " ") + "songs on youtube";
            }
            return v.equals("resume") ? "play music" : null;
        }
        if (tags.contains("E:pc")) {
            if (v.equals("close") || v.equals("stop")) return "shut down the pc";
            if (v.equals("restart") || v.equals("lock")) return v + " the pc";
        }
        if (tags.contains("E:screenshot")) return "take a screenshot";
        if (tags.contains("E:profile")) {
            String nth = tags.contains("N:second") ? "second" : tags.contains("N:third") ? "third" : tags.contains("N:first") ? "first" : null;
            return nth != null ? "open the " + nth + " profile" : number != null ? "open profile " + number : null;
        }
        if (tags.contains("E:tab")) {
            if (v.equals("close") || v.equals("remove")) {
                String what = rest(toks, true, false, "tab|tabs|tap");
                String head = toks.get(0).text;
                if (tags.contains("N:all") || (deva && (head.startsWith("yaar") || head.startsWith("saar")))) return "close all " + (what.isEmpty() ? "" : what + " ") + "tabs";
                if (number != null && number > 1) return "close " + number + " tabs";
                return what.isEmpty() ? "close this tab" : "close the " + what + " tab";
            }
            if (tags.contains("N:new") || ((v.equals("open") || v.equals("start")) && rest(toks, true, false, "tab").isEmpty())) return "open a new tab" + (place != null ? " in " + place : "");
            if (tags.contains("N:next") || tags.contains("E:next")) return "next tab";
            if (tags.contains("N:previous")) return "previous tab";
        }
        if (tags.contains("N:all") && v.equals("close") && rest(toks, true, false, "").isEmpty()) return "close everything";
        String thing = rest(toks, false, false, "");
        if (v.equals("block") || v.equals("unblock") || v.equals("call")) return thing.isEmpty() ? null : v + " " + thing;
        if (v.equals("search")) return thing.isEmpty() ? null : "search " + thing + on;
        if (v.equals("type")) {
            Matcher s = Text.p("^(.*?)\\s*(?:\\b(?:likho|likh|likhna|type)\\b|लिखो|टाइप)").matcher(part);
            return s.find() && !s.group(1).trim().isEmpty() ? "type " + s.group(1).trim() : null;
        }
        if (v.equals("play") || (v.equals("see") && ("youtube".equals(engine) || tags.contains("E:video")))) {
            if (v.equals("play") && (Text.set("notepad|calculator|chrome|brave|paint").contains(thing) || Grammar.SITES.containsKey(thing))) return "open " + thing;
            return thing.isEmpty() ? null : "play " + thing + " on youtube";
        }
        if (v.equals("see") && !thing.isEmpty()) return engine != null ? "search " + thing + on : "open " + thing;
        if ((v.equals("open") || v.equals("start") || v.equals("put")) && !thing.isEmpty()) return "open " + thing + (place != null ? " in " + place : "");
        if (v.equals("open") && engine != null) return "open " + engine;
        if (v.equals("go") && (!thing.isEmpty() || engine != null)) return "open " + (thing.isEmpty() ? engine : thing);
        if (v.equals("close") || v.equals("remove") || v.equals("delete"))
            return !thing.isEmpty() ? "close " + thing : tags.contains("N:this") || tags.contains("N:that") ? "close it" : null;
        if (v.equals("minimize") || v.equals("maximize")) return v + " " + (thing.isEmpty() ? "this" : thing);
        if (Text.set("refresh|save|copy|paste|skip|cancel").contains(v)) return v;
        if (v.equals("restart") || v.equals("lock")) return v + " the pc";
        if ((v.equals("stop") || v.equals("pause")) && thing.isEmpty()) return "pause music";
        return null;
    }

    private static String rest(List<Tok> toks, boolean dropNouns, boolean keepNouns, String drop) {
        Set<String> gone = Text.set(drop);
        List<String> words = new ArrayList<>();
        for (Tok t : toks) {
            String name = t.name();
            if (!drop.isEmpty() && (gone.contains(name) || gone.contains(t.text))) continue;
            if (Text.set("USED|K|D|NEG|Q|J|FRAC").contains(t.tag) || t.tag.startsWith("V:") || t.tag.startsWith("P:") || t.tag.startsWith("X:")) continue;
            if (t.tag.equals("NUM") && (dropNouns || keepNouns)) continue;
            if (t.tag.startsWith("N:")) {
                if (keepNouns && !Text.set("minute|hour|memory").contains(name)) { words.add(name); continue; }
                if (dropNouns || Text.set("this|that|all|thing|minute|hour").contains(name)) continue;
                words.add(name.equals("film") ? "movie" : name);
                continue;
            }
            words.add(name);
        }
        return String.join(" ", words).trim();
    }
}
