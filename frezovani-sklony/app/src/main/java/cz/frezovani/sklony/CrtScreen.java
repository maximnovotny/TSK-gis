package cz.frezovani.sklony;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.TextView;

/**
 * Motiv CRT: přes celou obrazovku jemné vodorovné řádky (scan-linky) a ztmavené rohy jako
 * u vypouklé obrazovky. Jen kreslí navrch, dotyky jdou dál. Velká čísla dostanou silnější záři.
 */
final class CrtScreen extends Drawable {
    /** Tmavá linka řádkování (průsvitná černá). */
    static final int LINE = 0x24000000;
    /** Ztmavení v rozích. */
    static final int VIGNETTE = 0x5A000000;

    private final Paint lines = new Paint();
    private final Paint vignette = new Paint(Paint.ANTI_ALIAS_FLAG);

    CrtScreen(float density) {
        int period = Math.max(3, Math.round(3 * density));
        int dark = Math.max(1, Math.round(period / 3f));
        Bitmap b = Bitmap.createBitmap(1, period, Bitmap.Config.ARGB_8888);
        for (int y = 0; y < period; y++) b.setPixel(0, y, y >= period - dark ? LINE : 0);
        lines.setShader(new BitmapShader(b, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT));
    }

    /** Řádkování na obsah obrazovky a záře velkých čísel. */
    static void install(Activity a) {
        View content = a.findViewById(android.R.id.content);
        if (content instanceof FrameLayout) {
            FrameLayout f = (FrameLayout) content;
            // Obsah okna má popředí zarovnané nahoru (stín pod lištou): řádkování musí vyplnit celé okno.
            f.setForegroundGravity(Gravity.FILL);
            f.setForeground(new CrtScreen(a.getResources().getDisplayMetrics().density));
        }
        if (content != null) glow(content, Ui.color(a, R.attr.c_glow));
    }

    /** Velká čísla (sklon, staničení): záře úměrná velikosti písma. Malé písmo má záři ze stylu. */
    private static void glow(View v, int color) {
        if (v instanceof TextView) {
            TextView t = (TextView) v;
            float big = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 24,
                    v.getResources().getDisplayMetrics());
            if (t.getTextSize() >= big) t.setShadowLayer(t.getTextSize() * 0.09f, 0, 0, color);
        } else if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) glow(g.getChildAt(i), color);
        }
    }

    @Override
    protected void onBoundsChange(Rect r) {
        float radius = (float) Math.hypot(r.width(), r.height()) / 2f;
        if (radius <= 0) return;
        vignette.setShader(new RadialGradient(r.exactCenterX(), r.exactCenterY(), radius,
                new int[]{0, 0, VIGNETTE}, new float[]{0f, 0.62f, 1f}, Shader.TileMode.CLAMP));
    }

    @Override
    public void draw(Canvas c) {
        Rect r = getBounds();
        c.drawRect(r, lines);
        c.drawRect(r, vignette);
    }

    @Override
    public void setAlpha(int alpha) {
        lines.setAlpha(alpha);
        vignette.setAlpha(alpha);
    }

    @Override
    public void setColorFilter(ColorFilter cf) {
        // řádkování je jen průsvitná černá
    }

    @Override
    @SuppressWarnings("deprecation")
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}
