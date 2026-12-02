package cz.tskgis.rtkfoto.usb;

import android.hardware.usb.UsbConstants;
import android.hardware.usb.UsbDevice;
import android.hardware.usb.UsbDeviceConnection;
import android.hardware.usb.UsbEndpoint;
import android.hardware.usb.UsbInterface;
import android.hardware.usb.UsbManager;
import android.util.Log;

/**
 * Minimal USB CDC-ACM driver. The u-blox ZED-F9P on the SparkFun GPS-RTK2 board
 * exposes a native USB CDC-ACM port, so no vendor bridge chip is involved.
 * Reads NMEA/UBX from the receiver and writes RTCM corrections back to it.
 */
public class CdcAcmSerial {
    private static final String TAG = "CdcAcm";

    private final UsbDevice device;
    private UsbDeviceConnection conn;
    private UsbInterface dataIface, controlIface;
    private UsbEndpoint epIn, epOut;

    public CdcAcmSerial(UsbDevice device) { this.device = device; }

    public boolean open(UsbManager manager) {
        // Locate a data interface (bulk IN + OUT). Prefer the CDC-DATA class (10).
        UsbInterface best = null;
        UsbInterface control = null;
        for (int i = 0; i < device.getInterfaceCount(); i++) {
            UsbInterface iface = device.getInterface(i);
            if (iface.getInterfaceClass() == UsbConstants.USB_CLASS_COMM) { // 0x02
                control = iface;
            }
            UsbEndpoint in = null, out = null;
            for (int e = 0; e < iface.getEndpointCount(); e++) {
                UsbEndpoint ep = iface.getEndpoint(e);
                if (ep.getType() == UsbConstants.USB_ENDPOINT_XFER_BULK) {
                    if (ep.getDirection() == UsbConstants.USB_DIR_IN) in = ep;
                    else out = ep;
                }
            }
            if (in != null && out != null) {
                if (iface.getInterfaceClass() == UsbConstants.USB_CLASS_CDC_DATA /*10*/ || best == null) {
                    best = iface; epIn = in; epOut = out;
                }
            }
        }
        if (best == null || epIn == null || epOut == null) {
            Log.w(TAG, "No bulk data interface found");
            cz.tskgis.rtkfoto.core.Diag.error("USB: rozhraní s bulk IN/OUT nenalezeno (jiný typ převodníku?)");
            return false;
        }
        dataIface = best;
        controlIface = control;

        conn = manager.openDevice(device);
        if (conn == null) {
            Log.w(TAG, "openDevice returned null");
            cz.tskgis.rtkfoto.core.Diag.error("USB: openDevice vrátil null (zařízení zabrané jinou aplikací?)");
            return false;
        }

        if (controlIface != null) conn.claimInterface(controlIface, true);
        if (!conn.claimInterface(dataIface, true)) {
            Log.w(TAG, "claimInterface(data) failed");
            cz.tskgis.rtkfoto.core.Diag.error("USB: claimInterface selhal");
            close();
            return false;
        }

        int ctrlIndex = (controlIface != null) ? controlIface.getId() : dataIface.getId();
        // SET_CONTROL_LINE_STATE: DTR | RTS
        conn.controlTransfer(0x21, 0x22, 0x03, ctrlIndex, null, 0, 2000);
        // SET_LINE_CODING: 38400 8N1 (cosmetic for native USB, harmless)
        byte[] lineCoding = new byte[]{(byte) 0x00, (byte) 0x96, 0x00, 0x00, 0x00, 0x00, 0x08};
        conn.controlTransfer(0x21, 0x20, 0, ctrlIndex, lineCoding, lineCoding.length, 2000);
        Log.i(TAG, "CDC-ACM open OK, in=" + epIn.getAddress() + " out=" + epOut.getAddress());
        return true;
    }

    /** Blocking read into buf; returns bytes read (0 on timeout, <0 on error). */
    public int read(byte[] buf, int timeoutMs) {
        if (conn == null || epIn == null) return -1;
        int n = conn.bulkTransfer(epIn, buf, buf.length, timeoutMs);
        return Math.max(n, 0); // treat timeout (-1) as 0 bytes
    }

    /** Writes all bytes (RTCM / UBX) to the receiver, chunked to the endpoint. */
    public boolean write(byte[] data, int len) {
        if (conn == null || epOut == null) return false;
        int max = epOut.getMaxPacketSize();
        if (max <= 0) max = 64;
        int chunk = Math.max(max, 512);
        int off = 0;
        while (off < len) {
            int n = Math.min(chunk, len - off);
            int sent = conn.bulkTransfer(epOut, data, off, n, 2000);
            if (sent < 0) return false;
            off += (sent == 0 ? n : sent);
        }
        return true;
    }

    public void close() {
        try {
            if (conn != null) {
                if (dataIface != null) conn.releaseInterface(dataIface);
                if (controlIface != null) conn.releaseInterface(controlIface);
                conn.close();
            }
        } catch (Exception ignore) {}
        conn = null;
    }

    public boolean isOpen() { return conn != null; }
    public UsbDevice device() { return device; }
}
