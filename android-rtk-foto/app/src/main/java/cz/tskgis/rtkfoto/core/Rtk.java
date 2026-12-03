package cz.tskgis.rtkfoto.core;

import android.annotation.SuppressLint;
import android.content.Context;
import android.hardware.usb.UsbDevice;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicLong;

import cz.tskgis.rtkfoto.data.MeasuredPoint;
import cz.tskgis.rtkfoto.data.ProjectStore;
import cz.tskgis.rtkfoto.gnss.GnssFix;
import cz.tskgis.rtkfoto.gnss.NmeaParser;
import cz.tskgis.rtkfoto.gnss.SkyState;
import cz.tskgis.rtkfoto.gnss.UbxConfig;
import cz.tskgis.rtkfoto.gnss.UbxParser;
import cz.tskgis.rtkfoto.ntrip.NtripClient;
import cz.tskgis.rtkfoto.usb.UsbGnss;

/**
 * Central engine. Wires the SparkFun receiver (USB) to the Czech RTK service
 * (NTRIP) and the phone's own GPS as a backup, and publishes a single
 * {@link GnssState} the whole UI observes.
 */
public class Rtk implements UsbGnss.Listener, NmeaParser.Listener, NtripClient.Listener, UbxParser.Listener {

    private static final String TAG = "Rtk";
    private static Rtk INSTANCE;

    public static synchronized Rtk get(Context ctx) {
        if (INSTANCE == null) INSTANCE = new Rtk(ctx.getApplicationContext());
        return INSTANCE;
    }

    private final Context ctx;
    private final Prefs prefs;
    private final ProjectStore store;
    private final UsbGnss usb;
    private final NmeaParser nmea;
    private final UbxParser ubx;
    private final LocationManager locationManager;
    private final Handler main = new Handler(Looper.getMainLooper());

    private NtripClient ntrip;
    private final MutableLiveData<GnssState> state = new MutableLiveData<>(GnssState.empty());

    private volatile boolean usbConnected = false;
    private volatile boolean ntripConnected = false;
    private volatile GnssFix lastFix;           // latest valid RTK/receiver fix
    private volatile Location lastPhone;        // latest phone GPS
    private final AtomicLong bytesRtcm = new AtomicLong();
    private volatile String note;

    /** High-rate position feed for the trajectory recorder. */
    public interface PositionListener { void onPosition(PositionSample s); }
    private final CopyOnWriteArrayList<PositionListener> posListeners = new CopyOnWriteArrayList<>();
    private volatile PositionSample latest;

    public void addPositionListener(PositionListener l) { if (l != null) posListeners.addIfAbsent(l); }
    public void removePositionListener(PositionListener l) { posListeners.remove(l); }
    /** Latest position snapshot (for geotagging a photo at capture time), or null. */
    public PositionSample snapshot() { return latest; }

    private Rtk(Context ctx) {
        this.ctx = ctx;
        this.prefs = new Prefs(ctx);
        this.store = new ProjectStore(ctx);
        this.nmea = new NmeaParser(this);
        this.ubx = new UbxParser(this);
        this.usb = new UsbGnss(ctx, this);
        this.locationManager = (LocationManager) ctx.getSystemService(Context.LOCATION_SERVICE);
        startPhoneGps();
        // periodic refresh so staleness / age is reflected even without new data
        main.post(ticker);
        // If all-files access is granted, move any recordings into the visible folder.
        new Thread(() -> { try { store.migrateToPublicIfPossible(); } catch (Throwable ignore) {} }, "migrate").start();
    }

    public LiveData<GnssState> state() { return state; }
    public Prefs prefs() { return prefs; }
    public ProjectStore store() { return store; }
    public GnssFix lastFix() { return lastFix; }
    public boolean isUsbConnected() { return usbConnected; }

    // ---- USB control ----
    public void connectUsb() { usb.connect(); }
    public void connectUsb(UsbDevice d) { usb.connect(d); }
    public boolean hasReceiverAttached() { return usb.findDevice() != null; }

    @Override public void onConnected(String name) {
        usbConnected = true;
        note = null;
        Diag.log("SparkFun připojen: " + name);
        // Ask the receiver to emit GGA + GST + RMC on USB (best effort).
        try { usb.write(UbxConfig.enableNmeaUsb()); Diag.log("Odeslána konfigurace přijímače (GGA/GST/RMC, 5 Hz)"); } catch (Exception ignore) {}
        if (prefs.isConfigured()) startNtrip();
        else Diag.log("NTRIP se nespustí: chybí RTK přihlášení (jméno/heslo/mountpoint)");
        publish();
    }

