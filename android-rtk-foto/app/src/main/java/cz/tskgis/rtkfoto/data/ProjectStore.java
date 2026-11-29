package cz.tskgis.rtkfoto.data;

import android.content.Context;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.io.Writer;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Projects live under getExternalFilesDir("projects")/<name>/ and hold:
 *   body.csv          — all measured points (app's own format)
 *   realityscan.csv   — flight log for RealityScan / RealityCapture (image georeferencing)
 *   IMG_*.jpg         — geotagged photos
 */
public class ProjectStore {
    private final File root;

    public ProjectStore(Context ctx) {
        root = new File(ctx.getExternalFilesDir(null), "projects");
        if (!root.exists()) root.mkdirs();
    }

    public File root() { return root; }

    public List<Project> list() {
        List<Project> out = new ArrayList<>();
        File[] dirs = root.listFiles(File::isDirectory);
        if (dirs != null) {
            for (File d : dirs) {
                Project p = new Project(d.getName(), d);
                p.pointCount = loadPoints(p.name).size();
                out.add(p);
            }
        }
        Collections.sort(out, (a, b) -> b.name.compareToIgnoreCase(a.name));
        return out;
    }

    public Project create(String name) {
        if (name == null || name.trim().isEmpty()) name = defaultName();
        name = sanitize(name);
        File d = new File(root, name);
        d.mkdirs();
        return new Project(name, d);
    }

    public void delete(String name) {
        File d = new File(root, sanitize(name));
        deleteRecursive(d);
    }

    public boolean exists(String name) {
        return new File(root, sanitize(name)).isDirectory();
    }

    public File dir(String name) { return new File(root, sanitize(name)); }

    public static String defaultName() {
        return new SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(new Date());
    }

    /** Appends a point to body.csv (creates header if new). Photo file is already saved. */
    public synchronized void addPoint(String project, MeasuredPoint p) {
        File d = new File(root, sanitize(project));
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
        File csv = new File(new File(root, sanitize(project)), "body.csv");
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
        File d = new File(root, sanitize(project));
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

    /** Files to share on export. */
    public List<File> exportFiles(String project) {
        List<File> files = new ArrayList<>();
        File d = new File(root, sanitize(project));
        File body = new File(d, "body.csv");
        File rs = new File(d, "realityscan.csv");
        rewriteRealityScan(project);
        if (body.exists()) files.add(body);
        if (rs.exists()) files.add(rs);
        return files;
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
