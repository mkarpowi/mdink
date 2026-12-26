package io.github.mkarpowi.mdink;

import java.io.*;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.text.Collator;
import java.util.*;
import java.util.concurrent.Executor;

/** Everything Inkwell does, apart from Android itself: the open document, saving, the folder, what is remembered. */
final class Core {
    /** Files as Android gives them out: by an address, not by a path. */
    interface Disk {
        Info info(String id) throws IOException;
        /** At most limit bytes from the start; 0 means all. */
        byte[] read(String id, int limit) throws IOException;
        void write(String id, byte[] b) throws IOException;
        /** Can it still be opened tomorrow? */
        boolean lasting(String id);
        /** Every file in a folder and in the folders inside it; the folders too, with a / at the end of their path. */
        List<Info> walk(String folder) throws IOException;
        /** A new file or folder. In: the address of the folder it goes to, or nothing for the open folder itself. It may get another name than asked for. */
        Info make(String folder, String in, String name, boolean dir) throws IOException;
        Info rename(String id, String name) throws IOException;
        void delete(String id) throws IOException;
    }

    static final class Info {
        final String id, name, path; final long modified, size; final boolean writable;
        Info(String id, String name, String path, long modified, long size, boolean writable) {
            this.id = id; this.name = name; this.path = path; this.modified = modified; this.size = size; this.writable = writable;
        }
    }

    /** Hears what happened, on any thread. */
    interface Out {
        void event(String name, String json);
        /** A document has another address from now on. */
        default void moved(String old, String now) { }
        /** A new document has this address: whatever had it before is not this one. */
        default void made(String id) { }
    }

    static final int LIMIT = 16 << 20;
    private static final String LOST = "unsaved:";
    private final File dir; private final Disk disk; private final Out out; private final Executor io, slow;
    private final Properties kept = new Properties();

    // the open document
    private Doc doc;
    private int turn;  // which one, of all that have been opened: the page says it with every change, so that words never end up in another document
    private Info at;
    private byte[] base = new byte[0];  // what the file held when it was last read or written
    private boolean dirty, restored;
    private long told;  // the version of the file that a warning was given for
    private final Map<String, Integer> keys = new HashMap<>();
    private final Set<String> sent = new HashSet<>();

    // the folder
    private List<Info> notes = new ArrayList<>(), dirs = new ArrayList<>();
    private final Map<String, Info> byPath = new HashMap<>();
    private final Map<String, String> titles = new HashMap<>();
    private int walks;

    Core(File dir, Disk disk, Out out, Executor io, Executor slow) {
        this.dir = dir; this.disk = disk; this.out = out; this.io = io; this.slow = slow;
        for (String d : new String[]{"unsaved", "before", "deleted"}) new File(dir, d).mkdirs();
        older();
        try (Reader r = new InputStreamReader(new FileInputStream(new File(dir, "state")), StandardCharsets.UTF_8)) { kept.load(r); } catch (IOException | IllegalArgumentException e) { /* the first time */ }
    }

    /**
     * Android gives one file several addresses, and a text that is not saved belongs to the file. Up to 0.4.1 it was kept by the address: it moves to its new name here.
     * If there are two for one file, the later one is its text; the other stays where it is and is offered by itself.
     */
    private void older() {
        final File d = new File(dir, "unsaved");
        File[] all = d.listFiles();
        if (all == null) return;
        Arrays.sort(all, new Comparator<File>() { @Override public int compare(File a, File b) { return Long.compare(b.lastModified(), a.lastModified()); } });
        for (File u : all) {
            String h = u.getName();
            if (h.contains(".")) continue;
            String id = who(LOST + h)[1];
            File v = unsaved(id);
            if (u.equals(v) || v.exists() || !h.equals(hash(id))) continue;
            byte[] name = take(new File(u.getPath() + ".name")), was = take(new File(u.getPath() + ".base"));
            try {
                put(new File(v.getPath() + ".name"), name);
                if (was != null) put(new File(v.getPath() + ".base"), was);
                if (u.renameTo(v)) drop(u);
            } catch (IOException e) { /* it is still there under its old name */ }
        }
    }

    // ---- what is remembered

    // a lock of their own: the window asks for these, and must never wait for a long document
    String get(String k) { synchronized (kept) { return kept.getProperty(k, ""); } }

    void set(String k, String v) { synchronized (kept) { if (v == null || v.isEmpty()) kept.remove(k); else kept.setProperty(k, v); } }

    void flush() {
        io.execute(new Runnable() { @Override public void run() {
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            try {
                synchronized (kept) { Writer w = new OutputStreamWriter(b, StandardCharsets.UTF_8); kept.store(w, null); w.flush(); }
                put(new File(dir, "state"), b.toByteArray());
            } catch (IOException e) { /* only comforts are lost */ }
        } });
    }

    private static void put(File f, byte[] b) throws IOException {
        File t = new File(f.getPath() + ".new");
        try (FileOutputStream o = new FileOutputStream(t)) { o.write(b); o.getFD().sync(); }
        if (!t.renameTo(f)) throw new IOException("cannot write " + f.getName());
    }

    private static byte[] take(File f) {
        try (RandomAccessFile r = new RandomAccessFile(f, "r")) { byte[] b = new byte[(int) r.length()]; r.readFully(b); return b; } catch (IOException e) { return null; }
    }

