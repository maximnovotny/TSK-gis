package cz.frezovani.sklony;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

/** Dekodéry sklonoměru, výpočty a exporty (čistá Java). */
public class LogicTest {

    static final class Rec implements SlopeDecoder.Sink {
        final List<Double> a = new ArrayList<>();
        int btn;
        String det;

        @Override public void onAngle(double d) { a.add(d); }
        @Override public void onButton() { btn++; }
        @Override public void onDetail(String d) { det = d; }
    }

    static void put(byte[] b, int i, int v) {
        b[i] = (byte) v;
        b[i + 1] = (byte) (v >> 8);
    }

    static byte[] wit61(double roll, double pitch) {
        byte[] b = new byte[20];
        b[0] = 0x55;
        b[1] = 0x61;
        put(b, 6, 2048); // az = 1 g
        put(b, 14, (int) Math.round(roll / 180 * 32768));
        put(b, 16, (int) Math.round(pitch / 180 * 32768));
        return b;
    }

    static byte[] wit53(double roll, double pitch) {
        byte[] b = new byte[11];
        b[0] = 0x55;
        b[1] = 0x53;
        put(b, 2, (int) Math.round(roll / 180 * 32768));
        put(b, 4, (int) Math.round(pitch / 180 * 32768));
        int s = 0;
        for (int i = 0; i < 10; i++) s += b[i] & 0xFF;
        b[10] = (byte) s;
        return b;
    }

    static byte[] cat(byte[]... parts) {
        int n = 0;
        for (byte[] p : parts) n += p.length;
        byte[] o = new byte[n];
        int k = 0;
        for (byte[] p : parts) {
            System.arraycopy(p, 0, o, k, p.length);
            k += p.length;
        }
        return o;
    }

    @Test
    public void units() {
        assertEquals(2.5, Units.degToPct(Units.pctToDeg(2.5)), 1e-12);
        assertEquals("0,00", Units.num(-0.001, 2, true));
        assertEquals("12,350", Units.chainage(12350));
        assertEquals(-2.45, Units.parse(" \u22122,45 "), 1e-12);
        assertTrue(Double.isNaN(Units.parse("x")));
        assertEquals(111195, Units.distance(50, 14.4, 51, 14.4), 50);
        assertEquals(0.3, Units.reversalOffset(1.5, -0.9), 1e-12);
    }

    @Test
    public void textLines() {
        assertEquals(2.45, Units.degToPct(SlopeDecoder.parseLine("2.45", false).degrees), 1e-9);
        assertEquals(1.4, SlopeDecoder.parseLine("1.40", true).degrees, 1e-9);
        assertEquals(-2.45, Units.degToPct(SlopeDecoder.parseLine("S:-2,45", true).degrees), 1e-9);
        assertEquals(1.4, SlopeDecoder.parseLine("1.4\u00b0", false).degrees, 1e-9);
        assertEquals(3.1, Units.degToPct(SlopeDecoder.parseLine("T:25.3 BAT:88 S:3.10", false).degrees), 1e-9);
        assertTrue(SlopeDecoder.parseLine("BTN", false).button);
        assertNull(SlopeDecoder.parseLine("hello", false));
        assertNull(SlopeDecoder.parseLine("D:80", false));
        assertNull(SlopeDecoder.parseLine("X:1 Y:2", false));
    }

    @Test
    public void textStreamAuto() {
        SlopeDecoder d = new SlopeDecoder(SlopeDecoder.AUTO);
        Rec r = new Rec();
        byte[] data = "S:2.10\r\nS:2.20\nS:2.30\nBTN\nS:2.40\n".getBytes(StandardCharsets.UTF_8);
        for (int i = 0; i < data.length; i += 3) d.feed(data, i, Math.min(3, data.length - i), r);
        assertEquals(SlopeDecoder.TEXT, d.format());
        assertEquals(3, r.a.size());
        assertEquals(1, r.btn);
    }

