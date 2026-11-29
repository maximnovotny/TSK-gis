package cz.tskgis.rtkfoto;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.hardware.usb.UsbDevice;
import android.hardware.usb.UsbManager;
import android.os.Bundle;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;

import com.google.android.material.bottomnavigation.BottomNavigationView;

import cz.tskgis.rtkfoto.core.Rtk;
import cz.tskgis.rtkfoto.ui.MapFragment;
import cz.tskgis.rtkfoto.ui.PointsFragment;
import cz.tskgis.rtkfoto.ui.ProjectsFragment;
import cz.tskgis.rtkfoto.ui.SettingsFragment;

public class MainActivity extends AppCompatActivity {

    private static final int REQ_PERMS = 101;

    private final MapFragment mapFragment = new MapFragment();
    private final PointsFragment pointsFragment = new PointsFragment();
    private final ProjectsFragment projectsFragment = new ProjectsFragment();
    private final SettingsFragment settingsFragment = new SettingsFragment();
    private Fragment current;

    private BottomNavigationView nav;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        nav = findViewById(R.id.bottom_nav);
        FragmentManager fm = getSupportFragmentManager();
        fm.beginTransaction()
                .add(R.id.container, settingsFragment, "settings").hide(settingsFragment)
                .add(R.id.container, projectsFragment, "projects").hide(projectsFragment)
                .add(R.id.container, pointsFragment, "points").hide(pointsFragment)
                .add(R.id.container, mapFragment, "map")
                .commit();
        current = mapFragment;

        nav.setOnItemSelectedListener(item -> {
            int id = item.getItemId();
            if (id == R.id.nav_map) show(mapFragment);
            else if (id == R.id.nav_points) show(pointsFragment);
            else if (id == R.id.nav_projects) show(projectsFragment);
            else if (id == R.id.nav_settings) show(settingsFragment);
            return true;
        });

        requestRuntimePermissions();
        handleUsbIntent(getIntent());
        maybeAutoConnect();
    }

    private void show(Fragment f) {
        if (f == current) return;
        getSupportFragmentManager().beginTransaction().hide(current).show(f).commit();
        current = f;
        if (f instanceof PointsFragment) ((PointsFragment) f).refresh();
        if (f instanceof ProjectsFragment) ((ProjectsFragment) f).refresh();
    }

    /** Lets fragments jump to another tab (e.g. the setup banner → Settings). */
    public void selectTab(int menuId) {
        nav.setSelectedItemId(menuId);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleUsbIntent(intent);
    }

    private void handleUsbIntent(Intent intent) {
        if (intent == null) return;
        if (UsbManager.ACTION_USB_DEVICE_ATTACHED.equals(intent.getAction())) {
            UsbDevice d = intent.getParcelableExtra(UsbManager.EXTRA_DEVICE);
            if (d != null) Rtk.get(this).connectUsb(d);
        }
    }

    private void maybeAutoConnect() {
        Rtk rtk = Rtk.get(this);
        if (!rtk.isUsbConnected() && rtk.hasReceiverAttached()) {
            rtk.connectUsb();
        }
    }

    private void requestRuntimePermissions() {
        String[] perms = {
                Manifest.permission.CAMERA,
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
        };
        boolean need = false;
        for (String p : perms) {
            if (ContextCompat.checkSelfPermission(this, p) != PackageManager.PERMISSION_GRANTED) need = true;
        }
        if (need) ActivityCompat.requestPermissions(this, perms, REQ_PERMS);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_PERMS) {
            for (int i = 0; i < permissions.length; i++) {
                if (permissions[i].equals(Manifest.permission.ACCESS_FINE_LOCATION)
                        && i < grantResults.length && grantResults[i] == PackageManager.PERMISSION_GRANTED) {
                    Rtk.get(this).onLocationPermissionGranted();
                }
            }
        }
    }
}
