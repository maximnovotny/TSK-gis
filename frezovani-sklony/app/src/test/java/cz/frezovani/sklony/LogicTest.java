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
