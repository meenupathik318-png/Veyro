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
        for (String s : SAID) {
            long t = System.currentTimeMillis();
            try { Persona.Reply r = new Persona(c).think(s, "Friday 25 December 2026, 4:02 PM\nYour hands and eyes are on: you can work inside other apps."); System.out.println("SAID " + s + "\n  -> " + r.acts + "\n  say: " + r.say); }
            catch (RuntimeException e) { System.out.println("SAID " + s + "\n  !! " + e + " " + c.odd); }
            System.out.println("  " + (System.currentTimeMillis() - t) / 1000 + " s");
        }
    }
}
