package cz.privatni.prohlizec;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/** Jednoduché HTTP požadavky se stejnými hlavičkami, jaké posílá prohlížeč. */
final class HttpUtil {

    interface Cookies {
        String forUrl(String url);
    }

    /** Hlavičky, se kterými se stránka k videu dostala (bez nich servery často odmítají). */
    static final class Ctx {
        final String userAgent;
        final String referer;
        final Cookies cookies;

        Ctx(String userAgent, String referer, Cookies cookies) {
            this.userAgent = userAgent;
            this.referer = referer;
            this.cookies = cookies;
        }
    }

    static final class Text {
        final String url;
        final String body;

        Text(String url, String body) {
            this.url = url;
            this.body = body;
        }
    }

    static final class Probe {
        final String contentType;
        final long length;

        Probe(String contentType, long length) {
            this.contentType = contentType;
            this.length = length;
        }
    }

    static final class HttpException extends IOException {
        final int code;

        HttpException(int code) {
            super("server odpověděl chybou " + code);
            this.code = code;
        }
    }

    private static final int MAX_REDIRECTS = 6;

    private HttpUtil() {
    }

    /** Otevře spojení a projde přesměrování (i z http na https, což Java sama neudělá). */
    static HttpURLConnection open(String url, Ctx ctx, String range) throws IOException {
        String current = url;
        for (int i = 0; i <= MAX_REDIRECTS; i++) {
            HttpURLConnection c = (HttpURLConnection) new URL(current).openConnection();
            c.setInstanceFollowRedirects(false);
            c.setConnectTimeout(15000);
            c.setReadTimeout(30000);
            c.setUseCaches(false);
            c.setRequestProperty("Accept-Encoding", "identity");
            if (ctx.userAgent != null) c.setRequestProperty("User-Agent", ctx.userAgent);
            if (ctx.referer != null && ctx.referer.startsWith("http")) {
                c.setRequestProperty("Referer", ctx.referer);
            }
            if (ctx.cookies != null) {
                String ck = ctx.cookies.forUrl(current);
                if (ck != null && !ck.isEmpty()) c.setRequestProperty("Cookie", ck);
            }
            if (range != null) c.setRequestProperty("Range", range);
            int code = c.getResponseCode();
            if (code >= 300 && code < 400 && code != 304) {
                String loc = c.getHeaderField("Location");
                c.disconnect();
                if (loc == null) throw new IOException("přesměrování bez cíle");
                current = new URL(new URL(current), loc).toString();
                continue;
            }
            return c;
        }
        throw new IOException("příliš mnoho přesměrování");
    }

    /** Stáhne textový soubor (playlist). Vrací i konečnou adresu po přesměrování. */
    static Text getText(String url, Ctx ctx, int maxBytes) throws IOException {
        HttpURLConnection c = open(url, ctx, null);
        try {
            int code = c.getResponseCode();
            if (code != HttpURLConnection.HTTP_OK) throw new HttpException(code);
            byte[] body = readAll(c.getInputStream(), -1, maxBytes);
            return new Text(c.getURL().toString(), new String(body, StandardCharsets.UTF_8));
        } finally {
            c.disconnect();
        }
    }

    /** Zjistí typ a velikost souboru, aniž by se celý stahoval. */
    static Probe probe(String url, Ctx ctx) throws IOException {
        HttpURLConnection c = open(url, ctx, "bytes=0-0");
        try {
            int code = c.getResponseCode();
            long len = -1;
            if (code == HttpURLConnection.HTTP_PARTIAL) {
                String cr = c.getHeaderField("Content-Range"); // bytes 0-0/12345
                if (cr != null) {
                    int slash = cr.lastIndexOf('/');
                    if (slash >= 0) {
                        try {
                            len = Long.parseLong(cr.substring(slash + 1).trim());
                        } catch (NumberFormatException ignored) {
                            // velikost neznámá ("*")
                        }
                    }
                }
            } else if (code == HttpURLConnection.HTTP_OK) {
                len = c.getContentLengthLong();
            } else {
                throw new HttpException(code);
            }
            String type = c.getContentType();
            return new Probe(type == null ? "" : type.toLowerCase(java.util.Locale.ROOT), len);
        } finally {
            c.disconnect();
        }
    }

    /** Stáhne celý soubor nebo jeho část (offset/length &lt; 0 = celý). */
    static byte[] getBytes(String url, Ctx ctx, long offset, long length) throws IOException {
        boolean ranged = offset >= 0 && length > 0;
        String range = ranged ? "bytes=" + offset + "-" + (offset + length - 1) : null;
        HttpURLConnection c = open(url, ctx, range);
        try {
            int code = c.getResponseCode();
            InputStream in;
            if (code == HttpURLConnection.HTTP_PARTIAL) {
                in = c.getInputStream();
            } else if (code == HttpURLConnection.HTTP_OK) {
                in = c.getInputStream();
                if (ranged) {
                    // Server rozsah ignoroval a poslal celý soubor: vystřihnout si ho sami.
                    long skipped = 0;
                    while (skipped < offset) {
                        long s = in.skip(offset - skipped);
                        if (s <= 0) {
                            if (in.read() < 0) throw new IOException("soubor je kratší, než má být");
                            s = 1;
                        }
                        skipped += s;
                    }
                    return readAll(in, length, Integer.MAX_VALUE);
                }
            } else {
                throw new HttpException(code);
            }
            long expected = ranged ? length : c.getContentLengthLong();
            return readAll(in, expected, Integer.MAX_VALUE);
        } finally {
            c.disconnect();
        }
    }

    private static byte[] readAll(InputStream in, long expected, int max) throws IOException {
        int initial = expected > 0 && expected < (64 << 20) ? (int) expected : 1 << 16;
        ByteArrayOutputStream out = new ByteArrayOutputStream(initial);
        byte[] buf = new byte[1 << 16];
        long limit = expected > 0 ? expected : Long.MAX_VALUE;
        long total = 0;
        try (InputStream is = in) {
            int r;
            while (total < limit && (r = is.read(buf, 0, (int) Math.min(buf.length, limit - total))) > 0) {
                out.write(buf, 0, r);
                total += r;
                if (total > max) throw new IOException("odpověď je příliš velká");
            }
        }
        return out.toByteArray();
    }
}
