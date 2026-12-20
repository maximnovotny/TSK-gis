package cz.diktafon;

import java.io.IOException;
import java.io.RandomAccessFile;

/** Práce se zvukem bez závislosti na Androidu: WAV hlavička, převzorkování na 16 kHz mono. */
final class Pcm {
    private Pcm() {}

    static final int RATE = 16000;
    /** Bajtů na milisekundu při 16 kHz, 16 bitech, mono. */
    static final int BYTES_PER_MS = RATE * 2 / 1000;
    static final int HEADER = 44;

    /** Zapíše (nebo přepíše) 44bajtovou hlavičku WAV na začátek souboru. */
    static void writeHeader(RandomAccessFile f, long dataBytes) throws IOException {
        long pos = f.getFilePointer();
        f.seek(0);
        f.write(header(dataBytes));
        if (pos > HEADER) f.seek(pos);
    }

    static byte[] header(long dataBytes) {
        byte[] h = new byte[HEADER];
        long riff = 36 + dataBytes;
        ascii(h, 0, "RIFF");
        le32(h, 4, riff);
        ascii(h, 8, "WAVE");
        ascii(h, 12, "fmt ");
        le32(h, 16, 16);
        le16(h, 20, 1); // PCM
        le16(h, 22, 1); // mono
        le32(h, 24, RATE);
        le32(h, 28, RATE * 2L);
        le16(h, 32, 2);
        le16(h, 34, 16);
        ascii(h, 36, "data");
        le32(h, 40, dataBytes);
        return h;
    }

    private static void ascii(byte[] b, int o, String s) {
        for (int i = 0; i < 4; i++) b[o + i] = (byte) s.charAt(i);
    }

    private static void le16(byte[] b, int o, int v) {
        b[o] = (byte) v;
        b[o + 1] = (byte) (v >> 8);
    }

    private static void le32(byte[] b, int o, long v) {
        b[o] = (byte) v;
        b[o + 1] = (byte) (v >> 8);
        b[o + 2] = (byte) (v >> 16);
        b[o + 3] = (byte) (v >> 24);
    }

    /** Největší výchylka v bloku 16bitových vzorků (little endian), 0–32768. */
    static int peak(byte[] buf, int len) {
        int max = 0;
        for (int i = 0; i + 1 < len; i += 2) {
            int s = (short) ((buf[i] & 0xff) | (buf[i + 1] << 8));
            int a = s < 0 ? -s : s;
            if (a > max) max = a;
        }
        return max;
    }

    /**
     * Proudové převzorkování na 16 kHz mono: smíchání kanálů, klouzavý průměr
     * proti aliasingu a lineární interpolace. Stav se drží mezi bloky.
     */
    static final class Resampler {
        private final double ratio;
        private final float[] ring;
        private int ringPos;
        private float ringSum;
        private double t;
        private float prev;
        private boolean started;

        Resampler(int srcRate) {
            ratio = srcRate / (double) RATE;
            ring = new float[Math.max(1, (int) Math.round(ratio))];
        }

        /**
         * @param in       prokládané vzorky, -1..1
         * @param frames   počet snímků (vzorků na kanál)
         * @param channels počet kanálů
         * @return 16bitové vzorky pro výstup (little endian)
         */
        byte[] process(float[] in, int frames, int channels) {
            float[] x = new float[frames];
            for (int i = 0; i < frames; i++) {
                float s = 0;
                for (int ch = 0; ch < channels; ch++) s += in[i * channels + ch];
                s /= channels;
                // klouzavý průměr přes posledních N vzorků
                ringSum += s - ring[ringPos];
                ring[ringPos] = s;
                ringPos = (ringPos + 1) % ring.length;
                x[i] = ringSum / ring.length;
            }
            if (!started && frames > 0) {
                started = true;
                prev = x[0];
            }
            int n = frames;
            int max = (int) Math.ceil((n + 1) / ratio) + 2;
            byte[] out = new byte[max * 2];
            int o = 0;
            while (t < n - 1 && o < max * 2) {
                int i = (int) Math.floor(t);
                double f = t - i;
                float a = i < 0 ? prev : x[i];
                float b = x[i + 1];
                float v = (float) (a + (b - a) * f);
                int s = Math.round(v * 32767f);
                if (s > 32767) s = 32767;
                if (s < -32768) s = -32768;
                out[o++] = (byte) s;
                out[o++] = (byte) (s >> 8);
                t += ratio;
            }
            t -= n;
            if (n > 0) prev = x[n - 1];
            if (o == out.length) return out;
            byte[] r = new byte[o];
            System.arraycopy(out, 0, r, 0, o);
            return r;
        }
    }
}
