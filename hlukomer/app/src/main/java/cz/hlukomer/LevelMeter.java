package cz.hlukomer;

import java.util.Arrays;

/**
 * Výpočet hladiny hluku ze vzorků mikrofonu: kmitočtové vážení, časové vážení Fast/Slow,
 * ekvivalentní hladina LAeq, maximum, minimum, procentní hladiny L10 a L90 a průběh po
 * sekundách. Čistá Java, testuje se na počítači.
 *
 * <p>Vše se počítá v dB vůči plnému rozsahu (dBFS); kalibrace (offset) se přičítá až při
 * čtení, takže její změna platí i pro už naměřené hodnoty.
 */
final class LevelMeter {
    /**
     * Výchozí převod dBFS → dB SPL. Android CDD pro zdroj VOICE_RECOGNITION doporučuje citlivost,
     * při které 90 dB SPL na 1 kHz dá RMS 2500 (z 32768), tedy −22,35 dBFS.
     */
    static final double DEFAULT_OFFSET = 90 - 20 * Math.log10(2500.0 / 32768);
    static final double FAST = 0.125, SLOW = 1.0;
    /** Průběh se drží nejvýš 24 h (po sekundách). */
    static final int MAX_SECONDS = 24 * 3600;

    private static final int BINS = 1600; // histogram po 0,1 dB od −160 dBFS
    private static final double MIN_DBFS = -160;

    final int fs;
    final int weighting;
    final boolean slow;
    private final Weighting filter;
    private final double alpha;
    private final int warmup, step100;
    private volatile double offset;

    private double y = -1; // časově vážený střední kvadrát
    private long samples;
    private double sumSq;
    private long counted;
    private double maxMs, minMs = Double.MAX_VALUE;
    private double secSum, secMax;
    private int secN, since100;
    private final int[] hist = new int[BINS];
    private int histN;
    private float[] secLeq = new float[600], secPeak = new float[600];
    private int seconds;
    private long zeroRun;

    LevelMeter(int fs, int weighting, boolean slow, double offset) {
        this.fs = fs;
        this.weighting = weighting;
        this.slow = slow;
        this.offset = offset;
        filter = new Weighting(weighting, fs);
        alpha = 1 - Math.exp(-1.0 / (fs * (slow ? SLOW : FAST)));
        warmup = fs / 4; // náběh filtru a mikrofonu se do statistiky nepočítá
        step100 = fs / 10;
    }

    void setOffset(double offset) {
        this.offset = offset;
    }

    double offset() {
        return offset;
    }

    /** Zpracuje vzorky 16 bit PCM mono. */
    synchronized void feed(short[] buf, int len) {
        boolean allZero = true;
        for (int i = 0; i < len; i++) {
            short s = buf[i];
            if (s != 0) allZero = false;
            double v = filter.process(s / 32768.0);
            double sq = v * v;
            samples++;
            if (samples <= warmup) {
                // Náběh: prostý průměr, aby časové vážení nezačínalo od nuly.
                y = y < 0 ? sq : y + (sq - y) / samples;
                continue;
            }
            y += (sq - y) * alpha;
            sumSq += sq;
            counted++;
            secSum += sq;
            if (y > secMax) secMax = y;
            if (y > maxMs) maxMs = y;
            if (++since100 >= step100) { // vzorek časově vážené hladiny 10× za sekundu
                since100 = 0;
                if (y < minMs) minMs = y;
                int bin = (int) Math.round((dbfs(y) - MIN_DBFS) * 10);
                hist[Math.max(0, Math.min(BINS - 1, bin))]++;
                histN++;
            }
            if (++secN >= fs) endSecond();
        }
        zeroRun = allZero ? zeroRun + len : 0;
    }

    private void endSecond() {
        if (seconds < MAX_SECONDS) {
            if (seconds == secLeq.length) {
                int n = Math.min(MAX_SECONDS, seconds * 2);
                secLeq = Arrays.copyOf(secLeq, n);
                secPeak = Arrays.copyOf(secPeak, n);
            }
            secLeq[seconds] = (float) dbfs(secSum / secN);
            secPeak[seconds] = (float) dbfs(secMax);
            seconds++;
        }
        secSum = 0;
        secMax = 0;
        secN = 0;
    }

    private static double dbfs(double meanSquare) {
        return meanSquare > 0 ? 10 * Math.log10(meanSquare) : Double.NEGATIVE_INFINITY;
    }

    /** Délka měření podle počtu vzorků [ms]. */
    synchronized long elapsedMs() {
        return samples * 1000 / fs;
    }

    /** Mikrofon dává aspoň 1 s samé nuly: je vypnutý v nastavení soukromí nebo ho drží jiná aplikace. */
    synchronized boolean silent() {
        return zeroRun >= fs;
    }

    /** Aktuální časově vážená hladina [dB], −∞ bez signálu, NaN před prvními vzorky. */
    synchronized double level() {
        return y < 0 ? Double.NaN : dbfs(y) + offset;
    }

    synchronized double leq() {
        return counted == 0 ? Double.NaN : dbfs(sumSq / counted) + offset;
    }

    synchronized double max() {
        return counted == 0 ? Double.NaN : dbfs(maxMs) + offset;
    }

    synchronized double min() {
        return histN == 0 ? Double.NaN : dbfs(minMs) + offset;
    }

    /** Procentní hladina LN: hladina překročená N % času (L10 ≈ špičky, L90 ≈ pozadí). */
    synchronized double percentile(double n) {
        if (histN == 0) return Double.NaN;
        long need = (long) Math.ceil(histN * n / 100.0);
        long acc = 0;
        for (int b = BINS - 1; b >= 0; b--) {
            acc += hist[b];
            if (acc >= Math.max(1, need)) return MIN_DBFS + b / 10.0 + offset;
        }
        return MIN_DBFS + offset;
    }

    /** Počet uzavřených sekund v průběhu. */
    synchronized int seconds() {
        return seconds;
    }

    /** LAeq za jednotlivé sekundy [dB], posledních nejvýš n. */
    synchronized float[] history(int n) {
        return tail(secLeq, n);
    }

    /** Maximum časově vážené hladiny za jednotlivé sekundy [dB], posledních nejvýš n. */
    synchronized float[] historyMax(int n) {
        return tail(secPeak, n);
    }

    private float[] tail(float[] src, int n) {
        int k = Math.min(n, seconds);
        float[] out = new float[k];
        float off = (float) offset;
        for (int i = 0; i < k; i++) out[i] = src[seconds - k + i] + off;
        return out;
    }
}
