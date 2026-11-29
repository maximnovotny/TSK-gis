package cz.tskgis.rtkfoto.ntrip;

public class Mountpoint {
    public final String name;
    public final String format;   // e.g. RTCM 3.2
    public final String nav;      // e.g. GPS+GLO+GAL+BDS

    public Mountpoint(String name, String format, String nav) {
        this.name = name;
        this.format = format;
        this.nav = nav;
    }

    public String detail() {
        StringBuilder sb = new StringBuilder();
        if (format != null && !format.isEmpty()) sb.append(format);
        if (nav != null && !nav.isEmpty()) { if (sb.length() > 0) sb.append(" · "); sb.append(nav); }
        return sb.toString();
    }
}
