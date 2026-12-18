package cz.privatni.prohlizec;

import java.io.IOException;
import java.net.MalformedURLException;
import java.net.URL;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Rozbor HLS playlistu (.m3u8): hlavní seznam kvalit nebo seznam částí videa. */
final class HlsPlaylist {

    static final class Variant {
        String url;
        long bandwidth;
        int width;
        int height;
        String audioGroup;
    }

    static final class Rendition {
        String url;
        String name;
        boolean isDefault;
    }

    static final class Segment {
        String url;
        long offset = -1;
        long length = -1;
        double duration;
    }

    /** true = hlavní playlist se seznamem kvalit, false = seznam částí. */
    boolean master;
    final List<Variant> variants = new ArrayList<>();
    final Map<String, List<Rendition>> audioGroups = new HashMap<>();

    final List<Segment> segments = new ArrayList<>();
    Segment init;
    /** Šifrované nebo DRM chráněné video, to se nestahuje. */
    boolean encrypted;
    /** Živé vysílání bez konce. */
    boolean live;
    double duration;

    /** Adresa samostatné zvukové stopy pro danou kvalitu, nebo null (zvuk je ve videu). */
    String audioUrlFor(Variant v) {
        if (v.audioGroup == null) return null;
        List<Rendition> list = audioGroups.get(v.audioGroup);
        if (list == null) return null;
        for (Rendition r : list) if (r.isDefault && r.url != null) return r.url;
        for (Rendition r : list) if (r.url != null) return r.url;
        return null;
    }

    /** Playlist s titulky (části .vtt) místo videa. */
    boolean isSubtitles() {
        if (segments.isEmpty()) return false;
        String u = segments.get(0).url.toLowerCase(Locale.ROOT);
        int q = u.indexOf('?');
        if (q >= 0) u = u.substring(0, q);
        return u.endsWith(".vtt") || u.endsWith(".webvtt") || u.endsWith(".srt");
    }