    @Override public void onDisconnected() {
        usbConnected = false;
        stopNtrip();
        lastFix = null;
        publish();
    }

    @Override public void onBytes(byte[] data, int len) {
        nmea.feed(data, len);
        ubx.feed(data, len);
    }

    /** Satellites in view + antenna/RF health (for the sky-check screen). */
    public SkyState sky() { return nmea.sky(); }

    @Override public void onMonRf(int antStatus, int antPower, int jamState, int jamInd, int agc, int noise) {
        SkyState s = nmea.sky();
        s.antStatus = antStatus; s.antPower = antPower; s.jamState = jamState;
        s.jamInd = jamInd; s.agc = agc; s.noise = noise; s.monRfMs = System.currentTimeMillis();
        Diag.antInfo = s.antStatusText() + ", napájení " + s.antPowerText()
                + ", " + s.jamText() + " (AGC " + agc + ")";
    }

    // ---- NMEA ----
    private int lastLoggedQuality = -2;

    @Override public void onFix(GnssFix fix) {
        if (fix != null) {
            Diag.quality = fix.quality; Diag.sats = fix.sats;
            if (fix.quality != lastLoggedQuality) {
                lastLoggedQuality = fix.quality;
                Diag.log("Fix → " + qualityName(fix.quality) + " (družic " + fix.sats + ")");
            }
        }
        if (fix != null && fix.valid) {
            lastFix = fix;
            if (ntrip != null && fix.rawGga != null) ntrip.updateGga(fix.rawGga);
            PositionSample s = new PositionSample(fix.systemMs, fix.lat, fix.lon,
                    fix.altMsl, fix.altEllip, fix.hAccM, fix.fix, fix.sats);
            latest = s;
            firePosition(s);
        }
        publish();
    }

    private static String qualityName(int q) {
        switch (q) {
            case 0: return "žádný";
            case 1: return "GPS";
            case 2: return "DGPS";
            case 4: return "RTK FIXED (přesné)";
            case 5: return "RTK float";
            default: return "q" + q;
        }
    }

    private void firePosition(PositionSample s) {
        for (PositionListener l : posListeners) {
            try { l.onPosition(s); } catch (Exception ignore) {}
        }
    }

    @Override public void onSentence(String type) {
        Diag.nmeaCount++;
        if ("GGA".equals(type)) Diag.ggaCount++;
    }

    // ---- NTRIP ----
    public void startNtrip() {
        if (!prefs.isConfigured()) return;
        stopNtrip();
        Diag.log("NTRIP: připojuji k " + prefs.host() + ":" + prefs.port()
                + " /" + prefs.mountpoint() + " jako " + prefs.user());
        Diag.ntripState = "připojuji…";
        ntrip = new NtripClient(prefs.host(), prefs.port(), prefs.user(), prefs.pass(),
                prefs.mountpoint(), this);
        if (lastFix != null && lastFix.rawGga != null) ntrip.updateGga(lastFix.rawGga);
        ntrip.start();
    }

    public void stopNtrip() {
        if (ntrip != null) { ntrip.stop(); ntrip = null; }
        ntripConnected = false;
    }

    /** Call after the user changes RTK settings. */
    public void reconfigureNtrip() {
        if (usbConnected && prefs.isConfigured()) startNtrip();
        else stopNtrip();
        publish();
    }

    @Override public void onConnected() {
        ntripConnected = true; note = null;
        Diag.ntripState = "připojeno";
        Diag.log("NTRIP: připojeno, čekám na korekce");
        publish();
    }

    @Override public void onRtcm(byte[] data, int len) {
        byte[] copy = new byte[len];
        System.arraycopy(data, 0, copy, 0, len);
        boolean ok = usb.write(copy);
        long total = bytesRtcm.addAndGet(len);
        Diag.rtcmBytes = total;
        Diag.lastRtcmMs = System.currentTimeMillis();
        if (!ok) Diag.error("Korekce dorazily, ale zápis do přijímače (USB) selhal");
    }

    @Override public void onDisconnected(String n) {
        ntripConnected = false;
        note = n;
        Diag.ntripState = "odpojeno" + (n != null ? ": " + n : "");
        if (n != null) Diag.error("NTRIP: " + n);
        publish();
    }

