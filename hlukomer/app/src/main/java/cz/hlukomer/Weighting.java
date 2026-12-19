package cz.hlukomer;

/**
 * Kmitočtové vážení A podle IEC 61672 jako tři bikvadratické sekce (bilineární transformace
 * analogového filtru), nebo Z = bez vážení. Na 1 kHz je přenos přesně 0 dB.
 */
final class Weighting {
    static final int Z = 0, A = 1;

    // Póly analogového filtru A [Hz] (IEC 61672-1).
    private static final double F1 = 20.598997, F2 = 107.65265, F3 = 737.86223, F4 = 12194.217;

    final int type;
    private final double fs;
    private final double[] b0, b1, b2, a1, a2, s1, s2;

    Weighting(int type, double fs) {
        this.type = type;
        this.fs = fs;
        int n = type == A ? 3 : 0;
        b0 = new double[n];
        b1 = new double[n];
        b2 = new double[n];
        a1 = new double[n];
        a2 = new double[n];
        s1 = new double[n];
        s2 = new double[n];
        if (type != A) return;
        double k = 2 * fs;
        double[] s = {k, -k}, one = {1, 1};
        double w1 = 2 * Math.PI * F1, w2 = 2 * Math.PI * F2, w3 = 2 * Math.PI * F3, w4 = 2 * Math.PI * F4;
        // Bez předkřivení: do 4 kHz odchylka pod 0,05 dB, na 10 kHz asi −1,2 dB (třída 1 připouští −3,6).
        set(0, mul(s, s), mul(pole(k, w1), pole(k, w1)));
        set(1, mul(s, s), mul(pole(k, w2), pole(k, w3)));
        set(2, mul(one, one), mul(pole(k, w4), pole(k, w4)));
        double g = Math.pow(10, gainDb(1000) / 20);
        b0[0] /= g;
        b1[0] /= g;
        b2[0] /= g;
    }

    /** Činitel (s + w) po bilineární transformaci, bez společného jmenovatele (1 + z⁻¹). */
    private static double[] pole(double k, double w) {
        return new double[]{k + w, w - k};
    }

    private static double[] mul(double[] p, double[] q) {
        return new double[]{p[0] * q[0], p[0] * q[1] + p[1] * q[0], p[1] * q[1]};
    }

    private void set(int i, double[] num, double[] den) {
        b0[i] = num[0] / den[0];
        b1[i] = num[1] / den[0];
        b2[i] = num[2] / den[0];
        a1[i] = den[1] / den[0];
        a2[i] = den[2] / den[0];
    }

    /** Jeden vzorek filtrem (přímá forma II transponovaná). */
    double process(double x) {
        for (int i = 0; i < b0.length; i++) {
            double y = b0[i] * x + s1[i];
            s1[i] = b1[i] * x - a1[i] * y + s2[i];
            s2[i] = b2[i] * x - a2[i] * y;
            x = y;
        }
        return x;
    }

    /** Přenos filtru v dB na kmitočtu f. */
    double gainDb(double f) {
        double w = 2 * Math.PI * f / fs;
        double c1 = Math.cos(w), s1 = -Math.sin(w), c2 = Math.cos(2 * w), s2 = -Math.sin(2 * w);
        double mag = 1;
        for (int i = 0; i < b0.length; i++) {
            double nr = b0[i] + b1[i] * c1 + b2[i] * c2, ni = b1[i] * s1 + b2[i] * s2;
            double dr = 1 + a1[i] * c1 + a2[i] * c2, di = a1[i] * s1 + a2[i] * s2;
            mag *= Math.sqrt((nr * nr + ni * ni) / (dr * dr + di * di));
        }
        return 20 * Math.log10(mag);
    }

    /** Jednotka: „dB(A)“ nebo „dB(Z)“. */
    static String unit(int type) {
        return type == A ? "dB(A)" : "dB(Z)";
    }
}
