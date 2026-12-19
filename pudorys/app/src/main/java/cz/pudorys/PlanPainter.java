package cz.pudorys;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;

/**
 * Kreslení půdorysu místnosti (obrazovka, náhledy i PDF): stěny, kóty barevně podle původu,
 * otvory, úhly, úhlopříčky a plocha. Souřadnice místnosti jsou v metrech s osou y nahoru,
 * na plátno je převádí matice.
 */
final class PlanPainter {
    static final int LABELS = 1, LETTERS = 2, ANGLES = 4, OPENINGS = 8, DIAGS = 16, AREA = 32, NAME = 64;
    static final int ALL = LABELS | LETTERS | ANGLES | OPENINGS | DIAGS | AREA | NAME;

    /** Co je právě vybrané k měření. */
    int targetWall = -1, targetDiag = -1, targetOpening = -1;
    boolean targetHeight;
    /** Barva výplně místnosti (např. vybraná v podlaží). */
    int fillColor;
    /** Kreslit náčrt místo vyrovnaného tvaru (úprava tvaru). */
    boolean sketch;

    final float u; // pixelů na „dp“
    final int ink, ink2, ink3, accent, blue, violet, green, red, amber, paper;
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint wall = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint thin = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dash = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Typeface cond = Typeface.create("sans-serif-condensed", Typeface.BOLD);
    private final Typeface condN = Typeface.create("sans-serif-condensed", Typeface.NORMAL);

    PlanPainter(Context c, float unit) {
        u = unit;
        ink = c.getColor(R.color.ink);
        ink2 = c.getColor(R.color.ink2);
        ink3 = c.getColor(R.color.ink3);
        accent = c.getColor(R.color.accent);
        blue = c.getColor(R.color.blue);
        violet = c.getColor(R.color.violet);
        green = c.getColor(R.color.green);
        red = c.getColor(R.color.red);
        amber = c.getColor(R.color.amber);
        paper = c.getColor(R.color.paper);
        fillColor = c.getColor(R.color.room);
        fill.setStyle(Paint.Style.FILL);
        wall.setStyle(Paint.Style.STROKE);
        wall.setStrokeJoin(Paint.Join.MITER);
        wall.setStrokeCap(Paint.Cap.SQUARE);
        thin.setStyle(Paint.Style.STROKE);
        thin.setStrokeWidth(1.2f * u);
        dash.setStyle(Paint.Style.STROKE);
        dash.setStrokeWidth(1.2f * u);
        dash.setPathEffect(new DashPathEffect(new float[]{5 * u, 4 * u}, 0));
        text.setTextAlign(Paint.Align.CENTER);
        text.setTypeface(cond);
        pill.setStyle(Paint.Style.FILL);
    }

    float wallWidth() {
        return 4.5f * u;
    }

    /** Body místnosti v metrech (vyrovnané, nebo náčrt). */
    double[][] points(Room r, Solver.Solution s) {
        int n = r.size();
        double[] x = new double[n], y = new double[n];
        for (int i = 0; i < n; i++) {
            if (sketch || s == null || s.x == null || s.n != n) {
                x[i] = r.corner(i).x;
                y[i] = r.corner(i).y;
            } else {
                x[i] = s.x[i];
                y[i] = s.y[i];
            }
        }
        return new double[][]{x, y};
    }

