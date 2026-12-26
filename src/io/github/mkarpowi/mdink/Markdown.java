package io.github.mkarpowi.mdink;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.commonmark.ext.footnotes.*;
import org.commonmark.ext.gfm.alerts.*;
import org.commonmark.ext.gfm.strikethrough.*;
import org.commonmark.ext.gfm.tables.*;
import org.commonmark.ext.task.list.items.*;
import org.commonmark.node.*;
import org.commonmark.parser.*;
import org.commonmark.parser.beta.*;
import org.commonmark.parser.block.*;

/** Markdown to HTML, a block at a time. All HTML is written here, so nothing in a document can run or reach out. */
final class Markdown {
    /** One piece of the page and the lines it comes from. */
    static final class Block {
        final int start, end;
        final String kind, html;
        Block(int start, int end, String kind, String html) { this.start = start; this.end = end; this.kind = kind; this.html = html; }
    }

    static final class Head {
        final int level, line;
        final String id, html;
        Head(int level, int line, String id, String html) { this.level = level; this.line = line; this.id = id; this.html = html; }
    }

    static final class Page {
        final List<Block> blocks = new ArrayList<>();
        final List<Head> heads = new ArrayList<>();
        String title = "";
        boolean math, code;
    }

    static final class Formula extends CustomNode {
        final String tex; final boolean display;
        Formula(String tex, boolean display) { this.tex = tex; this.display = display; }
    }

    static final class MathBlock extends CustomBlock { String tex = "", rest = ""; int line; boolean closed; }

    private static final Parser PARSER = parser(Collections.<Integer>emptySet());

    private static Parser parser(Set<Integer> not) {
        return Parser.builder()
            .extensions(Arrays.asList(TablesExtension.create(), StrikethroughExtension.builder().requireTwoTildes(true).build(), TaskListItemsExtension.create(),
                    FootnotesExtension.create(), AlertsExtension.create()))
            .includeSourceSpans(IncludeSourceSpans.BLOCKS)
            .customBlockParserFactory(new MathStart(not))
            .customInlineContentParserFactory(new InlineMath())
            .maxOpenBlockParsers(100).maxInlineNesting(100)
            .build();
    }

    /** A formula that nothing closes is ordinary text: otherwise it would swallow the rest of the document. */
    private static Node parse(String text) {
        Node doc = PARSER.parse(text);
        Set<Integer> not = new HashSet<>();
        for (int i = 0; open(doc, not); i++) {
            if (i > 20) not.add(-1);  // no formula blocks at all
            doc = parser(not).parse(text);
        }
        return doc;
    }

    private static boolean open(Node n, Set<Integer> not) {
        boolean found = false;
        if (n instanceof MathBlock && !((MathBlock) n).closed) found = not.add(((MathBlock) n).line);
        for (Node c = n.getFirstChild(); c != null; c = c.getNext()) found |= open(c, not);
        return found;
    }

    // ---- formulas

    private static final class InlineMath implements InlineContentParserFactory, InlineContentParser {
        @Override public Set<Character> getTriggerCharacters() { return new HashSet<>(Arrays.asList('$', '\\')); }
        @Override public InlineContentParser create() { return this; }

        @Override public ParsedInline tryParse(InlineParserState state) {
            Scanner s = state.scanner();
            int before = s.peekPreviousCodePoint();
            if (s.next('\\')) {  // \( ... \) and \[ ... \]
                boolean display = s.peek() == '[';
                if (!display && s.peek() != '(') return ParsedInline.none();
                s.next();
                char close = display ? ']' : ')';
                Position a = s.position();
                while (s.hasNext()) {
                    Position z = s.position();
                    if (s.next('\\')) {
                        if (s.next(close)) return display && !formula(s.getSource(a, z).getContent()) ? ParsedInline.none() : made(s, a, z, display);
                        s.next();
                    } else s.next();
                }
                return ParsedInline.none();
            }
            int n = s.matchMultiple('$');
            if (n > 2 || before == '$') return ParsedInline.none();
            boolean display = n == 2;
            if (!display && (s.peek() == ' ' || s.peek() == '\n' || s.peek() == '\t')) return ParsedInline.none();
            Position a = s.position();
            char last = 0;
            while (s.hasNext()) {
                Position z = s.position();
                char c = s.peek();
                if (c == '\\') {
                    s.next(); last = '\\';
                    if (s.hasNext()) s.next();
                    continue;
                }
                s.next();
                if (c == '$') {
                    if (display) {
                        if (s.next('$')) return made(s, a, z, true);
                    } else {  // "$5 and $6" is money: a closing dollar has no space before it and no digit after it
                        boolean ends = last != ' ' && last != '\n' && last != '\t' && !(s.peek() >= '0' && s.peek() <= '9');
                        return ends ? made(s, a, z, false) : ParsedInline.none();
                    }
                }
                last = c;
            }
            return ParsedInline.none();
        }

