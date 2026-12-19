package cz.pudorys;

/**
 * Skutečný tvar místnosti z náčrtu a měr: vyrovnání metodou nejmenších čtverců
 * (Gauss–Newton) přes souřadnice rohů.
 *
 * <ul>
 *   <li>změřené délky stěn a úhlopříček: přesné (DISTO ±3 mm včetně přiložení do rohu),
 *       délky z AR ±3 cm,</li>
 *   <li>úhly v rozích: z náčrtu jako předpoklad ±0,5° (stěny bývají skoro kolmé), z AR ±1,5°,
 *       zadané ručně ±0,05°; s dostatkem úhlopříček jen ±10° (tvar pak určují míry),</li>
 *   <li>neměřené stěny: jen velmi volná vazba na náčrt, aby úloha měla řešení.</li>
 * </ul>
 * Když se obrys z naměřených délek neuzavře, nesouhlas se rozloží hlavně do úhlů
 * (ty jsou nejistější), změřené délky zůstanou skoro beze změny. Úhlopříčka úhly upřesní.
 */
final class Solver {
    static final double SIGMA_LEN = 0.003, SIGMA_AR_LEN = 0.03, SIGMA_FREE = 100;
    static final double SIGMA_ANG_SKETCH = 0.5, SIGMA_ANG_AR = 1.5, SIGMA_ANG_FIXED = 0.05, SIGMA_ANG_LOOSE = 10;
    /** Stav délky stěny. */
    static final int MEASURED = 0, AR = 1, COMPUTED = 2, ESTIMATE = 3;
    /** Hranice nesouhlasu obrysu [m]: do 1 cm v pořádku, do 3 cm drobnost, víc = chyba v měrách. */
    static final double OK = 0.01, WARN = 0.03;

    static final class Solution {
        int n;
        double[] x, y;        // rohy po vyrovnání (souřadnice místnosti) [m]
        double[] len;         // délky stěn [m]: změřená, nebo dopočtená z tvaru
        int[] state;          // MEASURED / AR / COMPUTED / ESTIMATE
        double[] resid;       // změřeno − vyrovnáno [m] (NaN u neměřených)
        double[] angle;       // vnitřní úhly [°]
        double[] diagResid;   // u úhlopříček [m]
        double misclosure = Double.NaN; // o kolik se obrys z měr neuzavře (jen když jsou změřené všechny stěny)
        double area, perimeter;

        boolean complete() {
            for (int s : state) if (s == ESTIMATE) return false;
            return true;
        }

        int quality() {
            double m = misclosure;
            for (double d : diagResid) m = Double.isNaN(m) ? Math.abs(d) : Math.max(m, Math.abs(d));
            if (Double.isNaN(m) || m <= OK) return 0;
            return m <= WARN ? 1 : 2;
        }
    }

    private Solver() {}

