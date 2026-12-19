package cz.hlukomer;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.view.View;

/** Průběh hladiny za poslední dvě minuty (sloupce po sekundách). */
public final class HistoryView extends View {
    static final int SLOTS = 120;
    private final Graph graph;
    private final Paint empty = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float d;
    private float[] values = new float[0];
    private double leq = Double.NaN;

    public HistoryView(Context c, AttributeSet a) {
        super(c, a);
        d = getResources().getDisplayMetrics().density;
        graph = new Graph(d);
        empty.setColor(0xFF6B737D);
        empty.setTextSize(13 * d);
        empty.setTextAlign(Paint.Align.CENTER);
        empty.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
    }

    void set(float[] values, double leq) {
        this.values = values;
        this.leq = leq;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas c) {
        if (values.length == 0) {
            c.drawText("Průběh se ukáže po spuštění měření", getWidth() / 2f, getHeight() / 2f, empty);
            return;
        }
        graph.draw(c, 0, 4 * d, getWidth(), getHeight() - 2 * d, values, SLOTS, leq, true);
    }
}
