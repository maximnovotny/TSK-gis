package cz.pudorys;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 3D model podlaží z vyrovnaných místností: podlaha, stěny s tloušťkou (polovina příčky ven
 * z místnosti, takže sousední místnosti se stěnami dotýkají), otvory dveří a oken, otevřená
 * křídla dveří a skla.
 *
 * <p>Pro prohlížení se dají snížit přední stěny (pohled do „domečku“) nebo všechny (řez).
 * Pro export jsou všechny díly uzavřená tělesa, takže model jde otevřít v CAD i vytisknout.
 * Souřadnice v metrech: x, y jako v půdorysu, z nahoru.
 */
final class Model3D {
    static final double DEFAULT_HEIGHT = 2.6;
    /** Výška snížené přední stěny a výška řezu [m]. */
    static final double LOW = 0.3, SECTION = 1.0;
    /** Tloušťka podlahové desky v exportu, křídla dveří a skla [m]. */
    static final double SLAB = 0.1, LEAF = 0.04, GLASS = 0.012;
    /** Odstup pater nad sebou v exportu: výška nejvyšší místnosti + strop [m]. */
    static final double CEILING = 0.3;

    static final int WALLS_OPEN = 0, WALLS_FULL = 1, WALLS_SECTION = 2;
    static final int M_FLOOR = 0, M_WALL = 1, M_OUTER = 2, M_TOP = 3, M_REVEAL = 4, M_GLASS = 5, M_DOOR = 6;
    static final int P_WALL = 0, P_LEAF = 1, P_SLAB = 2;

    /** Rovinný mnohoúhelník: body x, y, z za sebou, obíhají proti směru hodin při pohledu z normály. */
    static final class Face {
        final double[] p;
        final double nx, ny, nz;
        final int mat;
        final boolean twoSided;

        Face(double[] pts, double nx, double ny, double nz, int mat, boolean twoSided) {
            double l = Math.sqrt(nx * nx + ny * ny + nz * nz);
            this.nx = nx / l;
            this.ny = ny / l;
            this.nz = nz / l;
            this.mat = mat;
            this.twoSided = twoSided;
            // Newellova normála: když obíhá opačně, otočit pořadí bodů.
            double sx = 0, sy = 0, sz = 0;
            int n = pts.length / 3;
            for (int i = 0; i < n; i++) {
                int j = (i + 1) % n;
                double xi = pts[3 * i], yi = pts[3 * i + 1], zi = pts[3 * i + 2];
                double xj = pts[3 * j], yj = pts[3 * j + 1], zj = pts[3 * j + 2];
                sx += (yi - yj) * (zi + zj);
                sy += (zi - zj) * (xi + xj);
                sz += (xi - xj) * (yi + yj);
            }
            if (sx * nx + sy * ny + sz * nz < 0) {
                double[] r = new double[pts.length];
                for (int i = 0; i < n; i++) System.arraycopy(pts, 3 * (n - 1 - i), r, 3 * i, 3);
                pts = r;
            }
            p = pts;
        }

        int size() {
            return p.length / 3;
        }
    }

    /** Díl kreslený najednou (stěna, křídlo dveří, deska). Pořadí kreslení podle úsečky v půdorysu. */
    static final class Part {
        final Plan plan;
        final int kind;
        final double ax, ay, bx, by;
        final List<Face> faces = new ArrayList<>();

        Part(Plan plan, int kind, double ax, double ay, double bx, double by) {
            this.plan = plan;
            this.kind = kind;
            this.ax = ax;
            this.ay = ay;
            this.bx = bx;
            this.by = by;
        }
    }

    /** Otvor ve stěně: od–do podél vnitřního líce [m], spodek a vršek [m nad podlahou]. */
    static final class Hole {
        final Room.Opening o;
        final double a, b, z0, z1;

        Hole(Room.Opening o, double a, double b, double z0, double z1) {
            this.o = o;
            this.a = a;
            this.b = b;
            this.z0 = z0;
            this.z1 = z1;
        }
    }

