package cz.frezovani.sklony;

import android.annotation.SuppressLint;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothManager;
import android.bluetooth.BluetoothSocket;
import android.content.Context;

import java.io.IOException;
import java.io.InputStream;
import java.util.UUID;

/**
 * Klasický Bluetooth se sériovým profilem (SPP), např. modul HC-05/HC-06 nebo sériový
 * WitMotion. Zařízení musí být předem spárované v nastavení Bluetooth telefonu.
 */
@SuppressLint("MissingPermission") // oprávnění kontroluje MeasureActivity před spuštěním
final class SppSource extends SlopeSource {
    static final UUID SPP = UUID.fromString("00001101-0000-1000-8000-00805f9b34fb");

    private final Context ctx;
    private final String address;
    private final SlopeDecoder decoder;
    private volatile BluetoothSocket socket;
    private Thread thread;

    SppSource(Context c, String address, int protocol, int witAxis, boolean plainDegrees, Listener l) {
        super(l);
        ctx = c.getApplicationContext();
        this.address = address;
        decoder = new SlopeDecoder(protocol);
        decoder.witAxis = witAxis;
        decoder.plainDegrees = plainDegrees;
    }

    @Override
    String tag() {
        return "SPP";
    }

    @Override
    void start() {
        running = true;
        thread = new Thread(this::loop, "spp");
        thread.start();
    }

    @Override
    void stop() {
        running = false;
        closeSocket();
        if (thread != null) thread.interrupt();
        thread = null;
    }

    private void closeSocket() {
        BluetoothSocket s = socket;
        socket = null;
        if (s != null) {
            try {
                s.close();
            } catch (IOException ignored) {
            }
        }
    }

    private void loop() {
        int attempt = 0;
        byte[] buf = new byte[512];
        while (running) {
            BluetoothManager bm = (BluetoothManager) ctx.getSystemService(Context.BLUETOOTH_SERVICE);
            BluetoothAdapter ad = bm == null ? null : bm.getAdapter();
            if (ad == null) {
                postState(ST_ERROR, "Telefon nemá Bluetooth");
                return;
            }
            if (address == null || !BluetoothAdapter.checkBluetoothAddress(address)) {
                postState(ST_ERROR, "Vyberte sklonoměr v Nastavení");
                return;
            }
            try {
                if (!ad.isEnabled()) {
                    postState(ST_ERROR, "Zapněte Bluetooth");
                    sleep(3000);
                    continue;
                }
                BluetoothDevice dev = ad.getRemoteDevice(address);
                postState(ST_CONNECTING, attempt == 0 ? "Připojuji sklonoměr…" : "Znovu připojuji sklonoměr…");
                ad.cancelDiscovery();
                BluetoothSocket s;
                try {
                    s = dev.createRfcommSocketToServiceRecord(SPP);
                    socket = s;
                    s.connect();
                } catch (IOException first) {
                    closeSocket();
                    if (!running) return;
                    // Některé levné moduly chtějí nezabezpečené spojení.
                    s = dev.createInsecureRfcommSocketToServiceRecord(SPP);
                    socket = s;
                    s.connect();
                }
                attempt = 0;
                main.post(decoder::reset); // dekodér běží na hlavním vlákně
                postState(ST_RUNNING, "Sklonoměr připojen");
                InputStream in = s.getInputStream();
                while (running) {
                    int n = in.read(buf);
                    if (n < 0) throw new IOException("konec spojení");
                    final byte[] chunk = new byte[n];
                    System.arraycopy(buf, 0, chunk, 0, n);
                    main.post(() -> {
                        if (running) {
                            decoder.feed(chunk, sink);
                        }
                    });
                }
            } catch (SecurityException e) {
                postState(ST_ERROR, "Chybí oprávnění Bluetooth");
                return;
            } catch (IOException e) {
                closeSocket();
                if (!running) return;
                attempt++;
                postState(ST_CONNECTING, "Sklonoměr nedostupný – zkouším znovu");
                sleep(Math.min(10000, 2000L * attempt));
            }
        }
    }

    private void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
