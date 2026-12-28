package in.veyro.core;

import java.util.Calendar;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** The study things you can say without any AI: quizzes, doubts, homework, exams, limits. Hindi and Hinglish too. */
final class StudyGrammar {
    private StudyGrammar() {}
    private static final String DUR = "(?:\\s+(?:for|ke liye)?\\s*(\\d{1,3}|half an|an|one|two|three)\\s*(min(?:ute)?s?|hours?|ghante?|मिनट|घंटे?)(?: ke liye| के लिए)?)?";
    private static final Pattern
            FOCUS = Text.p("(?:ab |now )?(?:(\\d{1,3}|ek|do|एक|दो) ?(min(?:ute)?s?|ghante?|मिनट|घंटे?) )?(?:mujhe |mereko |main |chalo |मुझे |चलो )?(?:(?:padhna|padna|padhai karn[ia]|padhai|study karn[ia]) (?:hai|he|h|shuru karo|shuru kar do|shuru karte hain|start karo|start kar do|start karte hain)|(?:study|focus|padhai) (?:mode |session |timer )?(?:shuru|start|chalu|on|laga(?:o| do)?) ?(?:karo|kar do|kardo|kar|do)?|(?:open|start|begin) padhai|पढ़ना है|पढ़ाई करनी है|पढ़ाई शुरू (?:करो|कर दो|करते हैं))"),
            LONGER = Text.p("(?:add|give me|extend(?: it| the timer| focus)? by|aur|another) (\\d{1,3}|five|ten)(?: more| extra)? ?min(?:ute)?s?(?: more| extra| to (?:the |my )?(?:timer|focus|session)| aur| do| de do)?|(\\d{1,3}|five|ten) (?:more|extra) ?min(?:ute)?s?(?: please)?|(\\d{1,3}|five|ten) min(?:ute)?s? (?:more|extra|aur)(?: do| de do)?"),
            QUIZ = Text.p("(?:start (?:a |the )?|let'?s do (?:a |the )?)?(?:quiz(?: me)?|revision(?: quiz)?|revise|ask me (?:some )?questions?|test my revision|mujhse (?:questions?|sawaal) (?:pucho|puchho)|मुझसे सवाल पूछो)(?: (?:on|about|from|in|for) (?<x>.+))?"),
            DAILY = Text.p("(?:start |do |let'?s do )?(?:my |the |today'?s )?(?:daily (?:five|5|questions?|quiz)|five questions?(?: for today)?|aaj ke (?:sawaal|questions?))"),
            TEACH = Text.p("(?:start )?teach (?:it|this|that) back|(?:i want to|let me|can i|main) (?:explain|teach)(?: you)? (?<x>.+)|(?:start )?teach.?back(?: mode)?(?: (?:on|about) (?<y>.+))?"),
            HELP = Text.p("(?:help me with |help (?:with )?|i need help with )(?:my |this |some )?(?:homework|sum|question|problem)(?: (?:on|about|in) (?<x>.+))?|homework help|(?:help )?(?:me )?with (?:my |this )?homework"),
            NONE = Text.p("(?:i (?:have|got) |there(?:'?s| is) )?no homework(?: today| for tomorrow)?|(?:aaj )?(?:koi )?homework nahi(?: hai| mila)?"),
            TALK = Text.p("(?:let'?s |i want to )?practi[sc]e (?:my )?(?:speaking )?(?<x>english|hindi|spanish|french|german|japanese|korean|sanskrit)(?: (?:speaking|conversation|with me))?|(?:start )?language practice(?: in (?<y>\\w+))?|(?:speak|talk) (?<z>english|hindi|french|german|spanish) with me(?: for practice)?"),
            DOUBT = Text.p("(?:i have (?:a |one )?|add (?:a |this |my )?|save (?:a |this )?|note (?:a |this )?|mera ek |mujhe ek |new )?doubt(?: hai)?(?: (?:in my|to my|to the) doubt ?box)?\\s*(?:[:,-]|about|that|in|ki)?\\s*(?<x>.+)|add (?<y>.+) to (?:my |the )?doubt ?box"),
            DOUBTS = Text.p("(?:open |show |what are |what'?s in |list |clear |go through )?(?:me )?(?:my |the )?doubt(?:s| ?box)(?: list)?"),
            WORK = Text.p("(?:what(?:'?s| is)|show(?: me)?|list|do i have(?: any)?|what)(?: my| the| any)? homework(?: do i have| is (?:left|due|there))?(?: (?:today|for tomorrow|left|due))?|homework kya hai|mera homework(?: kya hai)?|homework"),
            DONE = Text.p("(?:i(?:'?ve| have)? |i'?m )?(?:done|finished|did|completed?|ho gaya)(?: with)?(?: my| the)? (?<x>.*?) ?homework|(?:my )?(?<y>.+?) homework (?:is )?(?:done|finished|ho gaya|complete)"),
            ADD = Text.p("(?:add |note |new |i (?:have|got) |mujhe )?(?:the |my |a )?(?:(?<s>\\p{L}+) )?homework(?: mila hai)?(?:\\s*[:,-]\\s*|\\s+(?:is |in |to |that )?)(?<x>.+)"),
            YT = Text.p("(?:open |start |search )?study (?:youtube|yt)(?: (?:for|and search(?: for)?) (?<x>.+))?|search (?<y>.+) (?:on|in) study (?:youtube|yt)"),
            CHANNEL = Text.p("(?:(?<x>.+?) (?:is|ek)|this is|yeh?|it'?s) (?:a |my )?(?:study|studying|padhai ka|teaching|educational) channel(?: hai)?|(?:allow|add) (?<y>.+?) (?:as|to) (?:a |my )?study channels?"),
            MOCK = Text.p("(?:give me |start |make |take |i want )?(?:a |an )?(?:(?<n>\\d{1,2}) questions? )?(?:mock |practice |timed )?test(?: me)? (?:on|about|of|for|in) (?<x>.+)"),
            VIDEO = Text.p("(?:make |write |turn (?:this |the )?video into |give me )?(?:the )?(?:notes|questions)(?: and questions)? (?:from|of|for) (?:this |the |that )?(?:video|lecture)|(?:turn|make) (?:this |the )?video in(?:to)? (?:notes|questions)|video (?:to )?notes"),
            REELS = Text.p("(?:limit|only|set|allow|keep)?(?: my)? ?(?:reels?|shorts?|instagram|scrolling)(?: limit)?(?: to| for| at)? (\\d{1,3}) ?min(?:ute)?s?(?: (?:a|per|every|each) day| daily)?|(?:limit |only |allow |give me )?(\\d{1,3}) ?min(?:ute)?s? (?:of |for )?(?:reels?|shorts?|scrolling)(?: (?:a|per|every|each) day| daily)?"),
            NOREELS = Text.p("(?:remove|no|turn off|stop|end|switch off)(?: the| my)? (?:reels?|shorts?) limits?"),
            EARN = Text.p("(?:(?<off>turn off|stop|end|switch off|don'?t)|start|turn on|let me|i want to|switch on)? ?(?:earn(?:ing)?(?: my| the)? (?:reels?|shorts?|screen ?time)|earned reels)(?: mode)?(?: (?<o>on|off))?"),
            SLEEP = Text.p("(?:set |start |turn on )?(?:my )?(?:sleep|bed ?time|night)(?: mode| time)?(?: is)?(?: from| at| after)? (?<a>.+?)(?: (?:to|till|until|se|-) (?<b>.+?))?(?: tak)?"),
            NOSLEEP = Text.p("(?:turn off|stop|end|cancel|remove|switch off|no)(?: the| my)? (?:sleep|bed ?time|night)(?: mode| time)?"),
            PLAN = Text.p("(?:show|open|make|what(?:'?s| is)|tell me)?(?: me)?(?: my| a| the)? ?(?:exam|study) (?:plan|schedule|time ?table)|(?:what should i|what do i|what to) study (?:today|now)|aaj kya padhna hai|exams?|(?:when is|when are|when'?s) my exams?"),
            JOIN = Text.p("(?:join|join (?:my friend|the round|with code|code)|code)(?: with)?[: ]+(?<x>[a-z0-9][a-z0-9 -]{6,20})"),
            MATE = Text.p("(?:(?:i want to |let'?s |start )?(?:study|focus|padhai)(?:ing)? (?:together |along )?with (?:a |my )?(?:friend|dost)(?: (?<a>\\p{Lu}[\\p{L}]+))?|(?:i want to |let'?s )?study (?:together )?with (?<b>\\p{Lu}[\\p{L}]+)|invite (?:a |my )?friend(?: to study)?|dost ke saath padhai? ?(?:karni hai|karo)?)(?: for (?<n>\\d{1,3}) ?min(?:ute)?s?)?"),
            KLASS = Text.p("(?:start |turn on |set )?(?:my )?(?:class|school|lecture|college) mode(?: on)?(?: (?:for )?(?<n>\\d{1,3}) ?(?<u>min(?:ute)?s?|hours?))?(?: (?:every |on )?(?<d>(?:mon|tues?|wednes|thurs?|fri|satur|sun)days?(?:(?: to |-| and |, ?)(?:(?:mon|tues?|wednes|thurs?|fri|satur|sun)days?))*|weekdays?|(?:every )?day|daily))?(?: from (?<a>.+?) (?:to|till|until) (?<b>.+)|(?: until| till| to) (?<c>.+))?|i(?:'?m| am) (?:in|at) (?:a |my )?(?:class|school|lecture)(?: (?:until|till) (?<e>.+)| for (?<f>\\d{1,3}) ?(?<g>min(?:ute)?s?|hours?))?"),
            CALENDAR = Text.p("(?:put|add|save) (?:my |the )?(?:exam |study )?(?:plan|schedule|exams?|time ?table) (?:in|into|to|on) (?:my |the |google )*calendar"),
            SEND = Text.p("(?:put|send|share|copy|paste) (?:my |the )?(?:exam |study )?(?:plan|schedule|time ?table) (?:in|into|to|on|over) whats ?app(?: (?:to|for|of) (?<x>.+))?|send (?<y>.+?) (?:my |the )(?:exam |study )?(?:plan|schedule|time ?table)(?: on whats ?app)?");