        private static ParsedInline made(Scanner s, Position a, Position z, boolean display) {
            String tex = s.getSource(a, z).getContent();
            return tex.trim().isEmpty() ? ParsedInline.none() : ParsedInline.of(new Formula(tex, display), s.position());
        }
    }

    private static boolean formula(String s) { return s.isEmpty() || Character.isWhitespace(s.charAt(0)) || Pattern.compile("\\\\[a-zA-Z]|[\\^=+<>{}]|(?<!\\\\)_").matcher(s).find(); }

    /** $$ or \[ at the start of a line, up to the line that closes it. */
    private static final class MathStart extends AbstractBlockParserFactory {
        private final Set<Integer> not;
        MathStart(Set<Integer> not) { this.not = not; }
        @Override public BlockStart tryStart(ParserState state, MatchedBlockParser matched) {
            if (state.getIndent() >= 4) return BlockStart.none();
            String line = state.getLine().getContent().toString(), rest = line.substring(state.getNextNonSpaceIndex());
            String close = rest.startsWith("$$") ? "$$" : rest.startsWith("\\[") ? "\\]" : null;
            if (close == null) return BlockStart.none();
            if (close.equals("\\]") && !formula(rest.substring(2, rest.indexOf(close, 2) < 0 ? rest.length() : rest.indexOf(close, 2)))) return BlockStart.none();
            int number = state.getLine().getSourceSpan().getLineIndex();
            if (not.contains(number) || not.contains(-1)) return BlockStart.none();
            int at = rest.indexOf(close, 2);
            if (at >= 0 && !rest.substring(at + 2).trim().isEmpty()) return BlockStart.none();  // more text follows: part of a sentence
            return BlockStart.of(new MathParser(close, number)).atIndex(state.getNextNonSpaceIndex());
        }
    }

    private static final class MathParser extends AbstractBlockParser {
        private final MathBlock block = new MathBlock();
        private final StringBuilder tex = new StringBuilder();
        private final String close;
        private boolean first = true, done;
        MathParser(String close, int line) { this.close = close; block.line = line; }
        @Override public org.commonmark.node.Block getBlock() { return block; }
        @Override public BlockContinue tryContinue(ParserState state) { return done ? BlockContinue.none() : BlockContinue.atIndex(state.getIndex()); }
        @Override public void addLine(SourceLine line) {
            String s = line.getContent().toString();
            if (first) { s = s.trim().substring(2); first = false; }
            int at = s.indexOf(close);
            if (at >= 0) { block.rest = s.substring(at + 2).trim(); s = s.substring(0, at); done = block.closed = true; }
            tex.append(s).append('\n');
        }
        @Override public void closeBlock() {
            block.tex = tex.toString().trim();
            if (block.rest.matches("[.,;:!?]")) { block.tex += block.rest; block.rest = ""; }  // a full stop belongs to the formula
        }
    }

    // ---- the page

    static Page page(String text, Links links) {
        Page p = new Page();
        String[] lines = text.split("\r\n|\r|\n", -1);
        int skip = header(lines);
        String body = text;
        if (skip > 0) {  // the same number of lines, so that what follows keeps its place
            StringBuilder b = new StringBuilder(text.length());
            for (int i = 0; i < lines.length; i++) b.append(i < skip ? "" : lines[i]).append('\n');
            body = b.toString();
        }
        Node doc = parse(body);
        Html h = new Html(links, p);
        List<Node> tops = new ArrayList<>();
        for (Node n = doc.getFirstChild(); n != null; n = n.getNext()) tops.add(n);
        h.number(doc);
        if (skip > 0) {
            boolean headed = !tops.isEmpty() && tops.get(0) instanceof Heading;
            p.blocks.add(new Block(0, skip - 1, "f", h.front(fields(lines, skip), !headed)));
        }
        int last = skip - 1;
        for (Node n : tops) {
            List<SourceSpan> spans = n.getSourceSpans();
            if (spans.isEmpty()) continue;
            int a = spans.get(0).getLineIndex(), z = spans.get(spans.size() - 1).getLineIndex();
            if (a <= last) {  // two pieces on the same lines are written in together
                if (p.blocks.isEmpty()) continue;
                Block b = p.blocks.remove(p.blocks.size() - 1);
                p.blocks.add(new Block(b.start, Math.max(b.end, z), b.kind, b.html + safe(h, n, lines, a, z)));
            } else p.blocks.add(new Block(a, z, kind(n), safe(h, n, lines, a, z)));
            last = Math.max(last, z);
        }
        if (p.title.isEmpty()) for (Head x : p.heads) if (x.level == 1) { p.title = plain(x.html); break; }
        return p;
    }

