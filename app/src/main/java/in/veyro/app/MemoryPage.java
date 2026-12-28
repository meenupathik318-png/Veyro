package in.veyro.app;

import android.view.View;
import android.widget.LinearLayout;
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
        l = MainActivity.page(a, "Memory");
        reminders = card("Reminders");
        facts = card("What you told me");
        ((LinearLayout) facts.getParent()).addView(Ui.field(a, "Remember something", new Ui.OnText() {
            @Override public void entered(String t) { try { App.get().store.remember(t); } catch (Refused e) { Toast.makeText(a, e.getMessage(), Toast.LENGTH_LONG).show(); } }
        }), Ui.wide(a, 8));
        routines = card("Routines");
        phrases = card("Your phrases");
        l.addView(Ui.text(a, "Stored on this phone only. Passwords, PINs and card numbers are refused.", 15, Ui.MUTED, false), Ui.wide(a, 18));
        return MainActivity.scroll(a, l);
    }
    private LinearLayout card(String name) {
        LinearLayout c = Ui.card(a), in = Ui.column(a);
        c.addView(Ui.title(a, name));
        c.addView(in, Ui.wide(a, 4));
        l.addView(c, Ui.wide(a, 14));
        return in;
    }

    private interface Gone { void go(); }
    private void line(LinearLayout into, String text, String note, final Gone gone) {
        LinearLayout r = Ui.row(a), w = Ui.column(a);
        w.addView(Ui.text(a, text, 16, Ui.TEXT, false));
        if (note != null) w.addView(Ui.text(a, note, 14, Ui.MUTED, false));
        r.addView(w, Ui.share());
        r.addView(Ui.icon(a, R.drawable.ic_close, Ui.MUTED, "Delete " + text, new View.OnClickListener() { @Override public void onClick(View v) { gone.go(); } }), new LinearLayout.LayoutParams(Ui.dp(a, 48), Ui.dp(a, 48)));
        into.addView(r);
    }
    private void none(LinearLayout into, String text) { if (into.getChildCount() == 0) into.addView(Ui.text(a, text, 15, Ui.MUTED, false)); }

    @Override void refresh() {
        final LocalStore s = App.get().store;
        for (LinearLayout x : new LinearLayout[]{facts, phrases, routines, reminders}) x.removeAllViews();
        for (final Object[] r : s.reminders()) line(reminders, (String) r[1], Doer.when((Long) r[0] * 1000) + (s.repeats((String) r[1]).isEmpty() ? "" : ", " + Doer.days(s.repeats((String) r[1]))), new Gone() { @Override public void go() { s.deleteReminder((Long) r[0], (String) r[1]); Alarms.next(a); } });
        none(reminders, "\u201cRemind me in 20 minutes to call mom\u201d");
        for (final String f : s.facts()) line(facts, f, null, new Gone() { @Override public void go() { s.deleteFact(f); } });
        none(facts, "\u201cRemember my locker is number 12\u201d");
        for (final String r : s.routines()) line(routines, r, s.routine(r), new Gone() { @Override public void go() { s.deleteRoutine(r); } });
        none(routines, "\u201cMake a routine called morning: open WhatsApp then search weather\u201d");
        for (final String[] p : s.phrases()) line(phrases, "\u201c" + p[0] + "\u201d", "means " + p[1], new Gone() { @Override public void go() { s.forgetPhrase(p[0]); } });
        none(phrases, "\u201cWhen I say study time, start a 50 minute focus timer\u201d");
    }
}
