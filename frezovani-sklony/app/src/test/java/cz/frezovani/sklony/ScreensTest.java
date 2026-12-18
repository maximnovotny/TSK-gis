package cz.frezovani.sklony;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.Manifest;
import android.app.AlertDialog;
import android.app.Application;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.net.Uri;
import android.os.Looper;
import android.view.KeyEvent;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.TextView;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowAlertDialog;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * Obrazovky spuštěné v Robolectricu: nic nespadne, demo sklonoměr měří, body se zapisují,
 * upravují, mažou a odesílají.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class ScreensTest {
    private Application app;
    private Prefs prefs;

    @Before
    public void setUp() {
        app = RuntimeEnvironment.getApplication();
        prefs = new Prefs(app);
        prefs.putInt("source", Prefs.SRC_DEMO);
        shadowOf(app).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION);
    }

    @After
    public void tearDown() throws Exception {
        // Jednotlivé testy mají každý svou aplikaci: zahodit sdílené instance.
        SensorHub hub = SensorHub.get(app);
        java.lang.reflect.Method stop = SensorHub.class.getDeclaredMethod("stopSource");
        stop.setAccessible(true);
        stop.invoke(hub);
        Db.get(app).close();
        for (Class<?> k : new Class<?>[]{SensorHub.class, Db.class}) {
            java.lang.reflect.Field f = k.getDeclaredField("instance");
            f.setAccessible(true);
            f.set(null, null);
        }
    }

    /** Nechá běžet hlavní vlákno ve skutečném čase (Stability počítá s reálnými časy). */
    private static void run(long ms) throws InterruptedException {
        long end = System.currentTimeMillis() + ms;
        while (System.currentTimeMillis() < end) {
            Thread.sleep(25);
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(25));
        }
    }

    private long newProject(String name) {
        Project p = new Project();
        p.name = name;
        p.startChainage = 500;
        p.chainMode = Project.CHAIN_STEP;
        p.step = 20;
        return Db.get(app).insertProject(p);
    }

    private static AlertDialog lastDialog() {
        // Tlačítka s kontrolou vstupu se nastavují v OnShowListener, ten běží přes smyčku zpráv.
        shadowOf(Looper.getMainLooper()).idle();
        AlertDialog d = (AlertDialog) ShadowAlertDialog.getLatestDialog();
        assertNotNull("čekal jsem dialog", d);
        return d;
    }

    @Test
    public void mainListAndNewProject() {
        ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class).setup();
        MainActivity a = c.get();
        assertEquals(View.VISIBLE, a.findViewById(R.id.empty).getVisibility());
        a.findViewById(R.id.add).performClick();
        AlertDialog d = lastDialog();
        d.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        shadowOf(Looper.getMainLooper()).idle();
        Intent next = shadowOf(a).getNextStartedActivity();
        assertNotNull(next);
        assertEquals(MeasureActivity.class.getName(), next.getComponent().getClassName());
        assertEquals(1, Db.get(app).projects().size());
        c.pause().resume();
        assertEquals(View.GONE, a.findViewById(R.id.empty).getVisibility());
        ListView list = a.findViewById(R.id.list);
        assertEquals(1, list.getAdapter().getCount());
        c.pause().stop().destroy();
    }

    @Test
    public void measureWithDemoSensor() throws Exception {
        long id = newProject("Zkouška");
        Intent i = new Intent(app, MeasureActivity.class).putExtra(MeasureActivity.EXTRA_PROJECT, id);
        ActivityController<MeasureActivity> c = Robolectric.buildActivity(MeasureActivity.class, i).setup();
        MeasureActivity a = c.get();
        run(3000);
        TextView slope = a.findViewById(R.id.slope);
        assertFalse("sklon se má zobrazit", slope.getText().toString().equals("–"));
        TextView chainage = a.findViewById(R.id.chainage);
        assertEquals("0,500", chainage.getText().toString());

        ((EditText) a.findViewById(R.id.note)).setText("kanál");
        a.findViewById(R.id.record).performClick();
        run(200);
        a.findViewById(R.id.record).performClick();
        a.onKeyDown(KeyEvent.KEYCODE_VOLUME_UP, new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_VOLUME_UP));
        List<Point> pts = Db.get(app).points(id);
        assertEquals(3, pts.size());
        assertEquals(500, pts.get(0).chainage, 1e-9);
        assertEquals(520, pts.get(1).chainage, 1e-9);
        assertEquals(540, pts.get(2).chainage, 1e-9);
        assertEquals("kanál", pts.get(0).note);
        assertEquals("", pts.get(1).note);
        assertTrue(pts.get(0).source.startsWith("DEMO"));
        assertFalse(Double.isNaN(pts.get(0).raw));
        assertEquals("3", ((TextView) a.findViewById(R.id.count)).getText().toString());

        // Smazat poslední
        a.findViewById(R.id.undo).performClick();
        lastDialog().getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        shadowOf(Looper.getMainLooper()).idle();
        assertEquals(2, Db.get(app).count(id));

        // Automatický záznam: demo lať se zvedá a pokládá; spacing 0 = bez GPS podmínky.
        prefs.putDouble("auto_spacing", 0);
        ((android.widget.Switch) a.findViewById(R.id.auto)).setChecked(true);
        run(14000);
        int after = Db.get(app).count(id);
        assertTrue("auto měl zapsat aspoň 1 bod, je " + after, after >= 3);

        c.pause().stop();
        assertTrue(SensorHub.get(app).isRunning()); // spojení drží ještě chvíli
        c.destroy();
    }

    @Test
    public void projectScreenEditExportMap() throws Exception {
        long id = newProject("Silnice <II/101>");
        Db db = Db.get(app);
        for (int k = 0; k < 5; k++) {
            Point p = new Point();
            p.projectId = id;
            p.time = System.currentTimeMillis() + k * 1000;
            p.slope = 2.0 + k * 0.1;
            p.chainage = 500 + k * 20;
            p.lat = 50.08 + k * 0.0002;
            p.lon = 14.42;
            p.acc = 4;
            p.note = k == 2 ? "kanál" : "";
            db.insertPoint(p);
        }
        Intent i = new Intent(app, ProjectActivity.class).putExtra(MeasureActivity.EXTRA_PROJECT, id);
        ActivityController<ProjectActivity> c = Robolectric.buildActivity(ProjectActivity.class, i).setup();
        ProjectActivity a = c.get();
        ListView list = a.findViewById(R.id.list);
        assertEquals(5 + 1, list.getAdapter().getCount()); // + hlavička

        // Profil se vykreslí
        ProfileView pv = a.findViewById(R.id.profile);
        pv.layout(0, 0, 900, 500);
        Bitmap bmp = Bitmap.createBitmap(900, 500, Bitmap.Config.ARGB_8888);
        pv.draw(new Canvas(bmp));

        // Úprava bodu 2: staničení +5 m a posun následujících
        list.performItemClick(list.getChildAt(0), 2, 0); // pozice 2 = druhý bod (0 je hlavička)
        AlertDialog d = lastDialog();
        LinearLayout form = (LinearLayout) ((ScrollView) shadowOf(d).getView()).getChildAt(0);
        List<EditText> fields = new ArrayList<>();
        for (int k = 0; k < form.getChildCount(); k++) {
            if (form.getChildAt(k) instanceof EditText) fields.add((EditText) form.getChildAt(k));
        }
        fields.get(0).setText("2,55");
        fields.get(1).setText("0,525");
        d.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        shadowOf(Looper.getMainLooper()).idle();
        List<Point> pts = db.points(id);
        assertEquals(2.55, pts.get(1).slope, 1e-9);
        assertEquals(525, pts.get(1).chainage, 1e-9);
        assertEquals(545, pts.get(2).chainage, 1e-9);
        assertEquals(500, pts.get(0).chainage, 1e-9);

        // Odeslat: CSV + HTML (výchozí výběr) přes sdílení
        Robolectric.setupContentProvider(ExportProvider.class, ExportProvider.AUTHORITY);
        a.findViewById(R.id.export).performClick();
        lastDialog().getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        shadowOf(Looper.getMainLooper()).idle();
        Intent chooser = shadowOf(a).getNextStartedActivity();
        assertNotNull(chooser);
        Intent send = chooser.getParcelableExtra(Intent.EXTRA_INTENT);
        assertEquals(Intent.ACTION_SEND_MULTIPLE, send.getAction());
        ArrayList<Uri> uris = send.getParcelableArrayListExtra(Intent.EXTRA_STREAM);
        assertEquals(2, uris.size());
        assertTrue((send.getFlags() & Intent.FLAG_GRANT_READ_URI_PERMISSION) != 0);
        String csv;
        try (InputStream in = app.getContentResolver().openInputStream(uris.get(0))) {
            csv = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        assertTrue(csv.contains("kanál"));
        assertTrue(csv.contains(";2,55;"));
        assertEquals("text/csv", app.getContentResolver().getType(uris.get(0)));
        // Cizí cesta neprojde
        boolean refused = false;
        try {
            app.getContentResolver().openInputStream(Uri.parse("content://" + ExportProvider.AUTHORITY + "/..%2Fdatabases%2Fsklony.db"));
        } catch (Exception e) {
            refused = true;
        }
        assertTrue(refused);

        // Mapa
        a.findViewById(R.id.map).performClick();
        Intent mapIntent = shadowOf(a).getNextStartedActivity();
        assertEquals(MapActivity.class.getName(), mapIntent.getComponent().getClassName());
        Robolectric.buildActivity(MapActivity.class, mapIntent).setup().pause().stop().destroy();

        // Přepočítat staničení (krok 20 m od 500)
        Chainage.recompute(db.project(id), pts);
        db.updatePoints(pts);
        assertEquals(520, db.points(id).get(1).chainage, 1e-9);
        c.pause().stop().destroy();
    }

    @Test
    public void settingsForEverySource() {
        for (int src = 0; src < 4; src++) {
            prefs.putInt("source", src);
            ActivityController<SettingsActivity> c = Robolectric.buildActivity(SettingsActivity.class).setup();
            c.pause().stop().destroy();
        }
    }

    @Test
    public void phoneSensorSourceStarts() throws Exception {
        prefs.putInt("source", Prefs.SRC_PHONE);
        long id = newProject("Telefon");
        Intent i = new Intent(app, MeasureActivity.class).putExtra(MeasureActivity.EXTRA_PROJECT, id);
        ActivityController<MeasureActivity> c = Robolectric.buildActivity(MeasureActivity.class, i).setup();
        run(300);
        c.pause().stop().destroy();
    }
}
