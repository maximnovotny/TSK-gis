package cz.tskgis.rtkfoto.ui;

import android.Manifest;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.PopupMenu;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.core.content.FileProvider;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

import cz.tskgis.rtkfoto.R;
import cz.tskgis.rtkfoto.core.Rtk;
import cz.tskgis.rtkfoto.data.Project;
import cz.tskgis.rtkfoto.data.ProjectStore;

public class ProjectsFragment extends Fragment implements ProjectAdapter.Listener {

    private RecyclerView list;
    private ProjectAdapter adapter;
    private android.widget.TextView storageInfo;
    private Rtk rtk;

    @Nullable @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle s) {
        return inflater.inflate(R.layout.fragment_projects, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View v, @Nullable Bundle s) {
        rtk = Rtk.get(requireContext());
        adapter = new ProjectAdapter(this);
        list = v.findViewById(R.id.list);
        storageInfo = v.findViewById(R.id.storage_info);
        list.setLayoutManager(new LinearLayoutManager(requireContext()));
        list.setAdapter(adapter);
        v.findViewById(R.id.btn_new).setOnClickListener(x -> newProjectDialog());
        refresh();
    }

    @Override public void onResume() {
        super.onResume();
        // Once all-files access is granted, move recordings into the visible folder.
        if (rtk != null && rtk.store().isPublic()) {
            new Thread(() -> {
                final int moved = rtk.store().migrateToPublicIfPossible();
                if (getActivity() != null) getActivity().runOnUiThread(() -> {
                    if (moved > 0) Toast.makeText(requireContext(),
                            "Přesunuto " + moved + " záznamů do /GeoFotoRTK", Toast.LENGTH_LONG).show();
                    refresh();
                });
            }).start();
        }
        refresh();
    }

    public void refresh() {
        if (rtk == null || !isAdded()) return;
        List<Project> projects = rtk.store().list();
        adapter.setData(projects, rtk.prefs().activeProject());
        updateStorageInfo();
    }

    private void updateStorageInfo() {
        if (storageInfo == null) return;
        storageInfo.setVisibility(View.VISIBLE);
        if (rtk.store().isPublic()) {
            storageInfo.setText("📁 Fotky najdete ve složce:  Interní úložiště / GeoFotoRTK");
            storageInfo.setOnClickListener(null);
        } else {
            storageInfo.setText("⚠ Fotky jsou teď ve skryté složce Android/data. "
                    + "Klepnutím povolte „Přístup ke všem souborům“ — příští i stávající záznamy se přesunou do viditelné složky GeoFotoRTK.");
            storageInfo.setOnClickListener(v -> requestAllFiles());
        }
    }

    private void requestAllFiles() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try {
                startActivity(new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                        Uri.parse("package:" + requireContext().getPackageName())));
            } catch (Exception e) {
                try { startActivity(new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)); }
                catch (Exception ignore) {}
            }
        } else {
            requestPermissions(new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE}, 301);
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == 301) refresh();
    }

    private void newProjectDialog() {
        final EditText input = new EditText(requireContext());
        input.setText(ProjectStore.defaultName());
        input.setSelectAllOnFocus(true);
        int pad = (int) (16 * getResources().getDisplayMetrics().density);
        input.setPadding(pad, pad, pad, pad);
        new AlertDialog.Builder(requireContext())
                .setTitle(R.string.new_project)
                .setView(input)
                .setPositiveButton(R.string.ok, (d, w) -> {
                    String name = input.getText().toString().trim();
                    Project p = rtk.store().create(name);
                    rtk.prefs().setActiveProject(p.name);
                    refresh();
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    @Override
    public void onSelect(Project p) {
        rtk.prefs().setActiveProject(p.name);
        refresh();
        Toast.makeText(requireContext(), "Aktivní projekt: " + p.name, Toast.LENGTH_SHORT).show();
    }

    @Override
    public void onMore(Project p, View anchor) {
        PopupMenu menu = new PopupMenu(requireContext(), anchor, Gravity.END);
        menu.getMenu().add(0, 1, 0, R.string.set_active);
        menu.getMenu().add(0, 4, 1, "Sdílet vše (ZIP)");
        menu.getMenu().add(0, 2, 2, "Jen CSV");
        menu.getMenu().add(0, 3, 3, R.string.delete);
        menu.setOnMenuItemClickListener(item -> {
            switch (item.getItemId()) {
                case 1: onSelect(p); return true;
                case 2: exportProject(p); return true;
                case 3: confirmDelete(p); return true;
                case 4: zipShare(p); return true;
            }
            return false;
        });
        menu.show();
    }

    private void exportProject(Project p) {
        List<File> files = rtk.store().exportFiles(p.name);
        if (files.isEmpty()) {
            Toast.makeText(requireContext(), "Zatím není co exportovat.", Toast.LENGTH_SHORT).show();
            return;
        }
        ArrayList<Uri> uris = new ArrayList<>();
        String authority = requireContext().getPackageName() + ".fileprovider";
        for (File f : files) uris.add(FileProvider.getUriForFile(requireContext(), authority, f));
        Intent send = new Intent(Intent.ACTION_SEND_MULTIPLE);
        send.setType("text/csv");
        send.putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris);
        send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        startActivity(Intent.createChooser(send, "Export " + p.name));
    }

    private void zipShare(Project p) {
        Toast.makeText(requireContext(), "Balím záznam…", Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            try {
                File zip = new File(requireContext().getCacheDir(), p.name + ".zip");
                rtk.store().zipTo(p.name, zip);
                String authority = requireContext().getPackageName() + ".fileprovider";
                android.net.Uri uri = FileProvider.getUriForFile(requireContext(), authority, zip);
                Intent send = new Intent(Intent.ACTION_SEND);
                send.setType("application/zip");
                send.putExtra(Intent.EXTRA_STREAM, uri);
                send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                requireActivity().runOnUiThread(() ->
                        startActivity(Intent.createChooser(send, "Sdílet " + p.name)));
            } catch (Exception e) {
                requireActivity().runOnUiThread(() ->
                        Toast.makeText(requireContext(), "Zabalení selhalo: " + e.getMessage(), Toast.LENGTH_LONG).show());
            }
        }).start();
    }

    private void confirmDelete(Project p) {
        new AlertDialog.Builder(requireContext())
                .setTitle(R.string.delete)
                .setMessage("Smazat projekt \"" + p.name + "\" včetně fotek a bodů?")
                .setPositiveButton(R.string.delete, (d, w) -> {
                    rtk.store().delete(p.name);
                    if (p.name.equals(rtk.prefs().activeProject())) rtk.prefs().setActiveProject("");
                    refresh();
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }
}
