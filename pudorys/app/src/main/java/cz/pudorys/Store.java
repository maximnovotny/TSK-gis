package cz.pudorys;

import android.content.Context;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Projekty jako soubory JSON v soukromé složce aplikace (jeden soubor = jeden projekt).
 * Zápis přes dočasný soubor, ať se při vybité baterii nepoškodí rozpracovaný projekt.
 */
final class Store {
    private final File dir;

    Store(Context c) {
        dir = new File(c.getFilesDir(), "projects");
        //noinspection ResultOfMethodCallIgnored
        dir.mkdirs();
    }

    List<Project> list() {
        List<Project> out = new ArrayList<>();
        File[] fs = dir.listFiles((d, n) -> n.endsWith(".json"));
        if (fs != null) {
            for (File f : fs) {
                Project p = read(f);
                if (p != null) out.add(p);
            }
        }
        Collections.sort(out, (a, b) -> Long.compare(b.modified, a.modified));
        return out;
    }

    Project load(String id) {
        if (id == null) return null;
        return read(file(id));
    }

    void save(Project p) {
        p.modified = System.currentTimeMillis();
        File tmp = new File(dir, p.id + ".tmp");
        try (FileOutputStream os = new FileOutputStream(tmp)) {
            os.write(p.toJson().toString().getBytes(StandardCharsets.UTF_8));
            os.getFD().sync();
        } catch (IOException | JSONException e) {
            //noinspection ResultOfMethodCallIgnored
            tmp.delete();
            return;
        }
        //noinspection ResultOfMethodCallIgnored
        tmp.renameTo(file(p.id));
    }

    void delete(String id) {
        //noinspection ResultOfMethodCallIgnored
        file(id).delete();
    }

    private File file(String id) {
        return new File(dir, id.replaceAll("[^A-Za-z0-9-]", "") + ".json");
    }

    private static Project read(File f) {
        if (!f.exists()) return null;
        try (InputStream in = new FileInputStream(f)) {
            byte[] b = new byte[(int) f.length()];
            int off = 0;
            while (off < b.length) {
                int n = in.read(b, off, b.length - off);
                if (n < 0) break;
                off += n;
            }
            return Project.fromJson(new JSONObject(new String(b, 0, off, StandardCharsets.UTF_8)));
        } catch (IOException | JSONException e) {
            return null;
        }
    }
}