    /** Celá místnost. m: metry místnosti → pixely plátna. */
    void draw(Canvas cv, Matrix m, Room r, Solver.Solution s, int flags) {
        int n = r.size();
        if (n < 2) return;
        double[][] p = points(r, s);
        double[] x = p[0], y = p[1];
        float[] sp = new float[2 * n];
        for (int i = 0; i < n; i++) {
            sp[2 * i] = (float) x[i];
            sp[2 * i + 1] = (float) y[i];
        }
        m.mapPoints(sp);
        float k = m.mapRadius(1f); // pixelů na metr
        boolean closed = n >= 3;

        Path poly = new Path();
        poly.moveTo(sp[0], sp[1]);
        for (int i = 1; i < n; i++) poly.lineTo(sp[2 * i], sp[2 * i + 1]);
        if (closed) poly.close();
        if (closed) {
            fill.setColor(fillColor);
            cv.drawPath(poly, fill);
        }

        // Stěny: obrys v barvě inkoustu, odhadnuté přerušovaně, měřená cílová oranžově.
        float ww = wallWidth();
        wall.setStrokeWidth(ww);
        wall.setColor(ink);
        wall.setPathEffect(null);
        cv.drawPath(poly, wall);
        boolean[] est = new boolean[n];
        if (!sketch && s != null && s.state != null && s.n == n) {
            for (int i = 0; i < n; i++) est[i] = s.state[i] == Solver.ESTIMATE;
        }
        for (int i = 0; i < (closed ? n : n - 1); i++) {
            int j = (i + 1) % n;
            if (est[i] && i != targetWall) {
                wall.setColor(fillColor);
                wall.setStrokeCap(Paint.Cap.BUTT);
                cv.drawLine(sp[2 * i], sp[2 * i + 1], sp[2 * j], sp[2 * j + 1], wall);
                wall.setColor(ink3);
                wall.setStrokeWidth(ww * 0.6f);
                wall.setPathEffect(new DashPathEffect(new float[]{7 * u, 5 * u}, 0));
                cv.drawLine(sp[2 * i], sp[2 * i + 1], sp[2 * j], sp[2 * j + 1], wall);
                wall.setPathEffect(null);
                wall.setStrokeWidth(ww);
                wall.setStrokeCap(Paint.Cap.SQUARE);
            }
        }
        if (targetWall >= 0 && targetWall < n) {
            int i = targetWall, j = (i + 1) % n;
            wall.setColor(accent);
            wall.setStrokeWidth(ww * 1.5f);
            wall.setStrokeCap(Paint.Cap.ROUND);
            cv.drawLine(sp[2 * i], sp[2 * i + 1], sp[2 * j], sp[2 * j + 1], wall);
            wall.setStrokeWidth(ww);
            wall.setStrokeCap(Paint.Cap.SQUARE);
        }

        if ((flags & OPENINGS) != 0) {
            for (int o = 0; o < r.openings.size(); o++) opening(cv, m, r, x, y, r.openings.get(o), o == targetOpening);
        }

        if ((flags & DIAGS) != 0) {
            for (int d = 0; d < r.diags.size(); d++) {
                Room.Diag dg = r.diags.get(d);
                if (dg.a >= n || dg.b >= n) continue;
                boolean t = d == targetDiag;
                dash.setColor(t ? accent : blue);
                dash.setStrokeWidth((t ? 2.4f : 1.2f) * u);
                cv.drawLine(sp[2 * dg.a], sp[2 * dg.a + 1], sp[2 * dg.b], sp[2 * dg.b + 1], dash);
                float mx = (sp[2 * dg.a] + sp[2 * dg.b]) / 2, my = (sp[2 * dg.a + 1] + sp[2 * dg.b + 1]) / 2;
                double ang = Math.toDegrees(Math.atan2(sp[2 * dg.b + 1] - sp[2 * dg.a + 1], sp[2 * dg.b] - sp[2 * dg.a]));
                label(cv, Fmt.num(dg.len, 2), mx, my, ang, 11, t ? paper : blue, t ? accent : 0xF0FFFFFF);
            }
        }

        if ((flags & LABELS) != 0) {
            for (int i = 0; i < (closed ? n : n - 1); i++) dimension(cv, m, r, s, x, y, sp, i, k);
        }

        if ((flags & (LETTERS | ANGLES)) != 0 && closed) {
            for (int i = 0; i < n; i++) corner(cv, m, r, s, x, y, i, flags, k);
        }

        if ((flags & (AREA | NAME)) != 0 && closed) {
            double[] c = labelPoint(x, y);
            float[] cp = {(float) c[0], (float) c[1]};
            m.mapPoints(cp);
            boolean complete = s != null && s.n == n && s.complete();
            double area = s != null && s.n == n && !sketch ? s.area : Math.abs(signedArea(x, y));
            text.setTextAlign(Paint.Align.CENTER);
            if ((flags & NAME) != 0) {
                text.setTypeface(cond);
                text.setTextSize(13 * u);
                text.setColor(ink2);
                cv.drawText(r.name, cp[0], cp[1] - 3 * u, text);
            }
            if ((flags & AREA) != 0) {
                text.setTypeface(cond);
                text.setTextSize(((flags & NAME) != 0 ? 19 : 15) * u);
                text.setColor(complete ? ink : ink3);
                String a = complete ? Fmt.m2(area) : "~" + Fmt.num(area, 1) + " m²";
                cv.drawText(a, cp[0], cp[1] + ((flags & NAME) != 0 ? 17 : 5) * u, text);
            }
        }
    }

