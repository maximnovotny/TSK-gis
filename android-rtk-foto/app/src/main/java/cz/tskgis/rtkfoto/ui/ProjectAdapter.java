package cz.tskgis.rtkfoto.ui;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.List;

import cz.tskgis.rtkfoto.R;
import cz.tskgis.rtkfoto.data.Project;

public class ProjectAdapter extends RecyclerView.Adapter<ProjectAdapter.VH> {

    public interface Listener {
        void onSelect(Project p);
        void onMore(Project p, View anchor);
    }

    private final List<Project> items = new ArrayList<>();
    private String activeName = "";
    private final Listener listener;

    public ProjectAdapter(Listener l) { this.listener = l; }

    public void setData(List<Project> data, String active) {
        items.clear();
        if (data != null) items.addAll(data);
        this.activeName = active == null ? "" : active;
        notifyDataSetChanged();
    }

    @NonNull @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_project, parent, false);
        return new VH(v);
    }

    @Override
    public void onBindViewHolder(@NonNull VH h, int position) {
        Project p = items.get(position);
        h.name.setText(p.name);
        h.count.setText(p.pointCount + " snímků");
        h.active.setVisibility(p.name.equals(activeName) ? View.VISIBLE : View.INVISIBLE);
        h.itemView.setOnClickListener(v -> listener.onSelect(p));
        h.more.setOnClickListener(v -> listener.onMore(p, v));
    }

    @Override public int getItemCount() { return items.size(); }

    static class VH extends RecyclerView.ViewHolder {
        final TextView name, count;
        final ImageView active, more;
        VH(@NonNull View v) {
            super(v);
            name = v.findViewById(R.id.name);
            count = v.findViewById(R.id.count);
            active = v.findViewById(R.id.active_dot);
            more = v.findViewById(R.id.btn_more);
        }
    }
}
