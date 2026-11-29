package cz.tskgis.rtkfoto.ntrip;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

/** Fetches and parses the NTRIP sourcetable (the list of mountpoints). */
public class NtripSourcetable {

    public interface Callback {
        void onResult(List<Mountpoint> mounts);
        void onError(String message);
    }

    /** Runs on a background thread, posts result/error (caller marshals to UI). */
    public static void fetch(final String host, final int port,
                             final String user, final String pass, final Callback cb) {
        new Thread(() -> {
            Socket socket = null;
            try {
                socket = new Socket();
                socket.connect(new InetSocketAddress(host, port), 12000);
                socket.setSoTimeout(12000);
                OutputStream out = socket.getOutputStream();
                StringBuilder req = new StringBuilder();
                req.append("GET / HTTP/1.0\r\n");
                req.append("Host: ").append(host).append(":").append(port).append("\r\n");
                req.append("User-Agent: NTRIP GeoFotoRTK/1.0\r\n");
                if (user != null && !user.isEmpty()) {
                    String token = Base64.getEncoder().encodeToString((user + ":" + pass).getBytes(StandardCharsets.UTF_8));
                    req.append("Authorization: Basic ").append(token).append("\r\n");
                }
                req.append("Accept: */*\r\n");
                req.append("Connection: close\r\n\r\n");
                out.write(req.toString().getBytes(StandardCharsets.US_ASCII));
                out.flush();

                ByteArrayOutputStream bos = new ByteArrayOutputStream();
                InputStream in = socket.getInputStream();
                byte[] buf = new byte[4096];
                int n;
                while ((n = in.read(buf)) > 0) {
                    bos.write(buf, 0, n);
                    if (bos.size() > 2_000_000) break;
                }
                String text = new String(bos.toByteArray(), StandardCharsets.UTF_8);
                List<Mountpoint> mounts = parse(text);
                if (mounts.isEmpty() && text.toLowerCase().contains("401")) {
                    cb.onError("Neplatné jméno nebo heslo (401).");
                } else if (mounts.isEmpty()) {
                    cb.onError("Server nevrátil žádné mountpointy.");
                } else {
                    cb.onResult(mounts);
                }
            } catch (Exception e) {
                cb.onError("Nelze se připojit k serveru: " + e.getMessage());
            } finally {
                if (socket != null) try { socket.close(); } catch (Exception ignore) {}
            }
        }, "ntrip-sourcetable").start();
    }

    private static List<Mountpoint> parse(String text) {
        List<Mountpoint> out = new ArrayList<>();
        for (String line : text.split("\r\n|\n")) {
            if (!line.startsWith("STR;")) continue;
            String[] f = line.split(";", -1);
            if (f.length < 2) continue;
            String name = f[1];
            String format = f.length > 3 ? f[3] : "";
            String nav = f.length > 6 ? f[6] : "";
            if (!name.isEmpty()) out.add(new Mountpoint(name, format, nav));
        }
        return out;
    }
}
