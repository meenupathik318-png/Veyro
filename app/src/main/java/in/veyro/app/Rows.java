package in.veyro.app;

import android.content.Context;
import android.content.res.ColorStateList;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Lines that lead somewhere, together in one box: a sign, what it is, and what's in it. */
final class Rows {
    private Rows() {}
    /** A sign on its own little square. Always the same blue, so nothing shouts. */
    static ImageView sign(Context c, int icon) {
        ImageView i = new ImageView(c);
        i.setImageResource(icon);
        i.setImageTintList(ColorStateList.valueOf(Ui.of(c).sky));
        i.setBackground(Ui.round(Ui.of(c).tint, Ui.dp(c, 12), 0));
        int p = Ui.dp(c, 8);
        i.setPadding(p, p, p, p);
        return i;
    }
    static LinearLayout.LayoutParams square(Context c) { return new LinearLayout.LayoutParams(Ui.dp(c, 38), Ui.dp(c, 38)); }
    static LinearLayout row(Context c, int icon, String name, String note, View.OnClickListener click) {
        LinearLayout r = Ui.row(c), w = Ui.column(c);
        r.setMinimumHeight(Ui.dp(c, note == null ? 58 : 66));
        r.setPadding(Ui.dp(c, 14), Ui.dp(c, 9), Ui.dp(c, 12), Ui.dp(c, 9));
        r.addView(sign(c, icon), square(c));
        TextView n = Ui.text(c, name, 17, Ui.of(c).text, true);
        n.setMaxLines(2);
        n.setEllipsize(android.text.TextUtils.TruncateAt.END);
        w.addView(n);
        if (note != null) { TextView t = Ui.text(c, note, 15, Ui.of(c).muted, false); t.setMaxLines(2); t.setEllipsize(android.text.TextUtils.TruncateAt.END); w.addView(t, Ui.wide(c, 2)); }
        w.setPadding(Ui.dp(c, 14), 0, Ui.dp(c, 8), 0);
        r.addView(w, Ui.share());
        if (click != null) {
            ImageView g = new ImageView(c);
            g.setImageResource(R.drawable.ic_next);
            g.setImageTintList(ColorStateList.valueOf(Ui.of(c).muted));
            r.addView(g, new LinearLayout.LayoutParams(Ui.dp(c, 20), Ui.dp(c, 20)));
            r.setBackground(Ui.press(0, Ui.dp(c, 18), 0));
            r.setOnClickListener(click);
            r.setDefaultFocusHighlightEnabled(false);
        }
        return r;
    }
    /** With a button at the end instead of the arrow. */
    static LinearLayout with(Context c, int icon, String name, String note, View.OnClickListener click, int button, String what, View.OnClickListener press) {
        LinearLayout r = row(c, icon, name, note, click);
        r.setPadding(r.getPaddingLeft(), r.getPaddingTop(), Ui.dp(c, 6), r.getPaddingBottom());
        if (click != null) r.removeViewAt(r.getChildCount() - 1);
        r.addView(Ui.icon(c, button, Ui.of(c).muted, what, press), new LinearLayout.LayoutParams(Ui.dp(c, 48), Ui.dp(c, 48)));
        return r;
    }
    /** A switch as such a line. icon 0: none. */
    static LinearLayout toggle(Context c, int icon, String name, String note, boolean on, android.widget.CompoundButton.OnCheckedChangeListener then) {
        LinearLayout r = Ui.toggle(c, name, note, on, then);
        ((TextView) ((LinearLayout) r.getChildAt(0)).getChildAt(0)).setTypeface(Ui.BOLD);
        if (icon != 0) { LinearLayout.LayoutParams p = square(c); p.rightMargin = Ui.dp(c, 14); r.addView(sign(c, icon), 0, p); }
        r.setPadding(Ui.dp(c, icon != 0 ? 14 : 16), Ui.dp(c, 4), Ui.dp(c, 12), Ui.dp(c, 4));
        r.setMinimumHeight(Ui.dp(c, note == null ? 58 : 66));
        return r;
    }
    /** Into a column that holds nothing else: it becomes the box. */
    static void add(LinearLayout into, View row) { add(into, row, 66); }
    static void add(LinearLayout into, View row, int left) {
        Context c = into.getContext();
        if (into.getChildCount() == 0) into.setBackground(Ui.surface(c));
        else { View l = new View(c); l.setBackgroundColor(Ui.of(c).line); LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, Math.max(1, Ui.dp(c, 1))); p.leftMargin = Ui.dp(c, left); into.addView(l, p); }
        into.addView(row);
    }
    /** The name of a group of lines. */
    static TextView head(LinearLayout into, String name) {
        TextView t = Ui.title(into.getContext(), name);
        t.setPadding(Ui.dp(into.getContext(), 4), 0, 0, 0);
        into.addView(t, Ui.wide(into.getContext(), into.getChildCount() == 0 ? 0 : 24));
        return t;
    }
    /** A square with a sign and a word, for what you do most. */
    static LinearLayout tile(Context c, int icon, String name, String note, View.OnClickListener click) {
        LinearLayout t = Ui.column(c);
        android.graphics.drawable.GradientDrawable box = Ui.surface(c);
        t.setBackground(new android.graphics.drawable.RippleDrawable(ColorStateList.valueOf(0x26808fa8), box, box));
        t.setOnClickListener(v -> { v.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY); click.onClick(v); });
        t.setDefaultFocusHighlightEnabled(false);
        TextView n = Ui.text(c, name, note == null ? 15.5f : 17, Ui.of(c).text, true);
        n.setMaxLines(note == null ? 1 : 2);
        n.setEllipsize(android.text.TextUtils.TruncateAt.END);
        if (note == null) {
            t.setGravity(android.view.Gravity.CENTER);
            t.setPadding(Ui.dp(c, 6), Ui.dp(c, 13), Ui.dp(c, 6), Ui.dp(c, 12));
            ImageView i = new ImageView(c);
            i.setImageResource(icon);
            i.setImageTintList(ColorStateList.valueOf(Ui.of(c).sky));
            t.addView(i, new LinearLayout.LayoutParams(Ui.dp(c, 26), Ui.dp(c, 26)));
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2);
            p.topMargin = Ui.dp(c, 7);
            t.addView(n, p);
        } else {
            int p = Ui.dp(c, 15);
            t.setPadding(p, p, Ui.dp(c, 10), Ui.dp(c, 14));
            t.addView(sign(c, icon), square(c));
            t.addView(n, Ui.wide(c, 12));
            TextView m = Ui.text(c, note, 15, Ui.of(c).muted, false);
            m.setMaxLines(2);
            m.setEllipsize(android.text.TextUtils.TruncateAt.END);
            t.addView(m, Ui.wide(c, 2));
        }
        return t;
    }
    static LinearLayout beside(Context c, View... all) { LinearLayout r = Ui.row(c); for (View v : all) { LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -1, 1); p.leftMargin = r.getChildCount() == 0 ? 0 : Ui.dp(c, 10); r.addView(v, p); } return r; }

    /** Two or three choices in one bar. */
    static LinearLayout choice(final Context c, final String[] names, int at, final java.util.function.IntConsumer picked) {
        final LinearLayout r = Ui.row(c);
        r.setBackground(Ui.round(Ui.of(c).raised, Ui.dp(c, 14), 0));
        int p = Ui.dp(c, 4);
        r.setPadding(p, p, p, p);
        for (int i = 0; i < names.length; i++) {
            final int n = i;
            TextView t = Ui.text(c, names[i], 16, Ui.of(c).text, true);
            t.setGravity(android.view.Gravity.CENTER);
            t.setSingleLine(true);
            t.setMinHeight(Ui.dp(c, 42));
            t.setPadding(Ui.dp(c, 6), 0, Ui.dp(c, 6), 0);
            t.setOnClickListener(v -> { v.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY); picked.accept(n); });
            t.setDefaultFocusHighlightEnabled(false);
            r.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
        }
        choose(r, at);
        return r;
    }
    static void choose(LinearLayout r, int at) { Ui.Look k = Ui.of(r.getContext()); for (int i = 0; i < r.getChildCount(); i++) { TextView t = (TextView) r.getChildAt(i); t.setSelected(i == at); t.setTextColor(i == at ? k.text : k.muted); t.setBackground(Ui.press(i == at ? k.chosen : 0, Ui.dp(r.getContext(), 11), 0)); } }
}
