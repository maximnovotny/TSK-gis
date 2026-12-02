package cz.tskgis.rtkfoto.ntrip;

import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Locale;

import cz.tskgis.rtkfoto.core.Diag;

/**
 * Standalone NTRIP connectivity test — connects, authenticates, sends one GGA
 * and measures whether RTCM corrections stream back. Isolates the RTK-login /
 * mountpoint side from the USB side so problems can be pinpointed.
 */
public class NtripTest {

    public interface Callback { void done(boolean ok, String message); }

    public static void run(final String host, final int port, final String user, final String pass,
                           final String mountpoint, final double lat, final double lon, final Callback cb) {
        new Thread(() -> {
            Diag.log("TEST NTRIP: připojuji k " + host + ":" + port + " /" + mountpoint);
            Socket socket = null;
            try {
                socket = new Socket();
                socket.connect(new InetSocketAddress(host, port), 12000);
                socket.setSoTimeout(1500);
                OutputStream out = socket.getOutputStream();
                InputStream in = socket.getInputStream();
                String auth = Base64.getEncoder().encodeToString((user + ":" + pass).getBytes(StandardCharsets.UTF_8));
                String req = "GET /" + mountpoint + " HTTP/1.1\r\n" +
                        "Host: " + host + ":" + port + "\r\n" +
                        "Ntrip-Version: Ntrip/2.0\r\n" +
                        "User-Agent: NTRIP GeoFotoRTK/1.0\r\n" +
                        "Authorization: Basic " + auth + "\r\n" +
                        "Accept: */*\r\nConnection: close\r\n\r\n";
                out.write(req.getBytes(StandardCharsets.US_ASCII));
                out.flush();

                // read response header
                StringBuilder hdr = new StringBuilder();
                long start = System.currentTimeMillis();
                while (System.currentTimeMillis() - start < 6000) {
                    int b;
                    try { b = in.read(); } catch (SocketTimeoutException te) { continue; }
                    if (b < 0) break;
                    hdr.append((char) b);
                    int L = hdr.length();
                    if (L >= 4 && hdr.charAt(L-1)=='\n' && hdr.charAt(L-2)=='\r' && hdr.charAt(L-3)=='\n' && hdr.charAt(L-4)=='\r') break;
                    if (L > 2048) break;
                }
                String head = hdr.toString();
                String up = head.toUpperCase();
                String firstLine = head.split("\r\n", 2)[0];
                Diag.log("TEST NTRIP: odpověď: " + firstLine);

                if (up.contains("401") || up.contains("UNAUTHORIZED")) {
                    finish(cb, false, "Neplatné jméno nebo heslo (401)."); return;
                }
                if (up.startsWith("SOURCETABLE")) {
                    finish(cb, false, "Neplatný mountpoint „" + mountpoint + "“ (server vrátil seznam)."); return;
                }
                if (!(up.contains("200 OK") || up.startsWith("ICY 200"))) {
                    finish(cb, false, "Server odmítl: " + firstLine); return;
                }

                // send GGA (needed by VRS/iMAX), then count bytes for ~6 s
                String gga = buildGga(lat, lon);
                out.write((gga + "\r\n").getBytes(StandardCharsets.US_ASCII));
                out.flush();
                Diag.log("TEST NTRIP: odeslána poloha (GGA " + String.format(Locale.US, "%.5f,%.5f", lat, lon) + ")");

                long total = 0; long t0 = System.currentTimeMillis();
                byte[] buf = new byte[4096];
                while (System.currentTimeMillis() - t0 < 7000) {
                    try {
                        int n = in.read(buf);
                        if (n < 0) break;
                        total += n;
                    } catch (SocketTimeoutException te) { /* keep waiting */ }
                }
                if (total > 0) {
                    finish(cb, true, "OK — korekce tečou (" + total + " B za 7 s). Přihlášení i mountpoint fungují.");
                } else {
                    finish(cb, false, "Připojeno, ale žádné korekce (0 B). Mountpoint možná vyžaduje jinou polohu/typ, nebo nemáte přístup k tomuto bodu.");
                }
            } catch (Exception e) {
                finish(cb, false, "Nelze se připojit: " + e.getMessage());
            } finally {
                if (socket != null) try { socket.close(); } catch (Exception ignore) {}
            }
        }, "ntrip-test").start();
    }

    private static void finish(Callback cb, boolean ok, String msg) {
        Diag.log("TEST NTRIP: " + (ok ? "OK — " : "NEOK — ") + msg);
        if (!ok) Diag.lastError = msg;
        cb.done(ok, msg);
    }

    /** Minimal NMEA GGA with quality=1 for a given WGS84 position. */
    public static String buildGga(double lat, double lon) {
        String time = new java.text.SimpleDateFormat("HHmmss.00", Locale.US).format(new java.util.Date());
        String ns = lat >= 0 ? "N" : "S";
        String ew = lon >= 0 ? "E" : "W";
        String latS = dm(Math.abs(lat), 2);
        String lonS = dm(Math.abs(lon), 3);
        String body = String.format(Locale.US, "GPGGA,%s,%s,%s,%s,%s,1,10,0.9,300.0,M,45.0,M,,",
                time, latS, ns, lonS, ew);
        int cs = 0;
        for (int i = 0; i < body.length(); i++) cs ^= body.charAt(i);
        return "$" + body + "*" + String.format("%02X", cs);
    }

    private static String dm(double deg, int degWidth) {
        int d = (int) Math.floor(deg);
        double m = (deg - d) * 60.0;
        return String.format(Locale.US, "%0" + degWidth + "d%07.4f", d, m);
    }
}
