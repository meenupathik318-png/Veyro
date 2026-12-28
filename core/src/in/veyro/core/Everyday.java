package in.veyro.core;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * What people say to a phone all day long: calls, alarms, "remind me", "block Instagram", unread chats, exams. English, Hinglish and Hindi. It's asked first and only
 * takes a sentence that it understands from the first word to the last, so none of these ever turns into something else, with or without the AI.
 */
final class Everyday {
    private Everyday() {}

    // ---------------------------------------------------------------- Hindi letters into the Latin ones people type
    private static final Map<String, String> SPELT = new HashMap<>();
    static {
        for (String r : ("call=kol,kaul|phone=phon|whatsapp=vhaatsep,vaatsep,vhaatsaep,vhaatsaip,vatsep,vhatsep|message=maisej,mesej|messages=maisejes,maisejej|chat=chait|chats=chaits|unread=anareed,anrid|reply=riplaaee,riplai|alarm=alaarm,alaram|instagram=instaagraam,instaa|"
                + "liye=lie|sirf=sirph,siraph|games=gems,gaims|game=gem,gaim|block=blok|unblock=anablok,anblok|focus=phokas|timer=taaimar|time=taaim|maths=maiths,gaint|exam=egjaam,igjaam,ekjaam|homework=homavark,homvark|page=pej|questions=kveshchan,kveshchans|quiz=kvij|minute=minat|silent=saailent|mode=mod|"
                + "productive=prodaktiv|creative=kriyetiv,krietiv|video=veediyo|notes=nots|schedule=shedyool,shedyul|calendar=kailendar,kelendar|battery=baitaree,baitree|youtube=yootyoob,yootyub|study=stadee|school=skool|class=klaas|break=brek|science=saains|physics=phijiks,phijeeks|"
                + "chemistry=kemistree|biology=baayolojee|history=histree|english=inglish|hindi=hindee|january=janavaree|february=pharavaree|march=maarch|april=aprail|may=maee|june=joon|july=julaaee|august=agast|september=sitambar|october=aktoobar|november=navambar|"
                + "december=disambar|padhai=paraaee|padho=paro|padhna=paranaa|padhni=paranee|karni=karanee|karna=karanaa|kitna=kitanaa|kitni=kitanee|kitne=kitane|mujhse=mujhase|milte=milate|pucho=poochho|sawaal=savaal|somvar=somavaar|mangalvar=mangalavaar|"
                + "budhvar=budhavaar|guruvar=guruvaar|shukravar=shukravaar|shanivar=shanivaar|ravivar=ravivaar|yaad=yaad|raat=raat|saat=saat|aath=aath|aaj=aaj|baad=baad|shaam=shaam|paanch=paanch|aadhe=aadhe|reels=reels|reel=reel|mummy=mammee,mammi|papa=paapaa|bhai=bhaaee|didi=deedee|naam=naam|kaam=kaam|baat=baat|naye=naye|saare=saare|roz=roj,roz|rozana=rojaanaa|session=seshan|start=staart|kholne=kholane|dekhne=dekhane|chalane=chalaane|karne=karane|padhne=parane|chahta=chaahataa|chahti=chaahatee|hu=hoon,hun|likho=likho|bhejo=bhejo").split("\\|")) { int at = r.indexOf('='); for (String w : r.substring(at + 1).split(",")) SPELT.put(w, r.substring(0, at)); }
    }
    static String latin(String said) {
        if (!Hinglish.DEVA.matcher(said).find()) return said;
        StringBuilder b = new StringBuilder();
        for (String w : Hinglish.romanise(said).split("\\s+")) { String k = w.toLowerCase(Locale.ROOT), s = SPELT.get(k); b.append(b.length() > 0 ? " " : "").append(s != null ? s : k.replace("aa", "a").replace("ee", "i").replace("oo", "u")); }
        return b.toString();
    }

    // ---------------------------------------------------------------- clock times and days
    static final String PART = "subah|savere|sawere|sabere|morning|dopahar|dopeher|dopehar|afternoon|sham|shaam|evening|raat|rat|night|tonight",
            HOUR = "\\d{1,2}|ek|do|teen|tin|char|chaar|paanch|panch|chhe|chhah|che|saat|aath|nau|das|gyarah|gyara|barah|bara|one|two|three|four|five|six|seven|eight|nine|ten|eleven|twelve",
            DO = "(?:karo|kar do|kardo|kar dena|kar de|karna hai|karna|karni hai|kar lo|kar|kijiye|kar dijiye|karwa do|karke rakho)", PUT = "(?:lagao|laga do|lagado|laga dena|laga de|lagana|laga|set " + DO + "|rakho|rakh do|" + DO + ")";
    private static final Pattern AT = Text.p("\\b(?:(?<p>" + PART + ")(?: ko| ke| me| mein)? )?(?:(?<f>sadhe|saadhe|saade|sare|sava|savaa|sawa|paune|half past|quarter past|quarter to) )?(?<h>" + HOUR + ")(?:[.:](?<m>\\d{2}))? ?(?:(?<u>baje|bje|am|pm|a\\.m\\.?|p\\.m\\.?|o'?clock)(?: (?:ke |in the |at )?(?<q>" + PART + "))?|(?:in the |at )(?<r>" + PART + "))(?![a-z])"
            + "|\\b(?:at|by|around) (?<k>\\d{1,2})(?:[.:](?<n>\\d{2}))?(?!\\d|:|(?:[.:]\\d\\d)? ?(?:am|pm|a\\.m|p\\.m|baje|bje|o'?clock|(?:in the|at) (?:" + PART + "))\\b)"
            + "|\\b(?<v>\\d{1,2}):(?<w>\\d{2})(?!\\d)");
    /** from, to: where it stands. minute: of the day. sure: morning or evening was said, or is plain. */
    static final class At { int from, to, minute; boolean sure; }
    static At at(String t) {
        Matcher m = AT.matcher(t);
        if (!m.find()) return null;
        At a = new At();
        a.from = m.start(); a.to = m.end();
        String hour = m.group("h") != null ? m.group("h") : m.group("k") != null ? m.group("k") : m.group("v"), min = m.group("m") != null ? m.group("m") : m.group("n") != null ? m.group("n") : m.group("w");
        int h = count(hour), extra = min == null ? 0 : Integer.parseInt(min);
        String part = m.group("p") != null ? m.group("p") : m.group("q") != null ? m.group("q") : m.group("r"), u = m.group("u") == null ? "" : m.group("u").toLowerCase(Locale.ROOT).replace(".", ""), f = m.group("f") == null ? "" : m.group("f").toLowerCase(Locale.ROOT);
        if (h < 0 || h > 23 || extra > 59) return null;
        if (h > 12 || h == 0) a.sure = true;
        else if (u.equals("am") || u.equals("pm")) { a.sure = true; h = h % 12 + (u.equals("pm") ? 12 : 0); }
        else if (part != null) {
            part = part.toLowerCase(Locale.ROOT); a.sure = true;
            if (part.matches("subah|savere|sawere|sabere|morning")) h %= 12;
            else if (part.matches("dop.*|afternoon")) h = h >= 11 ? h : h + 12;
            else if (part.matches("shaa?m|evening")) h = h % 12 + 12;
            else h = h == 12 ? 0 : h >= 6 ? h + 12 : h;
        }
        a.minute = h * 60 + extra + (f.startsWith("sa") && !f.startsWith("sav") && !f.startsWith("saw") || f.equals("half past") ? 30 : f.startsWith("sav") || f.startsWith("saw") || f.equals("quarter past") ? 15 : f.equals("paune") || f.equals("quarter to") ? -15 : 0);
        a.minute = (a.minute + 1440) % 1440;
        return a;
    }
    private static final List<String> HINDI = Arrays.asList("zero", "ek", "do", "teen", "char", "paanch", "chhe", "saat", "aath", "nau", "das", "gyarah", "barah");
    /** The number of minutes people say in Hindi: 15=... */
    static final String TENS = "15=|pandrah|pandra|20=|bees|bis|25=|pachees|pachis|pachchis|30=|tees|tis|35=|paintees|paintis|paitis|40=|chalees|chalis|45=|paintalees|paintalis|paitalis|50=|pachaas|pachas|pachaas|";
    private static final String TEN = TENS.replaceAll("\\d\\d=\\|", "").replaceAll("\\|$", "");
    static final String MANY = "(?:\\d{1,3}|" + HOUR + "|" + TEN + "|aadh[ae]|half an?|an?|dedh|dhai|dhaai)";
    private static int count(String w) {
        w = w.toLowerCase(Locale.ROOT);
        if (w.matches("\\d{1,4}")) return Integer.parseInt(w);
        w = w.equals("tin") ? "teen" : w.equals("chaar") ? "char" : w.equals("panch") ? "paanch" : w.equals("chhah") || w.equals("che") ? "chhe" : w.equals("gyara") ? "gyarah" : w.equals("bara") ? "barah" : w;
        int i = HINDI.indexOf(w), k = TENS.indexOf("|" + w + "|");
        if (k >= 0) return Integer.parseInt(TENS.substring(TENS.lastIndexOf('=', k) - 2, TENS.lastIndexOf('=', k)));
        Integer n = i >= 0 ? Integer.valueOf(i) : Text.number(w);
        return n == null ? -1 : n;
    }