    /** Místnost v souřadnicích podlaží: vnitřní a vnější (zkosené) rohy, výška, otvory. */
    static final class Plan {
        final Room room;
        final Solver.Solution sol;
        final int n, sign;
        final double[] x, y, ox, oy, len;
        final double h;
        final boolean hKnown;
        final List<List<Hole>> holes = new ArrayList<>();
        final double lx, ly;
        /** Výška podlahy (patra nad sebou v exportu). */
        double z;

        Plan(Room r, Solver.Solution s, double t) {
            room = r;
            sol = s;
            double[][] w = Floors.world(r, s);
            x = w[0];
            y = w[1];
            n = x.length;
            sign = PlanPainter.signedArea(x, y) >= 0 ? 1 : -1;
            hKnown = !Double.isNaN(r.height) && r.height > 0.3;
            h = hKnown ? r.height : DEFAULT_HEIGHT;
            len = new double[n];
            double[] nx = new double[n], ny = new double[n]; // normály ven
            for (int i = 0; i < n; i++) {
                int j = (i + 1) % n;
                double dx = x[j] - x[i], dy = y[j] - y[i], l = Math.hypot(dx, dy);
                len[i] = l;
                if (l > 1e-9) {
                    nx[i] = sign * dy / l;
                    ny[i] = -sign * dx / l;
                }
            }
            ox = new double[n];
            oy = new double[n];
            for (int i = 0; i < n; i++) {
                int k = (i - 1 + n) % n;
                double mx = nx[k] + nx[i], my = ny[k] + ny[i];
                double d = Math.max(0.1, 1 + nx[k] * nx[i] + ny[k] * ny[i]);
                ox[i] = x[i] + t * mx / d;
                oy[i] = y[i] + t * my / d;
            }
            for (int i = 0; i < n; i++) holes.add(new ArrayList<>());
            for (Room.Opening o : r.openings) {
                if (o.wall < 0 || o.wall >= n || len[o.wall] < 0.05) continue;
                double l = len[o.wall], wd = Math.min(o.width, l);
                double st = Double.isNaN(o.offset) ? (l - wd) / 2 : Math.max(0, Math.min(l - wd, o.offset));
                double z0 = o.type == Room.WINDOW ? Math.max(0, o.sill) : 0;
                double z1 = Math.min(h, z0 + Math.max(0.05, o.height));
                if (z1 - z0 < 0.02 || wd < 0.02) continue;
                holes.get(o.wall).add(new Hole(o, st, st + wd, z0, z1));
            }
            for (int i = 0; i < n; i++) {
                List<Hole> hs = holes.get(i);
                Collections.sort(hs, (p, q) -> Double.compare(p.a, q.a));
                // Překrývající se otvory zkrátit, ať z nich nevznikne nesmysl.
                List<Hole> ok = new ArrayList<>();
                double end = 0;
                for (Hole hl : hs) {
                    double a = Math.max(hl.a, end);
                    if (hl.b - a < 0.02) continue;
                    ok.add(a == hl.a ? hl : new Hole(hl.o, a, hl.b, hl.z0, hl.z1));
                    end = hl.b;
                }
                holes.set(i, ok);
            }
            double[] lp = PlanPainter.labelPoint(x, y);
            lx = lp[0];
            ly = lp[1];
        }

        /** Podlahová plocha místnosti [m²]. */
        double area() {
            return Math.abs(PlanPainter.signedArea(x, y));
        }
    }

    final String name;
    /** Tloušťka stěny ven z místnosti (polovina příčky) [m]. */
    final double t;
    final List<Plan> plans = new ArrayList<>();
    double minX, minY, maxX, maxY, minZ, maxZ;

    private Model3D(String name, double t) {
        this.name = name;
        this.t = t;
    }

