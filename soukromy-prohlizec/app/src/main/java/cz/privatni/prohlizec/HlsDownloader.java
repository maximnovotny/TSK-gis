package cz.privatni.prohlizec;

import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InterruptedIOException;
import java.io.OutputStream;
import java.util.ArrayDeque;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicBoolean;

/** Stáhne všechny části HLS videa (několik najednou) a poskládá je za sebe do souboru. */
final class HlsDownloader {

    static final class ProtectedException extends IOException {
        ProtectedException() {
            super("video je chráněné šifrováním");
        }
    }

    static final class CancelledException extends IOException {
        CancelledException() {
            super("zrušeno");
        }
    }

    interface Progress {
        void onSegment(long bytes);
    }

    private static final int PARALLEL = 4;
    private static final int ATTEMPTS = 3;

    private HlsDownloader() {
    }

    static void download(HlsPlaylist media, File out, HttpUtil.Ctx ctx,
                         AtomicBoolean cancel, Progress progress) throws IOException {
        if (media.encrypted) throw new ProtectedException();
        if (media.segments.isEmpty()) throw new IOException("playlist neobsahuje žádné části");

        ExecutorService pool = Executors.newFixedThreadPool(PARALLEL);
        try (OutputStream os = new BufferedOutputStream(new FileOutputStream(out), 1 << 16)) {
            if (media.init != null) os.write(fetch(media.init, ctx, cancel));
            ArrayDeque<Future<byte[]>> queue = new ArrayDeque<>();
            int next = 0;
            int n = media.segments.size();
            while (next < n && queue.size() < PARALLEL) {
                queue.add(submit(pool, media.segments.get(next++), ctx, cancel));
            }
            while (!queue.isEmpty()) {
                if (cancel.get()) throw new CancelledException();
                byte[] data = await(queue.poll());
                int skip = id3Length(data);
                os.write(data, skip, data.length - skip);
                if (progress != null) progress.onSegment(data.length);
                if (next < n) queue.add(submit(pool, media.segments.get(next++), ctx, cancel));
            }
        } finally {
            pool.shutdownNow();
        }
    }

    private static Future<byte[]> submit(ExecutorService pool, HlsPlaylist.Segment s,
                                         HttpUtil.Ctx ctx, AtomicBoolean cancel) {
        return pool.submit(() -> fetch(s, ctx, cancel));
    }

    private static byte[] fetch(HlsPlaylist.Segment s, HttpUtil.Ctx ctx, AtomicBoolean cancel)
            throws IOException {
        IOException last = null;
        for (int attempt = 1; attempt <= ATTEMPTS; attempt++) {
            if (cancel.get()) throw new CancelledException();
            try {
                return HttpUtil.getBytes(s.url, ctx, s.offset, s.length);
            } catch (HttpUtil.HttpException e) {
                if (e.code == 404 || e.code == 410) throw e; // část neexistuje, opakování nepomůže
                last = e;
            } catch (IOException e) {
                last = e;
            }
            try {
                Thread.sleep(1000L * attempt);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new InterruptedIOException();
            }
        }
        throw last;
    }

    private static byte[] await(Future<byte[]> f) throws IOException {
        try {
            return f.get();
        } catch (ExecutionException e) {
            Throwable c = e.getCause();
            if (c instanceof IOException) throw (IOException) c;
            throw new IOException(c);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new InterruptedIOException();
        }
    }

    /** Samostatné zvukové části (AAC) začínají ID3 značkou, která by spojení rozbila. */
    static int id3Length(byte[] d) {
        if (d.length < 10 || d[0] != 'I' || d[1] != 'D' || d[2] != '3') return 0;
        int size = ((d[6] & 0x7f) << 21) | ((d[7] & 0x7f) << 14) | ((d[8] & 0x7f) << 7) | (d[9] & 0x7f);
        int total = 10 + size + ((d[5] & 0x10) != 0 ? 10 : 0);
        return Math.min(total, d.length);
    }

    /** Pozná formát staženého souboru podle prvních bajtů: ts, mp4 nebo aac. */
    static String detectExtension(File f) {
        byte[] b = new byte[12];
        int n = 0;
        try (InputStream in = new FileInputStream(f)) {
            int r;
            while (n < b.length && (r = in.read(b, n, b.length - n)) > 0) n += r;
        } catch (IOException e) {
            return "ts";
        }
        if (n >= 1 && (b[0] & 0xff) == 0x47) return "ts";
        if (n >= 8) {
            String box = new String(b, 4, 4, java.nio.charset.StandardCharsets.ISO_8859_1);
            if (box.equals("ftyp") || box.equals("styp") || box.equals("moof")
                    || box.equals("moov") || box.equals("sidx")) {
                return "mp4";
            }
        }
        if (n >= 2 && (b[0] & 0xff) == 0xff && (b[1] & 0xf0) == 0xf0) return "aac";
        return "ts";
    }
}
