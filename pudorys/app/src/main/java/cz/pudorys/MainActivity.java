package cz.pudorys;

import android.content.Intent;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.List;

/** Seznam projektů, stav dálkoměru a nastavení. */
public final class MainActivity extends BaseActivity implements Disto.Listener {
    private Store store;
    private Prefs prefs;
    private Disto disto;
    private LinearLayout list;
    private TextView distoChip;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        store = new Store(this);
        prefs = new Prefs(this);
        disto = Disto.get(this);
        android.content.SharedPreferences sp = getSharedPreferences("pudorys", MODE_PRIVATE);
        if (!sp.getBoolean("sample", false)) {
            store.save(Sample.create());
            sp.edit().putBoolean("sample", true).apply();
        }

        LinearLayout root = Ui.column(this);
        Ui.Bar bar = new Ui.Bar(this, "Půdorys", false);
        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.logo);
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(Ui.dp(this, 34), Ui.dp(this, 34));
        llp.setMargins(0, 0, Ui.dp(this, 12), 0);
        bar.view.addView(logo, 0, llp);
        bar.sub("Zaměření místností s DISTEM");
        distoChip = Ui.text(this, "DISTO", 14, 0xFFFFFFFF, true);
        distoChip.setBackgroundResource(R.drawable.top_chip);
        distoChip.setPadding(Ui.dp(this, 12), Ui.dp(this, 8), Ui.dp(this, 14), Ui.dp(this, 8));
        distoChip.setCompoundDrawablePadding(Ui.dp(this, 8));
        distoChip.setOnClickListener(v -> DistoPicker.open(this, this::onDistoState));
        distoChip.setMaxWidth(Ui.dp(this, 150));
        distoChip.setSingleLine(true);
        distoChip.setEllipsize(android.text.TextUtils.TruncateAt.END);
        bar.actions.addView(distoChip);
        View more = bar.action(R.drawable.ic_more, "Nastavení", null);
        more.setOnClickListener(this::menu);
        root.addView(bar.view);

        ScrollView sv = new ScrollView(this);
        list = Ui.column(this);
        list.setPadding(Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 12));
        sv.addView(list);
        root.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1));

        LinearLayout deck = Ui.deckRow(this);
        TextView map = Ui.deck(this, "Mapa", false);
        map.setOnClickListener(v -> startActivity(new Intent(this, MapActivity.class)));
        TextView add = Ui.deck(this, "+ Nový projekt", true);
        add.setOnClickListener(v -> newProject());
        deck.addView(map, new LinearLayout.LayoutParams(0, Ui.dp(this, 64), 0.8f));
        ((LinearLayout.LayoutParams) map.getLayoutParams()).setMargins(Ui.dp(this, 4), 0, Ui.dp(this, 4), 0);
        deck.addView(add, new LinearLayout.LayoutParams(0, Ui.dp(this, 64), 1.4f));
        ((LinearLayout.LayoutParams) add.getLayoutParams()).setMargins(Ui.dp(this, 4), 0, Ui.dp(this, 4), 0);
        root.addView(deck);
        setContentView(root);
        Ui.edgeToEdge(this, root, bar.view, deck);
    }

    @Override
    protected void onResume() {
        super.onResume();
        fill();
        disto.attach(this);
        onDistoState();
    }

    @Override
    protected void onPause() {
        super.onPause();
        disto.detach(this);
    }

    @Override
    public void onDistance(double meters, double angle) {
        Ui.toast(this, "DISTO: " + Fmt.mm(meters) + " – otevřete místnost a míra se zapíše ke stěně");
    }

    @Override
    public void onDistoState() {
        int col = DistoPicker.stateColor(this, disto);
        android.graphics.drawable.Drawable d = Ui.dot(col, Ui.dp(this, 10));
        d.setBounds(0, 0, Ui.dp(this, 10), Ui.dp(this, 10));
        distoChip.setCompoundDrawablesRelative(d, null, null, null);
        distoChip.setText(disto.type() == Disto.NONE ? "Vybrat DISTO" : disto.name());
        distoChip.setContentDescription("Dálkoměr: " + disto.message);
    }

    private void fill() {
        list.removeAllViews();
        List<Project> ps = store.list();
        if (ps.isEmpty()) {
            LinearLayout e = Ui.column(this);
            e.setGravity(Gravity.CENTER_HORIZONTAL);
            e.setPadding(Ui.dp(this, 24), Ui.dp(this, 80), Ui.dp(this, 24), 0);
            ImageView logo = new ImageView(this);
            logo.setImageResource(R.drawable.logo);
            e.addView(logo, new LinearLayout.LayoutParams(Ui.dp(this, 72), Ui.dp(this, 72)));
            TextView t = Ui.text(this, "Zatím žádný projekt", 22, getColor(R.color.ink), true);
            t.setPadding(0, Ui.dp(this, 16), 0, Ui.dp(this, 6));
            e.addView(t);
            TextView s = Ui.text(this, "Projekt je byt, dům nebo kancelář. V něm podlaží a místnosti, "
                    + "které změříte DISTEM, kamerou nebo zadáte ručně.", 15, getColor(R.color.ink2), false);
            s.setGravity(Gravity.CENTER);
            e.addView(s);
            list.addView(e);
            return;
        }
        TextView head = Ui.caps(this, ps.size() + " " + Advisor.plural(ps.size(), "projekt", "projekty", "projektů"));
        head.setPadding(Ui.dp(this, 4), 0, 0, Ui.dp(this, 8));
        list.addView(head);
        for (Project p : ps) list.addView(card(p));
    }

    private View card(Project p) {
        LinearLayout c = Ui.row(this);
        c.setBackgroundResource(R.drawable.card_bg);
        c.setPadding(Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 16), Ui.dp(this, 12));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(0, 0, 0, Ui.dp(this, 10));
        c.setLayoutParams(lp);

        FrameLayout thumbBox = new FrameLayout(this);
        thumbBox.setBackground(Ui.rounded(getColor(R.color.bg), Ui.dp(this, 10)));
        FloorView thumb = new FloorView(this, 0.35f);
        thumb.thumb = true;
        if (!p.floors.isEmpty()) thumb.set(p.floors.get(0));
        thumbBox.addView(thumb, new FrameLayout.LayoutParams(-1, -1));
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(Ui.dp(this, 84), Ui.dp(this, 84));
        tlp.setMargins(0, 0, Ui.dp(this, 14), 0);
        c.addView(thumbBox, tlp);

        LinearLayout t = Ui.column(this);
        TextView name = Ui.text(this, p.name, 19, getColor(R.color.ink), true);
        t.addView(name);
        if (!p.address.isEmpty()) {
            TextView a = Ui.text(this, p.address, 14, getColor(R.color.ink2), false);
            a.setSingleLine(true);
            a.setEllipsize(android.text.TextUtils.TruncateAt.END);
            t.addView(a);
        }
        Metrics total = new Metrics();
        int rooms = 0;
        for (Project.Floor f : p.floors) {
            for (Room r : f.rooms) {
                if (r.size() < 3) continue;
                total.add(Metrics.of(r, Solver.solve(r)));
                rooms++;
            }
        }
        String info = rooms + " " + Advisor.plural(rooms, "místnost", "místnosti", "místností");
        if (rooms > 0) info += " · " + Fmt.m2(total.floor);
        TextView i = Ui.text(this, info, 15, getColor(R.color.ink), true);
        i.setPadding(0, Ui.dp(this, 6), 0, 0);
        t.addView(i);
        TextView when = Ui.text(this, (p.located() ? "📍 " : "") + when(p.modified), 13, getColor(R.color.ink3), false);
        t.addView(when);
        c.addView(t, new LinearLayout.LayoutParams(0, -2, 1));

        c.setOnClickListener(v -> startActivity(new Intent(this, ProjectActivity.class)
                .putExtra(ProjectActivity.EXTRA_PROJECT, p.id)));
        c.setOnLongClickListener(v -> {
            String[] items = {"Upravit údaje", "Duplikovat", "Smazat"};
            Ui.dialog(this).setTitle(p.name).setItems(items, (d, w) -> {
                if (w == 0) Dialogs.project(this, p, false, () -> {
                    store.save(p);
                    fill();
                });
                else if (w == 1) duplicate(p);
                else confirmDelete(p);
            }).show();
            return true;
        });
        return c;
    }

    /** Kdy naposledy upraveno: dnes 14:05 / včera 9:30 / 3. 12. 2026. */
    static String when(long t) {
        java.util.Calendar now = java.util.Calendar.getInstance(), c = java.util.Calendar.getInstance();
        c.setTimeInMillis(t);
        String time = String.format(java.util.Locale.ROOT, "%d:%02d", c.get(java.util.Calendar.HOUR_OF_DAY),
                c.get(java.util.Calendar.MINUTE));
        int days = (int) Math.round((startOfDay(now) - startOfDay(c)) / 86_400_000.0);
        if (days == 0) return "upraveno dnes " + time;
        if (days == 1) return "upraveno včera " + time;
        return "upraveno " + c.get(java.util.Calendar.DAY_OF_MONTH) + ". " + (c.get(java.util.Calendar.MONTH) + 1)
                + ". " + c.get(java.util.Calendar.YEAR);
    }

    private static long startOfDay(java.util.Calendar c) {
        java.util.Calendar d = (java.util.Calendar) c.clone();
        d.set(java.util.Calendar.HOUR_OF_DAY, 0);
        d.set(java.util.Calendar.MINUTE, 0);
        d.set(java.util.Calendar.SECOND, 0);
        d.set(java.util.Calendar.MILLISECOND, 0);
        return d.getTimeInMillis();
    }

    private void newProject() {
        Project p = new Project();
        p.name = "";
        Dialogs.project(this, p, true, () -> {
            p.floors.add(new Project.Floor());
            store.save(p);
            startActivity(new Intent(this, ProjectActivity.class).putExtra(ProjectActivity.EXTRA_PROJECT, p.id));
        });
    }

    private void duplicate(Project p) {
        try {
            Project c = Project.fromJson(p.toJson());
            c.id = java.util.UUID.randomUUID().toString();
            c.name = p.name + " (kopie)";
            c.created = System.currentTimeMillis();
            for (Project.Floor f : c.floors) {
                f.id = java.util.UUID.randomUUID().toString();
                for (Room r : f.rooms) r.id = java.util.UUID.randomUUID().toString();
            }
            store.save(c);
            fill();
        } catch (org.json.JSONException e) {
            Ui.toast(this, "Kopie se nepovedla");
        }
    }

    private void confirmDelete(Project p) {
        Ui.dialog(this).setTitle("Smazat projekt?")
                .setMessage(p.name + " – všechna podlaží a místnosti. Nejde vrátit.")
                .setPositiveButton("Smazat", (d, w) -> {
                    store.delete(p.id);
                    fill();
                })
                .setNegativeButton("Zrušit", null).show();
    }

    private void menu(View anchor) {
        PopupMenu m = new PopupMenu(this, anchor);
        m.getMenu().add(0, 1, 0, "Dálkoměr…");
        m.getMenu().add(0, 2, 0, "Nastavení měření");
        m.getMenu().add(0, 3, 0, "Nápověda");
        m.getMenu().add(0, 4, 0, "O aplikaci");
        m.setOnMenuItemClickListener(it -> {
            switch (it.getItemId()) {
                case 1: DistoPicker.open(this, this::onDistoState); break;
                case 2: settings(); break;
                case 3: help(); break;
                default: about(); break;
            }
            return true;
        });
        m.show();
    }

    private void settings() {
        String[] items = {"Po změření přejít na další stěnu", "Pípnout a zavibrovat při příchodu míry"};
        boolean[] on = {prefs.autoNext(), prefs.beep()};
        Ui.dialog(this).setTitle("Nastavení měření")
                .setMultiChoiceItems(items, on, (d, w, v) -> {
                    if (w == 0) prefs.setAutoNext(v);
                    else prefs.setBeep(v);
                })
                .setNeutralButton("DISTO D8…", (d, w) -> d8())
                .setPositiveButton("OK", null).show();
    }

    /** DISTO s klasickým Bluetooth (D8, D3a BT, A6): povel k měření, potvrzení, záznam komunikace. */
    private void d8() {
        int tm = prefs.triggerMode();
        String[] items = {
                "Měření z telefonu: " + (tm < 0 ? "vypnuto" : DistoProtocol.TRIGGER_NAMES[tm]),
                "Potvrzení přijetí míry: " + DistoProtocol.ACK_NAMES[prefs.ackMode()],
                "Záznam komunikace"};
        Ui.dialog(this).setTitle("DISTO D8, D3a BT, A6")
                .setItems(items, (d, w) -> {
                    if (w == 0) triggerMode();
                    else if (w == 1) ackMode();
                    else DistoPicker.showLog(this);
                })
                .setNegativeButton("Zavřít", null).show();
    }

    /** Jak spustit měření z telefonu (Leica ho u D8 nepopisuje, zkouší se podoby povelu). */
    private void triggerMode() {
        int n = DistoProtocol.TRIGGER_NAMES.length;
        String[] items = new String[n + 1];
        System.arraycopy(DistoProtocol.TRIGGER_NAMES, 0, items, 0, n);
        items[n] = "Vypnuto – měřím a posílám na DISTU";
        int cur = prefs.triggerMode() < 0 ? n : prefs.triggerMode();
        Ui.dialog(this).setTitle("Měření z telefonu")
                .setSingleChoiceItems(items, cur, (d, w) -> {
                    prefs.setTriggerMode(w == n ? -1 : w);
                    disto.reconnect();
                    d.dismiss();
                    Ui.toast(this, "Uloženo, DISTO se připojí znovu");
                })
                .setNegativeButton("Zrušit", null).show();
    }

    /** Některá DISTA s klasickým Bluetooth čekají na potvrzení přijetí míry (jinak hlásí chybu 240). */
    private void ackMode() {
        Ui.dialog(this).setTitle("Potvrzení přijetí míry")
                .setSingleChoiceItems(DistoProtocol.ACK_NAMES, prefs.ackMode(), (d, w) -> {
                    prefs.setAckMode(w);
                    disto.reconnect();
                    d.dismiss();
                    Ui.toast(this, "Uloženo, DISTO se připojí znovu");
                })
                .setMessage(null)
                .setNegativeButton("Zrušit", null).show();
    }

    private void help() {
        String s = "1. Spárujte DISTO D8 v nastavení Bluetooth telefonu (PIN bývá 0000) a vyberte ho vpravo nahoře.\n\n"
                + "2. Založte projekt, v něm místnost a zvolte tvar (obdélník, L, nakreslit, nebo kamerou).\n\n"
                + "3. Měřte stěny v pořadí, jak svítí oranžově. U D8 změřte tlačítkem DIST a míru pošlete tlačítkem "
                + "Bluetooth. Míra se zapíše sama a aplikace přejde na další stěnu.\n\n"
                + "4. Barvy kót: černá = změřeno, modrá ≈ dopočteno, šedá ~ odhad z náčrtu, fialová = z kamery.\n\n"
                + "5. Když se obrys neuzavře, změřte úhlopříčku – úhly se upřesní.\n\n"
                + "6. Místnosti poskládáte v podlaží (Uspořádat), na mapu je umístíte tlačítkem Mapa "
                + "a výkres pošlete jako PDF, DXF nebo CSV.";
        Ui.dialog(this).setTitle("Jak měřit").setMessage(s).setPositiveButton("OK", null).show();
    }

    private void about() {
        String v;
        try {
            v = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Exception e) {
            v = "";
        }
        String s = "Verze " + v + "\n\nZaměření místností laserovým dálkoměrem Leica DISTO přes Bluetooth, "
                + "výpočet tvaru metodou nejmenších čtverců, AR kamera (ARCore) a mapa.\n\n"
                + "Mapové podklady: © přispěvatelé OpenStreetMap, Esri World Imagery, "
                + "katastrální mapa © ČÚZK (CC BY 4.0). Knihovna Leaflet (BSD).\n\n"
                + "Projekty se ukládají jen v telefonu. Na internet jdou jen požadavky na mapové dlaždice "
                + "a hledaná adresa.";
        Ui.dialog(this).setTitle("Půdorys").setMessage(s).setPositiveButton("OK", null).show();
    }
}
