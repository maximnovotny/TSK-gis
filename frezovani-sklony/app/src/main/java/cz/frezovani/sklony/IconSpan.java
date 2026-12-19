package cz.frezovani.sklony;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.drawable.Drawable;
import android.text.style.ReplacementSpan;

/** Ikona uprostřed řádku textu (semafor, kontrolky). Výšku řádku nemění. */
final class IconSpan extends ReplacementSpan {
    private final Drawable icon;
    private final int gap;

    /** icon musí mít nastavené bounds (velikost). */
    IconSpan(Drawable icon, int gap) {
        this.icon = icon;
        this.gap = gap;
    }

    @Override
    public int getSize(Paint p, CharSequence text, int start, int end, Paint.FontMetricsInt fm) {
        return icon.getBounds().width() + gap;
    }

    @Override
    public void draw(Canvas c, CharSequence text, int start, int end, float x, int top, int y, int bottom, Paint p) {
        Paint.FontMetricsInt fm = p.getFontMetricsInt();
        float mid = y + (fm.ascent + fm.descent) / 2f;
        c.save();
        c.translate(x, mid - icon.getBounds().height() / 2f);
        icon.draw(c);
        c.restore();
    }
}
