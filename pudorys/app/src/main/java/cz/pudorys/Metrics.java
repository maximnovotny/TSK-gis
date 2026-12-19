package cz.pudorys;

/** Výměry místnosti pro výkaz: podlaha, obvod, stěny bez otvorů, lišty, objem. */
final class Metrics {
    double floor, perimeter, height = Double.NaN, volume = Double.NaN;
    double wallsGross = Double.NaN, openings, wallsNet = Double.NaN, ceiling;
    /** Soklová lišta: obvod bez šířek dveří a průchodů. */
    double skirting;
    int doors, windows;
    boolean complete;

    static Metrics of(Room r, Solver.Solution s) {
        Metrics m = new Metrics();
        m.floor = s.area;
        m.ceiling = s.area;
        m.perimeter = s.perimeter;
        m.complete = s.complete();
        double gaps = 0;
        for (Room.Opening o : r.openings) {
            m.openings += o.width * o.height;
            if (o.type == Room.WINDOW) m.windows++;
            else {
                m.doors++;
                gaps += o.width;
            }
        }
        m.skirting = Math.max(0, m.perimeter - gaps);
        if (!Double.isNaN(r.height) && r.height > 0) {
            m.height = r.height;
            m.volume = s.area * r.height;
            m.wallsGross = s.perimeter * r.height;
            m.wallsNet = Math.max(0, m.wallsGross - m.openings);
        }
        return m;
    }

    /** Součet více místností (podlaží, projekt). */
    void add(Metrics o) {
        floor += o.floor;
        ceiling += o.ceiling;
        perimeter += o.perimeter;
        openings += o.openings;
        skirting += o.skirting;
        doors += o.doors;
        windows += o.windows;
        if (!Double.isNaN(o.volume)) volume = (Double.isNaN(volume) ? 0 : volume) + o.volume;
        if (!Double.isNaN(o.wallsNet)) {
            wallsNet = (Double.isNaN(wallsNet) ? 0 : wallsNet) + o.wallsNet;
            wallsGross = (Double.isNaN(wallsGross) ? 0 : wallsGross) + o.wallsGross;
        }
    }
}
