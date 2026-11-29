package cz.tskgis.rtkfoto.data;

import cz.tskgis.rtkfoto.core.FixType;

/** One measured point, optionally linked to a photo. */
public class MeasuredPoint {
    public String name;
    public double lat, lon;
    public double altMsl;     // orthometric height (m)
    public double altEllip;   // ellipsoidal height (m, WGS84)
    public float hAccM;       // horizontal accuracy (m)
    public FixType fix = FixType.NONE;
    public int sats;
    public long timeMs;
    public String photo;      // JPG file name inside the project folder, or null

    public MeasuredPoint() {}

    public String toCsv() {
        return esc(name) + ";" +
                f(lat, 8) + ";" + f(lon, 8) + ";" +
                f(altMsl, 3) + ";" + f(altEllip, 3) + ";" +
                f(hAccM, 3) + ";" + fix.name() + ";" + sats + ";" +
                timeMs + ";" + esc(photo == null ? "" : photo);
    }

    public static MeasuredPoint fromCsv(String line) {
        String[] p = line.split(";", -1);
        if (p.length < 10) return null;
        try {
            MeasuredPoint m = new MeasuredPoint();
            m.name = p[0];
            m.lat = Double.parseDouble(p[1]);
            m.lon = Double.parseDouble(p[2]);
            m.altMsl = pd(p[3]);
            m.altEllip = pd(p[4]);
            m.hAccM = (float) pd(p[5]);
            try { m.fix = FixType.valueOf(p[6]); } catch (Exception e) { m.fix = FixType.NONE; }
            m.sats = pi(p[7]);
            m.timeMs = Long.parseLong(p[8]);
            m.photo = p[9].isEmpty() ? null : p[9];
            return m;
        } catch (Exception e) {
            return null;
        }
    }

    private static String esc(String s) { return s == null ? "" : s.replace(";", ",").replace("\n", " "); }
    private static String f(double v, int dec) { return String.format(java.util.Locale.US, "%." + dec + "f", v); }
    private static double pd(String s) { try { return Double.parseDouble(s); } catch (Exception e) { return 0; } }
    private static int pi(String s) { try { return Integer.parseInt(s); } catch (Exception e) { return 0; } }
}
