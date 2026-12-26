package io.github.mkarpowi.mdink;

import java.io.*;
import java.lang.reflect.Method;
import java.net.URLDecoder;
import java.nio.file.*;
import java.util.*;

/** Stands in for ChatGPT and the user's account there. */
class FakeMind implements Talk.Mind {
    static final String NAMES = "[[\"gpt-9\",\"GPT-9\"],[\"gpt-8\",\"GPT-8 small\"]]";
    Talk.Ear ear; boolean in; String mail = "", with = "", passage = "", rest; int id; final List<String> told = new ArrayList<>(); final Set<String> docs = new LinkedHashSet<>();
    @Override public boolean ready() { return in; }
    @Override public void fresh(String doc) { told.add("fresh " + doc); }
    @Override public void stop() { told.add("stop"); rest = null; }
    void more() { String r = rest; rest = null; if (r != null) { ear.hear(id, r); ear.done(id, "", ""); } }
    @Override public void ask(Talk.Question m, Talk.Ear e) {
        ear = e; id = m.id; docs.add(m.doc); told.add("ask " + m.model + "|" + (m.careful ? "careful" : "") + (m.kept == null ? "" : " kept=" + m.kept) + " " + m.text);
        if (!in) { e.done(id, "Your sign-in has run out. Sign in again", "out"); return; }
        if (!m.all && !with.equals(m.model)) { e.again(id); return; }
        with = m.model; String t = m.text, q = t.substring(t.lastIndexOf('\n') + 1); int a = t.indexOf("<passage>\n"); if (a >= 0) passage = t.substring(a + 10, t.indexOf("\n</passage>"));
        String all = q.startsWith("louder") ? "<mdink-text>\n" + passage.toUpperCase() + "\n</mdink-text>\nMade it loud." : q.startsWith("places") ? "<mdink-old>first</mdink-old><mdink-new>1st</mdink-new>\n<mdink-old>Last one.</mdink-old>\n<mdink-new>Last one.\n\nAdded.</mdink-new>\nTwo places." : q.equals("join") ? "<mdink-old>- two\n\nLast</mdink-old><mdink-new>- two\nLast</mdink-new>\nJoined." : q.equals("fail") || q.equals("limit") ? "" : "You said: " + q;
        if (q.startsWith("louder")) passage = passage.toUpperCase(); if (q.startsWith("places")) passage = passage.replace("first", "1st").replace("Last one.", "Last one.\n\nAdded.");
        if (q.endsWith("slowly")) { ear.hear(id, all.substring(0, all.length() / 2)); rest = all.substring(all.length() / 2); return; }
        for (int i = 0; i < all.length(); i += 9) ear.hear(id, all.substring(i, Math.min(all.length(), i + 9)));
        if (q.equals("limit")) ear.done(id, "You have reached a limit of your ChatGPT plan, or the one set for Inkwell", "limit"); else ear.done(id, q.equals("fail") ? "no credit" : "", "");
    }
}

