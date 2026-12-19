package cz.pudorys;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** Výpočet tvaru místnosti, výměry, protokol DISTA a česká čísla (čistá Java). */
public class LogicTest {
    private static Room measured(Room r, double... len) {
        for (int i = 0; i < len.length; i++) r.corner(i).len = len[i];
        return r;
    }

    @Test
    public void rectangleFromFourWalls() {
        Room r = measured(Room.rectangle("Pokoj", 4, 3), 5.2, 3.4, 5.2, 3.4);
        Solver.Solution s = Solver.solve(r);
        assertEquals(0, s.misclosure, 1e-9);
        assertEquals(17.68, s.area, 1e-6);
        assertEquals(17.2, s.perimeter, 1e-9);
        for (int i = 0; i < 4; i++) {
            assertEquals(Solver.MEASURED, s.state[i]);
            assertEquals(90, s.angle[i], 1e-6);
        }
        assertEquals(0, s.quality());
        assertTrue(s.complete());
    }

    @Test
    public void twoWallsAreEnoughForRectangle() {
        Room r = measured(Room.rectangle("Pokoj", 4, 3), 5.2, 3.4);
        Solver.Solution s = Solver.solve(r);
        assertEquals(Solver.COMPUTED, s.state[2]);
        assertEquals(Solver.COMPUTED, s.state[3]);
        assertEquals(5.2, s.len[2], 1e-4);
        assertEquals(3.4, s.len[3], 1e-4);
        assertEquals(17.68, s.area, 1e-3);
        assertTrue(Double.isNaN(s.misclosure));
        assertTrue(s.complete());
    }

    @Test
    public void singleWallLeavesOthersAsEstimate() {
        Room r = Room.rectangle("Pokoj", 4, 3);
        r.scaleSketchTo(0, 5.2); // první míra zvětší náčrt
        measured(r, 5.2);
        Solver.Solution s = Solver.solve(r);
        assertEquals(Solver.COMPUTED, s.state[2]); // protější stěna je stejně dlouhá
        assertEquals(Solver.ESTIMATE, s.state[1]);
        assertEquals(Solver.ESTIMATE, s.state[3]);
        assertEquals(3.9, s.len[1], 1e-3); // 3 × 5,2/4
        assertTrue(!s.complete());
    }

    @Test
    public void misclosureGoesToAnglesNotToLengths() {
        Room r = measured(Room.rectangle("Pokoj", 4, 3), 5.2, 3.4, 5.215, 3.4);
        Solver.Solution s = Solver.solve(r);
        assertEquals(0.015, s.misclosure, 1e-6);
        assertEquals(1, s.quality());
        for (int i = 0; i < 4; i++) assertTrue("míra stěny " + i, Math.abs(s.resid[i]) < 0.003);
        assertEquals(17.7, s.area, 0.03);
        double sum = 0;
        for (double a : s.angle) sum += a;
        assertEquals(360, sum, 1e-6);
    }

    @Test
    public void bigMisclosureIsFlagged() {
        Room r = measured(Room.rectangle("Pokoj", 4, 3), 5.2, 3.4, 5.3, 3.4);
        assertEquals(2, Solver.solve(r).quality());
    }

    @Test
    public void diagonalRevealsRealAngles() {
        // Skutečnost: lichoběžník, roh A má 88°, ne 90°.
        double[][] p = {{0, 0}, {5, 0}, {5.0, 3.5}, {3.4 * Math.cos(Math.toRadians(88)), 3.4 * Math.sin(Math.toRadians(88))}};
        Room r = Room.rectangle("Pokoj", 5, 3.5);
        for (int i = 0; i < 4; i++) {
            double[] a = p[i], b = p[(i + 1) % 4];
            r.corner(i).len = Math.round(Math.hypot(b[0] - a[0], b[1] - a[1]) * 1000) / 1000.0;
        }
        r.diags.add(new Room.Diag(1, 3, Math.round(Math.hypot(p[3][0] - p[1][0], p[3][1] - p[1][1]) * 1000) / 1000.0));
        Solver.Solution s = Solver.solve(r);
        assertEquals(88, s.angle[0], 0.1);
        double area = 0;
        for (int i = 0; i < 4; i++) area += p[i][0] * p[(i + 1) % 4][1] - p[(i + 1) % 4][0] * p[i][1];
        assertEquals(Math.abs(area) / 2, s.area, 0.01);
        assertTrue(Math.abs(s.diagResid[0]) < 0.003);
    }

