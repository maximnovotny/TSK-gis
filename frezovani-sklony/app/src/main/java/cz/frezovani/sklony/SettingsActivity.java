package cz.frezovani.sklony;

import android.Manifest;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/** Nastavení: zdroj sklonu, záznam, export. Sestavené v kódu (bez knihoven). */
public final class SettingsActivity extends ThemedActivity {
    private static final int REQ_SCAN = 3;

    private static final String[] SOURCES = {
            "Senzor v telefonu (na zkoušku)",
            "Bluetooth LE sklonoměr",
            "Bluetooth klasický (SPP, HC-05)",
            "Demo – simulace bez hardwaru",
    };
    private static final String[] PROTOCOLS = {
            "Automaticky",
            "Text (S:2.45 / D:1.40)",
            "WitMotion (binární)",
    };

    private static final String[] THEMES = {
            "Podle telefonu (tmavý = naposledy zvolená Noc nebo CRT)",
            "Slunce – bílá a černá, nejčitelnější venku",
            "Noc – černá a tlumená červená, neoslňuje",
            "CRT – světle zelená na tmavě zelené, jako starý displej",
    };
    private static final int[] HIDE_S = {0, 5, 10, 20};
    private static final String[] HIDE_LABELS = {
            "Jen ručně (tlačítko vedle sklonu)",
            "Po 5 s bez dotyku",
            "Po 10 s bez dotyku",
            "Po 20 s bez dotyku",
    };

    private Prefs prefs;
    private LinearLayout content;
    /** Karta právě budované sekce. */
    private LinearLayout group;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = new Prefs(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);

