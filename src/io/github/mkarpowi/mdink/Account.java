package io.github.mkarpowi.mdink;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.math.BigInteger;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.net.URL;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.security.Signature;
import java.security.spec.RSAPublicKeySpec;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

/**
 * The user's ChatGPT account, as OpenAI lets open-source apps use it (developers.openai.com/siwc/token-sharing-open-source): the user signs in on OpenAI's own page in the
 * browser and allows Inkwell to use their plan; the browser comes back to this device alone, at 127.0.0.1. Inkwell sees no password, only keys that OpenAI can take back.
 */
final class Account {
    /** Nobody is signed in, or not any more. */
    static final class Gone extends IOException { Gone(String why) { super(why); } }
    private static final class Quiet extends IOException { }  // nobody waits any more
    /** coming: the user is done in the browser, the rest takes a moment. */
    interface After { void coming(); void in(String email); void not(String why); }

    private static final String PLAN = "chatgpt.tokens.use.direct", SCOPE = "openid profile email offline_access resource.invoke " + PLAN, NEW = "dynamic_agent_client", BACK = "/auth/callback";
    private static final SecureRandom CHANCE = new SecureRandom();

    final String auth, api;
    long patience = 60000;  // while Inkwell is behind the browser, Android may keep it off the network
    private final File file;
    private final Map<String, String> kept = new HashMap<>();  // host, client, sub, email, id, access, until, refresh
    private ServerSocket door;
    private int era, tries;  // which sign-in the keys belong to, and which attempt at one is the last: what comes late from an earlier one is thrown away
    private volatile Map<String, Object> signs;  // the keys that OpenAI signs with, fetched while the user is in the browser
    private final Object renewing = new Object();  // it takes a while, and nobody else should wait for it

    Account(File file, String auth, String api) {
        this.file = file; this.auth = auth; this.api = api;
        try (InputStream i = new FileInputStream(file)) { for (Map.Entry<String, Object> e : Json.read(new String(all(i), StandardCharsets.UTF_8)).entrySet()) kept.put(e.getKey(), String.valueOf(e.getValue())); }
        catch (IOException | RuntimeException e) { /* nobody has signed in yet */ }
    }

    private synchronized String get(String k) { String v = kept.get(k); return v == null ? "" : v; }

    boolean ready() { return !get("refresh").isEmpty(); }

    /** Who is signed in, or was the last time. */
    String email() { return get("email"); }

    private synchronized void save() throws IOException {
        StringBuilder b = new StringBuilder("{");
        for (Map.Entry<String, String> e : kept.entrySet()) if (!e.getValue().isEmpty()) b.append(b.length() > 1 ? "," : "").append(Json.quote(e.getKey())).append(':').append(Json.quote(e.getValue()));
        file.getParentFile().mkdirs();
        File f = new File(file.getPath() + ".new");
        f.delete();
        if (!f.createNewFile() || !f.setReadable(false, false) || !f.setReadable(true, true)) throw new IOException("The account could not be kept");
        try (FileOutputStream o = new FileOutputStream(f)) { o.write(b.append('}').toString().getBytes(StandardCharsets.UTF_8)); o.getFD().sync(); }
        if (!f.renameTo(file)) throw new IOException("The account could not be kept");
    }

    // ---- signing in

    private static String chance(int bytes) { byte[] b = new byte[bytes]; CHANCE.nextBytes(b); return text(b); }
    private static String text(byte[] b) { return Base64.getUrlEncoder().withoutPadding().encodeToString(b); }

