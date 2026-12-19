package cz.pudorys;

/** Ukázkový projekt při prvním spuštění: byt 2+kk se změřenými místnostmi, ať je hned co prohlížet. */
final class Sample {
    private Sample() {}

    static Project create() {
        Project p = new Project();
        p.name = "Ukázka – byt 2+kk";
        p.address = "Ukázková 12, Praha";
        p.note = "Ukázkový projekt. Smažete ho podržením v seznamu projektů.";
        Project.Floor f = new Project.Floor();
        f.name = "3. NP";
        p.floors.add(f);

        Room living = Room.lShape("Obývací pokoj s kuchyní", 6.2, 5.4, 2.3, 2.4);
        measure(living, 0.002, -0.001, 0.003, -0.002, 0.001, -0.004);
        living.height = 2.62;
        Room.Opening w1 = new Room.Opening(Room.WINDOW, 0);
        w1.width = 2.0;
        w1.offset = 0.8;
        living.openings.add(w1);
        living.openings.add(new Room.Opening(Room.WINDOW, 5));
        f.rooms.add(living);

        Room bath = Room.rectangle("Koupelna", 2.15, 2.25);
        measure(bath, 0.001, 0.002, -0.001, 0.0);
        bath.height = 2.6;
        bath.px = 4.05;
        bath.py = 3.15;
        Room.Opening d1 = new Room.Opening(Room.DOOR, 1);
        d1.width = 0.7;
        d1.offset = 1.25;
        bath.openings.add(d1);
        f.rooms.add(bath);

        Room bed = Room.rectangle("Ložnice", 3.7, 4.1);
        measure(bed, 0.003, -0.002, 0.001, Double.NaN);
        bed.height = 2.62;
        bed.px = 6.35;
        Room.Opening w2 = new Room.Opening(Room.WINDOW, 0);
        w2.width = 1.5;
        bed.openings.add(w2);
        Room.Opening d2 = new Room.Opening(Room.DOOR, 2);
        d2.offset = 2.2;
        bed.openings.add(d2);
        f.rooms.add(bed);

        Room hall = Room.rectangle("Chodba", 3.7, 1.15);
        measure(hall, 0.002, -0.001, Double.NaN, Double.NaN);
        hall.px = 6.35;
        hall.py = 4.25;
        Room.Opening d3 = new Room.Opening(Room.DOOR, 2);
        d3.width = 0.9;
        d3.offset = 0.4;
        hall.openings.add(d3);
        f.rooms.add(hall);
        return p;
    }

    /** Délky stěn = náčrt + odchylka (NaN = neměřeno). */
    private static void measure(Room r, double... err) {
        for (int i = 0; i < r.size() && i < err.length; i++) {
            if (Double.isNaN(err[i])) continue;
            Room.Corner c = r.corner(i);
            c.len = Math.round((r.sketchLen(i) + err[i]) * 1000) / 1000.0;
            c.src = Room.SRC_DISTO;
        }
    }
}
