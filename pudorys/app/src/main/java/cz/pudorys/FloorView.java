package cz.pudorys;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.View;

import java.util.Map;

/**
 * Půdorys podlaží: náhled v seznamu, přehled projektu (ťuknutím se otevře místnost)
 * a uspořádání místností tažením s přichycením ke stěnám sousedů.
 */
public final class FloorView extends View {
    interface Listener {
        void onRoom(Room r);

        /** Uspořádání: místnost přesunuta (uložit). */
        void onMoved(Room r);
    }

    Project.Floor floor;
    Map<String, Solver.Solution> sols;
    Listener listener;
    boolean arrange, thumb;
    String selected;
    final PlanPainter painter;
    private Matrix m = new Matrix();
    private final Matrix inv = new Matrix();
    private double[] frame;
    private Room drag;
    private double lastX, lastY, moved;
    private final Paint gridP = new Paint(), empty = new Paint(Paint.ANTI_ALIAS_FLAG);

    public FloorView(Context c) {
        this(c, 1f);
    }

    public FloorView(Context c, float unitScale) {
        super(c);
        painter = new PlanPainter(c, getResources().getDisplayMetrics().density * unitScale);
        gridP.setColor(0xFFDDE2E9);
        gridP.setStrokeWidth(1);
    }

    void set(Project.Floor f) {
        floor = f;
        sols = f == null ? null : Floors.solve(f);
        frame = null;
        invalidate();
    }

    /** Po změně tvaru jen přepočítat (rámeček se při tažení nemění, aby obraz neujížděl). */
    void resolve() {
        if (floor != null) sols = Floors.solve(floor);
        invalidate();
    }

    void refit() {
        frame = null;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas cv) {
        if (floor == null || sols == null) return;
        if (!thumb) cv.drawColor(getContext().getColor(R.color.bg));
        if (frame == null || drag == null) {
            frame = Floors.bounds(floor.rooms, sols);
            float margin = thumb ? 4 * painter.u : 30 * painter.u;
            m = Floors.fit(frame, new RectF(0, 0, getWidth(), getHeight()), margin);
            m.invert(inv);
        }
        if (arrange) drawGrid(cv);
        int flags = thumb ? 0 : arrange ? PlanPainter.NAME | PlanPainter.AREA | PlanPainter.OPENINGS
                : PlanPainter.NAME | PlanPainter.AREA | PlanPainter.OPENINGS;
        Floors.draw(cv, painter, m, floor, sols, flags, selected,
                getContext().getColor(thumb ? R.color.accent_soft : R.color.room),
                getContext().getColor(R.color.room_sel));
        if (floor.rooms.isEmpty() && !thumb) {
            empty.setTextAlign(Paint.Align.CENTER);
            empty.setTextSize(15 * painter.u);
            empty.setColor(painter.ink3);
            cv.drawText("Zatím žádná místnost", getWidth() / 2f, getHeight() / 2f, empty);
        }
    }

    private void drawGrid(Canvas cv) {
        float[] q = {0, 0, getWidth(), getHeight()};
        inv.mapPoints(q);
        double x0 = Math.min(q[0], q[2]), x1 = Math.max(q[0], q[2]), y0 = Math.min(q[1], q[3]), y1 = Math.max(q[1], q[3]);
        float[] p = new float[4];
        for (double x = Math.floor(x0); x <= x1; x += 1) {
            p[0] = (float) x; p[1] = (float) y0; p[2] = (float) x; p[3] = (float) y1;
            m.mapPoints(p);
            cv.drawLine(p[0], p[1], p[2], p[3], gridP);
        }
        for (double y = Math.floor(y0); y <= y1; y += 1) {
            p[0] = (float) x0; p[1] = (float) y; p[2] = (float) x1; p[3] = (float) y;
            m.mapPoints(p);
            cv.drawLine(p[0], p[1], p[2], p[3], gridP);
        }
    }

    private double[] meters(float x, float y) {
        float[] q = {x, y};
        inv.mapPoints(q);
        return new double[]{q[0], q[1]};
    }

    @SuppressLint("ClickableViewAccessibility")
    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (floor == null || sols == null || thumb) return false;
        double[] p = meters(e.getX(), e.getY());
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN: {
                Room r = Floors.at(floor, sols, p[0], p[1]);
                moved = 0;
                lastX = p[0];
                lastY = p[1];
                if (arrange && r != null) {
                    drag = r;
                    selected = r.id;
                    getParent().requestDisallowInterceptTouchEvent(true);
                    invalidate();
                }
                return true;
            }
            case MotionEvent.ACTION_MOVE:
                if (drag != null) {
                    drag.px += p[0] - lastX;
                    drag.py += p[1] - lastY;
                    moved += Math.hypot(p[0] - lastX, p[1] - lastY);
                    lastX = p[0];
                    lastY = p[1];
                    invalidate();
                }
                return true;
            case MotionEvent.ACTION_UP: {
                if (drag != null) {
                    double tol = 24 * painter.u / m.mapRadius(1);
                    double[] s = Floors.snap(floor, sols, drag, Math.max(0.12, tol));
                    drag.px += s[0];
                    drag.py += s[1];
                    Room r = drag;
                    drag = null;
                    frame = null;
                    if (listener != null) listener.onMoved(r);
                    invalidate();
                } else if (!arrange) {
                    Room r = Floors.at(floor, sols, p[0], p[1]);
                    if (r != null && listener != null) {
                        playSoundEffect(android.view.SoundEffectConstants.CLICK);
                        listener.onRoom(r);
                    }
                }
                return true;
            }
            case MotionEvent.ACTION_CANCEL:
                drag = null;
                frame = null;
                invalidate();
                return true;
            default:
                return true;
        }
    }
}
