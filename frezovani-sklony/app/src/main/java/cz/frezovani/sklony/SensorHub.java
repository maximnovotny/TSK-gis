package cz.frezovani.sklony;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import java.util.ArrayList;
import java.util.List;

/**
 * Jedno spojení se sklonoměrem pro celou aplikaci. Přepočítá surový úhel na opravený sklon
 * (znaménko + kalibrace), drží posledních pár vteřin hodnot a rozesílá je obrazovkám.
 * Vše na hlavním vlákně.
 */
final class SensorHub implements SlopeSource.Listener {
    interface Listener {
        /** Nová hodnota: opravený sklon v % a surový úhel ve °. */
        void onSample(double pct, double rawDeg);

        void onButton();

        void onSourceState();
    }

    @android.annotation.SuppressLint("StaticFieldLeak") // drží jen kontext aplikace
    private static SensorHub instance;

    static SensorHub get(Context c) {
        if (instance == null) instance = new SensorHub(c.getApplicationContext());
        return instance;
    }

    private final Context ctx;
    private final Prefs prefs;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final List<Listener> listeners = new ArrayList<>();
    private final Stability pctWindow = new Stability();
    private final Stability rawWindow = new Stability();
    private final Runnable stopLater = this::stopNow;

    private SlopeSource source;
    private String sourceKey;
    private int refs;

    int state = SlopeSource.ST_OFF;
    String stateText = "Senzor vypnutý";
    String detail;
    private double lastPct = Double.NaN;
    private long lastTime;

    // Znaménko a korekce se čtou při každém vzorku; mění se bez nového spojení.
    private boolean invert;
    private double offsetDeg;

    private SensorHub(Context c) {
        ctx = c;
        prefs = new Prefs(c);
    }

    void addListener(Listener l) {
        if (!listeners.contains(l)) listeners.add(l);
    }

    void removeListener(Listener l) {
        listeners.remove(l);
    }

    /** Obrazovka potřebuje data. Spustí zdroj, nebo ho restartuje, když se změnilo nastavení. */
    void acquire() {
        refs++;
        main.removeCallbacks(stopLater);
        reloadCorrection();
        String key = prefs.connectionKey();
        if (source == null || !key.equals(sourceKey)) restart();
    }

    /** Obrazovka už data nepotřebuje; spojení se zavře až po chvíli (otočení, dialog…). */
    void release() {
        if (refs > 0) refs--;
        if (refs == 0) {
            main.removeCallbacks(stopLater);
            main.postDelayed(stopLater, 60000);
        }
    }

    void restart() {
        stopSource();
        sourceKey = prefs.connectionKey();
        int protocol = prefs.protocol();
        int axis = prefs.witAxis();
        boolean plain = prefs.plainDegrees();
        switch (prefs.source()) {
            case Prefs.SRC_BLE:
                source = new BleSource(ctx, prefs.deviceAddress(), protocol, axis, plain, this);
                break;
            case Prefs.SRC_SPP:
                source = new SppSource(ctx, prefs.deviceAddress(), protocol, axis, plain, this);
                break;
            case Prefs.SRC_DEMO:
                source = new DemoSource(this);
                break;
            default:
                source = new PhoneSource(ctx, prefs.phoneAxis(), this);
        }
        detail = null;
        source.start();
    }

    private void stopNow() {
        if (refs == 0) stopSource();
    }

    private void stopSource() {
        if (source != null) source.stop();
        source = null;
        sourceKey = null;
        pctWindow.clear();
        rawWindow.clear();
        lastPct = Double.NaN;
        state = SlopeSource.ST_OFF;
        stateText = "Senzor vypnutý";
    }

    void reloadCorrection() {
        invert = prefs.invert();
        offsetDeg = prefs.offsetDeg();
        // Staré hodnoty jsou s jinou korekcí: zahodit, ať se nemíchají.
        pctWindow.clear();
    }

    String sourceTag() {
        return source == null ? "" : source.tag();
    }

    boolean isRunning() {
        return source != null;
    }

    // ------------------------------------------------------------------ data

    @Override
    public void onAngle(double deg) {
        if (Double.isNaN(deg)) return;
        long now = System.currentTimeMillis();
        double corrected = (invert ? -1 : 1) * (deg - offsetDeg);
        double pct = Units.degToPct(corrected);
        lastPct = pct;
        lastTime = now;
        pctWindow.add(now, pct);
        rawWindow.add(now, deg);
        if (state != SlopeSource.ST_RUNNING) {
            state = SlopeSource.ST_RUNNING;
            notifyState();
        }
        for (int i = listeners.size() - 1; i >= 0; i--) listeners.get(i).onSample(pct, deg);
    }

    @Override
    public void onButton() {
        for (int i = listeners.size() - 1; i >= 0; i--) listeners.get(i).onButton();
    }

    @Override
    public void onState(int st, String text) {
        state = st;
        stateText = text;
        notifyState();
    }

    @Override
    public void onDetail(String d) {
        detail = d;
    }

    private void notifyState() {
        for (int i = listeners.size() - 1; i >= 0; i--) listeners.get(i).onSourceState();
    }

    /** Přichází data (poslední vzorek mladší než 2 s). */
    boolean fresh() {
        return !Double.isNaN(lastPct) && System.currentTimeMillis() - lastTime < 2000;
    }

    double lastPct() {
        return lastPct;
    }

    Stability.Stats stats(long windowMs) {
        return pctWindow.stats(System.currentTimeMillis(), windowMs);
    }

    Stability.Stats rawStats(long windowMs) {
        return rawWindow.stats(System.currentTimeMillis(), windowMs);
    }
}
