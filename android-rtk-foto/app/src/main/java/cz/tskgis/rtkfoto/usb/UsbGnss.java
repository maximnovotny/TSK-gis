package cz.tskgis.rtkfoto.usb;

import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.hardware.usb.UsbConstants;
import android.hardware.usb.UsbDevice;
import android.hardware.usb.UsbManager;
import android.os.Build;
import android.util.Log;

import androidx.core.content.ContextCompat;

import java.util.Map;

/**
 * Finds the SparkFun / u-blox receiver on USB, asks for permission once,
 * opens it, pumps incoming bytes to a listener and forwards RTCM to the board.
 */
public class UsbGnss {
    private static final String TAG = "UsbGnss";
    private static final String ACTION_PERMISSION = "cz.tskgis.rtkfoto.USB_PERMISSION";
    private static final int VID_UBLOX = 0x1546;

    public interface Listener {
        void onConnected(String name);
        void onDisconnected();
        void onBytes(byte[] data, int len);
    }

    private final Context ctx;
    private final UsbManager manager;
    private final Listener listener;

    private CdcAcmSerial serial;
    private Thread reader;
    private volatile boolean running;
    private boolean receiverRegistered;

    public UsbGnss(Context ctx, Listener listener) {
        this.ctx = ctx.getApplicationContext();
        this.listener = listener;
        this.manager = (UsbManager) this.ctx.getSystemService(Context.USB_SERVICE);
        registerReceivers();
    }

    /** A likely GNSS receiver on the bus, or null. Prefers u-blox; else any CDC/bulk device. */
    public UsbDevice findDevice() {
        if (manager == null) return null;
        Map<String, UsbDevice> list = manager.getDeviceList();
        UsbDevice fallback = null;
        if (list.isEmpty()) cz.tskgis.rtkfoto.core.Diag.log("USB: na sběrnici není žádné zařízení");
        for (UsbDevice d : list.values()) {
            String info = String.format("VID=0x%04X PID=0x%04X %s",
                    d.getVendorId(), d.getProductId(),
                    d.getProductName() != null ? d.getProductName() : "");
            cz.tskgis.rtkfoto.core.Diag.log("USB: nalezeno " + info + " (tříd rozhraní: " + interfaceClasses(d) + ")");
            if (d.getVendorId() == VID_UBLOX) { cz.tskgis.rtkfoto.core.Diag.usbInfo = info; return d; }
            if (hasBulkInterface(d) && fallback == null) fallback = d;
        }
        if (fallback != null) {
            cz.tskgis.rtkfoto.core.Diag.usbInfo = String.format("VID=0x%04X PID=0x%04X %s",
                    fallback.getVendorId(), fallback.getProductId(),
                    fallback.getProductName() != null ? fallback.getProductName() : "");
            cz.tskgis.rtkfoto.core.Diag.log("USB: u-blox nenalezen, zkusím " + cz.tskgis.rtkfoto.core.Diag.usbInfo);
        }
        return fallback;
    }

