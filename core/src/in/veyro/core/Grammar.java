package in.veyro.core;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Everyday commands -> acts, with no AI involved. The patterns come from the PC version; see Patterns. */
public final class Grammar {
    private Grammar() {}
    static final Map<String, String> SITES = Text.table(Tables.SITES), FOLDERS = Text.table(Patterns.FOLDERS), BROWSERS = Text.table(Patterns.BROWSERS),
            ENGINES = Text.table(Patterns.ENGINES);
    static final Set<String> VERBS = Text.set(Tables.VERBS);
    private static final Set<String> NAMES = Text.set(Tables.APPS), APPS_TOO = Text.set("whatsapp|spotify|discord|telegram|notion|figma|claude|chatgpt|steam|x");
    static { NAMES.addAll(SITES.keySet()); }

    /** Apps installed on this phone, so "open zomato" is known and "open zomatto" is fixable. */
    public static synchronized void learnApps(Iterable<String> labels) { for (String l : labels) NAMES.add(l.toLowerCase()); }
    static synchronized Set<String> names() { return new HashSet<>(NAMES); }
    static synchronized boolean known(String n) { return NAMES.contains(n.toLowerCase()); }

    public static String siteUrl(String target) {
        String t = target.toLowerCase().trim().replaceAll("\\.+$", "").replaceAll("\\s+dot\\s+", ".").replaceAll("\\s+(?:website|site|web site|homepage|home page)$", "");
        if (SITES.containsKey(t)) return SITES.get(t);
        t = t.replace(" ", "");
        return t.matches("(?:https?://)?(?:[a-z0-9-]+\\.)+[a-z]{2,}(?:[/?#]\\S*)?") ? (t.startsWith("http") ? t : "https://" + t) : null;
    }

    // ------------------------------------------------------------------ cleanup
    static String clean(String text) {
        String t = text.trim().replace('\u2019', '\'').replace('\u201c', '"').replace('\u201d', '"');
        for (int i = 0; i < 4; i++) {
            String before = t;
            t = dropFirst("p.WAKE", t).trim();
            String head = dropFirst("p.POLITE_HEAD", t).trim();
            if (!head.isEmpty()) t = head;
            if (t.matches("(?i)(?:type|dictate)\\b.*")) break;                         // dictated text stays as spoken
            String tail = t.replaceAll("[\\s.!?,;:]+$", "");
            tail = Rx.sub("p.POLITE_TAIL", tail, "").replaceAll("[\\s.!?,;:]+$", "");
            if (!tail.isEmpty()) t = tail;
            if (t.equals(before)) break;
        }
        return t.replaceAll("\\s+", " ").trim();
    }
    private static String dropFirst(String key, String t) { Matcher m = Rx.at(key, t); return m == null ? t : t.substring(m.end()); }

    // ------------------------------------------------------------------ driver
    public static List<Act> parse(String text) {
        List<Act> out = new ArrayList<>();
        String whole = clean(text);
        if (whole.isEmpty()) { if (!text.trim().isEmpty()) out.add(new Act("reply", "text", "I'm listening.")); return out; }
        List<Act> study = StudyGrammar.parse(whole);
        if (study != null) return study;
        Act skill = SkillsGrammar.parse(whole);
        if (skill != null) { out.add(skill); return out; }
        List<Act> focus = FocusGrammar.parse(whole);
        if (focus != null) return focus;
        List<Act> many = closeMany(whole);
        if (!many.isEmpty()) return many;
        List<String> segments = new ArrayList<>();
        for (String piece : chain(whole)) {
            Matcher m = PAIR.matcher(piece);
            if (m.matches() && known(m.group(2)) && known(m.group(3))) { segments.add(m.group(1) + " " + m.group(2)); segments.add(m.group(1) + " " + m.group(3)); }
            else segments.add(piece);
        }
        for (String s : segments) {
            Act a = single(s);
            if (a == null) return new ArrayList<>();                                   // one unclear piece: the AI reads the whole sentence
            out.add(a);
        }
        return merge(out);
    }
    private static final Pattern PAIR = Text.p("^(close|quit|open|launch|block|unblock) (?:the |my )?(\\w+(?: \\w+)?) and (\\w+(?: \\w+)?)$");

