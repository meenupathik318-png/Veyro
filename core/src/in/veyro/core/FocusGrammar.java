package in.veyro.core;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.TreeSet;
import java.util.regex.Matcher;

/** Focus sessions, Pomodoro, tasks, block list, study channels, schedules and stats. */
final class FocusGrammar {
    private FocusGrammar() {}

    static List<Act> parse(String text) {
        String t = Text.strip(text.trim().replaceAll("[.!?]+$", ""), ""), low = t.toLowerCase();
        if (low.length() != t.length()) t = low;
        List<Act> r = control(low);
        if (r == null) r = pomodoro(t);
        if (r == null) r = start(t, low);
        if (r == null) r = tasks(t, low);
        if (r == null) r = blocking(t, low);
        if (r == null) r = channels(t, low);
        if (r == null) r = schedules(low);
        if (r == null) r = stats(low);
        if (r == null) r = modes(low);
        return r;
    }

    private static List<Act> one(String tool, Object... args) { List<Act> l = new ArrayList<>(); l.add(new Act(tool, args)); return l; }

    static String strictness(String t) { return Rx.has("f.strictness.0", t) ? "hard" : Rx.has("f.strictness.1", t) ? "easy" : null; }

    static List<String> split(String text) {
        List<String> out = new ArrayList<>();
        for (String p : Rx.get("f.LIST_SPLIT").split(text)) {
            p = Rx.sub("f.split_list.0", Text.strip(p, " .:-"), "").trim();
            if (!p.isEmpty()) out.add(p);
        }
        return out;
    }

    /** {the sentence without its task list, the tasks joined with "; " or null} */
    private static String[] tail(String text) {
        Matcher m = Rx.in("f.task_tail.0", text);
        if (m == null) return new String[]{text, null};
        List<String> items = split(m.group("list"));
        return new String[]{Text.strip(text.substring(0, m.start()), " ,"), items.isEmpty() ? null : String.join("; ", items)};
    }

    private static List<Act> start(String t, String low) {
        if (Rx.has("f.start_focus.0", low)) return null;
        Matcher s = Rx.at("f.start_focus.1", low);
        String rest = s != null ? low.substring(s.end()) : low, restT = t.substring(t.length() - rest.length());
        Integer minutes = Text.minutes(rest);
        if (!Rx.has("f.start_focus.2", rest) && !(minutes != null && Rx.has("f.start_focus.3", rest))) return null;
        if (Rx.at("f.start_focus.4", rest) != null && minutes == null) return null;           // "focus on brave" is a window
        boolean verb = s != null && !s.group().trim().isEmpty();
        if (!(verb || minutes != null || Rx.full("f.start_focus.5", rest) != null || Rx.at("f.start_focus.6", rest) != null)) return null;
        String[] parts = tail(restT);
        String left = Rx.sub("f.DUR", parts[0].toLowerCase(), " ");
        left = Rx.sub("f.start_focus.7", left, " ");
        String subject = null;
        Matcher m = Rx.at("f.start_focus.8", left);
        if (m != null && !Rx.has("f.start_focus.9", m.group(1))) {
            subject = m.group(1).trim();
            left = left.substring(0, m.start(1)) + " " + left.substring(m.end(1));
        }
        left = Rx.sub("f.start_focus.10", left, " ");
        if (!Rx.sub("f.start_focus.11", left, "").isEmpty()) return null;
        if (minutes != null && (minutes < 1 || minutes > 480)) return null;
        String tasks = parts[1];
        if (subject != null && !Text.set("it|this|that").contains(subject)) {
            String big = Character.toUpperCase(subject.charAt(0)) + subject.substring(1);
            tasks = tasks == null ? big : big + "; " + tasks;
        }
        return one("start_focus", "minutes", minutes, "strict", strictness(rest), "tasks", tasks);
    }

    private static Integer some(Integer n) { return n == null || n == 0 ? null : n; }

    private static List<Act> pomodoro(String t) {
        String low = t.toLowerCase();
        if (!Rx.has("f.pomodoro.0", low) || Rx.has("f.pomodoro.1", low) || Rx.has("f.pomodoro.2", low)) return null;
        String[] parts = tail(t);
        String b = parts[0].toLowerCase();
        Integer work = null, rest = null, cycles = null;
        Matcher m = Rx.in("f.pomodoro.3", b);
        if (m != null) { work = Integer.valueOf(m.group(1)); rest = Integer.valueOf(m.group(2)); }
        else {
            m = Rx.in("f.pomodoro.4", b);
            if (m != null) work = some(Text.number(m.group(1)));
            m = Rx.in("f.pomodoro.5", b);
            if (m != null) rest = some(Text.number(m.group(1)));
        }
        m = Rx.in("f.pomodoro.6", b);
        if (m != null && some(Text.number(m.group(1))) != null) cycles = Text.number(m.group(1));
        else if (work == null) {
            Integer total = Text.minutes(b);
            if (total != null && total >= 30) cycles = Math.max(1, Math.round(total / 30f));
        }
        return one("start_pomodoro", "work", work, "short", rest, "cycles", cycles, "strict", strictness(b), "tasks", parts[1]);
    }

    private static List<Act> control(String low) {
        String[] names = {"end_focus", "pause_focus", "resume_focus", "skip_break", "focus_status"};
        for (int i = 0; i < names.length; i++) if (Rx.full("f.session_control." + i, low) != null) return one(names[i]);
        Matcher m = Rx.full("f.session_control.5", low);
        return m == null ? null : one("set_focus_strictness", "strict", "easy".equals(Rx.first(m)) ? "easy" : "hard");
    }

