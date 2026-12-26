package in.veyro.standin;

import android.app.Activity;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;

/** A list of chats with a search, and chats with a box and a send button. Its parts have the names and the shape they have in WhatsApp, with made-up people. */
public final class Chats extends Activity {
    private static final String[] PEOPLE = {"Papa", "Amritansh Test", "Amit Test", "Study group", "Rahul Test"};
    private static final java.util.Map<String, Integer> UNREAD = new java.util.HashMap<>();
    static { UNREAD.put("Rahul Test", 1); UNREAD.put("Study group", 3); }
    private LinearLayout page;
    private boolean inChat, searching, only, calls;

    /** Who ("me", "" for the other one, or a name in a group), what, when. A line without a who is a divider. */
    private static final java.util.Map<String, java.util.List<String[]>> SAID = new java.util.HashMap<>();
    private static java.util.List<String[]> said(String who) {
        java.util.List<String[]> l = SAID.get(who);
        if (l != null) return l;
        l = new java.util.ArrayList<>();
        l.add(new String[]{null, "Yesterday"});
        String[][] m = who.equals("Study group") ? new String[][]{{"Rahul", "bhai kal ka plan kya hai?", "9:12 PM"}, {"me", "abhi pata nahi", "9:14 PM"}, {null, "Today"}, {null, "3 unread messages"}, {"Rahul", "movie chale kya 6 baje?", "10:20 AM"}, {"Rahul", "jaldi batao", "10:21 AM"}, {"Amit", "main bhi aaunga", "10:24 AM"}}
                : who.equals("Rahul Test") ? new String[][]{{"", "bhai kal ka plan kya hai?", "9:12 PM"}, {"me", "padhai", "9:14 PM"}, {null, "Today"}, {null, "1 unread message"}, {"", "movie chale kya 6 baje?", "10:20 AM"}}
                : new String[][]{{"", "bhai kal ka plan kya hai?", "9:12 PM"}, {"me", "dekhte hain", "9:14 PM"}, {null, "Today"}, {"", "movie chale kya 6 baje?", "10:20 AM"}};
        l.addAll(java.util.Arrays.asList(m));
        SAID.put(who, l);
        return l;
    }

    /** Three chats with news, the way messengers show them, with an answer box in the notification. */
    static void news(android.content.Context c) {
        android.app.NotificationManager m = c.getSystemService(android.app.NotificationManager.class);
        m.createNotificationChannel(new android.app.NotificationChannel("chats", "Chats", android.app.NotificationManager.IMPORTANCE_DEFAULT));
        String[][] all = {{"Papa", "beta kahan ho?", "ghar kab aaoge"}, {"SBK-BANK", "482913 is your OTP. Do not share it with anyone."}};
        int id = 10;
        for (String[] x : all) {
            android.app.Notification.MessagingStyle s = new android.app.Notification.MessagingStyle("Me");
            for (int i = 1; i < x.length; i++) s.addMessage(x[i], System.currentTimeMillis() - 60_000 * (x.length - i), x[0]);
            android.app.RemoteInput r = new android.app.RemoteInput.Builder("answer").setLabel("Reply").build();
            android.app.PendingIntent p = android.app.PendingIntent.getBroadcast(c, id, new android.content.Intent(c, Answer.class).putExtra("who", x[0]).putExtra("id", id), android.app.PendingIntent.FLAG_UPDATE_CURRENT | (android.os.Build.VERSION.SDK_INT >= 31 ? android.app.PendingIntent.FLAG_MUTABLE : 0));
            m.notify(id++, new android.app.Notification.Builder(c, "chats").setSmallIcon(android.R.drawable.ic_dialog_email).setStyle(s).addAction(new android.app.Notification.Action.Builder(null, "Reply", p).addRemoteInput(r).build()).build());
        }
    }
    public static final class Answer extends android.content.BroadcastReceiver {
        @Override public void onReceive(android.content.Context c, android.content.Intent i) {
            android.os.Bundle b = android.app.RemoteInput.getResultsFromIntent(i);
            Log.i("StandIn", "REPLY to " + i.getStringExtra("who") + ": " + (b == null ? "nothing" : b.getCharSequence("answer")));
            c.getSystemService(android.app.NotificationManager.class).cancel(i.getIntExtra("id", 0));
        }
    }