    private static List<String> chain(String text) {
        text = Rx.sub("p._FILLER_AFTER_JOIN", text, "$1 ");
        List<String> parts = new ArrayList<>();
        int start = 0;
        Matcher m = Rx.get("p._SEPARATORS").matcher(text);
        while (m.find()) {
            if (m.start() < start) continue;
            String rest = text.substring(m.end());
            int off = 0;
            for (int i = 0; i < 3; i++) {
                Matcher lead = Rx.at("p._LEAD_FILLER", rest.substring(off));
                if (lead == null) lead = Rx.at("p._TAB_LEAD", rest.substring(off));
                if (lead == null) break;
                off += lead.end();
            }
            if (VERBS.contains(Text.strip(rest.substring(off).split(" ", 2)[0].toLowerCase(), ",."))) { parts.add(text.substring(start, m.start())); start = m.end() + off; }
        }
        parts.add(text.substring(start));
        List<String> out = new ArrayList<>();
        for (String p : parts) if (!Text.strip(p, " ,.").isEmpty()) out.add(Text.strip(p, " ,"));
        return out;
    }

    private static Act single(String segment) {
        String c = clean(segment);
        Act whole = tabs(c.isEmpty() ? segment : c);
        if (whole != null && whole.is("_profile")) return whole;
        String profile = null;
        Matcher m = Rx.in("p._PROFILE_NUM", segment);
        if (m != null) profile = "#" + ordinal(m.group(1));
        else {
            m = Rx.in("p._PROFILE", segment);
            if (m != null && !Text.set("a|the|my|new|this|that").contains(m.group(1).toLowerCase())) {
                String w = m.group(1).toLowerCase().replaceAll("(?<=\\d)(?:st|nd|rd|th)$", "");
                Integer n = ordinal(w);
                profile = n != null ? "#" + n : w;
            } else m = null;
        }
        if (m != null) segment = Text.strip(segment.substring(0, m.start()) + " " + segment.substring(m.end()), " ,");
        String seg = clean(segment);
        if (seg.isEmpty() || (profile != null && Rx.at("p._LEFTOVER", seg) != null)) return profile == null ? null : new Act("_profile", "profile", profile);
        Act a = tabs(seg);
        if (a == null) {
            a = SkillsGrammar.parse(seg);
            if (a != null) return a;
            List<Act> f = FocusGrammar.parse(seg);
            if (f != null && f.size() == 1) return f.get(0);
            a = rules(seg);
        }
        if (a != null && profile != null && !a.is("_profile")) a.args.put("_profile", profile);
        return a;
    }

    private static Act rules(String seg) {
        String low = seg.toLowerCase(), raw = seg.length() == low.length() ? seg : low;
        for (String name : Patterns.RULES) {
            Matcher m = Rx.at("rule." + name, low);
            if (m == null) continue;
            Act a = handle(name, m, raw);
            if (a != null) return a;
        }
        return null;
    }

    private static String g(Matcher m, int i) { return i <= m.groupCount() && m.group(i) != null ? m.group(i) : ""; }
    private static String orig(Matcher m, String raw, int i) { return m.group(i) == null ? "" : raw.substring(m.start(i), m.end(i)).trim(); }
    private static String article(String s) { return s.trim().replaceAll("(?i)^(?:the|a|an|my)\\s+", ""); }
    private static String browser(String w) {
        if (w == null || w.isEmpty()) return null;
        w = w.toLowerCase().trim();
        return BROWSERS.containsKey(w) ? BROWSERS.get(w) : BROWSERS.get(w.substring(w.lastIndexOf(' ') + 1));
    }
    private static final String BR = "(brave(?: browser)?|(?:google )?chrome|(?:microsoft )?edge|firefox)", ON = "\\s+(?:in|on|using|with|via|at)\\s+";
    private static final Pattern Q_TAB = Text.p(ON + "(?:a\\s+|the\\s+|this\\s+|that\\s+|another\\s+|one more\\s+|a different\\s+|the same\\s+)?(?:new )?tab(?:\\s+(?:in|on)\\s+" + BR + ")?$"),
            Q_BROWSER = Text.p(ON + "(?:the\\s+)?" + BR + "$"), Q_WEB = Text.p("\\s+(?:in|on)\\s+(?:the\\s+)?(?:internet|web|browser|net|online)$"),
            Q_ENGINE = Text.p(ON + "(?:the\\s+)?(google maps|google images|google|bing|duck duck go|duckduckgo|brave search|youtube|wikipedia|wiki|amazon|flipkart|github|maps|images|reddit|chat ?gpt)$");

