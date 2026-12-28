package in.veyro.core;

import java.util.Calendar;
import java.util.regex.Matcher;

/** Memory, routines, reminders, the screen, videos, goals and presets. */
final class SkillsGrammar {
    private SkillsGrammar() {}

    static String aboutMe(String text) { Matcher m = Rx.at("s._MY", text.trim().replaceAll("[.!?]+$", "")); return m == null ? null : m.group(1); }

    static Integer seconds(String t) {
        t = t.toLowerCase().trim();
        if (t.matches("(?:\\d+:)?\\d{1,2}:\\d{2}")) {
            int total = 0;
            for (String p : t.split(":")) total = total * 60 + Integer.parseInt(p);
            return total;
        }
        Matcher m = Text.p("(\\d+)").matcher(t);
        if (!m.find()) return null;
        int total = Integer.parseInt(m.group(1)) * 60;
        Matcher s = Text.p("(\\d+) ?(?:seconds?|secs?|s)$").matcher(t);
        if (s.find() && s.start(1) != m.start(1)) total += Integer.parseInt(s.group(1));
        return total;
    }

    /** Seconds from now until the next "5 pm". */
    static Integer until(String when, boolean tomorrow, long nowMs) {
        Integer at = Text.clock("at " + when);
        if (at == null) return null;
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(nowMs);
        c.set(Calendar.HOUR_OF_DAY, at / 60);
        c.set(Calendar.MINUTE, at % 60);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        if (tomorrow || c.getTimeInMillis() <= nowMs) c.add(Calendar.DAY_OF_MONTH, 1);
        return (int) Math.max(1, (c.getTimeInMillis() - nowMs + 999) / 1000);
    }

    private static String[] teaching(String rest) {
        for (String k : new String[]{"^[\"'](.+?)[\"'][, ]*(?:then |you should |please |it means |i mean |that means |do |run )*(.+)$",
                "^(.+?)(?:, *|\\s+)(?:then |you should |please |it means |i mean |that means |do |run )+(.+)$", "^(.+?), *(.+)$"}) {
            Matcher m = Text.p(k).matcher(rest);
            if (m.lookingAt()) return new String[]{Text.strip(m.group(1), " ,\"'"), Text.strip(m.group(2), " ,\"'")};
        }
        String[] w = rest.split("\\s+");
        for (int i = 1; i < w.length - 1; i++) if (Grammar.VERBS.contains(w[i].toLowerCase())) {
            String all = String.join(" ", w), head = String.join(" ", java.util.Arrays.copyOf(w, i));
            return new String[]{head, all.substring(head.length() + 1)};
        }
        return null;
    }

    private static final String[][] PLAIN = {{"_ERROR", "explain_error"}, {"_SCREEN", "describe_screen"}, {"_READ", "read_aloud"}, {"_SUMMARISE", "summarise_page"}, {"_CLICKABLE", "read_screen"}};

