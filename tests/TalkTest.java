package io.github.mkarpowi.mdink;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;

/** Talking a text through: the comparison, the answers, the document, the voices. */
public class TalkTest {
    static int bad;
    static void ok(String what, boolean x, Object got) { if (!x) { bad++; System.out.println("FAIL " + what + "   got: " + got); } else System.out.println("ok   " + what); }

    static int least(String[] a, String[] b) { // the slow and simple way
        int[][] t = new int[a.length + 1][b.length + 1];
        for (int i = a.length; i >= 0; i--) for (int j = b.length; j >= 0; j--) t[i][j] = i == a.length ? b.length - j : j == b.length ? a.length - i : a[i].equals(b[j]) ? t[i + 1][j + 1] : 1 + Math.min(t[i + 1][j], t[i][j + 1]);
        return t[0][0];
    }

    static String some(Random r, int n, String from) { StringBuilder s = new StringBuilder(); for (int i = r.nextInt(n + 1); i > 0; i--) s.append(from.charAt(r.nextInt(from.length()))); return s.toString(); }

    static String undo(String h, String keep, String drop) { return h.replaceAll("(?s)<" + drop + "( class=\"[ns]\")?>.*?</" + drop + ">", "").replaceAll("</?" + keep + "( class=\"[ns]\")?>", "").replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&amp;", "&"); }

    static void compare() {
        Random r = new Random(5);
        int wrong = 0, far = 0, html = 0, reach = 0;
        for (int k = 0; k < 40000; k++) {
            String[] a = some(r, 12, "abc").split(""), b = some(r, 12, "abc").split("");
            List<int[]> l = Diff.places(a, b, 1500);
            StringBuilder s = new StringBuilder(); int i = 0, j = 0, n = 0; boolean good = true;
            for (int[] h : l) { good &= h[0] - i == h[2] - j && h[1] >= h[0] && h[3] >= h[2]; for (int x = i; x < h[0]; x++) s.append(a[x]); for (int x = h[2]; x < h[3]; x++) s.append(b[x]); n += h[1] - h[0] + h[3] - h[2]; i = h[1]; j = h[3]; }
            for (int x = i; x < a.length; x++) s.append(a[x]);
            if (!good || !s.toString().equals(String.join("", b))) wrong++;
            if (n != least(a, b)) far++;
            String x = some(r, 14, "ab ,.\n<&"), y = some(r, 14, "ab ,.\n<&"), d = Diff.html(x, y);
            if (!undo(d, "ins", "del").equals(y) || !undo(d, "del", "ins").equals(x)) html++;
            int cut = r.nextInt(a.length + 1), at = Diff.reach(a, Arrays.copyOf(a, cut), 50); if (at != cut) reach++;
        }
        ok("comparing: old plus changes is new", wrong == 0, wrong); ok("with the fewest changes", far == 0, far); ok("shown with both texts whole", html == 0, html); ok("a beginning reaches as far as it goes", reach == 0, reach);
        String big = String.join(" ", Collections.nCopies(6000, "alpha beta")), other = String.join(" ", Collections.nCopies(6000, "gamma delta")); long t = System.nanoTime(); Diff.html(big, other); t = (System.nanoTime() - t) / 1000000; ok("quite another text does not take long", t < 3000, t + " ms");
    }

    static void document() {
        Random r = new Random(7); int wrong = 0, endings = 0, undone = 0;
        for (int k = 0; k < 40000; k++) {
            String s = some(r, 9, "ab\n\n\r"); s = s.replace("\r", "\r\n"); Doc d = new Doc(s.getBytes()); int n = d.size(), a = r.nextInt(n), z = a + r.nextInt(n - a);
            String t = some(r, 6, "ab\n\n"), before = a == 0 ? "" : d.source(0, a - 1) + "\n", after = z == n - 1 ? "" : "\n" + d.source(z + 1, n - 1), was = d.text();
            if (!d.put(a, z, d.source(a, z), t) || !d.source(0, d.size() - 1).equals(before + t + after)) wrong++;
            if (!new Doc(d.text().getBytes()).source(0, 9999).equals(d.source(0, 9999)) || new Doc(d.text().getBytes()).size() != d.size()) endings++;
            if (d.can(true)) { d.step(true); if (!d.text().equals(was)) undone++; } else if (!d.text().equals(was)) undone++;
        }
        ok("a passage replaced line for line", wrong == 0, wrong); ok("read back from the file it is the same", endings == 0, endings); ok("one step back", undone == 0, undone);
        Doc d = new Doc("a\r\nb\nc\r\nd\n".getBytes()); d.put(0, 4, "a\nb\nc\nd\n", "a\nb\nX\nd\n"); ok("untouched lines keep their endings", d.text().equals("a\r\nb\nX\nd\n"), d.text().replace("\r", "\\r"));
        ok("an old text that is not there any more is refused", !d.put(0, 0, "zz", "y"), d.text());
    }

    static Core.Passage passage(String s) { Core.Passage p = new Core.Passage(); p.text = p.all = s; p.whole = true; p.z = s.split("\n", -1).length - 1; p.blocks.addAll(Markdown.page(s, Markdown.Links.NONE).blocks); return p; }
    static String shown(String x, String y) { StringBuilder b = new StringBuilder(); for (Talk.Part q : Talk.parts(passage(x), y)) b.append(q.a).append('-').append(q.z).append(' ').append(q.html).append('|'); return b.toString(); }
    static String bare(String s) { return s.replaceAll("[ \\t]+(?=\n|$)", "").replaceAll("\n+", "\n").trim(); }

    /** Whatever Keep would change can be seen before. */
    static void seen() {
        String s = shown("one\n\ntwo", "one\ntwo"); ok("two paragraphs become one: shown", s.equals("0-2 one\n<del class=\"n\">\n</del>two|"), s); s = shown("one\ntwo", "one\n\ntwo"); ok("one becomes two", s.equals("0-1 one\n<ins class=\"n\">\n</ins>two|"), s);
        s = shown("a line\nmore", "a line  \nmore"); ok("two spaces that break a line", s.contains("<ins class=\"s\">  </ins>"), s); s = shown("one\n\nlast", "one\n\nlast  "); ok("also at the very end", s.contains("<ins class=\"s\">  </ins>"), s); s = shown("- a\n- b", "- a\n  - b"); ok("an item that moves in", s.contains("<ins class=\"s\">  </ins>- b"), s);
        s = shown("one\n\ntwo\n\nthree\n\nfour", "ONE\n\ntwo\nthree\n\nfour"); ok("beside a change of words", s.contains("<del>one</del><ins>ONE</ins>") && s.contains("two\n<del class=\"n\">\n</del>three") && !s.contains("four"), s); s = shown("a b", "a c"); ok("words are shown as ever", s.equals("0-0 a <del>b</del><ins>c</ins>|"), s);
        Random r = new Random(11); String[] bit = {"one", "two words", "", "", "", "- item", "  - deeper", "end  ", "# Head", "> said", "```", " "}; int none = 0, order = 0, other = 0; String ex = "";
        for (int k = 0; k < 30000; k++) {
            List<String> l = new ArrayList<>(); for (int i = r.nextInt(9); i >= 0; i--) l.add(bit[r.nextInt(bit.length)]); String x = String.join("\n", l);
            for (int i = r.nextInt(3); i >= 0; i--) { int at = r.nextInt(l.size() + 1); if (r.nextBoolean() || l.size() < 2 || at == l.size()) l.add(at, r.nextInt(3) > 0 ? "" : bit[r.nextInt(bit.length)]); else l.remove(at); } String y = String.join("\n", l);
            Core.Passage p = passage(x); List<Talk.Part> q = Talk.parts(p, y); if (x.equals(y) != q.isEmpty()) { none++; ex = x + "=>" + y; }
            String[] o = x.split("\n", -1); StringBuilder b = new StringBuilder(); int at = 0; for (Talk.Part t : q) { if (t.a < at) order++; for (; at < t.a && at < o.length; at++) b.append(o[at]).append('\n'); b.append(undo(t.html, "ins", "del")).append('\n'); at = Math.max(at, t.z + 1); } for (; at < o.length; at++) b.append(o[at]).append('\n');
            if (!bare(b.toString()).equals(bare(y))) { other++; ex = x + "=>" + y + " :: " + b; }
        }
        ok("nothing changes unseen, in 30000 texts", none == 0, none + " " + ex); ok("one place after the other", order == 0, order); ok("and what is shown is what would be kept", other == 0, other + " " + ex);
    }

    static void answers() {
        String base = "\n# One\n\nThe cat sat.\n\nThe dog sat.\n\nEnd.\n";
        Talk.Answer x = Talk.read("Sure.\n<mdink-text>\n# One\n\nAll new.\n</mdink-text>\nDone it.", base, true); ok("a whole passage", "\n# One\n\nAll new.\n".equals(x.text) && x.say.equals("Sure.\nDone it.") && !x.cut, x.text + "/" + x.say);
        x = Talk.read("Only an answer, with 1 < 2.", base, true); ok("only an answer", x.text == null && x.say.equals("Only an answer, with 1 < 2."), x.say);
        x = Talk.read("<mdink-old>dog sat</mdink-old><mdink-new>dog lay</mdink-new>\n<mdink-old>\nThe cat sat.\n</mdink-old>\n<mdink-new>\nThe cats sat.\n</mdink-new>\nTwo places.", base, true); ok("two places, in any order", "\n# One\n\nThe cats sat.\n\nThe dog lay.\n\nEnd.\n".equals(x.text) && x.say.equals("Two places."), x.text + "/" + x.say);
        x = Talk.read("<mdink-old>sat</mdink-old><mdink-new>lay</mdink-new>", base, true); ok("words that occur twice are not guessed at", "sat".equals(x.lost) && x.text == null, x.text);
        x = Talk.read("<mdink-old>The cat</mdink-old><mdink-new>A</mdink-new><mdink-old>cat sat</mdink-old><mdink-new>B</mdink-new>", base, true); ok("nor places that overlap", x.lost != null && x.text == null, x.text);
        x = Talk.read("<mdink-old>The cat  sat.\nThe dog</mdink-old><mdink-new>They</mdink-new>", base, true); ok("spaces and line breaks may be copied loosely", "\n# One\n\nThey sat.\n\nEnd.\n".equals(x.text), x.text);
        x = Talk.read("<mdink-old>The dog sat.</mdink-old><mdink-new></mdink-new>", base, true); ok("a paragraph goes without a hole", "\n# One\n\nThe cat sat.\n\nEnd.\n".equals(x.text), x.text);
        x = Talk.read("<mdink-old>End.</mdink-old><mdink-new></mdink-new>", base, true); ok("the last one too", "\n# One\n\nThe cat sat.\n\nThe dog sat.\n".equals(x.text), x.text);
        x = Talk.read("<mdink-old>The dog sat.</mdink-old><mdink-new></mdink-new><mdink-old>End.</mdink-old><mdink-new></mdink-new>", base, true); ok("the last two", "\n# One\n\nThe cat sat.\n".equals(x.text), x.text);
        String rows = "| a | b |\n|---|---|\n| 1 | 2 |\n| 3 | 4 |\n| 5 | 6 |"; x = Talk.read("<mdink-old>\n| 3 | 4 |\n</mdink-old><mdink-new></mdink-new>", rows, true); ok("a row goes, and the table stays one", "| a | b |\n|---|---|\n| 1 | 2 |\n| 5 | 6 |".equals(x.text), x.text); x = Talk.read("<mdink-old>- one</mdink-old><mdink-new></mdink-new>", "- one\n- two", true); ok("the first line of a list", "- two".equals(x.text), x.text);
        x = Talk.read("<mdink-old>The cat</mdink-old>\n<mdink-old>The dog</mdink-old><mdink-new>A bird</mdink-new>", base, true); ok("old words without new ones do not take the next place's", x.text == null && "The cat".equals(x.lost), x.text);
        x = Talk.read("<mdink-text>\n# One\n\nThe c", base, true); ok("cut short", x.cut, x.cut);
        x = Talk.read("<mdink-old>cat</mdink-old><mdink-new>c", base, true); ok("cut short in a place", x.cut, x.cut);
        x = Talk.read("<mdink-text>\nHello\n</mdink-text>", "", true); ok("a first text for an empty file", "Hello".equals(x.text), x.text);
        String all = "Yes.\n<mdink-old>cat sat</mdink-old><mdink-new>cat slept</mdink-new>\nFine <b>."; boolean tag = false; String last = null;
        for (int i = 0; i <= all.length(); i++) { x = Talk.read(all.substring(0, i), base, false); tag |= x.say.contains("mdink") || x.say.contains("<m") || x.text != null && x.text.contains("<"); if (x.text != null) last = x.text; } ok("on its way no tag is ever seen", !tag, x.say); ok("and it ends well", last.contains("cat slept.") && x.say.contains("Fine <b>."), last + "/" + x.say);
        x = Talk.read("<mdink-text>\n# One\n\nThe cat slept.\n\nThe d", base, false); ok("what is not reached yet stands", "\n# One\n\nThe cat slept.\n\nThe dog sat.\n\nEnd.\n".equals(x.text.replace("The ddog", "The dog")), x.text);
        Map<String, Object> m = Json.read("{\"a\":[1,-2.5e1,true,null,{}],\"b\":\"\\u0105\\n\\\"\\\\ \\ud83d\\ude00\",\"c\":{\"d\":[]}}"); ok("JSON", m.get("b").equals("ą\n\"\\ 😀") && ((List<?>) m.get("a")).get(1).equals(-25.0) && m.get("c").toString().equals("{d=[]}"), m);
        int n = 0; for (String s : new String[]{"", "{", "[1]", "{\"a\"}", "{\"a\":}", "{\"a\":\"x}", "{} x", "GET / HTTP/1.1"}) try { Json.read(s); n++; System.out.println("read: " + s); } catch (IllegalArgumentException e) { /* right */ } ok("what is not JSON is refused", n == 0, n);
        Random r = new Random(3); n = 0; for (int i = 0; i < 20000; i++) { String s = some(r, 20, "a\"\\\n\t<{},:[]ąż\u2028😀"); try { if (!s.equals(Json.read(Json.of("k", s)).get("k"))) n++; } catch (RuntimeException e) { n++; } } ok("quoted and read again", n == 0, n);
    }

    static final BlockingQueue<Map<String, Object>> EV = new LinkedBlockingQueue<>();
    static Map<String, Object> next(String key) throws Exception { for (long end = System.nanoTime() + 15000000000L; System.nanoTime() < end; ) { Map<String, Object> m = EV.poll(200, TimeUnit.MILLISECONDS); if (m != null && m.containsKey(key) && (!key.equals("done") || Boolean.TRUE.equals(m.get("done")))) return m; } return Collections.singletonMap("late", key); }

    static Voices.One one(String code, String place, int quality, boolean far) { return new Voices.One(code, Locale.forLanguageTag(place), quality, far); }
    static void voices() {
        List<Voices.One> l = Arrays.asList(one("pl", "pl-PL", 400, false), one("us-net", "en-US", 500, true), one("us-low", "en-US", 300, false), one("us", "en-US", 400, false), one("en-US-language", "en-US", 400, false), one("gb", "en-GB", 400, false), one("plain", "en", 400, false), new Voices.One("old", new Locale("eng", "USA"), 100, false));
        String r = Voices.list(l, Locale.forLanguageTag("en-GB")); ok("the voices of one language: its own country first, the internet last", r.replace("\", \"", "\",\"").replace("], [", "],[").equals("[[\"gb\",\"United Kingdom 1\"],[\"us\",\"United States 1\"],[\"us-low\",\"United States 2\"],[\"old\",\"United States 3\"],[\"us-net\",\"United States 4, uses the internet\"],[\"plain\",\"Voice 1\"]]"), r);
        ok("none", Voices.list(l, Locale.forLanguageTag("de-DE")).equals("[]"), "");
    }

    public static void main(String[] a) throws Exception { compare(); document(); seen(); answers(); voices(); System.out.println("BAD " + bad); System.exit(bad > 0 ? 1 : 0); }
}
