package cz.frezovani.sklony;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.util.ArrayList;
import java.util.List;

/** Úseky a body v SQLite v soukromém úložišti aplikace. */
final class Db extends SQLiteOpenHelper {
    private static Db instance;

    static synchronized Db get(Context c) {
        if (instance == null) instance = new Db(c.getApplicationContext());
        return instance;
    }

    private Db(Context c) {
        super(c, "sklony.db", null, 2);
    }

    @Override
    public void onConfigure(SQLiteDatabase db) {
        db.setForeignKeyConstraintsEnabled(true);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE project(id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL,"
                + " road TEXT NOT NULL DEFAULT '', note TEXT NOT NULL DEFAULT '',"
                + " start_ch REAL NOT NULL DEFAULT 0, ch_mode INTEGER NOT NULL DEFAULT 0,"
                + " step REAL NOT NULL DEFAULT 10, descending INTEGER NOT NULL DEFAULT 0,"
                + " created INTEGER NOT NULL, target REAL, tol REAL NOT NULL DEFAULT 0.5)");
        db.execSQL("CREATE TABLE point(id INTEGER PRIMARY KEY AUTOINCREMENT,"
                + " project_id INTEGER NOT NULL REFERENCES project(id) ON DELETE CASCADE,"
                + " seq INTEGER NOT NULL, time INTEGER NOT NULL, slope REAL NOT NULL, raw REAL,"
                + " spread REAL, lat REAL, lon REAL, alt REAL, acc REAL, sats INTEGER,"
                + " chainage REAL NOT NULL, note TEXT NOT NULL DEFAULT '', source TEXT NOT NULL DEFAULT '',"
                + " target REAL, tol REAL)");
        db.execSQL("CREATE INDEX point_project ON point(project_id, seq)");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        if (oldVersion < 2) {
            // 1.4: cílový sklon a tolerance (úsek i každý bod).
            db.execSQL("ALTER TABLE project ADD COLUMN target REAL");
            db.execSQL("ALTER TABLE project ADD COLUMN tol REAL NOT NULL DEFAULT 0.5");
            db.execSQL("ALTER TABLE point ADD COLUMN target REAL");
            db.execSQL("ALTER TABLE point ADD COLUMN tol REAL");
        }
    }

    // ------------------------------------------------------------------ úseky

