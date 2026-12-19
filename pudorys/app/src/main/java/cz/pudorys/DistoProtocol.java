package cz.pudorys;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Textový protokol DISTA s klasickým Bluetooth (D8, D3a BT, A6): po stisku tlačítka
 * Bluetooth/měření pošle řádek se slovy GSI, např. {@code 31..00+00003387} = 3,387 m.
 *
 * <p>DISTO pak do 2 s čeká potvrzení, jinak ukáže „240“. Leica potvrzení nepopisuje;
 * odposlech originálního programu u D3a BT ukázal {@code cfm}. Když DISTO na potvrzení
 * odpoví chybou ({@code @E…}), zkusí se další varianta a zapamatuje se.
 *
 * <p>Měření z telefonu: povel {@code g} (jako u modulů Leica s rozhraním GSI). Leica ho pro D8
 * nepopisuje; když přístroj odpoví {@code @E203} (povel nerozpoznán), zkusí spojení další podobu
 * povelu ({@link #TRIGGERS}). Míra, která přijde na povel, se nepotvrzuje – je to odpověď.
 *
 * <p>Slovo GSI: 2 číslice WI (31 šikmá délka, 32 vodorovná, 33 převýšení, 21/22 úhly),
 * 4 znaky informací (6. znak = jednotka), znaménko, 8 nebo 16 číslic.
 */
final class DistoProtocol {
    /** Varianty potvrzení příjmu, v pořadí zkoušení. */
    static final String[] ACKS = {"cfm\r\n", "\r\n", ""};
    static final String[] ACK_NAMES = {"cfm (doporučeno)", "Prázdný řádek", "Nepotvrzovat"};
    /** Podoby povelu „změř“, v pořadí zkoušení. Části se posílají s odstupem {@link #STEP_MS}. */
    static final String[][] TRIGGERS = {{"g\r\n"}, {"o\r\n", "g\r\n"}, {"g\r"}, {"g"}};
    static final String[] TRIGGER_NAMES = {"g (výchozí)", "zapnout laser (o), pak g", "g + CR", "g bez konce řádku"};
    static final long STEP_MS = 700;
    /** Jak dlouho po povelu se míra bere jako odpověď na něj [ms]. */
    static final long TRIGGER_WINDOW = 8000;

    static final class Reading {
        double meters = Double.NaN;      // šikmá (přímá) délka
        double horizontal = Double.NaN;  // vodorovná délka, když ji DISTO pošle
        double height = Double.NaN;      // převýšení
        double angle = Double.NaN;       // úhel [°] (sklon), když ho DISTO pošle
        String raw;
    }

    interface Sink {
        void onReading(Reading r);

        /** DISTO hlásí chybu (např. „E203“) nebo varování. */
        void onDeviceError(String code, String line);
    }

    private static final Pattern WORD = Pattern.compile("\\*?(\\d{2})([0-9.]{3})([0-9.])([+-])(\\d{5,16})");
    private static final Pattern PLAIN = Pattern.compile("^\\s*([+-]?\\d{1,4}(?:[.,]\\d{1,6})?)\\s*(mm|cm|m)?\\s*$");

    int ackMode;
    /** Podoba povelu „změř“ ({@link #TRIGGERS}). */
    int triggerMode;
    /** Poslední chyba přišla po spuštění měření z telefonu / hned po našem potvrzení. */
    boolean errorAfterTrigger, errorAfterAck;
    /** Poslední míra přišla jako odpověď na povel z telefonu. */
    boolean lastFromTrigger;
    private final StringBuilder line = new StringBuilder();
    private long lastAckAt = -1;
    /** Kdy se naposledy měřilo z telefonu (−1 = na odpověď se nečeká). */
    private long triggerAt = -1;

    DistoProtocol(int ackMode) {
        this(ackMode, 0);
    }

    DistoProtocol(int ackMode, int triggerMode) {
        this.ackMode = Math.max(0, Math.min(ACKS.length - 1, ackMode));
        this.triggerMode = Math.max(0, Math.min(TRIGGERS.length - 1, triggerMode));
    }

    /**
     * Zpracuje přijatá data. Vrací bajty, které se mají hned poslat zpět (potvrzení), nebo null.
     * Varianta potvrzení se může změnit ({@link #ackMode}), volající si ji uloží.
     */
    byte[] feed(byte[] data, int n, long now, Sink sink) {
        StringBuilder out = null;
        for (int i = 0; i < n; i++) {
            char ch = (char) (data[i] & 0xFF);
            if (ch == '\r' || ch == '\n' || ch == 0x03 || ch == 0x04) {
                String l = line.toString().trim();
                line.setLength(0);
                if (l.isEmpty()) continue;
                String ack = handle(l, now, sink);
                if (ack != null && !ack.isEmpty()) {
                    if (out == null) out = new StringBuilder();
                    out.append(ack);
                }
            } else if (ch >= 0x20 && ch < 0x7F) {
                line.append(ch);
                if (line.length() > 512) line.setLength(0); // nesmysl bez konce řádku
            }
        }
        return out == null ? null : out.toString().getBytes(StandardCharsets.US_ASCII);
    }

    /** Spuštění měření z telefonu (ne všechna DISTA ho umí): části povelu k odeslání. */
    String[] trigger(long now) {
        triggerAt = now;
        return TRIGGERS[triggerMode];
    }

    /** Čeká se ještě na míru jako odpověď na povel? */
    boolean awaitingTrigger(long now) {
        return triggerAt >= 0 && now - triggerAt < TRIGGER_WINDOW;
    }

    private String handle(String l, long now, Sink sink) {
        if (l.startsWith("@E") || l.startsWith("@W")) {
            String code = l.substring(1).trim();
            errorAfterTrigger = awaitingTrigger(now);
            errorAfterAck = !errorAfterTrigger && lastAckAt >= 0 && now - lastAckAt < 3000;
            // Chyba hned po našem potvrzení = DISTO mu nerozumí: příště jiná varianta.
            if (errorAfterAck && l.startsWith("@E")) {
                ackMode = (ackMode + 1) % ACKS.length;
                lastAckAt = -1;
            }
            // Povel rozpoznán, jen měření selhalo (slabý odraz…): odpověď už nepřijde.
            if (errorAfterTrigger && !code.startsWith("E203")) triggerAt = -1;
            sink.onDeviceError(code, l);
            return null;
        }
        if (l.equals("?") || l.startsWith("@")) return null;
        Reading r = parse(l);
        if (r == null) return null;
        lastFromTrigger = awaitingTrigger(now);
        triggerAt = -1;
        sink.onReading(r);
        if (lastFromTrigger) return null;
        lastAckAt = now;
        return ACKS[ackMode];
    }

    /** Význam chybového kódu DISTA česky (prázdné, když ho neznáme). */
    static String explain(String code) {
        String c = code == null ? "" : code.replaceAll("[^0-9]", "");
        switch (c) {
            case "203": return "povel nerozpoznán";
            case "204": return "chyba výpočtu, zopakujte";
            case "240": return "chyba přenosu Bluetooth, zopakujte";
            case "252": return "přístroj je přehřátý";
            case "253": return "přístroj je moc studený";
            case "255": return "slabý odraz – zamiřte na světlejší plochu";
            case "256": return "příliš silný odraz – zamiřte na matnější plochu";
            case "257": return "moc světla v pozadí – zastiňte cíl";
            case "258": return "mimo rozsah měření";
            case "260": return "paprsek byl přerušen, zopakujte";
            default: return "";
        }
    }

    /** Řídicí znaky viditelně, pro záznam komunikace: g␍␊. */
    static String visible(byte[] b, int n) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < n; i++) {
            int ch = b[i] & 0xFF;
            if (ch == '\r') sb.append('␍');
            else if (ch == '\n') sb.append('␊');
            else if (ch >= 0x20 && ch < 0x7F) sb.append((char) ch);
            else sb.append(String.format(Locale.ROOT, "<%02X>", ch));
        }
        return sb.toString();
    }

    /** Rozluští řádek: slova GSI, nebo prosté číslo (např. „3.387“, „3,387 m“). Null = žádná délka. */
    static Reading parse(String l) {
        Reading r = new Reading();
        r.raw = l;
        Matcher m = WORD.matcher(l);
        boolean any = false;
        while (m.find()) {
            int wi = Integer.parseInt(m.group(1));
            char unit = m.group(3).charAt(0);
            double v = Long.parseLong(m.group(5)) * (m.group(4).equals("-") ? -1 : 1);
            switch (wi) {
                case 31: r.meters = dist(v, unit); any |= !Double.isNaN(r.meters); break;
                case 32: r.horizontal = dist(v, unit); any |= !Double.isNaN(r.horizontal); break;
                case 33: r.height = dist(v, unit); break;
                case 21: case 22: r.angle = angle(v, unit); break;
                default: break;
            }
        }
        if (Double.isNaN(r.meters) && !Double.isNaN(r.horizontal)) r.meters = r.horizontal;
        if (any) return r;
        Matcher p = PLAIN.matcher(l.toLowerCase(Locale.ROOT));
        if (p.matches()) {
            double v = Double.parseDouble(p.group(1).replace(',', '.'));
            String u = p.group(2);
            if ("mm".equals(u)) v /= 1000;
            else if ("cm".equals(u)) v /= 100;
            if (v > 0 && v < 1000) {
                r.meters = v;
                return r;
            }
        }
        return null;
    }

    /** Délka podle jednotky GSI: 0 = mm, 6 = 0,1 mm, 8 = 0,01 mm, 1 a 7 = stopy. */
    static double dist(double v, char unit) {
        switch (unit) {
            case '0': return v / 1000;
            case '6': return v / 10000;
            case '8': return v / 100000;
            case '1': return v / 1000 * 0.3048;
            case '7': return v / 10000 * 0.3048;
            case '.': return v / 1000;
            default: return Double.NaN;
        }
    }

    /** Úhel podle jednotky GSI: 2 = gon, 3 = stupně desetinně, 4 = stupně šedesátinně, 5 = dílce. */
    static double angle(double v, char unit) {
        double dec = 1e5; // GSI: úhly s 5 desetinnými místy
        switch (unit) {
            case '2': return v / dec * 0.9;
            case '3': return v / dec;
            case '4': {
                double a = Math.abs(v);
                double d = Math.floor(a / 100000), rest = a - d * 100000;
                double mi = Math.floor(rest / 1000), sec = (rest - mi * 1000) / 10;
                return Math.signum(v) * (d + mi / 60 + sec / 3600);
            }
            case '5': return v / 1e4 * 360 / 6400;
            default: return Double.NaN;
        }
    }
}
