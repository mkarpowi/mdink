package io.github.mkarpowi.mdink;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Just enough JSON to talk to the page and to mdink-talk. */
final class Json {
    private Json() { }

    static String quote(String s) {
        if (s == null) return "null";
        StringBuilder b = new StringBuilder(s.length() + 16).append('"');
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '"' || c == '\\') b.append('\\').append(c);
            else if (c == '\n') b.append("\\n");
            else if (c == '<') b.append("\\u003c");
            else if (c < 32 || c == 0x2028 || c == 0x2029 || Character.isSurrogate(c) && !paired(s, i)) b.append(String.format("\\u%04x", (int) c));
            else b.append(c);
        }
        return b.append('"').toString();
    }

    private static boolean paired(String s, int i) {
        return Character.isHighSurrogate(s.charAt(i)) ? i + 1 < s.length() && Character.isLowSurrogate(s.charAt(i + 1))
                : i > 0 && Character.isHighSurrogate(s.charAt(i - 1));
    }

    /** Keys and values in turn; strings are quoted, a Raw or a number is not. */
    static String of(Object... kv) {
        StringBuilder b = new StringBuilder("{");
        for (int i = 0; i < kv.length; i += 2) {
            if (i > 0) b.append(',');
            b.append(quote((String) kv[i])).append(':').append(value(kv[i + 1]));
        }
        return b.append('}').toString();
    }

    static String list(Iterable<?> xs) {
        StringBuilder b = new StringBuilder("[");
        for (Object x : xs) b.append(b.length() > 1 ? "," : "").append(value(x));
        return b.append(']').toString();
    }

    private static String value(Object v) {
        return v == null ? "null" : v instanceof String ? quote((String) v) : v.toString();
    }

    static Raw raw(String s) { return new Raw(s); }

    static final class Raw {
        final String s;
        Raw(String s) { this.s = s; }
        @Override public String toString() { return s; }
    }

    /** One object, as a map. Lists are Lists, numbers are Doubles. */
    @SuppressWarnings("unchecked") static Map<String, Object> read(String s) {
        Reader r = new Reader(s);
        Object x = r.any(0);
        if (!(x instanceof Map) || r.next() != 0) throw new IllegalArgumentException("not an object");
        return (Map<String, Object>) x;
    }

    private static final class Reader {
        private final String s; private int i;
        Reader(String s) { this.s = s; }

        /** The next letter that is not a space, or 0 at the end. */
        char next() { while (i < s.length() && s.charAt(i) <= ' ') i++; return i < s.length() ? s.charAt(i) : 0; }

        private void need(char c) { if (next() != c) throw new IllegalArgumentException(c + " expected at " + i); i++; }

        Object any(int deep) {
            char c = next();
            if (deep > 50) throw new IllegalArgumentException("too deep");
            if (c == '{') {
                Map<String, Object> m = new HashMap<>();
                i++;
                if (next() == '}') { i++; return m; }
                while (true) {
                    need('"');
                    String k = string();
                    need(':');
                    m.put(k, any(deep + 1));
                    if (next() == ',') i++; else { need('}'); return m; }
                }
            }
            if (c == '[') {
                List<Object> l = new ArrayList<>();
                i++;
                if (next() == ']') { i++; return l; }
                while (true) { l.add(any(deep + 1)); if (next() == ',') i++; else { need(']'); return l; } }
            }
            if (c == '"') { i++; return string(); }
            for (Object[] w : new Object[][]{{"true", Boolean.TRUE}, {"false", Boolean.FALSE}, {"null", null}}) if (s.startsWith((String) w[0], i)) { i += ((String) w[0]).length(); return w[1]; }
            int a = i;
            while (i < s.length() && "+-.0123456789eE".indexOf(s.charAt(i)) >= 0) i++;
            return Double.valueOf(s.substring(a, i));
        }

        private String string() {
            StringBuilder b = new StringBuilder();
            while (i < s.length()) {
                char c = s.charAt(i++);
                if (c == '"') return b.toString();
                if (c != '\\') { b.append(c); continue; }
                c = i < s.length() ? s.charAt(i++) : 0;
                int k = "nrtbf".indexOf(c);
                if (k >= 0) b.append("\n\r\t\b\f".charAt(k));
                else if (c == 'u' && i + 4 <= s.length()) { b.append((char) Integer.parseInt(s.substring(i, i + 4), 16)); i += 4; }
                else b.append(c);
            }
            throw new IllegalArgumentException("a string without an end");
        }
    }
}
