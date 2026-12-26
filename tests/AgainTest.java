package io.github.mkarpowi.mdink;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;
import java.util.concurrent.*;

/** What the review of 0.4.1 found outside the page, a check for each: with files that have several addresses, as Android's have. */
public class AgainTest {
    static int bad;
    static void ok(String name, boolean x, Object got) { System.out.println((x ? "ok   " : "FAIL ") + name + (x ? "" : "\n     got: " + String.valueOf(got).replace("\n", "\\n").replace("\r", "\\r"))); if (!x) bad++; }

    /** One file, many addresses: content://p/document/a%2Fn.md, or by way of a folder content://p/tree/a/document/a%2Fn.md. */
    static class Phone implements Core.Disk {
        final TreeMap<String, String> f = new TreeMap<>(); final Map<String, Long> time = new HashMap<>(); final Set<String> shut = new HashSet<>(); long clock = 1; boolean full;
        static String key(String id) { try { return URLDecoder.decode(id.substring(id.lastIndexOf('/') + 1), "UTF-8"); } catch (UnsupportedEncodingException e) { throw new IllegalStateException(e); } }
        static String code(String k) { try { return URLEncoder.encode(k, "UTF-8").replace("+", "%20"); } catch (UnsupportedEncodingException e) { throw new IllegalStateException(e); } }
        static String alone(String k) { return "content://p/document/" + code(k); }
        static String tree(String t) { return "content://p/tree/" + code(t); }
        static String in(String t, String k) { return tree(t) + "/document/" + code(k); }
        void put(String k, String s) { f.put(k, s); time.put(k, ++clock); }
        private String at(String id) throws IOException { String k = key(id); if (!f.containsKey(k)) throw new FileNotFoundException(id); return k; }
        @Override public Core.Info info(String id) throws IOException { String k = at(id); return new Core.Info(id, k.substring(k.lastIndexOf('/') + 1), null, time.get(k), f.get(k) == null ? 0 : f.get(k).getBytes(StandardCharsets.UTF_8).length, true); }
        @Override public byte[] read(String id, int limit) throws IOException { byte[] b = f.get(at(id)).getBytes(StandardCharsets.UTF_8); return limit > 0 && b.length > limit ? Arrays.copyOf(b, limit) : b; }
        @Override public void write(String id, byte[] b) throws IOException { String k = at(id); if (full) throw new IOException("no space left"); put(k, new String(b, StandardCharsets.UTF_8)); }
        @Override public boolean lasting(String id) { return true; }
        @Override public Core.Info make(String folder, String in, String name, boolean dir) throws IOException { String t = key(folder), d = in.isEmpty() ? t : key(in); if (shut.contains(t) || !f.containsKey(d)) throw new IOException("this folder does not take new files"); f.put(d + "/" + name, dir ? null : ""); time.put(d + "/" + name, ++clock); return info(in(t, d + "/" + name)); }
        @Override public Core.Info rename(String id, String name) throws IOException { String k = at(id), n = k.substring(0, k.lastIndexOf('/') + 1) + name; put(n, f.remove(k)); return info(id.substring(0, id.lastIndexOf('/') + 1) + code(n)); }
        @Override public void delete(String id) throws IOException { f.remove(at(id)); }
        @Override public List<Core.Info> walk(String folder) throws IOException {
            String t = key(folder); List<Core.Info> l = new ArrayList<>();
            for (Map.Entry<String, String> e : f.entrySet()) if (e.getKey().startsWith(t + "/")) { String k = e.getKey(), p = k.substring(t.length() + 1), n = k.substring(k.lastIndexOf('/') + 1); l.add(e.getValue() == null ? new Core.Info(in(t, k), n, p + "/", 0, 0, true) : new Core.Info(in(t, k), n, p, time.get(k), e.getValue().getBytes(StandardCharsets.UTF_8).length, true)); }
            return l;
        }
    }

