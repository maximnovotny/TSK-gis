package cz.frezovani.sklony;

import android.Manifest;
import android.app.Activity;
import android.content.ClipData;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** Odeslání úseku do počítače: sdílení (e-mail, Disk, Teams…) nebo uložení do Stažených souborů. */
final class ExportActions {
    static final int REQ_STORAGE = 7;

    private static final String[] LABELS = {
            "CSV pro Excel (všechny údaje)",
            "HTML protokol s mapou a profilem",
            "Tabulka pro frézu (staničení; sklon)",
            "GeoJSON (GIS, QGIS)",
            "KML (Google Earth)",
            "GPX (navigace, GPS)",
    };
    private static final String[] SUFFIX = {".csv", ".html", "_freza.csv", ".geojson", ".kml", ".gpx"};

    private ExportActions() {}

    static String mimeOf(String name) {
        String n = name.toLowerCase(Locale.ROOT);
        if (n.endsWith(".csv")) return "text/csv";
        if (n.endsWith(".html")) return "text/html";
        if (n.endsWith(".geojson")) return "application/geo+json";
        if (n.endsWith(".kml")) return "application/vnd.google-earth.kml+xml";
        if (n.endsWith(".gpx")) return "application/gpx+xml";
        return "application/octet-stream";
    }

    static void show(Activity a, long projectId) {
        Prefs prefs = new Prefs(a);
        int mask = prefs.exportMask();
        boolean[] checked = new boolean[LABELS.length];
        for (int i = 0; i < LABELS.length; i++) checked[i] = (mask & (1 << i)) != 0;
        Ui.dialog(a)
                .setTitle("Odeslat do počítače")
                .setMultiChoiceItems(LABELS, checked, (d, which, on) -> checked[which] = on)
                .setPositiveButton("Odeslat…", (d, w) -> {
                    int m = save(prefs, checked);
                    if (m != 0) share(a, projectId, m);
                })
                .setNeutralButton("Uložit do telefonu", (d, w) -> {
                    int m = save(prefs, checked);
                    if (m != 0) saveToDownloads(a, projectId, m);
                })
                .setNegativeButton("Zrušit", null)
                .show();
    }

    private static int save(Prefs prefs, boolean[] checked) {
        int m = 0;
        for (int i = 0; i < checked.length; i++) if (checked[i]) m |= 1 << i;
        if (m != 0) prefs.putInt("export_mask", m);
        return m;
    }

    /** Vytvoří obsah vybraných souborů: [název, text]. */
    private static List<String[]> build(Activity a, long projectId, int mask) {
        Db db = Db.get(a);
        Project p = db.project(projectId);
        List<String[]> out = new ArrayList<>();
        if (p == null) return out;
        List<Point> pts = db.points(projectId);
        boolean comma = new Prefs(a).csvComma();
        String base = "Sklony_" + safe(p.name) + "_"
                + new SimpleDateFormat("yyyy-MM-dd_HHmm", Locale.ROOT).format(new Date());
        for (int i = 0; i < SUFFIX.length; i++) {
            if ((mask & (1 << i)) == 0) continue;
            String text;
            switch (i) {
                case 0: text = Export.csv(p, pts, comma); break;
                case 1: text = Export.html(p, pts, version(a)); break;
                case 2: text = Export.millingCsv(p, pts, comma); break;
                case 3: text = Export.geojson(p, pts); break;
                case 4: text = Export.kml(p, pts); break;
                default: text = Export.gpx(p, pts);
            }
            out.add(new String[]{base + SUFFIX[i], text});
        }
        return out;
    }

    static String version(Activity a) {
        try {
            return a.getPackageManager().getPackageInfo(a.getPackageName(), 0).versionName;
        } catch (PackageManager.NameNotFoundException e) {
            return "";
        }
    }

    /** Název souboru bez znaků, které Windows ani Android nesnesou. */
    static String safe(String s) {
        String t = s.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", "").replaceAll("\\s+", "_").trim();
        if (t.length() > 60) t = t.substring(0, 60);
        return t.isEmpty() ? "usek" : t;
    }

