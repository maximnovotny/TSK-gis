package cz.pudorys;

import android.app.Activity;
import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.pdf.PdfDocument;
import android.net.Uri;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Výstupy projektu: PDF (výkres podlaží, výkaz výměr, míry místností), DXF R12 v milimetrech
 * pro CAD a CSV pro tabulkový procesor. Sdílí se přes {@link ExportProvider}.
 */
final class Export {
    private Export() {}

    static final String[] FORMATS = {"PDF – výkres, 3D pohled a výkaz výměr", "DXF – pro CAD (mm)", "CSV – tabulka",
            "OBJ – 3D model (Blender, 3D tisk)"};

    static void choose(Activity a, Project p) {
        boolean[] on = {true, false, false, false};
        Ui.dialog(a).setTitle("Export: " + p.name)
                .setMultiChoiceItems(FORMATS, on, (d, w, v) -> on[w] = v)
                .setPositiveButton("Sdílet", (d, w) -> {
                    try {
                        List<File> files = write(a, p, on[0], on[1], on[2], on[3]);
                        if (files.isEmpty()) {
                            Ui.toast(a, "Vyberte aspoň jeden formát");
                            return;
                        }
                        share(a, p, files, "Poslat výkres");
                    } catch (IOException e) {
                        Ui.toast(a, "Export se nepovedl: " + e.getMessage());
                    }
                })
                .setNegativeButton("Zrušit", null).show();
    }

    static List<File> write(Context c, Project p, boolean pdf, boolean dxf, boolean csv) throws IOException {
        return write(c, p, pdf, dxf, csv, false);
    }

    static List<File> write(Context c, Project p, boolean pdf, boolean dxf, boolean csv, boolean obj)
            throws IOException {
        File dir = cleanDir(c);
        String base = "Pudorys_" + safe(p.name);
        List<File> out = new ArrayList<>();
        if (pdf) {
            File f = new File(dir, base + ".pdf");
            try (OutputStream os = new FileOutputStream(f)) {
                pdf(c, p, os);
            }
            out.add(f);
        }
        if (dxf) {
            File f = new File(dir, base + ".dxf");
            try (OutputStream os = new FileOutputStream(f)) {
                os.write(dxf(p).getBytes(StandardCharsets.ISO_8859_1));
            }
            out.add(f);
        }
        if (csv) {
            File f = new File(dir, base + ".csv");
            try (OutputStream os = new FileOutputStream(f)) {
                os.write(new byte[]{(byte) 0xEF, (byte) 0xBB, (byte) 0xBF});
                os.write(csv(p).getBytes(StandardCharsets.UTF_8));
            }
            out.add(f);
        }
        if (obj) out.addAll(obj(dir, base, p.name, Model3D.project(p)));
        return out;
    }

    /** 3D model (jen zobrazená místnost nebo podlaží) jako OBJ + MTL ke sdílení. */
    static List<File> write3d(Context c, Project p, List<Model3D> models, String suffix) throws IOException {
        File dir = cleanDir(c);
        return obj(dir, "Pudorys_" + safe(p.name) + "_" + suffix, p.name, models);
    }

    private static File cleanDir(Context c) throws IOException {
        File dir = ExportProvider.dir(c);
        if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException("Nelze vytvořit složku");
        File[] old = dir.listFiles();
        if (old != null) for (File f : old) f.delete();
        return dir;
    }

    private static List<File> obj(File dir, String base, String title, List<Model3D> models) throws IOException {
        if (models.isEmpty()) throw new IOException("Projekt nemá žádnou zakreslenou místnost");
        File o = new File(dir, base + ".obj"), m = new File(dir, base + ".mtl");
        try (OutputStream os = new FileOutputStream(o)) {
            os.write(Model3D.obj(title, models, m.getName()).getBytes(StandardCharsets.UTF_8));
        }
        try (OutputStream os = new FileOutputStream(m)) {
            os.write(Model3D.mtl().getBytes(StandardCharsets.UTF_8));
        }
        List<File> out = new ArrayList<>();
        out.add(o);
        out.add(m);
        return out;
    }

