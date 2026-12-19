package cz.pudorys;

import android.Manifest;
import android.app.Activity;
import android.content.pm.PackageManager;
import android.os.Build;

import java.util.ArrayList;
import java.util.List;

/** Společný základ obrazovek: žádosti o oprávnění s pokračováním. */
abstract class BaseActivity extends Activity {
    private static final int REQ = 7;
    private Runnable onGranted, onDenied;

    /** Spustí granted, až (nebo pokud už) jsou oprávnění udělena. */
    void withPermissions(String[] perms, Runnable granted, Runnable denied) {
        List<String> missing = new ArrayList<>();
        for (String p : perms) if (checkSelfPermission(p) != PackageManager.PERMISSION_GRANTED) missing.add(p);
        if (missing.isEmpty()) {
            granted.run();
            return;
        }
        onGranted = granted;
        onDenied = denied;
        requestPermissions(missing.toArray(new String[0]), REQ);
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] results) {
        super.onRequestPermissionsResult(code, perms, results);
        if (code != REQ) return;
        boolean ok = results.length > 0;
        for (int r : results) if (r != PackageManager.PERMISSION_GRANTED) ok = false;
        Runnable g = onGranted, d = onDenied;
        onGranted = null;
        onDenied = null;
        if (ok && g != null) g.run();
        else if (!ok && d != null) d.run();
    }

    /** Oprávnění pro Bluetooth: na Androidu 12+ „Zařízení v okolí“, dřív poloha kvůli hledání BLE. */
    static String[] bluetoothPermissions() {
        if (Build.VERSION.SDK_INT >= 31) {
            return new String[]{Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_SCAN};
        }
        return new String[]{Manifest.permission.ACCESS_FINE_LOCATION};
    }
}
