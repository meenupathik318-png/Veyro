import in.veyro.core.ChatScreen;
import in.veyro.core.ChatScreen.*;
import java.util.*;

/** Reading a messenger's screens: by WhatsApp's names for its parts, and by shape when an update has changed them. */
public class ChatScreenTest {
    static int n = 0;
    static void check(String name, boolean ok, Object got) { n++; if (!ok) { System.out.println("FAILED " + name + ": " + got); System.exit(1); } }
    static final int W = 1080, H = 2340;
    static Part p(String kind, String id, String text, String about, int l, int t, int r, int b, Part... in) { Part p = new Part(); p.kind = "android.widget." + kind; p.id = id; p.text = text; p.about = about; p.l = l; p.t = t; p.r = r; p.b = b; for (Part c : in) p.add(c); return p; }
    static Part tap(Part p) { p.tap = true; return p; }
    static Part type(Part p) { p.type = true; return p; }

    /** One line of the list. ids: with WhatsApp's names. */
    static Part row(int i, String name, String last, int unread, boolean ids) {
        int y = 420 + i * 200;
        Part r = tap(p("RelativeLayout", ids ? "contact_row_container" : "", "", "", 0, y, W, y + 200,
                tap(p("ImageView", ids ? "contact_photo" : "", "", name + "'s photo", 30, y + 25, 180, y + 175)),
                p("TextView", ids ? "conversations_row_contact_name" : "", name, "", 210, y + 40, 800, y + 95),
                p("TextView", ids ? "conversations_row_date" : "", "10:3" + i + " AM", "", 900, y + 45, 1040, y + 90),
                p("ImageView", ids ? "status_indicator" : "", "", i % 2 == 0 ? "Read" : "Delivered", 210, y + 110, 250, y + 150),
                p("TextView", ids ? "single_msg_tv" : "", last, "", 255, y + 105, 900, y + 160)));
        if (unread > 0) r.add(p("TextView", ids ? "conversations_row_message_count" : "", String.valueOf(unread), ids ? unread + " unread messages" : "", 980, y + 110, 1040, y + 160));
        return r;
    }
    static Part home(boolean ids) {
        Part l = p("ListView", "list", "", "", 0, 400, W, 2100, row(0, "Papa", "ghar kab aaoge", 2, ids), row(1, "Amritansh", "haan theek hai", 0, ids), row(2, "Study group", "Rahul: movie chale kya?", 14, ids), row(3, "+91 98765 43210", "Hi, is Netflix available?", 1, ids));
        return p("FrameLayout", "content", "", "", 0, 0, W, H, p("TextView", "my_search_bar", "Ask Meta AI or Search", "", 40, 200, 1040, 300), tap(p("LinearLayout", "", "", "", 0, 310, W, 400, p("TextView", "", "Archived", "", 200, 330, 500, 380), p("TextView", "", "3", "", 1000, 330, 1040, 380))), l);
    }

    static Part message(int y, String who, String text, String time, boolean mine, boolean tick) {
        int l = mine ? 700 : 60, r = mine ? 1020 : 420;
        if (text.length() > 40) { l = mine ? 210 : 60; r = mine ? 1020 : 870; }
        Part b = p("LinearLayout", "main_layout", "", "", l - 30, y, r + 30, y + 110);
        if (who != null) b.add(p("TextView", "name_in_group_tv", who, "", l, y + 5, r, y + 45));
        b.add(p("TextView", "message_text", text, "", l, y + 40, r - 110, y + 100));
        Part d = p("LinearLayout", "date_wrapper", "", "", r - 110, y + 60, r, y + 100, p("TextView", "date", time, "", r - 110, y + 60, r - 40, y + 100));
        if (tick) d.add(p("ImageView", "status", "", "Read", r - 40, y + 60, r, y + 100));
        b.add(d);
        return p("ViewGroup", "conversation_row_root", "", "", 0, y, W, y + 110, b);
    }
    static Part chat(Part... rows) {
        return p("FrameLayout", "content", "", "", 0, 0, W, H, p("TextView", "conversation_contact_name", "Papa", "", 200, 90, 700, 150), p("TextView", "conversation_contact_status", "last seen today at 10:35 AM", "", 200, 150, 700, 190),
                p("ListView", "list", "", "", 0, 220, W, 2150, rows), p("LinearLayout", "footer", "", "", 0, 2150, W, 2300, type(p("EditText", "entry", "Message", "", 150, 2170, 800, 2280)), tap(p("ImageButton", "voice_note_btn", "", "Voice message", 950, 2170, 1060, 2280))));
    }
    static Part divider(int y, String t) { return p("LinearLayout", "", "", "", 0, y, W, y + 70, p("TextView", "conversation_row_date_divider", t, "", 420, y, 660, y + 60)); }
    static String text(List<Line> l) { StringBuilder b = new StringBuilder(); for (Line x : l) b.append(x.fresh ? "*" : "").append(x).append(" / "); return b.toString(); }
    static String names(List<Row> l) { StringBuilder b = new StringBuilder(); for (Row x : l) b.append(x.name).append('=').append(x.unread).append(' '); return b.toString().trim(); }

