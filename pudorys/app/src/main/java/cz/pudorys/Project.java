package cz.pudorys;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Zakázka (byt, dům, kancelář): podlaží s místnostmi, adresa a poloha na mapě. */
final class Project {
    static final class Floor {
        String id = UUID.randomUUID().toString();
        String name = "1. NP";
        /** Tloušťka příček pro přichytávání místností v půdorysu [m]. */
        double wall = 0.15;
        final List<Room> rooms = new ArrayList<>();

        Room room(String id) {
            for (Room r : rooms) if (r.id.equals(id)) return r;
            return null;
        }
    }

    String id = UUID.randomUUID().toString();
    String name = "Nový projekt";
    String address = "";
    String note = "";
    double lat = Double.NaN, lon = Double.NaN;
    /** Natočení půdorysu na mapě [°] (sever = 0, po směru hodin), posun [m]. */
    double bearing, mapDx, mapDy;
    long created = System.currentTimeMillis(), modified = created;
    final List<Floor> floors = new ArrayList<>();

    Floor floor(String id) {
        for (Floor f : floors) if (f.id.equals(id)) return f;
        return null;
    }

    /** Najde místnost v libovolném podlaží. */
    Room room(String id) {
        for (Floor f : floors) {
            Room r = f.room(id);
            if (r != null) return r;
        }
        return null;
    }

    Floor floorOf(Room r) {
        for (Floor f : floors) if (f.rooms.contains(r)) return f;
        return null;
    }

    int roomCount() {
        int k = 0;
        for (Floor f : floors) k += f.rooms.size();
        return k;
    }

    boolean located() {
        return !Double.isNaN(lat) && !Double.isNaN(lon);
    }

    JSONObject toJson() throws JSONException {
        JSONObject o = new JSONObject();
        o.put("v", 1);
        o.put("id", id);
        o.put("name", name);
        o.put("address", address);
        o.put("note", note);
        if (located()) {
            o.put("lat", lat);
            o.put("lon", lon);
        }
        o.put("bearing", bearing);
        o.put("mapDx", mapDx);
        o.put("mapDy", mapDy);
        o.put("created", created);
        o.put("modified", modified);
        JSONArray fs = new JSONArray();
        for (Floor f : floors) {
            JSONObject j = new JSONObject();
            j.put("id", f.id);
            j.put("name", f.name);
            j.put("wall", f.wall);
            JSONArray rs = new JSONArray();
            for (Room r : f.rooms) rs.put(r.toJson());
            j.put("rooms", rs);
            fs.put(j);
        }
        o.put("floors", fs);
        return o;
    }

    static Project fromJson(JSONObject o) throws JSONException {
        Project p = new Project();
        p.id = o.getString("id");
        p.name = o.optString("name", p.name);
        p.address = o.optString("address", "");
        p.note = o.optString("note", "");
        p.lat = o.optDouble("lat", Double.NaN);
        p.lon = o.optDouble("lon", Double.NaN);
        p.bearing = o.optDouble("bearing", 0);
        p.mapDx = o.optDouble("mapDx", 0);
        p.mapDy = o.optDouble("mapDy", 0);
        p.created = o.optLong("created", p.created);
        p.modified = o.optLong("modified", p.created);
        JSONArray fs = o.optJSONArray("floors");
        if (fs != null) {
            for (int i = 0; i < fs.length(); i++) {
                JSONObject j = fs.getJSONObject(i);
                Floor f = new Floor();
                f.id = j.optString("id", f.id);
                f.name = j.optString("name", f.name);
                f.wall = j.optDouble("wall", f.wall);
                JSONArray rs = j.optJSONArray("rooms");
                if (rs != null) for (int k = 0; k < rs.length(); k++) f.rooms.add(Room.fromJson(rs.getJSONObject(k)));
                p.floors.add(f);
            }
        }
        return p;
    }
}
