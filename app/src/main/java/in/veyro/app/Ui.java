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

/** Veyro's look, in one place: calm surfaces, one blue for everything you can press, and the same sizes everywhere. Light or dark, like the phone. */
final class Ui {
    private Ui() {}
    /** One set of colours. INK is what's written on the blue. */
    static final class Look {
        final boolean light; final int bg, card, raised, line, text, muted, sky, tint, ink, amber, green, rose, violet, peach, sheet, edge, chosen;
        Look(boolean l, int... c) { light = l; bg = c[0]; card = c[1]; raised = c[2]; line = c[3]; text = c[4]; muted = c[5]; sky = c[6]; tint = c[7]; ink = c[8]; amber = c[9]; green = c[10]; rose = c[11]; violet = c[12]; peach = c[13]; sheet = c[14]; edge = c[15]; chosen = c[16]; }
    }
    static final Look DARK = new Look(false, Night.BG, Night.CARD, Night.RAISED, Night.LINE, Night.TEXT, Night.MUTED, Night.SKY, Night.TINT, Night.INK, Night.AMBER, Night.GREEN, Night.ROSE, Night.VIOLET, Night.PEACH, Night.SHEET, Night.EDGE, 0xff414c61),
            LIGHT = new Look(true, 0xfff4f6fa, 0xffffffff, 0xffe9eef6, 0xffe3e9f2, 0xff0f1b30, 0xff566580, 0xff1463dc, 0xffe4eefd, 0xffffffff, 0xff8f5400, 0xff0f7a4b, 0xffc02f4f, 0xff6546d2, 0xffb04a12, 0xffffffff, 0, 0xffffffff);
    /** What the app's own pages wear right now. */
    static Look look = DARK;
    static int BG, CARD, RAISED, LINE, TEXT, MUTED, SKY, TINT, AMBER, GREEN, ROSE, VIOLET, PEACH, INK, SHEET;
    static { wear(DARK); }
    static void wear(Look k) { look = k; BG = k.bg; CARD = k.card; RAISED = k.raised; LINE = k.line; TEXT = k.text; MUTED = k.muted; SKY = k.sky; TINT = k.tint; AMBER = k.amber; GREEN = k.green; ROSE = k.rose; VIOLET = k.violet; PEACH = k.peach; INK = k.ink; SHEET = k.sheet; }
    /** The clock and the battery in the right colour for what's behind them. */
    static void bars(android.view.Window w) {
        if (android.os.Build.VERSION.SDK_INT >= 30) { int m = android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS | android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS; if (w.getInsetsController() != null) w.getInsetsController().setSystemBarsAppearance(look.light ? m : 0, m); return; }
        int m = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR, v = w.getDecorView().getSystemUiVisibility();
        w.getDecorView().setSystemUiVisibility(look.light ? v | m : v & ~m);
    }
    static int mix(int a, int b, float f) { int o = 0xff000000; for (int s = 0; s <= 16; s += 8) o |= Math.round((a >> s & 255) * (1 - f) + (b >> s & 255) * f) << s; return o; }
    /** A breath of this colour, to put behind words. */
    static int soft(int color) { return mix(color, CARD, .82f); }
    /** The app's pages follow the phone, everything else is dark. */
    static Look of(Context c) { while (c instanceof android.content.ContextWrapper) { if (c instanceof MainActivity) return look; c = ((android.content.ContextWrapper) c).getBaseContext(); } return DARK; }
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
    static RippleDrawable press(int color, float radius, int line) { boolean pale = (color >>> 24) > 128 && (color >> 8 & 255) > 150; return new RippleDrawable(ColorStateList.valueOf((color >>> 24) == 0 ? 0x26808fa8 : pale ? 0x1f0f1b30 : 0x33ffffff), round(color, radius, line), round(0xffffffff, radius, 0)); }
    static LinearLayout.LayoutParams wide(Context c, int top) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        p.topMargin = dp(c, top);
        return p;
    }
    static LinearLayout.LayoutParams share() { return new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1); }

    static LinearLayout column(Context c) { LinearLayout l = new LinearLayout(c); l.setOrientation(LinearLayout.VERTICAL); return l; }
    static LinearLayout row(Context c) { LinearLayout l = new LinearLayout(c); l.setGravity(Gravity.CENTER_VERTICAL); l.setBaselineAligned(false); return l; }
    static LinearLayout card(Context c) { LinearLayout l = column(c); l.setBackground(surface(c)); int p = dp(c, 16); l.setPadding(p, p, p, p); return l; }

    /** The one kind of box there is. */
    static GradientDrawable surface(Context c) { Look k = of(c); GradientDrawable d = round(k.card, dp(c, 20), 0); d.setStroke(Math.max(1, dp(c, 1)), k.line); return d; }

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
    static TextView title(Context c, String s) { TextView t = text(c, s, 18, of(c).text, true); if (android.os.Build.VERSION.SDK_INT >= 28) t.setAccessibilityHeading(true); return t; }

    static TextView button(Context c, String s, boolean main, View.OnClickListener click) {
        Look k = of(c);
        TextView t = text(c, s, 17, main ? k.ink : k.text, true);
        t.setGravity(Gravity.CENTER);
        t.setMinHeight(dp(c, 52));
        t.setPadding(dp(c, 18), dp(c, 8), dp(c, 18), dp(c, 8));
        t.setBackground(press(main ? k.sky : k.raised, dp(c, 14), 0));
        t.setOnClickListener(click);
        asButton(t);
        return t;
    }
    static TextView chip(Context c, String s, boolean on, View.OnClickListener click) {
        Look k = of(c);
        TextView t = text(c, s, 16, on ? k.ink : k.text, true);
        t.setGravity(Gravity.CENTER);
        t.setMinHeight(dp(c, 48));
        t.setPadding(dp(c, 16), dp(c, 6), dp(c, 16), dp(c, 6));
        t.setBackground(press(on ? k.sky : k.raised, dp(c, 14), 0));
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
        l.setBackground(round(of(c).sheet, dp(c, 26), of(c).edge));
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
        w.setDimAmount(of(c).light ? .4f : .6f);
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
        TextView t = text(c, body, 16.5f, title.isEmpty() ? of(c).text : of(c).muted, false);
        t.setLineSpacing(0, 1.14f);
        return ask(c, title, t, yes, go, no, leave, must);
    }

    interface OnText { void entered(String text); }
    static EditText field(Context c, String hint, final OnText done) {
        final EditText e = new EditText(c);
        e.setHint(hint);
        e.setHintTextColor(of(c).muted);
        e.setTextColor(of(c).text);
        e.setTextSize(17);
        e.setTypeface(PLAIN);
        e.setIncludeFontPadding(false);
        e.setSingleLine(true);
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        e.setImeOptions(EditorInfo.IME_ACTION_SEND);
        e.setBackground(round(of(c).raised, dp(c, 14), 0));
        e.setPadding(dp(c, 18), 0, dp(c, 18), 0);
        e.setMinHeight(dp(c, 50));
        e.setOnEditorActionListener(new TextView.OnEditorActionListener() { @Override public boolean onEditorAction(TextView v, int id, android.view.KeyEvent k) { submit(e, done); return true; } });
        return e;
    }
    static void submit(EditText e, OnText done) { String t = e.getText().toString().trim(); if (!t.isEmpty()) { e.setText(""); done.entered(t); } }

    /** A switch that looks the same on every Android: a white knob in a bar that turns blue. */
    static Switch knob(Context c) {
        final Switch s = new Switch(c);
        Look k = of(c);
        GradientDrawable knob = round(0xffffffff, dp(c, 11), 0), bar = round(0xffffffff, dp(c, 14), 0);
        knob.setSize(dp(c, 22), dp(c, 22));
        bar.setSize(dp(c, 48), dp(c, 28));
        int in = dp(c, 3);
        android.graphics.drawable.LayerDrawable thumb = new android.graphics.drawable.LayerDrawable(new android.graphics.drawable.Drawable[]{knob});
        thumb.setLayerInset(0, in, in, in, in);                                            // an InsetDrawable would count as padding and push it over the edge
        s.setThumbDrawable(thumb);
        s.setThumbTintList(null);
        s.setTrackDrawable(bar);
        s.setTrackTintList(new ColorStateList(new int[][]{{android.R.attr.state_checked}, {}}, new int[]{k.light ? k.sky : 0xff3f86e0, k.light ? 0xff8b98ad : 0xff566175}));
        s.setSwitchMinWidth(dp(c, 48));
        s.setShowText(false);
        s.setTextOn("");
        s.setTextOff("");
        return s;
    }
    static LinearLayout toggle(Context c, String name, String note, boolean on, final CompoundButton.OnCheckedChangeListener change) {
        LinearLayout r = row(c), words = column(c);
        words.setPadding(0, dp(c, 7), 0, dp(c, 7));
        words.addView(text(c, name, 17, of(c).text, false));
        if (note != null) words.addView(text(c, note, 15, of(c).muted, false));
        r.addView(words, share());
        final Switch s = knob(c);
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
