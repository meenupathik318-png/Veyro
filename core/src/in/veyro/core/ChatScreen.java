package in.veyro.core;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Finds the chats in a messenger's list, and the messages in an open chat, in the tree of parts a screen is made of. It goes by the names WhatsApp gives its parts,
 * and by their shape and place where those are missing, so an update of the app doesn't leave Veyro blind.
 */
public final class ChatScreen {
    private ChatScreen() {}

    /** One part of a screen. own: whatever it stands for, so it can be touched. */
    public static final class Part {
        public String id = "", text = "", about = "", kind = "";
        public boolean tap, type;
        public int l, t, r, b;
        public Part up;
        public final List<Part> in = new ArrayList<>();
        public Object own;
        public Part add(Part p) { p.up = this; in.add(p); return p; }
        public String words() { return !text.isEmpty() ? text : about; }
        int width() { return r - l; }
        int height() { return b - t; }
    }
    public static final class Row { public String name = "", last = ""; public int unread; public Part part; }
    /** fresh: it stands below the line that says how many are unread. */
    public static final class Line {
        public String who = "", text = ""; public boolean mine, fresh;
        public boolean same(Line o) { return mine == o.mine && text.equals(o.text); }
        @Override public String toString() { return (mine ? "Me" : who.isEmpty() ? "Them" : who) + ": " + text; }
    }

    private static final Pattern UNREAD = Text.p("(\\d+)\\+? (?:unread|new) (?:messages?|chats?)|(\\d+) (?:अपठित|नए|न पढ़े गए|बिना पढ़े)"), DIVIDER = Text.p("^\\d+ (?:unread|new) messages?$|^\\d+ (?:अपठित|नए|न पढ़े गए|बिना पढ़े).*"),
            TIME = Text.p("(?:(?:today|yesterday|आज|कल),? (?:at )?)?\\d{1,2}[:.]\\d{2}(?:[ \\u00a0\\u202f]?[ap]\\.?m\\.?| ?(?:पूर्वाह्न|अपराह्न|am|pm))?"),
            DAY = Text.p("today|yesterday|(?:mon|tues|wednes|thurs|fri|satur|sun)day|आज|कल|(?:सोम|मंगल|बुध|गुरु|शुक्र|शनि|रवि)वार|\\d{1,4}[/.-]\\d{1,2}[/.-]\\d{1,4}|\\d{1,2} \\p{L}{3,10},? \\d{4}|\\p{L}{3,10} \\d{1,2}, \\d{4}"),
            TICK = Text.p("read|delivered|sent|pending|played|पढ़ लिया|पढ़ा गया|डिलीवर हुआ|भेजा गया|लंबित"),
            NOTICE = Text.p("(?:messages and calls are|this business|tap to learn more|you turned|disappearing messages|your security code|.{0,60}security code (?:with|changed)|edited|forwarded(?: many times)?|online|typing|last seen|starred|pinned|read more|संदेश और कॉल).*"),
            OTHER = Text.p("^(?:archived|locked chats?|search|ask meta|new (?:chat|group|community|broadcast)|status|calls|communities|updates|invite|संग्रहीत|आर्काइव|खोजें)\\b.*");

    static List<Part> all(Part root) { List<Part> l = new ArrayList<>(); if (root != null) put(root, l); return l; }
    private static void put(Part p, List<Part> l) { l.add(p); for (Part c : p.in) put(c, l); }
    private static boolean noise(String t) { return TIME.matcher(t).matches() || DAY.matcher(t).matches() || TICK.matcher(t).matches() || DIVIDER.matcher(t).matches() || NOTICE.matcher(t).matches(); }

