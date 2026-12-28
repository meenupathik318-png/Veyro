package in.veyro.core;

import java.util.Calendar;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** The same wishes as in Everyday, in more of the ways people say them in English. Asked after it, and before the grammar that came from the PC. */
final class PlainEnglish {
    private PlainEnglish() {}
    private static final String SUBJECT = Everyday.SUBJECT, THEM = "(?!(?:me|us|him|her|them|it|this|that|everyone|everybody|someone|somebody|anyone|you|the|a|an|your|about|if|when|what|why|how|who)\\b)",
            LANGUAGE = "english|french|german|spanish|sanskrit|japanese|korean", LEN = Everyday.MANY + " ?(?:min\\w*|h(?:ou)?rs?)";
    private static final Pattern
            OPEN_AND = Text.p("^open (?:up )?(?:the |my )?whats ?app(?: app)?(?:,| and| then| aur)+ (?<r>.+)$"),
            WRITES = Text.p("^(?:send|message|msg|text|tell|write)\\b.+"),
            TELL = Text.p("^(?:please )?(?:tell|inform) (?:my )?(?<w>" + THEM + "\\p{L}+(?: \\p{L}+)?) (?:that (?<x>.{2,})|(?<y>(?:i|i'?m|i'?ll|i'?ve|we|we'?re|we'?ll|good|happy|thanks?|sorry|please)\\b.{2,}))$"),
            CHAT_ON = Text.p("^(?:message|msg|text|whats ?app) (?<w>" + THEM + "\\p{L}+(?: \\p{L}+){0,2}?) (?:on|over|via|in) (?:whats ?app|wa)(?: (?:that|saying|and (?:say|tell him|tell her|tell them)))?[,:]? (?<x>.{2,})$"),
            CHECK = Text.p("^(?:check|open|see|go to|go through|read|look at)(?: my| the)? whats ?app(?: messages?| chats?)?(?:,| and| then| aur)+ (?:reply|answer|respond|write back)(?: to)?(?: (?:them|it|all|everyone|everybody|(?:the |all the |my )?(?:messages|chats)|all of them|each one|one by one|for me|after (?:my|the) (?:approval|yes|ok|okay)))*$"),
            WHO = Text.p("^who(?:'?s| has| all)? (?:messaged|texted|msged|wrote to|written to|whatsapped|message|text|messaging|sent) me(?: (?:a message|messages|something|any messages))?(?: (?:on|in) whats ?app)?(?: today)?$|^(?:kisne|kis kis ne|kis ka|kiska|kinka) (?:message|msg|messages) (?:kiya|aaya|aya|bheja|kiya hai|aaya hai|aya hai|bheja hai|hai)$"),
            MOCK = Text.p("^(?:(?:i want to |let'?s |can i )?(?:start|take|begin|do|give|have|make|create|write)(?: me)? )?(?:a |an |my |the |one )?(?:mock |practice |full |sample )+(?:test|paper|exam)(?: (?:please|now))?$|^(?:i want to |let'?s |can i )?take (?:a|my|the) test(?: now)?$|^test me(?: now)?$"),
            TEST_HI = Text.p("^(?:mera |meri |mujhse |mujh se )?(?:chhota |chota |ek )?(?:test|quiz) (?:lo|le lo|lena|karao|karwao)$"),
            MOCK_ON = Text.p("^(?:(?:i want to |let'?s )?(?:start|take|begin|do|give|have|make|create)(?: me)? )?(?:a |an |my |the )?(?:mock|practice|sample) (?:test|paper) (?:on|of|in|about|for|from) (?:my |the )?(?<x>.+)$|^(?:(?:i want to |let'?s )?(?:start|take|begin|do|give|have|make|create)(?: me)? )?(?:a |an |my |the )?(?<y>" + SUBJECT + ") (?:mock|practice|sample) (?:test|paper)$"),
            INTO = Text.p("^(?:turn|convert|change|make|transform) (?:this |my |the |these |a )?(?<x>photos?|pictures?|images?|pics?|notes?|pages?|screen|video|book|chapter|textbook) (?:in ?to|to) (?:some |a few |a |\\d{1,2} )?(?:revision |study |practice )?(?:questions?|quiz(?:zes)?|flash ?cards?|cards|a test)$"),
            FROM = Text.p("^(?:question|test|quiz|ask|examine) me (?:some |a few |\\d{1,2} )?(?:questions )?(?:from|on|about|using|with|out of) (?:my |this |the |these )?(?:notes?|photos?|pictures?|pages?|book|textbook)$"),
            DOUBT = Text.p("^(?:note|save|add|write down|write|keep|put|remember)(?: down)? (?:my |a |this |the |one )?(?:doubt|question)(?: (?:in|to|into) (?:my |the )?doubt ?box)?(?:[:,-]| that| about|:)+ (?<x>.{4,})$|^(?:add|put|save|note) (?:this )?(?:to|in|into) (?:my |the )?doubt ?box[:,-]? (?<y>.{4,})$|^my doubt is[:,]? (?<z>.{4,})$|^doubt[:,-]+ ?(?<q>.{4,})$"),
            VIDEO = Text.p("^(?:make|take|write|create|give(?: me)?|prepare|get)(?: me)?(?: some| short| the| my)* notes (?:from|of|on|for|out of|about) (?:this |the )?(?:youtube |yt )?(?:video|lecture|class video)$|^(?:turn|convert|change) (?:this |the )?(?:youtube |yt )?(?:video|lecture) (?:in ?to|to) (?:my |some )?notes$"),
            ROOM = Text.p("^(?:start|create|make|open|host|begin) (?:a |the |my )?(?:study|focus) (?:room|party|group)(?: with (?:my (?:friend|brother|sister|cousin) ?)?(?<w>\\p{L}+)?)?$"),
            JOIN = Text.p("^(?:join|enter|go into) (?:(?:my |a |the )?(?:friend'?s?|\\p{L}+'?s) )?(?:study |focus )?(?:room|session|group|party|round)$"),
            SPEAK = Text.p("^(?:let'?s|can we|i want to|let us|we should|shall we) (?:talk|speak|chat|converse|practi[cs]e)(?: (?:in|with|some|a bit of))? (?<x>" + LANGUAGE + ")(?: (?:together|now|speaking|with me|for a bit))?$|^(?:correct|improve|fix|help me improve|help me with) my (?:spoken )?(?<y>" + LANGUAGE + ")(?: speaking)?$|^(?:teach|help) me (?:how )?to (?:speak|talk in) (?<z>" + LANGUAGE + ")$"),
            WORK = Text.p("^i (?:have to|need to|must|should|have got to|gotta) (?:finish|complete|submit|do|hand in|turn in|write|make) (?:my |the |a |an )?(?<x>.+?) (?:by|before|on|for|until|till) (?<d>[^,]+)$"),
            POMODORO = Text.p("^(?:start |do )?(?<a>\\d{1,3}) ?min\\w*(?: of)?(?: (?:focus|work|study)(?:ing)?)?(?:,| and| then| with| followed by| plus)*(?: a| an)? (?<b>\\d{1,2}) ?min\\w*(?: of)? (?:break|rest)s?$|^pomodoro (?:of )?(?<c>\\d{1,3}) (?:and |by |/ ?)?(?<d>\\d{1,2})$"),
            TUBE = Text.p("^(?:show|let me see|let me watch|play|open|allow)(?: me)? only (?:study|educational|education|learning)(?: related)? (?:videos?|stuff|content)(?: (?:on|in) (?:youtube|yt))?$|^only (?:show(?: me)? )?(?:study|educational) (?:videos?|stuff|content)(?: (?:on|in) (?:youtube|yt))?$|^(?:turn on|switch on|start|enable|open|use|activate) (?:the |my )?(?:study|focus) (?:mode )?(?:on |in |for )?(?:youtube|yt)(?: mode)?$|^(?:turn on |start |open |use )?(?:youtube|yt) (?:in |on |with )?(?:study|focus) mode$|^(?:open|i want to (?:watch|use|open)|let me (?:watch|use|open)|start) (?:youtube|yt) (?:only |just )?(?:for|to) (?:my )?(?:study(?:ing)?|studies|learn(?:ing)?)$"),
            GOOGLE = Text.p("^(?:search|look|check|ask)(?: up| on| in)? google (?:for |about )?(?<x>.+)$|^(?:search|look|find)(?: up| for)? (?<y>.+?) (?:on|in|with|using) google$"),
            TYPE = Text.p("^(?:type|write|paste|put) (?<x>.+?) (?:in|into|on|to) (?:the |my )?(?<a>whats ?app|notepad|notes?(?: app)?|keep(?: notes)?|google keep|google docs?|docs|word|telegram)$"),
            SLEEP = Text.p("^(?:turn on|start|set|enable|switch on|activate|put on) (?:the |my )?(?:sleep|night|bed ?time) (?:mode|time) (?:at|from|after|by|to|for) (?<a>.+?)(?: (?:to|until|till) (?<b>.+))?$|^my bed ?time is (?:at )?(?<c>.+)$"),
            FIRST = Text.p("^(?:let'?s |i'?ll |i want to )?(?:start|begin|go) with (?<x>" + SUBJECT + ")(?: first| now)?$|^(?:let'?s |i'?ll |i want to )?(?:do|start|take) (?<y>" + SUBJECT + ") (?:first|now)$"),
            PLAN = Text.p("^(?:(?:show|open|see|read|check|tell|give)(?: me)? |what(?:'?s| is) )(?:my |the )?(?:(?:study|exam|today'?s|revision|padhai) )*(?:plan|schedule|time ?table)(?: (?:for )?(?:today|now|tomorrow|this week))?$|^what (?:should|do|must|can) i (?:have to |need to )?(?:study|revise|learn)(?: (?:today|now|next|first|tomorrow|tonight))?$"
                    + "|^when(?:'?s| is| are) (?:my |the )?(?:next )?(?:\\p{L}+ ){0,2}(?:exams?|tests?|papers?|boards)$|^how (?:many|much) (?:days|time|more days)(?: (?:are |is |do i have )?(?:left|remaining))?(?: until| till| to| before| for| in)? (?:my |the )?(?:next )?(?:\\p{L}+ ){0,2}(?:exams?|tests?|papers?|boards)$"
                    + "|^(?:make|create|prepare|build|write|give)(?: me)? (?:a |an |my |the )?(?:good |new |daily )?(?:study |exam |revision )?(?:time ?table|schedule|plan)(?: for (?:my |the )?(?:\\p{L}+ ){0,3}(?:exams?|tests?|papers?|boards?|finals))?$"),
            CHANGE = Text.p("^(?:change|move|shift|reschedule|update) (?:my |the )?(?<s>\\p{L}[\\p{L} ]{1,30}?) (?:exam|test|paper)(?:'?s)?(?: date)? to (?:the )?(?<d>.+)$|^(?:my |the )?(?<t>\\p{L}[\\p{L} ]{1,30}?) (?:exam|test|paper) (?:is |has been |got |was )?(?:moved|shifted|postponed|preponed|changed|rescheduled) to (?:the )?(?<e>.+)$"),
            TEACH = Text.p("^(?:i(?:'?ll| will| want to| can| am going to|'?m going to)|let me|can i|may i) (?:teach|explain) (?:to )?(?:you )?(?:about )?(?<x>.+?)(?: to you| now)?$"),
            LET_ME = Text.p("^(?:please )?(?:don'?t|do not|never) let me\\b.*"),
            VAGUE = Text.p("^(?:it|this|that|something|you|my|your|a lesson|a trick|the (?:plan|problem|situation|reason)|what (?:i|happened)|why i|how i|myself|everything|again)\\b.*"),
            LEFT = Text.p("^how (?:many|much) (?:more )?(?:minutes?|time|mins?|longer)?(?: (?:is|are|do i have|have i got))?(?: still)? ?(?:left|to go|remaining)(?: (?:on|in) (?:the|my) (?:timer|round|session))?$|^how much longer$"),
            CLOSE = Text.p("^(?:close|exit|quit|leave|get out of) (?:this|the|the current|current) app$|^(?:is|ye|yeh|iss) app (?:ko |se )?(?:band|bahar) (?:" + Everyday.DO + "|niklo|jao)$"),
            FIVE = Text.p("^(?:ask|give)(?: me)? (?:my )?(?:5|five|a few|some) questions(?: please| now)?$|^(?:5|five) questions(?: (?:a|per|every) day| daily| please)?$"),
            REVISE = Text.p("^(?:let'?s |i want to |help me )?revise(?: with me| now| together)?$|^(?:let'?s |i want to |help me )?revise (?:my )?(?<x>chapter .+|(?:" + SUBJECT + ") .+)$|^flash ?cards$");

