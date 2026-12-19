package cz.hlukomer;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Výsledek měření jako text do zprávy a jako CSV pro Excel (středník, desetinná čárka). */
final class Report {
    private Report() {}

    static String letter(int weighting) {
        return weighting == Weighting.A ? "A" : "Z";
    }

    /** Krátký souhrn do e-mailu nebo zprávy. */
    static String summary(LevelMeter m, long start, double calibration) {
        String w = letter(m.weighting), f = m.slow ? "S" : "F";
        SimpleDateFormat d = new SimpleDateFormat("d. M. yyyy HH:mm", Locale.ROOT);
        return "Měření hluku " + d.format(new Date(start)) + ", doba " + Levels.duration(m.elapsedMs()) + "\n"
                + "L" + w + "eq = " + Levels.fmt(m.leq()) + " dB\n"
                + "L" + w + f + "max = " + Levels.fmt(m.max()) + " dB\n"
                + "L" + w + f + "min = " + Levels.fmt(m.min()) + " dB\n"
                + "L" + w + "10 = " + Levels.fmt(m.percentile(10)) + " dB, L" + w + "90 = "
                + Levels.fmt(m.percentile(90)) + " dB\n"
                + "Vážení " + w + ", odezva " + (m.slow ? "Slow" : "Fast") + ", kalibrace "
                + Levels.signed(calibration) + " dB. Orientační měření mikrofonem telefonu (Hlukoměr).";
    }

    /** CSV: hlavička se souhrnem a pak hodnoty po sekundách. */
    static String csv(LevelMeter m, long start, double calibration) {
        String w = letter(m.weighting), f = m.slow ? "S" : "F";
        SimpleDateFormat d = new SimpleDateFormat("d. M. yyyy HH:mm:ss", Locale.ROOT);
        SimpleDateFormat t = new SimpleDateFormat("HH:mm:ss", Locale.ROOT);
        StringBuilder b = new StringBuilder("\uFEFF");
        row(b, "Hlukoměr – měření hluku");
        row(b, "Začátek", d.format(new Date(start)));
        row(b, "Doba", Levels.duration(m.elapsedMs()));
        row(b, "Vážení", w);
        row(b, "Odezva", m.slow ? "Slow (1 s)" : "Fast (125 ms)");
        row(b, "Kalibrace [dB]", Levels.signed(calibration));
        row(b, "L" + w + "eq [dB]", Levels.fmt(m.leq()));
        row(b, "L" + w + f + "max [dB]", Levels.fmt(m.max()));
        row(b, "L" + w + f + "min [dB]", Levels.fmt(m.min()));
        row(b, "L" + w + "10 [dB]", Levels.fmt(m.percentile(10)));
        row(b, "L" + w + "50 [dB]", Levels.fmt(m.percentile(50)));
        row(b, "L" + w + "90 [dB]", Levels.fmt(m.percentile(90)));
        b.append("\r\n");
        row(b, "Čas", "L" + w + "eq,1s [dB]", "L" + w + f + "max,1s [dB]");
        float[] leq = m.history(LevelMeter.MAX_SECONDS), max = m.historyMax(LevelMeter.MAX_SECONDS);
        // Sekundy se počítají od konce náběhu (0,25 s po spuštění).
        for (int i = 0; i < leq.length; i++) {
            row(b, t.format(new Date(start + 250 + i * 1000L)), num(leq[i]), num(max[i]));
        }
        return b.toString();
    }

    private static String num(float v) {
        return Float.isNaN(v) || Float.isInfinite(v) ? "" : Levels.fmt(v);
    }

    private static void row(StringBuilder b, String... cells) {
        for (int i = 0; i < cells.length; i++) {
            if (i > 0) b.append(';');
            b.append(cells[i]);
        }
        b.append("\r\n");
    }
}