    @Override protected void onCreate(Bundle b) { super.onCreate(b); begin(getIntent()); }
    private String typed = "";
    private void begin(android.content.Intent i) {
        if (i.hasExtra("notify")) news(this);
        if (i.hasExtra("calls")) calls = true;
        String shared = i.getStringExtra(android.content.Intent.EXTRA_TEXT), who = i.getStringExtra("chat");
        typed = shared == null ? "" : shared;
        if (shared != null) Log.i("StandIn", "SHARED " + shared);
        if (i.hasExtra("password")) { fresh(); page.addView(text("Sign in", 24, 0)); EditText e = new EditText(this); e.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD); e.setText("hunter22"); if ("yes".equals(i.getStringExtra("password"))) e.setHint("Password"); page.addView(e); }
        else if (who != null) chat(who); else list("");
    }
    @Override protected void onNewIntent(android.content.Intent i) { super.onNewIntent(i); if (i.getExtras() != null) begin(i); else if (!inChat) list(""); }
    @Override public void onBackPressed() { if (inChat || searching) list(""); else super.onBackPressed(); }

    private TextView text(String s, int sp, int id) { TextView t = new TextView(this); t.setText(s); t.setTextSize(sp); t.setTextColor(0xff111111); t.setPadding(40, 30, 40, 30); if (id != 0) t.setId(id); return t; }
    private void fresh() { page = new LinearLayout(this); page.setOrientation(LinearLayout.VERTICAL); page.setPadding(0, 90, 0, 60); page.setBackgroundColor(0xffffffff); setContentView(page); }

    private void list(String filter) {
        fresh();
        inChat = searching = false;
        page.addView(text(calls ? "Calls" : "Chats", 26, 0));
        TextView s = text("Ask Meta AI or Search", 18, R.id.my_search_bar);
        s.setBackgroundColor(0xffeeeeee);
        s.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { search(); } });
        page.addView(s);
        LinearLayout rest = new LinearLayout(this);
        rest.setOrientation(LinearLayout.VERTICAL);
        LinearLayout all = page;
        page = rest;
        if (calls) page.addView(text("Papa, yesterday, missed call", 16, 0));
        else {
            LinearLayout f = new LinearLayout(this);
            for (final String name : new String[]{"All", "Unread"}) { TextView t = text(name, 15, 0); t.setClickable(true); t.setSelected(only == name.equals("Unread")); t.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { only = name.equals("Unread") && !only; list(""); } }); f.addView(t); }
            page.addView(f);
            rows(filter);
        }
        page = all;
        page.addView(rest, new LinearLayout.LayoutParams(-1, 0, 1));
        LinearLayout tabs = new LinearLayout(this);
        for (final String name : new String[]{"Chats", "Updates", "Calls"}) { TextView t = text(name, 14, 0); t.setGravity(Gravity.CENTER); t.setClickable(true); t.setSelected(calls == name.equals("Calls") && !name.equals("Updates")); t.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { calls = name.equals("Calls"); list(""); } }); tabs.addView(t, new LinearLayout.LayoutParams(0, -2, 1)); }
        page.addView(tabs);
    }
    private void search() {
        fresh();
        searching = true;
        final EditText e = new EditText(this);
        e.setId(R.id.search_input);
        e.setHint("Search");
        e.setSingleLine(true);
        page.addView(e);
        e.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence c, int a, int b, int d) { }
            @Override public void onTextChanged(CharSequence c, int a, int b, int d) { while (page.getChildCount() > 1) page.removeViewAt(1); rows(c.toString()); }
            @Override public void afterTextChanged(Editable x) { }
        });
        rows("");
        e.requestFocus();
    }
    private void rows(String filter) {
        float d = getResources().getDisplayMetrics().density;
        for (final String p : PEOPLE) if (p.toLowerCase().contains(filter.toLowerCase()) && (searching || !only || UNREAD.containsKey(p))) {
            LinearLayout r = new LinearLayout(this), mid = new LinearLayout(this), end = new LinearLayout(this);
            r.setId(R.id.contact_row_container);
            r.setClickable(true); r.setLongClickable(true);
            r.setGravity(Gravity.CENTER_VERTICAL);
            android.widget.ImageView photo = new android.widget.ImageView(this);
            photo.setId(R.id.contact_photo);
            photo.setImageResource(android.R.drawable.ic_menu_myplaces);
            photo.setContentDescription("Profile photo of " + p);
            photo.setClickable(true);
            r.addView(photo, new LinearLayout.LayoutParams((int) (56 * d), (int) (56 * d)));
            mid.setOrientation(LinearLayout.VERTICAL); end.setOrientation(LinearLayout.VERTICAL);
            java.util.List<String[]> l = said(p);
            String[] last = l.get(l.size() - 1);
            TextView name = text(p, 18, R.id.conversations_row_contact_name), msg = text((last[0] == null || last[0].isEmpty() || last[0].equals("me") ? "" : last[0] + ": ") + last[1], 14, R.id.single_msg_tv), when = text(last.length > 2 ? last[2] : "", 12, R.id.conversations_row_date);
            for (TextView t : new TextView[]{name, msg, when}) { t.setPadding((int) (10 * d), (int) (4 * d), (int) (10 * d), (int) (4 * d)); t.setSingleLine(true); }
            mid.addView(name); mid.addView(msg);
            end.addView(when);
            if (UNREAD.containsKey(p)) { TextView n = text(String.valueOf(UNREAD.get(p)), 12, R.id.conversations_row_message_count); n.setPadding((int) (10 * d), 0, 0, 0); n.setContentDescription(UNREAD.get(p) + (UNREAD.get(p) == 1 ? " unread message" : " unread messages")); end.addView(n); }
            r.addView(mid, new LinearLayout.LayoutParams(0, -2, 1));
            r.addView(end);
            r.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { chat(p); } });
            page.addView(r);
        }
    }

    private void chat(final String who) {
        fresh();
        UNREAD.remove(who);
        inChat = true;
        final float d = getResources().getDisplayMetrics().density;
        page.addView(text(who, 20, R.id.conversation_contact_name));
        TextView seen = text("last seen today at 10:35 AM", 12, R.id.conversation_contact_status);
        seen.setPadding(40, 0, 40, 10);
        page.addView(seen);
        final android.widget.ListView talk = new android.widget.ListView(this);
        talk.setId(android.R.id.list);
        talk.setDivider(null);
        talk.setStackFromBottom(false);
        final java.util.List<String[]> said = said(who);
        final android.widget.BaseAdapter rows = new android.widget.BaseAdapter() {
            @Override public int getCount() { return said.size(); }
            @Override public Object getItem(int i) { return said.get(i); }
            @Override public long getItemId(int i) { return i; }
            @Override public View getView(int i, View old, android.view.ViewGroup g) {
                String[] m = said.get(i);
                LinearLayout row = new LinearLayout(Chats.this), b = new LinearLayout(Chats.this), w = new LinearLayout(Chats.this);
                row.setId(R.id.conversation_row_root);
                int p = (int) (8 * d);
                row.setPadding(p, p / 2, p, p / 2);
                if (m[0] == null) { row.setGravity(Gravity.CENTER); TextView t = text(m[1], 13, m[1].contains("unread") ? 0 : R.id.conversation_row_date_divider); t.setPadding(p, p, p, p); row.addView(t); return row; }
                boolean mine = m[0].equals("me");
                row.setGravity(mine ? Gravity.END : Gravity.START);
                b.setId(R.id.main_layout);
                b.setOrientation(LinearLayout.VERTICAL);
                b.setBackgroundColor(mine ? 0xffd9fdd3 : 0xfff1f1f1);
                b.setPadding(p, p / 2, p, p / 2);
                boolean first = i == 0 || said.get(i - 1)[0] == null || !said.get(i - 1)[0].equals(m[0]);
                if (!mine && !m[0].isEmpty() && first) { TextView t = text(m[0], 13, R.id.name_in_group_tv); t.setPadding(0, 0, 0, 0); b.addView(t); }
                TextView t = text(m[1], 16, R.id.message_text), when = text(m[2], 11, R.id.date);
                t.setPadding(0, 0, 0, 0); when.setPadding(0, 0, p / 2, 0);
                t.setMaxWidth((int) (260 * d));
                w.setGravity(Gravity.BOTTOM);
                w.addView(t);
                LinearLayout.LayoutParams at = new LinearLayout.LayoutParams(-2, -2);
                at.leftMargin = p;
                w.addView(when, at);
                if (mine) { android.widget.ImageView tick = new android.widget.ImageView(Chats.this); tick.setId(R.id.status); tick.setImageResource(android.R.drawable.checkbox_on_background); tick.setContentDescription("Read"); w.addView(tick, new LinearLayout.LayoutParams((int) (14 * d), (int) (14 * d))); }
                b.addView(w);
                row.addView(b);
                return row;
            }
        };
        talk.setAdapter(rows);
        page.addView(talk, new LinearLayout.LayoutParams(-1, 0, 1));
        LinearLayout row = new LinearLayout(this);
        final EditText e = new EditText(this);
        e.setId(R.id.entry);
        e.setHint("Message");
        e.setText(typed);
        typed = "";
        row.addView(e, new LinearLayout.LayoutParams(0, -2, 1));
        final ImageButton b = new ImageButton(this);
        final Runnable which = new Runnable() { @Override public void run() { boolean some = e.length() > 0; b.setId(some ? R.id.send : R.id.voice_note_btn); b.setContentDescription(some ? "Send" : "Voice message"); b.setImageResource(some ? android.R.drawable.ic_menu_send : android.R.drawable.ic_btn_speak_now); } };
        which.run();                                                                      // the send button is only there once something is typed
        e.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence c, int a, int b, int d) { }
            @Override public void onTextChanged(CharSequence c, int a, int b, int d) { which.run(); }
            @Override public void afterTextChanged(Editable x) { }
        });
        b.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) {
            String t = e.getText().toString();
            if (t.isEmpty()) return;
            said.add(new String[]{"me", t, "10:40 AM"});
            rows.notifyDataSetChanged();
            e.setText("");
            Log.i("StandIn", "SENT to " + who + ": " + t);
        } });
        row.addView(b);
        page.addView(row);
    }
}