    static Phone disk; static File dir; static final List<String> ev = Collections.synchronizedList(new ArrayList<>()), made = new ArrayList<>();
    static Core again() { ev.clear(); return new Core(dir, disk, new Core.Out() { @Override public void event(String n, String j) { ev.add(n + (j.equals("null") ? "" : " " + j)); } @Override public void made(String id) { made.add(id); } }, Runnable::run, Runnable::run); }
    static Core fresh() throws IOException { dir = Files.createTempDirectory("again").toFile(); disk = new Phone(); for (String d : new String[]{"n", "n/sub", "m", "m/sub", "q", "q/n"}) disk.f.put(d, null); return again(); }
    static String text(Core c) { return c.source(0, -1).replaceAll("\n$", ""); }
    static String all() { String s = String.join(" | ", ev); ev.clear(); return s; }
    static String hash(String s) { return Core.hash(s.getBytes(StandardCharsets.UTF_8)); }
    static void keep(String h, String id, String text, String was, long when) throws IOException { File u = new File(dir, "unsaved/" + h); Files.write(u.toPath(), text.getBytes()); Files.write(new File(u + ".base").toPath(), hash(was).getBytes()); Files.write(new File(u + ".name").toPath(), ("n.md\n" + id).getBytes()); u.setLastModified(when); }
    static int waiting() { return new File(dir, "unsaved").list().length; }
    static String html(String md) { StringBuilder b = new StringBuilder(); for (Markdown.Block k : Markdown.page(md, Markdown.Links.NONE).blocks) b.append(k.html); return b.toString(); }
    static int turn(Core c) { return ((Double) Json.read(c.around()).get("turn")).intValue(); }
    static String order(String... names) { List<Core.Info> l = new ArrayList<>(); for (String n : names) l.add(new Core.Info(n, n, n, 0, 0, true)); Collections.shuffle(l, new Random(4)); Collections.sort(l, Core.order()); StringBuilder b = new StringBuilder(); for (Core.Info i : l) b.append(b.length() > 0 ? ", " : "").append(i.path); return b.toString(); }

