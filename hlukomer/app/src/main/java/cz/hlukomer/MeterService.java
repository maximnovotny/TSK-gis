package cz.hlukomer;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;

import java.util.ArrayList;
import java.util.List;

/**
 * Měření na pozadí: čte mikrofon, počítá hladinu a obnovuje aplikaci, widget a oznámení.
 * Běží jako služba v popředí typu „mikrofon“, takže měří i se zhasnutým displejem.
 */
public final class MeterService extends Service {
    interface Listener {
        void onMeter();
    }

    static final String CHANNEL = "mereni";
    private static final int NOTIFICATION = 1;

    /** Probíhající nebo poslední měření v tomto běhu aplikace (null = zatím žádné). */
    static volatile LevelMeter current;
    static volatile boolean running;
    /** Chyba při spuštění (mikrofon nejde otevřít…), aplikace ji ukáže. */
    static volatile String error;
    static long startedAt;
    private static final List<Listener> listeners = new ArrayList<>();

    private final Handler main = new Handler(Looper.getMainLooper());
    private Thread thread;
    private volatile boolean stop;
    private PowerManager.WakeLock wake;
    private Notification.Builder note;
    private long lastWidget, lastNote;

    /** Spustí měření. Volat z viditelné obrazovky (jinak Android mikrofon nepovolí). */
    static void start(Context c) {
        Intent i = new Intent(c, MeterService.class);
        if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i);
        else c.startService(i);
    }

    static void stop(Context c) {
        c.stopService(new Intent(c, MeterService.class));
    }

    static void listen(Listener l) {
        if (!listeners.contains(l)) listeners.add(l);
    }

    static void unlisten(Listener l) {
        listeners.remove(l);
    }

    private static void fire() {
        for (Listener l : new ArrayList<>(listeners)) l.onMeter();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (thread != null) return START_NOT_STICKY; // už měří
        Prefs prefs = new Prefs(this);
        note = buildNotification();
        try {
            if (Build.VERSION.SDK_INT >= 30) {
                startForeground(NOTIFICATION, note.build(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE);
            } else {
                startForeground(NOTIFICATION, note.build());
            }
        } catch (RuntimeException e) { // Android 14+: bez viditelné obrazovky nebo oprávnění nepustí
            fail("Měření nejde spustit na pozadí. Otevřete aplikaci a stiskněte MĚŘIT.");
            return START_NOT_STICKY;
        }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            fail("Aplikace nemá oprávnění k mikrofonu.");
            return START_NOT_STICKY;
        }
        AudioRecord rec = open();
        if (rec == null) {
            fail("Mikrofon nejde otevřít. Nepoužívá ho jiná aplikace (hovor, nahrávání)?");
            return START_NOT_STICKY;
        }
        LevelMeter m = new LevelMeter(rec.getSampleRate(), prefs.weighting(), prefs.slow(), prefs.offset());
        current = m;
        running = true;
        error = null;
        startedAt = System.currentTimeMillis();
        PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
        if (pm != null) {
            wake = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "hlukomer:mereni");
            wake.acquire(25L * 3600 * 1000);
        }
        // „Bez omezení“ = nejvýš 24 h: déle nevydrží zámek probuzení ani sekundový průběh.
        final long limitMs = prefs.limit() > 0 ? prefs.limit() * 1000L : LevelMeter.MAX_SECONDS * 1000L;
        thread = new Thread(() -> loop(rec, m, limitMs), "hlukomer");
        thread.start();
        fire();
        MeterWidget.updateAll(this);
        return START_NOT_STICKY;
    }

    private void fail(String message) {
        error = message;
        running = false;
        main.post(() -> {
            fire();
            MeterWidget.updateAll(this);
        });
        stopForeground(true);
        stopSelf();
    }

    /**
     * Mikrofon pro rozpoznávání řeči: Android u něj vyžaduje vypnuté automatické zesílení
     * a potlačení šumu a doporučuje jednotnou citlivost (viz LevelMeter.DEFAULT_OFFSET).
     */
    @SuppressWarnings("MissingPermission") // kontroluje se před voláním
    private static AudioRecord open() {
        for (int rate : new int[]{48000, 44100}) {
            int min = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
            if (min <= 0) continue;
            try {
                AudioRecord r = new AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, rate,
                        AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, Math.max(min * 2, rate / 2));
                if (r.getState() == AudioRecord.STATE_INITIALIZED) return r;
                r.release();
            } catch (RuntimeException ignored) {
                // zkusit další vzorkovací kmitočet
            }
        }
        return null;
    }

    private void loop(AudioRecord rec, LevelMeter m, long limitMs) {
        short[] buf = new short[m.fs / 10];
        try {
            rec.startRecording();
            while (!stop) {
                int n = rec.read(buf, 0, buf.length);
                if (n < 0) {
                    error = "Mikrofon přestal odpovídat.";
                    break;
                }
                if (n == 0) continue;
                m.feed(buf, n);
                main.post(this::tick);
                if (m.elapsedMs() >= limitMs) break;
            }
        } catch (RuntimeException e) {
            error = "Mikrofon přestal odpovídat.";
        } finally {
            try {
                rec.stop();
            } catch (RuntimeException ignored) {
                // už zastavený
            }
            rec.release();
        }
        if (!stop) main.post(this::stopSelf); // konec doby měření nebo chyba
    }

    /** Hlavní vlákno, asi 10× za sekundu. */
    private void tick() {
        if (stop) return;
        fire();
        long now = System.currentTimeMillis();
        PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
        boolean screen = pm == null || pm.isInteractive();
        if (screen && now - lastWidget >= 1000) { // se zhasnutým displejem widget nikdo nevidí
            lastWidget = now;
            MeterWidget.updateAll(this);
        }
        if (screen && now - lastNote >= 2000) {
            lastNote = now;
            LevelMeter m = current;
            if (m != null && note != null) {
                note.setContentText(text(m));
                NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
                if (nm != null) nm.notify(NOTIFICATION, note.build());
            }
        }
    }

    static String text(LevelMeter m) {
        String u = Weighting.unit(m.weighting);
        return Levels.fmt(m.level()) + " " + u + " · LAeq " + Levels.fmt(m.leq()) + " · "
                + Levels.duration(m.elapsedMs());
    }

    private Notification.Builder buildNotification() {
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        Notification.Builder b;
        if (Build.VERSION.SDK_INT >= 26) {
            if (nm != null && nm.getNotificationChannel(CHANNEL) == null) {
                NotificationChannel ch = new NotificationChannel(CHANNEL, "Měření hluku", NotificationManager.IMPORTANCE_LOW);
                ch.setDescription("Zobrazuje se, dokud měření běží.");
                ch.setShowBadge(false);
                nm.createNotificationChannel(ch);
            }
            b = new Notification.Builder(this, CHANNEL);
        } else {
            b = new Notification.Builder(this);
        }
        int f = PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT;
        PendingIntent open = PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class), f);
        PendingIntent stopIt = PendingIntent.getBroadcast(this, 1,
                new Intent(this, MeterWidget.class).setAction(MeterWidget.ACTION_STOP), f);
        b.setSmallIcon(R.drawable.ic_stat)
                .setContentTitle("Měřím hluk")
                .setContentText("Spouštím mikrofon…")
                .setContentIntent(open)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setShowWhen(false)
                .setColor(0xFFFF6D00)
                .addAction(new Notification.Action.Builder(null, "Zastavit", stopIt).build());
        if (Build.VERSION.SDK_INT >= 31) b.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE);
        return b;
    }

    @Override
    public void onDestroy() {
        stop = true;
        Thread t = thread;
        if (t != null) {
            try {
                t.join(1000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        LevelMeter m = current;
        if (thread != null && m != null && m.seconds() > 0) new Prefs(this).saveResult(m, System.currentTimeMillis());
        thread = null;
        running = false;
        if (wake != null && wake.isHeld()) wake.release();
        main.removeCallbacksAndMessages(null);
        fire();
        MeterWidget.updateAll(this);
        super.onDestroy();
    }
}
