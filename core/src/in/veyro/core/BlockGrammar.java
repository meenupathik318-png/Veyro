package in.veyro.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * "Block Instagram ..." with all the things people add to it: for an hour, until six, after 20 minutes a day, at night, while I study, on my phone,
 * and start a focus session. What it can't make sense of is left to the AI (an empty list). It never guesses: "block" must not end up as "unblock".
 */
final class BlockGrammar {
    private BlockGrammar() {}
    private static final String
            LEN = Everyday.MANY + " ?(?:min\\w*|h(?:ou)?rs?|gh\\w*)",
            MARK = "(?:baje|bje|am|pm|a\\.m\\.?|p\\.m\\.?|o'?clock)",
            BARE = "(?:(?:sadhe|saadhe|sava|sawa|paune|half past|quarter past|quarter to) )?(?:" + Everyday.HOUR + ")(?:[.:]\\d{2})?",
            SURE = "(?:(?:" + Everyday.PART + ") (?:ko |ke |me |mein )?" + BARE + "(?: ?" + MARK + ")?|" + BARE + " ?" + MARK + "(?: (?:ke |in the |at )?(?:" + Everyday.PART + "))?|" + BARE + " (?:in the |at )(?:" + Everyday.PART + "))",
            CLOCK = "(?:" + SURE + "|" + BARE + ")",
            EACH = "(?: (?:(?:a|per|every|each) (?:day|night)|daily|everyday|everynight|in a day|roz|har roz|har din))",
            ENDLESS = "(?:(?:(?:instagram|youtube|insta|yt|facebook|fb)(?:'s)? )?(?:reels?|shorts?)|instagram|insta|short videos?|scrolling|social media)",
            ONLY = "(?:only |just |max(?:imum)? |at most |up ?to |sirf |bas )";

