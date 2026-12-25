package in.veyro.app;

import android.view.Gravity;
import android.view.View;
import android.widget.CheckBox;
import android.widget.CompoundButton;
import android.widget.LinearLayout;
import android.widget.TextView;
import in.veyro.core.FocusEngine;
import in.veyro.core.Refused;
import java.util.List;
import java.util.Map;

/** The timer, how strict it is, today's tasks, schedules and the week. */
final class FocusPage extends MainActivity.Page {
    private MainActivity a;
    private RingView ring;
    private LinearLayout controls, tasks, week, plans;
    private TextView goal, blocked;
    private String drawn = "";
    private int minutes = 25;
    private String strict = FocusEngine.EASY;
    private boolean here;
    private final Runnable tick = new Runnable() { @Override public void run() { if (here) { App.get().focus.tick(); time(); App.MAIN.postDelayed(this, 500); } } };

    @Override View build(final MainActivity a) {
        this.a = a;
        drawn = "";
        strict = (String) App.get().focus.pref("strict");
        LinearLayout l = MainActivity.page(a, "Focus");
        ring = new RingView(a);
        android.util.DisplayMetrics m = a.getResources().getDisplayMetrics();
        int size = Math.min(Ui.dp(a, 330), (int) (Math.min(m.widthPixels, m.heightPixels) * .8f));
        LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(size, size);
        rp.gravity = Gravity.CENTER_HORIZONTAL;
        l.addView(ring, rp);
        controls = Ui.column(a);
        l.addView(controls, Ui.wide(a, 16));
        LinearLayout k = Ui.row(a);
        k.setBackground(Ui.press(Ui.CARD, Ui.dp(a, 24), 0));
        k.setPadding(Ui.dp(a, 18), Ui.dp(a, 12), Ui.dp(a, 12), Ui.dp(a, 12));
        LinearLayout kw = Ui.column(a);
        kw.addView(Ui.text(a, "Apps and websites to block", 17, Ui.TEXT, true));
        blocked = Ui.text(a, "", 15, Ui.MUTED, false);
        kw.addView(blocked);
        k.addView(kw, Ui.share());
        android.widget.ImageView n = new android.widget.ImageView(a);
        n.setImageResource(R.drawable.ic_next);
        n.setImageTintList(android.content.res.ColorStateList.valueOf(Ui.MUTED));
        k.addView(n, new LinearLayout.LayoutParams(Ui.dp(a, 24), Ui.dp(a, 24)));
        k.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { a.open("block"); } });
        l.addView(k, Ui.wide(a, 22));
        LinearLayout t = Ui.card(a);
        t.addView(Ui.title(a, "Tasks"));
        tasks = Ui.column(a);
        t.addView(tasks, Ui.wide(a, 4));
        t.addView(Ui.field(a, "Add a task", new Ui.OnText() { @Override public void entered(final String s) { attempt(new Act() { @Override public void go() { App.get().focus.addTask(s); } }); } }), Ui.wide(a, 8));
        l.addView(t, Ui.wide(a, 18));
        LinearLayout w = Ui.card(a);
        w.addView(Ui.title(a, "This week"));
        goal = Ui.text(a, "", 15, Ui.MUTED, false);
        w.addView(goal, Ui.wide(a, 4));
        week = Ui.row(a);
        week.setGravity(Gravity.BOTTOM);
        w.addView(week, Ui.wide(a, 12));
        l.addView(w, Ui.wide(a, 14));
        LinearLayout s = Ui.card(a);
        s.addView(Ui.title(a, "Schedules"));
        plans = Ui.column(a);
        s.addView(plans, Ui.wide(a, 4));
        l.addView(s, Ui.wide(a, 14));
        return MainActivity.scroll(a, l);
    }

    interface Act { void go(); }
    private void attempt(Act x) { try { x.go(); } catch (Refused e) { android.widget.Toast.makeText(a, e.getMessage(), android.widget.Toast.LENGTH_LONG).show(); } refresh(); }
    private View.OnClickListener on(final Act x) { return new View.OnClickListener() { @Override public void onClick(View v) { attempt(x); } }; }

    @Override void shown() { here = true; App.MAIN.removeCallbacks(tick); refresh(); tick.run(); }
    @Override void hidden() { here = false; App.MAIN.removeCallbacks(tick); }

    private void time() {
        FocusEngine.Status s = App.get().focus.status();
        if (!s.active) { ring.show(1, Ui.SKY, Companion.clock(minutes * 60), strict.equals(FocusEngine.HARD) ? "hard" : "ready"); return; }
        ring.show(s.left / (float) s.total, s.onBreak() ? Ui.GREEN : s.paused || s.strict.equals(FocusEngine.HARD) ? Ui.AMBER : Ui.SKY, Companion.clock(s.left),
                s.paused ? "paused" : s.onBreak() ? "break" : s.cycles > 1 ? "round " + s.cycle + " of " + s.cycles : s.strict.equals(FocusEngine.HARD) ? "hard focus" : "focus");
    }

    @Override void refresh() {
        final FocusEngine f = App.get().focus;
        FocusEngine.Status s = f.status();
        time();
        String key = s.active + "|" + s.paused + "|" + s.phase + "|" + s.strict + "|" + minutes + "|" + strict;
        if (!key.equals(drawn)) { drawn = key; controls(f, s); }
        tasks.removeAllViews();
        if (s.tasks.isEmpty()) tasks.addView(Ui.text(a, "Add what you want to finish. It also works by voice: \u201cadd task maths\u201d.", 15, Ui.MUTED, false));
        for (final Map<String, Object> t : s.tasks) {
            LinearLayout r = Ui.row(a);
            final String name = (String) t.get("text");
            CheckBox c = new CheckBox(a);
            c.setText(name);
            c.setTextSize(16);
            c.setTextColor(Boolean.TRUE.equals(t.get("done")) ? Ui.MUTED : Ui.TEXT);
            c.setMinHeight(Ui.dp(a, 48));
            c.setChecked(Boolean.TRUE.equals(t.get("done")));
            c.setEnabled(s.active);
            c.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() { @Override public void onCheckedChanged(CompoundButton b, final boolean on) { attempt(new Act() { @Override public void go() { f.completeTask(name, on); } }); } });
            r.addView(c, Ui.share());
            r.addView(Ui.icon(a, R.drawable.ic_close, Ui.MUTED, "Remove " + name, on(new Act() { @Override public void go() { f.removeTask(name); } })), new LinearLayout.LayoutParams(Ui.dp(a, 48), Ui.dp(a, 48)));
            tasks.addView(r);
        }
        if (!s.active && !s.tasks.isEmpty()) tasks.addView(Ui.text(a, "Start a session to tick these off.", 14, Ui.MUTED, false));
        week(f);
        int na = f.blockedApps().size(), ns = App.get().prefs.getBoolean("block_sites", false) ? f.blockedSites().size() : 0;
        blocked.setText(na + ns == 0 ? "Nothing chosen yet" : (na == 1 ? "1 app" : na + " apps") + (ns == 0 ? "" : " and " + ns + (ns == 1 ? " website" : " websites")) + " during focus");
        plans.removeAllViews();
        List<Map<String, Object>> all = f.schedules();
        if (all.isEmpty()) plans.addView(Ui.text(a, "Say or type: \u201cschedule focus every weekday at 6 pm for 45 minutes\u201d.", 15, Ui.MUTED, false));
        for (final Map<String, Object> p : all) {
            LinearLayout r = Ui.row(a);
            r.addView(Ui.text(a, Doer.schedule(p), 16, Ui.TEXT, false), Ui.share());
            r.addView(Ui.icon(a, R.drawable.ic_close, Ui.MUTED, "Delete schedule", on(new Act() { @Override public void go() { f.removeSchedule((String) p.get("id")); } })), new LinearLayout.LayoutParams(Ui.dp(a, 48), Ui.dp(a, 48)));
            plans.addView(r);
        }
    }

    private void controls(final FocusEngine f, FocusEngine.Status s) {
        controls.removeAllViews();
        if (s.active) {
            LinearLayout r = Ui.row(a);
            LinearLayout.LayoutParams gap = Ui.share();
            gap.leftMargin = Ui.dp(a, 10);
            if (s.onBreak()) r.addView(Ui.button(a, "Skip the break", true, on(new Act() { @Override public void go() { f.skipBreak(); } })), Ui.share());
            else if (s.strict.equals(FocusEngine.HARD)) { TextView t = Ui.text(a, "Hard mode: it runs until the timer ends.", 15, Ui.AMBER, false); t.setGravity(Gravity.CENTER); r.addView(t, Ui.share()); }
            else r.addView(Ui.button(a, s.paused ? "Resume" : "Pause", true, on(new Act() { @Override public void go() { if (f.status().paused) f.resume(); else f.pause(); } })), Ui.share());
            if (!s.strict.equals(FocusEngine.HARD)) r.addView(Ui.button(a, "End", false, on(new Act() { @Override public void go() { f.stop(); } })), gap);
            controls.addView(r);
            return;
        }
        LinearLayout r = Ui.row(a);
        for (final int m : new int[]{15, 25, 45, 60}) {
            LinearLayout.LayoutParams p = Ui.share();
            p.leftMargin = m == 15 ? 0 : Ui.dp(a, 8);
            r.addView(Ui.chip(a, m + " min", minutes == m, new View.OnClickListener() { @Override public void onClick(View v) { minutes = m; refresh(); } }), p);
        }
        controls.addView(r);
        LinearLayout h = Ui.row(a);
        for (final String k : new String[]{FocusEngine.EASY, FocusEngine.HARD}) {
            LinearLayout.LayoutParams p = Ui.share();
            p.leftMargin = k.equals(FocusEngine.EASY) ? 0 : Ui.dp(a, 8);
            h.addView(Ui.chip(a, k.equals(FocusEngine.EASY) ? "Easy: stop any time" : "Hard: no stopping", strict.equals(k), new View.OnClickListener() { @Override public void onClick(View v) { strict = k; refresh(); } }), p);
        }
        controls.addView(h, Ui.wide(a, 8));
        controls.addView(Ui.button(a, "Start " + minutes + " minutes", true, on(new Act() { @Override public void go() { begin(f.start(minutes, strict, null)); } })), Ui.wide(a, 12));
        LinearLayout more = Ui.row(a);
        String[][] sets = {{"deep work", "Deep work\n2 × 50"}, {"exam", "Exam\n4 × 45"}, {"marathon", "Marathon\n3 × 52"}};
        for (final String[] p : sets) {
            LinearLayout.LayoutParams lp = Ui.share();
            lp.leftMargin = p == sets[0] ? 0 : Ui.dp(a, 8);
            TextView c = Ui.chip(a, p[1], false, on(new Act() { @Override public void go() { begin(f.preset(p[0], strict)); } }));
            c.setTextSize(14);
            more.addView(c, lp);
        }
        controls.addView(more, Ui.wide(a, 10));
    }
    private void begin(FocusEngine.Status s) {
        a.askNotifications();
        String note = Doer.blockNote(a);
        if (!note.isEmpty()) android.widget.Toast.makeText(a, note.trim(), android.widget.Toast.LENGTH_LONG).show();
    }

    private void week(FocusEngine f) {
        int[] m = f.minutesPerDay(7);
        long g = (Long) f.pref("goal_min");
        int streak = f.streak(), most = (int) g;
        for (int v : m) most = Math.max(most, v);
        goal.setText((m[6] == 0 ? "Nothing yet today" : FocusEngine.mins(m[6] * 60) + " today") + ", goal " + FocusEngine.mins(g * 60) + (streak > 0 ? ". " + streak + "-day streak" : ""));
        week.removeAllViews();
        String[] names = {"S", "M", "T", "W", "T", "F", "S"};
        int today = java.util.Calendar.getInstance().get(java.util.Calendar.DAY_OF_WEEK) - 1;
        for (int i = 0; i < 7; i++) {
            LinearLayout c = Ui.column(a);
            c.setGravity(Gravity.CENTER_HORIZONTAL);
            View bar = new View(a);
            bar.setBackground(Ui.round(m[i] >= g ? Ui.GREEN : m[i] > 0 ? Ui.SKY : Ui.LINE, Ui.dp(a, 5), 0));
            c.addView(bar, new LinearLayout.LayoutParams(Ui.dp(a, 20), Math.max(Ui.dp(a, 5), Ui.dp(a, 84) * m[i] / Math.max(1, most))));
            TextView n = Ui.text(a, names[(today + i + 1) % 7], 13, i == 6 ? Ui.TEXT : Ui.MUTED, i == 6);
            n.setGravity(Gravity.CENTER);
            c.addView(n, Ui.wide(a, 6));
            c.setContentDescription(m[i] + " minutes");
            week.addView(c, Ui.share());
        }
    }
}
