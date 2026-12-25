package in.veyro.core;

import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Hearing "Veyro" in text from a speech recogniser, which usually writes it "Vero". Same rules as the PC version. */
public final class Wake {
    private Wake() {}
    private static final Pattern SHAPE = Pattern.compile("(?:v|b|w)[eaiy]{1,3}r{1,2}(?:oo?|u|eau|ow|oh|io)");
    private static final Set<String> NOT = Text.set("biro|baru|varo|bario|wario|bayrio|barrow|warrow|barro"),
            EXTRA = Text.set("veyron|veyros|veros|feyro|fayro|veiro|vero's|veyro's");
    private static final Pattern WEAK = Text.p("^(?:hey[, ]+)?(?:they role(?!,? play)|their role|they row|they roll|they wrote|they're a|b-?roll|b-?row|pharaoh|pharoah|farrow|faro|"
            + "thero|thayro|where oh|way row|vay row|vey row|ve ro|vay ro|barrow)[,.!? \"]+(.+)$");

    static boolean isName(String token) {
        String w = Hinglish.romanise(token).toLowerCase().replaceAll("[^a-z']", "");
        return EXTRA.contains(w) || (!NOT.contains(w) && SHAPE.matcher(w).matches());
    }

    /** The command after the name, "" if only the name was said, null if the name wasn't there. */
    public static String after(String text) {
        String[] t = text.trim().split("\\s+");
        for (int i = 0; i < Math.min(t.length, 4); i++) if (isName(t[i])) {
            StringBuilder b = new StringBuilder();
            for (int k = i + 1; k < t.length; k++) b.append(k > i + 1 ? " " : "").append(t[k]);
            return Text.strip(b.toString(), ",.!?: ");
        }
        Matcher m = WEAK.matcher(text.trim());
        if (m.find()) {
            String rest = Text.strip(m.group(1), "\"/ ");
            if (!Grammar.parse(rest).isEmpty()) return rest;
        }
        return null;
    }
}
