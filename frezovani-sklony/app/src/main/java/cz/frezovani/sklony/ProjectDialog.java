package cz.frezovani.sklony;

import android.app.AlertDialog;
import android.content.Context;
import android.text.InputType;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Založení a úprava úseku. */
final class ProjectDialog {
    interface Done {
        void onSaved(Project p);
    }

    private ProjectDialog() {}

    static void show(Context c, Project existing, Done done) {
        boolean isNew = existing == null;
        Project p = isNew ? new Project() : existing;
        if (isNew) {
            p.name = "Úsek " + new SimpleDateFormat("d. M. yyyy HH:mm", Locale.ROOT).format(new Date());
        }
        LinearLayout f = Ui.form(c);
        EditText name = Ui.field(f, "Název úseku", p.name,
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        EditText road = Ui.field(f, "Komunikace / zakázka (nepovinné)", p.road,
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        EditText start = Ui.numberField(f, "Staničení začátku [km], např. 12,350",
                Units.chainage(p.startChainage));

        Ui.label(f, "Staničení dalších bodů");
        RadioGroup mode = new RadioGroup(c);
        RadioButton gps = new RadioButton(c);
        gps.setText("Podle GPS (vzdálenost mezi body)");
        gps.setId(android.view.View.generateViewId());
        RadioButton step = new RadioButton(c);
        step.setText("Pevný krok");
        step.setId(android.view.View.generateViewId());
        mode.addView(gps);
        mode.addView(step);
        mode.check(p.chainMode == Project.CHAIN_STEP ? step.getId() : gps.getId());
        f.addView(mode);
        EditText stepField = Ui.numberField(f, "Krok [m] (i náhrada, když chybí GPS)",
                Units.num(p.step, p.step == Math.rint(p.step) ? 0 : 2, true));
        CheckBox desc = new CheckBox(c);
        desc.setText("Jdu proti staničení (staničení klesá)");
        desc.setChecked(p.descending);
        f.addView(desc);
        TargetForm target = new TargetForm(f, p);
        if (!isNew) {
            boolean anyTarget = false;
            for (Point q : Db.get(c).points(p.id)) anyTarget |= q.hasTarget();
            // Cíl doplněný až po měření platí i pro změřené body; změna existujícího cíle jen dál.
            target.addApplyAll(f, Db.get(c).count(p.id), !anyTarget);
        }
        EditText note = Ui.field(f, "Poznámka (nepovinné)", p.note, InputType.TYPE_TEXT_FLAG_MULTI_LINE);

        ScrollView sv = new ScrollView(c);
        sv.addView(f);
        AlertDialog d = Ui.dialog(c)
                .setTitle(isNew ? "Nový úsek" : "Upravit úsek")
                .setView(sv)
                .setPositiveButton(isNew ? "Založit" : "Uložit", null)
                .setNegativeButton("Zrušit", null)
                .create();
        d.setOnShowListener(x -> d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            double km = Units.parse(start.getText().toString());
            double st = Units.parse(stepField.getText().toString());
            if (start.getText().toString().trim().isEmpty()) km = 0;
            if (Double.isNaN(km)) {
                start.setError("Zadejte číslo v km, např. 12,350");
                return;
            }
            if (Double.isNaN(st) || st <= 0 || st > 1000) {
                stepField.setError("Krok 0,1 až 1000 m");
                return;
            }
            if (!target.read(p)) return;
            String n = name.getText().toString().trim();
            p.name = n.isEmpty() ? "Úsek" : n;
            p.road = road.getText().toString().trim();
            p.startChainage = km * 1000;
            p.chainMode = mode.getCheckedRadioButtonId() == step.getId() ? Project.CHAIN_STEP : Project.CHAIN_GPS;
            p.step = st;
            p.descending = desc.isChecked();
            p.note = note.getText().toString().trim();
            Db db = Db.get(c);
            if (isNew) db.insertProject(p);
            else db.updateProject(p);
            if (target.applyAll()) db.setTargetAll(p.id, p.target, p.tol);
            d.dismiss();
            done.onSaved(p);
        }));
        d.show();
    }
}
