package cz.pudorys;

import android.os.Bundle;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Uspořádání místností v podlaží: tažení, otáčení, přichycení ke stěnám sousedů. */
public final class FloorActivity extends BaseActivity {
    static final String EXTRA_PROJECT = "project", EXTRA_FLOOR = "floor";

    private Store store;
    private Project project;
    private Project.Floor floor;
    private FloorView view;
    private TextView info;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        store = new Store(this);
        project = store.load(getIntent().getStringExtra(EXTRA_PROJECT));
        floor = project == null ? null : project.floor(getIntent().getStringExtra(EXTRA_FLOOR));
        if (floor == null) {
            finish();
            return;
        }
        LinearLayout root = Ui.column(this);
        Ui.Bar bar = new Ui.Bar(this, "Uspořádat " + floor.name, true);
        bar.sub(project.name);
        bar.action(R.drawable.ic_fit, "Celý půdorys", v -> view.refit());
        root.addView(bar.view);

        info = Ui.text(this, "", 14, getColor(R.color.ink), false);
        info.setBackgroundColor(getColor(R.color.card));
        info.setPadding(Ui.dp(this, 16), Ui.dp(this, 10), Ui.dp(this, 16), Ui.dp(this, 10));
        root.addView(info);

        view = new FloorView(this, 0.85f);
        view.arrange = true;
        view.listener = new FloorView.Listener() {
            @Override
            public void onRoom(Room r) {
            }

            @Override
            public void onMoved(Room r) {
                store.save(project);
                updateInfo();
            }
        };
        view.set(floor);
        if (!floor.rooms.isEmpty()) view.selected = floor.rooms.get(0).id;
        root.addView(view, new LinearLayout.LayoutParams(-1, 0, 1));

        LinearLayout deck = Ui.deckRow(this);
        TextView rotL = Ui.deck(this, "↺ 90°", false);
        rotL.setOnClickListener(v -> rotate(90));
        TextView rotF = Ui.deck(this, "Úhel…", false);
        rotF.setOnClickListener(v -> fineRotate());
        TextView rotR = Ui.deck(this, "↻ 90°", false);
        rotR.setOnClickListener(v -> rotate(-90));
        TextView done = Ui.deck(this, "Hotovo", true);
        done.setOnClickListener(v -> finish());
        deck.addView(rotL);
        deck.addView(rotF);
        deck.addView(rotR);
        deck.addView(done);
        root.addView(deck);
        setContentView(root);
        Ui.edgeToEdge(this, root, bar.view, deck);
        updateInfo();
    }

    private Room selected() {
        return view.selected == null ? null : floor.room(view.selected);
    }

    private void updateInfo() {
        Room r = selected();
        info.setText(r == null ? "Táhněte místnosti prstem. U sousední se přichytí s mezerou "
                + Fmt.num(floor.wall * 100, 0) + " cm (příčka)."
                : r.name + " · natočení " + Fmt.deg(((r.rot % 360) + 360) % 360)
                + " · táhněte, přichytí se ke stěně souseda");
    }

    /** Otočit vybranou místnost kolem jejího středu. */
    private void rotate(double deg) {
        Room r = selected();
        if (r == null) {
            Ui.toast(this, "Nejdřív ťukněte na místnost");
            return;
        }
        Solver.Solution s = view.sols.get(r.id);
        double[][] before = Floors.world(r, s);
        double cx = 0, cy = 0;
        for (int i = 0; i < before[0].length; i++) {
            cx += before[0][i] / before[0].length;
            cy += before[1][i] / before[1].length;
        }
        r.rot = ((r.rot + deg) % 360 + 360) % 360;
        double[][] after = Floors.world(r, s);
        double ax = 0, ay = 0;
        for (int i = 0; i < after[0].length; i++) {
            ax += after[0][i] / after[0].length;
            ay += after[1][i] / after[1].length;
        }
        r.px += cx - ax;
        r.py += cy - ay;
        store.save(project);
        view.refit();
        updateInfo();
    }

    private void fineRotate() {
        Room r = selected();
        if (r == null) {
            Ui.toast(this, "Nejdřív ťukněte na místnost");
            return;
        }
        Dialogs.text(this, "Natočení " + r.name, "Úhel ve stupních (proti směru hodin)",
                Fmt.num(r.rot, 1), t -> {
                    try {
                        double v = Double.parseDouble(t.replace(',', '.').replace("°", "").trim());
                        rotate(v - r.rot);
                    } catch (NumberFormatException e) {
                        Ui.toast(this, "Napište číslo");
                    }
                });
    }
}