    /** Waits for the browser, and gives the address to open in it. other: not the account of the last time. */
    String begin(boolean other, final After after) throws IOException {
        cancel();
        if (get("host").isEmpty()) synchronized (this) { kept.put("host", "urn:uuid:" + UUID.randomUUID()); save(); }
        final ServerSocket s = new ServerSocket(0, 5, InetAddress.getByAddress(new byte[]{127, 0, 0, 1}));
        final int mine;
        synchronized (this) { door = s; mine = tries; }
        final String state = chance(24), nonce = chance(24), proof = chance(48), back = "http://127.0.0.1:" + s.getLocalPort() + BACK, client = other || get("client").isEmpty() ? "" : get("client");
        String hash;
        try { hash = text(MessageDigest.getInstance("SHA-256").digest(proof.getBytes(StandardCharsets.US_ASCII))); } catch (GeneralSecurityException e) { throw new IOException(e); }
        Thread k = new Thread("keys") { @Override public void run() { try { signs = Json.read(get(auth + "/.well-known/jwks.json", "")); } catch (IOException | RuntimeException e) { signs = null; } } };
        k.setDaemon(true);
        k.start();
        Thread t = new Thread("sign-in") { @Override public void run() {
            try (ServerSocket own = s) {
                Map<String, String> q = visit(own, state);
                after.coming();
                if (q.containsKey("error")) throw new IOException(q.get("error").equals("access_denied") ? "You did not allow it, so nothing has changed" : "ChatGPT did not sign you in: " + q.get("error"));
                String named = q.get("client_id"), c = client.isEmpty() ? named : client;
                if (c == null || c.isEmpty() || c.equals(NEW) || named != null && !named.equals(c) || q.get("code") == null) throw new IOException("ChatGPT did not finish signing you in. Try again");
                Map<String, Object> m = patient(false, "grant_type", "authorization_code", "client_id", c, "code", q.get("code"), "code_verifier", proof, "redirect_uri", back, "resource", api);
                Map<String, Object> who = check(String.valueOf(m.get("id_token")), c, nonce);
                if (!client.isEmpty() && !who.get("sub").equals(get("sub"))) throw new IOException("That is another account than the last time. Choose \u201cAnother account\u201d");
                if (!(" " + m.get("scope") + " ").contains(" " + PLAN + " ")) throw new IOException("You did not allow Inkwell to use your ChatGPT plan, so nothing has changed");
                boolean late;
                synchronized (Account.this) {
                    late = mine != tries;
                    if (!late) {
                        era++;
                        kept.put("client", c); kept.put("sub", String.valueOf(who.get("sub"))); kept.put("email", who.get("email") instanceof String ? (String) who.get("email") : ""); kept.put("id", String.valueOf(m.get("id_token")));
                        take(m);
                    }
                }
                if (late) { drop(String.valueOf(m.get("refresh_token")), c); throw new Quiet(); }
                after.in(email());
            } catch (Quiet e) { /* another try has begun, or none is wanted */ }
            catch (Failed e) { if (last(mine)) after.not("ChatGPT did not finish signing you in (" + (e.code.isEmpty() ? e.status : e.code) + "). Try again"); }
            catch (IOException | RuntimeException e) { if (last(mine)) after.not(e instanceof SocketTimeoutException ? "Nobody signed in" : Core.why(e)); }
        } };
        t.setDaemon(true);
        t.start();
        StringBuilder b = new StringBuilder(auth).append("/api/accounts/authorize?client_id=").append(code(client.isEmpty() ? NEW : client));
        if (client.isEmpty()) b.append("&agent_name_hint=Inkwell");
        else { if (!get("id").isEmpty()) b.append("&id_token_hint=").append(code(get("id"))); if (!email().isEmpty()) b.append("&login_hint=").append(code(email())); }
        return b.append("&ext_agent_host_id=").append(code(get("host"))).append("&response_type=code&redirect_uri=").append(code(back)).append("&scope=").append(code(SCOPE)).append("&resource=").append(code(api))
                .append("&state=").append(state).append("&nonce=").append(nonce).append("&code_challenge_method=S256&code_challenge=").append(hash).toString();
    }

    /** Is the user still in the browser, as far as is known? */
    synchronized boolean waiting() { return door != null && !door.isClosed(); }

    private synchronized boolean last(int n) { return n == tries; }

    /** Nobody waits for the browser any more. */
    void cancel() {
        ServerSocket s;
        synchronized (this) { s = door; door = null; tries++; }
        if (s != null) try { s.close(); } catch (IOException e) { /* it is closed */ }
    }

