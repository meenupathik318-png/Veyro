package in.veyro.core;

import java.io.File;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Remembers when each item last changed or was deleted here, so phone and PC can be merged: the latest change wins. Mirrors SyncBook in core/phone_link.py. */
public final class SyncBook {
    static final String[] PREFS = {"work_min", "short_min", "long_min", "cycles", "strict", "goal_min"};
    static final int TALK = 60;
    private final File file;
    private final LocalStore store;
    private final FocusEngine focus;
    private final Understander.Clock clock;
    private final Map<String, Object> items = new LinkedHashMap<>();                 // "kind|key" -> [changed, value or null]

    public SyncBook(File file, LocalStore store, FocusEngine focus, Understander.Clock clock) {
        this.file = file; this.store = store; this.focus = focus; this.clock = clock;
        items.putAll(Files.read(file));
        scan(items.isEmpty());
    }

    private Map<String, Object> collect() {
        Map<String, Object> m = new LinkedHashMap<>();
        synchronized (store) {
            put(m, "fact", store.facts); put(m, "phrase", store.phrases); put(m, "routine", store.routines); put(m, "reminder", store.reminders);
            List<String> k = store.talkKeys();
            for (int i = 0; i < Math.min(TALK, k.size()); i++) m.put("talk|" + k.get(i), store.talk.get(k.get(i)));
        }
        synchronized (focus) {
            for (Object o : focus.list("blocked_sites")) m.put("site|" + o, true);
            for (Object o : focus.list("study_channels")) m.put("channel|" + o, true);
            for (Object o : focus.list("next_tasks")) m.put("next_task|" + o, true);
            for (String p : PREFS) m.put("pref|" + p, focus.prefs().get(p));
        }
        return m;
    }
    private static void put(Map<String, Object> m, String kind, Map<String, Object> from) { for (Map.Entry<String, Object> e : from.entrySet()) m.put(kind + "|" + e.getKey(), e.getValue()); }
    private static Map<String, Object> defaults() {
        Map<String, Object> m = new LinkedHashMap<>();
        for (String s : FocusEngine.DEFAULT_SITES) m.put("site|" + s, true);
        for (Object[] p : FocusEngine.DEFAULT_PREFS) for (String k : PREFS) if (k.equals(p[0])) m.put("pref|" + k, p[1]);
        return m;
    }
    private static List<Object> row(double at, Object v) { List<Object> l = new ArrayList<>(); l.add(at); l.add(v); return l; }
    private static double at(Object row) { Object a = Json.list(row).get(0); return ((Number) a).doubleValue(); }
    private static Object value(Object row) { return Json.list(row).get(1); }
    /** One spelling for equal values, whatever order the keys came in. */
    static String same(Object v) { return Json.write(v instanceof Map ? new TreeMap<>(Json.map(v)) : v); }

    private static long oldestTalk(Map<String, Object> here) {
        long oldest = Long.MAX_VALUE;
        int n = 0;
        for (String k : here.keySet()) if (k.startsWith("talk|")) { n++; oldest = Math.min(oldest, Long.parseLong(k.substring(5))); }
        return n >= TALK ? oldest : 0;
    }
    private static boolean tooOld(String name, long oldest) { return name.matches("talk\\|\\d{1,18}") && Long.parseLong(name.substring(5)) < oldest; }

    public boolean scan() { return scan(false); }
    private synchronized boolean scan(boolean first) {
        double now = clock.now() / 1000.0;
        boolean changed = false;
        Map<String, Object> here = collect(), usual = defaults();
        for (Map.Entry<String, Object> e : here.entrySet()) {
            Object old = items.get(e.getKey());
            if (old != null && same(value(old)).equals(same(e.getValue()))) continue;
            items.put(e.getKey(), row(first && usual.containsKey(e.getKey()) && same(usual.get(e.getKey())).equals(same(e.getValue())) ? 0 : now, e.getValue()));
            changed = true;
        }
        long oldest = oldestTalk(here);                                                // talk that only got old wasn't deleted
        for (Iterator<String> i = items.keySet().iterator(); i.hasNext(); ) { String k = i.next(); if (!here.containsKey(k) && tooOld(k, oldest)) { i.remove(); changed = true; } }
        for (Map.Entry<String, Object> e : items.entrySet()) if (value(e.getValue()) != null && !here.containsKey(e.getKey())) { e.setValue(row(now, null)); changed = true; }
        if (first) for (String k : usual.keySet()) if (!here.containsKey(k)) { items.put(k, row(now, null)); changed = true; }
        for (Iterator<Object> i = items.values().iterator(); i.hasNext(); ) { Object r = i.next(); if (value(r) == null && now - at(r) > 180 * 86400.0) { i.remove(); changed = true; } }
        if (changed) Files.write(file, items);
        return changed;
    }

