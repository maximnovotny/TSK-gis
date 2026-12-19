package cz.frezovani.sklony;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

/**
 * Výstupy pro počítač: CSV (Excel), tabulka pro frézu, GeoJSON, KML, GPX a HTML protokol
 * s mapou a profilem. Čistá Java, testuje se na JVM.
 */
public final class Export {
    private Export() {}

    public static final String BOM = "\uFEFF";

    // ------------------------------------------------------------------ CSV

    /** Úplná tabulka bodů. Středník a desetinná čárka = český Excel to otevře rovnou. */
    public static String csv(Project p, List<Point> pts, boolean comma) {
        String sep = comma ? ";" : ",";
        StringBuilder b = new StringBuilder(BOM);
        row(b, sep, "Bod", "Staničení [km]", "Staničení [m]", "Sklon [%]", "Sklon [°]",
                "Rozptyl [%]", "Zem. šířka", "Zem. délka", "Výška [m]", "Přesnost GPS [m]",
                "Satelity", "Čas", "Zdroj", "Poznámka", "Surový úhel [°]",
                "Cíl [%]", "Tolerance ± [%]", "Odchylka [%]", "V toleranci");
        SimpleDateFormat f = localFormat();
        for (Point pt : pts) {
            row(b, sep,
                    String.valueOf(pt.seq),
                    Units.num(pt.chainage / 1000.0, 3, comma),
                    Units.num(pt.chainage, 2, comma),
                    Units.num(pt.slope, 2, comma),
                    Units.num(pt.angle(), 3, comma),
                    Units.num(pt.spread, 2, comma),
                    Units.num(pt.lat, 7, comma),
                    Units.num(pt.lon, 7, comma),
                    Units.num(pt.alt, 1, comma),
                    Units.num(pt.acc, 1, comma),
                    pt.sats >= 0 ? String.valueOf(pt.sats) : "",
                    f.format(new Date(pt.time)),
                    pt.source,
                    pt.note,
                    Units.num(pt.raw, 3, comma),
                    Units.num(pt.target, 2, comma),
                    pt.hasTarget() ? Units.num(pt.tol, 2, comma) : "",
                    pt.hasTarget() ? Units.num(pt.deviation(), 2, comma) : "",
                    pt.hasTarget() ? (pt.inTolerance() ? "ano" : "ne") : "");
        }
        return b.toString();
    }

    /** Jen staničení a sklon, seřazené podle staničení: podklad pro řízení frézy. */
    public static String millingCsv(Project p, List<Point> pts, boolean comma) {
        String sep = comma ? ";" : ",";
        List<Point> sorted = sortedByChainage(pts);
        StringBuilder b = new StringBuilder(BOM);
        boolean target = false;
        for (Point pt : sorted) target |= pt.hasTarget();
        // Cíl a odchylka jen když je úsek má: jinak zůstanou dva sloupce jako dřív.
        if (target) row(b, sep, "Staničení [m]", "Sklon [%]", "Cíl [%]", "Odchylka [%]");
        else row(b, sep, "Staničení [m]", "Sklon [%]");
        for (Point pt : sorted) {
            if (target) {
                row(b, sep, Units.num(pt.chainage, 2, comma), Units.num(pt.slope, 2, comma),
                        Units.num(pt.target, 2, comma),
                        pt.hasTarget() ? Units.num(pt.deviation(), 2, comma) : "");
            } else {
                row(b, sep, Units.num(pt.chainage, 2, comma), Units.num(pt.slope, 2, comma));
            }
        }
        return b.toString();
    }

    private static void row(StringBuilder b, String sep, String... cells) {
        for (int i = 0; i < cells.length; i++) {
            if (i > 0) b.append(sep);
            b.append(csvCell(cells[i], sep));
        }
        b.append("\r\n");
    }

    static String csvCell(String s, String sep) {
        if (s == null) return "";
        boolean quote = s.contains(sep) || s.contains("\"") || s.contains("\n") || s.contains("\r");
        // Ochrana proti vzorcům v Excelu (=, +, -, @ na začátku poznámky).
        boolean formula = !s.isEmpty() && "=+@".indexOf(s.charAt(0)) >= 0;
        if (formula) {
            s = "'" + s;
            quote = true;
        }
        return quote ? "\"" + s.replace("\"", "\"\"") + "\"" : s;
    }

    // ------------------------------------------------------------------ GeoJSON

