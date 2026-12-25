package in.veyro.app;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;

/** Veyro's look, in one place. The colours are the PC version's. */
final class Ui {
    private Ui() {}
    static final int BG = 0xff0d0d10, CARD = 0xff16161a, RAISED = 0xff212127, LINE = 0xff26262d, TEXT = 0xfff3f1ec, MUTED = 0xffa5a2ab, SKY = 0xff8cc8ff, AMBER = 0xffffc073, GREEN = 0xff8fe3b0, ROSE = 0xffff8f8f, INK = 0xff0b1020, SHEET = 0xfa14161e, EDGE = 0x24ffffff;
    /** Anek, by Ek Type: Latin and Devanagari drawn as one family, so English and Hindi sit together. */
    static Typeface BOLD = Typeface.create("sans-serif-medium", Typeface.NORMAL), PLAIN = Typeface.create("sans-serif", Typeface.NORMAL);
    static void fonts(Context c) { try { PLAIN = c.getResources().getFont(R.font.anek); BOLD = c.getResources().getFont(R.font.anek_bold); } catch (RuntimeException ignored) { } }

    static int dp(Context c, float v) { return Math.round(v * c.getResources().getDisplayMetrics().density); }
    static GradientDrawable round(int color, float radius, int line) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(radius);
        if (line != 0) d.setStroke(2, line);
        return d;
    }
    static RippleDrawable press(int color, float radius, int line) { return new RippleDrawable(ColorStateList.valueOf(0x33ffffff), round(color, radius, line), round(0xffffffff, radius, 0)); }
    static LinearLayout.LayoutParams wide(Context c, int top) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        p.topMargin = dp(c, top);
        return p;
    }
    static LinearLayout.LayoutParams share() { return new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1); }

    static LinearLayout column(Context c) { LinearLayout l = new LinearLayout(c); l.setOrientation(LinearLayout.VERTICAL); return l; }
    static LinearLayout row(Context c) { LinearLayout l = new LinearLayout(c); l.setGravity(Gravity.CENTER_VERTICAL); l.setBaselineAligned(false); return l; }
    static LinearLayout card(Context c) { LinearLayout l = column(c); l.setBackground(round(CARD, dp(c, 24), 0)); int p = dp(c, 18); l.setPadding(p, p, p, p); return l; }

    static TextView text(Context c, String s, float sp, int color, boolean bold) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setTypeface(bold ? BOLD : PLAIN);
        t.setLineSpacing(0, 1.02f);
        t.setIncludeFontPadding(false);
        return t;
    }
    static TextView title(Context c, String s) { TextView t = text(c, s, 20, TEXT, true); if (android.os.Build.VERSION.SDK_INT >= 28) t.setAccessibilityHeading(true); return t; }

    static TextView button(Context c, String s, boolean main, View.OnClickListener click) {
        TextView t = text(c, s, 16, main ? INK : TEXT, true);
        t.setTextSize(17);
        t.setGravity(Gravity.CENTER);
        t.setMinHeight(dp(c, 52));
        t.setPadding(dp(c, 18), dp(c, 8), dp(c, 18), dp(c, 8));
        t.setBackground(press(main ? TEXT : RAISED, dp(c, 25), 0));
        t.setOnClickListener(click);
        asButton(t);
        return t;
    }
    static TextView chip(Context c, String s, boolean on, View.OnClickListener click) {
        TextView t = text(c, s, 16, on ? INK : TEXT, true);
        t.setGravity(Gravity.CENTER);
        t.setMinHeight(dp(c, 48));
        t.setPadding(dp(c, 16), dp(c, 6), dp(c, 16), dp(c, 6));
        t.setBackground(press(on ? SKY : RAISED, dp(c, 24), 0));
        t.setSelected(on);
        t.setOnClickListener(click);
        asButton(t);
        return t;
    }
    static ImageView icon(Context c, int res, int color, String name, View.OnClickListener click) {
        ImageView v = new ImageView(c);
        v.setImageResource(res);
        v.setImageTintList(ColorStateList.valueOf(color));
        v.setScaleType(ImageView.ScaleType.CENTER);
        v.setContentDescription(name);
        v.setBackground(press(0, dp(c, 24), 0));
        v.setOnClickListener(click);
        asButton(v);
        return v;
    }
    private static void asButton(View v) {
        v.setDefaultFocusHighlightEnabled(false);                                         // the ripple already shows it, in the right shape
        v.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override public void onInitializeAccessibilityNodeInfo(View h, android.view.accessibility.AccessibilityNodeInfo i) { super.onInitializeAccessibilityNodeInfo(h, i); i.setClassName("android.widget.Button"); }
        });
    }

    interface OnText { void entered(String text); }
    static EditText field(Context c, String hint, final OnText done) {
        final EditText e = new EditText(c);
        e.setHint(hint);
        e.setHintTextColor(MUTED);
        e.setTextColor(TEXT);
        e.setTextSize(17);
        e.setTypeface(PLAIN);
        e.setIncludeFontPadding(false);
        e.setSingleLine(true);
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        e.setImeOptions(EditorInfo.IME_ACTION_SEND);
        e.setBackground(round(RAISED, dp(c, 24), 0));
        e.setPadding(dp(c, 18), 0, dp(c, 18), 0);
        e.setMinHeight(dp(c, 48));
        e.setOnEditorActionListener(new TextView.OnEditorActionListener() { @Override public boolean onEditorAction(TextView v, int id, android.view.KeyEvent k) { submit(e, done); return true; } });
        return e;
    }
    static void submit(EditText e, OnText done) { String t = e.getText().toString().trim(); if (!t.isEmpty()) { e.setText(""); done.entered(t); } }

    static LinearLayout toggle(Context c, String name, String note, boolean on, final CompoundButton.OnCheckedChangeListener change) {
        LinearLayout r = row(c), words = column(c);
        words.addView(text(c, name, 16, TEXT, false));
        if (note != null) words.addView(text(c, note, 14, MUTED, false));
        r.addView(words, share());
        final Switch s = new Switch(c);
        s.setChecked(on);
        s.setContentDescription(name);
        s.setMinHeight(dp(c, 48));
        s.setPadding(dp(c, 12), 0, 0, 0);
        s.setOnCheckedChangeListener(change);
        r.addView(s);
        r.setMinimumHeight(dp(c, 52));
        r.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { s.toggle(); } });
        return r;
    }
}