    static List<Act> parse(String text) {
        String t = text.trim().replaceAll("[.!?।]+$", "").trim(), low = t.toLowerCase(Locale.ROOT);
        if (low.length() != t.length()) t = low;
        Matcher m;
        if ((m = FOCUS.matcher(low)).matches()) { Integer n = m.group(1) == null ? null : count(m.group(1)); return one("start_focus", "minutes", n == null ? null : Integer.valueOf(n * (m.group(2).startsWith("gh") || m.group(2).startsWith("घ") ? 60 : 1))); }
        if ((m = LONGER.matcher(low)).matches()) { Integer n = count(m.group(1) != null ? m.group(1) : m.group(2) != null ? m.group(2) : m.group(3)); return n == null || n < 1 || n > 120 ? null : one("extend_focus", "minutes", n); }
        if (DAILY.matcher(low).matches()) return one("study", "mode", "daily_5");
        if ((m = QUIZ.matcher(t)).matches()) return one("study", "mode", "quiz", "topic", m.group("x"));
        if ((m = TEACH.matcher(t)).matches()) return one("study", "mode", "teach_back", "topic", either(m, "x", "y"));
        if ((m = HELP.matcher(t)).matches()) return one("study", "mode", "homework", "topic", m.group("x"));
        if ((m = TALK.matcher(t)).matches()) return one("study", "mode", "language", "topic", m.group("z") != null ? m.group("z") : either(m, "x", "y"));
        if (DOUBTS.matcher(low).matches()) return low.startsWith("clear") || low.startsWith("go") ? one("study", "mode", "doubts") : one("doubt", "action", "list");
        if ((m = DOUBT.matcher(t)).matches()) { String x = either(m, "x", "y"); return x.trim().length() < 4 || Text.p("(?:it|that|this|you)\\b.*").matcher(x).matches() ? null : one("doubt", "action", "add", "text", x.trim()); }
        if (NONE.matcher(low).matches()) return one("reply", "text", "Good. Then today is yours.");
        if (WORK.matcher(low).matches()) return one("homework", "action", "list");
        if ((m = DONE.matcher(t)).matches()) return one("homework", "action", "done", "what", either(m, "x", "y"));
        if ((m = ADD.matcher(t)).matches() && !Text.p("(?:my|the|this|that|no|any|with|for|help|in|is|do|does|about|your|more|whose|which|what)").matcher(String.valueOf(m.group("s"))).matches()) {
            String what = m.group("x"), s = m.group("s");
            String[] d = due(what, Calendar.getInstance());
            return d[0].length() < 2 ? null : one("homework", "action", "add", "what", d[0], "subject", s, "due", d[1]);
        }
        if ((m = YT.matcher(t)).matches()) { String q = either(m, "x", "y"); return one("study_youtube", "action", "search", "text", q); }
        if ((m = CHANNEL.matcher(t)).matches()) { String q = either(m, "x", "y"); return one("study_youtube", "action", "allow_channel", "text", q == null || Text.p("(?:it|this|that|he|she|ye|yeh|woh)(?: channel)?").matcher(q).matches() ? null : q); }
        if ((m = MOCK.matcher(t)).matches()) return one("mock_test", "topic", m.group("x"), "questions", m.group("n") == null ? null : Integer.valueOf(m.group("n")));
        if (VIDEO.matcher(low).matches()) return one("video_notes");
        if (NOREELS.matcher(low).matches()) return one("limits", "what", "reels_a_day", "minutes", 0);
        if ((m = REELS.matcher(low)).matches()) return one("limits", "what", "reels_a_day", "minutes", Integer.valueOf(m.group(1) != null ? m.group(1) : m.group(2)));
        if ((m = EARN.matcher(low)).matches()) return one("limits", "what", "earn_reels", "on", m.group("off") == null && !"off".equals(m.group("o")));
        if (NOSLEEP.matcher(low).matches()) return one("limits", "what", "sleep", "on", false);
        if ((m = SLEEP.matcher(low)).matches()) { String a = time(m.group("a"), true), b = m.group("b") == null ? null : time(m.group("b"), false); return a == null || (m.group("b") != null && b == null) ? null : one("limits", "what", "sleep", "on", true, "from", a, "to", b); }
        if ((m = JOIN.matcher(low)).matches() && !Room.find(m.group("x").toUpperCase(Locale.ROOT)).isEmpty()) return one("friend", "action", "join", "code", Room.find(m.group("x").toUpperCase(Locale.ROOT)));
        if ((m = Pattern.compile("(?iu)" + MATE.pattern().replace("\\p{Lu}", "(?-i:\\p{Lu})")).matcher(t)).matches()) return one("friend", "action", "start", "who", either(m, "a", "b"), "minutes", m.group("n") == null ? null : Integer.valueOf(m.group("n")));
        if ((m = KLASS.matcher(low)).matches()) {
            Integer n = m.group("n") != null ? Integer.valueOf(Integer.parseInt(m.group("n")) * (m.group("u").startsWith("h") ? 60 : 1)) : m.group("f") != null ? Integer.valueOf(Integer.parseInt(m.group("f")) * (m.group("g").startsWith("h") ? 60 : 1)) : null;
            String until = m.group("b") != null ? m.group("b") : m.group("c") != null ? m.group("c") : m.group("e"), from = m.group("a") == null ? null : time(m.group("a"), false), to = until == null ? null : time(until, false);
            if ((until != null && to == null) || (m.group("a") != null && from == null)) return null;
            if (to != null && to.compareTo(from == null ? "08:00" : from) < 0 && to.compareTo("08:00") < 0) to = String.format(Locale.US, "%02d%s", Integer.parseInt(to.substring(0, 2)) + 12, to.substring(2));      // "from 8 to 2" is a school day
            if (m.group("d") != null) return from == null || to == null ? null : one("class_mode", "days", days(m.group("d")), "from", from, "until", to);
            return one("class_mode", "minutes", n, "until", to);
        }
        if (CALENDAR.matcher(low).matches()) return one("exam", "action", "calendar");
        if ((m = SEND.matcher(t)).matches()) return one("exam", "action", "whatsapp", "who", either(m, "x", "y"));
        if (PLAN.matcher(low).matches()) return one("exam", "action", "plan");
        return null;
    }
    private static String either(Matcher m, String a, String b) { return m.group(a) != null ? m.group(a) : m.group(b); }
    private static Integer count(String w) { switch (w) { case "ek": case "एक": case "an": case "one": return 1; case "do": case "दो": case "two": return 2; case "five": return 5; case "ten": return 10; default: try { return Integer.valueOf(w); } catch (NumberFormatException e) { return null; } } }
    private static List<Act> one(String tool, Object... pairs) {
        java.util.List<Object> l = new java.util.ArrayList<>();
        for (int i = 0; i + 1 < pairs.length; i += 2) if (pairs[i + 1] != null && !"".equals(pairs[i + 1])) { l.add(pairs[i]); l.add(pairs[i + 1] instanceof String ? ((String) pairs[i + 1]).trim() : pairs[i + 1]); }
        return Collections.singletonList(new Act(tool, l.toArray()));
    }

