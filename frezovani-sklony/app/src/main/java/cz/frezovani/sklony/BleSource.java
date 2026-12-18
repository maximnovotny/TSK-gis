package cz.frezovani.sklony;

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
import android.bluetooth.le.BluetoothLeScanner;
import android.bluetooth.le.ScanCallback;
import android.bluetooth.le.ScanFilter;
import android.bluetooth.le.ScanResult;
import android.bluetooth.le.ScanSettings;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;

import java.util.Collections;
import java.util.UUID;

/**
 * Sklonoměr přes Bluetooth Low Energy. Po připojení si sám najde známou službu:
 *  - WitMotion (FFE5 / notifikace FFE4) → binární formát WitMotion,
 *  - Nordic UART (6E400001 / TX 6E400003) → text (např. ESP32 s vlastním firmwarem),
 *  - HM-10 / HC-08 / JDY (FFE0 / FFE1) → text,
 *  - jinak první charakteristiku s notifikací mimo standardní služby.
 * Při výpadku se znovu připojuje.
 */
@SuppressLint("MissingPermission") // oprávnění kontroluje MeasureActivity před spuštěním
final class BleSource extends SlopeSource {
    static final UUID CCCD = uuid16(0x2902);
    static final UUID NUS_SERVICE = UUID.fromString("6e400001-b5a3-f393-e0a9-e50e24dcca9e");
    static final UUID NUS_TX = UUID.fromString("6e400003-b5a3-f393-e0a9-e50e24dcca9e");
    static final UUID WIT_SERVICE = uuid16(0xFFE5);
    static final UUID WIT_NOTIFY = uuid16(0xFFE4);
    static final UUID HM10_SERVICE = uuid16(0xFFE0);
    static final UUID HM10_CHAR = uuid16(0xFFE1);

    private final Context ctx;
    private final String address;
    private final int protocol;
    private final int witAxis;
    private final boolean plainDegrees;
    private SlopeDecoder decoder;
    private BluetoothGatt gatt;
    private int attempt;
    private BluetoothLeScanner scanner;
    private ScanCallback scanning;
    private long lastScan;

    private final Runnable reconnect = this::connect;
    private final Runnable flush = () -> {
        SlopeDecoder d = decoder;
        if (d != null) d.flush(sink);
    };

    BleSource(Context c, String address, int protocol, int witAxis, boolean plainDegrees, Listener l) {
        super(l);
        ctx = c.getApplicationContext();
        this.address = address;
        this.protocol = protocol;
        this.witAxis = witAxis;
        this.plainDegrees = plainDegrees;
    }

    static UUID uuid16(int v) {
        return UUID.fromString(String.format("%08x-0000-1000-8000-00805f9b34fb", v));
    }

    @Override
    String tag() {
        return "BLE";
    }

    @Override
    void start() {
        running = true;
        attempt = 0;
        connect();
    }

    @Override
    void stop() {
        running = false;
        main.removeCallbacks(reconnect);
        main.removeCallbacks(flush);
        stopScan();
        closeGatt();
    }

    private void connect() {
        if (!running) return;
        stopScan();
        closeGatt();
        BluetoothManager bm = (BluetoothManager) ctx.getSystemService(Context.BLUETOOTH_SERVICE);
        BluetoothAdapter ad = bm == null ? null : bm.getAdapter();
        if (ad == null) {
            postState(ST_ERROR, "Telefon nemá Bluetooth");
            return;
        }
        if (address == null || address.isEmpty() || !BluetoothAdapter.checkBluetoothAddress(address)) {
            postState(ST_ERROR, "Vyberte sklonoměr v Nastavení");
            return;
        }
        try {
            if (!ad.isEnabled()) {
                postState(ST_ERROR, "Zapněte Bluetooth");
                retryLater(3000);
                return;
            }
            BluetoothLeScanner sc = ad.getBluetoothLeScanner();
            long now = System.currentTimeMillis();
            // Zařízení s náhodnou adresou (běžné u levných čidel) se často připojí jen
            // po nedávném vyhledání: nejdřív krátce hledat, pak připojit.
            if (sc != null && canScan() && now - lastScan > 8000) {
                lastScan = now;
                scanner = sc;
                scanning = new ScanCallback() {
                    @Override
                    public void onScanResult(int type, ScanResult r) {
                        ScanCallback me = this;
                        main.post(() -> {
                            if (scanning != me) return;
                            stopScan();
                            connectTo(r.getDevice());
                        });
                    }

                    @Override
                    public void onScanFailed(int errorCode) {
                        ScanCallback me = this;
                        main.post(() -> {
                            if (scanning != me) return;
                            stopScan();
                            connectTo(ad.getRemoteDevice(address));
                        });
                    }
                };
                ScanFilter f = new ScanFilter.Builder().setDeviceAddress(address).build();
                ScanSettings set = new ScanSettings.Builder()
                        .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build();
                postState(ST_CONNECTING, "Hledám sklonoměr…");
                sc.startScan(Collections.singletonList(f), set, scanning);
                main.postDelayed(scanTimeout, 8000);
                return;
            }
            connectTo(ad.getRemoteDevice(address));
        } catch (SecurityException e) {
            postState(ST_ERROR, "Chybí oprávnění Bluetooth");
        } catch (IllegalArgumentException e) {
            postState(ST_ERROR, "Neplatná adresa sklonoměru");
        }
    }