    static String hash(byte[] b) {
        try {
            StringBuilder s = new StringBuilder();
            for (byte x : MessageDigest.getInstance("SHA-1").digest(b)) s.append(String.format("%02x", x & 255));
            return s.toString();
        } catch (java.security.NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }

    private static String hash(String s) { return hash(s.getBytes(StandardCharsets.UTF_8)); }

    /** Recent documents, the latest first: address, name, title. */
    synchronized String recent() {
        List<Json.Raw> l = new ArrayList<>();
        for (String r : get("recent").split("\n")) {
            String[] f = r.split("\t", -1);
            if (f.length == 3) l.add(Json.raw(Json.list(Arrays.asList(f[0], f[1], f[2].isEmpty() ? "" : Markdown.inline(f[2])))));
        }
        String[] lost = new File(dir, "unsaved").list();
        if (lost != null) for (String n : lost) {
            String h = n.replace(".name", "");
            String[] who = n.endsWith(".name") && new File(dir, "unsaved/" + h).exists() ? who(LOST + h) : null;
            if (who != null && (!h.equals(unsaved(who[1]).getName()) || !recently(who[1]))) l.add(0, Json.raw(Json.list(Arrays.asList(LOST + h, who[0], "Not saved yet"))));
        }
        return Json.list(l);
    }

    private boolean recently(String id) {
        for (String r : get("recent").split("\n")) if (one(r.split("\t", 2)[0]).equals(one(id))) return true;
        return false;
    }

    /** The name and the address of the file that an unsaved text belongs to. */
    private String[] who(String id) {
        byte[] b = take(new File(unsaved(id).getPath() + ".name"));
        String[] f = (b == null ? "note.md" : new String(b, StandardCharsets.UTF_8)).split("\n");
        return new String[]{f[0], f.length > 1 ? f[1] : "?"};
    }

    private void remember(Info i, String title) {
        if (!disk.lasting(i.id)) return;
        StringBuilder b = new StringBuilder(i.id + "\t" + flat(i.name) + "\t" + flat(title));
        int n = 1;
        for (String r : get("recent").split("\n")) if (!r.isEmpty() && !r.startsWith(i.id + "\t") && n++ < 30) b.append('\n').append(r);
        set("recent", b.toString());
        set("last", i.id);
    }

    synchronized void forget(String id) {
        StringBuilder b = new StringBuilder();
        for (String r : get("recent").split("\n")) if (!r.isEmpty() && !r.startsWith(id + "\t")) b.append(b.length() > 0 ? "\n" : "").append(r);
        set("recent", b.toString());
        if (get("last").equals(id)) set("last", "");
    }

    private static String flat(String s) { return s.replaceAll("[\\t\\n\\r]", " "); }

    // ---- opening

    void open(String id) { open(id, false); }

    /** Quiet: when the last document is gone at the start, there is no need to complain. */
    void open(final String id, final boolean quiet) {
        io.execute(new Runnable() { @Override public void run() {
            String real = id.startsWith(LOST) ? who(id)[1] : id;
            if (!unsaved(real).equals(unsaved(id))) real = "?";  // the older of two texts: the file itself opens with the later one
            try {
                try { read(real); } catch (IOException | RuntimeException e) {
                    if (gone(e)) { forget(real); flush(); }
                    byte[] mine = take(unsaved(id));
                    if (mine == null) throw e;
                    lost(LOST + unsaved(id).getName(), mine);  // the file cannot be reached, but what was written can
                    if (!id.startsWith(LOST)) out.event("problem", Json.quote("This file cannot be reached: " + why(e) + ". Here is your text that was not saved; save it as a copy"));
                }
            } catch (IOException | RuntimeException e) {
                if (quiet && !has()) out.event("home", "null"); else out.event("problem", Json.quote("This file could not be opened: " + why(e)));
            }
        } });
    }

    private static boolean gone(Exception e) { return e instanceof FileNotFoundException || e instanceof SecurityException; }

    private void read(String id) throws IOException {
        if (id.equals("?")) throw new FileNotFoundException();
        Info i = disk.info(id);
        if (i.size > LIMIT) throw new IOException("it is larger than 16 MB");
        byte[] b = disk.read(id, 0);
        for (int k = 0; k < Math.min(b.length, 4096); k++) if (b[k] == 0) throw new IOException("it is not a text file");
        Info twin = twin(i, b);
        show(twin == null ? i : at(i, twin.path), b, true);
    }

    private void lost(String id, byte[] b) {
        synchronized (this) {
            turn++; doc = new Doc(b); at = new Info(id, who(id)[0], null, 0, 0, false); base = null; dirty = true; restored = false; told = 0;
            keys.clear(); sent.clear();
        }
        out.event("opened", "null");
    }

    static String why(Exception e) {
        String m = e.getMessage();
        return e instanceof SecurityException ? "Android no longer allows it. Open it again from its folder" : e instanceof FileNotFoundException ? "it is no longer there" : m == null ? e.getClass().getSimpleName() : m;
    }

    private static Info at(Info i, String path) { return new Info(i.id, i.name, path, i.modified, i.size, i.writable); }

    /**
     * The open file's place in the open folder, so that its pictures and neighbours are known. The file itself stays the one that was opened:
     * another with the same name and the same words must never be written instead.
     */
    private Info twin(Info i, byte[] b) throws IOException {
        List<Info> all;
        synchronized (this) { if (byPath.isEmpty()) return null; all = new ArrayList<>(notes); }
        String key = document(i.id), whole = "/" + plain(i.id), top = "/" + get("folder.name") + "/";
        for (Info n : all) if (n.id.equals(i.id) || key != null && key.equals(document(n.id))) return n;
        for (Info n : all) if (b != null && n.name.equals(i.name) && n.size == b.length && whole.endsWith(top + n.path) && Arrays.equals(disk.read(n.id, 0), b)) return n;
        return null;
    }

    /** Android gives one file several addresses: alone, or by way of a folder. Whose it is and its own number stay the same. */
    static String document(String id) {
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("content://([^/]+)/(?:tree/[^/]+/)?document/([^/?#]+)").matcher(id);
        return m.matches() ? m.group(1) + "\t" + plain(m.group(2)) : null;
    }

    private static String plain(String s) { try { return URLDecoder.decode(s.replace("+", "%2B"), "UTF-8"); } catch (UnsupportedEncodingException | IllegalArgumentException e) { return s; } }

    private void show(Info i, byte[] b, boolean restore) {
        String title;
        synchronized (this) {
            File u = unsaved(i.id);
            byte[] mine = restore ? take(u) : null, was = restore ? take(new File(u.getPath() + ".base")) : null;
            turn++; doc = new Doc(b); at = i; base = b; dirty = restored = false; told = 0;
            if (mine != null && Arrays.equals(mine, b)) drop(u);  // it has reached the file: it must not come back later
            else if (mine != null) {
                doc = new Doc(mine); dirty = restored = true;
                if (was != null && !new String(was, StandardCharsets.UTF_8).equals(hash(b))) base = null;  // the file changed since: saving will ask
            }
            keys.clear(); sent.clear();
            title = Markdown.title(doc.text());
            remember(i, title);
        }
        out.event("opened", "null");
        flush();
    }

    synchronized boolean has() { return doc != null; }

    synchronized String id() { return at == null ? "" : at.id; }

    synchronized void close() { turn++; doc = null; at = null; dirty = false; keys.clear(); sent.clear(); set("last", ""); }

    // ---- the page

    synchronized String page() { return page(false); }

    /** All that is on the page now; the HTML only of what the page has not had before, unless it starts afresh. */
    synchronized String page(boolean fresh1) {
        if (doc == null) return "null";
        if (fresh1) { keys.clear(); sent.clear(); }
        final String here = at.path == null ? null : at.path.contains("/") ? at.path.substring(0, at.path.lastIndexOf('/') + 1) : "";
        Markdown.Page p = Markdown.page(doc.text(), new Markdown.Links() { @Override public String picture(String src) {
            String x = here == null ? null : resolve(here, src);
            return x == null || !byPath.containsKey(x) ? null : "/doc/" + encode(x);
        } });
        List<Json.Raw> blocks = new ArrayList<>(), heads = new ArrayList<>();
        StringBuilder fresh = new StringBuilder("{");
        Map<Integer, Integer> twice = new HashMap<>();
        for (Markdown.Block b : p.blocks) {
            String full = b.kind + b.html;  // with the lines of its tasks: when they move, it is a new piece
            Integer k = keys.get(full);
            if (k == null) keys.put(full, k = keys.size());
            Integer n = twice.get(k);
            twice.put(k, n == null ? 1 : n + 1);
            String key = n == null ? "" + k : k + "." + n;
            blocks.add(Json.raw("[" + Json.quote(key) + "," + b.start + "," + b.end + "," + Json.quote(b.kind) + "]"));
            if (sent.add(key)) fresh.append(fresh.length() > 1 ? "," : "").append(Json.quote(key)).append(':').append(Json.quote(b.html));
        }
        for (Markdown.Head h : p.heads) heads.add(Json.raw("[" + h.level + "," + h.line + "," + Json.quote(h.id) + "," + Json.quote(h.html) + "]"));
        int k = place();
        return Json.of("turn", turn, "blocks", Json.raw(Json.list(blocks)), "html", Json.raw(fresh.append('}').toString()), "heads", Json.raw(Json.list(heads)), "title", p.title, "name", at.name, "path", at.path == null ? "" : at.path,
                "words", doc.words(), "lines", doc.size(), "dirty", dirty, "undo", doc.can(true), "redo", doc.can(false), "math", p.math, "code", p.code, "can", at.writable && !doc.foreign, "foreign", doc.foreign, "restored", restored,
                "prev", near(k < 0 ? -1 : k - 1), "next", near(k < 0 ? -1 : k + 1), "at", number(get("at." + hash(at.id))), "id", at.id);
    }

    private static int number(String s) { try { return Integer.parseInt(s); } catch (NumberFormatException e) { return 0; } }

    private int place() { for (int i = 0; i < notes.size(); i++) if (notes.get(i).id.equals(at.id) || notes.get(i).path.equals(at.path)) return i; return -1; }

    /** Only what the folder adds to the open document. */
    synchronized String around() {
        if (doc == null) return "null";
        int k = place();
        return Json.of("turn", turn, "dirty", dirty, "path", at.path == null ? "" : at.path, "prev", near(k < 0 ? -1 : k - 1), "next", near(k < 0 ? -1 : k + 1));
    }

    private Json.Raw near(int i) {
        if (i < 0 || i >= notes.size()) return Json.raw("null");
        Info n = notes.get(i);
        return Json.raw(Json.list(Arrays.asList(n.id, label(n))));
    }

    private String label(Info n) {
        String t = titles.get(n.id + "\t" + n.modified);
        return t == null || t.isEmpty() ? Markdown.escape(n.name.replaceFirst("(?i)\\.(md|markdown|mdown|mkd)$", "")) : Markdown.inline(t);
    }

    synchronized void seen(int line) { if (at != null) set("at." + hash(at.id), line > 0 ? "" + line : ""); }

    synchronized String source(int a, int z) { return doc == null ? "" : doc.source(a, z < 0 ? doc.size() - 1 : z); }

    synchronized String edit(int a, int z, String old, String text) {
        if (doc == null || doc.foreign) return no("This file can only be read");
        if (z < 0) z = doc.size() - 1;
        if (!doc.replace(a, z, old, text)) return no("This piece has changed meanwhile. Your words are still here: copy them before you leave it");
        changed();
        return page();
    }

    synchronized String insert(int after, String text) {
        if (doc == null || doc.foreign) return no("This file can only be read");
        int line = doc.insert(after, text);
        changed();
        return page().replaceFirst("^\\{", "{\"line\":" + line + ",");
    }

    synchronized String tick(int line) {
        if (doc == null || doc.foreign || !doc.tick(line)) return no("This task has just moved; try again");
        changed();
        return page();
    }

    synchronized String step(boolean back) {
        int line = doc == null ? -1 : doc.step(back);
        if (line < 0) return no(back ? "Nothing to undo" : "Nothing to redo");
        changed();
        return page().replaceFirst("^\\{", "{\"line\":" + line + ",");
    }

    // the same for the page, which may still show the document before this one
    synchronized String edit(int n, int a, int z, String old, String text) { return n == turn ? edit(a, z, old, text) : no(OTHER); }
    synchronized String insert(int n, int after, String text) { return n == turn ? insert(after, text) : no(OTHER); }
    synchronized String tick(int n, int line) { return n == turn ? tick(line) : no(OTHER); }
    synchronized String step(int n, boolean back) { return n == turn ? step(back) : no(OTHER); }
    private static final String OTHER = "Another document is just being opened";

    private static String no(String why) { return Json.of("no", why); }

    // ---- for talking about the text

    /** Whole pieces of the document, or all of it, as they stood at one moment. */
    static final class Passage {
        int a, z; boolean whole; String id, text, title, all, before, after; List<Markdown.Block> blocks = new ArrayList<>();
    }

    /** The pieces that lines a to z touch; everything if a is below 0. Null if there is nothing that could be changed. */
    synchronized Passage passage(int a, int z) {
        if (doc == null || doc.foreign) return null;
        Passage p = new Passage();
        p.all = doc.source(0, doc.size() - 1); p.id = at.id; p.whole = a < 0;
        List<Markdown.Block> all = Markdown.page(p.all, Markdown.Links.NONE).blocks;
        p.a = a < 0 ? 0 : Math.min(a, doc.size() - 1); p.z = a < 0 ? doc.size() - 1 : Math.max(p.a, Math.min(z, doc.size() - 1));
        for (Markdown.Block b : all) if (b.start <= p.z && b.end >= p.a) { p.a = Math.min(p.a, b.start); p.z = Math.max(p.z, b.end); }
        for (Markdown.Block b : all) if (b.start <= p.z && b.end >= p.a) p.blocks.add(b);
        p.text = doc.source(p.a, p.z);
        p.title = Markdown.title(p.all); if (p.title.isEmpty()) p.title = at.name;
        p.before = p.a == 0 ? "" : doc.source(Math.max(0, p.a - 60), p.a - 1); if (p.before.length() > 1500) p.before = p.before.substring(p.before.length() - 1500);
        p.after = p.z == doc.size() - 1 ? "" : doc.source(p.z + 1, Math.min(doc.size() - 1, p.z + 40)); if (p.after.length() > 1000) p.after = p.after.substring(0, 1000);
        return p;
    }

    /** The same passage in the document of now, where it stood or in the one other place that reads like it; or null. */
    synchronized Passage find(Passage p) {
        if (doc == null || !at.id.equals(p.id)) return null;
        int n = p.z - p.a, a = -1;
        if (p.whole) a = n == doc.size() - 1 && doc.source(0, n).equals(p.text) ? 0 : -1;
        else if (doc.source(p.a, p.z).equals(p.text) && p.z < doc.size()) a = p.a;
        else for (int i = 0; i + n < doc.size(); i++) if (doc.source(i, i).equals(p.blocks.isEmpty() ? null : first(p.text)) && doc.source(i, i + n).equals(p.text)) { if (a >= 0) return null; a = i; }
        if (a < 0) return null;
        Passage q = passage(p.whole ? -1 : a, a + n);
        return q != null && q.a == a && q.z == a + n ? q : null;
    }

    private static String first(String s) { int i = s.indexOf('\n'); return i < 0 ? s : s.substring(0, i); }

    /** Puts what has been agreed in the passage's place, as one step that can be undone. */
    synchronized String keep(Passage p, String text) {
        Passage q = find(p);
        if (q == null || !doc.put(q.a, q.z, q.text, text)) return no("This passage was changed by something else meanwhile, so the new text does not fit any more");
        changed();
        return page();
    }

    // ---- saving

    /** Where the text of a document waits that is not saved yet: one place, whichever of its addresses it was opened with. */
    private File unsaved(String id) { return new File(dir, "unsaved/" + (id.startsWith(LOST) ? id.substring(LOST.length()).replaceAll("[^0-9a-f]", "") : hash(one(id)))); }

    /** The same for every address of one file. */
    private static String one(String id) { String d = document(id); return d == null ? id : d; }

    /** After every change: a copy inside the app, so that nothing is lost when Android closes it. */
    private void changed() {
        final Doc d = doc;
        final byte[] b = doc.bytes(), was = base;
        final Info i = at;
        final int n = ++edits;
        restored = false;
        dirty = was == null || !Arrays.equals(b, was);
        io.execute(new Runnable() { @Override public void run() {
            byte[] from; Info to;
            synchronized (Core.this) {
                boolean here = doc == d;  // or another document has been opened meanwhile; this one's words are kept all the same
                if (here && n != edits) return;  // a newer copy follows
                from = here ? base : was; to = here ? at : i;
            }
            File u = unsaved(to.id);
            try {
                if (from != null && Arrays.equals(b, from)) { drop(u); return; }
                put(new File(u.getPath() + ".base"), (from == null ? "?" : hash(from)).getBytes(StandardCharsets.UTF_8));
                if (!to.id.startsWith(LOST)) put(new File(u.getPath() + ".name"), (flat(to.name) + "\n" + to.id).getBytes(StandardCharsets.UTF_8));
                put(u, b);
            } catch (IOException e) { out.event("problem", Json.quote("No safety copy could be kept: " + why(e))); }
        } });
    }

    private static void drop(File u) { u.delete(); new File(u.getPath() + ".base").delete(); new File(u.getPath() + ".name").delete(); }

    /** Writes the file. If something else changed it meanwhile, it asks first, unless sure. */
    void save(final boolean sure) {
        io.execute(new Runnable() { @Override public void run() {
            byte[] mine, was; Info i;
            boolean began = false;
            synchronized (Core.this) { i = doc == null || dirty ? null : at; }
            if (i != null) try { disk.read(i.id, 1); } catch (IOException | RuntimeException e) {
                if (gone(e)) synchronized (Core.this) { if (doc != null && at.id.equals(i.id) && !dirty) { base = null; changed(); } }  // something has deleted it: what is on the page is all there is
            }
            synchronized (Core.this) {
                if (doc == null || !dirty) { out.event("saved", "null"); return; }
                if (!at.writable) { out.event("copy", Json.quote(at.name)); return; }
                mine = doc.bytes(); was = base; i = at;
            }
            try {
                byte[] now = disk.read(i.id, 0);
                if (!Arrays.equals(now, mine)) {
                    if (!sure && (was == null || !Arrays.equals(now, was))) { out.event("conflict", "null"); return; }
                    put(new File(dir, "before/" + hash(i.id)), now);
                    began = true;
                    disk.write(i.id, mine);
                    if (!Arrays.equals(disk.read(i.id, 0), mine)) throw new IOException("the file does not read back as it was written");
                }
                wrote(i, mine);
            } catch (IOException | RuntimeException e) {
                if (began) try {  // what a broken write left behind is ours, not somebody's change
                    byte[] left = disk.read(i.id, 0);
                    File u = unsaved(i.id);
                    synchronized (Core.this) { if (at != null && at.id.equals(i.id)) base = left; }
                    if (u.exists()) put(new File(u.getPath() + ".base"), hash(left).getBytes(StandardCharsets.UTF_8));
                } catch (IOException | RuntimeException x) { /* it cannot even be read */ }
                if (gone(e)) out.event("copy", Json.quote(i.name)); else out.event("problem", Json.quote("Not saved: " + why(e) + ". Your changes are kept inside Inkwell"));
            }
        } });
    }

    private void wrote(Info i, byte[] mine) throws IOException {
        Info n = disk.info(i.id);
        synchronized (this) {
            if (at == null || !at.id.equals(i.id)) return;
            base = mine; at = new Info(at.id, at.name, at.path, n.modified, n.size, at.writable);
            dirty = !Arrays.equals(doc.bytes(), mine); restored = false; renew();
            if (!dirty) drop(unsaved(i.id));
        }
        out.event("saved", "null");
    }

    /** The list says at once when the open document was changed, and what it is called now. */
    private void renew() {
        Info o = at.path == null ? null : byPath.get(at.path);
        int k = o == null || !one(o.id).equals(one(at.id)) ? -1 : notes.indexOf(o);
        if (k < 0) return;
        Info n = new Info(o.id, o.name, o.path, at.modified, at.size, o.writable);
        notes = new ArrayList<>(notes); notes.set(k, n); byPath.put(n.path, n);
        titles.remove(o.id + "\t" + o.modified); titles.put(n.id + "\t" + n.modified, flat(Markdown.title(doc.text())));
    }

    /** A document goes on as another file, which Android has just made. From: the document it was asked for, open or not. */
    void saveAs(final String id, final String from) {
        io.execute(new Runnable() { @Override public void run() {
            try {
                Doc d = null; byte[] mine = null;
                synchronized (Core.this) { if (doc != null && at.id.equals(from)) { d = doc; mine = doc.bytes(); } }
                if (mine == null) mine = take(unsaved(from));  // Android has closed the app in between
                if (mine == null) mine = disk.read(from, 0);
                disk.write(id, mine);
                if (!Arrays.equals(disk.read(id, 0), mine)) throw new IOException("the file does not read back as it was written");
                Info n = disk.info(id);
                drop(unsaved(from));
                boolean on;
                synchronized (Core.this) {
                    on = d != null && doc == d;
                    if (on) {  // what was typed meanwhile, and what can be undone, go along
                        String place = get("at." + hash(from));
                        at = n; base = mine; restored = false; told = 0; keys.clear(); sent.clear();
                        set("at." + hash(id), place);
                        remember(n, Markdown.title(doc.text()));
                        changed();
                    }
                }
                if (on) { out.event("opened", "null"); flush(); } else show(n, mine, false);
                adopt();
            } catch (IOException | RuntimeException e) { out.event("problem", Json.quote("Not saved: " + why(e))); }
        } });
    }

    /** A new, empty file, which Android has just made. */
    void fresh(final String id) {
        io.execute(new Runnable() { @Override public void run() {
            try { Info n = disk.info(id); out.made(id); show(n, disk.read(id, 0), false); } catch (IOException | RuntimeException e) { out.event("problem", Json.quote("The new file could not be opened: " + why(e))); }
        } });
    }

    /** Leaves the changes and shows the file as it is. */
    void reload() {
        io.execute(new Runnable() { @Override public void run() {
            Info i;
            synchronized (Core.this) { if (at == null) return; i = at; }
            try {
                byte[] now = disk.read(i.id, 0);
                Info n = disk.info(i.id);
                synchronized (Core.this) { byte[] mine = doc.bytes(); if (dirty) put(new File(dir, "before/" + hash(i.id) + ".mine"), mine); }
                drop(unsaved(i.id));
                show(new Info(i.id, i.name, i.path, n.modified, n.size, i.writable), now, false);
            } catch (IOException | RuntimeException e) { out.event("problem", Json.quote("This file could not be read: " + why(e))); }
        } });
    }

    /** Has another program changed the file? Then the page follows, or, with unsaved changes here, it says so once. */
    void check() {
        if (System.nanoTime() < rest || !checking.compareAndSet(false, true)) return;  // one at a time, and a slow file is asked less often
        io.execute(new Runnable() { @Override public void run() {
            long t = System.nanoTime();
            try { look(); } finally { rest = System.nanoTime() + 10 * (System.nanoTime() - t); checking.set(false); }
        } });
    }

    private final java.util.concurrent.atomic.AtomicBoolean checking = new java.util.concurrent.atomic.AtomicBoolean();
    volatile long rest = Long.MIN_VALUE;
    private int edits;

    private void look() {
        Info i;
        synchronized (Core.this) { if (at == null) return; i = at; }
        try {
            Info n = disk.info(i.id);
            if (n.modified == i.modified && n.size == i.size && (n.modified != 0 || n.size > 1 << 20)) return;  // no time given: compare
            byte[] now = disk.read(i.id, 0);
            synchronized (Core.this) {
                if (at == null || !at.id.equals(i.id)) return;
                if (base != null && Arrays.equals(now, base)) { at = new Info(i.id, i.name, i.path, n.modified, n.size, i.writable); return; }
                if (dirty) { if (told != n.modified) { told = n.modified; out.event("conflict", "null"); } return; }
                doc = new Doc(now); base = now; at = new Info(i.id, i.name, i.path, n.modified, n.size, i.writable); renew();
            }
            out.event("followed", "null");
        } catch (IOException | RuntimeException e) { /* gone for a moment, or for good: the text stays on the page */ }
    }

    // ---- the folder

    void folder(final String id, final String name) {
        final int walk;
        final boolean first;
        synchronized (this) {
            walk = ++walks;
            first = byPath.isEmpty() || !get("folder").equals(id);
            if (!get("folder").equals(id)) { notes = new ArrayList<>(); dirs = new ArrayList<>(); byPath.clear(); if (at != null) at = at(at, null); }
            set("folder", id); set("folder.name", name);
        }
        slow.execute(new Runnable() { @Override public void run() {
            try {
                load();
                boolean same;
                List<Info> all = disk.walk(id), md = new ArrayList<>(), in = new ArrayList<>();
                for (Info i : all) if (i.path.endsWith("/")) in.add(i); else if (i.name.matches(NOTE)) md.add(i);
                Comparator<Info> by = order(); Collections.sort(md, by); Collections.sort(in, by);
                synchronized (Core.this) {
                    if (walk != walks) return;
                    same = same(notes, md) && all.size() == byPath.size();
                    notes = md; dirs = in; byPath.clear();
                    for (Info i : all) byPath.put(i.path, i);
                }
                if (!same || first || md.isEmpty()) { adopt(); out.event("files", "null"); }
                int n = 0;
                for (Info i : md) {
                    String k = i.id + "\t" + i.modified;
                    synchronized (Core.this) { if (walk != walks) return; if (titles.containsKey(k)) continue; }
                    String t = "";
                    try { t = flat(Markdown.title(new Doc(whole(disk.read(i.id, 8192))).text())); } catch (IOException | RuntimeException e) { /* its name will do */ }
                    synchronized (Core.this) { titles.put(k, t); }
                    if (++n % 60 == 0) out.event("files", "null");
                }
                if (n > 0) { out.event("files", "null"); try { store(md); } catch (IOException e) { /* they are read again next time */ } }
            } catch (IOException | RuntimeException e) {
                synchronized (Core.this) { if (walk != walks) return; if (e instanceof SecurityException) set("folder", ""); }  // anything else may pass
                out.event("problem", Json.quote("The folder could not be read: " + why(e)));
            }
        } });
    }

    private static boolean same(List<Info> a, List<Info> b) {
        if (a.size() != b.size()) return false;
        for (int i = 0; i < a.size(); i++) if (!a.get(i).id.equals(b.get(i).id) || a.get(i).modified != b.get(i).modified) return false;
        return true;
    }

    /** The open document may turn out to be one of the folder's. */
    private void adopt() {
        io.execute(new Runnable() { @Override public void run() {
            Info i; byte[] b;
            synchronized (Core.this) { if (at == null || at.path != null) return; i = at; b = base; }
            try {
                Info t = twin(i, b);
                if (t == null) return;
                synchronized (Core.this) { if (at == null || !at.id.equals(i.id)) return; at = at(at, t.path); }
                out.event("files", "null");
            } catch (IOException | RuntimeException e) { /* it stays as it is */ }
        } });
    }

    /** The start of a file may end inside a letter: that letter is left out. */
    static byte[] whole(byte[] b) {
        int i = b.length - 1;
        while (i > 0 && i > b.length - 4 && (b[i] & 0xC0) == 0x80) i--;
        int c = i < 0 ? 0 : b[i] & 255, need = c >= 0xF0 ? 4 : c >= 0xE0 ? 3 : c >= 0xC0 ? 2 : 1;
        return need > b.length - i && need > 1 ? Arrays.copyOf(b, i) : b;
    }

    private void load() {
        byte[] b = take(new File(dir, "titles"));
        if (b == null) return;
        synchronized (this) {
            if (!titles.isEmpty()) return;
            for (String l : new String(b, StandardCharsets.UTF_8).split("\n")) { int k = l.lastIndexOf('\t'); if (k > 0) titles.put(l.substring(0, k), l.substring(k + 1)); }
        }
    }

    private void store(List<Info> md) throws IOException {
        StringBuilder b = new StringBuilder();
        synchronized (this) { for (Info i : md) { String k = i.id + "\t" + i.modified, t = titles.get(k); if (t != null) b.append(k).append('\t').append(t).append('\n'); } }
        put(new File(dir, "titles"), b.toString().getBytes(StandardCharsets.UTF_8));
    }

    /** The folder's name, the paths of the folders in it, and for every note its address, path, title and when it was changed. */
    synchronized String files() {
        List<Json.Raw> l = new ArrayList<>();
        List<String> d = new ArrayList<>();
        for (Info i : notes) l.add(Json.raw(Json.list(Arrays.asList(i.id, i.path, label(i), i.modified))));
        Set<String> full = new HashSet<>(), noted = new HashSet<>();
        for (String p : byPath.keySet()) if (!p.endsWith("/")) for (String u = up(p); !u.isEmpty() && full.add(u); ) u = up(u);
        for (Info i : notes) for (String u = up(i.path); !u.isEmpty() && noted.add(u); ) u = up(u);
        for (Info i : dirs) if (noted.contains(i.path) || !full.contains(i.path)) d.add(i.path);  // one with only pictures in it is of no use here
        return Json.of("name", get("folder.name"), "files", Json.raw(Json.list(l)), "dirs", Json.raw(Json.list(d)));
    }

    // ---- making, renaming and deleting, one after the other with saving

    private static final String NOTE = "(?i).*\\.(md|markdown|mdown|mkd)";

    /** What a file can be called everywhere. */
    static String clean(String s) {
        s = s.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]+", " ").replaceAll("\\s+", " ").trim().replaceAll("^\\.+|[. ]+$", "").trim();
        return s.length() > 120 ? s.substring(0, 120).trim() : s;
    }

