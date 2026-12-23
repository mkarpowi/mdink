package io.github.mkarpowi.mdink;

import java.io.*;
import java.lang.reflect.Method;
import java.net.URLDecoder;
import java.nio.file.*;
import java.util.*;

/** Stands in for mdink-talk and whom it talks to. */
class FakeWire implements Talk.Dial, Talk.Wire {
    Talk.Ear ear; boolean off; String passage = "", rest; int id; final List<String> told = new ArrayList<>(); final Set<String> docs = new LinkedHashSet<>();
    @Override public Talk.Wire open(String code, Talk.Ear e) throws IOException { if (off) throw new IOException("mdink-talk is not running. Start it in Termux"); if (!code.equals("AAAABBBBCCCCDDDD")) throw new Talk.Refused("The code does not fit"); ear = e; return this; }
    @Override public List<String> agents() { return Arrays.asList("claude", "codex"); }
    @Override public boolean dead() { return off; }
    @Override public void close() { }
    private void say(Object... kv) { ear.hear(Json.read(Json.of(kv))); }
    void more() { String r = rest; rest = null; if (r != null) { say("id", id, "reply", r); say("id", id, "done", true, "why", ""); } }
    @Override public void send(String json) {
        Map<String, Object> m = Json.read(json); if (m.get("do").equals("models")) { ear.hear(Json.read(Json.of("models", "[[\"claude\",\"Claude\",[[\"\",\"As set in Claude Code\"],[\"opus\",\"Opus 9\"],[\"haiku\",\"Haiku 9\"]]],[\"codex\",\"Codex\",[[\"\",\"As set in Codex\"],[\"gpt-9\",\"GPT-9\"]]]]"))); return; }
        docs.add(String.valueOf(m.get("doc"))); told.add(m.get("do") + " " + m.get("agent") + ("|" + m.get("model") + "|" + (Boolean.TRUE.equals(m.get("careful")) ? "careful" : "") + (Boolean.TRUE.equals(m.get("fresh")) ? " fresh" : "") + (m.get("kept") == null ? "" : " kept=" + m.get("kept"))) + (m.containsKey("text") ? " " + m.get("text") : "")); if (m.get("do").equals("stop")) rest = null; if (!m.get("do").equals("ask")) return;
        String t = (String) m.get("text"), q = t.substring(t.lastIndexOf('\n') + 1); id = ((Double) m.get("id")).intValue(); int a = t.indexOf("<passage>\n"); if (a >= 0) passage = t.substring(a + 10, t.indexOf("\n</passage>"));
        String all = q.startsWith("louder") ? "<mdink-text>\n" + passage.toUpperCase() + "\n</mdink-text>\nMade it loud." : q.startsWith("places") ? "<mdink-old>first</mdink-old><mdink-new>1st</mdink-new>\n<mdink-old>Last one.</mdink-old>\n<mdink-new>Last one.\n\nAdded.</mdink-new>\nTwo places." : q.equals("fail") ? "" : "You said: " + q;
        if (q.startsWith("louder")) passage = passage.toUpperCase(); if (q.startsWith("places")) passage = passage.replace("first", "1st").replace("Last one.", "Last one.\n\nAdded.");
        if (q.endsWith("slowly")) { say("id", id, "reply", all.substring(0, all.length() / 2)); rest = all.substring(all.length() / 2); return; }
        for (int i = 0; i < all.length(); i += 9) say("id", id, "reply", all.substring(i, Math.min(all.length(), i + 9))); say("id", id, "done", true, "why", q.equals("fail") ? "no credit" : "");
    }
}