    /** {query, engine, browser} */
    private static String[] searchTail(String q) {
        String engine = null, br = null;
        while (!q.isEmpty()) {
            Matcher m = Q_TAB.matcher(q);
            if (m.find()) { if (m.group(1) != null) br = browser(m.group(1)); q = q.substring(0, m.start()); continue; }
            m = Q_BROWSER.matcher(q);
            if (m.find()) { br = browser(m.group(1)); q = q.substring(0, m.start()); continue; }
            m = Q_ENGINE.matcher(q);
            if (m.find()) { engine = ENGINES.get(m.group(1).toLowerCase()); q = q.substring(0, m.start()); continue; }
            m = Q_WEB.matcher(q);
            if (!m.find()) break;
            q = q.substring(0, m.start());
        }
        return new String[]{Text.strip(q, " ,"), engine, br};
    }
    private static Integer level(String s) { if (s == null || s.isEmpty()) return null; return s.trim().equals("half") ? Integer.valueOf(50) : Text.number(s); }
    private static Act video(String q) { String[] s = searchTail(q); return new Act("play_youtube", "query", s[0], "browser", s[2]); }

    private static Act handle(String name, Matcher m, String raw) {
        switch (name) {
            case "stop": case "stop_scrolling": return new Act("stop");
            case "help": return new Act("help");
            case "cancel_shutdown": case "take_screenshot": return new Act(name);
            case "treatflix": return new Act("treatflix_admin", "section", (g(m, 1) + g(m, 2)).contains("order") ? "orders" : null);
            case "admin": return new Act("treatflix_admin");
            case "organize": return new Act("organize_files", "folder", m.group(1));
            case "undo_sort": return new Act("undo_organize");
            case "first_result": return new Act("open_first_result");
            case "find_site": { String n = orig(m, raw, 1); return siteUrl(n) != null ? new Act("open_website", "site", n) : new Act("find_website", "query", n); }
            case "click_named": return Text.set("downloads|documents|desktop|settings").contains(m.group(1)) ? null : new Act("browser_click", "text", m.group(1), "new_tab", m.group().endsWith("new tab") ? true : null);
            case "click_new_tab": return new Act("browser_click", "text", m.group(1), "new_tab", true);
            case "shorts": return new Act("open_website", "site", "youtube.com/shorts");
            case "keep_scrolling": return new Act("scroll", "direction", Rx.or(m.group(1), Rx.or(m.group(2), "down")), "how", "keep");
            case "scroll": return new Act("scroll", "direction", Rx.or(m.group(1), "down"), "how", g(m, 2).startsWith("a ") ? "little" : "once");
            case "scroll_end": return new Act("scroll", "how", m.group(1));
            case "canva_new": return new Act("canva_new_design");
            case "canva_draw": return new Act("canva_draw", "subject", Rx.first(m).trim());
            case "hello": return new Act("reply", "text", "At your service.");
            case "howareyou": return new Act("reply", "text", "All good. What do you need?");
            case "thanks": return new Act("reply", "text", "Anytime.");
            case "who": return new Act("reply", "text", "I'm Veyro. I can open apps, search, set timers, block distractions and remember things for you.");
            case "time": return new Act("tell_time");
            case "date": return new Act("tell_date");
            case "status": return new Act("system_status");
            case "screenshot": return new Act("take_screenshot");
            case "list_windows": return new Act("list_open_windows");
            case "mute": return new Act("set_mute", "muted", true);
            case "unmute": return new Act("set_mute", "muted", false);
            case "get_vol": return new Act("get_volume_level");
            case "set_vol": { Integer l = level(m.group(1)); return l == null || l > 100 ? null : new Act("set_volume", "level", l); }
            case "set_vol2": return new Act("set_volume", "level", Math.min(100, Integer.parseInt(m.group(1))));
            case "max_vol": return new Act("set_volume", "level", 100);
            case "vol_up": { Integer l = level(g(m, 1)); return new Act("change_volume", "delta", l == null || l == 0 ? 10 : l); }
            case "vol_down": { Integer l = level(g(m, 1)); return new Act("change_volume", "delta", l == null || l == 0 ? -10 : -l); }
            case "too_quiet": return new Act("change_volume", "delta", 20);
            case "too_loud": return new Act("change_volume", "delta", -20);
            case "play_pause": return new Act("media_control", "action", "play_pause");
            case "next": return new Act("media_control", "action", "next");
            case "prev": return new Act("media_control", "action", "previous");
            case "lock": case "sleep": case "shutdown": case "restart": return new Act(name + "_pc");
            case "signout": return new Act("sign_out");
            case "new_tab": return new Act("new_tab", "browser", browser(m.group(1)));
            case "close_tab": case "reopen_tab": case "next_tab": case "refresh": case "back": case "incognito": return new Act("browser_action", "action", name);
            case "prev_tab": return new Act("browser_action", "action", "previous_tab");
            case "zoom": return new Act("browser_action", "action", "zoom_" + m.group(1));
            case "play_yt": return video(Rx.first(m).trim());
            case "play_generic": return m.group(1).endsWith("on spotify") ? new Act("play_on", "query", m.group(1).replaceAll("\\s*on spotify$", ""), "app", "spotify") : video(m.group(1).trim());
            case "search_yt": { String[] s = searchTail(Rx.first(m).trim()); return new Act("web_search", "query", s[0], "engine", "youtube", "browser", s[2]); }
            case "desktop": return new Act("show_desktop");
            case "find_files": return new Act("find_files", "query", m.group(1).trim(), "location", FOLDERS.get(g(m, 2)));
            case "find_on_pc": return new Act("find_files", "query", m.group(1).trim());
            case "create_folder2": return new Act("create_folder", "name", orig(m, raw, 2), "location", FOLDERS.get(m.group(1)));
            case "create_folder": return new Act("create_folder", "name", orig(m, raw, 1).replaceAll("(?i)^(?:called|named)\\s+", ""), "location", FOLDERS.get(g(m, 2)));
            case "open_folder": return new Act("open_folder", "folder", FOLDERS.get(Rx.first(m)));
            case "search": {
                String[] s = searchTail(orig(m, raw, 1));
                String q = s[0].replaceAll("(?i)^whether\\b(?!\\s+(?:or|to|i|you|we|they|he|she|it|this|that|a|an|the)\\b)", "weather");
                return q.isEmpty() ? null : new Act("web_search", "query", q, "engine", s[1] == null && m.group().startsWith("google ") ? "google" : s[1], "browser", s[2]);
            }
            case "type_into": return new Act("type_into", "text", Text.strip(orig(m, raw, 1), "\""), "field", m.group(2));
            case "type": return new Act("type_text", "text", Text.strip(orig(m, raw, 1), "\""));
            case "shortcut": return new Act("press_shortcut", "shortcut", m.group(1).replace(' ', '_').replace("find_in_page", "find"));
            case "press_single": { String k = m.group(1).replace(' ', '_'); return new Act("press_shortcut", "shortcut", k.equals("return") ? "enter" : k.equals("esc") ? "escape" : k.equals("spacebar") ? "space" : k); }
            case "press_combo": return new Act("press_keys", "keys", m.group(1).replaceAll("\\s*(?:\\+|plus|and)\\s*|\\s+", "+"));
            case "alt_tab": return new Act("press_shortcut", "shortcut", "switch_app");
            case "fullscreen": return new Act("press_shortcut", "shortcut", "fullscreen");
            case "click": {
                String t = m.group(1).trim(), app = g(m, 2).trim();
                if (Text.set("enter|escape|tab|space|backspace|delete").contains(t)) return null;
                return new Act("click_on", "target", t, "app", app.isEmpty() || Text.set("this window|this page|the page|this app|here").contains(app) ? null : app);
            }
            case "min_cur": return new Act("minimize_window");
            case "min_app": return new Act("minimize_window", "app", article(Rx.first(m)));
            case "max_cur": return new Act("maximize_window");
            case "max_app": return new Act("maximize_window", "app", article(m.group(1)));
            case "close_cur": return new Act("close_window");
            case "close_app": {
                String n = article(m.group(1));
                if (Text.set("this|that|it|window").contains(n)) return new Act("close_window");
                if (m.group().matches(".*\\btabs?\\b.*")) { Act a = tabs(m.group()); return a != null ? a : new Act("browser_action", "action", "close_tab"); }
                return SITES.containsKey(n) && !APPS_TOO.contains(n) ? new Act("close_tabs", "match", n) : new Act("close_application", "name", n);
            }
            case "switch": {
                String t = article(m.group(1));
                return siteUrl(t) != null ? new Act("open_website", "site", t) : FOLDERS.containsKey(t) ? new Act("open_folder", "folder", FOLDERS.get(t)) : new Act("switch_window", "app", t);
            }
            case "open": {
                String t = m.group(1).trim().replaceAll("\\s+(?:app|application|program|software|for me)$", ""), b = browser(m.group(2));
                if (siteUrl(t) != null) return new Act("open_website", "site", t, "browser", b);
                if (b != null) return BROWSERS.containsKey(t) ? new Act("open_application", "name", t) : new Act("web_search", "query", t, "browser", b);
                return Text.set("desktop|documents|downloads|docs|download|document").contains(t) ? new Act("open_folder", "folder", FOLDERS.get(t)) : new Act("open_application", "name", t);
            }
            default: throw new IllegalStateException("no handler for rule " + name);
        }
    }