    static Solution solve(Room r) {
        int n = r.size();
        Solution s = new Solution();
        s.n = n;
        s.x = new double[n];
        s.y = new double[n];
        s.len = new double[n];
        s.state = new int[n];
        s.resid = new double[n];
        s.angle = new double[n];
        s.diagResid = new double[r.diags.size()];
        if (n < 3) return s;

        // Předpokládané zatočení v každém rohu (vnější úhel, proti směru hodin kladný) a jeho nejistota.
        double[] turn0 = new double[n], sigT = new double[n];
        // Úhlopříček dost na určení tvaru (čtyřúhelník: jedna): pravé úhly z náčrtu už jen volně.
        boolean byDiags = n >= 4 ? r.diags.size() >= n - 3 : r.measuredWalls() == 3;
        double sketchSig = byDiags ? SIGMA_ANG_LOOSE : SIGMA_ANG_SKETCH;
        for (int k = 0; k < n; k++) {
            Room.Corner c = r.corner(k);
            if (c.angKind == Room.ANG_FIXED && !Double.isNaN(c.angle)) {
                turn0[k] = Math.PI - Math.toRadians(c.angle);
                sigT[k] = Math.toRadians(SIGMA_ANG_FIXED);
            } else {
                turn0[k] = sketchTurn(r, k);
                sigT[k] = Math.toRadians(c.angKind == Room.ANG_AR ? Math.max(SIGMA_ANG_AR, sketchSig) : sketchSig);
            }
        }

        // Výchozí tvar: postupně stěna po stěně (změřené délky, předpokládané úhly),
        // nesouhlas rozdělený úměrně délce (pravidlo kompasu).
        double[] L = new double[n];
        boolean allMeasured = true;
        for (int i = 0; i < n; i++) {
            Room.Corner c = r.corner(i);
            L[i] = c.measured() ? c.len : r.sketchLen(i);
            if (!c.measured()) allMeasured = false;
        }
        double[] vx = new double[n + 1], vy = new double[n + 1];
        double bearing = 0, total = 0;
        for (int i = 0; i < n; i++) {
            if (i > 0) bearing += turn0[i];
            vx[i + 1] = vx[i] + L[i] * Math.cos(bearing);
            vy[i + 1] = vy[i] + L[i] * Math.sin(bearing);
            total += L[i];
        }
        double mx = vx[n], my = vy[n];
        if (allMeasured) s.misclosure = Math.hypot(mx, my);
        double cum = 0;
        for (int i = 1; i < n; i++) {
            cum += L[i - 1];
            vx[i] -= mx * cum / total;
            vy[i] -= my * cum / total;
        }
        // Stěna 0 ve směru osy x: pevný počátek a směr (3 stupně volnosti z 2n).
        double a0 = Math.atan2(vy[1], vx[1]);
        double ca = Math.cos(-a0), sa = Math.sin(-a0);
        double[] px = new double[n], py = new double[n];
        for (int i = 0; i < n; i++) {
            px[i] = vx[i] * ca - vy[i] * sa;
            py[i] = vx[i] * sa + vy[i] * ca;
        }
        py[1] = 0;

        int m = 2 * n - 3;
        double[][] N = new double[m][m];
        double lambda = 1e-6;
        double cost = cost(r, px, py, turn0, sigT);
        for (int it = 0; it < 60; it++) {
            for (double[] row : N) java.util.Arrays.fill(row, 0);
            double[] b = new double[m];
            normal(r, px, py, turn0, sigT, N, b);
            double[] d = null;
            double[] tx = null, ty = null;
            double newCost = cost;
            for (int tries = 0; tries < 8; tries++) {
                double[][] A = new double[m][];
                for (int i = 0; i < m; i++) {
                    A[i] = N[i].clone();
                    A[i][i] += lambda * Math.max(1e-12, N[i][i]) + 1e-12;
                }
                d = cholSolve(A, b);
                if (d == null) {
                    lambda *= 10;
                    continue;
                }
                tx = px.clone();
                ty = py.clone();
                apply(tx, ty, d, n);
                newCost = cost(r, tx, ty, turn0, sigT);
                if (newCost <= cost * (1 + 1e-12)) break;
                lambda *= 10;
                d = null;
            }
            if (d == null) break;
            System.arraycopy(tx, 0, px, 0, n);
            System.arraycopy(ty, 0, py, 0, n);
            lambda = Math.max(1e-9, lambda / 10);
            double step = 0;
            for (double v : d) step = Math.max(step, Math.abs(v));
            boolean done = step < 1e-9 || Math.abs(cost - newCost) <= 1e-14 * Math.max(1, cost);
            cost = newCost;
            if (done) break;
        }

        // Nejistota neměřených délek: dopočtené (určené tvarem) × jen odhad z náčrtu.
        for (double[] row : N) java.util.Arrays.fill(row, 0);
        normal(r, px, py, turn0, sigT, N, new double[m]);
        double[][] inv = inverse(N);

        // Zpět do polohy náčrtu: roh 0 na svém místě, stěna 0 ve směru jako v náčrtu.
        Room.Corner c0 = r.corner(0), c1 = r.corner(1);
        double sb = Math.atan2(c1.y - c0.y, c1.x - c0.x);
        double cb = Math.cos(sb), sn = Math.sin(sb);
        for (int i = 0; i < n; i++) {
            s.x[i] = c0.x + px[i] * cb - py[i] * sn;
            s.y[i] = c0.y + px[i] * sn + py[i] * cb;
        }
        for (int i = 0; i < n; i++) {
            int j = (i + 1) % n;
            double adj = Math.hypot(px[j] - px[i], py[j] - py[i]);
            Room.Corner c = r.corner(i);
            if (c.measured()) {
                s.len[i] = c.len;
                s.resid[i] = c.len - adj;
                s.state[i] = c.src == Room.SRC_AR ? AR : MEASURED;
            } else {
                s.len[i] = adj;
                s.resid[i] = Double.NaN;
                double sig = inv == null ? SIGMA_FREE : Math.sqrt(Math.max(0, quad(inv, lengthGrad(px, py, i, j, n), n)));
                s.state[i] = sig < 1.0 ? COMPUTED : ESTIMATE;
            }
            s.perimeter += s.len[i];
        }
        for (int k = 0; k < n; k++) s.angle[k] = 180 - Math.toDegrees(turn(px, py, k, n));
        for (int k = 0; k < r.diags.size(); k++) {
            Room.Diag dg = r.diags.get(k);
            s.diagResid[k] = dg.len - Math.hypot(px[dg.b] - px[dg.a], py[dg.b] - py[dg.a]);
        }
        double a = 0;
        for (int i = 0; i < n; i++) {
            int j = (i + 1) % n;
            a += px[i] * py[j] - px[j] * py[i];
        }
        s.area = Math.abs(a) / 2;
        return s;
    }

