package cz.tskgis.rtkfoto.gnss;

import cz.tskgis.rtkfoto.core.FixType;

/** A rich parsed position epoch from the receiver. */
public class GnssFix {
    public boolean valid;
    public double lat, lon;
    public double altMsl;       // orthometric (geoid) height
    public double geoidSep;     // geoid separation (m)
    public double altEllip;     // ellipsoidal height = altMsl + geoidSep
    public int quality;         // raw GGA quality
    public FixType fix = FixType.NONE;
    public int sats;
    public double hdop;
    public float hAccM = Float.NaN;  // horizontal accuracy (m)
    public boolean hasRealAccuracy;  // true when derived from GST
    public long utcMs;          // GNSS UTC epoch, or 0 if unknown
    public long systemMs;       // System.currentTimeMillis() when parsed
    public String rawGga;       // the original GGA sentence (to forward to the caster)
}
