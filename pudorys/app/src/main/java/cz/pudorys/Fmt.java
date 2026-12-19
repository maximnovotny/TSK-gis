package cz.pudorys;

import java.util.Locale;

/** Česká čísla: desetinná čárka, mínus jako znak „−“, pomlčka pro neznámou hodnotu. */
final class Fmt {
    private Fmt() {}

    static String num(double v, int decimals) {
        if (Double.isNaN(v) || Double.isInfinite(v)) return "–";
        String s = String.format(Locale.ROOT, "%." + decimals + "f", v).replace('.', ',');
        if (s.startsWith("-")) {
            boolean zero = s.replaceAll("[-0,]", "").isEmpty();
            s = zero ? s.substring(1) : "−" + s.substring(1);
        }
        return s;
    }

    /** Délka na plánku: 4,68 m. */
    static String m(double v) {
        return num(v, 2) + " m";
    }

    /** Údaj z DISTA: 4,682 m. */
    static String mm(double v) {
        return num(v, 3) + " m";
    }

    static String m2(double v) {
        return num(v, 2) + " m²";
    }

    static String m3(double v) {
        return num(v, 2) + " m³";
    }

    /** Odchylka v cm se znaménkem: +1,2 cm. */
    static String cm(double meters) {
        if (Double.isNaN(meters)) return "–";
        String s = num(meters * 100, 1);
        return (meters > 0 && !s.equals("0,0") ? "+" : "") + s + " cm";
    }

    static String deg(double v) {
        return num(v, 1) + "°";
    }

    /** Čtení čísla od uživatele: 4,68 / 4.68 / 468 cm → metry; NaN, když to číslo není. */
    static double parseMeters(String text) {
        if (text == null) return Double.NaN;
        String t = text.trim().toLowerCase(Locale.ROOT).replace(',', '.').replace(" ", "");
        double k = 1;
        if (t.endsWith("mm")) {
            k = 0.001;
            t = t.substring(0, t.length() - 2);
        } else if (t.endsWith("cm")) {
            k = 0.01;
            t = t.substring(0, t.length() - 2);
        } else if (t.endsWith("m")) {
            t = t.substring(0, t.length() - 1);
        }
        try {
            double v = Double.parseDouble(t) * k;
            return v > 0 && v < 1000 ? v : Double.NaN;
        } catch (NumberFormatException e) {
            return Double.NaN;
        }
    }
}
