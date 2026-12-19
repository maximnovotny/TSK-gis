package cz.pudorys;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.app.Application;
import android.content.Intent;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import org.json.JSONObject;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

/** Obrazovky a postupy: měření místnosti s ukázkovým DISTEM, zpět, export, AR tvar, podlaží, mapa. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class AppTest {
    private Application app;
    private Store store;

    @Before
    public void setUp() {
        app = RuntimeEnvironment.getApplication();
        store = new Store(app);
        Disto.reset();
        shadowOf(app).grantPermissions(BaseActivity.bluetoothPermissions());
    }

    @After
    public void tearDown() {
        Disto.reset();
    }

    private static void idle() {
        shadowOf(Looper.getMainLooper()).idle();
    }

    private static List<TextView> texts(View v) {
        List<TextView> out = new ArrayList<>();
        if (v instanceof TextView) out.add((TextView) v);
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) out.addAll(texts(g.getChildAt(i)));
        }
        return out;
    }

    private static TextView text(View root, String s) {
        for (TextView t : texts(root)) if (t.getText().toString().equals(s)) return t;
        return null;
    }

    private static boolean contains(View root, String s) {
        for (TextView t : texts(root)) if (t.getText().toString().contains(s)) return true;
        return false;
    }

    private Project newProject(Room r) {
        Project p = new Project();
        p.name = "Test";
        Project.Floor f = new Project.Floor();
        f.rooms.add(r);
        p.floors.add(f);
        store.save(p);
        return p;
    }

    @Test
    public void firstLaunchShowsSampleApartment() {
        ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class).setup();
        idle();
        View root = c.get().getWindow().getDecorView();
        assertTrue(contains(root, "Ukázka – byt 2+kk"));
        assertTrue(contains(root, "4 místnosti"));
        assertTrue(contains(root, "Vybrat DISTO"));
        assertEquals(1, store.list().size());
        // Podruhé se ukázka nepřidá.
        Robolectric.buildActivity(MainActivity.class).setup();
        assertEquals(1, store.list().size());
        c.pause().stop().destroy();
    }

    @Test
    public void sampleApartmentIsConsistent() {
        Project p = Sample.create();
        Project.Floor f = p.floors.get(0);
        Map<String, Solver.Solution> s = Floors.solve(f);
        Room living = f.rooms.get(0);
        Solver.Solution ls = s.get(living.id);
        assertTrue(ls.complete());
        assertEquals(0, ls.quality());
        assertEquals(6.2 * 5.4 - 2.3 * 2.4, ls.area, 0.05);
        Room bed = f.rooms.get(2);
        assertEquals(Solver.COMPUTED, s.get(bed.id).state[3]);
        // Místnosti se nepřekrývají a dělí je příčka 15 cm.
        Room bath = f.rooms.get(1);
        double[] snap = Floors.snap(f, s, bath, 0.3);
        assertEquals(0, snap[0], 0.01);
        assertEquals(0, snap[1], 0.01);
    }

    @Test
    public void measuringWithDemoDistoWalksAroundTheRoom() {
        new Prefs(app).setDisto(Disto.DEMO, "", "");
        Room r = Room.rectangle("Pokoj", 4, 3);
        Project p = newProject(r);
        ActivityController<RoomActivity> c = Robolectric.buildActivity(RoomActivity.class,
                RoomActivity.open(app, p, r, false)).setup();
        idle();
        RoomActivity a = c.get();
        View root = a.getWindow().getDecorView();
        assertTrue(contains(root, "Stěna A–B"));
        Disto d = Disto.get(app);
        assertEquals(Disto.READY, d.state);
        assertTrue(d.canTrigger());

        // Míry přicházejí z DISTA a zapisují se stěnu po stěně, pak výška.
        for (double v : new double[]{4.215, 3.118, 4.213, 3.121, 2.615}) {
            d.deliver(v, Double.NaN);
            idle();
        }
        Room saved = store.load(p.id).room(r.id);
        assertEquals(4.215, saved.corner(0).len, 1e-9);
        assertEquals(3.118, saved.corner(1).len, 1e-9);
        assertEquals(3.121, saved.corner(3).len, 1e-9);
        assertEquals(2.615, saved.height, 1e-9);
        // První míra přizpůsobila náčrt (4 m → 4,215 m), ať nevypadá zdeformovaně.
        assertEquals(4.215, saved.sketchLen(0), 1e-6);
        Solver.Solution s = Solver.solve(saved);
        assertTrue(s.complete());
        assertEquals(4.214 * 3.1195, s.area, 0.02);
        assertTrue(contains(root, "Obrys sedí"));

        // ZPĚT vrátí výšku.
        TextView undo = text(root, "Zpět");
        assertNotNull(undo);
        undo.performClick();
        idle();
        assertTrue(Double.isNaN(store.load(p.id).room(r.id).height));
        c.pause().stop().destroy();
    }

    @Test
    public void measureButtonTriggersDemoDisto() {
        new Prefs(app).setDisto(Disto.DEMO, "", "");
        Room r = Room.rectangle("Pokoj", 4, 3);
        Project p = newProject(r);
        ActivityController<RoomActivity> c = Robolectric.buildActivity(RoomActivity.class,
                RoomActivity.open(app, p, r, false)).setup();
        idle();
        View root = c.get().getWindow().getDecorView();
        text(root, "Změřit").performClick();
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(500));
        Room saved = store.load(p.id).room(r.id);
        assertTrue(saved.corner(0).measured());
        assertEquals(4.0, saved.corner(0).len, 0.003);
        assertTrue(contains(root, "Stěna B–C"));
        c.pause().stop().destroy();
    }

    @Test
    public void unfinishedDrawingIsDiscarded() {
        Room r = new Room();
        r.name = "Kreslená";
        Project p = newProject(r);
        ActivityController<RoomActivity> c = Robolectric.buildActivity(RoomActivity.class,
                RoomActivity.open(app, p, r, true)).setup();
        idle();
        assertTrue(contains(c.get().getWindow().getDecorView(), "Ťukněte do místa prvního rohu"));
        c.get().finish();
        c.pause().stop().destroy();
        assertTrue(store.load(p.id).floors.get(0).rooms.isEmpty());
    }

    @Test
    public void advisorSuggestsNextSteps() {
        Room r = Room.rectangle("P", 4, 3);
        Solver.Solution s = Solver.solve(r);
        assertTrue(((String) Advisor.hint(r, s)[0]).contains("rohu A"));
        Advisor.Target t = Advisor.Target.wall(0);
        Advisor.apply(r, t, 4.0, Room.SRC_DISTO);
        s = Solver.solve(r);
        Advisor.Target n = Advisor.next(r, s, t);
        assertEquals(Advisor.Target.WALL, n.kind);
        assertEquals(1, n.index);
        for (int i = 1; i < 4; i++) r.corner(i).len = r.sketchLen(i);
        r.corner(2).len += 0.02; // obrys nesedí o 2 cm
        s = Solver.solve(r);
        n = Advisor.next(r, s, Advisor.Target.wall(3));
        assertEquals(Advisor.Target.HEIGHT, n.kind);
        r.height = 2.6;
        n = Advisor.next(r, s, Advisor.Target.height());
        assertEquals(Advisor.Target.DIAG, n.kind);
        assertEquals(0, n.a);
        assertEquals(2, n.b);
        assertTrue(((String) Advisor.hint(r, s)[0]).contains("úhlopříčku"));
        Advisor.apply(r, n, Math.hypot(4, 3), Room.SRC_DISTO);
        assertEquals(1, r.diags.size());
    }

    @Test
    public void openingsGetMeasuredInSteps() {
        Room r = Room.rectangle("P", 4, 3);
        r.openings.add(new Room.Opening(Room.WINDOW, 1));
        Advisor.Target t = Advisor.Target.opening(0, Advisor.Target.O_WIDTH);
        Advisor.apply(r, t, 1.45, Room.SRC_DISTO);
        t = Advisor.next(r, null, t);
        assertEquals(Advisor.Target.O_HEIGHT, t.part);
        Advisor.apply(r, t, 1.5, Room.SRC_DISTO);
        t = Advisor.next(r, null, t);
        assertEquals(Advisor.Target.O_SILL, t.part);
        Advisor.apply(r, t, 0.85, Room.SRC_DISTO);
        Room.Opening o = r.openings.get(0);
        assertEquals(1.45, o.width, 1e-9);
        assertEquals(0.85, o.sill, 1e-9);
        Metrics m = Metrics.of(r, Solver.solve(r));
        assertEquals(1.45 * 1.5, m.openings, 1e-9);
        assertEquals(1, m.windows);
    }

    @Test
    public void exportWritesDxfAndCsv() throws Exception {
        Project p = Sample.create();
        List<File> files = Export.write(app, p, false, true, true);
        assertEquals(2, files.size());
        String dxf = new String(Files.readAllBytes(files.get(0).toPath()), StandardCharsets.ISO_8859_1);
        assertTrue(dxf.contains("AC1009"));
        assertTrue(dxf.contains("MISTNOSTI"));
        assertTrue(dxf.contains("Lo\\U+017Enice")); // „Ložnice“ v R12
        assertTrue(dxf.trim().endsWith("EOF"));
        assertEquals(4, dxf.split("\nPOLYLINE\n", -1).length - 1);
        // Ložnice 3,7 m = 3700 mm (od náčrtu se míra liší jen šumem).
        assertTrue(dxf.contains("\n3703\n") || dxf.contains("\n3702\n") || dxf.contains("\n3701\n"));
        String csv = new String(Files.readAllBytes(files.get(1).toPath()), StandardCharsets.UTF_8);
        assertTrue(csv.startsWith("\uFEFFProjekt;Ukázka – byt 2+kk"));
        assertTrue(csv.contains("3. NP;Koupelna;4,84;"));
        assertTrue(csv.contains(";Ložnice;D–A;"));
        assertTrue(csv.contains("dopočteno"));
        assertEquals("Ukazka_byt_2_kk", Export.safe(p.name));
    }

    @Test
    public void arCornersBecomeRoomWithArMeasures() {
        // Obdélník 4 × 3 m zaměřený po směru hodin (z pohledu shora), natočený o 30°.
        double a = Math.toRadians(30);
        double[][] pl = {{0, 0}, {0, 3}, {4, 3}, {4, 0}};
        List<float[]> pts = new ArrayList<>();
        for (double[] q : pl) {
            double x = q[0] * Math.cos(a) - q[1] * Math.sin(a) + 1.5, y = q[0] * Math.sin(a) + q[1] * Math.cos(a) - 2;
            pts.add(new float[]{(float) x, -1.4f, (float) -y});
        }
        Room r = ArShape.toRoom(pts, "AR");
        assertEquals(4, r.size());
        assertTrue(r.sketchSignedArea() > 0);
        assertEquals(12, r.sketchSignedArea(), 0.01);
        double[] lens = new double[4];
        for (int i = 0; i < 4; i++) {
            assertEquals(Room.SRC_AR, r.corner(i).src);
            assertEquals(Room.ANG_AR, r.corner(i).angKind);
            lens[i] = r.corner(i).len;
        }
        Arrays.sort(lens);
        assertEquals(3, lens[0], 0.002);
        assertEquals(4, lens[3], 0.002);
        Solver.Solution s = Solver.solve(r);
        assertEquals(Solver.AR, s.state[0]);
        assertEquals(12, s.area, 0.02);
        // DISTO pak míru zpřesní a nahradí.
        Advisor.Target t = Advisor.next(r, s, Advisor.Target.wall(r.size() - 1));
        assertEquals(Advisor.Target.WALL, t.kind);
        assertEquals(0, t.index);
    }

    @Test
    public void roomSnapsToNeighbourWithPartition() {
        Project.Floor f = new Project.Floor();
        f.wall = 0.15;
        Room a = Room.rectangle("A", 4, 3);
        Room b = Room.rectangle("B", 3, 3);
        b.px = 4.32; // mezera 32 cm, posunutá o 7 cm nahoru
        b.py = 0.07;
        f.rooms.add(a);
        f.rooms.add(b);
        Map<String, Solver.Solution> s = Floors.solve(f);
        double[] d = Floors.snap(f, s, b, 0.3);
        assertEquals(-0.17, d[0], 1e-6);
        assertEquals(-0.07, d[1], 1e-6);
        // Nová místnost se postaví vedle.
        Room c = Room.rectangle("C", 2, 2);
        f.rooms.add(c);
        Floors.placeNew(f, c);
        assertEquals(4.32 + 3 + 0.15, c.px, 1e-6);
    }

    @Test
    public void projectScreenListsRoomsAndTotals() {
        Project p = Sample.create();
        store.save(p);
        ActivityController<ProjectActivity> c = Robolectric.buildActivity(ProjectActivity.class,
                new Intent(app, ProjectActivity.class).putExtra(ProjectActivity.EXTRA_PROJECT, p.id)).setup();
        idle();
        View root = c.get().getWindow().getDecorView();
        assertTrue(contains(root, "Koupelna"));
        assertTrue(contains(root, "4 místnosti · 3. NP"));
        assertTrue(contains(root, "4/4\u00A0stěn změřeno"));
        assertTrue(contains(root, "Ukázková 12, Praha"));
        c.pause().stop().destroy();
    }

    @Test
    public void floorScreenRotatesRoomAroundItsCentre() {
        Project p = Sample.create();
        store.save(p);
        Project.Floor f = p.floors.get(0);
        ActivityController<FloorActivity> c = Robolectric.buildActivity(FloorActivity.class,
                new Intent(app, FloorActivity.class).putExtra(FloorActivity.EXTRA_PROJECT, p.id)
                        .putExtra(FloorActivity.EXTRA_FLOOR, f.id)).setup();
        idle();
        View root = c.get().getWindow().getDecorView();
        text(root, "↺ 90°").performClick();
        Room living = store.load(p.id).floors.get(0).rooms.get(0);
        assertEquals(90, living.rot, 1e-9);
        c.pause().stop().destroy();
    }

    @Test
    public void mapDataHasFootprintAroundCentre() throws Exception {
        Project p = Sample.create();
        p.lat = 50.08;
        p.lon = 14.42;
        p.bearing = 15;
        JSONObject j = MapActivity.projectJson(p);
        assertEquals(4, j.getJSONArray("rooms").length());
        assertEquals(50.08, j.getDouble("lat"), 1e-9);
        double sx = 0;
        int n = 0;
        for (int i = 0; i < 4; i++) {
            org.json.JSONArray pts = j.getJSONArray("rooms").getJSONObject(i).getJSONArray("pts");
            for (int k = 0; k < pts.length(); k++) {
                sx += pts.getJSONArray(k).getDouble(0);
                n++;
            }
        }
        assertTrue(Math.abs(sx / n) < 2); // kolem středu půdorysu
        store.save(p);
        ActivityController<MapActivity> c = Robolectric.buildActivity(MapActivity.class,
                new Intent(app, MapActivity.class).putExtra(MapActivity.EXTRA_PROJECT, p.id)).setup();
        idle();
        assertTrue(contains(c.get().getWindow().getDecorView(), "Natočení 15°"));
        c.pause().stop().destroy();
    }

    @Test
    public void sameReadingTwiceIsUsedOnceAndLogged() {
        Disto d = Disto.get(app);
        List<Double> got = new ArrayList<>();
        Disto.Listener l = new Disto.Listener() {
            @Override
            public void onDistance(double meters, double angle) {
                got.add(meters);
            }

            @Override
            public void onDistoState() {
            }
        };
        d.attach(l);
        d.deliverFromDevice(4.944, Double.NaN, "z DISTA");
        d.deliverFromDevice(4.944, Double.NaN, "z DISTA"); // D8 poslal znovu tlačítkem Bluetooth
        d.deliverFromDevice(3.120, Double.NaN, "z DISTA");
        assertEquals(Arrays.asList(4.944, 3.120), got);
        String log = d.logText();
        assertTrue(log, log.contains("4,944 m přišla znovu – nepoužita"));
        assertTrue(log, log.contains("Míra 3,120 m (z DISTA)"));
        d.detach(l);
    }

    @Test
    public void distoPickerOffersDemoAndPairedDevices() {
        ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class).setup();
        idle();
        DistoPicker.open(c.get(), null);
        idle();
        android.app.Dialog d = org.robolectric.shadows.ShadowDialog.getLatestDialog();
        assertNotNull(d);
        View root = d.getWindow().getDecorView();
        TextView demo = text(root, "Ukázkové DISTO");
        assertNotNull(demo);
        assertTrue(contains(root, "PIN, bývá 0000"));
        ((View) demo.getParent().getParent()).performClick();
        idle();
        assertEquals(Disto.DEMO, new Prefs(app).distoType());
        assertFalse(d.isShowing());
        c.pause().stop().destroy();
    }

    // ------------------------------------------------------------------ 3D

    /** Objem uzavřené plochy (věta o divergenci): sedí jen u uzavřených, ven otočených těles. */
    private static double volume(List<Model3D.Part> parts) {
        double v = 0;
        for (Model3D.Part part : parts) {
            for (Model3D.Face f : part.faces) {
                double[] q = f.p;
                for (int i = 1; i + 1 < f.size(); i++) {
                    int a = 0, b = 3 * i, c = 3 * (i + 1);
                    v += (q[a] * (q[b + 1] * q[c + 2] - q[b + 2] * q[c + 1])
                            - q[a + 1] * (q[b] * q[c + 2] - q[b + 2] * q[c])
                            + q[a + 2] * (q[b] * q[c + 1] - q[b + 1] * q[c])) / 6;
                }
            }
        }
        return v;
    }

    private static double shoelace(double[] x, double[] y) {
        double a = 0;
        for (int i = 0; i < x.length; i++) {
            int j = (i + 1) % x.length;
            a += x[i] * y[j] - x[j] * y[i];
        }
        return Math.abs(a) / 2;
    }

    @Test
    public void model3dSolidsAreClosedAndHaveRightVolume() {
        Room r = Room.rectangle("Pokoj", 4, 3);
        r.height = 2.5;
        Room.Opening win = new Room.Opening(Room.WINDOW, 0);  // 1,2 × 1,5, parapet 0,9
        Room.Opening door = new Room.Opening(Room.DOOR, 2);   // 0,8 × 1,97
        r.openings.add(win);
        r.openings.add(door);
        Project p = newProject(r);
        Project.Floor f = p.floors.get(0);
        Model3D m = Model3D.of(f, Floors.solve(f), null);
        Model3D.Plan pl = m.plans.get(0);
        double t = f.wall / 2, h = 2.5;
        double inner = pl.area(), outer = shoelace(pl.ox, pl.oy);
        assertEquals(12, inner, 0.05);
        assertEquals((4 + 2 * t) * (3 + 2 * t), outer, 0.05); // stěny ven o půl příčky, rohy zkosené
        double expected = (outer - inner) * h            // stěny
                - 1.2 * 1.5 * t - 0.8 * 1.97 * t         // otvory
                + 1.2 * 1.5 * Model3D.GLASS              // sklo
                + 0.8 * Model3D.LEAF * (1.97 - 0.01)     // křídlo dveří
                + outer * Model3D.SLAB;                  // deska podlahy
        assertEquals(expected, volume(m.solids()), 1e-6);
    }

    @Test
    public void model3dCutsFrontWallsAndDrawsBackToFront() {
        Room r = Room.rectangle("Pokoj", 4, 3);
        r.height = 2.5;
        Project p = newProject(r);
        Project.Floor f = p.floors.get(0);
        Model3D m = Model3D.of(f, Floors.solve(f), null);
        Model3D.Plan pl = m.plans.get(0);
        // Kamera jižně od místnosti: jižní stěna (A–B) se sníží, severní zůstane celá.
        assertEquals(Model3D.LOW, Model3D.wallTop(pl, 0, Model3D.WALLS_OPEN, 2, -10), 1e-9);
        assertEquals(2.5, Model3D.wallTop(pl, 2, Model3D.WALLS_OPEN, 2, -10), 1e-9);
        assertEquals(2.5, Model3D.wallTop(pl, 0, Model3D.WALLS_FULL, 2, -10), 1e-9);
        assertEquals(Model3D.SECTION, Model3D.wallTop(pl, 0, Model3D.WALLS_SECTION, 2, -10), 1e-9);
        // Malířův algoritmus: severní stěna se kreslí před jižní.
        List<Model3D.Part> parts = m.parts(Model3D.WALLS_FULL, 2, -10);
        List<Model3D.Part> order = Model3D.order(parts, 2, -10);
        int south = -1, north = -1;
        for (int i = 0; i < order.size(); i++) {
            Model3D.Part q = order.get(i);
            double my = (q.ay + q.by) / 2;
            if (my < 0) south = i;
            if (my > 3) north = i;
        }
        assertTrue("sever " + north + " před jihem " + south, north >= 0 && south > north);
    }

    @Test
    public void objExportHasRoomsMaterialsAndYUp() throws Exception {
        Project p = Sample.create();
        store.save(p);
        List<File> files = Export.write(app, p, false, false, false, true);
        assertEquals(2, files.size());
        String obj = new String(Files.readAllBytes(files.get(0).toPath()), StandardCharsets.UTF_8);
        String mtl = new String(Files.readAllBytes(files.get(1).toPath()), StandardCharsets.UTF_8);
        assertTrue(obj.contains("mtllib " + files.get(1).getName()));
        assertTrue(obj, obj.contains("o 3_NP_Loznice_steny"));
        assertTrue(obj.contains("o 3_NP_Koupelna_dvere"));
        assertTrue(obj.contains("_okna\nusemtl sklo"));
        assertTrue(mtl.contains("newmtl sklo"));
        double maxY = 0;
        int verts = 0, refs = 0;
        for (String line : obj.split("\n")) {
            if (line.startsWith("v ")) {
                verts++;
                maxY = Math.max(maxY, Double.parseDouble(line.split(" ")[2]));
            } else if (line.startsWith("f ")) {
                refs += line.split(" ").length - 1;
            }
        }
        assertEquals(verts, refs);
        assertEquals(2.62, maxY, 1e-6); // nejvyšší místnost, osa Y nahoru
    }

    @Test
    public void model3dScreenSelectsRoomByTap() {
        Project p = Sample.create();
        store.save(p);
        Project.Floor f = p.floors.get(0);
        ActivityController<Model3DActivity> c = Robolectric.buildActivity(Model3DActivity.class,
                Model3DActivity.open(app, p, f, null)).setup();
        idle();
        Model3DActivity a = c.get();
        View root = a.getWindow().getDecorView();
        assertTrue(contains(root, "3D · 3. NP"));
        View3D v = null;
        for (View x : all(root)) if (x instanceof View3D) v = (View3D) x;
        assertNotNull(v);
        v.layout(0, 0, 1080, 1600);
        android.graphics.Bitmap bm = android.graphics.Bitmap.createBitmap(1080, 1600,
                android.graphics.Bitmap.Config.ARGB_8888);
        v.draw(new android.graphics.Canvas(bm));
        Model3D.Plan bed = v.r.model.plans.get(2);
        assertEquals("Ložnice", bed.room.name);
        float[] q = v.r.project(bed.lx, bed.ly, bed.z);
        assertNotNull(q);
        Model3D.Plan hit = v.r.planAt(q[0], q[1]);
        assertNotNull(hit);
        assertEquals("Ložnice", hit.room.name);
        v.listener.onRoom(hit.room);
        assertTrue(contains(root, "Ložnice · 15,17 m² · výška 2,62 m"));
        c.pause().stop().destroy();
    }

    private static List<View> all(View v) {
        List<View> out = new ArrayList<>();
        out.add(v);
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) out.addAll(all(g.getChildAt(i)));
        }
        return out;
    }
}
