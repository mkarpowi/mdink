package io.github.mkarpowi.mdink;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;

/** Opening, saving, following and listing, on real files in a temporary folder. */
public class CoreTest {
    static int bad;
    static void ok(String name, boolean x, Object got) { System.out.println((x ? "ok   " : "FAIL ") + name + (x ? "" : "\n     got: " + String.valueOf(got).replace("\n", "\\n"))); if (!x) bad++; }

    static class Files2 implements Core.Disk {
        boolean fail, readOnly, silent, passing; int reads; final Path root;
        Files2(Path root) { this.root = root; }
        @Override public Core.Info info(String id) throws IOException { Path p = Paths.get(id); if (!Files.exists(p)) throw new FileNotFoundException(id); return new Core.Info(id, p.getFileName().toString(), null, Files.getLastModifiedTime(p).toMillis(), Files.size(p), !readOnly); }
        @Override public boolean lasting(String id) { return !passing; }
        @Override public byte[] read(String id, int limit) throws IOException { reads++; Path p = Paths.get(id); if (!Files.exists(p)) throw new FileNotFoundException(id); byte[] b = Files.readAllBytes(p); return limit > 0 && b.length > limit ? Arrays.copyOf(b, limit) : b; }
        @Override public void write(String id, byte[] b) throws IOException { if (fail) { Files.write(Paths.get(id), Arrays.copyOf(b, b.length / 2)); throw new IOException("no space left"); } if (!silent) Files.write(Paths.get(id), b); }
        @Override public List<Core.Info> walk(String folder) throws IOException {
            List<Core.Info> l = new ArrayList<>(); Path r = Paths.get(folder);
            try (java.util.stream.Stream<Path> s = Files.walk(r)) { for (Path p : (Iterable<Path>) s::iterator) if (Files.isDirectory(p)) { if (!p.equals(r)) l.add(new Core.Info(p.toString(), p.getFileName().toString(), r.relativize(p) + "/", 0, 0, true)); } else l.add(new Core.Info(p.toString(), p.getFileName().toString(), r.relativize(p).toString(), Files.getLastModifiedTime(p).toMillis(), Files.size(p), !readOnly)); }
            Collections.shuffle(l, new Random(3)); return l;
        }
        boolean stuck;
        @Override public Core.Info make(String folder, String in, String name, boolean dir) throws IOException { if (stuck) throw new IOException("this folder does not take new files"); Path p = Paths.get(in.isEmpty() ? folder : in).resolve(name); if (dir) Files.createDirectory(p); else Files.createFile(p); return info(p.toString()); }
        @Override public Core.Info rename(String id, String name) throws IOException { if (stuck) throw new IOException("Android does not allow another name here"); Path p = Paths.get(id), q = p.resolveSibling(name); if (Files.exists(q)) throw new IOException("exists"); Files.move(p, q); return info(q.toString()); }
        @Override public void delete(String id) throws IOException { if (stuck) throw new IOException("Android refused"); Files.delete(Paths.get(id)); }
    }

    /** Not put off because the last look took long on a busy machine. */
    static void look(Core c) { c.rest = Long.MIN_VALUE; c.check(); }

