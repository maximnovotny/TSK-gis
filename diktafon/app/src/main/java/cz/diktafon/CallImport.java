package cz.diktafon;

import android.annotation.SuppressLint;
import android.Manifest;
import android.annotation.TargetApi;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.job.JobInfo;
import android.app.job.JobScheduler;
import android.content.ComponentName;
import android.content.ContentUris;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.drawable.Icon;
import android.net.Uri;
import android.os.Build;
import android.os.PowerManager;
import android.provider.MediaStore;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Automatický přepis nahrávek hovorů, které uložila vestavěná aplikace Telefon
 * (Samsung, Xiaomi, OnePlus/OPPO, Huawei, Honor, Vivo…). Hledá je v MediaStore podle
 * názvu složky (…/Call/, call_rec, CallRecord, Call Recordings…). Nové nahrávky přidá do
 * seznamu bez kopie zvuku a pošle k přepisu; když Android přepis na pozadí nedovolí,
 * ukáže oznámení „Přepsat“, které stačí ťuknout.
 */
@TargetApi(33) // vše je za kontrolou supported()
final class CallImport {
    private CallImport() {}

    static final String KEY = "callImport";
    private static final String P_SINCE = "callSince";
    static final int JOB_TRIGGER = 41, JOB_RETRY = 42;
    static final String CH = "calls";
    private static final int NOTIF_BASE = 1000;

    /** Složky nahrávek hovorů obsahují v cestě jedno z těchto slov (LIKE nerozlišuje velikost písmen). */
    private static final String[] WORDS = {"call", "hovor", "anruf", "appel", "llamad", "chiamat", "rozmow", "phonerecord"};

    @SuppressLint("ObsoleteSdkInt") // volá se i ze starších systémů, třída je jen označená pro 33+
    static boolean supported() {
        return Build.VERSION.SDK_INT >= 33;
    }

    static boolean hasPerm(Context c) {
        return supported() && c.checkSelfPermission(Manifest.permission.READ_MEDIA_AUDIO) == PackageManager.PERMISSION_GRANTED;
    }

    static boolean on(Context c) {
        return Store.prefs(c).getBoolean(KEY, false);
    }

    static boolean enabled(Context c) {
        return supported() && on(c) && hasPerm(c);
    }

    /** Zapne nebo vypne hlídání; při zapnutí se starší nahrávky nepřepisují (jen nové od teď). */
    static void enable(Context c, boolean enable) {
        SharedPreferences.Editor e = Store.prefs(c).edit().putBoolean(KEY, enable);
        if (enable && !Store.prefs(c).contains(P_SINCE)) e.putLong(P_SINCE, System.currentTimeMillis() / 1000);
        e.apply();
        if (enable && hasPerm(c)) schedule(c);
        else cancel(c);
    }

    // ------------------------------------------------------------------ plánování

    static void schedule(Context c) {
        if (!enabled(c)) return;
        JobScheduler js = c.getSystemService(JobScheduler.class);
        JobInfo ji = new JobInfo.Builder(JOB_TRIGGER, new ComponentName(c, CallScanJob.class))
                .addTriggerContentUri(new JobInfo.TriggerContentUri(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                        JobInfo.TriggerContentUri.FLAG_NOTIFY_FOR_DESCENDANTS))
                .setTriggerContentUpdateDelay(3000)
                .setTriggerContentMaxDelay(20000)
                .build();
        try {
            js.schedule(ji);
        } catch (RuntimeException ignored) {
        }
    }

    /** Nahrávka se možná ještě zapisuje: podívat se znovu za chvíli. */
    static void scheduleRetry(Context c) {
        JobScheduler js = c.getSystemService(JobScheduler.class);
        JobInfo ji = new JobInfo.Builder(JOB_RETRY, new ComponentName(c, CallScanJob.class))
                .setMinimumLatency(15000)
                .setOverrideDeadline(90000)
                .build();
        try {
            js.schedule(ji);
        } catch (RuntimeException ignored) {
        }
    }

    static void cancel(Context c) {
        JobScheduler js = c.getSystemService(JobScheduler.class);
        js.cancel(JOB_TRIGGER);
        js.cancel(JOB_RETRY);
    }

    // ------------------------------------------------------------------ hledání

    static final class Found {
        Uri uri;
        String name, path;
        long added, modified, dur;
    }

    private static String selection() {
        StringBuilder sb = new StringBuilder("(");
        for (int i = 0; i < WORDS.length; i++) {
            if (i > 0) sb.append(" OR ");
            sb.append(MediaStore.Audio.Media.RELATIVE_PATH).append(" LIKE ?");
        }
        return sb.append(")").toString();
    }

    private static List<String> args() {
        List<String> a = new ArrayList<>();
        for (String w : WORDS) a.add("%" + w + "%");
        return a;
    }

