package io.github.mkarpowi.mdink;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** The text of one file. Every line keeps its own ending, so a line that was not edited is written back byte for byte. */
final class Doc {
    private static final class Change {
        final int at; final List<String> out, in;
        Change(int at, List<String> out, List<String> in) { this.at = at; this.out = out; this.in = in; }
    }

    private List<String> lines = new ArrayList<>();
    private final ArrayDeque<Change> undo = new ArrayDeque<>(), redo = new ArrayDeque<>();
    private String nl = "\n";
    private boolean bom;
    /** Not UTF-8: it can be read, but not written, since some letters may be guessed. */
    boolean foreign;

    Doc(byte[] b) {
        bom = b.length > 2 && (b[0] & 255) == 0xEF && (b[1] & 255) == 0xBB && (b[2] & 255) == 0xBF;
        int skip = bom ? 3 : 0;
        String s;
        try {
            s = StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(b, skip, b.length - skip)).toString();
        } catch (CharacterCodingException e) {
            foreign = true;
            s = new String(b, Charset.forName("windows-1250"));
        }
        lines = split(s);
        int crlf = 0, lf = 0, cr = 0;
        for (String l : lines) if (l.endsWith("\r\n")) crlf++; else if (l.endsWith("\n")) lf++; else if (l.endsWith("\r")) cr++;
        if (crlf > lf) nl = "\r\n"; if (cr > lf && cr > crlf) nl = "\r";
    }

    /** Lines with their endings; the last one has none, and may be empty. */
    private static List<String> split(String s) {
        List<String> out = new ArrayList<>();
        int a = 0;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c != '\n' && c != '\r') continue;
            if (c == '\r' && i + 1 < s.length() && s.charAt(i + 1) == '\n') i++;
            out.add(s.substring(a, i + 1));
            a = i + 1;
        }
        out.add(s.substring(a));
        return out;
    }

    private static String bare(String l) {
        int n = l.length();
        while (n > 0 && (l.charAt(n - 1) == '\n' || l.charAt(n - 1) == '\r')) n--;
        return l.substring(0, n);
    }

    String text() {
        StringBuilder b = new StringBuilder();
        for (String l : lines) b.append(l);
        return b.toString();
    }

    byte[] bytes() {
        byte[] t = text().getBytes(StandardCharsets.UTF_8);
        if (!bom) return t;
        byte[] b = Arrays.copyOf(new byte[]{(byte) 0xEF, (byte) 0xBB, (byte) 0xBF}, t.length + 3);
        System.arraycopy(t, 0, b, 3, t.length);
        return b;
    }

    int size() { return lines.size(); }

    /** Lines a to z, both included, as the page sees them. */
    String source(int a, int z) {
        StringBuilder b = new StringBuilder();
        for (int i = Math.max(a, 0); i <= z && i < lines.size(); i++) b.append(i > a ? "\n" : "").append(bare(lines.get(i)));
        return b.toString();
    }

    private void change(int at, int gone, List<String> in) {
        in = new ArrayList<>(in);
        for (int i = 0; i < in.size(); i++) if (in.get(i).equals("\n") && (i > 0 ? in.get(i - 1) : at > 0 ? lines.get(at - 1) : "").endsWith("\r")) in.set(i, "\r");
        while (at + gone < lines.size() && lines.get(at + gone).equals("\n") && (in.size() > 0 ? in.get(in.size() - 1) : at > 0 ? lines.get(at - 1) : "").endsWith("\r")) { in.add("\r"); gone++; }
        List<String> old = new ArrayList<>(lines.subList(at, at + gone));
        if (old.equals(in)) return;
        apply(at, gone, in);
        undo.push(new Change(at, old, in));
        if (undo.size() > 500) undo.removeLast();
        redo.clear();
    }

    private void apply(int at, int gone, List<String> in) {
        List<String> next = new ArrayList<>(lines.size() + in.size());
        next.addAll(lines.subList(0, at));
        next.addAll(in);
        next.addAll(lines.subList(at + gone, lines.size()));
        lines = next;
    }

    /** New text as lines; those that stay the same at either end keep the endings they had. */
    private List<String> made(String text, int a, int gone) {
        String[] n = text.replace("\r\n", "\n").replace('\r', '\n').split("\n", -1);
        boolean last = a + gone >= lines.size();
        List<String> in = new ArrayList<>();
        for (int i = 0; i < n.length; i++) in.add(n[i] + (last && i == n.length - 1 ? "" : nl));
        for (int i = 0; i < Math.min(n.length, gone) && bare(lines.get(a + i)).equals(n[i]); i++)
            if (lines.get(a + i).equals(n[i]) != (last && i == n.length - 1)) break; else in.set(i, lines.get(a + i));  // only the last line of a file has no ending
        for (int i = 1; i <= Math.min(n.length, gone) && bare(lines.get(a + gone - i)).equals(n[n.length - i]); i++) in.set(n.length - i, lines.get(a + gone - i));
        return in;
    }

    /** Puts new text where old was. If old is not at line a any more, nothing happens and the answer is false. */
    boolean replace(int a, int z, String old, String text) {
        if (a < 0 || z >= lines.size() || a > z || !source(a, z).equals(old)) return false;
        if (text.equals(old)) return true;
        int gone = z - a + 1;
        if (text.trim().isEmpty() && lines.size() > gone) {  // an emptied piece leaves no hole
            boolean above = a == 0 || bare(lines.get(a - 1)).trim().isEmpty(), below = z + 1 < lines.size() && bare(lines.get(z + 1)).trim().isEmpty();
            if (above && below && z + 2 < lines.size()) gone++;
            if (a + gone < lines.size()) { change(a, gone, new ArrayList<String>()); return true; }
        }
        change(a, gone, made(text, a, gone));
        return true;
    }

    /** Like replace, but line for line: only the lines that differ are touched, and the rest keep their endings. */
    boolean put(int a, int z, String old, String text) {
        if (a < 0 || z >= lines.size() || a > z || !source(a, z).equals(old)) return false;
        String[] o = old.split("\n", -1), n = text.replace("\r\n", "\n").replace('\r', '\n').split("\n", -1);
        int p = 0, q = 0;
        while (p < o.length && p < n.length && o[p].equals(n[p])) p++;
        while (q < o.length - p && q < n.length - p && o[o.length - 1 - q].equals(n[n.length - 1 - q])) q++;
        if (p == o.length && p == n.length) return true;
        if (z == lines.size() - 1 && q == 0 && p == n.length) p--;  // the end of the file is cut off: the line before it is now the last, and has no ending
        boolean last = z == lines.size() - 1 && q == 0;
        List<String> in = new ArrayList<>();
        for (int i = p; i < n.length - q; i++) in.add(n[i] + (last && i == n.length - 1 ? "" : i < o.length && o[i].equals(n[i]) && lines.get(a + i).length() > n[i].length() ? lines.get(a + i).substring(n[i].length()) : nl));
        if (last && p == o.length) { p--; in.add(0, o[p] + nl); }  // something follows what was the last line
        change(a + p, o.length - p - q, in);
        return true;
    }

    /** A new piece after line a (-1: at the top), with an empty line on either side. Returns the line where it starts. */
    int insert(int a, String text) {
        List<String> in = new ArrayList<>();
        int at = Math.min(a + 1, lines.size());
        boolean end = at == lines.size() || at == lines.size() - 1 && lines.get(at).isEmpty();
        if (end) {  // the last line has no ending of its own
            int gone = lines.size() - at;
            if (gone == 0) { at--; gone = 1; }
            String last = at < lines.size() ? lines.get(at) : "";
            if (!last.isEmpty()) in.add(last + nl);
            boolean gap = at > 0 && last.isEmpty() && !bare(lines.get(at - 1)).trim().isEmpty() || !last.trim().isEmpty();
            if (gap) in.add(nl);
            int start = at + in.size();
            for (String s : text.split("\n", -1)) in.add(s + nl);
            in.add("");
            change(at, gone, in);
            return start;
        }
        if (at > 0 && !bare(lines.get(at - 1)).trim().isEmpty()) in.add(nl);
        int start = at + in.size();
        for (String s : text.split("\n", -1)) in.add(s + nl);
        if (!bare(lines.get(at)).trim().isEmpty()) in.add(nl);
        change(at, 0, in);
        return start;
    }

    /** Ticks or unticks the task on a line. */
    boolean tick(int line) {
        if (line < 0 || line >= lines.size()) return false;
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("^([\\s>]*(?:[-*+]|\\d+[.)])\\s+(?:(?:[-*+]|\\d+[.)])\\s+)*\\[)([ xX])(\\][\\s\\S]*)$").matcher(lines.get(line));
        if (!m.matches()) return false;
        change(line, 1, new ArrayList<>(Arrays.asList(m.group(1) + (m.group(2).equals(" ") ? "x" : " ") + m.group(3))));
        return true;
    }

    /** Takes the last change back, or does it again. Returns the line it was at, or -1. */
    int step(boolean back) {
        ArrayDeque<Change> from = back ? undo : redo, to = back ? redo : undo;
        if (from.isEmpty()) return -1;
        Change c = from.pop();
        apply(c.at, (back ? c.in : c.out).size(), back ? c.out : c.in);
        to.push(c);
        return c.at;
    }

    boolean can(boolean back) { return !(back ? undo : redo).isEmpty(); }

    int words() {
        int n = 0; boolean in = false;
        for (String l : lines) {
            for (int i = 0; i < l.length(); i++) {
                boolean w = Character.isLetterOrDigit(l.charAt(i)) || in && (l.charAt(i) == '\'' || l.charAt(i) == '’' || l.charAt(i) == '-');
                if (w && !in) n++;
                in = w;
            }
            in = false;
        }
        return n;
    }
}
