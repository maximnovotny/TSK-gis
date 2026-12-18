package cz.privatni.prohlizec;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Z nalezených adres udělá nabídku ke stažení: zjistí kvality HLS streamů, velikosti souborů
 * a vyřadí, co stáhnout nejde (šifrované, živé vysílání, kousky streamu).
 */
final class VideoFinder {

    static final class Choice {
        final String label;
        final int kind;
        final String url;
        final String audioUrl;
        final String extension;
        final String referer;
        final double sortKey;

        Choice(String label, int kind, String url, String audioUrl, String extension, String referer,
               double sortKey) {
            this.label = label;
            this.kind = kind;
            this.url = url;
            this.audioUrl = audioUrl;
            this.extension = extension;
            this.referer = referer;
            this.sortKey = sortKey;
        }
    }

    static final class Result {
        final List<Choice> choices = new ArrayList<>();
        boolean protectedVideo;
        boolean live;
        boolean dash;
    }

    private static final int MAX_FILES = 8;
    private static final long MIN_FILE_BYTES = 100_000;
    private static final Locale CS = new Locale("cs", "CZ");

    private VideoFinder() {
    }

    /** Volat mimo hlavní vlákno, dělá síťové dotazy. */
    static Result find(List<VideoSniffer.Item> items, HttpUtil.Ctx ctx) {
        Result r = new Result();
        List<VideoSniffer.Item> hls = new ArrayList<>();
        List<VideoSniffer.Item> files = new ArrayList<>();
        Map<VideoSniffer.Item, HttpUtil.Probe> probes = new HashMap<>();

        for (VideoSniffer.Item it : items) {
            int kind = it.kind;
            if (kind == VideoSniffer.UNKNOWN) {
                try {
                    HttpUtil.Probe p = HttpUtil.probe(it.url, ctxFor(it, ctx));
                    if (p.contentType.contains("mpegurl")) {
                        kind = VideoSniffer.HLS;
                    } else if (p.contentType.startsWith("video/")
                            || p.contentType.startsWith("application/octet-stream")) {
                        kind = VideoSniffer.FILE;
                        probes.put(it, p);
                    } else {
                        continue;
                    }
                } catch (IOException e) {
                    continue;
                }
            }
            if (kind == VideoSniffer.HLS) hls.add(it);
            else if (kind == VideoSniffer.FILE) files.add(it);
            else if (kind == VideoSniffer.DASH) r.dash = true;
        }

        addHls(hls, ctx, r);
        addFiles(dropSegments(files), probes, ctx, r);

        Collections.sort(r.choices, (a, b) -> Double.compare(b.sortKey, a.sortKey));
        return r;
    }

    private static void addHls(List<VideoSniffer.Item> items, HttpUtil.Ctx ctx, Result r) {
        List<HlsPlaylist> masters = new ArrayList<>();
        Map<HlsPlaylist, VideoSniffer.Item> source = new HashMap<>();
        List<HlsPlaylist> medias = new ArrayList<>();
        for (VideoSniffer.Item it : items) {
            try {
                HttpUtil.Text t = HttpUtil.getText(it.url, ctxFor(it, ctx), 8 << 20);
                HlsPlaylist p = HlsPlaylist.parse(t.url, t.body);
                source.put(p, it);
                if (p.master) masters.add(p);
                else medias.add(p);
            } catch (IOException ignored) {
                // nedostupný playlist přeskočit
            }
        }

        Set<String> covered = new HashSet<>();
        for (HlsPlaylist m : masters) {
            VideoSniffer.Item it = source.get(m);
            List<HlsPlaylist.Variant> vs = new ArrayList<>();
            for (HlsPlaylist.Variant v : m.variants) if (v.url != null) vs.add(v);
            if (vs.isEmpty()) continue;
            Collections.sort(vs, (a, b) -> Long.compare(b.bandwidth, a.bandwidth));
            for (HlsPlaylist.Variant v : vs) {
                covered.add(VideoSniffer.stripQuery(v.url));
                String a = m.audioUrlFor(v);
                if (a != null) covered.add(VideoSniffer.stripQuery(a));
            }
            for (List<HlsPlaylist.Rendition> group : m.audioGroups.values()) {
                for (HlsPlaylist.Rendition rd : group) {
                    if (rd.url != null) covered.add(VideoSniffer.stripQuery(rd.url));
                }
            }
            if (m.encrypted) {
                r.protectedVideo = true;
                continue;
            }
            // Šifrování a délka jsou až v playlistu konkrétní kvality.
            HlsPlaylist best = null;
            try {
                HttpUtil.Text t = HttpUtil.getText(vs.get(0).url, ctxFor(it, ctx), 8 << 20);
                best = HlsPlaylist.parse(t.url, t.body);
            } catch (IOException ignored) {
                // nabídnout i bez délky
            }
            if (best != null && best.encrypted) {
                r.protectedVideo = true;
                continue;
            }
            if (best != null && best.live) {
                r.live = true;
                continue;
            }
            if (best != null && best.isSubtitles()) continue;
            double dur = best != null ? best.duration : 0;
            Set<Integer> heights = new HashSet<>();
            for (HlsPlaylist.Variant v : vs) {
                if (v.height > 0 && !heights.add(v.height)) continue; // stejná kvalita jiným kodekem
                StringBuilder label = new StringBuilder("Video ");
                if (v.height > 0) label.append(v.height).append('p');
                else if (v.bandwidth > 0) label.append(formatBitrate(v.bandwidth));
                else label.append("stream");
                if (dur > 0) label.append(" · ").append(formatDuration(dur));
                if (dur > 0 && v.bandwidth > 0) {
                    label.append(" · ≈ ").append(formatSize((long) (v.bandwidth * dur / 8)));
                }
                r.choices.add(new Choice(label.toString(), VideoSniffer.HLS, v.url,
                        m.audioUrlFor(v), "mp4", refererOf(it, ctx), 1e12 + v.bandwidth + v.height));
            }
        }

        for (HlsPlaylist p : medias) {
            VideoSniffer.Item it = source.get(p);
            String url = it.url;
            if (covered.contains(VideoSniffer.stripQuery(url))) continue;
            if (p.encrypted) {
                r.protectedVideo = true;
                continue;
            }
            if (p.live) {
                r.live = true;
                continue;
            }
            if (p.isSubtitles() || p.segments.isEmpty()) continue;
            String label = "Video (stream)" + (p.duration > 0 ? " · " + formatDuration(p.duration) : "");
            r.choices.add(new Choice(label, VideoSniffer.HLS, url, null, "mp4", refererOf(it, ctx),
                    1e11 + p.duration));
        }
    }