    public static void main(String[] a) throws Exception {
        final Path t = Files.createTempDirectory("mdink"), notes = t.resolve("notes"); final List<String> ev = Collections.synchronizedList(new ArrayList<String>());
        Files.createDirectories(notes.resolve("sub")); Files.createDirectories(notes.resolve("img"));
        for (int i : new int[]{10, 2, 1}) Files.write(notes.resolve("sub/C" + i + ".md"), ("---\nid: C" + i + "\ntitle: Note *" + i + "*\n---\n\nText " + i + ".\n").getBytes());
        Files.write(notes.resolve("a b.md"), "# Top\n\n![p](img/x%20y.png) ![q](img/none.png) [next](sub/C2.md#x) [out](../../etc)\n\nLast.\n".getBytes()); Files.write(notes.resolve("img/x y.png"), new byte[]{1});
        Files2 disk = new Files2(notes); Executor now = Runnable::run; Core.Out out = (n, j) -> ev.add(n + (j.equals("null") ? "" : " " + j)); File dir = t.resolve("app").toFile(); dir.mkdirs();
        Core c = new Core(dir, disk, out, now, now); String top = notes.resolve("a b.md").toString();
        c.open(top); String p = c.page(); ok("opens", ev.contains("opened") && p.contains("\"title\":\"Top\"") && p.contains("\"dirty\":false"), ev + p); ok("no folder: a picture shows its name", p.contains("class=\\\"pic\\\">p\\u003c/span>"), p);
        c.folder(notes.toString(), "notes"); String f = c.files(); ok("the folder in order, by title", f.indexOf("a b.md") < f.indexOf("C1.md") && f.indexOf("C1.md") < f.indexOf("C2.md") && f.indexOf("C2.md") < f.indexOf("C10.md") && f.contains("Note \\u003cem>10") && !f.contains("x y"), f);
        c.open(top); p = c.page(); ok("in the folder: picture and neighbour", p.contains("src=\\\"/doc/img/x%20y.png\\\"") && p.contains("class=\\\"pic\\\">q") && p.contains("\"prev\":null") && p.contains("Note \\u003cem>1\\u003c/em>"), p); ok("the picture has an address", notes.resolve("img/x y.png").toString().equals(c.picture("img/x y.png")) && c.picture("../app/state") == null, "");
        ok("a link opens the note", c.follow("sub/C2.md#x") && c.id().endsWith("C2.md") && !c.follow("../../../etc/passwd") && !c.follow("nothing.md"), c.id()); c.open(top); p = c.page(); String q = c.page(); ok("nothing is sent twice", q.contains("\"html\":{}"), q);
        q = c.edit(4, 4, "Last.", "Last *word*."); ok("an edit sends only that piece", q.contains("Last \\u003cem>word") && !q.contains("Top\\u003c/h1>\",") && q.contains("\"dirty\":true") && q.contains("\"undo\":true"), q); ok("a stale edit is refused", c.edit(4, 4, "Last.", "x").contains("\"no\""), "");
        Core d = new Core(dir, disk, out, now, now); d.open(top); ok("closed by Android: the changes come back", d.page().contains("Last \\u003cem>word") && d.page().contains("\"restored\":true"), d.page()); ok("and the file was not touched", new String(Files.readAllBytes(Paths.get(top))).endsWith("Last.\n"), "");
        ev.clear(); c.save(false); ok("saves", ev.toString().equals("[saved]") && new String(Files.readAllBytes(Paths.get(top))).endsWith("Last *word*.\n") && c.page().contains("\"dirty\":false"), ev); ok("the version before is kept", new String(Files.readAllBytes(dir.toPath().resolve("before/" + Core.hash(top.getBytes("UTF-8"))))).endsWith("Last.\n"), "");
        ok("no safety copy left behind", dir.toPath().resolve("unsaved").toFile().list().length == 0, Arrays.toString(dir.toPath().resolve("unsaved").toFile().list()));
        c.edit(4, 4, "Last *word*.", "Mine."); byte[] theirs = "# Theirs\n".getBytes(); Files.write(Paths.get(top), theirs); ev.clear(); look(c); look(c); ok("changed elsewhere: asks, once", ev.toString().equals("[conflict]"), ev); ev.clear(); c.save(false); ok("does not write over it", ev.toString().equals("[conflict]") && Arrays.equals(Files.readAllBytes(Paths.get(top)), theirs), ev);
        d = new Core(dir, disk, out, now, now); d.open(top); ev.clear(); d.save(false); ok("nor after a restart", ev.toString().equals("[conflict]") && Arrays.equals(Files.readAllBytes(Paths.get(top)), theirs), ev);
        c.save(true); ok("mine, when asked for", new String(Files.readAllBytes(Paths.get(top))).endsWith("Mine.\n"), ""); c.edit(0, 0, "# Top", "# Mine"); Files.write(Paths.get(top), theirs); c.reload(); ok("or theirs", c.page().contains("Theirs") && c.page().contains("\"dirty\":false"), c.page()); ok("mine is still kept then", dir.toPath().resolve("before").toFile().list().length == 2, "");
        ev.clear(); Files.write(Paths.get(top), "# Theirs 2\n\nNew.\n".getBytes()); look(c); ok("with nothing unsaved the page follows", ev.toString().equals("[followed]") && c.page().contains("Theirs 2"), ev);
        c.edit(2, 2, "New.", "Newer."); disk.fail = true; ev.clear(); c.save(false); ok("a failed write says so", ev.toString().contains("Not saved: no space left") && c.page().contains("\"dirty\":true"), ev); disk.fail = false; d = new Core(dir, disk, out, now, now); d.open(top); ok("and nothing is lost", d.page().contains("Newer.") && dir.toPath().resolve("before").toFile().list().length == 2, d.page()); ev.clear(); d.save(false); ok("trying again works, also after a restart", ev.toString().equals("[saved]") && new String(Files.readAllBytes(Paths.get(top))).equals("# Theirs 2\n\nNewer.\n"), ev); c.save(true);
        c.edit(2, 2, "Newer.", "Newest."); disk.silent = true; ev.clear(); c.save(false); ok("a write that did nothing is noticed", ev.toString().contains("does not read back"), ev); disk.silent = false; c.save(false); ok("then it saves", new String(Files.readAllBytes(Paths.get(top))).contains("Newest."), "");
        c.edit(2, 2, "Newest.", "X."); c.step(true); ok("undone is clean again", c.page().contains("\"dirty\":false") && dir.toPath().resolve("unsaved").toFile().list().length == 0, c.page());
        disk.readOnly = true; c.close(); Core e = new Core(t.resolve("app2").toFile(), disk, out, now, now); t.resolve("app2").toFile().mkdirs(); e = new Core(t.resolve("app2").toFile(), disk, out, now, now); e.open(top); e.edit(2, 2, "Newest.", "Copy."); ev.clear(); e.save(false); ok("a file that can only be read asks for a copy", ev.toString().startsWith("[copy "), ev); disk.readOnly = false; String cp = notes.resolve("copy.md").toString(); Files.write(Paths.get(cp), new byte[0]); e.saveAs(cp, e.id()); ok("and goes on as that copy", new String(Files.readAllBytes(Paths.get(cp))).contains("Copy.") && e.id().equals(cp) && e.page().contains("\"dirty\":false"), e.page());
        ev.clear(); Files.write(notes.resolve("bin.md"), new byte[]{'a', 0, 'b'}); c.open(notes.resolve("bin.md").toString()); c.open(notes.resolve("gone.md").toString()); ok("what cannot be opened", ev.toString().contains("not a text file") && ev.toString().contains("no longer there"), ev); ok("recent ones, without those", c.recent().contains("a b.md") && !c.recent().contains("gone") && !c.recent().contains("bin.md"), c.recent());
        c.set("size", "24"); c.open(top); c.seen(2); c.flush(); d = new Core(dir, disk, out, now, now); d.open(top); ok("settings and the place are remembered", d.get("size").equals("24") && d.page().contains("\"at\":2"), d.page()); disk.reads = 0; d.folder(notes.toString(), "notes"); ok("only titles of changed files are read again", disk.reads == 3, disk.reads);
        ok("ticks", c.insert(2, "- [ ] do").contains("\"line\":4") && c.tick(4).contains("checked>do"), c.source(0, -1)); ok("whole text", c.source(0, -1).startsWith("# Theirs 2\n\nNewest.\n\n- [x] do"), c.source(0, -1));
        // opened from another program: allowed only now
        File d3 = t.resolve("app3").toFile(); disk.passing = true; Path mail = t.resolve("mail.md"); Files.write(mail, "Hi.\n".getBytes()); e = new Core(d3, disk, out, now, now); e.open(mail.toString()); ok("a passing file is not remembered", e.recent().equals("[]") && e.get("last").isEmpty(), e.recent()); e.edit(0, 0, "Hi.", "Hi you."); Files.delete(mail);
        e = new Core(d3, disk, out, now, now); String l = e.recent(); ok("but its unsaved text is offered again", l.contains("mail.md") && l.contains("Not saved yet"), l); e.open(l.split("\"")[1]); ok("and opens", e.page().contains("Hi you."), e.page()); e.edit(0, 0, "Hi you.", "Hi all."); ev.clear(); e.save(false); ok("to be saved somewhere", ev.toString().startsWith("[copy "), ev); disk.passing = false; e.saveAs(cp, e.id()); ok("then it is gone from there", !e.recent().contains("Not saved") && new String(Files.readAllBytes(Paths.get(cp))).equals("Hi all.\n") && d3.toPath().resolve("unsaved").toFile().list().length == 0, e.recent());
        ev.clear(); e.set("last", "/gone.md"); e = new Core(d3, disk, out, now, now); e.open("/gone.md", true); ok("a last document that is gone: no complaint", ev.toString().equals("[home]"), ev);
        Path twin = t.resolve("shared a b.md"); Files.copy(Paths.get(top), t.resolve("a b.md")); e.open(t.resolve("a b.md").toString()); e.folder(notes.toString(), "notes"); ok("a copy elsewhere is not the folder's file", !e.id().equals(top) && e.page().contains("\"path\":\"\""), e.id()); e.open(top); ok("the folder's own file has its place", e.page().contains("\"path\":\"a b.md\""), e.page()); ev.clear(); e.folder(notes.toString(), "notes"); ok("nothing new, nothing said", ev.isEmpty(), ev); Files.write(notes.resolve("new.md"), "# N\n".getBytes()); e.folder(notes.toString(), "notes"); ok("a new note is", ev.size() > 0 && e.files().contains("new.md"), ev);
        e.fresh(notes.resolve("new.md").toString()); ok("a new note opens", e.id().endsWith("new.md"), e.id()); String p1 = e.page(true), p2 = e.page(true), p3 = e.page(); ok("a page that starts afresh gets everything", p1.equals(p2) && p1.contains("N\\u003c/h1>") && p3.contains("\"html\":{}"), p2);
        System.out.println("BAD " + bad); System.exit(bad > 0 ? 1 : 0);
    }
}
