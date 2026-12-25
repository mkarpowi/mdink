package io.github.mkarpowi.mdink;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** What is different between two texts, with the fewest changes (Myers, 1986). */
final class Diff {
    private Diff() { }
    private static final Pattern WORD = Pattern.compile("\\s+|[\\p{L}\\p{M}\\p{N}_]+|.", Pattern.DOTALL);

    static String[] words(String s) {
        List<String> l = new ArrayList<>();
        Matcher m = WORD.matcher(s);
        while (m.find()) l.add(m.group());
        return l.toArray(new String[0]);
    }

    /** The same number for the same words. */
    private static int[][] numbers(String[] a, String[] b) {
        Map<String, Integer> k = new HashMap<>();
        int[][] out = {new int[a.length], new int[b.length]};
        for (int t = 0; t < 2; t++) for (int i = 0; i < out[t].length; i++) {
            String s = (t == 0 ? a : b)[i];
            Integer n = k.get(s);
            if (n == null) k.put(s, n = k.size());
            out[t][i] = n;
        }
        return out;
    }

    /** The places that differ: from, to in a; from, to in b. With very many of them, one place from the first to the last. */
    static List<int[]> places(String[] x, String[] y, int most) {
        int[][] k = numbers(x, y);
        int[] a = k[0], b = k[1];
        int p = 0, q = 0;
        while (p < a.length && p < b.length && a[p] == b[p]) p++;
        while (q < a.length - p && q < b.length - p && a[a.length - 1 - q] == b[b.length - 1 - q]) q++;
        int n = a.length - p - q, m = b.length - p - q;
        List<int[]> out = new ArrayList<>();
        if (n == 0 && m == 0) return out;
        List<int[]> trace = n == 0 || m == 0 ? null : walk(a, b, p, n, m, most);
        if (trace == null) { out.add(new int[]{p, p + n, p, p + m}); return out; }
        int i = n, j = m;
        int[] now = null;
        for (int d = trace.size() - 1; i > 0 || j > 0; d--) {
            int[] v = trace.get(d);  // how far one step fewer had come; v[c + diagonal]
            int c = v.length / 2, g = i - j, from = d == 0 ? 0 : g == -d || g != d && v[c + g - 1] < v[c + g + 1] ? g + 1 : g - 1, i0 = d == 0 ? 0 : v[c + from], j0 = d == 0 ? 0 : i0 - from;
            int run = Math.min(i - i0, j - j0);  // the same words at the end of this step
            i -= run; j -= run;
            if (d == 0) break;
            if (run > 0 || now == null) { if (now != null) out.add(0, now); now = new int[]{p + i, p + i, p + j, p + j}; }
            now[0] = p + i0; now[2] = p + j0;
            i = i0; j = j0;
        }
        if (now != null) out.add(0, now);
        return out;
    }

    private static List<int[]> walk(int[] a, int[] b, int p, int n, int m, int most) {
        List<int[]> trace = new ArrayList<>();
        int[] v = new int[3];
        for (int d = 0; d <= Math.min(n + m, most); d++) {
            trace.add(v);
            int[] w = new int[2 * d + 5];
            int c = v.length / 2, e = w.length / 2;
            for (int g = -d; g <= d; g += 2) {
                int i = d == 0 ? 0 : g == -d || g != d && v[c + g - 1] < v[c + g + 1] ? v[c + g + 1] : v[c + g - 1] + 1, j = i - g;
                while (i < n && j < m && j >= 0 && a[p + i] == b[p + j]) { i++; j++; }
                w[e + g] = i;
                if (i >= n && j >= m) return trace;
            }
            v = w;
        }
        return null;
    }

    /** How much of a the start b stands for, when b is still being written; -1 if they have too little in common to tell. */
    static int reach(String[] x, String[] y, int most) {
        int[][] k = numbers(x, y);
        int[] a = k[0], b = k[1], v = new int[2 * most + 5];
        int n = a.length, m = b.length, c = most + 2;
        for (int d = 0; d <= most; d++) {
            int best = -1;
            for (int g = -d; g <= d; g += 2) {
                int i = d == 0 ? 0 : g == -d || g != d && v[c + g - 1] < v[c + g + 1] ? v[c + g + 1] : v[c + g - 1] + 1, j = i - g;
                while (i < n && j < m && j >= 0 && a[i] == b[j]) { i++; j++; }
                v[c + g] = i;
                if (j >= m && i <= n) best = Math.max(best, i);
            }
            if (best >= 0) return best;
        }
        return -1;
    }

    /** Old and new in one text: what goes in del, what comes in ins. Lines and spaces alone have a class, for a sign that can be seen. */
    static String html(String old, String text) {
        String[] a = words(old), b = words(text);
        List<int[]> all = places(a, b, 1500), l = new ArrayList<>();
        for (int[] h : all) {  // a lone space or comma that stayed between two changes only makes them harder to read
            int[] t = l.isEmpty() ? null : l.get(l.size() - 1);
            if (t != null && small(a, t[1], h[0])) { t[1] = h[1]; t[3] = h[3]; } else l.add(h.clone());
        }
        StringBuilder s = new StringBuilder();
        int i = 0;
        for (int[] h : l) {
            s.append(Markdown.escape(join(a, i, h[0])));
            String was = join(a, h[0], h[1]), is = join(b, h[2], h[3]), rest = "";
            if (was.trim().isEmpty() && is.trim().isEmpty()) {
                int c = 0;
                while (c < was.length() && c < is.length() && was.charAt(c) == is.charAt(c)) c++;
                s.append(was, 0, c); was = was.substring(c); is = is.substring(c);
                for (c = 0; c < was.length() && c < is.length() && was.charAt(was.length() - 1 - c) == is.charAt(is.length() - 1 - c); ) c++;
                rest = was.substring(was.length() - c); was = was.substring(0, was.length() - c); is = is.substring(0, is.length() - c);
            }
            tag(s, "del", was);
            tag(s, "ins", is);
            s.append(rest);
            i = h[1];
        }
        return s.append(Markdown.escape(join(a, i, a.length))).toString();
    }

    private static void tag(StringBuilder s, String t, String x) {
        if (!x.isEmpty()) s.append('<').append(t).append(!x.trim().isEmpty() ? ">" : x.indexOf('\n') >= 0 ? " class=\"n\">" : " class=\"s\">").append(Markdown.escape(x)).append("</").append(t).append('>');
    }

    private static boolean small(String[] a, int from, int to) {
        for (int i = from; i < to; i++) if (a[i].indexOf('\n') >= 0 || Character.isLetterOrDigit(a[i].codePointAt(0))) return false;
        return to - from <= 2;
    }

    private static String join(String[] a, int from, int to) {
        StringBuilder b = new StringBuilder();
        for (String s : Arrays.asList(a).subList(from, to)) b.append(s);
        return b.toString();
    }
}
