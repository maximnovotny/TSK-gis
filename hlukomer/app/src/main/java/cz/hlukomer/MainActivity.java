package cz.hlukomer;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.KeyguardManager;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Insets;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.view.WindowInsets;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** Hlavní obrazovka: velká hodnota, stupnice, souhrn, průběh a volby měření. */
public final class MainActivity extends Activity implements MeterService.Listener {
    static final String EXTRA_START = "start";
    private static final int REQ_MIC = 1;

    private Prefs prefs;
    private TextView status, caption, cat, level, unit, hint, warn, toggle;
    private TextView tLeq, tMax, tMin, tL10, tL90, tDur, lLeq, lMax, lMin, lL10, lL90;
    private TextView optWeight, optTime, optLimit, optCal;
    private LevelBar bar;
    private HistoryView history;
    private TextView calValue, calLive; // otevřený dialog kalibrace
    private long lastHistory;
    /**
     * Zobrazit nad zamčenou obrazovkou? V manifestu ano (oznámení měření pak aplikaci otevře
     * bez odemykání), za chodu jen během měření a do zhasnutí po něm.
     */
    private boolean lockShown = Build.VERSION.SDK_INT >= 27;
    private boolean started;
    private final MeterService.Listener lockWatch = this::overLock; // i když je obrazovka skrytá

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = new Prefs(this);
        setContentView(R.layout.activity_main);
        insets();
        status = findViewById(R.id.status);
        caption = findViewById(R.id.caption);
        cat = findViewById(R.id.cat);
        level = findViewById(R.id.level);
        unit = findViewById(R.id.unit);
        hint = findViewById(R.id.hint);
        warn = findViewById(R.id.warn);
        toggle = findViewById(R.id.toggle);
        tLeq = findViewById(R.id.t_leq);
        tMax = findViewById(R.id.t_max);
        tMin = findViewById(R.id.t_min);
        tL10 = findViewById(R.id.t_l10);
        tL90 = findViewById(R.id.t_l90);
        tDur = findViewById(R.id.t_dur);
        lLeq = findViewById(R.id.l_leq);
        lMax = findViewById(R.id.l_max);
        lMin = findViewById(R.id.l_min);
        lL10 = findViewById(R.id.l_l10);
        lL90 = findViewById(R.id.l_l90);
        optWeight = findViewById(R.id.opt_weight);
        optTime = findViewById(R.id.opt_time);
        optLimit = findViewById(R.id.opt_limit);
        optCal = findViewById(R.id.opt_cal);
        bar = findViewById(R.id.bar);
        history = findViewById(R.id.history);