    /** Zatočení v rohu k podle náčrtu (z obvodu proti směru hodin: vlevo kladně). */
    static double sketchTurn(Room r, int k) {
        Room.Corner p = r.corner(k - 1), c = r.corner(k), q = r.corner(k + 1);
        double b1 = Math.atan2(c.y - p.y, c.x - p.x), b2 = Math.atan2(q.y - c.y, q.x - c.x);
        return wrap(b2 - b1);
    }

    static double turn(double[] x, double[] y, int k, int n) {
        int p = (k - 1 + n) % n, q = (k + 1) % n;
        double b1 = Math.atan2(y[k] - y[p], x[k] - x[p]), b2 = Math.atan2(y[q] - y[k], x[q] - x[k]);
        return wrap(b2 - b1);
    }

    static double wrap(double a) {
        while (a > Math.PI) a -= 2 * Math.PI;
        while (a <= -Math.PI) a += 2 * Math.PI;
        return a;
    }

    // ------------------------------------------------------------------ pozorování

    /** Index parametru pro souřadnici rohu (0 = x, 1 = y), −1 = pevná. */
    private static int idx(int i, int c) {
        if (i == 0) return -1;
        if (i == 1) return c == 0 ? 0 : -1;
        return 2 * i - 3 + c;
    }

    private static void forEachObs(Room r, double[] x, double[] y, double[] turn0, double[] sigT, ObsSink sink) {
        int n = r.size();
        double[] g = new double[2 * n];
        for (int i = 0; i < n; i++) {
            Room.Corner c = r.corner(i);
            int j = (i + 1) % n;
            java.util.Arrays.fill(g, 0);
            double res;
            double sig;
            if (c.measured()) {
                res = c.len - lenGrad(x, y, i, j, g);
                sig = c.src == Room.SRC_AR ? SIGMA_AR_LEN : SIGMA_LEN;
            } else {
                res = r.sketchLen(i) - lenGrad(x, y, i, j, g);
                sig = SIGMA_FREE;
            }
            sink.add(g, res, 1 / (sig * sig));
        }
        for (Room.Diag d : r.diags) {
            if (d.a == d.b || d.a >= n || d.b >= n) continue;
            java.util.Arrays.fill(g, 0);
            double res = d.len - lenGrad(x, y, d.a, d.b, g);
            sink.add(g, res, 1 / (SIGMA_LEN * SIGMA_LEN));
        }
        for (int k = 0; k < n; k++) {
            java.util.Arrays.fill(g, 0);
            double res = wrap(turn0[k] - turnGrad(x, y, k, n, g));
            sink.add(g, res, 1 / (sigT[k] * sigT[k]));
        }
    }

    /** Pozorování: gradient podle souřadnic rohů (g[2i] = x, g[2i+1] = y), zbytek (pozorováno − model), váha. */
    private interface ObsSink {
        void add(double[] g, double res, double w);
    }

    private static double cost(Room r, double[] x, double[] y, double[] turn0, double[] sigT) {
        double[] c = {0};
        forEachObs(r, x, y, turn0, sigT, (g, res, w) -> c[0] += w * res * res);
        return c[0];
    }

    private static void normal(Room r, double[] x, double[] y, double[] turn0, double[] sigT, double[][] N, double[] b) {
        int n = r.size();
        int[] ix = new int[2 * n];
        for (int i = 0; i < n; i++) {
            ix[2 * i] = idx(i, 0);
            ix[2 * i + 1] = idx(i, 1);
        }
        forEachObs(r, x, y, turn0, sigT, (g, res, w) -> {
            for (int p = 0; p < g.length; p++) {
                if (g[p] == 0 || ix[p] < 0) continue;
                int a = ix[p];
                b[a] += w * g[p] * res;
                for (int q = 0; q < g.length; q++) {
                    if (g[q] == 0 || ix[q] < 0) continue;
                    N[a][ix[q]] += w * g[p] * g[q];
                }
            }
        });
    }

