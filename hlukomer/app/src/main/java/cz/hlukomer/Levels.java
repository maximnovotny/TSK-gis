package cz.hlukomer;

import java.util.Locale;

/** Pásma hlučnosti, jejich barvy a formátování čísel pro displej i widget. */
final class Levels {
    private Levels() {}

    static final String[] LABELS = {"TICHO", "KLID", "HLUK", "SILNÝ HLUK", "ŠKODLIVÝ"};
    /** Horní hranice pásem [dB]; nad poslední je pásmo „škodlivý“. */
    static final double[] LIMITS = {40, 55, 70, 85};
    static final int[] COLORS = {0xFF3BD6A0, 0xFF3BD671, 0xFFFFC400, 0xFFFF8A00, 0xFFFF3B30};
    static final String[] HINTS = {
            "Tichá místnost, noc v klidné čtvrti.",
            "Běžný klid: kancelář, tichá ulice.",
            "Rozhovor, provoz ve městě.",
            "Hlavní silnice, stroje. Dlouhodobě obtěžuje.",
            "Nad 85 dB(A) po celou směnu hrozí poškození sluchu: chraňte si uši."};

    static int category(double db) {
        if (Double.isNaN(db) || db < LIMITS[0]) return 0;
        for (int i = 1; i < LIMITS.length; i++) if (db < LIMITS[i]) return i;
        return LIMITS.length;
    }

    static int color(double db) {
        return COLORS[category(db)];
    }

    /** „63,4“; bez hodnoty „–“. */
    static String fmt(double db) {
        if (Double.isNaN(db) || Double.isInfinite(db)) return "–";
        return String.format(Locale.ROOT, "%.1f", db).replace('.', ',');
    }

    /** Korekce kalibrace se znaménkem: „+1,5“, „−2,0“, „0,0“. */
    static String signed(double v) {
        String s = String.format(Locale.ROOT, "%.1f", Math.abs(v)).replace('.', ',');
        if (s.equals("0,0")) return s;
        return (v < 0 ? "\u2212" : "+") + s;
    }

    /** Doba měření: „0:42“, „12:05“, „1:02:03“. */
    static String duration(long ms) {
        long s = Math.max(0, ms / 1000);
        long h = s / 3600, m = (s / 60) % 60, sec = s % 60;
        return h > 0 ? String.format(Locale.ROOT, "%d:%02d:%02d", h, m, sec)
                : String.format(Locale.ROOT, "%d:%02d", m, sec);
    }
}
