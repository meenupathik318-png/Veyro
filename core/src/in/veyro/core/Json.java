package in.veyro.core;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Small, strict JSON. Maps, lists, strings, numbers (Long or Double), booleans, null. */
public final class Json {
    private static final int MAX_DEPTH = 40;
    private final String s;
    private int i;

    private Json(String s) { this.s = s; }

    public static Object parse(String text) {
        Json j = new Json(text);
        Object v = j.value(0);
        j.space();
        if (j.i != text.length()) throw j.bad();
        return v;
    }

    @SuppressWarnings("unchecked")
    public static Map<String, Object> object(String text) {
        Object v = parse(text);
        if (!(v instanceof Map)) throw new IllegalArgumentException("not a JSON object");
        return (Map<String, Object>) v;
    }

    private IllegalArgumentException bad() { return new IllegalArgumentException("bad JSON at " + i); }

    private void space() { while (i < s.length() && s.charAt(i) <= ' ') i++; }

    private Object value(int depth) {
        if (depth > MAX_DEPTH) throw bad();
        space();
        if (i >= s.length()) throw bad();
        char c = s.charAt(i);
        if (c == '{') {
            i++;
            Map<String, Object> m = new LinkedHashMap<>();
            space();
            if (peek('}')) return m;
            while (true) {
                space();
                if (i >= s.length() || s.charAt(i) != '"') throw bad();
                String k = string();
                space();
                need(':');
                m.put(k, value(depth + 1));
                space();
                if (peek('}')) return m;
                need(',');
            }
        }
        if (c == '[') {
            i++;
            List<Object> l = new ArrayList<>();
            space();
            if (peek(']')) return l;
            while (true) {
                l.add(value(depth + 1));
                space();
                if (peek(']')) return l;
                need(',');
            }
        }
        if (c == '"') return string();
        for (Object[] w : new Object[][]{{"true", true}, {"false", false}, {"null", null}}) {
            if (s.startsWith((String) w[0], i)) { i += ((String) w[0]).length(); return w[1]; }
        }
        int from = i;
        while (i < s.length() && "+-0123456789.eE".indexOf(s.charAt(i)) >= 0) i++;
        String n = s.substring(from, i);
        try {
            if (n.indexOf('.') < 0 && n.indexOf('e') < 0 && n.indexOf('E') < 0) return Long.parseLong(n);
            return Double.parseDouble(n);
        } catch (NumberFormatException e) { throw bad(); }
    }

    private boolean peek(char c) {
        if (i < s.length() && s.charAt(i) == c) { i++; return true; }
        return false;
    }

    private void need(char c) { if (!peek(c)) throw bad(); }

    private String string() {
        StringBuilder b = new StringBuilder();
        i++;
        while (i < s.length()) {
            char c = s.charAt(i++);
            if (c == '"') return b.toString();
            if (c != '\\') { b.append(c); continue; }
            if (i >= s.length()) break;
            c = s.charAt(i++);
            int at = "bfnrt".indexOf(c);
            if (at >= 0) b.append("\b\f\n\r\t".charAt(at));
            else if (c == 'u') {
                if (i + 4 > s.length()) break;
                try { b.append((char) Integer.parseInt(s.substring(i, i + 4), 16)); } catch (NumberFormatException e) { throw bad(); }
                i += 4;
            } else b.append(c);
        }
        throw bad();
    }

    public static String write(Object v) { StringBuilder b = new StringBuilder(); write(v, b); return b.toString(); }

    private static void write(Object v, StringBuilder b) {
        if (v == null || v instanceof Boolean) b.append(v);
        else if (v instanceof Double || v instanceof Float) {
            double d = ((Number) v).doubleValue();
            if (Double.isNaN(d) || Double.isInfinite(d)) b.append("null"); else b.append(d);
        } else if (v instanceof Number) b.append(((Number) v).longValue());
        else if (v instanceof Map) {
            b.append('{');
            boolean first = true;
            for (Map.Entry<?, ?> e : ((Map<?, ?>) v).entrySet()) {
                if (!first) b.append(',');
                first = false;
                quote(String.valueOf(e.getKey()), b);
                b.append(':');
                write(e.getValue(), b);
            }
            b.append('}');
        } else if (v instanceof Iterable) {
            b.append('[');
            boolean first = true;
            for (Object o : (Iterable<?>) v) { if (!first) b.append(','); first = false; write(o, b); }
            b.append(']');
        } else quote(v.toString(), b);
    }

    private static void quote(String t, StringBuilder b) {
        b.append('"');
        for (int k = 0; k < t.length(); k++) {
            char c = t.charAt(k);
            if (c == '"' || c == '\\') b.append('\\').append(c);
            else if ("\b\f\n\r\t".indexOf(c) >= 0) b.append('\\').append("bfnrt".charAt("\b\f\n\r\t".indexOf(c)));
            else if (c < ' ' || c > '\u007f') b.append(String.format(java.util.Locale.US, "\\u%04x", (int) c));
            else b.append(c);
        }
        b.append('"');
    }

    // ---- typed reads that never throw on missing or wrong types
    public static String str(Map<String, Object> m, String k, String def) { Object v = m.get(k); return v instanceof String ? (String) v : def; }
    public static long num(Map<String, Object> m, String k, long def) { Object v = m.get(k); return v instanceof Number ? ((Number) v).longValue() : def; }
    public static double dbl(Map<String, Object> m, String k, double def) { Object v = m.get(k); return v instanceof Number ? ((Number) v).doubleValue() : def; }
    public static boolean bool(Map<String, Object> m, String k, boolean def) { Object v = m.get(k); return v instanceof Boolean ? (Boolean) v : def; }
    @SuppressWarnings("unchecked") public static Map<String, Object> map(Object v) { return v instanceof Map ? (Map<String, Object>) v : new LinkedHashMap<String, Object>(); }
    @SuppressWarnings("unchecked") public static List<Object> list(Object v) { return v instanceof List ? (List<Object>) v : new ArrayList<Object>(); }
}
