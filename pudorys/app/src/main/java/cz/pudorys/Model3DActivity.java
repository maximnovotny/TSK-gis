package cz.pudorys;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.Bundle;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/** 3D model místnosti nebo celého podlaží: otáčení, odkrytí stěn, kóty, sdílení obrázku a OBJ. */
public final class Model3DActivity extends BaseActivity {
    static final String EXTRA_PROJECT = "project", EXTRA_FLOOR = "floor", EXTRA_ROOM = "room";
    static final String[] WALL_MODES = {"Odkrýt přední", "Celé stěny", "Řez 1 m"};

    private Store store;
    private Project project;
    private Project.Floor floor;
    private Room room;
    private Model3D model;
    private Map<String, Solver.Solution> sols;
    private View3D view;
    private TextView info, topBtn;
    private final TextView[] modeChips = new TextView[WALL_MODES.length];
    private TextView dimsChip;
    private boolean top;

    static android.content.Intent open(android.content.Context c, Project p, Project.Floor f, Room r) {
        android.content.Intent i = new android.content.Intent(c, Model3DActivity.class)
                .putExtra(EXTRA_PROJECT, p.id).putExtra(EXTRA_FLOOR, f.id);
        if (r != null) i.putExtra(EXTRA_ROOM, r.id);
        return i;
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        store = new Store(this);
        project = store.load(getIntent().getStringExtra(EXTRA_PROJECT));
        floor = project == null ? null : project.floor(getIntent().getStringExtra(EXTRA_FLOOR));
        String roomId = getIntent().getStringExtra(EXTRA_ROOM);
        if (floor == null) {
            finish();
            return;
        }
        room = roomId == null ? null : floor.room(roomId);
        sols = Floors.solve(floor);
        model = Model3D.of(floor, sols, room == null ? null : room.id);
        if (model.plans.isEmpty()) {
            Ui.toast(this, "Nejdřív zakreslete místnost");
            finish();
            return;
        }

        LinearLayout root = Ui.column(this);
        Ui.Bar bar = new Ui.Bar(this, "3D · " + (room != null ? room.name : floor.name), true);
        bar.sub(room != null ? floor.name + " · " + project.name : project.name);
        bar.action(R.drawable.ic_fit, "Výchozí pohled", v -> {
            top = false;
            topBtn.setText("Shora");
            view.reset();
        });
        bar.action(R.drawable.ic_share, "Sdílet", v -> share());
        root.addView(bar.view);

        info = Ui.text(this, "", 14, getColor(R.color.ink), false);
        info.setBackgroundColor(getColor(R.color.card));
        info.setPadding(Ui.dp(this, 16), Ui.dp(this, 10), Ui.dp(this, 16), Ui.dp(this, 10));
        root.addView(info);

        view = new View3D(this);
        view.setModel(model);
        if (room != null) view.r.selected = null;
        view.listener = new View3D.Listener() {
            @Override
            public void onRoom(Room r) {
                if (room != null) return; // jedna místnost: nic k vybírání
                view.r.selected = r == null ? null : r.id;
                view.invalidate();
                updateInfo();
            }

            @Override
            public void onOpen(Room r) {
                startActivity(RoomActivity.open(Model3DActivity.this, project, r, false));
            }
        };
        root.addView(view, new LinearLayout.LayoutParams(-1, 0, 1));

        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        hs.setBackgroundColor(getColor(R.color.card));
        LinearLayout chips = Ui.row(this);
        int p = Ui.dp(this, 12);
        chips.setPadding(p, Ui.dp(this, 8), p, Ui.dp(this, 8));
        for (int i = 0; i < WALL_MODES.length; i++) {
            int mode = i;
            modeChips[i] = Ui.chip(this, WALL_MODES[i]);
            modeChips[i].setOnClickListener(v -> {
                view.r.walls = mode;
                updateChips();
                view.invalidate();
            });
            chips.addView(modeChips[i]);
        }
        dimsChip = Ui.chip(this, "Kóty");
        dimsChip.setOnClickListener(v -> {
            view.r.dims = !view.r.dims;
            updateChips();
            view.invalidate();
        });
        chips.addView(dimsChip);
        hs.addView(chips);
        root.addView(hs);

        LinearLayout deck = Ui.deckRow(this);
        topBtn = Ui.deck(this, "Shora", false);
        topBtn.setOnClickListener(v -> {
            top = !top;
            topBtn.setText(top ? "Šikmo" : "Shora");
            view.top(top);
        });
        TextView share = Ui.deck(this, "Sdílet", true);
        share.setOnClickListener(v -> share());
        deck.addView(topBtn);
        deck.addView(share);
        root.addView(deck);
        setContentView(root);
        Ui.edgeToEdge(this, root, bar.view, deck);
        view.r.dims = room != null;
        updateChips();
        updateInfo();
    }

