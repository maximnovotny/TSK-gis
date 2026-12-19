package cz.pudorys;

import android.annotation.SuppressLint;
import android.app.AlertDialog;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothManager;
import android.bluetooth.le.BluetoothLeScanner;
import android.bluetooth.le.ScanCallback;
import android.bluetooth.le.ScanResult;
import android.bluetooth.le.ScanSettings;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelUuid;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Výběr dálkoměru: ukázka, spárovaná DISTA s klasickým Bluetooth (D8) a DISTA s Bluetooth Smart
 * nalezená v okolí. Vybrané se uloží a hned připojí.
 */
@SuppressLint("MissingPermission") // oprávnění se ověřují v hasBt() a před otevřením
final class DistoPicker {
    private DistoPicker() {}

    static void open(BaseActivity a, Runnable done) {
        a.withPermissions(BaseActivity.bluetoothPermissions(), () -> show(a, true, done),
                () -> show(a, false, done));
    }

    private static void show(BaseActivity a, boolean permitted, Runnable done) {
        Prefs prefs = new Prefs(a);
        Disto disto = Disto.get(a);
        LinearLayout box = Ui.column(a);
        box.setPadding(0, Ui.dp(a, 4), 0, Ui.dp(a, 8));
        ScrollView sv = new ScrollView(a);
        sv.addView(box);

        AlertDialog[] dlg = new AlertDialog[1];
        Set<String> seen = new HashSet<>();
        Handler h = new Handler(Looper.getMainLooper());

        Pick pick = (type, addr, name) -> {
            prefs.setDisto(type, addr, name);
            disto.reconnect();
            if (dlg[0] != null) dlg[0].dismiss();
            if (done != null) done.run();
        };

        section(box, "Bez přístroje");
        item(box, "Ukázkové DISTO", "Vyzkoušení aplikace: tlačítko ZMĚŘIT „změří“ stěnu",
                prefs.distoType() == Disto.DEMO, true, v -> pick.on(Disto.DEMO, "", ""));
        item(box, "Jen ruční zadávání", "Míry z jiného metru napíšete tlačítkem RUČNĚ",
                prefs.distoType() == Disto.NONE, true, v -> pick.on(Disto.NONE, "", ""));

        BluetoothManager bm = (BluetoothManager) a.getSystemService(Context.BLUETOOTH_SERVICE);
        BluetoothAdapter ad = bm == null ? null : bm.getAdapter();
        boolean enabled = false;
        try {
            enabled = ad != null && ad.isEnabled();
        } catch (SecurityException ignored) {
        }

        section(box, "Spárovaná – DISTO D8, D3a BT, A6 (klasický Bluetooth)");
        LinearLayout paired = Ui.column(a);
        box.addView(paired);
        section(box, "V okolí – DISTO D1, D2, D110, D510, D810, X3, X4 (Bluetooth Smart)");
        LinearLayout nearby = Ui.column(a);
        box.addView(nearby);
        TextView scanStatus = note(nearby, "");

        TextView hint = Ui.text(a, "DISTO D8: v menu přístroje zapněte Bluetooth (symbol ✱ na displeji). "
                + "V telefonu Nastavení → Bluetooth → Spárovat nové zařízení → „DISTO…“. "
                + "Když se ptá na PIN, bývá 0000. Pak se vraťte sem a DISTO vyberte. "
                + "Měřte tlačítkem DIST a míru pošlete tlačítkem Bluetooth (u D8 vpravo nahoře). "
                + "Když něco nejde, pošlete Záznam komunikace.", 13, a.getColor(R.color.ink2), false);
        hint.setPadding(Ui.dp(a, 22), Ui.dp(a, 14), Ui.dp(a, 22), 0);
        box.addView(hint);

        ScanCallback[] cb = new ScanCallback[1];
        BluetoothLeScanner[] scanner = new BluetoothLeScanner[1];
        Runnable stop = () -> {
            if (scanner[0] != null && cb[0] != null) {
                try {
                    scanner[0].stopScan(cb[0]);
                } catch (RuntimeException ignored) {
                }
            }
            scanner[0] = null;
        };

        if (ad == null) {
            note(paired, "Telefon nemá Bluetooth.");
            scanStatus.setText("–");
        } else if (!permitted || !hasBt(a)) {
            note(paired, "Aplikace nemá oprávnění „Zařízení v okolí“. Povolte ho v nastavení aplikace.");
            scanStatus.setText("–");
        } else if (!enabled) {
            note(paired, "Bluetooth je vypnutý. Zapněte ho a otevřete výběr znovu.");
            scanStatus.setText("–");
            try {
                a.startActivity(new Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE));
            } catch (RuntimeException ignored) {
            }
        } else {
            // Spárovaná: DISTA nahoru, zařízení jen s Bluetooth Smart vynechat.
            List<BluetoothDevice> list = new ArrayList<>();
            try {
                list.addAll(ad.getBondedDevices());
            } catch (SecurityException ignored) {
            }
            list.sort((x, y) -> {
                boolean dx = isDisto(name(x)), dy = isDisto(name(y));
                if (dx != dy) return dx ? -1 : 1;
                return name(x).compareToIgnoreCase(name(y));
            });
            int shown = 0;
            for (BluetoothDevice d : list) {
                int t;
                try {
                    t = d.getType();
                } catch (SecurityException e) {
                    t = BluetoothDevice.DEVICE_TYPE_UNKNOWN;
                }
                if (t == BluetoothDevice.DEVICE_TYPE_LE) continue;
                String n = name(d);
                boolean sel = prefs.distoType() == Disto.SPP && d.getAddress().equals(prefs.distoAddress());
                item(paired, n.isEmpty() ? d.getAddress() : n, isDisto(n) ? "DISTO · " + d.getAddress() : d.getAddress(),
                        sel, isDisto(n), v -> pick.on(Disto.SPP, d.getAddress(), n));
                shown++;
            }
            if (shown == 0) note(paired, "Žádné spárované zařízení. Spárujte DISTO D8 v nastavení Bluetooth.");

            // Bluetooth Smart: hledání 15 s.
            scanner[0] = ad.getBluetoothLeScanner();
            if (scanner[0] == null) {
                scanStatus.setText("Bluetooth Smart není k dispozici.");
            } else {
                scanStatus.setText("Hledám… zapněte na DISTU Bluetooth.");
                cb[0] = new ScanCallback() {
                    @Override
                    public void onScanResult(int type, ScanResult r) {
                        String addr = r.getDevice().getAddress();
                        String n = r.getScanRecord() == null ? null : r.getScanRecord().getDeviceName();
                        boolean svc = false;
                        if (r.getScanRecord() != null && r.getScanRecord().getServiceUuids() != null) {
                            for (ParcelUuid u : r.getScanRecord().getServiceUuids()) {
                                if (u.getUuid().equals(Disto.BLE_SERVICE)) svc = true;
                            }
                        }
                        if (n == null || n.isEmpty() || seen.contains(addr)) return;
                        boolean disto = svc || isDisto(n);
                        if (!disto && seen.size() > 12) return;
                        seen.add(addr);
                        boolean sel = prefs.distoType() == Disto.BLE && addr.equals(prefs.distoAddress());
                        View row = item(nearby, n, (disto ? "DISTO · " : "") + addr + " · " + r.getRssi() + " dBm",
                                sel, disto, v -> {
                                    stop.run();
                                    pick.on(Disto.BLE, addr, n);
                                });
                        if (disto) {
                            nearby.removeView(row);
                            nearby.addView(row, 1);
                        }
                        scanStatus.setText("Hledám… vyberte DISTO.");
                    }

                    @Override
                    public void onScanFailed(int code) {
                        scanStatus.setText("Hledání selhalo (" + code + "). Vypněte a zapněte Bluetooth.");
                    }
                };
                try {
                    scanner[0].startScan(null, new ScanSettings.Builder()
                            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build(), cb[0]);
                    h.postDelayed(() -> {
                        stop.run();
                        scanStatus.setText(seen.isEmpty() ? "Nic nenalezeno. DISTO D8 je v seznamu výše (spárované)."
                                : "Hledání skončilo.");
                    }, 15000);
                } catch (RuntimeException e) {
                    scanStatus.setText("Hledání nelze spustit: " + e.getMessage());
                    scanner[0] = null;
                }
            }
        }

