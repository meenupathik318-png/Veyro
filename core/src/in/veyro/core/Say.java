package in.veyro.core;

import java.util.Set;

/** Yes, no, or something else? For "Send it?" the app itself has to be sure, so only words that can't mean anything else count. */
public final class Say {
    private Say() {}
    private static final Set<String> YES = Text.set("yes|yeah|yep|yup|ya|yaa|sure|ok|okay|okey|k|confirm|confirmed|send|go|do|haan|han|haa|ha|hanji|haanji|bhej|bhejo|bhejdo|bhejde|bhejiye|kar|karo|kardo|karde|kijiye|theek|thik|sahi|done|right|correct|perfect|absolutely|definitely|"
            + "हाँ|हां|हा|हान|भेज|भेजो|भेजिए|भेजिये|भेजदो|कर|करो|करदो|कीजिए|ठीक|सही|ओके|ओक|यस|येस|सेंड|श्योर|डन|बिल्कुल|bilkul");
    private static final Set<String> NO = Text.set("no|nope|nah|na|dont|don't|not|never|cancel|stop|nahi|nahin|nai|mat|ruko|ruk|rukja|rukjao|wait|rehne|chhodo|chodo|leave|skip|नहीं|नही|ना|मत|रुको|रुक|रहने|छोड़ो|छोड़|कैंसिल|नो|स्टॉप|वेट|डोंट");
    private static final Set<String> FILL = Text.set("please|ko|ye|yeh|wo|woh|to|toh|को|ये|वो|तो|it|them|all|this|that|these|now|ahead|the|message|messages|reply|replies|yes|ji|do|de|dijiye|dena|dijie|sab|sabko|sabhi|usko|unko|hai|h|ab|abhi|jaldi|bhai|yaar|chalo|so|that's|thats|is|fine|good|great|and|just|on|to|everyone|both|both.|veyro|vero|mind|jao|ja|"
            + "जी|दो|दे|दीजिए|देना|सब|सबको|सभी|उसको|उनको|है|अब|अभी|जल्दी|भाई|यार|चलो|प्लीज़|प्लीज|इट|ऑल|मैसेज|जाओ|जा|वेरो");

    /** True for a clear yes, false for a clear no, null for anything else. */
    public static Boolean yes(String t) {
        String[] w = t.toLowerCase(java.util.Locale.ROOT).replaceAll("[.,!?।;:\"“”()-]+", " ").trim().split("\\s+");
        if (w.length == 0 || w.length > 8 || w[0].isEmpty()) return null;
        boolean y = false, n = false;
        for (int i = 0; i < w.length; i++) {
            String x = w[i];
            if (y && i == w.length - 1 && (x.equals("na") || x.equals("ना"))) continue;     // "bhej do na" is a friendly yes
            if (NO.contains(x)) n = true; else if (YES.contains(x)) y = true; else if (!FILL.contains(x)) return null;
        }
        return n ? Boolean.FALSE : y ? Boolean.TRUE : null;
    }
}