    private static String interfaceClasses(UsbDevice d) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < d.getInterfaceCount(); i++) {
            if (i > 0) sb.append(',');
            sb.append(d.getInterface(i).getInterfaceClass());
        }
        return sb.toString();
    }

    private static boolean hasBulkInterface(UsbDevice d) {
        for (int i = 0; i < d.getInterfaceCount(); i++) {
            int cls = d.getInterface(i).getInterfaceClass();
            if (cls == UsbConstants.USB_CLASS_CDC_DATA || cls == UsbConstants.USB_CLASS_COMM
                    || cls == UsbConstants.USB_CLASS_VENDOR_SPEC) return true;
        }
        return false;
    }

    public boolean isOpen() { return serial != null && serial.isOpen(); }

    /** Entry point: connect to whatever receiver is attached (requesting permission if needed). */
    public void connect() {
        UsbDevice d = findDevice();
        if (d == null) { Log.i(TAG, "no device"); return; }
        connect(d);
    }

    public void connect(UsbDevice d) {
        if (d == null) { cz.tskgis.rtkfoto.core.Diag.log("USB: žádné zařízení k připojení"); return; }
        if (isOpen()) { cz.tskgis.rtkfoto.core.Diag.log("USB: už je otevřeno"); return; }
        if (manager.hasPermission(d)) {
            cz.tskgis.rtkfoto.core.Diag.log("USB: oprávnění OK, otevírám…");
            openDevice(d);
        } else {
            cz.tskgis.rtkfoto.core.Diag.log("USB: žádám o oprávnění (povolte dialog)…");
            int flags = PendingIntent.FLAG_UPDATE_CURRENT;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) flags |= PendingIntent.FLAG_MUTABLE;
            PendingIntent pi = PendingIntent.getBroadcast(ctx, 0, new Intent(ACTION_PERMISSION).setPackage(ctx.getPackageName()), flags);
            manager.requestPermission(d, pi);
        }
    }

    private void openDevice(UsbDevice d) {
        CdcAcmSerial s = new CdcAcmSerial(d);
        if (!s.open(manager)) {
            Log.w(TAG, "open failed");
            cz.tskgis.rtkfoto.core.Diag.error("USB se nepodařilo otevřít (CDC rozhraní nenalezeno nebo zabráno)");
            return;
        }
        serial = s;
        cz.tskgis.rtkfoto.core.Diag.usbOpen = true;
        cz.tskgis.rtkfoto.core.Diag.log("USB: otevřeno, čtu data z přijímače");
        startReader();
        String name = d.getProductName() != null ? d.getProductName()
                : (d.getVendorId() == VID_UBLOX ? "u-blox ZED-F9P" : "GNSS");
        if (listener != null) listener.onConnected(name);
    }

    private void startReader() {
        running = true;
        reader = new Thread(() -> {
            byte[] buf = new byte[4096];
            while (running && serial != null && serial.isOpen()) {
                int n = serial.read(buf, 200);
                if (n > 0 && listener != null) listener.onBytes(buf, n);
                else if (n < 0) break;
            }
        }, "usb-reader");
        reader.start();
    }

    /** Send RTCM corrections (or UBX config) to the receiver. */
    public boolean write(byte[] data) {
        CdcAcmSerial s = serial;
        return s != null && s.write(data, data.length);
    }

    public void close() {
        running = false;
        CdcAcmSerial s = serial;
        serial = null;
        if (s != null) s.close();
        cz.tskgis.rtkfoto.core.Diag.usbOpen = false;
        cz.tskgis.rtkfoto.core.Diag.log("USB: odpojeno");
        if (listener != null) listener.onDisconnected();
    }

    public void release() {
        close();
        if (receiverRegistered) {
            try { ctx.unregisterReceiver(permissionReceiver); } catch (Exception ignore) {}
            try { ctx.unregisterReceiver(detachReceiver); } catch (Exception ignore) {}
            receiverRegistered = false;
        }
    }

    private void registerReceivers() {
        // Our own permission result: app-internal, not exported.
        ContextCompat.registerReceiver(ctx, permissionReceiver,
                new IntentFilter(ACTION_PERMISSION), ContextCompat.RECEIVER_NOT_EXPORTED);
        // System USB-detach broadcast: must be exported-capable on API 34+.
        ContextCompat.registerReceiver(ctx, detachReceiver,
                new IntentFilter(UsbManager.ACTION_USB_DEVICE_DETACHED), ContextCompat.RECEIVER_EXPORTED);
        receiverRegistered = true;
    }

    private final BroadcastReceiver permissionReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent intent) {
            if (!ACTION_PERMISSION.equals(intent.getAction())) return;
            UsbDevice d = intent.getParcelableExtra(UsbManager.EXTRA_DEVICE);
            boolean granted = intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false);
            if (granted && d != null) { cz.tskgis.rtkfoto.core.Diag.log("USB: oprávnění uděleno"); openDevice(d); }
            else cz.tskgis.rtkfoto.core.Diag.error("USB: oprávnění zamítnuto uživatelem");
        }
    };

    private final BroadcastReceiver detachReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent intent) {
            UsbDevice d = intent.getParcelableExtra(UsbManager.EXTRA_DEVICE);
            if (serial != null && d != null && serial.device() != null
                    && serial.device().getDeviceId() == d.getDeviceId()) {
                close();
            }
        }
    };
}