    public static void main(String[] x) throws Exception {
        String one = Phone.alone("n/n.md"), two = Phone.in("n", "n/n.md"), other = Phone.alone("m/o.md");
        // 1: one file, opened by two addresses
        Core c = fresh(); disk.put("n/n.md", "a\n"); disk.put("m/o.md", "o\n"); c.open(one); c.edit(0, 0, "a", "a precious"); c.open(other); c.open(two); ok("words that are not saved belong to the file, not to its address", text(c).equals("a precious"), text(c));
        c.edit(0, 0, "a precious", "a precious one"); c = again(); c.open(one); ok("the other way round, and after a restart", text(c).equals("a precious one") && waiting() == 3, text(c)); c.save(false); ok("saved once, and nothing waits any more", disk.f.get("n/n.md").equals("a precious one\n") && waiting() == 0 && !c.recent().contains("Not saved yet"), disk.f + c.recent());
        // the same for what 0.4.1 has left behind
        c = fresh(); disk.put("n/n.md", "a\n"); keep(hash(one), one, "from 0.4.1\n", "a\n", 1000000); c = again(); c.open(two); ok("a text kept by 0.4.1 is found", text(c).equals("from 0.4.1") && waiting() == 3 && c.page().contains("\"restored\":true"), text(c) + waiting()); c.save(false); ok("and its file is known: no question asked", disk.f.get("n/n.md").equals("from 0.4.1\n"), all());
        c = fresh(); disk.put("n/n.md", "a\n"); keep(hash(one), one, "earlier\n", "a\n", 1000000); keep(hash(two), two, "later\n", "a\n", 2000000); c = again(); c.open(one); ok("two of them: the later one is the file's", text(c).equals("later"), text(c)); String r = c.recent(); java.util.regex.Matcher m = java.util.regex.Pattern.compile("unsaved:[0-9a-f]+").matcher(r); ok("the other is offered by itself", m.find() && !m.group().endsWith(hash("p\tn/n.md")), r); c.open(m.group()); ok("and can be read and copied", text(c).equals("earlier"), text(c)); c.save(false); ok("not saved over the file", all().contains("copy") && disk.f.get("n/n.md").equals("a\n"), disk.f);
        c = fresh(); disk.put("n/n.md", "a\n"); keep(hash(one), one, "mine\n", "older\n", 1000000); c = again(); c.open(one); all(); c.save(false); ok("changed since by something else: it asks", all().contains("conflict") && disk.f.get("n/n.md").equals("a\n"), disk.f); String odd = "content://mail/7"; keep(hash(odd), odd, "m\n", "x\n", 5); c = again(); ok("an address of another kind stays as it is", new File(dir, "unsaved/" + hash(odd)).exists() && c.recent().contains("Not saved yet"), c.recent());
        // 2: the open document only looks like the note in the folder
        c = fresh(); disk.put("q/n/n.md", "same\n"); disk.put("n/n.md", "same\n"); c.open(Phone.alone("q/n/n.md")); c.folder(Phone.tree("n"), "n"); ok("it stands in for a note of the folder", c.page().contains("\"path\":\"n.md\""), c.page()); c.edit(0, 0, "same", "mine"); all(); c.rename(two, "Other"); ok("that one gets another name: the open one is left alone", c.id().equals(Phone.alone("q/n/n.md")) && text(c).equals("mine") && c.page().contains("\"path\":\"\""), c.id()); c.save(false); ok("and saved where it was opened", disk.f.get("q/n/n.md").equals("mine\n") && disk.f.get("n/Other.md").equals("same\n"), disk.f);
        c = fresh(); disk.put("q/n/n.md", "same\n"); disk.put("n/n.md", "same\n"); c.open(Phone.alone("q/n/n.md")); c.folder(Phone.tree("n"), "n"); c.edit(0, 0, "same", "mine"); c.remove(two); ok("that one is deleted: the open one stays", c.has() && text(c).equals("mine") && !all().contains("home") && !disk.f.containsKey("n/n.md") && waiting() == 3, disk.f); c = again(); String key = new File(dir, "deleted").list()[0].replace(".name", ""); c.restore(key); ok("and the copy is of the deleted one", disk.f.get("n/n.md").equals("same\n"), disk.f);
        c = fresh(); disk.put("n/n.md", "a\n"); c.open(one); c.folder(Phone.tree("n"), "n"); c.edit(0, 0, "a", "b"); c.rename(two, "Other"); ok("the open one by its other address goes along, with its words", c.id().equals(Phone.in("n", "n/Other.md")) && text(c).equals("b") && c.page().contains("\"path\":\"Other.md\""), c.id()); c = again(); c.open(Phone.alone("n/Other.md")); ok("also after a restart", text(c).equals("b"), text(c));
        // 3: the list after saving, and after another program has written
        c = fresh(); disk.put("n/n.md", "# Old\n"); disk.put("n/z.md", "# Z\n"); c.folder(Phone.tree("n"), "n"); c.open(two); c.edit(0, 0, "# Old", "# New"); String was = c.files(); c.save(false); ok("saved: the list has the new title and time", c.files().contains("\"New\"," + disk.time.get("n/n.md")) && was.contains("\"Old\"") && !c.files().contains("\"Old\""), c.files()); c.search("new", 3); ok("and the search the new words", all().contains("<mark>New</mark>".replace("<", "\\u003c")), "");
        disk.put("n/n.md", "# Theirs\n"); CoreTest.look(c); ok("written by another program: the same", c.files().contains("\"Theirs\"," + disk.time.get("n/n.md")) && all().contains("followed"), c.files());
        // 4 and 8: bringing back
        c = fresh(); disk.put("n/sub/n.md", "words\n"); disk.f.put("m/sub", null); c.folder(Phone.tree("n"), "n"); all(); c.remove(Phone.in("n", "n/sub/n.md")); key = all().replaceAll("(?s).*deleted \\[\"(\\d+)\".*", "$1"); disk.full = true; c.restore(key); String s = all(); ok("no room to bring it back: it says so, and can be asked again", s.contains("deleted [\"" + key + "\",\"n.md\",\"no space left\"]") && !s.contains("problem") && !disk.f.containsKey("n/sub/n.md"), s + disk.f); disk.full = false;
        c.folder(Phone.tree("m"), "m"); all(); c.restore(key); s = all(); ok("back where it was, though another folder is open", "words\n".equals(disk.f.get("n/sub/n.md")) && !disk.f.containsKey("m/sub/n.md") && c.id().equals(Phone.in("n", "n/sub/n.md")) && c.page().contains("\"path\":\"\""), disk.f + s); c.restore(key); s = all(); ok("only once", s.startsWith("problem") && !s.contains("deleted"), s);
        c = fresh(); disk.put("n/n.md", "words\n"); c.folder(Phone.tree("n"), "n"); all(); c.remove(two); key = all().replaceAll("(?s).*deleted \\[\"(\\d+)\".*", "$1"); disk.shut.add("n"); c.folder(Phone.tree("m"), "m"); c.restore(key); ok("its folder is gone: into the open one", "words\n".equals(disk.f.get("m/n.md")) && c.files().contains("\"n.md\""), disk.f);
        c = fresh(); c.folder(Phone.tree("n"), "n"); Files.write(new File(dir, "deleted/77").toPath(), "old\n".getBytes()); Files.write(new File(dir, "deleted/77.name").toPath(), "sub/o.md".getBytes()); c.restore("77"); ok("one that an older version has deleted", "old\n".equals(disk.f.get("n/sub/o.md")), disk.f);
        // 6: lines that end in a lone CR
        Doc d = new Doc("# T\r\rFirst.\r\rLast.\r".getBytes()); int at = d.insert(2, "New."); ok("a new paragraph in a file of an old Mac", d.text().equals("# T\r\rFirst.\r\rNew.\r\rLast.\r") && d.source(at, at).equals("New."), d.text()); Random k0 = new Random(8); String[] bit = {"a", "b", "", "c"}, end = {"\r", "\n", "\r\n"}; String broke = "";
        for (int i = 0; i < 60000 && broke.isEmpty(); i++) { StringBuilder b0 = new StringBuilder(), b1 = new StringBuilder(); for (int n = k0.nextInt(6); n >= 0; n--) b0.append(bit[k0.nextInt(4)]).append(n > 0 ? end[k0.nextInt(3)] : ""); for (int n = k0.nextInt(4); n >= 0; n--) b1.append(bit[k0.nextInt(4)]).append(n > 0 ? "\n" : ""); d = new Doc(b0.toString().getBytes()); int a = k0.nextInt(d.size()), z = a + k0.nextInt(d.size() - a); if (k0.nextBoolean()) d.insert(a, "x" + b1); else d.replace(a, z, d.source(a, z), b1.toString()); Doc e = new Doc(d.bytes()); if (e.size() != d.size() || !e.source(0, e.size() - 1).equals(d.source(0, d.size() - 1))) broke = b0 + " -> " + d.text(); String t1 = d.text(); d.step(true); if (!d.text().equals(b0.toString())) broke = b0 + " is not back: " + d.text(); d.step(false); if (!d.text().equals(t1)) broke = "not done again: " + t1; }
        ok("with mixed endings the lines are always counted as in a file read afresh", broke.isEmpty(), broke);
        // 7: saving when the file is gone and nothing was changed
        c = fresh(); disk.put("n/n.md", "a\n"); c.open(two); disk.f.remove("n/n.md"); all(); c.save(false); s = all(); ok("deleted by something else: saving does not say Saved", s.equals("copy \"n.md\"") && c.page().contains("\"dirty\":true"), s); c = again(); ok("and the words are kept", waiting() == 3 && c.recent().contains("n.md"), c.recent());
        // 9: the order of names
        Locale home = Locale.getDefault(); Locale.setDefault(new Locale("pl", "PL")); s = order("Dom.md", "\u0106ma.md", "Lato.md", "\u0141\u00f3d\u017a.md", "Oko.md", "\u00d3sma.md", "Zebra.md", "\u017baba.md", "C10.md", "C2.md", "c3.md", "\u0141\u0105ki/a.md", "Zio\u0142a/a.md", "Las/a.md"); ok("letters as the language has them, numbers by their size", s.equals("C2.md, c3.md, C10.md, \u0106ma.md, Dom.md, Lato.md, \u0141\u00f3d\u017a.md, Oko.md, \u00d3sma.md, Zebra.md, \u017baba.md, Las/a.md, \u0141\u0105ki/a.md, Zio\u0142a/a.md"), s);
        String[] w = {"", "a", "A", "\u0105", "b", "1", "01", "12", " ", "-", "\u0001", "\u017c"}; List<String> l = new ArrayList<>(); for (int i = 0; i < 160; i++) { StringBuilder b = new StringBuilder(); for (int n = k0.nextInt(5); n >= 0; n--) b.append(w[k0.nextInt(w.length)]); l.add(b.toString()); } java.text.Collator co = Core.letters(); broke = ""; for (String p : l) for (String q : l) { int pq = Integer.signum(Core.natural(p, q, co)); if (pq != -Integer.signum(Core.natural(q, p, co)) || pq == 0 && !p.equals(q)) broke = p + "/" + q; if (pq < 0) for (String v : l) if (Core.natural(q, v, co) < 0 && Core.natural(p, v, co) >= 0) broke = p + "/" + q + "/" + v; } ok("and it is an order, whatever the names", broke.isEmpty(), broke); Locale.setDefault(home);
        // 21: a new note is not the one that had its name before
        c = fresh(); c.folder(Phone.tree("n"), "n"); made.clear(); c.make("", "Idea", false); c.make("", "Dir", true); disk.put("n/New.md", ""); c.fresh(Phone.alone("n/New.md")); ok("a new note is told, a new folder is not", made.equals(Arrays.asList(Phone.in("n", "n/Idea.md"), Phone.alone("n/New.md"))), made);
        // 38: words for a document that is not open any more
        c = fresh(); disk.put("n/n.md", "same\n\n- [ ] t\n"); disk.put("m/o.md", "same\n\n- [ ] t\n"); c.open(one); int t = turn(c); c.edit(t, 0, 0, "same", "same one"); c.step(t, true); c.open(other); s = c.edit(t, 0, 0, "same", "wrong") + c.insert(t, 0, "wrong") + c.tick(t, 2) + c.step(t, false); ok("they do not end up in the next one", text(c).equals("same\n\n- [ ] t") && s.split("\"no\"").length == 5, text(c) + s); ok("its own do", c.edit(turn(c), 0, 0, "same", "right").contains("\"dirty\":true") && c.insert(turn(c), 0, "more").contains("\"line\"") && c.tick(turn(c), 4).contains("checked") && !c.step(turn(c), true).contains("\"no\""), text(c));
        t = turn(c); c.saveAs(Phone.alone("n/n.md"), other); ok("saved as another file, it is still the same one", turn(c) == t, turn(c)); CoreTest.look(c); disk.put("n/n.md", "theirs\n"); c.reload(); ok("read anew, it is not", turn(c) != t, "");
        // 45: a folder with nothing to read
        c = fresh(); disk.put("n/p.pdf", "x"); c.folder(Phone.tree("n"), "n"); all(); c.folder(Phone.tree("n"), "n"); s = all(); ok("a folder without notes answers every time", s.contains("files"), s);
        // 23: old words copied with other spaces
        for (String[] q : new String[][]{{"- a\n\t- b\n\t- c", "    - b", "    - B", "- a\n\t- B\n\t- c"}, {"- a\n  - b\n  - c", "    - b", "    - B", "- a\n  - B\n  - c"}, {"- a\n\t- b\n\t- c", "    - b", "", "- a\n\t- c"}, {"x\n\n\treturn 1\n\treturn 2", "    return 2", "    return 3", "x\n\n\treturn 1\n\treturn 3"}, {"one  two three", "one two ", "1 2 ", "1 2 three"}}) { Talk.Answer v = Talk.read("<mdink-old>" + q[1] + "</mdink-old><mdink-new>" + q[2] + "</mdink-new>", q[0], true); ok("copied loosely: \u201c" + q[1] + "\u201d", q[3].equals(v.text), v.text + " lost " + v.lost); }
        // 28, 31, 32
        s = html("---\n# My talk\n\nFirst.\n\n- a point\n\n---\n\n# Second\n"); ok("a rule above a heading is no header", s.contains("My talk</h1>") && s.contains("First.") && s.contains("<hr"), s); s = html("---\nNote: this was written in a hurry.\n\nThen a paragraph.\n\nAnother.\n\n---\n\n# Second\n"); ok("nor above a line that has a colon", s.contains("Then a paragraph.</p>") && !s.contains("<dl"), s); s = html("---\n# a remark\ntitle: T\ntags:\n  - a\n\nlast name: x\n---\n\nText.\n"); ok("a real one still is, with remarks and empty lines", s.contains("<dt>tags</dt><dd>a</dd>") && s.contains("Text."), s); s = html("---\ntags:\n- a\n- b\n---\n\nText.\n"); ok("and with a list that is not moved in", s.contains("<dd>a, b</dd>"), s);
        s = html("[![Video](https://i.example/0.jpg)](https://v.example/watch)\n"); ok("a picture that is a link leads where the link does", s.contains("<a href=\"https://v.example/watch\"><span class=\"pic\"") && !s.contains("</a></a>") && !s.contains("href=\"https://i."), s);
        s = html("\\[1\\] Smith, J. *Title*. See \\[2\\] and \\[citation needed\\].\n\n\\[draft\\]\n\nText \\[link\\](not one).\n"); ok("escaped brackets are brackets", !s.contains("class=\"tx") && s.contains("[1] Smith, J. <em>Title</em>. See [2] and [citation needed].") && s.contains("[draft]"), s); s = html("\\[ x \\]\n\n\\[a=b\\]\n\nso \\[\\alpha\\] and \\[x_1\\]\n\n\\[\nz\n\\]\n"); ok("formulas are formulas", s.split("class=\"tx d\"", -1).length == 6, s);
        // 21, 40: ChatGPT
        slow();
        System.out.println("BAD " + bad); System.exit(bad > 0 ? 1 : 0);
    }

