package in.veyro.core;

import java.util.LinkedHashMap;
import java.util.Map;

/** One thing to do: a tool and its arguments. The same names the PC version uses. */
public final class Act {
    public final String tool;
    public final Map<String, Object> args = new LinkedHashMap<>();

    public Act(String tool, Object... pairs) {
        this.tool = tool;
        for (int i = 0; i + 1 < pairs.length; i += 2) if (pairs[i + 1] != null) args.put((String) pairs[i], pairs[i + 1]);
    }

    public Act copy() { Act a = new Act(tool); a.args.putAll(args); return a; }
    public Act with(String k, Object v) { Act a = copy(); a.args.put(k, v); return a; }
    public String str(String k) { Object v = args.get(k); return v == null ? "" : String.valueOf(v); }
    public int num(String k, int def) { Object v = args.get(k); return v instanceof Number ? ((Number) v).intValue() : def; }
    public boolean is(String... names) { for (String n : names) if (tool.equals(n)) return true; return false; }
    @Override public String toString() { return tool + (args.isEmpty() ? "" : args.toString()); }
}