    static List<Act> parse(String t, String low, long now) {
        Matcher m;
        if ((m = OPEN_AND.matcher(t)).matches()) {
            String r = m.group("r");
            List<Act> l = WRITES.matcher(r).matches() && !r.toLowerCase(Locale.ROOT).contains("whatsapp") ? Everyday.understood(r + " on whatsapp", now) : null;
            if (l == null || l.isEmpty() || !l.get(0).is("send_text", "exam")) l = Everyday.understood(r, now);
            if (l == null || l.isEmpty() || !l.get(0).is("send_text", "answer_unread", "unread_messages", "reply_chat", "exam", "call")) return Collections.emptyList();
            return l;
        }
        if (CHECK.matcher(low).matches()) return Everyday.one("answer_unread", "app", "whatsapp");
        if (WHO.matcher(low).matches()) return Everyday.one("unread_messages");
        if ((m = CHAT_ON.matcher(t)).matches()) return Everyday.one("send_text", "who", m.group("w"), "text", m.group("x"), "app", "whatsapp");
        if ((m = TELL.matcher(t)).matches()) return Everyday.one("send_text", "who", m.group("w"), "text", m.group("x") != null ? m.group("x") : m.group("y"), "app", "whatsapp");

        if (TEST_HI.matcher(low).matches()) return Everyday.one("study", "mode", "quiz");
        if (MOCK.matcher(low).matches()) return Everyday.one("reply", "text", "A test about what? Name the subject and the chapter.");
        if ((m = MOCK_ON.matcher(t)).matches()) return Everyday.one("mock_test", "topic", m.group("x") != null ? m.group("x") : m.group("y"));
        if ((m = INTO.matcher(low)).matches()) return m.group("x").equals("video") ? Everyday.one("video_notes") : Everyday.one("make_questions", "from", m.group("x").equals("screen") ? "screen" : "photo");
        if (FROM.matcher(low).matches()) return Everyday.one("make_questions", "from", "photo");
        if ((m = DOUBT.matcher(t)).matches()) return Everyday.one("doubt", "action", "add", "text", first(m, "x", "y", "z", "q"));
        if (VIDEO.matcher(low).matches()) return Everyday.one("video_notes");
        if ((m = ROOM.matcher(t)).matches()) return Everyday.one("friend", "action", "start", "who", m.group("w"));
        if (JOIN.matcher(low).matches()) return Everyday.one("reply", "text", "What's the code in your friend's message? Say join and the code.");
        if ((m = SPEAK.matcher(low)).matches()) return Everyday.one("study", "mode", "language", "topic", first(m, "x", "y", "z"));
        if ((m = WORK.matcher(t)).matches() && !m.group("x").matches("(?i)(?:it|this|that|them|these|those|so|something|everything|dishes|laundry|shopping|bed|money)")) { String d = Everyday.date(m.group("d"), now); if (!d.isEmpty()) return Everyday.one("homework", "action", "add", "what", m.group("x"), "due", d); }
        if ((m = POMODORO.matcher(low)).matches()) { int a = Integer.parseInt(first(m, "a", "c")), b = Integer.parseInt(first(m, "b", "d")); return a < 1 || a > 240 || b < 1 || b > 60 ? null : Everyday.one("start_pomodoro", "work", a, "short", b); }
        if (TUBE.matcher(low).matches()) return Everyday.one("study_youtube", "action", "search");
        if ((m = GOOGLE.matcher(t)).matches()) { String x = first(m, "x", "y"); return x.matches("(?i).* and (?:tell|say|open|find|compare|then|show|read|send|give|let|write|copy).*|(?:maps|drive|photos|play|docs|meet|translate|pay|classroom)\\b.*") ? Collections.<Act>emptyList() : Everyday.one("web_search", "query", x, "engine", "google"); }
        if ((m = TYPE.matcher(t)).matches()) { String x = m.group("x"), a = m.group("a").toLowerCase(Locale.ROOT); return x.matches("(?i)(?:it|this|that|these|the|my|a|an|some|your|an? .{0,20}|the .*|my .*|this .*|that .*|your .*|what.*|everything)") ? null : Everyday.one("clipboard", "action", "paste", "into", a.startsWith("note") && !a.equals("notepad") ? "notes" : a.replace("whats app", "whatsapp"), "text", x); }
        if ((m = SLEEP.matcher(low)).matches()) { Integer a = Everyday.whole(first(m, "a", "c"), true), b = m.group("b") == null ? Integer.valueOf(360) : Everyday.whole(m.group("b"), false); return a == null || b == null ? Collections.<Act>emptyList() : Everyday.one("limits", "what", "sleep", "on", true, "from", Everyday.hhmm(a), "to", Everyday.hhmm(b)); }
        if ((m = FIRST.matcher(low)).matches()) { String x = first(m, "x", "y"); return Everyday.one("start_focus", "tasks", Character.toUpperCase(x.charAt(0)) + x.substring(1)); }
        if (PLAN.matcher(low).matches() && !low.matches(".*\\b(?:blood|eye|driving|speed|covid|medical|screen|mock|practice)\\b.*")) return Everyday.one("exam", "action", "plan");
        if ((m = CHANGE.matcher(t)).matches()) { String s = first(m, "s", "t"), d = Everyday.date(first(m, "d", "e"), now); if (!d.isEmpty()) return Everyday.one("exam", "action", "add", "subject", Character.toUpperCase(s.charAt(0)) + s.substring(1), "date", d); }
        if ((m = TEACH.matcher(t)).matches()) return VAGUE.matcher(m.group("x")).matches() ? Collections.<Act>emptyList() : Everyday.one("study", "mode", "teach_back", "topic", m.group("x"));
        if (LET_ME.matcher(low).matches()) return Collections.emptyList();
        if (LEFT.matcher(low).matches()) return Everyday.one("focus_status");
        if (CLOSE.matcher(low).matches()) return Everyday.one("phone_key", "key", "home");
        if (FIVE.matcher(low).matches()) return Everyday.one("study", "mode", "daily_5");
        if ((m = REVISE.matcher(t)).matches()) return Everyday.one("study", "mode", "quiz", "topic", m.group("x"));
        return null;
    }
    private static String first(Matcher m, String... names) { for (String n : names) if (m.group(n) != null) return m.group(n); return ""; }

