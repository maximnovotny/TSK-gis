package cz.pudorys;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;

/**
 * Interaktivní půdorys místnosti.
 * <ul>
 *   <li>MEASURE: ťuknutím na stěnu se vybere, co se měří; roh, otvor, úhlopříčka mají své nabídky,</li>
 *   <li>EDIT: posouvání rohů náčrtu (přichytávání k sousedům a k mřížce), „+“ uprostřed stěny přidá roh,</li>
 *   <li>DRAW: kreslení nového tvaru ťukáním (směry po 45°, délky po 5 cm).</li>
 * </ul>
 * Dvěma prsty se posouvá a přibližuje, dvojklepnutí vrátí celý pohled.
 */
public final class PlanView extends View {
    static final int MEASURE = 0, EDIT = 1, DRAW = 2;

    interface Listener {
        void onWall(int i, boolean longPress);

        void onCorner(int i, boolean longPress);

        void onOpening(int i);

        void onDiag(int i);

        /** Náčrt se změnil (posun rohu, nový roh). */
        void onSketch();
    }

    final PlanPainter painter;
    Room room;
    Solver.Solution sol;
    int mode = MEASURE;
    Listener listener;

    private final Matrix fit = new Matrix(), user = new Matrix(), full = new Matrix(), inv = new Matrix();
    private final Paint grid = new Paint(), gridStrong = new Paint(), handle = new Paint(Paint.ANTI_ALIAS_FLAG),
            preview = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final ScaleGestureDetector scale;
    private final GestureDetector gestures;
    private final float u;
    private boolean userMoved;
    /** Výška překryvu dole (rada) – půdorys se vejde nad něj. */
    int bottomInset;
    /** Při kreslení a tažení rohu se pohled nepřizpůsobuje (jinak by „ujížděl“ pod prstem). */
    private boolean frozen;
    private int dragCorner = -1;
    private float lastFx, lastFy;
    private boolean multi;
    /** Kreslení: náhled dalšího rohu pod prstem (metry), NaN = žádný. */
    private double pvx = Double.NaN, pvy = Double.NaN;

