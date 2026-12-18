package cz.frezovani.sklony;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothManager;
import android.bluetooth.le.BluetoothLeScanner;
import android.bluetooth.le.ScanCallback;
import android.bluetooth.le.ScanResult;
import android.bluetooth.le.ScanSettings;
import android.content.Context;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Výběr sklonoměru: pro Bluetooth LE vyhledávání okolních zařízení,
 * pro klasický Bluetooth seznam spárovaných zařízení.
 */
@SuppressLint("MissingPermission") // oprávnění vyžádá SettingsActivity před otevřením
final class DevicePicker {
    interface Done {
        void onPicked(String address, String name);
    }

    private static final class Dev {
        String address;
        String name;
        int rssi;

        @Override
        public String toString() {
            String n = name == null || name.isEmpty() ? "(bez názvu)" : name;
            return n + "\n" + address + (rssi != 0 ? "  ·  signál " + rssi + " dBm" : "");
        }
    }

    private DevicePicker() {}

    static void show(Activity a, boolean ble, Done done) {
        BluetoothManager bm = (BluetoothManager) a.getSystemService(Context.BLUETOOTH_SERVICE);
        BluetoothAdapter ad = bm == null ? null : bm.getAdapter();
        if (ad == null) {
            Ui.toast(a, "Telefon nemá Bluetooth");
            return;
        }
        try {
            if (!ad.isEnabled()) {
                Ui.toast(a, "Zapněte Bluetooth a zkuste to znovu");
                a.startActivity(new Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE));
                return;
            }
        } catch (SecurityException | android.content.ActivityNotFoundException e) {
            Ui.toast(a, "Zapněte Bluetooth a zkuste to znovu");
            return;
        }
        List<Dev> devs = new ArrayList<>();
        ArrayAdapter<Dev> adapter = new ArrayAdapter<Dev>(a, android.R.layout.simple_list_item_1, devs) {
            @Override
            public View getView(int pos, View v, ViewGroup parent) {
                View out = super.getView(pos, v, parent);
                ((TextView) out).setTextSize(15);
                return out;
            }
        };
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        TextView status = new TextView(a);
        int p = Ui.dp(a, 20);
        status.setPadding(p, Ui.dp(a, 8), p, Ui.dp(a, 8));
        box.addView(status);
        ListView list = new ListView(a);
        list.setAdapter(adapter);
        box.addView(list, new LinearLayout.LayoutParams(-1, Ui.dp(a, 320)));

        Handler h = new Handler(Looper.getMainLooper());
        BluetoothLeScanner[] scanner = new BluetoothLeScanner[1];
        ScanCallback cb = new ScanCallback() {
            @Override
            public void onScanResult(int type, ScanResult r) {
                String addr = r.getDevice().getAddress();
                String name = r.getScanRecord() != null ? r.getScanRecord().getDeviceName() : null;
                Dev found = null;
                for (Dev d : devs) if (d.address.equals(addr)) found = d;
                if (found == null) {
                    found = new Dev();
                    found.address = addr;
                    devs.add(found);
                }
                if (name != null && !name.isEmpty()) found.name = name;
                found.rssi = r.getRssi();
                // Pojmenovaná a silnější zařízení nahoru.
                Collections.sort(devs, (x, y) -> {
                    boolean nx = x.name != null && !x.name.isEmpty(), ny = y.name != null && !y.name.isEmpty();
                    if (nx != ny) return nx ? -1 : 1;
                    return Integer.compare(y.rssi, x.rssi);
                });
                adapter.notifyDataSetChanged();
            }

            @Override
            public void onScanFailed(int errorCode) {
                status.setText("Hledání selhalo (" + errorCode + "). Vypněte a zapněte Bluetooth.");
            }
        };
        Runnable stopScan = () -> {
            if (scanner[0] != null) {
                try {
                    scanner[0].stopScan(cb);
                } catch (SecurityException | IllegalStateException ignored) {
                }
                scanner[0] = null;
                status.setText(devs.isEmpty()
                        ? "Nic nenalezeno. Je sklonoměr zapnutý? Na starších Androidech musí být zapnutá i poloha."
                        : "Hledání skončilo. Vyberte sklonoměr.");
            }
        };

        AlertDialog.Builder b = Ui.dialog(a)
                .setTitle(ble ? "Sklonoměr Bluetooth LE" : "Spárované zařízení (SPP)")
                .setView(box)
                .setNegativeButton("Zrušit", null);
        if (!ble) {
            b.setNeutralButton("Spárovat nové…", (d, w) -> {
                try {
                    a.startActivity(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS));
                } catch (android.content.ActivityNotFoundException ignored) {
                }
            });
        }
        AlertDialog dialog = b.create();
        list.setOnItemClickListener((parent, view, pos, id) -> {
            Dev d = devs.get(pos);
            dialog.dismiss();
            done.onPicked(d.address, d.name == null ? "" : d.name);
        });
        dialog.setOnDismissListener(x -> {
            h.removeCallbacks(stopScan);
            stopScan.run();
        });

        try {
            if (ble) {
                scanner[0] = ad.getBluetoothLeScanner();
                if (scanner[0] == null) {
                    status.setText("Bluetooth LE není k dispozici");
                } else {
                    status.setText("Hledám… Zapněte sklonoměr a držte ho u telefonu.");
                    ScanSettings set = new ScanSettings.Builder()
                            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build();
                    scanner[0].startScan(null, set, cb);
                    h.postDelayed(stopScan, 15000);
                }
            } else {
                Set<BluetoothDevice> bonded = ad.getBondedDevices();
                for (BluetoothDevice dev : bonded) {
                    if (dev.getType() == BluetoothDevice.DEVICE_TYPE_LE) continue;
                    Dev d = new Dev();
                    d.address = dev.getAddress();
                    d.name = dev.getName();
                    devs.add(d);
                }
                Collections.sort(devs, (x, y) -> String.valueOf(x.name).toLowerCase(Locale.ROOT)
                        .compareTo(String.valueOf(y.name).toLowerCase(Locale.ROOT)));
                status.setText(devs.isEmpty()
                        ? "Žádné spárované zařízení. Spárujte modul (např. HC-05, PIN 1234) v nastavení Bluetooth."
                        : "Vyberte spárovaný sklonoměr:");
            }
        } catch (SecurityException e) {
            status.setText("Chybí oprávnění Bluetooth");
        }
        dialog.show();
    }
}