    static void slow() throws Exception {
        GptTest.server(); java.nio.file.Path w = Files.createTempDirectory("slow"); final Account a = new Account(w.resolve("chatgpt").toFile(), GptTest.at, GptTest.at + "/v1"); GptTest.in(a, false); final Gpt g = new Gpt(a, w.resolve("talks").toFile());
        w.resolve("talks").toFile().mkdirs(); Files.write(w.resolve("talks/old"), "They: old\n".getBytes()); Files.write(w.resolve("talks/new"), "They: another\n".getBytes()); g.moved("old", "new"); ok("a note with the name of a deleted one keeps its own conversation", new String(Files.readAllBytes(w.resolve("talks/new"))).equals("They: old\n") && !Files.exists(w.resolve("talks/old")), "");
        final BlockingQueue<String> got = new LinkedBlockingQueue<>(); GptTest.wait("models"); new Thread(() -> { try { got.add(g.models()); } catch (IOException e) { got.add(e.getClass().getSimpleName()); } }).start(); GptTest.came.await(5, TimeUnit.SECONDS);
        final List<String> order = Collections.synchronizedList(new ArrayList<>()); final CountDownLatch out = new CountDownLatch(1); new Thread(() -> { try { boolean told = a.leave(() -> { order.add("here " + a.ready() + " " + GptTest.revoked("refresh-" + GptTest.access)); g.stop(); g.forget(); }); order.add("told " + told); } catch (IOException e) { order.add("" + e); } out.countDown(); }).start();
        ok("signing out does not wait for the list of models", out.await(3, TimeUnit.SECONDS) && got.isEmpty() && order.equals(Arrays.asList("here false 0", "told true")), order + " " + got); GptTest.go(); String l = got.poll(5, TimeUnit.SECONDS); ok("and the late list is thrown away", "Gone".equals(l), l); GptTest.in(a, false); ok("whoever is in next has a list again", g.models().contains("GPT-9"), g.models());
    }
}
