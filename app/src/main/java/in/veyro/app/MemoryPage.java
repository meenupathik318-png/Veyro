package in.veyro.app;

import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import in.veyro.core.LocalStore;
import in.veyro.core.Refused;

/** Everything Veyro remembers, and a way to delete each piece. It's stored on this phone only. */
final class MemoryPage extends MainActivity.Page {
    private MainActivity a;
    private LinearLayout l;
    private LinearLayout facts, phrases, routines, reminders;

    @Override View build(final MainActivity a) {
        this.a = a;
        l = MainActivity.page(a, "What it remembers");
        l.addView(Ui.field(a, "Remember something", t -> { try { App.get().store.remember(t); } catch (Refused e) { Toast.makeText(a, e.getMessage(), Toast.LENGTH_LONG).show(); } }), Ui.wide(a, 10));
        reminders = group("Reminders");
        facts = group("What you told me");
        routines = group("Routines");
        phrases = group("Your phrases");
        TextView t = Ui.text(a, "Stored on this phone only. Passwords, PINs and card numbers are refused.", 15, Ui.MUTED, false);
        t.setPadding(Ui.dp(a, 4), 0, 0, 0);
        l.addView(t, Ui.wide(a, 20));
        return MainActivity.scroll(a, l);
    }
    private LinearLayout group(String name) { Rows.head(l, name); LinearLayout g = Ui.column(a); l.addView(g, Ui.wide(a, 10)); return g; }
    private void line(LinearLayout into, int icon, String text, String note, final Runnable gone) { Rows.add(into, Rows.with(a, icon, text, note, null, R.drawable.ic_close, "Delete " + text, v -> gone.run())); }
    /** Nothing yet: what to say to get one. */
    private void none(LinearLayout into, String say) {
        if (into.getChildCount() > 0) return;
        TextView t = Ui.text(a, "Try saying " + say, 15.5f, Ui.MUTED, false);
        t.setLineSpacing(0, 1.1f);
        int p = Ui.dp(a, 16);
        t.setPadding(p, p, p, p);
        Rows.add(into, t);
    }

    @Override void refresh() {
        final LocalStore s = App.get().store;
        for (LinearLayout x : new LinearLayout[]{facts, phrases, routines, reminders}) x.removeAllViews();
        for (final Object[] r : s.reminders()) line(reminders, R.drawable.ic_timer, (String) r[1], Doer.when((Long) r[0] * 1000) + (s.repeats((String) r[1]).isEmpty() ? "" : ", " + Doer.days(s.repeats((String) r[1]))), () -> { s.deleteReminder((Long) r[0], (String) r[1]); Alarms.next(a); });
        none(reminders, "\u201cremind me in 20 minutes to call mom\u201d.");
        for (final String f : s.facts()) line(facts, R.drawable.ic_memory, f, null, () -> s.deleteFact(f));
        none(facts, "\u201cremember my locker is number 12\u201d.");
        for (final String r : s.routines()) line(routines, R.drawable.ic_list, r, s.routine(r), () -> s.deleteRoutine(r));
        none(routines, "\u201cmake a routine called morning: open WhatsApp then search weather\u201d.");
        for (final String[] p : s.phrases()) line(phrases, R.drawable.ic_chat, "\u201c" + p[0] + "\u201d", "Means " + p[1], () -> s.forgetPhrase(p[0]));
        none(phrases, "\u201cwhen I say study time, start a 50 minute focus timer\u201d.");
    }
}