    static Act parse(String text) {
        String t = text.trim().replaceAll("[.!?]+$", "");
        Matcher m = Rx.at("s._TEACH", t);
        if (m != null) { String[] p = teaching(m.group(1)); if (p != null) return new Act("teach_phrase", "phrase", p[0], "meaning", p[1]); }
        if ((m = Rx.at("s._ROUTINE", t)) != null) return new Act("save_routine", "name", Rx.or(m.group(1), m.group(3)), "steps", Rx.or(m.group(2), m.group(4)));
        if ((m = Rx.at("s._DEL_ROUTINE", t)) != null) return new Act("delete_routine", "name", m.group(1));
        if ((m = Rx.at("s._RUN", t)) != null) return new Act("run_routine", "name", Rx.first(m));
        if (Rx.at("s._ROUTINES", t) != null) return new Act("list_routines");
        if ((m = Rx.at("s._REM_IN", t)) != null) {
            Integer n = m.group(2).equalsIgnoreCase("half an") ? null : Text.number(m.group(2));
            int size = m.group(3).toLowerCase().startsWith("s") ? 1 : m.group(3).toLowerCase().startsWith("m") ? 60 : 3600;
            if (n == null && m.group(2).equalsIgnoreCase("half an")) return new Act("remind_me", "about", Rx.or(m.group(1), Rx.or(m.group(4), "check this")), "seconds", size / 2);
            if (n != null && n > 0) return new Act("remind_me", "about", Rx.or(m.group(1), Rx.or(m.group(4), "check this")), "seconds", n * size);
        }
        if ((m = Rx.at("s._REM_AT", t)) != null) {
            Integer due = until(m.group(2), "tomorrow".equalsIgnoreCase(m.group(3)), System.currentTimeMillis());
            if (due != null) return new Act("remind_me", "about", Rx.or(m.group(1), Rx.or(m.group(4), "check this")), "seconds", due);
        }
        if (Rx.at("s._REM_LIST", t) != null) return new Act("list_reminders");
        if (Rx.at("s._REM_CLEAR", t) != null) return new Act("clear_reminders");
        if ((m = Rx.at("s._UNTEACH", t)) != null) return new Act("forget_phrase", "phrase", m.group(1));
        if ((m = Rx.at("s._REMEMBER", t)) != null) return new Act("remember", "fact", m.group(1));
        if ((m = Rx.at("s._RECALL", t)) != null) {
            String about = Rx.first(m);
            return new Act("recall", "about", about == null || about.matches("(?i)(?:about )?me") ? null : about);
        }
        if ((m = Rx.at("s._FORGET", t)) != null && !Text.set("it|that|about it").contains(m.group(1).toLowerCase())) return new Act("forget", "about", m.group(1));
        for (String[] p : PLAIN) if (Rx.at("s." + p[0], t) != null) return new Act(p[1]);
        if ((m = Rx.at("s._WATCH_TEXT", t)) != null) return new Act("watch_for", "what", Rx.or(m.group(2), m.group(1)), "gone", m.group(2) == null);
        if ((m = Rx.at("s._VIDEO_AT", t)) != null && seconds(m.group(1)) != null)
            return new Act("ask_video", "question", "What happens and what is said at this moment?", "at", seconds(m.group(1)));
        if ((m = Rx.at("s._VIDEO_WHEN", t)) != null) return new Act("find_in_video", "topic", m.group(1));
        if (Rx.at("s._SUM_VIDEO", t) != null) return new Act("summarise_video");
        if ((m = Rx.at("s._VIDEO_ASK", t)) != null) return new Act("ask_video", "question", Rx.or(m.group(1), Rx.or(m.group(2), m.group(3) + " " + m.group(4))));
        if ((m = Rx.at("s._GOTO", t)) != null)
            return new Act("video_control", "action", "goto", "value", m.group(1) != null ? seconds(m.group(1)) : Integer.valueOf(Integer.parseInt(Rx.or(m.group(2), m.group(3))) * 60));
        if ((m = Rx.at("s._SEEK", t)) != null) {
            Integer n = Text.number(m.group(2));
            if (n != null && n > 0) {
                if (m.group(3).toLowerCase().startsWith("min")) n *= 60;
                boolean back = Rx.or(m.group(1), Rx.or(m.group(4), "")).toLowerCase().startsWith("back") || t.toLowerCase().startsWith("rewind");
                return new Act("video_control", "action", "seek", "value", back ? -n : n);
            }
        }
        if ((m = Rx.at("s._SPEED", t)) != null) {
            String w = Rx.or(m.group(1), Rx.or(m.group(2), "")).toLowerCase();
            double rate = w.equals("half") ? 0.5 : w.equals("double") || w.equals("two") ? 2 : w.equals("normal") ? 1 : w.startsWith("one") ? 1.5
                    : w.isEmpty() ? (t.toLowerCase().matches(".*(slow|down).*") ? 0.75 : 1.5) : Double.parseDouble(w);
            if (rate >= 0.25 && rate <= 3) return new Act("video_control", "action", "speed", "value", rate);
        }
        if (Rx.at("s._CAPTIONS", t) != null) return new Act("video_control", "action", "captions");
        if (Rx.at("s._GOAL_Q", t) != null) return new Act("focus_goal");
        if ((m = Rx.at("s._GOAL", t)) != null) { Integer n = Text.minutes(Rx.first(m)); if (n != null && n > 0) return new Act("focus_goal", "minutes", n); }
        if ((m = Rx.at("s._DEEP", t)) != null) return new Act("focus_preset", "name", m.group(2).toLowerCase(), "strict", m.group(1) != null || m.group(3) != null ? "hard" : null);
        return Rx.at("s._SAVE_FEEDBACK", t) != null ? new Act("that_was_wrong") : null;
    }
}
