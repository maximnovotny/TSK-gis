package cz.privatni.prohlizec;

import android.app.DownloadManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.media.MediaMuxer;
import android.media.MediaScannerConnection;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.provider.MediaStore;
import android.webkit.CookieManager;
import android.widget.Toast;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Stahuje HLS videa na pozadí (i po zavření prohlížeče) a ukládá je do složky Stažené.
 * Průběh ukazuje v oznámení s tlačítkem Zrušit.
 */
public class VideoDownloadService extends Service {

    static final String ACTION_START = "cz.privatni.prohlizec.VIDEO_START";
    static final String ACTION_CANCEL = "cz.privatni.prohlizec.VIDEO_CANCEL";
    static final String EXTRA_VIDEO = "video";
    static final String EXTRA_AUDIO = "audio";
    static final String EXTRA_TITLE = "title";
    static final String EXTRA_REFERER = "referer";
    static final String EXTRA_USER_AGENT = "ua";
    static final String EXTRA_COOKIE = "cookie";

    private static final String CHANNEL = "video";
    private static final int ID_PROGRESS = 1;
    private static int nextResultId = 100;

    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final AtomicBoolean cancel = new AtomicBoolean();
    private final AtomicInteger queued = new AtomicInteger();
    private final Handler main = new Handler(Looper.getMainLooper());
    private NotificationManager nm;
    private long lastNotify;

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        nm = getSystemService(NotificationManager.class);
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel ch = new NotificationChannel(CHANNEL, "Stahování videí",
                    NotificationManager.IMPORTANCE_LOW);
            nm.createNotificationChannel(ch);
        }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_CANCEL.equals(intent.getAction())) {
            cancel.set(true);
            if (queued.get() == 0) stopSelf(startId);
            return START_NOT_STICKY;
        }
        Notification n = progressNotification("Připravuji stahování…", 0, 0);
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(ID_PROGRESS, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);
        } else {
            startForeground(ID_PROGRESS, n);
        }
        if (intent == null || intent.getStringExtra(EXTRA_VIDEO) == null) {
            finishIfIdle();
            return START_NOT_STICKY;
        }
        final Job job = new Job(intent);
        queued.incrementAndGet();
        worker.execute(() -> {
            try {
                run(job);
            } finally {
                queued.decrementAndGet();
                main.post(this::finishIfIdle);
            }
        });
        return START_NOT_STICKY;
    }

    /** Android 15+: služba pro přenos dat smí běžet jen omezenou dobu denně. */
    @Override
    public void onTimeout(int startId, int fgsType) {
        cancel.set(true);
        stopSelf();
    }

    @Override
    public void onDestroy() {
        cancel.set(true);
        worker.shutdownNow();
        super.onDestroy();
    }

    private void finishIfIdle() {
        if (queued.get() > 0) return;
        stopForeground(STOP_FOREGROUND_REMOVE);
        stopSelf();
    }

    // ------------------------------------------------------------------ stahování

    private static final class Job {
        final String video;
        final String audio;
        final String title;
        final String referer;
        final String userAgent;
        final String cookie;

        Job(Intent i) {
            video = i.getStringExtra(EXTRA_VIDEO);
            audio = i.getStringExtra(EXTRA_AUDIO);
            String t = i.getStringExtra(EXTRA_TITLE);
            title = t == null || t.isEmpty() ? "video" : t;
            referer = i.getStringExtra(EXTRA_REFERER);
            userAgent = i.getStringExtra(EXTRA_USER_AGENT);
            cookie = i.getStringExtra(EXTRA_COOKIE);
        }
    }

    private void run(Job job) {
        cancel.set(false);
        HttpUtil.Ctx ctx = new HttpUtil.Ctx(job.userAgent, job.referer, url -> cookieFor(url, job.cookie));
        File tmp = new File(getCacheDir(), "video-" + System.nanoTime());
        try {
            if (!tmp.mkdirs()) throw new IOException("nelze vytvořit dočasnou složku");
            progress(job.title, "Načítám seznam částí…", 0, 0, 0);
            HlsPlaylist video = loadMedia(job.video, ctx);
            HlsPlaylist audio = job.audio != null ? loadMedia(job.audio, ctx) : null;

            final int total = video.segments.size() + (audio != null ? audio.segments.size() : 0);
            final int[] done = {0};
            final long[] bytes = {0};
            HlsDownloader.Progress pr = b -> {
                done[0]++;
                bytes[0] += b;
                progress(job.title, null, done[0], total, bytes[0]);
            };
            File videoFile = new File(tmp, "video");
            File audioFile = audio != null ? new File(tmp, "audio") : null;
            HlsDownloader.download(video, videoFile, ctx, cancel, pr);
            if (audio != null) HlsDownloader.download(audio, audioFile, ctx, cancel, pr);

            lastNotify = 0;
            progress(job.title, "Ukládám video…", 0, 0, 0);
            Saved saved = save(job.title, videoFile, audioFile);
            String text = saved.name + (saved.converted ? "" : " (uloženo bez převodu do MP4)");
            finished(true, "Video staženo", text, saved.uri, saved.mime);
        } catch (HlsDownloader.CancelledException e) {
            finished(false, "Stahování zrušeno", job.title, null, null);
        } catch (HlsDownloader.ProtectedException e) {
            finished(false, "Video je chráněné", "Šifrované video stáhnout nejde.", null, null);
        } catch (Exception e) {
            String msg = e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName();
            finished(false, "Video se nepodařilo stáhnout", msg, null, null);
        } finally {
            deleteRecursive(tmp);
        }
    }

    private static HlsPlaylist loadMedia(String url, HttpUtil.Ctx ctx) throws IOException {
        HttpUtil.Text t = HttpUtil.getText(url, ctx, 8 << 20);
        HlsPlaylist p = HlsPlaylist.parse(t.url, t.body);
        if (p.master) {
            // Dostali jsme hlavní playlist: vzít nejvyšší kvalitu.
            HlsPlaylist.Variant best = null;
            for (HlsPlaylist.Variant v : p.variants) {
                if (v.url != null && (best == null || v.bandwidth > best.bandwidth)) best = v;
            }
            if (best == null) throw new IOException("playlist neobsahuje žádné video");
            t = HttpUtil.getText(best.url, ctx, 8 << 20);
            p = HlsPlaylist.parse(t.url, t.body);
        }
        if (p.encrypted) throw new HlsDownloader.ProtectedException();
        if (p.live) throw new IOException("živé vysílání stáhnout nejde");
        return p;
    }

    private static String cookieFor(String url, String snapshot) {
        try {
            String c = CookieManager.getInstance().getCookie(url);
            if (c != null && !c.isEmpty()) return c;
        } catch (RuntimeException ignored) {
            // WebView není k dispozici
        }
        return snapshot; // po smazání dat v prohlížeči použít cookies z doby spuštění
    }

    // ------------------------------------------------------------------ ukládání

    private static final class Saved {
        String name;
        Uri uri;
        String mime;
        boolean converted;
    }

    private Saved save(String title, File videoFile, File audioFile) throws IOException {
        Output mp4 = Output.create(this, title + ".mp4", "video/mp4");
        try {
            Remuxer.toMp4(videoFile.getPath(), audioFile != null ? audioFile.getPath() : null,
                    mp4.newMuxer(this));
            mp4.publish(this);
            Saved s = new Saved();
            s.name = mp4.name;
            s.uri = mp4.uri;
            s.mime = "video/mp4";
            s.converted = true;
            return s;
        } catch (Exception e) {
            mp4.discard(this);
        }
        // Převod se nepovedl: uložit stažená data tak, jak jsou (přehraje je např. VLC).
        String vExt = HlsDownloader.detectExtension(videoFile);
        Output v = Output.create(this, title + "." + vExt, mimeFor(vExt));
        v.write(this, videoFile);
        if (audioFile != null) {
            String aExt = HlsDownloader.detectExtension(audioFile);
            Output a = Output.create(this, title + " (zvuk)." + aExt, mimeFor(aExt));
            a.write(this, audioFile);
        }
        Saved s = new Saved();
        s.name = v.name;
        s.uri = v.uri;
        s.mime = mimeFor(vExt);
        s.converted = false;
        return s;
    }

    private static String mimeFor(String ext) {
        switch (ext) {
            case "mp4":
                return "video/mp4";
            case "aac":
                return "audio/aac";
            default:
                return "video/mp2t";
        }
    }

    /** Cílový soubor ve složce Stažené (Android 10+ přes MediaStore, starší přímo). */
    private static final class Output {
        final Uri uri;
        final File file;
        final String name;
        final String mime;
        private ParcelFileDescriptor pfd;

        private Output(Uri uri, File file, String name, String mime) {
            this.uri = uri;
            this.file = file;
            this.name = name;
            this.mime = mime;
        }

        static Output create(Context ctx, String name, String mime) throws IOException {
            if (Build.VERSION.SDK_INT >= 29) {
                ContentValues v = new ContentValues();
                v.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
                v.put(MediaStore.MediaColumns.MIME_TYPE, mime);
                v.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS);
                v.put(MediaStore.MediaColumns.IS_PENDING, 1);
                Uri uri = ctx.getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v);
                if (uri == null) throw new IOException("nelze vytvořit soubor ve Stažených");
                return new Output(uri, null, name, mime);
            }
            File dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
            //noinspection ResultOfMethodCallIgnored
            dir.mkdirs();
            File f = unique(dir, name);
            return new Output(Uri.fromFile(f), f, f.getName(), mime);
        }

        MediaMuxer newMuxer(Context ctx) throws IOException {
            if (Build.VERSION.SDK_INT >= 29 && file == null) {
                pfd = ctx.getContentResolver().openFileDescriptor(uri, "rw");
                if (pfd == null) throw new IOException("nelze otevřít výstupní soubor");
                return new MediaMuxer(pfd.getFileDescriptor(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
            }
            return new MediaMuxer(file.getAbsolutePath(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
        }

        void write(Context ctx, File source) throws IOException {
            ContentResolver cr = ctx.getContentResolver();
            try (InputStream in = new FileInputStream(source);
                 OutputStream out = file == null ? cr.openOutputStream(uri, "w") : new FileOutputStream(file)) {
                if (out == null) throw new IOException("nelze zapsat do Stažených");
                byte[] buf = new byte[1 << 16];
                int r;
                while ((r = in.read(buf)) > 0) out.write(buf, 0, r);
            } catch (IOException e) {
                discard(ctx);
                throw e;
            }
            publish(ctx);
        }

        void publish(Context ctx) {
            closePfd();
            if (Build.VERSION.SDK_INT >= 29 && file == null) {
                ContentValues v = new ContentValues();
                v.put(MediaStore.MediaColumns.IS_PENDING, 0);
                ctx.getContentResolver().update(uri, v, null, null);
            } else if (file != null) {
                MediaScannerConnection.scanFile(ctx, new String[]{file.getAbsolutePath()},
                        new String[]{mime}, null);
            }
        }

        void discard(Context ctx) {
            closePfd();
            try {
                if (file == null) ctx.getContentResolver().delete(uri, null, null);
                else //noinspection ResultOfMethodCallIgnored
                    file.delete();
            } catch (RuntimeException ignored) {
                // nic k úklidu
            }
        }

        private void closePfd() {
            if (pfd != null) {
                try {
                    pfd.close();
                } catch (IOException ignored) {
                    // zavřeno
                }
                pfd = null;
            }
        }

        private static File unique(File dir, String name) {
            File f = new File(dir, name);
            int dot = name.lastIndexOf('.');
            String base = dot > 0 ? name.substring(0, dot) : name;
            String ext = dot > 0 ? name.substring(dot) : "";
            for (int i = 2; f.exists(); i++) f = new File(dir, base + " (" + i + ")" + ext);
            return f;
        }
    }

    // ------------------------------------------------------------------ oznámení

    private void progress(String title, String status, int done, int total, long bytes) {
        long now = System.currentTimeMillis();
        boolean last = total > 0 && done >= total;
        if (status == null && !last && now - lastNotify < 700) return;
        lastNotify = now;
        String text;
        if (status != null) {
            text = status;
        } else {
            text = (done * 100 / Math.max(1, total)) + " % · " + VideoFinder.formatSize(bytes);
        }
        Notification n = progressNotification(title + "\n" + text, done, total);
        nm.notify(ID_PROGRESS, n);
    }

    @SuppressWarnings("deprecation")
    private Notification.Builder builder() {
        return Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, CHANNEL)
                : new Notification.Builder(this);
    }

    private Notification progressNotification(String text, int done, int total) {
        String[] lines = text.split("\n", 2);
        Intent cancelIntent = new Intent(this, VideoDownloadService.class).setAction(ACTION_CANCEL);
        PendingIntent cancelPi = PendingIntent.getService(this, 1, cancelIntent,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        PendingIntent openApp = PendingIntent.getActivity(this, 2,
                new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
        return builder()
                .setSmallIcon(R.drawable.ic_download)
                .setContentTitle(lines.length > 1 ? "Stahuji: " + lines[0] : "Stahuji video")
                .setContentText(lines.length > 1 ? lines[1] : lines[0])
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setProgress(total, done, total == 0)
                .setContentIntent(openApp)
                .addAction(new Notification.Action.Builder(null, "Zrušit", cancelPi).build())
                .build();
    }

    private void finished(boolean ok, String title, String text, Uri uri, String mime) {
        Intent open;
        if (ok && uri != null && Build.VERSION.SDK_INT >= 29) {
            open = new Intent(Intent.ACTION_VIEW).setDataAndType(uri, mime)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
        } else {
            open = new Intent(DownloadManager.ACTION_VIEW_DOWNLOADS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        }
        PendingIntent pi = PendingIntent.getActivity(this, nextResultId, open,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Notification n = builder()
                .setSmallIcon(R.drawable.ic_download)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(new Notification.BigTextStyle().bigText(text))
                .setAutoCancel(true)
                .setContentIntent(pi)
                .build();
        nm.notify(nextResultId++, n);
        final String toast = title + (ok ? ": " + text : "");
        main.post(() -> Toast.makeText(getApplicationContext(), toast, Toast.LENGTH_LONG).show());
    }

    private static void deleteRecursive(File f) {
        File[] children = f.listFiles();
        if (children != null) for (File c : children) deleteRecursive(c);
        //noinspection ResultOfMethodCallIgnored
        f.delete();
    }
}
