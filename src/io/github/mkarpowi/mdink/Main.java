package io.github.mkarpowi.mdink;

import android.app.Activity;
import android.app.ActivityManager;
import android.app.AlertDialog;
import android.app.ApplicationExitInfo;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ContentResolver;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.UriPermission;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.Insets;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.LocaleList;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.os.Process;
import android.print.PrintAttributes;
import android.print.PrintManager;
import android.provider.DocumentsContract;
import android.util.Log;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.webkit.ConsoleMessage;
import android.webkit.JavascriptInterface;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.window.OnBackInvokedCallback;
import android.window.OnBackInvokedDispatcher;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;

/** What only Android can do: the window, the file pickers, reading and writing. The rest is in Core and in the page. */
public final class Main extends Activity {
    private static final int FILE = 1, FOLDER = 2, MAKE = 3;
    private static final String HOST = "appassets.androidplatform.net";  // set aside by Google for pages inside an app; never on the network
    private static final int RW = Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION;
    private static Core core;  // one for as long as the app lives, whatever happens to its window
    private static Talk talk;
    private static volatile Main now;

    private final Handler hand = new Handler(Looper.getMainLooper());
    private final List<String> waiting = new ArrayList<>();
    private FrameLayout root;
    private WebView web;
    private boolean ready;
    private long walked;
    private Voice voice;