    private static final Pattern
            SKIP = Text.p("^(?:it|this|that|them|him|her|isko|usko|ise|use|inko|unko|yeh?|woh?|one|all)$|^(?:list|mode|settings?|page)$|.*\\bchannels?\\b.*|.*\\b(?:mat|nahi|nahin|na|not|never)\\b.*"),
            THAT = Text.p("^(?:it|this|that|them|isko|usko|ise|use|inko|unko|yeh?|woh?) (?:one|app|game|site|website|for|until|till|after|at|from|while|when|too|also|now)\\b.*$"),
            ASKS = Text.p(".*\\b(?:videos?|permissions?|settings?|access|mic|microphone|camera|location|restricted)\\b.*"),
            EXCEPT = Text.p(".*\\b(?:except|but|other than|apart from|chhod\\w*|chod ?kar|ke alawa|ke siwa)\\b.*"),
            LET_HI = Text.p("^(?:(?:roz|din|ek din|daily|har din)(?: me| mein| ke| ka)? )?" + ONLY + "*(?<n>" + LEN + ") (?:hi |tak |ki |ka |ke liye )*" + ENDLESS + " (?:hi )?(?:ko )?(?:chalne|chalane|dekhne|use karne|kholne|khulne) (?:dena|do)$"),
            LET = Text.p("^(?<x>.+?)(?: ko)? (?:(?:roz|din|ek din|daily|har din)(?: me| mein| ke| ka)? )?" + ONLY + "*(?<n>" + LEN + ") (?:hi |tak |ke liye )*(?:chalne|chalane|dekhne|use karne|kholne|khulne) (?:dena|do)$"),
            LIMIT = Text.p("^(?:(?:only )?(?:allow|give|let)(?: me)?(?: to)?(?: (?:watch|use|scroll|see|have|open))? )?" + ONLY + "*(?<n>" + LEN + ")(?: of| for| ki| ka)? " + ENDLESS + EACH + "?$"
                    + "|^(?:only )?(?:let me|allow me to|i (?:only )?(?:should|want to|wanna|can|may|will)(?: only)?) (?:only |just )?(?:watch|use|scroll|open|see|be on|go on) (?:only )?" + ENDLESS + " (?:for )?" + ONLY + "*(?<m>" + LEN + ")" + EACH + "$"
                    + "|^(?:allow |limit |set )?(?:my |the )?" + ENDLESS + "(?: (?:time|limit|usage))?(?: to| for| at)? " + ONLY + "+(?<o>" + LEN + ")" + EACH + "?$"
                    + "|^(?:allow |limit |set )?(?:my |the )?" + ENDLESS + "(?: (?:time|limit|usage))?(?: to| for| at)? (?<p>" + LEN + ")" + EACH + "$"),
            WHAT = Text.p("^(?:(?<u>unblock|allow)|(?<v>block|(?:don'?t|do not|never) let me (?:open|use|watch|see|play|scroll|go on|go to|touch|check)|(?:stop|prevent|keep) me from (?:opening|using|watching|scrolling|playing|going on|going to|seeing|checking)|keep me (?:off|away from|out of)|lock me out of)|(?<c>close|shut|lock|stop)) (?<x>.+)$"
                    + "|^keep (?<k>.+?) (?:blocked|closed|locked|shut)(?<r>(?: .+)?)$"
                    + "|^(?<y>.+?)(?: ko)? (?:(?<z>un ?block|block)|(?<b>band|bandh|lock)) (?:rakho|rakhna|rakh do|" + Everyday.DO + ")(?<q>(?: .+)?)$"),
            BLOCKED = Text.p("^(?:which|what|kaun ?s[aie]|kon ?s[aie]) (?:apps?|games?|sites?|websites?|things)? ?(?:are|is|have (?:i|you)|did (?:i|you)|do i have|hai|hain)? ?(?:blocked|closed|block|band)(?: (?:right now|now|currently|hai|hain|at the moment))?$"),
            VAGUE = Text.p("^(?:(?:some|more|other|another|a few|few|any|an|one|certain|the|some more|a few more|one more|some other) )*(?:apps?|things?|stuff|sites?|websites?|something(?: else)?|more|kuch|kuch apps?|kuch aur)$"),
            LIST = Text.p("^(?:(?:open|show(?: me)?|see|check|read|what(?:'?s| is) (?:on|in)) )?(?:my |the )?block(?:ed)? ?list(?: (?:dikhao|dikha do|dikha|kholo|khol do|batao|bata do|kya hai|me kya hai|mein kya hai))?$"),
            FREE = Text.p("^(?:take|get|delete|remove|cut) (?<a>.+?) (?:off|from|out of) (?:the |my )?block(?:ed)? ?list$|^(?:stop|quit|no more) (?:blocking|closing) (?<b>.+)$|^let me (?:use|open|watch|see|play|go on) (?<c>.+)$"),
            PHONE = Text.p(" (?:on|from|in) (?:my|the|this) (?:whole )?(?:phone|mobile|device)(?= )| (?:mere |apne |is )?(?:phone|mobile) (?:me|mein|se|pe|par|ke|ka|ki)(?= )"),
            SOON = Text.p(" (?:right now|right away|immediately|at once|for me|for now|please|abhi(?: ke liye)?|from now(?: on)?|now|today|aaj|again|as well|completely|fully)(?= )"),
            STUDY = Text.p(" (?:while|when|whenever|if|during|as long as) (?:i(?:'?m| am| will)? )?(?:be )?(?:my |the |a |this |our )?(?:study(?:ing)?|studies|focus(?:s?ing|sed)?|working|learning|reading|revising|doing (?:my )?(?:homework|studies|study|work)|homework|in class|class(?:es)?|exams?|session|round|timer|pomodoro)(?: (?:time|hours?|sessions?|mode|rounds?|timer|is (?:on|running)))?(?: for(?: my| the| a)?(?: \\w+){0,2} (?:exams?|tests?|boards?|finals?|papers?|quiz))?(?= )"
                    + "| for (?:my |the |this |a )?(?:whole )?(?:study(?:ing)?|studies|focus(?:ing)?|session|round|homework|pomodoro)(?: (?:time|session|mode))?(?= )| in (?:my |the )?(?:study|focus) (?:time|mode|session)s?(?= )"
                    + "| (?:until|till) (?:i(?:'?m| am|'?ve| have)? )?(?:done|finish(?:ed)?|complete)(?: (?:with )?(?:my |the |this )?(?:study(?:ing)?|studies|homework|work|session|round|focus|it))?(?= )| (?:until|till) (?:my |the |this )?(?:study|focus|session|round|timer|homework)(?: (?:session|time|timer))? (?:is (?:over|done|finished)|ends?|finishes)(?= )"
                    + "| jab (?:tak )?(?:main|mai|mein|me|hum) (?:padh|pad)\\S*(?: (?!to |toh |tab )\\S+){0,3}(?: (?:to|toh|tab(?: tak)?))?(?= )| (?:padh(?:te|ne) (?:time|waqt|samay|hue|ke time)|padhai (?:ke (?:time|waqt|samay|dauran|liye)|me|mein)|focus (?:me|mein|ke time))(?= )"),
            DAILY = Text.p(" (?:after|past|beyond|if i (?:use|watch|spend|open)(?: it| them)?(?: for)?(?: more than)?|(?:when|once) i(?:'ve| have)? (?:used?|watch(?:ed)?)(?: it| them)?(?: for)?) (?:i (?:use|watch)(?: it| them)? for )?(?<n>" + LEN + ")(?: of (?:use|using(?: it)?|usage|watching(?: it)?|scrolling))?" + EACH + "?(?= )"
                    + "| (?:(?:roz|har din|har roz|din|ek din|daily)(?: me| mein| ke| ka)? )?(?<m>" + LEN + ")(?: ke| k)? (?:baad|bad)(?= )"),
            FOR = Text.p(" for (?:the )?(?:next |about |only |just |exactly |at least |around )*(?<n>" + LEN + ")(?= )| (?:agle )?(?<m>" + LEN + ")(?: ke| k)? (?:liye|tak(?: ke liye)?)(?= )"),
            RANGE = Text.p("(?: (?:daily|every ?day|every night|roz|har din))? (?:(?:from |between )(?<a>" + CLOCK + ") (?:to|till|until|and|-|se) (?<b>" + CLOCK + ")|(?<c>" + SURE + ") (?:to|till|until|-|se) (?<d>" + CLOCK + "))(?: tak)?(?: ke beech)?" + EACH + "?(?= )"),
            UNTIL = Text.p(" (?:until|till|til|up ?to) (?<a>" + CLOCK + ")(?= )| (?<b>" + SURE + ") tak(?= )"),
            LATE = Text.p("(?: (?:daily|every ?day|every night|roz|har din))? (?:(?:after|from|past|starting(?: at| from)?) (?<a>" + CLOCK + ")(?: onwards?| on)?|(?<b>" + SURE + ")(?: ke| k)? (?:baad|bad|se)|at (?<c>" + SURE + ")(?= every| daily| roz))(?: at night)?" + EACH + "?(?= )"),
            NIGHT = Text.p(" (?:at night|in the night|(?:every|each) night|overnight|at bed ?time|before (?:bed|sleep(?:ing)?|i sleep|i go to (?:bed|sleep))|(?:when|while) i(?:'?m| am)? (?:sleep(?:ing)?|(?:going|go) to (?:bed|sleep))|raat (?:ko|me|mein|ke time|bhar)|sote (?:time|waqt|samay))(?= )"),
            ROUND = Text.p(".*\\b(?:focus|study|studying|pomodoro|padh\\w*|session|timer|revise|homework)\\b.*"),
            JOIN = Text.p("(?:,| and| aur| then| phir| also| with)+ "),
            CLOSED = Text.p("^(?<x>.+?) (?:blocked|closed|locked|off)$"),
            OTHER = Text.p(".*\\b(?:calls?|callers?|numbers?|contacts?|sms|messages?|notifications?|senders?|spam|ads?|advertisements?|pop ?ups?|people|person|friends?|him|her|them|someone|log|on (?:whatsapp|instagram|insta|facebook|telegram|snapchat))\\b.*"),
            LOOSE = Text.p(".*\\b(?:if|when|while|whenever|until|till|after|before|because|unless|except|but|from|to|for|at|during|jab|tab|agar|se|tak|baad|ke|ki|ka|ko|kyunki|warna|every|daily|minutes?|hours?|ghant\\w*)\\b.*"),
            KNOWN = Text.p("(?:the )?(?:instagram|insta|youtube|yt|facebook|fb|snapchat|snap|twitter|x|threads|reddit|discord|pinterest|netflix|hotstar|jio ?hotstar|prime video|sharechat|moj|josh|bgmi|pubg|free fire|roblox|minecraft|clash of clans|candy crush|ludo king|subway surfers)"),
            TILL = Text.p("^(?:(?:let'?s|i(?:'?ll| will| want to| wanna| have to| need to)|start|begin|keep) )*(?:to )?(?:a |the |my )?(?:focus|study|studying|focusing|focus session|study session|focus timer|study timer|revise|revising)(?: (?:session|timer))? (?:until|till|til|up ?to) (?<a>" + CLOCK + ")$|^(?<b>" + SURE + ") tak (?:mujhe |main |mai )?(?:focus|padh\\w*|study)(?: .{0,20})?$");

