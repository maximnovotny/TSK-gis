package cz.frezovani.sklony;

import static org.robolectric.Shadows.shadowOf;

import android.Manifest;
import android.app.Activity;
import android.app.Application;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.content.Context;
import android.location.Location;
import android.location.LocationManager;
import android.os.Looper;
import android.os.SystemClock;
import android.view.View;

import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

import java.io.File;
import java.io.FileOutputStream;
import java.io.FileWriter;
import java.time.Duration;

/**
 * Náhledy obrazovek do app/build/screens (kontrola rozvržení bez telefonu).
 * Nic netestuje, jen kreslí.
 */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 34, qualifiers = "w411dp-h891dp-xxhdpi")
public class ScreenshotTest {

    @After
    public void tearDown() throws Exception {
        Application app = RuntimeEnvironment.getApplication();
        java.lang.reflect.Method stop = SensorHub.class.getDeclaredMethod("stopSource");
        stop.setAccessible(true);
        stop.invoke(SensorHub.get(app));
        Db.get(app).close();
        for (Class<?> k : new Class<?>[]{SensorHub.class, Db.class}) {
            java.lang.reflect.Field f = k.getDeclaredField("instance");
            f.setAccessible(true);
            f.set(null, null);
        }
    }

    private static void run(long ms) throws InterruptedException {
        long end = System.currentTimeMillis() + ms;
        while (System.currentTimeMillis() < end) {
            Thread.sleep(25);
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(25));
        }
    }

    private static void save(Activity a, String name) throws Exception {
        save(a.getWindow().getDecorView(), name);
    }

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

    /** CRT bez řádkování: mapa se do náhledu dokreslí pod něj a řádkování se přidá až potom. */
    private static void saveRaw(Activity a, String name) throws Exception {
        android.widget.FrameLayout content = a.findViewById(android.R.id.content);
        android.graphics.drawable.Drawable fg = content.getForeground();
        content.setForeground(null);
        save(a, name + "_raw");
        content.setForeground(fg);
    }

    /** Kde je na snímku mapa (WebView Robolectric nekreslí, mapa se do náhledu dokreslí zvlášť). */
    private static void rect(Activity a, String name) throws Exception {
        View m = a.findViewById(R.id.map_frame);
        int[] xy = new int[2];
        m.getLocationInWindow(xy);
        try (FileWriter w = new FileWriter(new File("build/screens/rects.txt"), true)) {
            w.write(name + " " + xy[0] + " " + xy[1] + " " + m.getWidth() + " " + m.getHeight() + "\n");
        }
    }

    @Test
    public void screens() throws Exception {
        Application app = RuntimeEnvironment.getApplication();
        shadowOf(app).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION);
        Prefs prefs = new Prefs(app);
        prefs.putInt("source", Prefs.SRC_DEMO);
        Db db = Db.get(app);
        Project p = new Project();
        p.name = "II/101 Kamenice – pravý pruh";
        p.road = "II/101, km 12,350–12,830";
        p.startChainage = 12350;
        p.target = 2.8; // cíl 2,80 ± 0,50 % klesá vpravo
        p.tol = 0.5;
        db.insertProject(p);
        double[] slopes = {2.85, 3.12, 3.08, 3.07, 2.74, 2.72, 2.33, 3.30, 3.26, 3.37, 0.32, 0.25, 0.49, 0.74, 2.11};
        for (int k = 0; k < slopes.length; k++) {
            Point q = new Point();
            q.projectId = p.id;
            q.time = System.currentTimeMillis() - (slopes.length - k) * 35000L;
            q.slope = slopes[k];
            q.chainage = 12350 + k * 20;
            q.lat = 49.9035 + k * 0.00015;
            q.lon = 14.5821 + k * 0.0001;
            q.acc = 4;
            q.spread = 0.04;
            q.source = "DEMO · ruční";
            if (k == 6) q.note = "kanálová vpusť";
            q.target = p.target;
            q.tol = p.tol;
            db.insertPoint(q);
        }
        Project p2 = new Project();
        p2.name = "Úsek 18. 12. 2026 07:40";
        db.insertProject(p2);

        Activity main = Robolectric.buildActivity(MainActivity.class).setup().get();
        save(main, "1_useky");

        Intent mi = new Intent(app, MeasureActivity.class).putExtra(MeasureActivity.EXTRA_PROJECT, p.id);
        LocationManager lm = (LocationManager) app.getSystemService(Context.LOCATION_SERVICE);
        shadowOf(lm).setProviderEnabled(LocationManager.GPS_PROVIDER, true);
        Activity measure = Robolectric.buildActivity(MeasureActivity.class, mi).setup().get();
        Location loc = new Location(LocationManager.GPS_PROVIDER);
        loc.setLatitude(49.9035 + 15 * 0.00015);
        loc.setLongitude(14.5821 + 15 * 0.0001);
        loc.setAccuracy(3.2f);
        loc.setTime(System.currentTimeMillis());
        run(2300);
        loc.setElapsedRealtimeNanos(SystemClock.elapsedRealtimeNanos());
        shadowOf(lm).simulateLocation(loc);
        run(200);
        new File("build/screens/rects.txt").delete();
        save(measure, "2_mereni");
        rect(measure, "2_mereni");
        measure.findViewById(R.id.map_focus).performClick();
        run(600);
        save(measure, "2b_mereni_mapa");
        rect(measure, "2b_mereni_mapa");

        // Noční režim
        prefs.putInt("theme", Prefs.THEME_NIGHT);
        Activity night = Robolectric.buildActivity(MeasureActivity.class, mi).setup().get();
        run(2300);
        loc.setElapsedRealtimeNanos(SystemClock.elapsedRealtimeNanos());
        shadowOf(lm).simulateLocation(loc);
        run(200);
        save(night, "2c_noc");
        rect(night, "2c_noc");
        night.findViewById(R.id.map_focus).performClick();
        run(600);
        save(night, "2d_noc_mapa");
        rect(night, "2d_noc_mapa");

        // CRT: světle zelená na tmavě zelené
        prefs.setTheme(Prefs.THEME_CRT);
        Activity crt = Robolectric.buildActivity(MeasureActivity.class, mi).setup().get();
        run(2300);
        loc.setElapsedRealtimeNanos(SystemClock.elapsedRealtimeNanos());
        shadowOf(lm).simulateLocation(loc);
        run(200);
        save(crt, "2e_crt");
        saveRaw(crt, "2e_crt");
        rect(crt, "2e_crt");
        crt.findViewById(R.id.map_focus).performClick();
        run(600);
        save(crt, "2f_crt_mapa");
        saveRaw(crt, "2f_crt_mapa");
        rect(crt, "2f_crt_mapa");
        save(Robolectric.buildActivity(MainActivity.class).setup().get(), "1b_crt_useky");
        Activity crtProject = Robolectric.buildActivity(ProjectActivity.class,
                new Intent(app, ProjectActivity.class).putExtra(MeasureActivity.EXTRA_PROJECT, p.id)).setup().get();
        shadowOf(Looper.getMainLooper()).idle();
        save(crtProject, "3c_crt_body");
        save(Robolectric.buildActivity(SettingsActivity.class).setup().get(), "4b_crt_nastaveni");
        prefs.putInt("theme", Prefs.THEME_SUN);

        Intent pi = new Intent(app, ProjectActivity.class).putExtra(MeasureActivity.EXTRA_PROJECT, p.id);
        Activity project = Robolectric.buildActivity(ProjectActivity.class, pi).setup().get();
        shadowOf(Looper.getMainLooper()).idle();
        save(project, "3_body");
        project.findViewById(R.id.target_row).performClick();
        shadowOf(Looper.getMainLooper()).idle();
        android.app.Dialog d = org.robolectric.shadows.ShadowDialog.getLatestDialog();
        save(d.getWindow().getDecorView(), "3b_cil");
        d.dismiss();

        prefs.putInt("source", Prefs.SRC_BLE);
        prefs.setDevice("C4:5B:BE:12:34:56", "WT901BLE68");
        Activity settings = Robolectric.buildActivity(SettingsActivity.class).setup().get();
        save(settings, "4_nastaveni");
    }
}
