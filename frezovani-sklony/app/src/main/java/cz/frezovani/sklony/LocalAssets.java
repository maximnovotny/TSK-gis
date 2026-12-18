package cz.frezovani.sklony;

import android.content.Context;
import android.webkit.WebResourceResponse;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/**
 * Knihovna mapy (Leaflet) přibalená v aplikaci: mapa se otevře i bez přístupu na unpkg.com.
 * Z internetu se pak stahují jen mapové dlaždice.
 */
final class LocalAssets {
    private LocalAssets() {}

    /** Adresa, pod kterou se stránky map v aplikaci tváří (doména neexistuje, nic se na ni neposílá). */
    static final String BASE = "https://sklony.local/";
    private static final String LOCAL = BASE + "leaflet/";
    /** Odkud Leaflet načítá exportovaný protokol; v aplikaci se podstrčí přibalená kopie. */
    private static final String UNPKG = "https://unpkg.com/leaflet@1.9.4/dist/";

    private static final String[][] FILES = {
            {"leaflet.js", "application/javascript"},
            {"leaflet.css", "text/css"},
            {"images/layers.png", "image/png"},
            {"images/layers-2x.png", "image/png"},
    };

    /** Odpověď pro WebView, nebo null = načíst normálně z internetu. */
    static WebResourceResponse intercept(Context c, String url) {
        if (url == null) return null;
        String name;
        if (url.startsWith(LOCAL)) name = url.substring(LOCAL.length());
        else if (url.startsWith(UNPKG)) name = url.substring(UNPKG.length());
        else if (url.startsWith(BASE)) return notFound();
        else return null;
        int q = name.indexOf('?');
        if (q >= 0) name = name.substring(0, q);
        for (String[] f : FILES) {
            if (!f[0].equals(name)) continue;
            try {
                InputStream in = c.getAssets().open("leaflet/" + name);
                boolean text = !f[1].startsWith("image/");
                return new WebResourceResponse(f[1], text ? "utf-8" : null, 200, "OK", headers(), in);
            } catch (IOException e) {
                return notFound();
            }
        }
        return url.startsWith(UNPKG) ? null : notFound();
    }

    private static Map<String, String> headers() {
        Map<String, String> h = new HashMap<>();
        // Protokol načítá Leaflet s atributem crossorigin, bez tohoto záhlaví by ho prohlížeč odmítl.
        h.put("Access-Control-Allow-Origin", "*");
        h.put("Cache-Control", "no-cache");
        return h;
    }

    private static WebResourceResponse notFound() {
        return new WebResourceResponse("text/plain", "utf-8", 404, "Not Found", headers(),
                new ByteArrayInputStream(new byte[0]));
    }

    static String text(Context c, String asset) throws IOException {
        try (InputStream in = c.getAssets().open(asset)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            return out.toString(StandardCharsets.UTF_8.name());
        }
    }
}