    // ---------------------------------------------------------------- the list of chats
    public static List<Row> rows(Part root, int w, int h) {
        List<Row> out = new ArrayList<>();
        List<Part> all = all(root);
        for (Part n : all) {
            if (!n.id.equals("conversations_row_contact_name") || n.words().isEmpty()) continue;
            Part row = n;
            while (row.up != null && !row.tap && row.up.height() < h * .3) row = row.up;
            Row x = new Row();
            x.name = n.words(); x.part = row; x.unread = unread(row);
            for (Part p : all(row)) if (p.id.equals("single_msg_tv") || p.id.equals("last_message")) x.last = p.words();
            out.add(x);
        }
        if (!out.isEmpty()) return out;
        Part taken = null;
        for (Part p : all) {
            if (!p.tap || p.type || p.width() < w * .7 || p.height() < w * .11 || p.height() > h * .25 || (taken != null && inside(p, taken))) continue;
            List<String> said = new ArrayList<>();
            for (Part c : all(p)) if (c != p && c.in.isEmpty() && !c.type && !c.words().isEmpty() && !(c.text.isEmpty() && c.kind.contains("Image")) && !noise(c.words()) && !c.words().matches("\\d{1,3}\\+?")) said.add(c.words());
            if (said.size() < 2 && p.words().matches("(?s).+(?:, | · ).+")) { said.clear(); for (String s : p.words().split(", | · ")) if (!noise(s)) said.add(s); }      // everything in one description
            if (said.size() < 2 || OTHER.matcher(said.get(0)).find()) continue;
            taken = p;
            Row x = new Row();
            x.name = said.get(0).trim(); x.last = said.get(1); x.part = p; x.unread = unread(p);
            out.add(x);
        }
        return out;
    }
    private static boolean inside(Part p, Part in) { for (; p != null; p = p.up) if (p == in) return true; return false; }
    /** The little number on a chat. */
    static int unread(Part row) {
        boolean ids = false;
        for (Part p : all(row)) {
            ids |= !p.id.isEmpty();
            Matcher m = UNREAD.matcher(p.about + " | " + p.text);
            if (m.find()) return Math.max(1, Integer.parseInt(m.group(1) != null ? m.group(1) : m.group(2)));
            if (p.id.endsWith("message_count") || p.id.contains("unread")) { Matcher k = Text.p("\\d{1,4}").matcher(p.words()); return k.find() ? Math.max(1, Integer.parseInt(k.group())) : 1; }
        }
        if (!ids) for (Part p : all(row)) if (p.in.isEmpty() && p.text.matches("\\d{1,3}\\+?") && p.l > row.l + row.width() * .7 && p.t > row.t + row.height() * .35) return Integer.parseInt(p.text.replace("+", ""));
        return 0;
    }

    // ---------------------------------------------------------------- an open chat
    private static final class Found { final StringBuilder text = new StringBuilder(), rest = new StringBuilder(); String name = "", media = ""; boolean mine, when, unread; int l = Integer.MAX_VALUE, r; void box(Part p) { l = Math.min(l, p.l); r = Math.max(r, p.r); } }

    /** The messages on the screen, oldest first, without dates and notices. */
    public static List<Line> lines(Part root, int w, int h) {
        List<Part> all = all(root), rows = new ArrayList<>();
        Part list = null;
        for (Part p : all) {
            if (!(p.kind.contains("ListView") || p.kind.contains("RecyclerView") || p.id.equals("list")) || p.in.isEmpty() || p.height() < h * .15) continue;
            boolean chat = false, had = false;
            for (Part c : all(p)) chat |= c.id.equals("message_text") || c.id.equals("date");
            if (list != null) for (Part c : all(list)) had |= c.id.equals("message_text") || c.id.equals("date");
            if (list == null || (chat && !had) || (chat == had && p.height() * p.width() > list.height() * list.width())) list = p;
        }
        if (list != null) rows.addAll(list.in);
        else for (Part p : all) if (p.id.equals("message_text")) {                         // no list to be seen: each message as far up as it's alone
            Part r = p;
            while (r.up != null && count(r.up) == 1 && r.up.height() < h * .6) r = r.up;
            rows.add(r);
        }
        List<Found> got = new ArrayList<>();
        boolean ticks = false, group = false;
        for (Part r : rows) { Found f = new Found(); gather(r, f); got.add(f); ticks |= f.mine; group |= !f.name.isEmpty(); }
        List<Line> out = new ArrayList<>();
        boolean fresh = false;
        for (Found f : got) {
            if (f.unread) { fresh = true; for (Line x : out) x.fresh = false; }
            Line x = new Line();
            x.text = f.text.length() > 0 ? f.text.toString() : f.when || f.mine || !f.media.isEmpty() ? (f.media + (f.rest.length() > 0 ? " " + f.rest : "")).trim() : "";
            if (x.text.isEmpty() && (f.when || f.mine)) x.text = "(a picture, sticker or voice message)";
            if (x.text.isEmpty()) continue;
            x.mine = f.mine || (!ticks && f.r > 0 && f.l > w - f.r + w * .04);
            Line last = out.isEmpty() ? null : out.get(out.size() - 1);
            x.who = x.mine ? "" : !f.name.isEmpty() ? f.name : group && last != null && !last.mine ? last.who : "";
            x.fresh = fresh && !x.mine;
            out.add(x);
        }
        if (!out.isEmpty()) return out;
        int floor = h;                                                                     // nothing by name: everything between the title and the box you type in, by its place
        for (Part p : all) if (p.type) floor = Math.min(floor, Math.max(p.t, h / 3));
        for (Part p : all) {
            String t = p.words();
            if (!p.in.isEmpty() || p.type || p.tap || p.t < h / 9 || p.t >= floor || t.length() < 2) continue;
            if (DIVIDER.matcher(t).matches()) { fresh = true; continue; }
            if (noise(t)) continue;
            Line x = new Line();
            x.text = t; x.mine = p.l > w - p.r + w * .04 && (p.l + p.r) / 2 > w * .52; x.fresh = fresh && !x.mine;
            out.add(x);
        }
        return out;
    }
    private static int count(Part p) { int n = 0; for (Part c : all(p)) if (c.id.equals("message_text")) n++; return n; }

