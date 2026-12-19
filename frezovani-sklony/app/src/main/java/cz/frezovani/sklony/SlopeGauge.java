package cz.frezovani.sklony;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.View;

/**
 * Oblouková stupnice sklonu jako na přístroji: vlevo záporné (klesá vlevo, modře), vpravo kladné
 * (klesá vpravo, červeně). Od nuly k hodnotě se oblouk vybarví, ručka (kolečko) má barvu stavu
 * latě: zelená ustáleno, žlutá hýbe se. Číslo samo kreslí TextView nad stupnicí.
 */
public final class SlopeGauge extends View {
    static final int NONE = 0, OK = 1, WARN = 2;

    /** Polovina rozevření oblouku ve stupních. */
    private static final float HALF = 42f;

    private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint tick = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint zero = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint label = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint knob = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint edge = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF oval = new RectF();
    private final float dp;
    private final int neg, pos, good, warn;

    private double target = Double.NaN, shown = Double.NaN;
    private int state = NONE;
    private int range = 6;
    private long lastDraw;

    public SlopeGauge(Context c, AttributeSet a) {
        super(c, a);
        dp = c.getResources().getDisplayMetrics().density;
        neg = c.getColor(R.color.gauge_neg);
        pos = c.getColor(R.color.gauge_pos);
        good = c.getColor(R.color.knob_ok);
        warn = c.getColor(R.color.knob_wait);
        track.setStyle(Paint.Style.STROKE);
        track.setStrokeCap(Paint.Cap.ROUND);
        track.setStrokeWidth(10 * dp);
        track.setColor(c.getColor(R.color.gauge_track));
        fill.setStyle(Paint.Style.STROKE);
        fill.setStrokeCap(Paint.Cap.ROUND);
        fill.setStrokeWidth(10 * dp);
        tick.setStrokeWidth(1.5f * dp);
        tick.setStrokeCap(Paint.Cap.ROUND);
        tick.setColor(c.getColor(R.color.gauge_tick));
        zero.setStrokeWidth(3 * dp);
        zero.setStrokeCap(Paint.Cap.ROUND);
        zero.setColor(c.getColor(R.color.text));
        label.setColor(c.getColor(R.color.text2));
        label.setTextAlign(Paint.Align.CENTER);
        label.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD));
        label.setTextSize(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 13,
                c.getResources().getDisplayMetrics()));
        ring.setStyle(Paint.Style.STROKE);
        ring.setStrokeWidth(3.5f * dp);
        ring.setColor(c.getColor(R.color.surface));
        edge.setStyle(Paint.Style.STROKE);
        edge.setStrokeWidth(1.5f * dp);
        edge.setColor(c.getColor(R.color.gauge_tick));
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO); // hodnotu čte TextView s číslem
    }

    /** Nová hodnota sklonu v % a stav latě (OK ustáleno, WARN hýbe se). Ručka k ní dojede plynule. */
    void set(double pct, int st) {
        if (Double.isNaN(shown)) shown = pct;
        target = pct;
        state = st;
        double a = Math.abs(pct);
        // Rozsah stupnice: běžný příčný sklon do ±6 %, dostředné sklony v oblouku víc.
        range = a <= 5.6 ? 6 : a <= 9.5 ? 10 : 20;
        postInvalidateOnAnimation();
    }

    /** Bez dat: jen prázdná stupnice. */
    void clear() {
        target = Double.NaN;
        shown = Double.NaN;
        state = NONE;
        invalidate();
    }

    int range() {
        return range;
    }

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight();
        if (w <= 0 || h <= 0) return;
        float labelGap = label.getTextSize() + 8 * dp;
        float apex = labelGap + 8 * dp; // horní bod oblouku
        float half = w / 2 - 10 * dp - label.getTextSize();
        double sin = Math.sin(Math.toRadians(HALF));
        float r = (float) (half / sin);
        float cx = w / 2, cy = apex + r;
        oval.set(cx - r, cy - r, cx + r, cy + r);
        c.drawArc(oval, -90 - HALF, 2 * HALF, false, track);

        // Dílky: po 1 % (u velkého rozsahu po 2 %), popisky po 2 / 5 / 10 %.
        int minor = range > 10 ? 2 : 1;
        int major = range == 6 ? 2 : range == 10 ? 5 : 10;
        float inner = r - 5 * dp; // vnitřní hrana pásu
        for (int v = -range; v <= range; v += minor) {
            double ang = Math.toRadians(HALF * v / range);
            float sx = (float) Math.sin(ang), sy = (float) Math.cos(ang);
            boolean big = v % major == 0;
            float len = v == 0 ? 16 * dp : big ? 11 * dp : 6 * dp;
            float x1 = cx + (inner - 3 * dp) * sx, y1 = cy - (inner - 3 * dp) * sy;
            float x2 = cx + (inner - 3 * dp - len) * sx, y2 = cy - (inner - 3 * dp - len) * sy;
            c.drawLine(x1, y1, x2, y2, v == 0 ? zero : tick);
            if (big) {
                float lr = r + 8 * dp + label.getTextSize() * 0.35f;
                float lx = cx + lr * sx, ly = cy - lr * sy + label.getTextSize() * 0.35f;
                String t = v == 0 ? "0" : (v < 0 ? "\u2212" : "") + Math.abs(v);
                c.drawText(t, lx, ly, label);
            }
        }

        if (Double.isNaN(target)) return;
        // Plynulý pohyb ručky (bez trhání při každém vzorku), podle času: i pomalý telefon dojede včas.
        long now = android.os.SystemClock.uptimeMillis();
        long dt = Math.max(0, Math.min(1000, now - lastDraw));
        lastDraw = now;
        double d = target - shown;
        shown += d * (1 - Math.exp(-dt / 90.0));
        if (Math.abs(target - shown) < 0.003) shown = target;
        else postInvalidateOnAnimation();
        float t = (float) Math.max(-1, Math.min(1, shown / range));
        fill.setColor(t < 0 ? neg : pos);
        if (Math.abs(t) > 0.004) c.drawArc(oval, -90, HALF * t, false, fill);
        double ang = Math.toRadians(HALF * t);
        float kx = cx + r * (float) Math.sin(ang), ky = cy - r * (float) Math.cos(ang);
        knob.setColor(state == OK ? good : state == WARN ? warn : tick.getColor());
        c.drawCircle(kx, ky, 10 * dp, knob);
        c.drawCircle(kx, ky, 10 * dp, ring);
        c.drawCircle(kx, ky, 12 * dp, edge);
    }
}
