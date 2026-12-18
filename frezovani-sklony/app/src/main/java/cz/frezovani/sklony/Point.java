package cz.frezovani.sklony;

/** Jeden změřený bod: sklon, poloha a staničení. Čistá Java (testuje se i mimo Android). */
public final class Point {
    public long id;
    public long projectId;
    public int seq;
    public long time;

    /** Opravený sklon v %, kladný = vozovka klesá vpravo (ve směru staničení). */
    public double slope;
    /** Surový úhel ze senzoru ve stupních, před kalibrací (pro kontrolu). */
    public double raw = Double.NaN;
    /** Rozptyl (max − min) sklonu v % během průměrování; NaN = zadáno ručně. */
    public double spread = Double.NaN;

    public double lat = Double.NaN;
    public double lon = Double.NaN;
    public double alt = Double.NaN;
    /** Přesnost polohy v metrech (NaN = neznámá). */
    public double acc = Double.NaN;
    public int sats = -1;

    /** Staničení v metrech. */
    public double chainage;
    public String note = "";
    public String source = "";

    public boolean hasPos() {
        return !Double.isNaN(lat) && !Double.isNaN(lon);
    }

    /** Sklon ve stupních. */
    public double angle() {
        return Units.pctToDeg(slope);
    }
}
