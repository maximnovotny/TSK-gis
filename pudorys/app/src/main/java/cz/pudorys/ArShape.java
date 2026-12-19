package cz.pudorys;

import java.util.List;

/** Rohy zaměřené kamerou (svět ARCore: y nahoru, kamera hledí do −z) → náčrt místnosti. */
final class ArShape {
    private ArShape() {}

    /**
     * Půdorys: x doprava, y = −z (dopředu). První roh do počátku, první stěna vodorovně,
     * délky stěn jako míry z kamery (±3 cm), úhly v rozích z kamery.
     */
    static Room toRoom(List<float[]> pts, String name) {
        Room r = new Room();
        r.name = name;
        int n = pts.size();
        if (n < 3) return r;
        double x0 = pts.get(0)[0], y0 = -pts.get(0)[2];
        double a = Math.atan2(-pts.get(1)[2] - y0, pts.get(1)[0] - x0);
        double c = Math.cos(-a), s = Math.sin(-a);
        for (float[] p : pts) {
            double x = p[0] - x0, y = -p[2] - y0;
            r.add(Math.round((x * c - y * s) * 1000) / 1000.0, Math.round((x * s + y * c) * 1000) / 1000.0);
        }
        r.normalize();
        for (int i = 0; i < r.size(); i++) {
            Room.Corner k = r.corner(i);
            k.len = Math.round(r.sketchLen(i) * 1000) / 1000.0;
            k.src = Room.SRC_AR;
            k.angKind = Room.ANG_AR;
        }
        return r;
    }

    /** Vodorovná vzdálenost dvou bodů ve světě AR [m]. */
    static double dist(float[] a, float[] b) {
        return Math.hypot(a[0] - b[0], a[2] - b[2]);
    }
}
