package in.veyro.core;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/** "Block games and social media": which apps are meant when you name a kind instead of an app. */
public final class Kinds {
    private Kinds() {}
    public static final String GAMES = "games", SOCIAL = "social media", VIDEO = "video apps", SHOPPING = "shopping apps", REELS = "reels", ALL = "everything distracting";
    private static final Map<String, Pattern> WORDS = new LinkedHashMap<>();
    static {
        String a = "(?:all |my |the |any |saare |saari |sab |सारे |सभी )*(?:", b = ")(?: apps?| ऐप्स?)?";
        WORDS.put(GAMES, Text.p(a + "(?:mobile )?games?|gaming|khel|गेम्स?|खेल" + b));
        WORDS.put(SOCIAL, Text.p(a + "social(?: ?media|s| networks?)?|सोशल(?: मीडिया)?" + b));
        WORDS.put(REELS, Text.p(a + "(?:instagram |youtube |insta |yt )?(?:reels?|shorts?)|short videos?|scrolling|रील्स?|शॉर्ट्स" + b));
        WORDS.put(VIDEO, Text.p(a + "videos?|movies?|streaming|ott|web ?series|films?|वीडियो|फिल्में" + b));
        WORDS.put(SHOPPING, Text.p(a + "shopping|शॉपिंग" + b));
        WORDS.put(ALL, Text.p("everything(?: distracting| else)?|all(?: the)?(?: distracting| other)? apps?|all(?: of (?:it|them))?|(?:all )?(?:my )?distractions?|distracting apps?|sab ?kuch|sab(?:hi)?|sare apps?|सब ?कुछ|सब|सभी ऐप्स?"));
    }
    private static final Map<String, List<String>> KNOWN = new LinkedHashMap<>();
    static {
        KNOWN.put(SOCIAL, Arrays.asList("com.instagram.android", "com.instagram.lite", "com.instagram.barcelona", "com.facebook.katana", "com.facebook.lite", "com.snapchat.android", "com.twitter.android", "com.reddit.frontpage", "com.pinterest", "com.discord",
                "in.mohalla.sharechat", "in.mohalla.video", "com.eterno.shortvideos", "com.zhiliaoapp.musically", "com.tumblr", "com.bereal.ft", "com.quora.android"));
        KNOWN.put(REELS, Arrays.asList("com.instagram.android", "com.instagram.lite", "com.google.android.youtube", "com.facebook.katana", "com.facebook.lite", "com.snapchat.android", "in.mohalla.sharechat", "in.mohalla.video", "com.eterno.shortvideos", "com.zhiliaoapp.musically", "com.instagram.barcelona",
                "com.twitter.android", "com.reddit.frontpage", "app.revanced.android.youtube"));
        KNOWN.put(VIDEO, Arrays.asList("com.google.android.youtube", "com.netflix.mediaclient", "in.startv.hotstar", "in.startv.hotstar.jio", "com.amazon.avod.thirdpartyclient", "com.jio.media.ondemand", "com.sonyliv", "com.graymatrix.did", "com.mxtech.videoplayer.ad", "com.mxtech.videoplayer.pro",
                "tv.twitch.android.app", "com.eterno.shortvideos", "in.mohalla.video", "com.crunchyroll.crunchyroid", "com.balaji.alt", "com.voot.view", "com.tv.v18.viola"));
        KNOWN.put(SHOPPING, Arrays.asList("in.amazon.mShop.android.shopping", "com.amazon.mShop.android.shopping", "com.flipkart.android", "com.myntra.android", "com.meesho.supply", "com.ril.ajio", "com.fsn.nykaa", "com.snapdeal.main", "com.tatacliq", "com.shopsy.app"));
        KNOWN.put(GAMES, Arrays.asList("com.roblox.client", "com.dts.freefireth", "com.dts.freefiremax", "com.pubg.imobile", "com.pubg.krmobile", "com.tencent.ig", "com.supercell.clashofclans", "com.supercell.clashroyale", "com.supercell.brawlstars", "com.kiloo.subwaysurf", "com.king.candycrushsaga",
                "com.ludo.king", "com.activision.callofduty.shooter", "com.mojang.minecraftpe", "com.miniclip.eightballpool", "com.ea.gp.fifamobile", "com.innersloth.spacemafia", "com.garena.game.codm", "com.nextwave.wcc3", "com.miHoYo.GenshinImpact"));
    }
    /** GAMES, SOCIAL, ... or "" when it's the name of something. */
    public static String of(String said) { String t = said.trim().toLowerCase(java.util.Locale.ROOT); for (Map.Entry<String, Pattern> e : WORDS.entrySet()) if (e.getValue().matcher(t).matches()) return e.getKey(); return ""; }
    public static List<String> known(String kind) { List<String> l = KNOWN.get(kind); return l == null ? Collections.<String>emptyList() : l; }
    /** Belongs to it by our own list, or by what the app's maker says it is (Android's category: 0 game, 2 video, 4 social). */
    public static boolean fits(String kind, String pkg, int category, boolean game) {
        if (kind.equals(ALL)) return fits(GAMES, pkg, category, game) || fits(SOCIAL, pkg, category, game) || fits(VIDEO, pkg, category, game) || fits(REELS, pkg, category, game);
        if (known(kind).contains(pkg)) return true;
        if (pkg.startsWith("com.whatsapp") || pkg.startsWith("org.telegram") || pkg.contains("messaging") || pkg.startsWith("com.google.android.apps") || pkg.startsWith("com.google.android.gm")) return false;      // needed for class groups and calls
        return kind.equals(GAMES) ? game || category == 0 : kind.equals(SOCIAL) ? category == 4 : kind.equals(VIDEO) && category == 2 && !pkg.contains("photos") && !pkg.contains("gallery") && !pkg.contains("camera");
    }
    /** What people call them. */
    private static final Map<String, String> SHORT = new LinkedHashMap<>();
    static { for (String x : "insta=Instagram,ig=Instagram,yt=YouTube,you tube=YouTube,fb=Facebook,snap=Snapchat,free fire=Free Fire,ff=Free Fire,pubg=BGMI,coc=Clash of Clans,wa=WhatsApp".split(",")) SHORT.put(x.substring(0, x.indexOf('=')), x.substring(x.indexOf('=') + 1)); }
    /** "Instagram and games" as its parts. */
    public static List<String> parts(String names) {
        List<String> out = new java.util.ArrayList<>();
        for (String s : names.split("\\s*[;,\\n]\\s*|\\s+(?:and|aur|or|plus|और|तथा|&)\\s+|\\s*&\\s*")) { s = s.trim().replaceAll("(?i)^(?:and|aur|also|the|my|please)\\s+|[.!?]+$|\\s+(?:please|too|also|bhi)$", "").trim(); if (SHORT.containsKey(s.toLowerCase(java.util.Locale.ROOT))) s = SHORT.get(s.toLowerCase(java.util.Locale.ROOT)); if (!s.isEmpty() && !out.contains(s)) out.add(s); }
        return out;
    }
}
