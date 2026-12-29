package in.veyro.app;

import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import in.veyro.core.Tutor;
import java.util.ArrayList;
import java.util.List;

/** A timed test. Afterwards: marks, what to look at again, and every answer explained. */
final class TestPage extends MainActivity.Page {
    private MainActivity a;
    private LinearLayout l;
    private TextView clock;
    private boolean here, over;
    private Tutor.Paper drawn;
    private final Runnable tick = new Runnable() { @Override public void run() { if (!here || over || drawn == null) return; long left = Learn.paperEnds - System.currentTimeMillis(); if (left <= 0) { finish(); return; } clock.setText(Companion.clock((int) (left / 1000))); clock.setTextColor(left < 60_000 ? Ui.PEACH : Ui.TEXT); App.MAIN.postDelayed(this, 500); } };

    @Override View build(final MainActivity a) { this.a = a; drawn = null; l = Ui.column(a); return MainActivity.scroll(a, l); }
    @Override void shown() { here = true; super.shown(); App.MAIN.removeCallbacks(tick); tick.run(); }
    @Override void hidden() { here = false; }

    @Override void refresh() {
        final Tutor.Paper p = Learn.paper;
        if (p != null && p == drawn) return;
        drawn = p;
        over = false;
        l.removeAllViews();
        if (p == null) { l.addView(Ui.text(a, "Mock test", 30, Ui.TEXT, true)); l.addView(Ui.text(a, "Name a subject and a chapter, and you get a timed test about it.", 16, Ui.MUTED, false), Ui.wide(a, 10)); l.addView(Ui.button(a, "Write one", true, v -> StudyPage.topic(a, "Mock test", "Which subject and chapter?", "Class 10 Physics, electricity", "Write it", x -> StudyPage.test(a, x))), Ui.wide(a, 18)); return; }
        LinearLayout top = Ui.row(a);
        top.addView(Ui.text(a, p.title, 24, Ui.TEXT, true), Ui.share());
        clock = Ui.text(a, "", 24, Ui.TEXT, true);
        clock.setFontFeatureSettings("tnum");
        top.addView(clock);
        l.addView(top, Ui.wide(a, 10));
        LinearLayout all = Ui.column(a);
        l.addView(all, Ui.wide(a, 20));
        for (int i = 0; i < p.items.size(); i++) question(all, p.items.get(i), i);
        l.addView(Ui.button(a, "Hand it in", true, v -> { int open = 0; for (Tutor.Item x : p.items) if (x.chosen < 0) open++; if (open == 0) finish(); else Ui.ask(a, "Hand it in?", open + (open == 1 ? " question is" : " questions are") + " still open.", "Hand it in", this::finish, "Go on", null, false); }), Ui.wide(a, 24));
    }
    private void question(LinearLayout into, final Tutor.Item x, int n) {
        TextView q = Ui.text(a, n + 1 + ". " + x.q, 18.5f, Ui.TEXT, true);
        q.setLineSpacing(0, 1.1f);
        into.addView(q, Ui.wide(a, n == 0 ? 0 : 28));
        final List<TextView> all = new ArrayList<>();
        for (int k = 0; k < 4; k++) {
            final int i = k;
            TextView o = Ui.text(a, x.options.get(k), 16.5f, Ui.TEXT, false);
            o.setMinHeight(Ui.dp(a, 50));
            o.setGravity(android.view.Gravity.CENTER_VERTICAL);
            o.setPadding(Ui.dp(a, 18), Ui.dp(a, 10), Ui.dp(a, 18), Ui.dp(a, 10));
            o.setOnClickListener(v -> { if (over) return; v.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY); x.chosen = i; paint(x, all); });
            all.add(o);
            into.addView(o, Ui.wide(a, 8));
        }
        x.view = all;
        paint(x, all);
    }
    private void paint(Tutor.Item x, List<TextView> all) {
        for (int k = 0; k < 4; k++) {
            boolean me = x.chosen == k, good = over && x.right == k, bad = over && me && !good;
            all.get(k).setBackground(Ui.press(good ? Ui.soft(Ui.GREEN) : bad ? Ui.soft(Ui.ROSE) : me ? Ui.TINT : Ui.CARD, Ui.dp(a, 14), good ? Ui.GREEN : bad ? Ui.ROSE : me ? Ui.SKY : Ui.LINE));
            all.get(k).setSelected(me);
        }
    }
    @SuppressWarnings("unchecked")
    private void finish() {
        if (over || drawn == null) return;
        over = true;
        final Tutor.Paper p = drawn;
        int n = p.score(), of = p.items.size();
        clock.setText(n + "/" + of);
        clock.setTextColor(n * 3 >= of * 2 ? Ui.GREEN : Ui.AMBER);
        LinearLayout c = Ui.card(a);
        c.addView(Ui.text(a, n == of ? "Every one right!" : n * 3 >= of * 2 ? "Well done: " + n + " of " + of : n + " of " + of + ". Now you know what to work on", 21, Ui.TEXT, true));
        final List<String> weak = p.weak();
        if (!weak.isEmpty()) c.addView(Ui.text(a, "Look at again: " + String.join(", ", weak.subList(0, Math.min(4, weak.size()))), 16, Ui.MUTED, false), Ui.wide(a, 6));
        final List<String[]> missed = new ArrayList<>();
        for (Tutor.Item x : p.items) if (x.chosen != x.right) missed.add(new String[]{x.q, x.options.get(x.right) + (x.why.isEmpty() ? "" : ". " + x.why)});
        if (!missed.isEmpty()) c.addView(Ui.button(a, "Put the " + (missed.size() == 1 ? "one" : missed.size()) + " I missed into my revision", true, v -> { App.get().study.add(p.title, missed); ((TextView) v).setText("They'll come back"); v.setEnabled(false); }), Ui.wide(a, 16));
        l.addView(c, 1, Ui.wide(a, 60));
        ((LinearLayout.LayoutParams) l.getChildAt(2).getLayoutParams()).topMargin = Ui.dp(a, 30);      // the questions stood below the clouds; now the result does
        for (Tutor.Item x : p.items) { paint(x, (List<TextView>) x.view); if (!x.why.isEmpty()) { TextView last = ((List<TextView>) x.view).get(3); LinearLayout in = (LinearLayout) last.getParent(); TextView w = Ui.text(a, x.why, 15, Ui.MUTED, false); in.addView(w, in.indexOfChild(last) + 1, Ui.wide(a, 8)); } }
        View end = l.getChildAt(l.getChildCount() - 1);
        ((TextView) end).setText("Another test");
        end.setOnClickListener(v -> StudyPage.topic(a, "Mock test", "Which subject and chapter?", p.title, "Write it", x -> StudyPage.test(a, x)));
        ((android.widget.ScrollView) l.getParent().getParent()).smoothScrollTo(0, 0);
    }
}
