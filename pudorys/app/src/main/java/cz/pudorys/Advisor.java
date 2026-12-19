package cz.pudorys;

/**
 * Co měřit dál a co znamená výsledek: z náčrtu, změřených měr a vyrovnání vybere další krok
 * a napíše srozumitelnou radu.
 */
final class Advisor {
    private Advisor() {}

    /** Co se právě měří. */
    static final class Target {
        static final int WALL = 0, HEIGHT = 1, DIAG = 2, OPENING = 3;
        static final int O_WIDTH = 0, O_HEIGHT = 1, O_SILL = 2, O_OFFSET = 3;
        int kind = WALL;
        int index;      // stěna / úhlopříčka (−1 = nová) / otvor
        int a, b;       // rohy nové úhlopříčky
        int part;       // u otvoru

        Target() {}

        static Target wall(int i) {
            Target t = new Target();
            t.index = i;
            return t;
        }

        static Target height() {
            Target t = new Target();
            t.kind = HEIGHT;
            return t;
        }

        static Target diag(Room r, int a, int b) {
            Target t = new Target();
            t.kind = DIAG;
            t.a = Math.min(a, b);
            t.b = Math.max(a, b);
            t.index = -1;
            for (int i = 0; i < r.diags.size(); i++) {
                Room.Diag d = r.diags.get(i);
                if (Math.min(d.a, d.b) == t.a && Math.max(d.a, d.b) == t.b) t.index = i;
            }
            return t;
        }

        static Target opening(int i, int part) {
            Target t = new Target();
            t.kind = OPENING;
            t.index = i;
            t.part = part;
            return t;
        }

        Target copy() {
            Target t = new Target();
            t.kind = kind;
            t.index = index;
            t.a = a;
            t.b = b;
            t.part = part;
            return t;
        }

        String title(Room r) {
            switch (kind) {
                case HEIGHT: return "Výška místnosti";
                case DIAG: return "Úhlopříčka " + Room.letter(a) + "–" + Room.letter(b);
                case OPENING: {
                    if (index < 0 || index >= r.openings.size()) return "Otvor";
                    Room.Opening o = r.openings.get(index);
                    String[] parts = {"šířka", "výška", "parapet", "od rohu " + Room.letter(o.wall)};
                    return Room.OPENING_NAMES[o.type] + " " + (index + 1) + " – " + parts[part];
                }
                default: return index < r.size() ? "Stěna " + r.wallName(index) : "Stěna";
            }
        }

        /** Nápověda, jak míru vzít. */
        String how(Room r) {
            switch (kind) {
                case HEIGHT: return "DISTO položte na podlahu a zamiřte kolmo na strop.";
                case DIAG: return "Opřete DISTO v rohu " + Room.letter(a) + " a zamiřte do rohu " + Room.letter(b) + ".";
                case OPENING:
                    if (part == O_SILL) return "Od podlahy ke spodní hraně okna.";
                    if (part == O_OFFSET) return "Od rohu ke kraji otvoru.";
                    return part == O_HEIGHT ? "Od podlahy k horní hraně otvoru." : "Mezi ostěními otvoru.";
                default:
                    if (index >= r.size()) return "";
                    return "Opřete DISTO zadní hranou o stěnu v rohu " + Room.letter(index)
                            + " a zamiřte do rohu " + Room.letter((index + 1) % r.size()) + ".";
            }
        }

        /** Současná hodnota cíle [m], NaN = zatím neměřeno. */
        double value(Room r) {
            switch (kind) {
                case HEIGHT: return r.height;
                case DIAG: return index >= 0 && index < r.diags.size() ? r.diags.get(index).len : Double.NaN;
                case OPENING: {
                    if (index < 0 || index >= r.openings.size()) return Double.NaN;
                    Room.Opening o = r.openings.get(index);
                    switch (part) {
                        case O_HEIGHT: return o.height;
                        case O_SILL: return o.sill;
                        case O_OFFSET: return o.offset;
                        default: return o.width;
                    }
                }
                default: return index < r.size() ? r.corner(index).len : Double.NaN;
            }
        }

        /** Co by měl přístroj ukázat podle současného tvaru (ukázkové DISTO, kontrola). */
        double expected(Room r, Solver.Solution s) {
            switch (kind) {
                case HEIGHT: return Double.isNaN(r.height) ? 2.62 : r.height;
                case DIAG: {
                    if (s == null || s.n != r.size() || a >= s.n || b >= s.n) return Double.NaN;
                    return Math.hypot(s.x[b] - s.x[a], s.y[b] - s.y[a]);
                }
                case OPENING: {
                    double v = value(r);
                    if (part == O_OFFSET && Double.isNaN(v)) return 0.4;
                    return v;
                }
                default:
                    if (index >= r.size()) return Double.NaN;
                    if (s != null && s.n == r.size() && !Double.isNaN(s.len[index])) return s.len[index];
                    return r.sketchLen(index);
            }
        }
    }

