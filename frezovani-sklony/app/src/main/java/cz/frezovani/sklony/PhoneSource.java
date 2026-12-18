package cz.frezovani.sklony;

import android.content.Context;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;

/**
 * Akcelerometr telefonu: telefon leží displejem nahoru na lati.
 * Kladný úhel = horní hrana telefonu (dlouhá osa) nebo pravá hrana (krátká osa) je níž.
 */
final class PhoneSource extends SlopeSource implements SensorEventListener {
    private final SensorManager sm;
    private final int axis;
    private final float[] g = new float[3];
    private boolean first = true;
    private long lastEmit;

    PhoneSource(Context c, int axis, Listener l) {
        super(l);
        sm = (SensorManager) c.getSystemService(Context.SENSOR_SERVICE);
        this.axis = axis;
    }

    @Override
    String tag() {
        return "TELEFON";
    }

    @Override
    void start() {
        running = true;
        Sensor acc = sm == null ? null : sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
        if (acc == null) {
            postState(ST_ERROR, "Telefon nemá akcelerometr");
            return;
        }
        first = true;
        sm.registerListener(this, acc, SensorManager.SENSOR_DELAY_GAME);
        postState(ST_RUNNING, "Senzor telefonu");
    }

    @Override
    void stop() {
        running = false;
        if (sm != null) sm.unregisterListener(this);
    }

    @Override
    public void onSensorChanged(SensorEvent e) {
        if (!running) return;
        if (first) {
            System.arraycopy(e.values, 0, g, 0, 3);
            first = false;
        } else {
            // Dolní propust: klidná hodnota bez chvění ruky a motoru.
            for (int i = 0; i < 3; i++) g[i] += 0.15f * (e.values[i] - g[i]);
        }
        long now = System.currentTimeMillis();
        if (now - lastEmit < 40) return; // stačí ~25 hodnot za sekundu
        lastEmit = now;
        double along, across1, across2;
        if (axis == Prefs.PHONE_AXIS_SHORT) {
            along = g[0];
            across1 = g[1];
        } else {
            along = g[1];
            across1 = g[0];
        }
        across2 = g[2];
        double deg = Math.toDegrees(Math.atan2(-along, Math.sqrt(across1 * across1 + across2 * across2)));
        listener.onAngle(deg);
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {
    }
}
