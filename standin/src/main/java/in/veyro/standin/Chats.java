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

/** A list of chats with a search, and a chat with a box and a send button. Laid out like a usual messenger, with made-up people. */
public final class Chats extends Activity {
    private static final String[] PEOPLE = {"Papa", "Amritansh Test", "Amit Test", "Study group", "Rahul Test"};
    private LinearLayout page;
    private boolean inChat, searching;

    @Override protected void onCreate(Bundle b) { super.onCreate(b); begin(getIntent()); }
    private String typed = "";
    private void begin(android.content.Intent i) {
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
        page.addView(text("Chats", 26, 0));
        TextView s = text("Search", 18, R.id.my_search_bar);
        s.setBackgroundColor(0xffeeeeee);
        s.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { search(); } });
        page.addView(s);
        rows(filter);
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
        for (final String p : PEOPLE) if (p.toLowerCase().contains(filter.toLowerCase())) {
            LinearLayout r = new LinearLayout(this);
            r.setOrientation(LinearLayout.VERTICAL);
            r.setClickable(true);
            r.addView(text(p, 19, R.id.conversations_row_contact_name));
            r.addView(text("Last message from " + p, 14, 0));
            r.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { chat(p); } });
            page.addView(r);
        }
    }
    private void chat(final String who) {
        fresh();
        inChat = true;
        page.addView(text(who, 22, R.id.conversation_contact_name));
        final LinearLayout talk = new LinearLayout(this);
        talk.setOrientation(LinearLayout.VERTICAL);
        talk.addView(text("bhai kal ka plan kya hai?", 17, R.id.message_text));
        talk.addView(text("movie chale kya 6 baje?", 17, R.id.message_text));
        page.addView(talk, new LinearLayout.LayoutParams(-1, 0, 1));
        LinearLayout row = new LinearLayout(this);
        final EditText e = new EditText(this);
        e.setId(R.id.entry);
        e.setHint("Message");
        e.setText(typed);
        typed = "";
        row.addView(e, new LinearLayout.LayoutParams(0, -2, 1));
        ImageButton b = new ImageButton(this);
        b.setId(R.id.send);
        b.setContentDescription("Send");
        b.setImageResource(android.R.drawable.ic_menu_send);
        b.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) {
            String t = e.getText().toString();
            if (t.isEmpty()) return;
            TextView m = text(t, 17, R.id.message_text);
            m.setGravity(Gravity.END);
            talk.addView(m);
            e.setText("");
            Log.i("StandIn", "SENT to " + who + ": " + t);
        } });
        row.addView(b);
        page.addView(row);
    }
}