    @Test
    public void lShapeComputesLastWall() {
        Room r = Room.lShape("Obývák", 6, 5, 2, 2);
        measured(r, 6.1, 2.95, 2.0, 2.05, 4.1); // šestá stěna (5,0 m) chybí
        Solver.Solution s = Solver.solve(r);
        assertEquals(Solver.COMPUTED, s.state[5]);
        assertEquals(5.0, s.len[5], 1e-3);
        assertEquals(6.1 * 5.0 - 2.0 * 2.05, s.area, 1e-3);
    }

    @Test
    public void clockwiseSketchIsNormalized() {
        Room r = new Room();
        r.add(0, 0).add(0, 3).add(4, 3).add(4, 0); // po směru hodin
        measured(r, 3.1, 4.2, 3.1, 4.2);
        r.diags.add(new Room.Diag(0, 2, 5.2));
        r.openings.add(new Room.Opening(Room.DOOR, 0));
        r.normalize();
        assertTrue(r.sketchSignedArea() > 0);
        assertEquals(4.2, r.corner(0).len, 0);
        assertEquals(3.1, r.corner(1).len, 0);
        assertEquals(3, r.openings.get(0).wall);
        assertEquals(0, r.diags.get(0).a);
        assertEquals(2, r.diags.get(0).b);
        assertEquals(13.02, Solver.solve(r).area, 1e-3);
    }

    @Test
    public void splitAndRemoveCorner() {
        Room r = measured(Room.rectangle("Pokoj", 4, 3), 4, 3, 4, 3);
        r.split(0);
        assertEquals(5, r.size());
        assertTrue(Double.isNaN(r.corner(0).len));
        assertEquals(3, r.corner(2).len, 0);
        r.removeCorner(1);
        assertEquals(4, r.size());
    }

    @Test
    public void quantities() {
        Room r = measured(Room.rectangle("Pokoj", 4, 3), 5.2, 3.4, 5.2, 3.4);
        r.height = 2.6;
        r.openings.add(new Room.Opening(Room.DOOR, 0));
        r.openings.add(new Room.Opening(Room.WINDOW, 2));
        Metrics m = Metrics.of(r, Solver.solve(r));
        assertEquals(17.68, m.floor, 1e-6);
        assertEquals(44.72, m.wallsGross, 1e-6);
        assertEquals(0.8 * 1.97 + 1.2 * 1.5, m.openings, 1e-9);
        assertEquals(44.72 - 3.376, m.wallsNet, 1e-6);
        assertEquals(16.4, m.skirting, 1e-9);
        assertEquals(17.68 * 2.6, m.volume, 1e-6);
        assertEquals(1, m.doors);
        assertEquals(1, m.windows);
    }

    // ------------------------------------------------------------------ DISTO

    private static final class Got implements DistoProtocol.Sink {
        final List<DistoProtocol.Reading> readings = new ArrayList<>();
        final List<String> errors = new ArrayList<>();

        @Override
        public void onReading(DistoProtocol.Reading r) {
            readings.add(r);
        }

        @Override
        public void onDeviceError(String code, String line) {
            errors.add(code);
        }
    }

    private static byte[] b(String s) {
        return s.getBytes(StandardCharsets.US_ASCII);
    }

    @Test
    public void gsiWordsFromDisto() {
        DistoProtocol p = new DistoProtocol(0);
        Got g = new Got();
        byte[] ack = p.feed(b("31..00+00003387 \r\n"), 18, 0, g);
        assertEquals(1, g.readings.size());
        assertEquals(3.387, g.readings.get(0).meters, 1e-9);
        assertEquals("cfm\r\n", new String(ack, StandardCharsets.US_ASCII));

        // Data po kouscích, 1/10 mm, GSI16
        byte[] part1 = b("31..06+000"), part2 = b("33870\r\n*31..00+0000000000012345 \n");
        assertNull(p.feed(part1, part1.length, 10, g));
        assertNotNull(p.feed(part2, part2.length, 20, g));
        assertEquals(3.387, g.readings.get(1).meters, 1e-9);
        assertEquals(12.345, g.readings.get(2).meters, 1e-9);

        // Vodorovná délka a úhel (stupně desetinně)
        DistoProtocol.Reading r = DistoProtocol.parse("32..00+00002500 22.103+01234500");
        assertEquals(2.5, r.meters, 1e-9);
        assertEquals(2.5, r.horizontal, 1e-9);
        assertEquals(12.345, r.angle, 1e-9);

        // Prosté číslo (režim klávesnice / jiné přístroje)
        assertEquals(3.387, DistoProtocol.parse("3,387 m").meters, 1e-9);
        assertEquals(0.75, DistoProtocol.parse("750mm").meters, 1e-9);
        assertNull(DistoProtocol.parse("DISTO D8"));
    }