    /** null: nothing to do with blocking. Empty: the AI should have a look. */
    static List<Act> parse(String t, String low, long now) {
        Matcher m = TILL.matcher(low);
        if (m.matches()) { int n = until(m.group("a") != null ? m.group("a") : m.group("b"), now); return n < 1 ? Collections.<Act>emptyList() : Everyday.one("start_focus", "minutes", n); }
        if ((m = LIMIT.matcher(low)).matches()) { int n = Everyday.length(m.group("n") != null ? m.group("n") : m.group("m") != null ? m.group("m") : m.group("o") != null ? m.group("o") : m.group("p")); return n < 1 ? null : Everyday.one("limits", "what", "reels_a_day", "minutes", n); }
        if ((m = LET_HI.matcher(low)).matches() && Everyday.length(m.group("n")) > 0) return Everyday.one("limits", "what", "reels_a_day", "minutes", Everyday.length(m.group("n")));
        if ((m = LET.matcher(low)).matches()) return Everyday.length(m.group("n")) > 0 && Text.p(ENDLESS + "(?: (?:ko|roz|din(?: me| mein)?))*").matcher(m.group("x")).matches() ? Everyday.one("limits", "what", "reels_a_day", "minutes", Everyday.length(m.group("n"))) : Collections.<Act>emptyList();
        if (ROUND.matcher(low).matches()) {                                                 // "start a study session and block Instagram and games", "study for an hour with Instagram blocked"
            Matcher j = JOIN.matcher(t);
            while (j.find()) {
                if (j.start() == 0) continue;
                List<Act> start = round(t.substring(0, j.start()), now);
                if (start == null) continue;
                String rest = t.substring(j.end());
                Matcher c = CLOSED.matcher(rest);
                List<Act> close = c.matches() ? names(c.group("x"), "block") : one(rest, now);
                if (close == null && Everyday.ALL_BLOCK.matcher(rest).matches()) close = Everyday.understood(rest, now);
                if (close == null || close.isEmpty()) continue;
                List<Act> all = new ArrayList<>(start);
                for (Act a : close) if (a.is("block")) all.add(a); else if (!a.is("start_focus")) return Collections.emptyList();
                return all;
            }
        }
        return one(t, now);
    }