    public static String geojson(Project p, List<Point> pts) {
        StringBuilder b = new StringBuilder();
        b.append("{\"type\":\"FeatureCollection\",\"name\":").append(js(p.name))
                .append(",\"features\":[");
        boolean first = true;
        List<Point> located = located(pts);
        if (located.size() >= 2) {
            b.append("{\"type\":\"Feature\",\"properties\":{\"typ\":\"trasa\",\"usek\":")
                    .append(js(p.name)).append("},\"geometry\":{\"type\":\"LineString\",\"coordinates\":[");
            for (int i = 0; i < located.size(); i++) {
                if (i > 0) b.append(',');
                Point pt = located.get(i);
                b.append('[').append(coord(pt.lon)).append(',').append(coord(pt.lat)).append(']');
            }
            b.append("]}}");
            first = false;
        }
        SimpleDateFormat iso = isoFormat();
        for (Point pt : located) {
            if (!first) b.append(',');
            first = false;
            b.append("{\"type\":\"Feature\",\"properties\":{")
                    .append("\"bod\":").append(pt.seq)
                    .append(",\"staniceni_m\":").append(Units.num(pt.chainage, 2, false))
                    .append(",\"sklon_pct\":").append(Units.num(pt.slope, 2, false))
                    .append(",\"sklon_deg\":").append(Units.num(pt.angle(), 3, false))
                    .append(",\"presnost_m\":").append(jnum(pt.acc, 1))
                    .append(",\"cil_pct\":").append(jnum(pt.target, 2))
                    .append(",\"tolerance_pct\":").append(pt.hasTarget() ? jnum(pt.tol, 2) : "null")
                    .append(",\"odchylka_pct\":").append(pt.hasTarget() ? jnum(pt.deviation(), 2) : "null")
                    .append(",\"v_toleranci\":").append(pt.hasTarget() ? String.valueOf(pt.inTolerance()) : "null")
                    .append(",\"cas\":").append(js(iso.format(new Date(pt.time))))
                    .append(",\"poznamka\":").append(js(pt.note))
                    .append("},\"geometry\":{\"type\":\"Point\",\"coordinates\":[")
                    .append(coord(pt.lon)).append(',').append(coord(pt.lat));
            if (!Double.isNaN(pt.alt)) b.append(',').append(Units.num(pt.alt, 1, false));
            b.append("]}}");
        }
        b.append("]}");
        return b.toString();
    }

    // ------------------------------------------------------------------ KML

    public static String kml(Project p, List<Point> pts) {
        StringBuilder b = new StringBuilder();
        b.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
                .append("<kml xmlns=\"http://www.opengis.net/kml/2.2\"><Document>\n")
                .append("<name>").append(xml(p.name)).append("</name>\n")
                .append("<Style id=\"trasa\"><LineStyle><color>ffe07d25</color><width>3</width></LineStyle></Style>\n")
                .append("<Style id=\"bod\"><IconStyle><scale>0.6</scale><Icon><href>")
                .append("http://maps.google.com/mapfiles/kml/shapes/placemark_circle.png")
                .append("</href></Icon></IconStyle><LabelStyle><scale>0.8</scale></LabelStyle></Style>\n");
        List<Point> located = located(pts);
        if (located.size() >= 2) {
            b.append("<Placemark><name>Trasa měření</name><styleUrl>#trasa</styleUrl><LineString><tessellate>1</tessellate><coordinates>");
            for (Point pt : located) {
                b.append(coord(pt.lon)).append(',').append(coord(pt.lat)).append(",0 ");
            }
            b.append("</coordinates></LineString></Placemark>\n");
        }
        for (Point pt : located) {
            b.append("<Placemark><name>").append(Units.num(pt.slope, 2, true)).append(" %</name>")
                    .append("<description>").append(xml(describe(pt))).append("</description>")
                    .append("<styleUrl>#bod</styleUrl><Point><coordinates>")
                    .append(coord(pt.lon)).append(',').append(coord(pt.lat))
                    .append("</coordinates></Point></Placemark>\n");
        }
        b.append("</Document></kml>\n");
        return b.toString();
    }

    // ------------------------------------------------------------------ GPX

    public static String gpx(Project p, List<Point> pts) {
        StringBuilder b = new StringBuilder();
        SimpleDateFormat iso = isoFormat();
        b.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
                .append("<gpx version=\"1.1\" creator=\"Sklony\" xmlns=\"http://www.topografix.com/GPX/1/1\">\n")
                .append("<metadata><name>").append(xml(p.name)).append("</name></metadata>\n");
        for (Point pt : located(pts)) {
            b.append("<wpt lat=\"").append(coord(pt.lat)).append("\" lon=\"").append(coord(pt.lon)).append("\">");
            if (!Double.isNaN(pt.alt)) b.append("<ele>").append(Units.num(pt.alt, 1, false)).append("</ele>");
            b.append("<time>").append(iso.format(new Date(pt.time))).append("</time>")
                    .append("<name>").append(Units.num(pt.slope, 2, true)).append(" %</name>")
                    .append("<desc>").append(xml(describe(pt))).append("</desc></wpt>\n");
        }
        b.append("</gpx>\n");
        return b.toString();
    }

