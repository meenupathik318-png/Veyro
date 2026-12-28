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

/** A round of focus as a day in the sky, what stays closed meanwhile, today's tasks, the week and what repeats. */
final class FocusPage extends MainActivity.Page {
    private MainActivity a;
    private SunView sun;
    private LinearLayout controls, tasks, week, plans, more;
    private TextView goal;
    private String drawn = "";
    private int minutes = 25, kind;                                                        // 0 one round, 1 Pomodoro, 2 deep work
    private String strict = FocusEngine.EASY;
    private boolean here;
    private final Runnable tick = new Runnable() { @Override public void run() { if (here) { App.get().focus.tick(); time(); App.MAIN.postDelayed(this, 500); } } };

    @Override View build(final MainActivity a) {
        this.a = a;
        drawn = "";
        strict = (String) App.get().focus.pref("strict");
        minutes = App.get().prefs.getInt("minutes", 25);
        LinearLayout l = Ui.column(a);
        sun = new SunView(a);
        android.util.DisplayMetrics m = a.getResources().getDisplayMetrics();
        int high = Math.min(Ui.dp(a, 348), (int) (m.heightPixels * (m.widthPixels > m.heightPixels ? .8f : .42f)));
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-1, high);
        sp.leftMargin = sp.rightMargin = -Ui.dp(a, 20);                                   // its light reaches to the edges of the screen
        l.addView(sun, sp);
        sun.addOnLayoutChangeListener((v, x, t, r, bt, ox, ot, or, ob) -> { if (bt != ob) sky(); });
        controls = Ui.column(a);
        l.addView(controls, Ui.wide(a, 88));
        more = Ui.column(a);
        l.addView(more, Ui.wide(a, 18));
        LinearLayout t = Ui.card(a);
        t.addView(Ui.title(a, "Tasks"));
        tasks = Ui.column(a);
        t.addView(tasks, Ui.wide(a, 4));
        t.addView(Ui.field(a, "Add a task", new Ui.OnText() { @Override public void entered(final String s) { attempt(new Act() { @Override public void go() { App.get().focus.addTask(s); } }); } }), Ui.wide(a, 8));
        l.addView(t, Ui.wide(a, 24));
        LinearLayout w = Ui.card(a);
        w.addView(Ui.title(a, "This week"));
        goal = Ui.text(a, "", 15, Ui.MUTED, false);
        w.addView(goal, Ui.wide(a, 4));
        week = Ui.row(a);
        week.setGravity(Gravity.BOTTOM);
        w.addView(week, Ui.wide(a, 12));
        l.addView(w, Ui.wide(a, 14));
        LinearLayout s = Ui.card(a);
        s.addView(Ui.title(a, "Every week"));
        plans = Ui.column(a);
        s.addView(plans, Ui.wide(a, 4));
        l.addView(s, Ui.wide(a, 14));
        return MainActivity.scroll(a, l);
    }
    /** Day while you work, dusk on a break. The horizon is where the sun rises and sets. */
    private void sky() { if (!here || sun.getHeight() == 0) return; FocusEngine.Status s = App.get().focus.status(); int[] at = new int[2]; sun.getLocationInWindow(at); a.sky.show((a.top() + Ui.dp(a, 12) + sun.getHeight() - Ui.dp(a, 34)) / a.getResources().getDisplayMetrics().density, 215, s.active ? s.onBreak() ? 3 : 2 : -1); }

    interface Act { void go(); }
    private void attempt(Act x) { try { x.go(); } catch (Refused e) { android.widget.Toast.makeText(a, e.getMessage(), android.widget.Toast.LENGTH_LONG).show(); } refresh(); }
    private View.OnClickListener on(final Act x) { return new View.OnClickListener() { @Override public void onClick(View v) { attempt(x); } }; }

    @Override void shown() { here = true; App.MAIN.removeCallbacks(tick); refresh(); tick.run(); sky(); }
    @Override void hidden() { here = false; App.MAIN.removeCallbacks(tick); }

    private void time() {
        FocusEngine.Status s = App.get().focus.status();
        if (!s.active) return;
        String word = s.task.isEmpty() || s.paused || s.onBreak() ? Island.word(s) : s.task;
        sun.show(1 - s.left / (float) Math.max(1, s.total), Companion.clock(s.left), word, s.onBreak() ? 0xffffd9b0 : s.paused ? 0xffd9dfee : 0xfffff3d6);
    }

    @Override void refresh() {
        final FocusEngine f = App.get().focus;
        FocusEngine.Status s = f.status();
        time();
        String key = s.active + "|" + s.paused + "|" + s.phase + "|" + s.strict + "|" + minutes + "|" + strict + kind + f.blockedApps() + App.get().limits.earns() + App.get().limits.bank() / 60 + Permit.blocking(a);
        if (!key.equals(drawn)) { drawn = key; controls(f, s); sky(); }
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
        more.removeAllViews();
        final in.veyro.core.Limits lim = App.get().limits;
        boolean hard = s.strict.equals(FocusEngine.HARD);
        String names = Learn.closed();
        int n = f.blockedApps().size() + (App.get().prefs.getBoolean("block_sites", false) ? f.blockedSites().size() : 0);
        if (s.active) {
            LinearLayout r = Ui.row(a);
            LinearLayout.LayoutParams gap = Ui.share();
            gap.leftMargin = Ui.dp(a, 10);
            if (s.onBreak()) r.addView(Ui.button(a, "Skip the break", true, on(() -> f.skipBreak())), Ui.share());
            else {
                if (!hard) { LinearLayout.LayoutParams two = Ui.share(); two.weight = 1.45f; r.addView(Ui.button(a, s.paused ? "Resume" : "Pause", true, on(() -> { if (f.status().paused) f.resume(); else f.pause(); })), two); }
                r.addView(Ui.button(a, "+5 min", false, on(() -> f.extend(5))), hard ? Ui.share() : gap);
            }
            controls.addView(r);
            if (hard) { TextView t = Ui.text(a, "Hard focus: it runs until the time is up.", 15, Ui.PEACH, false); t.setGravity(Gravity.CENTER); controls.addView(t, Ui.wide(a, 12)); }
            Rows.add(more, Rows.row(a, R.drawable.ic_block, Ui.ROSE, n == 0 ? "No apps are closed" : n == 1 ? "1 app is closed" : n + " apps are closed", n == 0 ? "Choose the ones that distract you" : names, v -> a.open("block")));
            if (lim.earns()) Rows.add(more, Rows.row(a, R.drawable.ic_gift, Ui.AMBER, "Then " + FocusEngine.mins(Math.max(60, s.total / 5)) + " of reels", "You earn them with this round" + (lim.bank() > 60 ? ". Saved up: " + FocusEngine.mins(lim.bank()) : ""), v -> rewards(a)));
            if (!hard) Rows.add(more, Rows.row(a, R.drawable.ic_stop, Ui.MUTED, "End this session", null, on(() -> f.stop())));
            return;
        }
        sun.choose(kind == 1 ? (int) (long) (Long) f.pref("work_min") : kind == 2 ? 50 : minutes, kind == 0 ? m -> { minutes = m; App.get().prefs.edit().putInt("minutes", m).apply(); refresh(); } : m -> { kind = 0; minutes = m; refresh(); });
        controls.addView(Rows.choice(a, new String[]{"One round", "Pomodoro", "Deep work"}, kind, i -> { kind = i; refresh(); }));
        TextView what = Ui.text(a, kind == 0 ? "One stretch, then you're done." : kind == 1 ? "4 rounds of 25 minutes, with 5 minutes of rest between them." : "2 rounds of 50 minutes, with 10 minutes of rest between them.", 15, 0xffc9d3ee, false);
        what.setGravity(Gravity.CENTER);
        controls.addView(what, Ui.wide(a, 10));
        controls.addView(Ui.button(a, "Start", true, on(() -> begin(kind == 0 ? f.start(minutes, strict, null) : kind == 1 ? f.pomodoro(null, null, null, 4, strict, null) : f.preset("deep work", strict)))), Ui.wide(a, 16));
        boolean missing = n > 0 && !Permit.blocking(a);
        Rows.add(more, Rows.row(a, R.drawable.ic_block, missing ? Ui.AMBER : Ui.ROSE, n == 0 ? "What should close?" : missing ? "One switch is missing" : "Closes " + (n == 1 ? "1 app" : n + " apps"), n == 0 ? "Pick the apps that distract you" : missing ? "Tap, and turn Veyro on in the list" : names, v -> { if (missing) Permit.open(a); else a.open("block"); }));
        LinearLayout h = Ui.toggle(a, "No stopping early", "Hard focus runs until the time is up", strict.equals(FocusEngine.HARD), (b, yes) -> { strict = yes ? FocusEngine.HARD : FocusEngine.EASY; App.get().focus.setPref("strict", strict); });
        Rows.add(more, sign(h, R.drawable.ic_lock, Ui.PEACH));
        Rows.add(more, Rows.row(a, R.drawable.ic_gift, Ui.AMBER, lim.earns() ? "You earn your reels" : lim.daily() > 0 ? lim.daily() + " minutes of reels a day" : "Reels and sleep", lim.earns() ? FocusEngine.mins(lim.bank()) + " saved up. 25 minutes of focus give 5" : "Earn them, limit them, or close them at night", v -> rewards(a)));
    }
    static View sign(LinearLayout toggle, int icon, int color) {
        android.widget.ImageView i = new android.widget.ImageView(toggle.getContext());
        i.setImageResource(icon);
        i.setImageTintList(android.content.res.ColorStateList.valueOf(color));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(Ui.dp(toggle.getContext(), 25), Ui.dp(toggle.getContext(), 25));
        p.rightMargin = Ui.dp(toggle.getContext(), 17);
        toggle.addView(i, 0, p);
        toggle.setPadding(Ui.dp(toggle.getContext(), 4), Ui.dp(toggle.getContext(), 6), 0, Ui.dp(toggle.getContext(), 6));
        return toggle;
    }
    private void begin(FocusEngine.Status s) {
        a.askNotifications();
        if (App.get().focus.blockedApps().isEmpty()) { android.widget.Toast.makeText(a, "No apps are closed yet. Tap \u201cNo apps are closed\u201d to choose them.", android.widget.Toast.LENGTH_LONG).show(); return; }
        String note = Doer.blockNote(a);
        if (!note.isEmpty()) android.widget.Toast.makeText(a, note.trim(), android.widget.Toast.LENGTH_LONG).show();
    }
    /** Earning reels, minutes a day, and sleep. */
    static void rewards(final MainActivity a) {
        final in.veyro.core.Limits l = App.get().limits;
        final Runnable done = () -> { App.get().tell(); Companion.update(a); if (l.any()) { String n = Permit.open(a); if (!n.isEmpty()) android.widget.Toast.makeText(a, n, android.widget.Toast.LENGTH_LONG).show(); } };
        LinearLayout b = Ui.column(a);
        b.addView(Ui.text(a, "This is about " + Learn.endless() + ".", 15.5f, Ui.MUTED, false));
        b.addView(Ui.toggle(a, "Earn them by studying", "25 minutes of focus give 5 minutes", l.earns(), (x, on) -> { l.earns(on); done.run(); }), Ui.wide(a, 8));
        b.addView(Ui.text(a, "Minutes a day", 16, Ui.TEXT, false), Ui.wide(a, 12));
        final LinearLayout day = Ui.row(a), night = Ui.row(a);
        final int[] m = {0, 15, 30, 60};
        int at = 0;
        for (int i = 0; i < m.length; i++) if (m[i] == l.daily()) at = i;
        b.addView(Rows.choice(a, new String[]{"Any", "15", "30", "60"}, at, null), Ui.wide(a, 8));
        final LinearLayout c1 = (LinearLayout) b.getChildAt(b.getChildCount() - 1);
        for (int i = 0; i < m.length; i++) { final int k = i; c1.getChildAt(i).setOnClickListener(v -> { if (l.daily() > 0 && l.check() == in.veyro.core.Limits.SPENT && (m[k] == 0 || m[k] > l.daily())) { android.widget.Toast.makeText(a, "Today's minutes are used up. You can change it tomorrow.", android.widget.Toast.LENGTH_LONG).show(); return; } l.daily(m[k]); Rows.choose(c1, k); done.run(); }); }
        b.addView(Ui.text(a, "Closed at night", 16, Ui.TEXT, false), Ui.wide(a, 16));
        final String[] from = {"", "22:00", "22:30", "23:00"};
        at = 0;
        for (int i = 0; i < from.length; i++) if (from[i].equals(l.sleepFrom())) at = i;
        b.addView(Rows.choice(a, new String[]{"Never", "10 pm", "10:30", "11 pm"}, at, null), Ui.wide(a, 8));
        final LinearLayout c2 = (LinearLayout) b.getChildAt(b.getChildCount() - 1);
        for (int i = 0; i < from.length; i++) { final int k = i; c2.getChildAt(i).setOnClickListener(v -> { if (k == 0 && l.night()) { android.widget.Toast.makeText(a, "It's sleep time now. Switch it off in the morning.", android.widget.Toast.LENGTH_LONG).show(); return; } l.sleep(from[k], "06:00"); Rows.choose(c2, k); done.run(); }); }
        b.addView(Ui.text(a, "Games and video apps close too, and open again at 6 in the morning. You can also just say it, like \u201cblock games after 9 pm\u201d.", 14.5f, Ui.MUTED, false), Ui.wide(a, 10));
        Ui.ask(a, "Reels and sleep", b, "Done", null, "", null, false);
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