    private static List<Act> tasks(String t, String low) {
        Matcher m = Rx.full("f.tasks.0", t);
        if (m != null) {
            String text = Rx.first(m);
            List<Act> out = new ArrayList<>();
            if (Rx.has("f.tasks.1", text)) for (String i : split(text)) out.add(new Act("add_task", "task", i));
            else out.add(new Act("add_task", "task", text.trim()));
            return out;
        }
        m = Rx.full("f.tasks.2", t);
        if (m != null) {
            String text = Rx.first(m).trim();
            if (Rx.full("f.tasks.3", text) != null) return one("complete_task");
            if (Rx.has("f.tasks.4", text) || Rx.at("f.tasks.5", text) != null) return null;
            return one("complete_task", "task", text);
        }
        if (Rx.full("f.tasks.6", low) != null) return one("complete_task");
        m = Rx.full("f.tasks.7", t);
        if (m != null) return one("uncomplete_task", "task", Rx.first(m).trim());
        m = Rx.full("f.tasks.8", t);
        if (m != null) return one("remove_task", "task", Rx.first(m).trim());
        if (Rx.full("f.tasks.9", low) != null) return one("list_tasks");
        return Rx.full("f.tasks.10", low) != null ? one("clear_tasks") : null;
    }

    private static List<Act> blocking(String t, String low) {
        if (Rx.full("f.blocking.0", low) != null) return one("show_block_list");
        if (Rx.full("f.blocking.1", low) != null) return one("setup_browser_rules");
        Matcher m = Rx.full("f.blocking.2", t);
        if (m == null) m = Rx.full("f.blocking.3", t);
        List<Act> out = new ArrayList<>();
        if (m != null) {
            for (String n : split(m.group(1))) {
                if (Text.set("everything|all|it all").contains(n.toLowerCase())) return one("end_focus");
                out.add(new Act("unblock", "name", n));
            }
            return out;
        }
        m = Rx.full("f.blocking.4", t);
        if (m == null) return null;
        for (String n : split(Rx.first(m))) {
            n = Rx.sub("f.blocking.5", n, "");
            if (n.split("\\s+").length > 4) return null;
            if (Text.set("distractions|everything|all distractions").contains(n.toLowerCase())) return one("set_mode", "mode", "productivity");
            out.add(new Act("block", "name", n));
        }
        return out.isEmpty() ? null : out;
    }

    private static List<Act> channels(String t, String low) {
        Matcher m = Rx.full("f.channels.0", t);
        if (m != null) return one("add_study_channel", "channel", Rx.sub("f.channels.1", Rx.first(m), "").trim());
        m = Rx.full("f.channels.2", t);
        if (m != null) return one("remove_study_channel", "channel", m.group(1).trim());
        return Rx.full("f.channels.3", low) != null ? one("list_study_channels") : null;
    }

    static String days(String t) {
        if (Rx.has("f.parse_days.0", t)) return "0,1,2,3,4,5,6";
        if (Rx.has("f.parse_days.1", t)) return "0,1,2,3,4";
        if (Rx.has("f.parse_days.2", t)) return "5,6";
        TreeSet<Integer> found = new TreeSet<>();
        Matcher m = Rx.get("f.parse_days.3").matcher(t);
        while (m.find()) found.add("mon|tue|wed|thu|fri|sat|sun".indexOf(m.group(1).substring(0, 3).toLowerCase()) / 4);
        if (found.isEmpty()) {
            int today = (Calendar.getInstance().get(Calendar.DAY_OF_WEEK) + 5) % 7;
            if (Rx.has("f.parse_days.4", t)) found.add((today + 1) % 7);
            else if (Rx.has("f.parse_days.5", t)) found.add(today);
            else return null;
        }
        return found.toString().replaceAll("[\\[\\] ]", "");
    }

    private static List<Act> schedules(String low) {
        if (Rx.full("f.schedules.0", low) != null) return one("list_schedules");
        Matcher m = Rx.full("f.schedules.1", low);
        if (m != null && Rx.has("f.schedules.2", low)) {
            String which = Rx.has("f.schedules.3", low) && m.group(2) == null ? "all" : Rx.or(m.group(2), Rx.or(m.group(1), "it"));
            return one("remove_schedule", "which", which.trim());
        }
        if (!(Rx.has("f.schedules.4", low) || (Rx.has("f.schedules.5", low) && Rx.has("f.schedules.6", low))) || !Rx.has("f.schedules.7", low)) return null;
        Integer at = Text.clock(low), minutes = Text.minutes(low);
        Matcher span = Rx.in("f.schedules.8", low);
        if (span != null) {
            Integer a = Text.clock("at " + span.group(1)), b = Text.clock("at " + span.group(2));
            if (a != null && b != null) { at = a; minutes = b > a ? b - a : b - a + 1440; }
        }
        if (at == null) return null;
        String days = days(low);
        return one("add_schedule", "days", days == null ? "0,1,2,3,4,5,6" : days, "at", Text.hhmm(at), "minutes", some(minutes) == null ? 60 : minutes,
                "kind", Rx.has("f.schedules.9", low) ? "pomodoro" : null, "strict", strictness(low));
    }

    private static List<Act> stats(String low) {
        if (Rx.has("f.stats.0", low) && Rx.has("f.stats.1", low)) return one("focus_stats", "period", "streak");
        return Rx.full("f.stats.2", low) != null ? one("focus_stats", "period", low.contains("week") ? "week" : "today") : null;
    }

    private static List<Act> modes(String low) {
        if (Rx.full("f.modes.0", low) != null) return one("set_mode", "mode", "productivity");
        return Rx.full("f.modes.1", low) != null ? one("set_mode", "mode", "creative") : null;
    }
}
