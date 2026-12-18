package cz.frezovani.sklony;

import android.os.Handler;
import android.os.Looper;

/**
 * Zdroj surového úhlu lati ve stupních. Všechna volání posluchače jdou na hlavním vlákně.
 */
abstract class SlopeSource {
    static final int ST_OFF = 0;
    static final int ST_CONNECTING = 1;
    static final int ST_RUNNING = 2;
    static final int ST_ERROR = 3;

    interface Listener {
        void onAngle(double degrees);

        void onButton();

        void onState(int state, String text);

        void onDetail(String detail);
    }

    final Handler main = new Handler(Looper.getMainLooper());
    final Listener listener;
    volatile boolean running;

    SlopeSource(Listener listener) {
        this.listener = listener;
    }

    abstract void start();

    abstract void stop();

    /** Krátký název pro uložení k bodu (BLE, SPP, TELEFON…). */
    abstract String tag();

    void postAngle(double deg) {
        main.post(() -> {
            if (running) listener.onAngle(deg);
        });
    }

    void postButton() {
        main.post(() -> {
            if (running) listener.onButton();
        });
    }

    void postState(int st, String text) {
        main.post(() -> {
            if (running || st == ST_OFF) listener.onState(st, text);
        });
    }

    void postDetail(String d) {
        main.post(() -> {
            if (running) listener.onDetail(d);
        });
    }

    /** Dekodér, který rovnou předává výsledky posluchači přes hlavní vlákno. */
    final SlopeDecoder.Sink sink = new SlopeDecoder.Sink() {
        @Override
        public void onAngle(double degrees) {
            postAngle(degrees);
        }

        @Override
        public void onButton() {
            postButton();
        }

        @Override
        public void onDetail(String detail) {
            postDetail(detail);
        }
    };
}
