package cz.frezovani.sklony;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.ListView;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Seznam měřených úseků. */
public final class MainActivity extends ThemedActivity {
    private final List<Project> projects = new ArrayList<>();
    /** Body úseků pro souhrn a malý průběh sklonu na kartě. */
    private final Map<Long, List<Point>> points = new HashMap<>();
    private Adapter adapter;
    private View empty;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_main);
        Ui.edgeToEdge(this, findViewById(R.id.root), findViewById(R.id.top), findViewById(R.id.deck), true);
        ListView list = findViewById(R.id.list);
        empty = findViewById(R.id.empty);
        adapter = new Adapter();
        list.setAdapter(adapter);
        list.setOnItemClickListener((parent, view, pos, id) -> openProject(projects.get(pos).id));
        list.setOnItemLongClickListener((parent, view, pos, id) -> {
            projectMenu(projects.get(pos));
            return true;
        });
        findViewById(R.id.add).setOnClickListener(v -> ProjectDialog.show(this, null, p -> {
            // Nový úsek rovnou do měření.
            Intent i = new Intent(this, MeasureActivity.class).putExtra(MeasureActivity.EXTRA_PROJECT, p.id);
            startActivity(i);
        }));
        findViewById(R.id.settings).setOnClickListener(v ->
                startActivity(new Intent(this, SettingsActivity.class)));
    }

    @Override
    protected void onResume() {
        super.onResume();
        reload();
    }

    private void reload() {
        projects.clear();
        projects.addAll(Db.get(this).projects());
        points.clear();
        int total = 0;
        for (Project p : projects) {
            points.put(p.id, Db.get(this).points(p.id));
            total += p.count;
        }
        ((TextView) findViewById(R.id.subtitle)).setText(projects.isEmpty() ? "Měřené úseky"
                : sections(projects.size()) + " · " + count(total));
        adapter.notifyDataSetChanged();
        empty.setVisibility(projects.isEmpty() ? View.VISIBLE : View.GONE);
    }

    private void openProject(long id) {
        startActivity(new Intent(this, ProjectActivity.class).putExtra(MeasureActivity.EXTRA_PROJECT, id));
    }

    private void projectMenu(Project p) {
        String[] items = {"Měřit", "Body a export", "Upravit úsek", "Smazat úsek"};
        Ui.dialog(this).setTitle(p.name).setItems(items, (d, which) -> {
            switch (which) {
                case 0:
                    startActivity(new Intent(this, MeasureActivity.class)
                            .putExtra(MeasureActivity.EXTRA_PROJECT, p.id));
                    break;
                case 1:
                    openProject(p.id);
                    break;
                case 2:
                    ProjectDialog.show(this, Db.get(this).project(p.id), x -> reload());
                    break;
                case 3:
                    confirmDelete(p);
                    break;
                default:
            }
        }).show();
    }

    private void confirmDelete(Project p) {
        Ui.dialog(this)
                .setTitle("Smazat úsek?")
                .setMessage("„" + p.name + "“ a všech " + p.count + " bodů se smaže z telefonu. "
                        + "Pokud jste je neodeslali, budou pryč.")
                .setPositiveButton("Smazat", (d, w) -> {
                    Db.get(this).deleteProject(p.id);
                    reload();
                })
                .setNegativeButton("Zrušit", null)
                .show();
    }

    private final class Adapter extends BaseAdapter {
        private final SimpleDateFormat fmt = new SimpleDateFormat("d. M. yyyy HH:mm", Locale.ROOT);

        @Override
        public int getCount() {
            return projects.size();
        }

        @Override
        public Object getItem(int i) {
            return projects.get(i);
        }

        @Override
        public long getItemId(int i) {
            return projects.get(i).id;
        }

        @Override
        public View getView(int i, View v, ViewGroup parent) {
            if (v == null) v = LayoutInflater.from(MainActivity.this).inflate(R.layout.item_project, parent, false);
            Project p = projects.get(i);
            List<Point> pts = points.get(p.id);
            if (pts == null) pts = new ArrayList<>();
            ((TextView) v.findViewById(R.id.name)).setText(p.name);
            TextView road = v.findViewById(R.id.road);
            road.setText(p.road);
            road.setVisibility(p.road.isEmpty() ? View.GONE : View.VISIBLE);
            Export.Summary s = Export.summary(pts);
            TextView[] chips = {v.findViewById(R.id.stat1), v.findViewById(R.id.stat2), v.findViewById(R.id.stat3)};
            String[] stats = {count(p.count),
                    s.count > 1 ? Units.num(s.length, 0, true) + " m" : null,
                    s.count > 0 ? "⌀ " + Units.pct(s.mean) + " %" : null};
            for (int k = 0; k < 3; k++) {
                chips[k].setText(stats[k]);
                chips[k].setVisibility(stats[k] == null ? View.GONE : View.VISIBLE);
            }
            String sub = p.count == 0 ? "Zatím bez bodů – klepněte a měřte"
                    : "Naposledy " + fmt.format(new Date(p.lastTime));
            if (s.withTarget > 0) { // stav vůči cílovému sklonu barevně, před datem (důležitější)
                boolean ok = s.outOfTol == 0;
                String head = ok ? "Vše v toleranci" : s.outOfTol + " mimo toleranci";
                android.text.SpannableString t = new android.text.SpannableString(head + " · "
                        + sub.replace("Naposledy", "naposledy"));
                t.setSpan(new android.text.style.ForegroundColorSpan(Ui.color(MainActivity.this, ok ? R.attr.c_ok_text : R.attr.c_bad_text)),
                        0, head.length(), android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                t.setSpan(new android.text.style.StyleSpan(android.graphics.Typeface.BOLD),
                        0, head.length(), android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                ((TextView) v.findViewById(R.id.sub)).setText(t);
            } else {
                ((TextView) v.findViewById(R.id.sub)).setText(sub);
            }
            ProfileView spark = v.findViewById(R.id.spark);
            spark.setCompact(true);
            spark.setPoints(pts);
            spark.setVisibility(pts.size() > 1 ? View.VISIBLE : View.GONE);
            return v;
        }
    }

    static String sections(int n) {
        if (n == 1) return "1 úsek";
        if (n >= 2 && n <= 4) return n + " úseky";
        return n + " úseků";
    }

    static String count(int n) {
        if (n == 1) return "1 bod";
        if (n >= 2 && n <= 4) return n + " body";
        return n + " bodů";
    }
}