    /** "monday to friday" as 0,1,2,3,4. */
    static String days(String t) {
        String[] names = {"mon", "tue", "wed", "thu", "fri", "sat", "sun"};
        if (t.startsWith("weekday")) return "0,1,2,3,4";
        if (t.contains("daily") || t.matches("(?:every )?day")) return "0,1,2,3,4,5,6";
        java.util.TreeSet<Integer> d = new java.util.TreeSet<>();
        List<Integer> at = new java.util.ArrayList<>();
        Matcher m = Pattern.compile("mon|tue|wed|thu|fri|sat|sun").matcher(t);
        while (m.find()) at.add(java.util.Arrays.asList(names).indexOf(m.group()));
        if (at.size() == 2 && t.matches(".*(?: to |-).*")) for (int i = at.get(0); ; i = (i + 1) % 7) { d.add(i); if (i == at.get(1)) break; } else d.addAll(at);
        StringBuilder b = new StringBuilder();
        for (int i : d) b.append(b.length() > 0 ? "," : "").append(i);
        return b.toString();
    }
    /** "page 42 for tomorrow" as {"page 42", "2026-12-29"}. */
    static String[] due(String what, Calendar now) {
        String[] days = {"sunday|ravivar|रविवार", "monday|somvar|सोमवार", "tuesday|mangalvar|मंगलवार", "wednesday|budhvar|बुधवार", "thursday|guruvar|गुरुवार", "friday|shukravar|शुक्रवार", "saturday|shanivar|शनिवार"};
        String pre = "(?i)[,\\s]*\\b(?:due(?: on| by)?|for|by|till|until|on|before|is due|submit(?: it)?(?: on| by)?)?\\s*";
        Calendar c = (Calendar) now.clone();
        Matcher m = Pattern.compile(pre + "(?:(day after tomorrow|parso)|(tomorrow|kal)|(today|tonight|aaj))\\s*(?:tak|ke liye)?$").matcher(what);
        if (m.find()) c.add(Calendar.DATE, m.group(1) != null ? 2 : m.group(2) != null ? 1 : 0);
        else {
            boolean hit = false;
            for (int i = 0; i < 7 && !hit; i++) { m = Pattern.compile(pre + "(?:next |this |coming )?(?:" + days[i] + ")\\s*(?:tak|ko)?$").matcher(what); if (m.find()) { hit = true; int d = (i + 1 - c.get(Calendar.DAY_OF_WEEK) + 7) % 7; c.add(Calendar.DATE, d == 0 ? 7 : d); } }
            if (!hit) return new String[]{what.trim(), ""};
        }
        return new String[]{what.substring(0, m.start()).trim(), String.format(Locale.US, "%04d-%02d-%02d", c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DATE))};
    }
    /** "10:30 pm", "11", "6 in the morning" as HH:MM. evening: a bare number means the evening. */
    static String time(String t, boolean evening) {
        Matcher m = Text.p("(\\d{1,2})(?:[:. ](\\d{2}))?\\s*(am|pm|a\\.m|p\\.m|in the morning|at night|in the evening|baje|o'?clock)?").matcher(t.trim());
        if (!m.matches()) return null;
        int h = Integer.parseInt(m.group(1)), min = m.group(2) == null ? 0 : Integer.parseInt(m.group(2));
        String k = m.group(3) == null ? "" : m.group(3).replace(".", "");
        if (h > 23 || min > 59) return null;
        if (h <= 12) {
            if (k.equals("pm") || k.startsWith("at night") || k.startsWith("in the evening")) h = h == 12 ? k.equals("pm") ? 12 : 0 : h < 4 && !k.equals("pm") ? h : h + 12;
            else if (k.equals("am") || k.startsWith("in the morning")) h = h == 12 ? 0 : h;
            else if (evening && m.group(1).length() < 3 && h >= 7 && h < 12) h += 12;
            else if (evening && h == 12) h = 0;
        }
        return String.format(Locale.US, "%02d:%02d", h, min);
    }
}