    List<Project> projects() {
        List<Project> out = new ArrayList<>();
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT p.*, COUNT(t.id) AS n, MAX(t.time) AS last FROM project p"
                        + " LEFT JOIN point t ON t.project_id = p.id GROUP BY p.id"
                        + " ORDER BY MAX(COALESCE(MAX(t.time), 0), p.created) DESC", null)) {
            while (c.moveToNext()) {
                Project p = readProject(c);
                p.count = c.getInt(c.getColumnIndexOrThrow("n"));
                int li = c.getColumnIndexOrThrow("last");
                p.lastTime = c.isNull(li) ? p.created : c.getLong(li);
                out.add(p);
            }
        }
        return out;
    }

    Project project(long id) {
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT * FROM project WHERE id = ?", new String[]{String.valueOf(id)})) {
            return c.moveToFirst() ? readProject(c) : null;
        }
    }

    long insertProject(Project p) {
        p.created = System.currentTimeMillis();
        p.id = getWritableDatabase().insertOrThrow("project", null, projectValues(p));
        return p.id;
    }

    void updateProject(Project p) {
        getWritableDatabase().update("project", projectValues(p), "id = ?",
                new String[]{String.valueOf(p.id)});
    }

    void deleteProject(long id) {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            String[] a = {String.valueOf(id)};
            db.delete("point", "project_id = ?", a);
            db.delete("project", "id = ?", a);
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    private static ContentValues projectValues(Project p) {
        ContentValues v = new ContentValues();
        v.put("name", p.name);
        v.put("road", p.road);
        v.put("note", p.note);
        v.put("start_ch", p.startChainage);
        v.put("ch_mode", p.chainMode);
        v.put("step", p.step);
        v.put("descending", p.descending ? 1 : 0);
        v.put("created", p.created);
        putNum(v, "target", p.target);
        v.put("tol", p.tol);
        return v;
    }

    private static Project readProject(Cursor c) {
        Project p = new Project();
        p.id = c.getLong(c.getColumnIndexOrThrow("id"));
        p.name = str(c, "name");
        p.road = str(c, "road");
        p.note = str(c, "note");
        p.startChainage = c.getDouble(c.getColumnIndexOrThrow("start_ch"));
        p.chainMode = c.getInt(c.getColumnIndexOrThrow("ch_mode"));
        p.step = c.getDouble(c.getColumnIndexOrThrow("step"));
        p.descending = c.getInt(c.getColumnIndexOrThrow("descending")) != 0;
        p.created = c.getLong(c.getColumnIndexOrThrow("created"));
        p.target = num(c, "target");
        p.tol = c.getDouble(c.getColumnIndexOrThrow("tol"));
        return p;
    }

    // ------------------------------------------------------------------ body

    List<Point> points(long projectId) {
        List<Point> out = new ArrayList<>();
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT * FROM point WHERE project_id = ? ORDER BY seq",
                new String[]{String.valueOf(projectId)})) {
            while (c.moveToNext()) out.add(readPoint(c));
        }
        return out;
    }

    Point lastPoint(long projectId) {
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT * FROM point WHERE project_id = ? ORDER BY seq DESC LIMIT 1",
                new String[]{String.valueOf(projectId)})) {
            return c.moveToFirst() ? readPoint(c) : null;
        }
    }

    int count(long projectId) {
        try (Cursor c = getReadableDatabase().rawQuery(
                "SELECT COUNT(*) FROM point WHERE project_id = ?",
                new String[]{String.valueOf(projectId)})) {
            return c.moveToFirst() ? c.getInt(0) : 0;
        }
    }

    long insertPoint(Point p) {
        SQLiteDatabase db = getWritableDatabase();
        try (Cursor c = db.rawQuery("SELECT COALESCE(MAX(seq), 0) FROM point WHERE project_id = ?",
                new String[]{String.valueOf(p.projectId)})) {
            p.seq = c.moveToFirst() ? c.getInt(0) + 1 : 1;
        }
        p.id = db.insertOrThrow("point", null, pointValues(p));
        return p.id;
    }

    void updatePoint(Point p) {
        getWritableDatabase().update("point", pointValues(p), "id = ?",
                new String[]{String.valueOf(p.id)});
    }

    void updatePoints(List<Point> pts) {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            for (Point p : pts) updatePoint(p);
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    void deletePoint(long id) {
        getWritableDatabase().delete("point", "id = ?", new String[]{String.valueOf(id)});
    }

    /** Cíl a toleranci dostanou všechny body úseku (cíl zadaný až po měření). */
    void setTargetAll(long projectId, double target, double tol) {
        getWritableDatabase().execSQL("UPDATE point SET target = ?, tol = ? WHERE project_id = ?",
                new Object[]{Double.isNaN(target) ? null : target, Double.isNaN(target) ? null : tol, projectId});
    }

    /** Posune staničení všech bodů za daným pořadím (posun po opravě u známého staničníku). */
    void shiftChainage(long projectId, int afterSeq, double delta) {
        getWritableDatabase().execSQL(
                "UPDATE point SET chainage = chainage + ? WHERE project_id = ? AND seq > ?",
                new Object[]{delta, projectId, afterSeq});
    }

    private static ContentValues pointValues(Point p) {
        ContentValues v = new ContentValues();
        v.put("project_id", p.projectId);
        v.put("seq", p.seq);
        v.put("time", p.time);
        v.put("slope", p.slope);
        putNum(v, "raw", p.raw);
        putNum(v, "spread", p.spread);
        putNum(v, "lat", p.lat);
        putNum(v, "lon", p.lon);
        putNum(v, "alt", p.alt);
        putNum(v, "acc", p.acc);
        if (p.sats >= 0) v.put("sats", p.sats);
        else v.putNull("sats");
        v.put("chainage", p.chainage);
        v.put("note", p.note == null ? "" : p.note);
        v.put("source", p.source == null ? "" : p.source);
        putNum(v, "target", p.target);
        putNum(v, "tol", p.tol);
        return v;
    }

    private static void putNum(ContentValues v, String key, double x) {
        if (Double.isNaN(x)) v.putNull(key);
        else v.put(key, x);
    }

    private static Point readPoint(Cursor c) {
        Point p = new Point();
        p.id = c.getLong(c.getColumnIndexOrThrow("id"));
        p.projectId = c.getLong(c.getColumnIndexOrThrow("project_id"));
        p.seq = c.getInt(c.getColumnIndexOrThrow("seq"));
        p.time = c.getLong(c.getColumnIndexOrThrow("time"));
        p.slope = c.getDouble(c.getColumnIndexOrThrow("slope"));
        p.raw = num(c, "raw");
        p.spread = num(c, "spread");
        p.lat = num(c, "lat");
        p.lon = num(c, "lon");
        p.alt = num(c, "alt");
        p.acc = num(c, "acc");
        int si = c.getColumnIndexOrThrow("sats");
        p.sats = c.isNull(si) ? -1 : c.getInt(si);
        p.chainage = c.getDouble(c.getColumnIndexOrThrow("chainage"));
        p.note = str(c, "note");
        p.source = str(c, "source");
        p.target = num(c, "target");
        p.tol = num(c, "tol");
        return p;
    }

    private static double num(Cursor c, String col) {
        int i = c.getColumnIndexOrThrow(col);
        return c.isNull(i) ? Double.NaN : c.getDouble(i);
    }

    private static String str(Cursor c, String col) {
        int i = c.getColumnIndexOrThrow(col);
        String s = c.isNull(i) ? null : c.getString(i);
        return s == null ? "" : s;
    }
}