    private static final Pattern
            SWITCH = Text.p("^(?:please |can you |could you |now )*(?:turn|switch|put) (?:it )?(?:on|off)\\b.*|^(?:enable|disable|activate|deactivate)\\b.*"), MUSIC = Text.p(".*\\b(?:music|songs?|videos?|gaan[ae]|gan[ae]|lofi|lo-fi|playlist|bhajan|podcast|radio|movie|film|youtube|spotify|cartoons?|shows?|news|album)\\b.*"),
            NO_NAME = Text.p("^(?:the )?(?:first|second|third|fourth|last|next|previous|with|without|it|this|that|one|to|for|from|in|on|at|and|only)\\b.*|.+ (?:and|then|aur|phir) (?:send|message|text|tell|write|type|reply|answer|read|scroll|search|play|open|click|tap|call|check|find|look|show|go|start|close|copy|paste|like|post|share|make|take|give|say|ask|do|put|turn|set)\\b.*"),
            MY_OWN = Text.p("^(?:please |can you |could you )*(?:check|find|look for|look at|see)(?: up| for)? (?:my|this|the last|our)\\b.*");
    /** A half-understood sentence must not do something else: the AI gets it instead. */
    static boolean misread(String said, List<Act> acts) {
        for (Act a : acts) {
            if (a.is("play_youtube") && SWITCH.matcher(said).matches() && !MUSIC.matcher(said).matches()) return true;
            if (a.is("open_application", "switch_window", "close_application") && NO_NAME.matcher(a.str("name").isEmpty() ? a.str("app") : a.str("name")).matches()) return true;
            if (a.is("switch_window") && a.str("app").trim().split("\\s+").length > 3) return true;
            if (a.is("web_search") && (MY_OWN.matcher(said).matches() || a.str("query").matches("(?i)(?:is|was|are|were|isn'?t|not|doesn'?t|does|did|has|had|can'?t|won'?t|will|keeps|ko|ka|ke|ki|me|mein|hai|nahi)\\b.*") && said.toLowerCase(Locale.ROOT).startsWith(a.str("engine")))) return true;
        }
        return false;
    }
}
