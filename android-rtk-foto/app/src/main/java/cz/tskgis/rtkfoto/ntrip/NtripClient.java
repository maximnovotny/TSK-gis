package cz.tskgis.rtkfoto.ntrip;

import android.util.Log;

import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.Base64;

/**
 * NTRIP client: connects to the caster/mountpoint, authenticates, streams RTCM
 * corrections to a listener and periodically pushes the receiver's GGA position
 * (required by VRS / iMAX / nearest-base mountpoints). Reconnects automatically.
 */
public class NtripClient {

    public interface Listener {
        void onRtcm(byte[] data, int len);
        void onConnected();
        void onDisconnected(String note);
    }

    private final String host, mountpoint, auth;
    private final int port;
    private final Listener listener;

    private volatile boolean running;
    private volatile String latestGga;
    private Thread thread;
    private Socket socket;

    public NtripClient(String host, int port, String user, String pass, String mountpoint, Listener l) {
        this.host = host;
        this.port = port;
        this.mountpoint = mountpoint;
        this.listener = l;
        this.auth = Base64.getEncoder().encodeToString((user + ":" + pass).getBytes(StandardCharsets.UTF_8));
    }

    public void updateGga(String gga) { if (gga != null && gga.startsWith("$")) latestGga = gga.trim(); }

    public void start() {
        if (running) return;
        running = true;
        thread = new Thread(this::run, "ntrip-client");
        thread.start();
    }

    public void stop() {
        running = false;
        closeSocket();
        if (thread != null) thread.interrupt();
    }

    public boolean isRunning() { return running; }

    // VRS casters (CZEPOS/Trimble) drop a client that doesn't send its position
    // often enough, so keep GGA flowing at ~1 Hz and reconnect fast on any drop.
    private static final long GGA_INTERVAL_MS = 1000;
    private static final long RTCM_WATCHDOG_MS = 20000;

    private void run() {
        int backoff = 500;
        boolean first = true;
        while (running) {
            try {
                connectOnce();
                backoff = 500; // reset on clean session
            } catch (Exception e) {
                String m = e.getMessage();
                if (m == null || m.equals(host) || m.isEmpty()) m = "spojení přerušeno, obnovuji…";
                if (listener != null) listener.onDisconnected(m);
            }
            if (!running) break;
            if (!first) cz.tskgis.rtkfoto.core.Diag.reconnects++;
            first = false;
            sleep(backoff);
            backoff = Math.min(backoff + 750, 5000); // fast first retry, gentle cap — RTK needs continuity
        }
    }

    private void connectOnce() throws Exception {
        closeSocket();
        socket = new Socket();
        socket.connect(new InetSocketAddress(host, port), 12000);
        socket.setSoTimeout(1000);
        OutputStream out = socket.getOutputStream();
        InputStream in = socket.getInputStream();

        String req = "GET /" + mountpoint + " HTTP/1.1\r\n" +
                "Host: " + host + ":" + port + "\r\n" +
                "Ntrip-Version: Ntrip/2.0\r\n" +
                "User-Agent: NTRIP GeoFotoRTK/1.0\r\n" +
                "Authorization: Basic " + auth + "\r\n" +
                "Accept: */*\r\n" +
                "Connection: close\r\n\r\n";
        out.write(req.getBytes(StandardCharsets.US_ASCII));
        out.flush();

        // read the response header line(s)
        String header = readHeader(in);
        String up = header.toUpperCase();
        if (up.contains("401") || up.contains("UNAUTHORIZED")) {
            if (listener != null) listener.onDisconnected("Neplatné jméno nebo heslo (401).");
            running = false; return;
        }
        if (up.startsWith("SOURCETABLE")) {
            if (listener != null) listener.onDisconnected("Neplatný mountpoint: " + mountpoint);
            running = false; return;
        }
        boolean ok = up.contains("200 OK") || up.startsWith("ICY 200");
        if (!ok) {
            if (listener != null) listener.onDisconnected("Caster odmítl spojení.");
            return; // retry
        }

        if (listener != null) listener.onConnected();

        // push initial GGA (for VRS); then stream RTCM, resending GGA at ~1 Hz
        if (latestGga != null) writeLine(out, latestGga);
        long lastGga = System.currentTimeMillis();
        long lastRtcm = System.currentTimeMillis(); // watchdog grace from connect
        byte[] buf = new byte[4096];
        while (running) {
            try {
                int n = in.read(buf);
                if (n < 0) throw new Exception("Spojení ukončeno serverem");
                if (n > 0) {
                    lastRtcm = System.currentTimeMillis();
                    if (listener != null) listener.onRtcm(buf, n);
                }
            } catch (SocketTimeoutException te) {
                // no data this second — fall through to keepalive / watchdog
            }
            long now = System.currentTimeMillis();
            if (now - lastGga >= GGA_INTERVAL_MS && latestGga != null) {
                writeLine(out, latestGga); // failure throws -> reconnect
                lastGga = now;
            }
            if (now - lastRtcm > RTCM_WATCHDOG_MS) {
                throw new Exception("žádné korekce " + (RTCM_WATCHDOG_MS / 1000) + " s, obnovuji spojení");
            }
        }
    }

    private static String readHeader(InputStream in) throws Exception {
        StringBuilder sb = new StringBuilder();
        long start = System.currentTimeMillis();
        while (System.currentTimeMillis() - start < 12000) {
            int b;
            try { b = in.read(); } catch (SocketTimeoutException te) { continue; }
            if (b < 0) break;
            sb.append((char) b);
            int len = sb.length();
            if (len >= 4 && sb.charAt(len - 1) == '\n' && sb.charAt(len - 2) == '\r'
                    && sb.charAt(len - 3) == '\n' && sb.charAt(len - 4) == '\r') break;
            if (len >= 2 && sb.charAt(len - 1) == '\n' && sb.charAt(len - 2) == '\n') break;
            if (len > 4096) break;
        }
        return sb.toString();
    }

    private static void writeLine(OutputStream out, String line) throws Exception {
        out.write((line + "\r\n").getBytes(StandardCharsets.US_ASCII));
        out.flush();
    }

    private void closeSocket() {
        if (socket != null) { try { socket.close(); } catch (Exception ignore) {} socket = null; }
    }

    private static void sleep(long ms) { try { Thread.sleep(ms); } catch (InterruptedException ignore) {} }
}