    // ------------------------------------------------------------------ tabs and profiles
    private static final Map<String, String> TAB_BROWSERS = Text.table(new String[]{"brave=brave", "brave browser=brave", "chrome=chrome", "google chrome=chrome", "google=chrome", "edge=edge",
            "microsoft edge=edge", "firefox=firefox", "opera=opera", "browser=", "the browser=", "my browser="});
    private static final Set<String> SELF = Text.set("this|that|it|current|new|newest|latest|last|recent|active|open|opened|just opened|blank|empty|new blank|current new|the new|this new|that new");
    private static String tabBrowser(String w) { String b = w == null ? null : TAB_BROWSERS.get(w.trim()); return b == null || b.isEmpty() ? null : b; }
    static Integer ordinal(String t) {
        t = t.trim().toLowerCase().replaceAll("(?<=\\d)(?:st|nd|rd|th)$", "");
        if (t.matches("\\d{1,4}")) return Integer.valueOf(t);
        if (t.equals("last")) return -1;
        int i = Arrays.asList("first", "second", "third", "fourth", "fifth", "sixth").indexOf(t);
        if (i < 0) i = Arrays.asList("one", "two", "three", "four", "five", "six").indexOf(t);
        return i < 0 ? null : Integer.valueOf(i + 1);
    }

