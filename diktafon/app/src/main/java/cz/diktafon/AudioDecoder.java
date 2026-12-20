package cz.diktafon;

import android.content.Context;
import android.media.AudioFormat;
import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.net.Uri;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.nio.ShortBuffer;

/** Převod libovolného zvukového souboru (m4a, mp3, ogg/opus, amr, wav…) na WAV 16 kHz mono. */
final class AudioDecoder {
    private AudioDecoder() {}

    /** Nejvýš 8 hodin (při 16 kHz mono asi 920 MB). */
    private static final long MAX_BYTES = 8L * 3600 * Pcm.RATE * 2;

    /** @return délka v milisekundách */
    static long decode(File src, File dst) throws IOException {
        MediaExtractor ex = new MediaExtractor();
        try {
            ex.setDataSource(src.getAbsolutePath());
        } catch (IOException | RuntimeException e) {
            ex.release();
            throw e;
        }
        return run(ex, dst);
    }

    /** Převod přímo z content:// adresy (nahrávka hovoru z aplikace Telefon). */
    static long decode(Context c, Uri src, File dst) throws IOException {
        MediaExtractor ex = new MediaExtractor();
        try {
            ex.setDataSource(c, src, null);
        } catch (IOException | RuntimeException e) {
            ex.release();
            throw e;
        }
        return run(ex, dst);
    }

    private static long run(MediaExtractor ex, File dst) throws IOException {
        MediaCodec codec = null;
        try (RandomAccessFile out = new RandomAccessFile(dst, "rw")) {
            int track = -1;
            MediaFormat fmt = null;
            for (int i = 0; i < ex.getTrackCount(); i++) {
                MediaFormat f = ex.getTrackFormat(i);
                String mime = f.getString(MediaFormat.KEY_MIME);
                if (mime != null && mime.startsWith("audio/")) {
                    track = i;
                    fmt = f;
                    break;
                }
            }
            if (fmt == null) throw new IOException("soubor neobsahuje zvuk");
            ex.selectTrack(track);
            String mime = fmt.getString(MediaFormat.KEY_MIME);
            codec = MediaCodec.createDecoderByType(mime);
            codec.configure(fmt, null, null, 0);
            codec.start();

            int rate = fmt.containsKey(MediaFormat.KEY_SAMPLE_RATE) ? fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE) : 44100;
            int ch = fmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT) ? fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT) : 1;
            int enc = AudioFormat.ENCODING_PCM_16BIT;
            Pcm.Resampler rs = new Pcm.Resampler(rate);

            out.setLength(0);
            out.write(Pcm.header(0));
            long total = 0;
            MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
            boolean inEnd = false, outEnd = false;
            int idle = 0, outputs = 0;
            float[] samples = new float[0];
            File dir = dst.getParentFile();

            while (!outEnd) {
                if (!inEnd) {
                    int ii = codec.dequeueInputBuffer(10_000);
                    if (ii >= 0) {
                        ByteBuffer b = codec.getInputBuffer(ii);
                        int n = b != null ? ex.readSampleData(b, 0) : -1;
                        if (n < 0) {
                            codec.queueInputBuffer(ii, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                            inEnd = true;
                        } else {
                            codec.queueInputBuffer(ii, 0, n, ex.getSampleTime(), 0);
                            ex.advance();
                        }
                    }
                }
                int oi = codec.dequeueOutputBuffer(info, 10_000);
                if (oi == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    MediaFormat of = codec.getOutputFormat();
                    int r = of.containsKey(MediaFormat.KEY_SAMPLE_RATE) ? of.getInteger(MediaFormat.KEY_SAMPLE_RATE) : rate;
                    if (of.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) ch = Math.max(1, of.getInteger(MediaFormat.KEY_CHANNEL_COUNT));
                    if (of.containsKey(MediaFormat.KEY_PCM_ENCODING)) enc = of.getInteger(MediaFormat.KEY_PCM_ENCODING);
                    if (r != rate && total == 0) {
                        rate = r;
                        rs = new Pcm.Resampler(rate);
                    }
                    idle = 0;
                } else if (oi >= 0) {
                    idle = 0;
                    ByteBuffer ob = codec.getOutputBuffer(oi);
                    if (ob != null && info.size > 0) {
                        ob.position(info.offset);
                        ob.limit(info.offset + info.size);
                        ByteBuffer le = ob.slice().order(ByteOrder.LITTLE_ENDIAN);
                        int count;
                        if (enc == AudioFormat.ENCODING_PCM_FLOAT) {
                            FloatBuffer fb = le.asFloatBuffer();
                            count = fb.remaining();
                            if (samples.length < count) samples = new float[count];
                            fb.get(samples, 0, count);
                        } else if (enc == AudioFormat.ENCODING_PCM_8BIT) {
                            count = le.remaining();
                            if (samples.length < count) samples = new float[count];
                            for (int i = 0; i < count; i++) samples[i] = ((le.get(i) & 0xff) - 128) / 128f;
                        } else {
                            ShortBuffer sb = le.asShortBuffer();
                            count = sb.remaining();
                            if (samples.length < count) samples = new float[count];
                            for (int i = 0; i < count; i++) samples[i] = sb.get(i) / 32768f;
                        }
                        int frames = count / ch;
                        if (frames > 0) {
                            byte[] pcm = rs.process(samples, frames, ch);
                            out.write(pcm);
                            total += pcm.length;
                        }
                    }
                    codec.releaseOutputBuffer(oi, false);
                    if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) outEnd = true;
                    if (total > MAX_BYTES) break;
                    if (dir != null && ++outputs % 200 == 0 && dir.getUsableSpace() < 30L * 1024 * 1024) {
                        throw new IOException("v telefonu došlo místo");
                    }
                } else if (inEnd && ++idle > 500) {
                    break; // dekodér po konci vstupu už nic nevydal (5 s)
                }
            }
            Pcm.writeHeader(out, total);
            if (total == 0) throw new IOException("ze souboru se nepodařilo získat zvuk");
            return total / Pcm.BYTES_PER_MS;
        } finally {
            if (codec != null) {
                try {
                    codec.stop();
                } catch (RuntimeException ignored) {
                }
                codec.release();
            }
            ex.release();
        }
    }
}