    private static String up(String path) { return path.substring(0, path.lastIndexOf('/', path.length() - 2) + 1); }

    private boolean taken(String path, String but) {
        for (String p : byPath.keySet()) if ((p.endsWith("/") ? p.substring(0, p.length() - 1) : p).equalsIgnoreCase(path) && !p.equals(but)) return true;
        return false;
    }

    private Info known(String id) { for (Info i : notes) if (i.id.equals(id)) return i; return null; }

    private void put(Info i) {
        List<Info> l = new ArrayList<>(i.path.endsWith("/") ? dirs : notes);
        l.add(i); Collections.sort(l, order());
        if (i.path.endsWith("/")) dirs = l; else notes = l;
        byPath.put(i.path, i);
    }

    private void take(Info i) { notes = new ArrayList<>(notes); notes.remove(i); byPath.remove(i.path); }

    /** The list is right at once; then the folder is read again, in case something else happened in it. */
    private void again() { out.event("files", "null"); String f = get("folder"); if (!f.isEmpty()) folder(f, get("folder.name")); }

    /** A new note, or a new folder, in the folder with this path; nothing means the open folder itself. */
    void make(final String in, final String wish, final boolean dir) {
        io.execute(new Runnable() { @Override public void run() {
            try {
                String tree, name = clean(wish), to = "";
                synchronized (Core.this) {
                    tree = get("folder");
                    if (!in.isEmpty()) { Info d = byPath.get(in); if (d == null) throw new FileNotFoundException(); to = d.id; }
                    if (!dir) name = name.replaceFirst("(?i)\\.(md|markdown|mdown|mkd)$", "");
                    if (name.isEmpty()) { String n = dir ? "New folder" : "Untitled"; name = n; for (int k = 2; taken(in + name + (dir ? "" : ".md"), ""); k++) name = n + " " + k; }
                    if (!dir) name += ".md";
                    if (taken(in + name, "")) { out.event("problem", Json.quote("“" + name + "” is there already")); return; }
                }
                Info n = disk.make(tree, to, name, dir);
                n = at(n, in + n.name + (dir ? "/" : ""));
                synchronized (Core.this) { if (!get("folder").equals(tree)) return; put(n); }
                if (!dir) { out.made(n.id); show(n, disk.read(n.id, 0), false); }
                out.event("made", Json.quote(n.path));
                again();
            } catch (IOException | RuntimeException e) { out.event("problem", Json.quote("It could not be made here: " + why(e))); }
        } });
    }

