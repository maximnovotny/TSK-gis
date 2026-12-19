package cz.hlukomer;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Random;

/** Vážení A, časové vážení a statistiky hladiny (čistá Java). */
public class EngineTest {
    static final int FS = 48000;

    /** Sinus o zadané RMS (v jednotkách 16 bit), délka v sekundách. */
    static void sine(LevelMeter m, double f, double rms, double secs) {
        int n = (int) (secs * FS);
        short[] buf = new short[FS / 10];
        double amp = rms * Math.sqrt(2);
        for (int done = 0; done < n; ) {
            int k = Math.min(buf.length, n - done);
            for (int i = 0; i < k; i++) {
                buf[i] = (short) Math.round(amp * Math.sin(2 * Math.PI * f * (done + i) / FS));
            }
            m.feed(buf, k);
            done += k;
        }
    }

    /** RMS, která podle výchozí kalibrace odpovídá hladině db (sinus 1 kHz). */
    static double rmsFor(double db) {
        return 32768 * Math.pow(10, (db - LevelMeter.DEFAULT_OFFSET) / 20);
    }

    /** Vážení A analyticky (IEC 61672-1, rovnice E.6). */
    static double aRef(double f) {
        double f1 = 20.598997, f2 = 107.65265, f3 = 737.86223, f4 = 12194.217, f2q = f * f;
        double r = f4 * f4 * f2q * f2q / ((f2q + f1 * f1) * Math.sqrt((f2q + f2 * f2) * (f2q + f3 * f3)) * (f2q + f4 * f4));
        return 20 * Math.log10(r) + 2.0;
    }

    @Test
    public void aWeightingFollowsTheStandardCurve() {
        assertEquals(-19.1, aRef(100), 0.05); // kontrola vzorce proti tabulce normy
        assertEquals(1.0, aRef(4000), 0.05);
        for (int fs : new int[]{48000, 44100}) {
            Weighting w = new Weighting(Weighting.A, fs);
            for (double f : new double[]{20, 31.5, 63, 100, 250, 500, 1000, 2000, 4000, 8000, 10000}) {
                // do 4 kHz přesně; výš digitální filtr mírně odbíhá (třída 1 připouští −3,1 dB na 8 kHz, −3,6 na 10 kHz)
                double tol = f <= 4000 ? 0.1 : 1.6;
                assertEquals("fs " + fs + ", " + f + " Hz", aRef(f), w.gainDb(f), tol);
            }
            assertEquals(0, w.gainDb(1000), 1e-9);
        }
        assertEquals(aRef(12500), new Weighting(Weighting.A, 48000).gainDb(12500), 3.0);
        assertEquals(0, new Weighting(Weighting.Z, 48000).gainDb(100), 1e-12);
    }

    @Test
    public void defaultCalibrationMatchesAndroidSensitivity() {
        // CDD: 90 dB SPL na 1 kHz = RMS 2500
        LevelMeter m = new LevelMeter(FS, Weighting.A, false, LevelMeter.DEFAULT_OFFSET);
        sine(m, 1000, 2500, 2);
        assertEquals(90.0, m.leq(), 0.1);
        assertEquals(90.0, m.level(), 0.2);
        assertEquals(90.0, m.max(), 0.2);
        assertEquals(90.0, m.min(), 0.2);
        // 100 Hz se ve vážení A potlačí o 19,1 dB, v Z ne
        LevelMeter a = new LevelMeter(FS, Weighting.A, false, LevelMeter.DEFAULT_OFFSET);
        sine(a, 100, 2500, 2);
        assertEquals(90 - 19.1, a.leq(), 0.2);
        LevelMeter z = new LevelMeter(FS, Weighting.Z, false, LevelMeter.DEFAULT_OFFSET);
        sine(z, 100, 2500, 2);
        assertEquals(90.0, z.leq(), 0.1);
        // Kalibrace platí i zpětně
        m.setOffset(LevelMeter.DEFAULT_OFFSET + 1.5);
        assertEquals(91.5, m.leq(), 0.1);
        assertEquals(91.5, m.history(10)[0], 0.1);
    }

