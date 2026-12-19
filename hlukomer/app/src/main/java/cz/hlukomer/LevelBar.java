package cz.hlukomer;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.view.View;

/**
 * Stupnice 20–120 dB s barevnými pásmy, jezdcem aktuální hladiny, ryskou maxima
 * a značkou LAeq. Jezdec se pohybuje plynule.
 */
public final class LevelBar extends View {
    static final double LO = 20, HI = 120;
    private final Paint zone = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dim = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mark = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final android.graphics.Path tri = new android.graphics.Path();
    private final RectF r = new RectF();
    private final float d;
    private double level = Double.NaN, max = Double.NaN, leq = Double.NaN, shown = Double.NaN;
    private long lastDraw;

    public LevelBar(Context c, AttributeSet a) {
        super(c, a);
        d = getResources().getDisplayMetrics().density;
        dim.setColor(0xB30E1013);
        mark.setStrokeCap(Paint.Cap.ROUND);
        fill.setColor(0xFFFFFFFF);
        text.setColor(0xFF8A939E);
        text.setTextSize(11 * d);
        text.setTextAlign(Paint.Align.CENTER);
        text.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD));
    }

    void set(double level, double max, double leq) {
        this.level = level;
        this.max = max;
        this.leq = leq;
        invalidate();
    }

    private float x(double db) {
        float l = 6 * d, w = getWidth() - 12 * d;
        return (float) (l + (Math.max(LO, Math.min(HI, db)) - LO) / (HI - LO) * w);
    }

    private static boolean ok(double v) {
        return !Double.isNaN(v) && !Double.isInfinite(v);
    }

    @Override
    protected void onDraw(Canvas c) {
        float top = 10 * d, bottom = top + 14 * d, rad = 7 * d;
        // Pásma
        double from = LO;
        for (int i = 0; i <= Levels.LIMITS.length; i++) {
            double to = i < Levels.LIMITS.length ? Levels.LIMITS[i] : HI;
            zone.setColor(Levels.COLORS[i]);
            r.set(x(from), top, x(to), bottom);
            c.save();
            c.clipRect(r);
            r.set(x(LO), top, x(HI), bottom);
            c.drawRoundRect(r, rad, rad, zone);
            c.restore();
            from = to;
        }
        // Nad aktuální hladinou ztmavit: plná část = kolik je teď
        if (ok(level)) {
            long now = android.os.SystemClock.uptimeMillis();
            long dt = Math.max(0, Math.min(500, now - lastDraw));
            lastDraw = now;
            if (!ok(shown)) shown = level;
            shown += (level - shown) * (1 - Math.exp(-dt / 60.0));
            if (Math.abs(level - shown) > 0.05) postInvalidateOnAnimation();
            r.set(x(shown), top - 1, x(HI) + 1, bottom + 1);
            c.drawRect(r, dim);
            mark.setColor(0xFFFFFFFF);
            mark.setStrokeWidth(4 * d);
            c.drawLine(x(shown), top - 6 * d, x(shown), bottom + 6 * d, mark);
        } else {
            r.set(x(LO) - 1, top - 1, x(HI) + 1, bottom + 1);
            c.drawRect(r, dim);
            shown = Double.NaN;
        }
        if (ok(max)) {
            mark.setColor(0xFFFF3B30);
            mark.setStrokeWidth(2.5f * d);
            c.drawLine(x(max), top - 4 * d, x(max), bottom + 4 * d, mark);
        }
        if (ok(leq)) { // trojúhelníček pod stupnicí
            float lx = x(leq), ly = bottom + 3 * d;
            tri.reset();
            tri.moveTo(lx, ly);
            tri.lineTo(lx - 5 * d, ly + 7 * d);
            tri.lineTo(lx + 5 * d, ly + 7 * d);
            tri.close();
            c.drawPath(tri, fill);
        }
        float ty = bottom + 24 * d;
        for (int db = 20; db <= 120; db += 20) { // krajní popisky zarovnat dovnitř, ať se neořízne
            text.setTextAlign(db == 20 ? Paint.Align.LEFT : db == 120 ? Paint.Align.RIGHT : Paint.Align.CENTER);
            c.drawText(String.valueOf(db), x(db), ty, text);
        }
    }

    @Override
    protected void onMeasure(int w, int h) {
        setMeasuredDimension(MeasureSpec.getSize(w), Math.round(52 * d));
    }
}