    public static void main(String[] a) {
        String want = "Papa=2 Amritansh=0 Study group=14 +91 98765 43210=1";
        check("the list, by names", names(ChatScreen.rows(home(true), W, H)).equals(want), names(ChatScreen.rows(home(true), W, H)));
        check("its last messages", ChatScreen.rows(home(true), W, H).get(3).last.equals("Hi, is Netflix available?") && ChatScreen.rows(home(true), W, H).get(0).part.tap, "");
        check("the list, by shape", names(ChatScreen.rows(home(false), W, H)).equals(want), names(ChatScreen.rows(home(false), W, H)));
        Part one = p("FrameLayout", "", "", "", 0, 0, W, H, tap(p("View", "", "", "Archived, 3 unread chats", 0, 300, W, 420)), tap(p("View", "", "", "Papa, 2 unread messages, ghar kab aaoge, 10:32 AM", 0, 420, W, 620)), tap(p("View", "", "", "Amritansh, haan theek hai, Yesterday", 0, 620, W, 820)));
        check("a whole line in one description", names(ChatScreen.rows(one, W, H)).equals("Papa=2 Amritansh=0"), names(ChatScreen.rows(one, W, H)));
        Part hindi = p("FrameLayout", "", "", "", 0, 0, W, H, tap(p("View", "", "", "पापा, 3 अपठित मैसेज, घर कब आओगे, 10:32 AM", 0, 420, W, 620)));
        check("in Hindi", names(ChatScreen.rows(hindi, W, H)).equals("पापा=3"), names(ChatScreen.rows(hindi, W, H)));

        List<Line> l = ChatScreen.lines(chat(divider(230, "Yesterday"), message(320, null, "beta khana kha liya?", "9:12 PM", false, false), message(450, null, "haan papa, kha liya. Kal subah jaldi nikalna hai, to so raha hoon", "9:15 PM", true, true), divider(580, "Today"), divider(660, "2 unread messages"),
                message(740, null, "beta kahan ho?", "10:31 AM", false, false), message(870, null, "ghar kab aaoge", "10:32 AM", false, false)), W, H);
        check("a chat", text(l).equals("Them: beta khana kha liya? / Me: haan papa, kha liya. Kal subah jaldi nikalna hai, to so raha hoon / *Them: beta kahan ho? / *Them: ghar kab aaoge / "), text(l));
        check("the unread ones", text(ChatScreen.unread(l, 2)).equals("*Them: beta kahan ho? / *Them: ghar kab aaoge / "), text(ChatScreen.unread(l, 2)));
        l = ChatScreen.lines(chat(message(320, "Rahul", "bhai kal ka plan kya hai?", "9:12 PM", false, false), message(450, null, "movie chale kya 6 baje?", "9:12 PM", false, false), message(580, null, "done", "9:14 PM", true, true), message(710, "~ Amit", "main bhi", "9:15 PM", false, false)), W, H);
        check("a group", text(l).equals("Rahul: bhai kal ka plan kya hai? / Rahul: movie chale kya 6 baje? / Me: done / Amit: main bhi / "), text(l));
        check("the last one", text(ChatScreen.unread(l, 1)).equals("Amit: main bhi / "), text(ChatScreen.unread(l, 1)));
        l = ChatScreen.lines(chat(message(320, null, "hello", "9:12 PM", false, false), message(450, null, "hi", "9:12 PM", true, false), message(580, null, "a longer message that goes on for quite a while, over two lines even", "9:14 PM", false, false), message(710, null, "and one of mine that also goes on for quite a while, over two lines", "9:14 PM", true, false)), W, H);
        check("without ticks, by the side they're on", text(l).startsWith("Them: hello / Me: hi / Them: a longer") && text(l).contains("Me: and one of mine"), text(l));

        // pictures, voice messages, quotes, links
        Part voice = p("ViewGroup", "conversation_row_root", "", "", 0, 320, W, 450, p("LinearLayout", "main_layout", "", "", 30, 320, 700, 450, tap(p("ImageButton", "control_btn", "", "Play", 50, 340, 130, 420)), p("SeekBar", "audio_seekbar", "", "Voice message, 0 minutes 12 seconds", 140, 340, 600, 400), p("TextView", "duration", "0:12", "", 140, 400, 220, 440), p("TextView", "date", "9:20 PM", "", 600, 400, 700, 440)));
        Part photo = p("ViewGroup", "conversation_row_root", "", "", 0, 460, W, 1000, p("FrameLayout", "main_layout", "", "", 30, 460, 700, 1000, tap(p("ImageView", "image", "", "Photo", 40, 470, 690, 990)), p("TextView", "date", "9:21 PM", "", 600, 950, 690, 990)));
        Part caption = p("ViewGroup", "conversation_row_root", "", "", 0, 1010, W, 1500, p("FrameLayout", "main_layout", "", "", 30, 1010, 700, 1500, tap(p("ImageView", "image", "", "Photo", 40, 1020, 690, 1400)), p("TextView", "caption", "ye dekho", "", 40, 1410, 300, 1460), p("TextView", "date", "9:22 PM", "", 600, 1450, 690, 1490)));
        Part quote = p("ViewGroup", "conversation_row_root", "", "", 0, 1510, W, 1700, p("LinearLayout", "main_layout", "", "", 30, 1510, 700, 1700, p("FrameLayout", "quoted_message_holder", "", "", 40, 1520, 690, 1600, p("TextView", "quoted_title", "You", "", 50, 1520, 200, 1550), p("TextView", "quoted_text", "kal milte hai", "", 50, 1550, 400, 1590)), p("TextView", "message_text", "pakka", "", 40, 1610, 300, 1660), p("TextView", "date", "9:23 PM", "", 600, 1650, 690, 1690)));
        Part notice = p("ViewGroup", "", "", "", 0, 1710, W, 1800, tap(p("TextView", "info", "Messages and calls are end-to-end encrypted. Only people in this chat can read them.", "", 100, 1710, 980, 1800)));
        l = ChatScreen.lines(chat(notice, voice, photo, caption, quote), W, H);
        check("other kinds of messages", text(l).equals("Them: (voice message) / Them: (picture) / Them: ye dekho / Them: pakka / "), text(l));

        // an update that took the names away
        Part bare = p("FrameLayout", "", "", "", 0, 0, W, H, p("TextView", "", "Papa", "", 200, 90, 700, 150), p("View", "", "", "", 0, 220, W, 2150, p("TextView", "", "Today", "", 420, 300, 660, 350), p("TextView", "", "beta kahan ho?", "", 60, 420, 400, 480), p("TextView", "", "10:31 AM", "", 420, 440, 520, 480),
                p("TextView", "", "raste mein hoon", "", 660, 520, 940, 580), p("TextView", "", "10:32 AM", "", 950, 540, 1040, 580), p("TextView", "", "1 unread message", "", 380, 600, 700, 640), p("TextView", "", "theek hai, jaldi aao", "", 60, 660, 480, 720)), type(p("EditText", "", "Message", "", 150, 2170, 800, 2280)));
        l = ChatScreen.lines(bare, W, H);
        check("only by place", text(l).equals("Them: beta kahan ho? / Me: raste mein hoon / *Them: theek hai, jaldi aao / "), text(l));
        Part told = p("FrameLayout", "", "", "", 0, 0, W, H, p("RecyclerView", "", "", "", 0, 220, W, 2150, tap(p("View", "", "", "beta, kahan ho?, 10:31 AM", 30, 300, 500, 400)), tap(p("View", "", "", "raste mein hoon, 10:32 AM, Read", 500, 420, 1050, 520))));
        l = ChatScreen.lines(told, W, H);
        check("each message in one description", text(l).equals("Them: beta, kahan ho? / Me: raste mein hoon / "), text(l));

        told = p("FrameLayout", "", "", "", 0, 0, W, H, p("RecyclerView", "", "", "", 0, 220, W, 2150, tap(p("View", "", "", "I'll send a voice message later, 10:31 AM", 30, 300, 700, 400)), tap(p("View", "", "", "Voice message, 0:12, 10:32 AM, Delivered", 500, 420, 1050, 520)), tap(p("View", "", "", "Photo, 10:33 AM", 30, 540, 700, 900))));
        l = ChatScreen.lines(told, W, H);
        check("a voice message, and one that only talks about it", text(l).equals("Them: I'll send a voice message later / Me: Voice message / Them: Photo / "), text(l));

        // more than fits on one screen
        List<Line> up = ChatScreen.lines(chat(divider(230, "6 unread messages"), message(320, null, "one", "1:00 PM", false, false), message(450, null, "two", "1:00 PM", false, false), message(580, null, "three", "1:00 PM", false, false), message(710, null, "ok", "1:00 PM", false, false)), W, H);
        List<Line> down = ChatScreen.lines(chat(message(320, null, "three", "1:00 PM", false, false), message(450, null, "ok", "1:00 PM", false, false), message(580, null, "ok", "1:01 PM", false, false), message(710, null, "six", "1:01 PM", false, false)), W, H);
        List<Line> both = ChatScreen.join(up, down);
        check("two looks put together", text(both).equals("*Them: one / *Them: two / *Them: three / *Them: ok / *Them: ok / *Them: six / "), text(both));
        check("the same look twice adds nothing", ChatScreen.join(both, down).size() == both.size(), text(ChatScreen.join(both, down)));
        check("nothing at all", ChatScreen.lines(p("FrameLayout", "", "", "", 0, 0, W, H), W, H).isEmpty() && ChatScreen.rows(null, W, H).isEmpty(), "");
        System.out.println("ALL " + n + " CHAT SCREEN TESTS PASSED");
    }
}