    private static final String PAGE = "<!DOCTYPE html><meta charset=utf-8><meta name=viewport content='width=device-width'><title>Inkwell</title><style>body{font:18px/1.5 sans-serif;text-align:center;padding:20vh 24px;background:#fbf6ea;color:#2b2722}"
            + "a{display:inline-block;margin-top:1em;padding:14px 30px;border-radius:99px;background:#b93d16;color:#fff;text-decoration:none}</style><p>%s</p><a href='mdink://back'>Back to Inkwell</a><script>history.replaceState(null,'','/');location='mdink://back'</script>";

    /** What the browser brings. It may open spare connections and say nothing on them, so each is heard for itself. */
    private static Map<String, String> visit(final ServerSocket s, final String state) throws IOException {
        final AtomicReference<Map<String, String>> got = new AtomicReference<>();
        for (long end = System.nanoTime() + 15 * 60000000000L; ; ) {
            final Socket c;
            try { s.setSoTimeout((int) Math.max(1, (end - System.nanoTime()) / 1000000)); c = s.accept(); }
            catch (SocketTimeoutException e) { throw e; }
            catch (IOException e) { if (!s.isClosed()) continue; if (got.get() != null) return got.get(); throw new Quiet(); }
            Thread t = new Thread("visitor") { @Override public void run() {
                try (Socket mine = c) { Map<String, String> q = greet(mine, state); if (q != null && got.compareAndSet(null, q)) s.close(); } catch (IOException | RuntimeException e) { /* it went away */ }
            } };
            t.setDaemon(true);
            t.start();
        }
    }

