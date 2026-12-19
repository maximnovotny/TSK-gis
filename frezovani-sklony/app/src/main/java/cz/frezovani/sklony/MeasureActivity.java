package cz.frezovani.sklony;

import android.Manifest;
import android.app.AlertDialog;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.location.Location;
import android.media.AudioManager;
import android.media.ToneGenerator;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.os.VibratorManager;
import android.provider.Settings;
import android.text.SpannableString;
import android.text.Spanned;
import android.transition.AutoTransition;
import android.transition.TransitionManager;
import android.view.HapticFeedbackConstants;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * Měření v terénu: živý sklon, mapa s polohou a změřenými body, zápis bodů tlačítkem, hlasitostí,
 * tlačítkem na lati nebo automaticky. Po chvíli bez dotyku zůstane jen mapa, sklon a Uložit.
 */
public final class MeasureActivity extends ThemedActivity implements SensorHub.Listener, Gps.Listener {
    static final String EXTRA_PROJECT = "project";
    private static final int REQ_PERMS = 1;

    private Db db;
    private Prefs prefs;
    private SensorHub hub;
    private Gps gps;
    private Project project;
    private Point last;
    private int count;

    private TextView slopeView, directionView, stableView, detailView, sensorView, gpsView;
    private SlopeGauge gauge;
    private TextView chainageView, distanceView, countView, mapGps;
    private TextView targetView, targetLabel, deviationView;
    private EditText noteView;
    private CompoundButton autoSwitch;