    private final Runnable scanTimeout = this::onScanTimeout;

    private void onScanTimeout() {
        if (scanning == null || !running) return;
        stopScan();
        BluetoothManager bm = (BluetoothManager) ctx.getSystemService(Context.BLUETOOTH_SERVICE);
        BluetoothAdapter ad = bm == null ? null : bm.getAdapter();
        if (ad == null) return;
        postState(ST_CONNECTING, "Sklonoměr nenalezen – je zapnutý? Zkouším připojit…");
        try {
            connectTo(ad.getRemoteDevice(address));
        } catch (IllegalArgumentException e) {
            postState(ST_ERROR, "Neplatná adresa sklonoměru");
        }
    }

    private boolean canScan() {
        if (Build.VERSION.SDK_INT >= 31) {
            return ctx.checkSelfPermission(Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED;
        }
        return ctx.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }

    private void stopScan() {
        main.removeCallbacks(scanTimeout);
        ScanCallback cb = scanning;
        BluetoothLeScanner sc = scanner;
        scanning = null;
        scanner = null;
        if (cb != null && sc != null) {
            try {
                sc.stopScan(cb);
            } catch (SecurityException | IllegalStateException ignored) {
            }
        }
    }

    private void connectTo(BluetoothDevice dev) {
        if (!running) return;
        closeGatt();
        try {
            postState(ST_CONNECTING, attempt == 0 ? "Připojuji sklonoměr…" : "Znovu připojuji sklonoměr…");
            gatt = dev.connectGatt(ctx, false, callback, BluetoothDevice.TRANSPORT_LE);
        } catch (SecurityException e) {
            postState(ST_ERROR, "Chybí oprávnění Bluetooth");
        }
    }

    private void retryLater(long ms) {
        if (!running) return;
        main.removeCallbacks(reconnect);
        main.postDelayed(reconnect, ms);
    }

    private void closeGatt() {
        BluetoothGatt g = gatt;
        gatt = null;
        if (g != null) {
            try {
                g.disconnect();
                g.close();
            } catch (SecurityException ignored) {
            }
        }
    }

    private final BluetoothGattCallback callback = new BluetoothGattCallback() {
        @Override
        public void onConnectionStateChange(BluetoothGatt g, int status, int newState) {
            main.post(() -> {
                if (!running || g != gatt) {
                    try {
                        g.close();
                    } catch (SecurityException ignored) {
                    }
                    return;
                }
                if (newState == BluetoothProfile.STATE_CONNECTED) {
                    postState(ST_CONNECTING, "Načítám služby sklonoměru…");
                    // Malá prodleva: některé moduly po připojení chvíli nereagují.
                    main.postDelayed(() -> {
                        if (running && g == gatt) {
                            try {
                                if (!g.discoverServices()) failed("Sklonoměr neodpovídá");
                            } catch (SecurityException e) {
                                postState(ST_ERROR, "Chybí oprávnění Bluetooth");
                            }
                        }
                    }, 300);
                } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                    failed(status == 0 ? "Sklonoměr odpojen" : "Spojení se nepodařilo (" + status + ")");
                }
            });
        }

        @Override
        public void onServicesDiscovered(BluetoothGatt g, int status) {
            main.post(() -> {
                if (!running || g != gatt) return;
                if (status != BluetoothGatt.GATT_SUCCESS) {
                    failed("Chyba při čtení služeb (" + status + ")");
                    return;
                }
                subscribe(g);
            });
        }

        @Override
        public void onDescriptorWrite(BluetoothGatt g, BluetoothGattDescriptor d, int status) {
            main.post(() -> {
                if (!running || g != gatt) return;
                if (status == BluetoothGatt.GATT_SUCCESS) {
                    attempt = 0;
                    postState(ST_RUNNING, "Sklonoměr připojen");
                } else {
                    failed("Sklonoměr odmítl posílat data (" + status + ")");
                }
            });
        }

        @Override
        public void onCharacteristicChanged(BluetoothGatt g, BluetoothGattCharacteristic ch, byte[] value) {
            onData(value);
        }

        @Override
        @SuppressWarnings("deprecation")
        public void onCharacteristicChanged(BluetoothGatt g, BluetoothGattCharacteristic ch) {
            // Do Androidu 12 přichází jen tato varianta; od 13 ta s hodnotou.
            if (Build.VERSION.SDK_INT < 33) onData(ch.getValue());
        }
    };

