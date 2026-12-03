package cz.tskgis.rtkfoto.gnss;

/** One satellite in view (from NMEA GSV). */
public class SatInfo {
    public final String constellation; // GPS, GLONASS, Galileo, BeiDou, QZSS, SBAS, GNSS
    public final int prn;
    public final int elev;   // degrees, 0..90
    public final int azim;   // degrees, 0..359
    public final int snr;    // C/N0 dB-Hz, 0 = not tracked
    public boolean used;     // in the position solution (from GSA)

    public SatInfo(String constellation, int prn, int elev, int azim, int snr) {
        this.constellation = constellation;
        this.prn = prn;
        this.elev = elev;
        this.azim = azim;
        this.snr = snr;
    }

    public static String constellationFromTalker(String talker) {
        if (talker == null || talker.length() < 2) return "GNSS";
        switch (talker.substring(0, 2)) {
            case "GP": return "GPS";
            case "GL": return "GLONASS";
            case "GA": return "Galileo";
            case "GB": case "BD": return "BeiDou";
            case "GQ": return "QZSS";
            case "GN": return "GNSS";
            default:   return "GNSS";
        }
    }

    public static int colorFor(String constellation) {
        switch (constellation) {
            case "GPS":     return 0xFF34C759; // green
            case "GLONASS": return 0xFFFF9500; // orange
            case "Galileo": return 0xFF007AFF; // blue
            case "BeiDou":  return 0xFFFF3B30; // red
            case "QZSS":    return 0xFFAF52DE; // purple
            case "SBAS":    return 0xFF8E8E93; // gray
            default:        return 0xFF5AC8FA; // light blue
        }
    }
}