    /** Model podlaží, nebo jen jedné místnosti (onlyRoom = id). */
    static Model3D of(Project.Floor f, Map<String, Solver.Solution> sols, String onlyRoom) {
        Model3D m = new Model3D(f.name, Math.max(0.02, f.wall / 2));
        for (Room r : f.rooms) {
            if (r.size() < 3 || (onlyRoom != null && !onlyRoom.equals(r.id))) continue;
            Solver.Solution s = sols == null ? null : sols.get(r.id);
            if (s == null) s = Solver.solve(r);
            m.plans.add(new Plan(r, s, m.t));
        }
        m.bounds();
        return m;
    }

    /** Posunout celé podlaží do výšky z (patra nad sebou). */
    Model3D lift(double z) {
        for (Plan p : plans) p.z = z;
        bounds();
        return this;
    }

    double topHeight() {
        double h = 0;
        for (Plan p : plans) h = Math.max(h, p.h);
        return h;
    }

    Plan plan(String roomId) {
        for (Plan p : plans) if (p.room.id.equals(roomId)) return p;
        return null;
    }

    private void bounds() {
        if (plans.isEmpty()) {
            minX = minY = minZ = 0;
            maxX = 4;
            maxY = 3;
            maxZ = DEFAULT_HEIGHT;
            return;
        }
        minX = minY = minZ = Double.MAX_VALUE;
        maxX = maxY = maxZ = -Double.MAX_VALUE;
        for (Plan p : plans) {
            for (int i = 0; i < p.n; i++) {
                minX = Math.min(minX, p.ox[i]);
                maxX = Math.max(maxX, p.ox[i]);
                minY = Math.min(minY, p.oy[i]);
                maxY = Math.max(maxY, p.oy[i]);
            }
            minZ = Math.min(minZ, p.z);
            maxZ = Math.max(maxZ, p.z + p.h);
        }
    }

    // ================================================================== díly

    /** Díly k prohlížení: přední stěny (nebo všechny) snížené podle režimu a polohy kamery. */
    List<Part> parts(int walls, double camX, double camY) {
        return build(walls, camX, camY, false);
    }

    /** Uzavřená tělesa pro export: desky podlahy, celé stěny, dveře, skla. */
    List<Part> solids() {
        return build(WALLS_FULL, 0, 0, true);
    }

    private List<Part> build(int walls, double cx, double cy, boolean closed) {
        List<Part> out = new ArrayList<>();
        for (Plan p : plans) {
            double[] top = new double[p.n];
            for (int i = 0; i < p.n; i++) top[i] = wallTop(p, i, walls, cx, cy);
            if (closed) out.add(slab(p));
            for (int i = 0; i < p.n; i++) {
                if (p.len[i] < 1e-4) continue;
                out.add(wall(p, i, top[i], top[(i - 1 + p.n) % p.n], top[(i + 1) % p.n], closed));
                for (Hole hl : p.holes.get(i)) {
                    if (hl.o.type == Room.DOOR) out.add(leaf(p, i, hl, top[i], closed));
                }
            }
        }
        return out;
    }

    static double wallTop(Plan p, int i, int walls, double cx, double cy) {
        if (walls == WALLS_SECTION) return Math.min(p.h, SECTION);
        if (walls == WALLS_OPEN && !facesCamera(p, i, cx, cy)) return Math.min(p.h, LOW);
        return p.h;
    }

    /** Je kamera (v půdorysu) na straně místnosti, tedy vidí vnitřní líc stěny? */
    static boolean facesCamera(Plan p, int i, double cx, double cy) {
        int j = (i + 1) % p.n;
        double l = p.len[i];
        if (l < 1e-9) return true;
        double ux = (p.x[j] - p.x[i]) / l, uy = (p.y[j] - p.y[i]) / l;
        double inx = -p.sign * uy, iny = p.sign * ux;
        double mx = (p.x[i] + p.x[j]) / 2, my = (p.y[i] + p.y[j]) / 2;
        return inx * (cx - mx) + iny * (cy - my) > 0;
    }

