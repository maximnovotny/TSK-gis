package cz.frezovani.sklony;

import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.PopupMenu;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** Body úseku: profil sklonu, souhrn, seznam s úpravami a odeslání. */
public final class ProjectActivity extends ThemedActivity {
    static final String EXTRA_FROM_MEASURE = "from_measure";
    private Db db;
    private Project project;
    private final List<Point> points = new ArrayList<>();
    private Adapter adapter;
    private ListView list;
    private ProfileView profile;
    private TextView summary;
    private View header;
    private Point highlighted;
    /** Největší |sklon| úseku: plná barva štítku (jako na mapě). */
    private double maxAbs = 1;
    private int okText, badText;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        db = Db.get(this);
        long id = getIntent().getLongExtra(MeasureActivity.EXTRA_PROJECT, -1);
        project = db.project(id);
        if (project == null) {
            finish();
            return;
        }
        setContentView(R.layout.activity_project);
        Ui.edgeToEdge(this, findViewById(R.id.root), findViewById(R.id.top), findViewById(R.id.deck), true);
        list = findViewById(R.id.list);
        header = LayoutInflater.from(this).inflate(R.layout.project_header, list, false);
        if (Ui.night(this)) {
            header.findViewById(R.id.legend_neg).setVisibility(View.GONE); // v noci jedna barva
            header.findViewById(R.id.legend_pos).setVisibility(View.GONE);
        }
        profile = header.findViewById(R.id.profile);
        header.findViewById(R.id.target_row).setOnClickListener(v -> TargetForm.show(this, project, this::reload));
        okText = Ui.color(this, R.attr.c_ok_text);
        badText = Ui.color(this, R.attr.c_bad_text);
        summary = header.findViewById(R.id.summary);
        list.addHeaderView(header, null, false);
        adapter = new Adapter();
        list.setAdapter(adapter);
        list.setOnItemClickListener((parent, view, pos, rowId) -> {
            int i = pos - list.getHeaderViewsCount();
            if (i >= 0 && i < points.size()) editPoint(points.get(i));
        });
        profile.setOnPick(p -> {
            highlighted = p;
            adapter.notifyDataSetChanged();
            int i = points.indexOf(p);
            if (i >= 0) list.smoothScrollToPosition(i + list.getHeaderViewsCount());
        });