    private static double lenGrad(double[] x, double[] y, int a, int b, double[] g) {
        double dx = x[b] - x[a], dy = y[b] - y[a];
        double f = Math.hypot(dx, dy);
        if (f < 1e-12) return 0;
        g[2 * b] += dx / f;
        g[2 * b + 1] += dy / f;
        g[2 * a] -= dx / f;
        g[2 * a + 1] -= dy / f;
        return f;
    }

    private static double turnGrad(double[] x, double[] y, int k, int n, double[] g) {
        int p = (k - 1 + n) % n, q = (k + 1) % n;
        double e1x = x[k] - x[p], e1y = y[k] - y[p], e2x = x[q] - x[k], e2y = y[q] - y[k];
        double l1 = e1x * e1x + e1y * e1y, l2 = e2x * e2x + e2y * e2y;
        if (l1 < 1e-18 || l2 < 1e-18) return 0;
        // dβ/de = (−ey, ex) / |e|²
        double b2x = -e2y / l2, b2y = e2x / l2, b1x = -e1y / l1, b1y = e1x / l1;
        g[2 * q] += b2x;
        g[2 * q + 1] += b2y;
        g[2 * k] += -b2x - b1x;
        g[2 * k + 1] += -b2y - b1y;
        g[2 * p] += b1x;
        g[2 * p + 1] += b1y;
        return wrap(Math.atan2(e2y, e2x) - Math.atan2(e1y, e1x));
    }

    /** Gradient délky stěny podle parametrů (pro nejistotu dopočtené délky). */
    private static double[] lengthGrad(double[] x, double[] y, int a, int b, int n) {
        double[] g = new double[2 * n];
        lenGrad(x, y, a, b, g);
        double[] out = new double[2 * n - 3];
        for (int i = 0; i < n; i++) {
            for (int c = 0; c < 2; c++) {
                int k = idx(i, c);
                if (k >= 0) out[k] += g[2 * i + c];
            }
        }
        return out;
    }

    private static double quad(double[][] inv, double[] g, int n) {
        double s = 0;
        for (int i = 0; i < g.length; i++) {
            if (g[i] == 0) continue;
            for (int j = 0; j < g.length; j++) s += g[i] * inv[i][j] * g[j];
        }
        return s;
    }

    private static void apply(double[] x, double[] y, double[] d, int n) {
        for (int i = 1; i < n; i++) {
            int ixp = idx(i, 0), iyp = idx(i, 1);
            if (ixp >= 0) x[i] += d[ixp];
            if (iyp >= 0) y[i] += d[iyp];
        }
    }

    // ------------------------------------------------------------------ lineární algebra

    /** Řeší A·x = b pro symetrickou pozitivně definitní A (Cholesky). Null, když A není PD. */
    static double[] cholSolve(double[][] A, double[] b) {
        double[][] L = chol(A);
        return L == null ? null : solveL(L, b);
    }

    private static double[] solveL(double[][] L, double[] b) {
        int m = b.length;
        double[] z = new double[m];
        for (int i = 0; i < m; i++) {
            double s = b[i];
            for (int k = 0; k < i; k++) s -= L[i][k] * z[k];
            z[i] = s / L[i][i];
        }
        double[] x = new double[m];
        for (int i = m - 1; i >= 0; i--) {
            double s = z[i];
            for (int k = i + 1; k < m; k++) s -= L[k][i] * x[k];
            x[i] = s / L[i][i];
        }
        return x;
    }

    private static double[][] chol(double[][] A) {
        int m = A.length;
        double[][] L = new double[m][m];
        for (int i = 0; i < m; i++) {
            for (int j = 0; j <= i; j++) {
                double s = A[i][j];
                for (int k = 0; k < j; k++) s -= L[i][k] * L[j][k];
                if (i == j) {
                    if (s <= 0) return null;
                    L[i][i] = Math.sqrt(s);
                } else {
                    L[i][j] = s / L[j][j];
                }
            }
        }
        return L;
    }

    private static double[][] inverse(double[][] N) {
        int m = N.length;
        double[][] A = new double[m][];
        for (int i = 0; i < m; i++) {
            A[i] = N[i].clone();
            A[i][i] += 1e-15;
        }
        double[][] L = chol(A);
        if (L == null) return null;
        double[][] inv = new double[m][m];
        for (int c = 0; c < m; c++) {
            double[] e = new double[m];
            e[c] = 1;
            double[] col = solveL(L, e);
            for (int r = 0; r < m; r++) inv[r][c] = col[r];
        }
        return inv;
    }
}
