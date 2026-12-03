package cz.tskgis.rtkfoto.map;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.View;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

import cz.tskgis.rtkfoto.gnss.SatInfo;

/** Signal-strength bar chart of satellites in view (height = SNR, colour = constellation). */
public class SkyView extends View {

    private List<SatInfo> sats = new ArrayList<>();
    private final Paint bar = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final int SNR_MAX = 55;
    private static final int SNR_GOOD = 35;

    public SkyView(Context c, AttributeSet a) {
        super(c, a);
        text.setColor(Color.parseColor("#8E8E93"));
        text.setTextSize(dp(9));
    }

    public void setData(List<SatInfo> data) {
        sats = new ArrayList<>(data);
        Collections.sort(sats, new Comparator<SatInfo>() {
            @Override public int compare(SatInfo a, SatInfo b) {
                int c = a.constellation.compareTo(b.constellation);
                return c != 0 ? c : Integer.compare(b.snr, a.snr);
            }
        });
        invalidate();
    }

    @Override protected void onDraw(Canvas canvas) {
        int w = getWidth(), h = getHeight();
        float padL = dp(6), padR = dp(6), padTop = dp(10), padBottom = dp(16);
        float plotH = h - padTop - padBottom;
        float base = h - padBottom;

        // threshold line "good"
        float yGood = base - plotH * SNR_GOOD / SNR_MAX;
        line.setColor(Color.parseColor("#C7C7CC"));
        line.setStrokeWidth(dp(1));
        line.setPathEffect(new DashPathEffect(new float[]{dp(4), dp(4)}, 0));
        canvas.drawLine(padL, yGood, w - padR, yGood, line);
        line.setPathEffect(null);
        text.setColor(Color.parseColor("#AEAEB2"));
        canvas.drawText("dobré (" + SNR_GOOD + ")", w - padR - dp(58), yGood - dp(3), text);

        // baseline
        line.setColor(Color.parseColor("#D1D1D6"));
        canvas.drawLine(padL, base, w - padR, base, line);

        if (sats.isEmpty()) {
            text.setColor(Color.parseColor("#8E8E93"));
            text.setTextSize(dp(14));
            String msg = "Žádné družice v dohledu (0)";
            canvas.drawText(msg, (w - text.measureText(msg)) / 2f, base - plotH / 2, text);
            text.setTextSize(dp(9));
            return;
        }

        int n = sats.size();
        float slot = (w - padL - padR) / n;
        float bw = Math.min(slot * 0.7f, dp(22));
        for (int i = 0; i < n; i++) {
            SatInfo s = sats.get(i);
            float cx = padL + slot * (i + 0.5f);
            int snr = Math.max(0, Math.min(SNR_MAX, s.snr));
            float barH = plotH * snr / SNR_MAX;
            int col = SatInfo.colorFor(s.constellation);
            if (s.snr <= 0) col = Color.parseColor("#E5E5EA"); // not tracked
            bar.setColor(col);
            float left = cx - bw / 2, right = cx + bw / 2;
            canvas.drawRoundRect(left, base - barH, right, base, dp(2), dp(2), bar);
            // SNR value atop tall-enough bars
            if (slot > dp(12) && s.snr > 0) {
                text.setColor(Color.parseColor("#48484A"));
                String v = String.valueOf(s.snr);
                canvas.drawText(v, cx - text.measureText(v) / 2, base - barH - dp(2), text);
            }
            // PRN below if there is room
            if (slot > dp(16)) {
                text.setColor(Color.parseColor("#8E8E93"));
                String p = String.valueOf(s.prn);
                canvas.drawText(p, cx - text.measureText(p) / 2, base + dp(12), text);
            }
        }
    }

    private float dp(float v) { return v * getResources().getDisplayMetrics().density; }
}