    /** Should a piece ever fail, its Markdown is shown, and the rest of the page is as usual. */
    private static String safe(Html h, Node n, String[] lines, int a, int z) {
        try { return h.block(n); } catch (RuntimeException | StackOverflowError e) {
            StringBuilder b = new StringBuilder();
            for (int i = a; i <= z && i < lines.length; i++) b.append(lines[i]).append('\n');
            return "<pre><code>" + escape(b.toString()) + "</code></pre>";
        }
    }

    private static String kind(Node n) {
        return n instanceof Paragraph ? "p" : n instanceof Heading ? "h" : n instanceof MathBlock ? "m" : n instanceof ListBlock ? "l" : n instanceof BlockQuote || n instanceof Alert ? "q"
                : n instanceof TableBlock ? "t" : n instanceof FencedCodeBlock || n instanceof IndentedCodeBlock ? "c" : n instanceof LinkReferenceDefinition || n instanceof HtmlBlock && comment(((HtmlBlock) n).getLiteral()) ? "x" : "o";
    }

    private static boolean comment(String s) { return s.trim().startsWith("<!--"); }

    /** How many lines the header between --- and --- takes, or 0. */
    static int header(String[] lines) {
        if (lines.length < 2 || !lines[0].replace("\uFEFF", "").trim().equals("---")) return 0;
        boolean key = false;
        for (int i = 1; i < lines.length && i < 200; i++) {
            String s = lines[i].trim();
            if (s.equals("---") || s.equals("...")) return key ? i + 1 : 0;
            if (i == 1 && s.isEmpty()) return 0;
            if (lines[i].matches("[^\\s#:-][^:]*:(\\s.*)?")) key = true;
            else if (!s.isEmpty() && !s.startsWith("#") && !(key && lines[i].matches("(\\s|- ).*"))) return 0;  // a rule, not a header
        }
        return 0;
    }

    static Map<String, String> fields(String[] lines, int skip) {
        Map<String, String> m = new LinkedHashMap<>();
        String key = null;
        for (int i = 1; i < skip - 1; i++) {
            Matcher f = FIELD.matcher(lines[i]);
            if (f.matches()) {
                key = f.group(1);
                String v = f.group(2).trim();
                m.put(key, v.equals("|") || v.equals(">") || v.equals("|-") || v.equals(">-") ? "" : unquote(v));
            } else if (key != null && !lines[i].trim().isEmpty() && !lines[i].trim().startsWith("#")) {
                String v = lines[i].trim().replaceFirst("^-\\s+", "");
                m.put(key, m.get(key).isEmpty() ? unquote(v) : m.get(key) + (lines[i].trim().startsWith("-") ? ", " : " ") + unquote(v));
            }
        }
        return m;
    }

    private static final Pattern FIELD = Pattern.compile("([\\w.-][\\w .-]*?)\\s*:(|\\s.*)$");

    private static String unquote(String v) {
        if (v == null) return "";
        int n = v.length();
        if (n > 1 && v.charAt(0) == '"' && v.indexOf('"', 1) == n - 1) return v.substring(1, n - 1);
        if (n > 1 && v.charAt(0) == '\'' && v.endsWith("'") && v.substring(1, n - 1).replace("''", "").indexOf('\'') < 0) return v.substring(1, n - 1).replace("''", "'");
        if (n > 1 && v.startsWith("[") && v.endsWith("]") && v.indexOf("](") < 0) return v.substring(1, n - 1);
        return v;
    }

