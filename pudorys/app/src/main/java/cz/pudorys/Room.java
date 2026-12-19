package cz.pudorys;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Místnost: obrys z náčrtu (rohy), změřené délky stěn, úhlopříčky, otvory a výška.
 * Rohy jdou proti směru hodinových ručiček (osa y nahoru), stěna i vede z rohu i do rohu i+1.
 * Skutečný tvar z náčrtu a měr počítá {@link Solver}.
 */
final class Room {
    /** Odkud je délka: DISTO, ruční zadání, AR (kamera). */
    static final char SRC_DISTO = 'D', SRC_MANUAL = 'M', SRC_AR = 'A';
    /** Úhel v rohu: z náčrtu (předpoklad, obvykle pravý), z AR, zadaný uživatelem. */
    static final int ANG_SKETCH = 0, ANG_AR = 1, ANG_FIXED = 2;

    static final class Corner {
        double x, y;               // náčrt [m]
        double len = Double.NaN;   // změřená délka stěny z tohoto rohu do dalšího [m]
        char src = SRC_DISTO;
        int angKind = ANG_SKETCH;
        double angle = Double.NaN; // vnitřní úhel [°] pro ANG_FIXED

        Corner(double x, double y) {
            this.x = x;
            this.y = y;
        }

        boolean measured() {
            return !Double.isNaN(len);
        }
    }

    static final class Diag {
        int a, b;
        double len;

        Diag(int a, int b, double len) {
            this.a = a;
            this.b = b;
            this.len = len;
        }
    }

    static final int DOOR = 0, WINDOW = 1, GAP = 2;
    static final String[] OPENING_NAMES = {"Dveře", "Okno", "Průchod"};

    static final class Opening {
        int type;
        int wall;
        double offset = Double.NaN; // od začátku stěny [m], NaN = uprostřed
        double width, height, sill;

        Opening(int type, int wall) {
            this.type = type;
            this.wall = wall;
            if (type == WINDOW) {
                width = 1.2;
                height = 1.5;
                sill = 0.9;
            } else if (type == GAP) {
                width = 0.9;
                height = 2.0;
            } else {
                width = 0.8;
                height = 1.97;
            }
        }
    }

    static final String[] KINDS = {"Obývací pokoj", "Ložnice", "Dětský pokoj", "Kuchyně", "Koupelna", "WC",
            "Chodba", "Předsíň", "Pracovna", "Spíž", "Šatna", "Technická místnost", "Garáž", "Sklep",
            "Kancelář", "Jiná"};

    String id = UUID.randomUUID().toString();
    String name = "Místnost";
    double height = Double.NaN;
    final List<Corner> corners = new ArrayList<>();
    final List<Diag> diags = new ArrayList<>();
    final List<Opening> openings = new ArrayList<>();
    /** Umístění v půdorysu podlaží [m], otočení [°]. */
    double px, py, rot;

    int size() {
        return corners.size();
    }

    Corner corner(int i) {
        int n = corners.size();
        return corners.get(((i % n) + n) % n);
    }

    static String letter(int i) {
        return i < 26 ? String.valueOf((char) ('A' + i)) : "R" + (i + 1);
    }

    String wallName(int i) {
        return letter(i) + "–" + letter((i + 1) % size());
    }

    int measuredWalls() {
        int k = 0;
        for (Corner c : corners) if (c.measured()) k++;
        return k;
    }

    /** Náčrt obdélníku w × h, levý dolní roh v počátku. */
    static Room rectangle(String name, double w, double h) {
        Room r = new Room();
        r.name = name;
        r.add(0, 0).add(w, 0).add(w, h).add(0, h);
        return r;
    }

    /** L: celkem w × h, výřez vpravo nahoře cw × ch. */
    static Room lShape(String name, double w, double h, double cw, double ch) {
        Room r = new Room();
        r.name = name;
        r.add(0, 0).add(w, 0).add(w, h - ch).add(w - cw, h - ch).add(w - cw, h).add(0, h);
        return r;
    }

    /** Obdélník se zkoseným rohem (např. arkýř, kout se šikmou stěnou). */
    static Room bevel(String name, double w, double h, double cut) {
        Room r = new Room();
        r.name = name;
        r.add(0, 0).add(w, 0).add(w, h - cut).add(w - cut, h).add(0, h);
        return r;
    }

    Room add(double x, double y) {
        corners.add(new Corner(x, y));
        return this;
    }

    /** Plocha náčrtu se znaménkem (kladná = proti směru hodinových ručiček). */
    double sketchSignedArea() {
        double a = 0;
        int n = size();
        for (int i = 0; i < n; i++) {
            Corner p = corners.get(i), q = corners.get((i + 1) % n);
            a += p.x * q.y - q.x * p.y;
        }
        return a / 2;
    }

    /** Otočí pořadí rohů, aby šly proti směru hodinových ručiček (míry stěn se přenesou). */
    void normalize() {
        if (size() < 3 || sketchSignedArea() >= 0) return;
        int n = size();
        List<Corner> old = new ArrayList<>(corners);
        corners.clear();
        // Nový roh i = starý roh (n - i) % n, stěna i (i → i+1) = stará stěna (n - i - 1).
        for (int i = 0; i < n; i++) {
            Corner c = old.get((n - i) % n);
            Corner w = old.get(((n - i - 1) % n + n) % n);
            Corner nc = new Corner(c.x, c.y);
            nc.angKind = c.angKind;
            nc.angle = c.angle;
            nc.len = w.len;
            nc.src = w.src;
            corners.add(nc);
        }
        for (Diag d : diags) {
            d.a = (n - d.a) % n;
            d.b = (n - d.b) % n;
        }
        for (Opening o : openings) {
            o.wall = ((n - o.wall - 1) % n + n) % n;
            o.offset = Double.NaN;
        }
    }