    private static final String[] WEEK = {"sun(?:day)?|ravivar|itvar", "mon(?:day)?|somvar", "tue(?:s|sday)?|mangalvar", "wed(?:nesday)?|budhvar", "thu(?:rs|rsday)?|guruvar|brihaspativar", "fri(?:day)?|shukravar", "sat(?:urday)?|shanivar"};
    private static final Pattern DAY = Text.p("\\b(?:(?<x>parso|parson|day after tomorrow)|(?<t>kal|tomorrow)|(?<o>aaj|today|tonight|this evening)|(?:(?:on|next|this|agle|coming) )?(?<w>" + String.join("|", WEEK) + "))(?: ko)?(?![a-z])");
    /** How many days from today, or -1. */
    private static int days(Matcher m, Calendar now) {
        if (m.group("x") != null) return 2;
        if (m.group("t") != null) return 1;
        if (m.group("o") != null) return 0;
        for (int i = 0; i < 7; i++) if (Text.p(WEEK[i]).matcher(m.group("w")).matches()) { int d = (i + 1 - now.get(Calendar.DAY_OF_WEEK) + 7) % 7; return d == 0 ? 7 : d; }
        return -1;
    }
    private static final String MONTHS = "jan(?:uary)?|feb(?:ruary)?|mar(?:ch)?|apr(?:il)?|may|june?|july?|aug(?:ust)?|sep(?:t|tember)?|oct(?:ober)?|nov(?:ember)?|dec(?:ember)?";
    private static final Pattern DATE = Text.p("(?:(?<d>\\d{1,2})(?:st|nd|rd|th)?(?: of)? (?<m>" + MONTHS + ")|(?<n>" + MONTHS + ") (?<e>\\d{1,2})(?:st|nd|rd|th)?)(?:,? (?<y>20\\d{2}))?|(?<a>\\d{1,2})[/.-](?<b>\\d{1,2})(?:[/.-](?<c>(?:20)?\\d{2}))?|(?<t>\\d{1,2}) (?:tarikh|tareekh)|(?:in )?(?<f>" + HOUR + ") (?:days?|din)(?: baad| me| mein| ke baad| from now)?");
    /** "10 january", "10/1", "monday", "kal", "in 5 days" as 2027-01-10. "" when it's no day. */
    static String date(String t, long now) {
        t = t.trim();
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(now);
        Matcher m = DAY.matcher(t);
        if (m.matches()) { c.add(Calendar.DATE, days(m, c)); return iso(c); }
        m = DATE.matcher(t);
        if (!m.matches()) return "";
        if (m.group("f") != null) { int n = count(m.group("f")); if (n < 1) return ""; c.add(Calendar.DATE, n); return iso(c); }
        int d, month, y = m.group("y") != null ? Integer.parseInt(m.group("y")) : m.group("c") != null ? Integer.parseInt(m.group("c")) % 100 + 2000 : 0;
        if (m.group("t") != null) { d = Integer.parseInt(m.group("t")); month = c.get(Calendar.MONTH) + (d < c.get(Calendar.DATE) ? 1 : 0); if (month > 11) { month = 0; y = c.get(Calendar.YEAR) + 1; } }
        else if (m.group("a") != null) { d = Integer.parseInt(m.group("a")); month = Integer.parseInt(m.group("b")) - 1; }
        else { d = Integer.parseInt(m.group("d") != null ? m.group("d") : m.group("e")); month = "janfebmaraprmayjunjulaugsepoctnovdec".indexOf((m.group("m") != null ? m.group("m") : m.group("n")).toLowerCase(Locale.ROOT).substring(0, 3)) / 3; }
        if (d < 1 || d > 31 || month < 0 || month > 11) return "";
        Calendar g = (Calendar) c.clone();
        g.set(y == 0 ? c.get(Calendar.YEAR) : y, month, 1);
        if (d > g.getActualMaximum(Calendar.DATE)) return "";
        g.set(Calendar.DATE, d);
        if (y == 0 && iso(g).compareTo(iso(c)) < 0) g.add(Calendar.YEAR, 1);
        return iso(g);
    }
    private static String iso(Calendar c) { return String.format(Locale.US, "%04d-%02d-%02d", c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DATE)); }
    static String hhmm(int minute) { return String.format(Locale.US, "%02d:%02d", minute / 60, minute % 60); }

    // ---------------------------------------------------------------- the sentences
    private static final String NAMES = "(?!(?:it|this|that|them|him|her|isko|usko|ise|use|inko|unko|yeh?|woh?|sab|mujhe)\\b)";
    private static final Pattern
            CALL = Text.p("^(?<x>" + NAMES + ".{2,40}?) ko (?:(?<w>whatsapp) (?:pe |par |se )?)?(?:call|phone|fone|ring|dial)(?: (?:lagao|laga do|laga|lagana|milao|mila do|" + DO + "))?$"),
            BLOCK = Text.p("^(?:(?:jab (?:main|mai|mein) padh.{0,30} (?:tab|to|toh)|padh(?:te|ne) (?:time|waqt|samay)|padhai ke (?:time|waqt|samay|dauran)|focus (?:me|mein)|while (?:i(?:'m| am) )?studying) )?(?<x>" + NAMES + ".+?)(?: ko)?(?: (?:apps?|wale))? (?<u>un ?)?block(?:ed)? " + DO + "$"),
            CLOSE = Text.p("^(?:(?:jab (?:main|mai|mein) padh.{0,30} (?:tab|to|toh)|padh(?:te|ne) (?:time|waqt|samay)|padhai ke (?:time|waqt|samay|dauran)) )?(?<x>.+?)(?: ko)? (?:band|bandh) (?:rakho|rakhna|rakh do|" + DO + ")$"),
            LEFT = Text.p("^(?:timer (?:me|mein|pe|par) )?(?:aur )?kitn[aei](?: (?:time|minutes?|min|der|samay|waqt))?(?: aur)?(?: (?:bacha|bache|bachi|baki|baaki|baqi|reh gaya|rah gaya|left|raha))+(?: hai| hain)?$|^(?:time|timer) kitna (?:bacha|baki|baaki)(?: hai)?$|^timer (?:dikhao|dikha do|kahan hai|batao)$|^show (?:me )?(?:the |my )?timer$|^is (?:the |my )?(?:timer|focus) (?:running|on)$"),
            REELS = Text.p("^(?:(?:din|ek din|roz|daily) (?:me |mein |ke |ki |ka )?)?(?:sirf |bas )?(?:reels?|shorts?|instagram|insta)(?: (?:ki|ka|ke|ko|pe|par))?(?: (?:daily )?(?:limit|time))?(?: ko)?(?: sirf| bas)? (?<n>\\d{1,3}) ?min\\w*(?: (?:ki|ka) limit| tak| (?:per|a) day| daily| roz)?(?: (?:limit )?" + PUT + "| (?:hi )?dekhne do)?$"
                    + "|^(?:sirf |bas )?(?<o>\\d{1,3}) ?min\\w* (?:hi )?(?:ki |ka )?(?:reels?|shorts?|instagram|insta)(?: (?:ki|ka) limit)?(?: " + PUT + "| (?:hi )?dekhne do| dekhunga| dekhungi)$"
                    + "|^(?:din|ek din|roz|daily) (?:me |mein )?(?:sirf |bas )?(?<r>\\d{1,3}) ?min\\w* (?:hi )?(?:ki |ka )?(?:reels?|shorts?|instagram|insta)$"),
            NIGHT = Text.p("^(?<a>.+?) se (?<b>.+?) tak (?:mera |meri |mere )?(?:sab(?:hi)?(?: kuch)?|saa?re?(?: apps?)?|apps?|phone|instagram|insta|reels?|shorts?|games?|social media|(?:instagram|insta|reels?|games?|youtube|social media)(?: (?:aur|and) (?:instagram|insta|reels?|games?|youtube|social media))+|youtube)?(?: ko)? ?(?:band|bandh|block|lock) (?:rakho|rakhna|rakh do|" + DO + ")$"),
            DND = Text.p("^(?:(?:turn|switch|put) (?<a>on|off) )?(?:the |my )?(?:phone (?:on |to |ko )?)?(?:do not disturb|don'?t disturb|dnd|silent)(?: mode)?(?: (?<b>on|off|chalu|band|hatao|hata do|lagao|laga do|pe rakho|par rakho|pe daalo|par daalo|pe daal do))?(?: " + DO + ")?$|^(?:turn|switch|put) (?:the |my )?phone (?:on|to) (?:silent|do not disturb|dnd)(?: mode)?$|^mujhe disturb mat kar\\w*$"),
            MODE = Text.p("^(?:(?:(?:turn|switch) (?:on|to|into)|start|go (?:in)?to|enable|open|activate|change to|use|enter|chalo) )?(?:the |my )?(?<m>creative|productive|productivity) mode(?: on| chalu| start| lagao)?(?: " + DO + ")?$"),
            NOMODE = Text.p("^(?:turn off|switch off|stop|end|exit|leave|disable) (?:the |my )?product(?:ive|ivity) mode$|^product(?:ive|ivity) mode (?:off|band|hatao)(?: " + DO + ")?$"),
            HOLD = Text.p("^(?:pause|pause it|pause " + DO + "|ruko|roko|(?:ek|1) (?:minute|min) ruko|hold on|wait a (?:minute|moment|second)|resume|resume it|resume " + DO + "|continue|carry on|continue " + DO + "|unpause|(?:phir se|wapas|dobara) (?:shuru|start|chalu) " + DO + ")$"),
            BREAK = Text.p("^(?:(?:let me |let'?s |i want to |i need to |can i )?take a (?:short |little )?break|i need a break|break (?:lo|lena hai|chahiye|time)|(?:mujhe |ek )*(?:chota |chhota )?break (?:chahiye|do|de do|lena hai))$"),
            DONE = Text.p("^(?:(?:mera |my |all |saara |sara )?homework (?:is )?(?:all )?(?:ho gaya|ho gya|hogaya|khatam(?: ho gaya)?|done|finished|completed?|kar liya|over)(?: hai)?|(?:i(?:'?ve| have|'?m| am)? )?(?:done with|finished|completed|did) (?:all )?(?:my |the )?homework)$|^(?<s>\\p{L}+) (?:ka|ki) homework (?:ho gaya|ho gya|hogaya|khatam(?: ho gaya)?|done|kar liya|complete)(?: hai)?$"),
            WORK = Text.p("^(?:(?<d>kal|parso|aaj|tomorrow|" + String.join("|", WEEK) + ")(?: tak| ke liye| ko)? )?(?:mujhe |mera |hamara )?(?<s>\\p{L}+) (?:ka|ki) homework(?: mila hai| mila| hai| likho| add " + DO + ")?[ :,-]+(?<x>.+)$"),
            EXAM = Text.p("^(?:my |the |our |i have (?:a |an |my )?|i'?ve got (?:a |an |my )?|there(?:'?s| is) (?:a |an |my )?|add (?:a |an |my )?)?(?<s>\\p{L}[\\p{L} ]{1,30}?) (?:exam|test|paper|board exam) (?:is |will be |starts )?(?:on |in |at |due )?(?:the )?(?<d>.+)$"),
            EXAM_HI = Text.p("^(?:mera |meri |mere |hamara |mujhe )?(?<s>\\p{L}[\\p{L} ]{1,30}?) (?:ka |ki |ke )?(?:exam|test|paper|pariksha|exams) (?<d>.+?)(?: ko)?(?: hai| hain| hoga| h)$"),
            EXAM_DAY = Text.p("^(?<d>(?:kal|parso|aaj|tomorrow|" + String.join("|", WEEK) + "|\\d{1,2}(?:st|nd|rd|th)? (?:" + MONTHS + ")|\\d{1,2} tarikh|(?:" + HOUR + ") din (?:baad|me|mein)))(?: ko)? (?:mera |meri |mujhe |hamara )?(?<s>\\p{L}[\\p{L} ]{1,30}?) (?:ka |ki )?(?:exam|test|paper)(?: hai| hoga| h)?$"),
            NO_EXAM = Text.p("(?:my|the|this|next|that|a|an|mock|practice|blood|eye|speed|driving|drug|covid|corona|medical|urine|software|screen|sound|mic(?:rophone)?|internet|pregnancy|sugar|allergy)"),
            CARDS = Text.p("^(?:make|create|generate|give me|write|build|prepare)(?: me)?(?: some| a few| a| an| \\d{1,2})? (?:revision |study |practice )*(?:questions?|quiz|flash ?cards?|cards|q&a)(?: and answers)? (?<w>from|of|out of|about|on|for|using|with) (?:this |a |an |my |the |these )?(?<x>.+)$|^(?:(?:is|meri|mere|ek|iss) )?(?<y>photo|picture|image|notes?|page|screen|book|copy)(?: ke| ki)? (?:se|ke) (?:questions?|sawaal|sawal|quiz|cards)(?: aur jawaab)? (?:banao|bana do|bana de|banana)$|^(?<z>.+?) (?:par|pe|ke|se) (?:kuch )?(?:questions?|sawaal|sawal|quiz) (?:banao|bana do|bana de)$"),
            QUIZ = Text.p("^(?<x>.+?) (?:pe|par|ka|ki|ke|se) (?:quiz|test|revision|sawaal|sawal) (?:lo|le lo|karo|karao|karwao|shuru karo|pucho|puchho)$|^quiz(?: me)? (?:from|on|about|with) (?:this |a |my |the |these )?(?<p>photo|picture|image|notes?|page|book)$"),
            TO = Text.p("^(?:send|share|forward) (?:my |the )?(?:exam |study )?(?:schedule|plan|time ?table) to (?<x>.+?)(?: (?:on|over|via|in) whats ?app)?$"),
            SHARE = Text.p("^(?:mera |meri |my |ye |yeh |is )?(?:exam |study )?(?:schedule|plan|time ?table)(?: ko)? (?:(?:google )?(?<c>calendar)|whatsapp) (?:pe|par|me|mein) (?:bhejo|bhej do|daalo|dalo|daal do|dal do|share " + DO + "|copy " + DO + "|paste " + DO + "|send " + DO + "|add " + DO + "|save " + DO + "|" + PUT + ")$"),
            PLAN = Text.p("^(?:(?:mera |mere |meri )?(?:exam |padhai |study )(?:ka |ki |ke )?(?:liye )?|mera |ek )?(?:schedule|plan|time ?table) (?:banao|bana do|bana de|banana hai|dikhao|dikha do)$"),
            TEACH = Text.p("^(?:main|mai|mein) (?:tumhe|tujhe|tumko|aapko) (?<x>.+?) (?:samjhat[ai]|padhat[ai]|sikhat[ai]|batat[ai]|samjhaung[ai]|samjhau|samjhaun)(?: hoon| hu| hun| hai)?$"),
            SPEAK = Text.p("^(?<x>english|hindi|sanskrit|french|german|spanish|japanese|korean)(?: ki| me| mein| ka)? (?:practice|practise|baat|speaking practice)(?: (?:karte hain|karte he|karni hai|karna hai|karao|karwao|karate hain|" + DO + "))?$"),
            DAILY = Text.p("^(?:ask me |start |do |give me |what are )?(?:today'?s|aaj ke|the daily|my daily|daily) (?:five |5 )?(?:questions?|sawaal|sawal|quiz|revision)(?: (?:pucho|puchho|poocho|do|shuru karo))?$"),
            WITH_ME = Text.p("^(?:study|focus|work|padhai)(?: karo)? with me(?: for (?<n>.+))?$"),
            SEND = Text.p("^(?:send|write|message|msg) (?!(?:a |the |my |this |that |it\\b|message|msg|photo|picture|file|video))[\"']?(?<x>.+?)[\"']? to (?<w>" + NAMES + ".{2,40}?) (?:on|via|over|through|in|using) (?<a>whatsapp|sms)$"),
            SEND_HI = Text.p("^(?:whatsapp (?:pe |par |me |mein )?)?(?<w>" + NAMES + ".{2,30}?) ko (?!(?:message|msg|whatsapp|photo|file|video|call|yaad|schedule|plan|block|unblock|ye|yeh|isko)\\b)(?<x>.+?) (?:bhejo|bhej do|bhej dena|bhej|send " + DO + "|likh do|likho|likh ke bhejo|bol do|bolo|bol dena|keh do|bata do|batao)(?: whatsapp (?:pe|par|me|mein))?$"),
            THINGS = Text.p("(?:.* )?(?:paise|paisa|rupaye|rupees?|rs\\.?|money|location|contact|number|link|screenshot|photos?|pictures?|video|pdf|file|sticker|gif|song|gaana|status|otp|code|password|pin|notes)(?: .*)?|.*\u20b9.*|\\d+"),
            NOTE = Text.p("^(?:write|make|take|save|add|create)(?: me)?(?: a| this| down)? note(?: that| saying| about|:|,| -)* (?<x>.+)$|^note (?:down|" + DO + ")[ :,-]+(?<y>.+)$|^(?<z>.+?) note " + DO + "$"),
            PASTE = Text.p("^(?:paste|write|put) (?:it|this|that) (?:in|into|to|on) (?!(?:the |my )?(?:table|shelf|fire|fridge|bed|floor|chair|desk|wall|list|mute|silent|hold|speaker|loudspeaker|repeat|loop|side|top|back|left|right|bag|oven|charger|charge)\\b)(?:the |my )?(?<x>.+)$|^open (?:the |my )?(?<z>.+?) and paste (?:it|this|that)(?: there| in it)?$|^(?:ise |isko |ye |yeh )?(?<y>notes?|notepad|whatsapp|keep) (?:me|mein|par|pe) (?:paste|copy|daal|likh)(?: (?:karo|kar do|do|dena))?$"),
            CAMERA = Text.p("^(?:take|click) (?:a |my |the |one )?(?:photo|picture|pic|selfie)$|^(?:meri |ek )?(?:photo|selfie|pic) (?:lo|le lo|khicho|khich do|kheecho|khincho|click " + DO + ")$|^(?:open (?:the |my )?camera|camera (?:kholo|khol do|open " + DO + "|chalu " + DO + "))$"),
            TODAY = Text.p("^(?:aaj )?(?:(?:kya|kaun ?si|kon ?si|konsi) )?(?:date|tarikh|tareekh|tarik)(?: kya| kaun si)?(?: hai| he| h)?(?: aaj)?$|^aaj ki (?:date|tarikh|tareekh|tarik)(?: kya hai| batao)?$|^aaj (?:kaun ?sa |kon ?sa |konsa |kya )din(?: hai)?$"),
            POWER = Text.p("^(?:(?:phone|mobile) (?:ki |ka )?)?battery (?:kitn[iae])(?: percent| %)?(?: bachi| baki| baaki| charge)?(?: hai| he| h)?$|^(?:what'?s |how much |how'?s )?(?:is )?(?:my |the )?battery(?: level| percentage| status)?(?: is)?(?: left| do i have)*$"),
            WAY = Text.p("^(?:navigate|(?:give me |show me |get )?(?:the )?directions?|take me|(?:show me |tell me |what'?s )?(?:the )?way) to (?:the )?(?<x>.+)$|^(?<y>.+?) (?:ka|ki|tak ka) (?:rasta|raasta|route|direction)(?: (?:dikhao|batao|dikha do|bata do|kya hai))?$"),
            BYE = Text.p("^(?:bye|bye ?bye|goodbye|good bye|see you(?: later)?|alvida|phir milte hain|chalo bye)$"), GN = Text.p("^(?:good ?night|gn|shubh ratri)$"),
            RING = Text.p("\\balarm\\b|\\b(?:utha|jaga) (?:dena|do|dijiye|de|na)\\b|\\b(?:uthana|jagana)$|^wake me\\b"), REMIND = Text.p("\\b(?:yaad (?:dilana|dila do|dila dena|dilao|dila dijiye|dila|karana|kara do|kara dena|karwana)|(?:please )?remind(?: me)?|(?:set |add |make )?(?:a |an |the )?reminder(?: (?:laga do|lagao|set " + DO + "|" + DO + "|for|to))*)(?![a-z])"),
            IN = Text.p("\\b(?:(?:in|after) )?(?<n>\\d{1,3}|aadhe|adhe|half an|an|a|" + HOUR + ") ?(?<u>min(?:ute)?s?|mins?|hours?|hrs?|ghante?|ghanta)(?: (?:me|mein|baad|ke baad|later|from now|ke andar))?(?![a-z])");
    private static final String LONG = "(?:\\d{1,3}|" + HOUR + "|aadh[ae]|half an?|an?|dedh|dhai|dhaai) ?(?:min(?:ute)?s?|mins?|minat|hours?|hrs?|ghant[aeo]n?|ghante?)", STUDY = "study|padhai|padhna|padhne|focus", WHEN = "roz|rozana|har roz|har din|daily|every ?day|each day";
    private static final Pattern
            END = Text.p("^(?:the |my )?(?:focus|padhai|session|study(?: session)?|timer|round|class)(?: ko| mode)? (?:khatam|khatm|finish|end|stop|over|is over)(?: (?:ho gay[ai]|ho g[ay]yi|hai|" + DO + "))?$|^(?:padhai|study|padh) (?:ho|kar) (?:gay[ai]|li|liya|chuka|chuki)(?: hai)?$|^(?:i'?m |i am )?done (?:studying|with (?:studying|my studies))(?: for (?:today|now))?$|^(?:stop|end|finish|quit) (?:studying|focus(?:s)?ing|studies|my studies|the study)(?: now)?$|^(?:turn off|switch off|stop|end|exit|leave|disable|deactivate) (?:the |my )?(?:study|focus|class|school) mode$|^(?:study|focus|class|school|college) mode (?:ko )?(?:off|band|khatam|hatao|hata do)(?: " + DO + ")?$"),
            MORE = Text.p("^(?:aur )?(?:(?:timer|focus|session)(?: ko| me| mein)? )?(?<n>\\d{1,3}) ?min\\w* (?:aur )?(?:badha do|badhao|badha dena|extend " + DO + "|aur (?:do|de do|add " + DO + "|badhao|badha do)|add " + DO + "|zyada " + DO + ")$|^(?:timer|focus|session)(?: ko)? (?:badhao|badha do|extend " + DO + ")$"),
            HARD = Text.p("^(?:hard|strict) mode (?:me |mein |ke saath |with |on )?(?:" + STUDY + "|timer)(?: (?:session|timer))?(?: (?:start|shuru|on|chalu))?(?: " + DO + "| karte hain)?(?: (?<n>" + LONG + ")(?: ke liye)?)?$|^(?:(?<m>" + LONG + ") )?(?:ka |ke liye )?(?:" + STUDY + "|timer)(?: (?:start|shuru|on))?(?: " + DO + ")? (?:in )?(?:hard|strict) mode(?: me| mein)?(?: " + DO + ")?$"),
            LEARN = Text.p("^(?:mujhe |mereko |main |mai |ab |chalo |hum |humein )*(?:(?<d>" + LONG + ") (?:ke liye |tak )?)?(?:study|padhai|padhna|padhne|focus) ?(?:(?:karni|karna|karne|shuru|start) ?)?(?:hai|he|h|" + DO + "|karte hain|baithna hai|baith raha hu\\w*|baith rahi hu\\w*)(?: (?<e>" + LONG + ")(?: ke liye| tak)?)?$|^(?:main |mai |mein )?(?:padhna|padhai karna|study karna|study) (?:chahta|chahti|chah raha|chah rahi) (?:hu|hoon|hun)$|^i(?: wanna| gotta|'?m gonna) (?:study|focus)(?: now)?$|^(?:study|padhai|padhne) (?:ka )?time(?: ho gaya| hai)?$|^(?:main |mai )?(?<f>" + LONG + ") (?:padhunga|padhungi|study karunga|study karungi|padhte hain)$"),
            NOT_OPEN = Text.p("^(?:jab tak .{0,40}? (?:tab tak )?)?(?:mujhe |mereko )?(?<x>" + NAMES + ".+?)(?: ko)? (?:mat|nahi) (?:kholne|chalane|dekhne|use karne|khulne|chalne|open karne) (?:dena|do)(?: jab .*)?$|^don'?t let me (?:open|use|watch|play|see|go on|scroll) (?<y>.+?)(?: (?:while|when|until|till|during) .*)?$|^keep me (?:away from|off) (?<z>.+?)(?: (?:while|when|until|till|during) .*)?$"),
            MINE = Text.p("^(?:mere |meri |mera |my |saa?re |sab |all (?:the |my )?)*distract\\w*(?: apps?)?(?: ko)? (?:band|block|close) " + DO + "$|^(?:block|close) (?:all )?(?:the |my )?distract\\w*(?: apps?)?$"),
            TUBE = Text.p("^study (?:youtube|yt) (?:pe|par|me|mein) (?<x>.+?)(?: (?:search|dhundo|dhoondo|chalao|dikhao|lagao|khojo|find))?(?: " + DO + ")?$|^(?:youtube|yt) (?:pe|par|me|mein) (?:sirf |only )?(?:padhai|study)(?: (?:wali|wale|ki|ke))? videos?(?: .*)?$|^(?:sirf|only) (?:padhai|study)(?: (?:wali|wale|ki|ke))? videos?(?: .*)?$"),
            CHANNEL = Text.p("^(?:ye|yeh|this|is) channel (?:ek )?(?:study|padhai) (?:wala|ka|ke liye)(?: channel)?(?: hai| h)?$|^(?<x>.+?) (?:ek )?(?:study|padhai) (?:wala|ka) channel(?: hai| h)$"),
            VIDEO = Text.p("^(?:is |iss |ye |iska |this )?video (?:ke|ka|se|ki) notes?(?: (?:aur questions? )?(?:banao|bana do|bana ke do|bana de|chahiye))?$|^notes? (?:banao|bana do|bana de) (?:is |iss )?video (?:ke|ka|se)$"),
            ASKME = Text.p("^mujhse (?:(?:\\d{1,2}|kuch) )?(?:questions?|sawaal|sawal) (?:pucho|puchho|poocho)(?: (?<x>.+?) (?:se|ke|ka|ki|pe|par))?$|^mujhse (?<y>.+?) (?:ke|ka|ki|se|pe|par) (?:questions?|sawaal|sawal) (?:pucho|puchho|poocho)$|^(?:mera |meri |chalo |mujhe )?(?:quiz|revision|revise)(?: (?:lo|le lo|karao|karwao|" + DO + "|karte hain))$"),
            MOCK = Text.p("^(?:mera |meri |ek |mujhe )?(?:(?<x>.+?) (?:ka|ki|pe|par) )?mock test (?:lo|le|le lo|banao|bana do|do|de do|dena hai|karao)(?: (?<y>.+?)(?: (?:ka|ki|pe|par|se|ke))?)?$|^take (?:my |a )?mock test (?:on|of|in|about) (?<z>.+)$"),
            DOUBT = Text.p("^(?:mera |ek |mera ek )?doubt(?: ko)? (?:note|likh|add|save)(?: " + DO + "| lo|o)?[ ,:]*(?:ki )?(?<x>.{4,})$"),
            ANY_WORK = Text.p("^(?:(?:kal|aaj|parso|abhi)(?: ka| ke liye)? )?(?:mera |koi )?homework (?:kya (?:hai|mila hai|tha|diya hai|kya hai)|hai kya|mila hai kya|batao|bata do|dikhao)$|^(?:is|have i done|did i do|did i finish|have i finished) (?:all )?(?:of )?my homework(?: done| finished| complete)?(?: yet)?$|^kya (?:mera |koi )?homework (?:hai|baki hai|bacha hai)$"),
            SOLVE = Text.p("^(?:(?:mera |meri |mere )(?:homework|sum|question|sawaal|sawal|problem)|homework)(?: ko)? (?:solve|hal) " + DO + "$"),
            CLASS_ON = Text.p("^(?:(?:turn|switch) on |start |enable |activate |begin )?(?:the |my )?(?:class|school|college) mode(?: (?:on|start|shuru|chalu|laga|lagao|laga do))?(?: " + DO + ")?$"),
            NOTE_IN = Text.p("^(?<a>notepad|notes?|keep|google keep|whats ?app) (?:me|mein|pe|par) (?:likho|likh do|likh de|likh dena|note " + DO + "|type " + DO + "|add " + DO + ")[,:]? (?:ki )?(?<x>.{2,})$"),
            CALENDAR = Text.p("^(?:(?:ise|isko|ye|yeh|ab|sab) )*(?:google |mere |apne )*calendar (?:me|mein|pe|par) (?:daalo|daal do|dalo|dal do|" + PUT + "|add " + DO + "|save " + DO + "|likho|likh do|bhejo|bhej do)$|^(?:put|add|save|paste|write) (?:it|this|them|that|everything|all of it)(?: all)? (?:in|into|to|on) (?:my |the )?(?:google )?calendar$"),
            VOLUME = Text.p("^(?:volume|awaz|aawaz|awaaz|aawaaz|sound)(?: ko)? (?:full|max|maximum|poor[ai]|pur[ai])(?: " + DO + ")?$"),
            KHOLO = Text.p("^whats ?app (?:kholo|khol ke|kholke|khol do|kholkar|open " + DO + "|open karke|pe jao|pe jake|pe jaakar)(?:,| aur| phir| fir| and)* (?<r>.+)$"),
            HOME = Text.p("^(?:home|ghar)(?: screen)?(?: pe| par)? (?:jao|jaao|chalo|dikhao|kholo)$"),
            HELP = Text.p("^(?:mujhe |mere |meri |mera )?(?:homework|sum|question|sawaal|sawal|problem) (?:me|mein|ke liye) (?:help|madad)(?: (?:chahiye|" + DO + "))?$|^(?:is )?(?:photo|picture) (?:se|ka|wala) (?:homework|question|sum|sawaal|sawal) (?:solve|hal) " + DO + "$"),
            CLASS = Text.p("^(?:meri |mera |my )?(?:class|school|lecture) (?:shuru|start|started|chalu|has started|is starting)(?: (?:ho gay[ai]|ho rah[ai]|hai|hui))*$|^(?:main |mai |i'?m |i am )?(?:class|school|lecture) (?:me|mein) (?:hu|hoon|hun|jaa? raha hu\\w*|jaa? rahi hu\\w*)$"),
            CLASS_TILL = Text.p("^(?:class|school|college) mode (?:(?:on|start|shuru|laga|lagao)? ?(?:" + DO + "|do)? ?)?(?:(?<a>.+?) se )?(?<b>.+?) tak(?: (?:on |laga )?(?:" + DO + "|do))?$"),
            FRIENDS = Text.p("^(?:mujhe |main |chalo )?(?:mere |ek )?(?:dost|friend|bhai)(?: (?<x>\\p{L}+))? (?:ke saath|ke sath|ke saath me) (?:padhna hai|padhai karni hai|study karni hai|study karna hai|padhte hain|padhunga|padhungi)$|^(?:i want to |let'?s )?study with (?:my |a )?friend (?<y>\\p{L}+)$"),
            TEACH_LANG = Text.p("^(?:mujhe )?(?<x>english|french|german|spanish|sanskrit|japanese|korean) (?:bolna |me bolna |mein bolna )?(?:sikhao|sikha do|sikhni hai|sikhna hai|seekhni hai|seekhna hai|improve karni hai)$|^(?:talk to me|teach me|help me) (?:to speak |speak |in |with |with my )?(?<y>english|french|german|spanish|sanskrit|japanese|korean)$"),
            STREAK = Text.p("^(?:mera |meri |my |what(?:'?s| is) my )?streak(?: kitn[aei])?(?: hai| batao| kya hai| dikhao)?$"), TODAY_DONE = Text.p("^(?:aaj |today )?(?:maine |mai ne )?kitn[aei] (?:padha|padhai (?:ki|kiya|hui|kar li)|study (?:ki|kiya|hui)|der padha)(?: aaj)?(?: hai| h)?$"),
            WEEKLY = Text.p("^(?:how was|show|what about) my week$|^(?:is (?:hafte|week)|this week) (?:maine )?(?:kitn[aei] (?:padha|padhai ki|study ki)|how much did i study)$|^weekly (?:report|stats)$"),
            GOAL = Text.p("^(?:mera |my )?(?:daily )?(?:goal|target)(?: ko)?(?: set)?(?: " + DO + ")? (?<n>" + LONG + ")(?: ka| ke liye)?(?: (?:set )?(?:" + DO + "|rakho|rakh do|hai))?$|^(?:" + WHEN + ")(?: mujhe)? (?<m>" + LONG + ") (?:padhna hai|padhai karni hai|padhunga|padhungi|study karni hai|study karna hai|padhne ka (?:goal|target)(?: .*)?)$"),
            DAILY_ROUND = Text.p("^(?:" + WHEN + ")(?: mujhe)?(?: ko| at)? (?<a>.+?)(?: ko| se)? (?:(?<n>" + LONG + ") (?:ka |ke liye |tak )?)?(?:" + STUDY + ")(?: (?:session|timer|mode))?(?: (?:lagao|laga do|start|shuru|chalu))?(?: ?(?:hai|karni hai|karna hai|" + DO + "))?(?: (?:for )?(?<m>" + LONG + ")(?: ke liye| tak| ka)?)?$");
    static final String SUBJECT = "maths?|mathematics|physics|chemistry|biology|bio|science|history|geography|civics|economics|english|hindi|sanskrit|social science|sst|computer(?: science)?|accounts|accountancy|business studies|algebra|geometry|trigonometry|calculus|statistics|political science|psychology|sociology|coding|python|java|gk|reasoning|aptitude", OFF = "(?:hatao|hata do|hata|delete|cancel|remove|clear|band|off|khatam)(?: " + DO + "| do)?";
    private static final Pattern
            SUBJ = Text.p("^(?:mujhe |main |mai |ab |chalo |hum |i want to |i need to |let'?s |start |i'?m going to |time to )*(?:(?<d>" + LONG + ") )?(?:study |revise |do )?(?<x>" + SUBJECT + ")(?: (?:padhna|padhni|padhne|karna|karni|study karna|study karni|ki padhai karni|ki padhai|revise karna)(?: (?:hai|h|he|baith raha hu\\w*|baith rahi hu\\w*))?)?(?: (?:for )?(?<e>" + LONG + ")(?: ke liye| tak)?)?$"),
            NO_LIMIT = Text.p("^(?:reels?|shorts?|instagram|insta)(?: (?:ki|ka))? limit " + OFF + "$"), NO_NIGHT = Text.p("^(?:my |the )?(?:sleep|night|bed ?time) mode (?:ko )?" + OFF + "$"),
            NIGHTLY = Text.p("^(?:(?:roz |har )?(?:raat|night) (?:ko |me |mein )?|at night )(?:(?<a>.+?(?: baje| pm)) (?:se |ko |ke baad )?)?(?:mera |meri |mere )?(?:phone|sab(?: ?kuch)?|saa?re apps?|apps?|instagram|insta|reels?|shorts?|games?|youtube|social media)(?: (?:aur|and) (?:instagram|insta|reels?|games?|youtube|social media))*(?: ko)? (?:band|bandh|block|lock|close) (?:rakho|rakhna|rakh do|" + DO + ")$"),
            NO_REMIND = Text.p("^(?:mera |meri |mere |my |the |all |sab |saa?re |is |ye )*reminders? " + OFF + "$"), MY_REMIND = Text.p("^(?:mera |meri |mere |my |all |sab |saa?re |show |show me |what are )*(?:my |the )?reminders?(?: (?:dikhao|dikha do|batao|kya hai|kya hain|list))?$"),
            NO_ALARM = Text.p("^(?:(?:delete|cancel|remove|turn off|stop|switch off) (?:the |my |all )*(?:.{0,12} )?alarms?|(?:mera |mere |sab |saa?re )*(?:.{0,16} )?alarms? (?:ko )?" + OFF + "|(?:show |mere |my )*alarms?(?: dikhao)?)$"),
            NO_LIST = Text.p("^(?:mera |meri |mere |my |the |remove |delete |cancel )*(?:.{0,20} )?(?<x>exams?|homework|doubts?|tests?)(?: ko)? " + OFF + "$|^(?:remove|delete|cancel) (?:my |the )?(?:.{0,20} )?(?<y>exams?|homework|doubts?)$"),
            ALLOW = Text.p("^(?<x>" + NAMES + ".+?)(?: ko)? (?:allow|unlock) " + DO + "$|^allow (?!restricted)(?<y>" + NAMES + ".+)$"),
            UP_AT = Text.p("^(?:(?:mujhe |main |kal |aaj |parso )*(?<a>.+?) (?:uthna|uthana|jagna) (?:hai|h|padega|chahiye|chahta hu\\w*|chahti hu\\w*)|i (?:have to|need to|want to|must) (?:wake|get) up (?<b>at .+?)(?: tomorrow)?)$");
    /** The words a message often starts with: they show where the name ends. */
    private static final String STARTS = "hi+|hello|hey+|i|i'?m|i'?ll|i'?ve|we|we'?re|are|is|can|could|will|where|when|what|why|who|how|do|did|don'?t|does|let'?s|please|good|happy|congrat\\w*|call|come|ok|okay|yes|no|thanks?|sorry|kya|kab|kahan|kaha|kaise|kyun?|kal|aaj|main|mai|mein|hum|tum|aap|bhai|yaar|haan|nahi|mujhe|mera|meri|namaste|reached|pahunch\\w*|ghar|jaldi|abhi";
    static final Pattern
            FREE = Text.p("^.+ (?:par|pe|ke liye|about|on|ke baare me|ka|ki) (?:ek |chhota |chota |lamba |short )*(?:essay|nibandh|paragraph|letter|patra|application|poem|kavita|speech|bhashan|story|kahani|summary|article)(?: (?:likho|likh do|likh ke do|banao|bana do|sunao|suna do|batao|chahiye))?$|^(?:(?:i want to|i wanna|i need to|let me) )?sleep$|^mujhe sona hai$|^(?:how to|kaise) .+$|^.+ kaise (?:bana\\w*|kar\\w*|ho\\w*|sikh\\w*|likh\\w*|yaad|solve|ke|kiya|rakh\\w*)(?: .*)?$|^i(?:'?ve| have)? (?:finished|done|completed) .+ (?:what|now what|ab kya)\\b.*$"
                    + "|^(?:start|do it|do that|try|once) again$|^(?:search|open|play|download|delete|save|send|share|forward) (?:this|it|that|the)(?: (?:link|video|photo|message|number|file))?(?: .+ (?:sent|sends))?(?: (?:to|with) .+)?$|^(?:focus|padhai|dhyan|man|study).* nahi .*(?:raha|rahi|lagta|lag|hota|hoti|pata|pati).*$|^.+ (?:ke liye|minutes? ke liye|min ke liye) (?:khol|kholo|chalao|open|unlock).*$|^(?:reels?|shorts?|instagram) (?:ka |ki |ke )?kitn[aei] (?:time |minutes? )?(?:bach[aei]|baki)(?: hai| hain)?$|^kitn[aei] (?:reels?|shorts?|instagram) (?:bach[aei]|baki)(?: hai| hain)?$"
                    + "|^(?:hindi|english) (?:me|mein) (?:baat|bolo|bol|batao|jawab)(?: .*)?$|^(?:speak|talk|answer|reply) in (?:hindi|english|hinglish)$|^(?:play|show) the (?:video|photo|picture) .+$"
                    + "|^(?:check|correct|see|look at|review) (?:my|this|the) (?:answers?|homework|essay|work|solution|spelling|grammar|sum)$|^show (?:me )?the (?:answer|solution)$"),
            TIMER = Text.p("^(?:(?:turn|switch) on|start|begin|enable|activate|enter|go (?:in)?to|open|use) (?:the |my )?(?:study|studying|focus|padhai) mode$|^(?:study|studying|focus|padhai) mode(?: (?:on|start|chalu|shuru|lagao|laga do))?(?: " + DO + ")?$|^(?:start|begin|set|on) (?:a |the |my )?timer$|^timer (?:start|shuru|chalu|on|lagao|laga do|chalao)(?: " + DO + ")?$"),
            TEXT = Text.p("^(?:open whats ?app (?:and|then|aur) )?(?:message|msg|text|whats ?app) (?!(?:my|the|a|an|to|me|him|her|them|it|all|every\\w*|about|in|on|from|app|back|group|this|that|is|not|for|pe|par|mein|ko|web|business|status)\\b)(?<w>\\p{L}+(?: \\p{L}+){0,2}?)(?: (?:that|saying|ki))?[,:]? (?<x>(?:" + STARTS + ")\\b.*)$"),
            TELL = Text.p("^(?:whats ?app (?:pe|par|me|mein) )?(?<w>" + NAMES + ".{2,30}?) ko (?:whatsapp (?:pe |par )?)?(?:bol do|bolo|bol dena|bata do|bata dena|batao|keh do|keh dena|likh do|likho|message (?:karo|kar do|kar dena|bhejo|bhej do)|msg (?:karo|kar do|bhejo|bhej do))(?: ki| ke| that)?[,:]? (?<x>.{2,})$"),
            ASK = Text.p("^(?:whats ?app (?:pe|par|me|mein) )?(?<w>" + NAMES + ".{2,30}?) se (?:whatsapp (?:pe |par )?)?(?:pucho|puchho|poocho|puch lo|puchh lo|puch ke batao)(?: ki| ke)?[,:]? (?<x>.{3,})$"),
            REPLY = Text.p("^(?:reply|answer|respond)(?: to)? (?:this|it)(?: chat| message| msg)?$|^(?:iska|isko|is (?:chat|message|msg) ka) (?:reply|jawaa?b|answer) (?:do|de do|karo|kar do|likho|likh do)$"
                    + "|^(?:reply|respond) to (?!(?:every\\w*|all|sab|the|my|them|messages?|whats ?app|unread|new)\\b)(?<x>" + NAMES + ".{2,30}?)(?:'s)?(?: (?:message|msg|chat|text)s?)?(?: (?:on|in) whats ?app)?(?: (?:saying|that|with) (?<h>.+))?$"
                    + "|^(?!(?:sab|sabhi|sabka|sabko|unread|naye)\\b)(?<y>" + NAMES + ".{2,30}?) (?:ko|ke (?:message|messages|msg|chat) ka|ka) (?:reply|jawaa?b) (?:do|de do|karo|kar do|likho|likh do|bhejo|bhej do)(?: (?:ki|that|ke) (?<i>.+))?$"),
            ALL_BLOCK = Text.p("^(?:block|close|band karo) (?:everything|all(?: the| my| of the)?(?: other)? apps?|every app|sab ?kuch|sab)(?: (?:except|but|other than|apart from|chhod ?kar|chhodke|ke alawa)(?: for)? (?<x>.+))?$|^(?<y>.+?) (?:chhod ?kar|chod ?kar|chhod ?ke|chod ?ke|ke alawa|ke siwa)(?: baki)? (?:sab(?: ?kuch)?|saa?re apps?|sabhi apps?)(?: ko)? (?:block|band) " + DO + "$|^(?:sab(?: ?kuch)?|saa?re apps?|sabhi apps?|sabhi)(?: ko)? block " + DO + "$"),
            NO_BLOCK = Text.p("^unblock (?:everything|all(?: the| my)?(?: apps?)?)$|^(?:sab(?: ?kuch)?|saa?re apps?|sabhi apps?)(?: ko)? unblock " + DO + "$"),
            WHAT = Text.p("^(?:kya ?kya|kaun ?kaun ?s[ie]? apps?|kaun ?s[ie] apps?|kya) (?:block(?:ed)?|band)(?: hai| hain)?$"),
            NAP = Text.p("^(?:turn on |start |set |enable |switch on )?(?:the |my )?sleep mode(?: on| chalu| lagao| start)?(?: " + DO + ")?$"),
            BRIGHT = Text.p("^(?:screen |phone )?(?:ki |ka )?(?:brightness|light)(?: ko)? (?:thod[ai] |zara |aur )?(?<x>kam|zyada|jyada|badhao|badha do|ghatao|ghata do|full|max|low|high|up|down|increase|decrease|tez)(?: " + DO + ")?$"),
            PANEL = Text.p("^(?:mera |phone ka )?(?<x>wi-?fi|bluetooth|hotspot|mobile data|data|net|internet|location|gps|airplane mode|flight mode|aeroplane mode)(?: ko)? (?:on|off|chalu|band|kholo|start|connect|open)(?: " + DO + ")?$"),
            HUSH = Text.p("^(?:band " + DO + "|chup|chup (?:raho|ho ja|ho jao|karo|kar|be)|bas|bas karo|bas kar|shut up|quiet|khamosh|stop it|stop talking)$"),
            NEXT = Text.p("^(?:play (?:the )?next(?: song| one)?|(?:agla|next)(?: wala)?(?: gaana| gana| song)?(?: chalao| bajao| lagao| play " + DO + ")?)$"), MUSIC = Text.p("^(?:stop|pause|resume)(?: the| this| my)? (?:music|song|songs|gaana)$|^(?:music|gaana|gana|song)(?: ko)? (?:roko|rok do|band|pause|stop|bandh)(?: " + DO + ")?$"),
            SONG = Text.p("^(?:(?:youtube|yt) (?:pe|par) )?(?!(?:mujhe|mera|meri|koi|kaunsa|kis|kiska|ye|yeh|us|is|spotify|youtube)\\b)(?<x>.{3,40}?) (?:ka|ke|ki) (?:naya |naye |best |purane )?(?:(?<k>gaan[ae]|gan[ae]|songs?|bhajan)(?: (?:chalao|chala do|bajao|baja do|sunao|suna do|lagao|laga do|play " + DO + "))?|(?<v>lectures?|videos?) (?:chalao|chala do|lagao|laga do|play " + DO + "|dikhao|dikha do))$"),
            BACK = Text.p("^(?:back|peeche|piche|wapas) (?:jao|jaao|chalo|karo|kar do)$"),
            NAME = Text.p("^(?:my name is|call me|i am called|mera naam) (?<x>\\p{L}+(?: \\p{L}+)??)(?: hai| h)?$|^mujhe (?<y>\\p{L}+) (?:bulao|bulana|bolo|kaho)$"),
            KEEP = Text.p("^yaad rakh(?:na|o|iye|)(?: ki)?[,:]? (?<x>.{4,})$|^(?<y>.{4,}?),? (?:ye |yeh |ise |isko )?yaad rakh(?:na|o|iye|)$"),
            TABLE = Text.p("^(?:make|create|prepare|build)(?: me)? (?:a |an |my |the )?(?:study |exam |revision )?(?:time ?table|schedule|plan)(?: for (?:my |the )?(?:exams?|studies|studying|revision|boards?))$");
    private static final Set<String> ALARM_WORDS = Text.set("alarm|ka|ke|ki|ko|liye|lagao|laga|lagado|lagana|do|dena|de|dijiye|na|set|karo|kar|kardo|mujhe|mereko|please|for|at|an|the|a|me|up|wake|utha|jaga|jagana|uthana|hai|on|put|make|rakho|rakh|karna|se|pe|par|tak|ek|kal|aaj|tomorrow|today|zara|every|day"),
            CHAT_WORDS = Text.set("open|whatsapp|and|then|read|check|show|see|me|all|of|the|my|unread|unseen|pending|new|messages|message|msgs|msg|chats|chat|one|by|after|before|asking|approval|permission|yes|say|with|answer|answering|them|it|reply|replies|replying|replied|respond|to|every|each|please|can|you|for|on|in|from|out|loud|aloud|"
                    + "tell|what|whats|are|is|any|do|does|i|have|got|send|sending|write|form|give|also|first|get|go|through|ok|okay|ask|i've|what's|ke|ka|ki|ko|mere|meri|mera|sab|sabhi|saare|sare|sabka|sabko|sabke|naye|nayi|naya|padho|padh|padhkar|padhke|kar|karke|sunao|suna|batao|bata|dikhao|jawab|jawaab|javab|javaab|de|karo|kardo|ek|lekar|leke|se|pehle|puchh|puchho|poochh|poochkar|puchkar|"
                    + "baad|hai|hain|kholo|khol|kholkar|aur|phir|unka|unko|uska|unhe|unke|un|jo|bhi|wale|wala|par|pe|mein|jitne|dekho|dekh|aaye|aaya|kya|koi|mujhse|mujhe|mujh|main|puch|pucho|poochho");
    private static final Pattern READS = Text.p("\\b(?:read|check|show|see|tell|what|what's|whats|any|sunao|suna|padho|padh|batao|bata|dikhao|dekho|dekh|kya|koi)\\b"), ANSWERS = Text.p("\\b(?:reply|replies|replying|answer|answering|respond|jawaa?b|javaa?b)\\b"), CHATS = Text.p("\\b(?:messages?|msgs?|chats?)\\b"), UNREAD = Text.p("\\b(?:unread|unseen|pending|new|naye|nayi|naya)\\b"), EVERY = Text.p("\\b(?:all|every|each|sab|sabhi|saa?re|sabka|sabko|sabke|jitne)\\b");

    static List<Act> parse(String said, long now) {
        List<Act> l = understood(said, now);
        if (l == null || !Hinglish.DEVA.matcher(said).find()) return l;
        String[] theirs = said.trim().split("\\s+"), ours = latin(said).toLowerCase(Locale.ROOT).split("\\s+");
        List<Act> out = new ArrayList<>();
        for (Act a : l) { for (String k : new String[]{"text", "about", "what", "fact", "topic", "hint"}) if (a.args.get(k) instanceof String && theirs.length == ours.length) a = a.with(k, back(a.str(k), theirs, ours)); out.add(a); }
        return out;
    }
    /** What you said in Hindi letters stays in Hindi letters: a message has to go out the way you said it. */
    private static String back(String value, String[] theirs, String[] ours) {
        String[] w = value.toLowerCase(Locale.ROOT).split("\\s+");
        for (int i = 0; i + w.length <= ours.length; i++) {
            int k = 0;
            while (k < w.length && ours[i + k].replaceAll("[.!?,।]+$", "").equals(w[k].replaceAll("[.!?,।]+$", ""))) k++;
            if (k == w.length) return String.join(" ", Arrays.copyOfRange(theirs, i, i + k)).replaceAll("[।.]+$", "");
        }
        return value;
    }
    static List<Act> understood(String said, long now) {
        String t = latin(said).replaceAll("[.!?।]+$", "").replaceAll("\\s+", " ").trim(), low = t.toLowerCase(Locale.ROOT);
        if (low.length() != t.length()) t = low;
        if (low.isEmpty() || low.length() > 260) return null;
        Matcher m;

        // unread chats, all of them. A person's name in it makes it something else.
        List<Act> chats = chats(low);
        if (chats != null) return chats;

        // alarms and reminders
        if (NO_REMIND.matcher(low).matches()) return one("clear_reminders");
        if (MY_REMIND.matcher(low).matches()) return one("list_reminders");
        if (REMIND.matcher(low).find()) return remind(low, now);
        if (NO_ALARM.matcher(low).matches()) return one("open_application", "name", "clock");      // only the clock app can remove one
        if ((m = UP_AT.matcher(low)).matches()) { At a = at(m.group("a") != null ? m.group("a") : m.group("b")); if (a != null) return one("set_alarm", "at", hhmm(!a.sure && a.minute < 180 ? a.minute + 720 : a.minute)); }
        if (RING.matcher(low).find()) {
            Matcher in = IN.matcher(low);
            if (!low.contains("alarm") && in.find() && count1(in.group("n")) > 0) return one("set_timer", "seconds", (int) (in.group("n").matches("aadhe|adhe|half an") ? 1800 : count1(in.group("n")) * (in.group("u").startsWith("m") ? 60L : 3600L)), "label", "Wake up");
            At a = at(low); if (a == null) return null; for (String w : (low.substring(0, a.from) + " " + low.substring(a.to)).trim().split("[ ,]+")) if (!w.isEmpty() && !ALARM_WORDS.contains(w)) return null; int h = a.minute; if (!a.sure && h < 240) h += 720; return one("set_alarm", "at", hhmm(h)); }

        // things only the AI can do well: never typed somewhere or searched for instead
        if (FREE.matcher(low).matches()) return Collections.emptyList();

        // focus, blocking, limits
        if (TIMER.matcher(low).matches()) return one("start_focus");
        if (END.matcher(low).matches()) return one("end_focus");
        if ((m = MORE.matcher(low)).matches()) return one("extend_focus", "minutes", m.group("n") == null ? 5 : Math.max(1, Math.min(120, Integer.parseInt(m.group("n")))));
        if ((m = GOAL.matcher(low)).matches()) { int n = length(m.group("n") != null ? m.group("n") : m.group("m")); return n < 1 ? null : one("focus_goal", "minutes", n); }
        if ((m = DAILY_ROUND.matcher(low)).matches()) { Integer a = whole(m.group("a"), true); int n = m.group("n") != null ? length(m.group("n")) : m.group("m") != null ? length(m.group("m")) : 60; if (a != null && n > 0) return one("add_schedule", "days", "0,1,2,3,4,5,6", "at", hhmm(a), "minutes", n, "kind", "focus"); }
        if ((m = HARD.matcher(low)).matches()) { String l = m.group("n") != null ? m.group("n") : m.group("m"); return one("start_focus", "minutes", l == null ? null : Integer.valueOf(length(l)), "strict", "hard"); }
        if ((m = LEARN.matcher(low)).matches()) { String l = m.group("d") != null ? m.group("d") : m.group("e") != null ? m.group("e") : m.group("f"); return one("start_focus", "minutes", l == null ? null : Integer.valueOf(length(l))); }
        if ((m = SUBJ.matcher(low)).matches() && (low.split(" ").length > 1 && !low.equals(m.group("x")))) { String l = m.group("d") != null ? m.group("d") : m.group("e"); return one("start_focus", "minutes", l == null ? null : Integer.valueOf(length(l)), "tasks", cap(m.group("x"))); }
        if (NO_LIMIT.matcher(low).matches()) return one("limits", "what", "reels_a_day", "minutes", 0);
        if (NO_NIGHT.matcher(low).matches()) return one("limits", "what", "sleep", "on", false);
        if ((m = NIGHTLY.matcher(low)).matches()) { Integer a = m.group("a") == null ? Integer.valueOf(22 * 60) : whole(m.group("a"), true); return a == null ? null : one("limits", "what", "sleep", "on", true, "from", hhmm(a), "to", "06:00"); }
        List<Act> close = BlockGrammar.parse(t, low, now);
        if (close != null) return close;
        if ((m = ALLOW.matcher(t)).matches()) return all("unblock", m.group("x") != null ? m.group("x") : m.group("y"));
        if (MINE.matcher(low).matches()) return one("block", "name", "everything");
        if ((m = NOT_OPEN.matcher(t)).matches()) return all("block", m.group("x") != null ? m.group("x") : m.group("y") != null ? m.group("y") : m.group("z"));
        if (CLASS_ON.matcher(low).matches()) return one("class_mode");
        if ((m = CLASS_TILL.matcher(low)).matches()) { Integer b = whole(m.group("b"), false), a = m.group("a") == null ? null : whole(m.group("a"), false); if (b != null && b < 7 * 60 && !Text.p(".*(?:" + PART + "|am|pm).*").matcher(m.group("b")).matches()) b += 720; Calendar c = Calendar.getInstance(); c.setTimeInMillis(now); return b == null || (a != null && a > c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE) + 10) ? Collections.<Act>emptyList() : one("class_mode", "until", hhmm(b)); }
        if (CLASS.matcher(low).matches()) return one("class_mode");
        if (STREAK.matcher(low).matches()) return one("focus_stats", "period", "streak");
        if (TODAY_DONE.matcher(low).matches()) return one("focus_stats", "period", "today");
        if (WEEKLY.matcher(low).matches()) return one("focus_stats", "period", "week");
        if (NAP.matcher(low).matches()) return one("limits", "what", "sleep", "on", true, "from", "22:30", "to", "06:00");
        if ((m = ALL_BLOCK.matcher(low)).matches()) {
            List<Act> l = new ArrayList<>(one("block", "name", "everything"));
            String but = m.group("x") != null ? m.group("x") : m.group("y");
            if (but != null) for (String p : Kinds.parts(but)) if (!Text.p("(?:whats ?app|calls?|phone|messages?|sms|camera|calculator|clock|study apps?|veyro|notes)").matcher(p).matches()) l.add(new Act("unblock", "name", p));
            return l;
        }
        if (NO_BLOCK.matcher(low).matches()) return one("unblock", "name", "everything");
        if (WHAT.matcher(low).matches()) return one("show_block_list");
        if ((m = WITH_ME.matcher(low)).matches()) { Integer n = m.group("n") == null ? null : Text.minutes(m.group("n")); return m.group("n") != null && n == null ? null : one("start_focus", "minutes", n); }
        if (LEFT.matcher(low).matches()) return one("focus_status");
        if ((m = MODE.matcher(low)).matches()) return one("set_mode", "mode", m.group("m").startsWith("p") ? FocusEngine.PRODUCTIVE : FocusEngine.CREATIVE);
        if (NOMODE.matcher(low).matches()) return one("set_mode", "mode", "creative");
        if (HOLD.matcher(low).matches()) return one("media_control", "action", "play_pause", "timer", true);
        if (BREAK.matcher(low).matches()) return one("pause_focus");
        if ((m = NIGHT.matcher(low)).matches()) { Integer a = whole(m.group("a"), true), b = whole(m.group("b"), false); return a == null || b == null ? null : one("limits", "what", "sleep", "on", true, "from", hhmm(a), "to", hhmm(b)); }
        if ((m = REELS.matcher(low)).matches()) return one("limits", "what", "reels_a_day", "minutes", Integer.valueOf(m.group("n") != null ? m.group("n") : m.group("o") != null ? m.group("o") : m.group("r")));
        if ((m = DND.matcher(low)).matches()) return one("do_not_disturb", "on", !("off".equals(m.group("a")) || (m.group("b") != null && m.group("b").matches("off|band|hata.*"))));
        if ((m = BLOCK.matcher(t)).matches()) { List<Act> l = new ArrayList<>(); for (String p : Kinds.parts(m.group("x"))) l.add(new Act(m.group("u") == null ? "block" : "unblock", "name", p)); return l.isEmpty() || l.size() > 8 ? null : l; }
        if ((m = CLOSE.matcher(t)).matches()) {                                             // "games band karo" can only mean blocking; "Chrome band karo" is something else
            List<Act> l = new ArrayList<>();
            List<String> parts = Kinds.parts(m.group("x"));
            for (String p : parts) if (!Kinds.of(p).isEmpty() && !(Kinds.of(p).equals(Kinds.ALL) && low.startsWith(m.group("x").toLowerCase(Locale.ROOT)))) l.add(new Act("block", "name", p));
            if (!l.isEmpty() && l.size() == parts.size()) return l;
        }

        // people
        if ((m = KHOLO.matcher(t)).matches()) {                                             // "WhatsApp kholo aur Amritansh ko hi bhejo"
            List<Act> l = understood(m.group("r"), now);
            return l != null && !l.isEmpty() && l.get(0).is("send_text", "answer_unread", "unread_messages", "reply_chat", "exam", "call") ? l : Collections.<Act>emptyList();
        }
        if ((m = CALL.matcher(t)).matches()) return one("call", "who", m.group("x"), "app", m.group("w") == null ? null : "whatsapp");
        if ((m = SHARE.matcher(low)).matches()) return one("exam", "action", m.group("c") != null ? "calendar" : "whatsapp");
        if ((m = TO.matcher(t)).matches()) return one("exam", "action", "whatsapp", "who", m.group("x"));
        if ((m = SEND.matcher(t)).matches() && !THINGS.matcher(m.group("x")).matches()) return one("send_text", "who", m.group("w"), "text", m.group("x"), "app", m.group("a").toLowerCase(Locale.ROOT));
        if ((m = TEXT.matcher(t)).matches() && !m.group("w").matches("(?i).* (?:on|over|via|in) .*")) return one("send_text", "who", m.group("w"), "text", m.group("x"), "app", "whatsapp");
        if ((m = REPLY.matcher(t)).matches()) return one("reply_chat", "who", m.group("x") != null ? m.group("x") : m.group("y"), "hint", m.group("h") != null ? m.group("h") : m.group("i"));
        if ((m = TELL.matcher(t)).matches() && !THINGS.matcher(m.group("x")).matches()) return one("send_text", "who", m.group("w"), "text", m.group("x"), "app", "whatsapp");
        if ((m = ASK.matcher(t)).matches()) return one("send_text", "who", m.group("w"), "text", m.group("x"), "app", "whatsapp");
        if ((m = SEND_HI.matcher(t)).matches() && !THINGS.matcher(m.group("x")).matches()) return one("send_text", "who", m.group("w"), "text", m.group("x"), "app", "whatsapp");

        // studying
        if ((m = TUBE.matcher(t)).matches()) return one("study_youtube", "action", "search", "text", m.group("x"));
        if ((m = CHANNEL.matcher(t)).matches()) return one("study_youtube", "action", "allow_channel", "text", m.group("x"));
        if (VIDEO.matcher(low).matches()) return one("video_notes");
        if ((m = ASKME.matcher(t)).matches()) return one("study", "mode", "quiz", "topic", m.group("x") != null ? m.group("x") : m.group("y"));
        if ((m = MOCK.matcher(t)).matches()) { String x = m.group("x") != null ? m.group("x") : m.group("y") != null ? m.group("y") : m.group("z"); return x == null ? one("reply", "text", "A test about what? Name the subject and the chapter.") : one("mock_test", "topic", x); }
        if ((m = DOUBT.matcher(t)).matches()) return one("doubt", "action", "add", "text", m.group("x"));
        if (ANY_WORK.matcher(low).matches()) return one("homework", "action", "list");
        if ((m = NO_LIST.matcher(low)).matches()) { String x = m.group("x") != null ? m.group("x") : m.group("y"); return x.startsWith("ex") || x.startsWith("t") ? one("exam", "action", "plan") : x.startsWith("h") ? one("homework", "action", "list") : one("doubt", "action", "list"); }
        if (HELP.matcher(low).matches() || SOLVE.matcher(low).matches()) return one("study", "mode", "homework");
        if ((m = FRIENDS.matcher(t)).matches()) { String x = m.group("x") != null ? m.group("x") : m.group("y"); return one("friend", "action", "start", "who", x == null ? null : cap(x)); }
        if ((m = TEACH_LANG.matcher(low)).matches()) return one("study", "mode", "language", "topic", m.group("x") != null ? m.group("x") : m.group("y"));
        if ((m = DONE.matcher(low)).matches()) return one("homework", "action", "done", "what", m.group("s"));
        if ((m = WORK.matcher(t)).matches() && !m.group("x").matches("(?i)(?:kya|batao|bata|dikhao|karna|karni|karo|hai|help|me|mein|with|do)\\b.*")) {
            Calendar c = Calendar.getInstance(); c.setTimeInMillis(now);
            String about = m.group("s"), when = m.group("d");
            if (about.matches("(?i)aaj|kal|parso|abhi")) { if (when == null && !about.matches("(?i)aaj|abhi")) when = about; about = null; } else if (about.matches("(?i)mer[aie]|hamar[aie]|tumhar[aie]|apn[aie]|usk[aie]|isk[aie]|unk[aie]|k[aio]n")) about = null;
            String[] d = StudyGrammar.due(m.group("x") + (when == null ? "" : " " + when), c);
            if (about == null) { Matcher first = Text.p("^(?<s>" + SUBJECT + ") (?:ka |ki |ke )?(?<x>.{2,})$").matcher(d[0]); if (first.matches()) { about = first.group("s"); d[0] = first.group("x"); } }
            return d[0].length() < 2 ? null : one("homework", "action", "add", "what", d[0], "subject", about, "due", d[1]);
        }
        if ((m = EXAM_DAY.matcher(t)).matches()) { String d = date(m.group("d"), now); if (!d.isEmpty() && !NO_EXAM.matcher(m.group("s")).matches()) return one("exam", "action", "add", "subject", cap(m.group("s")), "date", d); }
        for (Pattern p : new Pattern[]{EXAM_HI, EXAM}) if ((m = p.matcher(t)).matches()) {
            String d = date(m.group("d"), now);
            if (!d.isEmpty() && !NO_EXAM.matcher(m.group("s")).matches()) return one("exam", "action", "add", "subject", cap(m.group("s")), "date", d);
        }
        if (DAILY.matcher(low).matches()) return one("study", "mode", "daily_5");
        if ((m = CARDS.matcher(t)).matches()) {
            String x = m.group("x") != null ? m.group("x") : m.group("y") != null ? m.group("y") : m.group("z");
            if (x.matches("(?i)(?:ek |iska |iski |is )?(?:photo|picture|image|pic|notes?|page|book|copy|text ?book)s?(?: (?:khich|kheech|khinch|khich|le|click)\\w*(?: ke| kar| karke)?)?")) return one("make_questions", "from", "photo");
            if (x.matches("(?i)(?:screen|what'?s on (?:my |the )?screen)")) return one("make_questions", "from", "screen");
            if (x.matches("(?i)(?:video|lecture)")) return one("video_notes");
            return x.matches("(?i)(?:it|this|that|these|me|isse|iss?|us|uss?e?)") || x.length() < 3 ? null : one("make_questions", "from", "text", "topic", x);
        }
        if ((m = QUIZ.matcher(t)).matches()) return m.group("p") != null ? one("make_questions", "from", "photo") : m.group("x").matches("(?i)(?:mujh|mera|meri|mere|is|iss|ye|yeh)") ? null : one("study", "mode", "quiz", "topic", m.group("x"));
        if (PLAN.matcher(low).matches()) return one("exam", "action", "plan");
        if ((m = TEACH.matcher(t)).matches()) return one("study", "mode", "teach_back", "topic", m.group("x"));
        if ((m = SPEAK.matcher(low)).matches()) return one("study", "mode", "language", "topic", m.group("x"));

        // the rest of the day
        if (CALENDAR.matcher(low).matches()) return one("exam", "action", "calendar");
        if ((m = NOTE_IN.matcher(t)).matches()) return one("clipboard", "action", "paste", "into", m.group("a").toLowerCase(Locale.ROOT).replace("whats app", "whatsapp").replaceAll("^note$", "notes"), "text", cap(m.group("x")));
        if (VOLUME.matcher(low).matches()) return one("set_volume", "level", 100);
        if (HOME.matcher(low).matches()) return one("phone_key", "key", "home");
        if ((m = PASTE.matcher(low)).matches()) return one("clipboard", "action", "paste", "into", m.group("x") != null ? m.group("x") : m.group("y") != null ? m.group("y") : m.group("z"));
        if ((m = NOTE.matcher(t)).matches()) { String x = m.group("x") != null ? m.group("x") : m.group("y") != null ? m.group("y") : m.group("z"); return x.matches("(?i)to (?:my|the|our|his|her|a) .*") ? Collections.<Act>emptyList() : x.trim().length() < 2 || x.matches("(?i)(?:it|this|that|ye|yeh|isko|ise|from .*|for (?:this|the) .*)") ? null : one("clipboard", "action", "paste", "into", "notes", "text", cap(x)); }
        if ((m = BRIGHT.matcher(low)).matches()) return m.group("x").matches("full|max") ? one("set_brightness", "level", 100) : one("change_brightness", "delta", m.group("x").matches("kam|ghata.*|low|down|decrease") ? -20 : 20);
        if ((m = PANEL.matcher(low)).matches()) { String x = m.group("x").replace("-", ""); return one("open_panel", "what", x.matches("data|net|internet") ? "mobile data" : x.equals("gps") ? "location" : x.matches("flight mode|aeroplane mode") ? "airplane mode" : x); }
        if (HUSH.matcher(low).matches()) return one("stop");
        if (NEXT.matcher(low).matches()) return one("media_control", "action", "next");
        if (MUSIC.matcher(low).matches()) return one("media_control", "action", "play_pause");
        if (BACK.matcher(low).matches()) return one("phone_key", "key", "back");
        if ((m = NAME.matcher(t)).matches() && !m.group().matches("(?i).*\\b(?:when|if|later|back|a|the|kya|on|in|at|now|tomorrow|please)\\b.*")) return one("remember", "fact", "My name is " + cap(m.group("x") != null ? m.group("x") : m.group("y")));
        if ((m = KEEP.matcher(t)).matches()) return one("remember", "fact", cap(m.group("x") != null ? m.group("x") : m.group("y")));
        if (TABLE.matcher(low).matches()) return one("exam", "action", "plan");
        if (CAMERA.matcher(low).matches()) return one("open_application", "name", "camera");
        if (TODAY.matcher(low).matches()) return one("tell_date");
        if (POWER.matcher(low).matches()) return one("system_status");
        if ((m = SONG.matcher(t)).matches()) return one("play_youtube", "query", m.group("x") + (m.group("k") == null ? " " + m.group("v") : m.group("k").equalsIgnoreCase("bhajan") ? " bhajan" : " songs"));
        if ((m = WAY.matcher(t)).matches()) { String x = m.group("x") != null ? m.group("x") : m.group("y"); return Text.p("(?:sleep|bed|do|study|the point|next .*|my .*notes)").matcher(x).matches() ? null : one("web_search", "query", x, "engine", "maps"); }
        if (low.matches("(?:(?:can|do) you )?hear me|are you (?:listening|there)|(?:kya )?(?:tum |tu |aap )?(?:mujhe )?sun (?:rahe|raha|rahi|sakte|sakti) (?:ho|hai|hain)")) return one("reply", "text", "Yes, I hear you.");
        if (BYE.matcher(low).matches()) return one("reply", "text", "Bye. I'm here when you need me.");
        if (GN.matcher(low).matches()) return one("reply", "text", "Good night. Sleep well.");
        if ((m = Text.p("^(?:good (?<x>morning|afternoon|evening)|(?<y>gm|suprabhat|shubh prabhat))$").matcher(low)).matches()) return one("reply", "text", "Good " + (m.group("x") != null ? m.group("x") : "morning") + ". What do you want to do first?");
        List<Act> more = PlainEnglish.parse(t, low, now);
        if (more != null) return more;
        return t.equals(said) || !Hinglish.DEVA.matcher(said).find() ? null : StudyGrammar.parse(t);      // the study sentences, too, from Hindi letters
    }

    private static List<Act> chats(String low) {
        if (low.matches("(?:please )?(?:check|read|see) (?:my |the )?whatsapp|(?:mera |meri )?whatsapp (?:check|read|dekho|padho|dekh lo)(?: karo| kar do| kar lo)?")) return one("unread_messages", "app", "whatsapp");
        if (!CHATS.matcher(low).find()) return null;
        boolean unread = UNREAD.matcher(low).find(), answer = ANSWERS.matcher(low).find();
        if (!unread && !((answer || READS.matcher(low).find()) && EVERY.matcher(low).find())) return null;
        String[] words = low.replaceAll("[^a-z' ]", " ").trim().split("\\s+");
        for (String w : words) if (!CHAT_WORDS.contains(w)) return null;
        String app = low.contains("whatsapp") ? "whatsapp" : null;
        return answer ? one("answer_unread", "app", app) : READS.matcher(low).find() || words.length <= 4 ? one("unread_messages", "app", app) : null;
    }

    private static List<Act> remind(String t, long now) {
        String on = "";
        Matcher every = REPEAT.matcher(t);
        if (every.find()) { on = every.group("d") == null ? "0,1,2,3,4,5,6" : every.group("d").matches("(?:every )?weekdays?") ? "0,1,2,3,4" : weekdays(every.group("d")); t = (t.substring(0, every.start()) + " " + t.substring(every.end())).replaceAll("\\s+", " ").trim(); }
        Act known = on.isEmpty() && t.startsWith("remind") ? SkillsGrammar.parse(t) : null;      // plain English, the way it always was
        if (known != null && !DAY.matcher(known.str("about")).find()) return Collections.singletonList(known);
        String rest = REMIND.matcher(t).replaceFirst(" ");
        boolean asks = Text.p("^(?:mujhe |mereko |please |zara )*(?:yaad dila|yaad kara|remind me|set a reminder|reminder)").matcher(t).lookingAt();
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(now);
        Matcher in = IN.matcher(rest);
        long seconds = 0;
        if (!on.isEmpty()) {
            At a = at(rest);
            if (a == null) return one("reply", "text", "At what time?");
            rest = rest.substring(0, a.from) + " | " + rest.substring(a.to);
            int minute = !a.sure && a.minute < 7 * 60 ? a.minute + 720 : a.minute;
            Calendar g = (Calendar) c.clone();
            g.set(Calendar.HOUR_OF_DAY, minute / 60); g.set(Calendar.MINUTE, minute % 60); g.set(Calendar.SECOND, 0); g.set(Calendar.MILLISECOND, 0);
            while (g.getTimeInMillis() <= now || !on.contains(String.valueOf((g.get(Calendar.DAY_OF_WEEK) + 5) % 7))) g.add(Calendar.DATE, 1);
            seconds = (g.getTimeInMillis() - now + 999) / 1000;
        } else if (in.find() && count1(in.group("n")) > 0) {
            boolean half = in.group("n").matches("aadhe|adhe|half an"), minutes = in.group("u").startsWith("m");
            seconds = half ? 1800 : count1(in.group("n")) * (minutes ? 60L : 3600L);
            rest = rest.substring(0, in.start()) + " " + rest.substring(in.end());
        } else {
            At a = at(rest);
            if (a != null) rest = rest.substring(0, a.from) + " | " + rest.substring(a.to);
            Matcher d = DAY.matcher(rest);
            int days = -1;
            boolean night = false;
            if (d.find()) { days = days(d, c); night = d.group().startsWith("tonight") || d.group().startsWith("this evening"); rest = rest.substring(0, d.start()) + " | " + rest.substring(d.end()); }
            if (a == null) {
                if (days < 1) return asks ? one("reply", "text", tidy(rest).length() < 2 ? "What should I remind you about, and when?" : "When should I remind you?") : null;
                Matcher p = Text.p("\\b(?:" + PART + ")(?: ko| me| mein)?\\b").matcher(rest);
                a = new At(); a.sure = true; a.minute = 8 * 60;
                if (p.find()) { a.minute = p.group().matches("sha.*|even.*") ? 18 * 60 : p.group().matches("ra.*|nig.*|ton.*") ? 21 * 60 : p.group().matches("dop.*|aft.*") ? 14 * 60 : 8 * 60; rest = rest.substring(0, p.start()) + " | " + rest.substring(p.end()); }
            }
            int minute = a.minute, today = c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE);
            if (!a.sure) {
                if (night) minute = minute < 720 ? minute + 720 : minute;
                else if (days >= 1) minute = minute < 7 * 60 ? minute + 720 : minute;          // "tomorrow at 5" is the afternoon, "at 8" the morning
                else if (minute <= today && minute + 720 > today && minute < 720) minute += 720;
            }
            Calendar g = (Calendar) c.clone();
            g.set(Calendar.HOUR_OF_DAY, minute / 60); g.set(Calendar.MINUTE, minute % 60); g.set(Calendar.SECOND, 0); g.set(Calendar.MILLISECOND, 0);
            g.add(Calendar.DATE, Math.max(0, days));
            if (days < 1 && g.getTimeInMillis() <= now) g.add(Calendar.DATE, 1);
            seconds = (g.getTimeInMillis() - now + 999) / 1000;
        }
        String about = tidy(rest);
        return seconds < 1 ? null : about.length() < 2 ? one("reply", "text", "What should I remind you about?") : one("remind_me", "about", cap(about), "seconds", (int) seconds, "days", on);
    }
    private static final Pattern REPEAT = Text.p("\\b(?:roz|rozana|har roz|har din|daily|every ?day|each day)(?: ko)?\\b|\\b(?:every |har |each |on (?=weekdays|(?:sun|mon|tues|wednes|thurs|fri|satur)days))(?<d>weekdays?|(?:(?:" + String.join("|", WEEK) + ")s?)(?:(?:,? and |,? aur |, ?)(?:every )?(?:" + String.join("|", WEEK) + ")s?)*)(?: ko)?(?![a-z])");
    private static String weekdays(String t) {
        java.util.TreeSet<Integer> d = new java.util.TreeSet<>();
        for (String w : t.split("(?i),? and |,? aur |, ?")) for (int i = 0; i < 7; i++) if (Text.p("(?:every )?(?:" + WEEK[i] + ")s?").matcher(w.trim()).matches()) d.add((i + 6) % 7);
        StringBuilder b = new StringBuilder();
        for (int i : d) b.append(b.length() > 0 ? "," : "").append(i);
        return b.toString();
    }
    /** "dedh ghanta" as 90 minutes; 0 when it's no length. */
    static int length(String t) {
        Matcher m = Text.p("(" + MANY + ") ?(min\\w*|h\\w*|gh\\w*)").matcher(t.trim());
        if (!m.matches()) return 0;
        String n = m.group(1).toLowerCase(Locale.ROOT);
        double x = n.startsWith("aadh") || n.startsWith("half") ? .5 : n.equals("dedh") ? 1.5 : n.startsWith("dha") ? 2.5 : n.equals("a") || n.equals("an") ? 1 : count(n);
        return (int) Math.max(0, Math.min(480, Math.round(x * (m.group(2).toLowerCase(Locale.ROOT).startsWith("m") ? 1 : 60))));
    }
    /** The same action for each of several names. */
    private static List<Act> all(String tool, String names) { List<Act> l = new ArrayList<>(); for (String p : Kinds.parts(names)) l.add(new Act(tool, "name", p)); return l.isEmpty() || l.size() > 8 ? null : l; }
    private static String tidy(String rest) {
        String about = rest.replaceAll("[|,]", " ").replaceAll("\\s+", " ").trim();
        for (String was = ""; !was.equals(about); ) { was = about; about = about.replaceAll("^(?:ki|ke|ka|ko|to|about|that|for|and|mujhe|mereko|mere ko|please|liye|ke liye|zara|at|on)\\b ?", "").replaceAll(" ?\\b(?:ki|ke|ka|ko|mujhe|mereko|please|liye|ke liye|at|on|by)$", "").trim(); }
        return about;
    }
    private static int count1(String w) { return w.matches("aadhe|adhe|half an|an|a") ? 1 : count(w); }

    /** The whole text as a time. evening: a bare number means the evening. */
    static Integer whole(String t, boolean evening) {
        t = t.trim();
        At a = at(t.matches("\\d{1,2}") ? t + " baje" : t);
        if (a == null || a.from != 0 || a.to < t.length()) return null;
        return a.sure ? a.minute : evening ? a.minute >= 720 ? 0 : a.minute >= 6 * 60 ? a.minute + 720 : a.minute : a.minute;
    }
    private static String cap(String s) { s = s.trim(); return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1); }
    static List<Act> one(String tool, Object... pairs) {
        List<Object> l = new ArrayList<>();
        for (int i = 0; i + 1 < pairs.length; i += 2) if (pairs[i + 1] != null && !"".equals(pairs[i + 1])) { l.add(pairs[i]); l.add(pairs[i + 1] instanceof String ? ((String) pairs[i + 1]).trim() : pairs[i + 1]); }
        return Collections.singletonList(new Act(tool, l.toArray()));
    }
}