    /** Kóta stěny vně místnosti, natočená podél stěny. */
    private void dimension(Canvas cv, Matrix m, Room r, Solver.Solution s, double[] x, double[] y, float[] sp,
                           int i, float k) {
        int n = x.length, j = (i + 1) % n;
        double dx = x[j] - x[i], dy = y[j] - y[i], L = Math.hypot(dx, dy);
        if (L < 1e-6) return;
        // Ven z místnosti (rohy proti směru hodin: vnitřek vlevo, venek vpravo).
        double ox = dy / L, oy = -dx / L;
        float[] mid = {(float) ((x[i] + x[j]) / 2), (float) ((y[i] + y[j]) / 2),
                (float) ((x[i] + x[j]) / 2 + ox), (float) ((y[i] + y[j]) / 2 + oy)};
        m.mapPoints(mid);
        float nx = mid[2] - mid[0], ny = mid[3] - mid[1];
        float nl = (float) Math.hypot(nx, ny);
        if (nl <= 0) return;
        nx /= nl;
        ny /= nl;
        float off = wallWidth() / 2 + 12 * u;
        float lx = mid[0] + nx * off, ly = mid[1] + ny * off;
        double ang = Math.toDegrees(Math.atan2(sp[2 * j + 1] - sp[2 * i + 1], sp[2 * j] - sp[2 * i]));

        Room.Corner c = r.corner(i);
        int state = s != null && s.state != null && s.n == n && !sketch ? s.state[i] : -1;
        double len = state >= 0 ? s.len[i] : L;
        String t;
        int color, bg = 0;
        if (sketch) {
            t = Fmt.num(L, 2);
            color = ink2;
        } else if (state == Solver.MEASURED) {
            t = Fmt.num(c.len, 2);
            color = ink;
        } else if (state == Solver.AR) {
            t = Fmt.num(c.len, 2) + " AR";
            color = violet;
        } else if (state == Solver.COMPUTED) {
            t = "≈" + Fmt.num(len, 2);
            color = blue;
        } else {
            t = "~" + Fmt.num(len, 1);
            color = ink3;
        }
        if (i == targetWall) {
            color = paper;
            bg = accent;
        }
        label(cv, t, lx, ly, ang, 13, color, bg);
    }

    /** Písmeno rohu uvnitř místnosti a úhel, když není pravý. */
    private void corner(Canvas cv, Matrix m, Room r, Solver.Solution s, double[] x, double[] y, int i, int flags,
                        float k) {
        int n = x.length;
        int a = (i - 1 + n) % n, b = (i + 1) % n;
        double e1x = x[i] - x[a], e1y = y[i] - y[a], l1 = Math.hypot(e1x, e1y);
        double e2x = x[b] - x[i], e2y = y[b] - y[i], l2 = Math.hypot(e2x, e2y);
        if (l1 < 1e-9 || l2 < 1e-9) return;
        // Normály dovnitř (vlevo od směru) obou stěn, jejich součet míří do vnitřku rohu.
        double bx = -e1y / l1 - e2y / l2, by = e1x / l1 + e2x / l2;
        double bl = Math.hypot(bx, by);
        if (bl < 1e-6) {
            bx = -e1y / l1;
            by = e1x / l1;
        } else {
            bx /= bl;
            by /= bl;
        }
        // Konvexní roh: osa míří dovnitř, ale písmeno se má vejít mezi stěny.
        float px = 15 * u / k;
        double cross = e1x * e2y - e1y * e2x;
        double f = cross >= 0 ? 1.45 : 1.0;
        float[] q = {(float) (x[i] + bx * px * f), (float) (y[i] + by * px * f),
                (float) (x[i] + bx * px * 3.2), (float) (y[i] + by * px * 3.2)};
        m.mapPoints(q);
        boolean onTarget = i == targetWall || i == (targetWall + 1) % n;
        if ((flags & LETTERS) != 0) {
            pill.setColor(onTarget ? accent : ink2);
            cv.drawCircle(q[0], q[1], 8.5f * u, pill);
            text.setTypeface(cond);
            text.setTextSize(11 * u);
            text.setColor(paper);
            text.setTextAlign(Paint.Align.CENTER);
            cv.drawText(Room.letter(i), q[0], q[1] + 3.9f * u, text);
        }
        if ((flags & ANGLES) != 0 && s != null && !sketch && s.n == n && s.angle != null) {
            double ang = s.angle[i];
            Room.Corner c = r.corner(i);
            boolean fixed = c.angKind == Room.ANG_FIXED;
            if (!Double.isNaN(ang) && (Math.abs(ang - 90) > 0.3 && Math.abs(ang - 270) > 0.3 || fixed)) {
                text.setTypeface(condN);
                text.setTextSize(11 * u);
                text.setColor(fixed ? ink : blue);
                cv.drawText(Fmt.deg(ang), q[2], q[3] + 4 * u, text);
            }
        }
    }

