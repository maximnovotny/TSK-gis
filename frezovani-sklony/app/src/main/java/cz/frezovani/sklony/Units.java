package cz.frezovani.sklony;

import java.util.Locale;

/** Převody jednotek, geodetické výpočty a české formátování čísel. Čistá Java. */
public final class Units {
    private Units() {}

    /** Střední poloměr Země v metrech. */
    public static final double EARTH_R = 6371008.8;

    public static double pctToDeg(double pct) {
        return Math.toDegrees(Math.atan(pct / 100.0));
    }

    public static double degToPct(double deg) {
        return Math.tan(Math.toRadians(deg)) * 100.0;
    }

    /** Vzdálenost dvou bodů po povrchu Země v metrech (haversine). */
    public static double distance(double lat1, double lon1, double lat2, double lon2) {
        double p1 = Math.toRadians(lat1), p2 = Math.toRadians(lat2);
        double dp = p2 - p1, dl = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dp / 2) * Math.sin(dp / 2)
                + Math.cos(p1) * Math.cos(p2) * Math.sin(dl / 2) * Math.sin(dl / 2);
        return 2 * EARTH_R * Math.asin(Math.min(1, Math.sqrt(a)));
    }

    public static double distance(Point a, Point b) {
        return distance(a.lat, a.lon, b.lat, b.lon);
    }

    /**
     * Korekce z obrácení lati o 180° na stejném místě: A = s + e, B = −s + e,
     * takže chyba uchycení senzoru e = (A + B) / 2. Vše ve stupních.
     */
    public static double reversalOffset(double readingA, double readingB) {
        return (readingA + readingB) / 2.0;
    }

    /** Číslo s pevným počtem desetinných míst, s čárkou nebo tečkou. */
    public static String num(double v, int decimals, boolean comma) {
        if (Double.isNaN(v) || Double.isInfinite(v)) return "";
        String s = String.format(Locale.ROOT, "%." + decimals + "f", v);
        if (s.startsWith("-") && isZero(s)) s = s.substring(1); // žádné „-0,00“
        return comma ? s.replace('.', ',') : s;
    }

    private static boolean isZero(String s) {
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c >= '1' && c <= '9') return false;
        }
        return true;
    }

    /** Sklon pro displej: „2,45“ (bez jednotky). */
    public static String pct(double v) {
        return num(v, 2, true);
    }

    /** Staničení v km se třemi desetinnými místy: „12,350“. */
    public static String chainage(double metres) {
        return num(metres / 1000.0, 3, true);
    }

    /**
     * Přečte číslo zadané uživatelem: připouští čárku i tečku, mezery a typografické mínus.
     * Vrací NaN, když to číslo není.
     */
    public static double parse(String s) {
        if (s == null) return Double.NaN;
        String t = s.trim().replace('\u2212', '-').replace(',', '.').replace(" ", "")
                .replace("\u00a0", "");
        if (t.isEmpty()) return Double.NaN;
        try {
            double v = Double.parseDouble(t);
            return Double.isInfinite(v) ? Double.NaN : v;
        } catch (NumberFormatException e) {
            return Double.NaN;
        }
    }

    /** Odchylka v toleranci ±tol, porovnaná na setiny procenta (jak se zobrazuje). */
    public static boolean inTolerance(double dev, double tol) {
        if (Double.isNaN(dev)) return true;
        if (Double.isNaN(tol)) return false;
        return Math.round(Math.abs(dev) * 100) <= Math.round(Math.abs(tol) * 100);
    }

    /** Odchylka se znaménkem pro displej: „+0,32“, „−0,15“, „0,00“. */
    public static String signedPct(double v) {
        String s = pct(v);
        if (s.isEmpty()) return s;
        if (s.startsWith("-")) return "\u2212" + s.substring(1);
        return isZero(s) ? s : "+" + s;
    }

    /** Směr spádu pro displej podle znaménka (kladný = klesá vpravo). */
    public static String direction(double pct) {
        if (Double.isNaN(pct)) return "";
        if (Math.abs(pct) < 0.005) return "vodorovně";
        return pct > 0 ? "klesá vpravo \u2198" : "\u2199 klesá vlevo";
    }
}
