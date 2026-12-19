package cz.hlukomer;

import static org.robolectric.Shadows.shadowOf;

import android.app.Activity;
import android.appwidget.AppWidgetManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.Bundle;
import android.os.Looper;
import android.view.View;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowAppWidgetManager;

import java.io.File;
import java.io.FileOutputStream;
import java.util.Random;

/** Náhledy aplikace a widgetu do app/build/screens. Nic netestuje, jen kreslí. */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 34, qualifiers = "w411dp-h891dp-xxhdpi")
public class ScreenshotTest {

    private static void save(View v, String name) throws Exception {
        Bitmap b = Bitmap.createBitmap(v.getWidth(), v.getHeight(), Bitmap.Config.ARGB_8888);
        v.draw(new Canvas(b));
        File dir = new File("build/screens");
        //noinspection ResultOfMethodCallIgnored
        dir.mkdirs();
        try (FileOutputStream os = new FileOutputStream(new File(dir, name + ".png"))) {
            b.compress(Bitmap.CompressFormat.PNG, 100, os);
        }
    }

    /** Widget v dané velikosti [dp] jako na ploše. */
    private static void widget(ShadowAppWidgetManager sw, int id, int wDp, int hDp, String name) throws Exception {
        float d = RuntimeEnvironment.getApplication().getResources().getDisplayMetrics().density;
        View v = sw.getViewFor(id);
        int w = Math.round(wDp * d), h = Math.round(hDp * d);
        v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
        v.layout(0, 0, w, h);
        save(v, name);
    }

    /** Silniční provoz: šum, jehož hladina kolísá 52–66 dB a při průjezdu auta stoupne ke 78 dB. */
    private static LevelMeter traffic(int seconds) {
        LevelMeter m = new LevelMeter(48000, Weighting.A, false, LevelMeter.DEFAULT_OFFSET);
        Random r = new Random(7);
        short[] buf = new short[4800];
        double base = 58;
        for (int k = 0; k < seconds * 10; k++) {
            double t = k / 10.0;
            base += r.nextGaussian() * 0.6;
            base = Math.max(52, Math.min(66, base));
            double car = 0;
            for (double pass : new double[]{18, 47, 61, 95, 112, 131, 140}) {
                car = Math.max(car, 18 * Math.exp(-Math.pow((t - pass) / 2.2, 2)));
            }
            double db = 10 * Math.log10(Math.pow(10, base / 10) + Math.pow(10, (60 + car) / 10) * (car > 0.5 ? 1 : 0));
            double rms = 32768 * Math.pow(10, (db - LevelMeter.DEFAULT_OFFSET) / 20) * 1.2; // vážení A šum mírně ubere
            for (int i = 0; i < buf.length; i++) buf[i] = (short) Math.max(-32768, Math.min(32767, r.nextGaussian() * rms));
            m.feed(buf, buf.length);
        }
        return m;
    }

    @Test
    public void screens() throws Exception {
        android.app.Application app = RuntimeEnvironment.getApplication();
        AppWidgetManager wm = AppWidgetManager.getInstance(app);
        ShadowAppWidgetManager sw = shadowOf(wm);

        // Před prvním měřením
        Activity empty = Robolectric.buildActivity(MainActivity.class).setup().get();
        shadowOf(Looper.getMainLooper()).idle();
        save(empty.getWindow().getDecorView(), "0_prazdne");
        int big = sw.createWidget(MeterWidget.class, R.layout.widget_meter);
        widget(sw, big, 320, 150, "w0_prazdny");

        // Běžící měření (2,5 min provozu u silnice)
        LevelMeter m = traffic(150);
        MeterService.current = m;
        MeterService.running = true;
        MeterService.startedAt = System.currentTimeMillis() - m.elapsedMs();
        Activity main = Robolectric.buildActivity(MainActivity.class).setup().get();
        shadowOf(Looper.getMainLooper()).idle();
        save(main.getWindow().getDecorView(), "1_mereni");

        Bundle o = new Bundle();
        o.putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 320);
        o.putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 150);
        wm.updateAppWidgetOptions(big, o);
        MeterWidget.updateAll(app);
        widget(sw, big, 320, 150, "w1_meri");
        int small = sw.createWidget(MeterWidget.class, R.layout.widget_small);
        Bundle s = new Bundle();
        s.putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 150);
        s.putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 70);
        wm.updateAppWidgetOptions(small, s);
        MeterWidget.updateAll(app);
        widget(sw, small, 150, 70, "w2_maly");

        // Po zastavení: výsledek
        MeterService.running = false;
        new Prefs(app).saveResult(m, System.currentTimeMillis());
        MeterWidget.updateAll(app);
        widget(sw, big, 320, 150, "w3_vysledek");
        Activity done = Robolectric.buildActivity(MainActivity.class).setup().get();
        shadowOf(Looper.getMainLooper()).idle();
        save(done.getWindow().getDecorView(), "2_vysledek");
        MeterService.current = null;
    }
}
