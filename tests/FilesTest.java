package io.github.mkarpowi.mdink;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.Executor;

/** The folder: making, renaming, deleting, bringing back, and finding words in the notes. */
public class FilesTest {
    static int bad;
    static void ok(String what, boolean x, Object got) { if (!x) { bad++; System.out.println("FAIL " + what + "   got: " + got); } else System.out.println("ok   " + what); }
    static final List<String> ev = Collections.synchronizedList(new ArrayList<String>());
    static Path root, notes; static File dir; static CoreTest.Files2 disk; static final List<String> moved = new ArrayList<>();
    static Core core() { Executor now = Runnable::run; return new Core(dir, disk, new Core.Out() {
        @Override public void event(String n, String j) { ev.add(n + (j.equals("null") ? "" : " " + j)); }
        @Override public void moved(String a, String b) { moved.add(a + " > " + b); } }, now, now); }
    static void file(String p, String s) throws IOException { Path q = notes.resolve(p); Files.createDirectories(q.getParent()); Files.write(q, s.getBytes("UTF-8")); }
    static String read(String p) throws IOException { return new String(Files.readAllBytes(notes.resolve(p)), "UTF-8"); }
    static boolean is(String p) { return Files.exists(notes.resolve(p)); }
    static String id(String p) { return notes.resolve(p).toString(); }
    static String said() { String s = String.join(" | ", ev); ev.clear(); return s; }
    static int inside(String d) { return dir.toPath().resolve(d).toFile().list().length; }
    static String find(Core c, String q) { ev.clear(); c.search(q, 7); return said(); }

