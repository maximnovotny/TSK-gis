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
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.Fragment;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.util.ArrayList;
import java.util.List;

import cz.tskgis.rtkfoto.R;
import cz.tskgis.rtkfoto.core.AccuracyFormat;
import cz.tskgis.rtkfoto.core.GnssState;
import cz.tskgis.rtkfoto.core.Rtk;

public class MapFragment extends Fragment {

    private cz.tskgis.rtkfoto.map.TileMapView map;
    private LinearLayout accPill, statusChip, projectChip, setupBanner, toolbar;
    private ImageView statusIcon, accIcon;
    private TextView statusText, projectName, accTitle, accSub;
    private View shutter;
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
        projectChip = v.findViewById(R.id.project_chip);
        toolbar = v.findViewById(R.id.toolbar);
        setupBanner = v.findViewById(R.id.setup_banner);
        statusIcon = v.findViewById(R.id.status_icon);
        accIcon = v.findViewById(R.id.acc_icon);
        statusText = v.findViewById(R.id.status_text);
        projectName = v.findViewById(R.id.project_name);
        accTitle = v.findViewById(R.id.acc_title);
        accSub = v.findViewById(R.id.acc_subtitle);
        shutter = v.findViewById(R.id.btn_shutter);
        shutter.setVisibility(View.GONE); // capture happens on the ARTrack screen

        map.setSatellite(rtk.prefs().satellite());

        v.findViewById(R.id.btn_locate).setOnClickListener(x -> map.centerOnMe());
        v.findViewById(R.id.btn_zoom_in).setOnClickListener(x -> map.zoomBy(1));
        v.findViewById(R.id.btn_zoom_out).setOnClickListener(x -> map.zoomBy(-1));
        v.findViewById(R.id.btn_layers).setOnClickListener(x -> {
            boolean sat = !map.isSatellite();
            map.setSatellite(sat);
            rtk.prefs().setSatellite(sat);
        });
        v.findViewById(R.id.setup_open).setOnClickListener(x ->
                startActivity(new Intent(requireContext(), SettingsActivity.class)));

        applyInsets(v);
        rtk.state().observe(getViewLifecycleOwner(), this::render);
    }

    private void applyInsets(View root) {
        ViewCompat.setOnApplyWindowInsetsListener(root, (vv, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            bump(statusChip, bars.top, true);
            bump(projectChip, bars.top, true);
            bump(accPill, bars.bottom, false);
            return insets;
        });
    }

    private void bump(View view, int inset, boolean top) {
        if (view == null) return;
        ViewGroup.MarginLayoutParams lp = (ViewGroup.MarginLayoutParams) view.getLayoutParams();
        int base = dp(12);
        if (top) lp.topMargin = inset + base; else lp.bottomMargin = inset + dp(24);
        view.setLayoutParams(lp);
    }

    @Override
    public void onResume() {
        super.onResume();
        if (rtk != null) {
            map.setSatellite(rtk.prefs().satellite());
            setupBanner.setVisibility(rtk.prefs().isConfigured() ? View.GONE : View.VISIBLE);
            projectName.setText(projectLabel());
            loadTrack();
        }
    }

    private String projectLabel() {
        String p = rtk.prefs().activeProject();
        return (p == null || p.isEmpty()) ? getString(R.string.no_project) : p;
    }

    private void loadTrack() {
        String project = rtk.prefs().activeProject();
        List<double[]> track = new ArrayList<>();
        if (project != null && !project.isEmpty()) {
            File csv = new File(rtk.store().dir(project), "trajectory.csv");
            if (csv.exists()) {
                try (BufferedReader r = new BufferedReader(new FileReader(csv))) {
                    String line; boolean header = true; int i = 0;
                    List<double[]> all = new ArrayList<>();
                    while ((line = r.readLine()) != null) {
                        if (header) { header = false; continue; }
                        String[] f = line.split(";");
                        if (f.length < 3) continue;
                        try { all.add(new double[]{Double.parseDouble(f[1]), Double.parseDouble(f[2])}); }
                        catch (Exception ignore) {}
                    }
                    int step = Math.max(1, all.size() / 500); // downsample for drawing
                    for (int k = 0; k < all.size(); k += step) track.add(all.get(k));
                } catch (Exception ignore) {}
            }
        }
        map.setTrack(track);
    }

    private void render(GnssState st) {
        if (!isAdded()) return;
        boolean usb = st.usbConnected;
        statusText.setText(usb ? getString(R.string.sparkfun_connected) : getString(R.string.sparkfun_disconnected));
        statusIcon.setImageTintList(ColorStateList.valueOf(
                ContextCompat.getColor(requireContext(), usb ? R.color.acc_fixed : R.color.text_secondary)));

        AccuracyFormat.Display d = AccuracyFormat.of(st);
        int color = ContextCompat.getColor(requireContext(), d.colorRes);
        accPill.setBackgroundTintList(ColorStateList.valueOf(color));
        accTitle.setText(d.title);
        accSub.setText(d.subtitle);
        projectName.setText(projectLabel());

        if (st.hasPosition) map.setMyLocation(st.lat, st.lon, st.hAccM, color);
    }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }
}