    private static void gather(Part p, Found f) {
        String id = p.id, t = p.words();
        if (p.type || id.contains("quoted") || id.contains("reaction") || id.contains("link_preview") || id.contains("web_page")) return;
        if (id.equals("message_text") || id.equals("caption")) { if (!t.isEmpty()) { f.text.append(f.text.length() > 0 ? "\n" : "").append(t); f.box(p); } return; }
        if (id.equals("date")) { f.when = true; f.box(p); return; }
        if (id.equals("status") || (p.kind.contains("Image") && TICK.matcher(p.about).matches())) { f.mine = true; return; }
        if (id.startsWith("name_in_group") || id.startsWith("pushname")) { if (f.name.isEmpty()) f.name = t.replaceAll("^~ ?", ""); return; }
        if (DIVIDER.matcher(t).matches()) { f.unread = true; return; }
        if (p.in.isEmpty() && p.text.isEmpty() && t.contains(", ") && described(t, f)) return;
        String media = media(p);
        if (!media.isEmpty()) { if (f.media.isEmpty()) f.media = media; f.box(p); if (p.in.isEmpty() && p.text.isEmpty()) return; }
        if (p.in.isEmpty() && !t.isEmpty()) {
            if (TIME.matcher(t).matches()) { f.when |= f.media.isEmpty(); return; }
            if (!noise(t) && !t.toLowerCase(java.util.Locale.ROOT).startsWith("play")) { f.rest.append(f.rest.length() > 0 ? " " : "").append(t); f.box(p); }
            return;
        }
        for (Part c : p.in) gather(c, f);
    }
    private static String media(Part p) {
        String all = (p.id + " " + p.about).toLowerCase(java.util.Locale.ROOT);
        return all.contains("voice message") || all.contains("voice_note") || p.id.contains("audio") ? "(voice message)" : p.id.contains("sticker") || all.endsWith(" sticker") ? "(sticker)" : p.id.contains("video") || all.contains(" video,") ? "(video)" : p.id.contains("document") ? "(document)"
                : p.width() > 200 && (p.id.equals("image") || p.id.contains("photo") || p.about.toLowerCase(java.util.Locale.ROOT).startsWith("photo")) ? "(picture)" : "";
    }
    /** A whole message in one description, the way screen readers get it: "Papa, ghar kab aaoge, 10:32 AM" or "haan, 10:33 AM, Read". */
    private static boolean described(String t, Found f) {
        String[] s = t.split(", ");
        int n = s.length;
        boolean when = false, tick = false;
        while (n > 1 && (TICK.matcher(s[n - 1]).matches() || TIME.matcher(s[n - 1]).matches())) { if (TICK.matcher(s[n - 1]).matches()) tick = true; else when = true; n--; }
        if (!when) return false;
        String m = String.join(", ", java.util.Arrays.copyOf(s, n));
        if (m.startsWith("You: ") || m.startsWith("You, ")) { tick = true; m = m.substring(5); }
        f.when = true; f.mine |= tick;
        f.text.append(m);
        return true;
    }

    /** Two looks at the same chat with a scroll in between, put together. */
    public static List<Line> join(List<Line> a, List<Line> b) {
        if (a.isEmpty()) return new ArrayList<>(b);
        int k = Math.min(a.size(), b.size());
        for (; k > 0; k--) { boolean ok = true; for (int i = 0; i < k && ok; i++) ok = a.get(a.size() - k + i).same(b.get(i)); if (ok) break; }
        List<Line> out = new ArrayList<>(a);
        boolean fresh = a.get(a.size() - 1).fresh;
        for (int i = k; i < b.size(); i++) { Line x = b.get(i); x.fresh |= fresh && !x.mine; out.add(x); }
        return out;
    }
    /** The unread ones among them: what stands below the line that says so, otherwise the last n that aren't yours. */
    public static List<Line> unread(List<Line> l, int n) {
        List<Line> out = new ArrayList<>();
        for (Line x : l) if (x.fresh) out.add(x);
        if (!out.isEmpty()) return out;
        for (int i = l.size() - 1; i >= 0 && !l.get(i).mine && (n <= 0 || out.size() < n); i--) out.add(0, l.get(i));
        return out;
    }
}
