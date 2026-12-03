package cz.tskgis.rtkfoto.gnss;

import java.io.ByteArrayOutputStream;

/**
 * Builds UBX-CFG-VALSET messages so the ZED-F9P emits the sentences we need
 * on its USB port (GGA for position/fix, GST for accuracy, RMC for date).
 * Applied to the RAM layer, best-effort — if the board ignores it, GGA is
 * usually on by default anyway.
 */
public final class UbxConfig {
    private UbxConfig() {}

    // CFG-MSGOUT-NMEA_ID_*_USB config keys (u-blox F9 interface description)
    private static final long K_GGA = 0x209100BBL;
    private static final long K_GST = 0x209100D6L;
    private static final long K_RMC = 0x209100AEL;
    private static final long K_GSA = 0x209100C1L;
    private static final long K_GSV = 0x209100C7L;
    private static final long K_GLL = 0x209100CAL;
    private static final long K_VTG = 0x209100B1L;
    // Measurement / navigation rate
    private static final long K_RATE_MEAS = 0x30210001L; // U2, ms between measurements
    private static final long K_RATE_NAV = 0x30210002L;  // U2, measurements per nav solution

    /**
     * Enable GGA+GST+RMC on USB, silence the rest, and bump the solution rate to
     * 5 Hz so each photo (up to 4/s) gets a fresh position. RAM layer, best effort.
     */
    public static byte[] enableNmeaUsb() {
        ByteArrayOutputStream cfg = new ByteArrayOutputStream();
        // header: version=0, layers=RAM(0x01), reserved 0x00 0x00
        cfg.write(0x00); cfg.write(0x01); cfg.write(0x00); cfg.write(0x00);
        keyU1(cfg, K_GGA, 1);
        keyU1(cfg, K_GST, 1);
        keyU1(cfg, K_RMC, 1);
        keyU1(cfg, K_GSA, 5); // ~1 Hz (every 5th solution at 5 Hz) — for satellite diagnostics
        keyU1(cfg, K_GSV, 5); // ~1 Hz — satellites in view + SNR
        keyU1(cfg, K_GLL, 0);
        keyU1(cfg, K_VTG, 0);
        keyU2(cfg, K_RATE_MEAS, 200); // 200 ms = 5 Hz
        keyU2(cfg, K_RATE_NAV, 1);
        return frame(0x06, 0x8A, cfg.toByteArray());
    }

    /** Poll request for UBX-MON-RF (antenna status / jamming / AGC). */
    public static byte[] pollMonRf() {
        return frame(0x0A, 0x38, new byte[0]);
    }

    private static void keyU1(ByteArrayOutputStream o, long key, int val) {
        writeKey(o, key);
        o.write(val & 0xFF);
    }

    private static void keyU2(ByteArrayOutputStream o, long key, int val) {
        writeKey(o, key);
        o.write(val & 0xFF);
        o.write((val >> 8) & 0xFF);
    }

    private static void writeKey(ByteArrayOutputStream o, long key) {
        o.write((int) (key & 0xFF));
        o.write((int) ((key >> 8) & 0xFF));
        o.write((int) ((key >> 16) & 0xFF));
        o.write((int) ((key >> 24) & 0xFF));
    }

    private static byte[] frame(int cls, int id, byte[] payload) {
        int len = payload.length;
        byte[] out = new byte[8 + len];
        out[0] = (byte) 0xB5; out[1] = 0x62;
        out[2] = (byte) cls;  out[3] = (byte) id;
        out[4] = (byte) (len & 0xFF);
        out[5] = (byte) ((len >> 8) & 0xFF);
        System.arraycopy(payload, 0, out, 6, len);
        int a = 0, b = 0;
        for (int i = 2; i < 6 + len; i++) { a = (a + (out[i] & 0xFF)) & 0xFF; b = (b + a) & 0xFF; }
        out[6 + len] = (byte) a;
        out[7 + len] = (byte) b;
        return out;
    }
}