    /** Another name for a note, in the same folder. What is remembered about it goes along. */
    void rename(final String id, final String wish) {
        io.execute(new Runnable() { @Override public void run() {
            try {
                Info i;
                String name = clean(wish), path, title;
                synchronized (Core.this) {
                    i = known(id);
                    if (i == null) throw new FileNotFoundException();
                    if (name.isEmpty()) return;
                    if (!name.matches(NOTE)) name += i.name.substring(i.name.lastIndexOf('.'));
                    path = up(i.path);
                    if (name.equals(i.name)) return;
                    if (taken(path + name, i.path)) { out.event("problem", Json.quote("“" + name + "” is there already")); return; }
                    title = titles.get(i.id + "\t" + i.modified);
                }
                Info n = disk.rename(id, name);
                n = at(n, path + n.name);
                List<String> old = new ArrayList<>(Collections.singletonList(id));
                synchronized (Core.this) {
                    take(i); put(n);
                    if (title != null) titles.put(n.id + "\t" + n.modified, title);
                    if (at != null && one(at.id).equals(one(id))) { if (!at.id.equals(id)) old.add(at.id); at = n; } else if (at != null && i.path.equals(at.path)) at = at(at, null);  // it may have been opened alone, by another address
                    for (String o : old) if (!o.equals(n.id)) carry(o, n);
                }
                for (String o : old) if (!o.equals(n.id)) out.moved(o, n.id);
                out.event("renamed", Json.quote(n.name));
                again(); flush();
            } catch (IOException | RuntimeException e) { out.event("problem", Json.quote("It could not be renamed: " + why(e))); }
        } });
    }

