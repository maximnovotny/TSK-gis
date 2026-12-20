package cz.diktafon;

import android.Manifest;
import android.annotation.SuppressLint;
import android.annotation.TargetApi;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.graphics.drawable.Icon;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.SystemClock;

import org.json.JSONObject;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.util.ArrayDeque;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Služba v popředí: nahrávání do WAV (16 kHz mono), fronta přepisů a převod importovaných souborů.
 * Stav drží ve statických polích, aby ho widget a aplikace mohly číst bez vazby na službu.
 */
public class DictaService extends Service {

    static final String A_TOGGLE = "cz.diktafon.TOGGLE";
    static final String A_START = "cz.diktafon.START";
    static final String A_STOP = "cz.diktafon.STOP";
    static final String A_PAUSE = "cz.diktafon.PAUSE";
    static final String A_RESUME = "cz.diktafon.RESUME";
    static final String A_TRANSCRIBE = "cz.diktafon.TRANSCRIBE";
    static final String A_CANCEL = "cz.diktafon.CANCEL";
    static final String A_IMPORT = "cz.diktafon.IMPORT";
    static final String EX_MODE = "mode", EX_ID = "id", EX_PATH = "path", EX_NAME = "name";

    static final String CH_REC = "rec", CH_CALL = "call", CH_INFO = "info";
    static final int NOTIF_REC = 1, NOTIF_CALL = 2, NOTIF_INFO = 3;

    // ---- stav pro widget a aplikaci
    static volatile DictaService instance;
    static volatile boolean recording, paused, micMuted;
    static volatile String mode = "dict", recId, busyId;
    static volatile float level, progress;
    static volatile long elapsedBase, pausedAt, mutedAt;
    static final AtomicInteger imports = new AtomicInteger();

    private final Handler main = new Handler(Looper.getMainLooper());
    private final ArrayDeque<String> queue = new ArrayDeque<>();
    private Thread recThread;
    private volatile boolean stopFlag;
    private Transcriber transcriber;
    private long lastRefresh;

    static long elapsedMs() {
        if (!recording) return 0;
        // Čas stojí při pauze i když mikrofon drží hovor (ticho se neukládá).
        long t = SystemClock.elapsedRealtime();
        if (paused) t = Math.min(t, pausedAt);
        if (micMuted) t = Math.min(t, mutedAt);
        return t - elapsedBase;
    }

    /** Běží hovor (klasický i přes internet)? */
    static boolean inCall(Context c) {
        if (CallService.inCall) return true;
        AudioManager am = (AudioManager) c.getSystemService(AUDIO_SERVICE);
        int m = am != null ? am.getMode() : AudioManager.MODE_NORMAL;
        return m == AudioManager.MODE_IN_CALL || m == AudioManager.MODE_IN_COMMUNICATION;
    }

    static Intent intent(Context c, String action) {
        return new Intent(c, DictaService.class).setAction(action);
    }

    /**
     * Pošle příkaz službě; když už běží, rovnou v procesu (z pozadí nejde služba spouštět).
     * @return false, když se příkaz nepodařilo doručit (Android nedovolil spustit službu z pozadí)
     */
    static boolean command(Context c, Intent i) {
        DictaService s = instance;
        String a = i.getAction();
        boolean light = A_STOP.equals(a) || A_PAUSE.equals(a) || A_RESUME.equals(a) || A_CANCEL.equals(a)
                || (A_TRANSCRIBE.equals(a) && s != null && s.busyOrRecording());
        if (s != null && light) {
            s.main.post(() -> s.handle(i));
            return true;
        }
        try {
            c.startForegroundService(i);
            return true;
        } catch (RuntimeException e) {
            if (s != null) {
                s.main.post(() -> s.handle(i));
                return true;
            }
            return false;
        }
    }

    /** Služba už je v popředí kvůli nahrávání nebo přepisu (další přepis jde přidat přímo do fronty). */
    private boolean busyOrRecording() {
        return recording || busyId != null;
    }

