package cz.tskgis.rtkfoto.capture;

import android.content.Context;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;

/**
 * Reads the phone's internal motion sensors (rotation vector) to provide the
 * device orientation (yaw / pitch / roll) that is stored with each photo — this
 * is the "uses internal sensors" part of the trajectory.
 */
public class OrientationTracker implements SensorEventListener {
    private final SensorManager sm;
    private final Sensor rotation;
    private final float[] rv = new float[9];
    private final float[] orient = new float[3];

    public volatile float yaw;    // heading, degrees 0..360 (0 = magnetic north)
    public volatile float pitch;  // degrees
    public volatile float roll;   // degrees
    public volatile boolean valid = false;

    public OrientationTracker(Context ctx) {
        sm = (SensorManager) ctx.getSystemService(Context.SENSOR_SERVICE);
        rotation = sm != null ? sm.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR) : null;
    }

    public void start() {
        if (sm != null && rotation != null) sm.registerListener(this, rotation, SensorManager.SENSOR_DELAY_GAME);
    }

    public void stop() {
        if (sm != null) sm.unregisterListener(this);
    }

    @Override public void onSensorChanged(SensorEvent e) {
        if (e.sensor.getType() != Sensor.TYPE_ROTATION_VECTOR) return;
        SensorManager.getRotationMatrixFromVector(rv, e.values);
        // Remap so the camera (device -Z looking out the back) gives a usable heading.
        float[] remapped = new float[9];
        SensorManager.remapCoordinateSystem(rv, SensorManager.AXIS_X, SensorManager.AXIS_Z, remapped);
        SensorManager.getOrientation(remapped, orient);
        float az = (float) Math.toDegrees(orient[0]);
        if (az < 0) az += 360f;
        yaw = az;
        pitch = (float) Math.toDegrees(orient[1]);
        roll = (float) Math.toDegrees(orient[2]);
        valid = true;
    }

    @Override public void onAccuracyChanged(Sensor sensor, int accuracy) {}
}