    static Act tabs(String seg) {
        String s = seg.trim().toLowerCase();
        Matcher m = Rx.at("t._PROFILE_PICK", s);
        if (m != null) { Integer n = ordinal(Rx.first(m)); if (n != null && n != 0) return new Act("_profile", "profile", "#" + n); }
        if (Rx.at("t.parse_tabs.1", s) != null || Rx.at("t.parse_tabs.2", s) != null || Rx.at("t.parse_tabs.3", s) != null) return new Act("list_tabs");
        if (Rx.at("t.parse_tabs.4", s) != null) return new Act("close_all_windows");
        if (Rx.at("t.parse_tabs.5", s) != null || s.equals("close it tab")) return new Act("browser_action", "action", "close_tab");
        if ((m = Rx.at("t.parse_tabs.6", s)) != null) {
            String w = m.group(1);
            Integer n = w.contains("couple") ? Integer.valueOf(2) : w.contains("few") ? Integer.valueOf(3) : Text.number(w);
            if (n != null && n > 0) return new Act("close_tab_count", "count", Math.min(n, 20));
        }
        if (Rx.at("t.parse_tabs.7", s) != null || Rx.at("t.parse_tabs.8", s) != null) return new Act("close_other_tabs");
        for (int i = 9; i <= 11; i++) if ((m = Rx.at("t.parse_tabs." + i, s)) != null) return new Act("close_tabs", "match", "all", "browser", tabBrowser(m.group(1)));
        if ((m = Rx.at("t.parse_tabs.12", s)) != null) {
            String what = Rx.sub("t.parse_tabs.13", m.group(1).trim(), "");
            if (SELF.contains(what)) return new Act("browser_action", "action", "close_tab");
            if (TAB_BROWSERS.containsKey(what)) return new Act("close_tabs", "match", "all", "browser", tabBrowser(what));
            return new Act("close_tabs", "match", what, "browser", tabBrowser(g(m, 2)));
        }
        m = Rx.at("t.parse_tabs.14", s);
        if (m == null) m = Rx.at("t.parse_tabs.15", s);
        if (m == null) return null;
        String what = m.group(1).trim();
        if (what.equals("next") || what.equals("following")) return new Act("browser_action", "action", "next_tab");
        if (Text.set("previous|last|prior|earlier").contains(what)) return new Act("browser_action", "action", "previous_tab");
        Integer n = ordinal(what);
        if (n != null) return new Act("switch_tab", "match", "#" + n);
        return new Act("switch_tab", "match", Text.set("new|blank|empty|new blank").contains(what) ? "new tab" : what, "browser", tabBrowser(g(m, 2)));
    }

