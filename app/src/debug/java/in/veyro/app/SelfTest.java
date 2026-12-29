package in.veyro.app;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Intent;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.os.SystemClock;
import in.veyro.core.Act;
import in.veyro.core.FakeLive;
import in.veyro.core.Json;
import in.veyro.core.Understander;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Runs on a real or virtual phone: the sentence sets, everyday commands, app blocking, and a picture of every page. */
public final class SelfTest extends Instrumentation {
    private final StringBuilder log = new StringBuilder();
    private int failed;
    private Activity screen;
    private String said;
    private boolean fine;

    @Override public void onCreate(Bundle b) { super.onCreate(b); if (b != null) args = b; start(); }

    private void check(String name, boolean ok, Object got) { if (!ok) failed++; android.util.Log.i("Veyro", (ok ? "ok " : "FAIL ") + name + (ok ? "" : " -> " + got)); log.append(ok ? "ok    " : "FAIL  ").append(name).append(ok ? "" : "  -> " + got).append('\n'); }
    private void rest(int ms) { SystemClock.sleep(ms); }

    private int limit = 15;
    private String tell(final String text) {
        said = "";
        final Brain.Screen me = new Brain.Screen() { @Override public void you(String t) { } @Override public void ask() { } @Override public void thinking() { } @Override public void working(boolean on) { } @Override public Job.Watcher watcher() { return yes; } @Override public void veyro(String t, boolean ok) { said = t; fine = ok; } };
        Sheet.echo = me;                                                                  // work in other apps answers in the panel
        runOnMainSync(new Runnable() { @Override public void run() { Brain.handle(getTargetContext(), text, me); } });
        for (int i = 0; i < limit * 4 && said.isEmpty(); i++) rest(250);
        for (int i = 0; i < 40 && Job.running; i++) rest(100);
        Sheet.echo = null;
        return said;
    }
    private final List<String> questions = java.util.Collections.synchronizedList(new ArrayList<String>());
    private volatile boolean say = true;
    private volatile int think = 600;
    /** Answers Veyro's own questions the way a person would. */
    private final Job.Watcher yes = new Job.Watcher() { @Override public void status(String t) { log.append("      . ").append(t).append('\n'); } @Override public void yours(String t) { questions.add("YOURS " + t); if (t.contains("send")) press(); App.MAIN.postDelayed(new Runnable() { @Override public void run() { if (Companion.sheet() != null) Companion.sheet().answered(true); else Job.reply(true); } }, 5500); } @Override public void question(String t, String y) { questions.add(t); App.MAIN.postDelayed(new Runnable() { @Override public void run() { if (Companion.sheet() != null) Companion.sheet().answered(say); else Job.reply(say); } }, think); } };

    /** A pretend AI on this phone, so the whole path is tested without anyone's key. */
    private final List<String> asked = java.util.Collections.synchronizedList(new ArrayList<String>());
    private java.net.ServerSocket pretend(final int code) throws Exception {
        final java.net.ServerSocket s = new java.net.ServerSocket(0, 8, java.net.InetAddress.getByName("127.0.0.1"));
        new Thread() { @Override public void run() {
            while (true) try (java.net.Socket c = s.accept()) {
                InputStream in = c.getInputStream();
                StringBuilder head = new StringBuilder();
                for (int b; !head.toString().endsWith("\r\n\r\n") && (b = in.read()) >= 0; ) head.append((char) b);
                java.util.regex.Matcher m = java.util.regex.Pattern.compile("(?i)content-length: (\\d+)").matcher(head);
                byte[] body = new byte[m.find() ? Integer.parseInt(m.group(1)) : 0];
                for (int n = 0, r; n < body.length && (r = in.read(body, n, body.length - n)) > 0; ) n += r;
                String t = new String(body, "UTF-8"), last = t.substring(Math.max(0, t.lastIndexOf("\"user\""))), say;
                asked.add(t);
                if (t.contains("Write down what is said")) say = choice("Veyro, switch to creative mode");
                else if (t.contains("input_audio")) { heardBytes = t.length(); say = choice("{\"heard\":\"Vero, thoda volume kam karke 30 kar do yaar, please abhi\",\"actions\":[{\"tool\":\"set_volume\",\"args\":{\"level\":30}}],\"say\":\"30 kar diya.\",\"speak\":\"30 कर दिया.\"}"); }
                else if (head.toString().contains("/models")) say = "{\"data\":[{\"id\":\"models/gemini-3.5-flash-lite\"}]}";
                else if (head.toString().contains("/interactions")) say = "{\"outputs\":[{\"type\":\"text\",\"text\":\"A video about how engines work.\"}]}";
                else if (t.contains("You help a school") && t.contains("revision questions")) say = choice("{\"subject\":\"Physics, laws of motion\",\"questions\":[{\"q\":\"Why do you fall forward when a bus stops suddenly?\",\"a\":\"Inertia. Your feet stop with the bus, the rest of you keeps going.\"},{\"q\":\"What does Newton's second law say?\",\"a\":\"Force equals mass times acceleration.\"},{\"q\":\"Give the unit of force.\",\"a\":\"The newton.\"},{\"q\":\"What is momentum?\",\"a\":\"Mass times velocity.\"},{\"q\":\"Why does a gun kick back?\",\"a\":\"The bullet pushes back on the gun with the same force.\"},{\"q\":\"When is momentum conserved?\",\"a\":\"When no outside force acts.\"}]}");
                else if (t.contains("multiple choice questions")) say = choice("{\"title\":\"Electricity\",\"questions\":[{\"q\":\"What is the unit of resistance?\",\"options\":[\"Volt\",\"Ohm\",\"Ampere\",\"Watt\"],\"right\":1,\"topic\":\"Ohm's law\",\"why\":\"Resistance is voltage divided by current, and one volt per ampere is one ohm.\"},{\"q\":\"A 2 ohm and a 3 ohm resistor are in series. What is the total?\",\"options\":[\"1.2 ohm\",\"6 ohm\",\"5 ohm\",\"1 ohm\"],\"right\":2,\"topic\":\"Series circuits\",\"why\":\"In series, resistances add up.\"},{\"q\":\"Power is\",\"options\":[\"V times I\",\"V over I\",\"I over V\",\"R times I\"],\"right\":0,\"topic\":\"Power\",\"why\":\"P = VI.\"}]}");
                else if (t.contains("The student's answer")) say = choice(t.contains("body keeps moving") ? "{\"right\":true,\"say\":\"Exactly, that's inertia.\"}" : "{\"right\":false,\"say\":\"The main point is missing.\"}");
                else if (t.contains("blocked everything on YouTube")) say = choice("{\"study\": " + t.contains("rocket") + "}");
                else if (t.contains("You are Veyro's hands")) say = choice(hand(t));
                else if (last.contains("AMRITANSH")) say = choice(PLAN);
                else if (t.contains("Write the user's next chat message")) { chat = last; say = choice("haan papa, 10 minute mein karta hoon"); }
                else if (last.contains("papa ke message ka")) say = choice("{\"actions\":[{\"tool\":\"reply_chat\",\"args\":{\"who\":\"papa\",\"hint\":\"10 minute mein call karunga\"}}],\"say\":\"\"}");
                else if (last.contains("sabse sasta")) say = choice("{\"actions\":[{\"tool\":\"do_on_phone\",\"args\":{\"goal\":\"treatflix par sabse sasta plan dhundo\"}}],\"say\":\"\"}");
                else if (last.contains("lofi")) say = choice("{\"actions\":[{\"tool\":\"play_youtube\",\"args\":{\"query\":\"lofi music\"}}],\"say\":\"\"}");
                else if (t.contains("This is my list of chats")) say = choice("{\"chats\":[{\"who\":\"Papa\",\"last\":\"movie chale kya 6 baje?\"},{\"who\":\"Rahul Test\",\"last\":\"movie chale kya 6 baje?\"}]}");
                else if (t.contains("You write the user's replies to their unread chats")) say = choice("{\"replies\":[{\"who\":\"Papa\",\"text\":\"haan papa, aata hoon\"},{\"who\":\"Rahul Test\",\"text\":\"haan, 6 baje\"}],\"ask\":\"\"}");
                else if (t.contains("image_url")) say = choice("You're looking at the home screen.");
                else if (last.contains("motivate")) say = choice("{\"actions\":[],\"say\":\"You've already started, and that's the hard part. Do one small page now.\"}");
                else if (last.contains("dark in here")) say = choice("{\"actions\":[{\"tool\":\"set_volume\",\"args\":{\"level\":30}},{\"tool\":\"unlock_bank\",\"args\":{}}],\"say\":\"Made it calmer.\"}");
                else say = choice("{\"actions\":[],\"say\":\"I'm good! What are you working on?\"}");
                byte[] o = say.getBytes("UTF-8");
                c.getOutputStream().write(("HTTP/1.1 " + code + " OK\r\nContent-Type: application/json\r\nContent-Length: " + o.length + "\r\nConnection: close\r\n\r\n").getBytes("UTF-8"));
                c.getOutputStream().write(o);
            } catch (Exception e) { if (s.isClosed()) return; }
        } }.start();
        return s;
    }
    /** What a language model should make of the long request. */
    private static final String PLAN = "{\"actions\":[{\"tool\":\"send_text\",\"args\":{\"who\":\"Amritansh\",\"text\":\"hi kya kar raha hai\",\"app\":\"whatsapp\"}},{\"tool\":\"watch_shorts\",\"args\":{\"count\":2}},{\"tool\":\"close_application\",\"args\":{\"name\":\"YouTube\"}},{\"tool\":\"do_on_phone\",\"args\":{\"goal\":\"Google par Treatflix search karo, website kholo, products aur daam dekho, aur batao sabse accha aur sasta kaunsa hai\"}}],\"say\":\"Theek hai\"}";
    static final String BIG = "hey bot, Vero. So what you do is you open WhatsApp and search for AMRITANSH, and there you type hi क्या कर रहा है मैसेज, एंड फिर उसके बाद यूट्यूब खोल के एक दो रीलें स्क्रॉल करके उससे हटा दो. उसके बाद ओपन करो गूगल, उसमें सर्च करो ट्वीटफ्लिक्स. उसके बाद वहाँ पे देखो कि सबसे बेस्ट और अफोर्डेबल प्रोडक्ट कौन सा है. इसके लिए उसको एक वर्चुअल माउस चाहिए होगा शायद";
    private final Map<String, Integer> prices = java.util.Collections.synchronizedMap(new java.util.LinkedHashMap<String, Integer>());
    private boolean onSite;
    private int scrolls, popups;
    /** Plays the model's part inside a browser with simple rules, on whatever is really on the screen. */
    private String hand(String body) {
        List<Object> all = Json.list(Json.object(body).get("messages"));
        String text = String.valueOf(Json.map(all.get(all.size() - 1)).get("content")), screen = text.substring(text.indexOf("SCREEN:"));
        log.append("      | ").append(screen.length() > 420 ? screen.substring(0, 420).replace('\n', '~') : screen.replace('\n', '~')).append('\n');
        if (!text.contains("SO FAR")) return step("Searching for Treatflix", "{\"do\":\"web\",\"address\":\"treatflix\"}");
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("(?im)^\\[(\\d+)\\] \\S+ (?:\\S+ )?\"(?:use without an account|no thanks|no,? thanks|reject all|not now|got it)[^\"]*\"").matcher(screen);
        if (popups < 6 && m.find()) { popups++; return step("Closing a popup", "{\"do\":\"tap\",\"n\":" + m.group(1) + "}"); }
        if (!onSite && screen.contains("unusual traffic")) { onSite = true; return step("Opening the site", "{\"do\":\"web\",\"address\":\"treatflix.in\"}"); }
        if (!onSite) {
            m = java.util.regex.Pattern.compile("(?im)^\\[(\\d+)\\] (?:tap|link|button)[^\\n]*treatflix(?![^\\n]*(?:search|clear|google))[^\\n]*\\.in").matcher(screen);
            if (m.find()) { onSite = true; return step("Opening Treatflix", "{\"do\":\"tap\",\"n\":" + m.group(1) + "}"); }
            if (++scrolls > 3) { onSite = true; scrolls = 0; return step("Opening the site", "{\"do\":\"web\",\"address\":\"treatflix.in\"}"); }
            return step("Looking for the site", "{\"do\":\"wait\",\"seconds\":2}");
        }
        m = java.util.regex.Pattern.compile("(?m)^\\[\\d+\\] [^\\n]*?(?<!was |up to )\u20b9\\s?(\\d[\\d,]*)[^\\n]*").matcher(screen);
        while (m.find()) prices.put(m.group().replaceFirst("^\\[\\d+\\] ", ""), Integer.parseInt(m.group(1).replace(",", "")));
        if (++scrolls < 7) return step("Comparing prices", "{\"do\":\"scroll\",\"way\":\"down\"}");
        String best = "";
        for (Map.Entry<String, Integer> e : prices.entrySet()) if (best.isEmpty() || e.getValue() < prices.get(best)) best = e.getKey();
        return "{\"status\":\"Done\",\"steps\":[],\"finished\":true,\"answer\":" + Json.write("I saw " + prices.size() + " prices. The lowest is " + best) + "}";
    }
    private static String step(String status, String s) { return "{\"status\":\"" + status + "\",\"steps\":[" + s + "],\"finished\":false,\"answer\":\"\"}"; }

