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

/** Veyro's look, in one place: the ink of a night sky, and light in the colours of the hours. */
final class Ui {
    private Ui() {}
    static final int BG = 0xff0a1022, CARD = 0xff141d38, RAISED = 0xff1e2a50, LINE = 0xff1c2747, TEXT = 0xfff4f6fb, MUTED = 0xff9aa8cc, SKY = 0xff7cc4ff, AMBER = 0xffffc46b, GREEN = 0xff8fe3c0, ROSE = 0xffff9fb0, VIOLET = 0xffc9a8ff, PEACH = 0xffffb98c, INK = 0xff0a1022, SHEET = 0xff131c36, EDGE = 0x28a9c4ff;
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

    /** A question or an explanation in Veyro's own look, at the bottom where your thumb is. no: "" for none. Only a button closes it when it must be answered. */
    static android.app.Dialog ask(Context c, String title, View body, String yes, final Runnable go, String no, final Runnable leave, boolean must) {
        final android.app.Dialog d = new android.app.Dialog(c);
        d.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);
        LinearLayout l = column(c);
        int p = dp(c, 22);
        l.setPadding(p, p, p, dp(c, 18));
        l.setBackground(round(SHEET, dp(c, 30), EDGE));
        if (!title.isEmpty()) l.addView(title(c, title));
        final int tall = c.getResources().getDisplayMetrics().heightPixels * 11 / 20;
        android.widget.ScrollView s = new android.widget.ScrollView(c) { @Override protected void onMeasure(int w, int h) { super.onMeasure(w, MeasureSpec.makeMeasureSpec(tall, MeasureSpec.AT_MOST)); } };
        s.setVerticalFadingEdgeEnabled(true);
        s.addView(body);
        l.addView(s, wide(c, title.isEmpty() ? 0 : 8));
        LinearLayout r = row(c);
        if (!no.isEmpty()) r.addView(button(c, no, false, new View.OnClickListener() { @Override public void onClick(View v) { d.dismiss(); if (leave != null) leave.run(); } }), share());
        LinearLayout.LayoutParams y = share();
        y.leftMargin = no.isEmpty() ? 0 : dp(c, 10);
        r.addView(button(c, yes, true, new View.OnClickListener() { @Override public void onClick(View v) { d.dismiss(); if (go != null) go.run(); } }), y);
        l.addView(r, wide(c, 18));
        d.setContentView(l);
        d.setCancelable(!must);
        android.view.Window w = d.getWindow();
        w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0));
        w.setDimAmount(.6f);
        w.setGravity(Gravity.BOTTOM);
        w.setWindowAnimations(android.R.style.Animation_InputMethod);
        android.view.WindowManager.LayoutParams a = w.getAttributes();
        a.width = Math.min(c.getResources().getDisplayMetrics().widthPixels - dp(c, 20), dp(c, 460));
        a.y = dp(c, 12);
        w.setAttributes(a);
        d.show();
        return d;
    }
    static android.app.Dialog ask(Context c, String title, String body, String yes, Runnable go, String no, Runnable leave, boolean must) {
        TextView t = text(c, body, 16.5f, title.isEmpty() ? TEXT : 0xffd9d6d0, false);
        t.setLineSpacing(0, 1.14f);
        return ask(c, title, t, yes, go, no, leave, must);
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
