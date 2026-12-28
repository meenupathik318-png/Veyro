import in.veyro.core.*;
import java.io.File;
import java.nio.file.*;
import java.text.SimpleDateFormat;
import java.util.*;

/** The things people say all day, in English, Hinglish and Hindi (assets/everyday.json). Each has to come out as exactly that, without any AI. "ai": it's left to the AI, and never guessed. */
public class EverydayTest {
    /** The same as in the app's own test, where Android's pattern engine reads them. */
    static String read(String said, final long now) throws Exception {
        Understander u = new Understander(new LocalStore(File.createTempFile("mem", ".json"), () -> now), () -> now);
        StringBuilder b = new StringBuilder();
        for (Act x : u.read(said)) {
            if (b.length() > 0) b.append(' ');
            if (x.is("remind_me")) b.append("remind_me ").append(x.str("about")).append(' ').append(new SimpleDateFormat("EEE HH:mm", Locale.ENGLISH).format(new Date(now + x.num("seconds", 0) * 1000L))).append(x.str("days").isEmpty() ? "" : " days " + x.str("days"));
            else b.append(x);
        }
        return b.length() == 0 ? "ai" : b.toString();
    }
    public static void main(String[] a) throws Exception {
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Kolkata"));
        Calendar c = Calendar.getInstance(); c.clear(); c.set(2026, 11, 28, 21, 30);
        final long now = c.getTimeInMillis();
        int bad = 0, n = 0;
        for (Object o : Json.list(Json.object("{\"all\":" + new String(Files.readAllBytes(Paths.get(a.length > 0 ? a[0] : "core/test/assets/everyday.json")), "UTF-8") + "}").get("all"))) {
            List<Object> row = Json.list(o);
            String got = read((String) row.get(0), now);
            n++;
            if (!got.equals(row.get(1))) { bad++; System.out.println("MISS  " + row.get(0) + "\n      want " + row.get(1) + "\n      got  " + got); }
        }
        // a reminder that comes back
        final long[] t = {now};
        LocalStore s = new LocalStore(File.createTempFile("rem", ".json"), () -> t[0]);
        s.addReminder("Revise", now / 1000 + 3600, "0,1,2,3,4");
        t[0] += 2 * 3_600_000L;
        boolean ok = s.takeDue().toString().equals("[Revise]") && s.reminders().size() == 1 && (Long) s.reminders().get(0)[0] == now / 1000 + 3600 + 86400 && s.repeats("Revise").equals("0,1,2,3,4");
        t[0] += 3 * 86_400_000L; s.takeDue();                                              // Thursday night: Friday is next, and after that Monday
        ok &= (Long) s.reminders().get(0)[0] == now / 1000 + 3600 + 4 * 86400; t[0] += 86_400_000L; s.takeDue(); ok &= (Long) s.reminders().get(0)[0] == now / 1000 + 3600 + 7 * 86400;
        s.deleteReminder((Long) s.reminders().get(0)[0], "Revise"); ok &= s.reminders().isEmpty() && s.repeats("Revise").isEmpty();
        s.addReminder("Once", t[0] / 1000 - 5); ok &= s.takeDue().size() == 1 && s.reminders().isEmpty();
        if (!ok) { bad++; System.out.println("MISS  a reminder that comes back " + s.reminders().size()); }
        System.out.println(bad == 0 ? "ALL " + n + " EVERYDAY SENTENCES UNDERSTOOD" : bad + " of " + n + " MISSED");
        System.exit(bad == 0 ? 0 : 1);
    }
}
