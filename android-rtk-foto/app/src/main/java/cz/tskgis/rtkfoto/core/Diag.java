package cz.tskgis.rtkfoto.core;

import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.Date;
import java.util.Locale;

/**
 * Lightweight global diagnostics: a rolling log plus a few live fields the
 * Diagnostics screen shows, so USB / NTRIP problems are visible on the device.
 */
public final class Diag {
    private Diag() {}

    private static final ArrayDeque<String> LINES = new ArrayDeque<>();
    private static final SimpleDateFormat TS = new SimpleDateFormat("HH:mm:ss", Locale.US);

    // live fields
    public static volatile String usbInfo = "—";
    public static volatile boolean usbOpen = false;
    public static volatile long nmeaCount = 0;
    public static volatile long ggaCount = 0;
    public static volatile int quality = -1;
    public static volatile int sats = 0;
    public static volatile String ntripState = "vypnuto";
    public static volatile long rtcmBytes = 0;
    public static volatile long lastRtcmMs = 0;   // when the last correction chunk arrived
    public static volatile int reconnects = 0;    // NTRIP reconnect attempts
    public static volatile String antInfo = "—";  // antenna/RF summary from UBX-MON-RF
    public static volatile String lastError = "";

    public static synchronized void log(String msg) {
        LINES.addLast(TS.format(new Date()) + "  " + msg);
        while (LINES.size() > 250) LINES.removeFirst();
    }

    public static synchronized void error(String msg) {
        lastError = msg;
        log("CHYBA: " + msg);
    }

    public static synchronized String dump() {
        StringBuilder sb = new StringBuilder();
        for (String l : LINES) sb.append(l).append('\n');
        return sb.toString();
    }

    public static synchronized void reset() {
        LINES.clear();
        nmeaCount = 0; ggaCount = 0; rtcmBytes = 0; reconnects = 0; lastError = "";
    }
}
