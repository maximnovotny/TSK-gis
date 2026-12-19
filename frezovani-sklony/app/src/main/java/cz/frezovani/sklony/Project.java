package cz.frezovani.sklony;

/** Měřený úsek silnice. Čistá Java. */
public final class Project {
    public static final int CHAIN_GPS = 0;
    public static final int CHAIN_STEP = 1;

    public long id;
    public String name = "";
    public String road = "";
    public String note = "";
    /** Počáteční staničení v metrech. */
    public double startChainage;
    /** Jak se počítá staničení dalšího bodu: z GPS vzdálenosti, nebo pevným krokem. */
    public int chainMode = CHAIN_GPS;
    /** Krok v metrech (režim krok, a jako náhrada, když chybí GPS). */
    public double step = 10;
    /** Staničení během měření klesá (jde se proti směru staničení). */
    public boolean descending;
    /** Cílový sklon v % pro další body (kladný = klesá vpravo); NaN = bez cíle. */
    public double target = Double.NaN;
    /** Tolerance ± v %. */
    public double tol = 0.5;
    public long created;

    // Jen pro seznam úseků.
    public int count;
    public long lastTime;

    public boolean hasTarget() {
        return !Double.isNaN(target);
    }

    public int direction() {
        return descending ? -1 : 1;
    }
}
