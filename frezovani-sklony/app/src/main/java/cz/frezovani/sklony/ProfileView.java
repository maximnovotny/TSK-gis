package cz.frezovani.sklony;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

import java.util.ArrayList;
import java.util.List;

/** Profil sklonu podél staničení (osa x = staničení, osa y = sklon v %). */
public final class ProfileView extends View {
    interface OnPick {
        void onPick(Point p);
    }

    private final List<Point> pts = new ArrayList<>();
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dot = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint grid = new Paint();
    private final Paint zero = new Paint();
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private OnPick onPick;
    private Point selected;
    private float density;

    private double x0, x1, y0, y1;
    private float l, r, t, b;

    public ProfileView(Context c, AttributeSet a) {
        super(c, a);
        density = c.getResources().getDisplayMetrics().density;
        int series = c.getColor(R.color.series);
        line.setColor(series);
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeWidth(2 * density);
        line.setStrokeJoin(Paint.Join.ROUND);
        dot.setColor(series);
        ring.setColor(c.getColor(R.color.surface));
        grid.setColor(c.getColor(R.color.grid));
        grid.setStrokeWidth(density);
        zero.setColor(c.getColor(R.color.axis));
        zero.setStrokeWidth(1.5f * density);
        text.setColor(c.getColor(R.color.text2));
        text.setTextSize(android.util.TypedValue.applyDimension(android.util.TypedValue.COMPLEX_UNIT_SP, 11,
                getResources().getDisplayMetrics()));
    }

    void setOnPick(OnPick p) {
        onPick = p;
    }

    void setPoints(List<Point> points) {
        pts.clear();
        pts.addAll(Export.sortedByChainage(points));
        selected = null;
        invalidate();
    }

    void select(Point p) {
        selected = p;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight();
        l = 44 * density;
        r = w - 12 * density;
        t = 12 * density;
        b = h - 26 * density;
        if (pts.isEmpty()) {
            text.setTextAlign(Paint.Align.CENTER);
            c.drawText("Zatím žádné body", w / 2, h / 2, text);
            return;
        }
        x0 = pts.get(0).chainage;
        x1 = pts.get(pts.size() - 1).chainage;
        if (x1 - x0 < 1) {
            x0 -= 5;
            x1 += 5;
        }
        y0 = 0;
        y1 = 0;
        for (Point p : pts) {
            y0 = Math.min(y0, p.slope);
            y1 = Math.max(y1, p.slope);
        }
        y0 = Math.floor(y0 - 0.25);
        y1 = Math.ceil(y1 + 0.25);

        double ys = Export.niceStep((y1 - y0) / 4);
        text.setTextAlign(Paint.Align.RIGHT);
        for (double y = Math.ceil(y0 / ys) * ys; y <= y1 + 1e-9; y += ys) {
            float py = py(y);
            c.drawLine(l, py, r, py, Math.abs(y) < 1e-9 ? zero : grid);
            c.drawText(Units.num(y, ys < 1 ? 1 : 0, true) + " %", l - 6 * density, py + 4 * density, text);
        }
        double xs = Export.niceStep((x1 - x0) / 4);
        text.setTextAlign(Paint.Align.CENTER);
        for (double x = Math.ceil(x0 / xs) * xs; x <= x1 + 1e-9; x += xs) {
            c.drawText(Units.chainage(x), px(x), h - 8 * density, text);
        }

        path.reset();
        for (int i = 0; i < pts.size(); i++) {
            Point p = pts.get(i);
            if (i == 0) path.moveTo(px(p.chainage), py(p.slope));
            else path.lineTo(px(p.chainage), py(p.slope));
        }
        c.drawPath(path, line);
        float rad = pts.size() > 80 ? 2.5f * density : 4 * density;
        for (Point p : pts) {
            float x = px(p.chainage), y = py(p.slope);
            boolean sel = p == selected;
            c.drawCircle(x, y, (sel ? 7 * density : rad) + 2 * density, ring);
            c.drawCircle(x, y, sel ? 7 * density : rad, dot);
        }
    }

    private float px(double x) {
        return (float) (l + (x - x0) / (x1 - x0) * (r - l));
    }

    private float py(double y) {
        return (float) (b - (y - y0) / (y1 - y0) * (b - t));
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (pts.isEmpty()) return false;
        if (e.getAction() == MotionEvent.ACTION_DOWN) return true;
        if (e.getAction() == MotionEvent.ACTION_UP) {
            Point best = null;
            float bd = Float.MAX_VALUE;
            for (Point p : pts) {
                float d = Math.abs(px(p.chainage) - e.getX());
                if (d < bd) {
                    bd = d;
                    best = p;
                }
            }
            selected = best;
            invalidate();
            if (best != null && onPick != null) onPick.onPick(best);
            performClick();
            return true;
        }
        return super.onTouchEvent(e);
    }

    @Override
    public boolean performClick() {
        return super.performClick();
    }
}