    /** The place where one was reading, the recent files, the text that is not saved yet and the version before. */
    private void carry(String old, Info n) throws IOException {
        String place = get("at." + hash(old));
        if (!place.isEmpty()) { set("at." + hash(n.id), place); set("at." + hash(old), ""); }
        StringBuilder b = new StringBuilder();
        for (String r : get("recent").split("\n")) {
            String[] f = r.split("\t", -1);
            if (f.length == 3) b.append(b.length() > 0 ? "\n" : "").append(f[0].equals(old) ? n.id + "\t" + flat(n.name) + "\t" + f[2] : r);
        }
        set("recent", b.toString());
        if (get("last").equals(old)) set("last", n.id);
        File u = unsaved(old), v = unsaved(n.id);
        if (u.exists() && !u.equals(v)) {
            put(new File(v.getPath() + ".name"), (flat(n.name) + "\n" + n.id).getBytes(StandardCharsets.UTF_8));
            new File(u.getPath() + ".base").renameTo(new File(v.getPath() + ".base"));
            if (!u.renameTo(v)) throw new IOException("the unsaved text could not be moved");
            drop(u);
        }
        for (String s : new String[]{"", ".mine"}) new File(dir, "before/" + hash(old) + s).renameTo(new File(dir, "before/" + hash(n.id) + s));
    }

