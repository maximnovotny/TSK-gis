package cz.tskgis.rtkfoto.ui;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import java.util.ArrayList;
import java.util.List;

import cz.tskgis.rtkfoto.MainActivity;
import cz.tskgis.rtkfoto.R;
import cz.tskgis.rtkfoto.core.AccuracyFormat;
import cz.tskgis.rtkfoto.core.GnssState;
import cz.tskgis.rtkfoto.core.Rtk;
import cz.tskgis.rtkfoto.data.MeasuredPoint;
import cz.tskgis.rtkfoto.map.TileMapView;

public class MapFragment extends Fragment {

    private TileMapView map;
    private LinearLayout accPill, statusChip, setupBanner;
    private ImageView statusIcon, accIcon;
    private TextView statusText, projectName, accTitle, accSub;
    private Rtk rtk;

    @Nullable @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle s) {
        return inflater.inflate(R.layout.fragment_map, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View v, @Nullable Bundle s) {
        rtk = Rtk.get(requireContext());
        map = v.findViewById(R.id.map);
        accPill = v.findViewById(R.id.accuracy_pill);
        statusChip = v.findViewById(R.id.status_chip);
        setupBanner = v.findViewById(R.id.setup_banner);
        statusIcon = v.findViewById(R.id.status_icon);
        accIcon = v.findViewById(R.id.acc_icon);
        statusText = v.findViewById(R.id.status_text);
        projectName = v.findViewById(R.id.project_name);
        accTitle = v.findViewById(R.id.acc_title);
        accSub = v.findViewById(R.id.acc_subtitle);

        map.setSatellite(rtk.prefs().satellite());

        v.findViewById(R.id.btn_locate).setOnClickListener(x -> map.centerOnMe());
        v.findViewById(R.id.btn_zoom_in).setOnClickListener(x -> map.zoomBy(1));
        v.findViewById(R.id.btn_zoom_out).setOnClickListener(x -> map.zoomBy(-1));
        v.findViewById(R.id.btn_layers).setOnClickListener(x -> {
            boolean sat = !map.isSatellite();
            map.setSatellite(sat);
            rtk.prefs().setSatellite(sat);
        });
        v.findViewById(R.id.btn_shutter).setOnClickListener(x ->
                startActivity(new Intent(requireContext(), CaptureActivity.class)));
        v.findViewById(R.id.setup_open).setOnClickListener(x -> {
            if (getActivity() instanceof MainActivity)
                ((MainActivity) getActivity()).selectTab(R.id.nav_settings);
        });

        rtk.state().observe(getViewLifecycleOwner(), this::render);
    }

    @Override
    public void onResume() {
        super.onResume();
        if (rtk != null) {
            map.setSatellite(rtk.prefs().satellite());
            loadPins();
            setupBanner.setVisibility(rtk.prefs().isConfigured() ? View.GONE : View.VISIBLE);
            projectName.setText(projectLabel());
        }
    }

    private String projectLabel() {
        String p = rtk.prefs().activeProject();
        return (p == null || p.isEmpty()) ? getString(R.string.no_project) : p;
    }

    private void loadPins() {
        String project = rtk.prefs().activeProject();
        List<TileMapView.Pin> pins = new ArrayList<>();
        if (project != null && !project.isEmpty()) {
            for (MeasuredPoint m : rtk.store().loadPoints(project)) {
                TileMapView.Pin pin = new TileMapView.Pin();
                pin.lat = m.lat; pin.lon = m.lon; pin.label = m.name;
                pins.add(pin);
            }
        }
        map.setPins(pins);
    }

    private void render(GnssState st) {
        if (!isAdded()) return;
        // status chip
        boolean usb = st.usbConnected;
        statusText.setText(usb ? getString(R.string.sparkfun_connected) : getString(R.string.sparkfun_disconnected));
        statusIcon.setImageResource(R.drawable.ic_usb);
        statusIcon.setImageTintList(ColorStateList.valueOf(
                ContextCompat.getColor(requireContext(), usb ? R.color.acc_fixed : R.color.text_secondary)));

        // accuracy pill
        AccuracyFormat.Display d = AccuracyFormat.of(st);
        int color = ContextCompat.getColor(requireContext(), d.colorRes);
        accPill.setBackgroundTintList(ColorStateList.valueOf(color));
        accTitle.setText(d.title);
        accSub.setText(d.subtitle);

        projectName.setText(projectLabel());

        // map
        if (st.hasPosition) {
            map.setMyLocation(st.lat, st.lon, st.hAccM, color);
        }
    }
}
