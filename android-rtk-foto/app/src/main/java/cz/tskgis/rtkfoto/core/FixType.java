package cz.tskgis.rtkfoto.core;

/**
 * GNSS fix quality, mapped from the NMEA GGA quality indicator (field 6),
 * plus BACKUP for the phone's own GPS when the SparkFun is not connected.
 */
public enum FixType {
    NONE,        // no position
    SINGLE,      // autonomous GPS (quality 1) ~ metres
    DGPS,        // differential (quality 2) ~ sub-metre
    FLOAT,       // RTK float (quality 5) ~ decimetres
    RTK_FIXED,   // RTK fixed (quality 4) ~ centimetres
    BACKUP;      // phone's internal GPS fallback

    public static FixType fromGga(int quality) {
        switch (quality) {
            case 1: return SINGLE;
            case 2: return DGPS;
            case 4: return RTK_FIXED;
            case 5: return FLOAT;
            case 3: return DGPS;   // PPS, treat as sub-metre
            case 6: return SINGLE; // dead reckoning
            default: return NONE;
        }
    }

    /** True when the point is good enough for survey-grade (cm) work. */
    public boolean isPrecise() {
        return this == RTK_FIXED;
    }
}