    private static String describe(Point pt) {
        String s = "Bod " + pt.seq + ", km " + Units.chainage(pt.chainage)
                + ", sklon " + Units.num(pt.slope, 2, true) + " % (" + Units.direction(pt.slope) + ")";
        if (pt.hasTarget()) {
            s += ", cíl " + Units.num(pt.target, 2, true) + " %, odchylka " + Units.signedPct(pt.deviation())
                    + " %" + (pt.inTolerance() ? "" : " – MIMO TOLERANCI");
        }
        if (!Double.isNaN(pt.acc)) s += ", GPS ±" + Units.num(pt.acc, 0, true) + " m";
        if (pt.note != null && !pt.note.isEmpty()) s += ", " + pt.note;
        return s;
    }

    // ------------------------------------------------------------------ HTML

    /** Statistika úseku pro protokol i aplikaci. */
    public static final class Summary {
        public int count;
        public int located;
        public double min = Double.NaN, max = Double.NaN, mean = Double.NaN;
        public double length;
        public long from, to;
        /** Body s cílovým sklonem, z nich mimo toleranci. */
        public int withTarget, outOfTol;
        /** Odchylka s největší absolutní hodnotou (se znaménkem), NaN bez cíle. */
        public double maxDev = Double.NaN;
    }

    public static Summary summary(List<Point> pts) {
        Summary s = new Summary();
        s.count = pts.size();
        if (pts.isEmpty()) return s;
        double sum = 0;
        s.min = Double.MAX_VALUE;
        s.max = -Double.MAX_VALUE;
        s.from = Long.MAX_VALUE;
        for (Point pt : pts) {
            sum += pt.slope;
            s.min = Math.min(s.min, pt.slope);
            s.max = Math.max(s.max, pt.slope);
            s.from = Math.min(s.from, pt.time);
            s.to = Math.max(s.to, pt.time);
            if (pt.hasPos()) s.located++;
            if (pt.hasTarget()) {
                s.withTarget++;
                if (!pt.inTolerance()) s.outOfTol++;
                double d = pt.deviation();
                if (Double.isNaN(s.maxDev) || Math.abs(d) > Math.abs(s.maxDev)) s.maxDev = d;
            }
        }
        s.mean = sum / pts.size();
        s.length = Chainage.length(pts);
        return s;
    }

