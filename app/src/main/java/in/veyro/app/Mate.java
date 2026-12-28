package in.veyro.app;

import in.veyro.core.FocusEngine;
import in.veyro.core.Refused;
import in.veyro.core.Room;
import java.io.IOException;
import java.util.List;

/** Studying with a friend on another phone: one starts and sends a code, the other joins, and both run the same round. */
final class Mate {
    private Mate() {}
    private static long asked, checked;
    private static final java.util.Set<String> told = java.util.Collections.synchronizedSet(new java.util.HashSet<String>());
    static String mine() { String n = App.get().name(); return n.isEmpty() ? "Your friend" : n; }

    /** Worker thread. again: a friend from before, or "" for a new code. Returns the invitation. */
    static String start(int minutes, String again) {
        App a = App.get();
        FocusEngine.Status s = a.focus.status();
        if (!s.active) s = a.focus.start(minutes, null, null);
        String code = again.isEmpty() ? Room.code() : again;
        long began = System.currentTimeMillis() - (s.total - s.left) * 1000L;
        try { a.room.tell(code, "start", mine(), s.total / 60, began); } catch (IOException e) { throw new Refused("I couldn't reach the internet, so your friend can't join. Your own round is running."); }
        a.room.with(code);
        told.clear();
        a.tell();
        return "Study with me! " + s.total / 60 + " minutes, from " + java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT).format(new java.util.Date(began)) + ".\nOpen Veyro and say: join " + Room.pretty(code) + "\n\nNo Veyro yet? " + "https://github.com/meenupathik318-png/Veyro";
    }
    /** Worker thread. The same time as on the other phone. */
    static String join(String words) {
        App a = App.get();
        String code = Room.find(words);
        if (code.isEmpty()) throw new Refused("I need the code from your friend. It has eight letters and numbers, like K7MP-Q2XA.");
        Room.Note round = null;
        for (int i = 0; i < 3 && round == null; i++) {
            if (i > 0) Hands.rest(2500);                                                   // a note takes a moment to show up on the board
            try { for (Room.Note n : a.room.hear(code)) if (n.kind.equals("start")) round = n; } catch (IOException e) { if (i == 2) throw new Refused("I can't reach the internet right now."); }
        }
        if (round == null) throw new Refused("I couldn't find a round for " + Room.pretty(code) + ". Check the code, or ask your friend to start again.");
        long left = round.at + round.minutes * 60_000L - System.currentTimeMillis();
        String who = round.name.isEmpty() ? "Your friend" : round.name;
        a.room.with(code);
        try { a.room.tell(code, "join", mine(), round.minutes, System.currentTimeMillis()); } catch (IOException ignored) { }
        a.tell();
        if (left < 60_000) return "You're connected with " + who + ". That round is already over, so start the next one together.";
        if (!a.focus.status().active) a.focus.start((int) Math.max(1, Math.round(left / 60_000.0)), null, null);
        return "You're studying with " + who + ": " + FocusEngine.mins(Math.round(left / 60_000.0) * 60) + " to go." + Doer.blockNote(a);
    }

    /** Every now and then while a round runs together. */
    static void look() {
        final App a = App.get();
        final String code = a.room.now();
        if (code.isEmpty() || System.currentTimeMillis() - asked < 25_000) return;
        asked = System.currentTimeMillis();
        App.WORK.execute(() -> { try { news(a.room.hear(code)); } catch (IOException ignored) { } });
    }
    private static void news(List<Room.Note> l) {
        for (Room.Note n : l) {
            if (System.currentTimeMillis() - n.at > 3 * 3_600_000L || !told.add(n.kind + n.at)) continue;
            String who = n.name.isEmpty() ? "Your friend" : n.name, t = n.kind.equals("join") ? who + " is studying with you now." : n.kind.equals("done") ? who + " finished " + n.minutes + " minutes." : "";
            if (!t.isEmpty()) App.MAIN.post(() -> { android.widget.Toast.makeText(App.get(), t, android.widget.Toast.LENGTH_LONG).show(); App.get().tell(); });
        }
    }
    /** Your friend finished later than you: the day still counts for both. Looked up when you open Veyro, at most every five minutes. */
    static void late() {
        final App a = App.get();
        final long now = System.currentTimeMillis();
        if (now - checked < 300_000) return;
        final java.util.ArrayList<String> l = new java.util.ArrayList<>();
        for (Room.Friend f : a.room.friends()) if (now - f.last < 14 * 3_600_000L && !(f.meToday && f.themToday)) l.add(f.code);
        if (l.isEmpty()) return;
        checked = now;
        App.WORK.execute(() -> { try { for (String c : l) a.room.hear(c); a.tell(); } catch (IOException ignored) { } });
    }
    /** Called for everything that happens to the timer. */
    static void onFocus(String event) {
        final App a = App.get();
        final String code = a.room.now();
        if (code.isEmpty() || !(event.equals("completed") || event.equals("ended"))) return;
        if (event.equals("ended")) { a.room.leave(); return; }
        a.room.done(code);
        a.room.leave();
        final int minutes = Math.max(1, a.focus.focusedToday() / 60);
        App.WORK.execute(() -> {
            for (int i = 0; i < 4; i++) try {
                if (i == 0) a.room.tell(code, "done", mine(), minutes, System.currentTimeMillis());
                a.room.hear(code);
                for (Room.Friend f : a.room.friends()) if (f.code.equals(code) && f.themToday) { Alarms.together(a, f); a.tell(); return; }
                Hands.rest(45_000);                                                        // the other phone may be a moment behind
            } catch (IOException e) { Hands.rest(20_000); }
        });
    }
}
