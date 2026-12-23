package io.github.mkarpowi.mdink;

/** Just enough JSON to talk to the page. */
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
}
