import in.veyro.core.*;
import java.nio.file.*;
import java.util.*;

public class Score {
    public static void main(String[] a) throws Exception {
        Map<String, Object> all = Json.object(new String(Files.readAllBytes(Paths.get(a[0]))));
        int bad = 0;
        for (String set : all.keySet()) {
            int good = 0, n = 0;
            for (Object c : Json.list(all.get(set))) {
                List<Object> row = Json.list(c), want = Json.list(row.get(2));
                Understander u = new Understander(null, System::currentTimeMillis);
                List<Act> got = new ArrayList<>();
                for (Object t : Json.list(row.get(1))) got = u.read((String) t);
                List<Act> acting = new ArrayList<>();
                for (Act x : got) if (!x.is("reply")) acting.add(x);
                boolean ok = acting.size() == want.size();
                for (int i = 0; ok && i < want.size(); i++) {
                    List<Object> w = Json.list(want.get(i));
                    ok = acting.get(i).tool.equals(w.get(0));
                    for (Map.Entry<String, Object> e : Json.map(w.get(1)).entrySet()) ok &= String.valueOf(acting.get(i).args.get(e.getKey())).equalsIgnoreCase(String.valueOf(e.getValue()));
                }
                n++;
                if (ok) good++; else System.out.println("  MISS " + row.get(1) + " want " + want + " got " + got);
            }
            System.out.println(set + ": " + good + "/" + n);
            bad += n - good;
        }
        System.exit(bad > 0 ? 1 : 0);
    }
}