    /** Others may knock too: only the one that knows the state is let in. */
    private static Map<String, String> greet(Socket c, String state) throws IOException {
        c.setSoTimeout(30000);
        BufferedReader r = new BufferedReader(new InputStreamReader(c.getInputStream(), StandardCharsets.ISO_8859_1));
        StringBuilder first = new StringBuilder();
        for (int x; (x = r.read()) >= 0 && x != '\n' && first.length() < 16000; ) first.append((char) x);
        if (first.length() == 0) return null;
        for (String l; (l = r.readLine()) != null && !l.isEmpty(); ) { /* its headers say nothing that matters */ }
        String[] w = first.toString().trim().split(" ");
        Map<String, String> q = w.length == 3 && w[0].equals("GET") && w[1].startsWith(BACK + "?") ? form(w[1].substring(BACK.length() + 1)) : new HashMap<String, String>();
        boolean ours = q.get("state") != null && MessageDigest.isEqual(q.get("state").getBytes(StandardCharsets.UTF_8), state.getBytes(StandardCharsets.UTF_8));
        byte[] b = (ours ? PAGE.replace("%s", q.containsKey("error") ? "Nothing has changed." : "Almost done.") : "Nothing here").getBytes(StandardCharsets.UTF_8);
        OutputStream o = c.getOutputStream();
        o.write(("HTTP/1.1 " + (ours ? "200 OK" : "404 Not Found") + "\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: " + b.length + "\r\nCache-Control: no-store\r\nReferrer-Policy: no-referrer\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
        o.write(b);
        o.flush();
        return ours ? q : null;
    }

    private static Map<String, String> form(String s) throws IOException {
        Map<String, String> m = new HashMap<>();
        for (String x : s.split("&")) { int i = x.indexOf('='); if (i > 0) m.put(URLDecoder.decode(x.substring(0, i), "UTF-8"), URLDecoder.decode(x.substring(i + 1), "UTF-8")); }
        return m;
    }

    /** Is this really from OpenAI, for Inkwell, and the answer to this very question? */
    private Map<String, Object> check(String token, String client, String nonce) throws IOException {
        IOException no = new IOException("The answer from ChatGPT could not be trusted, so nothing has changed. Try again");
        String[] p = token.split("\\.");
        if (p.length != 3) throw no;
        try {
            Map<String, Object> head = Json.read(new String(Base64.getUrlDecoder().decode(p[0]), StandardCharsets.UTF_8)), m = Json.read(new String(Base64.getUrlDecoder().decode(p[1]), StandardCharsets.UTF_8));
            boolean good = false;
            if ("RS256".equals(head.get("alg"))) for (Object k : known(head.get("kid"))) {
                Map<?, ?> key = (Map<?, ?>) k;
                if (good || !"RSA".equals(key.get("kty")) || head.get("kid") != null && !head.get("kid").equals(key.get("kid"))) continue;
                Signature s = Signature.getInstance("SHA256withRSA");
                s.initVerify(KeyFactory.getInstance("RSA").generatePublic(new RSAPublicKeySpec(number(key.get("n")), number(key.get("e")))));
                s.update((p[0] + "." + p[1]).getBytes(StandardCharsets.US_ASCII));
                good = s.verify(Base64.getUrlDecoder().decode(p[2]));
            }
            Object aud = m.get("aud");
            if (!good || !auth.equals(m.get("iss")) || !(client.equals(aud) || aud instanceof List && ((List<?>) aud).contains(client)) || !nonce.equals(m.get("nonce")) || !(m.get("sub") instanceof String)
                    || (Double) m.get("exp") * 1000 < System.currentTimeMillis() - 300000) throw no;
            return m;
        } catch (GeneralSecurityException | RuntimeException e) { throw no; }
    }

    private List<?> known(Object kid) throws IOException {
        Map<String, Object> m = signs;
        return (List<?>) (m != null && kid != null && m.toString().contains("kid=" + kid) ? m : patient(true)).get("keys");
    }

    private static BigInteger number(Object s) { return new BigInteger(1, Base64.getUrlDecoder().decode((String) s)); }

    // ---- the keys: one for an hour, and one to get the next

    private synchronized void take(Map<String, Object> m) throws IOException {
        if (!(m.get("access_token") instanceof String)) throw new IOException("ChatGPT gave no access. Try again");
        kept.put("access", (String) m.get("access_token"));
        if (m.get("refresh_token") instanceof String) kept.put("refresh", (String) m.get("refresh_token"));
        kept.put("until", "" + (System.currentTimeMillis() + (m.get("expires_in") instanceof Double ? ((Double) m.get("expires_in")).longValue() : 3600) * 1000));
        save();
    }

    /** A key that is good now. refused: one that was not. */
    String key(String refused) throws IOException { synchronized (renewing) { return renewed(refused); } }

    private String renewed(String refused) throws IOException {
        String r, c;
        int mine;
        synchronized (this) {
            if (!ready()) throw new Gone("Sign in first");
            if (!get("access").isEmpty() && !get("access").equals(refused) && Long.parseLong("0" + get("until")) - 120000 > System.currentTimeMillis()) return get("access");
            r = get("refresh"); c = get("client"); mine = era;
        }
        Map<String, Object> m;
        try { m = post("/api/accounts/oauth/token", "grant_type", "refresh_token", "client_id", c, "refresh_token", r, "resource", api); }
        catch (Failed e) {
            if (!e.code.matches("invalid_grant|invalid_refresh_token|token_expired|refresh_token_(expired|invalidated|reused)")) throw e;
            synchronized (this) { if (mine == era) out(); }
            throw new Gone("Your sign-in has run out. Sign in again");
        }
        synchronized (this) { if (mine == era) { take(m); return get("access"); } }
        drop(String.valueOf(m.get("refresh_token")), c);  // the user has signed out, or in again, meanwhile
        if (ready()) return renewed("");
        throw new Gone("You are signed out");
    }

    /** From here on the keys are gone, whatever is still on its way. */
    private synchronized void out() throws IOException {
        era++;
        for (String k : new String[]{"access", "refresh", "until", "id"}) kept.remove(k);
        try { save(); } catch (IOException e) { if (!file.delete()) throw e; }
    }

    /** Tells OpenAI that a key is not needed any more. */
    private boolean drop(String refresh, String client) {
        try { post("/api/accounts/oauth/revoke", "token", refresh, "token_type_hint", "refresh_token", "client_id", client); return true; } catch (IOException e) { return false; }  // the user can do it there
    }

    /** Signs out, on this device at once and then at OpenAI, which may take a while. here: what is to be done in between. False: OpenAI could not be told. */
    boolean leave(Runnable here) throws IOException {
        String r, c;
        IOException bad = null;
        cancel();
        synchronized (this) { r = get("refresh"); c = get("client"); try { out(); } catch (IOException e) { bad = e; } }
        here.run();
        boolean told = r.isEmpty() || drop(r, c);
        if (bad != null) throw bad;
        return told;
    }

    // ---- over the network

    /** An answer that is a no. */
    static final class Failed extends IOException {
        final int status; final String code;
        Failed(int status, String code, String why) { super(why); this.status = status; this.code = code; }
    }

    static HttpURLConnection open(String url, String key) throws IOException { return open(url, key, 20000); }

    private static HttpURLConnection open(String url, String key, int wait) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(wait); c.setReadTimeout(180000); c.setInstanceFollowRedirects(false); c.setUseCaches(false);
        c.setRequestProperty("User-Agent", "Inkwell");
        if (!key.isEmpty()) c.setRequestProperty("Authorization", "Bearer " + key);
        return c;
    }

    /** Throws what the server has to say, unless it said yes. */
    static void well(HttpURLConnection c) throws IOException {
        int n = c.getResponseCode();
        if (n == 200) return;
        String code = "", why = "";
        try (InputStream i = c.getErrorStream()) {
            Map<String, Object> m = Json.read(i == null ? "{}" : new String(all(i), StandardCharsets.UTF_8));
            Object e = m.get("error"), d = m.get("error_description") == null ? m.get("detail") : m.get("error_description");
            if (e instanceof Map) { code = String.valueOf(((Map<?, ?>) e).get("code")); why = String.valueOf(((Map<?, ?>) e).get("message")); } else if (e != null) code = String.valueOf(e);
            if (why.isEmpty() && d != null) why = String.valueOf(d);
        } catch (RuntimeException e) { /* no JSON, no words */ }
        throw new Failed(n, code, why.isEmpty() ? "ChatGPT answered with " + n : why);
    }

    static String get(String url, String key) throws IOException {
        HttpURLConnection c = open(url, key);
        try { well(c); try (InputStream i = c.getInputStream()) { return new String(all(i), StandardCharsets.UTF_8); } } finally { c.disconnect(); }
    }

    private Map<String, Object> post(String path, String... kv) throws IOException {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < kv.length; i += 2) b.append(i > 0 ? "&" : "").append(kv[i]).append('=').append(code(kv[i + 1]));
        HttpURLConnection c = open(auth + path, "", 5000);  // rather another try than a long one: the network may have been off a moment ago
        try {
            c.setDoOutput(true);
            c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded");
            try (OutputStream o = c.getOutputStream()) { o.write(b.toString().getBytes(StandardCharsets.US_ASCII)); }
            well(c);
            String s;
            try (InputStream i = c.getInputStream()) { s = new String(all(i), StandardCharsets.UTF_8).trim(); }
            return s.isEmpty() ? new HashMap<String, Object>() : Json.read(s);
        } finally { c.disconnect(); }
    }

    /** The keys that OpenAI signs with, or the user's own for a code. */
    private Map<String, Object> patient(boolean signs, String... kv) throws IOException {
        for (long end = System.nanoTime() + patience * 1000000; ; ) {
            try { return signs ? Json.read(get(auth + "/.well-known/jwks.json", "")) : post("/api/accounts/oauth/token", kv); }
            catch (Failed e) { throw e; }
            catch (IOException e) { if (System.nanoTime() > end) throw new IOException("There is no connection to ChatGPT. Try again", e); }
            try { Thread.sleep(300); } catch (InterruptedException e) { throw new IOException("Stopped"); }
        }
    }

    private static String code(String s) throws IOException { return URLEncoder.encode(s, "UTF-8"); }

    private static byte[] all(InputStream i) throws IOException {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        byte[] b = new byte[16384];
        for (int n; (n = i.read(b)) > 0; ) { o.write(b, 0, n); if (o.size() > 8000000) throw new IOException("Too long an answer"); }
        return o.toByteArray();
    }
}
