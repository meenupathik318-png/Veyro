import in.veyro.core.*;
import java.util.*;

/** Shows how a language model reads long, messy, spoken requests with Veyro's own instructions. java PlanTest http://host/v1 model */
public class PlanTest {
    static final String[] SAID = {
        "hey bot, Vero. So what you do is you open WhatsApp and search for AMRITANSH, and there you type hi क्या कर रहा है मैसेज, एंड फिर उसके बाद यूट्यूब खोल के एक दो रीलें स्क्रॉल करके उससे हटा दो. उसके बाद ओपन करो गूगल, उसमें सर्च करो ट्वीटफ्लिक्स. उसके बाद वहाँ पे देखो कि सबसे बेस्ट और अफोर्डेबल प्रोडक्ट कौन सा है. इसके लिए उसको एक वर्चुअल माउस चाहिए होगा शायद",
        "papa ko whatsapp pe bol do ki main 8 baje tak aaunga aur phir youtube pe arijit ke gaane laga do",
        "mummy ka message aaya hai uska reply kar de ki khana kha liya maine",
        "instagram kholo aur meri last photo pe kitne likes hain batao",
        "what's the capital of australia and why isn't it sydney",
    };
    public static void main(String[] a) {
        Cloud c = new Cloud(new Cloud.Keys() { @Override public String key(String p) { return p.equals("gemini") ? "none" : ""; } }).at("gemini", a[0]).pin(a[1]);
        if (a.length > 2) {                                                               // recordings instead of words: java PlanTest host model file.wav ...
            for (int i = 2; i < a.length; i++) {
                long t = System.currentTimeMillis();
                try { Persona.Reply r = new Persona(c).hear(Base64.getEncoder().encodeToString(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(a[i]))), "Friday 25 December 2026, 4:02 PM\nYour hands and eyes are on: you can work inside other apps."); System.out.println("RECORDING " + a[i] + "\n  heard: " + r.heard + (r.onlyName ? " (only the name)" : "") + "\n  -> " + r.acts + "\n  say: " + r.say); }
                catch (Exception e) { System.out.println("RECORDING " + a[i] + "\n  !! " + e + " " + c.odd); }
                System.out.println("  " + (System.currentTimeMillis() - t) / 1000 + " s");
            }
            return;
        }
        final String OFF = "Friday 25 December 2026, 4:02 PM\nYou can't tap inside other apps. do_on_phone and watch_shorts work on websites in your own browser, so use do_on_phone for anything a website can do. send_text opens the chat with the message typed, and the user presses send. reply_chat reads the chat that's open on the screen.\nTheir own online shop is Treatflix, at treatflix.in. Speech recognition may write it as Tweetflix.";
        try { new Persona(c).think("hi", OFF); } catch (RuntimeException e) { System.out.println("not awake yet: " + e.getMessage()); }                                                 // the first answer is slow while the model wakes up
        for (String s : SAID) {
            long t = System.currentTimeMillis();
            try { Persona.Reply r = new Persona(c).think(s, OFF); System.out.println("SAID " + s + "\n  -> " + r.acts + "\n  say: " + r.say); }
            catch (RuntimeException e) { System.out.println("SAID " + s + "\n  !! " + e + " " + c.odd); }
            System.out.println("  " + (System.currentTimeMillis() - t) / 1000 + " s");
        }
        shop(c);
    }
    /** The model works a browser by itself: search, find the shop, compare its prices, answer. The screens are what Veyro's browser really read there. */
    static void shop(Cloud c) {
        final String[] G = {"link \"Google\"", "field \"Search = treatflix\"", "button \"Search\"", "link \"Treatflix Rent Netflix For One Day · treatflix.com\"", "text \"Treatflix allows simultaneous streaming on multiple devices, just like a regular Netflix subscription.\"", "link \"Treatflix – OTT Plans and Digital Subscriptions, Pay by UPI · treatflix.in\"", "text \"Treatflix is an independent online store for OTT and digital subscriptions in India.\""};
        final String[][] T = {{"link \"Treatflix\"", "field \"Search JioHotstar, Crunchyroll\"", "text \"New here? Use WELCOME10 for 10% off your first order (up to ₹30).\"", "link \"Today's top deal · JioHotstar Premium 1 Month · ₹79 was ₹299 74% off\"", "button \"Buy now\"", "heading \"Lowest prices today\"", "link \"Crunchyroll · from ₹39 was ₹99 1 Month · 61% OFF\"", "link \"JioHotstar Super · from ₹49 was ₹149 1 Month · 67% OFF\""},
                {"link \"YouTube Premium · from ₹59 was ₹149 1 Month · 60% OFF\"", "link \"JioHotstar Premium · from ₹79 was ₹299 1 Month · 74% OFF\"", "heading \"Most bought this month\"", "link \"85% OFF · Instant · Netflix 4K · 240+ bought · From · ₹99 · was ₹649 · for 1 Month\"", "link \"75% OFF · Prime Video · 65+ bought · From · ₹299 · was ₹1,198 · for 6 Months\""}, {"heading \"How buying works\"", "text \"Choose a plan. Pay with any UPI app. Get your login.\""}};
        final int[] at = {0, 0};
        long t = System.currentTimeMillis();
        Agent.Result r = new Agent(c, true).run("Google par Treatflix search karo, website kholo, products aur daam dekho, aur batao sabse accha aur sasta kaunsa hai", "Today is Friday 25 December 2026.\n\"Treatflix\" (also misheard as Tweetflix) is the user's own shop at treatflix.in. Open exactly that address, no other site with a similar name.", new Agent.Body() {
            @Override public String see() { String[] l = at[0] == 0 ? new String[0] : at[0] == 1 ? G : T[at[1]]; StringBuilder b = new StringBuilder("App: browser, page " + (at[0] == 0 ? "\u201c\u201d at about:blank, all of it on screen" : at[0] == 1 ? "\u201ctreatflix - Google Search\u201d at https://www.google.com/search?q=treatflix, scrolled 0% down" : "\u201cTreatflix\u201d at https://treatflix.in/, scrolled " + at[1] * 50 + "% down") + "\n"); for (int i = 0; i < l.length; i++) b.append("[").append(i + 1).append("] ").append(l[i]).append("\n"); return b.toString(); }
            @Override public String take(String what, Map<String, Object> s) {
                System.out.println("    " + s);
                if (what.equals("web")) { boolean d = Json.str(s, "address", "").contains("treatflix.in"); at[0] = d ? 2 : 1; at[1] = 0; return "opened " + (d ? "https://treatflix.in" : "a Google search"); }
                if (what.equals("tap")) { if (at[0] == 1 && Json.num(s, "n", 0) == 6) { at[0] = 2; at[1] = 0; return "tapped"; } return "tapped, but nothing changed on the page"; }
                if (what.equals("scroll")) { int was = at[1]; if (at[0] == 2) at[1] = Math.max(0, Math.min(2, at[1] + (Json.str(s, "way", "down").equals("up") ? -1 : 1))); return was == at[1] ? "! nothing moved, this is the end" : "scrolled"; }
                if (what.equals("back")) { at[0] = Math.max(0, at[0] - 1); return "went back"; }
                return "! unknown step";
            }
            @Override public String picture() { return null; }
            @Override public void progress(String x) { }
            @Override public boolean stopped() { return false; }
            @Override public void pause(long ms) { }
        });
        System.out.println("SHOP done " + r.done + " in " + r.turns + " turns, " + (System.currentTimeMillis() - t) / 1000 + " s\n  -> " + r.answer + "\n  speak: " + r.speak);
    }
}