    private final Handler main = new Handler(Looper.getMainLooper());
    private boolean refreshPending;
    private final Runnable refresh = () -> {
        refreshPending = false;
        refreshLive();
    };
    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            refreshLive();
            refreshGps();
            main.postDelayed(this, 1000);
        }
    };

    private boolean started;
    /** Pro jaký zdroj už jsme o oprávnění žádali (po změně zdroje se zeptáme znovu). */
    private int askedPermsFor = -1;
    private boolean askedBluetooth;
    private ToneGenerator tone;

    // Automatický záznam
    private boolean movedSinceRecord = true;
    private long lastRecordTime;
    private long lastAutoHint;

    /** Ručně zadané staničení příštího bodu (u staničníku), jinak NaN. */
    private double nextChainage = Double.NaN;

    private Calibration calibration;

    // Mapa a režim „jen to nejdůležitější“
    private LiveMap map;
    private View mapFrame, valueFrame;
    private TextView mapMsg;
    private ImageButton focusBtn, mapFocusBtn;
    private boolean focus;
    /** Co se při zjednodušení schová. */
    private static final int[] EXTRAS = {R.id.header, R.id.chips, R.id.detail, R.id.info, R.id.note_row};
    private final Runnable autoHide = this::autoHide;
    /** OnBackInvokedCallback (Android 13+), dokud je ovládání schované. */
    private Object backCallback;
    /** Potvrzení po uložení bodu (ukazuje se místo stavu ustálení). */
    private String savedText;
    private boolean savedOk = true;
    private long savedUntil;

    // Semafor: zelená = v pořádku, žlutá = pozor/čekej, červená = stop/bez signálu
    private static final int OK = 0, WARN = 1, BAD = 2;
    /** Barvy semaforu načtené při vytvoření (pozadí, text) pro OK, WARN, BAD. */
    private final int[] semBg = new int[3], semFg = new int[3];
    /** Ikony semaforu (✓, přesýpací hodiny, výstraha) a tečky kontrolek, obarvené předem. */
    private final Drawable[] semIcon = new Drawable[3], led = new Drawable[3];
    private int pillBg, pillFg, dirPos, dirNeg, dirNone;
    // Zvuk a vibrace bez dívání na displej
    private boolean wasStable, hadData;
    private long lastStableBeep;
    private Voice voice;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        db = Db.get(this);
        prefs = new Prefs(this);
        hub = SensorHub.get(this);
        gps = new Gps(this, this);
        project = db.project(getIntent().getLongExtra(EXTRA_PROJECT, -1));
        if (project == null) {
            finish();
            return;
        }
        setContentView(R.layout.activity_measure);
        Ui.edgeToEdge(this, findViewById(R.id.root), findViewById(R.id.top), findViewById(R.id.deck), true);
        loadColors();
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        ((TextView) findViewById(R.id.title)).setText(project.name);
        ((TextView) findViewById(R.id.subtitle)).setText(project.road.isEmpty()
                ? "Začátek km " + Units.chainage(project.startChainage) : project.road);
        slopeView = findViewById(R.id.slope);
        gauge = findViewById(R.id.gauge);
        targetView = findViewById(R.id.target);
        targetLabel = findViewById(R.id.target_label);
        deviationView = findViewById(R.id.deviation);
        directionView = findViewById(R.id.direction);
        stableView = findViewById(R.id.stable);
        detailView = findViewById(R.id.detail);
        sensorView = findViewById(R.id.sensor_state);
        gpsView = findViewById(R.id.gps_state);
        chainageView = findViewById(R.id.chainage);
        distanceView = findViewById(R.id.distance);
        countView = findViewById(R.id.count);
        noteView = findViewById(R.id.note);
        autoSwitch = findViewById(R.id.auto);
        mapFrame = findViewById(R.id.map_frame);
        valueFrame = findViewById(R.id.value_frame);
        mapMsg = findViewById(R.id.map_msg);
        focusBtn = findViewById(R.id.focus_toggle);
        mapFocusBtn = findViewById(R.id.map_focus);
        mapGps = findViewById(R.id.map_gps);
        // Místo pro nejširší hodnotu, zarovnání vpravo: desetinná čárka při změnách nestojí jinde.
        slopeView.setMinWidth((int) Math.ceil(slopeView.getPaint().measureText("−88,88")));

        findViewById(R.id.back).setOnClickListener(v -> finish());
        findViewById(R.id.more).setOnClickListener(this::showMenu);
        findViewById(R.id.record).setOnClickListener(v -> {
            tap(v);
            record("ruční");
        });
        findViewById(R.id.undo).setOnClickListener(v -> confirmUndo());
        findViewById(R.id.chainage_box).setOnClickListener(v -> askNextChainage());
        findViewById(R.id.target_box).setOnClickListener(v -> askTarget());
        sensorView.setOnClickListener(v -> sensorHelp());
        gpsView.setOnClickListener(v -> gpsHelp());
        View.OnClickListener toggleFocus = v -> {
            tap(v);
            setFocus(!focus);
        };
        focusBtn.setOnClickListener(toggleFocus);
        mapFocusBtn.setOnClickListener(toggleFocus);
        findViewById(R.id.map_center).setOnClickListener(v -> {
            tap(v);
            if (map != null) map.center();
        });
        findViewById(R.id.map_layers).setOnClickListener(v -> {
            tap(v);
            switchLayer();
        });
        // Ťuknutí: Slunce ↔ naposledy zvolený tmavý motiv (Noc nebo CRT). Podržení: výběr ze všech tří.
        ImageButton themeBtn = findViewById(R.id.theme_toggle);
        boolean dark = Ui.night(this);
        boolean nextCrt = !dark && prefs.darkTheme() == Prefs.THEME_CRT;
        themeBtn.setImageResource(dark ? R.drawable.ic_sun : nextCrt ? R.drawable.ic_crt : R.drawable.ic_moon);
        themeBtn.setContentDescription(getString(dark ? R.string.theme_sun
                : nextCrt ? R.string.theme_crt : R.string.theme_night));
        themeBtn.setOnClickListener(v -> {
            tap(v);
            prefs.setTheme(dark ? Prefs.THEME_SUN : prefs.darkTheme());
            recreate();
        });
        themeBtn.setOnLongClickListener(v -> {
            chooseTheme();
            return true;
        });
        noteView.setOnEditorActionListener((v, action, ev) -> {
            if (action != EditorInfo.IME_ACTION_DONE) return false;
            InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) imm.hideSoftInputFromWindow(v.getWindowToken(), 0);
            findViewById(R.id.root).requestFocus(); // poznámka už nedrží ovládání rozbalené
            poke();
            return true;
        });
        autoSwitch.setChecked(prefs.autoRecord());
        autoSwitch.setOnCheckedChangeListener((b, on) -> {
            tap(b);
            prefs.putBool("auto", on);
            movedSinceRecord = true;
            if (on) {
                Ui.longToast(this, "Bod se zapíše sám, když lať položíte a ustálí se, nejdřív "
                        + Units.num(prefs.autoSpacing(), 0, true) + " m od posledního bodu.");
            }
        });
        setupMap();
        reloadPoints();
        refreshTarget();
        if (state != null) {
            nextChainage = state.getDouble("next_chainage", Double.NaN);
            if (state.getBoolean("focus")) setFocus(true);
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putDouble("next_chainage", nextChainage); // přežije přepnutí Slunce/Noc
        out.putBoolean("focus", focus);
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (project == null) return;
        List<String> need = missingPermissions();
        if (!need.isEmpty() && askedPermsFor != prefs.source()) {
            askedPermsFor = prefs.source();
            requestPermissions(need.toArray(new String[0]), REQ_PERMS);
        } else {
            startAll();
        }
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] results) {
        super.onRequestPermissionsResult(code, perms, results);
        if (code == REQ_PERMS && !isFinishing()) startAll();
    }

    private List<String> missingPermissions() {
        List<String> out = new ArrayList<>();
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            out.add(Manifest.permission.ACCESS_FINE_LOCATION);
            out.add(Manifest.permission.ACCESS_COARSE_LOCATION);
        }
        int src = prefs.source();
        if (Build.VERSION.SDK_INT >= 31 && (src == Prefs.SRC_BLE || src == Prefs.SRC_SPP)
                && checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
            out.add(Manifest.permission.BLUETOOTH_CONNECT);
        }
        if (Build.VERSION.SDK_INT >= 31 && src == Prefs.SRC_BLE
                && checkSelfPermission(Manifest.permission.BLUETOOTH_SCAN) != PackageManager.PERMISSION_GRANTED) {
            out.add(Manifest.permission.BLUETOOTH_SCAN); // krátké hledání před připojením
        }
        return out;
    }

    private void startAll() {
        if (started) return;
        started = true;
        hub.addListener(this);
        hub.acquire();
        gps.start();
        try {
            tone = new ToneGenerator(AudioManager.STREAM_NOTIFICATION, 90);
        } catch (RuntimeException e) {
            tone = null;
        }
        askBluetoothIfOff();
        if (prefs.voice()) {
            try {
                voice = new Voice(this);
            } catch (RuntimeException e) {
                voice = null;
            }
        }
        setupMap(); // nastavení se mohlo změnit
        if (map != null) map.setLayer(prefs.mapLayer());
        Project fresh = db.project(project.id); // cíl se mohl změnit v seznamu bodů
        if (fresh != null) project = fresh;
        refreshTarget();
        reloadPoints(); // body se mohly mezitím upravit v seznamu
        main.post(tick);
        refreshState();
        poke();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (map != null) map.onResume();
    }

    @Override
    protected void onPause() {
        if (map != null) map.onPause();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        destroyMap();
        super.onDestroy();
    }

    @Override
    protected void onStop() {
        super.onStop();
        if (!started) return;
        started = false;
        main.removeCallbacks(tick);
        main.removeCallbacks(refresh);
        main.removeCallbacks(autoHide);
        refreshPending = false;
        hub.removeListener(this);
        hub.release();
        gps.stop();
        hadData = false;
        wasStable = false;
        if (voice != null) {
            voice.shutdown();
            voice = null;
        }
        if (tone != null) {
            tone.release();
            tone = null;
        }
    }

    private void askBluetoothIfOff() {
        int src = prefs.source();
        if (askedBluetooth || (src != Prefs.SRC_BLE && src != Prefs.SRC_SPP)) return;
        BluetoothManager bm = (BluetoothManager) getSystemService(Context.BLUETOOTH_SERVICE);
        BluetoothAdapter ad = bm == null ? null : bm.getAdapter();
        if (ad == null) return;
        try {
            if (!ad.isEnabled()) {
                askedBluetooth = true;
                startActivity(new Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE));
            }
        } catch (SecurityException | android.content.ActivityNotFoundException ignored) {
        }
    }

    private void reloadPoints() {
        last = db.lastPoint(project.id);
        count = db.count(project.id);
        countView.setText(String.valueOf(count));
        View undo = findViewById(R.id.undo);
        undo.setEnabled(last != null);
        undo.setAlpha(last != null ? 1f : 0.35f);
        if (map != null) map.setPoints(db.points(project.id));
        refreshGps();
    }

    // ------------------------------------------------------------------ data ze senzoru

    @Override
    public void onSample(double pct, double rawDeg) {
        if (calibration != null) calibration.update();
        checkAuto();
        if (!refreshPending) {
            refreshPending = true;
            main.postDelayed(refresh, 120);
        }
    }

    @Override
    public void onButton() {
        record("tlačítko lati");
    }

    @Override
    public void onSourceState() {
        refreshState();
    }

    @Override
    public void onGps() {
        refreshGps();
    }

    private void checkAuto() {
        if (!autoSwitch.isChecked()) return;
        long win = prefs.windowMs();
        double maxSpread = prefs.stableSpread();
        Stability.Stats s = hub.stats(win);
        boolean stable = Stability.isStable(s, win, maxSpread);
        if (!stable && s.count > 0 && s.spread() > maxSpread * 3) movedSinceRecord = true;
        long now = System.currentTimeMillis();
        if (!stable || !movedSinceRecord || now - lastRecordTime < win) return;
        Location loc = gps.fresh();
        double spacing = prefs.autoSpacing();
        if (last != null && last.hasPos() && loc != null && spacing > 0) {
            double d = Units.distance(last.lat, last.lon, loc.getLatitude(), loc.getLongitude());
            if (d < spacing) {
                if (now - lastAutoHint > 4000) {
                    lastAutoHint = now;
                    sem(stableView, "JEŠTĚ " + Units.num(spacing - d, 0, true) + " M K DALŠÍMU BODU", WARN);
                }
                return;
            }
        }
        record("auto");
    }

    // ------------------------------------------------------------------ zápis

    private void record(String how) {
        if (!hub.fresh()) {
            errorFeedback();
            say("Sklonoměr neposílá data");
            Ui.longToast(this, "Senzor neposílá data. Zkontrolujte sklonoměr, nebo zadejte sklon ručně (nabídka ⋮).");
            return;
        }
        long win = prefs.windowMs();
        Stability.Stats s = hub.stats(win);
        Stability.Stats raw = hub.rawStats(win);
        Point p = new Point();
        p.projectId = project.id;
        p.time = System.currentTimeMillis();
        p.slope = s.count > 0 ? s.mean : hub.lastPct();
        p.spread = s.spread();
        p.raw = raw.count > 0 ? raw.mean : Double.NaN;
        p.source = hub.sourceTag() + " · " + how;
        save(p);
        if (!Stability.isStable(s, win, prefs.stableSpread())) {
            Ui.toast(this, "Zapsáno, ale lať se hýbala (rozptyl " + Units.pct(p.spread) + " %)");
        }
    }

    private void save(Point p) {
        Location loc = gps.fresh();
        if (loc != null) {
            p.lat = loc.getLatitude();
            p.lon = loc.getLongitude();
            if (loc.hasAltitude()) p.alt = loc.getAltitude();
            if (loc.hasAccuracy()) p.acc = loc.getAccuracy();
            p.sats = gps.satsUsed;
        }
        if (!Double.isNaN(nextChainage)) {
            p.chainage = nextChainage;
            nextChainage = Double.NaN;
        } else {
            p.chainage = Chainage.next(project, last, p.lat, p.lon);
        }
        p.note = noteView.getText().toString().trim();
        if (project.hasTarget()) {
            p.target = project.target;
            p.tol = project.tol;
        }
        db.insertPoint(p);
        noteView.setText("");
        movedSinceRecord = false;
        lastRecordTime = System.currentTimeMillis();
        boolean inTol = p.inTolerance();
        okFeedback(inTol);
        savedOk = inTol;
        savedText = inTol ? "ULOŽENO · BOD " + p.seq + " · " + shown(p.slope) + " %"
                : "ULOŽENO · BOD " + p.seq + " · MIMO TOLERANCI";
        savedUntil = lastRecordTime + 2500;
        String spoken = "Bod " + p.seq + ". " + Units.pct(Math.abs(p.slope)) + " procenta, "
                + Units.direction(p.slope).replaceAll("[↘↙]", "").trim();
        if (p.hasTarget()) {
            double dev = p.deviation();
            spoken += inTol ? ". V toleranci." : ". Mimo toleranci, odchylka "
                    + (dev > 0 ? "plus " : "minus ") + Units.pct(Math.abs(dev)) + ".";
        }
        say(spoken);
        reloadPoints();
        refreshLive();
    }

    private void confirmUndo() {
        if (last == null) return;
        Point p = last;
        Ui.dialog(this)
                .setTitle("Smazat poslední bod?")
                .setMessage("Bod č. " + p.seq + " · km " + Units.chainage(p.chainage) + " · "
                        + Units.pct(p.slope) + " %")
                .setPositiveButton("Smazat", (d, w) -> {
                    db.deletePoint(p.id);
                    movedSinceRecord = true;
                    reloadPoints();
                    refreshLive();
                })
                .setNegativeButton("Zrušit", null)
                .show();
    }

    /** Po uložení: jedno pípnutí; mimo toleranci dvojité a delší vibrace. */
    private void okFeedback(boolean inTolerance) {
        if (!prefs.beep()) return;
        if (tone != null) {
            tone.startTone(inTolerance ? ToneGenerator.TONE_PROP_BEEP : ToneGenerator.TONE_PROP_BEEP2,
                    inTolerance ? 150 : 400);
        }
        vibrate(inTolerance ? 80 : 250);
    }

    private void errorFeedback() {
        if (!prefs.beep()) return;
        if (tone != null) tone.startTone(ToneGenerator.TONE_PROP_NACK, 300);
        vibrate(300);
    }

    /** Krátké pípnutí: lať leží a hodnota je ustálená, jde uložit (není třeba koukat na displej). */
    private void stableFeedback() {
        if (tone != null) tone.startTone(ToneGenerator.TONE_PROP_ACK, 120);
        vibrate(40);
    }

    private void say(String text) {
        if (voice != null) voice.say(text);
    }

    private static void tap(View v) {
        v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
    }

    /** Sklon pro displej se skutečným znaménkem minus. */
    private static String shown(double pct) {
        return Units.pct(pct).replace('-', '−');
    }

    /** Přesnost GPS: pod metr v centimetrech (RTK přijímač), jinak v metrech. */
    static String accuracy(float a) {
        return a < 1 ? Math.round(a * 100) + " cm" : Units.num(a, a < 10 ? 1 : 0, true) + " m";
    }

    @SuppressWarnings("deprecation")
    private void vibrate(long ms) {
        Vibrator v;
        if (Build.VERSION.SDK_INT >= 31) {
            VibratorManager vm = (VibratorManager) getSystemService(Context.VIBRATOR_MANAGER_SERVICE);
            v = vm == null ? null : vm.getDefaultVibrator();
        } else {
            v = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);
        }
        if (v == null || !v.hasVibrator()) return;
        if (Build.VERSION.SDK_INT >= 26) v.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE));
        else v.vibrate(ms);
    }

    // ------------------------------------------------------------------ zobrazení

    private void refreshLive() {
        if (slopeView == null) return;
        long win = prefs.windowMs();
        long now = System.currentTimeMillis();
        boolean fresh = hub.fresh();
        if (hadData && !fresh && started) {
            // Výpadek sklonoměru uprostřed měření: ozvat se, i když se nikdo nedívá.
            errorFeedback();
            say("Sklonoměr neposílá data");
        }
        hadData = fresh;
        if (!fresh) {
            slopeView.setText("–");
            directionView.setText("");
            deviationView.setVisibility(View.GONE);
            gauge.clear();
            sem(stableView, hub.isRunning() ? "BEZ DAT ZE SKLONOMĚRU" : "SKLONOMĚR VYPNUTÝ", BAD);
            wasStable = false;
        } else {
            Stability.Stats quick = hub.stats(500);
            double value = quick.count > 0 ? quick.mean : hub.lastPct();
            slopeView.setText(shown(value));
            directionView.setText(Units.direction(value));
            directionView.setTextColor(Math.abs(value) < 0.005 ? dirNone : value > 0 ? dirPos : dirNeg);
            Stability.Stats s = hub.stats(win);
            boolean stable = Stability.isStable(s, win, prefs.stableSpread());
            gauge.set(value, stable ? SlopeGauge.OK : SlopeGauge.WARN);
            showDeviation(value);
            if (stable && !wasStable && started && prefs.beepStable() && !autoSwitch.isChecked()
                    && now - lastStableBeep > 2000 && now - lastRecordTime > win) {
                lastStableBeep = now;
                stableFeedback();
            }
            wasStable = stable;
            if (now < savedUntil) {
                sem(stableView, savedText, savedOk ? OK : WARN);
            } else if (stable) {
                if (now - lastAutoHint > 4000 || !autoSwitch.isChecked()) {
                    sem(stableView, autoSwitch.isChecked() ? "USTÁLENO – UKLÁDÁM" : "USTÁLENO – ULOŽ BOD", OK);
                }
            } else {
                sem(stableView, "LAŤ SE HÝBE – POČKEJ", WARN);
            }
        }
        StringBuilder det = new StringBuilder();
        if (hub.detail != null) det.append(hub.detail);
        double off = prefs.offsetDeg();
        if (off != 0) {
            if (det.length() > 0) det.append('\n');
            det.append("Kalibrace: korekce ").append(Units.num(off, 3, true)).append("°");
        }
        if (prefs.invert()) {
            if (det.length() > 0) det.append('\n');
            det.append("Znaménko obráceno");
        }
        detailView.setText(det);
        detailView.setVisibility(focus || det.length() == 0 ? View.GONE : View.VISIBLE);
        refreshChainage();
        refreshState();
    }

    private void refreshState() {
        if (sensorView == null) return;
        int st = hub.state;
        if (st == SlopeSource.ST_RUNNING && hub.fresh()) {
            pill(sensorView, hub.stateText, OK);
        } else if (st == SlopeSource.ST_RUNNING) {
            pill(sensorView, "Sklonoměr neposílá data", BAD);
        } else if (st == SlopeSource.ST_CONNECTING) {
            pill(sensorView, hub.stateText, WARN);
        } else {
            pill(sensorView, hub.stateText, BAD);
        }
    }

    private void refreshGps() {
        if (gpsView == null) return;
        String text, shortText;
        int level;
        if (!gps.hasPermission()) {
            text = "GPS: chybí oprávnění";
            shortText = "BEZ GPS";
            level = BAD;
        } else if (!gps.enabled()) {
            text = "GPS vypnuté – klepněte";
            shortText = "GPS VYPNUTÉ";
            level = BAD;
        } else {
            Location loc = gps.fresh();
            String sats = gps.satsUsed >= 0 ? " · " + gps.satsUsed + " sat" : "";
            if (loc == null) {
                text = "Hledám GPS…" + sats;
                shortText = "BEZ GPS";
                level = BAD;
            } else if (!loc.hasAccuracy()) {
                text = "GPS" + sats;
                shortText = "GPS";
                level = WARN;
            } else {
                float a = loc.getAccuracy();
                shortText = "GPS ±" + accuracy(a);
                text = shortText + sats;
                level = a <= 5 ? OK : a <= 15 ? WARN : BAD;
            }
        }
        pill(gpsView, text, level);
        pill(mapGps, shortText, level);
        refreshChainage();
        updateMap();
    }

    // ------------------------------------------------------------------ mapa

    private void setupMap() {
        boolean on = prefs.mapOn();
        mapFrame.setVisibility(on ? View.VISIBLE : View.GONE);
        focusBtn.setVisibility(on ? View.GONE : View.VISIBLE);
        // Bez mapy dostane volné místo sklon (jako dřív).
        LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) valueFrame.getLayoutParams();
        lp.height = on ? ViewGroup.LayoutParams.WRAP_CONTENT : 0;
        lp.weight = on ? 0 : 1;
        valueFrame.setLayoutParams(lp);
        if (!on) {
            destroyMap();
            return;
        }
        if (map != null) return;
        try {
            map = new LiveMap(this, findViewById(R.id.map_holder), prefs.mapLayer(), Ui.crt(this) ? "night crt"
                    : Ui.night(this) ? "night" : "day",
                    ExportActions.version(this), this::onMapGone);
            mapMsg.setVisibility(View.GONE);
        } catch (Exception e) {
            // Chybí nebo se právě aktualizuje Android System WebView: měřit jde dál, jen bez mapy.
            map = null;
            mapMsg.setText("Mapu teď nelze zobrazit (v telefonu chybí nebo se aktualizuje "
                    + "Android System WebView). Měřit můžete normálně.");
            mapMsg.setVisibility(View.VISIBLE);
        }
    }

    private void destroyMap() {
        if (map == null) return;
        map.destroy();
        map = null;
    }

    private void onMapGone() {
        destroyMap();
        mapMsg.setText("Mapa spadla. Otevřete měření znovu, nebo měřte dál bez ní.");
        mapMsg.setVisibility(View.VISIBLE);
    }

    private void updateMap() {
        if (map == null) return;
        if (!gps.hasPermission()) {
            map.gpsMessage("Bez oprávnění k poloze se na mapě neukážu. Klepněte na stav GPS.");
        } else if (!gps.enabled()) {
            map.gpsMessage("Poloha (GPS) je v telefonu vypnutá.");
        } else {
            Location loc = gps.fresh();
            if (loc != null) map.position(loc);
            else map.gpsMessage("Čekám na polohu GPS…");
        }
    }

    private void switchLayer() {
        int next = (prefs.mapLayer() + 1) % LiveMap.LAYERS.length;
        prefs.putInt("map_layer", next);
        if (map != null) map.setLayer(next);
        Ui.toast(this, LiveMap.LAYERS[next]);
    }

    // ------------------------------------------------------------------ jen mapa, sklon a Uložit

    /** Schová (true) nebo vrátí (false) všechno kromě mapy, sklonu a tlačítka Uložit. */
    private void setFocus(boolean on) {
        if (focus == on) return;
        focus = on;
        ViewGroup root = findViewById(R.id.root);
        TransitionManager.beginDelayedTransition(root, new AutoTransition().setDuration(180));
        for (int id : EXTRAS) findViewById(id).setVisibility(on ? View.GONE : View.VISIBLE);
        if (!on && detailView.getText().length() == 0) detailView.setVisibility(View.GONE);
        mapGps.setVisibility(on ? View.VISIBLE : View.GONE); // GPS semafor zůstane vidět na mapě
        for (ImageButton b : new ImageButton[]{focusBtn, mapFocusBtn}) {
            b.setImageResource(on ? R.drawable.ic_unfocus : R.drawable.ic_focus);
            b.setContentDescription(getString(on ? R.string.show_all : R.string.focus));
        }
        updateBackCallback();
        if (on) main.removeCallbacks(autoHide);
        else poke();
    }

    /** Odpočet do schování ovládání začne znovu (každý dotyk). */
    private void poke() {
        main.removeCallbacks(autoHide);
        int s = prefs.autoHideS();
        if (started && !focus && s > 0) main.postDelayed(autoHide, s * 1000L);
    }

    private void autoHide() {
        if (!started || focus) return;
        if (!hasWindowFocus() || noteView.hasFocus()) {
            poke(); // otevřený dialog nebo psaní poznámky: počkat
            return;
        }
        setFocus(true);
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent ev) {
        if (ev.getActionMasked() == MotionEvent.ACTION_DOWN) poke();
        return super.dispatchTouchEvent(ev);
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) poke();
    }

    /** Zpět při schovaném ovládání ho jen vrátí (Android 13+ přes OnBackInvokedDispatcher). */
    private void updateBackCallback() {
        if (Build.VERSION.SDK_INT < 33) return;
        android.window.OnBackInvokedDispatcher d = getOnBackInvokedDispatcher();
        if (focus && backCallback == null) {
            android.window.OnBackInvokedCallback cb = () -> setFocus(false);
            d.registerOnBackInvokedCallback(android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT, cb);
            backCallback = cb;
        } else if (!focus && backCallback != null) {
            d.unregisterOnBackInvokedCallback((android.window.OnBackInvokedCallback) backCallback);
            backCallback = null;
        }
    }

    @Override
    @SuppressWarnings("deprecation")
    @android.annotation.SuppressLint("GestureBackNavigation") // od Androidu 13 řeší updateBackCallback
    public void onBackPressed() {
        // Jen do Androidu 12: aplikace má enableOnBackInvokedCallback, od 13 se tohle nevolá.
        if (focus) setFocus(false);
        else super.onBackPressed();
    }

    private void refreshChainage() {
        if (chainageView == null) return;
        Location loc = gps.fresh();
        double lat = loc == null ? Double.NaN : loc.getLatitude();
        double lon = loc == null ? Double.NaN : loc.getLongitude();
        if (!Double.isNaN(nextChainage)) {
            chainageView.setText(Units.chainage(nextChainage) + " ✎");
        } else {
            chainageView.setText(Units.chainage(Chainage.next(project, last, lat, lon)));
        }
        if (last != null && last.hasPos() && loc != null) {
            double d = Units.distance(last.lat, last.lon, lat, lon);
            distanceView.setText(Units.num(d, d < 100 ? 1 : 0, true) + " m");
        } else {
            distanceView.setText("–");
        }
    }

    /** Výběr režimu displeje podržením tlačítka v hlavičce. */
    private void chooseTheme() {
        String[] names = {"Slunce – bílá a černá", "Noc – černá a tlumená červená", "CRT – zelený displej"};
        int[] modes = {Prefs.THEME_SUN, Prefs.THEME_NIGHT, Prefs.THEME_CRT};
        int now = ThemedActivity.effective(getApplicationContext());
        int checked = now == Prefs.THEME_CRT ? 2 : now == Prefs.THEME_NIGHT ? 1 : 0;
        new AlertDialog.Builder(this)
                .setTitle("Režim displeje")
                .setSingleChoiceItems(names, checked, (d, i) -> {
                    d.dismiss();
                    if (i == checked) return;
                    prefs.setTheme(modes[i]);
                    recreate();
                })
                .setNegativeButton("Zrušit", null)
                .show();
    }

    private void loadColors() {
        int[] bg = {R.attr.c_sem_good, R.attr.c_sem_warn, R.attr.c_sem_bad};
        int[] fg = {R.attr.c_on_good, R.attr.c_on_warn, R.attr.c_on_bad};
        int[] icons = {R.drawable.ic_check, R.drawable.ic_wait, R.drawable.ic_alert};
        int[] leds = {Ui.color(this, R.attr.c_led_good), Ui.color(this, R.attr.c_led_warn),
                Ui.color(this, R.attr.c_on_bad)};
        int iconSize = Ui.dp(this, 26), dot = Ui.dp(this, 10);
        for (int i = 0; i < 3; i++) {
            semBg[i] = Ui.color(this, bg[i]);
            semFg[i] = Ui.color(this, fg[i]);
            Drawable d = getDrawable(icons[i]).mutate();
            d.setTint(semFg[i]);
            d.setBounds(0, 0, iconSize, iconSize);
            semIcon[i] = d;
            GradientDrawable g = new GradientDrawable();
            g.setShape(GradientDrawable.OVAL);
            g.setColor(leds[i]);
            g.setBounds(0, 0, dot, dot);
            led[i] = g;
        }
        pillBg = Ui.color(this, R.attr.c_panel2);
        pillFg = Ui.color(this, R.attr.c_on_panel);
        dirPos = Ui.color(this, R.attr.c_gauge_pos);
        dirNeg = Ui.color(this, R.attr.c_gauge_neg);
        dirNone = Ui.color(this, R.attr.c_text2);
    }

    /** Semafor: plná barva, ikona a krátký text (OK zelená ✓, WARN žlutá ⌛, BAD červená !). */
    private void sem(TextView v, String text, int level) {
        show(v, text, level, semIcon[level], semBg[level], semFg[level], Ui.dp(this, 10));
    }

    /** Kontrolka na grafitu: tečka v barvě semaforu; při chybě celá červená. */
    private void pill(TextView v, String text, int level) {
        boolean bad = level == BAD;
        show(v, text, level, led[level], bad ? semBg[BAD] : pillBg, bad ? semFg[BAD] : pillFg, Ui.dp(this, 8));
    }

    private static void show(TextView v, String text, int level, Drawable icon, int bg, int fg, int gap) {
        String key = level + text;
        if (key.equals(v.getTag())) return; // nic nového: nepřekreslovat 8× za sekundu
        v.setTag(key);
        SpannableString t = new SpannableString("\uFFFC" + text);
        t.setSpan(new IconSpan(icon, gap), 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        v.setText(t);
        v.setBackgroundTintList(ColorStateList.valueOf(bg));
        v.setTextColor(fg);
    }

    // ------------------------------------------------------------------ nabídka a dialogy

    private void showMenu(View anchor) {
        PopupMenu m = new PopupMenu(this, anchor);
        m.getMenu().add(0, 1, 0, "Kalibrace lati (otočení o 180°)");
        m.getMenu().add(0, 2, 0, "Zadat sklon ručně");
        m.getMenu().add(0, 3, 0, "Staničení příštího bodu");
        m.getMenu().add(0, 7, 0, "Cílový sklon a tolerance");
        m.getMenu().add(0, 4, 0, "Body, graf a odeslání");
        m.getMenu().add(0, 5, 0, "Připojit sklonoměr znovu");
        m.getMenu().add(0, 6, 0, "Nastavení");
        m.setOnMenuItemClickListener(item -> {
            switch (item.getItemId()) {
                case 1: calibration = new Calibration(); calibration.show(); return true;
                case 2: manualEntry(); return true;
                case 3: askNextChainage(); return true;
                case 4:
                    startActivity(new Intent(this, ProjectActivity.class).putExtra(EXTRA_PROJECT, project.id)
                            .putExtra(ProjectActivity.EXTRA_FROM_MEASURE, true));
                    return true;
                case 5: hub.restart(); refreshState(); return true;
                case 6: startActivity(new Intent(this, SettingsActivity.class)); return true;
                case 7: askTarget(); return true;
                default: return false;
            }
        });
        m.show();
    }

    // ------------------------------------------------------------------ cílový sklon

    private void askTarget() {
        TargetForm.show(this, project, () -> {
            refreshTarget();
            reloadPoints(); // cíl mohl dostat i změřené body
            refreshLive();
        });
    }

    /** Cíl na stupnici a na pultu. */
    private void refreshTarget() {
        gauge.setGoal(project.target, project.tol);
        if (project.hasTarget()) {
            targetView.setText(shown(project.target));
            targetLabel.setText("Cíl ±" + tolText(project.tol) + " ✎");
        } else {
            targetView.setText("–");
            targetLabel.setText("Cíl ✎");
            deviationView.setVisibility(View.GONE);
        }
    }

    /** Tolerance bez zbytečné nuly: „0,5“, „0,25“. */
    static String tolText(double tol) {
        double t10 = tol * 10;
        return Units.num(tol, Math.abs(t10 - Math.rint(t10)) < 1e-9 ? 1 : 2, true);
    }

    /** Odchylka živé hodnoty od cíle: zelený štítek v toleranci, červený mimo. */
    private void showDeviation(double value) {
        if (!project.hasTarget()) {
            deviationView.setVisibility(View.GONE);
            return;
        }
        double dev = value - project.target;
        boolean ok = Units.inTolerance(dev, project.tol);
        String text = "ODCHYLKA " + Units.signedPct(dev) + " %";
        String key = (ok ? "1" : "0") + text;
        if (!key.equals(deviationView.getTag())) {
            deviationView.setTag(key);
            deviationView.setText(text);
            deviationView.setBackgroundTintList(ColorStateList.valueOf(semBg[ok ? OK : BAD]));
            deviationView.setTextColor(semFg[ok ? OK : BAD]);
        }
        deviationView.setVisibility(View.VISIBLE);
    }

    private void manualEntry() {
        LinearLayout f = Ui.form(this);
        EditText v = Ui.numberField(f, "Sklon [%] (kladný = klesá vpravo)", "");
        Ui.dialog(this)
                .setTitle("Zadat sklon ručně")
                .setView(f)
                .setPositiveButton("Zapsat", (d, w) -> {
                    double pct = Units.parse(v.getText().toString());
                    if (Double.isNaN(pct) || Math.abs(pct) > 100) {
                        Ui.toast(this, "Neplatné číslo");
                        return;
                    }
                    Point p = new Point();
                    p.projectId = project.id;
                    p.time = System.currentTimeMillis();
                    p.slope = pct;
                    p.source = "RUČNĚ";
                    save(p);
                })
                .setNegativeButton("Zrušit", null)
                .show();
        v.requestFocus();
    }

    private void askNextChainage() {
        Location loc = gps.fresh();
        double predicted = !Double.isNaN(nextChainage) ? nextChainage : Chainage.next(project, last,
                loc == null ? Double.NaN : loc.getLatitude(), loc == null ? Double.NaN : loc.getLongitude());
        LinearLayout f = Ui.form(this);
        TextView info = new TextView(this);
        info.setText("U staničníku nebo jiného známého místa zadejte skutečné staničení. "
                + "Další body na něj navážou.");
        f.addView(info);
        EditText v = Ui.numberField(f, "Staničení příštího bodu [km]", Units.chainage(predicted));
        AlertDialog.Builder b = Ui.dialog(this)
                .setTitle("Staničení příštího bodu")
                .setView(f)
                .setPositiveButton("Nastavit", (d, w) -> {
                    double km = Units.parse(v.getText().toString());
                    if (Double.isNaN(km)) {
                        Ui.toast(this, "Neplatné číslo");
                        return;
                    }
                    nextChainage = km * 1000;
                    refreshChainage();
                })
                .setNegativeButton("Zrušit", null);
        if (!Double.isNaN(nextChainage)) {
            b.setNeutralButton("Počítat samo", (d, w) -> {
                nextChainage = Double.NaN;
                refreshChainage();
            });
        }
        b.show();
    }

    private void sensorHelp() {
        String msg;
        switch (prefs.source()) {
            case Prefs.SRC_BLE:
            case Prefs.SRC_SPP:
                String name = prefs.deviceName().isEmpty() ? prefs.deviceAddress() : prefs.deviceName();
                msg = "Sklonoměr: " + (name.isEmpty() ? "nevybrán" : name) + "\nStav: " + hub.stateText
                        + "\n\nZkontrolujte, že je sklonoměr zapnutý a Bluetooth v telefonu také. "
                        + "Jiný sklonoměr vyberete v Nastavení.";
                break;
            case Prefs.SRC_DEMO:
                msg = "Běží simulace: hodnoty nejsou skutečné. Zdroj změníte v Nastavení.";
                break;
            default:
                msg = "Měří akcelerometr telefonu. Položte telefon displejem nahoru na lať, "
                        + "horní hranou (u reproduktoru) k pravému okraji vozovky. "
                        + "Před měřením udělejte kalibraci (nabídka ⋮).";
        }
        Ui.dialog(this).setTitle("Sklonoměr").setMessage(msg)
                .setPositiveButton("OK", null)
                .setNeutralButton("Nastavení", (d, w) -> startActivity(new Intent(this, SettingsActivity.class)))
                .show();
    }

    private void gpsHelp() {
        if (!gps.hasPermission()) {
            requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION}, REQ_PERMS);
            return;
        }
        if (!gps.enabled()) {
            try {
                startActivity(new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS));
            } catch (android.content.ActivityNotFoundException ignored) {
            }
            return;
        }
        Ui.dialog(this).setTitle("GPS")
                .setMessage("GPS v telefonu má přesnost obvykle 3–5 m, pod stromy a mezi domy i horší. "
                        + "Staničení podle GPS proto u známých bodů (staničníky) opravte klepnutím na "
                        + "„Staničení bodu“.\n\nPřesnější poloha: externí GNSS/RTK přijímač připojený "
                        + "přes aplikaci, která ho nastaví jako polohu telefonu (simulovaná poloha). "
                        + "Tato aplikace ho pak použije sama.")
                .setPositiveButton("OK", null)
                .show();
    }

    // ------------------------------------------------------------------ hlasitost / BT spoušť

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (prefs.volumeKeys() && isTrigger(keyCode)) {
            if (event.getRepeatCount() == 0) record("klávesa");
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    @Override
    public boolean onKeyUp(int keyCode, KeyEvent event) {
        if (prefs.volumeKeys() && isTrigger(keyCode)) return true;
        return super.onKeyUp(keyCode, event);
    }

    private static boolean isTrigger(int k) {
        // Hlasitost telefonu i levné Bluetooth „selfie“ spouště (posílají hlasitost nebo Enter).
        return k == KeyEvent.KEYCODE_VOLUME_UP || k == KeyEvent.KEYCODE_VOLUME_DOWN
                || k == KeyEvent.KEYCODE_CAMERA || k == KeyEvent.KEYCODE_HEADSETHOOK
                || k == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE || k == KeyEvent.KEYCODE_MEDIA_PLAY
                || k == KeyEvent.KEYCODE_ENTER || k == KeyEvent.KEYCODE_NUMPAD_ENTER;
    }

    // ------------------------------------------------------------------ kalibrace

    /**
     * Kalibrace obrácením: lať změřit, otočit o 180° na stejném místě a změřit znovu.
     * Polovina součtu je chyba uchycení senzoru na lati.
     */
    private final class Calibration {
        private static final long MEASURE_MS = 3000;
        private TextView live, resA, resB, result;
        private Button btnA, btnB;
        private AlertDialog dialog;
        private double a = Double.NaN, b = Double.NaN;
        private int measuring; // 0 nic, 1 = A, 2 = B

        void show() {
            LinearLayout f = Ui.form(MeasureActivity.this);
            TextView how = new TextView(MeasureActivity.this);
            how.setText("1. Položte lať na pevné místo a křídou označte konce.\n"
                    + "2. Klepněte „Změřit A“ a 3 s se lati nedotýkejte.\n"
                    + "3. Otočte lať o 180° (konce prohodit) přesně na značky.\n"
                    + "4. Klepněte „Změřit B“ a uložte.");
            how.setTextSize(15);
            f.addView(how);
            live = new TextView(MeasureActivity.this);
            live.setTextSize(18);
            live.setPadding(0, Ui.dp(MeasureActivity.this, 12), 0, 0);
            f.addView(live);
            LinearLayout row = new LinearLayout(MeasureActivity.this);
            row.setPadding(0, Ui.dp(MeasureActivity.this, 12), 0, 0);
            btnA = new Button(MeasureActivity.this);
            btnA.setText("Změřit A");
            btnB = new Button(MeasureActivity.this);
            btnB.setText("Změřit B");
            row.addView(btnA, new LinearLayout.LayoutParams(0, -2, 1));
            row.addView(btnB, new LinearLayout.LayoutParams(0, -2, 1));
            f.addView(row);
            resA = new TextView(MeasureActivity.this);
            resB = new TextView(MeasureActivity.this);
            result = new TextView(MeasureActivity.this);
            result.setTextSize(16);
            result.setPadding(0, Ui.dp(MeasureActivity.this, 8), 0, 0);
            f.addView(resA);
            f.addView(resB);
            f.addView(result);
            btnA.setOnClickListener(v -> start(1));
            btnB.setOnClickListener(v -> start(2));

            dialog = Ui.dialog(MeasureActivity.this)
                    .setTitle("Kalibrace lati")
                    .setView(f)
                    .setPositiveButton("Uložit", null)
                    .setNeutralButton("Vynulovat", null)
                    .setNegativeButton("Zavřít", null)
                    .create();
            dialog.setOnShowListener(x -> {
                dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> save());
                dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v -> {
                    prefs.setOffsetDeg(0);
                    hub.reloadCorrection();
                    Ui.toast(MeasureActivity.this, "Korekce vynulována");
                    dialog.dismiss();
                });
                updateButtons();
            });
            dialog.setOnDismissListener(x -> {
                main.removeCallbacks(finishMeasure);
                calibration = null;
            });
            dialog.show();
            update();
        }

        private void start(int which) {
            if (!hub.fresh()) {
                Ui.toast(MeasureActivity.this, "Senzor neposílá data");
                return;
            }
            measuring = which;
            (which == 1 ? resA : resB).setText((which == 1 ? "A" : "B") + ": měřím, nedotýkejte se lati…");
            updateButtons();
            main.removeCallbacks(finishMeasure);
            main.postDelayed(finishMeasure, MEASURE_MS);
        }

        private final Runnable finishMeasure = () -> {
            int which = measuring;
            measuring = 0;
            Stability.Stats s = hub.rawStats(MEASURE_MS);
            TextView out = which == 1 ? resA : resB;
            String n = which == 1 ? "A" : "B";
            if (s.count < 5 || s.covered < MEASURE_MS / 2) {
                out.setText(n + ": málo dat, zkuste znovu");
            } else if (s.spread() > 0.08) {
                out.setText(n + ": lať se hýbala (rozptyl " + Units.num(s.spread(), 2, true)
                        + "°), změřte znovu");
            } else {
                if (which == 1) a = s.mean;
                else b = s.mean;
                out.setText(n + ": " + Units.num(s.mean, 3, true) + "° surově (" + s.count + " hodnot)");
            }
            showResult();
            updateButtons();
        };

        private void showResult() {
            if (Double.isNaN(a) || Double.isNaN(b)) {
                result.setText("");
                return;
            }
            double off = Units.reversalOffset(a, b);
            double truth = Units.degToPct((a - b) / 2);
            result.setText("Korekce: " + Units.num(off, 3, true) + "° (" + Units.pct(Units.degToPct(off))
                    + " %)\nSklon místa: " + Units.pct(Math.abs(truth)) + " %");
        }

        private void updateButtons() {
            if (dialog == null) return;
            btnA.setEnabled(measuring == 0);
            btnB.setEnabled(measuring == 0);
            Button save = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
            if (save != null) save.setEnabled(measuring == 0 && !Double.isNaN(a) && !Double.isNaN(b));
        }

        private void save() {
            prefs.setOffsetDeg(Units.reversalOffset(a, b));
            hub.reloadCorrection();
            Ui.toast(MeasureActivity.this, "Kalibrace uložena");
            dialog.dismiss();
        }

        void update() {
            if (live == null) return;
            if (!hub.fresh()) {
                live.setText("Teď: senzor neposílá data");
                return;
            }
            Stability.Stats raw = hub.rawStats(500);
            live.setText("Teď: " + Units.pct(hub.lastPct()) + " %  (surově "
                    + Units.num(raw.mean, 3, true) + "°)");
        }
    }
}
