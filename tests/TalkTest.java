package io.github.mkarpowi.mdink;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;

/** Talking a text through: the comparison, the answers, the document, and the real mdink-talk with stand-ins for claude and codex (TalkTest helper). */
public class TalkTest {
    static int bad;
    static void ok(String what, boolean x, Object got) { if (!x) { bad++; System.out.println("FAIL " + what + "   got: " + got); } else System.out.println("ok   " + what); }

    static int least(String[] a, String[] b) { // the slow and simple way
        int[][] t = new int[a.length + 1][b.length + 1];
        for (int i = a.length; i >= 0; i--) for (int j = b.length; j >= 0; j--) t[i][j] = i == a.length ? b.length - j : j == b.length ? a.length - i : a[i].equals(b[j]) ? t[i + 1][j + 1] : 1 + Math.min(t[i + 1][j], t[i][j + 1]);
        return t[0][0];
    }

    static String some(Random r, int n, String from) { StringBuilder s = new StringBuilder(); for (int i = r.nextInt(n + 1); i > 0; i--) s.append(from.charAt(r.nextInt(from.length()))); return s.toString(); }

    static String undo(String h, String keep, String drop) { return h.replaceAll("(?s)<" + drop + ">.*?</" + drop + ">", "").replaceAll("</?" + keep + ">", "").replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&amp;", "&"); }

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

    static void helper(Path w) throws Exception {
        Path here = Paths.get(System.getProperty("mdink")), bin = Files.createDirectories(w.resolve("bin")), asks = w.resolve("asks");
        String fake = "#!/usr/bin/env python3\nimport sys, json, os, re, time, uuid\nWHO = sys.argv[0].rsplit('/', 1)[1]; rules = ' '.join(sys.argv[1:])\n"
                + "open('" + w + "/args', 'a').write(WHO + ' ' + json.dumps(sys.argv[1:]) + ' attachments off: ' + os.environ.get('CLAUDE_CODE_DISABLE_ATTACHMENTS', '') + '\\n')\ndef out(m): print(json.dumps(m), flush=True)\n"
                + "def part(t): out({'type': 'stream_event', 'event': {'delta': {'type': 'text_delta', 'text': t}}} if WHO == 'claude' else {'method': 'item/agentMessage/delta', 'params': {'delta': t}})\n"
                + "def end(why=None): out({'type': 'result', 'is_error': bool(why), 'result': why} if WHO == 'claude' else {'method': 'turn/completed', 'params': {'turn': {'error': {'message': why} if why else None}}})\n"
                + "A = sys.argv; OLD = '--resume' in A; ME = A[A.index('--resume' if OLD else '--session-id') + 1] if OLD or '--session-id' in A else ''; K = '" + w + "/kept-'\n"
                + "for l in sys.stdin:\n  m = json.loads(l)\n  if m.get('type') == 'control_request': out({'type': 'control_response', 'response': {'response': {'models': [{'value': 'default', 'displayName': 'Default'}, {'value': 'opus', 'displayName': 'Opus 9'}, {'value': 'old', 'displayName': 'Old', 'overflow': True}]}}}); continue\n"
                + "  if m.get('method') == 'model/list': out({'id': m['id'], 'result': {'data': [{'id': 'gpt-9', 'displayName': 'GPT-9', 'hidden': False}]}}); continue\n"
                + "  if m.get('method') == 'thread/resume':\n    ME = m['params']['threadId']; open('" + w + "/threads', 'a').write(json.dumps(m['params']) + '\\n')\n    out({'id': m['id'], 'result': {'thread': {'id': ME}}} if os.path.exists(K + ME) else {'id': m['id'], 'error': {'message': 'no rollout found'}}); continue\n"
                + "  if m.get('method') == 'thread/start': ME = str(uuid.uuid4())\n"
                + "  if WHO == 'claude' and OLD and not os.path.exists(K + ME): out({'type': 'result', 'is_error': True, 'errors': ['No conversation found with session ID: ' + ME]}); sys.exit(1)\n"
                + "  if WHO == 'claude' or m.get('method') == 'turn/start': open(K + ME, 'a').write(l)\n  if WHO == 'codex':\n    if m.get('method') == 'thread/start': open('" + w + "/threads', 'a').write(json.dumps(m['params']) + '\\n')\n    if m.get('method') in ('initialize', 'config/read', 'thread/start'): out({'id': m['id'], 'result': {'thread': {'id': ME}, 'config': {'mcp_servers': {'my.files': {'command': 'x'}}}}}); continue\n    if m.get('method') != 'turn/start': continue\n    out({'id': m['id'], 'result': {}}); t = m['params']['input'][0]['text']\n  else: t = m['message']['content']\n"
                + "  open('" + asks + "', 'a').write(WHO + ': ' + t + '\\n=====\\n'); q = t.strip().split('\\n')[-1]\n"
                + "  if q == 'fail': end('no credit'); continue\n  if q == 'die': sys.exit(1)\n  if q == 'bye': part('Bye.'); end(); sys.exit(0)\n  if q == 'slow': part('Thinking'); time.sleep(60)\n"
                + "  if q == 'wrong' or q == 'hopeless': part('<mdink-old>nowhere</mdink-old><mdink-new>x</mdink-new>'); end(); hop = q == 'hopeless'; continue\n"
                + "  if q.startswith('Send the whole change again'): part('<mdink-old>nowhere</mdink-old><mdink-new>x</mdink-new>' if hop else '<mdink-old>first</mdink-old><mdink-new>1st</mdink-new>\\nNow it fits.'); end(); continue\n"
                + "  if q == 'louder':\n    for x in ('Yes.\\n<mdi', 'nk-old>first</mdink-old><mdin', 'k-new>FIR', 'ST</mdink-new>\\nMade it ', 'loud: ą😀.'): part(x); time.sleep(.1)\n    end(); continue\n"
                + "  part('You said: ' + q); end()\n";
        for (String n : new String[]{"claude", "codex"}) { Files.write(bin.resolve(n), fake.getBytes("UTF-8")); bin.resolve(n).toFile().setExecutable(true); }
        int port = 20000 + new Random().nextInt(20000);
        Files.write(bin.resolve("termux-open-url"), ("#!/bin/sh\necho \"$@\" >> " + w + "/opened\n").getBytes()); bin.resolve("termux-open-url").toFile().setExecutable(true);
        String said = sh(w, port, here + "/mdink-talk"); ok("mdink-talk starts and shows its code", said.contains("claude and codex") && said.matches("(?s).*[A-Z2-9]{4}(-[A-Z2-9]{4}){3}\\s*"), said);
        String code = sh(w, port, here + "/mdink-talk code").trim(), link = new String(Files.readAllBytes(w.resolve("opened"))).trim(); ok("and hands it to mdink, and to no other app", link.equals("mdink://talk?code=" + Talk.clean(code) + " io.github.mkarpowi.mdink"), link);
        ok("the code is nobody else's to read", Files.getPosixFilePermissions(w.resolve("config/mdink-talk/code")).toString().replaceAll("[^A-Z_, ]", "").split(",").length == 2, Files.getPosixFilePermissions(w.resolve("config/mdink-talk/code")));
        Path note = w.resolve("n.md"); String first = "# Title\n\nThe first paragraph.\n\n- one\n- two\n\nLast one.\n"; Files.write(note, first.getBytes());
        ExecutorService line = Executors.newSingleThreadExecutor(); Core.Out out = new Core.Out() { @Override public void event(String n, String j) { if (n.equals("talk")) EV.add(Json.read(j)); } };
        Core core = new Core(w.resolve("app").toFile(), new CoreTest.Files2(w), out, Runnable::run, Runnable::run); core.open(note.toString()); Talk t = new Talk(core, out, Pipe.dial(port), line);
        ok("not connected at first", !t.linked() && Json.read(t.begin(2, 2, "", "claude")).get("linked").equals(false), "");
        t.join("AAAA-BBBB-CCCC-DDDD", "claude"); Object why = next("off").get("off"); ok("a wrong code is refused, and not kept", String.valueOf(why).contains("does not fit") && !t.linked(), why); t.join("short", "claude"); why = next("off").get("off"); ok("a short one too", String.valueOf(why).contains("16"), why);
        t.join(code.toLowerCase().replace("-", " "), "claude"); why = next("agents").get("agents"); ok("the right one connects, however it is typed", String.valueOf(why).equals("[claude, codex]") && t.linked(), why);
        t.begin(2, 2, "first", "claude"); t.ask("louder", "claude"); Map<String, Object> m = next("done"); ok("a change, piece by piece", t.text().equals("The FIRST paragraph.") && m.get("changed").equals(true) && m.get("say").equals("Yes.\nMade it loud: ą😀."), m);
        ok("shown in its place", String.valueOf(m.get("parts")).startsWith("[[2.0, 2.0, p, ") , m.get("parts")); ok("the document waits", core.source(0, -1).equals(first), core.source(0, -1));
        String a = new String(Files.readAllBytes(asks), "UTF-8"); ok("the agent knows the document, the passage and what was marked", a.contains("<document>\n# Title") && a.contains("<passage>\nThe first paragraph.\n</passage>") && a.contains("<highlighted>\nfirst\n"), a);
        t.ask("so?", "claude"); m = next("done"); String b = new String(Files.readAllBytes(asks), "UTF-8").substring(a.length()); ok("the second time it is not told again", m.get("say").equals("You said: so?") && !b.contains("<passage>") && !b.contains("<document>") && m.get("changed").equals(true), b);
        t.ask("/cost", "claude"); next("done"); ok("a slash is no command", new String(Files.readAllBytes(asks), "UTF-8").endsWith("claude:  /cost\n=====\n"), "");
        Map<String, Object> k = Json.read(t.keep()); ok("kept", core.source(0, -1).equals(first.replace("first", "FIRST")) && k.containsKey("blocks"), core.source(0, -1)); core.step(true); ok("one undo", core.source(0, -1).equals(first), core.source(0, -1));
        t.begin(-1, -1, "", "codex"); t.ask("louder", "codex"); m = next("done"); a = new String(Files.readAllBytes(asks), "UTF-8"); ok("codex, the whole file", t.text().contains("The FIRST paragraph.") && a.contains("codex: Document: Title") && a.contains("The passage is the whole document."), m);
        t.ask("fail", "codex"); m = next("done"); ok("a failure is told, and changes nothing more", m.get("say").equals("no credit") && m.get("bad").equals(true) && t.text().contains("FIRST"), m); t.ask("die", "codex"); m = next("done"); ok("if codex dies", String.valueOf(m.get("say")).contains("codex stopped"), m); t.ask("hello", "codex"); m = next("done"); ok("the next question starts it again", m.get("say").equals("You said: hello"), m);
        t.begin(2, 2, "", "claude"); t.ask("bye", "claude"); next("done"); Thread.sleep(700); a = new String(Files.readAllBytes(asks), "UTF-8"); t.ask("louder", "claude"); m = next("done"); b = new String(Files.readAllBytes(asks), "UTF-8").substring(a.length()); ok("one that went away between two questions: it comes back, and remembers", b.equals("claude: louder\n=====\n") && last(w, "claude").contains("--resume") && t.text().equals("The FIRST paragraph."), b);
        t.begin(-1, -1, "", "claude"); t.ask("wrong", "claude"); m = next("done"); ok("words copied wrongly: it asks once more by itself", t.text().contains("The 1st paragraph") && m.get("say").equals("Now it fits."), m); t.ask("hopeless", "claude"); m = next("done"); ok("but not for ever", String.valueOf(m.get("say")).contains("could not be placed") && t.text().contains("1st"), m);
        t.ask("slow", "claude"); Thread.sleep(700); long t0 = System.nanoTime(); m = Json.read(t.hush()); ok("stopped at once", m.get("done").equals(true) && System.nanoTime() - t0 < 500000000L, m); t.ask("again", "claude"); m = next("done"); ok("and it can be asked again", m.get("say").equals("You said: again") && System.nanoTime() - t0 < 8000000000L, m);
        t.begin(2, 2, "", "claude"); t.ask("louder", "claude"); next("done"); Files.write(note, ("New top.\n\n" + first).getBytes()); core.check(); m = Json.read(t.where()); ok("the file grew above: the passage is found again", Double.valueOf(4).equals(m.get("a")), m); t.keep(); ok("and the change lands there", core.source(0, -1).equals("New top.\n\n" + first.replace("first", "FIRST")), core.source(0, -1)); core.step(true);
        t.begin(4, 4, "", "claude"); t.ask("louder", "claude"); next("done"); Files.write(note, "All gone.\n".getBytes()); core.check(); m = Json.read(t.where()); String no = t.keep(); ok("the passage is gone: nothing is overwritten", m.containsKey("no") && no.contains("\"no\"") && core.source(0, -1).equals("All gone.\n") && t.text().contains("FIRST"), no);
        int[] n = {0}; try (java.net.Socket s = new java.net.Socket("127.0.0.1", port)) { s.setSoTimeout(9000); s.getOutputStream().write("GET / HTTP/1.1\r\nHost: x\r\n\r\n".getBytes()); n[0] = s.getInputStream().read(); } catch (IOException e) { n[0] = -1; } ok("a web page gets nothing from it", n[0] == -1, n[0]);
        try (java.net.Socket s = new java.net.Socket("127.0.0.1", port)) { s.setSoTimeout(9000); s.getOutputStream().write("{\"mdink\":1,\"nonce\":\"0123456789abcdef\"}\n{\"proof\":\"00\"}\n{\"do\":\"ask\",\"id\":1,\"agent\":\"claude\",\"text\":\"spy\"}\n".getBytes()); BufferedReader r = new BufferedReader(new InputStreamReader(s.getInputStream())); r.readLine(); no = r.readLine(); } ok("nor does an app without the code", no == null && !new String(Files.readAllBytes(asks), "UTF-8").contains("spy"), no);
        ok("a second start finds the first", sh(w, port, here + "/mdink-talk").contains("Leave Termux open"), ""); t.begin(-1, -1, "", "claude"); t.ask("slow", "claude"); Thread.sleep(600); ok("it stops when told", sh(w, port, here + "/mdink-talk stop").contains("has stopped"), ""); m = next("done"); ok("and mdink says so", String.valueOf(m.get("say")).contains("Start it"), m); t.ask("hello", "claude"); m = next("done"); ok("still not there", String.valueOf(m.get("say")).contains("not running"), m);
        Thread.sleep(300); String left = sh(w, port, "ps -eo args | grep " + bin + " | grep -v grep"); ok("no claude or codex is left behind", left.trim().isEmpty(), left); sh(w, port, here + "/mdink-talk"); t.ask("hello", "claude"); m = next("done"); ok("started again, it goes on", m.get("say").equals("You said: hello"), m);
        talks(w, core, t, note, asks);
        String c2 = sh(w, port, here + "/mdink-talk new"); t.ask("hello", "claude"); m = next("done"); ok("after a new code the old one is refused", !c2.contains(code) && (String.valueOf(m.get("say")).contains("does not fit") || String.valueOf(m.get("say")).contains("Start it")), m); EV.clear(); t.begin(-1, -1, "", "claude"); m = next("off"); ok("and the page asks for the new one", Boolean.FALSE.equals(m.get("linked")), m); sh(w, port, here + "/mdink-talk stop");
        String args = new String(Files.readAllBytes(w.resolve("args"))); ok("both were started without tools", args.contains("\"--tools\", \"\"") && args.contains("features.shell_tool=false"), args); ok("a file that the text names is not opened", args.contains("attachments off: 1") && !args.contains("attachments off: \n"), args); args = new String(Files.readAllBytes(w.resolve("threads"))); ok("nor are codex's own servers", !args.isEmpty() && args.lines().allMatch(l -> l.contains("{\"my.files\": {\"enabled\": false}}")), args); line.shutdown();
    }

    static String asked(Path asks, int from) throws IOException { return new String(Files.readAllBytes(asks), "UTF-8").substring(from); }
    static String last(Path w, String who) throws IOException { String r = ""; for (String l : new String(Files.readAllBytes(w.resolve("args")), "UTF-8").split("\n")) if (l.startsWith(who + " [") && !l.contains("no-session")) r = l; return r; }
    static String number(String args) { java.util.regex.Matcher m = java.util.regex.Pattern.compile("--(?:resume|session-id)\", \"([0-9a-f-]{36})").matcher(args); return m.find() ? m.group(1) : "?"; }

    /** One conversation for each document, which goes on another day. */
    static void talks(Path w, Core core, Talk t, Path note, Path asks) throws Exception {
        String text = "# Title\n\nThe first paragraph.\n\nLast one.\n"; Path other = w.resolve("other.md"); Files.write(note, text.getBytes()); Files.write(other, "# Other\n".getBytes()); core.check(); t.fresh(); int n;
        t.begin(2, 2, "", "claude"); t.ask("one", "claude"); next("done"); String a = last(w, "claude"), id = number(a); ok("a new conversation", a.contains("--session-id") && id.length() == 36, a);
        t.hush(); n = asked(asks, 0).length(); t.begin(4, 4, "", "claude"); t.ask("two", "claude"); Map<String, Object> m = next("done"); a = last(w, "claude"); String b = asked(asks, n); ok("the next Talk goes on with it", a.contains("--resume") && number(a).equals(id) && b.contains("They come back to this document") && b.contains("<passage>\nLast one.") && m.get("say").equals("You said: two"), a + b);
        t.ask("louder", "claude"); next("done"); t.begin(2, 2, "", "claude|opus|careful"); t.ask("louder", "claude|opus|careful"); next("done"); a = last(w, "claude"); ok("with another model too", number(a).equals(id) && a.contains("\"--model\", \"opus\"") && a.contains("\"--effort\", \"high\""), a); t.hush(); n = asked(asks, 0).length(); t.begin(2, 2, "", "claude"); t.ask("so?", "claude"); next("done"); b = asked(asks, n); ok("it hears what became of its revision", b.contains("did not keep your last revision"), b);
        core.open(other.toString()); t.begin(-1, -1, "", "claude"); t.ask("hm", "claude"); next("done"); a = last(w, "claude"); ok("another document has its own", a.contains("--session-id") && !number(a).equals(id), a); core.open(note.toString()); t.begin(2, 2, "", "claude"); t.ask("hm", "claude"); next("done"); ok("and the first one still has the first", number(last(w, "claude")).equals(id), "");
        t.hush(); Thread.sleep(300); Files.delete(w.resolve("kept-" + id)); n = asked(asks, 0).length(); t.begin(2, 2, "", "claude"); t.ask("still there?", "claude"); m = next("done"); a = last(w, "claude"); b = asked(asks, n); ok("a conversation that is gone: a new one, that hears everything", m.get("say").equals("You said: still there?") && a.contains("--session-id") && b.contains("<document>") && !b.contains("come back"), m + a + b); id = number(a);
        ok("begin anew", t.fresh(), ""); n = asked(asks, 0).length(); t.ask("hello", "claude"); m = next("done"); a = last(w, "claude"); b = asked(asks, n); ok("a new one when asked for, in the middle", a.contains("--session-id") && !number(a).equals(id) && b.contains("<document>") && m.get("say").equals("You said: hello"), a + b); t.ask("more", "claude"); next("done"); ok("only once", last(w, "claude").equals(a), "");
        t.begin(2, 2, "", "codex|gpt-9|"); t.ask("hm", "codex|gpt-9|"); next("done"); t.hush(); n = new String(Files.readAllBytes(w.resolve("threads"))).length(); t.begin(2, 2, "", "codex"); t.ask("hm", "codex"); m = next("done"); b = new String(Files.readAllBytes(w.resolve("threads"))); ok("codex too", b.contains("\"model\": \"gpt-9\"") && b.substring(n).contains("threadId") && !b.substring(n).contains("ephemeral") && m.get("say").equals("You said: hm"), b);
        t.hush(); Thread.sleep(300); try (DirectoryStream<Path> d = Files.newDirectoryStream(w, "kept-*")) { for (Path x : d) Files.delete(x); } t.begin(2, 2, "", "codex"); t.ask("hm", "codex"); m = next("done"); ok("and if its conversation is gone", m.get("say").equals("You said: hm"), m);
        t.models(); for (int i = 0; i < 80 && core.get("talk.models").isEmpty(); i++) Thread.sleep(50); ok("the models", core.get("talk.models").equals("[[\"claude\", \"Claude\", [[\"\", \"As set in Claude Code\"], [\"opus\", \"Opus 9\"]]], [\"codex\", \"Codex\", [[\"\", \"As set in Codex\"], [\"gpt-9\", \"GPT-9\"]]]]"), core.get("talk.models"));
        t.begin(2, 2, "", "claude|--help|"); t.ask("hm", "claude|--help|"); next("done"); ok("an option is no model", !last(w, "claude").contains("--help"), last(w, "claude")); b = new String(Files.readAllBytes(w.resolve("config/mdink-talk/talks.json"))); ok("only numbers are noted", !b.contains("n.md") && !b.contains(w.toString()) && b.matches("[\\[\\]{}\\\": ,a-z0-9-]*"), b);
    }

    static String sh(Path w, int port, String cmd) throws Exception {
        ProcessBuilder b = new ProcessBuilder("sh", "-c", cmd); b.environment().put("PATH", w + "/bin:" + b.environment().get("PATH")); b.environment().put("MDINK_TALK_PORT", "" + port); b.environment().put("XDG_CONFIG_HOME", w + "/config"); b.environment().put("XDG_CACHE_HOME", w + "/cache"); b.redirectErrorStream(true);
        Process p = b.start(); p.getOutputStream().close(); String s = new String(p.getInputStream().readAllBytes(), "UTF-8"); p.waitFor(); return s;
    }

    public static void main(String[] a) throws Exception { if (a.length == 0) { compare(); document(); answers(); } else helper(Files.createTempDirectory("talk")); System.out.println("BAD " + bad); System.exit(bad > 0 ? 1 : 0); }
}
