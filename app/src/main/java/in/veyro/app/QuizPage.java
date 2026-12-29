package in.veyro.app;

import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import in.veyro.core.Refused;
import in.veyro.core.Study;

/** One question at a time: answered aloud to the live voice, typed, or just thought through and checked by yourself. */
final class QuizPage extends MainActivity.Page implements Talk.Stage {
    private MainActivity a;
    private LinearLayout steps, below, card;
    private TextView deck, question, said;
    private OrbView orb;
    private Talk live;
    private android.app.Dialog asking;
    private String typed = "", drawn = "";
    private int phase;                                                                     // 0 asked, 1 the answer is shown, 2 judged, 3 being checked
    private boolean ok;
    private String word = "";
    private boolean here;

    @Override View build(final MainActivity a) {
        this.a = a;
        drawn = "";
        LinearLayout l = Ui.column(a);
        steps = Ui.row(a);
        l.addView(steps, Ui.wide(a, 6));
        deck = Ui.text(a, "", 16, Ui.MUTED, false);
        LinearLayout top = Ui.row(a);
        top.addView(deck, Ui.share());
        top.addView(Ui.icon(a, R.drawable.ic_close, Ui.MUTED, "Leave the quiz", v -> a.open("study")), new LinearLayout.LayoutParams(Ui.dp(a, 48), Ui.dp(a, 48)));
        l.addView(top, Ui.wide(a, 4));
        orb = new OrbView(a);
        orb.setContentDescription("Answer aloud");
        orb.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        orb.setDefaultFocusHighlightEnabled(false);
        orb.setOnClickListener(v -> { v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY); orb.hop(); if (live != null) live.tap(); else aloud(); });
        LinearLayout.LayoutParams o = new LinearLayout.LayoutParams(Ui.dp(a, 178), Ui.dp(a, 178));
        o.gravity = Gravity.CENTER_HORIZONTAL;
        l.addView(orb, o);
        question = Ui.text(a, "", 25, Ui.TEXT, true);
        question.setLineSpacing(0, 1.08f);
        question.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        l.addView(question, Ui.wide(a, 14));
        said = Ui.text(a, "", 18, Ui.MUTED, false);
        said.setVisibility(View.GONE);                                                     // takes no room while there's nothing in it
        said.addTextChangedListener(new android.text.TextWatcher() { @Override public void beforeTextChanged(CharSequence x, int i, int n, int m) { } @Override public void onTextChanged(CharSequence x, int i, int n, int m) { } @Override public void afterTextChanged(android.text.Editable x) { said.setVisibility(x.length() > 0 ? View.VISIBLE : View.GONE); } });
        l.addView(said, Ui.wide(a, 12));
        card = Ui.column(a);
        l.addView(card, Ui.wide(a, 16));
        below = Ui.column(a);
        l.addView(below, Ui.wide(a, 16));
        return MainActivity.scroll(a, l);
    }

    @Override void shown() {
        here = true;
        phase = 0; typed = "";
        Talk t = Talk.on();
        if (t != null && t.stage() != this) { Sheet s = Companion.sheet(); if (s != null) { s.let(); Companion.shut(); } live = t; t.stage(this); }
        super.shown();
        if (live == null && Learn.round != null && Learn.round.now() != null && Learn.before == null && Voice.allowed(a) && Talk.can() && App.get().prefs.getBoolean("quiz_aloud", true)) aloud();
    }
    @Override void hidden() { here = false; if (live != null && MainActivity.visible) Companion.carry(a, this, null); }
    @Override public void left() { live = null; settled(); drawn = ""; orb.setPalette("idle"); }
    /** The live voice asks, listens and judges. */
    private void aloud() {
        if (!Voice.allowed(a)) { a.requestPermissions(new String[]{android.Manifest.permission.RECORD_AUDIO}, 6); return; }
        Study.Card c = Learn.round == null ? null : Learn.round.now();
        if (!Talk.can() || c == null) { said.setText(App.get().cloud.has("gemini") ? "The live voice isn't reachable right now. Type your answer." : "Answering aloud needs your free Google key. Add it on the You page, under Google key."); return; }
        live = Talk.start(this, null, null);
        Companion.update(a);
        Learn.mode("quiz", "");
        live.brief("They started a round of " + Learn.round.total + " questions in the app (" + Learn.round.name + "). " + in.veyro.core.Tutor.how("quiz", "") + "\nFirst question: " + c.q + "\nCorrect answer, only for you: " + c.a);
        drawn = "";
        refresh();
    }

    @Override void refresh() {
        Study.Round r = Learn.round;
        Study.Card c = r == null ? null : r.now();
        boolean fresh = Learn.before != null && System.currentTimeMillis() - Learn.judged < 9000;
        String key = (r == null ? "none" : r.name + r.done() + r.missed()) + (c == null ? "" : c.id) + phase + word + (live != null) + fresh + typed;
        if (key.equals(drawn)) return;
        drawn = key;
        steps.removeAllViews();
        for (int i = 0; r != null && i < r.total; i++) {
            View v = new View(a);
            v.setBackground(Ui.round(i < r.done() ? Ui.SKY : i == r.done() && c != null ? Ui.mix(Ui.SKY, Ui.BG, .5f) : Ui.RAISED, Ui.dp(a, 3), 0));
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, Ui.dp(a, 5), 1);
            p.leftMargin = i == 0 ? 0 : Ui.dp(a, r.total > 8 ? 4 : 6);
            steps.addView(v, p);
        }
        card.removeAllViews();
        below.removeAllViews();
        said.setText("");
        if (r == null) { deck.setText(""); question.setText("Nothing to ask right now"); below.addView(Ui.button(a, "Make some questions", true, v -> a.open("cards"))); return; }
        if (c == null) { over(r); return; }
        deck.setText(c.deck);
        question.setText(c.q);
        if (live != null) {                                                               // the voice leads; what was just judged stays a moment
            if (fresh) { verdict(Learn.right, Learn.before.a, ""); App.MAIN.postDelayed(this::refresh, 9100 - (System.currentTimeMillis() - Learn.judged)); }
            below.addView(two("I don't know", () -> { Learn.answered(false); live.brief("They tapped \u201cI don't know\u201d. It's counted. Tell them the answer to it in one sentence, then ask the next one" + next()); }, "End the talk", () -> live.end()));
            return;
        }
        if (phase == 0) {
            final Ui.OnText check = t -> { typed = t; if (!App.get().cloud.configured()) { phase = 1; refresh(); return; } phase = 3; refresh(); App.WORK.execute(() -> { Object[] j = {null, ""}; try { j = Learn.judge(t); } catch (Refused ignored) { } final Object[] x = j; App.MAIN.post(() -> { if (a.isDestroyed()) return; if (x[0] == null) phase = 1; else { phase = 2; ok = (Boolean) x[0]; word = (String) x[1]; } refresh(); }); }); };
            EditText f = Ui.field(a, "Type your answer", check);
            f.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_DONE);
            f.setMinHeight(Ui.dp(a, 54));
            below.addView(f);
            below.addView(two("Show the answer", () -> { phase = 1; refresh(); }, Talk.can() ? "Say it aloud" : "", this::aloud), Ui.wide(a, 12));
        } else if (phase == 3) { said.setText("\u201c" + typed + "\u201d"); orb.setPalette("thinking"); return; }
        else if (phase == 1) {
            if (!typed.isEmpty()) said.setText("\u201c" + typed + "\u201d");
            LinearLayout b = Ui.card(a);
            b.addView(Ui.text(a, c.a, 18, Ui.TEXT, false));
            card.addView(b);
            below.addView(two("Not yet", () -> next(false), "I knew it", () -> next(true)));
        } else {
            said.setText("\u201c" + typed + "\u201d");
            verdict(ok, c.a, word);
            below.addView(two(ok ? "Ask me again later" : "It was right", () -> next(!ok), "Next", () -> next(ok)));
        }
        orb.setPalette("idle");
    }
    private String next() { Study.Card c = Learn.round == null ? null : Learn.round.now(); return c == null ? ". That was the last one: say how the round went." : ": " + c.q + " (correct answer, only for you: " + c.a + ")."; }
    private void next(boolean right) { phase = 0; typed = word = ""; Learn.answered(right); Learn.judged = 0; orb.hop(); refresh(); }
    private void verdict(boolean right, String answer, String word) {
        LinearLayout b = Ui.card(a);
        b.addView(Ui.text(a, right ? "Right" : "Not quite", 17, right ? Ui.GREEN : Ui.PEACH, true));
        TextView t = Ui.text(a, answer, 16.5f, Ui.TEXT, false);
        t.setLineSpacing(0, 1.1f);
        b.addView(t, Ui.wide(a, 5));
        if (!word.isEmpty()) b.addView(Ui.text(a, word, 15, Ui.MUTED, false), Ui.wide(a, 8));
        card.addView(b);
    }
    private View two(String no, Runnable left, String yes, Runnable go) {
        LinearLayout r = Ui.row(a);
        r.addView(Ui.button(a, no, false, v -> left.run()), Ui.share());
        if (!yes.isEmpty()) { LinearLayout.LayoutParams g = Ui.share(); g.leftMargin = Ui.dp(a, 12); r.addView(Ui.button(a, yes, live == null, v -> go.run()), g); }
        return r;
    }
    private void over(Study.Round r) {
        int row = App.get().study.dailyRow();
        deck.setText(r.name);
        question.setText(r.right == r.total ? "All " + r.total + " right!" : r.right + " of " + r.total + " right at the first try");
        said.setText((r.missed() == 0 ? "Those won't come back for a few days." : (r.missed() == 1 ? "The one you missed comes" : "The " + r.missed() + " you missed come") + " back tomorrow.") + (r.daily && row > 1 ? " " + row + " days in a row." : ""));
        below.addView(two("Another round", () -> StudyPage.quiz(a, r.daily || r.name.equals("Revision") ? "" : r.name, false), "Done", () -> a.open("study")));
        if (live == null) orb.setPalette("speaking");
    }

    // ---------------------------------------------------------------- the live voice
    @Override public void mood(String m) { orb.setPalette(m); }
    @Override public void level(float v) { orb.setLevel(v); }
    @Override public void caption(String t, boolean mine) { if (mine) said.setText("\u201c" + t + "\u201d"); }
    @Override public void working(boolean on) { }
    @Override public void status(String t) { }
    @Override public void question(String t, String yes) { settled(); int n = t.indexOf('\n'); asking = Ui.ask(a, n > 0 ? t.substring(0, n) : t, n > 0 ? t.substring(n).trim() : "", yes, () -> { if (live != null) live.agreed(true); }, "Don't", () -> { if (live != null) live.agreed(false); }, true); }
    @Override public void yours(String t) { settled(); asking = Ui.ask(a, "", t, "Done", () -> { if (live != null) live.went(true); }, "Stop", () -> { if (live != null) live.went(false); }, true); }
    @Override public void settled() { if (asking != null) { asking.dismiss(); asking = null; } }
    @Override public void show(String title, String t) { Ui.ask(a, title, t, "Okay", null, "", null, false); }
    @Override public void watching(boolean on) { }
    @Override public void ended(String kind, String why) { live = null; settled(); orb.setLevel(0); orb.setPalette(kind.isEmpty() ? "idle" : "error"); drawn = ""; phase = 0; if (here) refresh(); if (!kind.isEmpty()) said.setText(why); }
}