    /** Stěna i: vnitřní a vnější líc, ostění otvorů, skla, čela, vršek (a spodek). */
    private Part wall(Plan p, int i, double top, double topPrev, double topNext, boolean closed) {
        int j = (i + 1) % p.n;
        double x0 = p.x[i], y0 = p.y[i], l = p.len[i], z = p.z;
        double ux = (p.x[j] - x0) / l, uy = (p.y[j] - y0) / l;
        double inx = -p.sign * uy, iny = p.sign * ux, outx = -inx, outy = -iny;
        double s0 = (p.ox[i] - x0) * ux + (p.oy[i] - y0) * uy;
        double s1 = (p.ox[j] - x0) * ux + (p.oy[j] - y0) * uy;
        double ex = x0 + outx * t, ey = y0 + outy * t; // počátek vnějšího líce
        Part part = new Part(p, P_WALL, (x0 + p.ox[i]) / 2, (y0 + p.oy[i]) / 2,
                (p.x[j] + p.ox[j]) / 2, (p.y[j] + p.oy[j]) / 2);

        List<double[]> hs = new ArrayList<>(); // a, b, z0, z1, okno?
        for (Hole hl : p.holes.get(i)) {
            double z1 = Math.min(hl.z1, top);
            if (z1 - hl.z0 < 0.01) continue;
            hs.add(new double[]{hl.a, hl.b, hl.z0, z1, hl.o.type == Room.WINDOW ? 1 : 0});
        }
        // Ostění, nadpraží, parapet a sklo (kreslí se první, líce je překryjí).
        for (double[] h : hs) {
            double a = h[0], b = h[1], za = z + h[2], zb = z + h[3];
            double ao = clamp(a, s0, s1), bo = clamp(b, s0, s1);
            vquad(part, M_REVEAL, x0 + ux * a, y0 + uy * a, ex + ux * ao, ey + uy * ao, za, zb, ux, uy);
            vquad(part, M_REVEAL, x0 + ux * b, y0 + uy * b, ex + ux * bo, ey + uy * bo, za, zb, -ux, -uy);
            double[] q = {x0 + ux * a, y0 + uy * a, x0 + ux * b, y0 + uy * b,
                    ex + ux * bo, ey + uy * bo, ex + ux * ao, ey + uy * ao};
            if (h[3] < top - 1e-6) hquad(part, M_REVEAL, q, zb, false);
            if (h[2] > 1e-6) hquad(part, M_REVEAL, q, za, true);
            if (h[4] == 1) {
                double g0 = t / 2 - GLASS / 2, g1 = t / 2 + GLASS / 2;
                double[] fp = {x0 + ux * a + outx * g0, y0 + uy * a + outy * g0, x0 + ux * b + outx * g0,
                        y0 + uy * b + outy * g0, x0 + ux * b + outx * g1, y0 + uy * b + outy * g1,
                        x0 + ux * a + outx * g1, y0 + uy * a + outy * g1};
                box(part, M_GLASS, fp, za, zb, true);
            }
        }
        // Líce.
        strips(part, M_WALL, x0, y0, ux, uy, 0, l, z, top, hs, inx, iny);
        strips(part, M_OUTER, ex, ey, ux, uy, s0, s1, z, top, hs, outx, outy);
        // Čela: jen tam, kde soused je nižší (u exportu celá, tělesa jsou uzavřená).
        double lowA = closed ? 0 : Math.max(0, topPrev), lowB = closed ? 0 : Math.max(0, topNext);
        if (top - lowA > 1e-6) end(part, x0, y0, p.ox[i], p.oy[i], z + lowA, z + top, -ux, -uy);
        if (top - lowB > 1e-6) end(part, p.x[j], p.y[j], p.ox[j], p.oy[j], z + lowB, z + top, ux, uy);
        // Vršek (řez stěnou) a v exportu spodek.
        cap(part, p, i, hs, top, z + top, true, x0, y0, ex, ey, ux, uy, s0, s1);
        if (closed) cap(part, p, i, hs, top, z, false, x0, y0, ex, ey, ux, uy, s0, s1);
        return part;
    }