        toggle.setOnClickListener(v -> {
            if (MeterService.running) MeterService.stop(this);
            else startMeasuring();
        });
        findViewById(R.id.share).setOnClickListener(v -> unlocked(this::share));
        findViewById(R.id.more).setOnClickListener(this::menu);
        optWeight.setOnClickListener(v -> {
            if (busy()) return;
            prefs.setWeighting(prefs.weighting() == Weighting.A ? Weighting.Z : Weighting.A);
            refresh();
        });
        optTime.setOnClickListener(v -> {
            if (busy()) return;
            prefs.setSlow(!prefs.slow());
            refresh();
        });
        optLimit.setOnClickListener(v -> {
            if (busy()) return;
            int sel = 0;
            for (int i = 0; i < Prefs.LIMITS.length; i++) if (Prefs.LIMITS[i] == prefs.limit()) sel = i;
            new AlertDialog.Builder(this)
                    .setTitle("Doba měření")
                    .setSingleChoiceItems(Prefs.LIMIT_LABELS, sel, (d, i) -> {
                        prefs.setLimit(Prefs.LIMITS[i]);
                        d.dismiss();
                        refresh();
                    })
                    .setNegativeButton("Zrušit", null)
                    .show();
        });
        optCal.setOnClickListener(v -> calibrate());
        boolean start = state == null && getIntent().getBooleanExtra(EXTRA_START, false);
        started = start; // ● z widgetu na zámku: obrazovka s žádostí o mikrofon musí být vidět
        overLock();
        MeterService.listen(lockWatch);
        if (start) startMeasuring();
    }

    @Override
    protected void onDestroy() {
        MeterService.unlisten(lockWatch);
        super.onDestroy();
    }

    /**
     * Během měření je obrazovka vidět i na zamčeném telefonu (jako navigace). Po zastavení
     * zůstane, dokud displej nezhasne, ať je vidět výsledek; bez měření ji zámek zakryje.
     */
    private void overLock() {
        boolean want = MeterService.running || (started && lockShown);
        if (want == lockShown) return;
        lockShown = want;
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(want);
        } else if (want) {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED);
        } else {
            getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED);
        }
    }

    /** Sdílení a nastavení otevírají jiné aplikace: na zamčeném telefonu nejdřív odemknout. */
    private void unlocked(Runnable then) {
        KeyguardManager km = (KeyguardManager) getSystemService(KEYGUARD_SERVICE);
        if (Build.VERSION.SDK_INT >= 26 && km != null && km.isKeyguardLocked()) {
            km.requestDismissKeyguard(this, new KeyguardManager.KeyguardDismissCallback() {
                @Override
                public void onDismissSucceeded() {
                    then.run();
                }
            });
        } else {
            then.run();
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if (intent.getBooleanExtra(EXTRA_START, false) && !MeterService.running) startMeasuring();
    }

    @Override
    protected void onStart() {
        super.onStart();
        started = true;
        overLock();
        MeterService.listen(this);
        refresh();
    }

    @Override
    protected void onStop() {
        MeterService.unlisten(this);
        started = false;
        overLock();
        super.onStop();
    }

    @Override
    public void onMeter() {
        refresh();
    }

    /** Volby vážení a odezvy se za běhu nemění (míchaly by se dvě různé veličiny). */
    private boolean busy() {
        if (!MeterService.running) return false;
        Toast.makeText(this, "Nejdřív zastavte měření", Toast.LENGTH_SHORT).show();
        return true;
    }

    // ------------------------------------------------------------------ měření

    private void startMeasuring() {
        List<String> need = new ArrayList<>();
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            need.add(Manifest.permission.RECORD_AUDIO);
        }
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                && !need.isEmpty()) {
            need.add(Manifest.permission.POST_NOTIFICATIONS); // oznámení s tlačítkem Zastavit
        }
        if (!need.isEmpty()) {
            requestPermissions(need.toArray(new String[0]), REQ_MIC);
            return;
        }
        MeterService.error = null;
        MeterService.start(this);
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] results) {
        super.onRequestPermissionsResult(code, perms, results);
        if (code != REQ_MIC) return;
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            MeterService.error = null;
            MeterService.start(this);
        } else if (!shouldShowRequestPermissionRationale(Manifest.permission.RECORD_AUDIO)) {
            new AlertDialog.Builder(this)
                    .setTitle("Mikrofon je zakázaný")
                    .setMessage("Hlukoměr měří mikrofonem. Povolte ho v nastavení aplikace: Oprávnění → Mikrofon.")
                    .setPositiveButton("Otevřít nastavení", (d, w) -> unlocked(() -> startActivity(
                            new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", getPackageName(), null)))))
                    .setNegativeButton("Zrušit", null)
                    .show();
        } else {
            Toast.makeText(this, "Bez mikrofonu nejde měřit", Toast.LENGTH_LONG).show();
        }
    }

    // ------------------------------------------------------------------ displej

    private void refresh() {
        LevelMeter m = MeterService.current;
        boolean run = MeterService.running && m != null;
        int w = m != null ? m.weighting : prefs.weighting();
        String wl = Report.letter(w);
        String f = (m != null ? m.slow : prefs.slow()) ? "S" : "F";
        lLeq.setText("L" + wl + "eq");
        lMax.setText("L" + wl + f + "max");
        lMin.setText("L" + wl + f + "min");
        lL10.setText("L" + wl + "10 · špičky");
        lL90.setText("L" + wl + "90 · pozadí");

        double now;
        if (m != null) {
            now = run ? m.level() : m.leq();
            caption.setText(run ? "Teď · " + (m.slow ? "Slow" : "Fast") : "Výsledek · L" + wl + "eq");
            unit.setText(Weighting.unit(w));
            tile(tLeq, m.leq());
            tile(tMax, m.max());
            tile(tMin, m.min());
            tile(tL10, m.percentile(10));
            tile(tL90, m.percentile(90));
            tDur.setText(Levels.duration(m.elapsedMs()));
            bar.set(run ? m.level() : Double.NaN, m.max(), m.leq());
            long t = System.currentTimeMillis();
            if (t - lastHistory >= 500 || !run) { // průběh stačí 2× za sekundu
                lastHistory = t;
                history.set(m.history(HistoryView.SLOTS), m.leq());
            }
            status.setText(run ? "Měří · " + Levels.duration(m.elapsedMs())
                    + (prefs.limit() > 0 ? " z " + Levels.duration(prefs.limit() * 1000L) : "")
                    : "Zastaveno · " + new SimpleDateFormat("HH:mm", Locale.ROOT).format(new Date(MeterService.startedAt)));
        } else {
            Prefs.Result r = prefs.result();
            now = r == null ? Double.NaN : r.leq;
            caption.setText(r == null ? "Připraveno" : "Poslední výsledek · L" + Report.letter(r.weighting) + "eq");
            unit.setText(Weighting.unit(r == null ? w : r.weighting));
            tile(tLeq, r == null ? Double.NaN : r.leq);
            tile(tMax, r == null ? Double.NaN : r.max);
            tile(tMin, r == null ? Double.NaN : r.min);
            tile(tL10, r == null ? Double.NaN : r.l10);
            tile(tL90, r == null ? Double.NaN : r.l90);
            tDur.setText(r == null ? "–" : Levels.duration(r.duration));
            bar.set(Double.NaN, r == null ? Double.NaN : r.max, r == null ? Double.NaN : r.leq);
            history.set(r == null ? new float[0] : r.history, r == null ? Double.NaN : r.leq);
            status.setText(r == null ? "Připraveno k měření"
                    : "Poslední měření " + new SimpleDateFormat("d. M. HH:mm", Locale.ROOT).format(new Date(r.end)));
        }
        boolean has = !Double.isNaN(now) && !Double.isInfinite(now);
        level.setText(Levels.fmt(now));
        level.setTextColor(has ? Levels.color(now) : getColor(R.color.text));
        int c = Levels.category(now);
        cat.setVisibility(has ? View.VISIBLE : View.INVISIBLE);
        cat.setText(Levels.LABELS[c]);
        cat.setBackgroundResource(MeterWidget.CHIPS[c]);
        cat.setTextColor(c == 4 ? 0xFFFFFFFF : 0xFF000000);
        hint.setText(has ? Levels.HINTS[c] : run ? "Spouštím mikrofon…"
                : "Stiskněte MĚŘIT. Měří se i se zhasnutým displejem; widget na ploše ukazuje hodnoty.");

        String err = MeterService.error;
        if (err == null && run && m.silent()) {
            err = "Mikrofon nedává žádný signál. Není vypnutý v rychlém nastavení (Přístup k mikrofonu), "
                    + "nebo ho nepoužívá jiná aplikace?";
        }
        warn.setVisibility(err == null ? View.GONE : View.VISIBLE);
        warn.setText(err);

        toggle.setText(run ? "■ Zastavit" : "● Měřit");
        toggle.setBackgroundResource(run ? R.drawable.btn_dark : R.drawable.btn_rec);
        optWeight.setText("Vážení\n" + Report.letter(prefs.weighting()));
        optTime.setText("Odezva\n" + (prefs.slow() ? "SLOW" : "FAST"));
        int lim = prefs.limit();
        optLimit.setText("Doba\n" + (lim == 0 ? "∞" : lim < 3600 ? lim / 60 + " min" : lim / 3600 + " h"));
        optCal.setText("Kalibrace\n" + Levels.signed(prefs.calibration()) + " dB");
        optWeight.setEnabled(!run);
        optTime.setEnabled(!run);
        optLimit.setEnabled(!run);
        optWeight.setAlpha(run ? 0.45f : 1);
        optTime.setAlpha(run ? 0.45f : 1);
        optLimit.setAlpha(run ? 0.45f : 1);
        if (calLive != null) {
            calLive.setText(run ? Levels.fmt(m.level()) + " " + Weighting.unit(m.weighting) : "Spusťte měření");
        }
    }

    private static void tile(TextView v, double db) {
        v.setText(Levels.fmt(db));
    }

    // ------------------------------------------------------------------ kalibrace

    /** Korekce citlivosti: telefon vedle kalibrovaného hlukoměru (nebo kalibrátoru 94 dB). */
    private void calibrate() {
        LinearLayout f = new LinearLayout(this);
        f.setOrientation(LinearLayout.VERTICAL);
        int p = dp(20);
        f.setPadding(p, dp(8), p, 0);
        TextView info = new TextView(this);
        info.setText("Položte telefon vedle kalibrovaného hlukoměru (nebo vložte mikrofon do kalibrátoru "
                + "94 dB) a upravte korekci, až obě hodnoty souhlasí. Korekce platí i pro změřené hodnoty.");
        info.setTextColor(getColor(R.color.text2));
        f.addView(info);
        calLive = new TextView(this);
        calLive.setTextSize(40);
        calLive.setGravity(Gravity.CENTER);
        calLive.setTypeface(android.graphics.Typeface.create("sans-serif-condensed", android.graphics.Typeface.BOLD));
        calLive.setPadding(0, dp(12), 0, dp(4));
        f.addView(calLive);
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER);
        calValue = new TextView(this);
        calValue.setTextSize(22);
        calValue.setGravity(Gravity.CENTER);
        calValue.setMinWidth(dp(96));
        double[] steps = {-1, -0.1, 0.1, 1};
        for (int i = 0; i < steps.length; i++) {
            if (i == 2) row.addView(calValue);
            double s = steps[i];
            TextView b = new TextView(this);
            b.setText((s > 0 ? "+" : "\u2212") + (Math.abs(s) < 1 ? "0,1" : "1"));
            b.setTextSize(18);
            b.setGravity(Gravity.CENTER);
            b.setTextColor(getColor(R.color.text));
            b.setBackgroundResource(R.drawable.opt_bg);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(56), dp(52));
            lp.setMargins(dp(3), 0, dp(3), 0);
            b.setOnClickListener(v -> {
                prefs.setCalibration(Math.round((prefs.calibration() + s) * 10) / 10.0);
                applyCalibration();
            });
            row.addView(b, lp);
        }
        f.addView(row);
        applyCalibration();
        AlertDialog d = new AlertDialog.Builder(this)
                .setTitle("Kalibrace")
                .setView(f)
                .setPositiveButton("Hotovo", null)
                .setNeutralButton("Výchozí", null)
                .create();
        d.setOnShowListener(x -> d.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v -> {
            prefs.setCalibration(0);
            applyCalibration();
        }));
        d.setOnDismissListener(x -> {
            calLive = null;
            calValue = null;
        });
        d.show();
        refresh();
    }

    private void applyCalibration() {
        LevelMeter m = MeterService.current;
        if (m != null) m.setOffset(prefs.offset());
        if (calValue != null) calValue.setText(Levels.signed(prefs.calibration()) + " dB");
        refresh();
        MeterWidget.updateAll(this);
    }

    // ------------------------------------------------------------------ nabídka

    private void menu(View anchor) {
        PopupMenu m = new PopupMenu(this, anchor);
        m.getMenu().add(0, 1, 0, "Přidat widget na plochu");
        m.getMenu().add(0, 2, 0, "Kalibrace");
        m.getMenu().add(0, 3, 0, "Jak přesně telefon měří");
        m.setOnMenuItemClickListener(item -> {
            switch (item.getItemId()) {
                case 1: unlocked(this::addWidget); return true;
                case 2: calibrate(); return true;
                case 3: about(); return true;
                default: return false;
            }
        });
        m.show();
    }

    private void addWidget() {
        AppWidgetManager wm = getSystemService(AppWidgetManager.class);
        if (Build.VERSION.SDK_INT >= 26 && wm != null && wm.isRequestPinAppWidgetSupported()) {
            wm.requestPinAppWidget(new ComponentName(this, MeterWidget.class), null, null);
        } else {
            new AlertDialog.Builder(this)
                    .setTitle("Widget na plochu")
                    .setMessage("Podržte prst na prázdném místě plochy → Widgety → Hlukoměr a přetáhněte ho na plochu.")
                    .setPositiveButton("OK", null)
                    .show();
        }
    }

    private void about() {
        new AlertDialog.Builder(this)
                .setTitle("Jak přesně telefon měří")
                .setMessage("Hlukoměr počítá hladinu akustického tlaku z mikrofonu s váhovým filtrem A "
                        + "(jako běžné hlukoměry) a odezvou Fast nebo Slow.\n\n"
                        + "• Výchozí citlivost odpovídá doporučení Androidu pro mikrofon rozpoznávání řeči. "
                        + "Telefony se liší, bez kalibrace může údaj ujet o 3–6 dB; po kalibraci proti "
                        + "hlukoměru zhruba ±2–3 dB.\n"
                        + "• Pod asi 30–35 dB(A) měří vlastní šum mikrofonu, nad asi 100–110 dB se mikrofon "
                        + "přebudí: údaj je pak nižší, než je skutečnost.\n"
                        + "• Pouzdro, kryt nebo prst přes mikrofon hodnotu sníží.\n\n"
                        + "LAeq = průměrná (ekvivalentní) hladina za dobu měření. LAFmax/LAFmin = nejvyšší "
                        + "a nejnižší okamžitá hladina. L10 = hladina překročená 10 % času (špičky), "
                        + "L90 = překročená 90 % času (pozadí).\n\n"
                        + "Na úřední měření (hygiena, stavební povolení) je potřeba hlukoměr třídy 1 "
                        + "a akreditovaná laboratoř.")
                .setPositiveButton("OK", null)
                .show();
    }

    // ------------------------------------------------------------------ sdílení

    private void share() {
        LevelMeter m = MeterService.current;
        if (m == null || m.seconds() == 0) {
            Prefs.Result r = prefs.result();
            if (r == null) {
                Toast.makeText(this, "Zatím není co sdílet: nejdřív měřte", Toast.LENGTH_SHORT).show();
                return;
            }
            String w = Report.letter(r.weighting);
            String text = "Měření hluku " + new SimpleDateFormat("d. M. yyyy HH:mm", Locale.ROOT).format(new Date(r.end))
                    + ", doba " + Levels.duration(r.duration) + "\nL" + w + "eq = " + Levels.fmt(r.leq)
                    + " dB, max " + Levels.fmt(r.max) + " dB, min " + Levels.fmt(r.min) + " dB, L" + w + "10 "
                    + Levels.fmt(r.l10) + " dB, L" + w + "90 " + Levels.fmt(r.l90) + " dB";
            startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain")
                    .putExtra(Intent.EXTRA_TEXT, text), "Sdílet výsledek"));
            return;
        }
        long start = MeterService.startedAt;
        String name = "hluk-" + new SimpleDateFormat("yyyyMMdd-HHmm", Locale.ROOT).format(new Date(start)) + ".csv";
        File dir = ShareProvider.dir(this);
        //noinspection ResultOfMethodCallIgnored
        dir.mkdirs();
        try (FileOutputStream os = new FileOutputStream(new File(dir, name))) {
            os.write(Report.csv(m, start, prefs.calibration()).getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            Toast.makeText(this, "Soubor nejde uložit", Toast.LENGTH_SHORT).show();
            return;
        }
        Intent send = new Intent(Intent.ACTION_SEND)
                .setType("text/csv")
                .putExtra(Intent.EXTRA_SUBJECT, "Měření hluku")
                .putExtra(Intent.EXTRA_TEXT, Report.summary(m, start, prefs.calibration()))
                .putExtra(Intent.EXTRA_STREAM, ShareProvider.uriFor(name))
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        startActivity(Intent.createChooser(send, "Sdílet měření"));
    }

    // ------------------------------------------------------------------ okraje obrazovky

    /** Android 15+ kreslí pod lišty: hlavičku odsadit od stavové lišty, pult od navigace. */
    private void insets() {
        if (Build.VERSION.SDK_INT < 30) return;
        getWindow().setDecorFitsSystemWindows(false);
        View root = findViewById(R.id.root), top = findViewById(R.id.top), deck = findViewById(R.id.deck);
        int tt = top.getPaddingTop(), db = deck.getPaddingBottom();
        root.setOnApplyWindowInsetsListener((v, in) -> {
            Insets bars = in.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            v.setPadding(bars.left, 0, bars.right, 0);
            top.setPadding(top.getPaddingLeft(), tt + bars.top, top.getPaddingRight(), top.getPaddingBottom());
            deck.setPadding(deck.getPaddingLeft(), deck.getPaddingTop(), deck.getPaddingRight(), db + bars.bottom);
            return WindowInsets.CONSUMED;
        });
    }

    private int dp(float v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