    private void opening(Canvas cv, Matrix m, Room r, double[] x, double[] y, Room.Opening o, boolean target) {
        int n = x.length;
        if (o.wall < 0 || o.wall >= n) return;
        int i = o.wall, j = (i + 1) % n;
        double dx = x[j] - x[i], dy = y[j] - y[i], L = Math.hypot(dx, dy);
        if (L < 1e-6) return;
        double ux = dx / L, uy = dy / L, inx = -uy, iny = ux; // podél stěny, dovnitř
        double w = Math.min(o.width, L);
        double st = Double.isNaN(o.offset) ? (L - w) / 2 : Math.max(0, Math.min(L - w, o.offset));
        double ax = x[i] + ux * st, ay = y[i] + uy * st, bx = ax + ux * w, by = ay + uy * w;
        float[] p = {(float) ax, (float) ay, (float) bx, (float) by};
        m.mapPoints(p);
        float ww = wallWidth();
        // Mezera ve zdi.
        wall.setColor(fillColor);
        wall.setStrokeWidth(ww + 2 * u);
        wall.setStrokeCap(Paint.Cap.BUTT);
        cv.drawLine(p[0], p[1], p[2], p[3], wall);
        wall.setStrokeCap(Paint.Cap.SQUARE);
        wall.setStrokeWidth(ww);
        // Normála ve stínítku.
        float sx = p[2] - p[0], sy = p[3] - p[1], sl = (float) Math.hypot(sx, sy);
        if (sl <= 0) return;
        float nx = -sy / sl, ny = sx / sl;
        float h = ww / 2 + u;
        int col = target ? accent : ink;
        thin.setColor(col);
        thin.setStrokeWidth(1.4f * u);
        cv.drawLine(p[0] - nx * h, p[1] - ny * h, p[0] + nx * h, p[1] + ny * h, thin);
        cv.drawLine(p[2] - nx * h, p[3] - ny * h, p[2] + nx * h, p[3] + ny * h, thin);
        if (o.type == Room.WINDOW) {
            thin.setColor(target ? accent : blue);
            float q = ww / 4;
            cv.drawLine(p[0] + nx * q, p[1] + ny * q, p[2] + nx * q, p[3] + ny * q, thin);
            cv.drawLine(p[0] - nx * q, p[1] - ny * q, p[2] - nx * q, p[3] - ny * q, thin);
        } else if (o.type == Room.DOOR) {
            // Křídlo dovnitř místnosti, otočné u začátku otvoru, a oblouk.
            Path arc = new Path();
            float[] q = new float[2];
            int steps = 16;
            for (int s = 0; s <= steps; s++) {
                double t = Math.PI / 2 * s / steps;
                double vx = ax + (inx * Math.cos(t) + ux * Math.sin(t)) * w;
                double vy = ay + (iny * Math.cos(t) + uy * Math.sin(t)) * w;
                q[0] = (float) vx;
                q[1] = (float) vy;
                m.mapPoints(q);
                if (s == 0) arc.moveTo(q[0], q[1]);
                else arc.lineTo(q[0], q[1]);
            }
            float[] leaf = {(float) (ax + inx * w), (float) (ay + iny * w)};
            m.mapPoints(leaf);
            thin.setColor(col);
            thin.setStrokeWidth(1.6f * u);
            cv.drawLine(p[0], p[1], leaf[0], leaf[1], thin);
            thin.setStrokeWidth(0.9f * u);
            cv.drawPath(arc, thin);
        }
        thin.setStrokeWidth(1.2f * u);
    }

