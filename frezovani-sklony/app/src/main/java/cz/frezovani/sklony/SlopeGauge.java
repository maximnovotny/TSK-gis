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
 * latě: zelená ustáleno, žlutá hýbe se. Je-li zadaný cílový sklon, je na oblouku zelené pásmo
 * tolerance a cíl vyznačený příčnou čárkou. Číslo samo kreslí TextView nad stupnicí.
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
    private final Paint band = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint goalMark = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF oval = new RectF();
    private final float dp;
    private final int neg, pos, good, warn;

    /** Hodnota, ke které ručka jede, a kde právě je. */
    private double value = Double.NaN, shown = Double.NaN;
    /** Cílový sklon a tolerance (NaN = bez cíle). */
    private double goal = Double.NaN, tol = Double.NaN;
    private int state = NONE;
    private int range = 6;
    private long lastDraw;

    public SlopeGauge(Context c, AttributeSet a) {
        super(c, a);
        dp = c.getResources().getDisplayMetrics().density;
        neg = Ui.color(c, R.attr.c_gauge_neg);
        pos = Ui.color(c, R.attr.c_gauge_pos);
        good = Ui.color(c, R.attr.c_knob_ok);
        warn = Ui.color(c, R.attr.c_knob_wait);
        track.setStyle(Paint.Style.STROKE);
        track.setStrokeCap(Paint.Cap.ROUND);
        track.setStrokeWidth(10 * dp);
        track.setColor(Ui.color(c, R.attr.c_gauge_track));
        fill.setStyle(Paint.Style.STROKE);
        fill.setStrokeCap(Paint.Cap.ROUND);
        fill.setStrokeWidth(10 * dp);
        tick.setStrokeWidth(1.5f * dp);
        tick.setStrokeCap(Paint.Cap.ROUND);
        tick.setColor(Ui.color(c, R.attr.c_gauge_tick));
        zero.setStrokeWidth(3 * dp);
        zero.setStrokeCap(Paint.Cap.ROUND);
        zero.setColor(Ui.color(c, R.attr.c_text));
        label.setColor(Ui.color(c, R.attr.c_text2));
        label.setTextAlign(Paint.Align.CENTER);
        label.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD));
        label.setTextSize(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 13,
                c.getResources().getDisplayMetrics()));
        ring.setStyle(Paint.Style.STROKE);
        ring.setStrokeWidth(3.5f * dp);
        ring.setColor(Ui.color(c, R.attr.c_surface));
        edge.setStyle(Paint.Style.STROKE);
        edge.setStrokeWidth(1.5f * dp);
        edge.setColor(Ui.color(c, R.attr.c_gauge_tick));
        band.setStyle(Paint.Style.STROKE);
        band.setStrokeCap(Paint.Cap.BUTT);
        band.setStrokeWidth(20 * dp);
        band.setColor(Ui.color(c, R.attr.c_gauge_band));
        goalMark.setStrokeWidth(4 * dp);
        goalMark.setStrokeCap(Paint.Cap.ROUND);
        goalMark.setColor(Ui.color(c, R.attr.c_text));
        if (Ui.crt(c)) {
            // Zelený displej: stupnice, popisky a ručka září (čáry jen od Androidu 9, text vždy).
            int glow = Ui.color(c, R.attr.c_glow);
            for (Paint p : new Paint[]{fill, tick, zero, label, goalMark, edge, knob}) p.setShadowLayer(4 * dp, 0, 0, glow);
        }
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO); // hodnotu čte TextView s číslem
    }

    /** Nová hodnota sklonu v % a stav latě (OK ustáleno, WARN hýbe se). Ručka k ní dojede plynule. */
    void set(double pct, int st) {
        if (Double.isNaN(shown)) shown = pct;
        value = pct;
        state = st;
        updateRange();
        postInvalidateOnAnimation();
    }

    /** Bez dat: jen prázdná stupnice (s pásmem cíle, je-li). */
    void clear() {
        value = Double.NaN;
        shown = Double.NaN;
        state = NONE;
        updateRange();
        invalidate();
    }

    /** Cílový sklon a tolerance v %; NaN = bez cíle. */
    void setGoal(double target, double tolerance) {
        goal = target;
        tol = tolerance;
        updateRange();
        invalidate();
    }

    private void updateRange() {
        double a = Double.isNaN(value) ? 0 : Math.abs(value);
        if (!Double.isNaN(goal)) a = Math.max(a, Math.abs(goal) + (Double.isNaN(tol) ? 0 : tol));
        // Rozsah stupnice: běžný příčný sklon do ±6 %, dostředné sklony v oblouku víc.
        range = a <= 5.6 ? 6 : a <= 9.5 ? 10 : 20;
    }

    int range() {
        return range;
    }

    /** Cíl: příčná čárka přes pás, se světlým lemem (čitelná i přes vybarvený oblouk). */
    private void drawGoal(Canvas c, float cx, float cy, float r) {
        if (Double.isNaN(goal)) return;
        double ga = Math.toRadians(angle(goal));
        float gs = (float) Math.sin(ga), gc = (float) Math.cos(ga);
        float r0 = r - 11 * dp, r1 = r + 11 * dp;
        goalMark.setColor(ring.getColor());
        goalMark.setStrokeWidth(8 * dp);
        c.drawLine(cx + r0 * gs, cy - r0 * gc, cx + r1 * gs, cy - r1 * gc, goalMark);
        goalMark.setColor(zero.getColor());
        goalMark.setStrokeWidth(4 * dp);
        c.drawLine(cx + r0 * gs, cy - r0 * gc, cx + r1 * gs, cy - r1 * gc, goalMark);
    }

    /** Úhel na stupnici (od svislice, stupně) pro sklon v %. */
    private float angle(double pct) {
        return (float) (HALF * Math.max(-1, Math.min(1, pct / range)));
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
        // Pásmo tolerance přes stupnici (širší než pás: zelené okraje zůstanou vidět i pod ručkou).
        if (!Double.isNaN(goal) && !Double.isNaN(tol)) {
            float a0 = angle(goal - tol), a1 = angle(goal + tol);
            c.drawArc(oval, -90 + a0, a1 - a0, false, band);
        }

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

        if (Double.isNaN(value)) {
            drawGoal(c, cx, cy, r);
            return;
        }
        // Plynulý pohyb ručky (bez trhání při každém vzorku), podle času: i pomalý telefon dojede včas.
        long now = android.os.SystemClock.uptimeMillis();
        long dt = Math.max(0, Math.min(1000, now - lastDraw));
        lastDraw = now;
        double d = value - shown;
        shown += d * (1 - Math.exp(-dt / 90.0));
        if (Math.abs(value - shown) < 0.003) shown = value;
        else postInvalidateOnAnimation();
        float t = (float) Math.max(-1, Math.min(1, shown / range));
        fill.setColor(t < 0 ? neg : pos);
        if (Math.abs(t) > 0.004) c.drawArc(oval, -90, HALF * t, false, fill);
        drawGoal(c, cx, cy, r);
        double ang = Math.toRadians(HALF * t);
        float kx = cx + r * (float) Math.sin(ang), ky = cy - r * (float) Math.cos(ang);
        knob.setColor(state == OK ? good : state == WARN ? warn : tick.getColor());
        c.drawCircle(kx, ky, 10 * dp, knob);
        c.drawCircle(kx, ky, 10 * dp, ring);
        c.drawCircle(kx, ky, 12 * dp, edge);
    }
}