        findViewById(R.id.back).setOnClickListener(v -> finish());
        findViewById(R.id.more).setOnClickListener(this::showMenu);
        findViewById(R.id.measure).setOnClickListener(v -> {
            // Z měření sem vede „Body, graf…“: vrátit se do něj, ne otevírat další.
            if (getIntent().getBooleanExtra(EXTRA_FROM_MEASURE, false)) {
                finish();
                return;
            }
            startActivity(new Intent(this, MeasureActivity.class)
                    .putExtra(MeasureActivity.EXTRA_PROJECT, project.id));
        });
        findViewById(R.id.export).setOnClickListener(v -> {
            if (points.isEmpty()) Ui.toast(this, "Úsek nemá žádné body");
            else ExportActions.show(this, project.id);
        });
        findViewById(R.id.map).setOnClickListener(v -> startActivity(
                new Intent(this, MapActivity.class).putExtra(MeasureActivity.EXTRA_PROJECT, project.id)));
    }

    @Override
    protected void onResume() {
        super.onResume();
        reload();
    }

    private void reload() {
        Project p = db.project(project.id);
        if (p == null) {
            finish();
            return;
        }
        project = p;
        ((TextView) findViewById(R.id.title)).setText(project.name);
        points.clear();
        points.addAll(db.points(project.id));
        maxAbs = 1;
        for (Point q : points) maxAbs = Math.max(maxAbs, Math.abs(q.slope));
        adapter.notifyDataSetChanged();
        profile.setPoints(points);
        if (highlighted != null) {
            for (Point q : points) if (q.id == highlighted.id) profile.select(q);
        }
        Export.Summary s = Export.summary(points);
        ((TextView) findViewById(R.id.subtitle)).setText(project.road.isEmpty()
                ? MainActivity.count(s.count) : project.road + " · " + MainActivity.count(s.count));
        tile(R.id.t_count, String.valueOf(s.count));
        tile(R.id.t_len, s.count > 1 ? Units.num(s.length, 0, true) : "–");
        tile(R.id.t_min, s.count > 0 ? Units.pct(s.min).replace('-', '−') : "–");
        tile(R.id.t_max, s.count > 0 ? Units.pct(s.max).replace('-', '−') : "–");
        tile(R.id.t_mean, s.count > 0 ? Units.pct(s.mean).replace('-', '−') : "–");
        StringBuilder b = new StringBuilder();
        b.append("Staničení od km ").append(Units.chainage(project.startChainage)).append(", ")
                .append(project.chainMode == Project.CHAIN_GPS ? "podle GPS" : "krok "
                + Units.num(project.step, 1, true) + " m").append(project.descending ? ", klesá" : "");
        if (s.count > 0 && s.located < s.count) b.append("\nBez polohy GPS: ").append(s.count - s.located);
        summary.setText(b);
        showTarget(s);
    }

    /** Pruh s cílem: odznak „vše v toleranci“ / „n mimo“ a souhrn odchylek. */
    private void showTarget(Export.Summary s) {
        TextView badge = header.findViewById(R.id.target_badge);
        TextView title = header.findViewById(R.id.target_title);
        TextView sub = header.findViewById(R.id.target_sub);
        StringBuilder b = new StringBuilder();
        if (project.hasTarget()) {
            title.setText("Cíl " + Units.pct(Math.abs(project.target)) + " ± " + Units.pct(project.tol) + " %");
            b.append(Units.direction(project.target));
        } else {
            title.setText(s.withTarget > 0 ? "Cíl podle bodů" : "Cílový sklon nenastaven");
        }
        if (s.withTarget > 0) {
            if (b.length() > 0) b.append(" · ");
            b.append("mimo toleranci ").append(s.outOfTol).append(" z ").append(s.withTarget)
                    .append(" · max. odchylka ").append(Units.signedPct(s.maxDev)).append(" %");
            if (s.withTarget < s.count) b.append(" · bez cíle ").append(s.count - s.withTarget);
            boolean ok = s.outOfTol == 0;
            badge.setText(Ui.withIcon(this, ok ? R.drawable.ic_check : R.drawable.ic_alert,
                    Ui.color(this, ok ? R.attr.c_on_good : R.attr.c_on_bad), 20, ok ? "OK" : String.valueOf(s.outOfTol)));
            badge.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                    Ui.color(this, ok ? R.attr.c_sem_good : R.attr.c_sem_bad)));
            badge.setTextColor(Ui.color(this, ok ? R.attr.c_on_good : R.attr.c_on_bad));
            badge.setContentDescription(ok ? "Vše v toleranci" : s.outOfTol + " mimo toleranci");
            badge.setVisibility(View.VISIBLE);
        } else {
            if (b.length() > 0) b.append(" · ");
            b.append(project.hasTarget() ? "změřené body cíl nemají" : "klepněte a zadejte, body se pak hlídají");
            badge.setVisibility(View.GONE);
        }
        sub.setText(b);
    }

    private void tile(int id, String value) {
        ((TextView) header.findViewById(id)).setText(value);
    }

    private void showMenu(View anchor) {
        PopupMenu m = new PopupMenu(this, anchor);
        m.getMenu().add(0, 1, 0, "Upravit úsek");
        m.getMenu().add(0, 4, 0, "Cílový sklon a tolerance");
        m.getMenu().add(0, 2, 0, "Přepočítat staničení");
        m.getMenu().add(0, 3, 0, "Smazat úsek");
        m.setOnMenuItemClickListener(item -> {
            switch (item.getItemId()) {
                case 1:
                    ProjectDialog.show(this, project, p -> reload());
                    return true;
                case 2:
                    confirmRecompute();
                    return true;
                case 4:
                    TargetForm.show(this, project, this::reload);
                    return true;
                case 3:
                    Ui.dialog(this)
                            .setTitle("Smazat úsek?")
                            .setMessage("„" + project.name + "“ a " + MainActivity.count(points.size())
                                    + " se smaže z telefonu.")
                            .setPositiveButton("Smazat", (d, w) -> {
                                db.deleteProject(project.id);
                                finish();
                            })
                            .setNegativeButton("Zrušit", null)
                            .show();
                    return true;
                default:
                    return false;
            }
        });
        m.show();
    }

    private void confirmRecompute() {
        Ui.dialog(this)
                .setTitle("Přepočítat staničení?")
                .setMessage("Staničení všech bodů se spočítá znovu od začátku úseku (km "
                        + Units.chainage(project.startChainage) + ") "
                        + (project.chainMode == Project.CHAIN_GPS ? "podle vzdáleností GPS." : "pevným krokem.")
                        + " Ruční opravy staničení se přepíšou.")
                .setPositiveButton("Přepočítat", (d, w) -> {
                    Chainage.recompute(project, points);
                    db.updatePoints(points);
                    reload();
                })
                .setNegativeButton("Zrušit", null)
                .show();
    }

    private void editPoint(Point p) {
        LinearLayout f = Ui.form(this);
        EditText slope = Ui.numberField(f, "Sklon [%]", Units.pct(p.slope));
        EditText ch = Ui.numberField(f, "Staničení [km]", Units.chainage(p.chainage));
        CheckBox shift = new CheckBox(this);
        shift.setText("Posunout stejně i následující body");
        shift.setChecked(true);
        f.addView(shift);
        EditText note = Ui.field(f, "Poznámka", p.note, android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        TextView info = new TextView(this);
        info.setPadding(0, Ui.dp(this, 12), 0, 0);
        info.setText(describe(p));
        f.addView(info);
        android.widget.ScrollView sv = new android.widget.ScrollView(this);
        sv.addView(f);
        AlertDialog d = Ui.dialog(this)
                .setTitle("Bod č. " + p.seq)
                .setView(sv)
                .setPositiveButton("Uložit", null)
                .setNeutralButton("Smazat", (x, w) -> confirmDeletePoint(p))
                .setNegativeButton("Zrušit", null)
                .create();
        d.setOnShowListener(x -> d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            double s = Units.parse(slope.getText().toString());
            double km = Units.parse(ch.getText().toString());
            if (Double.isNaN(s) || Math.abs(s) > 100) {
                slope.setError("Neplatný sklon");
                return;
            }
            if (Double.isNaN(km)) {
                ch.setError("Neplatné staničení");
                return;
            }
            double newCh = km * 1000;
            double delta = newCh - p.chainage;
            boolean slopeChanged = Math.abs(s - p.slope) > 0.004;
            if (slopeChanged) {
                p.slope = s;
                if (!p.source.contains("upraveno")) p.source = p.source + " · upraveno";
            }
            p.chainage = newCh;
            p.note = note.getText().toString().trim();
            db.updatePoint(p);
            if (shift.isChecked() && Math.abs(delta) > 1e-6) db.shiftChainage(project.id, p.seq, delta);
            d.dismiss();
            reload();
        }));
        d.show();
    }

    private void confirmDeletePoint(Point p) {
        Ui.dialog(this)
                .setTitle("Smazat bod č. " + p.seq + "?")
                .setPositiveButton("Smazat", (d, w) -> {
                    db.deletePoint(p.id);
                    reload();
                })
                .setNegativeButton("Zrušit", null)
                .show();
    }

    private String describe(Point p) {
        SimpleDateFormat f = new SimpleDateFormat("d. M. yyyy HH:mm:ss", Locale.ROOT);
        StringBuilder b = new StringBuilder();
        b.append(f.format(new Date(p.time)));
        if (!p.source.isEmpty()) b.append(" · ").append(p.source);
        if (p.hasTarget()) {
            b.append("\nCíl ").append(TargetForm.describe(p.target, p.tol)).append("\nOdchylka ")
                    .append(Units.signedPct(p.deviation())).append(" % – ")
                    .append(p.inTolerance() ? "v toleranci" : "MIMO TOLERANCI");
        }
        if (!Double.isNaN(p.spread)) b.append("\nRozptyl při měření: ").append(Units.pct(p.spread)).append(" %");
        if (p.hasPos()) {
            b.append("\nGPS: ").append(Units.num(p.lat, 6, false)).append(", ").append(Units.num(p.lon, 6, false));
            if (!Double.isNaN(p.acc)) b.append(" (±").append(Units.num(p.acc, 0, true)).append(" m)");
        } else {
            b.append("\nBez polohy GPS");
        }
        return b.toString();
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] results) {
        super.onRequestPermissionsResult(code, perms, results);
        if (code == ExportActions.REQ_STORAGE) {
            if (results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED) {
                ExportActions.saveToDownloads(this, project.id, new Prefs(this).exportMask());
            } else {
                Ui.toast(this, "Bez oprávnění nelze uložit, použijte Odeslat…");
            }
        }
    }

    private final class Adapter extends BaseAdapter {
        private final SimpleDateFormat time = new SimpleDateFormat("HH:mm:ss", Locale.ROOT);

        @Override
        public int getCount() {
            return points.size();
        }

        @Override
        public Object getItem(int i) {
            return points.get(i);
        }

        @Override
        public long getItemId(int i) {
            return points.get(i).id;
        }

        @Override
        public View getView(int i, View v, ViewGroup parent) {
            if (v == null) v = LayoutInflater.from(ProjectActivity.this).inflate(R.layout.item_point, parent, false);
            Point p = points.get(i);
            ((TextView) v.findViewById(R.id.seq)).setText(String.valueOf(p.seq));
            ((TextView) v.findViewById(R.id.chainage)).setText("km " + Units.chainage(p.chainage));
            StringBuilder info = new StringBuilder(time.format(new Date(p.time)));
            info.append(p.hasPos() ? (Double.isNaN(p.acc) ? " · GPS" : " · GPS ±" + Units.num(p.acc, 0, true) + " m")
                    : " · bez GPS");
            if (!p.note.isEmpty()) info.append(" · ").append(p.note);
            ((TextView) v.findViewById(R.id.info)).setText(info);
            TextView slope = v.findViewById(R.id.slope);
            slope.setText(Units.pct(p.slope).replace('-', '−') + " %");
            int bg = Ui.slopeColor(ProjectActivity.this, p.slope, maxAbs);
            slope.setBackgroundTintList(android.content.res.ColorStateList.valueOf(bg));
            slope.setTextColor(Ui.onSlopeColor(ProjectActivity.this, bg));
            TextView dev = v.findViewById(R.id.dev);
            if (p.hasTarget()) {
                boolean ok = p.inTolerance();
                int col = ok ? okText : badText;
                dev.setText(Ui.withIcon(ProjectActivity.this, ok ? R.drawable.ic_check : R.drawable.ic_alert, col, 15,
                        Units.signedPct(p.deviation())));
                dev.setTextColor(col);
                dev.setContentDescription("Odchylka " + Units.signedPct(p.deviation())
                        + (ok ? " procenta, v toleranci" : " procenta, mimo toleranci"));
                dev.setVisibility(View.VISIBLE);
            } else {
                dev.setVisibility(View.GONE);
            }
            boolean hl = highlighted != null && highlighted.id == p.id;
            v.findViewById(R.id.row).setBackgroundResource(hl ? R.drawable.card_hl : R.drawable.row_bg);
            return v;
        }
    }
}