    /** Popisek se světlým (nebo barevným) podkladem, natočený a vždy čitelný zleva doprava. */
    void label(Canvas cv, String t, float x, float y, double angleDeg, float sizeDp, int color, int bg) {
        double a = angleDeg;
        while (a > 90) a -= 180;
        while (a <= -90) a += 180;
        text.setTypeface(cond);
        text.setTextSize(sizeDp * u);
        text.setTextAlign(Paint.Align.CENTER);
        float w = text.measureText(t);
        Paint.FontMetrics fm = text.getFontMetrics();
        float base = -(fm.ascent + fm.descent) / 2;
        cv.save();
        cv.rotate((float) a, x, y);
        if (bg != 0) {
            pill.setColor(bg);
            float ph = sizeDp * u * 0.75f, pw = 5 * u;
            cv.drawRoundRect(new RectF(x - w / 2 - pw, y - ph, x + w / 2 + pw, y + ph), ph, ph, pill);
        }
        text.setColor(color);
        cv.drawText(t, x, y + base, text);
        cv.restore();
    }

    // ------------------------------------------------------------------ geometrie pro popisky

    static double signedArea(double[] x, double[] y) {
        double a = 0;
        int n = x.length;
        for (int i = 0; i < n; i++) {
            int j = (i + 1) % n;
            a += x[i] * y[j] - x[j] * y[i];
        }
        return a / 2;
    }

    static boolean inside(double[] x, double[] y, double px, double py) {
        boolean in = false;
        int n = x.length;
        for (int i = 0, j = n - 1; i < n; j = i++) {
            if ((y[i] > py) != (y[j] > py) && px < (x[j] - x[i]) * (py - y[i]) / (y[j] - y[i]) + x[i]) in = !in;
        }
        return in;
    }

    /** Místo pro název a plochu: těžiště, a když leží mimo (tvar L), střed nejširšího vnitřního úseku. */
    static double[] labelPoint(double[] x, double[] y) {
        int n = x.length;
        double a = signedArea(x, y), cx = 0, cy = 0;
        if (Math.abs(a) > 1e-9) {
            for (int i = 0; i < n; i++) {
                int j = (i + 1) % n;
                double f = x[i] * y[j] - x[j] * y[i];
                cx += (x[i] + x[j]) * f;
                cy += (y[i] + y[j]) * f;
            }
            cx /= 6 * a;
            cy /= 6 * a;
        } else {
            for (int i = 0; i < n; i++) {
                cx += x[i] / n;
                cy += y[i] / n;
            }
        }
        if (inside(x, y, cx, cy)) return new double[]{cx, cy};
        double minY = Double.MAX_VALUE, maxY = -Double.MAX_VALUE;
        for (double v : y) {
            minY = Math.min(minY, v);
            maxY = Math.max(maxY, v);
        }
        double best = -1, bx = cx, by = cy;
        for (int s = 1; s < 20; s++) {
            double yy = minY + (maxY - minY) * s / 20;
            java.util.List<Double> xs = new java.util.ArrayList<>();
            for (int i = 0; i < n; i++) {
                int j = (i + 1) % n;
                if ((y[i] > yy) != (y[j] > yy)) xs.add(x[i] + (yy - y[i]) * (x[j] - x[i]) / (y[j] - y[i]));
            }
            java.util.Collections.sort(xs);
            for (int q = 0; q + 1 < xs.size(); q += 2) {
                double w = xs.get(q + 1) - xs.get(q);
                // Upřednostnit úseky blízko těžiště ve svislém směru.
                double score = w - Math.abs(yy - cy) * 0.3;
                if (score > best) {
                    best = score;
                    bx = (xs.get(q) + xs.get(q + 1)) / 2;
                    by = yy;
                }
            }
        }
        return new double[]{bx, by};
    }
}
