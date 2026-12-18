package cz.frezovani.sklony;

/**
 * Posledních pár vteřin hodnot sklonu: průměr, rozptyl a jestli lať leží v klidu.
 * Čistá Java.
 */
public final class Stability {
    private static final int CAP = 1024;
    private static final long KEEP_MS = 15000;

    private final long[] t = new long[CAP];
    private final double[] v = new double[CAP];
    private int head; // index nejstaršího
    private int size;

    /** Statistika okna; count = 0 znamená žádná data. */
    public static final class Stats {
        public int count;
        public double mean = Double.NaN;
        public double min = Double.NaN;
        public double max = Double.NaN;
        /** Jak dlouhý úsek času okno skutečně pokrývá (ms). */
        public long covered;
        /** Stáří nejnovějšího vzorku (ms). */
        public long age = Long.MAX_VALUE;

        public double spread() {
            return count == 0 ? Double.NaN : max - min;
        }
    }

    public void clear() {
        head = 0;
        size = 0;
    }

    public void add(long time, double value) {
        if (Double.isNaN(value)) return;
        while (size > 0 && time - t[head] > KEEP_MS) drop();
        if (size == CAP) drop();
        int i = (head + size) % CAP;
        t[i] = time;
        v[i] = value;
        size++;
    }

    private void drop() {
        head = (head + 1) % CAP;
        size--;
    }

    public Stats stats(long now, long windowMs) {
        Stats s = new Stats();
        double sum = 0;
        long oldest = Long.MAX_VALUE, newest = Long.MIN_VALUE;
        for (int k = 0; k < size; k++) {
            int i = (head + k) % CAP;
            if (now - t[i] > windowMs) continue;
            double x = v[i];
            if (s.count == 0) {
                s.min = x;
                s.max = x;
            } else {
                if (x < s.min) s.min = x;
                if (x > s.max) s.max = x;
            }
            sum += x;
            s.count++;
            if (t[i] < oldest) oldest = t[i];
            if (t[i] > newest) newest = t[i];
        }
        if (s.count > 0) {
            s.mean = sum / s.count;
            s.covered = newest - oldest;
            s.age = now - newest;
        }
        return s;
    }

    /**
     * Lať leží v klidu: data jsou čerstvá, pokrývají aspoň 80 % okna
     * a hodnoty se v okně neliší víc než maxSpread.
     */
    public static boolean isStable(Stats s, long windowMs, double maxSpread) {
        return s.count >= 3 && s.age <= 1000 && s.covered >= windowMs * 8 / 10
                && s.spread() <= maxSpread;
    }
}