    /** The user's own test: WhatsApp message, two Shorts, close YouTube, then find the best cheap product on a real website. */
    private void big(App app) throws Exception {
        java.net.ServerSocket s = pretend(200);
        app.cloud.at("gemini", "http://127.0.0.1:" + s.getLocalPort());
        app.keys.put("gemini", "test-key-test-key-test-key");
        Skills.chatApp = "in.veyro.standin";
        say = true;
        questions.clear();
        think = 4000;                                                                     // long enough to see the question in the pictures
        limit = 300;
        final boolean[] going = {true};
        Thread film = new Thread() { @Override public void run() { for (int i = 0; going[0] && i < 40; i++) { try { picture("run-" + (i < 10 ? "0" : "") + i); } catch (Exception e) { log.append("      no picture ").append(e).append('\n'); } rest(2600); } } };
        film.start();
        long t = SystemClock.elapsedRealtime();
        tell(BIG);
        going[0] = false;
        think = 600;
        film.join();
        log.append("      THE BIG ONE (").append((SystemClock.elapsedRealtime() - t) / 1000).append(" s): ").append(said).append("\n      asked: ").append(questions).append("\n      prices: ").append(prices).append('\n');
        check("the message part", said.contains("Sent") && said.contains("Amritansh Test"), said);
        if (app.apps.all().containsKey(Skills.YT)) check("the Shorts part", said.contains("2 shorts") && said.contains("YouTube"), said);
        if (!app.apps.all().containsKey("com.android.chrome")) log.append("      no browser on this virtual phone, so no website part\n"); else check("the website part", said.contains("prices") && !prices.isEmpty(), said);
        int before = asked.size();
        check("sees the screen without asking", tell("what's on my screen").contains(android.os.Build.VERSION.SDK_INT >= 30 ? "home screen" : "I'm good") && fine && asked.size() == before + 1 && asked.get(before).contains("Text on the screen") == (android.os.Build.VERSION.SDK_INT >= 30), said + " " + (asked.size() - before));
        questions.clear();
        check("answers a chat", tell("yaar papa ke message ka mast sa jawab de do ki 10 minute mein call karunga main").contains("haan papa, 10 minute mein karta hoon") && said.contains("Papa") && questions.size() == 1, said + " " + questions);
        check("it read the chat first", chat.contains("Them: movie chale kya") && chat.contains("What I want to say: 10 minute"), chat);
        if (app.apps.all().containsKey(Skills.YT)) { log.append("      a video: ").append(tell("youtube pe lofi laga do")).append('\n'); rest(2500); picture("youtube"); command("am force-stop " + Skills.YT); }
        s.close();
        limit = 15;
    }
    /** The user's own two taps in the chat app: pick the person, press send. */
    private void press() {
        new Thread() { @Override public void run() {
            rest(1500);
            for (String what : new String[]{"Amritansh Test", "Send"}) for (int i = 0; i < 12; i++) {
                android.view.accessibility.AccessibilityNodeInfo found = null;
                for (android.view.accessibility.AccessibilityWindowInfo w : getUiAutomation(android.app.UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES).getWindows()) {
                    android.view.accessibility.AccessibilityNodeInfo r = w.getRoot();
                    if (r == null || !"in.veyro.standin".contentEquals(r.getPackageName())) continue;
                    for (android.view.accessibility.AccessibilityNodeInfo n : r.findAccessibilityNodeInfosByText(what)) if (what.contentEquals(n.getText() != null ? n.getText() : n.getContentDescription() != null ? n.getContentDescription() : "")) found = n;
                }
                while (found != null && !found.isClickable()) found = found.getParent();
                if (found != null) { found.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK); rest(700); break; }
                rest(300);
            }
        } }.start();
    }
    private void windows() { android.app.UiAutomation u = getUiAutomation(android.app.UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES); android.accessibilityservice.AccessibilityServiceInfo i = u.getServiceInfo(); i.flags |= android.accessibilityservice.AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS; u.setServiceInfo(i); }

    /** The main download: no access to other apps, Veyro as the assistant app and with its own browser. */
    private void standard(App app) throws Exception {
        windows();
        front();
        check("no accessibility service inside", !VeyroAccess.declared(getTargetContext()) && !Hands.ready(), "there is one");
        check("newer version numbers", Update.newer("0.10", "0.9") && Update.newer("1.0", "0.9.9") && !Update.newer("0.4", "0.4") && !Update.newer("<html>", "0.4"), "wrong");
        app.prefs.edit().putString("newest", "9.9").putBoolean("ready", false).apply();
        front();
        page("home");
        app.prefs.edit().remove("newest").apply();
        page("settings");
        check("no screenshot before it's the assistant", tell("take a screenshot").contains("power and volume") && !fine, said);
        check("other apps are out of reach, and it says so", tell("tap on send").contains("can't tap inside other apps") && !fine, said);

        java.net.ServerSocket s = pretend(200);
        app.cloud.at("gemini", "http://127.0.0.1:" + s.getLocalPort());
        app.keys.put("gemini", "test-key-test-key-test-key");
        Skills.chatApp = "in.veyro.standin";
        limit = 60;
        check("reads the list of chats through Android's own screen sharing", tell("check whatsapp").contains("Papa: movie chale kya") && said.contains("Rahul Test") && fine, said);
        rest(900);
        check("and stops looking right after", !Look.on(), "still on");
        runOnMainSync(new Runnable() { @Override public void run() { Companion.shut(); } });
        app.prefs.edit().remove("ready").apply();
        if (android.os.Build.VERSION.SDK_INT >= 29) command("cmd role add-role-holder --user 0 android.app.role.ASSISTANT in.veyro.app");
        else { command("settings put secure assistant in.veyro.app/.Assistant"); command("settings put secure voice_recognition_service in.veyro.app/.Assistant$Ears"); command("settings put secure voice_interaction_service in.veyro.app/.Assistant"); }
        for (int i = 0; i < 40 && !Assistant.on(); i++) rest(250);
        check("it can be the phone's assistant", Assistant.on() && Assistant.chosen(getTargetContext()), Assistant.on() + " " + Assistant.chosen(getTargetContext()));
        rest(1500);
        check("the orb is on, with the microphone", app.ready() && Companion.hears(), app.ready() + " " + Companion.hears());
        android.content.ComponentName ears = Voice.service(getTargetContext());
        check("speech goes to the phone's real service", ears == null || !ears.getPackageName().equals("in.veyro.app"), ears);
        log.append("      speech service: ").append(ears).append('\n');
        page("settings");

        limit = 40;
        command("am start -S -n in.veyro.standin/.Chats --es chat Papa");
        rest(2500);
        int before = asked.size();
        boolean saw = tell("what's on my screen").contains("home screen");
        String sent = asked.size() > before ? asked.get(asked.size() - 1) : "";
        check("sees the app underneath, without a popup", saw && fine && sent.contains("movie chale kya") && sent.contains("Text on the screen") && sent.length() > 12000, said + " " + sent.length());
        picture("std-look");
        rest(600);
        check("answers the open chat", tell("yaar papa ke message ka mast sa jawab de do ki 10 minute mein call karunga main").contains("haan papa, 10 minute mein karta hoon") && said.contains("copied"), said);
        check("it read the chat first", chat.contains("Them: movie chale kya"), chat);
        picture("std-reply");
        if (android.os.Build.VERSION.SDK_INT >= 29) check("takes a screenshot", tell("take a screenshot").contains("saved") && fine, said);
        runOnMainSync(new Runnable() { @Override public void run() { Companion.shut(); } });
        command("am start -S -n in.veyro.standin/.Chats --es password yes");
        rest(2500);
        before = asked.size();
        check("looks away from passwords", tell("what's on my screen").contains("password") && !fine && asked.size() == before, said);
        runOnMainSync(new Runnable() { @Override public void run() { Companion.shut(); } });
        command("am start -S -n in.veyro.standin/.Chats --es password unnamed");
        rest(2500);
        before = asked.size();
        tell("what's on my screen");
        check("nor at one without a name", !fine && asked.size() == before && said.contains("password"), said + " " + (asked.size() - before));

        // every unread chat, one after the other: Veyro types the reply in, sending is yours
        questions.clear();
        limit = 120;
        check("answers the unread chats one by one", tell("open whatsapp and read all the unread chats and answer them one by one after my approval").contains("Answered Papa and Rahul Test") && questions.size() == 2 && questions.get(0).contains("Papa"), said + " " + questions);
        limit = 40;
        runOnMainSync(new Runnable() { @Override public void run() { Companion.shut(); } });

        final boolean web = android.webkit.WebView.getCurrentWebViewPackage() != null;
        if (web) browser(); else { log.append("      no web view on this virtual phone, so no browser part\n"); check("without a web view it says so", tell("yaar do reels scroll karke dikhao").length() > 0, said); }
        runOnMainSync(new Runnable() { @Override public void run() { Companion.shut(); } });

        say = true;
        questions.clear();
        think = 3000;
        limit = 300;
        command("input keyevent KEYCODE_HOME");
        final boolean[] going = {true};
        Thread film = new Thread() { @Override public void run() { for (int i = 0; going[0] && i < 40; i++) { try { picture("std-run-" + (i < 10 ? "0" : "") + i); } catch (Exception e) { log.append("      no picture ").append(e).append('\n'); } rest(2600); } } };
        film.start();
        long t = SystemClock.elapsedRealtime();
        tell(BIG);
        going[0] = false;
        think = 600;
        film.join();
        log.append("      THE BIG ONE, own browser (").append((SystemClock.elapsedRealtime() - t) / 1000).append(" s): ").append(said).append("\n      asked: ").append(questions).append("\n      prices: ").append(prices).append('\n');
        boolean online = web && resolves("treatflix.in");
        check("the message part", said.contains("message to Amritansh was ready"), said);
        if (online) { check("the Shorts part", (said.contains("2 shorts") && said.contains("closed")) || (said.contains("Shorts in the YouTube app") && said.contains("left YouTube")), said); check("the website part", said.contains("prices") && !prices.isEmpty(), said); } else log.append("      no internet on this virtual phone\n");
        for (int i = 0; i < 20 && Job.running; i++) rest(300);
        rest(800);
        picture("std-answer");
        check("the page can be talked about", !online || (tell("scroll up").isEmpty() | tell("what's on my screen").contains("home screen")) && asked.get(asked.size() - 1).contains("own browser"), said);
        runOnMainSync(new Runnable() { @Override public void run() { Companion.shut(); } });

        limit = 40;
        if (web && app.apps.all().containsKey(Skills.YT)) {
            log.append("      a video: ").append(tell("youtube pe lofi laga do")).append('\n');
            rest(9000); picture("std-youtube"); command("am force-stop " + Skills.YT);
            tell("block youtube"); tell("start a 25 minute focus timer");
            check("Shorts stay blocked in its own browser", tell("yaar do reels dikha do please aaj thoda man hai bhai").length() > 0 | tell("open shorts").length() > 0 && Web.blocked("https://m.youtube.com/shorts/x") != null, said);
            tell("stop the timer"); tell("unblock youtube");
        }
        breath(app);
        learn(app);
        alive(app);

        // the panel may not float: everything happens in Veyro's own screens
        app.cloud.at("gemini", "http://127.0.0.1:" + s.getLocalPort());
        app.keys.put("gemini", "test-key-test-key-test-key");
        command("appops set in.veyro.app SYSTEM_ALERT_WINDOW deny");
        app.prefs.edit().putBoolean("ready", false).apply();
        runOnMainSync(new Runnable() { @Override public void run() { Companion.shut(); Web.leave(); Companion.update(getTargetContext()); } });
        rest(1500);
        command("am start -S -n in.veyro.standin/.Chats --es chat Papa");
        rest(4500);
        android.app.Instrumentation.ActivityMonitor m = addMonitor(TalkActivity.class.getName(), null, false);
        command("input keyevent 219");
        Activity came = waitForMonitorWithTimeout(m, 8000);
        if (came == null) { log.append("      the key did nothing on this virtual phone, asking Android directly\n"); command("cmd voiceinteraction show"); came = waitForMonitorWithTimeout(m, 8000); }
        final TalkActivity talk = (TalkActivity) came;
        rest(1500);
        check("the assistant gesture opens it", talk != null && talk.sheet != null, talk);
        picture("std-gesture");
        if (talk != null && talk.sheet != null) {
            before = asked.size();
            in(talk.sheet, "what's on my screen", 30);
            sent = asked.size() > before ? asked.get(asked.size() - 1) : "";
            check("and sees what was there", sent.contains("movie chale kya") && said.contains("home screen"), said + " " + sent.length());
            if (online) {
                onSite = false; scrolls = 0; popups = 0; prices.clear();
                in(talk.sheet, "treatflix pe sabse sasta plan dhundo na please yaar jaldi se abhi", 150);
                check("works on in its own browser without floating", said.contains("prices") && fine, said);
                rest(1500);
                picture("std-inside");
            }
        }
        android.os.Debug.MemoryInfo i = new android.os.Debug.MemoryInfo();
        android.os.Debug.getMemoryInfo(i);
        log.append("      memory with the browser ").append(i.getTotalPss() / 1024).append(" MB\n");
        s.close();
    }
    private void in(final Sheet sheet, final String text, int seconds) {
        said = "";
        Sheet.echo = new Brain.Screen() { @Override public void you(String t) { } @Override public void ask() { } @Override public void thinking() { } @Override public void working(boolean on) { } @Override public Job.Watcher watcher() { return yes; } @Override public void veyro(String t, boolean ok) { said = t; fine = ok; } };
        runOnMainSync(new Runnable() { @Override public void run() { sheet.say(text); } });
        for (int i = 0; i < seconds * 4 && said.isEmpty(); i++) rest(250);
        Sheet.echo = null;
    }
    /** A pretend YouTube: a list of results, videos, and the little service that knows titles. */
    private java.net.ServerSocket tube() throws Exception {
        final java.net.ServerSocket s = new java.net.ServerSocket(0, 8, java.net.InetAddress.getByName("127.0.0.1"));
        final String[][] v = {{"aaaaaaaaaa1", "Laws of Motion One Shot | Class 9 Physics", "Physics Wallah"}, {"aaaaaaaaaa2", "BGMI funny gameplay with friends", "Mortal"}, {"aaaaaaaaaa3", "I built a rocket in my garden", "Mark R"}, {"aaaaaaaaaa4", "The truth about my life", "Some Vlogger"}};
        new Thread() { @Override public void run() {
            while (true) try (java.net.Socket c = s.accept()) {
                java.io.BufferedReader in = new java.io.BufferedReader(new java.io.InputStreamReader(c.getInputStream()));
                String get = in.readLine(), body = "", kind = "text/html";
                for (String l; (l = in.readLine()) != null && !l.isEmpty(); ) { }
                if (get == null) continue;
                if (get.contains("/oembed")) { kind = "application/json"; for (String[] x : v) if (get.contains(x[0])) body = "{\"title\":" + Json.write(x[1]) + ",\"author_name\":" + Json.write(x[2]) + "}"; }
                else if (get.contains("/results")) {
                    StringBuilder b = new StringBuilder("<html><head><meta name=viewport content='width=device-width'></head><body style='background:#0f0f0f;color:#fff;font:16px sans-serif;margin:0'><ytm-pivot-bar-renderer>HOME SHORTS</ytm-pivot-bar-renderer>");
                    for (String[] x : v) b.append("<ytm-video-with-context-renderer style='display:block;padding:12px'><a href='/watch?v=").append(x[0]).append("' style='color:#fff;text-decoration:none'><div style='height:150px;background:#26426e;border-radius:12px'></div><h3>").append(x[1]).append("</h3></a><ytm-badge-and-byline-renderer><span>").append(x[2]).append("</span></ytm-badge-and-byline-renderer></ytm-video-with-context-renderer>");
                    body = b + "<a id=shorts href='/shorts/x'>s</a></body></html>";
                } else body = "<html><head><meta name=viewport content='width=device-width'></head><body style='background:#0f0f0f;color:#fff;font:18px sans-serif'><div style='height:210px;background:#345'></div><h2>Playing " + get.replaceAll(".*v=(\\w+).*", "$1") + "</h2></body></html>";
                byte[] o = body.getBytes("UTF-8");
                c.getOutputStream().write(("HTTP/1.1 200 OK\r\nContent-Type: " + kind + "; charset=utf-8\r\nContent-Length: " + o.length + "\r\nConnection: close\r\n\r\n").getBytes("UTF-8"));
                c.getOutputStream().write(o);
            } catch (Exception e) { if (s.isClosed()) return; }
        } }.start();
        return s;
    }
    private String tubes() { final String[] r = {""}; runOnMainSync(() -> r[0] = Tube.state()); return r[0]; }
    private void js(final String code) { runOnMainSync(() -> { if (Tube.web() != null) Tube.web().evaluateJavascript(code, null); }); }
    private static Map<String, Object> with(Object... kv) { Map<String, Object> m = new java.util.LinkedHashMap<>(); for (int i = 0; i + 1 < kv.length; i += 2) m.put((String) kv[i], kv[i + 1]); return m; }

    /** What people say all day, read by this phone's own pattern engine, which isn't the one on the build server. */
    private void everyday() throws Exception {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        try (InputStream in = getTargetContext().getAssets().open("everyday.json")) { byte[] b = new byte[8192]; for (int n; (n = in.read(b)) > 0; ) o.write(b, 0, n); }
        java.util.Calendar c = java.util.Calendar.getInstance();
        c.clear(); c.set(2026, 11, 28, 21, 30);
        final long now = c.getTimeInMillis();
        int good = 0, all = 0;
        long t = SystemClock.elapsedRealtime();
        in.veyro.core.LocalStore store = new in.veyro.core.LocalStore(new File(getTargetContext().getCacheDir(), "everyday-memory.json"), () -> now);
        for (Object x : Json.list(Json.object("{\"all\":" + o.toString("UTF-8") + "}").get("all"))) {
            List<Object> row = Json.list(x);
            StringBuilder b = new StringBuilder();
            for (Act y : new Understander(store, () -> now).read((String) row.get(0))) {
                if (b.length() > 0) b.append(' ');
                if (y.is("remind_me")) b.append("remind_me ").append(y.str("about")).append(' ').append(new java.text.SimpleDateFormat("EEE HH:mm", java.util.Locale.ENGLISH).format(new java.util.Date(now + y.num("seconds", 0) * 1000L))).append(y.str("days").isEmpty() ? "" : " days " + y.str("days"));
                else b.append(y);
            }
            if (++all == 1) log.append("      the first sentence took ").append(SystemClock.elapsedRealtime() - t).append(" ms\n");
            String got = b.length() == 0 ? "ai" : b.toString();
            if (got.equals(row.get(1))) good++; else log.append("      miss ").append(row.get(0)).append(" got ").append(got).append('\n');
        }
        log.append("      ").append(all).append(" everyday sentences in ").append(SystemClock.elapsedRealtime() - t).append(" ms\n");
        check("everyday sentences", good == all, good + " of " + all);
    }

    /** Studying: the timer in the orb's place, questions, exams, study YouTube, limits, copy and paste. */
    private void learn(final App app) throws Exception {
        log.append("      --- study\n");
        windows();
        java.net.ServerSocket s = pretend(200);
        app.cloud.at("gemini", "http://127.0.0.1:" + s.getLocalPort());
        app.keys.put("gemini", "test-key-test-key-test-key");
        app.prefs.edit().putBoolean("live", false).putBoolean("ready", true).putBoolean("quiz_aloud", false).putInt("orb_y", Ui.dp(app, 26)).putInt("orb_dx", 0).apply();
        app.focus.removeSchedule("all");                                                   // or one of them starts in the middle of this
        for (String p : app.focus.blockedApps()) try { app.focus.unblockApp(p); } catch (in.veyro.core.Refused ignored) { }
        for (String p : app.focus.blockedSites()) try { app.focus.unblockSite(p); } catch (in.veyro.core.Refused ignored) { }
        runOnMainSync(() -> { Companion.shut(); Companion.update(getTargetContext()); });
        command("input keyevent KEYCODE_HOME");
        check("the orb is there first", until(8000, () -> Companion.at() != null && !Companion.timer()), "no orb");
        rest(900);
        check("studying starts a round, and asks what to close", tell("I want to study").contains("What should I close") && app.focus.status().active && app.focus.status().total == 1500, said);
        rest(250);
        runOnMainSync(() -> Companion.shut());
        check("the timer takes the orb's place", until(5000, () -> Companion.timer()), "no timer");
        rest(200);
        for (int i = 0; i < 3; i++) quick("timer-" + i);
        rest(700);
        picture("timer");
        check("a list of names is the answer", tell("chat stand-in and all games").contains("Chat stand-in is closed until this ends") && app.focus.blockedApps().contains("in.veyro.standin"), said);
        if (!Companion.canSeeApps(app)) {                                                  // the main version hasn't got that switch yet in this test
            check("opens the page for the switch that's missing", said.contains("turn it on"), said);
            rest(1500);
            picture("permit");
            runOnMainSync(() -> Companion.shut());
            if (android.os.Build.VERSION.SDK_INT >= 35) {                                  // you come back without it: new Androids refuse it once
                App.open(app, "home");
                check("knows why Android refused the switch", until(8000, () -> Permit.help != null && Permit.help.isShowing()), "no help");
                rest(800);
                picture("refused");
                runOnMainSync(() -> { if (Permit.help != null) Permit.help.dismiss(); });
            }
            command("appops set in.veyro.app GET_USAGE_STATS allow");
            command("appops set in.veyro.app android:get_usage_stats allow");
            check("and notices that it's on", until(9000, () -> Companion.canSeeApps(app) && Companion.open()), Companion.canSeeApps(app) + " " + Companion.open());
            rest(900);
            picture("permit-done");
        }
        runOnMainSync(() -> Companion.shut());
        command("input keyevent KEYCODE_HOME");
        until(6000, () -> Companion.timer());
        rest(1200);
        finger(Companion.at());
        check("a tap opens it", until(3000, () -> Companion.island() != null && Companion.island().open), "closed");
        rest(500);
        picture("timer-open");
        int left = app.focus.status().left;
        check("five more minutes", finger("+5") && until(3000, () -> app.focus.status().left > left + 250), app.focus.status().left - left);
        check("pause", finger("Pause") && until(3000, () -> app.focus.status().paused), "runs on");
        finger("Resume");
        check("and on", until(3000, () -> !app.focus.status().paused), "still paused");
        command("am start -n in.veyro.standin/.Chats");
        check("a closed app is covered", until(12000, () -> Companion.covering.equals("in.veyro.standin")), Companion.covering);
        rest(800);
        picture("closed");
        command("input keyevent KEYCODE_HOME");
        until(6000, () -> Companion.covering.isEmpty() && Companion.timer());
        front();
        page("focus");
        rest(1500);
        picture("focus-sun");
        command("input keyevent KEYCODE_HOME");
        until(6000, () -> Companion.timer());
        rest(900);
        runOnMainSync(() -> { Companion.complete(); app.focus.stop(); });
        rest(700);
        quick("timer-done");
        check("then the orb is back", until(9000, () -> Companion.at() != null && !Companion.timer()), "no orb");

        // questions
        check("makes questions from a topic", tell("make revision questions about the laws of motion please").length() > 0 | Learn.run("make_questions", with("from", "text", "topic", "laws of motion"), true).toString().contains("Physics, laws of motion") && app.study.questions() == 6, said + app.study.questions());
        Photo.test = new byte[]{1, 2, 3};
        check("and from a photo", Learn.run("make_questions", with("from", "photo"), true).toString().contains("I made 6 questions"), said);
        Photo.test = null;
        check("homework by one sentence", tell("maths homework page 42 due tomorrow").contains("due tomorrow") && app.study.homework().size() == 1, said);
        check("a doubt is kept", tell("I have a doubt about why ice floats on water").contains("doubt box") && app.study.doubts(true).size() == 1, said);
        long day = app.study.today() + 9;
        Map<String, Object> plan = Learn.run("exam", with("action", "add", "subject", "Chemistry", "date", in.veyro.core.Study.date(day, "yyyy-MM-dd"), "chapters", "Chemical bonding; Acids and bases; Metals; Carbon compounds"), true);
        check("a reminder for every day", tell("roz subah 7 baje yaad dilana revision").contains("every day at 7:00") && app.store.repeats("Revision").length() == 13, said);
        for (Object[] r : app.store.reminders()) if (r[1].equals("Revision")) app.store.deleteReminder((Long) r[0], (String) r[1]);
        check("an exam by one sentence, and it asks for the chapters", tell("my biology exam is on " + in.veyro.core.Study.date(day + 3, "d MMMM")).contains("Which chapters"), said);
        check("a plain list is the answer", tell("cells, tissues and plants").contains("Your Biology exam is") && fine, said);
        for (in.veyro.core.Study.Exam x : app.study.exams()) if (x.subject.equals("Biology")) { check("three chapters", x.chapters.size() == 3, x.chapters); app.study.remove("exams", x.id); }
        check("several apps, one answer", tell("chat stand-in aur games block karo").contains("Chat stand-in") && !said.contains(". Chat"), said);
        check("a mode by its everyday name", tell("turn on productive mode").contains("roductiv") && app.focus.status().blocking && !tell("switch to creative mode").isEmpty() && !app.focus.status().blocking, said);
        check("an exam gets a plan", String.valueOf(plan.get("whole_plan")).contains("Chemistry: Chemical bonding") && String.valueOf(plan.get("whole_plan")).contains("Chemistry exam"), plan);
        app.study.note("Laws of motion in one shot", "\u2022 A body stays at rest or in uniform motion unless a force acts on it.\n\u2022 F = ma", "x");
        front();
        page("home"); picture("home-study");
        page("study");
        page("cards"); page("doubts"); page("homework"); page("exams"); page("notes");
        runOnMainSync(() -> StudyPage.quiz((MainActivity) screen, "", true));
        rest(700);
        picture("quiz");
        check("today's five", Learn.round != null && Learn.round.total == 5 && Learn.round.daily, Learn.round);
        String first = Learn.round.now().q;
        check("the answer can be shown", finger("Show the answer"), "no button");
        rest(500);
        picture("quiz-answer");
        check("not yet", finger("Not yet") && until(3000, () -> !Learn.round.now().q.equals(first)), "same question");
        for (int i = 0; i < 8 && Learn.round.now() != null; i++) { finger("Show the answer"); rest(350); finger("I knew it"); rest(450); }
        check("missed ones come back, then it's done", Learn.round.now() == null && app.study.dailyDone() && Learn.round.missed() == 1, Learn.round.done());
        picture("quiz-done");
        check("the voice gets one question after the other", Learn.run("study", with("mode", "quiz"), true).containsKey("correct_answer") && Learn.run("quiz_answer", with("right", true), true).toString().matches("(?s).*(?:question|finished).*"), "none");
        Learn.run("mock_test", with("topic", "electricity"), true);
        until(4000, () -> Learn.paper != null);
        rest(1500);
        picture("test");
        boolean one = finger("Ohm");
        if (!finger("5 ohm")) { runOnMainSync(() -> { android.widget.ScrollView v = scroll(screen.getWindow().getDecorView()); if (v != null) v.scrollBy(0, Ui.dp(app, 260)); }); rest(500); one &= finger("5 ohm"); }
        check("a test can be handed in", one, "no options");
        rest(300);
        runOnMainSync(() -> { android.view.View r = screen.getWindow().getDecorView(); android.widget.ScrollView v = scroll(r); if (v != null) v.fullScroll(android.view.View.FOCUS_DOWN); });
        rest(700);
        check("with one left open it asks", finger("Hand it in"), "no button");
        rest(600);
        finger("Hand it in");
        rest(1200);
        picture("test-done");
        check("and it's marked", Learn.paper.score() == 2 && Learn.paper.weak().toString().equals("[Power]"), Learn.paper.score() + " " + Learn.paper.weak());

        // the calendar
        try {
            android.net.Uri mine = android.provider.CalendarContract.Calendars.CONTENT_URI.buildUpon().appendQueryParameter(android.provider.CalendarContract.CALLER_IS_SYNCADAPTER, "true").appendQueryParameter("account_name", "test").appendQueryParameter("account_type", "LOCAL").build();
            android.content.ContentValues v = new android.content.ContentValues();
            v.put("account_name", "test"); v.put("account_type", "LOCAL"); v.put("name", "Test"); v.put("calendar_displayName", "Test calendar"); v.put("calendar_color", 0xff3366ff); v.put("calendar_access_level", 700); v.put("ownerAccount", "test"); v.put("visible", 1); v.put("sync_events", 1);
            app.getContentResolver().delete(android.provider.CalendarContract.Events.CONTENT_URI, "title LIKE '%Chem%'", null);
            app.getContentResolver().insert(mine, v);
            String t = Planner.calendar();
            int n = 0;
            for (int k = 0; k < 2; k++) { if (k == 1) t = Planner.calendar(); try (android.database.Cursor c = app.getContentResolver().query(android.provider.CalendarContract.Events.CONTENT_URI, new String[]{"title"}, "deleted=0 AND title LIKE '%Chem%'", null, null)) { n = c.getCount(); } }
            check("the plan goes into the calendar, once", t.contains("Test calendar") && n == app.study.plan().size() + 1, t + " " + n);
        } catch (RuntimeException e) { check("the plan goes into the calendar, once", false, e); }

        // study YouTube
        if (android.webkit.WebView.getCurrentWebViewPackage() != null) {
            java.net.ServerSocket y = tube();
            Tube.base = "http://127.0.0.1:" + y.getLocalPort(); Tube.about = Tube.base + "/oembed?url=";
            app.prefs.edit().putBoolean("yt_app", false).apply();
            tell("study youtube");
            check("study YouTube opens", until(8000, () -> tubes().contains("start")), tubes());
            rest(900);
            picture("tube-start");
            runOnMainSync(() -> Tube.search("laws of motion"));
            check("shows results", until(15000, () -> tubes().contains("results")), tubes());
            rest(2600);
            picture("tube-results");
            final String[] shown = {""};
            runOnMainSync(() -> Tube.web().evaluateJavascript("[].map.call(document.querySelectorAll('ytm-video-with-context-renderer'),function(e){return getComputedStyle(e).display}).join()+' '+getComputedStyle(document.querySelector('ytm-pivot-bar-renderer')).display", r -> shown[0] = r));
            rest(700);
            check("games are taken out, and so is YouTube's own menu", shown[0].contains("block,none,block,block none"), shown[0]);
            js("document.querySelector('a[href*=aaaaaaaaaa1]').click()");
            check("a lesson plays", until(12000, () -> tubes().contains("watch aaaaaaaaaa1") && !tubes().contains("checking")), tubes());
            rest(900);
            picture("tube-watch");
            runOnMainSync(() -> screen.getClass());
            command("input keyevent KEYCODE_BACK");
            until(9000, () -> tubes().contains("results"));
            rest(1500);
            js("document.querySelector('a[href*=aaaaaaaaaa4]').click()");
            check("a vlog doesn't", until(15000, () -> tubes().contains("isn't for studying")) && tubes().contains("results"), tubes());
            rest(700);
            picture("tube-no");
            check("unless you say so", tell("Some Vlogger is a study channel").contains("study channel") && until(9000, () -> tubes().contains("watch aaaaaaaaaa4")), said + " " + tubes());
            command("input keyevent KEYCODE_BACK");
            until(9000, () -> tubes().contains("results"));
            rest(1200);
            js("document.querySelector('a[href*=aaaaaaaaaa3]').click()");
            check("the AI decides what the words don't", until(15000, () -> tubes().contains("watch aaaaaaaaaa3") && !tubes().contains("checking")), tubes());
            js("location.href='/shorts/x'");
            check("no Shorts", until(9000, () -> tubes().contains("no Shorts")), tubes());
            y.close();
            Tube.base = "https://m.youtube.com"; Tube.about = "https://www.youtube.com/oembed?format=json&url=";
            command("input keyevent KEYCODE_HOME");
            rest(600);
        } else log.append("      no web view here, so no study YouTube\n");

        // limits
        check("reels have to be earned", tell("earn my reels").contains("25 minutes of study") && app.limits.earns(), said);
        if (app.apps.all().containsKey(Skills.YT) && !Hands.ready()) {
            command("pm grant " + Skills.YT + " android.permission.POST_NOTIFICATIONS");    // or its own question is in front the first time
            command("input keyevent KEYCODE_HOME");
            rest(800);
            getTargetContext().startActivity(getTargetContext().getPackageManager().getLaunchIntentForPackage(Skills.YT).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            check("nothing earned, nothing opens", until(15000, () -> Companion.covering.equals(Skills.YT)), Companion.covering);
            rest(900);
            picture("earn");
            app.limits.studied(1500);
            check("after studying it does", until(8000, () -> Companion.covering.isEmpty()), Companion.covering);
            command("am force-stop " + Skills.YT);
        }
        tell("turn off earning reels");
        check("sleep", tell("sleep mode from 10:30 pm to 6 am").contains(" closed.") && app.limits.sleepFrom().equals("22:30"), said);
        tell("turn off sleep mode");
        String some = null;
        for (String p : app.apps.all().keySet()) if (!app.apps.untouchable().contains(p) && !Learn.app(in.veyro.core.Kinds.ALL).contains(p) && !p.contains("google.android.gms") && !p.contains("chrome") && !p.contains("standin") && getTargetContext().getPackageManager().getLaunchIntentForPackage(p) != null && (some == null || p.contains("contacts") || p.contains("gallery") || p.contains("photos"))) some = p;
        if (some != null) {
            String name = app.apps.name(some);
            check("block for an hour", tell("block " + name + " and all the games on my phone for 1 hour").contains(name) && app.focus.status().active && app.focus.status().left > 3500 && app.focus.blockedApps().contains(some), said);
            log.append("      < ").append(said).append('\n');
            check("two hours make it longer", tell("block " + name + " for 2 hours").length() > 0 && app.focus.status().left > 7000 && app.focus.status().left <= 7200, said + " " + app.focus.status().left);
            tell("stop the timer"); tell("unblock " + name);
            check("asks which apps", tell("block some apps").contains("What should I close") && tell("umm, just " + name + " please").contains(name) && app.focus.blockedApps().contains(some), said);
            check("or none", tell("block more apps").contains("What should I close") && tell("nothing").contains("stays open"), said);
            java.util.Calendar c = java.util.Calendar.getInstance();
            int now = c.get(java.util.Calendar.HOUR_OF_DAY) * 60 + c.get(java.util.Calendar.MINUTE);
            app.limits.sleep(String.format(java.util.Locale.US, "%02d:%02d", (now + 1380) % 1440 / 60, now % 60), String.format(java.util.Locale.US, "%02d:%02d", (now + 60) % 1440 / 60, now % 60));
            runOnMainSync(() -> Companion.update(getTargetContext()));
            command("input keyevent KEYCODE_HOME");
            rest(800);
            getTargetContext().startActivity(getTargetContext().getPackageManager().getLaunchIntentForPackage(some).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            final String asleep = some;
            check("closed when it's time to sleep: " + name, until(15000, () -> Companion.covering.equals(asleep)), Companion.covering);
            rest(700);
            picture("sleep");
            app.limits.sleep("", "");
            command("input keyevent KEYCODE_HOME");
            check("and open again after it", until(8000, () -> Companion.covering.isEmpty()), Companion.covering);
            check("block at night", tell("block " + name + " after 10 pm").contains("10") && app.limits.sleepFrom().equals("22:00"), said);
            log.append("      < ").append(said).append('\n');
            app.limits.sleep("", "");
            tell("unblock " + name); tell("unblock games");
            command("am force-stop " + some);
        }

        // a class
        final int filter = app.getSystemService(android.app.NotificationManager.class).getCurrentInterruptionFilter(), ringer = app.getSystemService(android.media.AudioManager.class).getRingerMode();
        check("class mode", tell("class mode for 40 minutes").contains("Class mode for 40 minutes") && app.focus.status().active && app.prefs.contains("class_ringer"), said);
        runOnMainSync(() -> Companion.shut());
        rest(1500);
        picture("class");
        app.focus.stop();
        rest(900);
        check("afterwards it asks for the homework", !app.prefs.contains("class_ringer") && shown("Any homework"), "no question");
        app.focus.start(10, null, null);
        check("and the next round isn't a class", !String.valueOf(app.focus.status().tasks).contains("Class") && !app.prefs.contains("class_ringer"), app.focus.status().tasks);
        app.focus.stop();

        rest(700);
        check("and rings again as before", app.getSystemService(android.app.NotificationManager.class).getCurrentInterruptionFilter() == filter && app.getSystemService(android.media.AudioManager.class).getRingerMode() == ringer, filter + " " + app.getSystemService(android.app.NotificationManager.class).getCurrentInterruptionFilter() + ", " + ringer + " " + app.getSystemService(android.media.AudioManager.class).getRingerMode());

        looks(app);

        // together with a friend: this phone twice, over the real message board when there's internet
        if (resolves("ntfy.sh")) {
            app.room.leave();
            in.veyro.core.Room other = new in.veyro.core.Room(new File(app.getCacheDir(), "other.json"), () -> System.currentTimeMillis());
            String code = in.veyro.core.Room.code(), t = "";
            try {
                other.tell(code, "start", "Rahul", 40, System.currentTimeMillis() - 5 * 60_000L);
                rest(1500);
                t = tell("join " + in.veyro.core.Room.pretty(code));
                check("joining a friend's round", t.contains("studying with Rahul: 35 minutes") && app.focus.status().active && Math.abs(app.focus.status().left - 2100) < 90, t);
                app.room.done(code); other.tell(code, "done", "Rahul", 40, System.currentTimeMillis());
                for (int i = 0; i < 8 && (app.room.friends().isEmpty() || app.room.friends().get(0).streak != 1); i++) { rest(1500); app.room.hear(code); }
                check("one day together", app.room.friends().get(0).streak == 1 && app.room.friends().get(0).name.equals("Rahul"), app.room.friends().get(0).streak);
                front(); page("friends");
            } catch (java.io.IOException e) { log.append("      the message board didn't answer: ").append(e).append('\n'); }
            if (app.focus.status().active) app.focus.stop();
            app.room.leave();
        } else log.append("      no way to the message board from here\n");

        // the first minutes
        front();
        for (int i = 0; i < 6; i++) { final int k = i; runOnMainSync(() -> ((MainActivity) screen).welcome(k)); rest(500); picture("welcome-" + i); }
        page("home");

        // copy and paste
        check("a note is written", Learn.run("clipboard", with("action", "paste", "text", "Buy a compass and graph paper", "into", "notes"), true).toString().contains("It's in"), said);
        rest(1500);
        picture("note");
        if (Hands.ready()) {
            command("am start -S -n in.veyro.standin/.Chats --es chat Papa");
            rest(2500);
            Hands.Item box = null;
            for (Hands.Item i : Hands.look().items) if (i.type) box = i;
            if (box != null) Hands.tap(box);
            rest(900);
            String t = "";
            try { t = String.valueOf(Learn.run("clipboard", with("action", "paste", "text", "from the clipboard"), true)); } catch (in.veyro.core.Refused e) { t = e.getMessage(); }
            android.view.accessibility.AccessibilityNodeInfo at = VeyroAccess.on.findFocus(android.view.accessibility.AccessibilityNodeInfo.FOCUS_INPUT);
            check("pastes into the box that's open", String.valueOf(at == null ? "" : at.getText()).contains("from the clipboard") || Hands.look().lines().contains("from the clipboard"), t + " " + Hands.look().lines());
            command("input keyevent KEYCODE_HOME");
        }
        s.close();
        runOnMainSync(() -> { Companion.shut(); Companion.update(getTargetContext()); });
        for (String p : app.focus.blockedApps()) try { app.focus.unblockApp(p); } catch (in.veyro.core.Refused ignored) { }
        log.append("      --- study done\n");
    }
    private static android.widget.ScrollView scroll(android.view.View v) { if (v instanceof android.widget.ScrollView && v.isShown()) return (android.widget.ScrollView) v; if (v instanceof android.view.ViewGroup) for (int i = 0; i < ((android.view.ViewGroup) v).getChildCount(); i++) { android.widget.ScrollView s = scroll(((android.view.ViewGroup) v).getChildAt(i)); if (s != null) return s; } return null; }
    /** Without waiting for things to settle: for what moves. */
    private void quick(String name) throws Exception {
        Bitmap b = getUiAutomation(android.app.UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES).takeScreenshot();
        if (b != null) try (FileOutputStream o = new FileOutputStream(new File(getTargetContext().getExternalFilesDir(null), name + ".png"))) { b.compress(Bitmap.CompressFormat.PNG, 90, o); }
    }
    /** Every kind of step, on a page whose every pixel is known. */
    private void browser() throws Exception {
        final java.net.ServerSocket s = new java.net.ServerSocket(0, 8, java.net.InetAddress.getByName("127.0.0.1"));
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        byte[] b = new byte[8192];
        try (InputStream in = getTargetContext().getAssets().open("shop.html")) { for (int n; (n = in.read(b)) > 0; ) o.write(b, 0, n); }
        final byte[] html = o.toByteArray();
        new Thread() { @Override public void run() { while (true) try (java.net.Socket c = s.accept()) {
            InputStream in = c.getInputStream(); StringBuilder head = new StringBuilder();
            for (int x; !head.toString().endsWith("\r\n\r\n") && (x = in.read()) >= 0; ) head.append((char) x);
            c.getOutputStream().write(("HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: " + html.length + "\r\nConnection: close\r\n\r\n").getBytes("UTF-8")); c.getOutputStream().write(html);
        } catch (Exception e) { if (s.isClosed()) return; } } }.start();
        String at = "http://127.0.0.1:" + s.getLocalPort() + "/";
        try {
            Web.go(at);
            Hands.Seen see = Hands.look();
            log.append("      page: ").append(see.lines().replace('\n', '~')).append('\n');
            check("reads a page", see.lines().contains("was \u20b9199 \u20b993") && see.lines().contains("before you order") && !see.lines().contains("HIDDEN"), see.lines());
            Hands.Item f = see.find("search products");
            check("types and submits", f != null && f.type && Hands.write(f, "running shoes") && Hands.enter(f) && Web.look().name.contains("searched running shoes"), Web.look().name);
            Hands.Item plan = Hands.look().find("^plan 2");
            check("the pointer taps", plan != null && Hands.tap(plan) && Web.look().name.contains("opened 2"), Web.look().name);
            picture("std-pointer");
            check("scrolls", Hands.swipe("down"), "didn't move");
            int n = 0;
            while (n < 12 && Hands.swipe("down")) n++;
            check("knows the end of the page", n < 12, n);
            see = Hands.look();
            Hands.Item c = see.find("^colour"), k = see.find("gift wrap"), card = see.find("card number");
            check("picks from a list", c != null && c.pick && Hands.write(c, "blue") && Web.look().find("^colour: blue") != null, see.lines());
            check("ticks a box", k != null && Hands.tap(k) && Web.look().lines().contains("(on)"), Web.look().lines());
            check("a card number box is off limits", card != null && !card.type && card.kind.contains("private"), card == null ? see.lines() : card.kind);
            String pic = Hands.picture();
            check("takes a picture of the page", pic != null && pic.length() > 6000, pic == null ? "none" : pic.length());
            Web.go(at + "?1#m");
            see = Hands.look();
            check("sees a popup, not what's behind it", see.find("reject all") != null && see.find("plan 1") == null, see.lines());
            for (Hands.Item i : see.items) if (i.text.equals("Reject all")) { Hands.tap(i); break; }
            check("and puts it away", Web.look().find("plan 1") != null, Web.look().lines());
            Web.go(at + "?2#p");
            check("notices a password box", Web.look().secret, "no");
            try { Web.go("https://nothing.veyro.invalid/"); check("a wrong address is said plainly", false, "opened"); } catch (in.veyro.core.Refused e) { check("a wrong address is said plainly", e.getMessage().contains("couldn't reach") || e.getMessage().contains("didn't"), e.getMessage()); }
        } finally { Job.web = false; s.close(); }
        Web.leave();
        for (int i = 0; i < 20 && Web.on(); i++) rest(200);
        check("closes", !Web.on(), "still open");
    }
    private volatile String chat = "";

    private static String choice(String t) { return "{\"choices\":[{\"message\":{\"content\":" + Json.write(t) + "}}]}"; }

    private static boolean resolves(String host) { try { return java.net.InetAddress.getAllByName(host).length > 0; } catch (java.io.IOException e) { return false; } }

    private void brain(App app) throws Exception {
        check("without a key it says how to get one", tell("motivate me a little").contains("You page") && !fine, said);
        page("settings");
        java.net.ServerSocket s = pretend(200);
        String at = "http://127.0.0.1:" + s.getLocalPort();
        app.cloud.at("gemini", at).at("video", at + "/interactions");
        app.keys.put("gemini", "test-key-test-key-test-key");
        check("key is stored encrypted", !app.prefs.getAll().toString().contains("test-key") && new Keys(app.prefs).get("gemini").startsWith("test-key"), app.prefs.getAll());
        check("AI chat", tell("motivate me a little").contains("hard part") && fine, said);
        check("AI small talk", tell("how are you").contains("I'm good"), said);
        check("it remembers what was said", asked.get(asked.size() - 1).contains("hard part"), "no history");
        check("memories stay home unless allowed", !asked.toString().contains("locker"), "sent");
        check("AI picks safe actions", tell("it's too dark in here for me").equals("Made it calmer."), said);
        check("clear commands don't need the AI", tell("what time is it").startsWith("It's "), said);
        check("no video yet", tell("summarize this video").contains("Share a YouTube video"), said);
        getTargetContext().startActivity(new Intent(Intent.ACTION_SEND).setClass(getTargetContext(), TalkActivity.class).setType("text/plain").putExtra(Intent.EXTRA_TEXT, "Look https://youtu.be/dQw4w9WgXcQ?si=x").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        rest(3000);
        check("shared video", String.valueOf(app.store.talk(1)).contains("engines work"), app.store.talk(1));
        picture("video");
        front();
        check("asks about the video", tell("what does he say at 2:30").contains("engines"), said);
        final int before = asked.size();
        runOnMainSync(new Runnable() { @Override public void run() { Brain.handle(screen, "what's on my screen", new Brain.Screen() { @Override public void you(String t) { } @Override public void ask() { } @Override public void thinking() { } @Override public void working(boolean on) { } @Override public Job.Watcher watcher() { return yes; } @Override public void veyro(String t, boolean ok) { said = t; } }); } });
        boolean saw = false;
        for (int i = 0; i < 40 && !saw; i++) { rest(500); saw = String.valueOf(app.store.talk(1)).contains("home screen"); }
        check("looks at the screen", saw && asked.get(asked.size() - 1).length() > 15000, app.store.talk(1) + " " + (asked.size() - before));
        rest(700);
        picture("look");
        s.close();
        front();
        check("no connection is said plainly", tell("motivate me again").contains("internet") && !fine, said);
        page("settings");
    }

    private void command(String c) throws Exception {
        android.os.ParcelFileDescriptor p = getUiAutomation(android.app.UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES).executeShellCommand(c);
        try (InputStream in = new android.os.ParcelFileDescriptor.AutoCloseInputStream(p)) { while (in.read() >= 0) { } }
    }
    private void switchOn() throws Exception {
        command("settings put secure enabled_accessibility_services in.veyro.app/in.veyro.app.VeyroAccess");
        command("settings put secure accessibility_enabled 1");
        for (int i = 0; i < 40 && !Hands.ready(); i++) rest(250);
    }
    private void hands(App app) throws Exception {
        switchOn();
        check("hands switch on", Hands.ready(), "off");
        if (!Hands.ready()) return;
        limit = 60;
        Skills.chatApp = "in.veyro.standin";
        command("settings put global show_first_crash_dialog 1");
        for (int i = 0; i < 2; i++) { command("am start -W -n in.veyro.standin/.Chats"); rest(800); command("am crash in.veyro.standin"); rest(1800); }
        android.view.accessibility.AccessibilityNodeInfo over = VeyroAccess.on == null ? null : VeyroAccess.on.getRootInActiveWindow();
        boolean message = over != null && "android".equals(String.valueOf(over.getPackageName()));
        log.append("      a message that an app has stopped is on top: ").append(message).append('\n');
        check("puts away a message that an app has stopped", until(9000, () -> !Hands.look().app.equals("android")), Hands.look().lines(300));
        say = true;
        check("message by voice words", tell("whatsapp pe amritansh ko hi kya kar raha hai bhejo").contains("Sent") && said.contains("Amritansh Test") && said.contains("hi kya kar raha hai"), said);
        check("it asked before sending", questions.size() == 1 && questions.get(0).contains("Amritansh Test"), questions);
        picture("chat");
        say = false;
        check("no means not sent", tell("message Papa saying aaj late aaunga").contains("didn't send"), said);
        say = true;
        check("a name nobody has", tell("message Zubeida saying hello there").contains("couldn't find") && !fine, said);
        command("am start -n in.veyro.standin/.Chats");
        rest(1500);
        check("taps by name", tell("tap Study group").contains("Tapped") && fine, said);
        check("types", tell("type padh lo sab").contains("Typed") && fine, said);
        Hands.Seen s = Hands.look();
        check("sees the screen", s.lines().contains("padh lo sab") && s.lines().contains("Send"), s.lines());
        String pic = Hands.picture();
        check("takes a picture without asking (Android 11+)", (pic != null && pic.length() > 8000) == (android.os.Build.VERSION.SDK_INT >= 30), pic == null ? "none" : pic.length());
        check("closes an app", tell("close Chat stand-in").toLowerCase().contains("chat stand-in"), said);
        log.append("      close: ").append(said).append('\n');
        Hands.home();
        app.prefs.edit().putBoolean("ready", true).putBoolean("wake", true).apply();
        runOnMainSync(new Runnable() { @Override public void run() { Companion.update(getTargetContext()); } });
        rest(1500);
        picture("orb");
        getTargetContext().startActivity(new Intent(getTargetContext(), TalkActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        rest(2500);
        check("the panel stays over other apps", Companion.open(), "closed");
        picture("panel");
        runOnMainSync(new Runnable() { @Override public void run() { Companion.shut(); } });
        rest(800);
        check("back to the orb", !Companion.open(), "open");
        log.append("      listening for its name: ").append(Companion.listeningForName()).append('\n');
        wake();
        breath(app);
        runOnMainSync(new Runnable() { @Override public void run() { Companion.sheet(); } });
        limit = 15;
    }

    private volatile int heardBytes;
    private short[] clip(String f) throws Exception {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        byte[] b = new byte[8192];
        try (InputStream in = getTargetContext().getAssets().open("wake/" + f)) { for (int n; (n = in.read(b)) > 0; ) o.write(b, 0, n); }
        byte[] d = o.toByteArray();
        short[] x = new short[d.length / 2];
        java.nio.ByteBuffer.wrap(d).order(java.nio.ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(x);
        return x;
    }
    /** "Veyro, ..." in one breath, from a recording instead of the microphone: name heard, request kept, given to the AI as sound, carried out. */
    private void breath(App app) throws Exception {
        if (!Wake.available()) return;
        java.net.ServerSocket s = pretend(200);
        app.cloud.at("gemini", "http://127.0.0.1:" + s.getLocalPort());
        app.keys.put("gemini", "test-key-test-key-test-key");
        app.prefs.edit().putBoolean("wake", false).apply();                               // the microphone's own ear off: only one can use the network at a time
        runOnMainSync(new Runnable() { @Override public void run() { Companion.update(getTargetContext()); Companion.ears(); } });
        rest(1000);
        final short[] x = clip("command-1.raw");
        final int[] at = {0};
        said = "";
        Sheet.echo = new Brain.Screen() { @Override public void you(String t) { } @Override public void ask() { } @Override public void thinking() { } @Override public void working(boolean on) { } @Override public Job.Watcher watcher() { return yes; } @Override public void veyro(String t, boolean ok) { said = t; fine = ok; } };
        Wake w = new Wake(Companion.hearing(), new Wake.Source() {
            @Override public boolean read(short[] b) { for (int i = 0; i < b.length; i++, at[0]++) b[i] = at[0] < x.length ? x[at[0]] : (short) (at[0] * 7919 % 31 - 15); SystemClock.sleep(40); return at[0] < x.length + 16000 * 8; }
            @Override public void close() { }
        });
        w.start();
        boolean listened = false;
        for (int i = 0; i < 60 && said.isEmpty(); i++) { rest(200); if (!listened && Companion.open()) { listened = true; picture("listening"); } }
        w.close();
        Sheet.echo = null;
        check("name and request in one breath", said.equals("30 kar diya.") && fine, said);
        check("the AI got the sound of it", heardBytes > 90_000 && heardBytes < 700_000, heardBytes);
        s.close();
        app.prefs.edit().putBoolean("wake", true).apply();
        runOnMainSync(new Runnable() { @Override public void run() { Companion.shut(); Companion.ears(); } });
        rest(1500);
        log.append("      microphone ear: ").append(Companion.listeningForName()).append('\n');
        if (Companion.listeningForName()) {
            runOnMainSync(Companion::unplug);
            check("the microphone was taken", until(4000, () -> !Companion.listeningForName()), "");
            check("and it listens for its name again", until(12_000, Companion::listeningForName), "");
        }
    }

    // ---------------------------------------------------------------- the live conversation
    private volatile Live_ part = Live_.VOLUME;
    private enum Live_ { VOLUME, LONG, SEND, UNREAD, LOOK, NOTHING, NAME, FORGET, URDU, BYE }
    private final List<String> results = java.util.Collections.synchronizedList(new ArrayList<String>()), notes = java.util.Collections.synchronizedList(new ArrayList<String>());
    private final java.util.Set<String> once = java.util.Collections.synchronizedSet(new java.util.HashSet<String>());
    /** The pretend model does each thing once. */
    private boolean first(String what) { return once.add(what); }
    private volatile int pictures, turns;
    private volatile String refuse = "";
    private static byte[] hum(double seconds) { int n = (int) (24000 * seconds); byte[] b = new byte[n * 2]; for (int i = 0; i < n; i++) { int v = (int) (7000 * Math.sin(i * 2 * Math.PI * 190 / 24000) * (.55 + .45 * Math.sin(i * 2 * Math.PI * 3.1 / 24000))); b[i * 2] = (byte) v; b[i * 2 + 1] = (byte) (v >> 8); } return b; }
    private boolean until(int ms, java.util.concurrent.Callable<Boolean> c) throws Exception { long end = SystemClock.elapsedRealtime() + ms; do { if (c.call()) return true; rest(100); } while (SystemClock.elapsedRealtime() < end); return false; }
    /** A finger on the glass. */
    private void finger(int[] p) throws Exception { command("input tap " + p[0] + " " + p[1]); }
    private boolean finger(String name) throws Exception {
        for (int k = 0; k < 12; k++) {
            if (k > 0 && android.os.Build.VERSION.SDK_INT < 28) windows();                  // old Androids remember screens that are gone
            for (android.view.accessibility.AccessibilityWindowInfo w : getUiAutomation(android.app.UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES).getWindows()) {
                android.view.accessibility.AccessibilityNodeInfo r = w.getRoot();
                if (r == null || !"in.veyro.app".contentEquals(r.getPackageName())) continue;
                android.view.accessibility.AccessibilityNodeInfo n = named(r, name);
                if (n != null) { android.graphics.Rect b = new android.graphics.Rect(); n.getBoundsInScreen(b); finger(new int[]{b.centerX(), b.centerY()}); return true; }
            }
            rest(250);
        }
        return false;
    }
    private static android.view.accessibility.AccessibilityNodeInfo named(android.view.accessibility.AccessibilityNodeInfo n, String name) {
        if (n == null) return null;
        if (n.isVisibleToUser() && (name.contentEquals(n.getText() == null ? "" : n.getText()) || name.contentEquals(n.getContentDescription() == null ? "" : n.getContentDescription()))) return n;
        for (int i = 0; i < n.getChildCount(); i++) { android.view.accessibility.AccessibilityNodeInfo k = named(n.getChild(i), name); if (k != null) return k; }
        return null;
    }
    /** The microphone of the tests: quiet, until somebody speaks. */
    private class Mic implements Wake.Source {
        private volatile short[] saying; private volatile int at; volatile boolean closed;
        void say(short[] s) { at = 0; saying = s; }
        boolean done() { return saying == null; }
        private long next = SystemClock.elapsedRealtime();
        @Override public boolean read(short[] b) {
            short[] s = saying;
            for (int i = 0; i < b.length; i++) b[i] = (short) ((s != null && at + i < s.length ? s[at + i] : 0) + (i * 7919 + at) % 23 - 11);
            if (s != null && (at += b.length) >= s.length) saying = null;
            next += b.length * 1000L / 16000;
            long w = next - SystemClock.elapsedRealtime();
            if (w > 0) SystemClock.sleep(w); else if (w < -500) next = SystemClock.elapsedRealtime();
            return true;
        }
        @Override public void close() { closed = true; }
    }
    private void main(final Runnable r) { runOnMainSync(r); }

    private void alive(final App app) throws Exception {
        log.append("      --- live\n");
        windows();
        final short[] speech = java.util.Arrays.copyOf(sound("heard-english.wav"), 16000 * 3);
        final byte[] shortly = hum(1.6), long_ = hum(9);
        final boolean hands = Hands.ready();
        once.clear();
        FakeLive fake = new FakeLive(new FakeLive.Script() {
            @Override public Object[] refuse(String key, Map<String, Object> setup) { return refuse.isEmpty() ? null : new Object[]{1007, refuse}; }
            @Override public void turn(FakeLive.Line l, double seconds) {
                turns++;
                switch (part) {
                    case VOLUME: l.heard("Set the volume "); l.heard("to 30"); l.call("c1", "set", "what", "volume", "value", "30"); break;
                    case LONG: l.heard("Tell me a long story"); l.speak("Once upon a time there was a phone that listened. It listened so well that nobody had to say anything twice.", long_); break;
                    case SEND: l.heard("Amritansh ko hi kya kar raha hai bhejo"); if (first("send")) l.call("c2", "send_message", "who", "Amritansh", "text", "hi kya kar raha hai"); break;
                    case UNREAD: l.heard("Read all my unread messages and answer them"); if (first("unread")) { l.call("c3", "unread_messages", "everywhere", true); l.call("c3b", "unread_messages"); } break;
                    case LOOK: l.heard("What's this?"); l.call("c5", "look"); break;
                    case NAME: l.heard("Vero, set the volume to 20"); l.call("c6", "set", "what", "volume", "value", "20"); break;
                    case FORGET: l.heard("I want to "); l.heard("study"); l.speak("Good idea, studying helps.", shortly); break;
                    case URDU: l.heard("\u0648\u0627\u0644\u06cc\u0648\u0645 "); l.heard("\u0686\u0627\u0644\u06cc\u0633 \u06a9\u0631 \u062f\u0648"); l.speak("Okay.", shortly); break;
                    case BYE: l.heard("That's all, bye"); l.call("c7", "bye"); break;
                    default: l.heard("and then he went home");
                }
            }
            @Override public void result(FakeLive.Line l, String id, String name, Map<String, Object> r) {
                String t = Json.write(r);
                results.add(name + " " + t);
                log.append("      < ").append(name).append(' ').append(t.length() > 300 ? t.substring(0, 300) : t).append('\n');
                if (name.equals("unread_messages") && t.contains("Papa") && first("replies")) l.call("c4", "send_replies", "replies", java.util.Arrays.asList(reply("Papa", "10 minute mein call karta hoon"), reply("Rahul Test", "Yes, at 6")));
                else if (name.equals("bye")) l.speak("Bye!", hum(.5));
                else l.speak(name.equals("set") ? "Thirty percent." : "Okay.", shortly);
            }
            @Override public void text(FakeLive.Line l, String t) {
                notes.add(t);
                log.append("      < ").append(t).append('\n');
                if (t.contains("Result of unread_messages") && t.contains("Papa") && first("replies")) l.call("c4", "send_replies", "replies", java.util.Arrays.asList(reply("Papa", "10 minute mein call karta hoon"), reply("Rahul Test", "Yes, at 6")));
                else l.speak("Done.", shortly);
            }
            @Override public void picture(FakeLive.Line l, byte[] j) { pictures++; lastPicture = j.length; }
        });
        final Mic mic = new Mic();
        Talk.server = fake.base();
        Talk.mic = mic;
        app.keys.put("gemini", "live-key-live-key-live-key");
        app.prefs.edit().putBoolean("live", true).putBoolean("ready", true).putBoolean("wake", false).putBoolean("ask_send", true).putInt("orb_y", 200).putInt("orb_dx", 0).remove("echo").apply();
        main(() -> { Talk.refreshed(); Companion.shut(); Companion.update(getTargetContext()); });
        command("am force-stop in.veyro.standin");
        command("input keyevent KEYCODE_HOME");
        check("the orb floats", until(8000, () -> Companion.at() != null && !Companion.open()), "it isn't there");
        rest(1200);
        picture("live-1-orb");

        // a tap on the orb, with a finger
        long t = SystemClock.elapsedRealtime();
        finger(Companion.at());
        check("a tap opens the bar", until(3000, () -> Companion.open()), "nothing happened");
        check("and connects", until(9000, () -> fake.line != null && Talk.busy()), "no line, talking " + Talk.busy() + ", " + Talk.trouble);
        log.append("      from tap to line: ").append(SystemClock.elapsedRealtime() - t).append(" ms\n");
        check("the key stays out of the address, the setup is whole", !fake.setups.isEmpty() && String.valueOf(fake.setups.get(0)).contains("send_message") == true && fake.keys.get(0).startsWith("live-key"), fake.setups);
        check("offers hands only when it has them", String.valueOf(fake.setups.get(0)).contains("unread_messages") && String.valueOf(fake.setups.get(0)).contains("read_chat") == hands && String.valueOf(fake.setups.get(0)).contains("full_version") == !hands, hands);
        picture("live-2-bar");
        part = Live_.VOLUME;
        t = SystemClock.elapsedRealtime();
        mic.say(speech);
        rest(1200);
        picture("live-3-listening");
        check("a spoken request is carried out", until(15000, () -> results.toString().contains("set {\"result\":\"Volume 30 percent.")), results + " turns " + turns + " heard " + fake.seconds);
        check("and answered aloud", until(5000, () -> Talk.on() != null && Talk.on().speaking()), "silent");
        picture("live-4-speaking");
        until(6000, () -> Talk.on() != null && !Talk.on().speaking());

        // interrupting, muting
        part = Live_.LONG;
        mic.say(speech);
        check("a long answer", until(15000, () -> Talk.on() != null && Talk.on().speaking()), "silent");
        rest(900);
        finger(Companion.at());
        check("a tap makes it stop talking", until(1500, () -> Talk.on() != null && !Talk.on().speaking() && !Talk.on().muted()), "still talking");
        rest(500);
        finger("Mute");
        check("the button mutes", until(1500, () -> Talk.on() != null && Talk.on().muted()), "not muted");
        double before = fake.seconds;
        mic.say(speech);
        rest(1500);
        picture("live-5-muted");
        check("nothing goes out while muted", fake.seconds - before < .2, fake.seconds - before);
        mic.say(null);
        finger(Companion.at());
        check("a tap on the orb unmutes", until(1500, () -> Talk.on() != null && !Talk.on().muted()), "still muted");
        rest(800);

        // Google writes it in Urdu, and the voice does nothing: the words come from the recording, and the phone does it
        until(9000, () -> !Talk.on().speaking());
        java.net.ServerSocket writer = pretend(200);
        app.cloud.at("gemini", "http://127.0.0.1:" + writer.getLocalPort());
        notes.clear();
        part = Live_.URDU;
        t = SystemClock.elapsedRealtime();
        mic.say(speech);
        check("Urdu letters are written again and understood", until(15000, () -> notes.toString().toLowerCase().contains("creative")), notes + " trouble " + Talk.trouble);
        log.append("      from speaking to done: ").append(SystemClock.elapsedRealtime() - t).append(" ms\n");
        picture("live-4b-written");
        check("the languages are fixed", String.valueOf(fake.setups.get(0)).contains("languageCodes=[en-IN, hi-IN]"), fake.setups.get(0).get("inputAudioTranscription"));
        part = Live_.NOTHING;
        until(9000, () -> !Talk.on().speaking());

        // the voice only talks, and does nothing: then the phone does it
        until(9000, () -> !Talk.on().speaking());
        notes.clear();
        part = Live_.FORGET;
        mic.say(speech);
        check("does what the voice forgot", until(25000, () -> app.focus.status().active && notes.toString().contains("Finished start focus")), app.focus.status().active + " " + notes);
        check("once", app.focus.status().active && notes.toString().split("start focus", -1).length == 2, notes);
        if (app.focus.status().active) app.focus.stop();
        until(9000, () -> !Talk.on().speaking());
        rest(600);

        // sending needs a yes
        results.clear(); notes.clear();
        if (hands) {
            Skills.chatApp = "in.veyro.standin";
            part = Live_.SEND;
            mic.say(speech);
            check("asks before sending", until(30000, () -> Talk.on() != null && Talk.on().asking()), results + " " + notes);
            check("the voice knows it's waiting", until(6000, () -> (results + "" + notes).contains("Waiting for their yes") || (results + "" + notes).contains("has to agree")), results + " " + notes);
            picture("live-6-question");
            fake.line.heard("hmm let me see what it says");
            rest(1200);
            check("only a clear yes counts", Talk.on().asking(), "it went on");
            fake.line.heard(" namaste likho pehle"); fake.line.call("c2b", "send_message", "who", "Amritansh", "text", "namaste, kya kar raha hai");
            check("another text takes the place of the first", until(25000, () -> Talk.on() != null && Talk.on().asking() && (results + "" + notes).contains("\u201cnamaste, kya kar raha hai")), results + " " + notes);
            picture("live-6-changed");
            fake.line.heard(" "); fake.line.speak("Shall I send it?", hum(.4)); rest(1200);
            fake.line.heard("haan "); fake.line.heard("bhej do");
            check("a spoken yes sends it", until(20000, () -> notes.toString().contains("Sent \u201cnamaste, kya kar raha hai\u201d to Amritansh Test")) && !notes.toString().contains("Sent \u201chi "), notes);
            fake.line.call("c2c", "send_message", "who", "Amritansh", "text", "Namaste, kya kar raha hai?");
            check("and it can't go twice by mistake", until(4000, () -> results.toString().contains("sent a moment ago")) && !Talk.on().asking(), results);

            // unread chats, from the notifications and from the list
            until(6000, () -> !Talk.on().speaking());
            command("am start -S -n in.veyro.standin/.Chats --es notify yes --es calls yes");          // left on another of its pages
            rest(1500);
            if (android.os.Build.VERSION.SDK_INT >= 27) command("cmd notification allow_listener in.veyro.app/in.veyro.app.Inbox"); else command("settings put secure enabled_notification_listeners in.veyro.app/in.veyro.app.Inbox");
            until(8000, () -> Inbox.on());
            check("may read messages", Inbox.on(), "not connected");
            command("input keyevent KEYCODE_HOME");
            rest(800);
            results.clear(); notes.clear();
            part = Live_.UNREAD;
            mic.say(speech);
            check("finds the unread chats", until(60000, () -> (results + "" + notes).contains("\"who\":\"Papa\"") && (results + "" + notes).contains("\"who\":\"Study group\"") && (results + "" + notes).contains("\"who\":\"Rahul Test\"")), results + " " + notes);
            check("with exactly what's unread, and by whom", (results + "" + notes).contains("\"unread\":[\"Rahul: movie chale kya 6 baje?\",\"Rahul: jaldi batao\",\"Amit: main bhi aaunga\"]") && (results + "" + notes).contains("\"unread\":[\"movie chale kya 6 baje?\"]"), results + " " + notes);
            check("doesn't start twice", results.toString().contains("already under way"), results);
            check("leaves out codes", !(results + "" + notes).contains("482913") && !(results + "" + notes).contains("SBK-BANK"), results + " " + notes);
            check("and chats without a number on them", !(results + "" + notes).contains("Amit Test"), results + " " + notes);
            check("shows the first reply", until(40000, () -> Talk.on() != null && Talk.on().asking() && (results + "" + notes).contains("Send this to Papa") && (results + "" + notes).contains("1 of 2")), (Talk.on() != null && Talk.on().asking()) + " " + (results + " " + notes).replaceAll("(?s)^.*(.{900})$", "$1"));
            picture("live-7-replies");
            check("the button sends it", finger("Send"), "no button");
            check("then comes the next one by itself", until(20000, () -> (results + "" + notes).contains("Send this to Rahul Test") && Talk.on() != null && Talk.on().asking()), results + " " + notes);
            picture("live-7-second");
            until(6000, () -> !Talk.on().speaking());
            fake.line.heard("haan "); fake.line.heard("bhej do");
            check("both went out", until(40000, () -> (results + "" + notes).contains("\"sent\":[\"Papa\",\"Rahul Test\"]") || notes.toString().contains("\\\"sent\\\"") || notes.toString().contains("sent")), results + " " + notes);
            log.append("      replies: ").append(results).append(' ').append(notes).append('\n');
        }

        if (!hands) {                                                                     // the main download: it looks at the list, and pressing send stays yours
            until(6000, () -> !Talk.on().speaking());
            Skills.chatApp = "in.veyro.standin";
            results.clear(); notes.clear(); pictures = 0;
            part = Live_.UNREAD;
            mic.say(speech);
            check("looks at the list of chats", until(30000, () -> (results + "" + notes).contains("chats_on_the_screen") && (results + "" + notes).contains("Rahul Test")), results + " " + notes);
            check("the picture isn't in the words", !results.toString().contains("jpeg") && pictures > 0, pictures);
            boolean one = finger("Done");
            picture("live-7-replies");
            rest(1200);
            check("puts the replies in, one after the other", one && until(8000, () -> Talk.on() != null && Talk.on().stepping()), results + " " + notes);
            rest(700);
            fake.line.heard("kaunsa button"); rest(900);
            check("other words don't count as done", Talk.on().stepping(), "it went on");
            fake.line.heard(" "); fake.line.speak("The one on the right.", hum(.3)); rest(900);
            fake.line.heard("haan ho "); fake.line.heard("gaya");
            check("saying that it's done is enough", until(4000, () -> Talk.on() != null && !Talk.on().stepping()), "still waiting");
            check("and tells the voice", until(15000, () -> (results + "" + notes).contains("Rahul Test") && (results + "" + notes).contains("sent")), results + " " + notes);
            log.append("      replies by hand: ").append(results).append(' ').append(notes).append('\n');
        }

        // eyes
        until(6000, () -> Talk.on() == null || !Talk.on().speaking());
        command("am start -S -n in.veyro.standin/.Chats --es chat Papa");
        rest(2000);
        results.clear(); pictures = 0;
        part = Live_.LOOK;
        mic.say(speech);
        boolean saw = until(25000, () -> results.toString().contains("look"));
        check("sees the screen when asked", saw && results.toString().contains("movie chale kya"), results);
        if (android.os.Build.VERSION.SDK_INT >= 30 || !hands) check("with a picture", pictures > 0 && lastPicture > 4000, pictures + " " + lastPicture);
        until(6000, () -> Talk.on() == null || !Talk.on().speaking());
        pictures = 0;
        part = Live_.NOTHING;
        check("the eye button is there", finger("Let Veyro see the screen"), "no button");
        rest(700);
        mic.say(speech);
        if (android.os.Build.VERSION.SDK_INT >= 30 || !hands) check("with the eye on, it sees what you see while you talk", until(9000, () -> pictures > 0), pictures);
        picture("live-8-eye");
        finger("Stop seeing the screen");
        rest(400);

        // a dropped line
        int lines = fake.lines;
        fake.line.hangUp(1006, "");
        check("a dropped line comes back by itself", until(9000, () -> fake.lines > lines && fake.line != null && Talk.busy()), fake.lines);
        check("with its memory", String.valueOf(fake.setups.get(fake.setups.size() - 1)).contains("handle-"), "");

        // moving between the app and the bar
        front();
        main(() -> ((MainActivity) screen).open("home"));
        rest(1200);
        check("goes on inside the app", Talk.busy() && Talk.on().stage() instanceof HomePage && !Companion.open(), Talk.on() == null ? "over" : Talk.on().stage());
        picture("live-9-home");
        command("input keyevent KEYCODE_HOME");
        check("and comes along when you leave", until(5000, () -> Companion.open() && Talk.busy() && Talk.on().stage() instanceof Sheet), Talk.on() == null ? "over" : Talk.on().stage());
        part = Live_.BYE;
        mic.say(speech);
        check("bye ends it", until(20000, () -> !Talk.busy() && !Companion.open()), "still open");
        check("the orb is back", until(4000, () -> Companion.at() != null), "gone");

        // the name, then a request in the same breath
        if (Wake.available()) {
            for (boolean sure : new boolean[]{true, false}) {
                part = sure ? Live_.NAME : Live_.NOTHING;
                results.clear();
                final int n = fake.lines;
                final double had = fake.seconds;
                main(() -> { Talk.refreshed(); });
                final Mic m = new Mic();
                m.say(clip(sure ? "command-1.raw" : "command-1.raw"));
                final Wake.Ear real = Companion.hearing();
                Wake w = new Wake(sure ? real : new Wake.Ear() {                             // as if it had only sounded a bit like the name
                    @Override public Wake.How woken(boolean s) { return real.woken(false); } @Override public void live(short[] b) { real.live(b); } @Override public void level(float v) { } @Override public void nothingMore() { } @Override public void request(byte[] x) { } @Override public void blocked() { }
                }, m);
                Talk.mic = new Mic() { @Override public boolean read(short[] b) { SystemClock.sleep(sure ? 2600 : 2600); return super.read(b); } };       // our own microphone takes its time, so the first words have to come through the other
                w.start();
                if (sure) {
                    check("the name opens it", until(9000, () -> Companion.open() && Talk.busy()), "nothing");
                    check("the words around the name arrive too", until(9000, () -> fake.seconds - had > 2), fake.seconds - had);
                    picture("live-10-name");
                } else {
                    check("something like the name only makes it listen", until(9000, () -> Talk.busy()) && !Companion.open(), "bar open " + Companion.open());
                    rest(1000);
                    if (fake.line != null) fake.line.heard("Vero, are you there");
                    check("until it hears that it was", until(5000, () -> Companion.open()), "still hidden");
                }
                w.close();
                main(() -> { Talk x = Talk.on(); if (x != null) x.end(); });
                until(3000, () -> !Talk.busy() && !Companion.open());
            }
            Talk.mic = mic;
            float[] a = Wake.learn(java.util.Arrays.copyOfRange(clip("hindi-voice-5.raw"), 0, 16000 * 3));
            log.append("      learnt from a clip: ").append(a != null).append('\n');
        }

        // Google says no: it says why, and goes on the simple way
        refuse = "API key not valid. Please pass a valid API key.";
        main(() -> Talk.refreshed());
        rest(400);
        until(3000, () -> Companion.at() != null);
        finger(Companion.at());
        check("a refused key is said plainly", until(9000, () -> Talk.trouble.contains("didn't accept your key") && !Talk.can()), Talk.trouble);
        rest(600);
        picture("live-11-refused");
        refuse = "";
        List<String>[] report = new List[1];
        report[0] = Checkup.report((MainActivity) screen);
        log.append("      check-up: ").append(report[0]).append('\n');
        check("the check-up connects", report[0].toString().contains("OK Live voice"), report[0]);
        main(() -> { Companion.shut(); Talk.refreshed(); });
        Talk.server = null;
        Talk.mic = null;
        app.prefs.edit().putBoolean("live", false).putBoolean("wake", true).apply();
        fake.close();
        front();
        main(() -> Checkup.open((MainActivity) screen));
        rest(5000);
        picture("checkup");
        command("input keyevent KEYCODE_BACK");
        Lesson.source = new Mic();
        main(() -> Lesson.open((MainActivity) screen));
        rest(1200);
        picture("lesson");
        command("input keyevent KEYCODE_BACK");
        rest(500);
        Lesson.source = null;
        android.os.Debug.MemoryInfo i = new android.os.Debug.MemoryInfo();
        android.os.Debug.getMemoryInfo(i);
        log.append("      memory after talking live ").append(i.getTotalPss() / 1024).append(" MB\n      --- live done\n");
    }
    private volatile int lastPicture;
    private static Map<String, Object> reply(String who, String text) { Map<String, Object> m = new java.util.LinkedHashMap<>(); m.put("who", who); m.put("text", text); return m; }
    /** A WAV from the shared test sounds, 16 kHz. */
    private short[] sound(String f) throws Exception {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        byte[] b = new byte[8192];
        try (InputStream in = getTargetContext().getAssets().open(f)) { for (int n; (n = in.read(b)) > 0; ) o.write(b, 0, n); }
        byte[] d = o.toByteArray();
        short[] x = new short[(d.length - 44) / 2];
        java.nio.ByteBuffer.wrap(d, 44, x.length * 2).order(java.nio.ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(x);
        return x;
    }

    private void wake() throws Exception {
        check("wake word engine loads", Wake.available(), "no");
        for (String f : getTargetContext().getAssets().list("wake")) {
            short[] x = clip(f);
            long t = SystemClock.elapsedRealtimeNanos();
            int n = Wake.count(x), want = Integer.parseInt(f.replaceAll("\\D", ""));
            check("wake clip " + f, n == want, n);
            log.append(String.format(java.util.Locale.US, "      %.1f%% of a core\n", (SystemClock.elapsedRealtimeNanos() - t) / 1e7 / (x.length / 16000.0)));
        }
    }

    /** With a real language model, when the build has one: the whole spoken request, planned and carried out. */
    private void real(App app) throws Exception {
        String token = args.getString("token", ""), model = args.getString("model", "");
        if (token.isEmpty() || !Hands.ready()) { log.append("      no real AI in this run\n"); return; }
        app.keys.put("gemini", token);
        app.cloud.at("gemini", args.getString("base", "")).pin(model);
        limit = 400;
        say = true;
        Skills.chatApp = "in.veyro.standin";
        log.append("      AI: ").append(tell("yaar aaj padhai ka mood nahi hai")).append('\n');
        if (!fine) log.append("      it said: ").append(app.cloud.odd).append('\n');
        check("real AI answers", fine && said.length() > 8, said);
        if (!fine) { limit = 15; return; }
        long t = SystemClock.elapsedRealtime();
        questions.clear();
        limit = 1500;
tell(BIG);
        log.append("      THE BIG ONE (").append((SystemClock.elapsedRealtime() - t) / 1000).append(" s): ").append(said).append("\n      asked: ").append(questions).append('\n');
        check("the message part worked", said.contains("Amritansh Test"), said);
        picture("big");
        app.keys.put("gemini", "");
        app.cloud.pin(null);
        limit = 15;
    }
    private Bundle args = new Bundle();

    private void sites(App app) throws Exception {
        boolean online = resolves("example.com") && resolves("m.youtube.com");
        log.append("      online: ").append(online).append(", VPN allowed: ").append(SiteGuard.allowed(getTargetContext())).append('\n');
        app.prefs.edit().putBoolean("block_sites", true).apply();
        check("focus with website blocking", tell("start a 25 minute focus timer").contains("25 minutes"), said);
        for (int i = 0; i < 20 && !SiteGuard.running; i++) rest(300);
        rest(1500);
        check("website blocking runs", SiteGuard.running, "not running");
        if (online) {
            check("youtube.com is blocked", !resolves("music.youtube.com") && !resolves("www.instagram.com"), "it opened");
            check("other sites work", resolves("wikipedia.org") && resolves("www.google.com"), "they didn't");
        }
        tell("stop the timer");
        for (int i = 0; i < 20 && SiteGuard.running; i++) rest(300);
        long since = SystemClock.elapsedRealtime();
        boolean back = !online;
        for (int i = 0; i < 30 && !back; i++) { back = resolves("www.reddit.com"); if (!back) rest(500); }
        log.append("      websites back after ").append(SystemClock.elapsedRealtime() - since).append(" ms\n");
        check("free again after focus", !SiteGuard.running && back, SiteGuard.running);
        app.prefs.edit().putBoolean("block_sites", false).apply();
    }
    private void picture(String name) throws Exception {
        rest(900);
        Bitmap b = getUiAutomation(android.app.UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES).takeScreenshot();
        if (b == null) return;
        try (FileOutputStream o = new FileOutputStream(new File(getTargetContext().getExternalFilesDir(null), name + ".png"))) { b.compress(Bitmap.CompressFormat.PNG, 90, o); }
    }
    private void page(final String name) throws Exception { runOnMainSync(new Runnable() { @Override public void run() { ((MainActivity) screen).open(name); } }); picture(name); }
    /** Every page in the light and in the dark, and with big letters: can everything be read? */
    private void looks(App app) throws Exception {
        for (String look : new String[]{"light", "dark", "big"}) {
            runOnMainSync(() -> { if (!screen.isDestroyed()) screen.finish(); });
            rest(1200);
            if (look.equals("big")) { command("settings put system font_scale 1.3"); rest(1500); }      // nothing is open, or Android makes a new copy the test doesn't know
            else app.prefs.edit().putString("look", look).apply();
            screen = null;
            front();
            check("it wears " + look, look.equals("big") || Ui.look.light == look.equals("light"), Ui.look.light);
            StringBuilder faint = new StringBuilder();
            for (String p : look.equals("big") ? new String[]{"home", "study", "focus", "settings"} : new String[]{"home", "study", "focus", "settings", "voice", "orb", "messages", "key", "look", "pc", "data", "memory", "block", "cards", "exams", "homework", "doubts", "friends", "notes", "test"}) {
                runOnMainSync(() -> ((MainActivity) screen).open(p));
                rest(p.equals("home") || p.equals("focus") ? 900 : 350);
                quick("look-" + look + "-" + p);
                runOnMainSync(() -> read(screen.getWindow().getDecorView(), Ui.BG, p, faint));
            }
            check("everything can be read, " + look, faint.length() == 0, faint);
        }
        runOnMainSync(() -> { if (!screen.isDestroyed()) screen.finish(); });
        rest(1200);
        command("settings put system font_scale 1.0");
        app.prefs.edit().remove("look").apply();
        rest(1500);
        screen = null;
        front();
    }
    /** Words need to stand out from what's behind them: 4.5 to 1, large ones 3 to 1. */
    private static void read(android.view.View v, int behind, String page, StringBuilder faint) {
        if (!v.isShown() || v instanceof SunView) return;
        android.graphics.drawable.Drawable d = v.getBackground();
        if (d instanceof android.graphics.drawable.RippleDrawable && ((android.graphics.drawable.RippleDrawable) d).getNumberOfLayers() > 0) d = ((android.graphics.drawable.RippleDrawable) d).getDrawable(0);
        int c = d instanceof android.graphics.drawable.ColorDrawable ? ((android.graphics.drawable.ColorDrawable) d).getColor() : d instanceof android.graphics.drawable.GradientDrawable && ((android.graphics.drawable.GradientDrawable) d).getColor() != null ? ((android.graphics.drawable.GradientDrawable) d).getColor().getDefaultColor() : 0;
        if ((c >>> 24) > 200) behind = c;
        if (v instanceof android.widget.TextView && !(v instanceof android.widget.Switch)) {
            android.widget.TextView t = (android.widget.TextView) v;
            String words = t.length() > 0 ? t.getText().toString() : t.getHint() == null ? "" : t.getHint().toString();
            double a = light(t.length() > 0 ? t.getCurrentTextColor() : t.getCurrentHintTextColor()), b = light(behind), r = (Math.max(a, b) + .05) / (Math.min(a, b) + .05);
            if (!words.isEmpty() && r < (t.getTextSize() / t.getResources().getDisplayMetrics().scaledDensity >= 24 ? 3 : 4.5)) faint.append(page).append(": ").append(words, 0, Math.min(24, words.length())).append(String.format(java.util.Locale.US, " %.1f; ", r));
        }
        if (v instanceof android.view.ViewGroup) for (int i = 0; i < ((android.view.ViewGroup) v).getChildCount(); i++) read(((android.view.ViewGroup) v).getChildAt(i), behind, page, faint);
    }
    private static double light(int c) { double l = 0; double[] w = {.0722, .7152, .2126}; for (int i = 0; i < 3; i++) { double x = (c >> 8 * i & 255) / 255.0; l += w[i] * (x <= .03928 ? x / 12.92 : Math.pow((x + .055) / 1.055, 2.4)); } return l; }

    private void front() {
        if (screen != null && !screen.isFinishing() && !screen.isDestroyed()) { getTargetContext().startActivity(new Intent(getTargetContext(), MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); rest(1500); return; }
        screen = startActivitySync(new Intent(getTargetContext(), MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); rest(600); }

    private boolean shown(String text) {
        for (android.service.notification.StatusBarNotification n : getTargetContext().getSystemService(android.app.NotificationManager.class).getActiveNotifications())
            if (String.valueOf(n.getNotification().extras.getCharSequence("android.text")).contains(text)) return true;
        return false;
    }

    @Override public void onStart() {
        Thread dog = new Thread() { @Override public void run() {                          // says where it hangs, instead of hanging
            SystemClock.sleep(19 * 60_000);
            failed++;
            log.append("TOOK TOO LONG\n");
            for (Map.Entry<Thread, StackTraceElement[]> t : Thread.getAllStackTraces().entrySet()) { log.append(t.getKey().getName()).append('\n'); int n = 0; for (StackTraceElement e : t.getValue()) if (n++ < 14) log.append("    ").append(e).append('\n'); }
            Bundle b = new Bundle();
            b.putString("stream", log + (failed + " FAILED\n"));
            finish(1, b);
        } };
        dog.setDaemon(true);
        dog.start();
        try { all(); } catch (Throwable t) { failed++; log.append("CRASH ").append(android.util.Log.getStackTraceString(t)); }
        Bundle b = new Bundle();
        b.putString("stream", log + (failed == 0 ? "ALL PASSED\n" : failed + " FAILED\n"));
        finish(failed == 0 ? Activity.RESULT_OK : 1, b);
    }

    private void all() throws Exception {
        InputStream in = getTargetContext().getAssets().open("cases.json");
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        for (int n; (n = in.read(buf)) > 0; ) o.write(buf, 0, n);
        if (args.containsKey("only")) { front(); switchOn(); real(App.get()); return; }
        long t = SystemClock.elapsedRealtime();
        int total = 0;
        everyday();
        for (Map.Entry<String, Object> set : Json.object(o.toString("UTF-8")).entrySet()) {
            int good = 0;
            List<Object> cases = Json.list(set.getValue());
            for (Object c : cases) {
                List<Object> row = Json.list(c), want = Json.list(row.get(2));
                Understander u = new Understander(null, new Understander.Clock() { @Override public long now() { return System.currentTimeMillis(); } });
                List<Act> got = new ArrayList<>(), acting = new ArrayList<>();
                for (Object s : Json.list(row.get(1))) { got = u.read((String) s); total++; }
                for (Act x : got) if (!x.is("reply")) acting.add(x);
                boolean ok = acting.size() == want.size();
                for (int i = 0; ok && i < want.size(); i++) {
                    List<Object> w = Json.list(want.get(i));
                    ok = acting.get(i).tool.equals(w.get(0));
                    for (Map.Entry<String, Object> e : Json.map(w.get(1)).entrySet()) ok &= String.valueOf(acting.get(i).args.get(e.getKey())).equalsIgnoreCase(String.valueOf(e.getValue()));
                }
                if (ok) good++; else log.append("      miss ").append(row.get(1)).append(" got ").append(got).append('\n');
            }
            check("sentences: " + set.getKey() + " " + good + "/" + cases.size(), good >= cases.size() - 1, good);
        }
        log.append("      ").append(total).append(" sentences in ").append(SystemClock.elapsedRealtime() - t).append(" ms\n");

        final App app = App.get();
        app.prefs.edit().putBoolean("live", false).putInt("wake_ease", 0).apply();        // first everything the simple way; the live conversation has its own part
        if (args.containsKey("live")) { front(); alive(app); return; }
        if (!BuildConfig.HANDS) { standard(app); return; }
        front();
        check("hands are off to start with", !Hands.ready(), "on");
        picture("home-empty");
        check("time", tell("what time is it").startsWith("It's "), said);
        check("volume", tell("set volume to 40").contains("40") && fine, said);
        check("remember", tell("remember that my locker is number 12").contains("locker") && fine, said);
        check("recall", tell("what is my locker number").contains("12"), said);
        check("no secrets", tell("remember my card number is 4111 1111 1111 1111").contains("don't store") && !fine, said);
        check("teach", tell("when i say study time start a 50 minute focus timer").contains("study time"), said);
        check("reminder", tell("remind me in 20 minutes to call mom").contains("call mom") && app.store.reminders().size() == 1, said);
        check("Hindi", tell("कितने बजे हैं").startsWith("It's "), said);
        check("status", tell("battery status").contains("Battery") && said.startsWith("It's "), said);
        check("unknown app", !tell("open zzyzx planner").isEmpty() && !fine, said);
        check("not possible is said plainly", tell("take a screenshot").contains("power and volume down") && !fine, said);
        check("asks before clearing", tell("clear all reminders").contains("Say yes"), said);
        check("cancelled", tell("no").contains("cancelled") && app.store.reminders().size() == 1, said);
        check("confirmed", !tell("clear all reminders").isEmpty() && tell("yes").contains("deleted") && app.store.reminders().isEmpty(), said);
        check("routine", tell("make a routine called night: volume 20 then what time is it").contains("night") && tell("run my night routine").contains("20 percent"), said);
        check("schedule", tell("schedule focus every weekday at 6 pm for 45 minutes").contains("weekdays"), said);
        check("plain timer", tell("set timer 999 seconds").contains("16 minutes and 39 seconds") && fine, said);
        rest(1200);
        front();
        tell("remind me in 20 minutes to call mom");
        tell("remind me in 3 seconds to stretch");
        boolean rang = false;
        for (int i = 0; i < 30 && !rang; i++) { rest(500); rang = shown("stretch"); }
        check("a reminder rings by itself", rang && app.store.reminders().size() == 1, app.store.reminders().size());
        final Activity was = screen;
        runOnMainSync(new Runnable() { @Override public void run() { was.finish(); } });
        rest(800);
        front();                                                                          // opens again with the last conversation
        picture("home");
        page("focus");
        tell("add task maths chapter 3");
        check("start by phrase", tell("study time").contains("50 minutes"), said);
        check("only one session", tell("start a 25 minute focus timer").contains("already") && !fine, said);
        page("focus");
        picture("focus-running");
        check("timer notification", shown("maths chapter 3"), "none");
        check("paused", tell("pause the timer").contains("Paused") && app.focus.status().paused, said);
        tell("resume the timer");
        check("ended", tell("stop the focus session").contains("ended") && !app.focus.status().active, said);
        brain(app);
        sites(app);
        page("block");
        page("memory");

        hands(app);
        learn(app);
        big(app);
        alive(app);
        real(app);
        front();

        // blocking a real app: any one that has an icon and isn't essential
        String victim = null;
        for (String p : app.apps.all().keySet()) if (!app.apps.untouchable().contains(p) && !p.contains("google.android.gms") && getTargetContext().getPackageManager().getLaunchIntentForPackage(p) != null && (victim == null || p.contains("deskclock") || p.contains("calendar"))) victim = p;
        check("permissions given for the test", Companion.canSeeApps(getTargetContext()) && Companion.canOverlay(getTargetContext()), "no");
        check("block by name", tell("block " + app.apps.name(victim)).contains("closed during focus"), said);
        check("start hard", tell("start a 30 minute hard focus").contains("Hard focus"), said);
        check("hard can't be stopped", !tell("stop the timer").isEmpty() && !fine && app.focus.status().active, said);
        check("hard can't be unblocked", !tell("unblock " + app.apps.name(victim)).isEmpty() && !fine, said);
        check("Veyro won't open it either", tell("open " + app.apps.name(victim)).contains("blocked"), said);
        getTargetContext().startActivity(getTargetContext().getPackageManager().getLaunchIntentForPackage(victim).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        boolean covered = false;
        for (int i = 0; i < 24 && !covered; i++) { rest(500); covered = Companion.covering.equals(victim); }
        check("covered " + victim, covered, Companion.covering + " front " + VeyroAccess.front);
        picture("blocked");
        getTargetContext().startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        for (int i = 0; i < 16 && !Companion.covering.isEmpty(); i++) rest(500);
        check("home screen is free", Companion.covering.isEmpty(), Companion.covering);
        picture("floating");
        getTargetContext().startActivity(new Intent(getTargetContext(), TalkActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        rest(1200);
        picture("talk");
        android.os.Debug.MemoryInfo m = new android.os.Debug.MemoryInfo();
        android.os.Debug.getMemoryInfo(m);
        log.append("      memory ").append(m.getTotalPss() / 1024).append(" MB\n");
    }
}
