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
import android.content.Context;
import android.location.Location;
import android.location.LocationManager;
import android.net.Uri;
import android.os.Looper;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.webkit.WebResourceResponse;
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
import org.robolectric.shadows.ShadowWebView;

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
        ((android.widget.CompoundButton) a.findViewById(R.id.auto)).setChecked(true);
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

    @SuppressWarnings("unchecked")
    private static <T> T field(Object o, String name) throws Exception {
        java.lang.reflect.Field f = o.getClass().getDeclaredField(name);
        f.setAccessible(true);
        return (T) f.get(o);
    }

    private static void touch(MeasureActivity a) {
        MotionEvent e = MotionEvent.obtain(0, 0, MotionEvent.ACTION_DOWN, 100, 100, 0);
        a.dispatchTouchEvent(e);
        e.recycle();
    }

    private static void idle(long ms) {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms));
    }

    private static final int[] EXTRAS = {R.id.header, R.id.chips, R.id.info, R.id.note_row};

    private static void assertFocus(MeasureActivity a, boolean focus) {
        for (int id : EXTRAS) {
            assertEquals(a.getResources().getResourceEntryName(id), focus ? View.GONE : View.VISIBLE,
                    a.findViewById(id).getVisibility());
        }
        for (int id : new int[]{R.id.map_frame, R.id.slope, R.id.stable, R.id.record, R.id.map_focus}) {
            assertEquals(View.VISIBLE, a.findViewById(id).getVisibility()); // mapa, sklon, Uložit zůstanou
        }
        // GPS semafor na mapě jen při schovaném ovládání (jinak je nahoře)
        assertEquals(focus ? View.VISIBLE : View.GONE, a.findViewById(R.id.map_gps).getVisibility());
    }

    @Test
    public void measureMapAndFocusMode() throws Exception {
        long id = newProject("Mapa");
        Db db = Db.get(app);
        for (int k = 0; k < 3; k++) {
            Point q = new Point();
            q.projectId = id;
            q.time = System.currentTimeMillis();
            q.slope = 2.5 - k * 3;
            q.chainage = 500 + k * 20;
            q.lat = 50.08 + k * 0.0001;
            q.lon = 14.42;
            q.acc = 3;
            q.source = "DEMO";
            if (k == 1) q.note = "<b>spára</b>";
            db.insertPoint(q);
        }
        prefs.putInt("auto_hide_s", 5);
        LocationManager lm = (LocationManager) app.getSystemService(Context.LOCATION_SERVICE);
        shadowOf(lm).setProviderEnabled(LocationManager.GPS_PROVIDER, true);

        Intent i = new Intent(app, MeasureActivity.class).putExtra(MeasureActivity.EXTRA_PROJECT, id);
        ActivityController<MeasureActivity> c = Robolectric.buildActivity(MeasureActivity.class, i).setup();
        c.windowFocusChanged(true);
        MeasureActivity a = c.get();
        assertFocus(a, false);
        assertEquals("ULOŽIT BOD", ((TextView) a.findViewById(R.id.record)).getText().toString());

        // Mapa: přibalená stránka, Leaflet z aplikace, body barevně se sklonem
        LiveMap map = field(a, "map");
        assertNotNull("mapa se má vytvořit", map);
        ShadowWebView sw = shadowOf(map.web);
        assertEquals(LocalAssets.BASE, sw.getLastLoadDataWithBaseURL().baseUrl);
        assertTrue(sw.getLastLoadDataWithBaseURL().data.contains("layer(0);"));
        sw.getWebViewClient().onPageFinished(map.web, LocalAssets.BASE);
        map.setPoints(db.points(id));
        String js = sw.getLastEvaluatedJavascript();
        assertTrue(js, js.startsWith("pts([[50.0800000,14.4200000,2.50,"));
        assertTrue("popisek se sklonem: " + js, js.contains("\"2,50 %\"") && js.contains("\"-3,50 %\""));
        assertTrue("poznámka escapovaná pro HTML: " + js, js.contains("\\u0026lt;b\\u0026gt;spára"));
        assertTrue(js, js.endsWith("],3.50)"));

        // Poloha z GPS na mapu (se směrem chůze)
        Location loc = new Location(LocationManager.GPS_PROVIDER);
        loc.setLatitude(50.0805);
        loc.setLongitude(14.4201);
        loc.setAccuracy(4);
        loc.setBearing(90);
        loc.setSpeed(1.3f);
        loc.setTime(System.currentTimeMillis());
        loc.setElapsedRealtimeNanos(SystemClock.elapsedRealtimeNanos());
        shadowOf(lm).simulateLocation(loc);
        idle(50);
        assertEquals("me(50.0805000,14.4201000,4.0,90)", sw.getLastEvaluatedJavascript());

        // Leaflet se bere z aplikace (i pro protokol z unpkg.com), cizí adresy jdou normálně na internet
        WebResourceResponse r = LocalAssets.intercept(app, LocalAssets.BASE + "leaflet/leaflet.js");
        assertEquals(200, r.getStatusCode());
        try (InputStream in = r.getData()) {
            byte[] head = new byte[40];
            assertTrue(in.read(head) > 0);
            assertTrue(new String(head, StandardCharsets.UTF_8).contains("Leaflet 1.9.4"));
        }
        assertEquals(200, LocalAssets.intercept(app, "https://unpkg.com/leaflet@1.9.4/dist/leaflet.css").getStatusCode());
        assertEquals("*", LocalAssets.intercept(app, "https://unpkg.com/leaflet@1.9.4/dist/leaflet.js")
                .getResponseHeaders().get("Access-Control-Allow-Origin"));
        assertEquals(404, LocalAssets.intercept(app, LocalAssets.BASE + "leaflet/../../secret").getStatusCode());
        assertEquals(404, LocalAssets.intercept(app, LocalAssets.BASE + "cokoli").getStatusCode());
        assertEquals(null, LocalAssets.intercept(app, "https://tile.openstreetmap.org/1/0/0.png"));

        // Ručně: jen mapa, sklon a Uložit – a zpátky
        a.findViewById(R.id.map_focus).performClick();
        idle(300);
        assertFocus(a, true);
        a.findViewById(R.id.map_focus).performClick();
        idle(300);
        assertFocus(a, false);

        // Samo po 5 s bez dotyku; dotyk odpočet prodlouží
        touch(a);
        idle(4000);
        assertFocus(a, false);
        touch(a);
        idle(4000);
        assertFocus(a, false);
        idle(1500);
        assertFocus(a, true);

        // Uložit jde i se schovaným ovládáním, potvrzení se ukáže u sklonu
        run(2500);
        assertTrue("stará poloha: na mapě zpráva", sw.getLastEvaluatedJavascript().startsWith("gpsMsg("));
        loc.setElapsedRealtimeNanos(SystemClock.elapsedRealtimeNanos());
        shadowOf(lm).simulateLocation(loc);
        idle(50);
        a.findViewById(R.id.record).performClick();
        assertEquals(4, db.count(id));
        String chip = ((TextView) a.findViewById(R.id.stable)).getText().toString();
        assertTrue(chip, chip.contains("ULOŽENO · BOD 4 · "));
        assertEquals("ikona ✓ místo prvního znaku", '\uFFFC', chip.charAt(0));
        assertTrue("nový bod (s polohou) je na mapě", sw.getLastEvaluatedJavascript().contains("Bod č. 4"));

        // Zpět ovládání vrátí (Android 13+ přes OnBackInvokedCallback), obrazovku nezavře
        Object cb = field(a, "backCallback");
        assertNotNull(cb);
        ((android.window.OnBackInvokedCallback) cb).onBackInvoked();
        idle(300);
        assertFocus(a, false);
        assertEquals(null, field(a, "backCallback"));
        assertFalse(a.isFinishing());

        // Při psaní poznámky se nic neschová
        a.findViewById(R.id.note).requestFocus();
        idle(6000);
        assertFocus(a, false);
        a.findViewById(R.id.root).requestFocus();
        idle(5500);
        assertFocus(a, true);

        // Mapa vypnutá v nastavení: po návratu na obrazovku není, sklon dostane místo
        prefs.putBool("map", false);
        c.pause().stop();
        c.start().resume();
        assertEquals(View.GONE, a.findViewById(R.id.map_frame).getVisibility());
        assertEquals(View.VISIBLE, a.findViewById(R.id.focus_toggle).getVisibility()); // přepínač u sklonu
        assertEquals(null, field(a, "map"));
        assertEquals(1f, ((LinearLayout.LayoutParams) a.findViewById(R.id.value_frame).getLayoutParams()).weight, 0);
        c.pause().stop().destroy();
    }

    @Test
    public void sunAndNightModes() throws Exception {
        // Výchozí je Slunce: bílá a čistě černá, hlavní tlačítko oranžové s černým textem
        MainActivity m = Robolectric.buildActivity(MainActivity.class).setup().get();
        assertEquals(0xFFFFFFFF, m.getColor(R.color.bg));
        assertEquals(0xFF000000, m.getColor(R.color.text));
        assertEquals(0xFF000000, m.getColor(R.color.on_accent));

        // Noc: pravá černá a tlumená červená, i když telefon sám tmavý režim nemá
        prefs.putInt("theme", Prefs.THEME_NIGHT);
        long id = newProject("Noc");
        Intent i = new Intent(app, MeasureActivity.class).putExtra(MeasureActivity.EXTRA_PROJECT, id);
        ActivityController<MeasureActivity> c = Robolectric.buildActivity(MeasureActivity.class, i).setup();
        MeasureActivity a = c.get();
        assertEquals(0xFF000000, a.getColor(R.color.bg));
        assertEquals(0xFFE8673C, a.getColor(R.color.text));
        run(2500);
        TextView stable = a.findViewById(R.id.stable);
        int bg = stable.getBackgroundTintList().getDefaultColor();
        assertTrue("semafor v noci tlumený: " + Integer.toHexString(bg),
                bg == 0xFF0B3A10 || bg == 0xFF3A2A00 || bg == 0xFF4A0600);
        TextView slope = a.findViewById(R.id.slope);
        assertTrue("místo pro nejširší hodnotu", slope.getMinWidth() > 0);
        assertEquals(android.view.Gravity.END, slope.getGravity() & android.view.Gravity.RELATIVE_HORIZONTAL_GRAVITY_MASK);

        // Jedno klepnutí přepne na Slunce
        a.findViewById(R.id.theme_toggle).performClick();
        assertEquals(Prefs.THEME_SUN, prefs.themeMode());
        shadowOf(Looper.getMainLooper()).idle(); // obrazovka se vytvoří znovu v novém režimu
        MeasureActivity sun = c.get();
        assertTrue("obrazovka se má vytvořit znovu", sun != a);
        assertEquals(0xFFFFFFFF, sun.getColor(R.color.bg));
        c.pause().stop().destroy();

        // Podle telefonu: Robolectric má světlý režim
        prefs.putInt("theme", Prefs.THEME_AUTO);
        SettingsActivity st = Robolectric.buildActivity(SettingsActivity.class).setup().get();
        assertEquals(0xFFFFFFFF, st.getColor(R.color.bg));
    }

    @Test
    public void voiceAndGpsAccuracy() throws Exception {
        assertEquals("2 cm", MeasureActivity.accuracy(0.02f));
        assertEquals("3,2 m", MeasureActivity.accuracy(3.24f));
        assertEquals("12 m", MeasureActivity.accuracy(12.3f));

        prefs.putBool("voice", true);
        org.robolectric.shadows.ShadowTextToSpeech.addLanguageAvailability(new java.util.Locale("cs", "CZ"));
        long id = newProject("Hlas");
        Intent i = new Intent(app, MeasureActivity.class).putExtra(MeasureActivity.EXTRA_PROJECT, id);
        ActivityController<MeasureActivity> c = Robolectric.buildActivity(MeasureActivity.class, i).setup();
        MeasureActivity a = c.get();
        android.speech.tts.TextToSpeech tts =
                org.robolectric.shadows.ShadowTextToSpeech.getLastTextToSpeechInstance();
        assertNotNull("hlas se má zapnout", tts);
        shadowOf(tts).getOnInitListener().onInit(android.speech.tts.TextToSpeech.SUCCESS);
        run(2500);
        a.findViewById(R.id.record).performClick();
        String said = shadowOf(tts).getLastSpokenText();
        assertNotNull(said);
        assertTrue(said, said.startsWith("Bod 1. ") && said.contains(" procenta, "));
        assertFalse("bez šipek: " + said, said.contains("↘") || said.contains("↙"));
        c.pause().stop();
        assertTrue("hlas se po odchodu vypne", shadowOf(tts).isShutdown());
        c.destroy();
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
