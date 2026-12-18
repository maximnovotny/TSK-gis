package cz.frezovani.sklony;

import java.util.List;

/** Výpočet staničení bodů. Čistá Java. */
public final class Chainage {
    private Chainage() {}

    /**
     * Staničení nového bodu za bodem last (null = první bod úseku).
     * V režimu GPS se přičte vzdálenost od předchozího bodu; když jeden z nich polohu nemá,
     * použije se pevný krok.
     */
    public static double next(Project p, Point last, double lat, double lon) {
        if (last == null) return p.startChainage;
        double d;
        boolean pos = !Double.isNaN(lat) && !Double.isNaN(lon) && last.hasPos();
        if (p.chainMode == Project.CHAIN_GPS && pos) {
            d = Units.distance(last.lat, last.lon, lat, lon);
        } else {
            d = p.step;
        }
        return last.chainage + p.direction() * d;
    }

    /** Přepočítá staničení všech bodů od začátku úseku (body musí být seřazené podle pořadí). */
    public static void recompute(Project p, List<Point> points) {
        Point prev = null;
        for (Point pt : points) {
            pt.chainage = next(p, prev, pt.lat, pt.lon);
            prev = pt;
        }
    }

    /** Délka úseku = rozdíl nejvyššího a nejnižšího staničení. */
    public static double length(List<Point> points) {
        if (points.isEmpty()) return 0;
        double min = Double.MAX_VALUE, max = -Double.MAX_VALUE;
        for (Point pt : points) {
            min = Math.min(min, pt.chainage);
            max = Math.max(max, pt.chainage);
        }
        return max - min;
    }
}