    public synchronized Map<String, Object> export() { scan(); return Json.object(Json.write(items)); }

    /** What's live here, as one short code. The same on both devices when there's nothing to send. */
    public synchronized String digest() {
        scan();
        TreeMap<String, Object> live = new TreeMap<>();
        for (Map.Entry<String, Object> e : items.entrySet()) if (value(e.getValue()) != null) live.put(e.getKey(), value(e.getValue()));
        StringBuilder b = new StringBuilder("[");
        for (Map.Entry<String, Object> e : live.entrySet()) b.append(b.length() > 1 ? "," : "").append("[").append(Json.write(e.getKey())).append(",").append(same(e.getValue())).append("]");
        return Link.hex(Link.sha256(b.append("]").toString().getBytes(Link.UTF8))).substring(0, 24);
    }

    public synchronized int merge(Map<String, Object> theirs, double offset) {
        if (theirs.size() > 5000) throw new IllegalArgumentException("bad sync data");
        scan();
        int taken = 0;
        long oldest = oldestTalk(collect());
        double now = clock.now() / 1000.0;
        for (Map.Entry<String, Object> e : theirs.entrySet()) {
            int bar = e.getKey().indexOf('|');
            List<Object> r = Json.list(e.getValue());
            if (bar < 0 || tooOld(e.getKey(), oldest) || r.size() != 2 || !(r.get(0) instanceof Number)) continue;
            double at = at(r) == 0 ? 0 : Math.min(at(r) + offset, now);
            Object v = r.get(1), mine = items.get(e.getKey());
            if (mine != null) {
                String a = same(value(mine)), b = same(v);
                int c = Double.compare(at(mine), at);
                if (a.equals(b) || c > 0 || (c == 0 && a.compareTo(b) >= 0)) continue;
            }
            if (mine == null && v == null) { items.put(e.getKey(), row(at, null)); continue; }
            try {
                if (apply(e.getKey().substring(0, bar), e.getKey().substring(bar + 1), v)) { items.put(e.getKey(), row(at, v)); taken++; }
            } catch (IllegalArgumentException | ClassCastException | NullPointerException | IndexOutOfBoundsException ignored) { }
              catch (Refused ignored) { }                                          // a secret, or something else we never keep
        }
        synchronized (store) { store.trim(); store.save(); }
        Files.write(file, items);
        scan();
        return taken;
    }

    private boolean apply(String kind, String key, Object v) {
        synchronized (store) {
            switch (kind) {
                case "fact":
                    if (v == null) store.facts.remove(key);
                    else { String t = (String) v; if (!LocalStore.norm(t).equals(key) || t.length() > 1000) throw new IllegalArgumentException(); LocalStore.refuseSecrets(t); store.facts.put(key, t); }
                    return true;
                case "phrase":
                    if (v == null) store.phrases.remove(key);
                    else { Map<String, Object> p = Json.map(v); LocalStore.refuseSecrets(key + " " + p.get("means")); store.phrases.put(key, LocalStore.phrase((String) p.get("means"), (Long) p.get("times"), (Boolean) p.get("taught"))); }
                    return true;
                case "routine":
                    if (v == null) store.routines.remove(key); else { LocalStore.refuseSecrets((String) v); store.routines.put(key, v); }
                    return true;
                case "reminder":
                    if (v == null) store.reminders.remove(key);
                    else if (Long.parseLong(key.substring(0, key.indexOf(' '))) > clock.now() / 1000 - 60) store.reminders.put(key, true);
                    return true;
                case "talk": {
                    Long.parseLong(key);
                    if (v == null) store.talk.remove(key); else { Map<String, Object> t = Json.map(v); store.talk.put(key, LocalStore.line((String) t.get("said"), (String) t.get("reply"), (Boolean) t.get("ok"))); }
                    return true;
                }
                default:
            }
        }
        try {
            switch (kind) {
                case "site": if (v != null) focus.blockSite(key); else focus.unblockSite(key); return true;
                case "channel": if (v != null) focus.addChannel(key); else focus.removeChannel(key); return true;
                case "next_task": focus.setNextTask(key, v != null); return true;
                case "pref":
                    if (key.equals("strict") ? !Text.set("easy|hard").contains((String) v) : !(v instanceof Long) || (Long) v < 0 || (Long) v > 960) throw new IllegalArgumentException();
                    focus.setPref(key, v);
                    return true;
                default: throw new IllegalArgumentException(kind);
            }
        } catch (Refused r) { return !focus.isHard(); }                             // a hard session doesn't get looser: try again after it
    }
}
