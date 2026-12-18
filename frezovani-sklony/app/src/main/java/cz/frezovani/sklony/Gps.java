package cz.frezovani.sklony;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.Context;
import android.content.pm.PackageManager;
import android.location.GnssStatus;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

/**
 * Poloha z GPS. Externí přijímač (např. RTK přes aplikaci s „falešnou polohou“) se tu
 * projeví automaticky, protože podstrčí polohu poskytovateli GPS.
 */
final class Gps implements LocationListener {
    interface Listener {
        void onGps();
    }

    private static final long MAX_AGE_MS = 5000;

    private final Context ctx;
    private final LocationManager lm;
    private final Listener listener;
    private final Handler main = new Handler(Looper.getMainLooper());
    private Location last;
    int satsUsed = -1;
    int satsVisible = -1;
    private boolean started;
    private GnssStatus.Callback gnss;

    Gps(Context c, Listener l) {
        ctx = c.getApplicationContext();
        lm = (LocationManager) ctx.getSystemService(Context.LOCATION_SERVICE);
        listener = l;
    }

    boolean hasPermission() {
        return ctx.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
    }

    boolean enabled() {
        try {
            return lm != null && lm.isProviderEnabled(LocationManager.GPS_PROVIDER);
        } catch (Exception e) {
            return false;
        }
    }

    @SuppressLint("MissingPermission")
    void start() {
        if (started || lm == null || !hasPermission()) return;
        try {
            lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 500, 0, this, Looper.getMainLooper());
            started = true;
            gnss = new GnssStatus.Callback() {
                @Override
                public void onSatelliteStatusChanged(GnssStatus status) {
                    int used = 0, n = status.getSatelliteCount();
                    for (int i = 0; i < n; i++) if (status.usedInFix(i)) used++;
                    satsUsed = used;
                    satsVisible = n;
                    listener.onGps();
                }

                @Override
                public void onStopped() {
                    satsUsed = -1;
                    satsVisible = -1;
                }
            };
            if (Build.VERSION.SDK_INT >= 30) {
                lm.registerGnssStatusCallback(ctx.getMainExecutor(), gnss);
            } else {
                registerGnssLegacy();
            }
        } catch (SecurityException | IllegalArgumentException e) {
            started = false;
        }
    }

    @SuppressWarnings("deprecation")
    @SuppressLint("MissingPermission")
    private void registerGnssLegacy() {
        lm.registerGnssStatusCallback(gnss, main);
    }

    void stop() {
        if (!started) return;
        started = false;
        try {
            lm.removeUpdates(this);
            if (gnss != null) lm.unregisterGnssStatusCallback(gnss);
        } catch (Exception ignored) {
        }
        gnss = null;
    }

    /** Poslední poloha, pokud je čerstvá (jinak null). */
    Location fresh() {
        if (last == null) return null;
        long ageMs = (SystemClock.elapsedRealtimeNanos() - last.getElapsedRealtimeNanos()) / 1_000_000;
        return ageMs <= MAX_AGE_MS ? last : null;
    }

    @Override
    public void onLocationChanged(Location location) {
        last = location;
        listener.onGps();
    }

    // Do Androidu 10 jsou tyto metody v rozhraní abstraktní, musí tu být.
    @Override
    @SuppressWarnings("deprecation")
    public void onStatusChanged(String provider, int status, Bundle extras) {
    }

    @Override
    public void onProviderEnabled(String provider) {
        listener.onGps();
    }

    @Override
    public void onProviderDisabled(String provider) {
        last = null;
        listener.onGps();
    }
}