    /** Hodně souborů z jedné složky = kousky streamu, ne samostatná videa. */
    private static List<VideoSniffer.Item> dropSegments(List<VideoSniffer.Item> files) {
        Map<String, Integer> perDir = new HashMap<>();
        for (VideoSniffer.Item it : files) {
            String d = dirOf(it.url);
            Integer c = perDir.get(d);
            perDir.put(d, c == null ? 1 : c + 1);
        }
        List<VideoSniffer.Item> out = new ArrayList<>();
        for (VideoSniffer.Item it : files) {
            if (perDir.get(dirOf(it.url)) < 4) out.add(it);
        }
        return out;
    }

    private static void addFiles(List<VideoSniffer.Item> files, Map<VideoSniffer.Item, HttpUtil.Probe> probes,
                                 HttpUtil.Ctx ctx, Result r) {
        int n = 0;
        for (VideoSniffer.Item it : files) {
            if (n++ >= MAX_FILES) break;
            HttpUtil.Probe p = probes.get(it);
            if (p == null) {
                try {
                    p = HttpUtil.probe(it.url, ctxFor(it, ctx));
                } catch (IOException e) {
                    p = null;
                }
            }
            if (p != null && (p.contentType.startsWith("text/") || p.contentType.contains("html"))) continue;
            long len = p != null ? p.length : -1;
            if (len >= 0 && len < MIN_FILE_BYTES) continue;
            String ext = extensionOf(it.url, p != null ? p.contentType : "");
            String label = ext.toUpperCase(Locale.ROOT)
                    + (len > 0 ? " · " + formatSize(len) : "")
                    + " · " + shortName(it.url);
            r.choices.add(new Choice(label, VideoSniffer.FILE, it.url, null, ext, refererOf(it, ctx),
                    Math.max(len, 1)));
        }
    }

    /** Video ve vloženém přehrávači chce Referer stránky přehrávače, ne hlavní stránky. */
    private static String refererOf(VideoSniffer.Item it, HttpUtil.Ctx ctx) {
        return it.referer != null && it.referer.startsWith("http") ? it.referer : ctx.referer;
    }

    private static HttpUtil.Ctx ctxFor(VideoSniffer.Item it, HttpUtil.Ctx ctx) {
        return new HttpUtil.Ctx(ctx.userAgent, refererOf(it, ctx), ctx.cookies);
    }

    static String extensionOf(String url, String contentType) {
        String path = VideoSniffer.stripQuery(url);
        String name = path.substring(path.lastIndexOf('/') + 1).toLowerCase(Locale.ROOT);
        int dot = name.lastIndexOf('.');
        if (dot >= 0 && VideoSniffer.kindOf(url) == VideoSniffer.FILE) return name.substring(dot + 1);
        if (contentType.contains("webm")) return "webm";
        if (contentType.contains("quicktime")) return "mov";
        return "mp4";
    }

    private static String dirOf(String url) {
        String p = VideoSniffer.stripQuery(url);
        int slash = p.lastIndexOf('/');
        return slash >= 0 ? p.substring(0, slash) : p;
    }

    private static String shortName(String url) {
        String p = VideoSniffer.stripQuery(url);
        String name = p.substring(p.lastIndexOf('/') + 1);
        if (name.isEmpty()) name = p;
        return name.length() > 28 ? name.substring(0, 25) + "…" : name;
    }

    static String formatSize(long bytes) {
        if (bytes >= 1L << 30) return String.format(CS, "%.1f GB", bytes / (double) (1L << 30));
        if (bytes >= 1L << 20) return String.format(CS, "%d MB", Math.round(bytes / (double) (1L << 20)));
        return String.format(CS, "%d kB", Math.max(1, Math.round(bytes / 1024.0)));
    }

    static String formatDuration(double seconds) {
        long s = Math.round(seconds);
        long h = s / 3600;
        long m = (s % 3600) / 60;
        long sec = s % 60;
        return h > 0 ? String.format(CS, "%d:%02d:%02d", h, m, sec) : String.format(CS, "%d:%02d", m, sec);
    }

    private static String formatBitrate(long bps) {
        return String.format(CS, "%.1f Mb/s", bps / 1e6);
    }
}
