package cz.tskgis.rtkfoto.ui;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.FileProvider;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

import cz.tskgis.rtkfoto.R;
import cz.tskgis.rtkfoto.core.Rtk;
import cz.tskgis.rtkfoto.data.MeasuredPoint;

public class PointsFragment extends Fragment {

    private RecyclerView list;
    private TextView subtitle, empty;
    private final PointAdapter adapter = new PointAdapter();
    private Rtk rtk;

    @Nullable @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle s) {
        return inflater.inflate(R.layout.fragment_points, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View v, @Nullable Bundle s) {
        rtk = Rtk.get(requireContext());
        list = v.findViewById(R.id.list);
        subtitle = v.findViewById(R.id.subtitle);
        empty = v.findViewById(R.id.empty);
        list.setLayoutManager(new LinearLayoutManager(requireContext()));
        list.setAdapter(adapter);
        v.findViewById(R.id.btn_export).setOnClickListener(x -> export());
        refresh();
    }

    @Override public void onResume() { super.onResume(); refresh(); }

    public void refresh() {
        if (rtk == null || !isAdded()) return;
        String project = rtk.prefs().activeProject();
        List<MeasuredPoint> pts = (project == null || project.isEmpty())
                ? new ArrayList<>() : rtk.store().loadPoints(project);
        File dir = (project == null || project.isEmpty()) ? null : rtk.store().dir(project);
        adapter.setData(pts, dir);
        subtitle.setText((project == null || project.isEmpty() ? getString(R.string.no_project) : project)
                + "  ·  " + pts.size() + " bodů");
        boolean none = pts.isEmpty();
        empty.setVisibility(none ? View.VISIBLE : View.GONE);
        list.setVisibility(none ? View.GONE : View.VISIBLE);
    }

    private void export() {
        String project = rtk.prefs().activeProject();
        if (project == null || project.isEmpty()) {
            Toast.makeText(requireContext(), "Žádný aktivní projekt.", Toast.LENGTH_SHORT).show();
            return;
        }
        List<File> files = rtk.store().exportFiles(project);
        if (files.isEmpty()) {
            Toast.makeText(requireContext(), "Zatím není co exportovat.", Toast.LENGTH_SHORT).show();
            return;
        }
        ArrayList<Uri> uris = new ArrayList<>();
        String authority = requireContext().getPackageName() + ".fileprovider";
        for (File f : files) {
            uris.add(FileProvider.getUriForFile(requireContext(), authority, f));
        }
        Intent send = new Intent(Intent.ACTION_SEND_MULTIPLE);
        send.setType("text/csv");
        send.putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris);
        send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        startActivity(Intent.createChooser(send, "Export " + project));
    }
}