        dlg[0] = Ui.dialog(a)
                .setTitle("Dálkoměr")
                .setView(sv)
                .setNegativeButton("Zavřít", null)
                .setPositiveButton("Záznam", (d, w) -> showLog(a))
                .setNeutralButton("Spárovat nové…", (d, w) -> {
                    try {
                        a.startActivity(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS));
                    } catch (ActivityNotFoundException ignored) {
                    }
                })
                .create();
        dlg[0].setOnDismissListener(d -> {
            h.removeCallbacksAndMessages(null);
            stop.run();
        });
        dlg[0].show();
    }

    private interface Pick {
        void on(int type, String addr, String name);
    }

    private static boolean hasBt(Context c) {
        for (String p : BaseActivity.bluetoothPermissions()) {
            if (c.checkSelfPermission(p) != PackageManager.PERMISSION_GRANTED) return false;
        }
        return true;
    }

    static boolean isDisto(String name) {
        return name != null && name.toUpperCase(Locale.ROOT).contains("DISTO");
    }

    private static String name(BluetoothDevice d) {
        try {
            String n = d.getName();
            return n == null ? "" : n;
        } catch (SecurityException e) {
            return "";
        }
    }

    private static void section(LinearLayout box, String s) {
        Context c = box.getContext();
        TextView t = Ui.caps(c, s);
        t.setPadding(Ui.dp(c, 22), Ui.dp(c, 16), Ui.dp(c, 22), Ui.dp(c, 4));
        box.addView(t);
    }

    /** Záznam komunikace s dálkoměrem: co se poslalo a co DISTO odpovědělo. Jde sdílet. */
    static void showLog(android.app.Activity a) {
        Disto d = Disto.get(a);
        String text = d.logText();
        TextView t = Ui.text(a, text.isEmpty() ? "Zatím prázdný. Připojte DISTO a zkuste měřit." : text, 12,
                a.getColor(R.color.ink), false);
        t.setTypeface(android.graphics.Typeface.MONOSPACE);
        t.setTextIsSelectable(true);
        int p = Ui.dp(a, 20);
        t.setPadding(p, Ui.dp(a, 8), p, Ui.dp(a, 8));
        ScrollView sv = new ScrollView(a);
        sv.addView(t);
        sv.post(() -> sv.fullScroll(View.FOCUS_DOWN));
        Ui.dialog(a).setTitle("Záznam komunikace")
                .setView(sv)
                .setPositiveButton("Sdílet", (x, w) -> {
                    String v;
                    try {
                        v = a.getPackageManager().getPackageInfo(a.getPackageName(), 0).versionName;
                    } catch (PackageManager.NameNotFoundException e) {
                        v = "";
                    }
                    Intent i = new Intent(Intent.ACTION_SEND).setType("text/plain")
                            .putExtra(Intent.EXTRA_SUBJECT, "Půdorys – záznam DISTA")
                            .putExtra(Intent.EXTRA_TEXT, "Půdorys " + v + " · " + d.name() + "\n\n" + d.logText());
                    try {
                        a.startActivity(Intent.createChooser(i, "Poslat záznam"));
                    } catch (ActivityNotFoundException e) {
                        Ui.toast(a, "Není aplikace, která by text přijala");
                    }
                })
                .setNeutralButton("Smazat", (x, w) -> d.clearLog())
                .setNegativeButton("Zavřít", null).show();
    }

    private static TextView note(LinearLayout box, String s) {
        Context c = box.getContext();
        TextView t = Ui.text(c, s, 14, c.getColor(R.color.ink3), false);
        t.setPadding(Ui.dp(c, 22), Ui.dp(c, 6), Ui.dp(c, 22), Ui.dp(c, 6));
        box.addView(t);
        return t;
    }

    private static View item(LinearLayout box, String title, String sub, boolean selected, boolean strong,
                             View.OnClickListener l) {
        Context c = box.getContext();
        LinearLayout r = Ui.row(c);
        r.setPadding(Ui.dp(c, 22), Ui.dp(c, 10), Ui.dp(c, 16), Ui.dp(c, 10));
        r.setBackgroundResource(R.drawable.btn_light_flat);
        r.setMinimumHeight(Ui.dp(c, 56));
        ImageView ic = new ImageView(c);
        ic.setImageResource(R.drawable.ic_laser);
        ic.setColorFilter(c.getColor(strong ? R.color.accent : R.color.ink3));
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(Ui.dp(c, 24), Ui.dp(c, 24));
        ilp.setMargins(0, 0, Ui.dp(c, 16), 0);
        r.addView(ic, ilp);
        LinearLayout texts = Ui.column(c);
        TextView t = Ui.text(c, title, 17, c.getColor(R.color.ink), true);
        TextView s = Ui.text(c, sub, 13, c.getColor(R.color.ink2), false);
        texts.addView(t);
        texts.addView(s);
        r.addView(texts, new LinearLayout.LayoutParams(0, -2, 1));
        if (selected) {
            ImageView ok = new ImageView(c);
            ok.setImageResource(R.drawable.ic_check);
            ok.setColorFilter(c.getColor(R.color.green));
            r.addView(ok, new LinearLayout.LayoutParams(Ui.dp(c, 24), Ui.dp(c, 24)));
        }
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setOnClickListener(l);
        box.addView(r);
        return r;
    }

    /** Text pro stavový štítek: tečka a krátký stav. */
    static int stateColor(Context c, Disto d) {
        if (d.type() == Disto.NONE) return c.getColor(R.color.ink3);
        switch (d.state) {
            case Disto.READY: return c.getColor(R.color.green);
            case Disto.CONNECTING: return c.getColor(R.color.amber);
            case Disto.ERROR: return c.getColor(R.color.red);
            default: return c.getColor(R.color.ink3);
        }
    }
}
