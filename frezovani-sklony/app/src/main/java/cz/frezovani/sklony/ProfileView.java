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
    private final Paint area = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint grid = new Paint();
    private final Paint zero = new Paint();
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint sel = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint band = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint goal = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint miss = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path bandPath = new Path();
    private final Path goalPath = new Path();
    private final Path path = new Path();
    private final Path fill = new Path();
    private final int posArea, negArea;
    private OnPick onPick;
    private Point selected;
    private final float density;
    /** Malý průběh na kartě úseku: bez os a popisků, nereaguje na dotyk. */
    private boolean compact;
    private double maxAbs = 1;

    private double x0, x1, y0, y1;
    private float l, r, t, b;

    public ProfileView(Context c, AttributeSet a) {
        super(c, a);
        density = c.getResources().getDisplayMetrics().density;
        int series = Ui.color(c, R.attr.c_series);
        line.setColor(series);
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeWidth(2.5f * density);
        line.setStrokeJoin(Paint.Join.ROUND);
        line.setStrokeCap(Paint.Cap.ROUND);
        ring.setColor(series);
        ring.setStyle(Paint.Style.STROKE);
        ring.setStrokeWidth(1.5f * density);
        sel.setColor(Ui.color(c, R.attr.c_accent));
        sel.setStyle(Paint.Style.STROKE);
        sel.setStrokeWidth(3 * density);
        grid.setColor(Ui.color(c, R.attr.c_grid));
        grid.setStrokeWidth(density);
        zero.setColor(Ui.color(c, R.attr.c_axis));
        zero.setStrokeWidth(1.5f * density);
        text.setColor(Ui.color(c, R.attr.c_text2));
        text.setTypeface(android.graphics.Typeface.create("sans-serif-condensed", android.graphics.Typeface.BOLD));
        text.setTextSize(android.util.TypedValue.applyDimension(android.util.TypedValue.COMPLEX_UNIT_SP, 12,
                getResources().getDisplayMetrics()));
        band.setColor(Ui.color(c, R.attr.c_tol_band));
        goal.setColor(Ui.color(c, R.attr.c_ok_text));
        goal.setStyle(Paint.Style.STROKE);
        goal.setStrokeWidth(1.5f * density);
        goal.setPathEffect(new android.graphics.DashPathEffect(new float[]{6 * density, 4 * density}, 0));
        miss.setColor(Ui.color(c, R.attr.c_bad_text));
        miss.setStyle(Paint.Style.STROKE);
        miss.setStrokeWidth(2.5f * density);
        if (Ui.crt(c)) line.setShadowLayer(3 * density, 0, 0, Ui.color(c, R.attr.c_glow)); // zelený displej: čára září
        // Plocha mezi čarou a nulou: nad nulou červeně (klesá vpravo), pod nulou modře.
        posArea = (Ui.color(c, R.attr.c_gauge_pos) & 0x00FFFFFF) | 0x2E000000;
        negArea = (Ui.color(c, R.attr.c_gauge_neg) & 0x00FFFFFF) | 0x2E000000;
    }

    void setOnPick(OnPick p) {
        onPick = p;
    }

    void setCompact(boolean on) {
        compact = on;
        line.setStrokeWidth((on ? 2 : 2.5f) * density);
    }

    void setPoints(List<Point> points) {
        pts.clear();
        pts.addAll(Export.sortedByChainage(points));
        maxAbs = 1;
        for (Point p : pts) maxAbs = Math.max(maxAbs, Math.abs(p.slope));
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
        l = compact ? 3 * density : 48 * density;
        r = w - (compact ? 3 : 14) * density;
        t = (compact ? 4 : 14) * density;
        b = h - (compact ? 4 : 28) * density;
        if (pts.isEmpty()) {
            if (compact) return;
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
            if (p.hasTarget()) { // pás tolerance musí být celý vidět
                double tol = Double.isNaN(p.tol) ? 0 : p.tol;
                y0 = Math.min(y0, p.target - tol);
                y1 = Math.max(y1, p.target + tol);
            }
        }
        if (compact) {
            double m = Math.max(1, Math.max(-y0, y1));
            y0 = y0 < 0 ? -m : -0.15 * m; // nula zůstane vidět
            y1 = y1 > 0 ? m : 0.15 * m;
        } else {
            y0 = Math.floor(y0 - 0.25);
            y1 = Math.ceil(y1 + 0.25);
        }

        if (!compact) {
            double ys = Export.niceStep((y1 - y0) / 4);
            text.setTextAlign(Paint.Align.RIGHT);
            for (double y = Math.ceil(y0 / ys) * ys; y <= y1 + 1e-9; y += ys) {
                float py = py(y);
                if (Math.abs(y) > 1e-9) c.drawLine(l, py, r, py, grid);
                c.drawText(Units.num(y, ys < 1 ? 1 : 0, true).replace('-', '\u2212') + " %",
                        l - 8 * density, py + 4 * density, text);
            }
            double xs = Export.niceStep((x1 - x0) / 4);
            text.setTextAlign(Paint.Align.CENTER);
            for (double x = Math.ceil(x0 / xs) * xs; x <= x1 + 1e-9; x += xs) {
                c.drawText(Units.chainage(x), px(x), h - 8 * density, text);
            }
        }

        path.reset();
        for (int i = 0; i < pts.size(); i++) {
            Point p = pts.get(i);
            if (i == 0) path.moveTo(px(p.chainage), py(p.slope));
            else path.lineTo(px(p.chainage), py(p.slope));
        }
        // Plocha k nule, nad ní a pod ní jinou barvou.
        float pz = py(0);
        fill.set(path);
        fill.lineTo(px(pts.get(pts.size() - 1).chainage), pz);
        fill.lineTo(px(pts.get(0).chainage), pz);
        fill.close();
        c.save();
        c.clipRect(l, t - 2 * density, r, pz);
        area.setColor(posArea);
        c.drawPath(fill, area);
        c.restore();
        c.save();
        c.clipRect(l, pz, r, b + 2 * density);
        area.setColor(negArea);
        c.drawPath(fill, area);
        c.restore();
        c.drawLine(l, pz, r, pz, zero);
        drawTarget(c);
        c.drawPath(path, line);
        if (compact) return;

        float rad = pts.size() > 80 ? 3 * density : 5 * density;
        for (Point p : pts) {
            float x = px(p.chainage), y = py(p.slope);
            boolean on = p == selected;
            float rr = on ? 8 * density : rad;
            dot.setColor(Ui.night(getContext()) ? line.getColor() : Ui.slopeColor(getContext(), p.slope, maxAbs));
            c.drawCircle(x, y, rr, dot);
            c.drawCircle(x, y, rr, ring);
            if (!p.inTolerance()) c.drawCircle(x, y, rr + 3 * density, miss);
            if (on) c.drawCircle(x, y, rr + (p.inTolerance() ? 4 : 7) * density, sel);
        }
    }

    /**
     * Pás cíl ± tolerance a čárkovaná čára cíle. Každý bod nese svůj cíl (cíl se může
     * měnit v průběhu úseku, např. v oblouku); kde body cíl nemají, pás se přeruší.
     */
    private void drawTarget(Canvas c) {
        int i = 0;
        while (i < pts.size()) {
            if (!pts.get(i).hasTarget()) {
                i++;
                continue;
            }
            int j = i;
            while (j + 1 < pts.size() && pts.get(j + 1).hasTarget()) j++;
            bandPath.reset();
            goalPath.reset();
            float half = (i == j) ? 6 * density : 0; // osamělý bod: krátký kousek pásu
            for (int k = i; k <= j; k++) {
                Point p = pts.get(k);
                float x = px(p.chainage) + (k == i ? -half : 0);
                if (k == i) {
                    bandPath.moveTo(x, py(p.target + tolOf(p)));
                    goalPath.moveTo(x, py(p.target));
                } else {
                    bandPath.lineTo(x, py(p.target + tolOf(p)));
                    goalPath.lineTo(x, py(p.target));
                }
            }
            if (half > 0) {
                Point p = pts.get(i);
                bandPath.lineTo(px(p.chainage) + half, py(p.target + tolOf(p)));
                goalPath.lineTo(px(p.chainage) + half, py(p.target));
                bandPath.lineTo(px(p.chainage) + half, py(p.target - tolOf(p)));
            }
            for (int k = j; k >= i; k--) {
                Point p = pts.get(k);
                bandPath.lineTo(px(p.chainage) + (k == i ? -half : 0), py(p.target - tolOf(p)));
            }
            bandPath.close();
            c.drawPath(bandPath, band);
            c.drawPath(goalPath, goal);
            i = j + 1;
        }
    }

    private static double tolOf(Point p) {
        return Double.isNaN(p.tol) ? 0 : p.tol;
    }

    private float px(double x) {
        return (float) (l + (x - x0) / (x1 - x0) * (r - l));
    }

    private float py(double y) {
        return (float) (b - (y - y0) / (y1 - y0) * (b - t));
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (pts.isEmpty() || compact) return false;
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
