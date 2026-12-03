package cz.tskgis.rtkfoto.gnss;

/**
 * Minimal UBX binary stream parser — scans for 0xB5 0x62 frames and extracts
 * UBX-MON-RF (antenna status/power, jamming, AGC, noise) for the sky-check.
 * Fed the same raw byte stream as the NMEA parser (sync bytes don't collide).
 */
public class UbxParser {

    public interface Listener {
        void onMonRf(int antStatus, int antPower, int jamState, int jamInd, int agc, int noise);
    }

    private final Listener listener;

    private static final int S_SYNC1 = 0, S_SYNC2 = 1, S_CLASS = 2, S_ID = 3,
            S_LEN1 = 4, S_LEN2 = 5, S_PAYLOAD = 6, S_CKA = 7, S_CKB = 8;
    private int state = S_SYNC1;
    private int cls, id, len, idx, ckA, ckB, calcA, calcB;
    private byte[] payload = new byte[256];

    public UbxParser(Listener l) { this.listener = l; }

    public void feed(byte[] data, int n) {
        for (int i = 0; i < n; i++) step(data[i] & 0xFF);
    }

    private void step(int b) {
        switch (state) {
            case S_SYNC1: if (b == 0xB5) state = S_SYNC2; break;
            case S_SYNC2: state = (b == 0x62) ? S_CLASS : S_SYNC1; break;
            case S_CLASS: cls = b; calcA = b; calcB = b; state = S_ID; break;
            case S_ID: id = b; csum(b); state = S_LEN1; break;
            case S_LEN1: len = b; csum(b); state = S_LEN2; break;
            case S_LEN2:
                len |= (b << 8); csum(b); idx = 0;
                if (len > payload.length) {
                    if (len > 4096) { state = S_SYNC1; break; } // sanity cap
                    payload = new byte[len];
                }
                state = (len == 0) ? S_CKA : S_PAYLOAD;
                break;
            case S_PAYLOAD:
                if (idx < payload.length) payload[idx] = (byte) b;
                csum(b); idx++;
                if (idx >= len) state = S_CKA;
                break;
            case S_CKA: ckA = b; state = S_CKB; break;
            case S_CKB:
                ckB = b;
                if (ckA == (calcA & 0xFF) && ckB == (calcB & 0xFF)) dispatch();
                state = S_SYNC1;
                break;
        }
    }

    private void csum(int b) { calcA = (calcA + b) & 0xFF; calcB = (calcB + calcA) & 0xFF; }

    private void dispatch() {
        if (cls == 0x0A && id == 0x38) parseMonRf();
    }

    private void parseMonRf() {
        // version(1) nBlocks(1) reserved(2), then nBlocks * 24 bytes
        if (len < 4) return;
        int nBlocks = payload[1] & 0xFF;
        if (nBlocks < 1) return;
        int o = 4; // first block (L1)
        if (o + 24 > len) return;
        int flags = payload[o + 1] & 0xFF;
        int jamState = flags & 0x03;
        int antStatus = payload[o + 2] & 0xFF;
        int antPower = payload[o + 3] & 0xFF;
        int noise = u16(o + 12);
        int agc = u16(o + 14);
        int jamInd = payload[o + 16] & 0xFF;
        if (listener != null) listener.onMonRf(antStatus, antPower, jamState, jamInd, agc, noise);
    }

    private int u16(int off) {
        return (payload[off] & 0xFF) | ((payload[off + 1] & 0xFF) << 8);
    }
}
