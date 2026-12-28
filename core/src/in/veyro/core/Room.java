package in.veyro.core;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Studying with a friend: the same timer on both phones, and a streak you share. An eight-letter code is all it takes. The two phones leave each other short notes
 * ("joined", "done") on ntfy.sh, a free public message board. Its address and the key come out of the code, so nobody else can find or read them.
 */
public final class Room {
    private static final String LETTERS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    public static final class Note { public String kind = "", name = "", phone = ""; public long at, day; public int minutes; }
    public static final class Friend { public String code = "", name = ""; public int streak; public boolean meToday, themToday; public long last; }

    private final File file;
    private final Understander.Clock clock;
    private final Map<String, Object> all;
    /** Where the notes go. Tests use their own. */
    public String base = "https://ntfy.sh";
    public Room(File file, Understander.Clock clock) {
        this.file = file; this.clock = clock;
        all = new LinkedHashMap<>(Files.read(file));
        if (Json.str(all, "phone", "").isEmpty()) { all.put("phone", code()); save(); }
        if (!(all.get("rooms") instanceof Map)) all.put("rooms", new LinkedHashMap<String, Object>());
    }
    private void save() { Files.write(file, all); }
    private Map<String, Object> room(String code) { Map<String, Object> r = Json.map(all.get("rooms")); if (!(r.get(code) instanceof Map)) { Map<String, Object> m = new LinkedHashMap<>(); m.put("name", ""); m.put("me", new ArrayList<Object>()); m.put("them", new ArrayList<Object>()); m.put("last", clock.now()); r.put(code, m); save(); } return Json.map(r.get(code)); }

    public static String code() { SecureRandom r = new SecureRandom(); StringBuilder b = new StringBuilder(); for (int i = 0; i < 8; i++) b.append(LETTERS.charAt(r.nextInt(32))); return b.toString(); }
    public static String pretty(String code) { return code.substring(0, 4) + "-" + code.substring(4); }
    /** The code in whatever was typed, said or forwarded. "" when there's none. */
    public static String find(String text) {
        Matcher m = Pattern.compile("(?<![A-Za-z0-9])([A-HJ-NP-Z2-9]{4})[- ]?([A-HJ-NP-Z2-9]{4})(?![A-Za-z0-9])").matcher(text);
        String loose = "";
        while (m.find()) { String c = m.group(1) + m.group(2); if (c.matches(".*\\d.*") || m.group().contains("-")) return c; loose = c; }
        if (!loose.isEmpty()) return loose;
        String t = text.toUpperCase(java.util.Locale.ROOT).replaceAll("^.*\\b(?:JOIN|CODE)\\b", "").replaceAll("[^A-Z0-9]", "");      // letters said one by one
        return t.matches("[A-HJ-NP-Z2-9]{8}") ? t : "";
    }