    @Override protected void onCreate(Bundle old) {
        super.onCreate(old);
        now = this;
        boolean first = core == null;
        if (first) {
            Executor io = Executors.newSingleThreadExecutor(), slow = Executors.newSingleThreadExecutor();
            core = new Core(new File(getFilesDir(), "mdink"), new Files(getApplicationContext()), OUT, io, slow);
            talk = new Talk(core, OUT, Pipe.dial(Pipe.PORT), Executors.newSingleThreadExecutor());
        }
        voice = new Voice(this, OUT);
        getWindow().setDecorFitsSystemWindows(false);
        root = new FrameLayout(this);
        root.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() { @Override public WindowInsets onApplyWindowInsets(View v, WindowInsets w) {
            Insets i = w.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
            v.setPadding(i.left, i.top, i.right, i.bottom);
            return WindowInsets.CONSUMED;
        } });
        web = new WebView(this);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        s.setGeolocationEnabled(false);
        s.setBlockNetworkLoads(true);  // the permission is for mdink-talk alone; a document must never reach the network
        s.setTextZoom(100);  // the page has its own sizes
        web.setBackgroundColor(Color.TRANSPARENT);
        web.addJavascriptInterface(new Bridge(), "App");
        web.setWebViewClient(new Client());
        web.setWebChromeClient(new WebChromeClient() { @Override public boolean onConsoleMessage(ConsoleMessage m) {
            if (m.messageLevel() == ConsoleMessage.MessageLevel.ERROR) trouble(m.message() + " (" + String.valueOf(m.sourceId()).replaceAll(".*/", "") + ":" + m.lineNumber() + ")");
            return true;
        } });
        root.addView(web);
        setContentView(root);
        look(night() ? "#1a1917" : "#fbf6ea", night());
        web.loadUrl("https://" + HOST + "/");
        web.requestFocus();
        hand.postDelayed(late, 10000);
        getOnBackInvokedDispatcher().registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT, new OnBackInvokedCallback() { @Override public void onBackInvoked() { back(); } });

        Intent i = getIntent();
        boolean again = old != null || (i.getFlags() & Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) != 0;
        Uri u = given(i);
        String last = core.get("last");
        if (!first && core.has() && (again || u == null)) tell("opened", "null");
        else if (u != null && (!again || last.isEmpty())) open(u, i.getFlags(), again);
        else if (!last.isEmpty()) core.open(last, true);
        else tell("home", "null");
        if (!first && !core.get("folder").isEmpty()) tell("files", "null");
        if (!again) code(i);
    }

    private static final Core.Out OUT = new Core.Out() { @Override public void event(String name, String json) { relay(name, json); } };

    /** mdink-talk hands over its code. Any app could do that, so the page asks before it connects, unless it knows the code already. */
    private void code(Intent i) {
        Uri u = Intent.ACTION_VIEW.equals(i.getAction()) ? i.getData() : null;
        if (u == null || !"mdink".equals(u.getScheme()) || !"talk".equals(u.getHost())) return;
        String c = Talk.clean(u.getQueryParameter("code"));
        if (c.length() == 16) tell("code", Json.of("code", c, "known", c.equals(core.get("talk.code"))));
    }

    // ---- when something goes wrong, it should be possible to say what

    private static final List<String> TROUBLE = Collections.synchronizedList(new ArrayList<String>());

    private static void trouble(String what) { Log.w("mdink", what); if (TROUBLE.size() < 20) TROUBLE.add(what); }

    private final Runnable late = new Runnable() { @Override public void run() {
        if (!ready && !isFinishing()) new AlertDialog.Builder(Main.this).setTitle("The page did not start").setMessage(health()).setPositiveButton("Try again", new DialogInterface.OnClickListener() { @Override public void onClick(DialogInterface d, int w) { recreate(); } }).show();
    } };

    private String health() {
        PackageInfo v = WebView.getCurrentWebViewPackage();
        StringBuilder b = new StringBuilder("mdink 0.1.6 on Android " + Build.VERSION.RELEASE + ", " + Build.MODEL + ", WebView " + (v == null ? "none" : v.versionName) + "\n");
        synchronized (TROUBLE) { for (String t : TROUBLE) b.append("- ").append(t).append('\n'); }
        for (ApplicationExitInfo x : getSystemService(ActivityManager.class).getHistoricalProcessExitReasons(getPackageName(), 0, 5))
            if (x.getReason() == ApplicationExitInfo.REASON_ANR || x.getReason() == ApplicationExitInfo.REASON_CRASH || x.getReason() == ApplicationExitInfo.REASON_CRASH_NATIVE) b.append("- ").append(new java.util.Date(x.getTimestamp())).append(": ").append(x.getDescription()).append('\n');
        return b.toString();
    }

    /** The document that another app hands over, if any. */
    private static Uri given(Intent i) {
        String a = i.getAction();
        Uri u = Intent.ACTION_VIEW.equals(a) || Intent.ACTION_EDIT.equals(a) ? i.getData() : Intent.ACTION_SEND.equals(a) ? i.getParcelableExtra(Intent.EXTRA_STREAM, Uri.class) : null;
        return u != null && "content".equals(u.getScheme()) ? u : null;
    }

    private void open(Uri u, int flags, boolean quiet) {
        keep(u, flags & RW);
        core.open(u.toString(), quiet);
    }

    /** Asks Android to remember the permission, so that the file opens again another day. Not every app offers it. */
    private void keep(Uri u, int flags) {
        for (int f : new int[]{flags, flags & Intent.FLAG_GRANT_READ_URI_PERMISSION}) {
            if (f == 0) continue;
            try { getContentResolver().takePersistableUriPermission(u, f); return; } catch (SecurityException e) { /* for now only */ }
        }
    }

    @Override protected void onNewIntent(final Intent i) {
        super.onNewIntent(i);
        setIntent(i);
        code(i);
        final Uri u = given(i);
        if (u != null) leaving(new Runnable() { @Override public void run() { open(u, i.getFlags(), false); } });
    }

    /** The page hands over what is still being written. */
    private void leaving(final Runnable then) {
        if (!ready) { if (then != null) then.run(); return; }
        web.evaluateJavascript("on('leaving')", new ValueCallback<String>() { @Override public void onReceiveValue(String x) { if (then != null) then.run(); } });
    }

    private final Runnable look = new Runnable() { @Override public void run() {
        leaving(new Runnable() { @Override public void run() { core.check(); } });  // first what is just being typed
        hand.postDelayed(this, 2500);
    } };

    @Override protected void onResume() {
        super.onResume();
        hand.removeCallbacks(look);
        hand.post(look);
        String f = core.get("folder");
        if (!f.isEmpty() && System.currentTimeMillis() - walked > 10000) { walked = System.currentTimeMillis(); core.folder(f, core.get("folder.name")); }
    }

    @Override protected void onPause() {
        hand.removeCallbacks(look);
        leaving(new Runnable() { @Override public void run() { core.flush(); } });
        super.onPause();
    }

    @Override protected void onDestroy() {
        if (now == this) now = null;
        hand.removeCallbacksAndMessages(null);
        ready = false;
        voice.close();
        if (web != null) { root.removeView(web); web.destroy(); web = null; }
        super.onDestroy();
    }

    @Override public void onRequestPermissionsResult(int what, String[] names, int[] said) {
        if (what == Voice.ASK) voice.asked(said.length > 0 && said[0] == PackageManager.PERMISSION_GRANTED);
    }

    @Override public void onConfigurationChanged(Configuration c) {
        super.onConfigurationChanged(c);
        tell("night", "null");
    }

    private boolean night() { return (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES; }

    private void back() {
        if (!ready) { finish(); return; }
        web.evaluateJavascript("goBack()", new ValueCallback<String>() { @Override public void onReceiveValue(String x) { if (!"true".equals(x)) finish(); } });
    }

    private static void relay(final String name, final String json) {
        final Main m = now;
        if (m != null) m.hand.post(new Runnable() { @Override public void run() { m.tell(name, json); } });
    }

    private void tell(String name, String json) {
        String js = "on(" + Json.quote(name) + "," + json + ")";
        if (ready && web != null) web.evaluateJavascript(js, null); else waiting.add(js);
    }

    private void look(String colour, boolean dark) {
        int c = Color.parseColor(colour), bars = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
        root.setBackgroundColor(c);
        WindowInsetsController w = getWindow().getInsetsController();
        if (w != null) w.setSystemBarsAppearance(dark ? 0 : bars, bars);
    }

    private void choose(Intent i, int what) {
        try { startActivityForResult(i, what); } catch (ActivityNotFoundException e) { tell("problem", Json.quote("This device has no file picker")); }
    }

    private Intent near(Intent i) {
        String f = core.get("folder");
        if (!f.isEmpty()) try { Uri t = Uri.parse(f); i.putExtra(DocumentsContract.EXTRA_INITIAL_URI, DocumentsContract.buildDocumentUriUsingTree(t, DocumentsContract.getTreeDocumentId(t))); } catch (IllegalArgumentException e) { /* wherever it opens */ }
        return i;
    }

    @Override protected void onActivityResult(int what, int result, Intent data) {
        Uri u = result == RESULT_OK && data != null ? data.getData() : null;
        if (u == null) return;
        keep(u, RW);
        if (what == FILE) core.open(u.toString());
        else if (what == MAKE) { String from = core.get("making"); if (from.isEmpty()) core.fresh(u.toString()); else core.saveAs(u.toString(), from); }
        else if (what == FOLDER) {
            walked = System.currentTimeMillis();
            String name = u.getLastPathSegment();
            try { name = new Files(this).info(DocumentsContract.buildDocumentUriUsingTree(u, DocumentsContract.getTreeDocumentId(u)).toString()).name; } catch (IOException | RuntimeException e) { /* that will do */ }
            core.folder(u.toString(), name);
            core.flush();
            tell("folder", "null");
        }
    }

    /** What the page can ask for. It is the app's own page; a document cannot run anything. */
    public final class Bridge {
        @JavascriptInterface public String page(boolean fresh) { return core.page(fresh); }
        @JavascriptInterface public String around() { return core.around(); }
        /** The height of the window without regard to the keyboard. */
        @JavascriptInterface public int tall() { return getResources().getConfiguration().screenHeightDp; }
        @JavascriptInterface public String recent() { return core.recent(); }
        @JavascriptInterface public String files() { return core.files(); }
        @JavascriptInterface public String source(int a, int z) { return core.source(a, z); }
        @JavascriptInterface public String edit(int a, int z, String old, String text) { return core.edit(a, z, old, text); }
        @JavascriptInterface public String insert(int after, String text) { return core.insert(after, text); }
        @JavascriptInterface public String tick(int line) { return core.tick(line); }
        @JavascriptInterface public String step(boolean back) { return core.step(back); }
        @JavascriptInterface public String get(String k) { return core.get(k); }
        @JavascriptInterface public void set(String k, String v) { core.set(k, v); core.flush(); }
        @JavascriptInterface public void seen(int line) { core.seen(line); }
        @JavascriptInterface public void open(String id) { core.open(id); }
        @JavascriptInterface public void save(boolean sure) { core.save(sure); }
        @JavascriptInterface public void reload() { core.reload(); }
        @JavascriptInterface public boolean follow(String href) { return core.follow(href); }
        @JavascriptInterface public boolean night() { return Main.this.night(); }
        @JavascriptInterface public void oops(String what) { trouble(what); }

        // talking about the text
        @JavascriptInterface public String talk(int a, int z, String focus, String who) { return talk.begin(a, z, focus, who); }
        @JavascriptInterface public String ask(String text, String who) { return talk.ask(text, who); }
        @JavascriptInterface public String hush() { return talk.hush(); }
        @JavascriptInterface public String keep() { return talk.keep(); }
        @JavascriptInterface public String where() { return talk.where(); }
        @JavascriptInterface public void models() { talk.models(); }
        @JavascriptInterface public boolean fresh() { return talk.fresh(); }
        @JavascriptInterface public String now() { return talk.text(); }
        @JavascriptInterface public void join(String code, String who) { talk.join(code, who); }
        @JavascriptInterface public boolean ears() { return voice.can(); }
        @JavascriptInterface public void listen(final String lang, final int n) { hand.post(new Runnable() { @Override public void run() { voice.listen(lang, n); } }); }
        @JavascriptInterface public void deaf() { hand.post(new Runnable() { @Override public void run() { voice.deaf(); } }); }
        @JavascriptInterface public void speak(final String text, final String lang, final int n) { hand.post(new Runnable() { @Override public void run() { voice.speak(text, lang, n); } }); }
        @JavascriptInterface public void quiet() { hand.post(new Runnable() { @Override public void run() { voice.quiet(); } }); }

        /** The languages this device is set to, and English. */
        @JavascriptInterface public String tongues() {
            LocaleList l = getResources().getConfiguration().getLocales();
            StringBuilder b = new StringBuilder();
            for (int i = 0; i <= l.size(); i++) {
                Locale x = i < l.size() ? l.get(i) : Locale.US;
                if (!("," + b).contains("," + x.getLanguage() + "-")) b.append(b.length() > 0 ? "," : "").append(x.getLanguage()).append('-').append(x.getCountry().isEmpty() ? x.getLanguage().toUpperCase(Locale.ROOT) : x.getCountry());
            }
            return b.toString();
        }

        @JavascriptInterface public void copy(final String text) { hand.post(new Runnable() { @Override public void run() { getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("mdink", text)); } }); }

        /** Opens Termux, with a command ready to be pasted. */
        @JavascriptInterface public void termux(final String command) {
            copy(command);
            hand.post(new Runnable() { @Override public void run() {
                Intent i = getPackageManager().getLaunchIntentForPackage("com.termux");
                if (i != null) startActivity(i); else tell("problem", Json.quote("Termux is not on this device. It is on F-Droid and on GitHub"));
            } });
        }

        @JavascriptInterface public String notices() {
            try (InputStream i = getAssets().open("notices.txt")) { return health() + "\n" + new String(all(i, 0), StandardCharsets.UTF_8); } catch (IOException e) { return health(); }
        }

        @JavascriptInterface public void ready() {
            hand.post(new Runnable() { @Override public void run() {
                if (web == null) return;
                ready = true;
                for (String js : waiting) web.evaluateJavascript(js, null);
                waiting.clear();
            } });
        }

        @JavascriptInterface public void look(final String colour, final boolean dark) { hand.post(new Runnable() { @Override public void run() { Main.this.look(colour, dark); } }); }

        @JavascriptInterface public void pick() {
            hand.post(new Runnable() { @Override public void run() {
                choose(near(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*").putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"text/*", "application/octet-stream"})), FILE);
            } });
        }

        @JavascriptInterface public void pickFolder() { hand.post(new Runnable() { @Override public void run() { choose(near(new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)), FOLDER); } }); }

        /** With a name: a copy of the open document. Without: a new, empty note. */
        @JavascriptInterface public void create(final String name) {
            core.set("making", name.isEmpty() ? "" : core.id());
            core.flush();
            hand.post(new Runnable() { @Override public void run() {
                choose(near(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("text/markdown").putExtra(Intent.EXTRA_TITLE, name.isEmpty() ? "note.md" : name)), MAKE);
            } });
        }

        @JavascriptInterface public void go(final String url) {
            if (!url.matches("(?i)(https?|mailto|tel):.*")) return;
            hand.post(new Runnable() { @Override public void run() {
                try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE)); } catch (ActivityNotFoundException | SecurityException e) { tell("problem", Json.quote("Nothing on this device opens " + url)); }
            } });
        }

        @JavascriptInterface public void print(final String title) {
            hand.post(new Runnable() { @Override public void run() {
                if (web != null) getSystemService(PrintManager.class).print(title, web.createPrintDocumentAdapter(title), new PrintAttributes.Builder().build());
            } });
        }
    }

    /** Gives the page its own files and the pictures of the open folder, and nothing else. */
    private final class Client extends WebViewClient {
        @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) { return true; }

        @Override public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
            Uri u = r.getUrl();
            String p = u.getPath();
            if ("data".equals(u.getScheme())) return null;
            try {
                if (!HOST.equals(u.getHost()) || p == null || p.contains("..")) return answer(404, "text/plain", new byte[0]);
                String name = p.equals("/") ? "page.html" : p.substring(1), type = type(name);
                if (type == null) return answer(404, "text/plain", new byte[0]);
                if (!name.startsWith("doc/")) try (InputStream i = getAssets().open(name)) { return answer(200, type, all(i, 0)); }
                String id = type.startsWith("image/") ? core.picture(name.substring(4)) : null;
                if (id != null) try (InputStream i = getContentResolver().openInputStream(Uri.parse(id))) { if (i != null) return answer(200, type, all(i, 0)); }
            } catch (IOException | RuntimeException e) { Log.w("mdink", "not served: " + p, e); }
            return answer(404, "text/plain", new byte[0]);
        }

        @Override public boolean onRenderProcessGone(WebView v, RenderProcessGoneDetail d) {
            if (v == web) { root.removeView(web); web.destroy(); web = null; ready = false; recreate(); }
            return true;
        }
    }

    private static WebResourceResponse answer(int code, String type, byte[] b) {
        return new WebResourceResponse(type, type.startsWith("text/") ? "utf-8" : null, code, code == 200 ? "OK" : "Not Found", Collections.singletonMap("Cache-Control", "no-cache"), new ByteArrayInputStream(b));
    }

    private static String type(String name) {
        switch (name.substring(name.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT)) {
            case "html": return "text/html";
            case "css": return "text/css";
            case "js": return "text/javascript";
            case "otf": return "font/otf";
            case "woff2": return "font/woff2";
            case "png": return "image/png";
            case "jpg": case "jpeg": return "image/jpeg";
            case "gif": return "image/gif";
            case "webp": return "image/webp";
            case "avif": return "image/avif";
            case "bmp": return "image/bmp";
            case "svg": return "image/svg+xml";
            default: return null;
        }
    }

    private static byte[] all(InputStream i, int limit) throws IOException {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        byte[] b = new byte[65536];
        for (int n; (limit == 0 || o.size() < limit) && (n = i.read(b, 0, limit == 0 ? b.length : Math.min(b.length, limit - o.size()))) > 0; ) o.write(b, 0, n);
        return o.toByteArray();
    }

    /** Files by their content:// address. */
    private static final class Files implements Core.Disk {
        private final Context app;
        private final ContentResolver cr;
        Files(Context app) { this.app = app; cr = app.getContentResolver(); }

        private static String text(Cursor c, String k) { int i = c.getColumnIndex(k); return i < 0 || c.isNull(i) ? null : c.getString(i); }
        private static long number(Cursor c, String k) { int i = c.getColumnIndex(k); return i < 0 || c.isNull(i) ? 0 : c.getLong(i); }

        @Override public Core.Info info(String id) throws IOException {
            Uri u = Uri.parse(id);
            String name = null; long modified = 0, size = 0, flags = DocumentsContract.Document.FLAG_SUPPORTS_WRITE;
            try (Cursor c = cr.query(u, null, null, null, null)) {
                if (c != null && c.moveToFirst()) {
                    name = text(c, DocumentsContract.Document.COLUMN_DISPLAY_NAME);
                    size = number(c, DocumentsContract.Document.COLUMN_SIZE);
                    modified = number(c, DocumentsContract.Document.COLUMN_LAST_MODIFIED);
                    if (c.getColumnIndex(DocumentsContract.Document.COLUMN_FLAGS) >= 0) flags = number(c, DocumentsContract.Document.COLUMN_FLAGS);
                }
            } catch (IllegalArgumentException | UnsupportedOperationException e) {
                if (String.valueOf(e.getMessage()).contains("FileNotFound")) throw new FileNotFoundException();
            }
            if (name == null) name = u.getLastPathSegment() == null ? "note.md" : u.getLastPathSegment().replaceAll(".*/", "");
            boolean may = app.checkUriPermission(u, Process.myPid(), Process.myUid(), Intent.FLAG_GRANT_WRITE_URI_PERMISSION) == PackageManager.PERMISSION_GRANTED;
            return new Core.Info(id, name, null, modified, size, may && (flags & DocumentsContract.Document.FLAG_SUPPORTS_WRITE) != 0);
        }

        @Override public byte[] read(String id, int limit) throws IOException {
            try (InputStream i = cr.openInputStream(Uri.parse(id))) {
                if (i == null) throw new FileNotFoundException();
                byte[] b = all(i, limit == 0 ? Core.LIMIT + 1 : limit);
                if (b.length > Core.LIMIT) throw new IOException("it is larger than 16 MB");
                return b;
            }
        }

        @Override public void write(String id, byte[] b) throws IOException {
            try (ParcelFileDescriptor p = cr.openFileDescriptor(Uri.parse(id), "wt")) {
                if (p == null) throw new FileNotFoundException();
                try (FileOutputStream o = new FileOutputStream(p.getFileDescriptor())) {
                    o.write(b);
                    try { o.getFD().sync(); } catch (IOException e) { /* not every app's files can; it is read back anyway */ }
                }
            }
        }

        @Override public boolean lasting(String id) {
            for (UriPermission p : cr.getPersistedUriPermissions()) {
                String u = p.getUri().toString();
                if (id.equals(u) || DocumentsContract.isTreeUri(p.getUri()) && id.startsWith(u + "/")) return true;
            }
            return false;
        }

        @Override public List<Core.Info> walk(String folder) throws IOException {
            Uri tree = Uri.parse(folder);
            List<Core.Info> out = new ArrayList<>();
            ArrayDeque<String[]> todo = new ArrayDeque<>();
            todo.add(new String[]{DocumentsContract.getTreeDocumentId(tree), ""});
            String[] want = {DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME, DocumentsContract.Document.COLUMN_MIME_TYPE,
                    DocumentsContract.Document.COLUMN_LAST_MODIFIED, DocumentsContract.Document.COLUMN_SIZE, DocumentsContract.Document.COLUMN_FLAGS};
            for (String[] d; (d = todo.poll()) != null && out.size() < 20000; ) {
                try (Cursor c = cr.query(DocumentsContract.buildChildDocumentsUriUsingTree(tree, d[0]), want, null, null, null)) {
                    if (c == null) { if (d[1].isEmpty()) throw new FileNotFoundException(); continue; }
                    while (c.moveToNext()) {
                        String id = c.getString(0), name = c.getString(1);
                        if (name == null || name.startsWith(".") || name.equals("node_modules")) continue;
                        if (DocumentsContract.Document.MIME_TYPE_DIR.equals(c.getString(2))) todo.add(new String[]{id, d[1] + name + "/"});
                        else out.add(new Core.Info(DocumentsContract.buildDocumentUriUsingTree(tree, id).toString(), name, d[1] + name, c.getLong(3), c.getLong(4), (c.getLong(5) & DocumentsContract.Document.FLAG_SUPPORTS_WRITE) != 0));
                    }
                } catch (IllegalArgumentException e) { if (d[1].isEmpty()) throw new FileNotFoundException(); }
            }
            return out;
        }
    }
}
