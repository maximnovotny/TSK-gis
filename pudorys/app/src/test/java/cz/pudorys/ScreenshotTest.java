package cz.pudorys;

import static org.robolectric.Shadows.shadowOf;

import android.app.Activity;
import android.app.Application;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.os.Looper;
import android.view.View;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowDialog;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.List;

/** Náhledy obrazovek do app/build/screens. Nic netestuje, jen kreslí. */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 34, qualifiers = "w411dp-h891dp-xxhdpi")
public class ScreenshotTest {
    private static final File DIR = new File("build/screens");

    private static void save(View v, String name) throws Exception {
        Bitmap b = Bitmap.createBitmap(v.getWidth(), v.getHeight(), Bitmap.Config.ARGB_8888);
        b.eraseColor(Color.WHITE);
        v.draw(new Canvas(b));
        //noinspection ResultOfMethodCallIgnored
        DIR.mkdirs();
        try (FileOutputStream os = new FileOutputStream(new File(DIR, name + ".png"))) {
            b.compress(Bitmap.CompressFormat.PNG, 100, os);
        }
    }

    private static void shot(Activity a, String name) throws Exception {
        shadowOf(Looper.getMainLooper()).idle();
        View d = a.getWindow().getDecorView();
        d.measure(View.MeasureSpec.makeMeasureSpec(d.getWidth(), View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(d.getHeight(), View.MeasureSpec.EXACTLY));
        d.layout(0, 0, d.getWidth(), d.getHeight());
        save(d, name);
    }

    private static void dialog(String name) throws Exception {
        shadowOf(Looper.getMainLooper()).idle();
        android.app.Dialog dl = ShadowDialog.getLatestDialog();
        save(dl.getWindow().getDecorView(), name);
        dl.dismiss();
    }

    private static <T extends View> T find(View v, Class<T> type) {
        if (type.isInstance(v)) return type.cast(v);
        if (v instanceof android.view.ViewGroup) {
            android.view.ViewGroup g = (android.view.ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                T t = find(g.getChildAt(i), type);
                if (t != null) return t;
            }
        }
        return null;
    }

    @Test
    public void screens() throws Exception {
        Application app = RuntimeEnvironment.getApplication();
        Disto.reset();
        new Prefs(app).setDisto(Disto.DEMO, "", "");
        Activity main = Robolectric.buildActivity(MainActivity.class).setup().get();
        Store store = new Store(app);
        Project p = store.list().get(0);
        p.lat = 50.0755;
        p.lon = 14.4378;
        store.save(p);
        Project second = new Project();
        second.name = "Kancelář Brno";
        second.address = "Ukázková 5, Brno";
        Project.Floor f2 = new Project.Floor();
        f2.name = "2. NP";
        Room k1 = Room.rectangle("Kancelář", 5.2, 4.1);
        k1.corner(0).len = 5.204;
        f2.rooms.add(k1);
        Room k2 = Room.bevel("Zasedačka", 4.5, 3.8, 1.1);
        k2.px = 5.35;
        f2.rooms.add(k2);
        second.floors.add(f2);
        store.save(second);
        main = Robolectric.buildActivity(MainActivity.class).setup().get();
        shot(main, "1_projekty");

        Activity proj = Robolectric.buildActivity(ProjectActivity.class,
                new Intent(app, ProjectActivity.class).putExtra(ProjectActivity.EXTRA_PROJECT, p.id)).setup().get();
        shot(proj, "2_projekt");

        // Ložnice: tři stěny změřené, čtvrtá dopočtená.
        Room bed = p.floors.get(0).rooms.get(2);
        RoomActivity ra = Robolectric.buildActivity(RoomActivity.class, RoomActivity.open(app, p, bed, false))
                .setup().get();
        shot(ra, "3_mistnost");

        // Obývák v L: všechno změřené, otvory.
        Room living = p.floors.get(0).rooms.get(0);
        RoomActivity rl = Robolectric.buildActivity(RoomActivity.class, RoomActivity.open(app, p, living, false))
                .setup().get();
        shot(rl, "4_obyvak");

        // Nová místnost uprostřed měření: dvě stěny, zbytek odhad.
        Project.Floor f = p.floors.get(0);
        Room fresh = Room.lShape("Pracovna", 4.6, 3.9, 1.6, 1.4);
        f.rooms.add(fresh);
        store.save(p);
        RoomActivity rf = Robolectric.buildActivity(RoomActivity.class, RoomActivity.open(app, p, fresh, false))
                .setup().get();
        Disto.get(app).deliver(4.732, Double.NaN);
        Disto.get(app).deliver(2.507, Double.NaN);
        shot(rf, "5_mereni");
        f.rooms.remove(fresh);
        store.save(p);

        Activity floor = Robolectric.buildActivity(FloorActivity.class,
                new Intent(app, FloorActivity.class).putExtra(FloorActivity.EXTRA_PROJECT, p.id)
                        .putExtra(FloorActivity.EXTRA_FLOOR, f.id)).setup().get();
        shot(floor, "6_podlazi");

        // 3D: celé podlaží s vybranou ložnicí, pak samotná ložnice s kótami.
        Activity m3 = Robolectric.buildActivity(Model3DActivity.class,
                Model3DActivity.open(app, p, f, null)).setup().get();
        View3D v3 = find(m3.getWindow().getDecorView(), View3D.class);
        if (v3 != null && v3.listener != null) v3.listener.onRoom(bed);
        shot(m3, "9_3d_podlazi");
        Activity m4 = Robolectric.buildActivity(Model3DActivity.class,
                Model3DActivity.open(app, p, f, bed)).setup().get();
        shot(m4, "10_3d_mistnost");

        Dialogs.newRoom(proj, "Pracovna", true, (n, s) -> { });
        dialog("7_nova_mistnost");

        shadowOf(app).grantPermissions(BaseActivity.bluetoothPermissions());
        DistoPicker.open((BaseActivity) main, null);
        dialog("8_disto");

        // 3D strana PDF tak, jak ji kreslí Export (PdfDocument v Robolectricu nejde).
        Render3D pr = new Render3D(app, 0.62f);
        pr.background = Color.WHITE;
        pr.model = Model3D.of(f, Floors.solve(f), null);
        pr.fit();
        int pw = 515, ph = 690;
        Bitmap pb = Bitmap.createBitmap(pw * 2, ph * 2, Bitmap.Config.ARGB_8888);
        pb.eraseColor(Color.WHITE);
        Canvas pc = new Canvas(pb);
        pc.scale(2, 2);
        pr.draw(pc, pw, ph);
        try (FileOutputStream os = new FileOutputStream(new File(DIR, "pdf_3d.png"))) {
            pb.compress(Bitmap.CompressFormat.PNG, 100, os);
        }

        // Výstup PDF (převede se na obrázky mimo test).
        try {
            List<File> files = Export.write(app, store.load(p.id), true, true, false);
            for (File x : files) {
                Files.copy(x.toPath(), new File(DIR, x.getName()).toPath(), StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (Throwable t) {
            System.out.println("PDF v Robolectricu nejde: " + t);
        }
    }
}