/** Runs a page test in mutool, with the real page and the real Core: PageTest TEST.js FOLDER-OF-NOTES [width height [start]] */
public class PageTest {
    public static void main(String[] a) throws Exception {
        Path here = Paths.get(System.getProperty("mdink")), w = Files.createTempDirectory("page"), notes = Paths.get(a[1]); File fifo = w.resolve("fifo").toFile();
        new ProcessBuilder("mkfifo", fifo.getPath()).start().waitFor();
        final List<String> ev = new ArrayList<>(), asked = new ArrayList<>(); final CoreTest.Files2 disk = new CoreTest.Files2(notes);
        Core core = new Core(w.resolve("app").toFile(), disk, (n, j) -> ev.add(n + "\t" + j), Runnable::run, Runnable::run);
        final FakeMind mind = new FakeMind(); final Talk talk = new Talk(core, (n, j) -> ev.add(n + "\t" + j), mind);
        String own = " ready pick pickFolder create go look print oops night notices tall ears listen deaf speak quiet voices more tongues copy signIn signOut ", all = "page around recent files source edit insert tick step get set seen open save reload follow talk ask hush keep where now account email models fresh make rename remove restore search" + own;
        ProcessBuilder b = new ProcessBuilder("sh", "-c", "ulimit -v 1500000; exec stdbuf -oL mutool run \"$@\"", "sh", here.resolve("tests/run1.js").toString(), fifo.getPath(), a.length > 2 ? a[2] : "1200", a.length > 3 ? a[3] : "800", here.toString(), a[0], a.length > 4 ? a[4] : "0"); b.redirectErrorStream(true); Process p = b.start(); int bad = 0, good = 0; boolean ended = false, night = false;
        try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream(), "UTF-8"))) {
            for (String l; (l = r.readLine()) != null; ) {
                if (!l.startsWith("@@")) { if (l.startsWith("BAD ")) { ended = true; continue; } if (l.startsWith("ok")) good++; else System.out.println(l); if (l.startsWith("FAIL") || l.contains("rror")) bad++; continue; }
                String[] x = l.substring(2).split("\t", -1); for (int i = 0; i < x.length; i++) x[i] = URLDecoder.decode(x[i], "UTF-8"); String out = "";
                try {
                    switch (x[0]) {
                        case "html": out = new String(Files.readAllBytes(here.resolve("assets/page.html")), "UTF-8"); break;
                        case "names": out = all.trim().replaceAll(" +", " "); break;
                        case "events": synchronized (ev) { out = String.join("\n", ev); ev.clear(); } break;
                        case "file": out = core.id().isEmpty() ? "" : new String(Files.readAllBytes(Paths.get(core.id())), "UTF-8"); break;
                        case "fresh": { StringBuilder s = new StringBuilder(); Core c2 = core; String src = c2.source(0, -1); for (Markdown.Block k : Markdown.page(src, Markdown.Links.NONE).blocks) s.append(s.length() > 0 ? "\u0001" : "").append("<div class=\"" + k.kind + "\">" + k.html + "</div>"); out = s.toString(); break; }
                        case "write": Files.write(Paths.get(x[1].startsWith("/") ? x[1] : notes.resolve(x[1]).toString()), x[2].getBytes("UTF-8")); break;
                        case "check": CoreTest.look(core); break;
                        case "age": Files.setLastModifiedTime(notes.resolve(x[1]), java.nio.file.attribute.FileTime.fromMillis(System.currentTimeMillis() - (long) (Double.parseDouble(x[2]) * 86400000))); break;
                        case "is": out = "" + Files.exists(notes.resolve(x[1])); break;
                        case "stuck": disk.stuck = x[1].equals("1"); break;
                        case "folder": core.folder(notes.toString(), "notes"); break;
                        case "saveAs": core.saveAs(notes.resolve(x[1]).toString(), core.id()); break;
                        case "new": Files.write(notes.resolve(x[1]), new byte[0]); core.fresh(notes.resolve(x[1]).toString()); break;
                        case "readonly": disk.readOnly = x[1].equals("1"); break;
                        case "more": mind.more(); break;
                        case "docs": out = String.join(" ", mind.docs); break;
                        case "told": out = String.join("\n=====\n", mind.told); mind.told.clear(); break;
                        case "in": mind.in = true; mind.mail = x[1]; ev.add("account\t" + Json.of("in", true, "email", x[1])); core.set("talk.models", FakeMind.NAMES); ev.add("models\tnull"); break;  // as Main does
                        case "mark": ev.add("mark\tnull"); break;
                        case "coming": case "yet": ev.add("account\t" + Json.of(x[0], true)); break;
                        case "not": ev.add("account\t" + Json.of("why", x[1])); break;
                        case "out": mind.in = false; if (!x[1].isEmpty()) ev.add("account\t" + Json.of("in", false, "told", x[1].equals("told"))); break;
                        case "night": night = x[1].equals("1"); break;
                        case "path": out = notes.resolve(x[1]).toString(); break;
                        case "asked": out = String.join(";", asked); asked.clear(); break;
                        case "call":
                            if (own.contains(" " + x[1] + " ")) { if (x[1].equals("night")) { out = "" + night; break; } if (x[1].equals("oops")) System.out.println("OOPS error " + x[2]); if (!x[1].equals("look") && !x[1].equals("ready")) asked.add(String.join(" ", Arrays.copyOfRange(x, 1, x.length))); out = "="; break; }
                            if (x[1].equals("talk")) { out = "=" + talk.begin(Integer.parseInt(x[2]), Integer.parseInt(x[3])); break; } if (x[1].equals("ask")) { out = "=" + talk.ask(x[2], x[3], x[4], x[5]); break; } if (x[1].equals("hush")) { out = "=" + talk.hush(); break; }
                            if (x[1].equals("keep")) { out = "=" + talk.keep(); break; } if (x[1].equals("where")) { out = "=" + talk.where(); break; } if (x[1].equals("now")) { out = "=" + talk.text(); break; } if (x[1].equals("models")) { if (mind.in) { core.set("talk.models", FakeMind.NAMES); ev.add("models\tnull"); } out = "="; break; } if (x[1].equals("account")) { out = "" + mind.in; break; } if (x[1].equals("email")) { out = "=" + mind.mail; break; } if (x[1].equals("fresh")) { out = "" + talk.fresh(); break; }
                            Method m = null; for (Method q : Core.class.getDeclaredMethods()) if (q.getName().equals(x[1]) && q.getParameterCount() == x.length - 2) m = q;
                            Object[] v = new Object[x.length - 2]; for (int i = 0; i < v.length; i++) { Class<?> t = m.getParameterTypes()[i]; v[i] = t == int.class ? (Object) Integer.parseInt(x[i + 2]) : t == boolean.class ? (Object) Boolean.parseBoolean(x[i + 2]) : x[i + 2]; if (t == boolean.class && !x[i + 2].matches("true|false")) throw new IllegalArgumentException("not a boolean: " + x[i + 2]); }
                            Object o = m.invoke(core, v); out = o instanceof Boolean ? o.toString() : "=" + (o == null ? "" : o); break;
                    }
                } catch (Exception e) { out = "!!" + (e.getCause() == null ? e : e.getCause()); }
                Files.write(Paths.get(fifo + ".txt"), out.getBytes("UTF-8")); try (FileOutputStream f = new FileOutputStream(fifo)) { f.write('x'); }
            }
        }
        if (!ended) { System.out.println(a[0] + " did not reach its end"); bad++; }
        Map<String, String> names = new HashMap<>();  // they all share one space: the later one silently takes the place of the earlier
        for (String f : new String[]{"tests/dom.js", "assets/page.js", "tests/" + a[0]}) { java.util.regex.Matcher m = java.util.regex.Pattern.compile("(?m)(?:^|[;}])\\s*function (\\w+)\\(").matcher(new String(Files.readAllBytes(here.resolve(f)), "UTF-8")); while (m.find()) { String was = names.put(m.group(1), f); if (was != null && !(f.startsWith("assets") && was.equals(f))) { System.out.println("FAIL " + m.group(1) + "() is in " + was + " and in " + f); bad++; } } }
        if (good == 0) { System.out.println("FAIL nothing was tested"); bad++; }
        System.out.println(good + " ok, BAD " + bad);
        System.exit(bad > 0 ? 1 : 0);
    }
}