    @Test
    public void unknownAcknowledgementSwitchesToNextVariant() {
        DistoProtocol p = new DistoProtocol(0);
        Got g = new Got();
        byte[] d = b("31..00+00001000\r\n");
        p.feed(d, d.length, 1000, g);
        byte[] e = b("@E203\r\n");
        p.feed(e, e.length, 1500, g);
        assertEquals("E203", g.errors.get(0));
        assertEquals(1, p.ackMode);
        byte[] ack = p.feed(d, d.length, 5000, g);
        assertEquals("\r\n", new String(ack, StandardCharsets.US_ASCII));
        // Chyba na spuštění měření z telefonu potvrzení nemění
        p.trigger(5100);
        p.feed(e, e.length, 5200, g);
        assertEquals(1, p.ackMode);
        assertTrue(p.errorAfterTrigger);
        assertFalse(p.errorAfterAck);
    }

    @Test
    public void readingOnTriggerIsNotAcknowledged() {
        DistoProtocol p = new DistoProtocol(0, 1);
        Got g = new Got();
        String[] cmd = p.trigger(1000);
        assertArrayEquals(new String[]{"o\r\n", "g\r\n"}, cmd);
        byte[] d = b("31..00+00004944 51....+0000+000\r\n");
        assertNull("odpověď na povel se nepotvrzuje", p.feed(d, d.length, 2200, g));
        assertTrue(p.lastFromTrigger);
        assertEquals(4.944, g.readings.get(0).meters, 1e-9);
        // Míra poslaná tlačítkem na DISTU (dlouho po povelu) se potvrdí.
        byte[] ack = p.feed(d, d.length, 20000, g);
        assertEquals("cfm\r\n", new String(ack, StandardCharsets.US_ASCII));
        assertFalse(p.lastFromTrigger);
        // Slabý odraz po povelu: povel přístroj zná, na míru se už nečeká.
        p.trigger(30000);
        byte[] e = b("@E255\r\n");
        p.feed(e, e.length, 31000, g);
        assertTrue(p.errorAfterTrigger);
        assertFalse(p.awaitingTrigger(31001));
        // Neznámý povel: čeká se dál (míra může ještě přijít), potvrzení se nemění.
        p.trigger(40000);
        byte[] u = b("@E203\r\n");
        p.feed(u, u.length, 40100, g);
        assertTrue(p.awaitingTrigger(40200));
        assertEquals(0, p.ackMode);
        assertEquals("slabý odraz – zamiřte na světlejší plochu", DistoProtocol.explain("E255"));
        assertEquals("povel nerozpoznán", DistoProtocol.explain("E203"));
        assertEquals("g␍␊<03>", DistoProtocol.visible(new byte[]{'g', '\r', '\n', 3}, 4));
    }

    @Test
    public void czechNumbers() {
        assertEquals("4,68 m", Fmt.m(4.6789));
        assertEquals("4,682 m", Fmt.mm(4.6819));
        assertEquals("0,00", Fmt.num(-0.0001, 2));
        assertEquals("−1,50", Fmt.num(-1.5, 2));
        assertEquals("+1,2 cm", Fmt.cm(0.012));
        assertEquals("17,68 m²", Fmt.m2(17.68));
        assertEquals(4.68, Fmt.parseMeters("4,68"), 1e-9);
        assertEquals(4.68, Fmt.parseMeters("468 cm"), 1e-9);
        assertEquals(0.75, Fmt.parseMeters("750mm"), 1e-9);
        assertTrue(Double.isNaN(Fmt.parseMeters("abc")));
    }
}
