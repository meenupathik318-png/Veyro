import in.veyro.core.*;
import java.io.*;
import java.util.*;

/** Reads JSON lists of turns from stdin, prints what the last one means. */
public class Dump {
    public static void main(String[] a) throws Exception {
        BufferedReader r = new BufferedReader(new InputStreamReader(System.in, "UTF-8"));
        for (String line; (line = r.readLine()) != null; ) {
            Understander u = new Understander(null, System::currentTimeMillis);
            List<Act> got = new ArrayList<>();
            try { for (Object t : Json.list(Json.parse(line))) got = u.read((String) t); }
            catch (RuntimeException e) { got = Collections.singletonList(new Act("CRASH", "why", e.toString())); }
            List<Object> out = new ArrayList<>();
            for (Act x : got) out.add(Arrays.asList(x.tool, x.args));
            System.out.println(Json.write(out));
        }
    }
}
