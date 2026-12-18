package cz.privatni.prohlizec;

import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.media.MediaMuxer;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;

/**
 * Přebalí stažené části (MPEG-TS nebo fragmentované MP4) do běžného MP4 bez překódování.
 * Samostatnou zvukovou stopu přidá do stejného souboru. Rychlé, kvalita se nemění.
 */
final class Remuxer {

    private static final class Track {
        MediaExtractor extractor;
        int target;
        long firstTime;
        boolean ended;
    }

    private Remuxer() {
    }

    /** Muxer po dokončení uvolní. Při chybě vyhodí výjimku (výstup je pak neplatný). */
    static void toMp4(String videoPath, String audioPath, MediaMuxer muxer) throws IOException {
        List<Track> tracks = new ArrayList<>();
        try {
            boolean hasVideo = addTrack(tracks, muxer, videoPath, "video/");
            boolean hasAudio = audioPath != null
                    ? addTrack(tracks, muxer, audioPath, "audio/")
                    : addTrack(tracks, muxer, videoPath, "audio/");
            if (!hasVideo && !hasAudio) throw new IOException("v souboru není video ani zvuk");
            if (audioPath != null && !hasAudio) throw new IOException("zvukovou stopu nelze přečíst");

            long base = Long.MAX_VALUE;
            for (Track t : tracks) if (t.firstTime >= 0) base = Math.min(base, t.firstTime);
            if (base == Long.MAX_VALUE) throw new IOException("prázdné video");

            muxer.start();
            ByteBuffer buffer = ByteBuffer.allocateDirect(8 << 20);
            MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
            while (true) {
                // Vzorky zapisovat proloženě podle času, jak to MP4 očekává.
                Track next = null;
                long best = Long.MAX_VALUE;
                for (Track t : tracks) {
                    if (t.ended) continue;
                    long time = t.extractor.getSampleTime();
                    if (time < 0) {
                        t.ended = true;
                    } else if (time < best) {
                        best = time;
                        next = t;
                    }
                }
                if (next == null) break;
                buffer.clear();
                int size = next.extractor.readSampleData(buffer, 0);
                if (size < 0) {
                    next.ended = true;
                    continue;
                }
                int flags = (next.extractor.getSampleFlags() & MediaExtractor.SAMPLE_FLAG_SYNC) != 0
                        ? MediaCodec.BUFFER_FLAG_KEY_FRAME : 0;
                info.set(0, size, Math.max(0, best - base), flags);
                muxer.writeSampleData(next.target, buffer, info);
                next.extractor.advance();
            }
            muxer.stop();
        } catch (RuntimeException e) {
            // MediaMuxer hlásí chyby výjimkami IllegalStateException/IllegalArgumentException.
            throw new IOException("převod do MP4 selhal: " + e.getMessage(), e);
        } finally {
            for (Track t : tracks) t.extractor.release();
            try {
                muxer.release();
            } catch (RuntimeException ignored) {
                // už uvolněno
            }
        }
    }

    private static boolean addTrack(List<Track> tracks, MediaMuxer muxer, String path, String mimePrefix)
            throws IOException {
        MediaExtractor ex = new MediaExtractor();
        try {
            ex.setDataSource(path);
        } catch (IOException e) {
            ex.release();
            throw e;
        }
        for (int i = 0; i < ex.getTrackCount(); i++) {
            MediaFormat format = ex.getTrackFormat(i);
            String mime = format.getString(MediaFormat.KEY_MIME);
            if (mime != null && mime.startsWith(mimePrefix)) {
                ex.selectTrack(i);
                Track t = new Track();
                t.extractor = ex;
                t.firstTime = ex.getSampleTime();
                tracks.add(t); // přidat hned, aby se extractor uvolnil i při chybě níže
                t.target = muxer.addTrack(format);
                return true;
            }
        }
        ex.release();
        return false;
    }
}