    /** Líc stěny bez otvorů: svislé pruhy mezi otvory a pod/nad nimi. */
    private static void strips(Part part, int mat, double bx, double by, double ux, double uy, double from,
                               double to, double z, double top, List<double[]> hs, double nx, double ny) {
        double cur = from;
        for (double[] h : hs) {
            double a = clamp(h[0], from, to), b = clamp(h[1], from, to);
            if (a > cur + 1e-6) rect(part, mat, bx, by, ux, uy, cur, a, z, z + top, nx, ny);
            if (b - a > 1e-6) {
                if (h[2] > 1e-6) rect(part, mat, bx, by, ux, uy, a, b, z, z + h[2], nx, ny);
                if (h[3] < top - 1e-6) rect(part, mat, bx, by, ux, uy, a, b, z + h[3], z + top, nx, ny);
            }
            cur = Math.max(cur, b);
        }
        if (to > cur + 1e-6) rect(part, mat, bx, by, ux, uy, cur, to, z, z + top, nx, ny);
    }

    private static void rect(Part part, int mat, double bx, double by, double ux, double uy, double sa, double sb,
                             double za, double zb, double nx, double ny) {
        vquad(part, mat, bx + ux * sa, by + uy * sa, bx + ux * sb, by + uy * sb, za, zb, nx, ny);
    }

    /** Vodorovná plocha stěny ve výšce zc: kusy mezi otvory, které ji protínají. */
    private static void cap(Part part, Plan p, int i, List<double[]> hs, double top, double zc, boolean up,
                            double x0, double y0, double ex, double ey, double ux, double uy, double s0, double s1) {
        int j = (i + 1) % p.n;
        double l = p.len[i];
        double inS = 0, outS = s0;
        boolean first = true;
        for (double[] h : hs) {
            boolean cuts = up ? h[3] >= top - 1e-6 : h[2] <= 1e-6;
            if (!cuts) continue;
            double a = h[0], ao = clamp(a, s0, s1);
            double[] q = {x0 + ux * inS, y0 + uy * inS, x0 + ux * a, y0 + uy * a, ex + ux * ao, ey + uy * ao,
                    first ? p.ox[i] : ex + ux * outS, first ? p.oy[i] : ey + uy * outS};
            if (a - inS > 1e-6) hquad(part, M_TOP, q, zc, up);
            inS = h[1];
            outS = clamp(h[1], s0, s1);
            first = false;
        }
        double[] q = {x0 + ux * inS, y0 + uy * inS, p.x[j], p.y[j], p.ox[j], p.oy[j],
                first ? p.ox[i] : ex + ux * outS, first ? p.oy[i] : ey + uy * outS};
        if (l - inS > 1e-6) hquad(part, M_TOP, q, zc, up);
    }

    /** Čelo stěny v rohu (spoj vnitřního a vnějšího rohu), normála směrem od stěny (dir). */
    private static void end(Part part, double ax, double ay, double bx, double by, double za, double zb,
                            double dirx, double diry) {
        double dx = bx - ax, dy = by - ay, l = Math.hypot(dx, dy);
        if (l < 1e-6) return;
        double nx = -dy / l, ny = dx / l;
        if (nx * dirx + ny * diry < 0) {
            nx = -nx;
            ny = -ny;
        }
        vquad(part, M_OUTER, ax, ay, bx, by, za, zb, nx, ny);
    }

