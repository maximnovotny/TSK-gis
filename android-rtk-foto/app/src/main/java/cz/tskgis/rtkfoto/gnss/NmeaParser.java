package cz.tskgis.rtkfoto.gnss;

import cz.tskgis.rtkfoto.core.FixType;

import java.util.Calendar;
import java.util.TimeZone;

/**
 * Incremental NMEA 0183 parser for u-blox ZED-F9P output.
 * Handles GGA (position + fix quality), GST (accuracy) and RMC (date/time).
 * Call {@link #feed} with raw bytes; a complete GGA fires {@link Listener#onFix}.
 */
public class NmeaParser {

    public interface Listener {
        void onFix(GnssFix fix);
        void onSentence(String talkerType); // optional, for liveness ("GGA", "GST"...)
    }

    private final Listener listener;
    private final StringBuilder line = new StringBuilder(128);

    // carried state between sentences
    private double lastLatStd = Double.NaN, lastLonStd = Double.NaN;
    private int dd = -1, mm = -1, yy = -1; // date from RMC

    // --- satellites in view (GSV) + used (GSA) ---
    private final SkyState sky = new SkyState();
    private final java.util.LinkedHashMap<String, java.util.List<SatInfo>> gsvBuilding = new java.util.LinkedHashMap<>();
    private final java.util.LinkedHashMap<String, java.util.List<SatInfo>> gsvDone = new java.util.LinkedHashMap<>();
    private final java.util.HashSet<Integer> usedPrns = new java.util.HashSet<>();
    private long gsaCycleStart = 0;

    public SkyState sky() { return sky; }

    public NmeaParser(Listener l) { this.listener = l; }

    public void feed(byte[] data, int len) {
        for (int i = 0; i < len; i++) {
            char c = (char) (data[i] & 0xFF);
            if (c == '\n' || c == '\r') {
                if (line.length() > 0) { parseLine(line.toString()); line.setLength(0); }
            } else {
                if (line.length() < 200) line.append(c);
                else line.setLength(0);
            }
        }
    }

    private void parseLine(String s) {
        if (s.isEmpty() || s.charAt(0) != '$') return;
        int star = s.lastIndexOf('*');
        if (star > 0 && star + 2 < s.length() + 1) {
            // verify checksum when present
            try {
                int given = Integer.parseInt(s.substring(star + 1, Math.min(star + 3, s.length())).trim(), 16);
                int calc = 0;
                for (int i = 1; i < star; i++) calc ^= s.charAt(i);
                if (calc != given) return; // corrupt line
            } catch (Exception ignore) { /* tolerate missing checksum */ }
        }
        String body = (star > 0) ? s.substring(1, star) : s.substring(1);
        String[] f = body.split(",", -1);
        if (f[0].length() < 5) return;
        String talker = f[0].substring(0, 2);
        String type = f[0].substring(2); // drop talker (GP/GN/GL...)
        switch (type) {
            case "GGA": parseGga(f, s); break;
            case "GST": parseGst(f); break;
            case "RMC": parseRmc(f); break;
            case "GSV": parseGsv(f, talker); break;
            case "GSA": parseGsa(f); break;
            default: break;
        }
        if (listener != null) listener.onSentence(type);
    }

    private void parseGga(String[] f, String raw) {
        if (f.length < 15) return;
        GnssFix fix = new GnssFix();
        fix.rawGga = raw;
        fix.systemMs = System.currentTimeMillis();
        int quality = parseInt(f[6], 0);
        fix.quality = quality;
        fix.fix = FixType.fromGga(quality);
        Double lat = parseLat(f[2], f[3]);
        Double lon = parseLon(f[4], f[5]);
        if (lat == null || lon == null || quality == 0) {
            fix.valid = false;
            if (listener != null) listener.onFix(fix);
            return;
        }
        fix.valid = true;
        fix.lat = lat;
        fix.lon = lon;
        fix.sats = parseInt(f[7], 0);
        fix.hdop = parseDouble(f[8], 0);
        fix.altMsl = parseDouble(f[9], 0);
        fix.geoidSep = parseDouble(f[11], 0);
        fix.altEllip = fix.altMsl + fix.geoidSep;

        // accuracy
        if (!Double.isNaN(lastLatStd) && !Double.isNaN(lastLonStd)) {
            fix.hAccM = (float) Math.sqrt(lastLatStd * lastLatStd + lastLonStd * lastLonStd);
            fix.hasRealAccuracy = true;
        } else {
            fix.hAccM = estimateAccuracy(fix.fix, fix.hdop);
            fix.hasRealAccuracy = false;
        }

        // UTC time from GGA (hhmmss.ss) + date from last RMC
        fix.utcMs = buildUtc(f[1]);

        if (listener != null) listener.onFix(fix);
    }

    private void parseGst(String[] f) {
        // $--GST,time,rms,semi-major,semi-minor,orient,lat-std,lon-std,alt-std*cs
        if (f.length < 9) return;
        Double la = tryDouble(f[6]);
        Double lo = tryDouble(f[7]);
        if (la != null) lastLatStd = la;
        if (lo != null) lastLonStd = lo;
    }

