package cz.pudorys;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.RectF;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.GridLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.function.Consumer;

/** Dialogy sdílené obrazovkami: název místnosti, nová místnost, údaje projektu. */
final class Dialogs {
    private Dialogs() {}

    /** Název místnosti s rychlou volbou typu. */
    static void roomName(Context c, String current, Consumer<String> done) {
        LinearLayout f = Ui.form(c);
        EditText e = Ui.field(f, "Název", current);
        f.addView(kindChips(c, e));
        AlertDialog d = Ui.dialog(c).setTitle("Místnost").setView(f)
                .setPositiveButton("Uložit", (x, w) -> {
                    String s = e.getText().toString().trim();
                    if (!s.isEmpty()) done.accept(s);
                })
                .setNegativeButton("Zrušit", null).create();
        Ui.showWithKeyboard(d, e);
    }

    private static View kindChips(Context c, EditText target) {
        HorizontalScrollView hs = new HorizontalScrollView(c);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout row = Ui.row(c);
        row.setPadding(0, Ui.dp(c, 8), 0, Ui.dp(c, 4));
        for (String k : Room.KINDS) {
            if (k.equals("Jiná")) continue;
            TextView chip = Ui.chip(c, k);
            chip.setOnClickListener(v -> {
                target.setText(k);
                target.setSelection(k.length());
            });
            row.addView(chip);
        }
        hs.addView(row);
        return hs;
    }

    /** Tvary nové místnosti. */
    static final int RECT = 0, L = 1, BEVEL = 2, DRAW = 3, AR = 4;

    interface NewRoom {
        void create(String name, int shape);
    }

    /** Nová místnost: název a z čeho začít (šablona tvaru, kreslení, kamera). */
    static void newRoom(Context c, String suggested, boolean arAvailable, NewRoom done) {
        LinearLayout f = Ui.form(c);
        EditText e = Ui.field(f, "Název", suggested);
        f.addView(kindChips(c, e));
        Ui.label(f, "Tvar – míry se pak doplní z DISTA");
        GridLayout g = new GridLayout(c);
        g.setColumnCount(3);
        g.setPadding(0, Ui.dp(c, 6), 0, Ui.dp(c, 8));
        String[] names = {"Obdélník", "Tvar L", "Zkosený roh", "Nakreslit", "Kamerou (AR)"};
        AlertDialog[] dlg = new AlertDialog[1];
        for (int i = 0; i < names.length; i++) {
            if (i == AR && !arAvailable) continue;
            final int shape = i;
            View tile = shapeTile(c, i, names[i]);
            tile.setOnClickListener(v -> {
                String s = e.getText().toString().trim();
                if (dlg[0] != null) dlg[0].dismiss();
                done.create(s.isEmpty() ? suggested : s, shape);
            });
            GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
            lp.width = 0;
            lp.columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f);
            lp.setMargins(Ui.dp(c, 3), Ui.dp(c, 3), Ui.dp(c, 3), Ui.dp(c, 3));
            g.addView(tile, lp);
        }
        f.addView(g);
        dlg[0] = Ui.dialog(c).setTitle("Nová místnost").setView(f).setNegativeButton("Zrušit", null).create();
        dlg[0].show();
    }

    static Room template(String name, int shape) {
        switch (shape) {
            case L: return Room.lShape(name, 5, 4, 2, 1.6);
            case BEVEL: return Room.bevel(name, 4, 3.5, 1.2);
            case DRAW:
            case AR: {
                Room r = new Room();
                r.name = name;
                return r;
            }
            default: return Room.rectangle(name, 4, 3);
        }
    }

    private static View shapeTile(Context c, int shape, String name) {
        LinearLayout t = Ui.column(c);
        t.setGravity(Gravity.CENTER_HORIZONTAL);
        t.setBackgroundResource(R.drawable.btn_light);
        t.setPadding(Ui.dp(c, 4), Ui.dp(c, 8), Ui.dp(c, 4), Ui.dp(c, 8));
        View pic;
        if (shape == DRAW || shape == AR) {
            android.widget.ImageView iv = new android.widget.ImageView(c);
            iv.setImageResource(shape == DRAW ? R.drawable.ic_edit : R.drawable.ic_ar);
            iv.setColorFilter(c.getColor(R.color.accent));
            iv.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
            iv.setPadding(0, Ui.dp(c, 6), 0, Ui.dp(c, 6));
            pic = iv;
        } else {
            Room r = template("", shape);
            pic = new View(c) {
                final PlanPainter p = new PlanPainter(c, getResources().getDisplayMetrics().density * 0.6f);
                final RectF box = new RectF();

                @Override
                protected void onDraw(Canvas cv) {
                    double[] b = Floors.bounds(java.util.Collections.singletonList(r),
                            java.util.Collections.singletonMap(r.id, (Solver.Solution) null));
                    box.set(0, 0, getWidth(), getHeight());
                    Matrix m = Floors.fit(b, box, Ui.dp(c, 8));
                    p.fillColor = c.getColor(R.color.accent_soft);
                    p.draw(cv, m, r, null, 0);
                }
            };
        }
        t.addView(pic, new LinearLayout.LayoutParams(-1, Ui.dp(c, 52)));
        TextView l = Ui.text(c, name, 13, c.getColor(R.color.ink), true);
        l.setGravity(Gravity.CENTER);
        t.addView(l);
        return t;
    }

    /** Údaje projektu: název, adresa, poznámka. */
    static void project(Context c, Project p, boolean isNew, Runnable done) {
        LinearLayout f = Ui.form(c);
        EditText name = Ui.field(f, "Název (byt, dům, zakázka)", p.name);
        EditText addr = Ui.field(f, "Adresa", p.address);
        addr.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_POSTAL_ADDRESS
                | android.text.InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        EditText note = Ui.field(f, "Poznámka", p.note);
        note.setSingleLine(false);
        note.setMinLines(2);
        note.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        AlertDialog d = Ui.dialog(c).setTitle(isNew ? "Nový projekt" : "Projekt").setView(f)
                .setPositiveButton(isNew ? "Vytvořit" : "Uložit", (x, w) -> {
                    String n = name.getText().toString().trim();
                    p.name = n.isEmpty() ? "Projekt" : n;
                    p.address = addr.getText().toString().trim();
                    p.note = note.getText().toString().trim();
                    done.run();
                })
                .setNegativeButton("Zrušit", null).create();
        Ui.showWithKeyboard(d, name);
    }

    static void text(Context c, String title, String label, String value, Consumer<String> done) {
        LinearLayout f = Ui.form(c);
        EditText e = Ui.field(f, label, value);
        AlertDialog d = Ui.dialog(c).setTitle(title).setView(f)
                .setPositiveButton("Uložit", (x, w) -> {
                    String s = e.getText().toString().trim();
                    if (!s.isEmpty()) done.accept(s);
                })
                .setNegativeButton("Zrušit", null).create();
        Ui.showWithKeyboard(d, e);
    }
}