    private static void share(Activity a, long projectId, int mask) {
        List<String[]> files = build(a, projectId, mask);
        if (files.isEmpty()) return;
        File dir = ExportProvider.dir(a);
        // Staré exporty pryč, ať se v mezipaměti nehromadí.
        File[] old = dir.listFiles();
        if (old != null) for (File f : old) //noinspection ResultOfMethodCallIgnored
            f.delete();
        if (!dir.isDirectory() && !dir.mkdirs()) {
            Ui.toast(a, "Nelze vytvořit soubory");
            return;
        }
        ArrayList<Uri> uris = new ArrayList<>();
        try {
            for (String[] f : files) {
                try (OutputStream os = new FileOutputStream(new File(dir, f[0]))) {
                    os.write(f[1].getBytes(StandardCharsets.UTF_8));
                }
                uris.add(ExportProvider.uriFor(f[0]));
            }
        } catch (IOException e) {
            Ui.toast(a, "Zápis selhal: " + e.getMessage());
            return;
        }
        Project p = Db.get(a).project(projectId);
        String title = p == null ? "Sklony" : "Sklony – " + p.name;
        Intent i;
        if (uris.size() == 1) {
            i = new Intent(Intent.ACTION_SEND);
            i.setType(mimeOf(files.get(0)[0]));
            i.putExtra(Intent.EXTRA_STREAM, uris.get(0));
        } else {
            i = new Intent(Intent.ACTION_SEND_MULTIPLE);
            i.setType("*/*");
            i.putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris);
        }
        ContentResolver cr = a.getContentResolver();
        ClipData clip = ClipData.newUri(cr, files.get(0)[0], uris.get(0));
        for (int k = 1; k < uris.size(); k++) clip.addItem(new ClipData.Item(uris.get(k)));
        i.setClipData(clip);
        i.putExtra(Intent.EXTRA_SUBJECT, title);
        i.putExtra(Intent.EXTRA_TEXT, title + " – změřené sklony (" + uris.size() + " soubor"
                + (uris.size() == 1 ? "" : uris.size() < 5 ? "y" : "ů") + ").");
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            a.startActivity(Intent.createChooser(i, "Odeslat úsek"));
        } catch (android.content.ActivityNotFoundException e) {
            Ui.toast(a, "Není aplikace, přes kterou by šlo soubory odeslat");
        }
    }

    static void saveToDownloads(Activity a, long projectId, int mask) {
        if (Build.VERSION.SDK_INT < 29 && a.checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                != PackageManager.PERMISSION_GRANTED) {
            a.requestPermissions(new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE}, REQ_STORAGE);
            return;
        }
        List<String[]> files = build(a, projectId, mask);
        int ok = 0;
        try {
            for (String[] f : files) {
                writeDownload(a, f[0], f[1].getBytes(StandardCharsets.UTF_8));
                ok++;
            }
        } catch (IOException | RuntimeException e) {
            Ui.longToast(a, "Uložení selhalo: " + e.getMessage());
            return;
        }
        Ui.longToast(a, "Uloženo " + ok + "× do Stažené soubory/Sklony. "
                + "Po připojení kabelem k počítači je najdete ve složce Download/Sklony.");
    }

    @SuppressWarnings("deprecation")
    private static void writeDownload(Activity a, String name, byte[] data) throws IOException {
        if (Build.VERSION.SDK_INT >= 29) {
            ContentValues v = new ContentValues();
            v.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
            v.put(MediaStore.MediaColumns.MIME_TYPE, mimeOf(name));
            v.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/Sklony");
            v.put(MediaStore.MediaColumns.IS_PENDING, 1);
            ContentResolver cr = a.getContentResolver();
            Uri uri = cr.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v);
            if (uri == null) throw new IOException("úložiště odmítlo soubor");
            try (OutputStream os = cr.openOutputStream(uri)) {
                if (os == null) throw new IOException("nelze otevřít soubor");
                os.write(data);
            } catch (IOException e) {
                cr.delete(uri, null, null);
                throw e;
            }
            v.clear();
            v.put(MediaStore.MediaColumns.IS_PENDING, 0);
            cr.update(uri, v, null, null);
        } else {
            File dir = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "Sklony");
            if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException("nelze vytvořit složku");
            try (OutputStream os = new FileOutputStream(new File(dir, name))) {
                os.write(data);
            }
        }
    }
}
