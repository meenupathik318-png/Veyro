package in.veyro.app;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.os.Bundle;
import android.view.accessibility.AccessibilityNodeInfo;
import in.veyro.core.Refused;
import java.util.Arrays;
import java.util.List;

/** Copy and paste, anywhere: into the box you're in, into a new note, or into any app that takes text. */
final class Clip {
    private Clip() {}
    /** Notes apps, the ones people really have. */
    private static final List<String> NOTES = Arrays.asList("com.google.android.keep", "com.samsung.android.app.notes", "com.miui.notes", "com.oneplus.note", "com.coloros.note", "com.nearme.note", "com.vivo.notes", "com.android.notes", "com.realme.note", "com.socialnmobile.dictapps.notepad.color.note", "com.microsoft.office.onenote",
            "notion.id", "com.evernote", "net.cozic.joplin", "com.transsion.notebook", "com.motorola.notes", "com.nothing.notes", "in.veyro.standin");

    static void put(final String t) { App.MAIN.post(() -> App.get().getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("Veyro", t))); }
    /** Worker thread. "" when there's nothing, or Android keeps it from us. */
    static String get() {
        final String[] got = {""};
        final java.util.concurrent.CountDownLatch l = new java.util.concurrent.CountDownLatch(1);
        App.MAIN.post(() -> Companion.focused(() -> {
            try { ClipData d = App.get().getSystemService(ClipboardManager.class).getPrimaryClip(); if (d != null && d.getItemCount() > 0) { CharSequence t = d.getItemAt(0).coerceToText(App.get()); if (t != null) got[0] = t.toString(); } } catch (RuntimeException ignored) { }
            l.countDown();
        }));
        try { l.await(2, java.util.concurrent.TimeUnit.SECONDS); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        return got[0].trim();
    }

    /** With hands: the words that are marked on the screen. */
    static boolean selected() {
        if (!Hands.ready()) return false;
        AccessibilityNodeInfo n = VeyroAccess.on.findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
        return n != null && !n.isPassword() && !String.valueOf(n.getPackageName()).equals(App.get().getPackageName()) && n.getTextSelectionStart() >= 0 && n.getTextSelectionStart() != n.getTextSelectionEnd() && n.performAction(AccessibilityNodeInfo.ACTION_COPY);
    }
    private static Intent send(String pkg, String t) { Intent i = new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, t).setPackage(pkg).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); return App.get().getPackageManager().resolveActivity(i, 0) == null ? null : i; }

    /** Worker thread. text "": whatever is copied. into "": the box that's open. */
    static String paste(String text, String into) {
        App a = App.get();
        String t = text.isEmpty() ? get() : text, where = into.toLowerCase(java.util.Locale.ROOT).trim();
        if (where.matches("(?:the |my |this )?(?:box|field|screen|here|app)|here|this|yahan?")) where = "";
        if (where.isEmpty()) {
            if (Hands.ready()) return here(t);
            if (t.isEmpty()) throw new Refused("Nothing is copied yet.");
            put(t);
            return "It's copied. Hold your finger on the box and tap Paste.";
        }
        if (t.isEmpty()) throw new Refused("Nothing is copied yet. Tell me what to write.");
        a.apps.all();
        String pkg = null;
        if (where.matches(".*\\b(?:notes?|notepad|note ?book|memo)\\b.*")) { for (String p : NOTES) if (a.apps.all().containsKey(p) && send(p, t) != null) { pkg = p; break; } }
        if (pkg == null) pkg = a.apps.find(where);
        if (pkg == null) { put(t); throw new Refused(where.contains("note") ? "There's no notes app on this phone that takes text. It's copied, so you can paste it anywhere." : "I couldn't find an app called " + into + ". It's copied, so you can paste it anywhere."); }
        Skills.blockedCheck(pkg);
        Intent i = send(pkg, t);
        put(t);
        if (i != null && !Arrays.asList(Skills.WHATSAPP).contains(pkg)) { a.startActivity(i); return "It's in " + a.apps.name(pkg) + "."; }
        if (Arrays.asList(Skills.WHATSAPP).contains(pkg)) { Skills.share(t); return "It's in WhatsApp. Pick the chat, and press send."; }
        a.apps.open(a, pkg);
        if (!Hands.ready()) return "I've opened " + a.apps.name(pkg) + " and the text is copied. Hold your finger on the box and tap Paste.";
        final String app = pkg;
        Hands.Item box = Hands.await(8000, Hands.in(app, s -> { for (Hands.Item x : s.items) if (x.type) return x; return null; }));
        if (box == null) { Hands.Item add = Hands.look().find("^(?:new|create|add|compose|write|take a note|नया)\\b"); if (add != null) { Hands.tap(add); box = Hands.await(5000, Hands.in(app, s -> { for (Hands.Item x : s.items) if (x.type) return x; return null; })); } }
        if (box == null) return "I've opened " + a.apps.name(pkg) + ", but found no box to write in. The text is copied: hold your finger where it should go and tap Paste.";
        if (!Hands.write(box, t)) throw new Refused("The box didn't take the text. It's copied, so you can paste it.");
        return "Written into " + a.apps.name(pkg) + ".";
    }

    /** At the cursor of the box that's being typed in, or into the only box there is. */
    private static String here(String t) {
        AccessibilityNodeInfo box = null;
        for (int i = 0; i < 6 && box == null; i++) { box = VeyroAccess.on.findFocus(AccessibilityNodeInfo.FOCUS_INPUT); if (box != null && (!box.isEditable() || String.valueOf(box.getPackageName()).equals(App.get().getPackageName()))) box = null; if (box == null) Hands.rest(200); }
        if (box == null) {
            Hands.Item one = null;
            for (Hands.Item x : Hands.look().items) if (x.type) { if (one != null) throw new Refused("There's more than one box. Tap the one you mean, then ask again."); one = x; }
            if (one == null) throw new Refused("There's no box to write in here.");
            Hands.tap(one);
            Hands.rest(400);
            box = VeyroAccess.on.findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
            if (box == null) { if (t.isEmpty()) throw new Refused("I couldn't get into that box."); if (Hands.write(one, t)) return "Pasted."; throw new Refused("The box didn't take the text."); }
        }
        if (box.isPassword()) throw new Refused("That's a password box, so I don't touch it.");
        Hands.guard(Hands.look());
        if (!t.isEmpty()) { put(t); Hands.rest(250); }
        String was = String.valueOf(box.getText() == null || (android.os.Build.VERSION.SDK_INT >= 26 && box.isShowingHintText()) ? "" : box.getText());
        if (box.performAction(AccessibilityNodeInfo.ACTION_PASTE)) { Hands.rest(350); if (box.refresh() && !String.valueOf(box.getText()).equals(was)) return "Pasted."; }
        if (t.isEmpty()) throw new Refused("Nothing is copied, or this box doesn't take it.");
        Bundle b = new Bundle();
        int at = Math.max(0, Math.min(was.length(), box.getTextSelectionEnd() < 0 ? was.length() : box.getTextSelectionEnd()));
        b.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, was.substring(0, at) + t + was.substring(at));
        if (!box.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, b)) throw new Refused("This box doesn't take text from me. It's copied: hold your finger on it and tap Paste.");
        return "Written.";
    }
}