    static void share(Activity a, Project p, List<File> files, String title) {
        ArrayList<Uri> uris = new ArrayList<>();
        for (File f : files) uris.add(ExportProvider.uriFor(f.getName()));
        Intent i;
        if (uris.size() == 1) {
            i = new Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris.get(0))
                    .setType(ExportProvider.mimeOf(files.get(0).getName()));
        } else {
            i = new Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                    .setType("*/*");
        }
        ClipData clip = ClipData.newRawUri(files.get(0).getName(), uris.get(0));
        for (int k = 1; k < uris.size(); k++) clip.addItem(new ClipData.Item(uris.get(k)));
        i.setClipData(clip);
        i.putExtra(Intent.EXTRA_SUBJECT, "Půdorys – " + p.name);
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            a.startActivity(Intent.createChooser(i, title));
        } catch (android.content.ActivityNotFoundException e) {
            Ui.toast(a, "Není aplikace, která by soubor přijala");
        }
    }

    /** Název souboru bez diakritiky a zvláštních znaků. */
    static String safe(String s) {
        String n = Normalizer.normalize(s == null ? "" : s, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        n = n.replaceAll("[^A-Za-z0-9._-]+", "_").replaceAll("_+", "_").replaceAll("^_|_$", "");
        if (n.length() > 40) n = n.substring(0, 40);
        return n.isEmpty() ? "projekt" : n;
    }

    // ================================================================== PDF

    private static final int PW = 595, PH = 842, M = 40;

    private static final class Pdf {
        final PdfDocument doc = new PdfDocument();
        final Context c;
        final Project p;
        PdfDocument.Page page;
        Canvas cv;
        float y;
        int no;
        final Paint t = new Paint(Paint.ANTI_ALIAS_FLAG), line = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Typeface bold = Typeface.create("sans-serif-condensed", Typeface.BOLD),
                normal = Typeface.create("sans-serif", Typeface.NORMAL);

        Pdf(Context c, Project p) {
            this.c = c;
            this.p = p;
            line.setColor(0xFFD9DEE4);
            line.setStrokeWidth(0.7f);
        }

        void newPage(String title) {
            finish();
            no++;
            page = doc.startPage(new PdfDocument.PageInfo.Builder(PW, PH, no).create());
            cv = page.getCanvas();
            // Hlavička.
            t.setColor(c.getColor(R.color.accent));
            cv.drawRect(M, M - 6, M + 34, M - 3, t);
            text(p.name, M, M + 14, 17, true, c.getColor(R.color.ink), Paint.Align.LEFT);
            text(title, PW - M, M + 14, 12, true, c.getColor(R.color.ink2), Paint.Align.RIGHT);
            String sub = (p.address.isEmpty() ? "" : p.address + " · ")
                    + new SimpleDateFormat("d. M. yyyy", new Locale("cs")).format(new Date());
            text(sub, M, M + 30, 10, false, c.getColor(R.color.ink2), Paint.Align.LEFT);
            cv.drawLine(M, M + 40, PW - M, M + 40, line);
            text("Půdorys · strana " + no, PW - M, PH - M + 16, 8, false, c.getColor(R.color.ink3), Paint.Align.RIGHT);
            y = M + 62;
        }

        void finish() {
            if (page != null) doc.finishPage(page);
            page = null;
        }

        void text(String s, float x, float yy, float size, boolean b, int color, Paint.Align al) {
            t.setTypeface(b ? bold : normal);
            t.setTextSize(size);
            t.setColor(color);
            t.setTextAlign(al);
            cv.drawText(s, x, yy, t);
        }

        void need(float h, String title) {
            if (page == null || y + h > PH - M - 10) newPage(title);
        }
    }

    static void pdf(Context c, Project p, OutputStream os) throws IOException {
        Pdf d = new Pdf(c, p);
        int ink = c.getColor(R.color.ink), ink2 = c.getColor(R.color.ink2);

        // Výkres každého podlaží.
        for (Project.Floor f : p.floors) {
            if (f.rooms.isEmpty()) continue;
            d.newPage("Půdorys · " + f.name);
            Map<String, Solver.Solution> sols = Floors.solve(f);
            double[] b = Floors.bounds(f.rooms, sols);
            RectF box = new RectF(M, d.y, PW - M, PH - M - 70);
            Matrix m = Floors.fit(b, box, 34);
            PlanPainter pp = new PlanPainter(c, 0.62f);
            Floors.draw(d.cv, pp, m, f, sols, PlanPainter.ALL, null, c.getColor(R.color.room), 0);
            scaleBar(d, m, PH - M - 46);
            legend(d, PH - M - 46);

            // 3D pohled na podlaží („domeček“ s odkrytými předními stěnami).
            Model3D model = Model3D.of(f, sols, null);
            if (!model.plans.isEmpty()) {
                d.newPage("3D pohled · " + f.name);
                Render3D r = new Render3D(c, 0.62f);
                r.background = Color.WHITE;
                r.model = model;
                r.fit();
                int w = PW - 2 * M, h = (int) (PH - M - 30 - d.y);
                d.cv.save();
                d.cv.translate(M, d.y);
                d.cv.clipRect(0, 0, w, h);
                r.draw(d.cv, w, h);
                d.cv.restore();
            }
        }

        // Výkaz výměr.
        d.newPage("Výkaz výměr");
        String[] head = {"Místnost", "Podlaha", "Obvod", "Výška", "Objem", "Stěny čistě", "Lišty"};
        float[] xs = {M, 290, 340, 390, 445, 505, PW - M}; // název, pak pravé okraje sloupců
        Metrics all = new Metrics();
        for (Project.Floor f : p.floors) {
            if (f.rooms.isEmpty()) continue;
            d.need(60, "Výkaz výměr");
            d.text(f.name, M, d.y, 13, true, ink, Paint.Align.LEFT);
            d.y += 16;
            for (int i = 0; i < head.length; i++) {
                d.text(head[i], i == 0 ? xs[0] : xs[i] - 4, d.y, 8.5f, true, ink2,
                        i == 0 ? Paint.Align.LEFT : Paint.Align.RIGHT);
            }
            d.y += 5;
            d.cv.drawLine(M, d.y, PW - M, d.y, d.line);
            d.y += 13;
            Metrics sum = new Metrics();
            for (Room r : f.rooms) {
                if (r.size() < 3) continue;
                Metrics mt = Metrics.of(r, Solver.solve(r));
                sum.add(mt);
                d.need(16, "Výkaz výměr");
                row(d, xs, (mt.complete ? "" : "~ ") + r.name, mt, ink);
            }
            d.cv.drawLine(M, d.y - 9, PW - M, d.y - 9, d.line);
            row(d, xs, "Celkem " + f.name, sum, ink);
            d.y += 10;
            all.add(sum);
        }
        if (p.floors.size() > 1) {
            d.need(20, "Výkaz výměr");
            row(d, xs, "Celkem projekt", all, c.getColor(R.color.accent_dark));
        }
        d.y += 8;
        d.need(40, "Výkaz výměr");
        String note = "Plochy v m², délky v m. Stěny čistě = obvod × výška bez otvorů. "
                + "Lišty = obvod bez šířek dveří a průchodů. „~“ = místnost nemá změřené všechny stěny.";
        wrap(d, note, 8.5f, ink2);

        // Míry místností.
        d.newPage("Míry místností");
        String[] st = {"změřeno DISTEM", "z kamery (AR)", "dopočteno", "odhad z náčrtu"};
        for (Project.Floor f : p.floors) {
            for (Room r : f.rooms) {
                if (r.size() < 3) continue;
                Solver.Solution s = Solver.solve(r);
                d.need(36 + 12 * r.size(), "Míry místností");
                d.text(r.name + " (" + f.name + ")", M, d.y, 12, true, ink, Paint.Align.LEFT);
                Metrics mt = Metrics.of(r, s);
                d.text(Fmt.m2(mt.floor) + (Double.isNaN(s.misclosure) ? "" : " · uzávěr " + Fmt.num(s.misclosure * 100, 1) + " cm"),
                        PW - M, d.y, 10, true, ink2, Paint.Align.RIGHT);
                d.y += 15;
                for (int i = 0; i < r.size(); i++) {
                    Room.Corner k = r.corner(i);
                    String how = k.src == Room.SRC_MANUAL && s.state[i] == Solver.MEASURED ? "zadáno ručně" : st[s.state[i]];
                    d.text(r.wallName(i), M + 8, d.y, 9.5f, false, ink, Paint.Align.LEFT);
                    d.text(Fmt.mm(s.len[i]), M + 130, d.y, 9.5f, true, ink, Paint.Align.RIGHT);
                    d.text(how, M + 140, d.y, 9, false, ink2, Paint.Align.LEFT);
                    d.text("úhel " + Room.letter(i) + " " + Fmt.deg(s.angle[i]), M + 260, d.y, 9, false, ink2, Paint.Align.LEFT);
                    d.y += 12;
                }
                for (Room.Diag dg : r.diags) {
                    d.text("úhlopříčka " + Room.letter(dg.a) + "–" + Room.letter(dg.b), M + 8, d.y, 9.5f, false, ink, Paint.Align.LEFT);
                    d.text(Fmt.mm(dg.len), M + 130, d.y, 9.5f, true, ink, Paint.Align.RIGHT);
                    d.y += 12;
                }
                if (!Double.isNaN(r.height)) {
                    d.text("výška", M + 8, d.y, 9.5f, false, ink, Paint.Align.LEFT);
                    d.text(Fmt.mm(r.height), M + 130, d.y, 9.5f, true, ink, Paint.Align.RIGHT);
                    d.y += 12;
                }
                for (int o = 0; o < r.openings.size(); o++) {
                    Room.Opening op = r.openings.get(o);
                    String s2 = Room.OPENING_NAMES[op.type] + " ve stěně " + r.wallName(op.wall) + ": "
                            + Fmt.num(op.width, 2) + " × " + Fmt.num(op.height, 2) + " m"
                            + (op.type == Room.WINDOW ? ", parapet " + Fmt.num(op.sill, 2) + " m" : "");
                    d.need(12, "Míry místností");
                    d.text(s2, M + 8, d.y, 9, false, ink2, Paint.Align.LEFT);
                    d.y += 12;
                }
                d.y += 10;
            }
        }
        if (!p.note.isEmpty()) {
            d.need(30, "Míry místností");
            d.text("Poznámka", M, d.y, 11, true, ink, Paint.Align.LEFT);
            d.y += 14;
            wrap(d, p.note, 9.5f, ink2);
        }
        d.finish();
        d.doc.writeTo(os);
        d.doc.close();
    }

    private static void row(Pdf d, float[] xs, String name, Metrics m, int color) {
        d.text(name, xs[0], d.y, 9.5f, false, color, Paint.Align.LEFT);
        String[] v = {Fmt.num(m.floor, 2), Fmt.num(m.perimeter, 2), Fmt.num(m.height, 2), Fmt.num(m.volume, 2),
                Fmt.num(m.wallsNet, 2), Fmt.num(m.skirting, 2)};
        for (int i = 0; i < v.length; i++) d.text(v[i], xs[i + 1] - 4, d.y, 9.5f, i == 0, color, Paint.Align.RIGHT);
        d.y += 15;
    }

    private static void wrap(Pdf d, String s, float size, int color) {
        d.t.setTextSize(size);
        d.t.setTypeface(d.normal);
        StringBuilder lineB = new StringBuilder();
        for (String w : s.split(" ")) {
            String next = lineB.length() == 0 ? w : lineB + " " + w;
            if (d.t.measureText(next) > PW - 2 * M && lineB.length() > 0) {
                d.text(lineB.toString(), M, d.y, size, false, color, Paint.Align.LEFT);
                d.y += size + 4;
                lineB = new StringBuilder(w);
            } else {
                lineB = new StringBuilder(next);
            }
        }
        if (lineB.length() > 0) {
            d.text(lineB.toString(), M, d.y, size, false, color, Paint.Align.LEFT);
            d.y += size + 4;
        }
    }

    private static void scaleBar(Pdf d, Matrix m, float y) {
        float k = m.mapRadius(1); // bodů na metr
        double[] steps = {0.5, 1, 2, 5, 10, 20, 50};
        double len = 1;
        for (double s : steps) {
            if (s * k <= 120) len = s;
        }
        float w = (float) (len * k);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(d.c.getColor(R.color.ink));
        d.cv.drawRect(M, y, M + w / 2, y + 4, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(0.8f);
        d.cv.drawRect(M, y, M + w, y + 4, p);
        d.text("0", M, y + 15, 8, false, d.c.getColor(R.color.ink2), Paint.Align.CENTER);
        d.text(Fmt.num(len, len < 1 ? 1 : 0) + " m", M + w, y + 15, 8, false, d.c.getColor(R.color.ink2), Paint.Align.CENTER);
        // Měřítko při tisku A4 1:1.
        double scale = 1000 / (k / 72.0 * 25.4);
        d.text("M 1:" + Math.round(scale / 5) * 5 + " (A4)", M, y + 30, 8, false, d.c.getColor(R.color.ink3), Paint.Align.LEFT);
    }

    private static void legend(Pdf d, float y) {
        Object[][] items = {{"změřeno", R.color.ink}, {"≈ dopočteno", R.color.blue}, {"~ odhad", R.color.ink3},
                {"AR kamera", R.color.violet}};
        float x = PW - M;
        for (int i = items.length - 1; i >= 0; i--) {
            String s = (String) items[i][0];
            d.t.setTextSize(8.5f);
            float w = d.t.measureText(s);
            d.text(s, x, y + 8, 8.5f, true, d.c.getColor((Integer) items[i][1]), Paint.Align.RIGHT);
            x -= w + 16;
        }
        d.text("Kóty v metrech", PW - M, y + 24, 8, false, d.c.getColor(R.color.ink3), Paint.Align.RIGHT);
    }

    // ================================================================== DXF

    /** DXF R12 (AC1009): místnosti jako uzavřené křivky, otvory, kóty a popisy; jednotky mm. */
    static String dxf(Project p) {
        StringBuilder e = new StringBuilder();
        double ox = 0;
        for (Project.Floor f : p.floors) {
            if (f.rooms.isEmpty()) continue;
            Map<String, Solver.Solution> sols = Floors.solve(f);
            double[] b = Floors.bounds(f.rooms, sols);
            if (b == null) continue;
            double dx = ox - b[0];
            text(e, "TEXT", (b[0] + dx) * 1000, (b[3] + 0.8) * 1000, 350, 0, f.name, false);
            for (Room r : f.rooms) {
                if (r.size() < 3) continue;
                Solver.Solution s = sols.get(r.id);
                double[][] w = Floors.world(r, s);
                int n = w[0].length;
                for (int i = 0; i < n; i++) w[0][i] += dx;
                e.append("0\nPOLYLINE\n8\nMISTNOSTI\n66\n1\n70\n1\n10\n0.0\n20\n0.0\n30\n0.0\n");
                for (int i = 0; i < n; i++) {
                    e.append("0\nVERTEX\n8\nMISTNOSTI\n10\n").append(mm(w[0][i])).append("\n20\n").append(mm(w[1][i]))
                            .append("\n30\n0.0\n");
                }
                e.append("0\nSEQEND\n8\nMISTNOSTI\n");
                // Kóty stěn.
                for (int i = 0; i < n; i++) {
                    int j = (i + 1) % n;
                    double ex = w[0][j] - w[0][i], ey = w[1][j] - w[1][i], L = Math.hypot(ex, ey);
                    if (L < 1e-6) continue;
                    double ux = ex / L, uy = ey / L;
                    double mx = (w[0][i] + w[0][j]) / 2 + uy * 0.25, my = (w[1][i] + w[1][j]) / 2 - ux * 0.25;
                    double ang = Math.toDegrees(Math.atan2(uy, ux));
                    if (ang > 90.01) ang -= 180;
                    if (ang <= -90) ang += 180;
                    String tx = (s.state[i] == Solver.COMPUTED ? "~" : s.state[i] == Solver.ESTIMATE ? "?" : "")
                            + Fmt.num(s.len[i] * 1000, 0);
                    text(e, "KOTY", mx * 1000, my * 1000, 120, ang, tx, true);
                }
                // Otvory.
                for (Room.Opening o : r.openings) {
                    if (o.wall >= n) continue;
                    int i = o.wall, j = (i + 1) % n;
                    double ex = w[0][j] - w[0][i], ey = w[1][j] - w[1][i], L = Math.hypot(ex, ey);
                    if (L < 1e-6) continue;
                    double ux = ex / L, uy = ey / L, ix = -uy, iy = ux;
                    double ww = Math.min(o.width, L);
                    double st = Double.isNaN(o.offset) ? (L - ww) / 2 : Math.max(0, Math.min(L - ww, o.offset));
                    double ax = w[0][i] + ux * st, ay = w[1][i] + uy * st, bx = ax + ux * ww, by = ay + uy * ww;
                    if (o.type == Room.DOOR) {
                        lineE(e, "OTVORY", ax, ay, ax + ix * ww, ay + iy * ww);
                        double a0 = Math.toDegrees(Math.atan2(uy, ux)), a1 = Math.toDegrees(Math.atan2(iy, ix));
                        // Oblouk proti směru hodin od směru stěny ke křídlu.
                        e.append("0\nARC\n8\nOTVORY\n10\n").append(mm(ax)).append("\n20\n").append(mm(ay))
                                .append("\n30\n0.0\n40\n").append(mm(ww)).append("\n50\n").append(num(a0))
                                .append("\n51\n").append(num(a1)).append('\n');
                    } else if (o.type == Room.WINDOW) {
                        lineE(e, "OTVORY", ax - ix * 0.05, ay - iy * 0.05, bx - ix * 0.05, by - iy * 0.05);
                        lineE(e, "OTVORY", ax - ix * 0.1, ay - iy * 0.1, bx - ix * 0.1, by - iy * 0.1);
                    }
                    lineE(e, "OTVORY", ax, ay, ax - ix * 0.15, ay - iy * 0.15);
                    lineE(e, "OTVORY", bx, by, bx - ix * 0.15, by - iy * 0.15);
                }
                double[] lp = PlanPainter.labelPoint(w[0], w[1]);
                Metrics mt = Metrics.of(r, s);
                text(e, "TEXT", lp[0] * 1000, lp[1] * 1000 + 150, 200, 0, r.name, true);
                text(e, "TEXT", lp[0] * 1000, lp[1] * 1000 - 200, 180, 0, Fmt.num(mt.floor, 2) + " m2", true);
            }
            ox += (b[2] - b[0]) + 5;
        }
        StringBuilder d = new StringBuilder();
        d.append("0\nSECTION\n2\nHEADER\n9\n$ACADVER\n1\nAC1009\n9\n$INSBASE\n10\n0.0\n20\n0.0\n30\n0.0\n0\nENDSEC\n");
        d.append("0\nSECTION\n2\nTABLES\n");
        d.append("0\nTABLE\n2\nLTYPE\n70\n1\n0\nLTYPE\n2\nCONTINUOUS\n70\n0\n3\nSolid line\n72\n65\n73\n0\n40\n0.0\n0\nENDTAB\n");
        String[][] layers = {{"MISTNOSTI", "7"}, {"OTVORY", "4"}, {"KOTY", "3"}, {"TEXT", "2"}};
        d.append("0\nTABLE\n2\nLAYER\n70\n").append(layers.length).append('\n');
        for (String[] l : layers) {
            d.append("0\nLAYER\n2\n").append(l[0]).append("\n70\n0\n62\n").append(l[1]).append("\n6\nCONTINUOUS\n");
        }
        d.append("0\nENDTAB\n0\nENDSEC\n");
        d.append("0\nSECTION\n2\nENTITIES\n").append(e).append("0\nENDSEC\n0\nEOF\n");
        return d.toString();
    }

    private static void lineE(StringBuilder e, String layer, double x1, double y1, double x2, double y2) {
        e.append("0\nLINE\n8\n").append(layer).append("\n10\n").append(mm(x1)).append("\n20\n").append(mm(y1))
                .append("\n30\n0.0\n11\n").append(mm(x2)).append("\n21\n").append(mm(y2)).append("\n31\n0.0\n");
    }

    /** TEXT v souřadnicích mm; centered = zarovnat na střed (72=1, druhý bod 11/21). */
    private static void text(StringBuilder e, String layer, double x, double y, double h, double rot, String s,
                             boolean centered) {
        String t = ascii(s);
        e.append("0\nTEXT\n8\n").append(layer).append("\n10\n").append(num(x)).append("\n20\n").append(num(y))
                .append("\n30\n0.0\n40\n").append(num(h)).append("\n1\n").append(t).append('\n');
        if (rot != 0) e.append("50\n").append(num(rot)).append('\n');
        if (centered) {
            e.append("72\n1\n11\n").append(num(x)).append("\n21\n").append(num(y)).append("\n31\n0.0\n");
        }
    }

    /** R12 neumí Unicode: české znaky jako \U+XXXX (AutoCAD i LibreCAD je zobrazí). */
    static String ascii(String s) {
        StringBuilder b = new StringBuilder();
        for (char ch : s.toCharArray()) {
            if (ch == '\n' || ch == '\r') b.append(' ');
            else if (ch < 128) b.append(ch);
            else b.append(String.format(Locale.ROOT, "\\U+%04X", (int) ch));
        }
        return b.toString();
    }

    private static String mm(double meters) {
        return num(meters * 1000);
    }

    private static String num(double v) {
        return String.format(Locale.ROOT, "%.1f", v);
    }

    // ================================================================== CSV

    static String csv(Project p) {
        StringBuilder s = new StringBuilder();
        s.append("Projekt;").append(cell(p.name)).append("\r\n");
        if (!p.address.isEmpty()) s.append("Adresa;").append(cell(p.address)).append("\r\n");
        s.append("\r\n");
        s.append("Podlaží;Místnost;Podlaha [m²];Obvod [m];Výška [m];Objem [m³];Stěny hrubě [m²];Otvory [m²];"
                + "Stěny čistě [m²];Lišty [m];Dveře;Okna;Úplné\r\n");
        for (Project.Floor f : p.floors) {
            for (Room r : f.rooms) {
                if (r.size() < 3) continue;
                Metrics m = Metrics.of(r, Solver.solve(r));
                s.append(cell(f.name)).append(';').append(cell(r.name)).append(';').append(n(m.floor)).append(';')
                        .append(n(m.perimeter)).append(';').append(n(m.height)).append(';').append(n(m.volume))
                        .append(';').append(n(m.wallsGross)).append(';').append(n(m.openings)).append(';')
                        .append(n(m.wallsNet)).append(';').append(n(m.skirting)).append(';').append(m.doors)
                        .append(';').append(m.windows).append(';').append(m.complete ? "ano" : "ne").append("\r\n");
            }
        }
        s.append("\r\n");
        s.append("Podlaží;Místnost;Stěna;Délka [m];Původ;Úhel v počátečním rohu [°];Oprava [mm]\r\n");
        String[] st = {"DISTO", "AR", "dopočteno", "odhad"};
        for (Project.Floor f : p.floors) {
            for (Room r : f.rooms) {
                if (r.size() < 3) continue;
                Solver.Solution sol = Solver.solve(r);
                for (int i = 0; i < r.size(); i++) {
                    String src = st[sol.state[i]];
                    if (sol.state[i] == Solver.MEASURED && r.corner(i).src == Room.SRC_MANUAL) src = "ručně";
                    s.append(cell(f.name)).append(';').append(cell(r.name)).append(';').append(r.wallName(i)).append(';')
                            .append(Fmt.num(sol.len[i], 3)).append(';').append(src).append(';')
                            .append(Fmt.num(sol.angle[i], 2)).append(';')
                            .append(Double.isNaN(sol.resid[i]) ? "" : Fmt.num(-sol.resid[i] * 1000, 1)).append("\r\n");
                }
            }
        }
        return s.toString();
    }

    private static String n(double v) {
        return Double.isNaN(v) ? "" : Fmt.num(v, 2);
    }

    private static String cell(String s) {
        if (s == null) return "";
        if (s.contains(";") || s.contains("\"") || s.contains("\n")) return "\"" + s.replace("\"", "\"\"") + "\"";
        return s;
    }
}
