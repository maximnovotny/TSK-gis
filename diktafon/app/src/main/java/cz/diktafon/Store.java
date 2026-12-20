package cz.diktafon;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Seznam nahrávek (recordings.json v soukromé složce aplikace) a nastavení.
 * Položka: id, title, file, created, durMs, kind (dict|call|import),
 * text, status (none|recording|queued|running|done|error), err, engine, progress.
 */
final class Store {
    private Store() {}

    private static JSONArray items;
    /** Zvyšuje se při každé změně seznamu; aplikace podle něj pozná, že má seznam načíst znovu. */
    static volatile int rev;

    static File dir(Context c) {
        File d = new File(c.getFilesDir(), "rec");
        if (!d.exists()) d.mkdirs();
        return d;
    }

    static File audio(Context c, JSONObject it) {
        return new File(dir(c), it.optString("file"));
    }

    private static File index(Context c) {
        return new File(c.getFilesDir(), "recordings.json");
    }

    private static void ensure(Context c) {
        if (items != null) return;
        File f = index(c);
        try {
            items = f.exists() ? new JSONArray(new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8)) : new JSONArray();
        } catch (IOException | JSONException e) {
            items = new JSONArray();
        }
        // Po pádu nebo restartu nezůstane nic viset ve stavu „nahrávám“ nebo „přepisuji“.
        for (int i = 0; i < items.length(); i++) {
            JSONObject it = items.optJSONObject(i);
            String st = it.optString("status");
            if ("recording".equals(st)) put(it, "status", "none");
            if ("running".equals(st) || "queued".equals(st)) put(it, "status", "none");
        }
    }

    private static void save(Context c) {
        rev++;
        File f = index(c), tmp = new File(c.getFilesDir(), "recordings.json.tmp");
        try (FileOutputStream os = new FileOutputStream(tmp)) {
            os.write(items.toString().getBytes(StandardCharsets.UTF_8));
            os.getFD().sync();
        } catch (IOException e) {
            return;
        }
        //noinspection ResultOfMethodCallIgnored
        tmp.renameTo(f);
    }

    static void put(JSONObject o, String k, Object v) {
        try {
            o.put(k, v);
        } catch (JSONException ignored) {
        }
    }

    static synchronized String json(Context c) {
        ensure(c);
        return items.toString();
    }

    static synchronized JSONObject get(Context c, String id) {
        ensure(c);
        for (int i = 0; i < items.length(); i++) {
            JSONObject it = items.optJSONObject(i);
            if (id.equals(it.optString("id"))) return it;
        }
        return null;
    }

    static synchronized JSONObject latest(Context c) {
        ensure(c);
        return items.length() > 0 ? items.optJSONObject(0) : null;
    }

    /** Nová položka jde na začátek seznamu (nejnovější nahoře). */
    static synchronized JSONObject add(Context c, String kind, String title, String ext) {
        ensure(c);
        long now = System.currentTimeMillis();
        String id = Long.toString(now, 36);
        while (get(c, id) != null) id = Long.toString(++now, 36);
        JSONObject it = new JSONObject();
        put(it, "id", id);
        put(it, "title", title != null ? title : defaultTitle(kind, now));
        put(it, "file", id + ext);
        put(it, "created", now);
        put(it, "durMs", 0);
        put(it, "kind", kind);
        put(it, "text", "");
        put(it, "status", "none");
        JSONArray n = new JSONArray();
        n.put(it);
        for (int i = 0; i < items.length(); i++) n.put(items.opt(i));
        items = n;
        save(c);
        return it;
    }

    static String defaultTitle(String kind, long when) {
        String d = new SimpleDateFormat("d. M. H:mm", new Locale("cs", "CZ")).format(new Date(when));
        return ("call".equals(kind) ? "Hovor " : "import".equals(kind) ? "Import " : "Diktát ") + d;
    }

    interface Edit {
        void apply(JSONObject it);
    }

    static synchronized boolean update(Context c, String id, Edit e) {
        JSONObject it = get(c, id);
        if (it == null) return false;
        e.apply(it);
        save(c);
        return true;
    }

    static synchronized void remove(Context c, String id) {
        ensure(c);
        JSONArray n = new JSONArray();
        for (int i = 0; i < items.length(); i++) {
            JSONObject it = items.optJSONObject(i);
            if (id.equals(it.optString("id"))) {
                //noinspection ResultOfMethodCallIgnored
                audio(c, it).delete();
            } else {
                n.put(it);
            }
        }
        items = n;
        save(c);
    }

    // ------------------------------------------------------------------ nastavení

    static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("diktafon", Context.MODE_PRIVATE);
    }

    static String lang(Context c) {
        return prefs(c).getString("lang", "cs-CZ");
    }

    static boolean flag(Context c, String key) {
        boolean def = !"offlineOnly".equals(key);
        return prefs(c).getBoolean(key, def);
    }

    static String callSource(Context c) {
        return prefs(c).getString("callSource", "recognition");
    }

    static JSONObject settings(Context c) {
        JSONObject o = new JSONObject();
        put(o, "lang", lang(c));
        put(o, "autoTranscribe", flag(c, "autoTranscribe"));
        put(o, "offline", flag(c, "offline"));
        put(o, "callPrompt", flag(c, "callPrompt"));
        put(o, "callAutoStop", flag(c, "callAutoStop"));
        put(o, "callSource", callSource(c));
        return o;
    }

    static void setSetting(Context c, String key, String value) {
        SharedPreferences.Editor e = prefs(c).edit();
        switch (key) {
            case "lang":
            case "callSource":
                e.putString(key, value);
                break;
            case "autoTranscribe":
            case "offline":
            case "callPrompt":
            case "callAutoStop":
                e.putBoolean(key, "true".equals(value));
                break;
            default:
                return;
        }
        e.apply();
    }
}