    private void parseRmc(String[] f) {
        // date is field 9: ddmmyy
        if (f.length < 10) return;
        String d = f[9];
        if (d.length() == 6) {
            try {
                dd = Integer.parseInt(d.substring(0, 2));
                mm = Integer.parseInt(d.substring(2, 4));
                yy = 2000 + Integer.parseInt(d.substring(4, 6));
            } catch (Exception ignore) {}
        }
    }

    private void parseGsv(String[] f, String talker) {
        // $xxGSV,totalMsgs,msgNum,totalInView,[prn,elev,azim,snr]x4[,signalId]*cs
        if (f.length < 4) return;
        int totalMsgs = parseInt(f[1], 0);
        int msgNum = parseInt(f[2], 0);
        if (totalMsgs <= 0 || msgNum <= 0) return;
        String con = SatInfo.constellationFromTalker(talker);
        java.util.List<SatInfo> list;
        if (msgNum == 1 || !gsvBuilding.containsKey(con)) {
            list = new java.util.ArrayList<>();
            gsvBuilding.put(con, list);
        } else {
            list = gsvBuilding.get(con);
        }
        int satCount = (f.length - 4) / 4; // trailing signalId (if any) is dropped by integer div
        for (int i = 0; i < satCount; i++) {
            int b = 4 + i * 4;
            int prn = parseInt(f[b], 0);
            if (prn == 0) continue;
            int elev = parseInt(f[b + 1], 0);
            int azim = parseInt(f[b + 2], 0);
            int snr = parseInt(f[b + 3], 0); // empty field -> 0 (not tracked)
            list.add(new SatInfo(con, prn, elev, azim, snr));
        }
        if (msgNum >= totalMsgs) {
            gsvDone.put(con, list);
            gsvBuilding.remove(con);
            rebuildSky();
        }
    }

    private void rebuildSky() {
        java.util.List<SatInfo> all = new java.util.ArrayList<>();
        for (java.util.List<SatInfo> l : gsvDone.values()) all.addAll(l);
        for (SatInfo s : all) s.used = usedPrns.contains(s.prn);
        sky.sats = all;
        sky.gsvMs = System.currentTimeMillis();
    }

    private void parseGsa(String[] f) {
        // $xxGSA,mode,fixType,sat1..sat12,pdop,hdop,vdop[,systemId]*cs
        if (f.length < 17) return;
        long now = System.currentTimeMillis();
        if (now - gsaCycleStart > 800) { usedPrns.clear(); sky.gsaFix = 0; } // new epoch
        gsaCycleStart = now;
        int fixType = parseInt(f[2], 0);
        if (fixType > sky.gsaFix) sky.gsaFix = fixType;
        for (int i = 3; i <= 14 && i < f.length; i++) {
            int prn = parseInt(f[i], 0);
            if (prn > 0) usedPrns.add(prn);
        }
        sky.usedCount = usedPrns.size();
        sky.pdop = parseDouble(f[15], sky.pdop);
        sky.hdop = parseDouble(f[16], sky.hdop);
        if (f.length > 17) sky.vdop = parseDouble(f[17], sky.vdop);
    }

    private long buildUtc(String hhmmss) {
        if (yy < 0 || hhmmss.length() < 6) return 0;
        try {
            int h = Integer.parseInt(hhmmss.substring(0, 2));
            int mi = Integer.parseInt(hhmmss.substring(2, 4));
            int se = Integer.parseInt(hhmmss.substring(4, 6));
            Calendar c = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
            c.clear();
            c.set(yy, mm - 1, dd, h, mi, se);
            return c.getTimeInMillis();
        } catch (Exception e) { return 0; }
    }

    private static float estimateAccuracy(FixType fix, double hdop) {
        switch (fix) {
            case RTK_FIXED: return 0.02f;
            case FLOAT:     return 0.30f;
            case DGPS:      return 0.60f;
            case SINGLE:    return (float) Math.max(1.5, Math.min(12.0, 2.5 * Math.max(0.8, hdop)));
            default:        return Float.NaN;
        }
    }

    // --- field helpers ---
    private static Double parseLat(String v, String ns) {
        if (v.length() < 4) return null;
        try {
            double deg = Double.parseDouble(v.substring(0, 2));
            double min = Double.parseDouble(v.substring(2));
            double d = deg + min / 60.0;
            if ("S".equalsIgnoreCase(ns)) d = -d;
            return d;
        } catch (Exception e) { return null; }
    }
    private static Double parseLon(String v, String ew) {
        if (v.length() < 5) return null;
        try {
            double deg = Double.parseDouble(v.substring(0, 3));
            double min = Double.parseDouble(v.substring(3));
            double d = deg + min / 60.0;
            if ("W".equalsIgnoreCase(ew)) d = -d;
            return d;
        } catch (Exception e) { return null; }
    }
    private static int parseInt(String s, int def) { try { return Integer.parseInt(s.trim()); } catch (Exception e) { return def; } }
    private static double parseDouble(String s, double def) { try { return Double.parseDouble(s.trim()); } catch (Exception e) { return def; } }
    private static Double tryDouble(String s) { try { return Double.parseDouble(s.trim()); } catch (Exception e) { return null; } }
}