    /** Deletes a note, but only once a copy is inside the app, from where it can be brought back. */
    void remove(final String id) {
        io.execute(new Runnable() { @Override public void run() {
            try {
                Info i;
                byte[] b, mine = null;
                boolean open;
                String from;
                synchronized (Core.this) {
                    i = known(id);
                    if (i == null) throw new FileNotFoundException();
                    Info d = byPath.get(up(i.path));
                    from = i.path.replace('\n', ' ') + "\n" + get("folder") + "\n" + (d == null ? "" : d.id);
                    open = at != null && one(at.id).equals(one(id));
                    if (open && dirty) mine = doc.bytes();
                }
                if (mine == null) mine = take(unsaved(id));
                b = mine != null ? mine : disk.read(id, 0);
                String key = "" + System.currentTimeMillis();
                File f = new File(dir, "deleted/" + key);
                put(new File(f.getPath() + ".name"), from.getBytes(StandardCharsets.UTF_8));
                put(f, b);
                disk.delete(id);
                synchronized (Core.this) {
                    take(i); forget(id); drop(unsaved(id));
                    if (open) { forget(at.id); drop(unsaved(at.id)); close(); }
                }
                String[] all = new File(dir, "deleted").list();
                if (all != null) { Arrays.sort(all); for (int k = 0; k < all.length - 40; k++) new File(dir, "deleted/" + all[k]).delete(); }  // the last twenty
                if (open) out.event("home", "null");
                out.event("deleted", Json.list(Arrays.asList(key, i.name)));
                again(); flush();
            } catch (IOException | RuntimeException e) { out.event("problem", Json.quote("It was not deleted: " + why(e))); }
        } });
    }

