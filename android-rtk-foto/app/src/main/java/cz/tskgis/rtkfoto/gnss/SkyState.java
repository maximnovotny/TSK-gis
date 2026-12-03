package cz.tskgis.rtkfoto.gnss;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Snapshot of satellites in view + antenna/RF health, for the sky-check screen. */
public class SkyState {
    public volatile List<SatInfo> sats = new ArrayList<>(); // in view (from GSV)
    public volatile int usedCount = 0;      // from GSA
    public volatile double pdop = 0, hdop = 0, vdop = 0;
    public volatile int gsaFix = 0;         // 1 none, 2 = 2D, 3 = 3D
    public volatile long gsvMs = 0;

    // Antenna / RF health (from UBX-MON-RF)
    public volatile int antStatus = -1;     // 0 INIT,1 DONTKNOW,2 OK,3 SHORT,4 OPEN
    public volatile int antPower = -1;      // 0 OFF,1 ON,2 DONTKNOW
    public volatile int jamState = -1;      // 0 unknown,1 ok,2 warning,3 critical
    public volatile int jamInd = -1;        // 0..255
    public volatile int agc = -1;           // 0..8191
    public volatile int noise = -1;
    public volatile long monRfMs = 0;

    public int inView() { return sats.size(); }

    public int withSignal(int minSnr) {
        int n = 0;
        for (SatInfo s : sats) if (s.snr >= minSnr) n++;
        return n;
    }

    public int maxSnr() {
        int m = 0;
        for (SatInfo s : sats) if (s.snr > m) m = s.snr;
        return m;
    }

    public Map<String, int[]> perConstellation() {
        // constellation -> [inView, withSignal>=20]
        Map<String, int[]> map = new LinkedHashMap<>();
        for (SatInfo s : sats) {
            int[] c = map.get(s.constellation);
            if (c == null) { c = new int[]{0, 0}; map.put(s.constellation, c); }
            c[0]++;
            if (s.snr >= 20) c[1]++;
        }
        return map;
    }

    public String antStatusText() {
        switch (antStatus) {
            case 2: return "OK";
            case 3: return "ZKRAT (short)";
            case 4: return "NEPŘIPOJENO (open)";
            case 0: return "inicializace";
            case 1: return "neznámý";
            default: return "—";
        }
    }

    public String antPowerText() {
        switch (antPower) {
            case 1: return "zapnuto";
            case 0: return "VYPNUTO";
            case 2: return "neznámé";
            default: return "—";
        }
    }

    public String jamText() {
        switch (jamState) {
            case 1: return "bez rušení";
            case 2: return "varování – rušení";
            case 3: return "silné rušení!";
            default: return "—";
        }
    }
}
