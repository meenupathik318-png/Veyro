package in.veyro.core;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Commands that only make sense on a phone, plus "on my pc, ..." for the paired computer. */
final class PhoneGrammar {
    private PhoneGrammar() {}
    private static final Pattern
            PC = Text.p("^(?:on|in) (?:my |the )?(?:pc|computer|laptop)[, ]+(.+)$|^(?:tell|ask) (?:my |the )?(?:pc|computer|laptop) to (.+)$|^(.+?) on (?:my |the )(?:pc|computer|laptop)$"),
            TORCH = Text.p("^(?:turn|switch|put) (on|off)(?: the| my)? (?:torch|flash ?light)$|^(?:turn |switch )?(?:the |my )?(?:torch|flash ?light)(?: (on|off))?$|^(?:torch|flash ?light) (jalao|chalu karo|band karo|bujhao|off karo|on karo)$|^(open|start|close|stop) (?:the |my )?(?:torch|flash ?light)$"),
            CALL = Text.p("^(?:call|phone|ring|dial)(?: up)? (?!it\\b|the\\b|this\\b|that\\b|of duty)(.+?)(?: on (whatsapp))?$|^(.+?) ko (?:call|phone) (?:karo|lagao|kar do|laga do)$"),
            TEXT = Text.p("^(?:send (?:a )?(?:message|text|whatsapp)(?: message)? to|text|message|whatsapp) (.+?)(?: (?:saying|that says|that|:)|:) (.+)$"),
            TEXT_HI = Text.p("^(?:whatsapp (?:pe|par|me|mein) )?(.{2,40}?) ko (?:whatsapp (?:pe|par|me|mein) )?(?:message|msg|whatsapp|text) (?:karo|kar do|kardo|bhejo|bhej do|likho|likh do)(?: ki| ke| that|:|,)? (.+)$|^whatsapp (?:pe|par|me|mein) (.{2,40}?) ko (.+?) (?:bhejo|bhej do|bhejdo|likho|likh do|bol do|bolo)$"),
            ALARM = Text.p("^(?:set|put|make)(?: an| the| me an)? alarm (?:for|at) (.+)$|^wake me(?: up)? (at .+)$"),
            BRIGHT = Text.p("^(?:set |turn |make )?(?:the )?(?:screen )?brightness (?:to |at )?(\\d{1,3}|up|down|max|full)(?: ?%| percent)?$|^(increase|decrease|raise|lower|reduce) (?:the )?(?:screen )?brightness$"),
            DND = Text.p("^(?:turn|switch) (on|off) (?:do not disturb|dnd|silent mode)$|^(?:do not disturb|dnd)(?: (on|off))?$"),
            NOTIF = Text.p("^(?:read|check|show|what are|any)(?: me)?(?: my| the)?(?: new| latest)? notifications$|^(?:what did i miss|any(?: new)? messages)$"),
            PANEL = Text.p("^(?:turn (?:on|off)|open|switch (?:on|off)|connect(?: to)?)(?: the| my)? (wi-?fi|bluetooth|mobile data|hotspot|location|airplane mode)(?: settings)?$"),
            NAV = Text.p("^(?:go )?(home|recents|recent apps)(?: screen)?$|^(?:press |go to )(?:the )?(home)(?: button| screen)?$");

    static List<Act> parse(String text) {
        String t = text.trim().replaceAll("[.!?]+$", "");
        List<Act> out = new ArrayList<>();
        Act a = one(t);
        if (a == null) return null;
        out.add(a);
        return out;
    }

    private static Act one(String t) {
        Matcher m = PC.matcher(t);
        if (m.matches()) {
            String what = Rx.first(m).trim();
            if (m.group(3) == null || (!what.toLowerCase().matches("(?:find|search for|locate|look for|where).*") && !Grammar.parse(what).isEmpty())) return new Act("on_pc", "command", what);
        }
        if ((m = TORCH.matcher(t)).matches()) {
            String w = Rx.or(Rx.first(m), "on").toLowerCase();
            return new Act("torch", "on", !w.matches("(?:off|b|close|stop).*"));
        }
        if ((m = TEXT.matcher(t)).matches()) return new Act("send_text", "who", m.group(1), "text", m.group(2), "app", t.toLowerCase().contains("sms") ? "sms" : "whatsapp");
        if ((m = TEXT_HI.matcher(t)).matches()) return new Act("send_text", "who", Rx.or(m.group(1), m.group(3)), "text", Rx.or(m.group(2), m.group(4)), "app", "whatsapp");
        if ((m = CALL.matcher(t)).matches()) return new Act("call", "who", Rx.or(m.group(1), m.group(3)), "app", m.group(2));
        if ((m = ALARM.matcher(t)).matches()) {
            String when = Rx.first(m);
            Integer at = Text.clock(when.matches("(?i)at .*") ? when : "at " + when);
            boolean said = when.toLowerCase().matches(".*(?:a\\.?m|p\\.?m|morning|evening|night|afternoon|noon).*");
            if (at != null) return new Act("set_alarm", "at", Text.hhmm(said || at < 780 ? at : at - 720));           // a bare "7" for an alarm is the morning
        }
        if ((m = BRIGHT.matcher(t)).matches()) {
            String w = Rx.first(m).toLowerCase();
            if (w.matches("\\d+")) return new Act("set_brightness", "level", Math.min(100, Integer.parseInt(w)));
            if (w.equals("max") || w.equals("full")) return new Act("set_brightness", "level", 100);
            return new Act("change_brightness", "delta", w.matches("up|increase|raise") ? 20 : -20);
        }
        if ((m = DND.matcher(t)).matches()) return new Act("do_not_disturb", "on", !"off".equalsIgnoreCase(Rx.first(m)));
        if (NOTIF.matcher(t).matches()) return new Act("read_notifications");
        if ((m = PANEL.matcher(t)).matches()) return new Act("open_panel", "what", m.group(1).toLowerCase().replace("-", ""));
        if ((m = NAV.matcher(t)).matches()) return new Act("phone_key", "key", Rx.first(m).toLowerCase().startsWith("recent") ? "recents" : "home");
        return null;
    }
}
