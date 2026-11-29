package cz.tskgis.rtkfoto.core;

/** One position sample used to build a trajectory and to geotag photos. */
public class PositionSample {
    public final long timeMs;      // System.currentTimeMillis()
    public final double lat, lon;
    public final double altMsl, altEllip;
    public final float hAccM;
    public final FixType fix;
    public final int sats;

    public PositionSample(long timeMs, double lat, double lon, double altMsl, double altEllip,
                          float hAccM, FixType fix, int sats) {
        this.timeMs = timeMs;
        this.lat = lat;
        this.lon = lon;
        this.altMsl = altMsl;
        this.altEllip = altEllip;
        this.hAccM = hAccM;
        this.fix = fix;
        this.sats = sats;
    }
}
