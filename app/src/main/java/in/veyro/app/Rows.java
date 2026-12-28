package in.veyro.app;

import android.content.Context;
import android.content.res.ColorStateList;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Lines that lead somewhere: a coloured sign, what it is, and what's in it. A hair of light between them instead of boxes. */
final class Rows {
    private Rows() {}
    static LinearLayout row(Context c, int icon, int color, String name, String note, View.OnClickListener click) {
        LinearLayout r = Ui.row(c), w = Ui.column(c);
        r.setMinimumHeight(Ui.dp(c, note == null ? 54 : 65));
        r.setPadding(Ui.dp(c, 4), Ui.dp(c, 8), Ui.dp(c, 2), Ui.dp(c, 8));
        ImageView i = new ImageView(c);
        i.setImageResource(icon);
        i.setImageTintList(ColorStateList.valueOf(color));
        r.addView(i, new LinearLayout.LayoutParams(Ui.dp(c, 25), Ui.dp(c, 25)));
        TextView n = Ui.text(c, name, 17, Ui.TEXT, true);
        n.setMaxLines(2);
        n.setEllipsize(android.text.TextUtils.TruncateAt.END);
        w.addView(n);
        if (note != null) { TextView t = Ui.text(c, note, 14.5f, Ui.MUTED, false); t.setMaxLines(2); t.setEllipsize(android.text.TextUtils.TruncateAt.END); w.addView(t, Ui.wide(c, 2)); }
        w.setPadding(Ui.dp(c, 17), 0, Ui.dp(c, 8), 0);
        r.addView(w, Ui.share());
        if (click != null) {
            ImageView g = new ImageView(c);
            g.setImageResource(R.drawable.ic_next);
            g.setImageTintList(ColorStateList.valueOf(0xff6b7aa6));
            r.addView(g, new LinearLayout.LayoutParams(Ui.dp(c, 22), Ui.dp(c, 22)));
            r.setBackground(Ui.press(0, Ui.dp(c, 16), 0));
            r.setOnClickListener(click);
            r.setDefaultFocusHighlightEnabled(false);
        }
        return r;
    }
    /** With a button at the end instead of the arrow. */
    static LinearLayout with(Context c, int icon, int color, String name, String note, View.OnClickListener click, int button, String what, View.OnClickListener press) {
        LinearLayout r = row(c, icon, color, name, note, click);
        if (click != null) r.removeViewAt(r.getChildCount() - 1);
        r.addView(Ui.icon(c, button, Ui.MUTED, what, press), new LinearLayout.LayoutParams(Ui.dp(c, 46), Ui.dp(c, 46)));
        return r;
    }
    static void add(LinearLayout into, View row) {
        if (into.getChildCount() > 0) { View l = new View(into.getContext()); l.setBackgroundColor(0x1fa9c4ff); LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, Math.max(1, Ui.dp(into.getContext(), .8f))); p.leftMargin = Ui.dp(into.getContext(), 46); into.addView(l, p); }
        into.addView(row);
    }
    /** Two or three choices in one glass bar. */
    static LinearLayout choice(final Context c, final String[] names, int at, final java.util.function.IntConsumer picked) {
        final LinearLayout r = Ui.row(c);
        r.setBackground(Ui.round(0x3a0a1022, Ui.dp(c, 23), 0));
        int p = Ui.dp(c, 4);
        r.setPadding(p, p, p, p);
        for (int i = 0; i < names.length; i++) {
            final int n = i;
            TextView t = Ui.text(c, names[i], 15.5f, Ui.TEXT, true);
            t.setGravity(android.view.Gravity.CENTER);
            t.setSingleLine(true);
            t.setMinHeight(Ui.dp(c, 38));
            t.setPadding(Ui.dp(c, 6), 0, Ui.dp(c, 6), 0);
            t.setOnClickListener(v -> { v.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY); picked.accept(n); });
            t.setDefaultFocusHighlightEnabled(false);
            r.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
        }
        choose(r, at);
        return r;
    }
    static void choose(LinearLayout r, int at) { for (int i = 0; i < r.getChildCount(); i++) { TextView t = (TextView) r.getChildAt(i); t.setSelected(i == at); t.setTextColor(i == at ? Ui.INK : 0xffd3dcf4); t.setBackground(Ui.press(i == at ? 0xfff4f6fb : 0, Ui.dp(r.getContext(), 19), 0)); } }
}