    /** One line, such as a title, without a paragraph around it. */
    static String inline(String s) {
        Node doc = PARSER.parse(s.trim().replaceAll("\\s+", " ")), n = doc.getFirstChild();
        return n instanceof Paragraph && n.getNext() == null ? new Html(Links.NONE, new Page()).children(n) : escape(s);
    }

    /** The title of a document, from its first lines: the header's, or the first heading. */
    static String title(String text) {
        String[] lines = text.split("\r\n|\r|\n", -1);
        int skip = header(lines);
        if (skip > 0) {
            Map<String, String> f = fields(lines, skip);
            for (String k : f.keySet()) if (k.equalsIgnoreCase("title") && !f.get(k).isEmpty()) return f.get(k);
        }
        boolean fence = false;
        for (int i = skip; i < lines.length; i++) {
            if (lines[i].startsWith("```") || lines[i].startsWith("~~~")) fence = !fence;
            if (fence) continue;
            Matcher m = Pattern.compile(" {0,3}#{1,2}\\s+(.*?)\\s*#*\\s*").matcher(lines[i]);
            if (m.matches() && !m.group(1).isEmpty()) return m.group(1);
            if (i + 1 < lines.length && !lines[i].trim().isEmpty() && lines[i + 1].matches("={3,}\\s*")) return lines[i].trim();
        }
        return "";
    }