    /** Křídlo dveří otevřené o 90° do místnosti, závěs na začátku otvoru (jako v půdorysu). */
    private Part leaf(Plan p, int i, Hole hl, double top, boolean closed) {
        int j = (i + 1) % p.n;
        double l = p.len[i], ux = (p.x[j] - p.x[i]) / l, uy = (p.y[j] - p.y[i]) / l;
        double inx = -p.sign * uy, iny = p.sign * ux;
        double w = hl.b - hl.a, hx = p.x[i] + ux * hl.a, hy = p.y[i] + uy * hl.a;
        double[] fp = {hx, hy, hx + inx * w, hy + iny * w, hx + inx * w + ux * LEAF, hy + iny * w + uy * LEAF,
                hx + ux * LEAF, hy + uy * LEAF};
        Part part = new Part(p, P_LEAF, hx + ux * LEAF / 2, hy + uy * LEAF / 2,
                hx + inx * w + ux * LEAF / 2, hy + iny * w + uy * LEAF / 2);
        box(part, M_DOOR, fp, p.z + 0.01, p.z + Math.min(hl.z1, top), closed);
        return part;
    }

    /** Deska podlahy pod místností a jejími stěnami (jen export). */
    private Part slab(Plan p) {
        Part part = new Part(p, P_SLAB, p.lx, p.ly, p.lx, p.ly);
        double[] fp = new double[2 * p.n];
        for (int i = 0; i < p.n; i++) {
            fp[2 * i] = p.ox[i];
            fp[2 * i + 1] = p.oy[i];
        }
        prism(part, M_FLOOR, fp, p.z - SLAB, p.z, true);
        return part;
    }

    /** Hranol nad konvexním čtyřúhelníkem (sklo, křídlo dveří). */
    private static void box(Part part, int mat, double[] fp, double za, double zb, boolean closed) {
        prism(part, mat, fp, za, zb, closed);
    }

    /** Hranol nad mnohoúhelníkem fp (x, y za sebou): boky, vršek, případně spodek. */
    private static void prism(Part part, int mat, double[] fp, double za, double zb, boolean closed) {
        int n = fp.length / 2;
        double area = 0;
        for (int i = 0; i < n; i++) {
            int j = (i + 1) % n;
            area += fp[2 * i] * fp[2 * j + 1] - fp[2 * j] * fp[2 * i + 1];
        }
        double sg = area >= 0 ? 1 : -1;
        for (int i = 0; i < n; i++) {
            int j = (i + 1) % n;
            double dx = fp[2 * j] - fp[2 * i], dy = fp[2 * j + 1] - fp[2 * i + 1], l = Math.hypot(dx, dy);
            if (l < 1e-9) continue;
            vquad(part, mat, fp[2 * i], fp[2 * i + 1], fp[2 * j], fp[2 * j + 1], za, zb, sg * dy / l, -sg * dx / l);
        }
        hpoly(part, mat, fp, zb, true);
        if (closed) hpoly(part, mat, fp, za, false);
    }

    private static void vquad(Part part, int mat, double ax, double ay, double bx, double by, double za, double zb,
                              double nx, double ny) {
        part.faces.add(new Face(new double[]{ax, ay, za, bx, by, za, bx, by, zb, ax, ay, zb}, nx, ny, 0, mat,
                mat == M_GLASS));
    }

    private static void hquad(Part part, int mat, double[] q, double z, boolean up) {
        hpoly(part, mat, q, z, up);
    }

    private static void hpoly(Part part, int mat, double[] xy, double z, boolean up) {
        int n = xy.length / 2;
        double[] pts = new double[3 * n];
        for (int i = 0; i < n; i++) {
            pts[3 * i] = xy[2 * i];
            pts[3 * i + 1] = xy[2 * i + 1];
            pts[3 * i + 2] = z;
        }
        part.faces.add(new Face(pts, 0, 0, up ? 1 : -1, mat, mat == M_GLASS));
    }

