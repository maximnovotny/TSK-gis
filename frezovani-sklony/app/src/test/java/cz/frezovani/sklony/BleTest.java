package cz.frezovani.sklony;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.Manifest;
import android.app.Application;
import android.bluetooth.BluetoothGatt;
import android.bluetooth.BluetoothGattCallback;
import android.bluetooth.BluetoothGattCharacteristic;
import android.bluetooth.BluetoothGattDescriptor;
import android.bluetooth.BluetoothGattService;
import android.bluetooth.BluetoothManager;
import android.os.Looper;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Bluetooth LE sklonoměr přes simulovaný GATT: WitMotion i textový Nordic UART. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 32)
public class BleTest {
    private static final String ADDR = "C4:5B:BE:12:34:56";

    private final List<Double> angles = new ArrayList<>();
    private final List<String> states = new ArrayList<>();
    private int buttons;

    private final SlopeSource.Listener listener = new SlopeSource.Listener() {
        @Override public void onAngle(double degrees) { angles.add(degrees); }
        @Override public void onButton() { buttons++; }
        @Override public void onState(int state, String text) { states.add(state + ":" + text); }
        @Override public void onDetail(String detail) { }
    };

    private static void idle(long ms) {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms));
    }

    private BluetoothGatt connect(BleSource src, UUID service, UUID charUuid) throws Exception {
        Application app = RuntimeEnvironment.getApplication();
        shadowOf(app).grantPermissions(Manifest.permission.BLUETOOTH_CONNECT);
        BluetoothManager bm = app.getSystemService(BluetoothManager.class);
        shadowOf(bm.getAdapter()).setEnabled(true);
        src.start();
        idle(100);
        Field f = BleSource.class.getDeclaredField("gatt");
        f.setAccessible(true);
        BluetoothGatt gatt = (BluetoothGatt) f.get(src);
        assertNotNull("má se připojovat", gatt);
        BluetoothGattService svc = new BluetoothGattService(service, BluetoothGattService.SERVICE_TYPE_PRIMARY);
        BluetoothGattCharacteristic ch = new BluetoothGattCharacteristic(charUuid,
                BluetoothGattCharacteristic.PROPERTY_NOTIFY, BluetoothGattCharacteristic.PERMISSION_READ);
        ch.addDescriptor(new BluetoothGattDescriptor(BleSource.CCCD, BluetoothGattDescriptor.PERMISSION_WRITE));
        svc.addCharacteristic(ch);
        shadowOf(gatt).addDiscoverableService(svc);
        shadowOf(gatt).notifyConnection(ADDR);
        idle(1000);
        BluetoothGattCallback cb = shadowOf(gatt).getGattCallback();
        cb.onDescriptorWrite(gatt, ch.getDescriptor(BleSource.CCCD), BluetoothGatt.GATT_SUCCESS);
        idle(50);
        assertTrue("stav: " + states, states.get(states.size() - 1).startsWith(SlopeSource.ST_RUNNING + ":"));
        return gatt;
    }

    @SuppressWarnings("deprecation")
    private static void notifyValue(BluetoothGatt gatt, UUID service, UUID charUuid, byte[] value) {
        BluetoothGattCharacteristic ch = gatt.getService(service).getCharacteristic(charUuid);
        ch.setValue(value);
        shadowOf(gatt).getGattCallback().onCharacteristicChanged(gatt, ch);
    }

    @Test
    public void witMotion() throws Exception {
        BleSource src = new BleSource(RuntimeEnvironment.getApplication(), ADDR, SlopeDecoder.AUTO,
                SlopeDecoder.AXIS_PITCH, false, listener);
        BluetoothGatt gatt = connect(src, BleSource.WIT_SERVICE, BleSource.WIT_NOTIFY);
        for (int i = 0; i < 3; i++) {
            notifyValue(gatt, BleSource.WIT_SERVICE, BleSource.WIT_NOTIFY, LogicTest.wit61(0.5, 1.25));
        }
        idle(50);
        assertTrue("úhly: " + angles, angles.size() >= 2);
        assertEquals(1.25, angles.get(angles.size() - 1), 0.01);
        src.stop();
    }

    @Test
    public void nordicUartText() throws Exception {
        BleSource src = new BleSource(RuntimeEnvironment.getApplication(), ADDR, SlopeDecoder.AUTO,
                SlopeDecoder.AXIS_ROLL, false, listener);
        BluetoothGatt gatt = connect(src, BleSource.NUS_SERVICE, BleSource.NUS_TX);
        // Hodnoty bez konce řádku, každá v samostatné notifikaci (zpracují se po pauze).
        for (String v : new String[]{"S:2.40", "S:2.45", "S:2.50"}) {
            notifyValue(gatt, BleSource.NUS_SERVICE, BleSource.NUS_TX, v.getBytes(StandardCharsets.US_ASCII));
            idle(300);
        }
        notifyValue(gatt, BleSource.NUS_SERVICE, BleSource.NUS_TX, "BTN\n".getBytes(StandardCharsets.US_ASCII));
        idle(300);
        assertEquals(2, angles.size()); // první řádek slouží k rozpoznání formátu
        assertEquals(2.50, Units.degToPct(angles.get(1)), 1e-9);
        assertEquals(1, buttons);
        src.stop();
    }
}
