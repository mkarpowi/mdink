package io.github.mkarpowi.mdink;

import java.io.*;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;
import java.util.concurrent.Executor;

/** What a review found in 0.1.0, one check for each: with files in memory that can fail, change or be slow at the worst moment. */
public class ReviewTest {
    static int bad;
    static void ok(String name, boolean x, Object got) { System.out.println((x ? "ok   " : "FAIL ") + name + (x ? "" : "\n     got: " + String.valueOf(got).replace("\n", "\\n"))); if (!x) bad++; }

    static class Mem implements Core.Disk {
        final Map<String, String> f = new TreeMap<>(); long clock = 1; final Map<String, Long> time = new HashMap<>(); int failReads; Exception walk; Runnable during;
        void put(String id, String s) { f.put(id, s); time.put(id, ++clock); }
        private byte[] b(String id) throws IOException { if (!f.containsKey(id)) throw new FileNotFoundException(id); return f.get(id).getBytes(StandardCharsets.UTF_8); }
        static String name(String id) { String s = id.replace("%2F", "/"); return s.substring(s.lastIndexOf('/') + 1); }
        @Override public Core.Info info(String id) throws IOException { return new Core.Info(id, name(id), null, time.getOrDefault(id, 0L), b(id).length, true); }
        @Override public boolean lasting(String id) { return true; }
        @Override public Core.Info make(String folder, String in, String name, boolean dir) throws IOException { throw new IOException("no"); }
        @Override public Core.Info rename(String id, String name) throws IOException { throw new IOException("no"); }
        @Override public void delete(String id) throws IOException { throw new IOException("no"); }
        @Override public byte[] read(String id, int limit) throws IOException { if (failReads > 0) { failReads--; throw new IOException("busy"); } byte[] b = b(id); return limit > 0 && b.length > limit ? Arrays.copyOf(b, limit) : b; }
        @Override public void write(String id, byte[] b) { put(id, new String(b, StandardCharsets.UTF_8)); Runnable r = during; during = null; if (r != null) r.run(); }
        @Override public List<Core.Info> walk(String folder) throws IOException {
            if (walk instanceof IOException) throw (IOException) walk; if (walk != null) throw (RuntimeException) walk;
            List<Core.Info> l = new ArrayList<>(); for (String id : f.keySet()) if (id.startsWith(folder + "/")) l.add(new Core.Info(id, name(id), id.substring(folder.length() + 1), time.get(id), b(id).length, true)); return l;
        }
    }

    static class Later implements Executor {
        final ArrayDeque<Runnable> q = new ArrayDeque<>(); boolean hold;
        @Override public void execute(Runnable r) { q.add(r); if (!hold) run(); }
        void run() { hold = true; while (!q.isEmpty()) q.poll().run(); hold = false; }
    }

    static Mem disk; static Later io, slow; static final List<String> ev = new ArrayList<>(); static File dir;
    static Core again() { io = new Later(); slow = new Later(); ev.clear(); return new Core(dir, disk, (n, j) -> ev.add(n + (j.equals("null") ? "" : " " + j)), io, slow); }
    static Core fresh() throws IOException { dir = Files.createTempDirectory("review").toFile(); disk = new Mem(); return again(); }
    static void saveAs(Core c, String id, String from) throws Exception { for (Method m : Core.class.getDeclaredMethods()) if (m.getName().equals("saveAs")) { if (m.getParameterCount() == 2) m.invoke(c, id, from); else m.invoke(c, id); } }
    static String text(Core c) { return c.source(0, -1); }
    static String html(String md) { StringBuilder b = new StringBuilder(); try { for (Markdown.Block k : Markdown.page(md, Markdown.Links.NONE).blocks) b.append(k.html); } catch (RuntimeException e) { b.append(e); } return b.toString(); }

