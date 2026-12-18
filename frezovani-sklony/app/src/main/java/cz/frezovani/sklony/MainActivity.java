package cz.frezovani.sklony;

import android.app.Activity;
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
import java.util.List;
import java.util.Locale;

/** Seznam měřených úseků. */
public final class MainActivity extends Activity {
    private final List<Project> projects = new ArrayList<>();
    private Adapter adapter;
    private TextView empty;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_main);
        Ui.edgeToEdge(this, findViewById(R.id.root));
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
            ((TextView) v.findViewById(R.id.name)).setText(p.name);
            StringBuilder sub = new StringBuilder();
            if (!p.road.isEmpty()) sub.append(p.road).append(" · ");
            sub.append(count(p.count)).append(" · ").append(fmt.format(new Date(p.lastTime)));
            ((TextView) v.findViewById(R.id.sub)).setText(sub);
            return v;
        }
    }

    static String count(int n) {
        if (n == 1) return "1 bod";
        if (n >= 2 && n <= 4) return n + " body";
        return n + " bodů";
    }
}