    private static double clamp(double v, double lo, double hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    // ================================================================== pořadí kreslení

    /**
     * Pořadí kreslení svislých dílů odzadu dopředu (malířův algoritmus). Díly stojí na podlaze,
     * takže stačí porovnat jejich úsečky v půdorysu při pohledu z místa kamery.
     */
    static List<Part> order(List<Part> parts, double vx, double vy) {
        int n = parts.size();
        List<List<Integer>> behind = new ArrayList<>(); // i se kreslí před (je za) těmi v seznamu
        int[] indeg = new int[n];
        for (int i = 0; i < n; i++) behind.add(new ArrayList<>());
        for (int i = 0; i < n; i++) {
            for (int k = i + 1; k < n; k++) {
                int o = inFront(parts.get(i), parts.get(k), vx, vy);
                if (o > 0) { // i je vpředu: k nejdřív
                    behind.get(k).add(i);
                    indeg[i]++;
                } else if (o < 0) {
                    behind.get(i).add(k);
                    indeg[k]++;
                }
            }
        }
        double[] dist = new double[n];
        for (int i = 0; i < n; i++) {
            Part p = parts.get(i);
            dist[i] = Math.hypot((p.ax + p.bx) / 2 - vx, (p.ay + p.by) / 2 - vy);
        }
        boolean[] done = new boolean[n];
        List<Part> out = new ArrayList<>(n);
        for (int step = 0; step < n; step++) {
            int best = -1;
            for (int i = 0; i < n; i++) {
                if (done[i] || indeg[i] > 0) continue;
                if (best < 0 || dist[i] > dist[best]) best = i;
            }
            if (best < 0) { // cyklus (místnosti se překrývají): nejvzdálenější
                for (int i = 0; i < n; i++) {
                    if (!done[i] && (best < 0 || dist[i] > dist[best])) best = i;
                }
            }
            done[best] = true;
            out.add(parts.get(best));
            for (int k : behind.get(best)) indeg[k]--;
        }
        return out;
    }

    /** +1 = díl a je z místa (vx, vy) před dílem b, −1 = za ním, 0 = nepřekrývají se. */
    static int inFront(Part a, Part b, double vx, double vy) {
        double ma = Math.atan2((a.ay + a.by) / 2 - vy, (a.ax + a.bx) / 2 - vx);
        double a1 = wrap(Math.atan2(a.ay - vy, a.ax - vx) - ma), a2 = wrap(Math.atan2(a.by - vy, a.bx - vx) - ma);
        double b1 = wrap(Math.atan2(b.ay - vy, b.ax - vx) - ma), b2 = wrap(Math.atan2(b.by - vy, b.bx - vx) - ma);
        double amin = Math.min(a1, a2), amax = Math.max(a1, a2), lo, hi;
        if (Math.abs(b1 - b2) <= Math.PI) {
            lo = Math.max(amin, Math.min(b1, b2));
            hi = Math.min(amax, Math.max(b1, b2));
        } else { // b obepíná směr dozadu (±π)
            double bh = Math.max(b1, b2), bl = Math.min(b1, b2);
            if (amax > bh) {
                lo = Math.max(amin, bh);
                hi = amax;
            } else if (amin < bl) {
                lo = amin;
                hi = Math.min(amax, bl);
            } else {
                return 0;
            }
        }
        if (hi - lo < 1e-7) return 0;
        double ang = ma + (lo + hi) / 2, dx = Math.cos(ang), dy = Math.sin(ang);
        double ta = ray(vx, vy, dx, dy, a), tb = ray(vx, vy, dx, dy, b);
        if (Double.isNaN(ta) || Double.isNaN(tb) || Math.abs(ta - tb) < 1e-9) return 0;
        return ta < tb ? 1 : -1;
    }

    private static double wrap(double a) {
        while (a > Math.PI) a -= 2 * Math.PI;
        while (a < -Math.PI) a += 2 * Math.PI;
        return a;
    }

    /** Vzdálenost po paprsku k úsečce dílu (NaN = mine). */
    private static double ray(double vx, double vy, double dx, double dy, Part p) {
        double ex = p.bx - p.ax, ey = p.by - p.ay;
        double den = dx * ey - dy * ex;
        if (Math.abs(den) < 1e-12) return Double.NaN;
        double wx = p.ax - vx, wy = p.ay - vy;
        double t = (wx * ey - wy * ex) / den, u = (wx * dy - wy * dx) / den;
        if (u < -1e-6 || u > 1 + 1e-6 || t <= 0) return Double.NaN;
        return t;
    }

    // ================================================================== export OBJ

    static final String[] OBJ_MATS = {"podlaha", "stena", "sklo", "dvere"};

    private static int objMat(int m) {
        switch (m) {
            case M_FLOOR: return 0;
            case M_GLASS: return 2;
            case M_DOOR: return 3;
            default: return 1;
        }
    }

    /**
     * Wavefront OBJ v metrech, osa Y nahoru (Blender, 3D prohlížeče, slicery). Každá místnost
     * má zvlášť podlahu, stěny, okna a dveře; patra jsou nad sebou.
     */
    static String obj(String title, List<Model3D> floors, String mtlFile) {
        StringBuilder sb = new StringBuilder();
        sb.append("# Půdorys – ").append(title).append("\n# jednotky: metry, osa Y nahoru\n");
        sb.append("mtllib ").append(mtlFile).append('\n');
        int base = 1;
        for (Model3D m : floors) {
            Map<String, List<Face>> objects = new LinkedHashMap<>();
            for (Part part : m.solids()) {
                String room = objName(m.name) + "_" + objName(part.plan.room.name);
                for (Face f : part.faces) {
                    String kind = f.mat == M_GLASS ? "okna" : part.kind == P_SLAB ? "podlaha"
                            : part.kind == P_LEAF ? "dvere" : "steny";
                    String key = room + "_" + kind;
                    List<Face> l = objects.get(key);
                    if (l == null) objects.put(key, l = new ArrayList<>());
                    l.add(f);
                }
            }
            for (Map.Entry<String, List<Face>> e : objects.entrySet()) {
                sb.append("o ").append(e.getKey()).append('\n');
                int mat = -1;
                for (Face f : e.getValue()) {
                    int om = objMat(f.mat);
                    if (om != mat) {
                        sb.append("usemtl ").append(OBJ_MATS[om]).append('\n');
                        mat = om;
                    }
                    int n = f.size();
                    for (int i = 0; i < n; i++) {
                        sb.append(String.format(Locale.ROOT, "v %.4f %.4f %.4f%n",
                                f.p[3 * i], f.p[3 * i + 2], -f.p[3 * i + 1]));
                    }
                    sb.append('f');
                    for (int i = 0; i < n; i++) sb.append(' ').append(base + i);
                    sb.append('\n');
                    base += n;
                }
            }
        }
        return sb.toString();
    }

    /** Jméno dílu v OBJ: bez diakritiky, mezer a teček (3. NP → 3_NP). */
    static String objName(String s) {
        return Export.safe(s).replace(".", "_").replaceAll("_+", "_").replaceAll("^_|_$", "");
    }

    static String mtl() {
        return "# Půdorys – materiály\n"
                + "newmtl podlaha\nKd 0.80 0.72 0.60\n\n"
                + "newmtl stena\nKd 0.95 0.95 0.93\n\n"
                + "newmtl sklo\nKd 0.55 0.75 0.95\nd 0.35\nTr 0.65\n\n"
                + "newmtl dvere\nKd 0.78 0.62 0.45\n";
    }

    /** Všechna patra projektu nad sebou (pro export). */
    static List<Model3D> project(Project p) {
        List<Model3D> out = new ArrayList<>();
        double z = 0;
        for (Project.Floor f : p.floors) {
            Model3D m = of(f, Floors.solve(f), null);
            if (m.plans.isEmpty()) continue;
            out.add(m.lift(z));
            z += m.topHeight() + CEILING;
        }
        return out;
    }
}