    private static List<Act> one(String t, long now) {
        if (LIST.matcher(t).matches() || BLOCKED.matcher(t).matches()) return Everyday.one("show_block_list");
        Matcher m = FREE.matcher(t);
        if (m.matches()) {
            List<Act> l = names(m.group("a") != null ? m.group("a") : m.group("b") != null ? m.group("b") : m.group("c"), "unblock");
            if (l == null || m.group("c") == null) return l;
            for (Act a : l) if (Kinds.of(a.str("name")).isEmpty() && !KNOWN.matcher(a.str("name")).matches()) return null;
            return l.isEmpty() ? null : l;
        }
        if (!(m = WHAT.matcher(t)).matches()) return null;
        boolean off = m.group("u") != null || (m.group("z") != null && m.group("z").toLowerCase(Locale.ROOT).startsWith("un")), loose = m.group("c") != null || m.group("b") != null, lock = "lock".equalsIgnoreCase(m.group("c")) || "lock".equalsIgnoreCase(m.group("b"));
        String thing = m.group("x") != null ? m.group("x") : m.group("k") != null ? m.group("k") + m.group("r") : m.group("y") + m.group("q");
        thing = thing.replaceAll("(?i)(?:,| but| and)+ (?:not|don'?t (?:block|close)|leave) .+$", "");
        if (off) thing = thing.replaceAll("(?i)^me to (?:use|open|watch|see|go on|play) ", "");
        if (off && thing.matches("(?i)me\\b.*")) return Collections.emptyList();
        if (off && ASKS.matcher(thing).matches()) return Collections.emptyList();
        if (THAT.matcher(thing).matches()) return Collections.emptyList();
        if (SKIP.matcher(thing).matches()) return null;
        Cut c = new Cut(thing);
        while (c.out(PHONE)) { }
        while (c.out(SOON)) { }
        int minutes = 0;
        String from = null, to = "06:00";
        boolean daily = false, study = false, odd = false;
        if (c.out(DAILY)) { daily = true; minutes = Everyday.length(c.m.group("n") != null ? c.m.group("n") : c.m.group("m")); odd = minutes < 1; }
        else if (c.out(FOR)) { minutes = Everyday.length(c.m.group("n") != null ? c.m.group("n") : c.m.group("m")); odd = minutes < 1; }
        else if (c.out(RANGE)) {
            Integer a = Everyday.whole(c.m.group("a") != null ? c.m.group("a") : c.m.group("c"), true), b = Everyday.whole(c.m.group("a") != null ? c.m.group("b") : c.m.group("d"), false);
            if (a == null || b == null || !late(a) || b > 11 * 60) odd = true; else { from = Everyday.hhmm(a); to = Everyday.hhmm(b); }
        }
        else if (c.out(UNTIL)) { minutes = until(c.m.group("a") != null ? c.m.group("a") : c.m.group("b"), now); odd = minutes < 1; }
        else if (c.out(LATE)) { Integer a = Everyday.whole(c.m.group("a") != null ? c.m.group("a") : c.m.group("b") != null ? c.m.group("b") : c.m.group("c"), true); if (a == null || !late(a)) odd = true; else from = Everyday.hhmm(a); }
        while (c.out(NIGHT)) if (from == null) from = "22:00";
        while (c.out(STUDY)) study = true;
        while (c.out(SOON)) { }
        boolean more = daily || minutes > 0 || from != null || study || odd;
        if (!more && ((loose && !lock) || Everyday.ALL_BLOCK.matcher(t).matches() || Everyday.NO_BLOCK.matcher(t).matches())) return null;      // "close Chrome" is something else
        List<Act> close = null;
        if (more && !off && EXCEPT.matcher(c.s).matches()) {                                // "block everything except WhatsApp for an hour"
            for (String x : new String[]{"block " + c.s.trim(), c.s.trim() + " block karo"}) if (Everyday.ALL_BLOCK.matcher(x).matches()) { close = Everyday.understood(x, now); break; }
            if (close == null || close.isEmpty()) return Collections.emptyList();
        }
        if (VAGUE.matcher(c.s.trim()).matches()) return loose ? null : off ? Everyday.one("show_block_list") : Collections.singletonList(new Act("block", "name", ""));      // "block some apps": which ones?
        List<Act> start = null;
        List<String> names = new ArrayList<>();
        for (String p : close != null ? Collections.singletonList("everything") : Kinds.parts(c.s)) {
            List<Act> r = ROUND.matcher(p).matches() ? round(p, now) : null;                // "... and start studying"
            if (r != null) { start = r; continue; }
            names.add(p);
        }
        if (names.isEmpty()) return null;
        if (close == null) close = names(String.join(", ", names), off ? "unblock" : "block");
        if (loose) for (String p : names) if (Kinds.of(p).isEmpty() && !KNOWN.matcher(p).matches()) return daily || minutes > 0 ? Collections.<Act>emptyList() : null;
        if (close == null || odd || close.isEmpty()) return Collections.emptyList();
        if (off) return minutes > 0 || from != null || start != null ? Collections.<Act>emptyList() : close;
        List<Act> out = new ArrayList<>();
        if (daily) {
            for (String p : names) if (!Text.p(ENDLESS).matcher(p).matches()) return Collections.emptyList();       // only for apps without an end
            return Everyday.one("limits", "what", "reels_a_day", "minutes", minutes);
        }
        if (from != null) {                                                                 // at night everything distracting closes, and what's on your list
            for (int i = 0; i < names.size(); i++) if (Kinds.of(names.get(i)).isEmpty() && !KNOWN.matcher(names.get(i)).matches()) out.add(close.get(i));
            out.addAll(Everyday.one("limits", "what", "sleep", "on", true, "from", from, "to", to));
            return out;
        }
        if (minutes > 0) out.add(new Act("start_focus", "minutes", minutes, "keep", true)); else if (start != null) out.addAll(start);
        out.addAll(close);
        return out;
    }