    private void onData(byte[] value) {
        if (value == null || value.length == 0) return;
        final byte[] copy = value.clone();
        main.post(() -> {
            SlopeDecoder d = decoder;
            if (!running || d == null) return;
            d.feed(copy, sink);
            // Hodnota bez konce řádku: zpracovat, když nic dalšího nepřijde.
            main.removeCallbacks(flush);
            main.postDelayed(flush, 150);
        });
    }

    private void failed(String why) {
        closeGatt();
        if (!running) return;
        attempt++;
        postState(ST_CONNECTING, why + " – zkouším znovu");
        retryLater(Math.min(10000, 1500L * attempt));
    }

    @SuppressWarnings("deprecation")
    private void subscribe(BluetoothGatt g) {
        BluetoothGattCharacteristic ch = null;
        int proto = protocol;
        BluetoothGattService s;
        if ((s = g.getService(WIT_SERVICE)) != null && s.getCharacteristic(WIT_NOTIFY) != null) {
            ch = s.getCharacteristic(WIT_NOTIFY);
            if (proto == SlopeDecoder.AUTO) proto = SlopeDecoder.WIT;
        } else if ((s = g.getService(NUS_SERVICE)) != null && s.getCharacteristic(NUS_TX) != null) {
            ch = s.getCharacteristic(NUS_TX);
        } else if ((s = g.getService(HM10_SERVICE)) != null && s.getCharacteristic(HM10_CHAR) != null) {
            ch = s.getCharacteristic(HM10_CHAR);
        } else {
            for (BluetoothGattService sv : g.getServices()) {
                if (isStandard(sv.getUuid())) continue;
                for (BluetoothGattCharacteristic c : sv.getCharacteristics()) {
                    int pr = c.getProperties();
                    if ((pr & (BluetoothGattCharacteristic.PROPERTY_NOTIFY
                            | BluetoothGattCharacteristic.PROPERTY_INDICATE)) != 0) {
                        ch = c;
                        break;
                    }
                }
                if (ch != null) break;
            }
        }
        if (ch == null) {
            running = false; // nemá smysl se připojovat pořád dokola
            closeGatt();
            listener.onState(ST_ERROR, "Zařízení neposílá data (neznámý sklonoměr)");
            return;
        }
        SlopeDecoder d = new SlopeDecoder(proto);
        d.witAxis = witAxis;
        d.plainDegrees = plainDegrees;
        decoder = d;
        try {
            g.setCharacteristicNotification(ch, true);
            BluetoothGattDescriptor desc = ch.getDescriptor(CCCD);
            if (desc == null) {
                // Bez deskriptoru notifikace někdy chodí i tak.
                attempt = 0;
                postState(ST_RUNNING, "Sklonoměr připojen");
                return;
            }
            boolean indicate = (ch.getProperties() & BluetoothGattCharacteristic.PROPERTY_NOTIFY) == 0;
            byte[] val = indicate ? BluetoothGattDescriptor.ENABLE_INDICATION_VALUE
                    : BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE;
            boolean ok;
            if (Build.VERSION.SDK_INT >= 33) {
                ok = g.writeDescriptor(desc, val) == android.bluetooth.BluetoothStatusCodes.SUCCESS;
            } else {
                desc.setValue(val);
                ok = g.writeDescriptor(desc);
            }
            if (!ok) failed("Nelze zapnout odesílání dat");
        } catch (SecurityException e) {
            postState(ST_ERROR, "Chybí oprávnění Bluetooth");
        }
    }

    private static boolean isStandard(UUID u) {
        String s = u.toString();
        // 0x1800 Generic Access, 0x1801 Generic Attribute, 0x180A Device Info, 0x180F Battery
        return s.startsWith("00001800-") || s.startsWith("00001801-") || s.startsWith("0000180a-")
                || s.startsWith("0000180f-");
    }
}