    public PlanView(Context c) {
        super(c);
        u = getResources().getDisplayMetrics().density;
        painter = new PlanPainter(c, u);
        grid.setColor(c.getColor(R.color.grid));
        grid.setStrokeWidth(1);
        gridStrong.setColor(0xFFDDE2E9);
        gridStrong.setStrokeWidth(1.5f);
        handle.setColor(c.getColor(R.color.accent));
        preview.setColor(c.getColor(R.color.accent));
        preview.setStrokeWidth(3 * u);
        preview.setStyle(Paint.Style.STROKE);
        scale = new ScaleGestureDetector(c, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override
            public boolean onScale(ScaleGestureDetector d) {
                user.postScale(d.getScaleFactor(), d.getScaleFactor(), d.getFocusX(), d.getFocusY());
                userMoved = true;
                invalidate();
                return true;
            }
        });
        gestures = new GestureDetector(c, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onDown(MotionEvent e) {
                return true;
            }

            @Override
            public boolean onSingleTapUp(MotionEvent e) {
                if (mode == MEASURE) tap(e.getX(), e.getY(), false);
                else if (mode == EDIT) editTap(e.getX(), e.getY());
                return true;
            }

            @Override
            public void onLongPress(MotionEvent e) {
                if (mode == MEASURE && !multi) tap(e.getX(), e.getY(), true);
                else if (mode == EDIT && !multi) {
                    int c = cornerAt(e.getX(), e.getY());
                    if (c >= 0 && listener != null) {
                        dragCorner = -1;
                        listener.onCorner(c, true);
                    }
                }
            }

            @Override
            public boolean onDoubleTap(MotionEvent e) {
                if (mode == DRAW) return false;
                resetView();
                return true;
            }
        });
        gestures.setIsLongpressEnabled(true);
        setContentDescription("Půdorys místnosti");
    }

    void set(Room r, Solver.Solution s) {
        room = r;
        sol = s;
        invalidate();
    }

    void setMode(int m) {
        mode = m;
        painter.sketch = m != MEASURE;
        pvx = pvy = Double.NaN;
        frozen = false;
        if (m == DRAW) {
            user.reset();
            userMoved = false;
        }
        invalidate();
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        frozen = false;
    }

    void resetView() {
        user.reset();
        userMoved = false;
        frozen = false;
        invalidate();
    }

    // ------------------------------------------------------------------ zobrazení

    private void computeFit() {
        fit.reset();
        float w = getWidth(), h = getHeight();
        if (w <= 0 || h <= 0) return;
        double minX, maxX, minY, maxY;
        if (mode == DRAW && (room == null || room.size() < 2)) {
            minX = -1; maxX = 7; minY = -1; maxY = 7;
        } else if (room == null || room.size() == 0) {
            minX = 0; maxX = 4; minY = 0; maxY = 3;
        } else {
            double[][] p = painter.points(room, sol);
            minX = maxX = p[0][0];
            minY = maxY = p[1][0];
            for (int i = 0; i < p[0].length; i++) {
                minX = Math.min(minX, p[0][i]);
                maxX = Math.max(maxX, p[0][i]);
                minY = Math.min(minY, p[1][i]);
                maxY = Math.max(maxY, p[1][i]);
            }
            if (mode == DRAW) {
                double cx = (minX + maxX) / 2, cy = (minY + maxY) / 2;
                double half = Math.max(4, Math.max(maxX - minX, maxY - minY) / 2 + 2);
                minX = cx - half;
                maxX = cx + half;
                minY = cy - half;
                maxY = cy + half;
            }
        }
        double bw = Math.max(0.5, maxX - minX), bh = Math.max(0.5, maxY - minY);
        float margin = 46 * u;
        float hh = mode == MEASURE ? Math.max(h * 0.5f, h - bottomInset) : h;
        float k = (float) Math.min((w - 2 * margin) / bw, (hh - 2 * margin) / bh);
        k = Math.max(k, 8);
        fit.setTranslate((float) -(minX + maxX) / 2, (float) -(minY + maxY) / 2);
        fit.postScale(k, -k);
        fit.postTranslate(w / 2, hh / 2);
    }

    Matrix matrix() {
        if (!(frozen && (mode == DRAW || dragCorner >= 0))) {
            computeFit();
            frozen = getWidth() > 0;
        }
        full.set(fit);
        full.postConcat(user);
        full.invert(inv);
        return full;
    }

    @Override
    protected void onDraw(Canvas cv) {
        cv.drawColor(getContext().getColor(R.color.bg));
        Matrix m = matrix();
        drawGrid(cv, m);
        if (room == null) return;
        int flags = PlanPainter.ALL;
        if (mode != MEASURE) flags = PlanPainter.LABELS | PlanPainter.LETTERS | PlanPainter.OPENINGS;
        if (mode == DRAW && room.size() < 3) flags = PlanPainter.LABELS;
        if (mode == DRAW) {
            drawOpen(cv, m);
        } else {
            painter.draw(cv, m, room, sol, flags);
        }
        if (mode == EDIT) drawHandles(cv, m);
    }

    private void drawGrid(Canvas cv, Matrix m) {
        float k = m.mapRadius(1);
        float[] tl = {0, 0, getWidth(), getHeight()};
        inv.mapPoints(tl);
        double x0 = Math.min(tl[0], tl[2]), x1 = Math.max(tl[0], tl[2]);
        double y0 = Math.min(tl[1], tl[3]), y1 = Math.max(tl[1], tl[3]);
        double step = k > 160 ? 0.1 : k > 40 ? 0.5 : 1;
        if (k < 12) step = 5;
        float[] p = new float[4];
        for (double x = Math.floor(x0 / step) * step; x <= x1; x += step) {
            p[0] = (float) x; p[1] = (float) y0; p[2] = (float) x; p[3] = (float) y1;
            m.mapPoints(p);
            boolean strong = Math.abs(x - Math.rint(x)) < 1e-6;
            cv.drawLine(p[0], p[1], p[2], p[3], strong ? gridStrong : grid);
        }
        for (double y = Math.floor(y0 / step) * step; y <= y1; y += step) {
            p[0] = (float) x0; p[1] = (float) y; p[2] = (float) x1; p[3] = (float) y;
            m.mapPoints(p);
            boolean strong = Math.abs(y - Math.rint(y)) < 1e-6;
            cv.drawLine(p[0], p[1], p[2], p[3], strong ? gridStrong : grid);
        }
    }

    /** Kreslený tvar: hotové stěny, náhled další a body. */
    private void drawOpen(Canvas cv, Matrix m) {
        int n = room.size();
        if (n >= 3) {
            painter.draw(cv, m, room, null, PlanPainter.LABELS | PlanPainter.LETTERS);
        } else if (n == 2) {
            Room open = room;
            painter.draw(cv, m, open, null, PlanPainter.LABELS);
        }
        float[] q = new float[2];
        if (n > 0 && !Double.isNaN(pvx)) {
            Room.Corner last = room.corner(n - 1);
            float[] a = {(float) last.x, (float) last.y, (float) pvx, (float) pvy};
            m.mapPoints(a);
            cv.drawLine(a[0], a[1], a[2], a[3], preview);
            double L = Math.hypot(pvx - last.x, pvy - last.y);
            double ang = Math.toDegrees(Math.atan2(a[3] - a[1], a[2] - a[0]));
            painter.label(cv, Fmt.m(L), (a[0] + a[2]) / 2, (a[1] + a[3]) / 2 - 16 * u, ang, 15,
                    painter.paper, painter.accent);
        }
        for (int i = 0; i < n; i++) {
            q[0] = (float) room.corner(i).x;
            q[1] = (float) room.corner(i).y;
            m.mapPoints(q);
            handle.setColor(i == 0 && n >= 3 ? painter.green : painter.accent);
            cv.drawCircle(q[0], q[1], (i == 0 && n >= 3 ? 11 : 7) * u, handle);
        }
        if (!Double.isNaN(pvx)) {
            q[0] = (float) pvx;
            q[1] = (float) pvy;
            m.mapPoints(q);
            handle.setColor(painter.accent);
            cv.drawCircle(q[0], q[1], 9 * u, handle);
        }
    }

    private void drawHandles(Canvas cv, Matrix m) {
        int n = room.size();
        float[] q = new float[2];
        Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
        ring.setStyle(Paint.Style.STROKE);
        ring.setStrokeWidth(2.5f * u);
        ring.setColor(painter.accent);
        Paint white = new Paint(Paint.ANTI_ALIAS_FLAG);
        white.setColor(painter.paper);
        for (int i = 0; i < n; i++) {
            Room.Corner c = room.corner(i), d = room.corner(i + 1);
            // „+“ uprostřed stěny.
            q[0] = (float) ((c.x + d.x) / 2);
            q[1] = (float) ((c.y + d.y) / 2);
            m.mapPoints(q);
            cv.drawCircle(q[0], q[1], 11 * u, white);
            cv.drawCircle(q[0], q[1], 11 * u, ring);
            Paint plus = new Paint(ring);
            plus.setStrokeWidth(2.2f * u);
            cv.drawLine(q[0] - 5 * u, q[1], q[0] + 5 * u, q[1], plus);
            cv.drawLine(q[0], q[1] - 5 * u, q[0], q[1] + 5 * u, plus);
        }
        for (int i = 0; i < n; i++) {
            q[0] = (float) room.corner(i).x;
            q[1] = (float) room.corner(i).y;
            m.mapPoints(q);
            handle.setColor(i == dragCorner ? painter.ink : painter.accent);
            cv.drawCircle(q[0], q[1], (i == dragCorner ? 14 : 11) * u, handle);
        }
    }

    // ------------------------------------------------------------------ dotyky

    @SuppressLint("ClickableViewAccessibility")
    @Override
    public boolean onTouchEvent(MotionEvent e) {
        scale.onTouchEvent(e);
        int act = e.getActionMasked();
        if (act == MotionEvent.ACTION_POINTER_DOWN) {
            multi = true;
            dragCorner = -1;
            pvx = pvy = Double.NaN;
            lastFx = focusX(e);
            lastFy = focusY(e);
        } else if (act == MotionEvent.ACTION_MOVE && e.getPointerCount() >= 2) {
            float fx = focusX(e), fy = focusY(e);
            user.postTranslate(fx - lastFx, fy - lastFy);
            lastFx = fx;
            lastFy = fy;
            userMoved = true;
            invalidate();
        } else if (act == MotionEvent.ACTION_POINTER_UP) {
            // Po zvednutí jednoho prstu pokračovat od zbývajícího bez skoku.
            int keep = e.getActionIndex() == 0 ? 1 : 0;
            lastFx = e.getX(keep);
            lastFy = e.getY(keep);
        }
        if (mode == EDIT && !multi) editTouch(e);
        if (mode == DRAW && !multi) drawTouch(e);
        if (!multi || act == MotionEvent.ACTION_UP) gestures.onTouchEvent(e);
        if (act == MotionEvent.ACTION_UP || act == MotionEvent.ACTION_CANCEL) multi = false;
        return true;
    }

    private static float focusX(MotionEvent e) {
        float s = 0;
        for (int i = 0; i < e.getPointerCount(); i++) s += e.getX(i);
        return s / e.getPointerCount();
    }

    private static float focusY(MotionEvent e) {
        float s = 0;
        for (int i = 0; i < e.getPointerCount(); i++) s += e.getY(i);
        return s / e.getPointerCount();
    }

    private float[] screen(double x, double y) {
        float[] q = {(float) x, (float) y};
        full.mapPoints(q);
        return q;
    }

    private double[] meters(float sx, float sy) {
        float[] q = {sx, sy};
        inv.mapPoints(q);
        return new double[]{q[0], q[1]};
    }

    int cornerAt(float sx, float sy) {
        if (room == null) return -1;
        double[][] p = painter.points(room, sol);
        int best = -1;
        double bd = 26 * u;
        for (int i = 0; i < room.size(); i++) {
            float[] q = screen(p[0][i], p[1][i]);
            double d = Math.hypot(q[0] - sx, q[1] - sy);
            if (d < bd) {
                bd = d;
                best = i;
            }
        }
        return best;
    }

    private void tap(float sx, float sy, boolean longPress) {
        if (room == null || listener == null || room.size() < 3) return;
        double[][] p = painter.points(room, sol);
        int n = room.size();
        int c = cornerAt(sx, sy);
        if (c >= 0) {
            listener.onCorner(c, longPress);
            return;
        }
        // Otvory.
        for (int o = 0; o < room.openings.size(); o++) {
            Room.Opening op = room.openings.get(o);
            if (op.wall >= n) continue;
            int i = op.wall, j = (i + 1) % n;
            double L = Math.hypot(p[0][j] - p[0][i], p[1][j] - p[1][i]);
            if (L < 1e-6) continue;
            double w = Math.min(op.width, L);
            double st = Double.isNaN(op.offset) ? (L - w) / 2 : Math.max(0, Math.min(L - w, op.offset));
            double t = (st + w / 2) / L;
            float[] q = screen(p[0][i] + (p[0][j] - p[0][i]) * t, p[1][i] + (p[1][j] - p[1][i]) * t);
            if (Math.hypot(q[0] - sx, q[1] - sy) < Math.max(20 * u, w * full.mapRadius(1) / 2)
                    && !longPress) {
                listener.onOpening(o);
                return;
            }
        }
        int wall = -1;
        double bd = 30 * u;
        for (int i = 0; i < n; i++) {
            int j = (i + 1) % n;
            float[] a = screen(p[0][i], p[1][i]), b = screen(p[0][j], p[1][j]);
            double d = segDist(sx, sy, a[0], a[1], b[0], b[1]);
            if (d < bd) {
                bd = d;
                wall = i;
            }
        }
        if (wall >= 0) {
            listener.onWall(wall, longPress);
            return;
        }
        for (int d = 0; d < room.diags.size(); d++) {
            Room.Diag dg = room.diags.get(d);
            if (dg.a >= n || dg.b >= n) continue;
            float[] a = screen(p[0][dg.a], p[1][dg.a]), b = screen(p[0][dg.b], p[1][dg.b]);
            if (segDist(sx, sy, a[0], a[1], b[0], b[1]) < 18 * u) {
                listener.onDiag(d);
                return;
            }
        }
    }

    static double segDist(double px, double py, double ax, double ay, double bx, double by) {
        double dx = bx - ax, dy = by - ay, l2 = dx * dx + dy * dy;
        double t = l2 <= 0 ? 0 : Math.max(0, Math.min(1, ((px - ax) * dx + (py - ay) * dy) / l2));
        return Math.hypot(px - (ax + t * dx), py - (ay + t * dy));
    }

    // --- úprava tvaru

    private void editTap(float sx, float sy) {
        if (room == null) return;
        int n = room.size();
        for (int i = 0; i < n; i++) {
            Room.Corner c = room.corner(i), d = room.corner(i + 1);
            float[] q = screen((c.x + d.x) / 2, (c.y + d.y) / 2);
            if (Math.hypot(q[0] - sx, q[1] - sy) < 20 * u) {
                room.split(i);
                if (listener != null) listener.onSketch();
                invalidate();
                return;
            }
        }
    }

    private void editTouch(MotionEvent e) {
        if (room == null) return;
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                dragCorner = cornerAt(e.getX(), e.getY());
                break;
            case MotionEvent.ACTION_MOVE:
                if (dragCorner >= 0) {
                    double[] mm = meters(e.getX(), e.getY());
                    snapCorner(dragCorner, mm[0], mm[1]);
                    invalidate();
                }
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (dragCorner >= 0) {
                    dragCorner = -1;
                    if (listener != null) listener.onSketch();
                    invalidate();
                }
                break;
            default:
                break;
        }
    }

    /** Přichytí roh k ose souseda (pravé úhly) a jinak k 5cm mřížce. */
    private void snapCorner(int i, double x, double y) {
        double tol = 14 * u / full.mapRadius(1);
        Room.Corner c = room.corner(i), a = room.corner(i - 1), b = room.corner(i + 1);
        double sx = Math.round(x / 0.05) * 0.05, sy = Math.round(y / 0.05) * 0.05;
        if (Math.abs(x - a.x) < tol) sx = a.x;
        else if (Math.abs(x - b.x) < tol) sx = b.x;
        if (Math.abs(y - a.y) < tol) sy = a.y;
        else if (Math.abs(y - b.y) < tol) sy = b.y;
        c.x = sx;
        c.y = sy;
    }

    // --- kreslení

    private void drawTouch(MotionEvent e) {
        if (room == null) return;
        int act = e.getActionMasked();
        if (act == MotionEvent.ACTION_DOWN || act == MotionEvent.ACTION_MOVE) {
            double[] mm = meters(e.getX(), e.getY());
            double[] s = snapDraw(mm[0], mm[1]);
            pvx = s[0];
            pvy = s[1];
            invalidate();
        } else if (act == MotionEvent.ACTION_UP) {
            if (!Double.isNaN(pvx)) {
                int n = room.size();
                // Ťuk na první roh uzavře tvar.
                if (n >= 3) {
                    float[] f = screen(room.corner(0).x, room.corner(0).y);
                    float[] p = screen(pvx, pvy);
                    if (Math.hypot(f[0] - p[0], f[1] - p[1]) < 24 * u) {
                        pvx = pvy = Double.NaN;
                        closed = true;
                        if (listener != null) listener.onSketch();
                        invalidate();
                        return;
                    }
                }
                Room.Corner last = n > 0 ? room.corner(n - 1) : null;
                if (last == null || Math.hypot(pvx - last.x, pvy - last.y) > 0.04) {
                    room.add(pvx, pvy);
                    if (listener != null) listener.onSketch();
                }
            }
            pvx = pvy = Double.NaN;
            invalidate();
        } else if (act == MotionEvent.ACTION_CANCEL) {
            pvx = pvy = Double.NaN;
            invalidate();
        }
    }

    /** Uživatel uzavřel kreslený tvar ťuknutím na první roh. */
    boolean closed;

    /** Další roh kresby: směr po 45° od předchozí stěny (nebo os), délka po 5 cm; jinak volně. */
    double[] snapDraw(double x, double y) {
        int n = room.size();
        if (n == 0) return new double[]{Math.round(x / 0.1) * 0.1, Math.round(y / 0.1) * 0.1};
        Room.Corner last = room.corner(n - 1);
        double dx = x - last.x, dy = y - last.y, L = Math.hypot(dx, dy);
        if (L < 1e-6) return new double[]{last.x, last.y};
        double ref = 0;
        if (n >= 2) {
            Room.Corner pr = room.corner(n - 2);
            ref = Math.atan2(last.y - pr.y, last.x - pr.x);
        }
        double a = Math.atan2(dy, dx);
        double rel = a - ref;
        double step = Math.PI / 4;
        double snapped = Math.round(rel / step) * step;
        double tolAng = Math.toRadians(9);
        if (Math.abs(rel - snapped) < tolAng) a = ref + snapped;
        L = Math.max(0.05, Math.round(L / 0.05) * 0.05);
        double nx = last.x + Math.cos(a) * L, ny = last.y + Math.sin(a) * L;
        // Zarovnat s prvním rohem (aby šel tvar čistě uzavřít).
        if (n >= 2) {
            Room.Corner f = room.corner(0);
            double tol = 12 * u / full.mapRadius(1);
            if (Math.abs(nx - f.x) < tol) nx = f.x;
            if (Math.abs(ny - f.y) < tol) ny = f.y;
        }
        return new double[]{nx, ny};
    }

    /** Pro náhledy a testy: rámeček místnosti na obrazovce. */
    RectF bounds() {
        RectF r = new RectF();
        if (room == null || room.size() == 0) return r;
        double[][] p = painter.points(room, sol);
        Matrix m = matrix();
        float[] q = new float[2];
        for (int i = 0; i < room.size(); i++) {
            q[0] = (float) p[0][i];
            q[1] = (float) p[1][i];
            m.mapPoints(q);
            if (i == 0) r.set(q[0], q[1], q[0], q[1]);
            else r.union(q[0], q[1]);
        }
        return r;
    }
}