    @Test
    public void witMotion() {
        SlopeDecoder d = new SlopeDecoder(SlopeDecoder.AUTO);
        Rec r = new Rec();
        d.feed(cat(wit61(1.5, -0.4), wit61(1.6, -0.4), wit61(1.7, -0.5)), r);
        assertEquals(SlopeDecoder.WIT, d.format());
        assertEquals(1.7, r.a.get(r.a.size() - 1), 0.01);
        assertNotNull(r.det);

        d = new SlopeDecoder(SlopeDecoder.AUTO);
        r = new Rec();
        byte[] bad = wit53(9, 9);
        bad[3] ^= 0x10;
        d.feed(cat(wit53(-0.8, 0.3), bad, wit53(-0.9, 0.3), wit53(-1.0, 0.3)), r);
        assertEquals(Arrays.asList(-0.9, -1.0).size(), r.a.size());
        assertEquals(-1.0, r.a.get(1), 0.01);

        d = new SlopeDecoder(SlopeDecoder.AUTO);
        r = new Rec();
        byte[] noise = new byte[5000];
        new Random(1).nextBytes(noise);
        d.feed(noise, r);
        assertFalse(d.format() == SlopeDecoder.TEXT);
    }

    @Test
    public void stability() {
        Stability st = new Stability();
        for (int i = 0; i <= 20; i++) st.add(1000 + i * 100, 2.40 + (i % 2) * 0.04);
        Stability.Stats s = st.stats(3000, 1500);
        assertTrue(Stability.isStable(s, 1500, 0.1));
        assertEquals(2.42, s.mean, 0.01);
        st.add(3050, 3.5);
        assertFalse(Stability.isStable(st.stats(3050, 1500), 1500, 0.1));
    }

    @Test
    public void chainageAndExport() {
        Project pr = new Project();
        pr.name = "Úsek <test>";
        pr.startChainage = 1200;
        Point a = pt(1, 50.0, 14.4, 2.1);
        a.chainage = Chainage.next(pr, null, a.lat, a.lon);
        Point b = pt(2, 50.0, 14.40014, 2.2);
        b.chainage = Chainage.next(pr, a, b.lat, b.lon);
        Point c = pt(3, Double.NaN, Double.NaN, 2.3);
        c.chainage = Chainage.next(pr, b, c.lat, c.lon);
        assertEquals(1200, a.chainage, 0);
        assertEquals(1210, b.chainage, 0.1);
        assertEquals(b.chainage + 10, c.chainage, 1e-9);
        List<Point> pts = Arrays.asList(a, b, c);
        a.note = "=SUM(A1)";
        assertTrue(Export.csv(pr, pts, true).contains("\"'=SUM(A1)\""));
        assertTrue(Export.csv(pr, pts, true).contains(";2,10;"));
        assertFalse(Export.geojson(pr, pts).contains("NaN"));
        assertTrue(Export.kml(pr, pts).contains("&lt;test&gt;"));
        String html = Export.html(pr, pts, "1.0");
        assertFalse(html.contains("<test>"));
        assertTrue(html.contains("var P=["));
    }

    @Test
    public void targetAndTolerance() {
        // Porovnání na setiny, jak se odchylka zobrazuje: 0,50 je ještě v toleranci ±0,5.
        assertTrue(Units.inTolerance(0.5, 0.5));
        assertTrue(Units.inTolerance(-0.504, 0.5));
        assertFalse(Units.inTolerance(0.506, 0.5));
        assertFalse(Units.inTolerance(-0.51, 0.5));
        assertTrue(Units.inTolerance(Double.NaN, 0.5));
        assertFalse(Units.inTolerance(0.1, Double.NaN));
        // 2,3 − 2,8 v plovoucí čárce není přesně −0,5: hranice se nesmí rozbít na zaokrouhlení.
        assertTrue(Units.inTolerance(2.3 - 2.8, 0.5));

        assertEquals("+0,32", Units.signedPct(0.32));
        assertEquals("\u22120,15", Units.signedPct(-0.15));
        assertEquals("0,00", Units.signedPct(-0.001));
        assertEquals("", Units.signedPct(Double.NaN));

        Point p = pt(1, 50, 14.4, 3.1);
        assertFalse(p.hasTarget());
        assertTrue("bez cíle je bod vždy v pořádku", p.inTolerance());
        p.target = 2.5;
        p.tol = 0.5;
        assertEquals(0.6, p.deviation(), 1e-9);
        assertFalse(p.inTolerance());
        p.slope = 2.1;
        assertTrue(p.inTolerance());
        p.target = -2.5; // klesá vlevo
        p.slope = -2.95;
        assertEquals(-0.45, p.deviation(), 1e-9);
        assertTrue(p.inTolerance());

        assertEquals("2,50 ± 0,50 % klesá vpravo", TargetForm.describe(2.5, 0.5));
        assertEquals("1,00 ± 0,25 % klesá vlevo", TargetForm.describe(-1, 0.25));
        assertEquals("bez cíle", TargetForm.describe(Double.NaN, 0.5));
    }