    private void updateChips() {
        for (int i = 0; i < modeChips.length; i++) modeChips[i].setSelected(view.r.walls == i);
        dimsChip.setSelected(view.r.dims);
    }

    private void updateInfo() {
        Room r = room != null ? room : view.r.selected == null ? null : floor.room(view.r.selected);
        if (r == null) {
            info.setText("Otáčejte jedním prstem, dvěma posunete a přiblížíte. Ťuknutím vyberete místnost, "
                    + "podržením ji otevřete.");
            return;
        }
        info.setText(describe(r, sols.get(r.id)) + (room == null ? " · podržením otevřete" : ""));
    }

    /** Řádek o místnosti: plocha, výška, objem, otvory. */
    static String describe(Room r, Solver.Solution s) {
        if (s == null) s = Solver.solve(r);
        Metrics m = Metrics.of(r, s);
        StringBuilder sb = new StringBuilder(r.name).append(" · ").append(s.complete() ? "" : "~")
                .append(Fmt.m2(m.floor));
        if (Double.isNaN(m.height)) {
            sb.append(" · výška ~").append(Fmt.m(Model3D.DEFAULT_HEIGHT)).append(" (nezměřena)");
        } else {
            sb.append(" · výška ").append(Fmt.m(m.height)).append(" · objem ").append(Fmt.m3(m.volume));
        }
        if (m.windows > 0) sb.append(" · ").append(Advisor.plural(m.windows, "okno", "okna", "oken"));
        if (m.doors > 0) sb.append(" · ").append(Advisor.plural(m.doors, "dveře", "dveře", "dveří"));
        return sb.toString();
    }

    // ================================================================== sdílení

    private void share() {
        String[] items = {"Obrázek tohoto pohledu (PNG)", "3D model (OBJ) – Blender, 3D prohlížeče, 3D tisk"};
        Ui.dialog(this).setTitle("Sdílet 3D")
                .setItems(items, (d, w) -> {
                    try {
                        List<File> files = w == 0 ? Collections.singletonList(image())
                                : Export.write3d(this, project, Collections.singletonList(model), suffix());
                        Export.share(this, project, files, "Sdílet 3D");
                    } catch (IOException | RuntimeException e) {
                        Ui.toast(this, "Nepovedlo se: " + e.getMessage());
                    }
                })
                .setNegativeButton("Zrušit", null).show();
    }

    private String suffix() {
        return "3D_" + Export.safe(room != null ? room.name : floor.name);
    }

    /** Aktuální pohled jako PNG ve složce pro sdílení. */
    File image() throws IOException {
        int w = Math.max(1, view.getWidth()), h = Math.max(1, view.getHeight());
        Bitmap bm = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        view.r.draw(new Canvas(bm), w, h);
        File dir = ExportProvider.dir(this);
        if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException("Nelze vytvořit složku");
        File f = new File(dir, "Pudorys_" + Export.safe(project.name) + "_" + suffix() + ".png");
        try (FileOutputStream os = new FileOutputStream(f)) {
            bm.compress(Bitmap.CompressFormat.PNG, 100, os);
        } finally {
            bm.recycle();
        }
        return f;
    }
}
