package cz.tskgis.rtkfoto.capture;

import java.io.File;
import java.io.FileWriter;
import java.io.Writer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import cz.tskgis.rtkfoto.core.PositionSample;
import cz.tskgis.rtkfoto.core.Rtk;

/**
 * Records a photogrammetry run: a dense position trajectory plus one flight-log
 * row per captured frame (for RealityScan / RealityCapture georeferencing).
 */
public class TrajectoryRecorder implements Rtk.PositionListener {

    private final File dir;
    private Writer trajectory;
    private Writer flight;
    private volatile boolean recording = false;

    private int frameCount = 0;
    private final List<double[]> track = new ArrayList<>(); // [lat,lon] for the map

    public TrajectoryRecorder(File dir) { this.dir = dir; }

    public synchronized void start() {
        if (recording) return;
        if (!dir.exists()) dir.mkdirs();
        try {
            trajectory = new FileWriter(new File(dir, "trajectory.csv"), true);
            if (new File(dir, "trajectory.csv").length() == 0)
                trajectory.write("time_ms;lat;lon;altMsl;altEllip;hAcc_m;fix;sats\n");
            flight = new FileWriter(new File(dir, "realityscan.csv"), true);
            if (new File(dir, "realityscan.csv").length() == 0)
                flight.write("name;latitude;longitude;altitude;yaw;pitch;roll;horizontal_accuracy;vertical_accuracy\n");
            recording = true;
        } catch (Exception ignore) {}
    }

    public boolean isRecording() { return recording; }
    public int frameCount() { return frameCount; }
    public File dir() { return dir; }

    @Override
    public void onPosition(PositionSample s) {
        if (!recording || s == null) return;
        synchronized (this) {
            try {
                if (trajectory != null) {
                    trajectory.write(s.timeMs + ";" +
                            f(s.lat, 8) + ";" + f(s.lon, 8) + ";" +
                            f(s.altMsl, 3) + ";" + f(s.altEllip, 3) + ";" +
                            f(s.hAccM, 3) + ";" + s.fix + ";" + s.sats + "\n");
                }
            } catch (Exception ignore) {}
        }
    }

    /** Record one captured frame. Returns false if there was no position to tag it with. */
    public synchronized boolean addFrame(String name, PositionSample p, OrientationTracker o) {
        if (!recording || p == null) return false;
        try {
            float va = Math.max(0.02f, p.hAccM * 1.5f);
            float yaw = o != null && o.valid ? o.yaw : 0;
            float pitch = o != null && o.valid ? o.pitch : 0;
            float roll = o != null && o.valid ? o.roll : 0;
            if (flight != null) {
                flight.write(name + ";" +
                        f(p.lat, 8) + ";" + f(p.lon, 8) + ";" + f(p.altEllip, 3) + ";" +
                        f(yaw, 2) + ";" + f(pitch, 2) + ";" + f(roll, 2) + ";" +
                        f(p.hAccM, 3) + ";" + f(va, 3) + "\n");
                flight.flush();
            }
            frameCount++;
            track.add(new double[]{p.lat, p.lon});
            return true;
        } catch (Exception e) { return false; }
    }

    public synchronized List<double[]> track() { return new ArrayList<>(track); }

    public synchronized void stop() {
        recording = false;
        try { if (trajectory != null) { trajectory.flush(); trajectory.close(); } } catch (Exception ignore) {}
        try { if (flight != null) { flight.flush(); flight.close(); } } catch (Exception ignore) {}
        trajectory = null; flight = null;
    }

    private static String f(double v, int dec) {
        if (Double.isNaN(v)) return "";
        return String.format(Locale.US, "%." + dec + "f", v);
    }
}
