package cz.pudorys;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Kreslení 3D modelu na plátno: perspektivní kamera obíhající kolem modelu, stínování
 * podle světla, malířův algoritmus (odzadu dopředu) a popisky místností a stěn.
 * Stejné kreslení slouží pro obrazovku, obrázek ke sdílení i stránku v PDF.
 */
final class Render3D {
    /** Zorný úhel pro kratší stranu obrazu [°] a blízká ořezová rovina [m]. */
    static final double FOV = 50, NEAR = 0.05;
    static final double DEFAULT_AZ = -35, DEFAULT_EL = 38, TOP_EL = 89;

    static final int C_BG = 0xFFEEF0F3, C_GRID = 0xFFDCE1E8, C_FLOOR = 0xFFEAE2D4, C_FLOOR_SEL = 0xFFFFD6C2,
            C_WALL = 0xFFFDFDFC, C_OUTER = 0xFFDCE0E6, C_TOP = 0xFF2A2F37, C_REVEAL = 0xFFD2D7DE,
            C_GLASS = 0x705AA0E6, C_DOOR = 0xFFD5B189, C_INK = 0xFF15191E, C_INK2 = 0xFF4A5563;
    /** Směr ke světlu (shora od jihozápadu). */
    private static final double LX, LY, LZ;

    static {
        double x = -0.45, y = -0.7, z = 0.6, l = Math.sqrt(x * x + y * y + z * z);
        LX = x / l;
        LY = y / l;
        LZ = z / l;
    }

    Model3D model;
    int walls = Model3D.WALLS_OPEN;
    boolean dims;
    /** Barva pozadí (do PDF bílá kvůli tisku). */
    int background = C_BG;
    String selected;
    /** Kamera kolem cíle (tx, ty, tz): azimut [°] (0 = od jihu), výška nad obzorem [°], vzdálenost [m]. */
    double az = DEFAULT_AZ, el = DEFAULT_EL, dist = 10, tx, ty, tz;
    double fitDist = 10;

