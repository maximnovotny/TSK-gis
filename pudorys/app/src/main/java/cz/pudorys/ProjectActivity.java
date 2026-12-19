package cz.pudorys;

import android.content.Intent;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.ScrollView;
import android.widget.TextView;

/** Projekt: podlaží, jejich půdorys, místnosti a výměry. */
public final class ProjectActivity extends BaseActivity {
    static final String EXTRA_PROJECT = "project";

    private Store store;
    private Project project;
    private Project.Floor floor;
    private Ui.Bar bar;
    private LinearLayout floorChips, rooms, totals;
    private FloorView overview;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        store = new Store(this);
        project = store.load(getIntent().getStringExtra(EXTRA_PROJECT));
        if (project == null) {
            finish();
            return;
        }
        String fid = b != null ? b.getString("floor") : null;
        build();
        load(fid);
    }

    @Override
    protected void onSaveInstanceState(Bundle o) {
        super.onSaveInstanceState(o);
        if (floor != null) o.putString("floor", floor.id);
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Místnost se mohla změnit na jiné obrazovce.
        Project fresh = store.load(project.id);
        if (fresh == null) {
            finish();
            return;
        }
        project = fresh;
        load(floor == null ? null : floor.id);
    }

    private void load(String floorId) {
        if (project.floors.isEmpty()) {
            project.floors.add(new Project.Floor());
            store.save(project);
        }
        floor = floorId == null ? null : project.floor(floorId);
        if (floor == null) floor = project.floors.get(0);
        fill();
    }

    private void build() {
        LinearLayout root = Ui.column(this);
        root.setBackgroundColor(getColor(R.color.bg));
        bar = new Ui.Bar(this, project.name, true);
        bar.title.setOnClickListener(v -> edit());
        View more = bar.action(R.drawable.ic_more, "Další volby", null);
        more.setOnClickListener(this::menu);
        root.addView(bar.view);

        ScrollView sv = new ScrollView(this);
        LinearLayout col = Ui.column(this);
        col.setPadding(0, 0, 0, Ui.dp(this, 12));
        sv.addView(col);

        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        floorChips = Ui.row(this);
        floorChips.setPadding(Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 4));
        hs.addView(floorChips);
        col.addView(hs);

        // Půdorys podlaží.
        FrameLayout box = new FrameLayout(this);
        box.setBackgroundResource(R.drawable.card_bg);
        box.setClipToOutline(true);
        overview = new FloorView(this, 0.8f);
        overview.listener = new FloorView.Listener() {
            @Override
            public void onRoom(Room r) {
                startActivity(RoomActivity.open(ProjectActivity.this, project, r, false));
            }

            @Override
            public void onMoved(Room r) {
            }
        };
        box.addView(overview, new FrameLayout.LayoutParams(-1, -1));
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(-1, Ui.dp(this, 260));
        blp.setMargins(Ui.dp(this, 12), Ui.dp(this, 8), Ui.dp(this, 12), 0);
        col.addView(box, blp);

        totals = Ui.row(this);
        totals.setBackgroundResource(R.drawable.card_bg);
        totals.setPadding(Ui.dp(this, 6), Ui.dp(this, 10), Ui.dp(this, 6), Ui.dp(this, 10));
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(-1, -2);
        tlp.setMargins(Ui.dp(this, 12), Ui.dp(this, 10), Ui.dp(this, 12), 0);
        col.addView(totals, tlp);

        rooms = Ui.column(this);
        rooms.setPadding(Ui.dp(this, 12), Ui.dp(this, 14), Ui.dp(this, 12), 0);
        col.addView(rooms);
        root.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1));

        LinearLayout deck = Ui.deckRow(this);
        TextView map = Ui.deck(this, "Mapa", false);
        map.setOnClickListener(v -> startActivity(new Intent(this, MapActivity.class)
                .putExtra(MapActivity.EXTRA_PROJECT, project.id)));
        TextView exp = Ui.deck(this, "Export", false);
        exp.setOnClickListener(v -> Export.choose(this, project));
        TextView add = Ui.deck(this, "+ Místnost", true);
        add.setOnClickListener(v -> addRoom());
        deck.addView(map);
        deck.addView(exp);
        deck.addView(add);
        root.addView(deck);
        setContentView(root);
        Ui.edgeToEdge(this, root, bar.view, deck);
    }

    private void fill() {
        bar.title.setText(project.name);
        bar.sub(project.address.isEmpty() ? "Ťukněte na název a doplňte adresu" : project.address);

        floorChips.removeAllViews();
        for (Project.Floor f : project.floors) {
            TextView c = Ui.chip(this, f.name);
            c.setSelected(f == floor);
            c.setOnClickListener(v -> {
                floor = f;
                fill();
            });
            c.setOnLongClickListener(v -> {
                floor = f;
                fill();
                floorMenu();
                return true;
            });
            floorChips.addView(c);
        }
        TextView addF = Ui.chip(this, "+ Podlaží");
        addF.setOnClickListener(v -> addFloor());
        floorChips.addView(addF);
        TextView arrange = Ui.chip(this, "Uspořádat");
        arrange.setOnClickListener(v -> startActivity(new Intent(this, FloorActivity.class)
                .putExtra(FloorActivity.EXTRA_PROJECT, project.id).putExtra(FloorActivity.EXTRA_FLOOR, floor.id)));
        floorChips.addView(arrange);
        TextView m3d = Ui.chip(this, "3D model");
        m3d.setOnClickListener(v -> {
            if (floor.rooms.isEmpty()) Ui.toast(this, "Nejdřív přidejte místnost");
            else startActivity(Model3DActivity.open(this, project, floor, null));
        });
        floorChips.addView(m3d);

        overview.set(floor);

        // Součty podlaží.
        Metrics sum = new Metrics();
        int count = 0;
        for (Room r : floor.rooms) {
            if (r.size() < 3) continue;
            sum.add(Metrics.of(r, overview.sols.get(r.id)));
            count++;
        }
        totals.removeAllViews();
        total("Podlaha", count == 0 ? "–" : Fmt.m2(sum.floor));
        total("Obvod", count == 0 ? "–" : Fmt.m(sum.perimeter));
        total("Objem", Double.isNaN(sum.volume) ? "–" : Fmt.m3(sum.volume));
        total("Stěny", Double.isNaN(sum.wallsNet) ? "–" : Fmt.m2(sum.wallsNet));

        rooms.removeAllViews();
        TextView head = Ui.caps(this, count + " " + Advisor.plural(count, "místnost", "místnosti", "místností")
                + " · " + floor.name);
        head.setPadding(Ui.dp(this, 4), 0, 0, Ui.dp(this, 8));
        rooms.addView(head);
        for (Room r : floor.rooms) if (r.size() >= 3) rooms.addView(roomCard(r, overview.sols.get(r.id)));
        if (count == 0) {
            TextView e = Ui.text(this, "Přidejte první místnost tlačítkem + MÍSTNOST. "
                    + "Zvolíte tvar, a pak jen měříte stěny DISTEM.", 15, getColor(R.color.ink2), false);
            e.setPadding(Ui.dp(this, 4), 0, Ui.dp(this, 4), 0);
            rooms.addView(e);
        }
    }

    private void total(String label, String value) {
        LinearLayout c = Ui.column(this);
        c.setGravity(Gravity.CENTER_HORIZONTAL);
        TextView l = Ui.caps(this, label);
        l.setTextSize(11);
        TextView v = Ui.text(this, value, 17, getColor(R.color.ink), true);
        c.addView(l);
        c.addView(v);
        totals.addView(c, new LinearLayout.LayoutParams(0, -2, 1));
    }

    private View roomCard(Room r, Solver.Solution s) {
        LinearLayout c = Ui.row(this);
        c.setBackgroundResource(R.drawable.card_bg);
        c.setPadding(Ui.dp(this, 16), Ui.dp(this, 12), Ui.dp(this, 16), Ui.dp(this, 12));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(0, 0, 0, Ui.dp(this, 8));
        c.setLayoutParams(lp);
        Metrics m = Metrics.of(r, s);
        int q = s.quality();
        int measured = 0;
        for (Room.Corner k : r.corners) if (k.measured() && k.src != Room.SRC_AR) measured++;
        boolean done = m.complete && measured == r.size() && !Double.isNaN(r.height) && q < 2;
        View dot = new View(this);
        int col = !m.complete ? getColor(R.color.ink3) : q == 2 ? getColor(R.color.red)
                : done ? getColor(R.color.green) : getColor(R.color.amber);
        dot.setBackground(Ui.dot(col, Ui.dp(this, 12)));
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(Ui.dp(this, 12), Ui.dp(this, 12));
        dlp.setMargins(0, 0, Ui.dp(this, 14), 0);
        c.addView(dot, dlp);

        LinearLayout t = Ui.column(this);
        t.addView(Ui.text(this, r.name, 18, getColor(R.color.ink), true));
        StringBuilder d = new StringBuilder();
        d.append(measured).append("/").append(r.size()).append(" stěn změřeno");
        d.append(" · výška ").append(Double.isNaN(r.height) ? "?" : Fmt.m(r.height));
        if (!Double.isNaN(s.misclosure)) d.append(" · uzávěr ").append(Fmt.num(s.misclosure * 100, 1)).append(" cm");
        int ops = r.openings.size();
        if (ops > 0) d.append(" · ").append(ops).append(" ").append(Advisor.plural(ops, "otvor", "otvory", "otvorů"));
        t.addView(Ui.text(this, d.toString().replace(" m ", "\u00A0m ").replace(" cm", "\u00A0cm")
                .replace(" stěn", "\u00A0stěn").replace("uzávěr ", "uzávěr\u00A0").replace("výška ", "výška\u00A0"), 13, getColor(R.color.ink2), false));
        c.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
        TextView area = Ui.text(this, m.complete ? Fmt.m2(m.floor) : "~" + Fmt.num(m.floor, 1) + " m²", 20,
                getColor(m.complete ? R.color.ink : R.color.ink3), true);
        c.addView(area);
        c.setOnClickListener(v -> startActivity(RoomActivity.open(this, project, r, false)));
        c.setOnLongClickListener(v -> {
            roomMenu(r);
            return true;
        });
        return c;
    }

    // ------------------------------------------------------------------ akce

    private void addRoom() {
        boolean ar = ArActivity.available(this);
        String suggested = suggestName();
        Dialogs.newRoom(this, suggested, ar, (name, shape) -> {
            if (shape == Dialogs.AR) {
                startActivity(new Intent(this, ArActivity.class).putExtra(ArActivity.EXTRA_PROJECT, project.id)
                        .putExtra(ArActivity.EXTRA_FLOOR, floor.id).putExtra(ArActivity.EXTRA_NAME, name));
                return;
            }
            Room r = Dialogs.template(name, shape);
            floor.rooms.add(r);
            if (r.size() >= 3) Floors.placeNew(floor, r);
            store.save(project);
            startActivity(RoomActivity.open(this, project, r, shape == Dialogs.DRAW));
        });
    }

    private String suggestName() {
        java.util.Set<String> used = new java.util.HashSet<>();
        for (Room r : floor.rooms) used.add(r.name);
        for (String k : Room.KINDS) if (!used.contains(k) && !k.equals("Jiná")) return k;
        return "Místnost " + (floor.rooms.size() + 1);
    }

    private void roomMenu(Room r) {
        String[] items = {"Přejmenovat", "Duplikovat", "Přesunout do jiného podlaží", "Smazat"};
        Ui.dialog(this).setTitle(r.name).setItems(items, (d, w) -> {
            if (w == 0) Dialogs.roomName(this, r.name, n -> {
                r.name = n;
                save();
            });
            else if (w == 1) {
                Room c = RoomActivity.parse(RoomActivity.json(r));
                if (c == null) return;
                c.id = java.util.UUID.randomUUID().toString();
                c.name = r.name + " 2";
                floor.rooms.add(c);
                Floors.placeNew(floor, c);
                save();
            } else if (w == 2) moveRoom(r);
            else {
                Ui.dialog(this).setTitle("Smazat " + r.name + "?")
                        .setPositiveButton("Smazat", (x, y) -> {
                            floor.rooms.remove(r);
                            save();
                        })
                        .setNegativeButton("Zrušit", null).show();
            }
        }).show();
    }

    private void moveRoom(Room r) {
        if (project.floors.size() < 2) {
            Ui.toast(this, "Nejdřív přidejte další podlaží");
            return;
        }
        String[] names = new String[project.floors.size()];
        for (int i = 0; i < names.length; i++) names[i] = project.floors.get(i).name;
        Ui.dialog(this).setTitle("Přesunout do").setItems(names, (d, w) -> {
            Project.Floor to = project.floors.get(w);
            if (to == floor) return;
            floor.rooms.remove(r);
            to.rooms.add(r);
            Floors.placeNew(to, r);
            save();
        }).show();
    }

    private void addFloor() {
        String def = (project.floors.size() + 1) + ". NP";
        Dialogs.text(this, "Nové podlaží", "Název (1. NP, 1. PP, podkroví…)", def, n -> {
            Project.Floor f = new Project.Floor();
            f.name = n;
            f.wall = floor.wall;
            project.floors.add(f);
            floor = f;
            save();
        });
    }

    private void floorMenu() {
        String[] items = {"Přejmenovat podlaží", "Tloušťka příček (" + Fmt.num(floor.wall * 100, 0) + " cm)",
                "Smazat podlaží"};
        Ui.dialog(this).setTitle(floor.name).setItems(items, (d, w) -> {
            if (w == 0) Dialogs.text(this, "Podlaží", "Název", floor.name, n -> {
                floor.name = n;
                save();
            });
            else if (w == 1) Dialogs.text(this, "Tloušťka příček", "Mezera mezi místnostmi při skládání [cm]",
                    Fmt.num(floor.wall * 100, 0), n -> {
                        double v = Fmt.parseMeters(n.contains("m") ? n : n + " cm");
                        if (!Double.isNaN(v) && v < 1) {
                            floor.wall = v;
                            save();
                        }
                    });
            else if (project.floors.size() < 2) Ui.toast(this, "Projekt musí mít aspoň jedno podlaží");
            else Ui.dialog(this).setTitle("Smazat " + floor.name + "?")
                        .setMessage("Smažou se i jeho místnosti (" + floor.rooms.size() + ").")
                        .setPositiveButton("Smazat", (x, y) -> {
                            project.floors.remove(floor);
                            floor = project.floors.get(0);
                            save();
                        })
                        .setNegativeButton("Zrušit", null).show();
        }).show();
    }

    private void edit() {
        Dialogs.project(this, project, false, this::save);
    }

    private void menu(View anchor) {
        PopupMenu m = new PopupMenu(this, anchor);
        m.getMenu().add(0, 1, 0, "Upravit údaje projektu");
        m.getMenu().add(0, 2, 0, "Uspořádat podlaží");
        m.getMenu().add(0, 3, 0, "Podlaží…");
        m.getMenu().add(0, 4, 0, "Export (PDF, DXF, CSV)");
        m.getMenu().add(0, 5, 0, "Umístit na mapu");
        m.setOnMenuItemClickListener(it -> {
            switch (it.getItemId()) {
                case 1: edit(); break;
                case 2: startActivity(new Intent(this, FloorActivity.class)
                        .putExtra(FloorActivity.EXTRA_PROJECT, project.id).putExtra(FloorActivity.EXTRA_FLOOR, floor.id));
                    break;
                case 3: floorMenu(); break;
                case 4: Export.choose(this, project); break;
                default: startActivity(new Intent(this, MapActivity.class).putExtra(MapActivity.EXTRA_PROJECT, project.id));
            }
            return true;
        });
        m.show();
    }

    private void save() {
        store.save(project);
        fill();
    }
}