    // ---- phone GPS backup ----
    @SuppressLint("MissingPermission")
    private void startPhoneGps() {
        if (locationManager == null) return;
        try {
            if (locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER))
                locationManager.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000, 0f, phoneListener, Looper.getMainLooper());
            if (locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER))
                locationManager.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, 2000, 0f, phoneListener, Looper.getMainLooper());
        } catch (SecurityException e) {
            Log.i(TAG, "location permission not granted yet");
        } catch (Exception ignore) {}
    }

    /** Re-request after the user grants location permission. */
    public void onLocationPermissionGranted() { startPhoneGps(); }

    private final LocationListener phoneListener = new LocationListener() {
        @Override public void onLocationChanged(Location location) {
            lastPhone = location;
            // Only feed phone fixes to the trajectory when RTK isn't currently fresh.
            GnssFix f = lastFix;
            boolean rtkFresh = f != null && f.valid && (System.currentTimeMillis() - f.systemMs) < 2500;
            if (!rtkFresh) {
                float acc = location.hasAccuracy() ? location.getAccuracy() : Float.NaN;
                double alt = location.hasAltitude() ? location.getAltitude() : 0;
                PositionSample s = new PositionSample(System.currentTimeMillis(),
                        location.getLatitude(), location.getLongitude(), alt, alt, acc, FixType.BACKUP, 0);
                latest = s;
                firePosition(s);
            }
            publish();
        }
        @Override public void onProviderEnabled(String provider) {}
        @Override public void onProviderDisabled(String provider) {}
        @Override public void onStatusChanged(String p, int s, Bundle b) {}
    };

    // ---- state composition ----
    private int tickCount = 0;
    private final Runnable ticker = new Runnable() {
        @Override public void run() {
            publish();
            // Poll antenna/RF status (UBX-MON-RF) every ~2 s while connected.
            if (usbConnected && (++tickCount % 2 == 0)) {
                try { usb.write(UbxConfig.pollMonRf()); } catch (Exception ignore) {}
            }
            main.postDelayed(this, 1000);
        }
    };

    private void publish() {
        long now = System.currentTimeMillis();
        GnssFix f = lastFix;
        boolean rtkFresh = f != null && f.valid && (now - f.systemMs) < 8000;

        GnssState s;
        if (rtkFresh) {
            s = new GnssState(usbConnected, ntripConnected, true, f.fix,
                    f.lat, f.lon, f.altMsl, f.hAccM, f.sats,
                    bytesRtcm.get(), now - f.systemMs, note);
        } else if (lastPhone != null) {
            float acc = lastPhone.hasAccuracy() ? lastPhone.getAccuracy() : Float.NaN;
            s = new GnssState(usbConnected, ntripConnected, true, FixType.BACKUP,
                    lastPhone.getLatitude(), lastPhone.getLongitude(),
                    lastPhone.hasAltitude() ? lastPhone.getAltitude() : 0, acc, 0,
                    bytesRtcm.get(), now - lastPhone.getTime(), note);
        } else {
            s = new GnssState(usbConnected, ntripConnected, false, FixType.NONE,
                    0, 0, 0, Float.NaN, 0, bytesRtcm.get(), 0, note);
        }
        state.postValue(s);
    }

    // ---- point capture ----
    /**
     * Builds a point from the best current fix, applies antenna height, saves it.
     * @return the saved point, or null if there is no usable position.
     */
    public MeasuredPoint capturePoint(String name, String photoFile) {
        GnssFix f = lastFix;
        long now = System.currentTimeMillis();
        MeasuredPoint p = new MeasuredPoint();
        p.name = name;
        p.photo = photoFile;
        p.timeMs = now;
        float antenna = prefs.antennaHeight();
        if (f != null && f.valid && (now - f.systemMs) < 8000) {
            p.lat = f.lat; p.lon = f.lon;
            p.altMsl = f.altMsl - antenna;
            p.altEllip = f.altEllip - antenna;
            p.hAccM = f.hAccM;
            p.fix = f.fix;
            p.sats = f.sats;
        } else if (lastPhone != null) {
            p.lat = lastPhone.getLatitude();
            p.lon = lastPhone.getLongitude();
            p.altMsl = (lastPhone.hasAltitude() ? lastPhone.getAltitude() : 0) - antenna;
            p.altEllip = p.altMsl;
            p.hAccM = lastPhone.hasAccuracy() ? lastPhone.getAccuracy() : Float.NaN;
            p.fix = FixType.BACKUP;
        } else {
            return null;
        }
        String project = activeProjectEnsured();
        store.addPoint(project, p);
        return p;
    }

    /** Current active project name, creating a default one if none set. */
    public String activeProjectEnsured() {
        String name = prefs.activeProject();
        if (name == null || name.isEmpty() || !store.exists(name)) {
            name = ProjectStore.defaultName();
            store.create(name);
            prefs.setActiveProject(name);
        }
        return name;
    }
}
