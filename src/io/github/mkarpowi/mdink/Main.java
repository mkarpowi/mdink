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
import android.content.pm.ResolveInfo;
import android.content.res.Configuration;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.Insets;
import android.graphics.Rect;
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
import android.view.ActionMode;
import android.view.Menu;
import android.view.MenuItem;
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
    private static final int FILE = 1, FOLDER = 2, MAKE = 3, SIGN = 4;
    private static final String HOST = "appassets.androidplatform.net";  // set aside by Google for pages inside an app; never on the network
    private static final int RW = Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION;
    private static Core core;  // one for as long as the app lives, whatever happens to its window
    private static Talk talk;
    private static Account account;
    private static Gpt gpt;
    private static Executor away, asks;  // for what goes over the network: signing in, and which models there are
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
            File home = new File(getFilesDir(), "mdink");
            account = new Account(new File(home, "chatgpt"), "https://auth.openai.com", "https://api.openai.com/v1");
            gpt = new Gpt(account, new File(home, "talks"));
            talk = new Talk(core, OUT, gpt);
            if (core.get("talk.anew").matches("[0-9a-f]{32}")) gpt.fresh(core.get("talk.anew"));  // asked for in 0.2.2, and not done yet
            core.set("talk.anew", "");
            away = Executors.newSingleThreadExecutor(); asks = Executors.newSingleThreadExecutor();
            if (!account.ready()) for (String k : new String[]{"code", "with", "agent", "models"}) core.set("talk." + k, "");  // some are of older versions
        }
        voice = new Voice(this, OUT, core);
        getWindow().setDecorFitsSystemWindows(false);
        root = new FrameLayout(this);
        root.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() { @Override public WindowInsets onApplyWindowInsets(View v, WindowInsets w) {
            Insets i = w.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
            v.setPadding(i.left, i.top, i.right, i.bottom);
            return WindowInsets.CONSUMED;
        } });
        web = new Page(this);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        s.setGeolocationEnabled(false);
        s.setBlockNetworkLoads(true);  // the permission is for ChatGPT alone, once the user has signed in; a document cannot reach the network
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
        String last = core.get("last"), was = old == null ? "" : old.getString("document", "");
        if (!first && core.has() && (again || u == null)) tell("opened", "null");
        else if (first && !was.isEmpty()) core.open(was, true);  // Android had closed Inkwell to make room: the same document again, also one from another app, which is not the last of the recent ones
        else if (u != null && (!again || last.isEmpty())) open(u, i.getFlags(), again);
        else if (!last.isEmpty()) core.open(last, true);
        else tell("home", "null");
        if (!first && !core.get("folder").isEmpty()) tell("files", "null");
    }

    private static final Core.Out OUT = new Core.Out() {
        @Override public void event(String name, String json) { relay(name, json); }
        @Override public void moved(String old, String now) { Gpt g = gpt; if (g != null) g.moved(Talk.key(old), Talk.key(now)); }
        @Override public void made(String id) { Gpt g = gpt; if (g != null) g.fresh(Talk.key(id)); }
    };

    // ---- the user's ChatGPT account

    /** OpenAI's page, in the user's own browser, as a sheet over Inkwell: so Inkwell stays awake and hears at once when the user is done. */
    private void signIn(final boolean other) {
        away.execute(new Runnable() { @Override public void run() {
            try {
                final Uri u = Uri.parse(account.begin(other, new Account.After() {
                    @Override public void coming() { OUT.event("account", Json.of("coming", true)); }
                    @Override public void in(String email) { if (other) gpt.forget(); OUT.event("account", Json.of("in", true, "email", email)); shut(); names(); }
                    @Override public void not(String why) { OUT.event("account", Json.of("why", why)); shut(); }
                }));
                hand.post(new Runnable() { @Override public void run() {
                    Intent i = new Intent(Intent.ACTION_VIEW, u);
                    Bundle b = new Bundle();
                    b.putBinder("android.support.customtabs.extra.SESSION", null);
                    Rect w = getWindowManager().getCurrentWindowMetrics().getBounds();
                    String x = "androidx.browser.customtabs.extra.";  // browsers that do not know these open a whole tab
                    i.putExtras(b).putExtra(x + "INITIAL_ACTIVITY_HEIGHT_PX", w.height() * 9 / 10).putExtra(x + "INITIAL_ACTIVITY_WIDTH_PX", Math.min(w.width() / 2, (int) (480 * getResources().getDisplayMetrics().density)));
                    ResolveInfo r = getPackageManager().resolveActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com/")).addCategory(Intent.CATEGORY_BROWSABLE), PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY));
                    if (r != null && r.activityInfo != null && !r.activityInfo.packageName.equals("android")) i.setPackage(r.activityInfo.packageName);  // OpenAI wants the browser, also where the ChatGPT app would take it
                    try { try { startActivityForResult(i, SIGN); } catch (ActivityNotFoundException e) { startActivityForResult(i.setPackage(null), SIGN); } }
                    catch (ActivityNotFoundException e) { account.cancel(); tell("account", Json.of("why", "This device has no browser to sign in with")); }
                } });
            } catch (IOException e) { OUT.event("account", Json.of("why", Core.why(e))); }
        } });
    }

    /** Signed in, or not: the browser's sheet has nothing more to say. */
    private static void shut() {
        final Main m = now;
        if (m != null) m.runOnUiThread(new Runnable() { @Override public void run() { m.finishActivity(SIGN); } });
    }

    private void signOut() {
        new Thread("sign-out") { @Override public void run() {  // it waits for nothing else
            gpt.stop();
            boolean told = false;
            try {
                told = account.leave(new Runnable() { @Override public void run() {
                    gpt.stop();  // also what was asked in the meantime
                    gpt.forget();
                    core.set("talk.models", "");
                    OUT.event("models", "null");
                } });
            } catch (IOException e) { trouble("sign-out: " + e); }
            if (!account.ready()) OUT.event("account", Json.of("in", false, "told", told));  // or somebody has signed in again meanwhile
        } }.start();
    }

    /** Which models there are for this account. */
    private static void names() {
        if (account.ready()) asks.execute(new Runnable() { @Override public void run() {
            try {
                core.set("talk.models", gpt.models());
                if (!account.ready()) core.set("talk.models", "");  // signed out while the answer was on its way
                OUT.event("models", "null");
            } catch (IOException | RuntimeException e) { /* then those that are known */ }
        } });
    }

    // ---- when something goes wrong, it should be possible to say what

    private static final List<String> TROUBLE = Collections.synchronizedList(new ArrayList<String>());

    private static void trouble(String what) { Log.w("Inkwell", what); if (TROUBLE.size() < 20) TROUBLE.add(what); }

    private final Runnable late = new Runnable() { @Override public void run() {
        if (!ready && !isFinishing()) new AlertDialog.Builder(Main.this).setTitle("The page did not start").setMessage(health()).setPositiveButton("Try again", new DialogInterface.OnClickListener() { @Override public void onClick(DialogInterface d, int w) { recreate(); } }).show();
    } };

    private String health() {
        PackageInfo v = WebView.getCurrentWebViewPackage();
        StringBuilder b = new StringBuilder("Inkwell 0.4.2 on Android " + Build.VERSION.RELEASE + ", " + Build.MODEL + ", WebView " + (v == null ? "none" : v.versionName) + "\n");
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
        voice.back();
        String f = core.get("folder");
        if (!f.isEmpty() && System.currentTimeMillis() - walked > 10000) { walked = System.currentTimeMillis(); core.folder(f, core.get("folder.name")); }
    }

    @Override protected void onPause() {
        hand.removeCallbacks(look);
        leaving(new Runnable() { @Override public void run() { core.flush(); } });
        super.onPause();
    }

    @Override protected void onSaveInstanceState(Bundle b) {
        super.onSaveInstanceState(b);
        b.putString("document", core.id());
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
        if (what == SIGN) { hand.postDelayed(new Runnable() { @Override public void run() { if (account.waiting()) tell("account", Json.of("yet", true)); } }, 1000); return; }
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
        @JavascriptInterface public void make(String in, String name, boolean dir) { core.make(in, name, dir); }
        @JavascriptInterface public void rename(String id, String name) { core.rename(id, name); }
        @JavascriptInterface public void remove(String id) { core.remove(id); }
        @JavascriptInterface public void restore(String key) { core.restore(key); }
        @JavascriptInterface public void search(String words, int n) { core.search(words, n); }
        @JavascriptInterface public String source(int a, int z) { return core.source(a, z); }
        @JavascriptInterface public String edit(int n, int a, int z, String old, String text) { return core.edit(n, a, z, old, text); }
        @JavascriptInterface public String insert(int n, int after, String text) { return core.insert(n, after, text); }
        @JavascriptInterface public String tick(int n, int line) { return core.tick(n, line); }
        @JavascriptInterface public String step(int n, boolean back) { return core.step(n, back); }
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
        @JavascriptInterface public String talk(int a, int z) { return talk.begin(a, z); }
        @JavascriptInterface public String ask(String text, String who, String focus, String part) { return talk.ask(text, who, focus, part); }
        @JavascriptInterface public String hush() { return talk.hush(); }
        @JavascriptInterface public String keep() { return talk.keep(); }
        @JavascriptInterface public String where() { return talk.where(); }
        @JavascriptInterface public void models() { names(); }
        @JavascriptInterface public boolean fresh() { return talk.fresh(); }
        @JavascriptInterface public String now() { return talk.text(); }
        @JavascriptInterface public boolean account() { return account.ready(); }
        @JavascriptInterface public String email() { return account.email(); }
        @JavascriptInterface public void signIn(boolean other) { Main.this.signIn(other); }
        @JavascriptInterface public void signOut() { Main.this.signOut(); }
        @JavascriptInterface public boolean ears() { return voice.can(); }
        @JavascriptInterface public void listen(final String lang, final int n) { hand.post(new Runnable() { @Override public void run() { voice.listen(lang, n); } }); }
        @JavascriptInterface public void deaf() { hand.post(new Runnable() { @Override public void run() { voice.deaf(); } }); }
        @JavascriptInterface public void speak(final String text, final String lang, final int n) { hand.post(new Runnable() { @Override public void run() { voice.speak(text, lang, n); } }); }
        @JavascriptInterface public void voices(final String lang) { hand.post(new Runnable() { @Override public void run() { voice.voices(lang); } }); }
        @JavascriptInterface public void more(final String lang) { hand.post(new Runnable() { @Override public void run() { voice.more(lang); } }); }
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

        @JavascriptInterface public void copy(final String text) { hand.post(new Runnable() { @Override public void run() { getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("Inkwell", text)); } }); }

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
    /** Adds Talk to what Android offers for marked words. */
    private static final class Page extends WebView {
        private static final int TALK = 0x7d1;
        Page(Context c) { super(c); }

        @Override public ActionMode startActionMode(final ActionMode.Callback own, int type) {
            if (type != ActionMode.TYPE_FLOATING || !core.has() || core.get("talk.off").equals("1")) return super.startActionMode(own, type);
            return super.startActionMode(new ActionMode.Callback2() {
                @Override public boolean onCreateActionMode(ActionMode m, Menu l) { return own.onCreateActionMode(m, l); }
                @Override public boolean onPrepareActionMode(ActionMode m, Menu l) {
                    boolean other = own.onPrepareActionMode(m, l);
                    if (l.findItem(TALK) != null) return other;
                    l.add(Menu.NONE, TALK, 0, "Talk").setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS);
                    return true;
                }
                @Override public boolean onActionItemClicked(ActionMode m, MenuItem i) {
                    if (i.getItemId() != TALK) return own.onActionItemClicked(m, i);
                    OUT.event("mark", "null");  // the page unmarks the words, and that closes the menu
                    return true;
                }
                @Override public void onDestroyActionMode(ActionMode m) { own.onDestroyActionMode(m); }
                @Override public void onGetContentRect(ActionMode m, View v, Rect r) { if (own instanceof ActionMode.Callback2) ((ActionMode.Callback2) own).onGetContentRect(m, v, r); else super.onGetContentRect(m, v, r); }
            }, type);
        }
    }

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
            } catch (IOException | RuntimeException e) { Log.w("Inkwell", "not served: " + p, e); }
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

        @Override public Core.Info make(String folder, String in, String name, boolean dir) throws IOException {
            Uri tree = Uri.parse(folder), up = in.isEmpty() ? DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree)) : Uri.parse(in);
            try {
                Uri u = DocumentsContract.createDocument(cr, up, dir ? DocumentsContract.Document.MIME_TYPE_DIR : "text/markdown", name);
                if (u == null) throw new IOException("this folder does not take new files");
                return info(u.toString());
            } catch (IllegalArgumentException | IllegalStateException | UnsupportedOperationException e) { throw new IOException("this folder does not take new files"); }
        }

        @Override public Core.Info rename(String id, String name) throws IOException {
            try {
                String was = info(id).name;
                Uri u = DocumentsContract.renameDocument(cr, Uri.parse(id), name);
                Core.Info n = info(u == null ? id : u.toString());
                if (n.name.equals(name) || !was.equalsIgnoreCase(name)) return n;
                // only capitals were to change: the device's own storage finds "Idea.md" taken by idea.md itself, and makes it "Idea (1).md". Now the name is free
                try { u = DocumentsContract.renameDocument(cr, Uri.parse(n.id), name); return info(u == null ? n.id : u.toString()); } catch (IOException | RuntimeException e) { return n; }
            } catch (IllegalArgumentException | IllegalStateException | UnsupportedOperationException e) { throw new IOException("Android does not allow another name here"); }
        }

        @Override public void delete(String id) throws IOException {
            try {
                if (!DocumentsContract.deleteDocument(cr, Uri.parse(id))) throw new IOException("Android refused");
            } catch (IllegalArgumentException | IllegalStateException | UnsupportedOperationException e) { throw new IOException("Android does not allow it here"); }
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
                        if (DocumentsContract.Document.MIME_TYPE_DIR.equals(c.getString(2))) {
                            todo.add(new String[]{id, d[1] + name + "/"});
                            out.add(new Core.Info(DocumentsContract.buildDocumentUriUsingTree(tree, id).toString(), name, d[1] + name + "/", 0, 0, true));
                        }
                        else out.add(new Core.Info(DocumentsContract.buildDocumentUriUsingTree(tree, id).toString(), name, d[1] + name, c.getLong(3), c.getLong(4), (c.getLong(5) & DocumentsContract.Document.FLAG_SUPPORTS_WRITE) != 0));
                    }
                } catch (IllegalArgumentException e) { if (d[1].isEmpty()) throw new FileNotFoundException(); }
            }
            return out;
        }
    }
}