    @Test
    public void targetInExports() {
        Project pr = new Project();
        pr.name = "Cíl";
        pr.target = 2.5;
        pr.tol = 0.5;
        Point a = pt(1, 50.0, 14.4, 2.62);
        a.chainage = 0;
        a.target = 2.5;
        a.tol = 0.5;
        Point b = pt(2, 50.0, 14.40014, 3.30);
        b.chainage = 10;
        b.target = 2.5;
        b.tol = 0.5;
        Point c = pt(3, 50.0, 14.40028, 1.0); // změřen dřív, cíl nemá
        c.chainage = 20;
        List<Point> pts = Arrays.asList(a, b, c);

        String csv = Export.csv(pr, pts, true);
        String[] lines = csv.split("\r\n");
        assertTrue(lines[0].endsWith(";Cíl [%];Tolerance ± [%];Odchylka [%];V toleranci"));
        assertTrue(lines[1], lines[1].endsWith(";2,50;0,50;0,12;ano"));
        assertTrue(lines[2], lines[2].endsWith(";2,50;0,50;0,80;ne"));
        assertTrue(lines[3], lines[3].endsWith(";;;;"));
        assertEquals("stejný počet sloupců v každém řádku",
                lines[0].split(";", -1).length, lines[3].split(";", -1).length);

        String mill = Export.millingCsv(pr, pts, true);
        assertTrue(mill.contains("Staničení [m];Sklon [%];Cíl [%];Odchylka [%]\r\n"));
        assertTrue(mill.contains("10,00;3,30;2,50;0,80\r\n"));
        a.target = b.target = Double.NaN;
        assertTrue("bez cíle zůstanou dva sloupce", Export.millingCsv(pr, pts, true)
                .startsWith(Export.BOM + "Staničení [m];Sklon [%]\r\n"));
        a.target = b.target = 2.5;

        String geo = Export.geojson(pr, pts);
        assertTrue(geo.contains("\"cil_pct\":2.50,\"tolerance_pct\":0.50,\"odchylka_pct\":0.80,\"v_toleranci\":false"));
        assertTrue(geo.contains("\"cil_pct\":null,\"tolerance_pct\":null,\"odchylka_pct\":null,\"v_toleranci\":null"));
        assertTrue(Export.kml(pr, pts).contains("odchylka +0,80 % – MIMO TOLERANCI"));

        Export.Summary s = Export.summary(pts);
        assertEquals(2, s.withTarget);
        assertEquals(1, s.outOfTol);
        assertEquals(0.8, s.maxDev, 1e-9);

        String html = Export.html(pr, pts, "1.4");
        assertTrue(html.contains("Mimo toleranci"));
        assertTrue(html.contains("1 z 2"));
        assertTrue(html.contains("<tr class=\"out\">"));
        assertTrue(html.contains("class=\"band\""));
        assertTrue(html.contains("class=\"dot out\""));
    }

    static Point pt(int seq, double lat, double lon, double slope) {
        Point p = new Point();
        p.seq = seq;
        p.lat = lat;
        p.lon = lon;
        p.slope = slope;
        p.time = 1766052000000L + seq * 30000L;
        return p;
    }
}
