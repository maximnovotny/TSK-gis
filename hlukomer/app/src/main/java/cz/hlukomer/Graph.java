package cz.hlukomer;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;

/**
 * Průběh hladiny po sekundách: sloupec za každou sekundu v barvě pásma, čárkovaně LAeq.
 * Kreslí se stejně ve widgetu (bitmapa) i v aplikaci.
 */
final class Graph {
    private final Paint bar = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint grid = new Paint();
    private final Paint leqLine = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private final float density;

    Graph(float density) {
        this.density = density;
        grid.setColor(0x33FFFFFF);
        grid.setStrokeWidth(Math.max(1, density));
        leqLine.setColor(0xCCFFFFFF);
        leqLine.setStyle(Paint.Style.STROKE);
        leqLine.setStrokeWidth(1.5f * density);
        leqLine.setPathEffect(new DashPathEffect(new float[]{5 * density, 4 * density}, 0));
        text.setColor(0x99FFFFFF);
        text.setTextSize(11 * density);
        text.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD));
    }

    /**
     * values = LAeq po sekundách (nejnovější poslední), slots = kolik sekund se vejde,
     * labels = popisky osy dB vlevo.
     */
    void draw(Canvas c, float left, float top, float right, float bottom, float[] values, int slots,
              double leq, boolean labels) {
        double lo = 30, hi = 90;
        for (float v : values) {
            if (Float.isNaN(v) || Float.isInfinite(v)) continue;
            lo = Math.min(lo, Math.floor((v - 5) / 10) * 10);
            hi = Math.max(hi, Math.ceil((v + 5) / 10) * 10);
        }
        lo = Math.max(0, lo);
        float l = labels ? left + 30 * density : left;
        float h = bottom - top;
        for (double g = lo + 10; g < hi; g += 10) {
            float y = (float) (bottom - (g - lo) / (hi - lo) * h);
            c.drawLine(l, y, right, y, grid);
            if (labels && ((int) g) % 20 == 0) {
                c.drawText(String.valueOf((int) g), left, y + 4 * density, text);
            }
        }
        float slot = (right - l) / Math.max(1, slots);
        float gap = Math.min(slot * 0.25f, 2 * density);
        int n = Math.min(values.length, slots);
        for (int i = 0; i < n; i++) {
            float v = values[values.length - n + i];
            if (Float.isNaN(v) || Float.isInfinite(v)) continue;
            float x = right - (n - i) * slot;
            float y = (float) (bottom - (Math.min(hi, Math.max(lo, v)) - lo) / (hi - lo) * h);
            bar.setColor(Levels.color(v));
            r.set(x + gap / 2, y, x + slot - gap / 2, bottom);
            float rad = Math.min(2 * density, slot / 3);
            c.drawRoundRect(r, rad, rad, bar);
        }
        if (!Double.isNaN(leq) && !Double.isInfinite(leq) && n > 0) {
            float y = (float) (bottom - (Math.min(hi, Math.max(lo, leq)) - lo) / (hi - lo) * h);
            c.drawLine(l, y, right, y, leqLine);
        }
    }

    /** Bitmapa pro widget. */
    static Bitmap bitmap(float density, int widthPx, int heightPx, float[] values, int slots, double leq) {
        Bitmap b = Bitmap.createBitmap(Math.max(1, widthPx), Math.max(1, heightPx), Bitmap.Config.ARGB_8888);
        new Graph(density).draw(new Canvas(b), 0, 2 * density, widthPx, heightPx, values, slots, leq, false);
        return b;
    }
}
