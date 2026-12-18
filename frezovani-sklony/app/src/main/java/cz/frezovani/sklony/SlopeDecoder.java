package cz.frezovani.sklony;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Převádí bajty ze sklonoměru (Bluetooth LE notifikace nebo sériová linka) na úhel ve stupních.
 *
 * Podporované formáty:
 *  - text po řádcích: „2.45“, „S:2.45“ (sklon v %), „D:1.40“ (úhel ve °), „2,45 %“, „1.4°“,
 *    „BTN“ = stisk tlačítka na lati (zapíše bod);
 *  - WitMotion binárně: BLE paket 0x55 0x61 (20 B) i sériový úhlový paket 0x55 0x53 (11 B).
 *
 * V automatickém režimu se formát pozná sám podle prvních platných dat.
 * Čistá Java, testuje se na JVM.
 */
public final class SlopeDecoder {
    public static final int AUTO = 0;
    public static final int TEXT = 1;
    public static final int WIT = 2;

    public static final int AXIS_ROLL = 0;
    public static final int AXIS_PITCH = 1;

    /** Kolik platných dat za sebou je potřeba, než se automatika rozhodne pro formát. */
    private static final int LOCK_AFTER = 2;

    public interface Sink {
        void onAngle(double degrees);

        void onButton();

        /** Doplňující údaj pro displej (např. oba úhly WitMotion), smí být null. */
        void onDetail(String detail);
    }

    private final int mode;
    private int locked;
    /** Číslo bez jednotky v textovém formátu znamená stupně (jinak procenta). */
    public boolean plainDegrees;
    /** Který úhel z WitMotion je sklon lati. */
    public int witAxis = AXIS_ROLL;

    private final byte[] line = new byte[160];
    private int lineLen;
    private boolean lineDirty;
    private int textGood;

    private final byte[] wbuf = new byte[256];
    private int wlen;
    private int witGood;

    public SlopeDecoder(int mode) {
        this.mode = mode;
        this.locked = mode == AUTO ? 0 : mode;
    }

    /** Rozpoznaný formát: 0 = zatím neznámý, TEXT nebo WIT. */
    public int format() {
        return locked;
    }

    public void reset() {
        lineLen = 0;
        lineDirty = false;
        wlen = 0;
        textGood = 0;
        witGood = 0;
        locked = mode == AUTO ? 0 : mode;
    }

    public void feed(byte[] data, int off, int len, Sink sink) {
        if (data == null || len <= 0) return;
        if (locked != WIT) feedText(data, off, len, sink);
        if (locked != TEXT) feedWit(data, off, len, sink);
    }

    public void feed(byte[] data, Sink sink) {
        if (data != null) feed(data, 0, data.length, sink);
    }

    /**
     * Zařízení, která posílají hodnotu bez konce řádku (každá BLE notifikace = jedna hodnota):
     * zdroj zavolá flush, když chvíli nepřišla další data.
     */
    public void flush(Sink sink) {
        if (locked != WIT && lineLen > 0) endLine(sink);
    }

    // ------------------------------------------------------------------ text

    private void feedText(byte[] d, int off, int len, Sink sink) {
        for (int i = off; i < off + len; i++) {
            int b = d[i] & 0xFF;
            if (b == '\n' || b == '\r') {
                if (lineLen > 0 || lineDirty) endLine(sink);
                continue;
            }
            if (b < 0x20 && b != '\t') {
                lineDirty = true; // binární data, takový řádek nepatří textovému formátu
                continue;
            }
            if (lineLen >= line.length) {
                lineDirty = true;
                lineLen = 0;
                continue;
            }
            line[lineLen++] = (byte) b;
        }
    }

    private void endLine(Sink sink) {
        boolean dirty = lineDirty;
        String s = new String(line, 0, lineLen, StandardCharsets.UTF_8);
        lineLen = 0;
        lineDirty = false;
        if (dirty) {
            textGood = 0;
            return;
        }
        Parsed p = parseLine(s, plainDegrees);
        if (p == null) {
            if (locked == 0) textGood = 0;
            return;
        }
        if (locked == 0) {
            if (++textGood < LOCK_AFTER) return;
            locked = TEXT;
            wlen = 0;
        }
        if (p.button) sink.onButton();
        if (!Double.isNaN(p.degrees)) sink.onAngle(p.degrees);
    }

    /** Výsledek jednoho textového řádku. */
    public static final class Parsed {
        public double degrees = Double.NaN;
        public boolean button;
    }

    private static final Pattern VALUE = Pattern.compile(
            "([A-Z]*)\\s*[:=]?\\s*([-+\u2212]?\\d+(?:[.,]\\d+)?)\\s*(%|\u00b0|DEG|PCT)?");
    private static final Pattern WORD = Pattern.compile("[A-Z]+");