    // ------------------------------------------------------------------ several things at once
    private static final Pattern CLOSE = Text.p("^(?:i'?m saying (?:you )?to |i said |please )?(?:close|quit|exit|shut) (?:all |the |my |both )?(.+)$");

    private static List<Act> closeMany(String text) {
        List<Act> none = new ArrayList<>(), out = new ArrayList<>();
        Matcher m = CLOSE.matcher(text);
        if (!m.lookingAt() || !m.group(1).matches("(?i).*(?:,| and | & ).*")) return none;
        String body = m.group(1);
        boolean tabs = Text.strip(body, " .").toLowerCase().matches(".*\\btabs?") && !body.toLowerCase().matches("(?:all )?tabs\\b.*");
        if (tabs) body = body.replaceAll("(?i)\\s+tabs?\\b", "");
        for (String part : body.split("(?i)\\s*(?:,|\\band\\b|&)\\s*(?:all |the |my )?")) {
            String n = Text.strip(part, " .").toLowerCase();
            if (n.isEmpty()) continue;
            if (tabs) { out.add(TAB_BROWSERS.containsKey(n) ? new Act("close_tabs", "match", "all", "browser", tabBrowser(n)) : new Act("close_tabs", "match", n)); continue; }
            if (Text.set("tabs|all tabs|browser tabs|the tabs").contains(n)) { out.add(new Act("close_tabs", "match", "all")); continue; }
            if (n.equals("browser") || n.equals("browsers")) { out.add(new Act("close_application", "name", "brave")); continue; }
            if (n.matches(".*\\btabs?")) { n = n.replaceAll("\\s*tabs?$", ""); out.add(new Act("close_tabs", "match", n.isEmpty() ? "all" : n)); continue; }
            if (VERBS.contains(n.split(" ")[0])) return none;
            if (n.endsWith("s") && n.length() > 4 && !Text.set("teams|photos|settings|news|maps|notes|tabs|windows|files").contains(n)) n = n.substring(0, n.length() - 1);
            if (n.split("\\s+").length > 3) return none;
            out.add(new Act("close_application", "name", n));
        }
        return out.size() > 1 ? out : none;
    }

