package cz.privatni.prohlizec;

import android.content.Context;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * Blokování reklam podle seznamu domén (formát hosts, zdroj StevenBlack/hosts).
 * Blokuje se doména i všechny její subdomény: "ads.example.com" v seznamu
 * zablokuje i "x.ads.example.com".
 */
final class AdBlocker {

    static final String SOURCE_URL =
            "https://raw.githubusercontent.com/StevenBlack/hosts/master/hosts";

    private static final String FILE_NAME = "blocklist.txt";

    /** Domény, které se nikdy neblokují celé, i kdyby se objevily v seznamu. */
    private static final Set<String> NEVER_BLOCK = new HashSet<>(Arrays.asList(
            "google.com", "google.cz", "gstatic.com", "googleapis.com", "googleusercontent.com",
            "youtube.com", "ytimg.com", "facebook.com", "fbcdn.net", "instagram.com",
            "twitter.com", "x.com", "twimg.com", "microsoft.com", "apple.com", "icloud.com",
            "amazonaws.com", "cloudfront.net", "akamaihd.net", "akamaized.net", "azureedge.net",
            "cloudflare.com", "jsdelivr.net", "github.io", "githubusercontent.com",
            "wikipedia.org", "wikimedia.org", "seznam.cz", "szn.cz", "idnes.cz", "novinky.cz"));

    private static final Set<String> NOT_DOMAINS = new HashSet<>(Arrays.asList(
            "0.0.0.0", "localhost", "localhost.localdomain", "local", "broadcasthost",
            "ip6-localhost", "ip6-loopback"));

    private static volatile Set<String> domains = Collections.emptySet();
    private static boolean loadStarted;

    private AdBlocker() {
    }

    /** Načte seznam na pozadí (jednou za běh procesu). */
    static synchronized void load(Context ctx) {
        if (loadStarted) return;
        loadStarted = true;
        final Context app = ctx.getApplicationContext();
        Thread t = new Thread(() -> {
            try (InputStream in = open(app)) {
                domains = readPlain(in);
            } catch (IOException ignored) {
                // Bez seznamu prohlížeč funguje dál, jen neblokuje.
            }
        }, "adblock-load");
        t.setPriority(Thread.NORM_PRIORITY - 1);
        t.start();
    }

    static int size() {
        return domains.size();
    }

    /** Volá se z vlákna WebView pro každý požadavek, musí být rychlé. */
    static boolean isBlocked(String host) {
        if (host == null || host.isEmpty()) return false;
        Set<String> d = domains;
        if (d.isEmpty()) return false;
        String h = host.toLowerCase(Locale.ROOT);
        if (h.endsWith(".")) h = h.substring(0, h.length() - 1);
        while (true) {
            if (d.contains(h)) return true;
            int dot = h.indexOf('.');
            // Skončit u domény druhého řádu (example.com), TLD samotnou nekontrolujeme.
            if (dot < 0 || h.indexOf('.', dot + 1) < 0) return false;
            h = h.substring(dot + 1);
        }
    }

    /** Stáhne aktuální seznam z internetu, uloží ho a hned začne používat. */
    static int update(Context ctx) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(SOURCE_URL).openConnection();
        c.setConnectTimeout(15000);
        c.setReadTimeout(30000);
        c.setUseCaches(false);
        Set<String> set = new HashSet<>(131072);
        try {
            int code = c.getResponseCode();
            if (code != HttpURLConnection.HTTP_OK) throw new IOException("HTTP " + code);
            try (BufferedReader r = new BufferedReader(
                    new InputStreamReader(c.getInputStream(), StandardCharsets.UTF_8), 65536)) {
                String line;
                while ((line = r.readLine()) != null) parseHostsLine(line, set);
            }
        } finally {
            c.disconnect();
        }
        if (set.size() < 1000) throw new IOException("seznam je podezřele krátký");
        set.removeAll(NEVER_BLOCK);

        File dir = ctx.getFilesDir();
        File tmp = new File(dir, FILE_NAME + ".tmp");
        try (BufferedWriter w = new BufferedWriter(
                new OutputStreamWriter(new FileOutputStream(tmp), StandardCharsets.UTF_8), 65536)) {
            for (String s : set) {
                w.write(s);
                w.write('\n');
            }
        }
        File target = new File(dir, FILE_NAME);
        if (!tmp.renameTo(target)) {
            //noinspection ResultOfMethodCallIgnored
            tmp.delete();
            throw new IOException("nelze uložit seznam");
        }
        domains = set;
        return set.size();
    }

    private static InputStream open(Context ctx) throws IOException {
        File f = new File(ctx.getFilesDir(), FILE_NAME);
        if (f.isFile() && f.length() > 0) return new FileInputStream(f);
        return ctx.getAssets().open(FILE_NAME);
    }

    private static Set<String> readPlain(InputStream in) throws IOException {
        Set<String> set = new HashSet<>(131072);
        try (BufferedReader r = new BufferedReader(
                new InputStreamReader(in, StandardCharsets.UTF_8), 65536)) {
            String line;
            while ((line = r.readLine()) != null) {
                line = line.trim();
                if (!line.isEmpty() && line.charAt(0) != '#') set.add(line.toLowerCase(Locale.ROOT));
            }
        }
        set.removeAll(NEVER_BLOCK);
        return set;
    }

    private static void parseHostsLine(String line, Set<String> out) {
        int hash = line.indexOf('#');
        if (hash >= 0) line = line.substring(0, hash);
        line = line.trim();
        if (line.isEmpty()) return;
        String[] p = line.split("\\s+");
        if (p.length < 2) return;
        if (!p[0].equals("0.0.0.0") && !p[0].equals("127.0.0.1")) return;
        for (int i = 1; i < p.length; i++) {
            String d = p[i].toLowerCase(Locale.ROOT);
            if (d.indexOf('.') > 0 && !NOT_DOMAINS.contains(d)) out.add(d);
        }
    }
}