    static HlsPlaylist parse(String baseUrl, String text) throws IOException {
        if (text == null) throw new IOException("prázdný playlist");
        String t = text.startsWith("\uFEFF") ? text.substring(1) : text;
        if (!t.trim().startsWith("#EXTM3U")) throw new IOException("není to HLS playlist");

        HlsPlaylist p = new HlsPlaylist();
        Variant pendingVariant = null;
        double pendingDuration = 0;
        long rangeLength = -1;
        long rangeOffset = -1;
        String lastRangeUrl = null;
        long lastRangeEnd = 0;
        boolean endList = false;
        boolean vod = false;

        for (String raw : t.split("\r?\n")) {
            String line = raw.trim();
            if (line.isEmpty()) continue;
            if (line.startsWith("#")) {
                if (line.startsWith("#EXT-X-STREAM-INF:")) {
                    p.master = true;
                    Map<String, String> a = attributes(line.substring(18));
                    Variant v = new Variant();
                    v.bandwidth = parseLong(a.get("BANDWIDTH"));
                    String res = a.get("RESOLUTION");
                    if (res != null) {
                        int x = res.toLowerCase(Locale.ROOT).indexOf('x');
                        if (x > 0) {
                            v.width = (int) parseLong(res.substring(0, x));
                            v.height = (int) parseLong(res.substring(x + 1));
                        }
                    }
                    v.audioGroup = a.get("AUDIO");
                    pendingVariant = v;
                } else if (line.startsWith("#EXT-X-MEDIA:")) {
                    Map<String, String> a = attributes(line.substring(13));
                    if ("AUDIO".equals(a.get("TYPE")) && a.get("GROUP-ID") != null) {
                        Rendition r = new Rendition();
                        r.name = a.get("NAME");
                        r.isDefault = "YES".equals(a.get("DEFAULT"));
                        String uri = a.get("URI");
                        r.url = uri != null ? resolve(baseUrl, uri) : null;
                        List<Rendition> list = p.audioGroups.get(a.get("GROUP-ID"));
                        if (list == null) {
                            list = new ArrayList<>();
                            p.audioGroups.put(a.get("GROUP-ID"), list);
                        }
                        list.add(r);
                    }
                } else if (line.startsWith("#EXT-X-KEY:") || line.startsWith("#EXT-X-SESSION-KEY:")) {
                    Map<String, String> a = attributes(line.substring(line.indexOf(':') + 1));
                    String method = a.get("METHOD");
                    if (method != null && !method.equals("NONE")) p.encrypted = true;
                } else if (line.startsWith("#EXTINF:")) {
                    String d = line.substring(8);
                    int comma = d.indexOf(',');
                    if (comma >= 0) d = d.substring(0, comma);
                    try {
                        pendingDuration = Double.parseDouble(d.trim());
                    } catch (NumberFormatException e) {
                        pendingDuration = 0;
                    }
                } else if (line.startsWith("#EXT-X-BYTERANGE:")) {
                    long[] r = parseRange(line.substring(17));
                    rangeLength = r[0];
                    rangeOffset = r[1];
                } else if (line.startsWith("#EXT-X-MAP:")) {
                    if (p.init == null) {
                        Map<String, String> a = attributes(line.substring(11));
                        if (a.get("URI") != null) {
                            Segment s = new Segment();
                            s.url = resolve(baseUrl, a.get("URI"));
                            if (a.get("BYTERANGE") != null) {
                                long[] r = parseRange(a.get("BYTERANGE"));
                                s.length = r[0];
                                s.offset = r[1] >= 0 ? r[1] : 0;
                            }
                            p.init = s;
                        }
                    }
                } else if (line.startsWith("#EXT-X-ENDLIST")) {
                    endList = true;
                } else if (line.startsWith("#EXT-X-PLAYLIST-TYPE:")) {
                    vod = line.contains("VOD");
                }
                continue;
            }

            String url = resolve(baseUrl, line);
            if (pendingVariant != null) {
                pendingVariant.url = url;
                p.variants.add(pendingVariant);
                pendingVariant = null;
            } else if (!p.master) {
                Segment s = new Segment();
                s.url = url;
                s.duration = Math.max(0, pendingDuration);
                if (rangeLength > 0) {
                    s.length = rangeLength;
                    s.offset = rangeOffset >= 0 ? rangeOffset
                            : (url.equals(lastRangeUrl) ? lastRangeEnd : 0);
                    lastRangeUrl = url;
                    lastRangeEnd = s.offset + s.length;
                }
                p.segments.add(s);
                p.duration += s.duration;
                pendingDuration = 0;
                rangeLength = -1;
                rangeOffset = -1;
            }
        }
        p.live = !p.master && !endList && !vod;
        return p;
    }

    /** KEY=VALUE,KEY="hodnota, i s čárkou" */
    static Map<String, String> attributes(String s) {
        Map<String, String> m = new HashMap<>();
        int i = 0;
        int n = s.length();
        while (i < n) {
            int eq = s.indexOf('=', i);
            if (eq < 0) break;
            String key = s.substring(i, eq).trim();
            int j = eq + 1;
            String value;
            if (j < n && s.charAt(j) == '"') {
                int end = s.indexOf('"', j + 1);
                if (end < 0) end = n;
                value = s.substring(j + 1, end);
                int comma = s.indexOf(',', Math.min(n, end + 1));
                i = comma < 0 ? n : comma + 1;
            } else {
                int comma = s.indexOf(',', j);
                if (comma < 0) comma = n;
                value = s.substring(j, comma).trim();
                i = comma + 1;
            }
            m.put(key, value);
        }
        return m;
    }

    private static long[] parseRange(String s) {
        s = s.trim();
        int at = s.indexOf('@');
        if (at < 0) return new long[]{parseLong(s), -1};
        return new long[]{parseLong(s.substring(0, at)), parseLong(s.substring(at + 1))};
    }

    private static long parseLong(String s) {
        if (s == null) return 0;
        try {
            return Long.parseLong(s.trim());
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    static String resolve(String base, String relative) throws IOException {
        try {
            return new URL(new URL(base), relative).toString();
        } catch (MalformedURLException e) {
            throw new IOException("neplatná adresa v playlistu: " + relative);
        }
    }
}
