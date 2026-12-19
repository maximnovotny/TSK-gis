package cz.hlukomer;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.Locale;

/** Nastavení a poslední výsledek (pro widget i po restartu telefonu). */
final class Prefs {
    /** Doby měření, po kterých se měření samo zastaví [s]; 0 = bez omezení. */
    static final int[] LIMITS = {0, 60, 300, 900, 3600};
    static final String[] LIMIT_LABELS = {"Bez omezení", "1 minuta", "5 minut", "15 minut", "1 hodina"};

    private final SharedPreferences p;

    Prefs(Context c) {
        p = c.getSharedPreferences("hlukomer", Context.MODE_PRIVATE);
    }

    /** Korekce kalibrace vůči výchozí citlivosti [dB]. */
    double calibration() {
        return p.getFloat("cal", 0f);
    }

    void setCalibration(double db) {
        p.edit().putFloat("cal", (float) Math.max(-30, Math.min(30, db))).apply();
    }

    double offset() {
        return LevelMeter.DEFAULT_OFFSET + calibration();
    }

    int weighting() {
        return p.getInt("weighting", Weighting.A);
    }

    void setWeighting(int w) {
        p.edit().putInt("weighting", w).apply();
    }

    boolean slow() {
        return p.getBoolean("slow", false);
    }

    void setSlow(boolean slow) {
        p.edit().putBoolean("slow", slow).apply();
    }

    /** Automatické zastavení po tolika sekundách, 0 = nikdy. */
    int limit() {
        return p.getInt("limit", 0);
    }

    void setLimit(int seconds) {
        p.edit().putInt("limit", seconds).apply();
    }

    // ------------------------------------------------------------------ poslední výsledek

    /** Uložený výsledek měření (hodnoty už s kalibrací). */
    static final class Result {
        long end, duration;
        int weighting;
        double leq, max, min, l10, l90;
        float[] history = new float[0];
    }

    void saveResult(LevelMeter m, long end) {
        StringBuilder h = new StringBuilder();
        for (float v : m.history(60)) {
            if (h.length() > 0) h.append(';');
            h.append(Float.isInfinite(v) ? "-" : String.format(Locale.ROOT, "%.1f", v));
        }
        p.edit()
                .putLong("r_end", end)
                .putLong("r_dur", m.elapsedMs())
                .putInt("r_w", m.weighting)
                .putFloat("r_leq", (float) m.leq())
                .putFloat("r_max", (float) m.max())
                .putFloat("r_min", (float) m.min())
                .putFloat("r_l10", (float) m.percentile(10))
                .putFloat("r_l90", (float) m.percentile(90))
                .putString("r_hist", h.toString())
                .apply();
    }

    /** null, když se ještě neměřilo. */
    Result result() {
        if (!p.contains("r_end")) return null;
        Result r = new Result();
        r.end = p.getLong("r_end", 0);
        r.duration = p.getLong("r_dur", 0);
        r.weighting = p.getInt("r_w", Weighting.A);
        r.leq = p.getFloat("r_leq", Float.NaN);
        r.max = p.getFloat("r_max", Float.NaN);
        r.min = p.getFloat("r_min", Float.NaN);
        r.l10 = p.getFloat("r_l10", Float.NaN);
        r.l90 = p.getFloat("r_l90", Float.NaN);
        String h = p.getString("r_hist", "");
        if (!h.isEmpty()) {
            String[] parts = h.split(";");
            r.history = new float[parts.length];
            for (int i = 0; i < parts.length; i++) {
                try {
                    r.history[i] = parts[i].equals("-") ? Float.NEGATIVE_INFINITY : Float.parseFloat(parts[i]);
                } catch (NumberFormatException e) {
                    r.history[i] = Float.NaN;
                }
            }
        }
        return r;
    }
}