    public static void main(String[] a) throws Exception {
        root = Files.createTempDirectory("files"); notes = root.resolve("notes"); dir = root.resolve("app").toFile(); dir.mkdirs(); disk = new CoreTest.Files2(notes);
        file("README.md", "# Start\n\nRead [one](a/one.md).\n"); file("a/one.md", "# One\n\nThe quick brown fox.\n"); file("a/two.md", "# Two\n\nQuick is **the** fox, and `brown`.\n"); file("a/deep/three.md", "No title, only words: Zażółć gęślą jaźń.\n"); file("img/p.png", "x"); Files.createDirectories(notes.resolve("empty"));
        Core c = core(); c.folder(notes.toString(), "notes"); String f = c.files();
        ok("folders in one another, one without anything, but not one with pictures only", f.contains("\"dirs\":[\"a/\",\"empty/\",\"a/deep/\"]"), f); ok("and when each note was changed", f.matches("(?s).*\"a/one.md\",\"One\",1\\d{12}.*"), f);

        // making
        said(); c.make("a/", "My: new / note?", false); String s = said(); ok("a note is made in its folder, with a name that every device can bear", is("a/My new note.md") && s.contains("opened") && s.contains("made \"a/My new note.md\"") && c.id().equals(id("a/My new note.md")), s); ok("and is in the list at once", c.files().contains("a/My new note.md"), c.files());
        c.make("", "", false); c.make("", "", false); ok("without a name it gets one, and the next another", is("Untitled.md") && is("Untitled 2.md"), said()); c.make("a/", "ONE.md", false); s = said(); ok("a name that is taken is refused, in small or large letters", s.contains("is there already") && read("a/one.md").contains("fox"), s);
        c.make("a/", "sub", true); ok("a folder", Files.isDirectory(notes.resolve("a/sub")) && c.files().contains("\"a/sub/\""), said()); c.make("a/sub/", "../../../out", false); ok("a name cannot lead out of its folder", !Files.exists(root.resolve("out.md")) && Arrays.toString(notes.resolve("a/sub").toFile().list()).contains(".md"), Arrays.toString(notes.resolve("a/sub").toFile().list())); c.make("nowhere/", "x", false); s = said(); ok("in a folder that is gone: it says so", s.contains("could not be made"), s);
        disk.stuck = true; c.make("", "never", false); s = said(); ok("nor where Android does not let us", s.contains("does not take new files") && !c.files().contains("never"), s); disk.stuck = false;

        // renaming, with everything that belongs to it
        c.open(id("a/one.md")); c.seen(2); String before = c.edit(2, 2, "The quick brown fox.", "The quick brown fox jumps."); c.rename(id("a/one.md"), "Fox"); s = said(); ok("another name", is("a/Fox.md") && !is("a/one.md") && s.contains("renamed \"Fox.md\"") && moved.toString().equals("[" + id("a/one.md") + " > " + id("a/Fox.md") + "]"), s + moved);
        ok("the open note goes on under it, unsaved words and all", c.id().equals(id("a/Fox.md")) && c.page(true).contains("jumps") && c.page(true).contains("\"dirty\":true") && c.page(true).contains("\"name\":\"Fox.md\"") && !read("a/Fox.md").contains("jumps"), c.page(true)); ok("nothing is left under the old one", inside("unsaved") == 3 && !c.recent().contains("one.md") && c.recent().contains("Fox.md") && c.get("last").equals(id("a/Fox.md")), c.recent());
        Core d = core(); d.open(id("a/Fox.md")); ok("also after a restart", d.page(true).contains("jumps") && d.page(true).contains("\"at\":2"), d.page(true)); c.save(false); ok("it saves to the new file", read("a/Fox.md").contains("jumps") && !is("a/one.md") && inside("unsaved") == 0, said()); ok("and one can go back", c.step(true).contains("fox.") , "");
        c.step(false); c.save(false); c.rename(id("a/two.md"), "fox"); s = said(); ok("not onto another note", s.contains("is there already") && is("a/two.md") && read("a/Fox.md").contains("jumps"), s); c.rename(id("a/two.md"), "  "); ok("not to nothing", is("a/two.md") && said().isEmpty(), ""); c.rename(id("a/two.md"), "Second.markdown"); ok("a kind of its own stays", is("a/Second.markdown"), said()); c.rename(id("a/Second.markdown"), "two.md");
        disk.stuck = true; c.rename(id("a/two.md"), "no"); s = said(); ok("refused by Android: all as before", s.contains("could not be renamed") && c.files().contains("a/two.md"), s); disk.stuck = false;

        // deleting, and back
        c.open(id("a/two.md")); said(); c.remove(id("a/two.md")); s = said(); ok("deleted, closed and forgotten", !is("a/two.md") && s.contains("home") && s.contains("deleted [") && !c.has() && !c.recent().contains("two.md") && !c.files().contains("a/two.md"), s);
        String key = s.replaceAll("(?s).*deleted \\[\"(\\d+)\".*", "$1"); c.restore(key); s = said(); ok("and brought back to its place, letter for letter", read("a/two.md").equals("# Two\n\nQuick is **the** fox, and `brown`.\n") && c.id().equals(id("a/two.md")) && c.files().contains("a/two.md") && inside("deleted") == 0, s); c.restore(key); s = said(); ok("only once", s.contains("could not be brought back"), s);
        c.edit(0, 0, "# Two", "# Two and more"); c.remove(id("a/two.md")); s = said(); key = s.replaceAll("(?s).*deleted \\[\"(\\d+)\".*", "$1"); ok("words that were not saved yet are in the copy", inside("unsaved") == 0 && inside("deleted") == 2, s); c.restore(key); ok("and come back", read("a/two.md").startsWith("# Two and more"), read("a/two.md"));
        c.open(id("a/Fox.md")); c.remove(id("Untitled.md")); s = said(); ok("another note is deleted: the open one stays", !is("Untitled.md") && c.id().equals(id("a/Fox.md")) && !s.contains("home"), s); disk.stuck = true; c.remove(id("a/Fox.md")); s = said(); ok("refused by Android: it stays, open too", is("a/Fox.md") && s.contains("not deleted") && c.has() && c.files().contains("Fox.md"), s); disk.stuck = false; c.remove("/etc/passwd"); s = said(); ok("only what is in the folder", s.contains("not deleted") && Files.exists(Paths.get("/etc/passwd")), s);
        for (int i = 0; i < 30; i++) { file("t" + i + ".md", "t"); } c.folder(notes.toString(), "notes"); for (int i = 0; i < 30; i++) { c.remove(id("t" + i + ".md")); Thread.sleep(2); } ok("the last twenty are kept", inside("deleted") == 40, inside("deleted")); said();

        // words
        s = find(c, "quick brown"); ok("words that stand together are shown so", s.contains("The <mark>") || s.contains("\\u003cmark>quick brown\\u003c/mark>"), s); ok("all of them somewhere in the text will do", s.contains("a/two.md") && s.contains("a/Fox.md") && s.contains("\"done\":true") && !s.contains("README"), s); s = find(c, "GĘŚLĄ"); ok("large and small letters of any language", s.contains("three.md") && s.contains("gęślą"), s);
        s = find(c, "quick zebra"); ok("one of them missing: no", s.contains("\"l\":[]") && s.contains("\"done\":true"), s); s = find(c, "<"); ok("a sign of HTML does no harm", !s.contains("<p"), s); c.edit(0, 0, "# One", "# One xylophone"); c.save(false); c.folder(notes.toString(), "notes"); s = find(c, "xylophone"); ok("a changed note is read again", s.contains("Fox.md"), s); ok("an empty search is none", find(c, "  ").isEmpty(), "");
        int r = disk.reads; find(c, "fox"); ok("the next search does not read all again", disk.reads == r, disk.reads - r);
        Random x = new Random(4); int wrong = 0; String[] bits = {"a", "B", " ", "\n", "ł", "İ", "ß", "word", "*", "<b>", "&", "Σ", "𝔘"}; for (int k = 0; k < 60000; k++) { StringBuilder b = new StringBuilder(); for (int i = x.nextInt(60); i >= 0; i--) b.append(bits[x.nextInt(bits.length)]); String t = b.toString(); String[] q = (bits[x.nextInt(bits.length)] + bits[x.nextInt(bits.length)]).toLowerCase(Locale.ROOT).trim().split("\\s+"); if (q[0].isEmpty()) continue; String[] g = Core.cut(t, q); if (g != null && (!t.contains(g[1]) || !g[0].contains("<mark>" + Markdown.escape(g[1]) + "</mark>") || g[0].replaceAll("</?mark>", "").contains("<"))) wrong++; if (g == null && t.toLowerCase(Locale.ROOT).length() == t.length()) for (String w : q) if (!t.toLowerCase(Locale.ROOT).contains(w)) { g = q; break; } if (g == null && t.toLowerCase(Locale.ROOT).length() == t.length()) wrong++; } ok("in 60000 odd texts what is shown is there", wrong == 0, wrong);
        for (int i = 0; i < 130; i++) file("many/n" + i + ".md", "needle " + i); c.folder(notes.toString(), "notes"); s = find(c, "needle"); ok("a hundred are enough", s.split("many/n").length > 100 && s.split("\"many/n").length == 101, s.split("\"many/n").length);
        System.out.println("BAD " + bad); System.exit(bad > 0 ? 1 : 0);
    }
}
