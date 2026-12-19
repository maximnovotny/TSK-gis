package cz.frezovani.sklony;

import android.app.AlertDialog;
import android.content.Context;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * Cílový (projektovaný) sklon a tolerance: pole do formuláře úseku i samostatný dialog.
 * Sklon se zadává kladně a směr spádu se vybere, aby nebylo třeba psát znaménko minus.
 */
final class TargetForm {
    static final double DEFAULT_TOL = 0.5;

    private final EditText value, tol;
    private final RadioButton right, left;
    private CheckBox applyAll;

    /** Přidá pole do formuláře f a předvyplní je podle úseku. */
    TargetForm(LinearLayout f, Project p) {
        Context c = f.getContext();
        value = Ui.numberField(f, "Cílový sklon [%] (prázdné = bez cíle)",
                p.hasTarget() ? Units.pct(Math.abs(p.target)) : "");
        unsigned(value); // jen kladné číslo, směr se vybírá níž
        RadioGroup dir = new RadioGroup(c);
        dir.setOrientation(RadioGroup.HORIZONTAL);
        right = new RadioButton(c);
        right.setText("klesá vpravo ↘");
        right.setId(android.view.View.generateViewId());
        left = new RadioButton(c);
        left.setText("↙ klesá vlevo");
        left.setId(android.view.View.generateViewId());
        dir.addView(right);
        dir.addView(left);
        dir.check(p.hasTarget() && p.target < 0 ? left.getId() : right.getId());
        f.addView(dir);
        tol = Ui.numberField(f, "Tolerance ± [%]", Units.pct(p.tol > 0 ? p.tol : DEFAULT_TOL));
        unsigned(tol);
    }

    /** Číselná klávesnice bez minusu (s čárkou i tečkou). */
    private static void unsigned(EditText e) {
        e.setKeyListener(android.text.method.DigitsKeyListener.getInstance("0123456789,."));
        // setKeyListener s čárkou přepne na textovou klávesnici: vrátit číselnou.
        e.setRawInputType(android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL);
    }

    /** Zaškrtávátko „použít i na změřené body“ (jen když úsek body má). */
    void addApplyAll(LinearLayout f, int points, boolean checked) {
        if (points == 0) return;
        applyAll = new CheckBox(f.getContext());
        applyAll.setText("Použít i na už změřené body (" + MainActivity.count(points) + ")");
        applyAll.setChecked(checked);
        f.addView(applyAll);
    }

    boolean applyAll() {
        return applyAll != null && applyAll.isChecked();
    }

    /** Přečte pole do úseku. false = chyba (vyznačená u pole), úsek se nemění. */
    boolean read(Project p) {
        String v = value.getText().toString().trim();
        double t = Double.NaN;
        if (!v.isEmpty()) {
            t = Units.parse(v);
            if (Double.isNaN(t) || t > 30) {
                value.setError("Sklon 0 až 30 %");
                return false;
            }
            if (left.isChecked()) t = -t;
        }
        double tl = Units.parse(tol.getText().toString());
        if (Double.isNaN(tl) || tl <= 0 || tl > 10) {
            tol.setError("Tolerance 0,01 až 10 %");
            return false;
        }
        p.target = t;
        p.tol = tl;
        return true;
    }

    /** Samostatný dialog (měření, body úseku). done se zavolá po uložení. */
    static void show(Context c, Project project, Runnable done) {
        Db db = Db.get(c);
        LinearLayout f = Ui.form(c);
        TextView info = new TextView(c);
        info.setText("Projektovaný příčný sklon. Na stupnici se ukáže pásmo tolerance a u každého "
                + "bodu odchylka; v exportu jsou sloupce Cíl a Odchylka.");
        f.addView(info);
        TargetForm form = new TargetForm(f, project);
        int n = db.count(project.id);
        boolean anyTarget = false;
        for (Point q : db.points(project.id)) anyTarget |= q.hasTarget();
        // Cíl zadaný až po měření: rovnou pro všechny body. Změna cíle v půlce úseku (oblouk): jen dál.
        form.addApplyAll(f, n, !anyTarget);
        ScrollView sv = new ScrollView(c);
        sv.addView(f);
        AlertDialog.Builder b = Ui.dialog(c)
                .setTitle("Cílový sklon a tolerance")
                .setView(sv)
                .setPositiveButton("Nastavit", null)
                .setNegativeButton("Zrušit", null);
        if (project.hasTarget()) {
            b.setNeutralButton("Bez cíle", (d, w) -> {
                project.target = Double.NaN;
                db.updateProject(project);
                if (form.applyAll()) db.setTargetAll(project.id, Double.NaN, Double.NaN);
                done.run();
            });
        }
        AlertDialog d = b.create();
        d.setOnShowListener(x -> d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            if (!form.read(project)) return;
            db.updateProject(project);
            if (form.applyAll()) db.setTargetAll(project.id, project.target, project.tol);
            d.dismiss();
            done.run();
        }));
        d.show();
    }

    /** Krátký popis cíle: „2,50 ± 0,50 % klesá vpravo“. */
    static String describe(double target, double tol) {
        if (Double.isNaN(target)) return "bez cíle";
        return Units.pct(Math.abs(target)) + " ± " + Units.pct(tol) + " % "
                + (Math.abs(target) < 0.005 ? "vodorovně" : target > 0 ? "klesá vpravo" : "klesá vlevo");
    }
}