    double sketchLen(int i) {
        Corner p = corner(i), q = corner(i + 1);
        return Math.hypot(q.x - p.x, q.y - p.y);
    }

    /** Vloží roh doprostřed stěny i (stěna se rozdělí, její míra se zapomene). */
    void split(int i) {
        Corner p = corner(i), q = corner(i + 1);
        Corner m = new Corner((p.x + q.x) / 2, (p.y + q.y) / 2);
        m.angKind = ANG_SKETCH;
        p.len = Double.NaN;
        corners.add(i + 1, m);
        for (Diag d : diags) {
            if (d.a > i) d.a++;
            if (d.b > i) d.b++;
        }
        for (Opening o : openings) if (o.wall > i) o.wall++;
    }

    /** Smaže roh i (sousední stěny se spojí). */
    void removeCorner(int i) {
        if (size() <= 3) return;
        int n = size();
        int prev = (i - 1 + n) % n;
        corners.get(prev).len = Double.NaN;
        corners.remove(i);
        List<Diag> keep = new ArrayList<>();
        for (Diag d : diags) {
            if (d.a == i || d.b == i) continue;
            if (d.a > i) d.a--;
            if (d.b > i) d.b--;
            keep.add(d);
        }
        diags.clear();
        diags.addAll(keep);
        List<Opening> ko = new ArrayList<>();
        for (Opening o : openings) {
            if (o.wall == i) continue;
            if (o.wall > i) o.wall--;
            ko.add(o);
        }
        openings.clear();
        openings.addAll(ko);
    }

    /**
     * První změřená délka: náčrt se zvětší/zmenší, ať má stejné proporce jako skutečnost
     * (jinak by obdélník 4 × 3 s první stěnou 5,2 m vypadal zdeformovaně).
     */
    void scaleSketchTo(int wall, double measured) {
        double s = sketchLen(wall);
        if (s <= 0 || measured <= 0) return;
        double k = measured / s;
        for (Corner c : corners) {
            c.x *= k;
            c.y *= k;
        }
    }

    // ------------------------------------------------------------------ JSON

    JSONObject toJson() throws JSONException {
        JSONObject o = new JSONObject();
        o.put("id", id);
        o.put("name", name);
        if (!Double.isNaN(height)) o.put("height", height);
        o.put("px", px);
        o.put("py", py);
        o.put("rot", rot);
        JSONArray cs = new JSONArray();
        for (Corner c : corners) {
            JSONObject j = new JSONObject();
            j.put("x", c.x);
            j.put("y", c.y);
            if (c.measured()) {
                j.put("len", c.len);
                j.put("src", String.valueOf(c.src));
            }
            if (c.angKind != ANG_SKETCH) j.put("ak", c.angKind);
            if (!Double.isNaN(c.angle)) j.put("ang", c.angle);
            cs.put(j);
        }
        o.put("corners", cs);
        JSONArray ds = new JSONArray();
        for (Diag d : diags) ds.put(new JSONObject().put("a", d.a).put("b", d.b).put("len", d.len));
        o.put("diags", ds);
        JSONArray os = new JSONArray();
        for (Opening p : openings) {
            JSONObject j = new JSONObject().put("type", p.type).put("wall", p.wall).put("w", p.width)
                    .put("h", p.height).put("sill", p.sill);
            if (!Double.isNaN(p.offset)) j.put("off", p.offset);
            os.put(j);
        }
        o.put("openings", os);
        return o;
    }

    static Room fromJson(JSONObject o) throws JSONException {
        Room r = new Room();
        r.id = o.optString("id", r.id);
        r.name = o.optString("name", r.name);
        r.height = o.optDouble("height", Double.NaN);
        r.px = o.optDouble("px", 0);
        r.py = o.optDouble("py", 0);
        r.rot = o.optDouble("rot", 0);
        JSONArray cs = o.getJSONArray("corners");
        for (int i = 0; i < cs.length(); i++) {
            JSONObject j = cs.getJSONObject(i);
            Corner c = new Corner(j.getDouble("x"), j.getDouble("y"));
            c.len = j.optDouble("len", Double.NaN);
            String s = j.optString("src", "D");
            c.src = s.isEmpty() ? SRC_DISTO : s.charAt(0);
            c.angKind = j.optInt("ak", ANG_SKETCH);
            c.angle = j.optDouble("ang", Double.NaN);
            r.corners.add(c);
        }
        JSONArray ds = o.optJSONArray("diags");
        if (ds != null) {
            for (int i = 0; i < ds.length(); i++) {
                JSONObject j = ds.getJSONObject(i);
                r.diags.add(new Diag(j.getInt("a"), j.getInt("b"), j.getDouble("len")));
            }
        }
        JSONArray os = o.optJSONArray("openings");
        if (os != null) {
            for (int i = 0; i < os.length(); i++) {
                JSONObject j = os.getJSONObject(i);
                Opening p = new Opening(j.getInt("type"), j.getInt("wall"));
                p.width = j.getDouble("w");
                p.height = j.getDouble("h");
                p.sill = j.optDouble("sill", 0);
                p.offset = j.optDouble("off", Double.NaN);
                r.openings.add(p);
            }
        }
        return r;
    }
}