        // Grafitová hlavička jako na ostatních obrazovkách.
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.VERTICAL);
        top.setBackgroundResource(R.drawable.top_bg);
        top.setElevation(Ui.dp(this, 4));
        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        ImageButton back = new ImageButton(this);
        back.setImageResource(R.drawable.ic_back);
        back.setImageTintList(android.content.res.ColorStateList.valueOf(Ui.color(this, R.attr.c_on_panel)));
        back.setContentDescription(getString(R.string.back));
        back.setBackgroundResource(R.drawable.icon_btn);
        back.setOnClickListener(v -> finish());
        header.addView(back, new LinearLayout.LayoutParams(Ui.dp(this, 56), Ui.dp(this, 56)));
        TextView title = new TextView(this);
        title.setText(R.string.settings);
        title.setTextSize(21);
        title.setTypeface(android.graphics.Typeface.create("sans-serif-condensed", android.graphics.Typeface.BOLD));
        title.setTextColor(Ui.color(this, R.attr.c_on_panel));
        header.addView(title);
        top.addView(header, new LinearLayout.LayoutParams(-1, Ui.dp(this, 64)));
        root.addView(top, new LinearLayout.LayoutParams(-1, -2));

        ScrollView sv = new ScrollView(this);
        sv.setClipToPadding(false);
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dp(this, 12);
        content.setPadding(pad, Ui.dp(this, 4), pad, Ui.dp(this, 24));
        sv.addView(content);
        root.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(root);
        Ui.edgeToEdge(this, root, top, content, false);
        build();
    }

    private void build() {
        content.removeAllViews();
        int src = prefs.source();
        boolean bt = src == Prefs.SRC_BLE || src == Prefs.SRC_SPP;

        section("Zdroj sklonu");
        choice("Sklonoměr", SOURCES, src, i -> prefs.putInt("source", i));
        if (bt) {
            String name = prefs.deviceName().isEmpty() ? prefs.deviceAddress() : prefs.deviceName()
                    + "  (" + prefs.deviceAddress() + ")";
            action("Zařízení", name.isEmpty() ? "Nevybráno – klepněte a vyberte" : name, this::pickDevice);
            choice("Formát dat", PROTOCOLS, prefs.protocol(), i -> prefs.putInt("protocol", i));
            choice("Číslo bez jednotky znamená", new String[]{"Sklon v %", "Úhel ve stupních"},
                    prefs.plainDegrees() ? 1 : 0, i -> prefs.putBool("plain_deg", i == 1));
            choice("Úhel z WitMotion", new String[]{"Roll (lať podél osy Y senzoru)",
                    "Pitch (lať podél osy X senzoru)"}, prefs.witAxis(), i -> prefs.putInt("wit_axis", i));
        } else if (src == Prefs.SRC_PHONE) {
            choice("Poloha telefonu na lati", new String[]{"Podél lati (horní hrana vpravo)",
                    "Napříč (pravá hrana vpravo)"}, prefs.phoneAxis(), i -> prefs.putInt("phone_axis", i));
        }
        toggle("Obrátit znaménko", "Když displej ukazuje „klesá vpravo“ a vozovka klesá vlevo",
                prefs.invert(), on -> prefs.putBool("invert", on));
        double off = prefs.offsetDeg();
        action("Kalibrace", off == 0 ? "Bez korekce. Kalibruje se na obrazovce měření (⋮ → Kalibrace)."
                        : "Korekce " + Units.num(off, 3, true) + "° – klepnutím vynulujete",
                () -> {
                    if (prefs.offsetDeg() != 0) {
                        prefs.setOffsetDeg(0);
                        Ui.toast(this, "Korekce vynulována");
                        build();
                    }
                });

        section("Záznam bodu");
        number("Průměrování a ustálení", "s", prefs.getDouble("window_s", 1.5), 0.5, 10, "window_s",
                "Bod = průměr hodnot za tuto dobu; tak dlouho musí lať ležet v klidu.");
        number("Lať je v klidu, když se hodnoty liší nejvýš o", "%", prefs.stableSpread(), 0.01, 2,
                "stable_spread", null);
        number("Automatický záznam: nejmenší vzdálenost bodů", "m", prefs.autoSpacing(), 0, 500,
                "auto_spacing", "Auto zapíše bod, když lať položíte a jste aspoň tak daleko od posledního bodu.");
        toggle("Zapisovat tlačítkem hlasitosti", "Funguje i levná Bluetooth spoušť na selfie připevněná na lať",
                prefs.volumeKeys(), on -> prefs.putBool("volume_keys", on));

        section("Displej a zvuk");
        choice("Režim displeje", THEMES, prefs.themeMode(), i -> {
            prefs.setTheme(i);
            recreate();
        });
        toggle("Pípnout, když se lať ustálí", "Pak stačí stisknout Uložit, není třeba koukat na displej.",
                prefs.beepStable(), on -> prefs.putBool("beep_stable", on));
        toggle("Pípnout a zavibrovat po uložení a při výpadku sklonoměru", null, prefs.beep(),
                on -> prefs.putBool("beep", on));
        toggle("Říct uložený sklon nahlas", "Česky, převodem textu na řeč v telefonu.",
                prefs.voice(), on -> prefs.putBool("voice", on));

        section("Obrazovka měření");
        toggle("Mapa s mou polohou a změřenými body", "Podklad mapy se stahuje z internetu (pár MB na kilometr).",
                prefs.mapOn(), on -> prefs.putBool("map", on));
        choice("Podklad mapy", LiveMap.LAYERS, prefs.mapLayer(), i -> prefs.putInt("map_layer", i));
        int hide = prefs.autoHideS();
        int hideIdx = 0;
        for (int i = 0; i < HIDE_S.length; i++) if (HIDE_S[i] == hide) hideIdx = i;
        choice("Schovat ovládání (zůstane mapa, sklon a Uložit)", HIDE_LABELS, hideIdx,
                i -> prefs.putInt("auto_hide_s", HIDE_S[i]));

        section("Export");
        toggle("CSV s desetinnou čárkou a středníkem", "Pro český Excel. Vypnuto = tečka a čárka.",
                prefs.csvComma(), on -> prefs.putBool("csv_comma", on));

        section("O aplikaci");
        info("Sklony " + ExportActions.version(this) + "\n\n"
                + "Znaménko: kladný sklon = vozovka klesá vpravo ve směru staničení.\n\n"
                + "Bluetooth LE sklonoměr: aplikace sama pozná WitMotion (služba FFE5), "
                + "Nordic UART (ESP32 a podobné) a moduly HM-10/HC-08 (FFE0). Vlastní lať může "
                + "posílat textové řádky „S:2.45“ (sklon v %), „D:1.40“ (úhel ve °) a „BTN“ "
                + "(tlačítko na lati zapíše bod).\n\n"
                + "Mapa: knihovna Leaflet (licence BSD), podklady © Esri a © přispěvatelé OpenStreetMap.");
    }

    // ------------------------------------------------------------------ prvky

    interface IntPick {
        void pick(int i);
    }

    interface BoolPick {
        void pick(boolean on);
    }

    /** Nadpis sekce a nová karta pro její řádky. */
    private void section(String title) {
        TextView t = new TextView(this);
        t.setText(title);
        t.setAllCaps(true);
        t.setLetterSpacing(0.1f);
        t.setTextSize(12);
        t.setTypeface(android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.BOLD));
        t.setTextColor(Ui.color(this, R.attr.c_accent_text));
        t.setPadding(Ui.dp(this, 6), Ui.dp(this, 20), Ui.dp(this, 6), Ui.dp(this, 8));
        content.addView(t);
        group = new LinearLayout(this);
        group.setOrientation(LinearLayout.VERTICAL);
        group.setBackgroundResource(R.drawable.card_bg);
        group.setClipToOutline(true); // odezva na dotyk v zaoblených rozích
        content.addView(group);
    }

    /** Řádek do karty, mezi řádky tenká linka. */
    private void addToGroup(android.view.View v) {
        if (group.getChildCount() > 0) {
            android.view.View line = new android.view.View(this);
            line.setBackgroundColor(Ui.color(this, R.attr.c_hairline));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, Math.max(1, Ui.dp(this, 1)));
            lp.setMarginStart(Ui.dp(this, 16));
            group.addView(line, lp);
        }
        group.addView(v);
    }

    private LinearLayout row(String label, String sub) {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setMinimumHeight(Ui.dp(this, 64));
        r.setPadding(Ui.dp(this, 16), Ui.dp(this, 10), Ui.dp(this, 16), Ui.dp(this, 10));
        android.util.TypedValue tv = new android.util.TypedValue();
        getTheme().resolveAttribute(android.R.attr.selectableItemBackground, tv, true);
        r.setBackgroundResource(tv.resourceId);
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        TextView l = new TextView(this);
        l.setText(label);
        l.setTextSize(17);
        l.setTextColor(Ui.color(this, R.attr.c_text));
        texts.addView(l);
        if (sub != null && !sub.isEmpty()) {
            TextView s = new TextView(this);
            s.setText(sub);
            s.setTextSize(14);
            s.setTextColor(Ui.color(this, R.attr.c_text2));
            texts.addView(s);
        }
        r.addView(texts, new LinearLayout.LayoutParams(0, -2, 1));
        addToGroup(r);
        return r;
    }

    private void choice(String label, String[] options, int current, IntPick onPick) {
        int cur = Math.max(0, Math.min(options.length - 1, current));
        LinearLayout r = row(label, options[cur]);
        r.setOnClickListener(v -> Ui.dialog(this).setTitle(label)
                .setSingleChoiceItems(options, cur, (d, which) -> {
                    d.dismiss();
                    onPick.pick(which);
                    build();
                })
                .setNegativeButton("Zrušit", null)
                .show());
    }

    private void toggle(String label, String sub, boolean value, BoolPick onPick) {
        LinearLayout r = row(label, sub);
        Switch sw = new Switch(this);
        sw.setChecked(value);
        sw.setClickable(false);
        sw.setFocusable(false);
        r.addView(sw);
        r.setOnClickListener(v -> {
            sw.setChecked(!sw.isChecked());
            onPick.pick(sw.isChecked());
        });
    }

    private void action(String label, String sub, Runnable run) {
        row(label, sub).setOnClickListener(v -> run.run());
    }

    private void number(String label, String unit, double value, double min, double max, String key, String help) {
        String shown = Units.num(value, value == Math.rint(value) ? 0 : 2, true) + " " + unit;
        LinearLayout r = row(label, help == null ? shown : shown + "\n" + help);
        r.setOnClickListener(v -> {
            LinearLayout f = Ui.form(this);
            EditText e = Ui.numberField(f, label + " [" + unit + "]",
                    Units.num(value, value == Math.rint(value) ? 0 : 2, true));
            Ui.dialog(this).setTitle(label).setView(f)
                    .setPositiveButton("Uložit", (d, w) -> {
                        double x = Units.parse(e.getText().toString());
                        if (Double.isNaN(x) || x < min || x > max) {
                            Ui.toast(this, "Povolený rozsah " + Units.num(min, 2, true) + " – "
                                    + Units.num(max, 0, true) + " " + unit);
                            return;
                        }
                        prefs.putDouble(key, x);
                        build();
                    })
                    .setNegativeButton("Zrušit", null)
                    .show();
        });
    }

    private void info(String text) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(14);
        t.setTextColor(Ui.color(this, R.attr.c_text2));
        t.setPadding(Ui.dp(this, 16), Ui.dp(this, 14), Ui.dp(this, 16), Ui.dp(this, 14));
        t.setLineSpacing(0, 1.15f);
        addToGroup(t);
    }

    // ------------------------------------------------------------------ výběr zařízení

    private void pickDevice() {
        List<String> need = new ArrayList<>();
        if (Build.VERSION.SDK_INT >= 31) {
            if (checkSelfPermission(Manifest.permission.BLUETOOTH_SCAN) != PackageManager.PERMISSION_GRANTED) {
                need.add(Manifest.permission.BLUETOOTH_SCAN);
            }
            if (checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
                need.add(Manifest.permission.BLUETOOTH_CONNECT);
            }
        }
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            need.add(Manifest.permission.ACCESS_FINE_LOCATION);
            need.add(Manifest.permission.ACCESS_COARSE_LOCATION);
        }
        if (!need.isEmpty()) {
            requestPermissions(need.toArray(new String[0]), REQ_SCAN);
            return;
        }
        openPicker();
    }

    private void openPicker() {
        DevicePicker.show(this, prefs.source() == Prefs.SRC_BLE, (addr, name) -> {
            prefs.setDevice(addr, name);
            build();
        });
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] results) {
        super.onRequestPermissionsResult(code, perms, results);
        if (code != REQ_SCAN) return;
        boolean btOk = true;
        for (int i = 0; i < perms.length; i++) {
            if (results[i] != PackageManager.PERMISSION_GRANTED
                    && !perms[i].equals(Manifest.permission.ACCESS_COARSE_LOCATION)
                    && !(Build.VERSION.SDK_INT >= 31 && perms[i].equals(Manifest.permission.ACCESS_FINE_LOCATION))) {
                btOk = false;
            }
        }
        if (btOk) openPicker();
        else Ui.longToast(this, "Bez oprávnění k Bluetooth (a na starších Androidech k poloze) nelze sklonoměr najít.");
    }
}