    /** Brings a deleted note back to where it was, also when another folder is open now; or to the open folder if its own is gone. */
    void restore(final String key) {
        io.execute(new Runnable() { @Override public void run() {
            File f = new File(dir, "deleted/" + key.replaceAll("[^0-9]", ""));
            byte[] b = take(f), p = take(new File(f.getPath() + ".name"));
            if (b == null || p == null) { out.event("problem", Json.quote("It could not be brought back: " + why(new FileNotFoundException()))); return; }
            String[] from = new String(p, StandardCharsets.UTF_8).split("\n");  // its path; since 0.4.2 also the address of the open folder, and of the one it was in
            String in = up(from[0]), name = from[0].substring(in.length()), tree, to;
            Info n = null;
            try {
                boolean here;
                synchronized (Core.this) {
                    tree = get("folder"); here = from.length < 2 || from[1].equals(tree);
                    if (!here || !byPath.containsKey(in)) in = "";
                    to = in.isEmpty() ? "" : byPath.get(in).id;
                }
                if (!here) try { n = disk.make(from[1], from.length < 3 ? "" : from[2], name, false); } catch (IOException | RuntimeException e) { here = true; }
                if (here) n = disk.make(tree, to, name, false);
                disk.write(n.id, b);
                if (!Arrays.equals(disk.read(n.id, 0), b)) throw new IOException("the file does not read back as it was written");
                Info now = disk.info(n.id);
                now = at(now, here ? in + now.name : null);
                if (here) synchronized (Core.this) { put(now); }
                f.delete(); new File(f.getPath() + ".name").delete();
                show(now, b, false);
                if (here) again();
            } catch (IOException | RuntimeException e) {
                if (n != null) try { disk.delete(n.id); } catch (IOException | RuntimeException x) { /* it stays, and is empty */ }
                out.event("deleted", Json.list(Arrays.asList(key, name, why(e))));  // the copy is still here, and can be asked for again
            }
        } });
    }

    // ---- words in the notes

    private volatile int looking;
    private final LinkedHashMap<String, String> texts = new LinkedHashMap<>(64, .75f, true);  // read lately, so that the next letter finds at once
    private long held;

