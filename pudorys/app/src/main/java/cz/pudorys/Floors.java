package cz.pudorys;

import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.RectF;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Místnosti v půdorysu podlaží: umístění (posun, otočení), rámeček, kreslení
 * a přichycení místnosti ke stěnám sousedních (s tloušťkou příčky).
 */
final class Floors {
    private Floors() {}

    /** Vyrovnané tvary místností (počítají se jednou na překreslení obrazovky). */
    static Map<String, Solver.Solution> solve(Project.Floor f) {
        Map<String, Solver.Solution> m = new HashMap<>();
        for (Room r : f.rooms) m.put(r.id, Solver.solve(r));
        return m;
    }

    /** Rohy místnosti v souřadnicích podlaží [m]. */
    static double[][] world(Room r, Solver.Solution s) {
        int n = r.size();
        double[] x = new double[n], y = new double[n];
        double c = Math.cos(Math.toRadians(r.rot)), sn = Math.sin(Math.toRadians(r.rot));
        for (int i = 0; i < n; i++) {
            double lx = s != null && s.n == n ? s.x[i] : r.corner(i).x;
            double ly = s != null && s.n == n ? s.y[i] : r.corner(i).y;
            x[i] = r.px + lx * c - ly * sn;
            y[i] = r.py + lx * sn + ly * c;
        }
        return new double[][]{x, y};
    }

    /** Matice: metry místnosti → metry podlaží. */
    static Matrix placement(Room r) {
        Matrix m = new Matrix();
        m.setRotate((float) r.rot);
        m.postTranslate((float) r.px, (float) r.py);
        return m;
    }

    /** Rámeček podlaží v metrech (null, když nic není). */
    static double[] bounds(List<Room> rooms, Map<String, Solver.Solution> sols) {
        double[] b = null;
        for (Room r : rooms) {
            if (r.size() < 3) continue;
            double[][] p = world(r, sols.get(r.id));
            for (int i = 0; i < p[0].length; i++) {
                if (b == null) b = new double[]{p[0][i], p[1][i], p[0][i], p[1][i]};
                b[0] = Math.min(b[0], p[0][i]);
                b[1] = Math.min(b[1], p[1][i]);
                b[2] = Math.max(b[2], p[0][i]);
                b[3] = Math.max(b[3], p[1][i]);
            }
        }
        return b;
    }

    /** Matice: metry podlaží → pixely obdélníku box (osa y nahoru, střed, okraj). */
    static Matrix fit(double[] b, RectF box, float margin) {
        Matrix m = new Matrix();
        if (b == null) b = new double[]{0, 0, 4, 3};
        double bw = Math.max(0.5, b[2] - b[0]), bh = Math.max(0.5, b[3] - b[1]);
        float k = (float) Math.min((box.width() - 2 * margin) / bw, (box.height() - 2 * margin) / bh);
        k = Math.max(k, 1);
        m.setTranslate((float) -(b[0] + b[2]) / 2, (float) -(b[1] + b[3]) / 2);
        m.postScale(k, -k);
        m.postTranslate(box.centerX(), box.centerY());
        return m;
    }

    /** Všechny místnosti podlaží. */
    static void draw(Canvas cv, PlanPainter p, Matrix floorM, Project.Floor f, Map<String, Solver.Solution> sols,
                     int flags, String selected, int fill, int selFill) {
        int keepFill = p.fillColor;
        for (Room r : f.rooms) {
            if (r.size() < 3) continue;
            Matrix m = placement(r);
            m.postConcat(floorM);
            p.fillColor = r.id.equals(selected) ? selFill : fill;
            p.draw(cv, m, r, sols.get(r.id), flags);
        }
        p.fillColor = keepFill;
    }

    /** Místnost pod bodem (metry podlaží), nebo null. */
    static Room at(Project.Floor f, Map<String, Solver.Solution> sols, double x, double y) {
        for (int k = f.rooms.size() - 1; k >= 0; k--) {
            Room r = f.rooms.get(k);
            if (r.size() < 3) continue;
            double[][] p = world(r, sols.get(r.id));
            if (PlanPainter.inside(p[0], p[1], x, y)) return r;
        }
        return null;
    }