    static PendingIntent servicePi(Context c, int req, Intent i) {
        return PendingIntent.getForegroundService(c, req, i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    static PendingIntent openAppPi(Context c) {
        Intent i = new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        return PendingIntent.getActivity(c, 0, i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    // ------------------------------------------------------------------ životní cyklus

    @Override
    public void onCreate() {
        super.onCreate();
        instance = this;
        channels(this);
        // dočasné WAV soubory z přepisu nahrávek hovorů, které po pádu zůstaly
        File[] old = getCacheDir().listFiles((d, n) -> n.startsWith("prepis-"));
        if (old != null) for (File f : old) //noinspection ResultOfMethodCallIgnored
            f.delete();
    }

    static void channels(Context c) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        NotificationChannel rec = new NotificationChannel(CH_REC, c.getString(R.string.ch_rec), NotificationManager.IMPORTANCE_LOW);
        rec.setShowBadge(false);
        NotificationChannel call = new NotificationChannel(CH_CALL, c.getString(R.string.ch_call), NotificationManager.IMPORTANCE_HIGH);
        call.setSound(null, null);
        NotificationChannel info = new NotificationChannel(CH_INFO, c.getString(R.string.ch_info), NotificationManager.IMPORTANCE_DEFAULT);
        nm.createNotificationChannel(rec);
        nm.createNotificationChannel(call);
        nm.createNotificationChannel(info);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String a = intent != null ? intent.getAction() : null;
        boolean wantsMic = recording || A_START.equals(a) || (A_TOGGLE.equals(a) && !recording);
        // startForegroundService vyžaduje startForeground do pár sekund, ať se stane cokoli.
        if (!goForeground(wantsMic) && wantsMic) {
            info(getString(R.string.need_mic));
            maybeStop();
            return START_NOT_STICKY;
        }
        if (intent != null) handle(intent);
        return START_NOT_STICKY;
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onTimeout(int startId, int fgsType) {
        // Android 15+: vypršel denní limit pro zpracování na pozadí.
        clearQueue();
        cancelCurrent();
        busyId = null;
        if (!recording) {
            stopForeground(STOP_FOREGROUND_REMOVE);
            stopSelf();
        }
    }

    @Override
    public void onDestroy() {
        stopFlag = true;
        if (transcriber != null) transcriber.cancel();
        instance = null;
        DictaWidget.updateAll(this);
        super.onDestroy();
    }

    @TargetApi(30)
    private static int procType() {
        return Build.VERSION.SDK_INT >= 35 ? ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROCESSING : ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC;
    }

    /** @return false, když nešlo zapnout mikrofon (chybí oprávnění). */
    // Typy služby jsou v hlavním manifestu; lint u verze „full“ čte jen její manifest a hlásí chybu omylem.
    @SuppressLint("ForegroundServiceType")
    private boolean goForeground(boolean mic) {
        Notification n = buildNotification();
        if (Build.VERSION.SDK_INT < 30) {
            // Typy služby v popředí jsou pro mikrofon povinné až od Androidu 11.
            startForeground(NOTIF_REC, n);
            return !mic || hasMic();
        }
        boolean work = busyId != null || !queue.isEmpty() || imports.get() > 0;
        // Typ „mikrofon“ drží služba i při přepisu: služba rozpoznávání řeči ověřuje,
        // že aplikace smí používat mikrofon, i když dostává zvuk ze souboru.
        boolean withMic = mic || (work && hasMic());
        int types = (withMic ? ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE : 0);
        if (!mic || work) types |= procType();
        try {
            if (mic && !hasMic()) throw new SecurityException("RECORD_AUDIO");
            startForeground(NOTIF_REC, n, types);
            return true;
        } catch (RuntimeException e) {
            startForeground(NOTIF_REC, n, procType());
            return !mic;
        }
    }

    private boolean hasMic() {
        return checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED;
    }

    void handle(Intent i) {
        String a = i.getAction();
        if (a == null) a = "";
        switch (a) {
            case A_TOGGLE:
                if (recording) stopRec();
                else startRec(inCall(this) ? "call" : "dict");
                break;
            case A_START:
                if (!recording) {
                    String m = i.getStringExtra(EX_MODE);
                    startRec(m != null ? m : inCall(this) ? "call" : "dict");
                }
                break;
            case A_STOP:
                stopRec();
                break;
            case A_PAUSE:
                if (recording && !paused) {
                    pausedAt = SystemClock.elapsedRealtime();
                    paused = true;
                }
                break;
            case A_RESUME:
                if (recording && paused) {
                    if (micMuted) mutedAt += SystemClock.elapsedRealtime() - pausedAt;
                    elapsedBase += SystemClock.elapsedRealtime() - pausedAt;
                    paused = false;
                }
                break;
            case A_TRANSCRIBE:
                String id = i.getStringExtra(EX_ID);
                if (id != null) enqueue(id);
                break;
            case A_CANCEL:
                clearQueue();
                cancelCurrent();
                break;
            case A_IMPORT:
                startImport(i.getStringExtra(EX_PATH), i.getStringExtra(EX_NAME));
                break;
            default:
                break;
        }
        refresh(true);
        maybeStop();
    }

    private void maybeStop() {
        if (recording || recThread != null || busyId != null || !queue.isEmpty() || imports.get() > 0) return;
        stopForeground(STOP_FOREGROUND_REMOVE);
        stopSelf();
    }

    // ------------------------------------------------------------------ nahrávání

    private void startRec(String m) {
        if (!hasMic()) {
            info(getString(R.string.need_mic));
            return;
        }
        if (recThread != null) return; // předchozí nahrávka se ještě dopisuje
        if (getFilesDir().getUsableSpace() < 80L * 1024 * 1024) {
            info(getString(R.string.no_space));
            return;
        }
        JSONObject it = Store.add(this, m, null, ".wav");
        final String id = it.optString("id");
        Store.update(this, id, x -> Store.put(x, "status", "recording"));
        mode = m;
        recId = id;
        paused = false;
        micMuted = false;
        level = 0;
        elapsedBase = SystemClock.elapsedRealtime();
        recording = true;
        stopFlag = false;
        goForeground(true);
        final File f = Store.audio(this, it);
        final int src = sourceFor(m);
        final boolean call = "call".equals(m);
        if (call) {
            getSystemService(NotificationManager.class).cancel(NOTIF_CALL);
            // Viditelný překryv služby přístupnosti musí být na obrazovce dřív, než se otevře mikrofon.
            CallService.overlay(true);
        }
        recThread = new Thread(() -> {
            if (call && CallService.instance != null) SystemClock.sleep(400);
            recordLoop(f, src, id);
        }, "nahravani");
        recThread.start();
    }

    private int sourceFor(String m) {
        if (!"call".equals(m)) return MediaRecorder.AudioSource.MIC;
        switch (Store.callSource(this)) {
            case "mic":
                return MediaRecorder.AudioSource.MIC;
            case "comm":
                return MediaRecorder.AudioSource.VOICE_COMMUNICATION;
            case "call":
                return MediaRecorder.AudioSource.VOICE_CALL;
            default:
                return MediaRecorder.AudioSource.VOICE_RECOGNITION;
        }
    }

    @SuppressLint("MissingPermission") // oprávnění se kontroluje ve startRec
    private static AudioRecord open(int src, int size) {
        try {
            AudioRecord r = new AudioRecord(src, Pcm.RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, size);
            if (r.getState() == AudioRecord.STATE_INITIALIZED) return r;
            r.release();
        } catch (RuntimeException ignored) {
        }
        return null;
    }

    private void recordLoop(File f, int src, String id) {
        AudioRecord ar = null;
        RandomAccessFile out = null;
        long total = 0;
        String err = null;
        try {
            int min = AudioRecord.getMinBufferSize(Pcm.RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
            int size = Math.max(min, Pcm.RATE * 2);
            ar = openStarted(src, size);
            if (ar == null) throw new IOException(getString(R.string.mic_failed));
            out = new RandomAccessFile(f, "rw");
            out.setLength(0);
            out.write(Pcm.header(0));
            byte[] buf = new byte[3200]; // 100 ms
            long zeros = 0, lastSave = SystemClock.elapsedRealtime();
            while (!stopFlag) {
                if (ar == null) {
                    // Mikrofon si vzal hovor: čeká se, až ho systém vrátí, a nahrává se dál.
                    SystemClock.sleep(1000);
                    if (stopFlag) break;
                    ar = openStarted(src, size);
                    continue;
                }
                int n = ar.read(buf, 0, buf.length);
                if (n < 0) {
                    releaseQuietly(ar);
                    ar = null;
                    setMuted(true);
                    continue;
                }
                if (n == 0) continue;
                int pk = Pcm.peak(buf, n);
                level = pk / 32768f;
                if (paused) continue;
                // Samé nuly = systém mikrofon ztlumil (typicky během hovoru). Po 3 s se ticho přestane
                // ukládat, takže nahrávka po hovoru plynule pokračuje bez dlouhé díry.
                if (pk == 0) {
                    zeros += n;
                    if (zeros >= 3L * Pcm.RATE * 2) {
                        setMuted(true);
                        continue;
                    }
                } else {
                    zeros = 0;
                    setMuted(false);
                }
                out.write(buf, 0, n);
                total += n;
                long now = SystemClock.elapsedRealtime();
                if (now - lastSave > 5000) {
                    lastSave = now;
                    Pcm.writeHeader(out, total); // soubor je použitelný i po pádu
                    if (getFilesDir().getUsableSpace() < 30L * 1024 * 1024) {
                        err = getString(R.string.no_space);
                        break;
                    }
                }
            }
        } catch (IOException | RuntimeException e) {
            err = e.getMessage();
        } finally {
            if (ar != null) releaseQuietly(ar);
            if (out != null) {
                try {
                    Pcm.writeHeader(out, total);
                    out.close();
                } catch (IOException ignored) {
                }
            }
        }
        final long bytes = total;
        final String error = err;
        main.post(() -> finished(id, bytes, error));
    }

    /** Otevře a spustí mikrofon; zkusí i obyčejný zdroj MIC. Null, když to nejde (např. během hovoru). */
    private static AudioRecord openStarted(int src, int size) {
        AudioRecord ar = open(src, size);
        if (ar == null && src != MediaRecorder.AudioSource.MIC) ar = open(MediaRecorder.AudioSource.MIC, size);
        if (ar == null) return null;
        try {
            ar.startRecording();
            if (ar.getRecordingState() == AudioRecord.RECORDSTATE_RECORDING) return ar;
        } catch (RuntimeException ignored) {
        }
        releaseQuietly(ar);
        return null;
    }

    private static void releaseQuietly(AudioRecord ar) {
        try {
            ar.stop();
        } catch (RuntimeException ignored) {
        }
        ar.release();
    }

    private void setMuted(boolean m) {
        if (micMuted == m) return;
        long now = SystemClock.elapsedRealtime();
        if (m) {
            mutedAt = now;
            level = 0;
        } else {
            elapsedBase += now - mutedAt;
        }
        micMuted = m;
        main.post(() -> refresh(true));
    }

    private void stopRec() {
        if (!recording) return;
        stopFlag = true;
        recording = false;
        paused = false;
        level = 0;
        CallService.overlay(false);
    }

    private void finished(String id, long bytes, String err) {
        recThread = null;
        recording = false;
        CallService.overlay(false);
        long ms = bytes / Pcm.BYTES_PER_MS;
        if (bytes == 0 && err == null) {
            Store.remove(this, id); // nic se nenahrálo
        } else {
            Store.update(this, id, it -> {
                Store.put(it, "durMs", ms);
                Store.put(it, "status", err != null && bytes == 0 ? "error" : "none");
                if (err != null) Store.put(it, "err", err);
                if (micMuted) Store.put(it, "muted", true);
            });
            if (ms >= 700 && Store.flag(this, "autoTranscribe")) enqueue(id);
        }
        if (err != null) info(err);
        recId = null;
        micMuted = false;
        goForeground(false);
        refresh(true);
        maybeStop();
    }

    // ------------------------------------------------------------------ přepis

    private void enqueue(String id) {
        CallImport.cancelNotif(this, id);
        if (queue.contains(id) || id.equals(busyId)) return;
        if (!Store.update(this, id, it -> {
            Store.put(it, "status", "queued");
            it.remove("err");
        })) return;
        queue.add(id);
        next();
    }

    /** Vyprázdní frontu; čekající nahrávky vrátí do stavu „bez přepisu“. */
    private void clearQueue() {
        for (String id : queue) Store.update(this, id, x -> Store.put(x, "status", "none"));
        queue.clear();
    }

    private void next() {
        if (busyId != null) return;
        String id = queue.poll();
        if (id == null) {
            refresh(true);
            maybeStop();
            return;
        }
        JSONObject it = Store.get(this, id);
        if (it == null) {
            next();
            return;
        }
        busyId = id;
        progress = 0;
        goForeground(recording);
        Store.update(this, id, x -> Store.put(x, "status", "running"));
        refresh(true);
        if (!Store.hasFile(it)) {
            // Nahrávka hovoru z aplikace Telefon: převede se do dočasného WAV jen na dobu přepisu.
            final File tmp = new File(getCacheDir(), "prepis-" + id + ".wav");
            final android.net.Uri src = android.net.Uri.parse(it.optString("src"));
            new Thread(() -> {
                String err = null;
                try {
                    AudioDecoder.decode(this, src, tmp);
                } catch (IOException | RuntimeException e) {
                    err = getString(R.string.call_src_missing);
                }
                final String error = err;
                main.post(() -> {
                    if (error != null || !id.equals(busyId)) {
                        //noinspection ResultOfMethodCallIgnored
                        tmp.delete();
                        if (id.equals(busyId)) {
                            Store.update(this, id, x -> {
                                Store.put(x, "status", "error");
                                Store.put(x, "err", error);
                            });
                            done();
                        }
                        return;
                    }
                    startTranscriber(id, tmp, true);
                });
            }, "prepis-prevod").start();
            return;
        }
        startTranscriber(id, Store.audio(this, it), false);
    }

    private void startTranscriber(String id, File wav, boolean temp) {
        transcriber = new Transcriber(this, wav, Store.lang(this), Store.flag(this, "offline"), new Transcriber.Callback() {
            @Override
            public void onProgress(float p) {
                progress = p;
                refresh(false);
            }

            @Override
            public void onDone(String text, String engine, String warn) {
                Store.update(DictaService.this, id, x -> {
                    Store.put(x, "text", text);
                    Store.put(x, "status", "done");
                    Store.put(x, "engine", engine);
                    if (warn != null) Store.put(x, "err", warn);
                    else x.remove("err");
                });
                cleanup();
                if (isAuto(id)) CallImport.notifyDone(DictaService.this, id);
                done();
            }

            @Override
            public void onError(String msg, String engine, int code) {
                Store.update(DictaService.this, id, x -> {
                    Store.put(x, "status", "error");
                    Store.put(x, "err", msg);
                    Store.put(x, "engine", engine);
                });
                cleanup();
                // Na pozadí služba rozpoznávání odmítla přístup: ťuknutí na oznámení přepis spustí znovu.
                if (code == android.speech.SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS && isAuto(id)) {
                    CallImport.notifyPending(DictaService.this, id);
                }
                done();
            }

            private void cleanup() {
                //noinspection ResultOfMethodCallIgnored
                if (temp) wav.delete();
            }
        });
        refresh(true);
        transcriber.start();
    }

    /** Zruší právě běžící přepis, i když se nahrávka teprve převádí. */
    private void cancelCurrent() {
        if (transcriber != null) {
            transcriber.cancel();
        } else if (busyId != null) {
            final String b = busyId;
            Store.update(this, b, x -> {
                Store.put(x, "status", "error");
                Store.put(x, "err", "Přepis zrušen.");
            });
            done();
        }
    }

    private boolean isAuto(String id) {
        JSONObject it = Store.get(this, id);
        return it != null && it.optBoolean("auto");
    }

    private void done() {
        transcriber = null;
        busyId = null;
        progress = 0;
        if (instance != this) return; // služba už skončila
        next();
    }

    // ------------------------------------------------------------------ import

    private void startImport(String path, String name) {
        if (path == null) return;
        JSONObject it = Store.add(this, "import", name, ".wav");
        final String id = it.optString("id");
        Store.update(this, id, x -> Store.put(x, "status", "converting"));
        final File src = new File(path), dst = Store.audio(this, it);
        imports.incrementAndGet();
        goForeground(recording);
        new Thread(() -> {
            String err = null;
            long ms = 0;
            try {
                ms = AudioDecoder.decode(src, dst);
            } catch (IOException | RuntimeException e) {
                err = getString(R.string.import_failed) + (e.getMessage() != null ? ": " + e.getMessage() : "");
            } finally {
                //noinspection ResultOfMethodCallIgnored
                src.delete();
            }
            final long dur = ms;
            final String error = err;
            main.post(() -> {
                imports.decrementAndGet();
                Store.update(this, id, x -> {
                    Store.put(x, "durMs", dur);
                    Store.put(x, "status", error != null ? "error" : "none");
                    if (error != null) Store.put(x, "err", error);
                });
                if (error == null && dur >= 300) enqueue(id);
                refresh(true);
                maybeStop();
            });
        }, "import").start();
    }

    // ------------------------------------------------------------------ oznámení a widget

    private void refresh(boolean force) {
        long now = SystemClock.elapsedRealtime();
        if (!force && now - lastRefresh < 1000) return;
        lastRefresh = now;
        if (recording || recThread != null || busyId != null || imports.get() > 0) {
            getSystemService(NotificationManager.class).notify(NOTIF_REC, buildNotification());
        }
        DictaWidget.updateAll(this);
        if (force) RecTile.refresh(this);
    }

    private Notification buildNotification() {
        Notification.Builder b = new Notification.Builder(this, CH_REC)
                .setSmallIcon(R.drawable.ic_stat_mic)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setCategory(Notification.CATEGORY_SERVICE)
                .setContentIntent(openAppPi(this));
        if (recording) {
            boolean call = "call".equals(mode);
            b.setContentTitle(getString(paused ? R.string.st_paused : micMuted ? R.string.st_muted : call ? R.string.st_rec_call : R.string.st_rec));
            if (micMuted) b.setContentText(getString(R.string.muted_hint));
            else if (call) b.setContentText(getString(R.string.speaker_hint));
            if (paused || micMuted) {
                b.setShowWhen(false);
            }
            if (paused) {
                b.addAction(action(R.drawable.ic_mic, R.string.resume, A_RESUME, 11));
            } else {
                if (!micMuted) b.setUsesChronometer(true).setShowWhen(true).setWhen(System.currentTimeMillis() - elapsedMs());
                b.addAction(action(R.drawable.ic_pause, R.string.pause, A_PAUSE, 12));
            }
            b.addAction(action(R.drawable.ic_stop, R.string.stop, A_STOP, 13));
        } else if (busyId != null || imports.get() > 0) {
            b.setContentTitle(getString(busyId != null ? R.string.st_transcribing : R.string.st_converting));
            int p = Math.round(progress * 100);
            b.setProgress(100, p, busyId == null || p <= 0);
            if (busyId != null) b.addAction(action(R.drawable.ic_stop, R.string.cancel, A_CANCEL, 14));
        } else {
            b.setContentTitle(getString(R.string.app_name));
        }
        return b.build();
    }

    private Notification.Action action(int icon, int label, String a, int req) {
        return new Notification.Action.Builder(Icon.createWithResource(this, icon), getString(label), servicePi(this, req, intent(this, a))).build();
    }

    /** Krátká informace pro uživatele (chybí oprávnění, došlo místo…). */
    private void info(String text) {
        Notification n = new Notification.Builder(this, CH_INFO)
                .setSmallIcon(R.drawable.ic_stat_mic)
                .setContentTitle(getString(R.string.app_name))
                .setContentText(text)
                .setStyle(new Notification.BigTextStyle().bigText(text))
                .setAutoCancel(true)
                .setContentIntent(openAppPi(this))
                .build();
        getSystemService(NotificationManager.class).notify(NOTIF_INFO, n);
    }

    /** Nabídka nahrát právě probíhající hovor (volá CallService). */
    static void callPrompt(Context c, boolean show) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (!show) {
            nm.cancel(NOTIF_CALL);
            return;
        }
        channels(c);
        Intent start = intent(c, A_START).putExtra(EX_MODE, "call");
        PendingIntent pi = servicePi(c, 20, start);
        Notification n = new Notification.Builder(c, CH_CALL)
                .setSmallIcon(R.drawable.ic_stat_mic)
                .setContentTitle(c.getString(R.string.call_prompt_title))
                .setContentText(c.getString(R.string.call_prompt_text))
                .setCategory(Notification.CATEGORY_STATUS)
                .setContentIntent(pi)
                .setAutoCancel(true)
                .addAction(new Notification.Action.Builder(Icon.createWithResource(c, R.drawable.ic_mic), c.getString(R.string.call_prompt_action), pi).build())
                .build();
        nm.notify(NOTIF_CALL, n);
    }
}