    private static final Pattern
            LEAD = Text.p("^(?:(?:just|only|please|close|block|also|and|maybe|umm?|uh+|hmm+|ok(?:ay)?|yes|yeah|yep|haan|sirf|bas|well|so|i think|let'?s say|you can (?:close|block)|(?:i want (?:you )?to|can you|could you) (?:close|block)|hey veyro|veyro)[, ]+)+"),
            TRAIL = Text.p("(?:[, ]+(?:please|only|bhi|hi|too|also|as well|for now|is enough|will do|(?:ko )?(?:band|block|close) " + Everyday.DO + "|bas))+$"),
            NOTHING = Text.p("^(?:no|nope|nah|no thanks?|no thank you|nothing|nothing(?: else| now| for now)?|none|none of them|not now|skip|skip it|leave it|don'?t(?: block| close)?(?: anything)?|kuch nahi|kuch nahin|nahi|nahin|rehne do|mat karo|koi nahi|i(?:'?m| am) (?:fine|good|okay))$");
    /** What was said after "What should I close?". Null: that was something else. Empty: nothing. */
    static List<Act> answer(String said, long now) {
        String t = Text.strip(Everyday.latin(said).replaceAll("[.!?]+", " ").replaceAll("\\s+", " "), " ,");
        if (t.isEmpty() || t.split(" ").length > 18) return null;
        if (NOTHING.matcher(t.replace(",", "")).matches()) return Collections.emptyList();
        t = TRAIL.matcher(LEAD.matcher(t).replaceFirst("")).replaceFirst("").trim();
        if (t.isEmpty()) return null;
        List<Act> l = Everyday.ALL_BLOCK.matcher("block " + t).matches() ? Everyday.understood("block " + t, now) : one("block " + t, now);
        if (l == null || l.isEmpty()) return null;
        for (Act a : l) if (!a.is("block", "unblock", "start_focus") || a.str("name").split(" ").length > 4) return null;
        return l;
    }

