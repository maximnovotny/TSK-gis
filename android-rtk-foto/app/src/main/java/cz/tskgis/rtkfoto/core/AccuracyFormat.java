package cz.tskgis.rtkfoto.core;

import cz.tskgis.rtkfoto.R;

/**
 * Turns a technical GNSS state into something a non-surveyor understands:
 * a colour, a plain-language title and a short subtitle with a readable number.
 */
public final class AccuracyFormat {

    public static final class Display {
        public final int colorRes;   // R.color.*
        public final String title;   // e.g. "Přesné"
        public final String subtitle;// e.g. "±1.4 cm · centimetrová přesnost"
        public final String badge;   // short, e.g. "±1.4 cm"
        public Display(int colorRes, String title, String subtitle, String badge) {
            this.colorRes = colorRes;
            this.title = title;
            this.subtitle = subtitle;
            this.badge = badge;
        }
    }

    private AccuracyFormat() {}

    /** Human-friendly distance: cm under a metre, otherwise metres. */
    public static String distance(float metres) {
        if (Float.isNaN(metres) || metres < 0) return "—";
        if (metres < 1.0f) {
            return String.format(java.util.Locale.US, "%.1f cm", metres * 100f);
        } else if (metres < 10.0f) {
            return String.format(java.util.Locale.US, "%.2f m", metres);
        } else {
            return String.format(java.util.Locale.US, "%.1f m", metres);
        }
    }

    public static Display of(GnssState s) {
        boolean stale = s.hasPosition && s.fixAgeMs > 8000;
        if (!s.hasPosition || s.fix == FixType.NONE) {
            return new Display(R.color.acc_none, "Hledám signál",
                    "Vyjděte na otevřené místo…", "—");
        }
        String dist = distance(s.hAccM);
        String badge = "±" + dist;
        switch (s.fix) {
            case RTK_FIXED:
                return new Display(R.color.acc_fixed, "Přesné",
                        "±" + dist + " · centimetrová přesnost", badge);
            case FLOAT:
                return new Display(R.color.acc_float, "Zpřesňuji…",
                        "±" + dist + " · chvíli vyčkejte na přesné", badge);
            case DGPS:
                return new Display(R.color.acc_dgps, "Zhruba",
                        "±" + dist + " · zatím ne centimetry", badge);
            case SINGLE:
                return new Display(R.color.acc_single, "Běžná GPS",
                        "±" + dist + " · připojte korekce RTK", badge);
            case BACKUP:
                return new Display(R.color.acc_backup, "Záložní GPS (telefon)",
                        "±" + dist + " · připojte SparkFun pro přesnost", badge);
            default:
                return new Display(R.color.acc_none, "Hledám signál", "", "—");
        }
    }
}
