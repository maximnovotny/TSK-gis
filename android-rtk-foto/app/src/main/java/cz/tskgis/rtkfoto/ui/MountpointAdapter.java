package cz.tskgis.rtkfoto.ui;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import java.util.List;

import cz.tskgis.rtkfoto.R;
import cz.tskgis.rtkfoto.ntrip.Mountpoint;

public class MountpointAdapter extends RecyclerView.Adapter<MountpointAdapter.VH> {

    public interface OnPick { void pick(Mountpoint m); }

    private final List<Mountpoint> items;
    private final String selected;
    private final OnPick onPick;

    public MountpointAdapter(List<Mountpoint> items, String selected, OnPick onPick) {
        this.items = items;
        this.selected = selected == null ? "" : selected;
        this.onPick = onPick;
    }

    @NonNull @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_mountpoint, parent, false);
        return new VH(v);
    }

    @Override
    public void onBindViewHolder(@NonNull VH h, int position) {
        Mountpoint m = items.get(position);
        h.name.setText(m.name);
        String detail = m.detail();
        h.detail.setText(detail);
        h.detail.setVisibility(detail.isEmpty() ? View.GONE : View.VISIBLE);
        h.check.setVisibility(m.name.equals(selected) ? View.VISIBLE : View.INVISIBLE);
        h.itemView.setOnClickListener(v -> onPick.pick(m));
    }

    @Override public int getItemCount() { return items.size(); }

    static class VH extends RecyclerView.ViewHolder {
        final TextView name, detail;
        final ImageView check;
        VH(@NonNull View v) {
            super(v);
            name = v.findViewById(R.id.mp_name);
            detail = v.findViewById(R.id.mp_detail);
            check = v.findViewById(R.id.mp_check);
        }
    }
}