/** Runs a page test in mutool, with the real page and the real Core: PageTest TEST.js FOLDER-OF-NOTES [width height [start]] */
public class PageTest {
    public static void main(String[] a) throws Exception {
        Path here = Paths.get(System.getProperty("mdink")), w = Files.createTempDirectory("page"), notes = Paths.get(a[1]); File fifo = w.resolve("fifo").toFile();
        new ProcessBuilder("mkfifo", fifo.getPath()).start().waitFor();
        final List<String> ev = new ArrayList<>(), asked = new ArrayList<>(); final CoreTest.Files2 disk = new CoreTest.Files2(notes);
        Core core = new Core(w.resolve("app").toFile(), disk, (n, j) -> ev.add(n + "\t" + j), Runnable::run, Runnable::run);
        final FakeWire wire = new FakeWire(); final Talk talk = new Talk(core, (n, j) -> ev.add(n + "\t" + j), wire, Runnable::run);
        String own = " ready pick pickFolder create go look print oops night notices tall ears listen deaf speak quiet tongues copy termux ", all = "page around recent files source edit insert tick step get set seen open save reload follow talk ask hush keep where now join models fresh" + own;
        ProcessBuilder b = new ProcessBuilder("sh", "-c", "ulimit -v 1500000; exec stdbuf -oL mutool run \"$@\"", "sh", here.resolve("tests/run1.js").toString(), fifo.getPath(), a.length > 2 ? a[2] : "1200", a.length > 3 ? a[3] : "800", here.toString(), a[0], a.length > 4 ? a[4] : "0"); b.redirectErrorStream(true); Process p = b.start(); int bad = 0; boolean ended = false, night = false;
        try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream(), "UTF-8"))) {
            for (String l; (l = r.readLine()) != null; ) {
                if (!l.startsWith("@@")) { if (l.startsWith("BAD ")) ended = true; if (!l.startsWith("ok")) System.out.println(l); if (l.startsWith("FAIL") || l.contains("rror")) bad++; continue; }
                String[] x = l.substring(2).split("\t", -1); for (int i = 0; i < x.length; i++) x[i] = URLDecoder.decode(x[i], "UTF-8"); String out = "";
                try {
                    switch (x[0]) {
                        case "html": out = new String(Files.readAllBytes(here.resolve("assets/page.html")), "UTF-8"); break;
                        case "names": out = all.trim().replaceAll(" +", " "); break;
                        case "events": synchronized (ev) { out = String.join("\n", ev); ev.clear(); } break;
                        case "file": out = core.id().isEmpty() ? "" : new String(Files.readAllBytes(Paths.get(core.id())), "UTF-8"); break;
                        case "fresh": { StringBuilder s = new StringBuilder(); Core c2 = core; String src = c2.source(0, -1); for (Markdown.Block k : Markdown.page(src, Markdown.Links.NONE).blocks) s.append(s.length() > 0 ? "\u0001" : "").append("<div class=\"" + k.kind + "\">" + k.html + "</div>"); out = s.toString(); break; }
                        case "write": Files.write(Paths.get(x[1].startsWith("/") ? x[1] : notes.resolve(x[1]).toString()), x[2].getBytes("UTF-8")); break;
                        case "check": core.check(); break;
                        case "folder": core.folder(notes.toString(), "notes"); break;
                        case "saveAs": core.saveAs(notes.resolve(x[1]).toString(), core.id()); break;
                        case "new": Files.write(notes.resolve(x[1]), new byte[0]); core.fresh(notes.resolve(x[1]).toString()); break;
                        case "readonly": disk.readOnly = x[1].equals("1"); break;
                        case "more": wire.more(); break;
                        case "docs": out = String.join(" ", wire.docs); break;
                        case "told": out = String.join("\n=====\n", wire.told); wire.told.clear(); break;
                        case "gone": wire.off = x[1].equals("1"); if (wire.off) wire.ear.gone(); break;
                        case "night": night = x[1].equals("1"); break;
                        case "path": out = notes.resolve(x[1]).toString(); break;
                        case "asked": out = String.join(";", asked); asked.clear(); break;
                        case "call":
                            if (own.contains(" " + x[1] + " ")) { if (x[1].equals("night")) { out = "" + night; break; } if (x[1].equals("oops")) System.out.println("OOPS error " + x[2]); if (!x[1].equals("look") && !x[1].equals("ready")) asked.add(String.join(" ", Arrays.copyOfRange(x, 1, x.length))); out = "="; break; }
                            if (x[1].equals("talk")) { out = "=" + talk.begin(Integer.parseInt(x[2]), Integer.parseInt(x[3]), x[4], x[5]); break; } if (x[1].equals("ask")) { out = "=" + talk.ask(x[2], x[3]); break; } if (x[1].equals("hush")) { out = "=" + talk.hush(); break; }
                            if (x[1].equals("keep")) { out = "=" + talk.keep(); break; } if (x[1].equals("where")) { out = "=" + talk.where(); break; } if (x[1].equals("now")) { out = "=" + talk.text(); break; } if (x[1].equals("models")) { talk.models(); out = "="; break; } if (x[1].equals("fresh")) { out = "=" + talk.fresh(); break; } if (x[1].equals("join")) { talk.join(x[2], x[3]); out = "="; break; }
                            Method m = null; for (Method q : Core.class.getDeclaredMethods()) if (q.getName().equals(x[1]) && q.getParameterCount() == x.length - 2) m = q;
                            Object[] v = new Object[x.length - 2]; for (int i = 0; i < v.length; i++) { Class<?> t = m.getParameterTypes()[i]; v[i] = t == int.class ? (Object) Integer.parseInt(x[i + 2]) : t == boolean.class ? (Object) Boolean.parseBoolean(x[i + 2]) : x[i + 2]; if (t == boolean.class && !x[i + 2].matches("true|false")) throw new IllegalArgumentException("not a boolean: " + x[i + 2]); }
                            Object o = m.invoke(core, v); out = o instanceof Boolean ? o.toString() : "=" + (o == null ? "" : o); break;
                    }
                } catch (Exception e) { out = "!!" + (e.getCause() == null ? e : e.getCause()); }
                Files.write(Paths.get(fifo + ".txt"), out.getBytes("UTF-8")); try (FileOutputStream f = new FileOutputStream(fifo)) { f.write('x'); }
            }
        }
        if (!ended) { System.out.println(a[0] + " did not reach its end"); bad++; }
        System.exit(bad > 0 ? 1 : 0);
    }
}