    // ---------------------------------------------------------------- the notes
    private static byte[] hash(String t) { try { return MessageDigest.getInstance("SHA-256").digest(t.getBytes(Link.UTF8)); } catch (GeneralSecurityException e) { throw new IllegalStateException(e); } }
    static String topic(String code) { StringBuilder b = new StringBuilder("veyro-"); for (int i = 0; i < 14; i++) b.append(String.format(java.util.Locale.US, "%02x", hash("board " + code)[i])); return b.toString(); }
    static String lock(String code, String text) {
        try {
            byte[] iv = new byte[12];
            new SecureRandom().nextBytes(iv);
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(Arrays.copyOf(hash("key " + code), 16), "AES"), new GCMParameterSpec(128, iv));
            byte[] x = c.doFinal(text.getBytes(Link.UTF8)), o = Arrays.copyOf(iv, 12 + x.length);
            System.arraycopy(x, 0, o, 12, x.length);
            return Base64.getEncoder().encodeToString(o);
        } catch (GeneralSecurityException e) { throw new IllegalStateException(e); }
    }
    static String open(String code, String locked) {
        try {
            byte[] o = Base64.getDecoder().decode(locked.trim());
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.DECRYPT_MODE, new SecretKeySpec(Arrays.copyOf(hash("key " + code), 16), "AES"), new GCMParameterSpec(128, o, 0, 12));
            return new String(c.doFinal(o, 12, o.length - 12), Link.UTF8);
        } catch (GeneralSecurityException | RuntimeException e) { return ""; }
    }
    private HttpURLConnection go(String path) throws IOException { HttpURLConnection c = (HttpURLConnection) new URL(base + "/" + path).openConnection(); c.setConnectTimeout(8000); c.setReadTimeout(10000); return c; }

    /** Leaves a note. kind: start, join, done. Network. */
    public void tell(String code, String kind, String name, int minutes, long at) throws IOException {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("t", kind); m.put("n", name); m.put("p", Json.str(all, "phone", "")); m.put("m", (long) minutes); m.put("at", at); m.put("day", Study.day(clock.now()));
        HttpURLConnection c = go(topic(code));
        try {
            c.setRequestMethod("POST");
            c.setDoOutput(true);
            c.getOutputStream().write(lock(code, Json.write(m)).getBytes(Link.UTF8));
            if (c.getResponseCode() / 100 != 2) throw new IOException("answer " + c.getResponseCode());
        } finally { c.disconnect(); }
    }
    /** The other phone's notes of the last hours, oldest first. Network. */
    public List<Note> hear(String code) throws IOException {
        List<Note> l = new ArrayList<>();
        HttpURLConnection c = go(topic(code) + "/json?poll=1&since=12h");
        try (BufferedReader r = new BufferedReader(new InputStreamReader(c.getInputStream(), Link.UTF8))) {
            for (String s; (s = r.readLine()) != null && l.size() < 200; ) {
                Map<String, Object> m;
                try { m = Json.object(s); if (!Json.str(m, "event", "").equals("message")) continue; m = Json.object(open(code, Json.str(m, "message", ""))); } catch (RuntimeException e) { continue; }
                if (Json.str(m, "p", "").equals(Json.str(all, "phone", ""))) continue;
                Note n = new Note();
                n.kind = Json.str(m, "t", ""); n.name = Json.str(m, "n", ""); n.phone = Json.str(m, "p", ""); n.minutes = (int) Json.num(m, "m", 0); n.at = Json.num(m, "at", 0); n.day = Json.num(m, "day", 0);
                if (n.name.length() > 40) n.name = n.name.substring(0, 40);
                l.add(n);
            }
        } finally { c.disconnect(); }
        synchronized (this) {
            if (l.isEmpty() && !Json.map(all.get("rooms")).containsKey(code)) return l;
            Map<String, Object> room = room(code);
            for (Note n : l) { if (!n.name.isEmpty()) room.put("name", n.name); if (n.kind.equals("done") && n.day > 0 && n.day <= Study.day(clock.now()) + 1 && !Json.list(room.get("them")).contains(n.day)) Json.list(room.get("them")).add(n.day); }
            save();
        }
        return l;
    }

    // ---------------------------------------------------------------- who you study with
    public synchronized void with(String code) { room(code).put("last", clock.now()); all.put("now", code); save(); }
    /** The room of the round that's running, "" for none. */
    public synchronized String now() { return Json.str(all, "now", ""); }
    public synchronized void leave() { all.put("now", ""); save(); }
    /** You finished a round together. */
    public synchronized void done(String code) { Map<String, Object> r = room(code); long d = Study.day(clock.now()); if (!Json.list(r.get("me")).contains(d)) Json.list(r.get("me")).add(d); save(); }
    public synchronized void forget(String code) { Json.map(all.get("rooms")).remove(code); if (now().equals(code)) all.put("now", ""); save(); }
    public synchronized List<Friend> friends() {
        List<Friend> l = new ArrayList<>();
        long today = Study.day(clock.now());
        for (String k : new ArrayList<>(Json.map(all.get("rooms")).keySet())) {
            Map<String, Object> r = Json.map(Json.map(all.get("rooms")).get(k));
            Friend f = new Friend();
            f.code = k; f.name = Json.str(r, "name", ""); f.last = Json.num(r, "last", 0);
            TreeSet<Long> both = new TreeSet<>();
            for (Object o : Json.list(r.get("me"))) for (Object p : Json.list(r.get("them"))) if (((Number) o).longValue() == ((Number) p).longValue()) both.add(((Number) o).longValue());
            f.meToday = Json.list(r.get("me")).contains(today); f.themToday = Json.list(r.get("them")).contains(today);
            for (long d = both.contains(today) ? today : today - 1; both.contains(d); d--) f.streak++;
            l.add(f);
        }
        java.util.Collections.sort(l, new java.util.Comparator<Friend>() { @Override public int compare(Friend a, Friend b) { return Long.compare(b.last, a.last); } });
        return l;
    }
}
