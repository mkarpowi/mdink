package io.github.mkarpowi.mdink;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.ConnectException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * The connection to mdink-talk in Termux. It never leaves the device. Any app here could be listening in its place, so before a word
 * of the document is sent, each side proves that it knows the code, without saying it.
 */
final class Pipe implements Talk.Wire {
    static final int PORT = 8418;

    static Talk.Dial dial(final int port) {
        return new Talk.Dial() { @Override public Talk.Wire open(String code, Talk.Ear ear) throws IOException { return new Pipe(port, code, ear); } };
    }

    private final Socket s = new Socket();
    private final InputStream in;
    private final List<String> agents = new ArrayList<>();
    private volatile boolean dead;

    private Pipe(int port, String code, final Talk.Ear ear) throws IOException {
        boolean fine = false;
        try {
            s.connect(new InetSocketAddress(InetAddress.getByAddress(new byte[]{127, 0, 0, 1}), port), 3000);
            s.setTcpNoDelay(true);
            s.setSoTimeout(6000);
            in = new BufferedInputStream(s.getInputStream());
            byte[] r = new byte[16];
            new SecureRandom().nextBytes(r);
            String mine = hex(r);
            send(Json.of("mdink", 1, "nonce", mine));
            Map<String, Object> m = line(4096);
            String theirs = String.valueOf(m.get("nonce"));
            if (theirs.length() < 16 || theirs.equals(mine) || !MessageDigest.isEqual(proof(code, "helper", mine, theirs).getBytes(StandardCharsets.UTF_8), String.valueOf(m.get("proof")).getBytes(StandardCharsets.UTF_8)))
                throw new Talk.Refused("The code does not fit. Run mdink-talk in Termux again");
            send(Json.of("proof", proof(code, "mdink", theirs, mine)));
            Object l = line(65536).get("agents");
            if (l instanceof List) for (Object x : (List<?>) l) agents.add(String.valueOf(x));
            s.setSoTimeout(0);
            fine = true;
        } catch (ConnectException e) { throw new IOException("mdink-talk is not running. Start it in Termux", e);
        } catch (SocketTimeoutException e) { throw new IOException("mdink-talk does not answer. Start it again in Termux", e);
        } catch (IllegalArgumentException e) { throw new IOException("Something other than mdink-talk answers here", e);
        } finally { if (!fine) close(); }
        Thread t = new Thread("talk") { @Override public void run() {
            try { while (true) ear.hear(line(1 << 26)); } catch (IOException | RuntimeException e) { /* it is over */ }
            close();
            ear.gone();
        } };
        t.setDaemon(true);
        t.start();
    }

    static String proof(String code, String who, String one, String two) throws IOException {
        try {
            Mac m = Mac.getInstance("HmacSHA256");
            m.init(new SecretKeySpec(code.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return hex(m.doFinal((who + " " + one + " " + two).getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) { throw new IOException(e); }
    }

    private static String hex(byte[] b) {
        StringBuilder s = new StringBuilder();
        for (byte x : b) s.append(Character.forDigit(x >> 4 & 15, 16)).append(Character.forDigit(x & 15, 16));
        return s.toString();
    }

    private Map<String, Object> line(int most) throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        for (int c; (c = in.read()) != '\n'; b.write(c)) if (c < 0 || b.size() >= most) throw new IOException("mdink-talk has hung up");
        return Json.read(new String(b.toByteArray(), StandardCharsets.UTF_8));
    }

    @Override public synchronized void send(String json) throws IOException {
        s.getOutputStream().write((json + "\n").getBytes(StandardCharsets.UTF_8));
    }

    @Override public List<String> agents() { return Collections.unmodifiableList(agents); }
    @Override public boolean dead() { return dead; }
    @Override public void close() { dead = true; try { s.close(); } catch (IOException e) { /* closed enough */ } }
}
