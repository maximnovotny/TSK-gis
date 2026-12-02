package cz.tskgis.rtkfoto.ui;

import android.os.Bundle;
import android.text.InputType;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.RadioButton;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.bottomsheet.BottomSheetDialog;

import java.util.List;

import cz.tskgis.rtkfoto.R;
import cz.tskgis.rtkfoto.core.GnssState;
import cz.tskgis.rtkfoto.core.Rtk;
import cz.tskgis.rtkfoto.ntrip.Mountpoint;
import cz.tskgis.rtkfoto.ntrip.NtripSourcetable;

public class SettingsFragment extends Fragment {

    private EditText inHost, inPort, inUser, inPass, inAntenna;
    private TextView valMountpoint, usbStatus, aboutText;
    private RadioButton layerSat, layerMap;
    private ImageView passToggle;
    private Rtk rtk;
    private String selectedMountpoint = "";
    private boolean passVisible = false;

    @Nullable @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle s) {
        return inflater.inflate(R.layout.fragment_settings, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View v, @Nullable Bundle s) {
        rtk = Rtk.get(requireContext());

        View rowHost = v.findViewById(R.id.row_host);
        View rowPort = v.findViewById(R.id.row_port);
        View rowUser = v.findViewById(R.id.row_user);
        bindLabel(rowHost, getString(R.string.settings_host));
        bindLabel(rowPort, getString(R.string.settings_port));
        bindLabel(rowUser, getString(R.string.settings_user));
        inHost = rowHost.findViewById(R.id.value);
        inPort = rowPort.findViewById(R.id.value);
        inUser = rowUser.findViewById(R.id.value);
        inPass = v.findViewById(R.id.in_pass);
        inAntenna = v.findViewById(R.id.in_antenna);
        valMountpoint = v.findViewById(R.id.val_mountpoint);
        usbStatus = v.findViewById(R.id.usb_status);
        aboutText = v.findViewById(R.id.about_text);
        layerSat = v.findViewById(R.id.layer_sat);
        layerMap = v.findViewById(R.id.layer_map);
        passToggle = v.findViewById(R.id.btn_pass_toggle);

        inHost.setInputType(InputType.TYPE_TEXT_VARIATION_URI);
        inPort.setInputType(InputType.TYPE_CLASS_NUMBER);
        inUser.setInputType(InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS | InputType.TYPE_CLASS_TEXT);

        loadValues();

        passToggle.setOnClickListener(x -> togglePass());
        v.findViewById(R.id.row_mountpoint).setOnClickListener(x -> fetchMountpoints());
        v.findViewById(R.id.btn_fetch).setOnClickListener(x -> fetchMountpoints());
        v.findViewById(R.id.btn_diag).setOnClickListener(x ->
                startActivity(new android.content.Intent(requireContext(), DiagnosticsActivity.class)));
        v.findViewById(R.id.btn_connect_usb).setOnClickListener(x -> {
            rtk.connectUsb();
            Toast.makeText(requireContext(), "Hledám SparkFun na USB…", Toast.LENGTH_SHORT).show();
        });
        v.findViewById(R.id.btn_save).setOnClickListener(x -> save());

        aboutText.setText(aboutString());

        rtk.state().observe(getViewLifecycleOwner(), this::renderStatus);
    }

    private void bindLabel(View row, String text) {
        TextView label = row.findViewById(R.id.label);
        label.setText(text);
    }

    private void loadValues() {
        inHost.setText(rtk.prefs().host());
        inPort.setText(String.valueOf(rtk.prefs().port()));
        inUser.setText(rtk.prefs().user());
        inPass.setText(rtk.prefs().pass());
        inAntenna.setText(String.valueOf(rtk.prefs().antennaHeight()));
        selectedMountpoint = rtk.prefs().mountpoint();
        valMountpoint.setText(selectedMountpoint.isEmpty() ? "—" : selectedMountpoint);
        if (rtk.prefs().satellite()) layerSat.setChecked(true); else layerMap.setChecked(true);
    }

    private void togglePass() {
        passVisible = !passVisible;
        int base = InputType.TYPE_CLASS_TEXT;
        inPass.setInputType(base | (passVisible
                ? InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
                : InputType.TYPE_TEXT_VARIATION_PASSWORD));
        inPass.setSelection(inPass.getText().length());
        passToggle.setAlpha(passVisible ? 1f : 0.5f);
    }

    private void renderStatus(GnssState st) {
        if (!isAdded()) return;
        usbStatus.setText(st.usbConnected
                ? getString(R.string.sparkfun_connected) + (st.ntripConnected ? " · RTK korekce aktivní" : " · bez korekcí")
                : getString(R.string.sparkfun_disconnected));
    }

    private void fetchMountpoints() {
        String host = text(inHost);
        int port = parsePort(text(inPort));
        String user = text(inUser);
        String pass = inPass.getText().toString();
        if (host.isEmpty()) { Toast.makeText(requireContext(), "Zadejte adresu serveru.", Toast.LENGTH_SHORT).show(); return; }
        Toast.makeText(requireContext(), R.string.fetching, Toast.LENGTH_SHORT).show();
        NtripSourcetable.fetch(host, port, user, pass, new NtripSourcetable.Callback() {
            @Override public void onResult(List<Mountpoint> mounts) {
                runUi(() -> showMountpointSheet(mounts));
            }
            @Override public void onError(String message) {
                runUi(() -> Toast.makeText(requireContext(), message, Toast.LENGTH_LONG).show());
            }
        });
    }

    private void showMountpointSheet(List<Mountpoint> mounts) {
        if (!isAdded()) return;
        BottomSheetDialog sheet = new BottomSheetDialog(requireContext());
        View content = LayoutInflater.from(requireContext()).inflate(R.layout.sheet_mountpoints, null);
        RecyclerView rv = content.findViewById(R.id.mp_list);
        rv.setLayoutManager(new LinearLayoutManager(requireContext()));
        rv.setAdapter(new MountpointAdapter(mounts, selectedMountpoint, m -> {
            selectedMountpoint = m.name;
            valMountpoint.setText(m.name);
            sheet.dismiss();
        }));
        sheet.setContentView(content);
        sheet.show();
    }

    private void save() {
        String host = text(inHost);
        int port = parsePort(text(inPort));
        String user = text(inUser);
        String pass = inPass.getText().toString();
        rtk.prefs().setCaster(host, port, user, pass, selectedMountpoint);
        rtk.prefs().setAntennaHeight(parseFloat(text(inAntenna)));
        rtk.prefs().setSatellite(layerSat.isChecked());
        rtk.reconfigureNtrip();
        Toast.makeText(requireContext(),
                rtk.prefs().isConfigured() ? "Uloženo. Při připojení SparkFunu se spustí RTK." : "Uloženo.",
                Toast.LENGTH_LONG).show();
    }

    private void runUi(Runnable r) { if (getActivity() != null) getActivity().runOnUiThread(r); }
    private static String text(EditText e) { return e.getText().toString().trim(); }
    private static int parsePort(String s) { try { return Integer.parseInt(s); } catch (Exception e) { return 2101; } }
    private static float parseFloat(String s) { try { return Float.parseFloat(s.replace(",", ".")); } catch (Exception e) { return 0f; } }

    private String aboutString() {
        return "GeoFoto RTK slouží k měření přesných bodů a geotagování fotek pro RealityScan / RealityCapture.\n\n"
                + "Jak to funguje:\n"
                + "1) Jednou zadejte jméno a heslo k RTK službě (např. CZEPOS) a vyberte mountpoint — doporučeno VRS/iMAX.\n"
                + "2) Připojte SparkFun ZED-F9P přes USB-C. Aplikace ho pozná, přihlásí se k RTK a ukáže přesnost.\n"
                + "3) Počkejte na zelené hlášení Přesné (centimetry) a foťte body. Každá fotka dostane přesné souřadnice do EXIF.\n"
                + "4) V záložce Body dejte Exportovat — vznikne body.csv a realityscan.csv (dráha fotek pro georeferenci).\n\n"
                + "Barvy přesnosti: zelená = centimetry (přesné), oranžová = zpřesňuje se, žlutá = desítky cm, "
                + "červená = běžná GPS (metry). Bez SparkFunu se použije záložní GPS telefonu.\n\n"
                + "Mapové podklady: OpenStreetMap a Esri World Imagery (zdarma, bez API klíče).";
    }
}