    /** Nová místnost vedle ostatních (vpravo, zarovnaná nahoru). */
    static void placeNew(Project.Floor f, Room r) {
        Map<String, Solver.Solution> sols = solve(f);
        java.util.List<Room> others = new java.util.ArrayList<>(f.rooms);
        others.remove(r);
        double[] b = bounds(others, sols);
        r.rot = 0;
        if (b == null) {
            r.px = 0;
            r.py = 0;
            return;
        }
        Solver.Solution s = Solver.solve(r);
        r.px = 0;
        r.py = 0;
        double[][] p = world(r, s);
        double minX = Double.MAX_VALUE, maxY = -Double.MAX_VALUE;
        for (int i = 0; i < p[0].length; i++) {
            minX = Math.min(minX, p[0][i]);
            maxY = Math.max(maxY, p[1][i]);
        }
        r.px = b[2] + f.wall - minX;
        r.py = b[3] - maxY;
    }

    /**
     * Přichycení přesouvané místnosti: najde stěnu sousední místnosti, která je s některou její stěnou
     * rovnoběžná, protilehlá a blízko, a posune místnost tak, aby mezi nimi byla přesně tloušťka příčky.
     * Pak ještě zarovná konce stěn (roh na roh), jsou-li blízko. Vrací posun [dx, dy] v metrech.
     */
    static double[] snap(Project.Floor f, Map<String, Solver.Solution> sols, Room moving, double tol) {
        double[][] pm = world(moving, sols.get(moving.id));
        int n = pm[0].length;
        double best = tol, sx = 0, sy = 0;
        double[] along = null; // směr stěny pro zarovnání konců
        double[][] pairA = null, pairB = null;
        for (Room o : f.rooms) {
            if (o == moving || o.size() < 3) continue;
            double[][] po = world(o, sols.get(o.id));
            int m = po[0].length;
            for (int i = 0; i < n; i++) {
                double ax = pm[0][i], ay = pm[1][i], bx = pm[0][(i + 1) % n], by = pm[1][(i + 1) % n];
                double dx = bx - ax, dy = by - ay, L = Math.hypot(dx, dy);
                if (L < 0.2) continue;
                double ux = dx / L, uy = dy / L;
                for (int j = 0; j < m; j++) {
                    double cx = po[0][j], cy = po[1][j], ex = po[0][(j + 1) % m], ey = po[1][(j + 1) % m];
                    double ex2 = ex - cx, ey2 = ey - cy, L2 = Math.hypot(ex2, ey2);
                    if (L2 < 0.2) continue;
                    // Protilehlé stěny: směry opačné (obě místnosti mají rohy proti směru hodin).
                    double dot = (ux * ex2 + uy * ey2) / L2;
                    if (dot > -0.996) continue;
                    // Překryv podél stěny.
                    double t1 = (cx - ax) * ux + (cy - ay) * uy, t2 = (ex - ax) * ux + (ey - ay) * uy;
                    double lo = Math.max(0, Math.min(t1, t2)), hi = Math.min(L, Math.max(t1, t2));
                    if (hi - lo < 0.1) continue;
                    // Vzdálenost ve směru ven z přesouvané místnosti (vpravo od směru stěny).
                    double ox = uy, oy = -ux;
                    double gap = (cx - ax) * ox + (cy - ay) * oy;
                    double err = gap - f.wall;
                    if (Math.abs(err) < best) {
                        best = Math.abs(err);
                        sx = ox * err;
                        sy = oy * err;
                        along = new double[]{ux, uy};
                        pairA = new double[][]{{ax, ay}, {bx, by}};
                        pairB = new double[][]{{cx, cy}, {ex, ey}};
                    }
                }
            }
        }
        if (along == null) return new double[]{0, 0};
        // Roh na roh: nejmenší posun podél stěny, který srovná některý konec.
        double shift = 0, bestShift = 0.15;
        for (double[] pa : pairA) {
            for (double[] pb : pairB) {
                double d = (pb[0] - pa[0]) * along[0] + (pb[1] - pa[1]) * along[1];
                if (Math.abs(d) < bestShift) {
                    bestShift = Math.abs(d);
                    shift = d;
                }
            }
        }
        return new double[]{sx + along[0] * shift, sy + along[1] * shift};
    }
}