    /** null when there's no name in it, empty when it isn't about apps or there's more to it than names. */
    private static List<Act> names(String said, String tool) {
        List<Act> l = new ArrayList<>();
        for (String p : Kinds.parts(said)) {
            String x = p.replaceAll("(?i)^(?:(?:the|my|this) )?(?:apps?|web ?sites?|sites?|games?) (?:called |named |like )", "").replaceAll("(?i)^(?:(?:the|my) )?web ?sites? ", "").trim();
            if (Kinds.of(x).isEmpty()) x = x.replaceAll("(?i)^(?:the|my) ", "").replaceAll("(?i) (?:apps?|web ?sites?|ko|wala|wale|wali)$", "").trim();
            if (x.isEmpty()) continue;
            if (x.matches("(?i)(?:my |the )?(?:phone|mobile)")) x = "everything";                // "don't let me use my phone"
            if (x.split(" ").length > 5 || (Kinds.of(x).isEmpty() && (OTHER.matcher(x).matches() || LOOSE.matcher(x).matches()))) return Collections.emptyList();
            l.add(new Act(tool, "name", x));
        }
        return l.isEmpty() ? null : l.size() > 10 ? Collections.<Act>emptyList() : l;
    }

    /** "start a focus session", "study for an hour", "1 ghanta padhna hai": the start of one round, or null. */
    private static List<Act> round(String s, long now) {
        s = Text.strip(s, " ,.");
        if (!ROUND.matcher(s).matches() || Text.p(".*\\b(?:block|unblock|band|lock)\\b.*").matcher(s).matches()) return null;
        List<Act> l = Everyday.understood(s, now);
        if (l == null) l = Grammar.parse(s);
        if (l == null || l.isEmpty()) { String h = Hinglish.translate(s); if (h != null) l = Grammar.parse(h); }
        return l != null && l.size() == 1 && l.get(0).is("start_focus", "start_pomodoro", "focus_preset") ? l : null;
    }

    private static boolean late(int minute) { return minute >= 18 * 60 || minute <= 4 * 60; }

    /** Minutes from now until "6", "6 pm", "shaam 6 baje"; 0 when that's no time, or more than eight hours away. */
    static int until(String clock, long now) {
        clock = clock.trim();
        Everyday.At a = Everyday.at(clock.matches("(?i)" + BARE) ? clock + " baje" : clock);
        if (a == null) return 0;
        java.util.Calendar c = java.util.Calendar.getInstance();
        c.setTimeInMillis(now);
        int t = c.get(java.util.Calendar.HOUR_OF_DAY) * 60 + c.get(java.util.Calendar.MINUTE), d = (a.minute - t + 1440) % 1440;
        if (!a.sure) d = Math.min(d == 0 ? 1440 : d, (a.minute + 720 - t + 1440) % 1440 == 0 ? 1440 : (a.minute + 720 - t + 1440) % 1440);
        return d > 480 ? 0 : d;
    }

    /** Takes things out of a sentence and remembers what it took. */
    private static final class Cut {
        String s; Matcher m;
        Cut(String s) { this.s = " " + s.trim() + " "; }
        boolean out(Pattern p) {
            m = p.matcher(s);
            if (!m.find()) return false;
            s = (" " + s.substring(0, m.start()) + " " + s.substring(m.end()) + " ").replaceAll("\\s+", " ").replaceAll(" (?:ko|,)+ $", " ");
            return true;
        }
    }
}