    /** Nahrávky hovorů přidané po čase sinceSec (sekundy), nejnovější první. */
    static List<Found> query(Context c, long sinceSec, int limit) {
        List<Found> out = new ArrayList<>();
        if (!hasPerm(c)) return out;
        String[] proj = {MediaStore.Audio.Media._ID, MediaStore.Audio.Media.DISPLAY_NAME, MediaStore.Audio.Media.RELATIVE_PATH,
                MediaStore.Audio.Media.DATE_ADDED, MediaStore.Audio.Media.DATE_MODIFIED, MediaStore.Audio.Media.DURATION};
        List<String> a = args();
        a.add(String.valueOf(sinceSec));
        String sel = selection() + " AND " + MediaStore.Audio.Media.DATE_ADDED + " > ?";
        try (Cursor cur = c.getContentResolver().query(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, proj, sel,
                a.toArray(new String[0]), MediaStore.Audio.Media.DATE_ADDED + " DESC")) {
            if (cur == null) return out;
            while (cur.moveToNext() && out.size() < limit) {
                Found f = new Found();
                f.uri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, cur.getLong(0));
                f.name = cur.getString(1) != null ? cur.getString(1) : "";
                f.path = cur.getString(2) != null ? cur.getString(2) : "";
                f.added = cur.getLong(3);
                f.modified = cur.getLong(4);
                f.dur = cur.getLong(5);
                out.add(f);
            }
        } catch (RuntimeException ignored) {
        }
        return out;
    }

    /** Čitelný název ze jména souboru: „Call recording Jan Novák_231220_140512.m4a“ → „Hovor: Jan Novák“. */
    static String title(String name, long addedSec) {
        String n = name.replaceAll("\\.[A-Za-z0-9]{1,5}$", "");
        n = n.replaceAll("(?i)^(call[ _-]?recording|call[ _-]?rec|callrecord|record(ing)?|call)([ _-]+|$)", "");
        n = n.replaceAll("(^|[ _@-]+)(\\d{10,14}|\\d{6,8}[ _-]\\d{4,6})$", "");
        n = n.replaceAll("^(.+)\\((\\1)\\)$", "$1");
        n = n.replace('_', ' ').trim();
        if (n.length() > 60) n = n.substring(0, 60).trim();
        return n.replaceAll("[\\s()+-]", "").isEmpty() ? Store.defaultTitle("call", addedSec * 1000)
                : n.toLowerCase(java.util.Locale.ROOT).startsWith("hovor") ? n : "Hovor: " + n;
    }

    /**
     * Najde nové nahrávky hovorů a pošle je k přepisu.
     * @param foreground true, když je aplikace na obrazovce (přepis jde spustit vždy)
     * @return počet nově přidaných nahrávek
     */
    static synchronized int scan(Context c, boolean foreground) {
        if (!enabled(c)) return 0;
        SharedPreferences p = Store.prefs(c);
        long since = p.getLong(P_SINCE, System.currentTimeMillis() / 1000);
        long now = System.currentTimeMillis() / 1000;
        List<Found> list = query(c, since - 1, 25);
        long newSince = since;
        boolean retry = false;
        int added = 0;
        for (int i = list.size() - 1; i >= 0; i--) { // od nejstarší
            Found f = list.get(i);
            String src = f.uri.toString();
            if (Store.hasSource(c, src) || Store.isForgotten(c, src)) {
                if (!retry) newSince = Math.max(newSince, f.added);
                continue;
            }
            // Telefon soubor možná ještě zapisuje (hovor běží nebo právě skončil).
            if (CallService.inCall || now - Math.max(f.modified, f.added) < 5 || (f.dur <= 0 && now - f.added < 120)) {
                retry = true;
                continue;
            }
            JSONObject it = Store.addSource(c, "call", title(f.name, f.added), src, f.added * 1000, f.dur);
            added++;
            if (!retry) newSince = Math.max(newSince, f.added);
            transcribe(c, it.optString("id"), foreground);
        }
        if (newSince != since) p.edit().putLong(P_SINCE, newSince).apply();
        if (retry) scheduleRetry(c);
        if (added > 0) DictaWidget.updateAll(c);
        return added;
    }

    /** „Přepsat poslední hovor“: vezme nejnovější nahrávku hovoru, i starší. */
    static String latest(Context c) {
        List<Found> list = query(c, 0, 1);
        if (list.isEmpty()) return "none";
        Found f = list.get(0);
        String src = f.uri.toString();
        try {
            JSONArray a = new JSONArray(Store.json(c));
            for (int i = 0; i < a.length(); i++) {
                JSONObject it = a.getJSONObject(i);
                if (src.equals(it.optString("src"))) {
                    String st = it.optString("status");
                    if (!"done".equals(st) && !"running".equals(st) && !"queued".equals(st)) transcribe(c, it.optString("id"), true);
                    return "exists:" + it.optString("id");
                }
            }
        } catch (org.json.JSONException ignored) {
        }
        JSONObject it = Store.addSource(c, "call", title(f.name, f.added), src, f.added * 1000, f.dur);
        transcribe(c, it.optString("id"), true);
        return "added:" + it.optString("id");
    }

    private static void transcribe(Context c, String id, boolean foreground) {
        Intent i = DictaService.intent(c, DictaService.A_TRANSCRIBE).putExtra(DictaService.EX_ID, id);
        if (!DictaService.command(c, i) && !foreground) notifyPending(c, id);
    }

    /** Stav pro nastavení: podpora, oprávnění, nalezené složky. */
    static JSONObject info(Context c) {
        JSONObject o = new JSONObject();
        Store.put(o, "supported", supported());
        Store.put(o, "perm", hasPerm(c));
        Store.put(o, "on", on(c));
        PowerManager pm = c.getSystemService(PowerManager.class);
        Store.put(o, "battery", pm != null && pm.isIgnoringBatteryOptimizations(c.getPackageName()));
        JSONArray folders = new JSONArray();
        if (hasPerm(c)) {
            Map<String, Integer> count = new LinkedHashMap<>();
            for (Found f : query(c, 0, 500)) count.merge(f.path, 1, Integer::sum);
            for (Map.Entry<String, Integer> e : count.entrySet()) {
                JSONObject f = new JSONObject();
                Store.put(f, "path", e.getKey());
                Store.put(f, "count", e.getValue());
                folders.put(f);
                if (folders.length() >= 4) break;
            }
        }
        Store.put(o, "folders", folders);
        return o;
    }

    // ------------------------------------------------------------------ oznámení

    static int notifId(String id) {
        return NOTIF_BASE + (id.hashCode() & 0x7fff);
    }

    private static NotificationManager channel(Context c) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        NotificationChannel ch = new NotificationChannel(CH, c.getString(R.string.ch_calls), NotificationManager.IMPORTANCE_DEFAULT);
        nm.createNotificationChannel(ch);
        return nm;
    }

    /** Přepis na pozadí nešel spustit: jedno ťuknutí na oznámení ho spustí (to Android dovolí vždy). */
    static void notifyPending(Context c, String id) {
        JSONObject it = Store.get(c, id);
        if (it == null) return;
        PendingIntent pi = DictaService.servicePi(c, notifId(id), DictaService.intent(c, DictaService.A_TRANSCRIBE).putExtra(DictaService.EX_ID, id));
        Notification n = new Notification.Builder(c, CH)
                .setSmallIcon(R.drawable.ic_stat_mic)
                .setContentTitle(c.getString(R.string.calls_pending_title))
                .setContentText(it.optString("title") + " · " + DictaWidget.duration(it.optLong("durMs")))
                .setContentIntent(pi)
                .setAutoCancel(true)
                .addAction(new Notification.Action.Builder(Icon.createWithResource(c, R.drawable.ic_mic), c.getString(R.string.calls_pending_action), pi).build())
                .build();
        channel(c).notify(notifId(id), n);
    }

    static void cancelNotif(Context c, String id) {
        c.getSystemService(NotificationManager.class).cancel(notifId(id));
    }

    /** Hotový přepis hovoru: text v oznámení, ťuknutím se otevře v aplikaci. */
    static void notifyDone(Context c, String id) {
        JSONObject it = Store.get(c, id);
        if (it == null) return;
        String text = it.optString("text");
        Intent open = new Intent(c, MainActivity.class).setAction(MainActivity.A_OPEN).putExtra(DictaService.EX_ID, id)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        PendingIntent pi = PendingIntent.getActivity(c, notifId(id), open, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Intent share = Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain")
                .putExtra(Intent.EXTRA_SUBJECT, it.optString("title")).putExtra(Intent.EXTRA_TEXT, text), c.getString(R.string.share_text));
        PendingIntent sharePi = PendingIntent.getActivity(c, notifId(id) + 1, share, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        String shortText = text.length() > 600 ? text.substring(0, 600) + "…" : text;
        Notification n = new Notification.Builder(c, CH)
                .setSmallIcon(R.drawable.ic_stat_mic)
                .setContentTitle(it.optString("title"))
                .setContentText(shortText)
                .setStyle(new Notification.BigTextStyle().bigText(shortText))
                .setContentIntent(pi)
                .setAutoCancel(true)
                .addAction(new Notification.Action.Builder(Icon.createWithResource(c, R.drawable.ic_stat_mic), c.getString(R.string.share_text), sharePi).build())
                .build();
        channel(c).notify(notifId(id), n);
    }
}