    /** Notes whose text has these words, as they are found: address, path, title, the place, and what to look for there. An empty search only ends the one before. */
    void search(final String words, final int n) {
        looking = n;
        final String[] w = words.trim().toLowerCase(Locale.ROOT).split("\\s+");
        if (w[0].isEmpty()) return;
        slow.execute(new Runnable() { @Override public void run() {
            List<Info> all;
            synchronized (Core.this) { all = notes; }
            List<Json.Raw> l = new ArrayList<>();
            long t = System.nanoTime();
            int found = 0;
            for (Info i : all) {
                if (looking != n) return;
                String s;
                try { s = words(i); } catch (IOException | RuntimeException e) { continue; }
                String[] c = cut(s, w);
                if (c != null) {
                    String title;
                    synchronized (Core.this) { title = label(i); }
                    l.add(Json.raw(Json.list(Arrays.asList(i.id, i.path, title, c[0], c[1]))));
                    if (++found == 100) break;
                }
                if (!l.isEmpty() && System.nanoTime() - t > 150000000L) { out.event("found", Json.of("n", n, "l", Json.raw(Json.list(l)), "done", false)); l.clear(); t = System.nanoTime(); }
            }
            if (looking == n) out.event("found", Json.of("n", n, "l", Json.raw(Json.list(l)), "done", true));
        } });
    }

    private String words(Info i) throws IOException {
        String k = i.id + "\t" + i.modified, s = texts.get(k);  // only the slow thread is here
        if (s != null && i.modified != 0) return s;
        if (i.size > 1 << 20) return "";
        s = new Doc(disk.read(i.id, 0)).text();
        String was = texts.put(k, s);
        held += s.length() - (was == null ? 0 : was.length());
        for (Iterator<String> x = texts.values().iterator(); held > 6 << 20 && x.hasNext(); ) { held -= x.next().length(); x.remove(); }
        return s;
    }

    /** The place in a text where the words stand, together if they do somewhere; and the words to look for. Null if one of them is missing. */
    static String[] cut(String s, String[] w) {
        String low = s.toLowerCase(Locale.ROOT), what = String.join(" ", w);
        if (low.length() != s.length()) { low = s; }  // a few letters grow when they are made small
        int a = low.indexOf(what);
        if (a < 0) {
            what = w[0];
            for (String x : w) { if (low.indexOf(x) < 0) return null; if (x.length() > what.length()) what = x; }
            a = low.indexOf(what);
        }
        int z = a + what.length(), from = Math.max(0, a - 36), to = Math.min(s.length(), z + 90);
        while (from > 0 && from < a && !Character.isWhitespace(s.charAt(from - 1))) from++;
        while (to < s.length() && to > z && !Character.isWhitespace(s.charAt(to))) to--;
        return new String[]{(from > 0 ? "… " : "") + Markdown.escape(plainly(s.substring(from, a))) + "<mark>" + Markdown.escape(s.substring(a, z)) + "</mark>" + Markdown.escape(plainly(s.substring(z, to))) + (to < s.length() ? " …" : ""), s.substring(a, z)};
    }

    private static String plainly(String s) { return s.replaceAll("[*_`#>|]+", "").replaceAll("\\s+", " "); }

    /** Where a link leads: a note in the folder is opened, and the answer is true. */
    boolean follow(String href) {
        Info n;
        synchronized (this) {
            if (at == null || at.path == null) return false;
            String x = resolve(at.path.contains("/") ? at.path.substring(0, at.path.lastIndexOf('/') + 1) : "", href);
            n = x == null ? null : byPath.get(x);
            if (n == null && x != null) n = byPath.get(x + ".md");
            if (n == null || !notes.contains(n)) return false;
        }
        open(n.id);
        return true;
    }

    /** The address of a picture that the page asks for. */
    synchronized String picture(String path) { Info i = byPath.get(path); return i == null ? null : i.id; }

    static String resolve(String here, String link) {
        String s = link.replaceAll("[?#].*$", "");
        if (s.isEmpty()) return null;
        try { s = URLDecoder.decode(s.replace("+", "%2B"), "UTF-8"); } catch (UnsupportedEncodingException | IllegalArgumentException e) { /* as it is */ }
        ArrayDeque<String> up = new ArrayDeque<>();
        for (String p : (s.startsWith("/") ? s : here + s).split("/")) {
            if (p.isEmpty() || p.equals(".")) continue;
            if (!p.equals("..")) up.addLast(p); else if (up.pollLast() == null) return null;
        }
        StringBuilder b = new StringBuilder();
        for (String p : up) b.append(b.length() > 0 ? "/" : "").append(p);
        return b.toString();
    }

    private static String encode(String path) {
        try { return URLEncoder.encode(path, "UTF-8").replace("+", "%20").replace("%2F", "/"); } catch (UnsupportedEncodingException e) { throw new IllegalStateException(e); }
    }

    /** Folders before what follows them, C2 before C10, and letters as the language of the device has them. */
    static Comparator<Info> order() {
        final Collator c = letters();  // for one thread at a time
        return new Comparator<Info>() { @Override public int compare(Info x, Info y) {
            String[] a = x.path.split("/"), b = y.path.split("/");
            for (int i = 0; ; i++) {
                boolean la = i == a.length - 1, lb = i == b.length - 1;
                if (la != lb) return la ? -1 : 1;
                int r = natural(a[i], b[i], c);
                if (r != 0) return r;
                if (la) return 0;
            }
        } };
    }

    static Collator letters() { Collator c = Collator.getInstance(); c.setStrength(Collator.SECONDARY); c.setDecomposition(Collator.CANONICAL_DECOMPOSITION); return c; }

    static int natural(String a, String b, Collator c) {
        int i = 0, j = 0;
        while (i < a.length() && j < b.length()) {
            int p = i, q = j;
            if (digit(a.charAt(i)) && digit(b.charAt(j))) {
                while (p < a.length() && a.charAt(p) == '0') p++;
                while (q < b.length() && b.charAt(q) == '0') q++;
                int s = p, t = q;
                while (p < a.length() && digit(a.charAt(p))) p++;
                while (q < b.length() && digit(b.charAt(q))) q++;
                int r = p - s != q - t ? (p - s) - (q - t) : a.substring(s, p).compareTo(b.substring(t, q));
                if (r != 0) return r;
            } else {
                while (p < a.length() && !digit(a.charAt(p))) p++;
                while (q < b.length() && !digit(b.charAt(q))) q++;
                int r = c.compare(a.substring(i, p), b.substring(j, q));
                if (r != 0) return r;
            }
            i = p; j = q;
        }
        int r = (a.length() - i) - (b.length() - j);
        return r != 0 ? r : a.compareTo(b);
    }

    private static boolean digit(char c) { return c >= '0' && c <= '9'; }
}