    @Test
    public void equivalentLevelMaxMinAndPercentiles() {
        LevelMeter m = new LevelMeter(FS, Weighting.A, false, LevelMeter.DEFAULT_OFFSET);
        sine(m, 1000, rmsFor(60), 9.25); // 0,25 s náběhu se nepočítá
        sine(m, 1000, rmsFor(80), 1);
        // 9 s × 60 dB + 1 s × 80 dB: LAeq = 10·log((9·10^6 + 10^8)/10) = 70,4 dB
        assertEquals(70.4, m.leq(), 0.15);
        assertEquals(80, m.max(), 0.2);
        assertEquals(60, m.min(), 0.2);
        assertEquals(60, m.percentile(90), 0.2);
        assertEquals(60, m.percentile(50), 0.2);
        assertTrue("L10 je na rozhraní hlasité desetiny", m.percentile(10) > 60.5);
        assertEquals(80, m.percentile(5), 0.3);
        assertEquals(10, m.seconds());
        float[] h = m.history(3);
        assertEquals(3, h.length);
        assertEquals(60, h[1], 0.2);
        assertEquals(80, h[2], 1.5); // první sekunda hlasitého úseku: Fast doběhne za ~0,1 s
        assertEquals(80, m.historyMax(1)[0], 0.2);
        assertEquals(10250, m.elapsedMs());
    }

    @Test
    public void fastAndSlowTimeWeighting() {
        // Skok o 20 dB: po 125 ms má Fast 1 − 1/e cesty v energii, Slow mnohem méně.
        LevelMeter fast = new LevelMeter(FS, Weighting.Z, false, LevelMeter.DEFAULT_OFFSET);
        LevelMeter slow = new LevelMeter(FS, Weighting.Z, true, LevelMeter.DEFAULT_OFFSET);
        for (LevelMeter m : new LevelMeter[]{fast, slow}) {
            sine(m, 1000, rmsFor(60), 3);
            sine(m, 1000, rmsFor(80), 0.125);
        }
        double expectFast = 10 * Math.log10(1e6 + (1e8 - 1e6) * (1 - Math.exp(-1)));
        assertEquals(expectFast, fast.level(), 0.2);
        double expectSlow = 10 * Math.log10(1e6 + (1e8 - 1e6) * (1 - Math.exp(-0.125)));
        assertEquals(expectSlow, slow.level(), 0.2);
    }

    @Test
    public void silentMicrophoneAndNoise() {
        LevelMeter m = new LevelMeter(FS, Weighting.A, false, LevelMeter.DEFAULT_OFFSET);
        short[] zero = new short[FS / 10];
        for (int i = 0; i < 12; i++) m.feed(zero, zero.length);
        assertTrue(m.silent());
        assertTrue(Double.isInfinite(m.leq()));
        assertEquals("–", Levels.fmt(m.leq()));
        // Šum: hladina konečná a už ne „ticho z vypnutého mikrofonu“
        Random r = new Random(3);
        short[] noise = new short[FS / 10];
        for (int k = 0; k < 20; k++) {
            for (int i = 0; i < noise.length; i++) noise[i] = (short) (r.nextGaussian() * 300);
            m.feed(noise, noise.length);
        }
        assertFalse(m.silent());
        assertTrue(m.leq() > 50 && m.leq() < 80);
    }

    @Test
    public void formatting() {
        assertEquals("63,4", Levels.fmt(63.44));
        assertEquals("+1,5", Levels.signed(1.5));
        assertEquals("\u22122,0", Levels.signed(-2));
        assertEquals("0,0", Levels.signed(-0.01));
        assertEquals("0:42", Levels.duration(42_500));
        assertEquals("12:05", Levels.duration(725_000));
        assertEquals("1:02:03", Levels.duration(3_723_000));
        assertEquals(0, Levels.category(35));
        assertEquals(2, Levels.category(55));
        assertEquals(4, Levels.category(85));
        assertEquals("ŠKODLIVÝ", Levels.LABELS[Levels.category(90)]);
    }
}