    private final float u;
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG), edge = new Paint(Paint.ANTI_ALIAS_FLAG),
            line = new Paint(Paint.ANTI_ALIAS_FLAG), text = new Paint(Paint.ANTI_ALIAS_FLAG),
            halo = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private double cx, cy, cz, rx, ry, ux, uy, uz, fx, fy, fz, focal, ox, oy;
    private double[] cam = new double[96], clip = new double[192];
    /** Podlahy promítnuté při posledním kreslení (pro ťuknutí na místnost). */
    private final List<Model3D.Plan> hitPlans = new ArrayList<>();
    private final List<float[]> hitPolys = new ArrayList<>();

    Render3D(Context c) {
        this(c, c.getResources().getDisplayMetrics().density);
    }

    /** unit = velikost 1 dp na plátně (PDF: body). */
    Render3D(Context c, float unit) {
        u = unit;
        fill.setStyle(Paint.Style.FILL);
        edge.setStyle(Paint.Style.STROKE);
        edge.setStrokeWidth(0.8f * u);
        edge.setStrokeJoin(Paint.Join.ROUND);
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeWidth(u);
        line.setColor(C_GRID);
        Typeface cond = Typeface.create("sans-serif-condensed", Typeface.BOLD);
        text.setTypeface(cond);
        text.setTextAlign(Paint.Align.CENTER);
        halo.setTypeface(cond);
        halo.setTextAlign(Paint.Align.CENTER);
        halo.setStyle(Paint.Style.STROKE);
        halo.setStrokeJoin(Paint.Join.ROUND);
        halo.setStrokeWidth(3.5f * u);
        halo.setColor(0xF2FFFFFF);
    }

    // ================================================================== kamera

    /** Celý model v záběru, výchozí úhel. */
    void fit() {
        az = DEFAULT_AZ;
        el = DEFAULT_EL;
        center();
    }

    /** Celý model v záběru, úhel ponechat. */
    void center() {
        Model3D m = model;
        if (m == null) return;
        tx = (m.minX + m.maxX) / 2;
        ty = (m.minY + m.maxY) / 2;
        tz = m.minZ + (m.maxZ - m.minZ) * 0.25;
        double dx = m.maxX - m.minX, dy = m.maxY - m.minY, dz = m.maxZ - m.minZ;
        double r = 0.5 * Math.sqrt(dx * dx + dy * dy + dz * dz);
        fitDist = Math.max(2, r / Math.sin(Math.toRadians(FOV / 2)) * 1.06);
        dist = fitDist;
    }

    void rotate(double dAz, double dEl) {
        az = ((az + dAz) % 360 + 540) % 360 - 180;
        el = Math.max(5, Math.min(TOP_EL, el + dEl));
    }

    void zoom(double k) {
        if (k > 0) dist = Math.max(fitDist * 0.12, Math.min(fitDist * 4, dist / k));
    }

    /** Posun cíle po podlaze tak, aby model jel s prsty. */
    void pan(double dxPx, double dyPx) {
        if (focal <= 0 || model == null) return;
        double k = dist / focal, a = Math.toRadians(az);
        double s = Math.max(0.3, Math.sin(Math.toRadians(el)));
        tx += -rx * dxPx * k - Math.sin(a) * dyPx * k / s;
        ty += -ry * dxPx * k + Math.cos(a) * dyPx * k / s;
        double mg = Math.max(1, fitDist * 0.3);
        tx = Math.max(model.minX - mg, Math.min(model.maxX + mg, tx));
        ty = Math.max(model.minY - mg, Math.min(model.maxY + mg, ty));
    }

    private void camera(int w, int h) {
        double a = Math.toRadians(az), e = Math.toRadians(el);
        double dx = Math.sin(a) * Math.cos(e), dy = -Math.cos(a) * Math.cos(e), dz = Math.sin(e);
        cx = tx + dist * dx;
        cy = ty + dist * dy;
        cz = tz + dist * dz;
        fx = -dx;
        fy = -dy;
        fz = -dz;
        double rl = Math.hypot(fx, fy);
        rx = fy / rl;
        ry = -fx / rl;
        ux = ry * fz;   // nahoru = vpravo × dopředu
        uy = -rx * fz;
        uz = rx * fy - ry * fx;
        focal = Math.min(w, h) / 2.0 / Math.tan(Math.toRadians(FOV / 2));
        ox = w / 2.0;
        oy = h / 2.0;
    }

    // ================================================================== kreslení

    void draw(Canvas c, int w, int h) {
        c.drawColor(background);
        hitPlans.clear();
        hitPolys.clear();
        if (model == null || w <= 0 || h <= 0) return;
        camera(w, h);
        grid(c);
        // Podlahy první: pohledem shora je nic nezakryje.
        List<Model3D.Plan> plans = new ArrayList<>(model.plans);
        Collections.sort(plans, (p, q) -> Double.compare(d2(q.lx, q.ly), d2(p.lx, p.ly)));
        for (Model3D.Plan p : plans) floor(c, p);
        for (Model3D.Part part : Model3D.order(model.parts(walls, cx, cy), cx, cy)) {
            for (Model3D.Face f : part.faces) face(c, f);
        }
        labels(c);
    }

    private double d2(double x, double y) {
        return (x - cx) * (x - cx) + (y - cy) * (y - cy);
    }

    private void floor(Canvas c, Model3D.Plan p) {
        int n = p.n;
        double[] pts = new double[3 * n];
        for (int i = 0; i < n; i++) {
            pts[3 * i] = p.x[i];
            pts[3 * i + 1] = p.y[i];
            pts[3 * i + 2] = p.z;
        }
        int col = p.room.id.equals(selected) ? C_FLOOR_SEL : C_FLOOR;
        float[] scr = new float[2 * n];
        if (poly(c, pts, n, shade(col, 0.9 + 0.1 * LZ), shade(col, 0.8), scr)) {
            hitPlans.add(p);
            hitPolys.add(scr);
        }
    }

    private void face(Canvas c, Model3D.Face f) {
        double vis = f.nx * (cx - f.p[0]) + f.ny * (cy - f.p[1]) + f.nz * (cz - f.p[2]);
        if (!f.twoSided && vis <= 0) return;
        int base = color(f.mat);
        if (f.mat == Model3D.M_TOP) {
            poly(c, f.p, f.size(), base, base, null);
            return;
        }
        double lam = f.nx * LX + f.ny * LY + f.nz * LZ;
        if (f.twoSided) lam = Math.abs(lam);
        int col = shade(base, 0.76 + 0.26 * Math.max(0, lam));
        int e = f.mat == Model3D.M_GLASS ? 0xB04A86C8 : shade(col, 0.8);
        poly(c, f.p, f.size(), col, e, null);
    }

    private static int color(int mat) {
        switch (mat) {
            case Model3D.M_FLOOR: return C_FLOOR;
            case Model3D.M_OUTER: return C_OUTER;
            case Model3D.M_TOP: return C_TOP;
            case Model3D.M_REVEAL: return C_REVEAL;
            case Model3D.M_GLASS: return C_GLASS;
            case Model3D.M_DOOR: return C_DOOR;
            default: return C_WALL;
        }
    }

    static int shade(int c, double k) {
        int r = (int) Math.min(255, ((c >> 16) & 0xFF) * k), g = (int) Math.min(255, ((c >> 8) & 0xFF) * k),
                b = (int) Math.min(255, (c & 0xFF) * k);
        return (c & 0xFF000000) | (r << 16) | (g << 8) | b;
    }

    /**
     * Mnohoúhelník ze světa na plátno (ořez blízkou rovinou). Vrací false, když není vidět.
     * Do screen zapíše promítnuté body, jen když se nic neořízlo.
     */
    private boolean poly(Canvas c, double[] p, int n, int fillCol, int edgeCol, float[] screen) {
        if (cam.length < 3 * n) cam = new double[3 * n];
        if (clip.length < 6 * n) clip = new double[6 * n];
        for (int i = 0; i < n; i++) {
            double dx = p[3 * i] - cx, dy = p[3 * i + 1] - cy, dz = p[3 * i + 2] - cz;
            cam[3 * i] = dx * rx + dy * ry;
            cam[3 * i + 1] = dx * ux + dy * uy + dz * uz;
            cam[3 * i + 2] = dx * fx + dy * fy + dz * fz;
        }
        int m = 0;
        for (int i = 0; i < n; i++) {
            int j = (i + 1) % n;
            double zi = cam[3 * i + 2], zj = cam[3 * j + 2];
            boolean in = zi >= NEAR, inJ = zj >= NEAR;
            if (in) {
                clip[3 * m] = cam[3 * i];
                clip[3 * m + 1] = cam[3 * i + 1];
                clip[3 * m + 2] = zi;
                m++;
            }
            if (in != inJ) {
                double t = (NEAR - zi) / (zj - zi);
                clip[3 * m] = cam[3 * i] + t * (cam[3 * j] - cam[3 * i]);
                clip[3 * m + 1] = cam[3 * i + 1] + t * (cam[3 * j + 1] - cam[3 * i + 1]);
                clip[3 * m + 2] = NEAR;
                m++;
            }
        }
        if (m < 3) return false;
        path.rewind();
        for (int k = 0; k < m; k++) {
            float sx = (float) (ox + focal * clip[3 * k] / clip[3 * k + 2]);
            float sy = (float) (oy - focal * clip[3 * k + 1] / clip[3 * k + 2]);
            if (k == 0) path.moveTo(sx, sy);
            else path.lineTo(sx, sy);
            if (screen != null && m == n) {
                screen[2 * k] = sx;
                screen[2 * k + 1] = sy;
            }
        }
        path.close();
        fill.setColor(fillCol);
        c.drawPath(path, fill);
        if (edgeCol != 0) {
            edge.setColor(edgeCol);
            c.drawPath(path, edge);
        }
        return screen == null || m == n;
    }

    /** Bod ze světa na plátno: {x, y} nebo null za kamerou. */
    float[] project(double x, double y, double z) {
        double dx = x - cx, dy = y - cy, dz = z - cz;
        double zc = dx * fx + dy * fy + dz * fz;
        if (zc < NEAR) return null;
        double xc = dx * rx + dy * ry, yc = dx * ux + dy * uy + dz * uz;
        return new float[]{(float) (ox + focal * xc / zc), (float) (oy - focal * yc / zc)};
    }

    /** Mřížka po metru na podlaze kolem modelu. */
    private void grid(Canvas c) {
        Model3D m = model;
        double z = m.minZ - 0.003;
        int x0 = (int) Math.floor(m.minX) - 2, x1 = (int) Math.ceil(m.maxX) + 2;
        int y0 = (int) Math.floor(m.minY) - 2, y1 = (int) Math.ceil(m.maxY) + 2;
        for (int x = x0; x <= x1; x++) segment(c, x, y0, z, x, y1, z);
        for (int y = y0; y <= y1; y++) segment(c, x0, y, z, x1, y, z);
    }

    private void segment(Canvas c, double ax, double ay, double az0, double bx, double by, double bz) {
        double za = (ax - cx) * fx + (ay - cy) * fy + (az0 - cz) * fz;
        double zb = (bx - cx) * fx + (by - cy) * fy + (bz - cz) * fz;
        if (za < NEAR && zb < NEAR) return;
        if (za < NEAR || zb < NEAR) { // oříznout na blízké rovině
            double t = (NEAR - za) / (zb - za);
            double px = ax + t * (bx - ax), py = ay + t * (by - ay), pz = az0 + t * (bz - az0);
            if (za < NEAR) {
                ax = px;
                ay = py;
                az0 = pz;
            } else {
                bx = px;
                by = py;
                bz = pz;
            }
        }
        float[] a = project(ax, ay, az0), b = project(bx, by, bz);
        if (a != null && b != null) c.drawLine(a[0], a[1], b[0], b[1], line);
    }

    /** Názvy a plochy místností, na přání délky stěn (u stěn, jejichž vnitřek je vidět). */
    private void labels(Canvas c) {
        for (Model3D.Plan p : model.plans) {
            float[] q = project(p.lx, p.ly, p.z + 0.05);
            if (q == null) continue;
            boolean est = p.sol != null && !p.sol.complete();
            label(c, p.room.name, q[0], q[1] - 9 * u, 12, C_INK2);
            label(c, (est ? "~" : "") + Fmt.m2(p.area()), q[0], q[1] + 8 * u, 15, C_INK);
        }
        if (!dims) return;
        for (Model3D.Plan p : model.plans) {
            if (selected != null && model.plans.size() > 1 && !p.room.id.equals(selected)) continue;
            for (int i = 0; i < p.n; i++) {
                if (p.len[i] < 0.2 || !Model3D.facesCamera(p, i, cx, cy)) continue;
                int j = (i + 1) % p.n;
                double l = p.len[i], ux0 = (p.x[j] - p.x[i]) / l, uy0 = (p.y[j] - p.y[i]) / l;
                double inx = -p.sign * uy0, iny = p.sign * ux0;
                float[] q = project((p.x[i] + p.x[j]) / 2 + inx * 0.25, (p.y[i] + p.y[j]) / 2 + iny * 0.25,
                        p.z + 0.02);
                if (q == null) continue;
                boolean est = p.sol != null && p.sol.state != null && i < p.sol.state.length
                        && p.sol.state[i] == Solver.ESTIMATE;
                label(c, est ? "~" + Fmt.num(l, 1) : Fmt.num(l, 2), q[0], q[1] + 4 * u, 12,
                        est ? 0xFF8A94A2 : C_INK);
            }
        }
    }

    private void label(Canvas c, String s, float x, float y, float sizeDp, int color) {
        text.setTextSize(sizeDp * u);
        halo.setTextSize(sizeDp * u);
        c.drawText(s, x, y, halo);
        text.setColor(color);
        c.drawText(s, x, y, text);
    }

    /** Místnost pod prstem (podle podlahy z posledního kreslení), nebo null. */
    Model3D.Plan planAt(float x, float y) {
        for (int k = hitPolys.size() - 1; k >= 0; k--) {
            if (inside(hitPolys.get(k), x, y)) return hitPlans.get(k);
        }
        return null;
    }

    private static boolean inside(float[] p, float x, float y) {
        boolean in = false;
        int n = p.length / 2;
        for (int i = 0, j = n - 1; i < n; j = i++) {
            float xi = p[2 * i], yi = p[2 * i + 1], xj = p[2 * j], yj = p[2 * j + 1];
            if ((yi > y) != (yj > y) && x < (xj - xi) * (y - yi) / (yj - yi) + xi) in = !in;
        }
        return in;
    }
}
