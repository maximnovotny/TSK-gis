package cz.tskgis.rtkfoto.core;

/** Immutable snapshot of the current positioning state, pushed to the UI. */
public class GnssState {
    public final boolean usbConnected;     // SparkFun attached and streaming
    public final boolean ntripConnected;   // corrections flowing from caster
    public final boolean hasPosition;
    public final FixType fix;
    public final double lat, lon;
    public final double altMsl;            // orthometric height (m)
    public final float hAccM;              // horizontal accuracy estimate (m)
    public final int sats;
    public final long bytesRtcm;           // total correction bytes received
    public final long fixAgeMs;            // ms since the last position update
    public final String note;              // short status note (errors etc.)

    public GnssState(boolean usbConnected, boolean ntripConnected, boolean hasPosition,
                     FixType fix, double lat, double lon, double altMsl, float hAccM,
                     int sats, long bytesRtcm, long fixAgeMs, String note) {
        this.usbConnected = usbConnected;
        this.ntripConnected = ntripConnected;
        this.hasPosition = hasPosition;
        this.fix = fix;
        this.lat = lat;
        this.lon = lon;
        this.altMsl = altMsl;
        this.hAccM = hAccM;
        this.sats = sats;
        this.bytesRtcm = bytesRtcm;
        this.fixAgeMs = fixAgeMs;
        this.note = note;
    }

    public static GnssState empty() {
        return new GnssState(false, false, false, FixType.NONE,
                0, 0, 0, Float.NaN, 0, 0, 0, null);
    }
}
