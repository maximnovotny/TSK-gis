package cz.pudorys;

import android.Manifest;
import android.annotation.SuppressLint;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothGatt;
import android.bluetooth.BluetoothGattCallback;
import android.bluetooth.BluetoothGattCharacteristic;
import android.bluetooth.BluetoothGattDescriptor;
import android.bluetooth.BluetoothGattService;
import android.bluetooth.BluetoothManager;
import android.bluetooth.BluetoothProfile;
import android.bluetooth.BluetoothSocket;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Spojení s laserovým dálkoměrem pro celou aplikaci. Drží se, dokud ho nějaká obrazovka
 * potřebuje (a minutu potom, ať se při přechodu mezi obrazovkami nepřipojuje znovu).
 *
 * <ul>
 *   <li>{@link #SPP}: klasický Bluetooth (DISTO D8, D3a BT, A6) – textový protokol GSI,</li>
 *   <li>{@link #BLE}: Bluetooth Smart (DISTO D1, D2, D110, D510, D810, X3, X4, S910…),</li>
 *   <li>{@link #DEMO}: vyzkoušení bez přístroje.</li>
 * </ul>
 */
public final class Disto {
    static final int NONE = 0, SPP = 1, BLE = 2, DEMO = 3;
    static final int OFF = 0, CONNECTING = 1, READY = 2, ERROR = 3;

    static final UUID SPP_UUID = UUID.fromString("00001101-0000-1000-8000-00805f9b34fb");
    static final UUID BLE_SERVICE = UUID.fromString("3ab10100-f831-4395-b29d-570977d5bf94");
    static final UUID BLE_DISTANCE = UUID.fromString("3ab10101-f831-4395-b29d-570977d5bf94");
    static final UUID BLE_COMMAND = UUID.fromString("3ab10109-f831-4395-b29d-570977d5bf94");
    static final UUID BLE_COMMAND_X4 = UUID.fromString("3ab10120-f831-4395-b29d-570977d5bf94");
    static final UUID CCCD = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb");

    interface Listener {
        /** Nová délka z dálkoměru [m]. */
        void onDistance(double meters, double angle);

        void onDistoState();
    }

    /** Pro ukázku bez přístroje: kolik má „změřit“ (podle toho, co se právě měří). */
    interface DemoTarget {
        double expected();
    }

    @SuppressLint("StaticFieldLeak") // drží jen kontext aplikace
    private static Disto instance;

    static synchronized Disto get(Context c) {
        if (instance == null) instance = new Disto(c.getApplicationContext());
        return instance;
    }

    /** Jen pro testy: zapomene spojení. */
    static synchronized void reset() {
        if (instance != null) instance.disconnect();
        instance = null;
    }

    final Context ctx;
    final Prefs prefs;
    final Handler main = new Handler(Looper.getMainLooper());
    private final List<Listener> listeners = new ArrayList<>();
    private Link link;
    int state = OFF;
    String message = "DISTO nepřipojeno";
    /** Poslední délka a kdy přišla. */
    double last = Double.NaN;
    long lastAt;
    DemoTarget demo;
    private final Runnable idleStop = this::disconnect;
    /** Záznam komunikace s přístrojem (posledních {@link #LOG_LINES} řádků) pro hledání potíží. */
    private final ArrayDeque<String> log = new ArrayDeque<>();
    static final int LOG_LINES = 300;
    /** Stejná míra znovu do této doby se nepoužije (dvojí odeslání). */
    static final long DUPLICATE_MS = 4000;
    private final SimpleDateFormat clock = new SimpleDateFormat("HH:mm:ss.SSS", Locale.ROOT);

    private Disto(Context c) {
        ctx = c;
        prefs = new Prefs(c);
    }

    int type() {
        return prefs.distoType();
    }

    String name() {
        switch (type()) {
            case DEMO: return "Ukázkové DISTO";
            case NONE: return "Bez DISTA";
            default: {
                String n = prefs.distoName();
                return n.isEmpty() ? "DISTO" : n;
            }
        }
    }

    /** Obrazovka chce měřit: připojit (pokud už není). */
    void attach(Listener l) {
        main.removeCallbacks(idleStop);
        if (!listeners.contains(l)) listeners.add(l);
        if (link == null) connect();
    }

    void detach(Listener l) {
        listeners.remove(l);
        if (listeners.isEmpty()) {
            main.removeCallbacks(idleStop);
            main.postDelayed(idleStop, 60_000);
        }
    }

    /** Po změně přístroje v nastavení. */
    void reconnect() {
        disconnect();
        if (!listeners.isEmpty()) connect();
    }

    private void connect() {
        int t = type();
        String addr = prefs.distoAddress();
        if (t == DEMO) link = new DemoLink();
        else if (t == SPP) link = new SppLink(addr);
        else if (t == BLE) link = new BleLink(addr);
        else {
            setState(OFF, "DISTO nepřipojeno – vyberte ho");
            return;
        }
        link.start();
    }

    void disconnect() {
        main.removeCallbacks(idleStop);
        Link l = link;
        link = null;
        if (l != null) l.stop();
        if (state != OFF) setState(OFF, "DISTO odpojeno");
    }

    /** Umí přístroj změřit na pokyn z telefonu? */
    boolean canTrigger() {
        return link != null && state == READY && link.canTrigger();
    }

    void trigger() {
        if (link != null) link.trigger();
    }

    /**
     * Míra z přístroje. Stejná míra hned znovu (DISTO ji poslalo po změření a pak ještě
     * tlačítkem Bluetooth) se nepoužije, jinak by se zapsala i do další stěny.
     */
    void deliverFromDevice(double meters, double angle, String how) {
        long now = System.currentTimeMillis();
        if (!Double.isNaN(last) && Math.abs(meters - last) < 0.0006 && now - lastAt < DUPLICATE_MS) {
            log("Míra " + Fmt.mm(meters) + " přišla znovu – nepoužita");
            lastAt = now;
            return;
        }
        log("Míra " + Fmt.mm(meters) + (how == null ? "" : " (" + how + ")"));
        if (state == READY) setState(READY, readyMessage());
        deliver(meters, angle);
    }

    /** Délka odjinud (ruční zadání, testy) jde stejnou cestou jako z přístroje. */
    void deliver(double meters, double angle) {
        last = meters;
        lastAt = System.currentTimeMillis();
        for (Listener l : new ArrayList<>(listeners)) l.onDistance(meters, angle);
    }

    /** Co ukázat, když je přístroj připravený. */
    String readyMessage() {
        boolean trig = link != null && link.canTrigger();
        if (type() == DEMO) return "Ukázkové DISTO – měřte tlačítkem Změřit";
        if (type() == SPP) {
            return name() + " připojeno – změřte na DISTU a pošlete tlačítkem Bluetooth"
                    + (trig ? ", nebo ťukněte Změřit" : "");
        }
        return name() + " připojeno – měřte tlačítkem na DISTU" + (trig ? " nebo Změřit" : "");
    }

    /** Jak změřit, když telefon měření spustit nemůže. */
    String howToMeasure() {
        return type() == SPP ? "Změřte na DISTU tlačítkem DIST a pošlete tlačítkem Bluetooth – míra se zapíše sama"
                : "Stiskněte tlačítko měření na DISTU – míra se zapíše sama";
    }

    synchronized void log(String s) {
        log.addLast(clock.format(new Date()) + "  " + s);
        while (log.size() > LOG_LINES) log.removeFirst();
    }

    synchronized String logText() {
        StringBuilder sb = new StringBuilder();
        for (String l : log) sb.append(l).append('\n');
        return sb.toString();
    }

    synchronized void clearLog() {
        log.clear();
    }

    void setState(int s, String msg) {
        if (s != state || !msg.equals(message)) log("Stav: " + msg);
        state = s;
        message = msg;
        for (Listener l : new ArrayList<>(listeners)) l.onDistoState();
    }

    private void post(int s, String msg) {
        main.post(() -> setState(s, msg));
    }

    private boolean hasConnectPermission() {
        return Build.VERSION.SDK_INT < 31
                || ctx.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED;
    }

    private BluetoothAdapter adapter() {
        BluetoothManager bm = (BluetoothManager) ctx.getSystemService(Context.BLUETOOTH_SERVICE);
        return bm == null ? null : bm.getAdapter();
    }

    // ================================================================== spojení

    private abstract class Link {
        volatile boolean running;

        abstract void start();

        abstract void stop();

        boolean canTrigger() {
            return false;
        }

        void trigger() {}
    }

    /** Ukázka: „měří“ to, co obrazovka čeká, s chybou ±2 mm, se zpožděním jako skutečný přístroj. */
    private final class DemoLink extends Link {
        private final java.util.Random rnd = new java.util.Random();

        @Override
        void start() {
            running = true;
            setState(READY, "Ukázkové DISTO – měřte tlačítkem Změřit");
        }

        @Override
        void stop() {
            running = false;
        }

        @Override
        boolean canTrigger() {
            return true;
        }

        @Override
        void trigger() {
            DemoTarget t = demo;
            double v = t == null ? 3 + rnd.nextInt(3000) / 1000.0 : t.expected();
            if (Double.isNaN(v) || v <= 0) v = 2.5;
            double meters = Math.round((v + (rnd.nextDouble() - 0.5) * 0.004) * 1000) / 1000.0;
            main.postDelayed(() -> {
                if (running) deliver(meters, Double.NaN);
            }, 350);
        }
    }

    /** DISTO D8 a další s klasickým Bluetooth (SPP): spárované v nastavení telefonu. */
    @SuppressLint("MissingPermission") // kontroluje hasConnectPermission()
    private final class SppLink extends Link {
        private final String address;
        private volatile BluetoothSocket socket;
        private volatile OutputStream out;
        private DistoProtocol proto;
        private Thread thread;
        private volatile boolean triggerWorks = true;
        /** Kolik podob povelu se zkusilo na jedno ťuknutí; kdy se povel poslal a kdy přišla míra. */
        private int tries;
        private volatile long triggerSentAt, readingAt;

        SppLink(String address) {
            this.address = address;
        }

        @Override
        void start() {
            running = true;
            int tm = prefs.triggerMode();
            triggerWorks = tm >= 0;
            proto = new DistoProtocol(prefs.ackMode(), Math.max(0, tm));
            log("Klasický Bluetooth: " + name() + ", potvrzení „" + DistoProtocol.ACK_NAMES[proto.ackMode]
                    + "“, povel " + (triggerWorks ? "„" + DistoProtocol.TRIGGER_NAMES[proto.triggerMode] + "“" : "vypnut"));
            thread = new Thread(this::loop, "disto-spp");
            thread.start();
        }

        @Override
        void stop() {
            running = false;
            close();
            if (thread != null) thread.interrupt();
        }

        @Override
        boolean canTrigger() {
            return triggerWorks;
        }

        @Override
        void trigger() {
            tries = 0;
            sendTrigger();
        }

        private void sendTrigger() {
            long now = System.currentTimeMillis();
            triggerSentAt = now;
            String[] parts = proto.trigger(now);
            byte[][] b = new byte[parts.length][];
            for (int i = 0; i < parts.length; i++) b[i] = parts[i].getBytes(StandardCharsets.US_ASCII);
            write(b);
        }

        private void write(byte[]... parts) {
            OutputStream o = out;
            if (o == null || parts == null || parts.length == 0) return;
            new Thread(() -> {
                try {
                    synchronized (SppLink.this) {
                        for (int i = 0; i < parts.length; i++) {
                            if (parts[i] == null || parts[i].length == 0) continue;
                            if (i > 0) Thread.sleep(DistoProtocol.STEP_MS);
                            log("→ " + DistoProtocol.visible(parts[i], parts[i].length));
                            o.write(parts[i]);
                            o.flush();
                        }
                    }
                } catch (IOException e) {
                    log("Odeslání selhalo: " + e.getMessage());
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }, "disto-write").start();
        }

        /** Chyba z přístroje (na hlavním vlákně). */
        private void onError(String code, boolean afterTrigger, boolean afterAck) {
            if (!running) return;
            if (afterTrigger && code.startsWith("E203")) {
                // Povel nerozpoznán. Když přesto míra nepřijde, zkusit jinou podobu povelu.
                long sent = triggerSentAt;
                main.postDelayed(() -> {
                    if (!running || readingAt > sent || triggerSentAt != sent) return;
                    int n = DistoProtocol.TRIGGERS.length;
                    tries++;
                    if (tries < n) {
                        proto.triggerMode = (proto.triggerMode + 1) % n;
                        prefs.setTriggerMode(proto.triggerMode);
                        log("Povel nerozpoznán, zkouším „" + DistoProtocol.TRIGGER_NAMES[proto.triggerMode] + "“");
                        setState(READY, "DISTO povel nezná – zkouším jiný (" + (tries + 1) + "/" + n + ")…");
                        sendTrigger();
                    } else {
                        triggerWorks = false;
                        prefs.setTriggerMode(-1);
                        setState(READY, "Měření z telefonu " + name() + " nepřijalo. " + howToMeasure() + ".");
                    }
                }, 2500);
                return;
            }
            if (afterAck) {
                setState(READY, "DISTO nerozumělo potvrzení – příště pošlu „"
                        + DistoProtocol.ACK_NAMES[proto.ackMode] + "“");
                return;
            }
            String why = DistoProtocol.explain(code);
            setState(READY, "DISTO hlásí " + code + (why.isEmpty() ? "" : ": " + why));
        }

        private void close() {
            BluetoothSocket s = socket;
            socket = null;
            out = null;
            if (s != null) {
                try {
                    s.close();
                } catch (IOException ignored) {
                }
            }
        }

        private void loop() {
            int attempt = 0;
            byte[] buf = new byte[256];
            while (running) {
                BluetoothAdapter ad = adapter();
                if (ad == null) {
                    post(ERROR, "Telefon nemá Bluetooth");
                    return;
                }
                if (!hasConnectPermission()) {
                    post(ERROR, "Povolte aplikaci Bluetooth (Zařízení v okolí)");
                    return;
                }
                if (address == null || !BluetoothAdapter.checkBluetoothAddress(address)) {
                    post(ERROR, "Vyberte DISTO");
                    return;
                }
                try {
                    if (!ad.isEnabled()) {
                        post(ERROR, "Zapněte Bluetooth v telefonu");
                        sleep(3000);
                        continue;
                    }
                    BluetoothDevice dev = ad.getRemoteDevice(address);
                    post(CONNECTING, attempt == 0 ? "Připojuji " + name() + "…"
                            : "Čekám na DISTO – zapněte na něm Bluetooth");
                    ad.cancelDiscovery();
                    BluetoothSocket s;
                    try {
                        s = dev.createRfcommSocketToServiceRecord(SPP_UUID);
                        socket = s;
                        s.connect();
                    } catch (IOException first) {
                        close();
                        if (!running) return;
                        s = dev.createInsecureRfcommSocketToServiceRecord(SPP_UUID);
                        socket = s;
                        s.connect();
                    }
                    attempt = 0;
                    out = s.getOutputStream();
                    log("Spojeno");
                    main.post(() -> setState(READY, readyMessage()));
                    InputStream in = s.getInputStream();
                    while (running) {
                        int n = in.read(buf);
                        if (n < 0) throw new IOException("konec");
                        log("← " + DistoProtocol.visible(buf, n));
                        int mode = proto.ackMode;
                        byte[] ack = proto.feed(buf, n, System.currentTimeMillis(), sink);
                        if (ack != null) write(ack);
                        if (proto.ackMode != mode) prefs.setAckMode(proto.ackMode);
                    }
                } catch (SecurityException e) {
                    post(ERROR, "Povolte aplikaci Bluetooth (Zařízení v okolí)");
                    return;
                } catch (IOException e) {
                    close();
                    if (!running) return;
                    log("Spojení: " + e.getMessage());
                    attempt++;
                    sleep(Math.min(8000, 1500L * attempt));
                }
            }
        }

        private final DistoProtocol.Sink sink = new DistoProtocol.Sink() {
            @Override
            public void onReading(DistoProtocol.Reading r) {
                double m = r.meters, a = r.angle;
                boolean byTrigger = proto.lastFromTrigger;
                readingAt = System.currentTimeMillis();
                if (byTrigger) prefs.setTriggerMode(proto.triggerMode); // tahle podoba povelu funguje
                main.post(() -> {
                    if (running) deliverFromDevice(m, a, byTrigger ? "na povel z telefonu" : "z DISTA");
                });
            }

            @Override
            public void onDeviceError(String code, String line) {
                boolean byTrigger = proto.errorAfterTrigger, byAck = proto.errorAfterAck;
                main.post(() -> onError(code, byTrigger, byAck));
            }
        };

        private void sleep(long ms) {
            try {
                Thread.sleep(ms);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }

    /** DISTO s Bluetooth Smart: služba Leica 3ab10100, délka jako float v metrech. */
    @SuppressLint("MissingPermission")
    private final class BleLink extends Link {
        private final String address;
        private BluetoothGatt gatt;
        private BluetoothGattCharacteristic command;
        private int attempt;
        private final Runnable retry = this::connect;

        BleLink(String address) {
            this.address = address;
        }

        @Override
        void start() {
            running = true;
            connect();
        }

        @Override
        void stop() {
            running = false;
            main.removeCallbacks(retry);
            closeGatt();
        }

        @Override
        boolean canTrigger() {
            return command != null;
        }

        @Override
        @SuppressWarnings("deprecation")
        void trigger() {
            BluetoothGatt g = gatt;
            BluetoothGattCharacteristic c = command;
            if (g == null || c == null) return;
            String cmd = BLE_COMMAND_X4.equals(c.getUuid()) ? "g\r\n" : "g";
            byte[] v = cmd.getBytes(StandardCharsets.US_ASCII);
            log("→ " + DistoProtocol.visible(v, v.length));
            try {
                if (Build.VERSION.SDK_INT >= 33) {
                    g.writeCharacteristic(c, v, BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT);
                } else {
                    c.setValue(v);
                    g.writeCharacteristic(c);
                }
            } catch (SecurityException ignored) {
            }
        }

        private void connect() {
            if (!running) return;
            closeGatt();
            BluetoothAdapter ad = adapter();
            if (ad == null) {
                setState(ERROR, "Telefon nemá Bluetooth");
                return;
            }
            if (!hasConnectPermission()) {
                setState(ERROR, "Povolte aplikaci Bluetooth (Zařízení v okolí)");
                return;
            }
            if (address == null || !BluetoothAdapter.checkBluetoothAddress(address)) {
                setState(ERROR, "Vyberte DISTO");
                return;
            }
            try {
                if (!ad.isEnabled()) {
                    setState(ERROR, "Zapněte Bluetooth v telefonu");
                    main.postDelayed(retry, 3000);
                    return;
                }
                setState(CONNECTING, attempt == 0 ? "Připojuji " + name() + "…" : "Čekám na DISTO – je zapnuté?");
                gatt = ad.getRemoteDevice(address).connectGatt(ctx, false, callback, BluetoothDevice.TRANSPORT_LE);
            } catch (SecurityException e) {
                setState(ERROR, "Povolte aplikaci Bluetooth (Zařízení v okolí)");
            }
        }

        private void closeGatt() {
            BluetoothGatt g = gatt;
            gatt = null;
            command = null;
            if (g != null) {
                try {
                    g.disconnect();
                    g.close();
                } catch (SecurityException ignored) {
                }
            }
        }

        private void failed(String why) {
            closeGatt();
            if (!running) return;
            attempt++;
            setState(CONNECTING, why + " – zkouším znovu");
            main.postDelayed(retry, Math.min(10000, 1500L * attempt));
        }

        private final BluetoothGattCallback callback = new BluetoothGattCallback() {
            @Override
            public void onConnectionStateChange(BluetoothGatt g, int status, int newState) {
                main.post(() -> {
                    if (!running || g != gatt) return;
                    if (newState == BluetoothProfile.STATE_CONNECTED) {
                        setState(CONNECTING, "Načítám služby DISTA…");
                        try {
                            if (!g.discoverServices()) failed("DISTO neodpovídá");
                        } catch (SecurityException e) {
                            setState(ERROR, "Povolte aplikaci Bluetooth");
                        }
                    } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                        failed(status == 0 ? "DISTO odpojeno" : "Spojení se nepodařilo (" + status + ")");
                    }
                });
            }

            @Override
            public void onServicesDiscovered(BluetoothGatt g, int status) {
                main.post(() -> {
                    if (!running || g != gatt) return;
                    BluetoothGattService s = g.getService(BLE_SERVICE);
                    BluetoothGattCharacteristic d = s == null ? null : s.getCharacteristic(BLE_DISTANCE);
                    if (d == null) {
                        failed("Tohle zařízení není DISTO s Bluetooth Smart");
                        return;
                    }
                    command = s.getCharacteristic(BLE_COMMAND);
                    if (command == null) command = s.getCharacteristic(BLE_COMMAND_X4);
                    subscribe(g, d);
                });
            }

            @Override
            public void onDescriptorWrite(BluetoothGatt g, BluetoothGattDescriptor d, int status) {
                main.post(() -> {
                    if (!running || g != gatt) return;
                    if (status == BluetoothGatt.GATT_SUCCESS) {
                        attempt = 0;
                        setState(READY, readyMessage());
                    } else {
                        failed("DISTO odmítlo posílat míry (" + status + ")");
                    }
                });
            }

            @Override
            public void onCharacteristicChanged(BluetoothGatt g, BluetoothGattCharacteristic ch, byte[] value) {
                onValue(ch.getUuid(), value);
            }

            @Override
            @SuppressWarnings("deprecation")
            public void onCharacteristicChanged(BluetoothGatt g, BluetoothGattCharacteristic ch) {
                if (Build.VERSION.SDK_INT < 33) onValue(ch.getUuid(), ch.getValue());
            }
        };

        @SuppressWarnings("deprecation")
        private void subscribe(BluetoothGatt g, BluetoothGattCharacteristic ch) {
            try {
                g.setCharacteristicNotification(ch, true);
                BluetoothGattDescriptor d = ch.getDescriptor(CCCD);
                if (d == null) {
                    setState(READY, name() + " připojeno");
                    return;
                }
                byte[] v = (ch.getProperties() & BluetoothGattCharacteristic.PROPERTY_INDICATE) != 0
                        ? BluetoothGattDescriptor.ENABLE_INDICATION_VALUE
                        : BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE;
                if (Build.VERSION.SDK_INT >= 33) {
                    g.writeDescriptor(d, v);
                } else {
                    d.setValue(v);
                    g.writeDescriptor(d);
                }
            } catch (SecurityException e) {
                setState(ERROR, "Povolte aplikaci Bluetooth");
            }
        }

        private void onValue(UUID id, byte[] v) {
            if (!BLE_DISTANCE.equals(id) || v == null || v.length < 4) return;
            double m = ByteBuffer.wrap(v, 0, 4).order(ByteOrder.LITTLE_ENDIAN).getFloat();
            if (Double.isNaN(m) || m <= 0 || m > 1000) return;
            double rounded = Math.round(m * 10000) / 10000.0; // float má ~7 platných číslic
            main.post(() -> {
                if (running) deliverFromDevice(rounded, Double.NaN, "Bluetooth Smart");
            });
        }
    }
}