    static String plain(String html) { return html.replaceAll("<[^>]*>", "").replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&amp;", "&"); }

    static String escape(String s) { return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;"); }

    /** Where the pictures of a document are, if that is known. */
    interface Links {
        String picture(String src);
        Links NONE = new Links() { @Override public String picture(String src) { return null; } };
    }

    // ---- HTML

    private static final class Html {
        private final Links links;
        private final Page page;
        private final Map<String, Integer> notes = new LinkedHashMap<>(), slugs = new HashMap<>();
        private int inlineNotes;
        Html(Links links, Page page) { this.links = links; this.page = page; }

        /** Footnotes are numbered as they are met in the text. */
        void number(Node n) {
            for (Node c = n.getFirstChild(); c != null; c = c.getNext()) {
                if (c instanceof FootnoteReference) {
                    String l = ((FootnoteReference) c).getLabel();
                    if (!notes.containsKey(l)) notes.put(l, notes.size() + 1);
                }
                number(c);
            }
        }

        String front(Map<String, String> f, boolean asTitle) {
            StringBuilder b = new StringBuilder();
            for (Map.Entry<String, String> e : f.entrySet())
                if (e.getKey().equalsIgnoreCase("title") && !e.getValue().isEmpty()) {
                    page.title = plain(inline(e.getValue()));
                    if (asTitle) {
                        String t = inline(e.getValue()), id = slug(page.title);
                        page.math |= t.contains("class=\"tx");
                        page.heads.add(new Head(1, 0, id, t));
                        b.append("<h1 id=\"md-").append(id).append("\">").append(t).append("</h1>");
                    }
                }
            b.append("<dl>");
            for (Map.Entry<String, String> e : f.entrySet()) {
                if (asTitle && e.getKey().equalsIgnoreCase("title") || e.getValue().isEmpty()) continue;
                String v = inline(e.getValue());
                page.math |= v.contains("class=\"tx");
                b.append("<div><dt>").append(escape(e.getKey().replace('_', ' '))).append("</dt><dd>").append(v).append("</dd></div>");
            }
            return b.append("</dl>").toString();
        }

        /** HTML tags in a sentence are closed where they were opened; an end without a beginning is dropped. */
        String children(Node n) {
            StringBuilder b = new StringBuilder();
            List<String> up = new ArrayList<>();
            for (Node c = n.getFirstChild(); c != null; c = c.getNext()) {
                String s = block(c);
                Matcher m = c instanceof HtmlInline ? INLINE.matcher(s) : null;
                if (m == null || !m.find() || Tags.VOID.contains(m.group(2))) { b.append(s); continue; }
                String t = m.group(2);
                if (m.group(1).isEmpty()) { b.append(s); if (!s.endsWith("</" + t + ">")) up.add(t); }
                else if (up.contains(t)) for (String x = ""; !x.equals(t); ) b.append("</").append(x = up.remove(up.size() - 1)).append('>');
            }
            while (!up.isEmpty()) b.append("</").append(up.remove(up.size() - 1)).append('>');
            return b.toString();
        }

        private static final Pattern INLINE = Pattern.compile("^<(/?)([a-z0-9]+)");

        private String in(String tag, Node n) { return "<" + tag + ">" + children(n) + "</" + tag + ">"; }

        String block(Node n) {
            if (n instanceof Text) return escape(((Text) n).getLiteral());
            if (n instanceof SoftLineBreak) return "\n";
            if (n instanceof HardLineBreak) return "<br>\n";
            if (n instanceof Code) return "<code>" + escape(((Code) n).getLiteral()) + "</code>";
            if (n instanceof Emphasis) return in("em", n);
            if (n instanceof StrongEmphasis) return in("strong", n);
            if (n instanceof Strikethrough) return in("del", n);
            if (n instanceof Formula) return math(((Formula) n).tex, ((Formula) n).display, "span");
            if (n instanceof MathBlock) return math(((MathBlock) n).tex, true, "div") + (((MathBlock) n).rest.isEmpty() ? "" : "<p>" + inline(((MathBlock) n).rest) + "</p>");
            if (n instanceof Paragraph) {
                Node up = n.getParent() == null ? null : n.getParent().getParent();
                return up instanceof ListBlock && ((ListBlock) up).isTight() ? children(n) : in("p", n);
            }
            if (n instanceof Heading) {
                int l = ((Heading) n).getLevel();
                String t = children(n), id = slug(plain(t));
                List<SourceSpan> at = n.getSourceSpans();
                page.heads.add(new Head(l, at.isEmpty() ? 0 : at.get(0).getLineIndex(), id, t.replaceAll("</?a[^>]*>", "").replaceAll("<img[^>]*>", "")));
                return "<h" + l + " id=\"md-" + id + "\">" + t + "</h" + l + ">";
            }
            if (n instanceof Link) return link(((Link) n).getDestination(), ((Link) n).getTitle(), children(n));
            if (n instanceof Image) return picture(((Image) n).getDestination(), plain(children(n)), ((Image) n).getTitle(), "");
            if (n instanceof BulletList) return in("ul", n);
            if (n instanceof OrderedList) {
                Integer s = ((OrderedList) n).getMarkerStartNumber();
                return "<ol" + (s == null || s == 1 ? "" : " start=\"" + s + "\"") + ">" + children(n) + "</ol>";
            }
            if (n instanceof ListItem) {
                Node c = n.getFirstChild(), m = c instanceof TaskListItemMarker ? c : c == null ? null : c.getFirstChild();
                if (!(m instanceof TaskListItemMarker)) return in("li", n);
                List<SourceSpan> at = n.getSourceSpans();
                return "<li class=\"task\"><input type=\"checkbox\" data-l=\"" + (at.isEmpty() ? -1 : at.get(0).getLineIndex()) + "\"" + (((TaskListItemMarker) m).isChecked() ? " checked" : "") + ">" + children(n) + "</li>";
            }
            if (n instanceof TaskListItemMarker) return "";
            if (n instanceof BlockQuote) return in("blockquote", n);
            if (n instanceof Alert) {
                String t = ((Alert) n).getType().toLowerCase(Locale.ROOT).replaceAll("[^a-z]", "");
                boolean own = n.getFirstChild() instanceof AlertTitle;
                return "<div class=\"alert " + t + "\">" + (own || t.isEmpty() ? "" : "<b class=\"at\">" + Character.toUpperCase(t.charAt(0)) + t.substring(1) + "</b>") + children(n) + "</div>";
            }
            if (n instanceof AlertTitle) return "<b class=\"at\">" + children(n) + "</b>";
            if (n instanceof ThematicBreak) return "<hr>";
            if (n instanceof FencedCodeBlock) return code(((FencedCodeBlock) n).getLiteral(), ((FencedCodeBlock) n).getInfo());
            if (n instanceof IndentedCodeBlock) return code(((IndentedCodeBlock) n).getLiteral(), "");
            if (n instanceof HtmlInline) return Tags.one(((HtmlInline) n).getLiteral(), this);
            if (n instanceof HtmlBlock) {
                String s = ((HtmlBlock) n).getLiteral();
                return comment(s) ? "<pre class=\"ref\">" + escape(s) + "</pre>" : Tags.all(s, this);
            }
            if (n instanceof LinkReferenceDefinition) {
                LinkReferenceDefinition d = (LinkReferenceDefinition) n;
                return "<pre class=\"ref\">[" + escape(d.getLabel()) + "]: " + escape(d.getDestination()) + "</pre>";
            }
            if (n instanceof TableBlock) return "<div class=\"scroll\"><table>" + children(n) + "</table></div>";
            if (n instanceof TableHead) return in("thead", n);
            if (n instanceof TableBody) return in("tbody", n);
            if (n instanceof TableRow) return in("tr", n);
            if (n instanceof TableCell) {
                TableCell c = (TableCell) n;
                String t = c.isHeader() ? "th" : "td";
                return "<" + t + (c.getAlignment() == null ? "" : " class=\"" + c.getAlignment().name().toLowerCase(Locale.ROOT) + "\"") + ">" + children(n) + "</" + t + ">";
            }
            if (n instanceof FootnoteReference) {
                String l = ((FootnoteReference) n).getLabel();
                String s = slug0(l);
                return "<sup class=\"fn\"><a href=\"#fn-" + s + "\" id=\"md-fr-" + s + "\">" + (notes.containsKey(l) ? notes.get(l) : l) + "</a></sup>";
            }
            if (n instanceof FootnoteDefinition) {
                String l = ((FootnoteDefinition) n).getLabel(), s = slug0(l);
                return "<div class=\"fnote\" id=\"md-fn-" + s + "\"><a class=\"back\" href=\"#fr-" + s + "\">" + (notes.containsKey(l) ? "" + notes.get(l) : escape(l)) + "</a><div>" + children(n) + "</div></div>";
            }
            if (n instanceof InlineFootnote) return "<small class=\"aside\"> (" + children(n) + ")</small>";
            return children(n);
        }

        private String math(String tex, boolean display, String tag) {
            page.math = true;
            return "<" + tag + " class=\"tx" + (display ? " d" : "") + "\">" + escape(tex) + "</" + tag + ">";
        }

        private String code(String s, String info) {
            String lang = info == null ? "" : info.trim().toLowerCase(Locale.ROOT).replaceFirst("^\\{?\\.?([a-z0-9+#-]*)[\\s\\S]*$", "$1");
            if (lang.equals("math") || lang.equals("latex-math")) return math(s.trim(), true, "div");
            page.code |= !lang.isEmpty() && !lang.equals("mermaid");
            return "<pre" + (lang.isEmpty() ? "" : " data-lang=\"" + lang + "\"") + "><code>" + escape(s.replaceFirst("\n$", "")) + "</code></pre>";
        }

        String link(String to, String title, String inner) {
            String u = to == null ? "" : to.trim();
            Matcher m = Pattern.compile("^([a-zA-Z][a-zA-Z0-9+.-]*):").matcher(u.replaceAll("[\\x00-\\x20]", ""));
            if (m.find() && !Arrays.asList("http", "https", "mailto", "tel").contains(m.group(1).toLowerCase(Locale.ROOT))) return inner;
            return "<a href=\"" + escape(u) + "\"" + (title == null || title.isEmpty() ? "" : " title=\"" + escape(title) + "\"") + ">" + inner + "</a>";
        }

        String picture(String src, String alt, String title, String more) {
            String u = src == null ? "" : src.trim();
            if (u.matches("(?i)data:image/(png|jpe?g|gif|webp);base64,[A-Za-z0-9+/=\\s]+")) return "<img alt=\"" + escape(alt) + "\" src=\"" + u + "\"" + more + ">";
            boolean web = u.matches("(?i)https?://.*");
            String here = web || u.matches("(?i)[a-z][a-z0-9+.-]*:.*") ? null : links.picture(u);
            if (here != null) return "<img alt=\"" + escape(alt) + "\"" + (title == null || title.isEmpty() ? "" : " title=\"" + escape(title) + "\"") + " src=\"" + escape(here) + "\"" + more + ">";
            String name = alt.isEmpty() ? u.replaceAll("[?#].*", "").replaceAll(".*/", "") : alt;
            return web ? "<span class=\"pic\" role=\"link\" data-h=\"" + escape(u) + "\">" + escape(name) + "</span>" : "<span class=\"pic\">" + escape(name) + "</span>";
        }

        private String slug(String s) {
            String t = slug0(s);
            Integer n = slugs.get(t);
            slugs.put(t, n == null ? 0 : n + 1);
            return n == null ? t : t + "-" + (n + 1);
        }

        private static String slug0(String s) { return s.trim().toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}\\p{M} _-]", "").replace(' ', '-'); }
    }

    /** HTML inside a document: a few harmless tags stay, without anything that could act; the words always stay. */
    private static final class Tags {
        private static final Set<String> KEEP = new HashSet<>(Arrays.asList(("b strong i em u s del ins mark small sub sup kbd code samp var q cite abbr span br hr p div center blockquote pre h1 h2 h3 h4 h5 h6 "
                + "ul ol li dl dt dd table thead tbody tfoot tr th td caption figure figcaption details summary a img").split(" ")));
        private static final Set<String> VOID = new HashSet<>(Arrays.asList("br", "hr", "img")), DROP = new HashSet<>(Arrays.asList("script", "style", "template", "title", "textarea", "svg", "math", "iframe", "object", "noscript"));
        private static final Pattern TAG = Pattern.compile("<!--.*?(?:-->|$)|<(/?)([a-zA-Z][a-zA-Z0-9-]*)((?:[^>\"']|\"[^\"]*\"|'[^']*')*)>|<[!?][^>]*>", Pattern.DOTALL);
        private static final Pattern ATTR = Pattern.compile("([a-zA-Z-]+)\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)'|([^\\s\"'>]+))");

        static String one(String s, Html h) {
            Matcher m = TAG.matcher(s);
            if (!m.matches() || m.group(2) == null) return "";
            String t = m.group(2).toLowerCase(Locale.ROOT);
            return !KEEP.contains(t) ? "" : m.group(1).isEmpty() ? open(t, m.group(3), h) : VOID.contains(t) ? "" : "</" + t + ">";
        }

        static String all(String s, Html h) {
            StringBuilder b = new StringBuilder("<div>");
            List<String> up = new ArrayList<>();
            Matcher m = TAG.matcher(s);
            int at = 0;
            String drop = null;
            while (m.find()) {
                if (drop == null) b.append(text(s.substring(at, m.start())));
                at = m.end();
                if (m.group(2) == null) continue;
                String t = m.group(2).toLowerCase(Locale.ROOT);
                boolean close = !m.group(1).isEmpty();
                if (drop != null) { if (close && t.equals(drop)) drop = null; continue; }
                if (DROP.contains(t)) { if (!close && !m.group(3).endsWith("/")) drop = t; continue; }
                if (!KEEP.contains(t)) continue;
                if (!close) {
                    b.append(open(t, m.group(3), h));
                    if (!VOID.contains(t)) up.add(t);
                } else if (up.contains(t)) while (true) {
                    String x = up.remove(up.size() - 1);
                    b.append("</").append(x).append('>');
                    if (x.equals(t)) break;
                }
            }
            if (drop == null) b.append(text(s.substring(at)));
            Collections.reverse(up);
            for (String x : up) b.append("</").append(x).append('>');
            return b.append("</div>").toString();
        }

        /** Text keeps its character references, such as &amp;nbsp; */
        private static String text(String s) { return s.replaceAll("&(?!#?\\w+;)", "&amp;").replace("<", "&lt;").replace(">", "&gt;"); }

        private static String open(String t, String attrs, Html h) {
            Map<String, String> a = new HashMap<>();
            Matcher m = ATTR.matcher(attrs == null ? "" : attrs);
            while (m.find()) a.put(m.group(1).toLowerCase(Locale.ROOT), unescape(m.group(2) != null ? m.group(2) : m.group(3) != null ? m.group(3) : m.group(4)));
            String size = "", align = a.get("align");
            for (String k : new String[]{"width", "height"}) if (a.get(k) != null && a.get(k).matches("\\d{1,4}%?")) size += " " + k + "=\"" + a.get(k) + "\"";
            if (t.equals("img")) return h.picture(a.get("src"), a.get("alt") == null ? "" : a.get("alt"), a.get("title"), size);
            if (t.equals("a")) {
                String s = h.link(a.get("href"), a.get("title"), "");
                return a.get("href") == null || !s.endsWith("</a>") ? "<a>" : s.substring(0, s.length() - 4);
            }
            String more = align != null && align.matches("(?i)left|right|center") ? " class=\"" + align.toLowerCase(Locale.ROOT) + "\"" : "";
            for (String k : new String[]{"colspan", "rowspan"}) if (a.get(k) != null && a.get(k).matches("\\d{1,2}")) more += " " + k + "=\"" + a.get(k) + "\"";
            return "<" + t + (t.equals("details") ? " open" : "") + more + ">";
        }

        private static String unescape(String s) { return s.replace("&quot;", "\"").replace("&#39;", "'").replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&"); }
    }
}