    /** Zapíše míru do cíle. Vrátí true, když se změnil tvar (je potřeba znovu vyrovnat). */
    static boolean apply(Room r, Target t, double meters, char src) {
        switch (t.kind) {
            case Target.HEIGHT:
                r.height = meters;
                return false;
            case Target.DIAG:
                if (t.index >= 0 && t.index < r.diags.size()) r.diags.get(t.index).len = meters;
                else {
                    r.diags.add(new Room.Diag(t.a, t.b, meters));
                    t.index = r.diags.size() - 1;
                }
                return true;
            case Target.OPENING: {
                if (t.index < 0 || t.index >= r.openings.size()) return false;
                Room.Opening o = r.openings.get(t.index);
                if (t.part == Target.O_HEIGHT) o.height = meters;
                else if (t.part == Target.O_SILL) o.sill = meters;
                else if (t.part == Target.O_OFFSET) o.offset = meters;
                else o.width = meters;
                return false;
            }
            default: {
                if (t.index >= r.size()) return false;
                // První míra: náčrt se přizpůsobí skutečné velikosti, ať se nedeformuje.
                if (r.measuredWalls() == 0) r.scaleSketchTo(t.index, meters);
                Room.Corner c = r.corner(t.index);
                c.len = meters;
                c.src = src;
                return true;
            }
        }
    }

    /**
     * Další cíl po změření: nejbližší neměřená stěna, pak výška, pak úhlopříčka, když obrys nesedí.
     * Vrátí null, když není co dál měřit.
     */
    static Target next(Room r, Solver.Solution s, Target done) {
        int n = r.size();
        if (n < 3) return null;
        if (done.kind == Target.OPENING) {
            if (done.index < 0 || done.index >= r.openings.size()) return null;
            Room.Opening o = r.openings.get(done.index);
            if (done.part == Target.O_WIDTH) return Target.opening(done.index, Target.O_HEIGHT);
            if (done.part == Target.O_HEIGHT && o.type == Room.WINDOW) return Target.opening(done.index, Target.O_SILL);
            return null;
        }
        int start = done.kind == Target.WALL ? done.index + 1 : 0;
        for (int k = 0; k < n; k++) {
            int i = (start + k) % n;
            if (!r.corner(i).measured() || r.corner(i).src == Room.SRC_AR) return Target.wall(i);
        }
        if (Double.isNaN(r.height) && done.kind != Target.HEIGHT) return Target.height();
        if (n >= 4 && r.diags.isEmpty() && s != null && s.quality() >= 1 && done.kind != Target.DIAG) {
            return Target.diag(r, 0, n / 2);
        }
        return null;
    }

    /** Rada k současnému stavu místnosti. Vrací {text, úroveň 0 = ok, 1 = info, 2 = pozor}. */
    static Object[] hint(Room r, Solver.Solution s) {
        int n = r.size();
        if (n < 3) return new Object[]{"Nakreslete tvar místnosti: ťukejte do rohů, první roh tvar uzavře.", 1};
        int measured = 0, ar = 0;
        for (int i = 0; i < n; i++) {
            if (r.corner(i).measured()) {
                if (r.corner(i).src == Room.SRC_AR) ar++;
                else measured++;
            }
        }
        if (measured == 0 && ar == 0) {
            return new Object[]{"Opřete DISTO zadní hranou o stěnu v rohu A a zamiřte do rohu B. Míra se zapíše sama.", 1};
        }
        if (s == null || s.n != n) return new Object[]{"", 1};
        int estimates = 0;
        for (int st : s.state) if (st == Solver.ESTIMATE) estimates++;
        if (estimates > 0) {
            return new Object[]{"Ještě " + estimates + " " + plural(estimates, "stěna", "stěny", "stěn")
                    + " bez míry. Šedé kóty jsou jen odhad z náčrtu.", 1};
        }
        double mis = s.misclosure;
        double worstDiag = 0;
        for (double d : s.diagResid) if (!Double.isNaN(d)) worstDiag = Math.max(worstDiag, Math.abs(d));
        int q = s.quality();
        if (q == 2) {
            if (worstDiag > Solver.WARN) {
                return new Object[]{"Úhlopříčka nesedí o " + Fmt.num(worstDiag * 100, 1)
                        + " cm. Zkontrolujte ji a stěny kolem.", 2};
            }
            return new Object[]{"Obrys se neuzavírá o " + Fmt.num(mis * 100, 1)
                    + " cm – některá míra je asi špatně. Přeměřte stěny, nebo změřte úhlopříčku.", 2};
        }
        if (q == 1) {
            if (r.diags.isEmpty() && n >= 4) {
                return new Object[]{"Obrys nesedí o " + Fmt.num(mis * 100, 1)
                        + " cm – rohy asi nejsou přesně pravé. Změřte úhlopříčku a úhly se upřesní.", 1};
            }
            return new Object[]{"Drobný nesoulad " + Fmt.num(Math.max(Double.isNaN(mis) ? 0 : mis, worstDiag) * 100, 1)
                    + " cm, rozložený do úhlů.", 1};
        }
        int computed = 0;
        for (int st : s.state) if (st == Solver.COMPUTED) computed++;
        String base;
        if (computed > 0) {
            base = computed + " " + plural(computed, "stěna dopočtena", "stěny dopočteny", "stěn dopočteno")
                    + " (≈). Změřením je zkontrolujete.";
        } else if (!Double.isNaN(mis)) {
            base = "Obrys sedí (nesouhlas " + Fmt.num(mis * 100, 1) + " cm).";
        } else {
            base = "Tvar je určený.";
        }
        if (ar > 0) base += " Fialové míry jsou z kamery (±3 cm) – přeměřte je DISTEM.";
        if (Double.isNaN(r.height)) base += " Zbývá výška.";
        return new Object[]{base, ar > 0 || computed > 0 || Double.isNaN(r.height) ? 1 : 0};
    }

    static String plural(int n, String one, String few, String many) {
        if (n == 1) return one;
        if (n >= 2 && n <= 4) return few;
        return many;
    }
}