    public static void main(String[] a) throws Exception {
        // 2: odd words after the fence
        for (String s : new String[]{"{", "{}", " { ", "{.python}", "{r, echo=FALSE}", ".", "c++", "Python title=\"x\""}) ok("a fence with " + s, html("```" + s + "\nx\n```\n").contains("<pre") && html("```" + s + "\nx\n```\n").contains("x"), html("```" + s + "\nx\n```\n"));
        ok("its language", html("```{.python}\nx\n```\n").contains("data-lang=\"python\"") && html("```{r, echo=F}\nx\n```\n").contains("data-lang=\"r\""), html("```{.python}\nx\n```\n"));
        // 3: the last line has no ending
        Doc d = new Doc("a\nb\nc\nd".getBytes()); d.replace(1, 3, "b\nc\nd", "b\nc"); ok("a shorter end", d.text().equals("a\nb\nc") && d.size() == 3, d.text() + " in " + d.size()); d.insert(2, "e"); ok("and lines after it are counted right", d.text().equals("a\nb\nc\n\ne\n"), d.text());
        d = new Doc("a\nb".getBytes()); d.replace(0, 1, "a\nb", "a\nb\n\nc"); ok("a longer end", d.text().equals("a\nb\n\nc") && d.size() == 4, d.text());
        Random r0 = new Random(5); String[] bit = {"a", "b", "", "c"}; for (int k = 0; k < 20000; k++) {  // whatever is replaced: the lines are what they would be if the file were read afresh
            StringBuilder s0 = new StringBuilder(), s1 = new StringBuilder(); for (int i = r0.nextInt(5); i >= 0; i--) s0.append(bit[r0.nextInt(4)]).append(i > 0 ? r0.nextInt(3) == 0 ? "\r\n" : "\n" : ""); for (int i = r0.nextInt(5); i >= 0; i--) s1.append(bit[r0.nextInt(4)]).append(i > 0 ? "\n" : "");
            d = new Doc(s0.toString().getBytes()); int x = r0.nextInt(d.size()), y = x + r0.nextInt(d.size() - x), n0 = d.size(); String o = d.source(x, y), w0 = s1.toString(), head = x > 0 ? d.source(0, x - 1) + "\n" : "", tail = y + 1 < n0 ? "\n" + d.source(y + 1, n0 - 1) : ""; d.replace(x, y, o, w0); Doc e = new Doc(d.bytes());
            if (d.size() != e.size() || !d.source(0, d.size()).equals(e.source(0, e.size())) || !w0.trim().isEmpty() && !d.source(0, d.size()).equals(head + w0 + tail)) { ok("replacing", false, s0 + " [" + x + "-" + y + "] -> " + w0 + " gives " + d.text()); break; }
        }
        // 16, 17, 18
        ok("ids of the document are its own", html("# End\n\n[x](#end)[^1]\n\n[^1]: n\n").matches("(?s).*id=\"md-end\".*id=\"md-fr-.*id=\"md-fn-.*") && !html("# List\n").contains("id=\"list\""), html("# End\n\n[x](#end)[^1]\n\n[^1]: n\n"));
        for (String s : new String[]{"$$", "\\["}) { String h = html("Cost:\n\n" + s + "\n\nMore *words*.\n\n# Head\n"); ok("a " + s + " that nothing closes", h.contains("<em>words</em>") && h.contains("<h1"), h); }
        ok("a closed one after an open one", html("$$\n\na\n\n\\[ x \\]\n").contains("class=\"tx d\">x<"), html("$$\n\na\n\n\\[ x \\]\n")); ok("words after a formula", html("$$ x $$ is *it*\n").contains("is <em>it</em>") && html("$$\nx\n$$, so\n").contains(", so"), html("$$ x $$ is *it*\n")); ok("its full stop stays in it", html("$$\nx\n$$.\n").contains(">x.<"), html("$$\nx\n$$.\n"));
        StringBuilder deep = new StringBuilder(); for (int i = 0; i < 20000; i++) deep.append('>'); long t0 = System.nanoTime(); ok("very deep quotes", html(deep + " x\n\nend\n").contains("end"), ""); for (int i = 0; i < 3000; i++) deep.append("$$\n\n"); ok("and many open formulas", html(deep.substring(20000) + "$$\n\nend").contains("end") && System.nanoTime() - t0 < 8e9, (System.nanoTime() - t0) / 1000000 + " ms");

        // 4: the file could not be read for a moment, while another program changed it
        Core c = fresh(); disk.put("/n/a.md", "one\n"); c.open("/n/a.md"); c.edit(0, 0, "one", "mine"); disk.put("/n/a.md", "theirs\n"); disk.failReads = 1; c.save(false); ev.clear(); c.save(false); ok("a failed reading does not end in writing over theirs", disk.f.get("/n/a.md").equals("theirs\n") && ev.toString().contains("conflict"), disk.f + " " + ev);
        // 5: the same name and words elsewhere
        c = fresh(); disk.put("/x/README.md", "same\n"); disk.put("/n/README.md", "same\n"); c.open("/x/README.md"); c.folder("/n", "n"); c.edit(0, 0, "same", "changed"); c.save(false); ok("the file that was opened is the one that is written", disk.f.get("/x/README.md").equals("changed\n") && disk.f.get("/n/README.md").equals("same\n"), disk.f);
        c = fresh(); String p = "content://com.android.externalstorage.documents/", one = p + "document/primary%3AN%2Fa.md", tree = p + "tree/primary%3AN/document"; disk.put(one, "x\n"); disk.f.put(tree + "/primary%3AN%2Fa.md", "x\n"); disk.time.put(tree + "/primary%3AN%2Fa.md", 9L); c.open(one); c.folder(tree, "N"); ok("one file by two addresses: its place is known", c.page().contains("\"path\":\"primary%3AN%2Fa.md\"") && c.id().equals(one), c.page());
        // 6: closed by Android between "Save a copy" and the answer
        c = fresh(); disk.put("/n/a.md", "a\n"); disk.put("/n/b.md", "b\n"); c.open("/n/a.md"); c.edit(0, 0, "a", "a more"); c = again(); c.open("/n/b.md"); saveAs(c, "/n/copy.md", "/n/a.md"); ok("the copy is of the right document", disk.f.get("/n/copy.md").equals("a more\n"), disk.f); ok("and is shown", c.id().equals("/n/copy.md") && text(c).startsWith("a more"), c.id());
        // 7: another document is opened just while something is written
        c = fresh(); disk.put("/n/a.md", "a\n"); disk.put("/n/b.md", "b\n"); c.open("/n/a.md"); io.hold = true; c.open("/n/b.md"); c.edit(0, 0, "a", "a late"); io.run(); ok("the other is open", c.id().equals("/n/b.md"), c.id()); c.open("/n/a.md"); ok("late words are not lost", text(c).startsWith("a late"), text(c));
        c = fresh(); disk.put("/n/a.md", "a\n"); c.open("/n/a.md"); final Core c1 = c; disk.during = () -> c1.edit(0, 0, "a", "typed meanwhile"); saveAs(c, "/n/copy.md", "/n/a.md"); ok("nor what is typed while a copy is written", c.id().equals("/n/copy.md") && text(c).startsWith("typed meanwhile") && c.page().contains("\"dirty\":true"), text(c)); c.save(false); ok("it goes into the copy", disk.f.get("/n/copy.md").equals("typed meanwhile\n") && disk.f.get("/n/a.md").equals("a\n"), disk.f);
        // 9: the note is gone, the unsaved words are not
        c = fresh(); disk.put("/n/a.md", "a\n"); c.open("/n/a.md"); c.edit(0, 0, "a", "precious"); disk.f.remove("/n/a.md"); c = again(); c.open("/n/a.md", true); ok("unsaved words of a deleted note open", text(c).startsWith("precious"), ev + text(c)); c = again(); String r = c.recent(); ok("and are listed", r.contains("Not saved yet") && r.contains("a.md"), r);
        c.open(r.split("\"")[1]); saveAs(c, "/n/new.md", c.id()); ok("and can be saved elsewhere", "precious\n".equals(disk.f.get("/n/new.md")) && !c.recent().contains("Not saved yet"), disk.f + c.recent());
        c = fresh(); disk.put("/n/a.md", "a\n"); c.open("/n/a.md"); c.close(); disk.failReads = 1; c.open("/n/a.md"); ok("a moment's trouble does not make it forget", c.recent().contains("/n/a.md"), c.recent());
        // 13: tasks that moved
        c = fresh(); disk.put("/n/a.md", "- [ ] a\n\n- [ ] b\n"); c.open("/n/a.md"); c.page(); String q = c.edit(0, 2, "- [ ] a\n\n- [ ] b", "- [ ] a\n\n\n- [ ] b"); ok("tasks know their new lines", q.contains("data-l=\\\"3\\\""), q);
        // 14: what reached the file does not come back later
        c = fresh(); disk.put("/n/a.md", "a\n"); c.open("/n/a.md"); c.edit(0, 0, "a", "same words"); disk.put("/n/a.md", "same words\n"); c = again(); c.open("/n/a.md"); disk.put("/n/a.md", "newer\n"); c = again(); c.open("/n/a.md"); ok("an old safety copy stays away", text(c).startsWith("newer"), text(c));
        // 19, 20, 21, 22, 24: the folder
        c = fresh(); disk.put("/n/sub/a.md", "a\n"); disk.put("/n/sub/b.md", "b\n"); c.folder("/n", "n"); c.open("/n/sub/a.md"); ok("its place", c.page().contains("\"path\":\"sub/a.md\""), c.page()); c.folder("/n/sub", "sub"); ok("its place in another folder", c.page().contains("\"path\":\"a.md\"") && c.page().contains("\"next\":[\"/n/sub/b.md\""), c.page());
        disk.walk = new IOException("busy"); c.folder("/n/sub", "sub"); ok("a failed look keeps the folder", c.get("folder").equals("/n/sub"), c.get("folder")); disk.walk = new SecurityException("no"); c.folder("/n/sub", "sub"); ok("unless it may not be read", c.get("folder").isEmpty(), c.get("folder"));
        disk.walk = new SecurityException("no"); slow.hold = true; c.folder("/old", "old"); c.folder("/n", "n"); Runnable first = slow.q.poll(); first.run(); disk.walk = null; slow.run(); ok("a late answer about the old folder changes nothing", c.get("folder").equals("/n") && c.files().contains("sub/a.md"), c.get("folder") + c.files());
        for (int i = 0; i < 4; i++) { StringBuilder s = new StringBuilder("---\ntitle: Zażółć\n---\n" + "xxxx".substring(i)); while (s.length() < 6000) s.append("ż€"); disk.put("/n/z" + i + ".md", s.toString()); } c.folder("/n", "n"); ok("titles of long files", c.files().split("Zażółć", -1).length == 5, c.files());
        c = fresh(); disk.put("/n/a.md", "a\n"); c.open("/n/a.md"); c.edit(0, 0, "a", "a b"); c.folder("/n", "n"); ok("with unsaved words too, and the same address", c.page().contains("\"path\":\"a.md\"") && text(c).startsWith("a b") && c.id().equals("/n/a.md"), c.page());
        io.hold = true; for (int i = 0; i < 9; i++) c.check(); ok("checks do not pile up", io.q.size() == 1, io.q.size()); io.run();
        // the window never waits for a long document
        final Core c2 = c; final boolean[] got = {false}; Thread w = new Thread(() -> { c2.get("theme"); got[0] = true; }); synchronized (c2) { w.start(); w.join(1500); } ok("a setting is there at once", got[0], "it waited");
        System.out.println("BAD " + bad); System.exit(bad > 0 ? 1 : 0);
    }
}