    /**
     * Protokol pro kontrolu na počítači: souhrn, mapa (Leaflet z internetu, bez připojení
     * náhradní náčrt trasy), profil sklonu a tabulka bodů.
     */
    public static String html(Project p, List<Point> pts, String version) {
        Summary s = summary(pts);
        List<Point> sorted = sortedByChainage(pts);
        SimpleDateFormat f = localFormat();
        StringBuilder b = new StringBuilder(32768);
        b.append("<!DOCTYPE html>\n<html lang=\"cs\"><head><meta charset=\"utf-8\">")
                .append("<meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">")
                .append("<title>Sklony – ").append(html(p.name)).append("</title>")
                .append("<link rel=\"stylesheet\" href=\"https://unpkg.com/leaflet@1.9.4/dist/leaflet.css\" crossorigin=\"\">")
                .append("<style>").append(CSS).append("</style></head><body><div class=\"viz-root\">\n");

        b.append("<h1>").append(html(p.name.isEmpty() ? "Úsek" : p.name)).append("</h1>\n<p class=\"meta\">");
        if (!p.road.isEmpty()) b.append(html(p.road)).append(" · ");
        if (s.count > 0) {
            b.append(html(f.format(new Date(s.from)))).append(" – ")
                    .append(html(f.format(new Date(s.to)).substring(11)));
        } else {
            b.append("bez bodů");
        }
        b.append("</p>\n");
        if (!p.note.isEmpty()) b.append("<p class=\"note\">").append(html(p.note)).append("</p>\n");

        b.append("<div class=\"tiles\">")
                .append(tile("Bodů", String.valueOf(s.count)))
                .append(tile("Úsek", s.count > 0 ? "km " + Units.chainage(sortedFirst(sorted))
                        + " – " + Units.chainage(sortedLast(sorted)) : "–"))
                .append(tile("Délka", Units.num(s.length, 0, true) + " m"))
                .append(tile("Sklon min / max", s.count > 0 ? Units.pct(s.min) + " / "
                        + Units.pct(s.max) + " %" : "–"))
                .append(tile("Průměr", s.count > 0 ? Units.pct(s.mean) + " %" : "–"));
        if (s.withTarget > 0) {
            b.append(tile("Cíl", p.hasTarget() ? Units.pct(p.target) + " ± " + Units.pct(p.tol) + " %" : "podle bodů"))
                    .append(tileClass(s.outOfTol > 0 ? "tile bad" : "tile ok", "Mimo toleranci",
                            s.outOfTol + " z " + s.withTarget))
                    .append(tile("Největší odchylka", Units.signedPct(s.maxDev) + " %"));
        }
        b.append("</div>\n");
        b.append("<p class=\"hint\">Znaménko: kladný sklon = vozovka klesá vpravo ve směru staničení, záporný = klesá vlevo.");
        if (s.withTarget > 0) {
            b.append(" Odchylka = naměřený sklon − cíl: kladná znamená, že vozovka klesá vpravo víc"
                    + " (vlevo méně) než podle cíle.");
        }
        b.append("</p>\n");

        // Mapa
        b.append("<h2>Mapa</h2>\n");
        if (s.located == 0) {
            b.append("<p class=\"hint\">Body nemají polohu GPS.</p>\n");
        } else {
            b.append("<div id=\"map\"></div>\n<div id=\"track\" hidden>")
                    .append(trackSvg(pts)).append("</div>\n")
                    .append("<div class=\"legend\"><span>").append(Units.pct(-legendMax(s)))
                    .append(" % klesá vlevo</span><span class=\"ramp\"></span><span>+")
                    .append(Units.pct(legendMax(s))).append(" % klesá vpravo</span></div>\n")
                    .append("<p class=\"hint\">Hodnoty sklonu u bodů se ukážou po přiblížení mapy, "
                            + "klepnutím na bod se zobrazí detail.</p>\n");
        }

        // Profil
        b.append("<h2>Profil sklonu</h2>\n<div class=\"chart\" id=\"profile\">")
                .append(profileSvg(sorted)).append("<div class=\"tip\" id=\"tip\" hidden></div></div>\n");

        // Tabulka
        boolean target = s.withTarget > 0;
        b.append("<h2>Body</h2>\n<table><thead><tr><th>Bod</th><th>Staničení [km]</th><th>Sklon [%]</th>")
                .append(target ? "<th>Cíl [%]</th><th>Odchylka [%]</th>" : "")
                .append("<th>Směr</th><th>Rozptyl [%]</th><th>GPS ± [m]</th><th>Čas</th><th>Poznámka</th></tr></thead><tbody>\n");
        for (Point pt : sorted) {
            b.append(pt.inTolerance() ? "<tr><td>" : "<tr class=\"out\"><td>").append(pt.seq)
                    .append("</td><td>").append(Units.chainage(pt.chainage))
                    .append("</td><td class=\"num\">").append(Units.pct(pt.slope));
            if (target) {
                b.append("</td><td class=\"num\">").append(pt.hasTarget() ? Units.pct(pt.target) : "")
                        .append("</td><td class=\"num dev\">")
                        .append(pt.hasTarget() ? html(Units.signedPct(pt.deviation())) : "")
                        .append(pt.inTolerance() ? "" : " ⚠");
            }
            b.append("</td><td>").append(html(Units.direction(pt.slope)))
                    .append("</td><td class=\"num\">").append(Units.num(pt.spread, 2, true))
                    .append("</td><td class=\"num\">").append(pt.hasPos() ? Units.num(pt.acc, 0, true) : "bez polohy")
                    .append("</td><td>").append(html(f.format(new Date(pt.time)).substring(11)))
                    .append("</td><td>").append(html(pt.note)).append("</td></tr>\n");
        }
        b.append("</tbody></table>\n");
        b.append("<p class=\"foot\">Vytvořeno aplikací Sklony ").append(html(version)).append(".</p>\n");

        // Data pro mapu
        b.append("<script>var P=[");
        boolean first = true;
        for (Point pt : pts) {
            if (!pt.hasPos()) continue;
            if (!first) b.append(',');
            first = false;
            b.append('[').append(coord(pt.lat)).append(',').append(coord(pt.lon)).append(',')
                    .append(Units.num(pt.slope, 2, false)).append(',')
                    // Leaflet vkládá popis jako HTML: poznámku proto napřed escapovat.
                    .append(js(html("#" + pt.seq + " · km " + Units.chainage(pt.chainage) + " · "
                            + Units.pct(pt.slope) + " %"
                            + (pt.hasTarget() ? " · odchylka " + Units.signedPct(pt.deviation()) + " %"
                            + (pt.inTolerance() ? "" : " (mimo toleranci)") : "")
                            + (pt.note.isEmpty() ? "" : " · " + pt.note))))
                    .append(',').append(js(Units.pct(pt.slope))).append(']');
        }
        b.append("];var M=").append(Units.num(legendMax(s), 2, false)).append(";</script>\n");
        if (s.located > 0) {
            b.append("<script src=\"https://unpkg.com/leaflet@1.9.4/dist/leaflet.js\" crossorigin=\"\"></script>\n");
        }
        b.append("<script>").append(JS).append("</script>\n</div></body></html>\n");
        return b.toString();
    }

    private static double sortedFirst(List<Point> sorted) {
        return sorted.get(0).chainage;
    }

    private static double sortedLast(List<Point> sorted) {
        return sorted.get(sorted.size() - 1).chainage;
    }

    /** Konec barevné škály mapy: největší absolutní sklon, aspoň 1 %. */
    private static double legendMax(Summary s) {
        if (s.count == 0) return 1;
        return Math.max(1, Math.max(Math.abs(s.min), Math.abs(s.max)));
    }

    private static String tile(String label, String value) {
        return tileClass("tile", label, value);
    }

    private static String tileClass(String cls, String label, String value) {
        return "<div class=\"" + cls + "\"><div class=\"tl\">" + html(label) + "</div><div class=\"tv\">"
                + html(value) + "</div></div>";
    }

    /** Profil sklonu podle staničení jako SVG (funguje i bez internetu a při tisku). */
    static String profileSvg(List<Point> sorted) {
        int w = 900, h = 300, l = 56, r = 16, t = 16, bt = 40;
        StringBuilder b = new StringBuilder();
        b.append("<svg viewBox=\"0 0 ").append(w).append(' ').append(h)
                .append("\" role=\"img\" aria-label=\"Profil sklonu podle staničení\">");
        if (sorted.isEmpty()) {
            b.append("<text x=\"").append(w / 2).append("\" y=\"").append(h / 2)
                    .append("\" text-anchor=\"middle\" class=\"ax\">Žádné body</text></svg>");
            return b.toString();
        }
        double x0 = sorted.get(0).chainage, x1 = sorted.get(sorted.size() - 1).chainage;
        if (x1 - x0 < 1) {
            x0 -= 5;
            x1 += 5;
        }
        double y0 = 0, y1 = 0;
        for (Point pt : sorted) {
            y0 = Math.min(y0, pt.slope);
            y1 = Math.max(y1, pt.slope);
            if (pt.hasTarget()) {
                double tol = Double.isNaN(pt.tol) ? 0 : pt.tol;
                y0 = Math.min(y0, pt.target - tol);
                y1 = Math.max(y1, pt.target + tol);
            }
        }
        y0 = Math.floor(y0 - 0.25);
        y1 = Math.ceil(y1 + 0.25);
        double yStep = niceStep((y1 - y0) / 5);
        double xStep = niceStep((x1 - x0) / 6);
        int pw = w - l - r, ph = h - t - bt;
        // Mřížka a osy
        for (double y = Math.ceil(y0 / yStep) * yStep; y <= y1 + 1e-9; y += yStep) {
            double py = t + ph - (y - y0) / (y1 - y0) * ph;
            b.append("<line class=\"").append(Math.abs(y) < 1e-9 ? "zero" : "grid").append("\" x1=\"").append(l)
                    .append("\" x2=\"").append(w - r).append("\" y1=\"").append(f1(py)).append("\" y2=\"")
                    .append(f1(py)).append("\"/><text class=\"ax\" x=\"").append(l - 8).append("\" y=\"")
                    .append(f1(py + 4)).append("\" text-anchor=\"end\">").append(Units.num(y, yStep < 1 ? 1 : 0, true))
                    .append(" %</text>");
        }
        for (double x = Math.ceil(x0 / xStep) * xStep; x <= x1 + 1e-9; x += xStep) {
            double px = l + (x - x0) / (x1 - x0) * pw;
            b.append("<text class=\"ax\" x=\"").append(f1(px)).append("\" y=\"").append(h - bt + 20)
                    .append("\" text-anchor=\"middle\">").append(Units.chainage(x)).append("</text>");
        }
        b.append("<text class=\"ax\" x=\"").append(w - r).append("\" y=\"").append(h - 4)
                .append("\" text-anchor=\"end\">staničení [km]</text>");
        // Pás tolerance a čára cíle: po souvislých úsecích bodů s cílem.
        int i = 0;
        while (i < sorted.size()) {
            if (!sorted.get(i).hasTarget()) {
                i++;
                continue;
            }
            int j = i;
            while (j + 1 < sorted.size() && sorted.get(j + 1).hasTarget()) j++;
            double half = i == j ? 6 : 0;
            StringBuilder up = new StringBuilder(), down = new StringBuilder(), mid = new StringBuilder();
            for (int k = i; k <= j; k++) {
                Point pt = sorted.get(k);
                double px = l + (pt.chainage - x0) / (x1 - x0) * pw;
                double tol = Double.isNaN(pt.tol) ? 0 : pt.tol;
                double hi = t + ph - (pt.target + tol - y0) / (y1 - y0) * ph;
                double lo = t + ph - (pt.target - tol - y0) / (y1 - y0) * ph;
                double ct = t + ph - (pt.target - y0) / (y1 - y0) * ph;
                for (double dx : half > 0 ? new double[]{-half, half} : new double[]{0}) {
                    up.append(f1(px + dx)).append(',').append(f1(hi)).append(' ');
                    down.insert(0, f1(px + dx) + "," + f1(lo) + " ");
                    mid.append(f1(px + dx)).append(',').append(f1(ct)).append(' ');
                }
            }
            b.append("<polygon class=\"band\" points=\"").append(up).append(down).append("\"/>")
                    .append("<polyline class=\"goal\" points=\"").append(mid).append("\"/>");
            i = j + 1;
        }
        // Čára a body
        b.append("<polyline class=\"line\" points=\"");
        StringBuilder dots = new StringBuilder();
        for (Point pt : sorted) {
            double px = l + (pt.chainage - x0) / (x1 - x0) * pw;
            double py = t + ph - (pt.slope - y0) / (y1 - y0) * ph;
            b.append(f1(px)).append(',').append(f1(py)).append(' ');
            dots.append(pt.inTolerance() ? "<circle class=\"dot\" cx=\"" : "<circle class=\"dot out\" cx=\"")
                    .append(f1(px)).append("\" cy=\"").append(f1(py))
                    .append("\" r=\"4\" data-t=\"").append(html("Bod " + pt.seq + " · km "
                            + Units.chainage(pt.chainage) + " · " + Units.pct(pt.slope) + " %"
                            + (pt.hasTarget() ? " · odchylka " + Units.signedPct(pt.deviation()) + " %" : "")))
                    .append("\"/>");
        }
        b.append("\"/>").append(dots).append("</svg>");
        return b.toString();
    }

    /** Náčrt trasy bez mapového podkladu, když se mapa nenačte (bez internetu). */
    static String trackSvg(List<Point> pts) {
        List<Point> loc = located(pts);
        int w = 900, h = 420, m = 30;
        StringBuilder b = new StringBuilder("<svg viewBox=\"0 0 " + w + " " + h
                + "\" role=\"img\" aria-label=\"Náčrt trasy měření\">");
        if (loc.isEmpty()) return b.append("</svg>").toString();
        double lat0 = loc.get(0).lat;
        double kx = Math.cos(Math.toRadians(lat0));
        double minX = Double.MAX_VALUE, maxX = -Double.MAX_VALUE, minY = Double.MAX_VALUE, maxY = -Double.MAX_VALUE;
        for (Point pt : loc) {
            double x = pt.lon * kx, y = pt.lat;
            minX = Math.min(minX, x);
            maxX = Math.max(maxX, x);
            minY = Math.min(minY, y);
            maxY = Math.max(maxY, y);
        }
        double span = Math.max(Math.max(maxX - minX, maxY - minY), 1e-6);
        double sc = Math.min((w - 2 * m) / Math.max(maxX - minX, span / 1000),
                (h - 2 * m) / Math.max(maxY - minY, span / 1000));
        double ox = (w - (maxX - minX) * sc) / 2, oy = (h - (maxY - minY) * sc) / 2;
        StringBuilder line = new StringBuilder("<polyline class=\"line\" points=\"");
        StringBuilder dots = new StringBuilder();
        boolean labels = loc.size() <= 60;
        for (Point pt : loc) {
            double x = ox + (pt.lon * kx - minX) * sc;
            double y = h - (oy + (pt.lat - minY) * sc);
            line.append(f1(x)).append(',').append(f1(y)).append(' ');
            dots.append("<circle class=\"tdot\" cx=\"").append(f1(x)).append("\" cy=\"").append(f1(y))
                    .append("\" r=\"5\" data-s=\"").append(Units.num(pt.slope, 2, false)).append("\"/>");
            if (labels) {
                dots.append("<text class=\"tl\" x=\"").append(f1(x + 8)).append("\" y=\"").append(f1(y + 4))
                        .append("\">").append(Units.pct(pt.slope)).append("</text>");
            }
        }
        line.append("\"/>");
        return b.append(line).append(dots).append("</svg>").toString();
    }

    public static double niceStep(double raw) {
        if (raw <= 0 || Double.isNaN(raw)) return 1;
        double mag = Math.pow(10, Math.floor(Math.log10(raw)));
        double n = raw / mag;
        double step = n <= 1 ? 1 : n <= 2 ? 2 : n <= 2.5 ? 2.5 : n <= 5 ? 5 : 10;
        return step * mag;
    }

    private static final String CSS =
            ".viz-root{--surface-1:#fff;--text-primary:#191919;--text-secondary:#666;--grid:#e6e6e6;"
            + "--axis:#999;--series-1:#257de0;--neg:#1b64be;--mid:#efefef;--pos:#c62f30;"
            + "--good:#00843a;--bad:#c40000;--band:rgba(0,168,70,.16);--bad-bg:rgba(196,0,0,.07);"
            + "font:15px/1.45 system-ui,-apple-system,'Segoe UI',Roboto,sans-serif;color:var(--text-primary);"
            + "background:var(--surface-1);max-width:1000px;margin:0 auto;padding:16px}"
            + "@media (prefers-color-scheme:dark){.viz-root{--surface-1:#191919;--text-primary:#efefef;"
            + "--text-secondary:#9c9c9c;--grid:#2e2e2e;--axis:#777;--series-1:#338ced;--mid:#383838;"
            + "--good:#4fb35a;--bad:#ff5a48;--band:rgba(79,179,90,.2);--bad-bg:rgba(255,90,72,.1)}"
            + "html,body{background:#191919}}"
            + "body{margin:0}h1{font-size:24px;margin:8px 0 2px}h2{font-size:18px;margin:28px 0 8px}"
            + ".meta,.hint,.foot{color:var(--text-secondary)}.hint{font-size:13px}.note{white-space:pre-wrap}"
            + ".tiles{display:flex;flex-wrap:wrap;gap:8px;margin:12px 0}"
            + ".tile{flex:1 1 150px;border:1px solid var(--grid);border-radius:8px;padding:8px 12px}"
            + ".tl{font-size:12px;color:var(--text-secondary)}.tv{font-size:20px;font-weight:600;"
            + "font-variant-numeric:tabular-nums}"
            + "#map{height:460px;border-radius:8px;border:1px solid var(--grid)}"
            + "#track svg{width:100%;height:auto;border:1px solid var(--grid);border-radius:8px}"
            + ".legend{display:flex;align-items:center;gap:8px;font-size:12px;color:var(--text-secondary);margin-top:6px}"
            + ".ramp{flex:0 0 160px;height:10px;border-radius:5px;background:linear-gradient(90deg,var(--neg),var(--mid),var(--pos))}"
            + ".chart{position:relative}.chart svg{width:100%;height:auto}"
            + ".grid{stroke:var(--grid);stroke-width:1}.zero{stroke:var(--axis);stroke-width:1.5}"
            + ".ax{fill:var(--text-secondary);font-size:12px;font-variant-numeric:tabular-nums}"
            + ".line{fill:none;stroke:var(--series-1);stroke-width:2;stroke-linejoin:round}"
            + ".dot{fill:var(--series-1);stroke:var(--surface-1);stroke-width:2}"
            + ".tile.ok .tv{color:var(--good)}.tile.bad{border-color:var(--bad)}.tile.bad .tv{color:var(--bad)}"
            + ".band{fill:var(--band);stroke:none}.goal{fill:none;stroke:var(--good);stroke-width:1.5;stroke-dasharray:6 4}"
            + ".dot.out{stroke:var(--bad);stroke-width:2.5}"
            + "tr.out td{background:var(--bad-bg)}tr.out .dev{color:var(--bad);font-weight:700}"
            + ".dot.on{r:6}.tdot{stroke:var(--text-secondary);stroke-width:1}.tl{font-size:11px;fill:var(--text-primary)}"
            + ".tip{position:absolute;pointer-events:none;background:var(--surface-1);color:var(--text-primary);"
            + "border:1px solid var(--grid);border-radius:6px;padding:4px 8px;font-size:13px;white-space:nowrap;"
            + "box-shadow:0 2px 6px rgba(0,0,0,.15)}"
            + "table{border-collapse:collapse;width:100%;font-size:14px}th,td{border-bottom:1px solid var(--grid);"
            + "padding:4px 6px;text-align:left}th{color:var(--text-secondary);font-weight:600}"
            + ".num{text-align:right;font-variant-numeric:tabular-nums}"
            + ".leaflet-tooltip.lbl{background:rgba(255,255,255,.9);border:0;box-shadow:none;padding:0 3px;"
            + "font-size:11px;font-weight:600;color:#191919}.leaflet-tooltip.lbl:before{display:none}"
            + ".nolbl .leaflet-tooltip.lbl{display:none}"
            + "@media print{#map{display:none}#track{display:block!important}h2{break-after:avoid}}";

    /** Barvy bodů (divergentní škála modrá – šedá – červená), mapa, záložní náčrt, popisky profilu. */
    private static final String JS =
            "function mix(a,b,t){var r=[];for(var i=0;i<3;i++)r.push(Math.round(a[i]+(b[i]-a[i])*t));"
            + "return 'rgb('+r.join(',')+')';}"
            + "function col(s){var dark=matchMedia('(prefers-color-scheme:dark)').matches;"
            + "var mid=dark?[56,56,56]:[239,239,239],neg=[27,100,190],pos=[198,47,48];"
            + "var t=Math.max(-1,Math.min(1,s/M));return t<0?mix(mid,neg,-t):mix(mid,pos,t);}"
            + "document.querySelectorAll('.tdot').forEach(function(c){c.setAttribute('fill',col(+c.dataset.s));});"
            + "if(P.length){if(window.L){var map=L.map('map');"
            + "var orto=L.tileLayer('https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/{z}/{y}/{x}',"
            + "{maxZoom:20,maxNativeZoom:19,attribution:'Snímky &copy; Esri'});"
            + "var osm=L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png',{maxZoom:20,maxNativeZoom:19,"
            + "attribution:'&copy; přispěvatelé OpenStreetMap'});orto.addTo(map);"
            + "L.control.layers({'Letecký snímek':orto,'Mapa OSM':osm}).addTo(map);"
            + "L.polyline(P.map(function(p){return [p[0],p[1]];}),{color:'#ffffff',weight:3,opacity:.8}).addTo(map);"
            + "var g=[];P.forEach(function(p){var m=L.circleMarker([p[0],p[1]],{radius:7,color:'#ffffff',weight:2,"
            + "fillColor:col(p[2]),fillOpacity:1}).bindPopup(p[3]).bindTooltip(p[4],{permanent:true,direction:'right',"
            + "className:'lbl',offset:[8,0]}).addTo(map);g.push([p[0],p[1]]);});"
            + "map.fitBounds(g,{padding:[30,30],maxZoom:19});"
            + "function lbl(){map.getContainer().classList.toggle('nolbl',map.getZoom()<18);}map.on('zoomend',lbl);lbl();"
            + "}else{document.getElementById('map').hidden=true;document.getElementById('track').hidden=false;}}"
            + "var tip=document.getElementById('tip'),box=document.getElementById('profile'),on=null;"
            + "box.addEventListener('pointermove',function(e){var ds=box.querySelectorAll('.dot');if(!ds.length)return;"
            + "var best=null,bd=1e9;ds.forEach(function(d){var r=d.getBoundingClientRect();"
            + "var dx=Math.abs(r.left+r.width/2-e.clientX);if(dx<bd){bd=dx;best=d;}});"
            + "if(on)on.classList.remove('on');on=best;best.classList.add('on');"
            + "var r=best.getBoundingClientRect(),br=box.getBoundingClientRect();tip.textContent=best.dataset.t;"
            + "tip.hidden=false;var x=r.left-br.left+12;if(x>br.width-220)x=r.left-br.left-tip.offsetWidth-12;"
            + "tip.style.left=x+'px';tip.style.top=(r.top-br.top-34)+'px';});"
            + "box.addEventListener('pointerleave',function(){tip.hidden=true;if(on)on.classList.remove('on');});";

    // ------------------------------------------------------------------ pomocné

    static List<Point> located(List<Point> pts) {
        List<Point> out = new ArrayList<>();
        for (Point pt : pts) if (pt.hasPos()) out.add(pt);
        return out;
    }

    static List<Point> sortedByChainage(List<Point> pts) {
        List<Point> out = new ArrayList<>(pts);
        Collections.sort(out, (a, b) -> {
            int c = Double.compare(a.chainage, b.chainage);
            return c != 0 ? c : Integer.compare(a.seq, b.seq);
        });
        return out;
    }

    private static String coord(double v) {
        return Units.num(v, 7, false);
    }

    private static String jnum(double v, int dec) {
        return Double.isNaN(v) ? "null" : Units.num(v, dec, false);
    }

    private static String f1(double v) {
        return Units.num(v, 1, false);
    }

    static String js(String s) {
        if (s == null) return "null";
        StringBuilder b = new StringBuilder("\"");
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"': b.append("\\\""); break;
                case '\\': b.append("\\\\"); break;
                case '\n': b.append("\\n"); break;
                case '\r': b.append("\\r"); break;
                case '\t': b.append("\\t"); break;
                case '<': b.append("\\u003c"); break; // nic nezavře <script>
                case '>': b.append("\\u003e"); break;
                case '&': b.append("\\u0026"); break;
                case '\u2028': b.append("\\u2028"); break;
                case '\u2029': b.append("\\u2029"); break;
                default:
                    if (c < 0x20) b.append(String.format(Locale.ROOT, "\\u%04x", (int) c));
                    else b.append(c);
            }
        }
        return b.append('"').toString();
    }

    static String xml(String s) {
        if (s == null) return "";
        StringBuilder b = new StringBuilder(s.length() + 16);
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '<': b.append("&lt;"); break;
                case '>': b.append("&gt;"); break;
                case '&': b.append("&amp;"); break;
                case '"': b.append("&quot;"); break;
                case '\'': b.append("&#39;"); break;
                default:
                    if (c < 0x20 && c != '\n' && c != '\r' && c != '\t') continue;
                    b.append(c);
            }
        }
        return b.toString();
    }

    static String html(String s) {
        return xml(s);
    }

    static SimpleDateFormat localFormat() {
        return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.ROOT);
    }

    static SimpleDateFormat isoFormat() {
        SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.ROOT);
        f.setTimeZone(TimeZone.getTimeZone("UTC"));
        return f;
    }
}
