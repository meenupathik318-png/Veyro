package in.veyro.core;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/** Which letters something is written in. Spoken Hindi and Urdu sound the same, so speech recognition sometimes writes Hindi, and even English, in Arabic letters. */
public final class Script {
    private Script() {}
    /** Mostly letters that are neither Latin nor Devanagari. */
    public static boolean foreign(String t) {
        int odd = 0, all = 0;
        for (int i = 0; i < t.length(); ) {
            int c = t.codePointAt(i);
            i += Character.charCount(c);
            if (!Character.isLetter(c)) continue;
            all++;
            Character.UnicodeScript s = Character.UnicodeScript.of(c);
            if (s != Character.UnicodeScript.LATIN && s != Character.UnicodeScript.DEVANAGARI && s != Character.UnicodeScript.COMMON && s != Character.UnicodeScript.INHERITED) odd++;
        }
        return odd * 3 > all;
    }
    private static final Map<String, String> SHORT = new HashMap<>();
    static {
        for (String p : ("yes=یس,یس۔,ہاں,ہا,جی,جی ہاں,ہاں جی|ok=اوکے,اوکی,ٹھیک ہے,ٹھیک|send it=بھیج دو,بھیجو,سینڈ,سینڈ اٹ,ہاں بھیج دو|no=نو,نہیں,نہ,نا,جی نہیں|cancel=کینسل,رہنے دو,مت بھیجو|stop=اسٹاپ,سٹاپ,رکو,رک جاؤ,بس"
                + "|wait=ویٹ|done=ڈن,ہو گیا,ہوگیا,بھیج دیا|next=نیکسٹ,اگلا|skip=اسکپ,سکپ,چھوڑ دو|veyro=ویرو,ویئرو,وئیرو").split("\\|")) for (String w : p.substring(p.indexOf('=') + 1).split(",")) SHORT.put(w, p.substring(0, p.indexOf('=')));
    }
    /** The short answers that can't wait: yes, no, stop. Null when it's anything longer. */
    public static String quick(String t) { return SHORT.get(t.replaceAll("[\\p{Punct}۔؟،]+", " ").replaceAll("\\s+", " ").trim().toLowerCase(Locale.ROOT)); }
}