    /** Rozebere jeden řádek; null = nic užitečného. */
    public static Parsed parseLine(String raw, boolean plainDegrees) {
        if (raw == null) return null;
        String s = raw.trim().toUpperCase(Locale.ROOT);
        if (s.isEmpty()) return null;
        Parsed p = new Parsed();
        Matcher w = WORD.matcher(s);
        while (w.find()) {
            if (isButtonWord(w.group())) {
                p.button = true;
                break;
            }
        }
        Matcher m = VALUE.matcher(s);
        while (m.find()) {
            String key = m.group(1);
            int unit = unitOfKey(key, plainDegrees);
            if (unit < 0) continue; // neznámý klíč (teplota, baterie…), hledáme dál
            String suffix = m.group(3);
            if (suffix != null) unit = suffix.equals("%") || suffix.equals("PCT") ? 0 : 1;
            double v = Units.parse(m.group(2));
            if (Double.isNaN(v)) continue;
            double deg = unit == 0 ? Units.pctToDeg(v) : v;
            if (Math.abs(deg) > 45) continue; // nesmysl, lať po silnici takový sklon nemá
            p.degrees = deg;
            break;
        }
        if (!p.button && Double.isNaN(p.degrees)) return null;
        return p;
    }

    private static boolean isButtonWord(String w) {
        switch (w) {
            case "BTN":
            case "BUTTON":
            case "KEY":
            case "REC":
            case "TRIG":
            case "ZAPSAT":
                return true;
            default:
                return false;
        }
    }

    /** 0 = procenta, 1 = stupně, −1 = neznámý klíč. */
    private static int unitOfKey(String key, boolean plainDegrees) {
        switch (key) {
            case "":
                return plainDegrees ? 1 : 0;
            case "S":
            case "SL":
            case "SLOPE":
            case "SKLON":
            case "PCT":
            case "PROC":
            case "PERCENT":
            case "GRADE":
                return 0;
            case "D":
            case "DEG":
            case "A":
            case "ANG":
            case "ANGLE":
            case "UHEL":
            case "INC":
            case "TILT":
                return 1;
            default:
                return -1;
        }
    }

    // ------------------------------------------------------------------ WitMotion

    private void feedWit(byte[] d, int off, int len, Sink sink) {
        for (int i = off; i < off + len; i++) {
            if (wlen == wbuf.length) {
                // Plný buffer bez platného paketu: zahodit polovinu.
                System.arraycopy(wbuf, wbuf.length / 2, wbuf, 0, wbuf.length / 2);
                wlen = wbuf.length / 2;
            }
            wbuf[wlen++] = d[i];
        }
        int i = 0;
        while (wlen - i >= 2) {
            if ((wbuf[i] & 0xFF) != 0x55) {
                i++;
                continue;
            }
            int type = wbuf[i + 1] & 0xFF;
            if (type == 0x61 || type == 0x71) {
                if (wlen - i < 20) break;
                if (type == 0x61) {
                    double ax = s16(i + 2) / 32768.0 * 16;
                    double ay = s16(i + 4) / 32768.0 * 16;
                    double az = s16(i + 6) / 32768.0 * 16;
                    double g = Math.sqrt(ax * ax + ay * ay + az * az);
                    if (g < 0.3 || g > 2.5) { // není to paket, jen náhodný bajt 0x55
                        i++;
                        continue;
                    }
                    double roll = s16(i + 14) / 32768.0 * 180;
                    double pitch = s16(i + 16) / 32768.0 * 180;
                    witAngles(roll, pitch, sink);
                }
                i += 20;
                continue;
            }
            if (type >= 0x50 && type <= 0x5F) {
                if (wlen - i < 11) break;
                int sum = 0;
                for (int k = 0; k < 10; k++) sum += wbuf[i + k] & 0xFF;
                if ((sum & 0xFF) != (wbuf[i + 10] & 0xFF)) {
                    i++;
                    continue;
                }
                if (type == 0x53) {
                    double roll = s16(i + 2) / 32768.0 * 180;
                    double pitch = s16(i + 4) / 32768.0 * 180;
                    witAngles(roll, pitch, sink);
                }
                i += 11;
                continue;
            }
            i++;
        }
        if (i > 0) {
            System.arraycopy(wbuf, i, wbuf, 0, wlen - i);
            wlen -= i;
        }
    }

    private void witAngles(double roll, double pitch, Sink sink) {
        if (locked == 0) {
            if (++witGood < LOCK_AFTER) return;
            locked = WIT;
            lineLen = 0;
        }
        sink.onDetail("Roll " + Units.num(roll, 2, true) + "° · Pitch "
                + Units.num(pitch, 2, true) + "°");
        sink.onAngle(witAxis == AXIS_PITCH ? pitch : roll);
    }

    private int s16(int i) {
        return (short) ((wbuf[i] & 0xFF) | ((wbuf[i + 1] & 0xFF) << 8));
    }
}
