package cz.tskgis.rtkfoto.data;

import android.content.Context;
import android.os.Build;
import android.os.Environment;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.Writer;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Each recording is a folder holding its photos (IMG_*.jpg), realityscan.csv,
 * trajectory.csv and optional video.mp4.
 *
 * When the app has all-files access the recordings live in a visible top-level
 * folder (Internal storage/GeoFotoRTK) so any file manager and a PC can see
 * them; otherwise they fall back to the app-private external files dir.
 */
public class ProjectStore {
    private final Context ctx;

    public ProjectStore(Context ctx) {
        this.ctx = ctx.getApplicationContext();
        root();
    }

    /** True when recordings are stored in the public, browsable GeoFotoRTK folder. */
    public boolean isPublic() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try { return Environment.isExternalStorageManager(); } catch (Throwable t) { return false; }
        }
        return ctx.checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE)
                == android.content.pm.PackageManager.PERMISSION_GRANTED;
    }

    public File publicRoot() {
        return new File(Environment.getExternalStorageDirectory(), "GeoFotoRTK");
    }

    private File appRoot() {
        return new File(ctx.getExternalFilesDir(null), "projects");
    }

    /** Current storage root — public GeoFotoRTK when allowed, else app-private. */
    public File root() {
        File r = isPublic() ? publicRoot() : appRoot();
        if (!r.exists()) r.mkdirs();
        return r;
    }

    /** Where the user can find recordings, for display. */
    public String locationLabel() {
        return isPublic() ? "Interní úložiště/GeoFotoRTK"
                : "Android/data/" + ctx.getPackageName() + "/files/projects (skryté)";
    }

    /** Moves recordings from the old app-private folder into the public one (once access is granted). */
    public int migrateToPublicIfPossible() {
        if (!isPublic()) return 0;
        File app = appRoot();
        if (!app.isDirectory()) return 0;
        File pub = publicRoot();
        if (!pub.exists()) pub.mkdirs();
        File[] dirs = app.listFiles(File::isDirectory);
        int moved = 0;
        if (dirs != null) {
            for (File d : dirs) {
                File dest = new File(pub, d.getName());
                if (dest.exists()) continue;
                boolean ok = d.renameTo(dest);           // instant when on the same volume
                if (!ok) { ok = copyDir(d, dest); if (ok) deleteRecursive(d); }
                if (ok) moved++;
            }
        }
        return moved;
    }

    private static boolean copyDir(File src, File dst) {
        if (!dst.exists() && !dst.mkdirs()) return false;
        File[] files = src.listFiles();
        if (files == null) return true;
        byte[] buf = new byte[65536];
        for (File f : files) {
            File out = new File(dst, f.getName());
            if (f.isDirectory()) { if (!copyDir(f, out)) return false; continue; }
            try (InputStream in = new java.io.FileInputStream(f);
                 OutputStream os = new java.io.FileOutputStream(out)) {
                int n; while ((n = in.read(buf)) > 0) os.write(buf, 0, n);
            } catch (IOException e) { return false; }
        }
        return true;
    }

    public List<Project> list() {
        List<Project> out = new ArrayList<>();
        File[] dirs = root().listFiles(File::isDirectory);
        if (dirs != null) {
            for (File d : dirs) {
                Project p = new Project(d.getName(), d);
                File[] jpgs = d.listFiles((f, n) -> n.toLowerCase().endsWith(".jpg"));
                p.pointCount = jpgs != null ? jpgs.length : 0;
                out.add(p);
            }
        }
        Collections.sort(out, (a, b) -> b.name.compareToIgnoreCase(a.name));
        return out;
    }

    public Project create(String name) {
        if (name == null || name.trim().isEmpty()) name = defaultName();
        name = sanitize(name);
        File d = new File(root(), name);
        d.mkdirs();
        return new Project(name, d);
    }

    public void delete(String name) {
        File d = new File(root(), sanitize(name));
        deleteRecursive(d);
    }

    public boolean exists(String name) {
        return new File(root(), sanitize(name)).isDirectory();
    }

    public File dir(String name) { return new File(root(), sanitize(name)); }

    public static String defaultName() {
        return new SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(new Date());
    }

    /** Appends a point to body.csv (creates header if new). Photo file is already saved. */
    public synchronized void addPoint(String project, MeasuredPoint p) {
        File d = new File(root(), sanitize(project));
        if (!d.exists()) d.mkdirs();
        File csv = new File(d, "body.csv");
        boolean isNew = !csv.exists();
        try (Writer w = new FileWriter(csv, true)) {
            if (isNew) {
                w.write("name;lat;lon;altMsl;altEllip;hAcc_m;fix;sats;time_ms;photo\n");
            }
            w.write(p.toCsv());
            w.write("\n");
        } catch (IOException ignored) {}
        rewriteRealityScan(project);
    }

    public List<MeasuredPoint> loadPoints(String project) {
        List<MeasuredPoint> out = new ArrayList<>();
        File csv = new File(new File(root(), sanitize(project)), "body.csv");
        if (!csv.exists()) return out;
        try (BufferedReader r = new BufferedReader(new FileReader(csv))) {
            String line; boolean header = true;
            while ((line = r.readLine()) != null) {
                if (header) { header = false; if (line.startsWith("name;")) continue; }
                if (line.trim().isEmpty()) continue;
                MeasuredPoint m = MeasuredPoint.fromCsv(line);
                if (m != null) out.add(m);
            }
        } catch (IOException ignored) {}
        return out;
    }

    public int nextPointNumber(String project) {
        return loadPoints(project).size() + 1;
    }

    /** Rewrites the RealityScan flight log (one row per photographed point). */
    public void rewriteRealityScan(String project) {
        File d = new File(root(), sanitize(project));
        File out = new File(d, "realityscan.csv");
        List<MeasuredPoint> pts = loadPoints(project);
        try (Writer w = new FileWriter(out, false)) {
            // Header RealityScan / RealityCapture can map on import.
            w.write("name;latitude;longitude;altitude;horizontal_accuracy;vertical_accuracy\n");
            for (MeasuredPoint p : pts) {
                if (p.photo == null) continue; // flight log references images
                String va = String.format(Locale.US, "%.3f", Math.max(0.02f, p.hAccM * 1.5f));
                w.write(p.photo + ";" +
                        String.format(Locale.US, "%.8f", p.lat) + ";" +
                        String.format(Locale.US, "%.8f", p.lon) + ";" +
                        String.format(Locale.US, "%.3f", p.altEllip) + ";" +
                        String.format(Locale.US, "%.3f", p.hAccM) + ";" + va + "\n");
            }
        } catch (IOException ignored) {}
    }

    /** Files to share on export (the georeferencing CSVs for a recording). */
    public List<File> exportFiles(String project) {
        List<File> files = new ArrayList<>();
        File d = new File(root(), sanitize(project));
        File rs = new File(d, "realityscan.csv");
        File traj = new File(d, "trajectory.csv");
        File body = new File(d, "body.csv");
        if (rs.exists()) files.add(rs);
        if (traj.exists()) files.add(traj);
        if (body.exists()) files.add(body);
        return files;
    }

    /** Zips the whole recording folder (photos + CSVs + video) into outFile. */
    public File zipTo(String project, File outFile) throws IOException {
        File d = new File(root(), sanitize(project));
        File[] files = d.listFiles();
        try (java.util.zip.ZipOutputStream zos =
                     new java.util.zip.ZipOutputStream(new java.io.BufferedOutputStream(new java.io.FileOutputStream(outFile)))) {
            byte[] buf = new byte[16384];
            if (files != null) {
                for (File f : files) {
                    if (!f.isFile()) continue;
                    zos.putNextEntry(new java.util.zip.ZipEntry(f.getName()));
                    try (java.io.InputStream in = new java.io.BufferedInputStream(new java.io.FileInputStream(f))) {
                        int n;
                        while ((n = in.read(buf)) > 0) zos.write(buf, 0, n);
                    }
                    zos.closeEntry();
                }
            }
        }
        return outFile;
    }

    private static String sanitize(String s) {
        return s.replaceAll("[^A-Za-z0-9_\\-\\.]", "_");
    }

    private static void deleteRecursive(File f) {
        if (f == null || !f.exists()) return;
        if (f.isDirectory()) {
            File[] kids = f.listFiles();
            if (kids != null) for (File k : kids) deleteRecursive(k);
        }
        //noinspection ResultOfMethodCallIgnored
        f.delete();
    }
}
