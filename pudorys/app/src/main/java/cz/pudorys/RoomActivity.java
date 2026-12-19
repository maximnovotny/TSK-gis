package cz.pudorys;

import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.TextView;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * Měření místnosti: půdorys, co se právě měří, míry z DISTA (nebo ručně), úpravy tvaru,
 * otvory a úhlopříčky. Každá změna se hned uloží, ZPĚT vrací po krocích.
 */
public final class RoomActivity extends BaseActivity implements Disto.Listener, PlanView.Listener {
    static final String EXTRA_PROJECT = "project", EXTRA_ROOM = "room", EXTRA_DRAW = "draw";

    private Store store;
    private Prefs prefs;
    private Disto disto;
    private Project project;
    private Project.Floor floor;
    private Room room;
    private Solver.Solution sol;
    private Advisor.Target target = Advisor.Target.wall(0);
    private final Deque<String[]> undo = new ArrayDeque<>();
    /** Stav před úpravou tvaru (ZRUŠIT). */
    private String editBackup;

    private Ui.Bar bar;
    private PlanView plan;
    private TextView distoText, vArea, vPerim, vHeight, vQual, hint, tTitle, tHow, tValue;
    private View distoDot, measurePanel, editPanel, measureDeck, editDeck;
    private TextView bMeasure, bUndo, bEditDone, bEditBack, editHint;
    private TextView[] kindChips;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        store = new Store(this);
        prefs = new Prefs(this);
        disto = Disto.get(this);
        project = store.load(getIntent().getStringExtra(EXTRA_PROJECT));
        room = project == null ? null : project.room(getIntent().getStringExtra(EXTRA_ROOM));
        if (room == null) {
            finish();
            return;
        }
        floor = project.floorOf(room);
        build();
        if (b != null) {
            target.kind = b.getInt("tk");
            target.index = b.getInt("ti");
            target.a = b.getInt("ta");
            target.b = b.getInt("tb");
            target.part = b.getInt("tp");
        }
        solve();
        if (getIntent().getBooleanExtra(EXTRA_DRAW, false) && room.size() < 3 && b == null) startDraw();
        else if (b == null) pickFirstTarget();
        refresh();
    }

    @Override
    protected void onSaveInstanceState(Bundle o) {
        super.onSaveInstanceState(o);
        o.putInt("tk", target.kind);
        o.putInt("ti", target.index);
        o.putInt("ta", target.a);
        o.putInt("tb", target.b);
        o.putInt("tp", target.part);
    }

    @Override
    protected void onResume() {
        super.onResume();
        disto.demo = () -> target.expected(room, sol);
        disto.attach(this);
        onDistoState();
    }

    @Override
    protected void onPause() {
        super.onPause();
        disto.detach(this);
        if (disto.demo != null) disto.demo = null;
        if (room.size() >= 3) save();
    }

    @Override
    public void finish() {
        // Nedokreslená místnost se nezachová.
        if (room != null && room.size() < 3 && floor != null) {
            floor.rooms.remove(room);
            store.save(project);
        }
        super.finish();
    }

    // ================================================================== rozvržení

    private void build() {
        LinearLayout root = Ui.column(this);
        root.setBackgroundColor(getColor(R.color.bg));
        bar = new Ui.Bar(this, room.name, true);
        bar.sub((floor != null ? floor.name + " · " : "") + project.name);
        bar.title.setOnClickListener(v -> rename());
        bar.action(R.drawable.ic_cube, "3D model", v -> open3d());
        bar.action(R.drawable.ic_edit, "Upravit tvar", v -> startEdit());
        View more = bar.action(R.drawable.ic_more, "Další volby", null);
        more.setOnClickListener(this::menu);
        root.addView(bar.view);

        // Pruh stavu DISTA.
        LinearLayout strip = Ui.row(this);
        strip.setBackgroundColor(getColor(R.color.top2));
        strip.setPadding(Ui.dp(this, 16), Ui.dp(this, 8), Ui.dp(this, 12), Ui.dp(this, 8));
        distoDot = new View(this);
        strip.addView(distoDot, new LinearLayout.LayoutParams(Ui.dp(this, 10), Ui.dp(this, 10)));
        distoText = Ui.text(this, "", 14, 0xFFD5DAE0, false);
        distoText.setSingleLine(true);
        distoText.setEllipsize(android.text.TextUtils.TruncateAt.END);
        distoText.setPadding(Ui.dp(this, 10), 0, Ui.dp(this, 8), 0);
        strip.addView(distoText, new LinearLayout.LayoutParams(0, -2, 1));
        TextView change = Ui.text(this, "DÁLKOMĚR", 13, getColor(R.color.accent), true);
        strip.addView(change);
        strip.setOnClickListener(v -> DistoPicker.open(this, this::onDistoState));
        strip.setMinimumHeight(Ui.dp(this, 40));
        root.addView(strip);

        // Výměry.
        LinearLayout stats = Ui.row(this);
        stats.setBackgroundColor(getColor(R.color.card));
        stats.setPadding(Ui.dp(this, 8), Ui.dp(this, 8), Ui.dp(this, 8), Ui.dp(this, 8));
        vArea = stat(stats, "Plocha");
        vPerim = stat(stats, "Obvod");
        vHeight = stat(stats, "Výška");
        vQual = stat(stats, "Uzávěr");
        ((View) vHeight.getParent()).setOnClickListener(v -> setTarget(Advisor.Target.height()));
        ((View) vQual.getParent()).setOnClickListener(v -> explainQuality());
        root.addView(stats);
        View line = new View(this);
        line.setBackgroundColor(getColor(R.color.line));
        root.addView(line, new LinearLayout.LayoutParams(-1, 1));

        // Půdorys s radou dole.
        FrameLayout planBox = new FrameLayout(this);
        plan = new PlanView(this);
        plan.listener = this;
        planBox.addView(plan, new FrameLayout.LayoutParams(-1, -1));
        hint = Ui.text(this, "", 14, getColor(R.color.ink), false);
        hint.setPadding(Ui.dp(this, 14), Ui.dp(this, 10), Ui.dp(this, 14), Ui.dp(this, 10));
        hint.setElevation(Ui.dp(this, 2));
        FrameLayout.LayoutParams hlp = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        hlp.setMargins(Ui.dp(this, 12), 0, Ui.dp(this, 12), Ui.dp(this, 12));
        planBox.addView(hint, hlp);
        hint.addOnLayoutChangeListener((v, l, t, r, btm, ol, ot, or, ob) -> {
            int inset = v.getVisibility() == View.VISIBLE ? v.getHeight() + Ui.dp(this, 12) : 0;
            if (inset != plan.bottomInset) {
                plan.bottomInset = inset;
                plan.invalidate();
            }
        });
        root.addView(planBox, new LinearLayout.LayoutParams(-1, 0, 1));

        // Co se měří.
        LinearLayout mp = Ui.column(this);
        mp.setBackgroundColor(getColor(R.color.card));
        mp.setPadding(Ui.dp(this, 16), Ui.dp(this, 10), Ui.dp(this, 16), Ui.dp(this, 6));
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout chips = Ui.row(this);
        String[] names = {"Stěna", "Výška", "Úhlopříčka", "+ Otvor"};
        kindChips = new TextView[names.length];
        for (int i = 0; i < names.length; i++) {
            TextView c = Ui.chip(this, names[i]);
            final int k = i;
            c.setOnClickListener(v -> kindChip(k));
            kindChips[i] = c;
            chips.addView(c);
        }
        hs.addView(chips);
        mp.addView(hs);
        LinearLayout tr = Ui.row(this);
        tr.setPadding(0, Ui.dp(this, 8), 0, 0);
        TextView prev = Ui.text(this, "‹", 34, getColor(R.color.ink2), true);
        prev.setGravity(Gravity.CENTER);
        prev.setContentDescription("Předchozí stěna");
        prev.setOnClickListener(v -> stepTarget(-1));
        tr.addView(prev, new LinearLayout.LayoutParams(Ui.dp(this, 40), Ui.dp(this, 56)));
        LinearLayout tt = Ui.column(this);
        tTitle = Ui.caps(this, "");
        tTitle.setTextColor(getColor(R.color.accent_dark));
        tValue = Ui.text(this, "", 40, getColor(R.color.ink), true);
        tValue.setIncludeFontPadding(false);
        tHow = Ui.text(this, "", 13, getColor(R.color.ink2), false);
        tt.addView(tTitle);
        tt.addView(tValue);
        tt.addView(tHow);
        tt.setOnClickListener(v -> manual());
        tr.addView(tt, new LinearLayout.LayoutParams(0, -2, 1));
        TextView next = Ui.text(this, "›", 34, getColor(R.color.ink2), true);
        next.setGravity(Gravity.CENTER);
        next.setContentDescription("Další stěna");
        next.setOnClickListener(v -> stepTarget(1));
        tr.addView(next, new LinearLayout.LayoutParams(Ui.dp(this, 40), Ui.dp(this, 56)));
        mp.addView(tr);
        measurePanel = mp;
        root.addView(mp);

        // Úprava tvaru.
        LinearLayout ep = Ui.column(this);
        ep.setBackgroundColor(getColor(R.color.card));
        ep.setPadding(Ui.dp(this, 16), Ui.dp(this, 12), Ui.dp(this, 16), Ui.dp(this, 12));
        editHint = Ui.text(this, "", 15, getColor(R.color.ink), false);
        ep.addView(editHint);
        ep.setVisibility(View.GONE);
        editPanel = ep;
        root.addView(ep);

        LinearLayout deck = Ui.deckRow(this);
        TextView bManual = Ui.deck(this, "Ručně", false);
        bManual.setOnClickListener(v -> manual());
        bMeasure = Ui.deck(this, "Změřit", true);
        bMeasure.setOnClickListener(v -> measure());
        bUndo = Ui.deck(this, "Zpět", false);
        bUndo.setOnClickListener(v -> undo());
        deck.addView(bManual);
        deck.addView(bMeasure);
        deck.addView(bUndo);
        measureDeck = deck;

        LinearLayout edeck = Ui.deckRow(this);
        bEditBack = Ui.deck(this, "Zrušit", false);
        bEditBack.setOnClickListener(v -> editBack());
        bEditDone = Ui.deck(this, "Hotovo", true);
        bEditDone.setOnClickListener(v -> editDone());
        edeck.addView(bEditBack);
        edeck.addView(bEditDone);
        edeck.setVisibility(View.GONE);
        editDeck = edeck;

        FrameLayout decks = new FrameLayout(this);
        decks.setBackgroundColor(getColor(R.color.top));
        decks.addView(deck);
        decks.addView(edeck);
        root.addView(decks);
        setContentView(root);
        Ui.edgeToEdge(this, root, bar.view, decks);
    }

    private TextView stat(LinearLayout parent, String label) {
        LinearLayout c = Ui.column(this);
        c.setGravity(Gravity.CENTER_HORIZONTAL);
        TextView l = Ui.caps(this, label);
        l.setTextSize(11);
        TextView v = Ui.text(this, "–", 18, getColor(R.color.ink), true);
        c.addView(l);
        c.addView(v);
        c.setPadding(0, Ui.dp(this, 2), 0, Ui.dp(this, 2));
        c.setBackgroundResource(R.drawable.btn_light_flat);
        parent.addView(c, new LinearLayout.LayoutParams(0, -2, 1));
        return v;
    }

    // ================================================================== stav a překreslení

    private void solve() {
        sol = Solver.solve(room);
    }

    private void refresh() {
        bar.title.setText(room.name);
        Metrics m = Metrics.of(room, sol);
        boolean ok = room.size() >= 3;
        vArea.setText(ok ? (m.complete ? Fmt.num(m.floor, 2) : "~" + Fmt.num(m.floor, 1)) + " m²" : "–");
        vArea.setTextColor(getColor(m.complete ? R.color.ink : R.color.ink3));
        vPerim.setText(ok ? (m.complete ? Fmt.num(m.perimeter, 2) : "~" + Fmt.num(m.perimeter, 1)) + " m" : "–");
        vPerim.setTextColor(getColor(m.complete ? R.color.ink : R.color.ink3));
        vHeight.setText(Double.isNaN(room.height) ? "?" : Fmt.m(room.height));
        vHeight.setTextColor(getColor(Double.isNaN(room.height) ? R.color.accent : R.color.ink));
        double mis = sol.misclosure;
        for (double d : sol.diagResid) if (!Double.isNaN(d)) mis = Double.isNaN(mis) ? Math.abs(d) : Math.max(mis, Math.abs(d));
        int q = sol.quality();
        if (Double.isNaN(mis)) {
            vQual.setText("–");
            vQual.setTextColor(getColor(R.color.ink3));
        } else {
            vQual.setText(Fmt.num(mis * 100, 1) + " cm");
            vQual.setTextColor(getColor(q == 0 ? R.color.green : q == 1 ? R.color.amber : R.color.red));
        }

        plan.painter.targetWall = target.kind == Advisor.Target.WALL && plan.mode == PlanView.MEASURE ? target.index : -1;
        plan.painter.targetDiag = target.kind == Advisor.Target.DIAG ? target.index : -1;
        plan.painter.targetOpening = target.kind == Advisor.Target.OPENING ? target.index : -1;
        plan.set(room, sol);

        Object[] h = Advisor.hint(room, sol);
        String ht = (String) h[0];
        int level = (Integer) h[1];
        hint.setText(ht);
        hint.setVisibility(ht.isEmpty() || plan.mode != PlanView.MEASURE ? View.GONE : View.VISIBLE);
        int bg = level == 0 ? 0xFFE3F5EA : level == 2 ? 0xFFFDE4E2 : 0xF2FFFFFF;
        hint.setBackground(Ui.rounded(bg, Ui.dp(this, 12)));
        hint.setTextColor(getColor(level == 2 ? R.color.red : R.color.ink));

        // Cíl měření.
        if (target.kind == Advisor.Target.DIAG && target.index >= 0) {
            // Index se mohl posunout (smazání), dohledat podle rohů.
            target = Advisor.Target.diag(room, target.a, target.b);
        }
        tTitle.setText("Měříte · " + target.title(room));
        double v = target.value(room);
        if (!Double.isNaN(v)) {
            tValue.setText(Fmt.mm(v));
            tValue.setTextColor(getColor(R.color.ink));
        } else if (target.kind == Advisor.Target.WALL && target.index < sol.n && !Double.isNaN(sol.len[target.index])) {
            boolean comp = sol.state[target.index] == Solver.COMPUTED;
            tValue.setText((comp ? "≈ " : "~ ") + Fmt.num(sol.len[target.index], comp ? 3 : 1) + " m");
            tValue.setTextColor(getColor(comp ? R.color.blue : R.color.ink3));
        } else {
            tValue.setText("? m");
            tValue.setTextColor(getColor(R.color.ink3));
        }
        if (target.kind == Advisor.Target.WALL && target.index < room.size() && room.corner(target.index).measured()
                && room.corner(target.index).src == Room.SRC_AR) {
            tValue.setTextColor(getColor(R.color.violet));
        }
        tHow.setText(target.how(room));
        for (int i = 0; i < kindChips.length; i++) {
            kindChips[i].setSelected(i < 3 && i == target.kind);
        }
        bUndo.setEnabled(!undo.isEmpty());
        bUndo.setAlpha(undo.isEmpty() ? 0.5f : 1f);
    }

    @Override
    public void onDistoState() {
        int col = DistoPicker.stateColor(this, disto);
        distoDot.setBackground(Ui.dot(col, Ui.dp(this, 10)));
        String msg = disto.type() == Disto.NONE ? "Bez DISTA – míry zadávejte ručně, nebo ťukněte a vyberte DISTO"
                : disto.message;
        distoText.setText(msg);
        boolean trig = disto.canTrigger();
        bMeasure.setText(trig ? "Změřit" : disto.type() == Disto.NONE ? "Zadat" : "Změřit");
        bMeasure.setAlpha(trig || disto.type() == Disto.NONE ? 1f : 0.75f);
    }

    // ================================================================== měření

    @Override
    public void onDistance(double meters, double angle) {
        if (plan.mode != PlanView.MEASURE) {
            Ui.toast(this, "Míra " + Fmt.mm(meters) + " nepoužita – dokončete úpravu tvaru");
            return;
        }
        accept(meters, Room.SRC_DISTO);
    }

    private void accept(double meters, char src) {
        if (Double.isNaN(meters) || meters < 0.02 || meters > 300) {
            Ui.feedback(this, false);
            Ui.toast(this, "Neplatná míra");
            return;
        }
        if (room.size() < 3) return;
        pushUndo();
        Advisor.Target done = target.copy();
        String what = target.title(room);
        boolean shape = Advisor.apply(room, target, meters, src);
        if (shape) solve();
        save();
        Ui.feedback(this, true);
        flash();
        Ui.toast(this, what + " = " + Fmt.mm(meters));
        if (prefs.autoNext()) {
            Advisor.Target nx = Advisor.next(room, sol, done);
            if (nx != null) target = nx;
            else if (done.kind == Advisor.Target.OPENING) target = Advisor.Target.wall(Math.max(0,
                    Math.min(room.size() - 1, room.openings.get(done.index).wall)));
        }
        refresh();
    }

    private void flash() {
        tValue.animate().cancel();
        tValue.setScaleX(1.12f);
        tValue.setScaleY(1.12f);
        tValue.animate().scaleX(1).scaleY(1).setDuration(260).start();
        GradientDrawable g = Ui.rounded(getColor(R.color.accent_soft), 0);
        measurePanel.setBackground(g);
        measurePanel.postDelayed(() -> measurePanel.setBackgroundColor(getColor(R.color.card)), 380);
    }

    private void measure() {
        if (plan.mode != PlanView.MEASURE) return;
        if (disto.type() == Disto.NONE) {
            manual();
        } else if (disto.canTrigger()) {
            disto.trigger();
        } else if (disto.state == Disto.READY) {
            Ui.longToast(this, disto.howToMeasure());
        } else {
            Ui.toast(this, disto.message);
            if (disto.state != Disto.CONNECTING) disto.reconnect();
        }
    }

    private void manual() {
        if (plan.mode != PlanView.MEASURE || room.size() < 3) return;
        LinearLayout f = Ui.form(this);
        EditText e = Ui.lengthField(f, target.how(room), target.value(room));
        android.app.AlertDialog d = Ui.dialog(this)
                .setTitle(target.title(room))
                .setView(f)
                .setPositiveButton("Uložit", (x, w) -> {
                    double v = Fmt.parseMeters(e.getText().toString());
                    if (Double.isNaN(v)) Ui.toast(this, "Napište délku v metrech, např. 4,68");
                    else accept(v, Room.SRC_MANUAL);
                })
                .setNegativeButton("Zrušit", null)
                .create();
        e.setOnEditorActionListener((v, a, ev) -> {
            d.getButton(android.app.AlertDialog.BUTTON_POSITIVE).performClick();
            return true;
        });
        Ui.showWithKeyboard(d, e);
    }

    private void setTarget(Advisor.Target t) {
        target = t;
        refresh();
    }

    private void pickFirstTarget() {
        Advisor.Target first = Advisor.Target.wall(room.size() - 1);
        Advisor.Target nx = Advisor.next(room, sol, first);
        target = nx != null ? nx : Advisor.Target.wall(0);
    }

    private void stepTarget(int dir) {
        int n = room.size();
        if (n == 0) return;
        if (target.kind != Advisor.Target.WALL) {
            target = Advisor.Target.wall(0);
        } else {
            target = Advisor.Target.wall(((target.index + dir) % n + n) % n);
        }
        refresh();
    }

    private void kindChip(int k) {
        if (k == 0) setTarget(Advisor.Target.wall(target.kind == Advisor.Target.WALL ? target.index : 0));
        else if (k == 1) setTarget(Advisor.Target.height());
        else if (k == 2) chooseDiag(-1);
        else addOpening(target.kind == Advisor.Target.WALL ? target.index : 0, -1);
    }

    // ================================================================== ťuknutí v půdorysu

    @Override
    public void onWall(int i, boolean longPress) {
        target = Advisor.Target.wall(i);
        refresh();
        if (longPress) wallMenu(i);
    }

    @Override
    public void onCorner(int i, boolean longPress) {
        if (plan.mode == PlanView.EDIT) {
            if (room.size() <= 3) {
                Ui.toast(this, "Místnost musí mít aspoň 3 rohy");
                return;
            }
            room.removeCorner(i);
            plan.invalidate();
            onSketch();
            return;
        }
        String[] items = {"Úhel v rohu " + Room.letter(i) + "…", "Úhlopříčka z rohu " + Room.letter(i) + "…",
                "Smazat roh " + Room.letter(i)};
        Ui.dialog(this).setTitle("Roh " + Room.letter(i))
                .setItems(items, (d, w) -> {
                    if (w == 0) cornerAngle(i);
                    else if (w == 1) chooseDiag(i);
                    else if (room.size() > 3) {
                        pushUndo();
                        room.removeCorner(i);
                        changedShape();
                    } else Ui.toast(this, "Místnost musí mít aspoň 3 rohy");
                }).show();
    }

    @Override
    public void onOpening(int i) {
        editOpening(i);
    }

    @Override
    public void onDiag(int i) {
        Room.Diag d = room.diags.get(i);
        target = Advisor.Target.diag(room, d.a, d.b);
        refresh();
        Ui.dialog(this).setTitle(target.title(room))
                .setMessage("Délka " + Fmt.mm(d.len) + (i < sol.diagResid.length && !Double.isNaN(sol.diagResid[i])
                        ? ", oprava " + Fmt.cm(sol.diagResid[i]) : ""))
                .setPositiveButton("Měřit znovu", null)
                .setNeutralButton("Smazat", (x, w) -> {
                    pushUndo();
                    room.diags.remove(i);
                    target = Advisor.Target.wall(0);
                    changedShape();
                })
                .show();
    }

    @Override
    public void onSketch() {
        if (plan.mode == PlanView.DRAW) {
            updateDrawHint();
            if (plan.closed) {
                plan.closed = false;
                editDone();
            }
        } else {
            solve();
            plan.set(room, sol);
        }
    }

    private void wallMenu(int i) {
        Room.Corner c = room.corner(i);
        String[] items = {"Zadat délku ručně", c.measured() ? "Smazat míru" : null, "Přidat dveře",
                "Přidat okno", "Přidat průchod", "Rozdělit stěnu (nový roh)"};
        java.util.List<String> list = new java.util.ArrayList<>();
        java.util.List<Integer> ids = new java.util.ArrayList<>();
        for (int k = 0; k < items.length; k++) {
            if (items[k] != null) {
                list.add(items[k]);
                ids.add(k);
            }
        }
        Ui.dialog(this).setTitle("Stěna " + room.wallName(i))
                .setItems(list.toArray(new String[0]), (d, w) -> {
                    int k = ids.get(w);
                    if (k == 0) manual();
                    else if (k == 1) {
                        pushUndo();
                        c.len = Double.NaN;
                        changedShape();
                    } else if (k >= 2 && k <= 4) {
                        addOpening(i, k == 2 ? Room.DOOR : k == 3 ? Room.WINDOW : Room.GAP);
                    } else {
                        pushUndo();
                        room.split(i);
                        changedShape();
                    }
                }).show();
    }

    private void cornerAngle(int i) {
        Room.Corner c = room.corner(i);
        LinearLayout f = Ui.form(this);
        double cur = c.angKind == Room.ANG_FIXED ? c.angle : sol.angle[i];
        EditText e = Ui.field(f, "Vnitřní úhel ve stupních (změřený úhloměrem). Bez zadání se úhel "
                + "dopočítá z měr a náčrtu.", Double.isNaN(cur) ? "" : Fmt.num(cur, 1));
        e.setKeyListener(android.text.method.DigitsKeyListener.getInstance("0123456789,."));
        e.setRawInputType(android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL);
        android.app.AlertDialog d = Ui.dialog(this).setTitle("Úhel v rohu " + Room.letter(i))
                .setView(f)
                .setPositiveButton("Uložit", (x, w) -> {
                    double v;
                    try {
                        v = Double.parseDouble(e.getText().toString().trim().replace(',', '.'));
                    } catch (NumberFormatException ex) {
                        v = Double.NaN;
                    }
                    if (Double.isNaN(v) || v <= 0 || v >= 360) {
                        Ui.toast(this, "Úhel musí být mezi 0 a 360°");
                        return;
                    }
                    pushUndo();
                    c.angKind = Room.ANG_FIXED;
                    c.angle = v;
                    changedShape();
                })
                .setNeutralButton("Podle náčrtu", (x, w) -> {
                    pushUndo();
                    c.angKind = Room.ANG_SKETCH;
                    c.angle = Double.NaN;
                    changedShape();
                })
                .setNegativeButton("Zrušit", null)
                .create();
        Ui.showWithKeyboard(d, e);
    }

    /** Úhlopříčka: z daného rohu (nebo nejdřív vybrat roh), pak kam. */
    private void chooseDiag(int from) {
        int n = room.size();
        if (n < 4) {
            Ui.toast(this, "Úhlopříčka má smysl u místnosti se 4 a více rohy");
            return;
        }
        if (from < 0) {
            // Nejčastější: čtyřúhelník A–C.
            if (n == 4) {
                setTarget(Advisor.Target.diag(room, 0, 2));
                return;
            }
            String[] cs = new String[n];
            for (int i = 0; i < n; i++) cs[i] = "Z rohu " + Room.letter(i);
            Ui.dialog(this).setTitle("Úhlopříčka").setItems(cs, (d, w) -> chooseDiag(w)).show();
            return;
        }
        java.util.List<Integer> to = new java.util.ArrayList<>();
        for (int k = 0; k < n; k++) {
            if (k != from && k != (from + 1) % n && k != (from - 1 + n) % n) to.add(k);
        }
        String[] items = new String[to.size()];
        for (int k = 0; k < items.length; k++) items[k] = Room.letter(from) + " → " + Room.letter(to.get(k));
        Ui.dialog(this).setTitle("Úhlopříčka z rohu " + Room.letter(from))
                .setItems(items, (d, w) -> setTarget(Advisor.Target.diag(room, from, to.get(w)))).show();
    }

    // ================================================================== otvory

    private void addOpening(int wall, int type) {
        if (room.size() < 3) return;
        if (type < 0) {
            Ui.dialog(this).setTitle("Otvor ve stěně " + room.wallName(wall))
                    .setItems(Room.OPENING_NAMES, (d, w) -> addOpening(wall, w)).show();
            return;
        }
        pushUndo();
        Room.Opening o = new Room.Opening(type, wall);
        room.openings.add(o);
        save();
        target = Advisor.Target.opening(room.openings.size() - 1, Advisor.Target.O_WIDTH);
        refresh();
        Ui.toast(this, "Změřte šířku otvoru, nebo ho upravte ťuknutím v půdorysu");
    }

    private void editOpening(int i) {
        Room.Opening o = room.openings.get(i);
        LinearLayout f = Ui.form(this);
        EditText w = Ui.lengthField(f, "Šířka [m]", o.width);
        EditText h = Ui.lengthField(f, "Výška [m]", o.height);
        EditText s = o.type == Room.WINDOW ? Ui.lengthField(f, "Parapet od podlahy [m]", o.sill) : null;
        EditText off = Ui.lengthField(f, "Od rohu " + Room.letter(o.wall) + " ke kraji [m] (prázdné = uprostřed)",
                o.offset);
        for (EditText e : new EditText[]{w, h, s, off}) if (e != null) e.setTextSize(18);
        Ui.dialog(this).setTitle(Room.OPENING_NAMES[o.type] + " " + (i + 1) + " · stěna " + room.wallName(o.wall))
                .setView(f)
                .setPositiveButton("Uložit", (x, k) -> {
                    pushUndo();
                    double v = Fmt.parseMeters(w.getText().toString());
                    if (!Double.isNaN(v)) o.width = v;
                    v = Fmt.parseMeters(h.getText().toString());
                    if (!Double.isNaN(v)) o.height = v;
                    if (s != null) {
                        v = Fmt.parseMeters(s.getText().toString());
                        o.sill = Double.isNaN(v) ? 0 : v;
                    }
                    String ot = off.getText().toString().trim();
                    o.offset = ot.isEmpty() ? Double.NaN : Fmt.parseMeters(ot);
                    save();
                    refresh();
                })
                .setNeutralButton("Smazat", (x, k) -> {
                    pushUndo();
                    room.openings.remove(i);
                    target = Advisor.Target.wall(o.wall);
                    save();
                    refresh();
                })
                .setNegativeButton("Měřit DISTEM", (x, k) -> setTarget(Advisor.Target.opening(i, Advisor.Target.O_WIDTH)))
                .show();
    }

    // ================================================================== úprava a kreslení tvaru

    /** 3D model této místnosti. */
    private void open3d() {
        if (plan.mode != PlanView.MEASURE) {
            Ui.toast(this, "Nejdřív dokončete úpravu tvaru");
            return;
        }
        if (room.size() < 3) return;
        save();
        startActivity(Model3DActivity.open(this, project, floor, room));
    }

    private void startEdit() {
        if (plan.mode != PlanView.MEASURE) return;
        if (room.size() < 3) {
            startDraw();
            return;
        }
        editBackup = json(room);
        plan.setMode(PlanView.EDIT);
        editHint.setText("Táhněte rohy (přichytí se do pravého úhlu). Ťuknutím na + přidáte roh, "
                + "podržením rohu ho smažete. Míry zůstanou.");
        showEdit(true);
    }

    private void startDraw() {
        editBackup = json(room);
        room.corners.clear();
        room.diags.clear();
        room.openings.clear();
        plan.setMode(PlanView.DRAW);
        showEdit(true);
        updateDrawHint();
    }

    private void updateDrawHint() {
        int n = room.size();
        editHint.setText(n == 0 ? "Ťukněte do místa prvního rohu. Mřížka má 1 m."
                : n < 3 ? "Ťukejte do dalších rohů (směry se přichytí po 45°, délky po 5 cm)."
                : "Další rohy, nebo ťukněte na zelený první roh (nebo HOTOVO) a tvar se uzavře.");
        bEditBack.setText(n > 0 ? "Zpět" : "Zrušit");
        bEditDone.setEnabled(n >= 3);
        bEditDone.setAlpha(n >= 3 ? 1 : 0.5f);
    }

    private void showEdit(boolean on) {
        measurePanel.setVisibility(on ? View.GONE : View.VISIBLE);
        measureDeck.setVisibility(on ? View.GONE : View.VISIBLE);
        editPanel.setVisibility(on ? View.VISIBLE : View.GONE);
        editDeck.setVisibility(on ? View.VISIBLE : View.GONE);
        bEditDone.setEnabled(true);
        bEditDone.setAlpha(1);
        bEditBack.setText("Zrušit");
        hint.setVisibility(on ? View.GONE : View.VISIBLE);
    }

    private void editBack() {
        if (plan.mode == PlanView.DRAW && room.size() > 0) {
            room.corners.remove(room.size() - 1);
            plan.invalidate();
            updateDrawHint();
            return;
        }
        // Zrušit: vrátit, jak to bylo.
        Room old = parse(editBackup);
        if (old != null) replaceRoom(old);
        plan.setMode(PlanView.MEASURE);
        showEdit(false);
        if (room.size() < 3) {
            finish();
            return;
        }
        solve();
        refresh();
    }

    private void editDone() {
        if (room.size() < 3) {
            Ui.toast(this, "Místnost potřebuje aspoň 3 rohy");
            return;
        }
        boolean drawn = plan.mode == PlanView.DRAW;
        if (editBackup != null && room.size() >= 3) undo.push(new String[]{editBackup, "0", "0"});
        room.normalize();
        // Nově nakreslená místnost: umístit v podlaží vedle ostatních.
        if (drawn && floor != null && room.px == 0 && room.py == 0 && room.rot == 0 && floor.rooms.size() > 1) {
            Floors.placeNew(floor, room);
        }
        plan.setMode(PlanView.MEASURE);
        showEdit(false);
        solve();
        save();
        if (drawn) target = Advisor.Target.wall(0);
        else if (target.kind == Advisor.Target.WALL && target.index >= room.size()) target = Advisor.Target.wall(0);
        refresh();
    }

    private void changedShape() {
        if (target.kind == Advisor.Target.WALL && target.index >= room.size()) target = Advisor.Target.wall(0);
        if (target.kind == Advisor.Target.OPENING && target.index >= room.openings.size()) target = Advisor.Target.wall(0);
        solve();
        save();
        refresh();
    }

    // ================================================================== menu

    private void menu(View anchor) {
        PopupMenu m = new PopupMenu(this, anchor);
        m.getMenu().add(0, 1, 0, "Přejmenovat");
        m.getMenu().add(0, 2, 0, "Upravit tvar");
        m.getMenu().add(0, 3, 0, "Nakreslit znovu");
        m.getMenu().add(0, 4, 0, "Změřit výšku");
        m.getMenu().add(0, 5, 0, "Úhlopříčka");
        m.getMenu().add(0, 6, 0, "Přidat otvor");
        m.getMenu().add(0, 7, 0, "Výpis měr");
        m.getMenu().add(0, 8, 0, "Vymazat všechny míry");
        m.getMenu().add(0, 9, 0, "Dálkoměr…");
        m.getMenu().add(0, 10, 0, "Smazat místnost");
        m.setOnMenuItemClickListener(it -> {
            switch (it.getItemId()) {
                case 1: rename(); break;
                case 2: startEdit(); break;
                case 3: startDraw(); break;
                case 4: setTarget(Advisor.Target.height()); break;
                case 5: chooseDiag(-1); break;
                case 6: addOpening(target.kind == Advisor.Target.WALL ? target.index : 0, -1); break;
                case 7: listing(); break;
                case 8: clearAll(); break;
                case 9: DistoPicker.open(this, this::onDistoState); break;
                case 10: deleteRoom(); break;
                default: break;
            }
            return true;
        });
        m.show();
    }

    private void rename() {
        Dialogs.roomName(this, room.name, name -> {
            pushUndo();
            room.name = name;
            save();
            refresh();
        });
    }

    private void clearAll() {
        Ui.dialog(this).setTitle("Vymazat míry?")
                .setMessage("Délky stěn, úhlopříčky a výška se smažou, tvar zůstane. Jde to vrátit tlačítkem ZPĚT.")
                .setPositiveButton("Vymazat", (d, w) -> {
                    pushUndo();
                    for (Room.Corner c : room.corners) c.len = Double.NaN;
                    room.diags.clear();
                    room.height = Double.NaN;
                    target = Advisor.Target.wall(0);
                    changedShape();
                })
                .setNegativeButton("Zrušit", null).show();
    }

    private void deleteRoom() {
        Ui.dialog(this).setTitle("Smazat místnost " + room.name + "?")
                .setPositiveButton("Smazat", (d, w) -> {
                    if (floor != null) floor.rooms.remove(room);
                    store.save(project);
                    room = new Room(); // finish() už nic nemaže
                    room.add(0, 0).add(1, 0).add(0, 1);
                    super.finish();
                })
                .setNegativeButton("Zrušit", null).show();
    }

    private void listing() {
        StringBuilder s = new StringBuilder();
        String[] st = {"změřeno", "z kamery", "dopočteno", "odhad"};
        for (int i = 0; i < room.size(); i++) {
            s.append(room.wallName(i)).append(":  ").append(Fmt.mm(sol.len[i])).append("  (").append(st[sol.state[i]]);
            if (!Double.isNaN(sol.resid[i]) && Math.abs(sol.resid[i]) >= 0.0005) s.append(", oprava ").append(Fmt.cm(-sol.resid[i]));
            s.append(")\n");
        }
        s.append('\n');
        for (int i = 0; i < room.size(); i++) {
            s.append("Úhel ").append(Room.letter(i)).append(":  ").append(Fmt.deg(sol.angle[i])).append('\n');
        }
        for (int i = 0; i < room.diags.size(); i++) {
            Room.Diag d = room.diags.get(i);
            s.append("\nÚhlopříčka ").append(Room.letter(d.a)).append("–").append(Room.letter(d.b)).append(":  ")
                    .append(Fmt.mm(d.len));
        }
        Metrics m = Metrics.of(room, sol);
        s.append("\n\nPodlaha ").append(Fmt.m2(m.floor)).append(" · obvod ").append(Fmt.m(m.perimeter));
        if (!Double.isNaN(m.volume)) {
            s.append("\nVýška ").append(Fmt.m(m.height)).append(" · objem ").append(Fmt.m3(m.volume))
                    .append("\nStěny ").append(Fmt.m2(m.wallsGross)).append(", bez otvorů ").append(Fmt.m2(m.wallsNet));
        }
        s.append("\nSoklová lišta ").append(Fmt.m(m.skirting));
        Ui.dialog(this).setTitle(room.name).setMessage(s.toString()).setPositiveButton("OK", null).show();
    }

    private void explainQuality() {
        String msg = "Když jsou změřené všechny stěny, obrys z měr se musí uzavřít. Kolik chybí, ukazuje „uzávěr“.\n\n"
                + "• do 1 cm – v pořádku (zelená)\n• do 3 cm – rohy nejsou přesně pravé (oranžová)\n"
                + "• víc – některá míra je asi špatně (červená)\n\n"
                + "Nesoulad se rozloží do úhlů, změřené délky zůstanou. Úhlopříčka úhly upřesní.";
        Ui.dialog(this).setTitle("Uzávěr obrysu").setMessage(msg).setPositiveButton("OK", null).show();
    }

    // ================================================================== uložení a zpět

    private void save() {
        if (room.size() >= 3) store.save(project);
    }

    private void pushUndo() {
        undo.push(new String[]{json(room), String.valueOf(target.kind), String.valueOf(target.index)});
        while (undo.size() > 60) undo.removeLast();
    }

    private void undo() {
        String[] s = undo.poll();
        if (s == null) return;
        Room old = parse(s[0]);
        if (old == null) return;
        replaceRoom(old);
        int k = Integer.parseInt(s[1]), i = Integer.parseInt(s[2]);
        if (k == Advisor.Target.WALL && i >= 0 && i < room.size()) target = Advisor.Target.wall(i);
        else if (k == Advisor.Target.HEIGHT) target = Advisor.Target.height();
        else target = Advisor.Target.wall(0);
        solve();
        save();
        refresh();
        Ui.toast(this, "Vráceno");
    }

    private void replaceRoom(Room r) {
        if (floor != null) {
            int idx = floor.rooms.indexOf(room);
            if (idx >= 0) floor.rooms.set(idx, r);
        }
        room = r;
    }

    static String json(Room r) {
        try {
            return r.toJson().toString();
        } catch (JSONException e) {
            return null;
        }
    }

    static Room parse(String s) {
        if (s == null) return null;
        try {
            return Room.fromJson(new JSONObject(s));
        } catch (JSONException e) {
            return null;
        }
    }

    static Intent open(android.content.Context c, Project p, Room r, boolean draw) {
        return new Intent(c, RoomActivity.class).putExtra(EXTRA_PROJECT, p.id).putExtra(EXTRA_ROOM, r.id)
                .putExtra(EXTRA_DRAW, draw);
    }
}