    private static final Set<String> PROFILE_TOOLS = Text.set("open_website|web_search|find_website"), ON_WEB = Text.set("web_search|play_youtube|open_website|find_website"),
            BROWSER_TOOLS = Text.set("web_search|play_youtube|open_website|find_website|treatflix_admin|new_tab|canva_draw|canva_new_design|open_first_result"),
            ANY_BROWSER = Text.set("browser|web browser|the browser|internet");
    private static String target(Act a) { return (a.args.containsKey("name") ? a.str("name") : a.str("app")).toLowerCase(); }
    private static boolean opensBrowser(Act a) { return a.is("open_application", "switch_window") && (BROWSERS.containsKey(target(a)) || ANY_BROWSER.contains(target(a))); }

    private static List<Act> merge(List<Act> acts) {
        String profile = null;
        for (Act a : acts) if (profile == null) profile = (String) (a.args.containsKey("_profile") ? a.args.get("_profile") : a.is("_profile") ? a.args.get("profile") : null);
        for (Iterator<Act> i = acts.iterator(); i.hasNext(); ) if (i.next().is("_profile")) i.remove();
        for (int i = 0; i < acts.size(); i++) {
            Act a = acts.get(i);
            a.args.remove("_profile");
            if (profile == null) continue;
            if (PROFILE_TOOLS.contains(a.tool)) a.args.put("profile", profile);
            if (opensBrowser(a) && (target(a).startsWith("brave") || ANY_BROWSER.contains(target(a)))) acts.set(i, new Act("open_browser_profile", "profile", profile));
        }
        if (profile != null && acts.isEmpty()) acts.add(new Act("open_browser_profile", "profile", profile));
        List<Act> out = new ArrayList<>();
        for (Act a : acts) {
            Act prev = out.isEmpty() ? null : out.get(out.size() - 1);
            if (prev != null && joins(prev, a)) { if (!(prev.is("open_browser_profile") && a.is("new_tab"))) out.set(out.size() - 1, a); }
            else out.add(a);
        }
        return out;
    }

    /** True when the second act already does the first one ("open brave" + "search cats" is one search in Brave). */
    private static boolean joins(Act prev, Act a) {
        if (prev.is("open_browser_profile")) {
            if (PROFILE_TOOLS.contains(a.tool)) { if (!a.args.containsKey("profile")) a.args.put("profile", prev.args.get("profile")); return true; }
            return a.is("new_tab");
        }
        if (BROWSER_TOOLS.contains(a.tool) && opensBrowser(prev)) {
            if (BROWSERS.containsKey(target(prev)) && ON_WEB.contains(a.tool) && !a.args.containsKey("browser")) a.args.put("browser", BROWSERS.get(target(prev)));
            return true;
        }
        if (prev.is("new_tab") && ON_WEB.contains(a.tool)) {
            if (prev.args.containsKey("browser") && !a.args.containsKey("browser")) a.args.put("browser", prev.args.get("browser"));
            return true;
        }
        if (prev.is("open_website") && Text.set("youtube|yt").contains(prev.str("site").toLowerCase())) {
            if (a.is("play_youtube")) return true;
            if (a.is("web_search") && !a.args.containsKey("engine")) {
                a.args.put("engine", "youtube");
                if (prev.args.containsKey("browser") && !a.args.containsKey("browser")) a.args.put("browser", prev.args.get("browser"));
                return true;
            }
        }
        String was = (prev.args.containsKey("site") ? prev.str("site") : prev.str("query")).toLowerCase();
        if (a.is("treatflix_admin") && was.replace(" ", "").contains("treatflix")) return true;
        if (a.is("canva_new_design") && prev.is("open_website") && was.contains("canva")) return true;
        return a.is("canva_draw") && (prev.is("canva_new_design") || (prev.is("open_website") && was.contains("canva")));
    }

    static boolean garbled(List<Act> acts) {
        for (Act a : acts) if (!a.is("type_text")) for (String k : new String[]{"query", "name", "site", "text", "target"})
            if (a.str(k).split("\\s+").length >= 4 && Rx.has("p._LEAK", a.str(k))) return true;
        return false;
    }
}
